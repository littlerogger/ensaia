/* Page behavior: language, scroll reveals, tilting screenshot, hotspots, lightbox and download links. */
(function () {
  "use strict";
  var REPO = "littlerogger/ensaia";
  var dict = window.I18N;

  // ---------- Language ----------
  // Portuguese is whatever the page was written with: read it before anything changes it.
  document.querySelectorAll("[data-i18n]").forEach(function (el) {
    dict.pt[el.getAttribute("data-i18n")] = el.innerHTML;
  });
  document.querySelectorAll("[data-i18n-alt]").forEach(function (el) {
    dict.pt[el.getAttribute("data-i18n-alt")] = el.getAttribute("alt");
  });

  var Site = {
    lang: "pt",
    t: function (key) {
      var v = dict[Site.lang][key];
      return v === undefined ? dict.pt[key] : v;
    },
  };
  window.Site = Site;

  function stored() { try { return localStorage.getItem("ensaia-lang"); } catch (e) { return null; } }
  function store(l) { try { localStorage.setItem("ensaia-lang", l); } catch (e) { /* private mode */ } }

  function setLang(l) {
    Site.lang = l;
    document.documentElement.lang = l === "pt" ? "pt-BR" : "en";
    document.title = Site.t("title");
    document.querySelectorAll("[data-i18n]").forEach(function (el) {
      var html = Site.t(el.getAttribute("data-i18n"));
      el.innerHTML = html;
      if (el.classList.contains("words")) splitWords(el);
    });
    document.querySelectorAll("[data-i18n-alt]").forEach(function (el) {
      el.setAttribute("alt", Site.t(el.getAttribute("data-i18n-alt")));
    });
    document.querySelectorAll(".lang button").forEach(function (b) {
      b.setAttribute("aria-pressed", String(b.getAttribute("data-lang") === l));
    });
    hideTip();
    if (window.Demo) window.Demo.refresh();
    updateVersion();
  }
  document.querySelectorAll(".lang button").forEach(function (b) {
    b.addEventListener("click", function () { store(b.getAttribute("data-lang")); setLang(b.getAttribute("data-lang")); });
  });

  // ---------- Word-by-word reveal ----------
  function splitWords(el) {
    var i = 0;
    (function walk(node) {
      Array.prototype.slice.call(node.childNodes).forEach(function (child) {
        if (child.nodeType === 3) {
          var parts = child.textContent.split(/(\s+)/);
          var frag = document.createDocumentFragment();
          parts.forEach(function (p) {
            if (!p) return;
            if (/^\s+$/.test(p)) { frag.appendChild(document.createTextNode(p)); return; }
            var s = document.createElement("span");
            s.className = "w";
            s.style.setProperty("--i", i++);
            s.textContent = p;
            frag.appendChild(s);
          });
          node.replaceChild(frag, child);
        } else if (child.nodeType === 1 && child.tagName !== "BR") {
          walk(child);
        }
      });
    })(el);
  }

  var observer = "IntersectionObserver" in window
    ? new IntersectionObserver(function (entries) {
        entries.forEach(function (e) {
          if (e.isIntersecting) { e.target.classList.add("in"); observer.unobserve(e.target); }
        });
      }, { threshold: 0.12, rootMargin: "0px 0px -6% 0px" })
    : null;
  document.querySelectorAll(".reveal, .words").forEach(function (el) {
    if (observer) observer.observe(el); else el.classList.add("in");
  });

  // ---------- Top bar and the tilted screenshot ----------
  var top = document.getElementById("top");
  var screen = document.getElementById("screen");
  var reduce = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  var ticking = false;
  function onScroll() {
    if (ticking) return;
    ticking = true;
    requestAnimationFrame(function () {
      ticking = false;
      top.classList.toggle("scrolled", window.scrollY > 10);
      if (reduce || !screen) return;
      var r = screen.getBoundingClientRect(), vh = window.innerHeight;
      // 0 when the screenshot's top is at the bottom of the window, 1 when it reaches 25% from the top.
      var p = Math.min(1, Math.max(0, (vh - r.top) / (vh * 0.75)));
      screen.style.setProperty("--tilt", (22 * (1 - p)).toFixed(2) + "deg");
      screen.style.setProperty("--scale", (0.92 + 0.08 * p).toFixed(3));
    });
  }
  window.addEventListener("scroll", onScroll, { passive: true });
  window.addEventListener("resize", onScroll);
  onScroll();

  // ---------- Hover tilt on screenshots ----------
  if (!reduce && window.matchMedia("(hover: hover)").matches) {
    document.querySelectorAll(".tilt").forEach(function (img) {
      img.addEventListener("mousemove", function (e) {
        var r = img.getBoundingClientRect();
        var x = (e.clientX - r.left) / r.width - 0.5, y = (e.clientY - r.top) / r.height - 0.5;
        img.style.transform = "perspective(900px) rotateY(" + (x * 10).toFixed(2) + "deg) rotateX(" + (-y * 8).toFixed(2) + "deg) scale(1.02)";
      });
      img.addEventListener("mouseleave", function () { img.style.transform = ""; });
    });
  }

  // ---------- Hotspots ----------
  var tip = document.getElementById("tip");
  var openSpot = null;
  function hideTip() {
    if (!tip) return;
    tip.classList.remove("show");
    if (openSpot) openSpot.setAttribute("aria-expanded", "false");
    openSpot = null;
  }
  document.querySelectorAll(".hotspot").forEach(function (spot) {
    spot.addEventListener("click", function (e) {
      e.stopPropagation();
      if (openSpot === spot) { hideTip(); return; }
      hideTip();
      var v = Site.t(spot.getAttribute("data-tip"));
      tip.querySelector("b").textContent = v[0];
      tip.querySelector("p").textContent = v[1];
      var sw = screen.offsetWidth, sh = screen.offsetHeight;
      var x = spot.offsetLeft, y = spot.offsetTop, tw = Math.min(280, sw * 0.7);
      tip.style.width = tw + "px";
      tip.style.left = Math.max(8, Math.min(sw - tw - 8, x - tw / 2)) + "px";
      tip.classList.add("show");
      var th = tip.offsetHeight;
      tip.style.top = (y > sh * 0.55 ? y - th - 22 : y + 22) + "px";
      spot.setAttribute("aria-expanded", "true");
      openSpot = spot;
    });
  });
  document.addEventListener("click", function (e) { if (openSpot && !tip.contains(e.target)) hideTip(); });

  // ---------- Lightbox ----------
  var box = document.getElementById("lightbox"), boxImg = box.querySelector("img");
  document.querySelectorAll(".shot").forEach(function (img) {
    img.addEventListener("click", function () {
      boxImg.src = img.src;
      boxImg.alt = img.alt;
      box.classList.add("open");
    });
  });
  function closeBox() { box.classList.remove("open"); }
  box.addEventListener("click", closeBox);
  document.addEventListener("keydown", function (e) { if (e.key === "Escape") { closeBox(); hideTip(); } });

  // ---------- Download links (latest release on GitHub) ----------
  var latest = null;
  function updateVersion() {
    if (!latest) return;
    document.querySelectorAll("[data-version]").forEach(function (el) {
      el.textContent = Site.t("version").replace("%s", latest);
    });
  }
  fetch("https://api.github.com/repos/" + REPO + "/releases/latest", { headers: { Accept: "application/vnd.github+json" } })
    .then(function (r) { return r.ok ? r.json() : null; })
    .then(function (rel) {
      if (!rel) return;
      latest = String(rel.tag_name || "").replace(/^v/, "");
      (rel.assets || []).forEach(function (a) {
        var kind = /\.exe$/i.test(a.name) ? "win" : /\.apk$/i.test(a.name) ? "android" : null;
        if (!kind) return;
        document.querySelectorAll(".dl-card [data-dl='" + kind + "']").forEach(function (link) { link.href = a.browser_download_url; });
      });
      updateVersion();
    })
    .catch(function () { /* the links keep pointing at the releases page */ });

  // ---------- Start ----------
  // /en opens in English (data-default-lang); the main page follows the visitor's choice, then the browser.
  var forced = document.documentElement.getAttribute("data-default-lang");
  var start = forced || stored() || ((navigator.language || "pt").toLowerCase().indexOf("pt") === 0 ? "pt" : "en");
  setLang(start);
})();

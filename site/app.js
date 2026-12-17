/* Page behavior: language, URL sync, scroll reveals, tilting screenshot, hotspots, lightbox and release links. */
(function () {
  "use strict";
  var REPO = "littlerogger/ensaia";
  var SCRIPT_BASE = ((document.currentScript && document.currentScript.src) || location.href).replace(/[^/]*$/, "");
  var PATHS = { pt: "/", en: "/en", es: "/es" };
  var dict = window.I18N;
  var bakedLang = document.documentElement.getAttribute("data-baked-lang") || "pt";

  // ---------- Language ----------
  var Site = {
    lang: bakedLang,
    t: function (key) {
      var langTable = dict[Site.lang] || dict.pt;
      var v = langTable[key];
      return v === undefined ? dict.pt[key] : v;
    },
  };
  window.Site = Site;

  function stored() { try { return localStorage.getItem("ensaia-lang"); } catch (e) { return null; } }
  function store(l) { try { localStorage.setItem("ensaia-lang", l); } catch (e) { /* private mode */ } }

  function syncLangButtons(l) {
    document.querySelectorAll(".lang button").forEach(function (b) {
      b.setAttribute("aria-pressed", String(b.getAttribute("data-lang") === l));
    });
  }

  function applyDomLanguage(l) {
    Site.lang = l;
    document.documentElement.lang = l === "pt" ? "pt-BR" : l;
    document.title = Site.t("title");
    document.querySelectorAll("[data-i18n]").forEach(function (el) {
      el.innerHTML = Site.t(el.getAttribute("data-i18n"));
      if (el.classList.contains("words")) splitWords(el);
    });
    document.querySelectorAll("[data-i18n-alt]").forEach(function (el) {
      el.setAttribute("alt", Site.t(el.getAttribute("data-i18n-alt")));
    });
    document.querySelectorAll("[data-i18n-aria-label]").forEach(function (el) {
      el.setAttribute("aria-label", Site.t(el.getAttribute("data-i18n-aria-label")));
    });
    syncLangButtons(l);
  }

  function setLang(l) {
    if (!dict[l]) l = "pt";
    applyDomLanguage(l);
    hideTip();
    if (window.Demo) window.Demo.refresh();
    if (window.Separate) window.Separate.refresh();
    updateVersion();
  }

  document.querySelectorAll(".lang button").forEach(function (b) {
    b.addEventListener("click", function () {
      var l = b.getAttribute("data-lang");
      if (!dict[l]) return;
      store(l);
      setLang(l);
      if (/^https?:$/i.test(location.protocol) && window.history && history.replaceState) {
        var p = location.pathname.replace(/\/+$/, "") || "/";
        if (p === "/" || p === "/pt" || p === "/en" || p === "/es") {
          history.replaceState(null, "", (PATHS[l] || "/") + location.hash);
        }
      }
    });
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
  var lastFocus = null;
  function openBox(img) {
    lastFocus = document.activeElement;
    boxImg.src = img.currentSrc || img.src;
    boxImg.alt = img.alt;
    box.classList.add("open");
    box.focus();
  }
  function closeBox() {
    if (!box.classList.contains("open")) return;
    box.classList.remove("open");
    if (lastFocus && typeof lastFocus.focus === "function") lastFocus.focus();
    lastFocus = null;
  }
  document.querySelectorAll(".shot").forEach(function (img) {
    img.addEventListener("click", function () { openBox(img); });
    img.addEventListener("keydown", function (e) {
      if (e.key === "Enter" || e.key === " ") {
        e.preventDefault();
        openBox(img);
      }
    });
  });
  box.addEventListener("click", closeBox);
  document.addEventListener("keydown", function (e) { if (e.key === "Escape") { closeBox(); hideTip(); } });

  // ---------- OS-aware primary CTA ----------
  if (/android/i.test(navigator.userAgent || "")) {
    var cta = document.querySelector(".hero .cta");
    if (cta) {
      var winBtn = cta.querySelector("[data-dl='win']");
      var andBtn = cta.querySelector("[data-dl='android']");
      if (winBtn && andBtn) {
        winBtn.classList.remove("primary");
        andBtn.classList.add("primary");
        cta.insertBefore(andBtn, winBtn);
      }
    }
    var dl = document.querySelector(".dl");
    if (dl) dl.classList.add("android-first");
  }

  // ---------- Download links (cached Vercel /api/release with GitHub fallback) ----------
  var latest = null;
  function updateVersion() {
    if (!latest) return;
    document.querySelectorAll("[data-version]").forEach(function (el) {
      el.textContent = Site.t("version").replace("%s", latest);
    });
  }
  function applyRelease(ver, winUrl, androidUrl) {
    if (ver) latest = String(ver).replace(/^v/, "");
    if (winUrl) {
      document.querySelectorAll(".dl-card [data-dl='win']").forEach(function (link) { link.href = winUrl; });
    }
    if (androidUrl) {
      document.querySelectorAll(".dl-card [data-dl='android']").forEach(function (link) { link.href = androidUrl; });
    }
    updateVersion();
  }
  function fetchGithubFallback() {
    return fetch("https://api.github.com/repos/" + REPO + "/releases/latest", {
      headers: { Accept: "application/vnd.github+json" },
    })
      .then(function (r) { return r.ok ? r.json() : null; })
      .then(function (rel) {
        if (!rel) return;
        var winUrl = null, androidUrl = null;
        (rel.assets || []).forEach(function (a) {
          if (/\.exe$/i.test(a.name)) winUrl = a.browser_download_url;
          else if (/\.apk$/i.test(a.name)) androidUrl = a.browser_download_url;
        });
        applyRelease(rel.tag_name, winUrl, androidUrl);
      });
  }
  fetch(SCRIPT_BASE + "api/release")
    .then(function (r) { return r.ok ? r.json() : Promise.reject(r.status); })
    .then(function (data) {
      if (!data || !data.version || (!data.win && !data.android)) {
        return fetchGithubFallback();
      }
      applyRelease(data.version, data.win, data.android);
    })
    .catch(function () {
      fetchGithubFallback().catch(function () { /* the links keep pointing at the releases page */ });
    });

  // ---------- Start ----------
  // /en, /es, /pt force their own language (data-default-lang); the root page checks stored choice, then browser.
  var forced = document.documentElement.getAttribute("data-default-lang");
  var navLang = (navigator.language || "pt").toLowerCase();
  var browserLang = navLang.indexOf("pt") === 0 ? "pt" : navLang.indexOf("es") === 0 ? "es" : "en";
  var start = forced || stored() || browserLang;
  if (!dict[start]) start = "pt";

  if (start === bakedLang) {
    Site.lang = start;
    document.documentElement.lang = start === "pt" ? "pt-BR" : start;
    document.querySelectorAll(".words").forEach(splitWords);
    syncLangButtons(start);
    if (window.Demo) window.Demo.refresh();
    if (window.Separate) window.Separate.refresh();
    updateVersion();
  } else {
    setLang(start);
  }
})();

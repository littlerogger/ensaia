/* "Send a suggestion or bug" dialog. Posts to /api/feedback, which opens an issue on GitHub; if that is
   not available, opens GitHub's new-issue page with the message already filled in. */
(function () {
  "use strict";
  var dlg = document.getElementById("feedback");
  if (!dlg || !dlg.showModal) return;
  var form = document.getElementById("fb-form");
  var status = document.getElementById("fb-status");
  var sendBtn = form.querySelector('[type="submit"]');
  var BASE = ((document.currentScript && document.currentScript.src) || location.href).replace(/[^/]*$/, "");
  function T(k) { return window.Site ? window.Site.t(k) : k; }

  document.addEventListener("click", function (e) {
    var open = e.target.closest && e.target.closest("[data-feedback]");
    if (open) {
      e.preventDefault();
      status.textContent = "";
      status.className = "fb-status";
      dlg.showModal();
      form.message.focus();
    }
  });
  dlg.querySelector("[data-fb-close]").addEventListener("click", function () { dlg.close(); });
  // A click on the dark backdrop closes it too.
  dlg.addEventListener("click", function (e) { if (e.target === dlg) dlg.close(); });

  /** A link to GitHub's new-issue page with the message filled in (opening it needs a click, so pop-up
      blockers allow it). */
  function fallback(kind, message) {
    var title = "[Site] " + (kind === "bug" ? "Erro" : "Sugestão") + ": " + message.split("\n")[0].slice(0, 70);
    var a = document.createElement("a");
    a.href = "https://github.com/littlerogger/ensaia/issues/new?title=" + encodeURIComponent(title) +
      "&body=" + encodeURIComponent(message + "\n\n---\nEnviado pelo site");
    a.target = "_blank";
    a.rel = "noopener";
    a.textContent = T("fb.open");
    status.appendChild(document.createTextNode(" "));
    status.appendChild(a);
  }

  form.addEventListener("submit", function (e) {
    e.preventDefault();
    var message = form.message.value.trim();
    var kind = form.kind.value;
    if (message.length < 5) { form.message.focus(); return; }
    sendBtn.disabled = true;
    status.className = "fb-status";
    status.textContent = T("fb.sending");
    fetch(BASE + "api/feedback", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        kind: kind, message: message, lang: window.Site ? window.Site.lang : "pt",
        agent: navigator.userAgent, website: form.website.value,
      }),
    }).then(function (r) {
      return r.json().catch(function () { return {}; }).then(function (j) { return { status: r.status, body: j }; });
    }).then(function (r) {
      if (r.status === 200 && r.body.ok) {
        status.className = "fb-status ok";
        status.textContent = T("fb.ok");
        form.message.value = "";
        setTimeout(function () { if (dlg.open) dlg.close(); }, 2500);
      } else if (r.status === 429) {
        status.className = "fb-status err";
        status.textContent = T("fb.many");
      } else {
        throw new Error(String(r.status));
      }
    }).catch(function () {
      status.className = "fb-status err";
      status.textContent = T("fb.github");
      fallback(kind, message);
    }).then(function () { sendBtn.disabled = false; });
  });
})();

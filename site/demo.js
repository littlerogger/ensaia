/* Demo mixer: a 16-bar excerpt of a real song, separated by Ensaia into 5 tracks. All tracks start
   together in Web Audio, each with its own gain so it can be muted. Click a waveform to jump there. */
(function () {
  "use strict";

  var LANES = [
    { id: "vocals", color: "#ed93b1" },
    { id: "drums", color: "#ef9f27" },
    { id: "bass", color: "#85b7eb" },
    { id: "guitar", color: "#5dcaa5" },
    { id: "keys", color: "#afa9ec" },
  ];
  var BASE = "audio/";

  var lanesEl = document.getElementById("lanes");
  if (!lanesEl) return;

  var ctx = null, master = null, meta = null, buffers = null, loading = null;
  var tracks = {};
  var playing = false, startedAt = 0, offset = 0, sources = [];
  var metro = false, clickTimer = null, nextBeat = 0;

  // ---------- Lanes UI ----------
  LANES.forEach(function (l) {
    var lane = document.createElement("div");
    lane.className = "lane";
    lane.style.setProperty("--c", l.color);
    lane.innerHTML =
      '<div class="lane-head"><span class="dot"></span><span class="name" data-lane="' + l.id + '"></span>' +
      '<button class="mute" type="button" aria-pressed="false">M</button></div><canvas></canvas>';
    lanesEl.appendChild(lane);
    var t = { lane: lane, canvas: lane.querySelector("canvas"), muted: false, color: l.color, peaks: null };
    tracks[l.id] = t;
    lane.querySelector(".mute").addEventListener("click", function () {
      setMuted(l.id, !t.muted);
      syncChips();
    });
    t.canvas.addEventListener("click", function (e) {
      if (!meta) return;
      var r = t.canvas.getBoundingClientRect();
      seek(((e.clientX - r.left) / r.width) * meta.duration);
    });
  });

  function setMuted(id, m) {
    var t = tracks[id];
    t.muted = m;
    t.lane.classList.toggle("muted", m);
    t.lane.querySelector(".mute").setAttribute("aria-pressed", String(m));
    if (t.gain) t.gain.gain.setTargetAtTime(m ? 0 : 1, ctx.currentTime, 0.02);
  }

  var chips = document.querySelectorAll("[data-mode]");
  chips.forEach(function (c) {
    c.addEventListener("click", function () {
      var mode = c.getAttribute("data-mode");
      LANES.forEach(function (l) { setMuted(l.id, l.id === mode); });
      syncChips();
      if (!playing) toggle();
    });
  });
  function syncChips() {
    var muted = LANES.filter(function (l) { return tracks[l.id].muted; }).map(function (l) { return l.id; });
    var mode = muted.length === 0 ? "none" : muted.length === 1 ? muted[0] : "";
    chips.forEach(function (c) { c.setAttribute("aria-pressed", String(c.getAttribute("data-mode") === mode)); });
  }

  // ---------- Loading ----------
  // The waveforms come first (small JSON) so the lanes are drawn before anyone presses play.
  fetch(BASE + "demo.json").then(function (r) { return r.json(); }).then(function (m) {
    meta = m;
    LANES.forEach(function (l) { tracks[l.id].peaks = m.peaks[l.id]; });
    updateLabels();
  }).catch(function () { /* lanes stay empty; play shows an error */ });

  function load() {
    if (loading) return loading;
    var AC = window.AudioContext || window.webkitAudioContext;
    ctx = new AC();
    master = ctx.createGain();
    master.gain.value = 0.9;
    master.connect(ctx.destination);
    LANES.forEach(function (l) {
      var t = tracks[l.id];
      t.gain = ctx.createGain();
      t.gain.gain.value = t.muted ? 0 : 1;
      t.gain.connect(master);
    });
    loading = Promise.all(LANES.map(function (l) {
      return fetch(BASE + l.id + ".m4a")
        .then(function (r) { if (!r.ok) throw new Error(r.status); return r.arrayBuffer(); })
        .then(function (data) {
          return new Promise(function (ok, fail) { ctx.decodeAudioData(data, ok, fail); });
        });
    })).then(function (list) {
      buffers = {};
      LANES.forEach(function (l, i) { buffers[l.id] = list[i]; });
    });
    return loading;
  }

  // ---------- Playback ----------
  function position() {
    if (!meta) return 0;
    var p = playing ? offset + (ctx.currentTime - startedAt) : offset;
    return ((p % meta.duration) + meta.duration) % meta.duration;
  }

  function startSources(at) {
    var when = ctx.currentTime + 0.05;
    sources = LANES.map(function (l) {
      var s = ctx.createBufferSource();
      s.buffer = buffers[l.id];
      s.loop = true;
      s.connect(tracks[l.id].gain);
      s.start(when, at);
      return s;
    });
    startedAt = when;
    offset = at;
    scheduleClicks(true);
  }
  function stopSources() {
    sources.forEach(function (s) { try { s.stop(); } catch (e) { /* already stopped */ } });
    sources = [];
  }

  function seek(t) {
    if (!playing) { offset = t; return; }
    stopSources();
    startSources(t);
  }

  var playBtn = document.getElementById("play");
  var playIcon = document.getElementById("play-icon");
  var busy = false;
  function toggle() {
    if (busy) return;
    if (!playing) {
      busy = true;
      playBtn.classList.add("loading");
      load().then(function () {
        if (ctx.state === "suspended") ctx.resume();
        playing = true;
        startSources(offset);
        render();
      }).catch(function () {
        document.getElementById("demo-error").hidden = false;
      }).then(function () {
        busy = false;
        playBtn.classList.remove("loading");
      });
      // Resume the context inside the click itself (Safari needs it).
      if (ctx && ctx.state === "suspended") ctx.resume();
    } else {
      offset = position();
      playing = false;
      stopSources();
      render();
    }
  }
  playBtn.addEventListener("click", toggle);

  function render() {
    playIcon.setAttribute("d", playing ? "M6 5h4v14H6zM14 5h4v14h-4z" : "M8 5v14l11-7z");
    updateLabels();
  }

  // ---------- Metronome (on the song's own beats) ----------
  var metroBtn = document.getElementById("metro");
  metroBtn.addEventListener("click", function () {
    metro = !metro;
    metroBtn.setAttribute("aria-checked", String(metro));
  });
  function click(t, accent) {
    var o = ctx.createOscillator(), g = ctx.createGain();
    o.frequency.value = accent ? 1760 : 1320;
    g.gain.setValueAtTime(0.0001, t);
    g.gain.exponentialRampToValueAtTime(accent ? 0.45 : 0.28, t + 0.002);
    g.gain.exponentialRampToValueAtTime(0.0001, t + 0.05);
    o.connect(g); g.connect(master); o.start(t); o.stop(t + 0.07);
  }
  // Schedules clicks a little ahead; restarts when the position jumps.
  function scheduleClicks(reset) {
    clearInterval(clickTimer);
    if (!meta) return;
    var beats = meta.beats, dur = meta.duration;
    var songT = position();
    nextBeat = 0;
    while (nextBeat < beats.length && beats[nextBeat] < songT) nextBeat++;
    var loopBase = startedAt - offset; // context time when the excerpt position 0 played (first pass)
    var pass = 0;
    clickTimer = setInterval(function () {
      if (!playing) return;
      var horizon = ctx.currentTime + 0.15;
      for (;;) {
        if (nextBeat >= beats.length) { nextBeat = 0; pass++; }
        var t = loopBase + pass * dur + beats[nextBeat];
        if (t > horizon) break;
        if (metro && t > ctx.currentTime - 0.01) click(t, nextBeat % 4 === 0);
        nextBeat++;
      }
    }, 30);
  }

  // ---------- Labels ----------
  function fmt(s) { s = Math.max(0, Math.floor(s)); return Math.floor(s / 60) + ":" + String(s % 60).padStart(2, "0"); }
  function updateLabels() {
    if (meta) document.getElementById("bpm").textContent = Math.round(meta.bpm) + " BPM";
    playBtn.setAttribute("aria-label", window.Site ? window.Site.t(playing ? "demo.pause" : "demo.play") : "Tocar");
    document.querySelectorAll("[data-lane]").forEach(function (el) {
      el.textContent = window.Site ? window.Site.t("lane." + el.getAttribute("data-lane")) : el.getAttribute("data-lane");
    });
  }
  window.Demo = { refresh: updateLabels };

  // ---------- Drawing ----------
  var dots = document.querySelectorAll(".beat-dots i");
  var timeEl = document.getElementById("time");
  function draw() {
    var pos = position();
    var frac = meta ? pos / meta.duration : 0;
    LANES.forEach(function (l) {
      var t = tracks[l.id], c = t.canvas;
      var w = c.clientWidth, h = c.clientHeight, dpr = window.devicePixelRatio || 1;
      if (!w) return;
      if (c.width !== Math.round(w * dpr)) { c.width = Math.round(w * dpr); c.height = Math.round(h * dpr); }
      var g = c.getContext("2d");
      g.setTransform(dpr, 0, 0, dpr, 0, 0);
      g.clearRect(0, 0, w, h);
      if (!t.peaks) return;
      var n = t.peaks.length, mid = h / 2, peak = 0;
      for (var k = 0; k < n; k++) peak = Math.max(peak, t.peaks[k]);
      var norm = Math.max(peak, 0.2);
      var bw = w / n;
      g.fillStyle = t.color;
      for (var i = 0; i < n; i++) {
        var v = t.peaks[i] / norm;
        var bh = Math.max(1, v * (h - 10));
        g.globalAlpha = i / n <= frac && (playing || frac > 0) ? 1 : 0.55;
        g.fillRect(i * bw, mid - bh / 2, Math.max(1, bw - 0.5), bh);
      }
      g.globalAlpha = 1;
      if (meta && (playing || frac > 0)) {
        g.fillStyle = "#ffffff";
        g.fillRect(Math.round(frac * w), 0, 2, h);
      }
    });
    if (meta) {
      if (timeEl) timeEl.textContent = fmt(pos) + " / " + fmt(meta.duration);
      var b = -1;
      if (playing) { for (var j = 0; j < meta.beats.length; j++) if (meta.beats[j] <= pos) b = j; }
      dots.forEach(function (d, i) {
        d.classList.toggle("on", b >= 0 && i === b % 4);
        d.classList.toggle("first", i === 0);
      });
    }
    requestAnimationFrame(draw);
  }
  requestAnimationFrame(draw);

  // Stop when the tab is hidden, so it never plays in the background.
  document.addEventListener("visibilitychange", function () { if (document.hidden && playing) toggle(); });
})();

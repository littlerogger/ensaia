/* Demo mixer: a 16-bar excerpt of a real song, separated by Ensaia into 5 tracks, plus a metronome track
   on the song's detected beats. Each track has mute, solo and a volume knob, like the app. All tracks
   start together in Web Audio. Click a waveform to jump there. */
(function () {
  "use strict";

  var LANES = [
    { id: "vocals", color: "#ed93b1" },
    { id: "drums", color: "#ef9f27" },
    { id: "bass", color: "#85b7eb" },
    { id: "guitar", color: "#5dcaa5" },
    { id: "keys", color: "#afa9ec" },
    { id: "metro", color: "#00d8e8", metro: true },
  ];
  var STEMS = LANES.filter(function (l) { return !l.metro; });
  // Next to this script, so pages in subfolders (/en, /es, /pt) find the audio too.
  var BASE = ((document.currentScript && document.currentScript.src) || location.href).replace(/[^/]*$/, "") + "audio/";
  var UNITY = 80; // knob value that plays at the original level

  var lanesEl = document.getElementById("lanes");
  if (!lanesEl) return;

  var ctx = null, master = null, meta = null, buffers = null, loading = null, metaPromise = null;
  var tracks = {};
  var playing = false, startedAt = 0, offset = 0, sources = [];
  var clickTimer = null, nextBeat = 0;
  var rafId = 0, resizeRaf = 0;

  // ---------- Lanes UI ----------
  LANES.forEach(function (l) {
    var lane = document.createElement("div");
    lane.className = "lane" + (l.metro ? " metro-lane" : "");
    lane.style.setProperty("--c", l.color);
    lane.innerHTML =
      '<div class="lane-head">' +
      '<span class="dot"></span><span class="name" data-lane="' + l.id + '"></span>' +
      '<div class="ctrls">' +
      '<button class="ms m" type="button" aria-pressed="false">M</button>' +
      '<button class="ms s" type="button" aria-pressed="false">S</button>' +
      '<div class="vknob" role="slider" tabindex="0" aria-valuemin="0" aria-valuemax="100">' +
      '<svg viewBox="0 0 36 36" aria-hidden="true"><circle class="trk" cx="18" cy="18" r="13"/>' +
      '<path class="val" d=""/><line class="tick" x1="18" y1="18" x2="18" y2="7"/></svg></div>' +
      "</div></div><canvas></canvas>";
    lanesEl.appendChild(lane);
    var t = {
      id: l.id, metro: !!l.metro, lane: lane, canvas: lane.querySelector("canvas"),
      muted: false, solo: false, vol: UNITY, color: l.color, peaks: null,
    };
    tracks[l.id] = t;
    lane.querySelector(".m").addEventListener("click", function () { t.muted = !t.muted; applyMix(); syncChips(); });
    lane.querySelector(".s").addEventListener("click", function () { t.solo = !t.solo; applyMix(); syncChips(); });
    setupKnob(t, lane.querySelector(".vknob"));
    t.canvas.addEventListener("click", function (e) {
      if (!meta) return;
      var r = t.canvas.getBoundingClientRect();
      if (!r.width) return;
      seek(((e.clientX - r.left) / r.width) * meta.duration);
    });
  });
  // The metronome starts off (muted), as in the app.
  tracks.metro.muted = true;

  // ---------- Volume knob: drag up/down, wheel, arrow keys; double-click resets ----------
  function arc(v) {
    // 270° sweep from 135° (bottom left) clockwise.
    var a0 = 135 * Math.PI / 180, a1 = a0 + (v / 100) * 270 * Math.PI / 180, r = 13;
    var x0 = 18 + r * Math.cos(a0), y0 = 18 + r * Math.sin(a0), x1 = 18 + r * Math.cos(a1), y1 = 18 + r * Math.sin(a1);
    var large = (a1 - a0) > Math.PI ? 1 : 0;
    return v <= 0 ? "" : "M" + x0.toFixed(2) + " " + y0.toFixed(2) + " A" + r + " " + r + " 0 " + large + " 1 " + x1.toFixed(2) + " " + y1.toFixed(2);
  }
  function drawKnob(t) {
    var k = t.knob;
    k.querySelector(".val").setAttribute("d", arc(t.vol));
    k.querySelector(".tick").setAttribute("transform", "rotate(" + (-135 + t.vol * 2.7) + " 18 18)");
    k.setAttribute("aria-valuenow", String(Math.round(t.vol)));
    k.setAttribute("aria-valuetext", Math.round(t.vol / UNITY * 100) + "%");
  }
  function setVol(t, v) {
    t.vol = Math.max(0, Math.min(100, v));
    drawKnob(t);
    applyMix();
    if (!playing) drawFrame();
  }
  function setupKnob(t, k) {
    t.knob = k;
    drawKnob(t);
    var startY = 0, startV = 0, dragging = false;
    k.addEventListener("pointerdown", function (e) {
      dragging = true; startY = e.clientY; startV = t.vol;
      k.setPointerCapture(e.pointerId);
      e.preventDefault();
    });
    k.addEventListener("pointermove", function (e) {
      if (dragging) setVol(t, startV + (startY - e.clientY) * 0.6);
    });
    k.addEventListener("pointerup", function () { dragging = false; });
    k.addEventListener("pointercancel", function () { dragging = false; });
    k.addEventListener("wheel", function (e) { e.preventDefault(); setVol(t, t.vol - Math.sign(e.deltaY) * 4); }, { passive: false });
    k.addEventListener("dblclick", function () { setVol(t, UNITY); });
    k.addEventListener("keydown", function (e) {
      if (e.key === "ArrowUp" || e.key === "ArrowRight") { setVol(t, t.vol + 4); e.preventDefault(); }
      if (e.key === "ArrowDown" || e.key === "ArrowLeft") { setVol(t, t.vol - 4); e.preventDefault(); }
      if (e.key === "Home") { setVol(t, 0); e.preventDefault(); }
      if (e.key === "End") { setVol(t, 100); e.preventDefault(); }
    });
  }

  // ---------- Mute / solo ----------
  function audible(t) {
    var anySolo = LANES.some(function (l) { return tracks[l.id].solo; });
    return !t.muted && (!anySolo || t.solo);
  }
  function applyMix() {
    LANES.forEach(function (l) {
      var t = tracks[l.id], on = audible(t);
      t.lane.classList.toggle("muted", !on);
      t.lane.querySelector(".m").setAttribute("aria-pressed", String(t.muted));
      t.lane.querySelector(".s").setAttribute("aria-pressed", String(t.solo));
      if (t.gain && ctx) t.gain.gain.setTargetAtTime(on ? Math.pow(t.vol / UNITY, 2) : 0, ctx.currentTime, 0.02);
    });
  }

  var chips = document.querySelectorAll("[data-mode]");
  chips.forEach(function (c) {
    c.addEventListener("click", function () {
      var mode = c.getAttribute("data-mode");
      STEMS.forEach(function (l) { tracks[l.id].muted = l.id === mode; tracks[l.id].solo = false; });
      tracks.metro.solo = false;
      applyMix();
      syncChips();
      if (!playing) toggle();
    });
  });
  function syncChips() {
    var anySolo = LANES.some(function (l) { return tracks[l.id].solo; });
    var muted = STEMS.filter(function (l) { return tracks[l.id].muted; }).map(function (l) { return l.id; });
    var mode = anySolo ? "" : (muted.length === 0 ? "none" : muted.length === 1 ? muted[0] : "");
    chips.forEach(function (c) { c.setAttribute("aria-pressed", String(c.getAttribute("data-mode") === mode)); });
  }
  applyMix();

  // ---------- Loading ----------
  function ensureMeta() {
    if (meta) return Promise.resolve(meta);
    if (metaPromise) return metaPromise;
    metaPromise = fetch(BASE + "demo.json")
      .then(function (r) { if (!r.ok) throw new Error(r.status); return r.json(); })
      .then(function (m) {
        meta = m;
        STEMS.forEach(function (l) { tracks[l.id].peaks = m.peaks[l.id]; });
        updateLabels();
        drawFrame();
        return m;
      })
      .catch(function (err) {
        metaPromise = null;
        throw err;
      });
    return metaPromise;
  }
  // Fetch waveforms early so the lanes are drawn before anyone presses play.
  ensureMeta().catch(function () { /* lanes stay empty; retry happens cleanly on play */ });

  function resetAudioContext() {
    if (ctx) {
      try { ctx.close(); } catch (e) { /* ignore */ }
      ctx = null;
    }
    master = null;
    buffers = null;
    LANES.forEach(function (l) { tracks[l.id].gain = null; });
  }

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
      t.gain.connect(master);
    });
    applyMix();
    loading = Promise.all([
      ensureMeta(),
      Promise.all(STEMS.map(function (l) {
        return fetch(BASE + l.id + ".m4a")
          .then(function (r) { if (!r.ok) throw new Error(r.status); return r.arrayBuffer(); })
          .then(function (data) {
            return new Promise(function (ok, fail) { ctx.decodeAudioData(data, ok, fail); });
          });
      })),
    ]).then(function (res) {
      var list = res[1];
      buffers = {};
      STEMS.forEach(function (l, i) { buffers[l.id] = list[i]; });
    }).catch(function (err) {
      loading = null;
      resetAudioContext();
      throw err;
    });
    return loading;
  }

  // ---------- Playback ----------
  function position() {
    if (!meta) return 0;
    var p = playing && ctx ? offset + Math.max(0, ctx.currentTime - startedAt) : offset;
    return ((p % meta.duration) + meta.duration) % meta.duration;
  }

  function startSources(at) {
    var when = ctx.currentTime + 0.05;
    sources = STEMS.map(function (l) {
      var s = ctx.createBufferSource();
      s.buffer = buffers[l.id];
      s.loop = true;
      s.connect(tracks[l.id].gain);
      s.start(when, at);
      return s;
    });
    startedAt = when;
    offset = at;
    scheduleClicks();
  }
  function stopSources() {
    sources.forEach(function (s) { try { s.stop(); } catch (e) { /* already stopped */ } });
    sources = [];
    clearInterval(clickTimer);
  }

  function seek(t) {
    var clamped = meta ? Math.max(0, Math.min(meta.duration - 0.001, t)) : Math.max(0, t);
    if (!playing) {
      offset = clamped;
      drawFrame();
      return;
    }
    stopSources();
    startSources(clamped);
    drawFrame();
  }

  var playBtn = document.getElementById("play");
  var playIcon = document.getElementById("play-icon");
  var errorEl = document.getElementById("demo-error");
  var busy = false;
  function toggle() {
    if (busy) return;
    if (!playing) {
      busy = true;
      if (errorEl) errorEl.hidden = true;
      playBtn.classList.add("loading");
      load().then(function () {
        if (ctx.state === "suspended") ctx.resume();
        playing = true;
        startSources(offset);
        render();
        startLoop();
      }).catch(function () {
        if (errorEl) errorEl.hidden = false;
      }).then(function () {
        busy = false;
        playBtn.classList.remove("loading");
      });
      // Resume the context inside the click itself (Safari needs it).
      if (ctx && ctx.state === "suspended") ctx.resume();
    } else {
      offset = position();
      playing = false;
      stopLoop();
      stopSources();
      render();
    }
  }
  playBtn.addEventListener("click", toggle);

  function render() {
    playIcon.setAttribute("d", playing ? "M6 5h4v14H6zM14 5h4v14h-4z" : "M8 5v14l11-7z");
    updateLabels();
    drawFrame();
  }

  // ---------- Metronome track (on the song's own beats) ----------
  function click(t, accent) {
    var o = ctx.createOscillator(), g = ctx.createGain();
    o.frequency.value = accent ? 1760 : 1320;
    g.gain.setValueAtTime(0.0001, t);
    g.gain.exponentialRampToValueAtTime(accent ? 0.5 : 0.32, t + 0.002);
    g.gain.exponentialRampToValueAtTime(0.0001, t + 0.05);
    o.connect(g); g.connect(tracks.metro.gain); o.start(t); o.stop(t + 0.07);
  }
  // Clicks are always scheduled; the metronome track's gain decides whether they are heard.
  function scheduleClicks() {
    clearInterval(clickTimer);
    if (!meta) return;
    var beats = meta.beats, dur = meta.duration;
    // Where playback starts (not position(): the sources start a few ms ahead, and position() would
    // wrap a slightly negative time to the end of the excerpt and skip the whole first pass).
    var songT = offset;
    nextBeat = 0;
    while (nextBeat < beats.length && beats[nextBeat] < songT) nextBeat++;
    var loopBase = startedAt - offset; // context time when position 0 of the first pass plays
    var pass = 0;
    clickTimer = setInterval(function () {
      if (!playing) return;
      var horizon = ctx.currentTime + 0.15;
      for (;;) {
        if (nextBeat >= beats.length) { nextBeat = 0; pass++; }
        var t = loopBase + pass * dur + beats[nextBeat];
        if (t > horizon) break;
        if (t > ctx.currentTime - 0.01) click(t, nextBeat % 4 === 0);
        nextBeat++;
      }
    }, 30);
  }

  // ---------- Labels ----------
  function fmt(s) { s = Math.max(0, Math.floor(s)); return Math.floor(s / 60) + ":" + String(s % 60).padStart(2, "0"); }
  function updateLabels() {
    if (meta) document.getElementById("bpm").textContent = Math.round(meta.bpm) + " BPM";
    var T = window.Site ? window.Site.t : function (k) { return k; };
    playBtn.setAttribute("aria-label", T(playing ? "demo.pause" : "demo.play"));
    document.querySelectorAll("[data-lane]").forEach(function (el) {
      var id = el.getAttribute("data-lane");
      el.textContent = T("lane." + id);
      var lane = tracks[id].lane;
      lane.querySelector(".m").setAttribute("aria-label", T("demo.mute") + " · " + el.textContent);
      lane.querySelector(".s").setAttribute("aria-label", T("demo.solo") + " · " + el.textContent);
      lane.querySelector(".vknob").setAttribute("aria-label", T("demo.volume") + " · " + el.textContent);
    });
  }
  window.Demo = { refresh: updateLabels };

  // ---------- Drawing (on-demand when idle; continuous only while playing) ----------
  var dots = document.querySelectorAll(".beat-dots i");
  var timeEl = document.getElementById("time");
  function drawFrame() {
    var pos = position();
    var frac = meta ? pos / meta.duration : 0;
    var started = playing || frac > 0;
    LANES.forEach(function (l) {
      var t = tracks[l.id], c = t.canvas;
      var w = c.clientWidth, h = c.clientHeight, dpr = window.devicePixelRatio || 1;
      if (!w) return;
      if (c.width !== Math.round(w * dpr)) { c.width = Math.round(w * dpr); c.height = Math.round(h * dpr); }
      var g = c.getContext("2d");
      g.setTransform(dpr, 0, 0, dpr, 0, 0);
      g.clearRect(0, 0, w, h);
      if (!meta) return;
      g.fillStyle = t.color;
      var mid = h / 2;
      if (t.metro) {
        // One tick per beat, taller on the first beat of each bar.
        meta.beats.forEach(function (b, i) {
          var x = (b / meta.duration) * w, bh = i % 4 === 0 ? h * 0.62 : h * 0.3;
          g.globalAlpha = started && b / meta.duration <= frac ? 1 : 0.5;
          g.fillRect(x, mid - bh / 2, 2, bh);
        });
      } else if (t.peaks) {
        var n = t.peaks.length, peak = 0;
        for (var k = 0; k < n; k++) peak = Math.max(peak, t.peaks[k]);
        var norm = Math.max(peak, 0.2), bw = w / n;
        // The knob also scales the drawn waveform, like the app's faders do visually.
        var scale = Math.min(1.25, t.vol / UNITY);
        for (var i = 0; i < n; i++) {
          var bh = Math.max(1, (t.peaks[i] / norm) * (h - 10) * scale);
          g.globalAlpha = started && i / n <= frac ? 1 : 0.55;
          g.fillRect(i * bw, mid - bh / 2, Math.max(1, bw - 0.5), bh);
        }
      }
      g.globalAlpha = 1;
      if (started) {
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
  }

  function loop() {
    drawFrame();
    rafId = playing ? requestAnimationFrame(loop) : 0;
  }
  function startLoop() {
    if (!rafId) rafId = requestAnimationFrame(loop);
  }
  function stopLoop() {
    if (rafId) { cancelAnimationFrame(rafId); rafId = 0; }
  }

  window.addEventListener("resize", function () {
    if (resizeRaf) return;
    resizeRaf = requestAnimationFrame(function () {
      resizeRaf = 0;
      if (!playing) drawFrame();
    });
  }, { passive: true });
  drawFrame();

  // Stop when the tab is hidden, so it never plays in the background.
  document.addEventListener("visibilitychange", function () { if (document.hidden && playing) toggle(); });
})();

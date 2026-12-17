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
  var clickTimer = null, schedReal = 0;
  // Speed and key: [rendered] holds the stems as currently heard; [rate] is the speed they were rendered at.
  var rendered = null, rate = 1, wantSpeed = 1, wantSemis = 0, wantKey = "1|0", renderTimer = 0;
  // Loop: a region in song seconds (snapped to beats) and whether it repeats.
  var region = null, looping = false;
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
    setupDrag(t.canvas);
  });
  // ---------- Waveforms: a click jumps there, a drag marks a region to repeat ----------
  function setupDrag(c) {
    var x0 = 0, t0 = 0, drag = false, down = false;
    function at(e) {
      var r = c.getBoundingClientRect();
      return Math.max(0, Math.min(1, (e.clientX - r.left) / r.width)) * meta.duration;
    }
    c.addEventListener("pointerdown", function (e) {
      if (!meta || e.button > 0) return;
      down = true; drag = false; x0 = e.clientX; t0 = at(e);
      c.setPointerCapture(e.pointerId);
    });
    c.addEventListener("pointermove", function (e) {
      if (!down) return;
      if (!drag && Math.abs(e.clientX - x0) > 6) drag = true;
      if (drag) { region = snap(t0, at(e)); looping = true; syncLoop(); drawFrame(); }
    });
    c.addEventListener("pointerup", function (e) {
      if (!down) return;
      down = false;
      if (drag) setLoop(snap(t0, at(e)), true);
      else {
        var t = at(e);
        // A jump outside the repeated region stops repeating, so the jump is heard.
        if (looping && region && (t < region.a || t >= region.b)) { looping = false; syncLoop(); }
        seek(t);
      }
    });
    c.addEventListener("pointercancel", function () { down = false; });
  }
  /** The region between two times, widened to whole beats (at least one). */
  function snap(t1, t2) {
    var b = meta.beats, lo = Math.min(t1, t2), hi = Math.max(t1, t2), a = 0, e = meta.duration;
    for (var i = 0; i < b.length; i++) if (b[i] <= lo) a = b[i];
    for (var j = b.length - 1; j >= 0; j--) if (b[j] >= hi) e = b[j];
    if (e - a < 0.2) {
      var k = b.indexOf(a);
      e = k >= 0 && k + 1 < b.length ? b[k + 1] : meta.duration;
    }
    return { a: a, b: e };
  }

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
    rendered = null;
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
      rendered = null;
    }).catch(function (err) {
      loading = null;
      resetAudioContext();
      throw err;
    });
    return loading;
  }

  // ---------- Playback ----------
  // Song time runs [rate] times faster than real time. With a region repeating, the sources loop
  // between its ends; otherwise they loop over the whole excerpt.
  function songAt(real) {
    var p = offset + Math.max(0, real - startedAt) * rate, d = meta.duration;
    if (looping && region && p >= region.b) return region.a + ((p - region.a) % (region.b - region.a));
    return ((p % d) + d) % d;
  }
  function position() {
    if (!meta) return 0;
    return playing && ctx ? songAt(ctx.currentTime) : offset;
  }

  function startSources(at) {
    if (looping && region && (at < region.a || at >= region.b)) at = region.a;
    var when = ctx.currentTime + 0.05;
    sources = STEMS.map(function (l) {
      var s = ctx.createBufferSource();
      s.buffer = rendered[l.id];
      s.loop = true;
      if (looping && region) { s.loopStart = region.a / rate; s.loopEnd = region.b / rate; }
      s.connect(tracks[l.id].gain);
      s.start(when, at / rate);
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
  /** Starts again from where it is, after the region changed. */
  function restart() {
    if (!playing) return;
    var p = position();
    stopSources();
    startSources(p);
    drawFrame();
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

  // ---------- Speed and key (rendered ahead with Stretch, then swapped in) ----------
  function renderNow() {
    if (!buffers) return;
    var key = wantSpeed + "|" + wantSemis;
    if (rendered && key === wantKey) return;
    var ids = STEMS.map(function (l) { return l.id; });
    var len = Math.min.apply(null, ids.map(function (id) { return buffers[id].length; }));
    var input = ids.map(function (id) {
      var b = buffers[id], ch = [];
      for (var c = 0; c < Math.max(2, b.numberOfChannels); c++) ch.push(b.getChannelData(Math.min(c, b.numberOfChannels - 1)).subarray(0, len));
      return ch;
    });
    var out = window.Stretch.render(input, wantSpeed, wantSemis);
    var next = {};
    ids.forEach(function (id, i) {
      var chans = out[i], ab = ctx.createBuffer(chans.length, chans[0].length, ctx.sampleRate);
      chans.forEach(function (c, k) { ab.copyToChannel(c, k); });
      next[id] = ab;
    });
    var p = position(), was = playing && sources.length;
    if (was) stopSources();
    rendered = next;
    rate = wantSpeed;
    wantKey = key;
    if (was) startSources(p);
    updateLabels();
  }
  function scheduleRender() {
    clearTimeout(renderTimer);
    if (!buffers) return;
    if (toolsEl) toolsEl.classList.add("busy");
    renderTimer = setTimeout(function () {
      try { renderNow(); } finally { if (toolsEl) toolsEl.classList.remove("busy"); }
    }, 140);
  }

  var toolsEl = document.getElementById("demo-tools");
  var speedEl = document.getElementById("speed-val"), keyEl = document.getElementById("key-val");
  var loopBtn = document.getElementById("loop-btn");
  function stepper(id, fn) {
    var el = document.getElementById(id);
    if (el) el.addEventListener("click", fn);
  }
  stepper("speed-down", function () { setSpeed(wantSpeed - 0.05); });
  stepper("speed-up", function () { setSpeed(wantSpeed + 0.05); });
  stepper("speed-val", function () { setSpeed(1); });
  stepper("key-down", function () { setKey(wantSemis - 1); });
  stepper("key-up", function () { setKey(wantSemis + 1); });
  stepper("key-val", function () { setKey(0); });
  function setSpeed(v) {
    v = Math.round(Math.max(0.5, Math.min(1.25, v)) * 20) / 20;
    if (v === wantSpeed) return;
    wantSpeed = v; syncTools(); scheduleRender();
  }
  function setKey(k) {
    k = Math.max(-6, Math.min(6, k));
    if (k === wantSemis) return;
    wantSemis = k; syncTools(); scheduleRender();
  }
  function syncTools() {
    if (speedEl) { speedEl.textContent = Math.round(wantSpeed * 100) + "%"; speedEl.classList.toggle("changed", wantSpeed !== 1); }
    if (keyEl) { keyEl.textContent = (wantSemis > 0 ? "+" : "") + wantSemis; keyEl.classList.toggle("changed", wantSemis !== 0); }
  }

  // ---------- Repeat a region ----------
  function setLoop(r, on) {
    region = r;
    looping = on && !!r;
    syncLoop();
    if (playing) {
      var p = position();
      if (looping && (p < region.a || p >= region.b)) seek(region.a);
      else restart();
    } else if (looping && (offset < region.a || offset >= region.b)) {
      offset = region.a;
    }
    drawFrame();
  }
  function syncLoop() {
    if (loopBtn) loopBtn.setAttribute("aria-pressed", String(looping));
  }
  if (loopBtn) loopBtn.addEventListener("click", function () {
    if (!meta) return;
    if (looping) { setLoop(region, false); return; }
    if (region) { setLoop(region, true); return; }
    // No region yet: four bars from the bar being played.
    var b = meta.beats, p = position(), i = 0;
    for (var k = 0; k < b.length; k++) if (b[k] <= p + 0.05) i = k;
    i -= i % 4;
    setLoop({ a: b[i], b: i + 16 < b.length ? b[i + 16] : meta.duration }, true);
  });
  syncTools();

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
        renderNow();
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
  // Clicks are always scheduled; the metronome track's gain decides whether they are heard. Each tick
  // schedules the beats that fall in the next 150 ms of real time, following the speed and any loop.
  function scheduleClicks() {
    clearInterval(clickTimer);
    if (!meta) return;
    schedReal = startedAt;
    var p0 = offset;
    function tick() {
      if (!playing) return;
      var horizon = ctx.currentTime + 0.15, r = schedReal, p = p0, beats = meta.beats;
      while (r < horizon - 1e-6) {
        var end = looping && region && p < region.b ? region.b : meta.duration;
        var segReal = (end - p) / rate, take = Math.min(horizon - r, segReal), q = p + take * rate;
        for (var i = 0; i < beats.length; i++) {
          if (beats[i] >= p && beats[i] < q) {
            var t = r + (beats[i] - p) / rate;
            if (t > ctx.currentTime - 0.01) click(t, i % 4 === 0);
          }
        }
        r += take;
        p = take >= segReal - 1e-9 ? (end === meta.duration ? 0 : region.a) : q;
      }
      schedReal = r;
      p0 = p;
    }
    tick();
    clickTimer = setInterval(tick, 30);
  }

  // ---------- Labels ----------
  function fmt(s) { s = Math.max(0, Math.floor(s)); return Math.floor(s / 60) + ":" + String(s % 60).padStart(2, "0"); }
  function updateLabels() {
    if (meta) document.getElementById("bpm").textContent = Math.round(meta.bpm * rate) + " BPM";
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
      if (region) {
        var ra = (region.a / meta.duration) * w, rb = (region.b / meta.duration) * w;
        g.fillStyle = looping ? "rgba(0,216,232,0.14)" : "rgba(255,255,255,0.05)";
        g.fillRect(ra, 0, rb - ra, h);
        g.fillStyle = looping ? "#00d8e8" : "rgba(255,255,255,0.25)";
        g.fillRect(ra, 0, 1.5, h);
        g.fillRect(rb - 1.5, 0, 1.5, h);
      }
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

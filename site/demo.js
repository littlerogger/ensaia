/* Demo mixer: a 4-bar band (Am F C G) synthesized with Web Audio, one gain per instrument so each
   can be muted, plus speed, key and a metronome. Lanes draw the live level of each instrument. */
(function () {
  "use strict";

  var LANES = [
    { id: "vocals", color: "#ed93b1" },
    { id: "drums", color: "#ef9f27" },
    { id: "bass", color: "#85b7eb" },
    { id: "guitar", color: "#5dcaa5" },
    { id: "keys", color: "#afa9ec" },
  ];
  var BASE_BPM = 96;
  var STEPS = 64; // 4 bars of 16th notes
  var CHORDS = [[57, 60, 64], [53, 57, 60], [48, 52, 55], [55, 59, 62]]; // Am F C G (midi)
  var ROOTS = [45, 41, 48, 43];
  // Melody: [step, midi, length in 16ths]
  var MELODY = [
    [0, 76, 4], [4, 74, 2], [6, 72, 2], [8, 74, 4], [12, 76, 4],
    [16, 72, 6], [22, 69, 2], [24, 72, 4], [28, 74, 4],
    [32, 76, 4], [36, 79, 4], [40, 76, 4], [44, 74, 2], [46, 72, 2],
    [48, 74, 8], [56, 71, 6],
  ];
  var KEYS_PT = ["Lá", "Si♭", "Si", "Dó", "Dó♯", "Ré", "Mi♭", "Mi", "Fá", "Fá♯", "Sol", "Sol♯"];
  var KEYS_EN = ["A", "B♭", "B", "C", "C♯", "D", "E♭", "E", "F", "F♯", "G", "G♯"];

  var ctx = null, master = null, noise = null;
  var tracks = {}; // id -> { gain, analyser, data, muted, history }
  var playing = false, step = 0, nextTime = 0, timer = null;
  var speed = 1, semis = 0, metro = false;
  var beatQueue = []; // [time, beatIndex] for the dots

  var lanesEl = document.getElementById("lanes");
  if (!lanesEl) return;

  // ---------- Lanes UI ----------
  LANES.forEach(function (l, i) {
    var lane = document.createElement("div");
    lane.className = "lane";
    lane.style.setProperty("--c", l.color);
    lane.innerHTML =
      '<div class="lane-head"><span class="dot"></span><span class="name" data-lane="' + l.id + '"></span>' +
      '<button class="mute" type="button" aria-pressed="false">M</button></div><canvas></canvas>';
    lanesEl.appendChild(lane);
    var hist = [];
    // A resting waveform so the lanes are not empty before play.
    var seed = (i + 1) * 9301;
    for (var k = 0; k < 420; k++) {
      seed = (seed * 9301 + 49297) % 233280;
      var r = seed / 233280;
      var shape = l.id === "drums" ? (k % 8 < 2 ? 0.9 : 0.35) : l.id === "vocals" ? (k % 40 < 28 ? 0.6 : 0.05) : 0.5;
      hist.push(Math.max(0.04, shape * (0.55 + 0.45 * r)));
    }
    tracks[l.id] = { lane: lane, canvas: lane.querySelector("canvas"), muted: false, history: hist, color: l.color };
    lane.querySelector(".mute").addEventListener("click", function () {
      setMuted(l.id, !tracks[l.id].muted);
      syncChips();
    });
  });

  function setMuted(id, m) {
    var t = tracks[id];
    t.muted = m;
    t.lane.classList.toggle("muted", m);
    t.lane.querySelector(".mute").setAttribute("aria-pressed", String(m));
    if (t.gain) t.gain.gain.setTargetAtTime(m ? 0 : 1, ctx.currentTime, 0.03);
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

  // ---------- Audio ----------
  function init() {
    var AC = window.AudioContext || window.webkitAudioContext;
    ctx = new AC();
    master = ctx.createGain();
    master.gain.value = 0.8;
    var comp = ctx.createDynamicsCompressor();
    master.connect(comp);
    comp.connect(ctx.destination);
    LANES.forEach(function (l) {
      var t = tracks[l.id];
      t.gain = ctx.createGain();
      t.gain.gain.value = t.muted ? 0 : 1;
      t.analyser = ctx.createAnalyser();
      t.analyser.fftSize = 512;
      t.data = new Float32Array(t.analyser.fftSize);
      // Analyse before the mute, so a muted lane still shows its (dimmed) part.
      t.input = ctx.createGain();
      t.input.connect(t.analyser);
      t.input.connect(t.gain);
      t.gain.connect(master);
    });
    var len = ctx.sampleRate;
    noise = ctx.createBuffer(1, len, ctx.sampleRate);
    var d = noise.getChannelData(0);
    for (var i = 0; i < len; i++) d[i] = Math.random() * 2 - 1;
  }

  function hz(midi) { return 440 * Math.pow(2, (midi + semis - 69) / 12); }
  function stepDur() { return 60 / (BASE_BPM * speed) / 4; }

  function env(g, t, a, peak, dec) {
    g.gain.setValueAtTime(0.0001, t);
    g.gain.exponentialRampToValueAtTime(peak, t + a);
    g.gain.exponentialRampToValueAtTime(0.0001, t + a + dec);
  }

  function kick(t) {
    var o = ctx.createOscillator(), g = ctx.createGain();
    o.frequency.setValueAtTime(140, t);
    o.frequency.exponentialRampToValueAtTime(42, t + 0.12);
    env(g, t, 0.003, 1.0, 0.28);
    o.connect(g); g.connect(tracks.drums.input);
    o.start(t); o.stop(t + 0.32);
  }
  function snare(t) {
    var n = ctx.createBufferSource(); n.buffer = noise;
    var f = ctx.createBiquadFilter(); f.type = "bandpass"; f.frequency.value = 1900; f.Q.value = 0.8;
    var g = ctx.createGain(); env(g, t, 0.002, 0.55, 0.17);
    n.connect(f); f.connect(g); g.connect(tracks.drums.input);
    n.start(t); n.stop(t + 0.2);
    var o = ctx.createOscillator(), g2 = ctx.createGain();
    o.frequency.setValueAtTime(220, t); env(g2, t, 0.002, 0.35, 0.08);
    o.connect(g2); g2.connect(tracks.drums.input); o.start(t); o.stop(t + 0.1);
  }
  function hat(t, open) {
    var n = ctx.createBufferSource(); n.buffer = noise;
    var f = ctx.createBiquadFilter(); f.type = "highpass"; f.frequency.value = 7500;
    var g = ctx.createGain(); env(g, t, 0.001, open ? 0.22 : 0.14, open ? 0.16 : 0.04);
    n.connect(f); f.connect(g); g.connect(tracks.drums.input);
    n.start(t); n.stop(t + 0.2);
  }
  function bass(t, midi, dur) {
    var o = ctx.createOscillator(); o.type = "sawtooth"; o.frequency.value = hz(midi);
    var f = ctx.createBiquadFilter(); f.type = "lowpass"; f.Q.value = 4;
    f.frequency.setValueAtTime(900, t); f.frequency.exponentialRampToValueAtTime(220, t + dur);
    var g = ctx.createGain(); env(g, t, 0.006, 0.42, dur * 0.95);
    o.connect(f); f.connect(g); g.connect(tracks.bass.input);
    o.start(t); o.stop(t + dur + 0.05);
  }
  function guitar(t, midi) {
    // Two detuned saws through a fast-closing filter: a plucked, overdriven-ish note.
    var g = ctx.createGain(); env(g, t, 0.004, 0.16, 0.32);
    var f = ctx.createBiquadFilter(); f.type = "lowpass"; f.Q.value = 6;
    f.frequency.setValueAtTime(3800, t); f.frequency.exponentialRampToValueAtTime(700, t + 0.3);
    [-6, 6].forEach(function (cents) {
      var o = ctx.createOscillator(); o.type = "sawtooth"; o.frequency.value = hz(midi); o.detune.value = cents;
      o.connect(f); o.start(t); o.stop(t + 0.4);
    });
    f.connect(g); g.connect(tracks.guitar.input);
  }
  function pad(t, notes, dur) {
    notes.forEach(function (m) {
      var o = ctx.createOscillator(); o.type = "triangle"; o.frequency.value = hz(m + 12);
      var g = ctx.createGain();
      g.gain.setValueAtTime(0.0001, t);
      g.gain.exponentialRampToValueAtTime(0.09, t + 0.08);
      g.gain.setTargetAtTime(0.0001, t + dur * 0.85, 0.12);
      o.connect(g); g.connect(tracks.keys.input);
      o.start(t); o.stop(t + dur + 0.6);
    });
  }
  function voice(t, midi, dur) {
    var o = ctx.createOscillator(); o.type = "sawtooth"; o.frequency.value = hz(midi);
    var vib = ctx.createOscillator(); vib.frequency.value = 5.5;
    var vg = ctx.createGain(); vg.gain.setValueAtTime(0, t); vg.gain.linearRampToValueAtTime(hz(midi) * 0.012, t + Math.min(dur, 0.4));
    vib.connect(vg); vg.connect(o.frequency);
    // Two formant filters give an "ah" vowel.
    var f1 = ctx.createBiquadFilter(); f1.type = "bandpass"; f1.frequency.value = 800; f1.Q.value = 5;
    var f2 = ctx.createBiquadFilter(); f2.type = "bandpass"; f2.frequency.value = 1200; f2.Q.value = 6;
    var g = ctx.createGain();
    g.gain.setValueAtTime(0.0001, t);
    g.gain.exponentialRampToValueAtTime(0.9, t + 0.05);
    g.gain.setTargetAtTime(0.0001, t + dur * 0.9, 0.06);
    o.connect(f1); o.connect(f2); f1.connect(g); f2.connect(g); g.connect(tracks.vocals.input);
    o.start(t); vib.start(t); o.stop(t + dur + 0.4); vib.stop(t + dur + 0.4);
  }
  function click(t, accent) {
    var o = ctx.createOscillator(); o.frequency.value = accent ? 1760 : 1320;
    var g = ctx.createGain(); env(g, t, 0.001, accent ? 0.5 : 0.3, 0.05);
    o.connect(g); g.connect(master); o.start(t); o.stop(t + 0.08);
  }

  function schedule(s, t) {
    var bar = Math.floor(s / 16), pos = s % 16, sd = stepDur();
    // Drums
    if (pos === 0 || pos === 8 || pos === 10) kick(t);
    if (pos === 4 || pos === 12) snare(t);
    if (pos % 2 === 0) hat(t, pos === 14);
    // Bass: eighths on the root, a fifth to lead into the next bar
    if (pos % 2 === 0) bass(t, pos === 14 ? ROOTS[bar] + 7 : ROOTS[bar], sd * 1.8);
    // Guitar: chord tones as eighth-note arpeggio
    if (pos % 2 === 0) {
      var ch = CHORDS[bar], order = [0, 1, 2, 1];
      guitar(t, ch[order[(pos / 2) % 4]] - 12 + (pos >= 8 ? 12 : 0));
    }
    // Keys: one chord per bar
    if (pos === 0) pad(t, CHORDS[bar], sd * 16);
    // Vocals
    MELODY.forEach(function (n) { if (n[0] === s) voice(t, n[1], n[2] * sd); });
    // Beats
    if (pos % 4 === 0) {
      if (metro) click(t, pos === 0);
      beatQueue.push([t, pos / 4]);
    }
  }

  function tick() {
    while (nextTime < ctx.currentTime + 0.12) {
      schedule(step, nextTime);
      nextTime += stepDur();
      step = (step + 1) % STEPS;
    }
  }

  var playBtn = document.getElementById("play");
  var playIcon = document.getElementById("play-icon");
  function toggle() {
    if (!ctx) init();
    if (ctx.state === "suspended") ctx.resume();
    playing = !playing;
    if (playing) {
      step = 0;
      nextTime = ctx.currentTime + 0.06;
      beatQueue = [];
      timer = setInterval(tick, 25);
      tick();
    } else {
      clearInterval(timer);
      master.gain.setTargetAtTime(0, ctx.currentTime, 0.02);
      setTimeout(function () { if (!playing) master.gain.setValueAtTime(0.8, ctx.currentTime); }, 150);
    }
    playIcon.setAttribute("d", playing ? "M6 5h4v14H6zM14 5h4v14h-4z" : "M8 5v14l11-7z");
    updateLabels();
  }
  playBtn.addEventListener("click", toggle);

  // ---------- Controls ----------
  var speedIn = document.getElementById("speed"), pitchIn = document.getElementById("pitch");
  var metroBtn = document.getElementById("metro");
  speedIn.addEventListener("input", function () { speed = speedIn.value / 100; updateLabels(); });
  pitchIn.addEventListener("input", function () { semis = parseInt(pitchIn.value, 10); updateLabels(); });
  metroBtn.addEventListener("click", function () {
    metro = !metro;
    metroBtn.setAttribute("aria-checked", String(metro));
  });

  function updateLabels() {
    var en = window.Site && window.Site.lang === "en";
    document.getElementById("speed-v").textContent = Math.round(speed * 100) + "%";
    document.getElementById("pitch-v").textContent = semis > 0 ? "+" + semis : String(semis);
    document.getElementById("bpm").textContent = Math.round(BASE_BPM * speed) + " BPM";
    var names = en ? KEYS_EN : KEYS_PT;
    var k = names[((semis % 12) + 12) % 12];
    document.getElementById("key").textContent = en ? k + " minor" : k + " menor";
    playBtn.setAttribute("aria-label", window.Site ? window.Site.t(playing ? "demo.pause" : "demo.play") : "Tocar");
    document.querySelectorAll("[data-lane]").forEach(function (el) {
      el.textContent = window.Site ? window.Site.t("lane." + el.getAttribute("data-lane")) : el.getAttribute("data-lane");
    });
  }
  window.Demo = { refresh: updateLabels };

  // ---------- Drawing ----------
  var dots = document.querySelectorAll(".beat-dots i");
  function draw() {
    LANES.forEach(function (l) {
      var t = tracks[l.id], c = t.canvas;
      var w = c.clientWidth, h = c.clientHeight, dpr = window.devicePixelRatio || 1;
      if (c.width !== Math.round(w * dpr)) { c.width = Math.round(w * dpr); c.height = Math.round(h * dpr); }
      if (playing && t.analyser) {
        t.analyser.getFloatTimeDomainData(t.data);
        var sum = 0;
        for (var i = 0; i < t.data.length; i++) sum += t.data[i] * t.data[i];
        var lvl = Math.min(1, Math.sqrt(sum / t.data.length) * 4.5);
        t.history.push(Math.max(0.03, lvl));
        if (t.history.length > 420) t.history.shift();
      }
      var g = c.getContext("2d");
      g.setTransform(dpr, 0, 0, dpr, 0, 0);
      g.clearRect(0, 0, w, h);
      g.fillStyle = t.color;
      var bw = 3, gap = 1, n = Math.floor(w / (bw + gap)), mid = h / 2;
      for (var k = 0; k < n; k++) {
        var v = t.history[t.history.length - n + k];
        if (v === undefined) continue;
        var bh = Math.max(2, v * (h - 12));
        g.globalAlpha = 0.35 + 0.65 * (k / n);
        g.fillRect(k * (bw + gap), mid - bh / 2, bw, bh);
      }
      g.globalAlpha = 1;
    });
    if (ctx && playing) {
      while (beatQueue.length && beatQueue[0][0] <= ctx.currentTime) {
        var b = beatQueue.shift()[1];
        dots.forEach(function (d, i) { d.classList.toggle("on", i === b); d.classList.toggle("first", i === 0); });
      }
    } else {
      dots.forEach(function (d) { d.classList.remove("on"); });
    }
    requestAnimationFrame(draw);
  }
  requestAnimationFrame(draw);

  // Stop when the tab is hidden, so it never plays in the background.
  document.addEventListener("visibilitychange", function () { if (document.hidden && playing) toggle(); });
})();

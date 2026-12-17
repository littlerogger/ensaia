/* Separation in the browser: the same HT-Demucs model the Android app uses, run on the visitor's graphics
   card with ONNX Runtime Web (WebGPU). The song never leaves the computer. The model (93 MB) is downloaded
   once and kept in the browser's cache. Long songs are cut into 7.8 s pieces that overlap by a quarter and
   are crossfaded back together, as on the phone. */
(function () {
  "use strict";

  var root = document.getElementById("sep");
  if (!root) return;

  var ORT_VERSION = "1.31.1";
  var ORT_BASE = "https://cdn.jsdelivr.net/npm/onnxruntime-web@" + ORT_VERSION + "/dist/";
  var LOCAL = /^(localhost|127\.0\.0\.1)$/.test(location.hostname);
  var MODEL = {
    // Split in pieces under jsDelivr's 20 MB file limit; joined back in order.
    parts: LOCAL ? ["/model-local/htdemucs_web.onnx"] : [1, 2, 3, 4, 5].map(function (i) {
      return "https://cdn.jsdelivr.net/gh/littlerogger/ensaia-modelo@v1/htdemucs_web.onnx.part" + i;
    }),
    size: 92899516,
    cache: "ensaia-modelo-v1",
  };
  var RATE = 44100, N = 343980, OVERLAP = N / 4, STRIDE = N - OVERLAP;
  var MAX_SECONDS = 7 * 60;
  var MODEL_ORDER = ["drums", "bass", "other", "vocals"];
  var LANES = [
    { id: "vocals", color: "#ed93b1" },
    { id: "drums", color: "#ef9f27" },
    { id: "bass", color: "#85b7eb" },
    { id: "other", color: "#5dcaa5" },
  ];

  function T(k) { return window.Site ? window.Site.t(k) : k; }
  function fmtT(k, a, b) { return T(k).replace("%1", a).replace("%2", b); }
  function $(sel) { return root.querySelector(sel); }

  var drop = $(".sep-drop"), fileInput = $("#sep-file"), work = $(".sep-work"), stageEl = $(".sep-stage"),
    barEl = $(".sep-bar i"), cancelBtn = $(".sep-cancel"), result = $(".sep-result"), errEl = $(".sep-error"),
    noGpu = $(".sep-nogpu");

  var supported = !!navigator.gpu;
  if (!supported) { noGpu.hidden = false; drop.classList.add("off"); }

  var session = null, tables = null, busy = false, cancelled = false;
  var ctx = null, stems = null, songName = "";

  // ---------- Choosing a file ----------
  drop.addEventListener("click", function () { if (supported && !busy) fileInput.click(); });
  drop.addEventListener("keydown", function (e) { if ((e.key === "Enter" || e.key === " ") && supported && !busy) { e.preventDefault(); fileInput.click(); } });
  fileInput.addEventListener("change", function () { if (fileInput.files[0]) start(fileInput.files[0]); fileInput.value = ""; });
  ["dragenter", "dragover"].forEach(function (t) {
    drop.addEventListener(t, function (e) { e.preventDefault(); if (supported && !busy) drop.classList.add("over"); });
  });
  ["dragleave", "drop"].forEach(function (t) {
    drop.addEventListener(t, function (e) { e.preventDefault(); drop.classList.remove("over"); });
  });
  drop.addEventListener("drop", function (e) {
    var f = e.dataTransfer && e.dataTransfer.files[0];
    if (f && supported && !busy) start(f);
  });
  cancelBtn.addEventListener("click", function () { cancelled = true; stage(T("sep.cancelling")); });

  function stage(text, frac) {
    stageEl.textContent = text;
    if (frac !== undefined) barEl.style.width = Math.round(Math.max(0, Math.min(1, frac)) * 100) + "%";
  }
  function fail(text) {
    errEl.textContent = text;
    errEl.hidden = false;
  }

  function Cancelled() {}

  async function start(file) {
    busy = true; cancelled = false;
    errEl.hidden = true;
    stopPlayback();
    result.hidden = true;
    work.hidden = false;
    drop.classList.add("off");
    songName = file.name.replace(/\.[^.]+$/, "");
    try {
      stage(T("sep.reading"), 0);
      if (!ctx) ctx = new (window.AudioContext || window.webkitAudioContext)({ sampleRate: RATE });
      var input;
      try {
        input = await ctx.decodeAudioData(await file.arrayBuffer());
      } catch (e) {
        throw new Error(T("sep.badfile"));
      }
      if (input.duration > MAX_SECONDS) throw new Error(fmtT("sep.toolong", Math.round(MAX_SECONDS / 60)));
      await ensureModel();
      stems = await separate(input);
      showResult();
      if (window.va) window.va("event", { name: "separou", segundos: Math.round(input.duration) });
    } catch (e) {
      if (!(e instanceof Cancelled)) fail(e && e.message ? e.message : T("sep.failed"));
    } finally {
      busy = false;
      work.hidden = true;
      drop.classList.remove("off");
    }
  }

  // ---------- Model and runtime ----------
  function loadScript(src) {
    return new Promise(function (ok, bad) {
      var s = document.createElement("script");
      s.src = src; s.onload = ok; s.onerror = function () { bad(new Error(T("sep.neterror"))); };
      document.head.appendChild(s);
    });
  }

  async function modelBytes() {
    var cache = null;
    try { cache = await caches.open(MODEL.cache); } catch (e) { /* private mode: no cache */ }
    var key = MODEL.parts[MODEL.parts.length - 1];
    if (cache) {
      var hit = await cache.match(key);
      if (hit) return new Uint8Array(await hit.arrayBuffer());
    }
    var all = new Uint8Array(MODEL.size), got = 0;
    for (var i = 0; i < MODEL.parts.length; i++) {
      var r = await fetch(MODEL.parts[i]);
      if (!r.ok) throw new Error(T("sep.neterror"));
      var reader = r.body.getReader();
      for (;;) {
        if (cancelled) throw new Cancelled();
        var c = await reader.read();
        if (c.done) break;
        if (got + c.value.length > all.length) {
          var bigger = new Uint8Array(got + c.value.length);
          bigger.set(all.subarray(0, got));
          all = bigger;
        }
        all.set(c.value, got);
        got += c.value.length;
        stage(fmtT("sep.download", Math.round((got / MODEL.size) * 100), Math.round(MODEL.size / 1048576)), (got / MODEL.size) * 0.3);
      }
    }
    all = all.subarray(0, got);
    if (cache) {
      try { await cache.put(key, new Response(all)); } catch (e) { /* storage full: download again next time */ }
    }
    return all;
  }

  /** The STFT tables the model needs (kept out of the download because they are easy to compute). */
  function makeTables() {
    var F = 4096, K = 2049, n, k;
    var sc = new Float32Array(K * F), ss = new Float32Array(K * F), ic = new Float32Array(K * F), is = new Float32Array(K * F);
    var win = new Float64Array(F), cos = new Float64Array(F), sin = new Float64Array(F);
    for (n = 0; n < F; n++) {
      win[n] = 0.5 - 0.5 * Math.cos((2 * Math.PI * n) / F);
      cos[n] = Math.cos((2 * Math.PI * n) / F);
      sin[n] = Math.sin((2 * Math.PI * n) / F);
    }
    for (k = 0; k < K; k++) {
      var edge = k === 0 || k === K - 1 ? 1 / 64 : 1 / 32, row = k * F;
      for (n = 0; n < F; n++) {
        var a = (k * n) % F, c = cos[a] * win[n], s = -sin[a] * win[n];
        sc[row + n] = c / 64; ss[row + n] = s / 64; ic[row + n] = c * edge; is[row + n] = s * edge;
      }
    }
    var dims = [K, 1, F];
    return {
      stft_cos: new ort.Tensor("float32", sc, dims), stft_sin: new ort.Tensor("float32", ss, dims),
      istft_cos: new ort.Tensor("float32", ic, dims), istft_sin: new ort.Tensor("float32", is, dims),
    };
  }

  async function ensureModel() {
    if (session) return;
    stage(T("sep.runtime"), 0.01);
    if (!window.ort) await loadScript(ORT_BASE + "ort.webgpu.min.js");
    ort.env.wasm.wasmPaths = ORT_BASE;
    ort.env.wasm.numThreads = 1;
    var bytes = await modelBytes();
    if (cancelled) throw new Cancelled();
    stage(T("sep.preparing"), 0.32);
    await new Promise(function (r) { setTimeout(r, 30); });
    tables = makeTables();
    try {
      session = await ort.InferenceSession.create(bytes, { executionProviders: ["webgpu", "wasm"], graphOptimizationLevel: "all" });
    } catch (e) {
      tables = null;
      throw new Error(T("sep.gpufail"));
    }
  }

  // ---------- Separation ----------
  async function separate(input) {
    var len = input.length;
    var L = input.getChannelData(0), R = input.numberOfChannels > 1 ? input.getChannelData(1) : L;
    var out = {};
    MODEL_ORDER.forEach(function (id) { out[id] = ctx.createBuffer(2, len, RATE); });
    var chunks = Math.max(1, Math.ceil((len - OVERLAP) / STRIDE));
    var mix = new Float32Array(2 * N);
    var tails = MODEL_ORDER.map(function () { return new Float32Array(2 * OVERLAP); });
    var t0 = 0;
    for (var i = 0; i < chunks; i++) {
      if (cancelled) throw new Cancelled();
      var startAt = i * STRIDE, count = Math.min(N, len - startAt), last = i === chunks - 1;
      var peak = 0;
      for (var k = 0; k < N; k++) {
        var l = k < count ? L[startAt + k] : 0, r = k < count ? R[startAt + k] : 0;
        mix[k] = l; mix[N + k] = r;
        peak = Math.max(peak, Math.abs(l), Math.abs(r));
      }
      var data = null;
      if (peak > 1e-4) {
        if (i === 1) t0 = performance.now();
        var res = await session.run(Object.assign({ mix: new ort.Tensor("float32", mix, [1, 2, N]) }, tables));
        data = res[session.outputNames[0]].data;
      }
      var write = last ? count : Math.min(count, STRIDE);
      for (var s = 0; s < 4; s++) {
        var buf = out[MODEL_ORDER[s]], oL = buf.getChannelData(0), oR = buf.getChannelData(1), tail = tails[s];
        var base = s * 2 * N;
        for (var j = 0; j < write; j++) {
          var a = data ? data[base + j] : 0, b = data ? data[base + N + j] : 0;
          if (i > 0 && j < OVERLAP) {
            var f = j / OVERLAP;
            a = tail[j] * (1 - f) + a * f;
            b = tail[OVERLAP + j] * (1 - f) + b * f;
          }
          oL[startAt + j] = a; oR[startAt + j] = b;
        }
        if (!last) {
          for (var q = 0; q < OVERLAP; q++) {
            tail[q] = data ? data[base + STRIDE + q] : 0;
            tail[OVERLAP + q] = data ? data[base + N + STRIDE + q] : 0;
          }
        }
      }
      var text = fmtT("sep.progress", i + 1, chunks);
      if (i >= 2 && t0) {
        var left = Math.round(((performance.now() - t0) / (i - 0)) * (chunks - 1 - i) / 1000);
        if (left > 0) text += " · " + fmtT("sep.left", left);
      }
      stage(text, 0.35 + 0.65 * ((i + 1) / chunks));
    }
    return out;
  }

  // ---------- Result: a small mixer ----------
  var lanes = {}, playing = false, startedAt = 0, offset = 0, sources = [], raf = 0, master = null;
  var lanesEl = $(".sep-lanes"), playBtn = $(".sep-play"), playIcon = $(".sep-play path"), timeEl = $(".sep-time");

  LANES.forEach(function (l) {
    var lane = document.createElement("div");
    lane.className = "lane";
    lane.style.setProperty("--c", l.color);
    lane.innerHTML =
      '<div class="lane-head"><span class="dot"></span><span class="name" data-sep-lane="' + l.id + '"></span>' +
      '<div class="ctrls"><button class="ms m" type="button" aria-pressed="false">M</button>' +
      '<button class="ms s" type="button" aria-pressed="false">S</button>' +
      '<button class="ms dl" type="button"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M12 4v11M7 10l5 5 5-5M5 20h14"/></svg></button>' +
      "</div></div><canvas></canvas>";
    lanesEl.appendChild(lane);
    var t = { id: l.id, lane: lane, canvas: lane.querySelector("canvas"), color: l.color, muted: false, solo: false, gain: null, peaks: null };
    lanes[l.id] = t;
    lane.querySelector(".m").addEventListener("click", function () { t.muted = !t.muted; applyMix(); });
    lane.querySelector(".s").addEventListener("click", function () { t.solo = !t.solo; applyMix(); });
    // The WAV is made only when asked for (a 4-minute stem is about 40 MB).
    lane.querySelector(".dl").addEventListener("click", function () {
      if (!stems) return;
      var url = URL.createObjectURL(wav(stems[l.id])), a = document.createElement("a");
      a.href = url;
      a.download = songName + " - " + T("sep.lane." + l.id) + ".wav";
      document.body.appendChild(a);
      a.click();
      a.remove();
      setTimeout(function () { URL.revokeObjectURL(url); }, 60000);
    });
    t.canvas.addEventListener("click", function (e) {
      if (!stems) return;
      var r = t.canvas.getBoundingClientRect();
      seek(((e.clientX - r.left) / r.width) * duration());
    });
  });
  labels();

  function labels() {
    root.querySelectorAll("[data-sep-lane]").forEach(function (el) {
      var id = el.getAttribute("data-sep-lane"), lane = lanes[id].lane;
      el.textContent = T("sep.lane." + id);
      lane.querySelector(".m").setAttribute("aria-label", T("demo.mute") + " · " + el.textContent);
      lane.querySelector(".s").setAttribute("aria-label", T("demo.solo") + " · " + el.textContent);
      lane.querySelector(".dl").setAttribute("aria-label", T("sep.download1") + " · " + el.textContent);
      lane.querySelector(".dl").setAttribute("title", T("sep.download1"));
    });
    playBtn.setAttribute("aria-label", T(playing ? "demo.pause" : "demo.play"));
  }
  window.Separate = { refresh: labels, result: function () { return stems; } };

  function duration() { return stems ? stems.vocals.duration : 0; }
  function audible(t) {
    var anySolo = LANES.some(function (l) { return lanes[l.id].solo; });
    return !t.muted && (!anySolo || t.solo);
  }
  function applyMix() {
    LANES.forEach(function (l) {
      var t = lanes[l.id], on = audible(t);
      t.lane.classList.toggle("muted", !on);
      t.lane.querySelector(".m").setAttribute("aria-pressed", String(t.muted));
      t.lane.querySelector(".s").setAttribute("aria-pressed", String(t.solo));
      if (t.gain) t.gain.gain.setTargetAtTime(on ? 1 : 0, ctx.currentTime, 0.02);
    });
  }

  function showResult() {
    $(".sep-song").textContent = songName;
    if (!master) {
      master = ctx.createGain();
      master.gain.value = 0.9;
      master.connect(ctx.destination);
      LANES.forEach(function (l) { lanes[l.id].gain = ctx.createGain(); lanes[l.id].gain.connect(master); });
    }
    LANES.forEach(function (l) {
      var t = lanes[l.id];
      t.muted = false; t.solo = false;
      t.peaks = peaks(stems[l.id], 700);
    });
    offset = 0;
    applyMix();
    result.hidden = false;
    labels();
    draw();
    result.scrollIntoView({ behavior: "smooth", block: "nearest" });
  }

  function peaks(buf, n) {
    var a = buf.getChannelData(0), b = buf.getChannelData(1), step = Math.max(1, Math.floor(a.length / n)), p = new Float32Array(n);
    for (var i = 0; i < n; i++) {
      var m = 0;
      for (var j = i * step, e = Math.min(a.length, j + step); j < e; j += 4) m = Math.max(m, Math.abs(a[j]), Math.abs(b[j]));
      p[i] = m;
    }
    return p;
  }

  /** 16-bit stereo WAV of an AudioBuffer. */
  function wav(buf) {
    var a = buf.getChannelData(0), b = buf.getChannelData(1), n = a.length;
    var out = new DataView(new ArrayBuffer(44 + n * 4));
    function str(o, s) { for (var i = 0; i < s.length; i++) out.setUint8(o + i, s.charCodeAt(i)); }
    str(0, "RIFF"); out.setUint32(4, 36 + n * 4, true); str(8, "WAVEfmt ");
    out.setUint32(16, 16, true); out.setUint16(20, 1, true); out.setUint16(22, 2, true);
    out.setUint32(24, RATE, true); out.setUint32(28, RATE * 4, true); out.setUint16(32, 4, true); out.setUint16(34, 16, true);
    str(36, "data"); out.setUint32(40, n * 4, true);
    for (var i = 0, o = 44; i < n; i++, o += 4) {
      out.setInt16(o, Math.max(-32768, Math.min(32767, Math.round(a[i] * 32767))), true);
      out.setInt16(o + 2, Math.max(-32768, Math.min(32767, Math.round(b[i] * 32767))), true);
    }
    return new Blob([out.buffer], { type: "audio/wav" });
  }

  function position() {
    if (!stems) return 0;
    var p = playing ? offset + (ctx.currentTime - startedAt) : offset;
    return Math.min(p, duration());
  }
  function startSources(at) {
    var when = ctx.currentTime + 0.05;
    sources = LANES.map(function (l) {
      var s = ctx.createBufferSource();
      s.buffer = stems[l.id];
      s.connect(lanes[l.id].gain);
      s.start(when, at);
      return s;
    });
    startedAt = when; offset = at;
  }
  function stopSources() {
    sources.forEach(function (s) { try { s.stop(); } catch (e) { /* already stopped */ } });
    sources = [];
  }
  function stopPlayback() {
    if (playing) { offset = position(); playing = false; stopSources(); }
    cancelAnimationFrame(raf);
    setIcon();
  }
  function seek(t) {
    t = Math.max(0, Math.min(duration() - 0.01, t));
    if (playing) { stopSources(); startSources(t); } else offset = t;
    draw();
  }
  function setIcon() {
    playIcon.setAttribute("d", playing ? "M6 5h4v14H6zM14 5h4v14h-4z" : "M8 5v14l11-7z");
    playBtn.setAttribute("aria-label", T(playing ? "demo.pause" : "demo.play"));
  }
  playBtn.addEventListener("click", function () {
    if (!stems) return;
    if (playing) { stopPlayback(); draw(); return; }
    if (ctx.state === "suspended") ctx.resume();
    if (offset >= duration() - 0.05) offset = 0;
    startSources(offset);
    playing = true;
    setIcon();
    loop();
  });
  function loop() {
    draw();
    if (playing && position() >= duration()) { playing = false; offset = 0; stopSources(); setIcon(); draw(); return; }
    if (playing) raf = requestAnimationFrame(loop);
  }

  function fmt(s) { s = Math.max(0, Math.floor(s)); return Math.floor(s / 60) + ":" + String(s % 60).padStart(2, "0"); }
  function draw() {
    if (!stems) return;
    var frac = position() / duration();
    timeEl.textContent = fmt(position()) + " / " + fmt(duration());
    LANES.forEach(function (l) {
      var t = lanes[l.id], c = t.canvas, w = c.clientWidth, h = c.clientHeight, dpr = window.devicePixelRatio || 1;
      if (!w || !t.peaks) return;
      if (c.width !== Math.round(w * dpr)) { c.width = Math.round(w * dpr); c.height = Math.round(h * dpr); }
      var g = c.getContext("2d");
      g.setTransform(dpr, 0, 0, dpr, 0, 0);
      g.clearRect(0, 0, w, h);
      var n = t.peaks.length, bw = w / n, mid = h / 2, top = 0;
      for (var k = 0; k < n; k++) top = Math.max(top, t.peaks[k]);
      var norm = Math.max(top, 0.05);
      g.fillStyle = t.color;
      for (var i = 0; i < n; i++) {
        var bh = Math.max(1, (t.peaks[i] / norm) * (h - 10));
        g.globalAlpha = i / n <= frac ? 1 : 0.55;
        g.fillRect(i * bw, mid - bh / 2, Math.max(1, bw - 0.3), bh);
      }
      g.globalAlpha = 1;
      g.fillStyle = "#fff";
      g.fillRect(Math.round(frac * w), 0, 2, h);
    });
  }
  window.addEventListener("resize", function () { if (!playing) draw(); }, { passive: true });
  document.addEventListener("visibilitychange", function () { if (document.hidden && playing) { stopPlayback(); draw(); } });
})();

/* Speed and key change for several tracks that must stay in sync (the stems of one song).
   Time is stretched with WSOLA (overlap-add of short windows, each shifted a little so the waveforms
   line up); the alignment is computed once on the mix and applied to every track, so the tracks never
   drift apart. The key then changes by resampling. Everything is rendered ahead of playback. */
(function () {
  "use strict";

  var W = 2048;          // window length (about 46 ms at 44.1 kHz)
  var HS = W / 2;        // output hop: Hann windows at 50% overlap add up to 1
  var DEC = 4;           // the alignment search runs on the mix decimated by 4
  var SEARCH = 384;      // how far a window may move to line up, in samples
  var CORR = 256;        // decimated samples compared at each step of the search

  var hann = new Float32Array(W);
  for (var i = 0; i < W; i++) hann[i] = 0.5 - 0.5 * Math.cos((2 * Math.PI * i) / W);

  /** Mono mix of every channel of every track, decimated by DEC. */
  function guide(chans, len) {
    var n = Math.floor(len / DEC), g = new Float32Array(n);
    for (var c = 0; c < chans.length; c++) {
      var x = chans[c];
      for (var j = 0, k = 0; j < n; j++, k += DEC) g[j] += x[k] + x[k + 1] + x[k + 2] + x[k + 3];
    }
    return g;
  }

  /** Input start of each output window, chosen so consecutive windows continue each other's waveform. */
  function alignment(g, len, stretch) {
    var ha = HS / stretch, frames = Math.ceil((len * stretch) / HS) + 1;
    var starts = new Int32Array(frames);
    var maxStart = len - W;
    var prev = 0, s = SEARCH / DEC, n = CORR;
    for (var f = 0; f < frames; f++) {
      var ideal = Math.round(f * ha);
      if (f === 0 || ideal >= maxStart) { starts[f] = Math.max(0, Math.min(ideal, maxStart)); prev = starts[f]; continue; }
      // The natural continuation of the previous window, in decimated samples.
      var nat = Math.floor((prev + HS) / DEC), base = Math.floor(ideal / DEC);
      var best = 0, bestScore = -Infinity;
      for (var d = -s; d <= s; d += 2) {
        var o = base + d;
        if (o < 0 || o + n >= g.length || nat + n >= g.length) continue;
        var acc = 0;
        for (var k = 0; k < n; k++) acc += g[nat + k] * g[o + k];
        if (acc > bestScore) { bestScore = acc; best = d; }
      }
      // Refine the coarse (every 2nd lag) result by one step each side.
      for (var e = best - 1; e <= best + 1; e += 2) {
        var o2 = base + e;
        if (o2 < 0 || o2 + n >= g.length || nat + n >= g.length) continue;
        var acc2 = 0;
        for (var k2 = 0; k2 < n; k2++) acc2 += g[nat + k2] * g[o2 + k2];
        if (acc2 > bestScore) { bestScore = acc2; best = e; }
      }
      starts[f] = Math.max(0, Math.min(ideal + best * DEC, maxStart));
      prev = starts[f];
    }
    return starts;
  }

  function overlapAdd(x, starts, outLen) {
    var y = new Float32Array(outLen + W);
    for (var f = 0; f < starts.length; f++) {
      var o = f * HS, s = starts[f];
      if (o >= outLen) break;
      for (var k = 0; k < W; k++) y[o + k] += x[s + k] * hann[k];
    }
    return y.subarray(0, outLen);
  }

  /** Cubic (Catmull-Rom) resampling: plays [x] [ratio] times faster. */
  function resample(x, ratio, outLen) {
    var y = new Float32Array(outLen), last = x.length - 1;
    for (var j = 0; j < outLen; j++) {
      var p = j * ratio, i0 = Math.floor(p), t = p - i0;
      var a = x[Math.max(0, i0 - 1)], b = x[Math.min(last, i0)], c = x[Math.min(last, i0 + 1)], d = x[Math.min(last, i0 + 2)];
      y[j] = b + 0.5 * t * (c - a + t * (2 * a - 5 * b + 4 * c - d + t * (3 * (b - c) + d - a)));
    }
    return y;
  }

  /**
   * Renders every track at [speed] (0.5 = half speed) and [semitones] up or down.
   * [tracks] is a list of channel arrays (Float32Array[]) of the same length; returns the same shape.
   */
  function render(tracks, speed, semitones) {
    var pitch = Math.pow(2, semitones / 12);
    var len = tracks[0][0].length;
    var outLen = Math.floor(len / speed);
    if (Math.abs(pitch - 1) < 1e-6 && Math.abs(speed - 1) < 1e-6) return tracks;
    var stretch = pitch / speed; // stretch first, then play [pitch] times faster
    var all = [];
    tracks.forEach(function (t) { t.forEach(function (c) { all.push(c); }); });
    var midLen = Math.ceil(len * stretch);
    var starts = Math.abs(stretch - 1) < 1e-6 ? null : alignment(guide(all, len), len, stretch);
    return tracks.map(function (t) {
      return t.map(function (c) {
        var mid = starts ? overlapAdd(c, starts, midLen) : c;
        return Math.abs(pitch - 1) < 1e-6 ? mid.slice(0, outLen) : resample(mid, pitch, outLen);
      });
    });
  }

  window.Stretch = { render: render };
})();

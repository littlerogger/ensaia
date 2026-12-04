package app.stemlab

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Detected tempo and beat positions (in sample frames) of one song. */
class BeatGrid(val bpm: Float, val beats: LongArray)

/**
 * Beat tracking over the separated stems: spectral-flux onset envelope (drums weighted most),
 * tempo by autocorrelation, beat positions by dynamic programming so the grid follows tempo drift.
 */
object Beats {
    private const val HOP = 512
    private const val WIN = 1024
    private const val TIGHTNESS = 100f
    private const val FILE = "beats2.bin"

    fun load(dir: File): BeatGrid? = runCatching {
        DataInputStream(File(dir, FILE).inputStream().buffered()).use { s ->
            val bpm = s.readFloat()
            BeatGrid(bpm, LongArray(s.readInt()) { s.readLong() })
        }
    }.getOrNull()

    fun analyze(dir: File): BeatGrid {
        val env = envelope(dir)
        val n = env.size
        val fps = SAMPLE_RATE.toFloat() / HOP

        // Tempo: strongest autocorrelation lag between 60 and 200 BPM, biased towards 120.
        val minLag = (fps * 60 / 200).toInt()
        val maxLag = (fps * 60 / 60).toInt() + 1
        val ac = FloatArray(maxLag * 2 + 2)
        for (lag in minLag - 1 until ac.size) {
            var s = 0f
            for (t in lag until n) s += env[t] * env[t - lag]
            ac[lag] = s
        }
        var bestLag = minLag
        var bestV = Float.NEGATIVE_INFINITY
        for (lag in minLag..maxLag) {
            val octaves = ln(60f * fps / lag / 120f) / ln(2f)
            val v = (ac[lag] + 0.5f * ac[lag * 2]) * exp(-0.5f * octaves * octaves / 0.81f)
            if (v > bestV) { bestV = v; bestLag = lag }
        }
        var period = bestLag.toFloat()
        val a = ac[bestLag - 1]
        val b = ac[bestLag]
        val c = ac[bestLag + 1]
        val denom = a - 2 * b + c
        if (denom != 0f) period += (0.5f * (a - c) / denom).coerceIn(-0.5f, 0.5f)

        // Beats: best-scoring chain of onsets spaced about one period apart.
        val score = FloatArray(n)
        val back = IntArray(n) { -1 }
        val lo = (period / 2).roundToInt().coerceAtLeast(1)
        val hi = (period * 2).roundToInt()
        for (t in 0 until n) {
            var bestS = Float.NEGATIVE_INFINITY
            var bestP = -1
            for (prev in maxOf(0, t - hi)..t - lo) {
                val r = ln((t - prev) / period)
                val s = score[prev] - TIGHTNESS * r * r
                if (s > bestS) { bestS = s; bestP = prev }
            }
            score[t] = env[t] + if (bestP >= 0) bestS else 0f
            back[t] = bestP
        }
        var end = n - 1
        for (t in maxOf(0, n - period.roundToInt()) until n) if (score[t] > score[end]) end = t
        val chain = ArrayList<Int>()
        var t = end
        while (t >= 0) { chain.add(t); t = back[t] }
        chain.reverse()

        val gaps = (1 until chain.size).map { chain[it] - chain[it - 1] }.sorted()
        if (gaps.isNotEmpty()) period = ((chain.last() - chain.first()).toFloat() / gaps.size).coerceIn(period * 0.9f, period * 1.1f)

        // Extend the grid to both ends of the song at the detected period.
        val frames = ArrayList<Float>()
        var x = chain.first() - period
        while (x >= 0) { frames.add(0, x); x -= period }
        chain.forEach { frames.add(it.toFloat()) }
        x = chain.last() + period
        while (x < n) { frames.add(x); x += period }

        val grid = BeatGrid(
            60f * fps / period,
            LongArray(frames.size) { (frames[it] * HOP - HOP / 2).toLong().coerceAtLeast(0) },
        )
        DataOutputStream(File(dir, FILE).outputStream().buffered()).use { s ->
            s.writeFloat(grid.bpm)
            s.writeInt(grid.beats.size)
            grid.beats.forEach { s.writeLong(it) }
        }
        return grid
    }

    /** Onset strength per hop: positive spectral change, local mean removed, unit variance. */
    private fun envelope(dir: File): FloatArray {
        val stems = STEM_ORDER_IDS.filter { File(dir, "$it.wav").exists() }
        val mixer = StemMixer(dir, stems)
        try {
            val n = (mixer.totalFrames / HOP).toInt()
            if (n < 400) error(tr("Música curta demais para detectar batidas"))
            val weight = mapOf("drums" to 0.6f, "bass" to 0.3f)
            val gains = FloatArray(stems.size) { weight[stems[it]] ?: 0.15f }
            val buf = ByteBuffer.allocateDirect(HOP * 4).order(ByteOrder.nativeOrder())
            val hann = FloatArray(WIN) { 0.5f - 0.5f * cos(2 * PI * it / WIN).toFloat() }
            val win = FloatArray(WIN)
            val re = FloatArray(WIN)
            val im = FloatArray(WIN)
            val prev = FloatArray(WIN / 2)
            val raw = FloatArray(n)
            for (t in 0 until n) {
                mixer.mix(t.toLong() * HOP, HOP, gains, buf)
                System.arraycopy(win, HOP, win, 0, HOP)
                for (i in 0 until HOP) win[HOP + i] = (buf.getShort(i * 4) + buf.getShort(i * 4 + 2)) / 65536f
                for (i in 0 until WIN) { re[i] = win[i] * hann[i]; im[i] = 0f }
                fft(re, im)
                var flux = 0f
                for (k in 1 until WIN / 2) {
                    val m = ln(1f + 20f * sqrt(re[k] * re[k] + im[k] * im[k]))
                    val d = m - prev[k]
                    if (d > 0) flux += d
                    prev[k] = m
                }
                raw[t] = flux
            }
            val env = FloatArray(n)
            val half = 43
            var sum = 0.0
            var count = 0
            for (i in 0 until minOf(n, half)) { sum += raw[i]; count++ }
            for (t in 0 until n) {
                val add = t + half
                if (add < n) { sum += raw[add]; count++ }
                val drop = t - half - 1
                if (drop >= 0) { sum -= raw[drop]; count-- }
                env[t] = (raw[t] - (sum / count).toFloat()).coerceAtLeast(0f)
            }
            var sq = 0.0
            for (v in env) sq += v * v
            val std = sqrt(sq / n).toFloat()
            if (std <= 1e-6f) error(tr("Sem batidas detectáveis"))
            for (i in 0 until n) env[i] /= std
            return env
        } finally {
            mixer.close()
        }
    }

    private fun fft(re: FloatArray, im: FloatArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val ang = -2 * PI / len
            val wr = cos(ang).toFloat()
            val wi = sin(ang).toFloat()
            var i = 0
            while (i < n) {
                var cr = 1f
                var ci = 0f
                for (k in 0 until len / 2) {
                    val p = i + k
                    val q = p + len / 2
                    val xr = re[q] * cr - im[q] * ci
                    val xi = re[q] * ci + im[q] * cr
                    re[q] = re[p] - xr; im[q] = im[p] - xi
                    re[p] += xr; im[p] += xi
                    val nr = cr * wr - ci * wi
                    ci = cr * wi + ci * wr
                    cr = nr
                }
                i += len
            }
            len = len shl 1
        }
    }
}

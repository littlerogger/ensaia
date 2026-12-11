package app.stemlab

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Key of a song: [tonic] is a pitch class (0 = C … 11 = B). */
data class MusicKey(val tonic: Int, val minor: Boolean) {
    /** The key moved by [semitones], as when the song is played transposed. */
    fun shifted(semitones: Int) = copy(tonic = Math.floorMod(tonic + semitones, 12))

    /** Chord-chart name, spelled as the key signature usually is: "Am", "F♯m", "B♭". */
    val name: String get() = if (minor) MINOR[tonic] else MAJOR[tonic]

    companion object {
        private val MAJOR = listOf("C", "D♭", "D", "E♭", "E", "F", "F♯", "G", "A♭", "A", "B♭", "B")
        private val MINOR = listOf("Cm", "C♯m", "Dm", "E♭m", "Em", "Fm", "F♯m", "Gm", "G♯m", "Am", "B♭m", "Bm")
    }
}

/**
 * Key detection: a pitch-class profile of the harmonic stems (no drums) over the whole song, after
 * correcting for recordings tuned off A440, matched against the sum of the Krumhansl-Kessler and
 * Albrecht-Shanahan key profiles. Tried on songs with known keys, that pair got them right where either
 * profile alone, or extra weight on the bass line, mistook a key for its relative minor or its fourth.
 */
object Keys {
    private const val FILE = "key3.txt"
    private const val N = 8192
    private const val STEP = 4 // analyse one window in every 4, enough for a whole-song profile

    private val KK_MAJOR = doubleArrayOf(6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88)
    private val KK_MINOR = doubleArrayOf(6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17)
    private val AS_MAJOR = doubleArrayOf(0.238, 0.006, 0.111, 0.006, 0.137, 0.094, 0.016, 0.214, 0.009, 0.080, 0.008, 0.081)
    private val AS_MINOR = doubleArrayOf(0.220, 0.006, 0.104, 0.123, 0.019, 0.103, 0.012, 0.214, 0.062, 0.022, 0.061, 0.052)
    private val MAJOR = sumOfNormalized(KK_MAJOR, AS_MAJOR)
    private val MINOR = sumOfNormalized(KK_MINOR, AS_MINOR)

    private fun sumOfNormalized(a: DoubleArray, b: DoubleArray): DoubleArray {
        val sa = a.sum()
        val sb = b.sum()
        return DoubleArray(12) { a[it] / sa + b[it] / sb }
    }

    fun load(dir: File): MusicKey? = runCatching {
        val (t, m) = File(dir, FILE).readText().trim().split(" ")
        MusicKey(t.toInt().coerceIn(0, 11), m == "minor")
    }.getOrNull()

    fun analyze(dir: File): MusicKey = timed("tom") { analyzeNow(dir) }

    private fun analyzeNow(dir: File): MusicKey {
        val stems = STEM_ORDER_IDS.filter { it != "drums" && File(dir, "$it.wav").exists() }
        if (stems.isEmpty()) error("no harmonic stems")
        val weight = mapOf("bass" to 1.2f, "vocals" to 0.6f, "backing" to 0.6f)
        val gains = FloatArray(stems.size) { weight[stems[it]] ?: 1f }
        val mixer = StemMixer(dir, stems)
        val chroma = DoubleArray(12)
        try {
            val binHz = SAMPLE_RATE.toDouble() / N
            fun semis(f: Double) = 12 * ln(f / 440.0) / ln(2.0)
            val inBand = BooleanArray(N / 2) { val f = it * binHz; f >= 52 && f <= 2100 }
            val hann = FloatArray(N) { 0.5f - 0.5f * cos(2 * PI * it / N).toFloat() }
            val re = FloatArray(N)
            val im = FloatArray(N)
            val mag = FloatArray(N / 2)
            val block = StemMixer.BLOCK
            val buf = ByteBuffer.allocateDirect(block * 4).order(ByteOrder.nativeOrder())
            val windows = (mixer.totalFrames / N).toInt()

            /** Magnitude spectrum of the window starting at [start] into [mag]. */
            fun spectrum(start: Long) {
                var filled = 0
                while (filled < N) {
                    mixer.mix(start + filled, block, gains, buf)
                    for (i in 0 until block) re[filled + i] = (buf.getShort(i * 4) + buf.getShort(i * 4 + 2)) / 65536f
                    filled += block
                }
                for (i in 0 until N) { re[i] *= hann[i]; im[i] = 0f }
                Beats.fft(re, im)
                for (k in 0 until N / 2) mag[k] = sqrt(re[k] * re[k] + im[k] * im[k])
            }

            // 1. Tuning: where the strongest peaks sit between two semitones, in hundredths.
            val hist = DoubleArray(100)
            var w = 0
            while (w < windows) {
                spectrum(w.toLong() * N)
                val peaks = (2 until N / 2 - 1).filter { inBand[it] && mag[it] > mag[it - 1] && mag[it] > mag[it + 1] }
                    .sortedByDescending { mag[it] }.take(20)
                for (k in peaks) {
                    val a = mag[k - 1]; val b = mag[k]; val c = mag[k + 1]
                    val d = a - 2 * b + c
                    val exact = k + if (d != 0f) 0.5 * (a - c) / d else 0.0
                    val s = semis(exact * binHz)
                    val dev = s - Math.round(s)
                    hist[((dev + 0.5) * 100).toInt().coerceIn(0, 99)] += b.toDouble()
                }
                w += STEP * 2
            }
            var bestBin = 0
            var bestSum = -1.0
            for (i in 0 until 100) {
                var sum = 0.0
                for (j in -5..5) sum += hist[Math.floorMod(i + j, 100)]
                if (sum > bestSum) { bestSum = sum; bestBin = i }
            }
            val offset = (bestBin + 0.5) / 100 - 0.5

            // 2. Pitch-class profile, with each bin's note moved by the tuning offset.
            val pc = IntArray(N / 2) { k -> if (!inBand[k]) -1 else Math.floorMod((semis(k * binHz) - offset).roundToInt() + 9, 12) }
            w = 0
            while (w < windows) {
                spectrum(w.toLong() * N)
                val frame = DoubleArray(12)
                for (k in 1 until N / 2) {
                    val c = pc[k]
                    if (c >= 0) frame[c] += mag[k].toDouble()
                }
                // Each window counts the same, so loud passages don't decide alone.
                val total = frame.sum()
                if (total > 1e-3) for (c in 0 until 12) chroma[c] += frame[c] / total
                w += STEP
            }
        } finally {
            mixer.close()
        }
        if (chroma.sum() <= 0.0) error("silent")

        var best = MusicKey(0, false)
        var bestR = Double.NEGATIVE_INFINITY
        for (tonic in 0 until 12) {
            for (minor in listOf(false, true)) {
                val profile = if (minor) MINOR else MAJOR
                val r = correlation(chroma) { profile[Math.floorMod(it - tonic, 12)] }
                if (r > bestR) { bestR = r; best = MusicKey(tonic, minor) }
            }
        }
        runCatching { File(dir, FILE).writeText("${best.tonic} ${if (best.minor) "minor" else "major"}") }
        return best
    }

    private fun correlation(x: DoubleArray, y: (Int) -> Double): Double {
        val ys = DoubleArray(12) { y(it) }
        val mx = x.average()
        val my = ys.average()
        var num = 0.0
        var dx = 0.0
        var dy = 0.0
        for (i in 0 until 12) {
            val a = x[i] - mx
            val b = ys[i] - my
            num += a * b; dx += a * a; dy += b * b
        }
        return if (dx == 0.0 || dy == 0.0) 0.0 else num / sqrt(dx * dy)
    }
}

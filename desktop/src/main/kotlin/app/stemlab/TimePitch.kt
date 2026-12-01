package app.stemlab

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow

/**
 * Streaming tempo and pitch change for stereo float audio.
 *
 * Tempo: WSOLA (overlap-add of windowed frames, each one shifted within a small search range so it
 * lines up with the waveform of the previous frame). Pitch: the audio is stretched by the pitch factor
 * and then resampled back, so duration only follows [speed].
 */
class TimePitch(speed: Float, semitones: Int) {
    private val pitch = 2.0.pow(semitones / 12.0)
    private val tempo = speed / pitch // WSOLA stretch: output = input / tempo
    private val resample = pitch // then read the stretched audio [pitch] times faster

    private val n = 2048
    private val hs = n / 2
    private val ha = hs * tempo
    private val search = 512
    private val win = FloatArray(n) { (0.5 - 0.5 * cos(2 * PI * it / n)).toFloat() }

    // Input history, de-interleaved.
    private var inL = FloatArray(1 shl 16)
    private var inR = FloatArray(1 shl 16)
    private var inLen = 0
    private var nextPos = 0.0 // analysis position of the next frame, relative to inL[0]
    private var prevStart = -1 // start of the previous frame

    private val olaL = FloatArray(n)
    private val olaR = FloatArray(n)

    // Stretched audio waiting for the resampler.
    private var stL = FloatArray(1 shl 14)
    private var stR = FloatArray(1 shl 14)
    private var stLen = 0
    private var rPos = 0.0

    /** Feeds [frames] interleaved stereo frames. */
    fun feed(src: FloatArray, frames: Int) {
        ensureIn(inLen + frames)
        for (i in 0 until frames) { inL[inLen + i] = src[i * 2]; inR[inLen + i] = src[i * 2 + 1] }
        inLen += frames
        while (nextPos.toInt() + n + search < inLen) step()
        compactIn()
    }

    /** Pulls up to [max] interleaved frames into [dst]; returns how many were written. */
    fun pull(dst: FloatArray, max: Int): Int {
        var w = 0
        while (w < max) {
            val i = rPos.toInt()
            if (i + 2 >= stLen) break
            val t = (rPos - i).toFloat()
            dst[w * 2] = hermite(stL, i, t)
            dst[w * 2 + 1] = hermite(stR, i, t)
            w++
            rPos += resample
        }
        val drop = (rPos.toInt() - 1).coerceAtLeast(0)
        if (drop > 0) {
            System.arraycopy(stL, drop, stL, 0, stLen - drop)
            System.arraycopy(stR, drop, stR, 0, stLen - drop)
            stLen -= drop
            rPos -= drop
        }
        return w
    }

    private fun hermite(a: FloatArray, i: Int, t: Float): Float {
        val y0 = a[if (i > 0) i - 1 else 0]
        val y1 = a[i]
        val y2 = a[i + 1]
        val y3 = a[i + 2]
        val c1 = 0.5f * (y2 - y0)
        val c2 = y0 - 2.5f * y1 + 2f * y2 - 0.5f * y3
        val c3 = 0.5f * (y3 - y0) + 1.5f * (y1 - y2)
        return ((c3 * t + c2) * t + c1) * t + y1
    }

    private fun step() {
        val target = nextPos.toInt()
        var start = target
        if (prevStart >= 0) {
            // Natural continuation of the previous frame, compared on a decimated mono signal.
            val ref = prevStart + hs
            var best = Float.NEGATIVE_INFINITY
            val lo = maxOf(-search, -target)
            var k = lo
            while (k <= search) {
                val c = target + k
                var s = 0f
                var j = 0
                while (j < hs) {
                    s += (inL[c + j] + inR[c + j]) * (inL[ref + j] + inR[ref + j])
                    j += 8
                }
                if (s > best) { best = s; start = c }
                k += 4
            }
        }
        for (j in 0 until n) {
            olaL[j] += inL[start + j] * win[j]
            olaR[j] += inR[start + j] * win[j]
        }
        ensureSt(stLen + hs)
        System.arraycopy(olaL, 0, stL, stLen, hs)
        System.arraycopy(olaR, 0, stR, stLen, hs)
        stLen += hs
        System.arraycopy(olaL, hs, olaL, 0, n - hs)
        System.arraycopy(olaR, hs, olaR, 0, n - hs)
        java.util.Arrays.fill(olaL, n - hs, n, 0f)
        java.util.Arrays.fill(olaR, n - hs, n, 0f)
        prevStart = start
        nextPos += ha
    }

    /** Drops input that no future frame can reach. */
    private fun compactIn() {
        val keep = minOf(nextPos.toInt() - search, if (prevStart >= 0) prevStart + hs else Int.MAX_VALUE)
        if (keep > 4096) {
            System.arraycopy(inL, keep, inL, 0, inLen - keep)
            System.arraycopy(inR, keep, inR, 0, inLen - keep)
            inLen -= keep
            nextPos -= keep
            if (prevStart >= 0) prevStart -= keep
        }
    }

    private fun ensureIn(size: Int) {
        if (size > inL.size) {
            inL = inL.copyOf(size * 2); inR = inR.copyOf(size * 2)
        }
    }

    private fun ensureSt(size: Int) {
        if (size > stL.size) {
            stL = stL.copyOf(size * 2); stR = stR.copyOf(size * 2)
        }
    }
}

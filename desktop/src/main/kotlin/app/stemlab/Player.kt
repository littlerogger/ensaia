package app.stemlab

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteOrder
import java.nio.ShortBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.atomic.AtomicLong
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Mixer
import javax.sound.sampled.SourceDataLine
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Mixer settings for the stems of one song, shared by playback and export. */
class MixParams(val stems: List<String>) {
    val gains = FloatArray(stems.size) { 1f }
    val pans = FloatArray(stems.size) // -1 left .. 1 right
    val muted = BooleanArray(stems.size)
    val solo = BooleanArray(stems.size)

    /** Muted by the [PlayMode], on top of the song's own mutes and never saved with the song. */
    val modeMuted = BooleanArray(stems.size)

    fun applyMode(mode: PlayMode) {
        for (i in stems.indices) modeMuted[i] = mode.mutes(stems[i], stems)
    }

    fun isMuted(i: Int) = muted[i] || modeMuted[i]

    fun setMuted(i: Int, on: Boolean) {
        modeMuted[i] = false
        muted[i] = on
    }

    fun resetMix(mode: PlayMode = PlayMode.ALL) {
        gains.fill(1f)
        pans.fill(0f)
        muted.fill(false)
        solo.fill(false)
        applyMode(mode)
    }

    fun isMixModified(mode: PlayMode = PlayMode.ALL): Boolean =
        gains.any { kotlin.math.abs(it - 1f) > 0.005f } ||
            pans.any { kotlin.math.abs(it) > 0.005f } ||
            solo.any { it } ||
            muted.any { it }
    @Volatile var master = 1f
    @Volatile var speed = 1f
    @Volatile var semitones = 0

    fun effectiveGains(): FloatArray {
        val anySolo = solo.any { it }
        return FloatArray(stems.size) { if (isMuted(it) || (anySolo && !solo[it])) 0f else gains[it] * master }
    }

    val needsStretch get() = speed != 1f || semitones != 0
}

/** Memory-mapped decoded stems of one song, mixed block by block into float stereo. */
class StemMixer(songId: String, val stems: List<String>) {
    private val files = stems.map { RandomAccessFile(StemCache.pcm(songId, it), "r") }
    private val bufs: List<ShortBuffer> = files.map {
        it.channel.map(FileChannel.MapMode.READ_ONLY, 0, it.length()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
    }
    val totalFrames: Long = bufs.minOf { it.capacity() / 2 }.toLong()

    /** Peak level (0..1) of each stem in the last mixed block, after its gain. */
    val levels = FloatArray(stems.size)
    private val tmp = ShortArray(BLOCK * 2)

    /** Mixes [frames] frames from [start] into [out] (interleaved, cleared first). */
    fun mix(start: Long, frames: Int, gains: FloatArray, pans: FloatArray, out: FloatArray) {
        val n = frames * 2
        java.util.Arrays.fill(out, 0, n, 0f)
        for (s in stems.indices) {
            val g = gains[s]
            if (g == 0f) { levels[s] = 0f; continue }
            val p = pans[s]
            // Constant-power pan law.
            val angle = (p + 1f) * (PI / 4).toFloat()
            val gl = g * cos(angle) * 1.4142135f
            val gr = g * sin(angle) * 1.4142135f
            val d = bufs[s].duplicate()
            d.position((start * 2).toInt())
            d.get(tmp, 0, n)
            var peak = 0
            var i = 0
            while (i < n) {
                val l = tmp[i].toInt()
                val r = tmp[i + 1].toInt()
                out[i] += l * gl / 32768f
                out[i + 1] += r * gr / 32768f
                val a = maxOf(if (l < 0) -l else l, if (r < 0) -r else r)
                if (a > peak) peak = a
                i += 2
            }
            levels[s] = peak * g / 32768f
        }
    }

    fun close() = files.forEach { it.close() }

    companion object {
        const val BLOCK = 2048
    }
}

/** Audio outputs the user can pick; null name = system default. */
object AudioOut {
    private val format = AudioFormat(SAMPLE_RATE.toFloat(), 16, 2, true, false)

    fun devices(): List<String> = AudioSystem.getMixerInfo().filter { info ->
        val m = AudioSystem.getMixer(info)
        m.sourceLineInfo.any { it.lineClass == SourceDataLine::class.java } &&
            !info.name.startsWith("Port ") && info.name != "Primary Sound Driver"
    }.map { it.name }.distinct()

    fun open(name: String?): SourceDataLine {
        val info = name?.let { n -> AudioSystem.getMixerInfo().firstOrNull { it.name == n } }
        val line = if (info != null) {
            val m: Mixer = AudioSystem.getMixer(info)
            m.getLine(javax.sound.sampled.DataLine.Info(SourceDataLine::class.java, format)) as SourceDataLine
        } else {
            AudioSystem.getSourceDataLine(format)
        }
        line.open(format, SAMPLE_RATE / 10 * 4) // ~100 ms buffer
        return line
    }

    /** Plays a short test tone on [name] so the user can check which output it is. */
    fun test(name: String?) = thread(name = "audio-test") {
        runCatching {
            val line = open(name)
            line.start()
            val frames = SAMPLE_RATE * 6 / 10
            val b = ByteArray(frames * 4)
            for (i in 0 until frames) {
                val t = i.toDouble() / SAMPLE_RATE
                val env = minOf(1.0, i / 400.0) * minOf(1.0, (frames - i) / 4000.0)
                val v = (sin(2 * PI * 660 * t) * 0.3 * env * 32767).toInt()
                b[i * 4] = v.toByte(); b[i * 4 + 1] = (v shr 8).toByte()
                b[i * 4 + 2] = v.toByte(); b[i * 4 + 3] = (v shr 8).toByte()
            }
            line.write(b, 0, b.size)
            line.drain()
            line.close()
        }
    }
}

private const val METRO_MAX = 2.5f

/** Plays the stems of one song in sync, with live volume, pan, pitch, speed, loop and metronome. */
class PlayerEngine(val song: Song, private val outputName: String?) {
    val params = MixParams(song.stems)
    private val mixer = StemMixer(song.id, song.stems)
    val totalFrames get() = mixer.totalFrames

    private val silent = FloatArray(song.stems.size)
    val levels: FloatArray get() = if (playing && countBeat == 0) mixer.levels else silent

    @Volatile var ended = false
    @Volatile var playing = false
        private set
    @Volatile var loopA = -1L
    @Volatile var loopB = -1L
    @Volatile var error: String? = null

    // Metronome
    @Volatile var metroOn = false
    @Volatile var metroGain = 0.6f
    @Volatile var grid: BeatGrid? = null
        private set
    @Volatile var metroSub = 1f
        private set
    @Volatile private var ticks = LongArray(0)
    private val clickEnv = FloatArray(SAMPLE_RATE * 70 / 1000) { Math.exp(-it.toDouble() / SAMPLE_RATE / 0.014).toFloat() }
    private val click = FloatArray(clickEnv.size) {
        val t = it.toDouble() / SAMPLE_RATE
        ((sin(2 * PI * 1800 * t) * 0.7 + sin(2 * PI * 3600 * t) * 0.3) * clickEnv[it]).toFloat()
    }

    fun setGrid(g: BeatGrid?) {
        grid = g
        setSub(metroSub)
    }

    fun setSub(sub: Float) {
        metroSub = sub
        val b = grid?.beats ?: LongArray(0)
        ticks = when {
            sub < 1f -> LongArray((b.size + 1) / 2) { b[it * 2] }
            sub > 1f && b.size > 1 -> LongArray(b.size * 2 - 1) { if (it % 2 == 0) b[it / 2] else (b[it / 2] + b[it / 2 + 1]) / 2 }
            else -> b
        }
    }

    private fun addClicks(p: Long, n: Int, block: FloatArray) {
        val t = ticks
        if (!metroOn || t.isEmpty()) return
        val g = metroGain * METRO_MAX * 0.97f
        val duck = 0.75f * minOf(g, 1f)
        var i = t.binarySearch(p - click.size + 1).let { if (it < 0) -it - 1 else it }
        while (i < t.size && t[i] < p + n) {
            val start = t[i]
            for (f in maxOf(start, p) until minOf(start + click.size, p + n)) {
                val k = (f - start).toInt()
                val c = click[k] * g
                val m = 1f - duck * clickEnv[k]
                val o = ((f - p) * 2).toInt()
                block[o] = block[o] * m + c
                block[o + 1] = block[o + 1] * m + c
            }
            i++
        }
    }

    private val pos = AtomicLong(0)
    val position get() = pos.get()

    @Volatile private var seekTo = -1L
    @Volatile private var dirty = true
    @Volatile private var released = false
    private val lock = Object()
    private val worker = thread(name = "stem-mixer", priority = Thread.MAX_PRIORITY) { run() }

    @Volatile var countIn = 0
    @Volatile var countBeat = 0
        private set
    @Volatile private var countPending = false

    fun currentBeatInBar(frame: Long = position): Int {
        if (countBeat > 0) return countBeat
        val b = grid?.beats ?: return 0
        if (b.isEmpty()) return 0
        val idx = b.binarySearch(frame).let { if (it < 0) -it - 2 else it }
        return if (idx >= 0) (idx % 4) + 1 else 0
    }

    fun play() {
        if (!playing) countPending = countIn > 0 && grid != null
        playing = true
        synchronized(lock) { lock.notifyAll() }
    }

    fun pause() { playing = false }

    fun toggle() = if (playing) pause() else play()

    fun seek(frame: Long) {
        // Back at the start of the song while playing: count in again.
        if (playing) countPending = countIn > 0 && grid != null && frame < SAMPLE_RATE
        seekTo = frame.coerceIn(0, totalFrames)
        synchronized(lock) { lock.notifyAll() }
    }

    fun paramsChanged() { dirty = true }

    fun release() {
        released = true
        playing = false
        synchronized(lock) { lock.notifyAll() }
        worker.join(1000)
        mixer.close()
    }

    private val bytes = ByteArray(SAMPLE_RATE * 4)

    private fun write(line: SourceDataLine, buf: FloatArray, frames: Int) {
        var o = 0
        for (i in 0 until frames * 2) {
            val v = (buf[i] * 32767f).toInt().coerceIn(-32768, 32767)
            bytes[o++] = v.toByte()
            bytes[o++] = (v shr 8).toByte()
        }
        line.write(bytes, 0, o)
    }

    private fun runCountIn(line: SourceDataLine) {
        val b = grid?.beats ?: return
        if (b.size < 2) return
        val i = b.binarySearch(pos.get()).let { if (it < 0) -it - 1 else it }.coerceIn(1, b.size - 1)
        val interval = ((b[i] - b[i - 1]) / params.speed).toInt().coerceIn(SAMPLE_RATE / 6, SAMPLE_RATE * 2)
        val buf = FloatArray(interval * 2)
        try {
            for (n in 0 until countIn * 4) {
                val gain = (if (n % 4 == 0) 1f else 0.6f) * 0.9f
                java.util.Arrays.fill(buf, 0f)
                for (k in 0 until minOf(click.size, interval)) { buf[k * 2] = click[k] * gain; buf[k * 2 + 1] = click[k] * gain }
                countBeat = n % 4 + 1
                var off = 0
                while (off < interval) {
                    if (!playing || released || seekTo >= 0) return
                    val chunk = minOf(1024, interval - off)
                    write(line, buf.copyOfRange(off * 2, (off + chunk) * 2), chunk)
                    off += chunk
                }
            }
        } finally {
            countBeat = 0
        }
    }

    private fun run() {
        val line = try {
            AudioOut.open(outputName)
        } catch (t: Throwable) {
            error = tr("Não foi possível abrir a saída de som: %s", t.message)
            runCatching { AudioOut.open(null) }.getOrNull() ?: return
        }
        val block = FloatArray(StemMixer.BLOCK * 2)
        val out = FloatArray(StemMixer.BLOCK * 8)
        var stretch: TimePitch? = null
        var started = false
        try {
            while (!released) {
                if (!playing) {
                    if (started) { line.stop(); started = false }
                    synchronized(lock) { while (!playing && !released && seekTo < 0) lock.wait() }
                }
                val s = seekTo
                if (s >= 0) {
                    seekTo = -1
                    pos.set(s)
                    line.stop(); line.flush(); started = false
                    dirty = true
                }
                if (dirty) {
                    dirty = false
                    stretch = if (params.needsStretch) TimePitch(params.speed, params.semitones) else null
                }
                if (!playing || released) continue
                if (!started) { line.start(); started = true }
                if (countPending) {
                    countPending = false
                    runCountIn(line)
                    continue
                }
                var p = pos.get()
                val a = loopA
                val b = loopB
                val looping = a in 0 until b
                val end = if (looping) minOf(b, totalFrames) else totalFrames
                if (p >= end) {
                    if (looping) { p = a; pos.set(a) } else {
                        playing = false; pos.set(0); ended = true; continue
                    }
                }
                val n = minOf(StemMixer.BLOCK.toLong(), end - p).toInt()
                mixer.mix(p, n, params.effectiveGains(), params.pans, block)
                addClicks(p, n, block)
                pos.compareAndSet(p, p + n)
                val st = stretch
                if (st != null) {
                    st.feed(block, n)
                    while (true) {
                        val got = st.pull(out, out.size / 2)
                        if (got == 0) break
                        write(line, out, got)
                    }
                } else {
                    write(line, block, n)
                }
            }
        } finally {
            runCatching { line.stop(); line.close() }
        }
    }
}

/** Clears the loop, or repeats 4 bars from the current one (10 seconds when the beats are unknown). */
fun PlayerEngine.toggleLoop() {
    if (loopA in 0 until loopB) { loopA = -1; loopB = -1; return }
    val beats = grid?.beats
    val now = position
    if (beats != null && beats.size > 16) {
        val i = (beats.binarySearch(now).let { if (it < 0) -it - 2 else it }.coerceAtLeast(0) / 4) * 4
        loopA = beats[i]; loopB = beats[minOf(i + 16, beats.size - 1)]
    } else { loopA = now; loopB = minOf(totalFrames, now + SAMPLE_RATE * 10L) }
}

/** Number of the bar being played, from 1; null when the beats are unknown. */
fun PlayerEngine.barAt(frame: Long): Int? {
    val beats = grid?.beats?.takeIf { it.size > 4 } ?: return null
    return beats.binarySearch(frame).let { if (it < 0) -it - 2 else it }.coerceAtLeast(0) / 4 + 1
}

package app.stemlab

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.ShortBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread
import kotlin.math.pow

/** Mixer settings shared by live playback and offline export. */
class MixParams(val stems: List<String>) {
    val gains = FloatArray(stems.size) { 1f }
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
    @Volatile var speed = 1f
    @Volatile var semitones = 0

    fun effectiveGains(): FloatArray {
        val anySolo = solo.any { it }
        return FloatArray(stems.size) { if (isMuted(it) || (anySolo && !solo[it])) 0f else gains[it] }
    }

    val pitchFactor get() = 2f.pow(semitones / 12f)
    val needsSonic get() = speed != 1f || semitones != 0
}

/** Memory-mapped stems of one song, mixed block by block. */
class StemMixer(dir: File, val stems: List<String>) {
    private val files = stems.map { RandomAccessFile(File(dir, "$it.wav"), "r") }
    private val bufs: List<ShortBuffer> = files.map {
        it.channel.map(FileChannel.MapMode.READ_ONLY, WAV_HEADER.toLong(), it.length() - WAV_HEADER)
            .order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
    }
    val totalFrames: Long = bufs.minOf { it.capacity() / 2 }.toLong()

    /** Peak level (0..1) of each stem in the last mixed block, after its gain. */
    val levels = FloatArray(stems.size)

    private val tmp = ShortArray(BLOCK * 2)
    private val acc = FloatArray(BLOCK * 2)

    /** Mixes [frames] frames starting at [start] into [out] (cleared first). */
    fun mix(start: Long, frames: Int, gains: FloatArray, out: ByteBuffer) {
        val n = frames * 2
        java.util.Arrays.fill(acc, 0, n, 0f)
        for (s in stems.indices) {
            val g = gains[s]
            if (g == 0f) { levels[s] = 0f; continue }
            val d = bufs[s].duplicate()
            d.position((start * 2).toInt())
            d.get(tmp, 0, n)
            var peak = 0
            for (i in 0 until n) {
                val v = tmp[i].toInt()
                acc[i] += v * g
                val a = if (v < 0) -v else v
                if (a > peak) peak = a
            }
            levels[s] = peak * g / 32768f
        }
        out.clear()
        for (i in 0 until n) {
            val v = acc[i].toInt()
            out.putShort((if (v > 32767) 32767 else if (v < -32768) -32768 else v).toShort())
        }
        out.flip()
    }

    fun close() = files.forEach { it.close() }

    companion object {
        const val BLOCK = 2048
    }
}

@OptIn(UnstableApi::class)
private const val METRO_MAX = 2.5f

fun newSonic(params: MixParams): SonicAudioProcessor = SonicAudioProcessor().apply {
    setSpeed(params.speed)
    setPitch(params.pitchFactor)
    configure(AudioProcessor.AudioFormat(SAMPLE_RATE, 2, C.ENCODING_PCM_16BIT))
    flush()
}

/** Plays the stems of one song in sync, with live volume, pitch, speed and A-B loop. */
@OptIn(UnstableApi::class)
class PlayerEngine(dir: File, stems: List<String>) {
    val params = MixParams(stems)
    private val mixer = StemMixer(dir, stems)
    private val silent = FloatArray(stems.size)
    val totalFrames get() = mixer.totalFrames

    /** Per-stem peak levels for the meters; zero while paused. */
    val levels: FloatArray get() = if (playing && countBeat == 0) mixer.levels else silent

    /** Set when playback runs off the end of the song; the UI clears it. */
    @Volatile var ended = false

    @Volatile var playing = false
        private set
    @Volatile var loopA = -1L
    @Volatile var loopB = -1L

    // Metronome: clicks mixed into the stream at the detected beat positions.
    @Volatile var metroOn = false
    @Volatile var metroGain = 0.6f // slider position 0..1; the applied gain goes up to METRO_MAX
    @Volatile var grid: BeatGrid? = null
        private set
    @Volatile var metroSub = 1f
        private set
    @Volatile private var ticks = LongArray(0)
    private val clickEnv = FloatArray(SAMPLE_RATE * 70 / 1000) { Math.exp(-it.toDouble() / SAMPLE_RATE / 0.014).toFloat() }
    private val click = FloatArray(clickEnv.size) {
        val t = it.toDouble() / SAMPLE_RATE
        ((Math.sin(2 * Math.PI * 1800 * t) * 0.7 + Math.sin(2 * Math.PI * 3600 * t) * 0.3) * clickEnv[it] * 32000).toFloat()
    }

    fun setGrid(g: BeatGrid?) {
        grid = g
        setSub(metroSub)
    }

    /** 0.5 = every other beat, 1 = every beat, 2 = beats and half beats. */
    fun setSub(sub: Float) {
        metroSub = sub
        val b = grid?.beats ?: LongArray(0)
        ticks = when {
            sub < 1f -> LongArray((b.size + 1) / 2) { b[it * 2] }
            sub > 1f && b.size > 1 -> LongArray(b.size * 2 - 1) {
                if (it % 2 == 0) b[it / 2] else (b[it / 2] + b[it / 2 + 1]) / 2
            }
            else -> b
        }
    }

    private fun addClicks(p: Long, n: Int, block: ByteBuffer) {
        val t = ticks
        if (!metroOn || t.isEmpty()) return
        val g = metroGain * METRO_MAX
        val duck = 0.75f * minOf(g, 1f) // the music dips under each click so it cuts through
        var i = t.binarySearch(p - click.size + 1).let { if (it < 0) -it - 1 else it }
        while (i < t.size && t[i] < p + n) {
            val start = t[i]
            for (f in maxOf(start, p) until minOf(start + click.size, p + n)) {
                val k = (f - start).toInt()
                val c = click[k] * g
                val m = 1f - duck * clickEnv[k]
                val o = ((f - p) * 4).toInt()
                block.putShort(o, (block.getShort(o) * m + c).toInt().coerceIn(-32768, 32767).toShort())
                block.putShort(o + 2, (block.getShort(o + 2) * m + c).toInt().coerceIn(-32768, 32767).toShort())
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
    private val worker = thread(name = "stem-mixer") { run() }

    /** Bars of count-in clicks (4 beats each) played before the song starts; 0 = off. */
    @Volatile var countIn = 0

    /** Beat being counted right now (1..4), 0 when not counting. */
    @Volatile var countBeat = 0
        private set
    @Volatile private var countPending = false

    fun play() {
        if (!playing) countPending = countIn > 0 && grid != null
        playing = true
        synchronized(lock) { lock.notifyAll() }
    }

    fun pause() {
        playing = false
    }

    fun seek(frame: Long) {
        // Back at the start of the song while playing: count in again.
        if (playing) countPending = countIn > 0 && grid != null && frame < SAMPLE_RATE
        seekTo = frame.coerceIn(0, totalFrames)
        synchronized(lock) { lock.notifyAll() }
    }

    /** Call after changing speed or pitch. */
    fun paramsChanged() {
        dirty = true
    }

    fun release() {
        released = true
        playing = false
        synchronized(lock) { lock.notifyAll() }
        worker.join(1000)
        mixer.close()
    }

    /** Plays the count-in at the tempo around the current position, following the chosen speed. */
    private fun runCountIn(track: AudioTrack) {
        val b = grid?.beats ?: return
        if (b.size < 2) return
        val i = b.binarySearch(pos.get()).let { if (it < 0) -it - 1 else it }.coerceIn(1, b.size - 1)
        val interval = ((b[i] - b[i - 1]) / params.speed).toInt().coerceIn(SAMPLE_RATE / 6, SAMPLE_RATE * 2)
        val buf = ByteBuffer.allocateDirect(interval * 4).order(ByteOrder.nativeOrder())
        try {
            for (n in 0 until countIn * 4) {
                val gain = if (n % 4 == 0) 1f else 0.6f // accent the first beat of each bar
                buf.clear()
                for (k in 0 until interval) {
                    val v = if (k < click.size) (click[k] * gain).toInt().coerceIn(-32768, 32767).toShort() else 0
                    buf.putShort(v)
                    buf.putShort(v)
                }
                buf.flip()
                countBeat = n % 4 + 1
                while (buf.hasRemaining()) {
                    if (!playing || released || seekTo >= 0) return
                    val end = buf.limit()
                    val chunk = minOf(buf.remaining(), 4096)
                    buf.limit(buf.position() + chunk)
                    track.write(buf, chunk, AudioTrack.WRITE_BLOCKING)
                    buf.limit(end)
                }
            }
        } finally {
            countBeat = 0
        }
    }

    private fun run() {
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT
        )
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
            )
            .setAudioFormat(
                AudioFormat.Builder().setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()
            )
            .setBufferSizeInBytes(maxOf(minBuf, StemMixer.BLOCK * 4 * 4))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        val block = ByteBuffer.allocateDirect(StemMixer.BLOCK * 4).order(ByteOrder.nativeOrder())
        var sonic: SonicAudioProcessor? = null
        var trackPlaying = false

        try {
            while (!released) {
                if (!playing) {
                    if (trackPlaying) { track.pause(); trackPlaying = false }
                    synchronized(lock) {
                        while (!playing && !released && seekTo < 0) lock.wait()
                    }
                }
                val s = seekTo
                if (s >= 0) {
                    seekTo = -1
                    pos.set(s)
                    track.pause(); track.flush(); trackPlaying = false
                    dirty = true
                }
                if (dirty) {
                    dirty = false
                    sonic = if (params.needsSonic) newSonic(params) else null
                }
                if (!playing || released) continue
                if (!trackPlaying) { track.play(); trackPlaying = true }
                if (countPending) {
                    countPending = false
                    runCountIn(track)
                    continue
                }

                var p = pos.get()
                val a = loopA
                val b = loopB
                val looping = a in 0 until b
                val end = if (looping) minOf(b, totalFrames) else totalFrames
                if (p >= end) {
                    if (looping) {
                        p = a
                        pos.set(a)
                    } else {
                        playing = false
                        pos.set(0)
                        ended = true
                        continue
                    }
                }
                val n = minOf(StemMixer.BLOCK.toLong(), end - p).toInt()
                mixer.mix(p, n, params.effectiveGains(), block)
                addClicks(p, n, block)
                pos.compareAndSet(p, p + n)

                val sp = sonic
                if (sp != null) {
                    sp.queueInput(block)
                    val o = sp.output
                    while (o.hasRemaining() && !released) track.write(o, o.remaining(), AudioTrack.WRITE_BLOCKING)
                } else {
                    while (block.hasRemaining() && !released) {
                        track.write(block, block.remaining(), AudioTrack.WRITE_BLOCKING)
                    }
                }
            }
        } finally {
            runCatching { track.stop() }
            track.release()
        }
    }
}

/** Renders the mix (or a single stem when [onlyStem] >= 0) to a WAV file. */
@OptIn(UnstableApi::class)
fun exportWav(dir: File, params: MixParams, onlyStem: Int, applyTempoPitch: Boolean, out: File) {
    val mixer = StemMixer(dir, params.stems)
    val gains = if (onlyStem >= 0) FloatArray(params.stems.size) { if (it == onlyStem) 1f else 0f } else params.effectiveGains()
    val sonic = if (applyTempoPitch && params.needsSonic) newSonic(params) else null
    val block = ByteBuffer.allocateDirect(StemMixer.BLOCK * 4).order(ByteOrder.nativeOrder())
    val bytes = ByteArray(1 shl 16)
    try {
        WavWriter(out).use { w ->
            fun drain(buf: ByteBuffer) {
                while (buf.hasRemaining()) {
                    val n = minOf(buf.remaining(), bytes.size)
                    buf.get(bytes, 0, n)
                    w.write(bytes, 0, n)
                }
            }
            var p = 0L
            while (p < mixer.totalFrames) {
                val n = minOf(StemMixer.BLOCK.toLong(), mixer.totalFrames - p).toInt()
                mixer.mix(p, n, gains, block)
                p += n
                if (sonic != null) {
                    sonic.queueInput(block)
                    drain(sonic.output)
                } else {
                    drain(block)
                }
            }
            if (sonic != null) {
                sonic.queueEndOfStream()
                drain(sonic.output)
            }
        }
    } finally {
        mixer.close()
    }
}

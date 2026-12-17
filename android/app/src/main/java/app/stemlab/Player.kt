package app.stemlab

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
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
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.tanh

/** Manages Android AudioFocus and headphone/Bluetooth disconnect ("becoming noisy") events. */
object AudioSession {
    private var app: Context? = null
    private var am: AudioManager? = null
    private var focusReq: AudioFocusRequest? = null
    private var noisyRegistered = false
    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                Playback.engine?.pause()
            }
        }
    }
    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        // A call or another music app stops the song. Short sounds such as notifications only
        // "duck" (Android lowers the volume for a moment), so the rehearsal keeps going.
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> Playback.engine?.pause()
        }
    }

    fun init(ctx: Context) {
        if (app != null) return
        val a = ctx.applicationContext
        app = a
        am = a.getSystemService(AudioManager::class.java)
        focusReq = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setOnAudioFocusChangeListener(focusListener)
            .setWillPauseWhenDucked(false)
            .build()
    }

    @Synchronized
    fun onPlay(): Boolean {
        val manager = am ?: return true
        val req = focusReq ?: return true
        val granted = runCatching { manager.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED }
            .getOrDefault(true)
        if (granted && !noisyRegistered) {
            runCatching {
                app?.registerReceiver(noisyReceiver, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
                noisyRegistered = true
            }
        }
        return granted
    }

    @Synchronized
    fun onStop() {
        if (noisyRegistered) {
            runCatching { app?.unregisterReceiver(noisyReceiver) }
            noisyRegistered = false
        }
        val manager = am ?: return
        val req = focusReq ?: return
        runCatching { manager.abandonAudioFocusRequest(req) }
    }
}

/** Mixer settings shared by live playback and offline export. */
class MixParams(val stems: List<String>) {
    val gains = FloatArray(stems.size) { 1f }
    val muted = BooleanArray(stems.size)
    val solo = BooleanArray(stems.size)

    /** Muted by the [PlayMode], on top of the song's own mutes and never saved with the song. */
    val modeMuted = BooleanArray(stems.size)

    @Synchronized
    fun applyMode(mode: PlayMode) {
        for (i in stems.indices) modeMuted[i] = mode.mutes(stems[i], stems)
    }

    @Synchronized
    fun isMuted(i: Int) = muted[i] || modeMuted[i]

    @Synchronized
    fun setMuted(i: Int, on: Boolean) {
        modeMuted[i] = false
        muted[i] = on
    }
    @Volatile var speed = 1f
    @Volatile var semitones = 0

    @Synchronized
    fun effectiveGains(): FloatArray {
        val anySolo = solo.any { it }
        return FloatArray(stems.size) { if (isMuted(it) || (anySolo && !solo[it])) 0f else gains[it] }
    }

    val pitchFactor get() = 2f.pow(semitones / 12f)
    val needsSonic get() = speed != 1f || semitones != 0
}

/** Gentle soft-clipping above ~-0.7 dB so boosted stems saturate smoothly instead of harsh digital clipping. */
private fun softClipPcm16(v: Float): Short {
    val a = abs(v)
    if (a <= 30000f) return v.toInt().toShort()
    val limited = 30000f + 2767f * tanh(((a - 30000f) / 6000f).toDouble()).toFloat()
    val signed = if (v < 0f) -limited else limited
    return signed.toInt().coerceIn(-32768, 32767).toShort()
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
            out.putShort(softClipPcm16(acc[i]))
        }
        out.flip()
    }

    fun close() = files.forEach { runCatching { it.close() } }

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

    /** Current beat in a 4-beat bar (1..4), or 0 when paused or no beat grid exists. */
    fun currentBeatInBar(): Int {
        if (countBeat > 0) return countBeat
        if (!playing) return 0
        val b = grid?.beats ?: return 0
        if (b.isEmpty()) return 0
        val p = pos.get()
        val idx = b.binarySearch(p).let { if (it >= 0) it else -it - 2 }
        return if (idx < 0) 0 else (idx % 4) + 1
    }

    /** Marks a [bars]-bar loop starting at the current beat (or 8 s fallback when there is no grid). */
    fun setLoopBars(bars: Int = 4) {
        val p = pos.get()
        val b = grid?.beats
        if (b != null && b.size > 4) {
            val idx = b.binarySearch(p).let { if (it >= 0) it else (-it - 2).coerceAtLeast(0) }
            val endIdx = minOf(b.size - 1, idx + bars * 4)
            if (endIdx > idx) {
                loopA = b[idx]
                loopB = b[endIdx]
                return
            }
        }
        val a = p.coerceIn(0, (totalFrames - SAMPLE_RATE).coerceAtLeast(0))
        loopA = a
        loopB = minOf(totalFrames, a + bars * 2L * SAMPLE_RATE)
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
        if (!AudioSession.onPlay()) return
        if (!playing) countPending = countIn > 0 && grid != null
        playing = true
        synchronized(lock) { lock.notifyAll() }
    }

    fun pause() {
        playing = false
        AudioSession.onStop()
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
        AudioSession.onStop()
        synchronized(lock) { lock.notifyAll() }
        worker.join(1500)
    }

    private fun buildTrack(): AudioTrack {
        val minBuf = AudioTrack.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT
        )
        return AudioTrack.Builder()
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
    }

    /** Writes [buf] to [track] in responsive chunks, guarding against error/0 returns. Returns false if track died. */
    private fun writeAll(track: AudioTrack, buf: ByteBuffer, allowWhileStopping: Boolean = false): Boolean {
        while (buf.hasRemaining() && !released && (allowWhileStopping || (playing && seekTo < 0))) {
            val end = buf.limit()
            val chunk = minOf(buf.remaining(), 4096)
            buf.limit(buf.position() + chunk)
            val written = track.write(buf, chunk, AudioTrack.WRITE_BLOCKING)
            buf.limit(end)
            if (written == AudioTrack.ERROR_DEAD_OBJECT) return false
            if (written <= 0) {
                runCatching { Thread.sleep(10) }
                break
            }
        }
        return true
    }

    /** Plays the count-in at the tempo around the current position, following the chosen speed. */
    private fun runCountIn(track: AudioTrack): Boolean {
        val b = grid?.beats ?: return true
        if (b.size < 2) return true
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
                if (!writeAll(track, buf)) return false
                if (!playing || released || seekTo >= 0) return true
            }
            return true
        } finally {
            countBeat = 0
        }
    }

    private fun run() {
        var track = buildTrack()
        val block = ByteBuffer.allocateDirect(StemMixer.BLOCK * 4).order(ByteOrder.nativeOrder())
        var sonic: SonicAudioProcessor? = null
        var trackPlaying = false

        fun recreateTrack() {
            runCatching { track.stop() }
            runCatching { track.release() }
            track = buildTrack()
            trackPlaying = false
        }

        try {
            while (!released) {
                if (!playing) {
                    if (trackPlaying) { runCatching { track.pause() }; trackPlaying = false }
                    synchronized(lock) {
                        while (!playing && !released && seekTo < 0) lock.wait()
                    }
                }
                val s = seekTo
                if (s >= 0) {
                    seekTo = -1
                    pos.set(s)
                    runCatching { track.pause(); track.flush() }
                    trackPlaying = false
                    dirty = true
                }
                if (dirty) {
                    dirty = false
                    sonic = if (params.needsSonic) newSonic(params) else null
                }
                if (!playing || released) continue
                if (!trackPlaying) { runCatching { track.play() }; trackPlaying = true }
                if (countPending) {
                    countPending = false
                    if (!runCountIn(track)) recreateTrack()
                    continue
                }

                var p = pos.get()
                val a = loopA
                val b = loopB
                val looping = a in 0 until b
                val end = if (looping) minOf(b, totalFrames) else totalFrames
                if (p >= end) {
                    if (looping) {
                        sonic?.flush()
                        p = a
                        pos.set(a)
                    } else {
                        sonic?.let { sp ->
                            sp.queueEndOfStream()
                            writeAll(track, sp.output, allowWhileStopping = true)
                            sp.flush()
                        }
                        playing = false
                        AudioSession.onStop()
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
                val ok = if (sp != null) {
                    sp.queueInput(block)
                    writeAll(track, sp.output)
                } else {
                    writeAll(track, block)
                }
                if (!ok) recreateTrack()
            }
        } finally {
            runCatching { track.stop() }
            runCatching { track.release() }
            mixer.close()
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

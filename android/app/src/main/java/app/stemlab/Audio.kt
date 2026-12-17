package app.stemlab

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

const val SAMPLE_RATE = 44100
const val WAV_HEADER = 44

/** Stems produced by the separation on the phone. */
val STEM_FILES = listOf("drums", "bass", "other", "vocals")

/** Every stem id a song can have (songs separated on the PC have up to 7), in mixer order. */
val STEM_ORDER_IDS = listOf("vocals", "backing", "drums", "bass", "guitar", "piano", "other")

/** Songs separated on the phone call the guitar track "other"; PC songs have a real "guitar". */
fun stemLabel(id: String, stems: List<String>): String = when (id) {
    "vocals" -> tr("Vocais")
    "backing" -> "Backing"
    "drums" -> tr("Bateria")
    "bass" -> tr("Baixo")
    "guitar" -> tr("Guitarra")
    "piano" -> tr("Teclado")
    "other" -> if ("guitar" in stems) tr("Outros") else tr("Guitarra")
    else -> id
}

/** Which instrument the user plays: its stems start muted in every song. Kept per device. */
enum class PlayMode(private val pt: String, private val ptText: String) {
    ALL(tk("Padrão"), tk("Cada música abre como você a deixou.")),
    SINGER(tk("Cantor"), tk("Abre sem a voz principal.")),
    DRUMMER(tk("Baterista"), tk("Abre sem a bateria.")),
    BASSIST(tk("Baixista"), tk("Abre sem o baixo.")),
    GUITARIST(tk("Guitarrista"), tk("Abre sem a guitarra (base e solo juntas).")),
    KEYS(tk("Tecladista"), tk("Abre sem o piano e o teclado."));

    val label: String get() = tr(pt)
    val text: String get() = tr(ptText)

    fun mutes(id: String, stems: List<String>): Boolean = when (this) {
        ALL -> false
        SINGER -> id == "vocals"
        DRUMMER -> id == "drums"
        BASSIST -> id == "bass"
        // Songs separated on the phone keep the guitar in "other".
        GUITARIST -> id == "guitar" || (id == "other" && "guitar" !in stems)
        KEYS -> id == "piano"
    }
}

/** Sorts stem ids into the mixer order. */
fun orderedStems(stems: List<String>): List<String> = stems.sortedBy { STEM_ORDER_IDS.indexOf(it).let { i -> if (i < 0) 99 else i } }

/** Writes 16-bit stereo 44.1 kHz WAV, patching the header sizes on close. */
class WavWriter(private val file: File) : Closeable {
    private val out = BufferedOutputStream(FileOutputStream(file), 1 shl 16)
    private var dataBytes = 0L

    init {
        out.write(ByteArray(WAV_HEADER))
    }

    fun write(bytes: ByteArray, off: Int = 0, len: Int = bytes.size) {
        out.write(bytes, off, len)
        dataBytes += len
    }

    override fun close() {
        out.close()
        val h = ByteBuffer.allocate(WAV_HEADER).order(ByteOrder.LITTLE_ENDIAN)
        h.put("RIFF".toByteArray()).putInt((36 + dataBytes).toInt()).put("WAVE".toByteArray())
        h.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(2)
        h.putInt(SAMPLE_RATE).putInt(SAMPLE_RATE * 4).putShort(4).putShort(16)
        h.put("data".toByteArray()).putInt(dataBytes.toInt())
        RandomAccessFile(file, "rw").use { it.write(h.array()) }
    }
}

fun floatToPcm16(v: Float): Int {
    val s = (v * 32767f).toInt()
    return if (s > 32767) 32767 else if (s < -32768) -32768 else s
}

/**
 * Decodes any audio file Android can read into raw interleaved
 * 16-bit stereo PCM at 44.1 kHz. Returns the number of frames written.
 */
object Decoder {
    fun decodeToPcm(src: File, dst: File, onProgress: (Float) -> Unit): Long {
        val extractor = MediaExtractor()
        extractor.setDataSource(src.absolutePath)
        var trackIndex = -1
        var format: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val f = extractor.getTrackFormat(i)
            if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                trackIndex = i
                format = f
                break
            }
        }
        if (trackIndex < 0 || format == null) {
            extractor.release()
            throw IllegalArgumentException(tr("O arquivo não contém áudio"))
        }
        extractor.selectTrack(trackIndex)
        val durationUs =
            if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
        val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        codec.configure(format, null, null, 0)
        codec.start()

        var inRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) format.getInteger(MediaFormat.KEY_SAMPLE_RATE) else SAMPLE_RATE
        var inCh = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 2
        var pcmEncoding = android.media.AudioFormat.ENCODING_PCM_16BIT
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var frames = 0L

        // Linear-interpolation resampler state.
        var prevL = 0f
        var prevR = 0f
        var havePrev = false
        var t = 0.0

        val out = FileOutputStream(dst)
        // Converted frames are collected here and written in large blocks.
        val block = ByteArray(1 shl 16)
        var used = 0
        fun flush() { if (used > 0) { out.write(block, 0, used); used = 0 } }
        fun emit(l: Float, r: Float) {
            if (used + 4 > block.size) flush()
            val a = floatToPcm16(l)
            val b = floatToPcm16(r)
            block[used] = a.toByte(); block[used + 1] = (a shr 8).toByte()
            block[used + 2] = b.toByte(); block[used + 3] = (b shr 8).toByte()
            used += 4
            frames++
        }
        var copy = ByteArray(0)
        var lastProgress = -1

        try {
            while (true) {
                // Feed every free input buffer without waiting, then wait briefly for output.
                while (!inputDone) {
                    val idx = codec.dequeueInputBuffer(0)
                    if (idx < 0) break
                    run {
                        val buf = codec.getInputBuffer(idx)!!
                        val n = extractor.readSampleData(buf, 0)
                        if (n < 0) {
                            codec.queueInputBuffer(idx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(idx, 0, n, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val o = codec.dequeueOutputBuffer(info, if (inputDone) 10_000 else 2_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val f = codec.outputFormat
                    if (f.containsKey(MediaFormat.KEY_SAMPLE_RATE)) inRate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    if (f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) inCh = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    pcmEncoding = if (f.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                        f.getInteger(MediaFormat.KEY_PCM_ENCODING)
                    } else {
                        android.media.AudioFormat.ENCODING_PCM_16BIT
                    }
                } else if (o >= 0) {
                    val buf = codec.getOutputBuffer(o)!!.order(ByteOrder.nativeOrder())
                    buf.position(info.offset).limit(info.offset + info.size)
                    val step = inRate.toDouble() / SAMPLE_RATE
                    val bytesPerSample = when (pcmEncoding) {
                        android.media.AudioFormat.ENCODING_PCM_FLOAT -> 4
                        21 -> 3 // ENCODING_PCM_24BIT_PACKED (API 31+)
                        22 -> 4 // ENCODING_PCM_32BIT (API 31+)
                        else -> 2
                    }
                    val n = if (inCh > 0) info.size / (bytesPerSample * inCh) else 0
                    if (pcmEncoding == android.media.AudioFormat.ENCODING_PCM_16BIT && inCh == 2 && inRate == SAMPLE_RATE && ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN) {
                        // Already 16-bit stereo at 44.1 kHz: copy the bytes as they are.
                        flush()
                        if (copy.size < info.size) copy = ByteArray(info.size)
                        buf.get(copy, 0, info.size)
                        out.write(copy, 0, info.size)
                        frames += n
                    } else for (i in 0 until n) {
                        var l = 0f
                        var r = 0f
                        for (c in 0 until inCh) {
                            val v = when (pcmEncoding) {
                                android.media.AudioFormat.ENCODING_PCM_FLOAT -> buf.float
                                21 -> { // 24-bit signed little-endian packed
                                    val b0 = buf.get().toInt() and 0xFF
                                    val b1 = buf.get().toInt() and 0xFF
                                    val b2 = buf.get().toInt() // sign-extended
                                    ((b2 shl 16) or (b1 shl 8) or b0) / 8388608f
                                }
                                22 -> buf.int / 2147483648f
                                else -> buf.short / 32768f
                            }
                            if (c == 0) { l = v; r = v } else if (c == 1) r = v
                        }
                        if (inRate == SAMPLE_RATE) {
                            emit(l, r)
                        } else if (!havePrev) {
                            prevL = l; prevR = r; havePrev = true
                        } else {
                            while (t < 1.0) {
                                val ft = t.toFloat()
                                emit(prevL + (l - prevL) * ft, prevR + (r - prevR) * ft)
                                t += step
                            }
                            t -= 1.0
                            prevL = l; prevR = r
                        }
                    }
                    if (durationUs > 0) {
                        val pct = (100 * info.presentationTimeUs / durationUs).toInt().coerceIn(0, 100)
                        if (pct != lastProgress) { lastProgress = pct; onProgress(pct / 100f) }
                    }
                    codec.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
        } finally {
            runCatching { flush() }
            out.close()
            runCatching { codec.stop() }
            codec.release()
            extractor.release()
        }
        if (frames == 0L) throw IllegalStateException(tr("Não foi possível decodificar o áudio"))
        return frames
    }
}

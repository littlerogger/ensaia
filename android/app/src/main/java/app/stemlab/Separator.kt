package app.stemlab

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Runs HT-Demucs (ONNX, 4 stems) over a raw PCM file in fixed segments,
 * cross-fading the overlap between segments, and streams each stem to a WAV.
 */
class Separator(
    modelPath: String,
    threads: Int = Runtime.getRuntime().availableProcessors().coerceIn(2, 6),
    xnnpack: Boolean = false,
    affinity: String? = null,
) : Closeable {
    private val env = OrtEnvironment.getEnvironment()
    private val session: OrtSession

    init {
        val opts = OrtSession.SessionOptions()
        opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        if (xnnpack) {
            opts.addXnnpack(mapOf("intra_op_num_threads" to threads.toString()))
            opts.addConfigEntry("session.intra_op.allow_spinning", "0")
            opts.setIntraOpNumThreads(1)
        } else {
            opts.setIntraOpNumThreads(threads)
            if (affinity != null) opts.addConfigEntry("session.intra_op_thread_affinities", affinity)
        }
        session = env.createSession(modelPath, opts)
    }

    /**
     * [overlap] is how many samples consecutive segments share: [OVERLAP] (25%) gives the best result,
     * [FAST_OVERLAP] (10%) needs about 20% fewer segments and loses very little (measured 0.3 dB).
     */
    fun separate(mixPcm: File, outDir: File, overlap: Int = OVERLAP, onProgress: (Float) -> Unit) {
        val OVERLAP = overlap
        val STRIDE = N - overlap
        val total = mixPcm.length() / 4
        val chunks = maxOf(1L, (total - OVERLAP + STRIDE - 1) / STRIDE).toInt()

        val inBytes = ByteArray(N * 4)
        val inBuf = ByteBuffer.allocateDirect(2 * N * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        val stems = FloatArray(4 * 2 * N)
        val tails = Array(4) { FloatArray(2 * OVERLAP) }
        val outBytes = ByteArray(N * 4)
        val writers = STEM_FILES.map { WavWriter(File(outDir, "$it.wav")) }

        try {
            RandomAccessFile(mixPcm, "r").use { raf ->
                for (i in 0 until chunks) {
                    val start = i.toLong() * STRIDE
                    val avail = minOf(N.toLong(), total - start).toInt()
                    raf.seek(start * 4)
                    raf.readFully(inBytes, 0, avail * 4)
                    java.util.Arrays.fill(inBytes, avail * 4, inBytes.size, 0)
                    val sb = ByteBuffer.wrap(inBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                    for (k in 0 until N) {
                        inBuf.put(k, sb.get(2 * k) / 32768f)
                        inBuf.put(N + k, sb.get(2 * k + 1) / 32768f)
                    }
                    inBuf.rewind()

                    OnnxTensor.createTensor(env, inBuf, longArrayOf(1, 2, N.toLong())).use { tensor ->
                        session.run(mapOf("mix" to tensor)).use { result ->
                            val fb = (result[0] as OnnxTensor).floatBuffer
                            fb.get(stems)
                        }
                    }

                    val last = i == chunks - 1
                    val count = if (last) avail else STRIDE
                    for (s in 0 until 4) {
                        val base = s * 2 * N
                        val tail = tails[s]
                        var p = 0
                        for (k in 0 until count) {
                            var l = stems[base + k]
                            var r = stems[base + N + k]
                            if (i > 0 && k < OVERLAP) {
                                val f = k.toFloat() / OVERLAP
                                l = tail[k] * (1f - f) + l * f
                                r = tail[OVERLAP + k] * (1f - f) + r * f
                            }
                            val a = floatToPcm16(l)
                            val b = floatToPcm16(r)
                            outBytes[p++] = a.toByte(); outBytes[p++] = (a shr 8).toByte()
                            outBytes[p++] = b.toByte(); outBytes[p++] = (b shr 8).toByte()
                        }
                        writers[s].write(outBytes, 0, p)
                        if (!last) {
                            System.arraycopy(stems, base + STRIDE, tail, 0, OVERLAP)
                            System.arraycopy(stems, base + N + STRIDE, tail, OVERLAP, OVERLAP)
                        }
                    }
                    onProgress((i + 1f) / chunks)
                }
            }
        } finally {
            writers.forEach { it.close() }
        }
    }

    override fun close() {
        session.close()
    }

    companion object {
        const val N = 343980
        const val OVERLAP = N / 4
        const val FAST_OVERLAP = N / 10
        const val STRIDE = N - OVERLAP

        fun overlapFor(quality: String) = if (quality == "fast") FAST_OVERLAP else OVERLAP
    }
}

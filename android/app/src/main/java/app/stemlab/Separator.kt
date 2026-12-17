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
    threads: Int = autoProfile().threads,
    affinity: String? = autoProfile().affinity,
) : Closeable {
    private val env = OrtEnvironment.getEnvironment()
    private val session: OrtSession

    init {
        cleanupLegacyCache(modelPath)
        fun build(useAffinity: String?): OrtSession = OrtSession.SessionOptions().use { opts ->
            opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            opts.addConfigEntry("session.set_denormal_as_zero", "1")
            opts.setIntraOpNumThreads(threads)
            if (useAffinity != null) opts.addConfigEntry("session.intra_op_thread_affinities", useAffinity)
            env.createSession(modelPath, opts)
        }
        session = runCatching { build(affinity) }.getOrElse { err ->
            if (affinity == null) throw err
            Log.info("Separador: afinidade recusada (${err.message}), usando $threads threads sem afinidade")
            build(null)
        }
        Log.info("Separador: $threads threads" + (affinity?.let { " (núcleos rápidos: $it)" } ?: ""))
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
        val zeroBytes = ByteArray(N * 4)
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
                    var maxAbs = 0
                    for (k in 0 until N) {
                        val l = sb.get(2 * k).toInt()
                        val r = sb.get(2 * k + 1).toInt()
                        val al = if (l < 0) -l else l
                        val ar = if (r < 0) -r else r
                        if (al > maxAbs) maxAbs = al
                        if (ar > maxAbs) maxAbs = ar
                        inBuf.put(k, l / 32768f)
                        inBuf.put(N + k, r / 32768f)
                    }

                    val last = i == chunks - 1
                    val count = if (last) avail else STRIDE

                    // Skip completely silent chunks (intro/outro/gaps) with zero quality loss.
                    if (maxAbs <= 2) {
                        for (s in 0 until 4) {
                            val tail = tails[s]
                            if (i > 0) {
                                val fadeLen = minOf(OVERLAP, count)
                                var p = 0
                                for (k in 0 until fadeLen) {
                                    val w = 1f - k.toFloat() / OVERLAP
                                    val a = floatToPcm16(tail[k] * w)
                                    val b = floatToPcm16(tail[OVERLAP + k] * w)
                                    outBytes[p++] = a.toByte(); outBytes[p++] = (a shr 8).toByte()
                                    outBytes[p++] = b.toByte(); outBytes[p++] = (b shr 8).toByte()
                                }
                                if (p > 0) writers[s].write(outBytes, 0, p)
                                val rem = (count - fadeLen) * 4
                                if (rem > 0) writers[s].write(zeroBytes, 0, rem)
                            } else {
                                writers[s].write(zeroBytes, 0, count * 4)
                            }
                            java.util.Arrays.fill(tail, 0f)
                        }
                        onProgress((i + 1f) / chunks)
                        continue
                    }

                    inBuf.rewind()
                    OnnxTensor.createTensor(env, inBuf, longArrayOf(1, 2, N.toLong())).use { tensor ->
                        session.run(mapOf("mix" to tensor)).use { result ->
                            val fb = (result[0] as OnnxTensor).floatBuffer
                            fb.get(stems)
                        }
                    }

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

    data class CpuProfile(val threads: Int, val affinity: String?)

    companion object {
        const val N = 343980
        const val OVERLAP = N / 4
        const val FAST_OVERLAP = N / 10
        const val STRIDE = N - OVERLAP

        fun overlapFor(quality: String) = if (quality == "fast") FAST_OVERLAP else OVERLAP

        /** Removes large leftover serialized graph caches from earlier preview builds. */
        fun cleanupLegacyCache(modelPath: String) {
            for (suffix in listOf(".basic.onnx", ".basic.meta", ".basic.tmp", ".opt", ".opt.meta")) {
                runCatching { File("$modelPath$suffix").takeIf { it.exists() }?.delete() }
            }
        }

        /**
         * Detects asymmetric big.LITTLE ARM CPUs via sysfs max frequency and selects only the
         * Big/Prime cores so ONNX intra-op barriers do not stall waiting on slow Little cores.
         * ONNX Runtime expects 1-based processor IDs in `session.intra_op_thread_affinities`.
         */
        fun autoProfile(): CpuProfile {
            val total = Runtime.getRuntime().availableProcessors()
            val fallback = CpuProfile(total.coerceIn(2, 6), null)
            return runCatching {
                val freqs = (0 until total).mapNotNull { cpu ->
                    val f = File("/sys/devices/system/cpu/cpu$cpu/cpufreq/cpuinfo_max_freq")
                    f.takeIf { it.canRead() }?.readText()?.trim()?.toLongOrNull()?.let { cpu to it }
                }
                if (freqs.size < 4) return@runCatching fallback
                val maxF = freqs.maxOf { it.second }
                val minF = freqs.minOf { it.second }
                // Homogeneous CPU: no big/little split needed.
                if (minF >= (maxF * 0.90).toLong()) return@runCatching fallback
                // Pick Big + Prime cores (within 70% of peak frequency), sorted fastest first.
                val big = freqs.filter { it.second >= (maxF * 0.70).toLong() }
                    .sortedByDescending { it.second }
                    .map { it.first }
                    .take(6)
                if (big.size < 2) return@runCatching fallback
                // ONNX intra_op_thread_affinities takes (threads - 1) 1-based entries for the worker pool.
                val aff = big.drop(1).joinToString(";") { (it + 1).toString() }
                CpuProfile(big.size, aff)
            }.getOrDefault(fallback)
        }
    }
}

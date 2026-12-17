package app.stemlab

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.providers.NNAPIFlags
import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.EnumSet

/**
 * Runs HT-Demucs (ONNX, 4 stems) over a raw PCM file in fixed segments,
 * cross-fading the overlap between segments, and streams each stem to a WAV.
 */
class Separator(
    modelPath: String,
    threads: Int = autoProfile().threads,
    xnnpack: Boolean = false,
    affinity: String? = autoProfile().affinity,
    backend: String = if (xnnpack) BACKEND_XNNPACK else BACKEND_CPU,
) : Closeable {
    private val env = OrtEnvironment.getEnvironment()
    private val session: OrtSession
    val activeBackend: String

    init {
        val (s, used) = createSession(modelPath, threads, affinity, backend)
        session = s
        activeBackend = used
    }

    private fun createSession(modelPath: String, threads: Int, affinity: String?, requested: String): Pair<OrtSession, String> {
        val loadPath = ensureSimplifiedModel(modelPath)

        fun build(path: String, backend: String, useAffinity: String?): OrtSession {
            val opts = OrtSession.SessionOptions()
            opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            when (backend) {
                BACKEND_NNAPI -> {
                    opts.addNnapi(EnumSet.of(NNAPIFlags.USE_FP16))
                    opts.setIntraOpNumThreads(threads)
                }
                BACKEND_XNNPACK -> {
                    opts.addXnnpack(mapOf("intra_op_num_threads" to threads.toString()))
                    opts.addConfigEntry("session.intra_op.allow_spinning", "0")
                    opts.setIntraOpNumThreads(1)
                }
                else -> {
                    opts.setIntraOpNumThreads(threads)
                    if (useAffinity != null) opts.addConfigEntry("session.intra_op_thread_affinities", useAffinity)
                }
            }
            return env.createSession(path, opts)
        }

        // Try the requested backend first; fall back safely to Big-core CPU if NNAPI/XNNPACK/affinity fails.
        if (requested != BACKEND_CPU) {
            runCatching {
                val s = build(loadPath, requested, null)
                Log.info("Separador: motor=$requested, $threads threads")
                return s to requested
            }.onFailure { err ->
                Log.info("Separador: motor $requested indisponível (${err.message}), voltando para CPU")
            }
        }

        return runCatching {
            val s = build(loadPath, BACKEND_CPU, affinity)
            Log.info("Separador: motor=cpu, $threads threads" + (affinity?.let { " (big cores: $it)" } ?: ""))
            s to BACKEND_CPU
        }.getOrElse { firstErr ->
            if (affinity != null) {
                Log.info("Separador: afinidade recusada (${firstErr.message}), usando $threads threads sem afinidade")
                build(loadPath, BACKEND_CPU, null) to BACKEND_CPU
            } else {
                throw firstErr
            }
        }
    }

    /**
     * Runs a single 7.8s synthetic stereo chunk and returns elapsed ms, or throws if output is invalid (NaN/silent).
     * Used by the Settings speed test to validate and rank backends on the user's actual phone.
     */
    fun benchmarkOneChunkMs(): Long {
        val inBuf = ByteBuffer.allocateDirect(2 * N * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        for (k in 0 until N) {
            val v = kotlin.math.sin(k * 0.05).toFloat() * 0.25f
            inBuf.put(k, v)
            inBuf.put(N + k, v)
        }
        inBuf.rewind()
        val stems = FloatArray(4 * 2 * N)
        val t0 = System.nanoTime()
        OnnxTensor.createTensor(env, inBuf, longArrayOf(1, 2, N.toLong())).use { tensor ->
            session.run(mapOf("mix" to tensor)).use { result ->
                (result[0] as OnnxTensor).floatBuffer.get(stems)
            }
        }
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
        var peak = 0f
        var i = 0
        while (i < stems.size) {
            val v = stems[i]
            if (!v.isFinite()) error("saída inválida (NaN)")
            val a = if (v < 0f) -v else v
            if (a > peak) peak = a
            i += 64
        }
        if (peak < 1e-4f) error("saída silenciosa")
        return elapsedMs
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
    data class BenchResult(val backend: String, val ms: Long?, val error: String? = null)

    companion object {
        const val N = 343980
        const val OVERLAP = N / 4
        const val FAST_OVERLAP = N / 10
        const val STRIDE = N - OVERLAP

        const val BACKEND_CPU = "cpu"
        const val BACKEND_XNNPACK = "xnnpack"
        const val BACKEND_NNAPI = "nnapi"

        fun overlapFor(quality: String) = if (quality == "fast") FAST_OVERLAP else OVERLAP

        /**
         * Constant-folds the 24,917-node htdemucs.onnx down to ~1,444 hardware-independent nodes once
         * (using BASIC optimization) so CPU, XNNPACK, and NNAPI all load in < 1 second instead of ~40-60 s.
         */
        @Synchronized
        fun ensureSimplifiedModel(modelPath: String): String {
            val optFile = File("$modelPath.basic.onnx")
            val optMeta = File("$modelPath.basic.meta")
            val src = File(modelPath)
            val sig = "${src.length()}:${src.lastModified()}:basic122"
            if (optFile.exists() && optFile.length() > 0 && runCatching { optMeta.readText() == sig }.getOrDefault(false)) {
                return optFile.absolutePath
            }
            return runCatching {
                val tmp = File("$modelPath.basic.tmp")
                val env = OrtEnvironment.getEnvironment()
                val opts = OrtSession.SessionOptions()
                opts.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT)
                opts.setOptimizedModelFilePath(tmp.absolutePath)
                opts.setIntraOpNumThreads(1)
                env.createSession(modelPath, opts).close()
                if (tmp.exists() && tmp.length() > 0) {
                    tmp.renameTo(optFile)
                    optMeta.writeText(sig)
                    optFile.absolutePath
                } else modelPath
            }.getOrDefault(modelPath)
        }

        /**
         * Measures 1 chunk on CPU (Big cores), XNNPACK, and NNAPI (FP16) on this device.
         * Each backend is validated against NaN/silent output before being considered valid.
         */
        fun benchmarkBackends(modelPath: String, onStage: (String) -> Unit): List<BenchResult> {
            onStage(tr("Preparando modelo…"))
            ensureSimplifiedModel(modelPath)
            val results = ArrayList<BenchResult>()
            for (backend in listOf(BACKEND_CPU, BACKEND_XNNPACK, BACKEND_NNAPI)) {
                onStage(tr("Testando %s…", backendName(backend)))
                val r = runCatching {
                    Separator(modelPath, backend = backend).use { sep ->
                        if (sep.activeBackend != backend) error("não suportado")
                        val ms = sep.benchmarkOneChunkMs()
                        BenchResult(backend, ms)
                    }
                }.getOrElse { BenchResult(backend, null, it.message ?: it.javaClass.simpleName) }
                Log.info("Bench separador [$backend]: " + (r.ms?.let { "${it}ms" } ?: "falhou (${r.error})"))
                results.add(r)
            }
            return results
        }

        fun backendName(b: String): String = when (b) {
            BACKEND_XNNPACK -> "XNNPACK"
            BACKEND_NNAPI -> "NNAPI (GPU/NPU)"
            else -> "CPU"
        }

        /**
         * Detects asymmetric big.LITTLE ARM CPUs via sysfs max frequency and selects only the
         * Big/Prime cores so ONNX intra-op barriers do not stall waiting on slow Little cores.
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
                // ONNX intra_op_thread_affinities takes (threads - 1) entries for the worker pool.
                val aff = big.drop(1).joinToString(";")
                CpuProfile(big.size, aff)
            }.getOrDefault(fallback)
        }
    }
}

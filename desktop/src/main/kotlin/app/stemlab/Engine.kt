package app.stemlab

import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.Writer
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * The Python separation engine.
 *
 * Where it lives:
 *  - developer setup: the project folder (`engine/` + `.tools/pyenv-sep` + `.tools/sep-models`);
 *  - installed app: the scripts and uv.exe ship inside the app, and Python, its libraries (~5 GB) and the
 *    models (~1.6 GB) are downloaded to %LOCALAPPDATA%\Ensaia\engine the first time a song is separated.
 *
 * Once started, the engine stays open between songs with its models loaded, and closes after
 * [IDLE_MINUTES] without work so the video card memory is given back.
 */
object SepEngine {
    private const val IDLE_MINUTES = 10L

    private const val PYTHON = "3.14"
    private const val TORCH_CUDA_INDEX = "https://download.pytorch.org/whl/cu128"
    /** Exact versions of every library (pip freeze of a working setup), installed without resolving anything. */
    private const val LOCK = "requirements-lock.txt"

    private const val DIRECTML = "onnxruntime-directml==1.24.4"

    class Location(val python: File, val scripts: File, val models: File, val managed: Boolean)

    /** Folder with the app's bundled files (engine scripts, uv.exe), set by the packaged app. */
    private val resources: File? = System.getProperty("compose.application.resources.dir")?.let(::File)?.takeIf { it.isDirectory }

    val managedDir = File(System.getenv("LOCALAPPDATA") ?: Paths.home.path, "Ensaia\\engine")
    private val marker get() = File(managedDir, "ready.txt")

    private val dev: Location? by lazy {
        val root = Paths.engineRoot
        val python = File(root, ".tools/pyenv-sep/Scripts/python.exe")
        val scripts = File(root, "engine")
        if (python.exists() && File(scripts, "engine.py").exists()) Location(python, scripts, File(root, ".tools/sep-models"), false) else null
    }

    val location: Location
        get() = dev ?: Location(
            File(managedDir, "venv/Scripts/python.exe"),
            resources?.let { File(it, "engine") } ?: File(Paths.engineRoot, "engine"),
            File(managedDir, "models"),
            true,
        )

    /** True when separating needs no download of Python or its libraries (models may still be missing). */
    val installed: Boolean
        get() {
            val l = location
            if (!l.python.exists()) return false
            return !l.managed || marker.takeIf { it.exists() }?.readText()?.trim() == wantedVersion()
        }

    /** Whether the models a [quality] preset uses (see QUALITY in engine.py) were downloaded already. */
    fun modelsReady(quality: String = Prefs.quality): Boolean = buildList {
        add("htdemucs_6s.yaml")
        add("5c90dfd2-34c22ccb.th")
        if (quality != Quality.TURBO) add("model_bs_roformer_ep_317_sdr_12.9755.ckpt")
        if (quality == Quality.MAX) add("mel_band_roformer_karaoke_aufr33_viperx_sdr_10.1956.ckpt")
    }.all { File(location.models, it).exists() }

    val hasNvidia: Boolean by lazy {
        runCatching {
            val p = ProcessBuilder("nvidia-smi", "-L").redirectErrorStream(true).start()
            val out = p.inputStream.bufferedReader().readText()
            p.waitFor() == 0 && "GPU" in out
        }.getOrDefault(false)
    }

    /** Changes when the libraries to install change, so an app update reinstalls only when needed. */
    private fun wantedVersion(): String {
        val req = File(location.scripts, LOCK).takeIf { it.exists() }?.readText() ?: ""
        val text = "$PYTHON|${if (hasNvidia) "cuda" else "directml"}|$req"
        return MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }.take(16)
    }

    private fun uv(): String {
        resources?.let { File(it, "uv.exe") }?.takeIf { it.exists() }?.let { return it.path }
        File(System.getProperty("user.home"), ".local/bin/uv.exe").takeIf { it.exists() }?.let { return it.path }
        return "uv"
    }

    @Volatile private var installing: Process? = null

    /**
     * Downloads Python and the libraries into [managedDir]. [onProgress] gets a stage key and 0..1.
     * Runs on the caller's thread; [cancelInstall] stops it.
     */
    @Synchronized
    fun install(onProgress: (String, Float) -> Unit) {
        val l = location
        if (!l.managed || installed) return
        stop()
        managedDir.mkdirs()
        marker.delete()
        val cache = File(managedDir, "cache")
        val pyDir = File(managedDir, "python")
        val venv = File(managedDir, "venv")
        val env = mapOf(
            "UV_CACHE_DIR" to cache.path,
            "UV_PYTHON_INSTALL_DIR" to pyDir.path,
            "UV_PYTHON_PREFERENCE" to "only-managed",
            "UV_NO_CONFIG" to "1",
            "UV_HTTP_TIMEOUT" to "300",
        )
        val py = File(venv, "Scripts/python.exe").path
        val lock = File(l.scripts, LOCK)
        if (!lock.exists()) error(tr("Arquivo não encontrado: %s", lock.path))
        // The lock has the CUDA build of PyTorch (torch==x+cu128, from PyTorch's index). Without an NVIDIA
        // card the same versions come from PyPI, where the Windows builds run on the processor, and ONNX Runtime
        // is the DirectML build, which runs Demucs on AMD, Intel and other cards (see use_directml in engine.py).
        val req = File(managedDir, LOCK)
        req.writeText(if (hasNvidia) lock.readText() else lock.readText().replace("+cu128", "").replace(Regex("onnxruntime-gpu==\\S+"), DIRECTML))
        val torchIndex = if (hasNvidia) listOf("--extra-index-url", TORCH_CUDA_INDEX, "--index-strategy", "unsafe-best-match") else emptyList()
        // Rough sizes on disk while downloading, to show progress (uv itself prints no percentages).
        val expected = if (hasNvidia) 5_400_000_000L else 1_900_000_000L
        val steps = listOf(
            listOf(uv(), "venv", "--clear", "--python", PYTHON, venv.path),
            // --no-deps: install exactly the lock, so nothing gets swapped for a newer (e.g. CPU-only) build.
            listOf(uv(), "pip", "install", "--python", py, "--no-deps", "-r", req.path) + torchIndex,
        )
        var done = false
        val watcher = thread(isDaemon = true, name = "engine-install-progress") {
            while (!done) {
                val size = sizeOf(cache) + sizeOf(pyDir)
                onProgress("libs", (size.toFloat() / expected).coerceIn(0f, 0.97f))
                Thread.sleep(1000)
            }
        }
        try {
            onProgress("libs", 0f)
            for (cmd in steps) {
                val pb = ProcessBuilder(cmd).redirectErrorStream(true)
                pb.environment().putAll(env)
                val p = pb.start()
                installing = p
                val tail = ArrayDeque<String>()
                p.inputStream.bufferedReader().forEachLine { line ->
                    if (line.isNotBlank()) { tail.addLast(line); if (tail.size > 6) tail.removeFirst() }
                }
                val code = p.waitFor()
                installing = null
                if (code != 0) {
                    Log.error("Instalação do motor falhou (código $code):\n" + tail.joinToString("\n"))
                    error(tail.lastOrNull { "error" in it.lowercase() } ?: tail.lastOrNull() ?: "uv: código $code")
                }
            }
            marker.writeText(wantedVersion())
        } finally {
            done = true
            watcher.join(2000)
            installing = null
            cache.deleteRecursively()
        }
    }

    /** Downloads the models of a preset without separating anything (Settings' "download now"). */
    fun downloadModels(quality: String, onProgress: (String, Float) -> Unit) {
        val l = location
        val pb = ProcessBuilder(l.python.path, "-u", File(l.scripts, "engine.py").path, "--prepare", "--quality", quality, "--models", l.models.path)
            .redirectErrorStream(true)
        pb.environment()["PYTHONIOENCODING"] = "utf-8"
        val p = pb.start()
        val tail = ArrayDeque<String>()
        p.inputStream.bufferedReader(Charsets.UTF_8).forEachLine { line ->
            if (line.startsWith("DOWNLOAD ")) {
                val (done, total) = line.removePrefix("DOWNLOAD ").split(" ").map { it.toLongOrNull() ?: 0L }
                onProgress("download", if (total > 0) done.toFloat() / total else 0f)
            } else if (line.startsWith("DEVICE ")) {
                Prefs.engineDevice = line.removePrefix("DEVICE ").trim()
            } else if (line.isNotBlank() && !line.startsWith("PROGRESS")) {
                tail.addLast(line); if (tail.size > 6) tail.removeFirst()
            }
        }
        if (p.waitFor() != 0) {
            Log.error("Download dos modelos falhou:\n" + tail.joinToString("\n"))
            error(tail.lastOrNull { "Error" in it } ?: tail.lastOrNull() ?: "erro")
        }
    }

    fun cancelInstall() { installing?.destroyForcibly() }

    /** Removes everything downloaded (Python, libraries, models). */
    fun uninstall() {
        stop()
        managedDir.deleteRecursively()
    }

    private fun sizeOf(dir: File): Long = if (!dir.exists()) 0 else dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    // ---- The running engine ----

    private var proc: Process? = null
    private var reader: BufferedReader? = null
    private var writer: Writer? = null
    private val tail = ArrayDeque<String>()
    /** The process closed by [kill], so its end is not logged as a failure. */
    @Volatile private var killed: Process? = null
    private val idle = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "engine-idle").apply { isDaemon = true } }
    private var idleStop: ScheduledFuture<*>? = null

    init {
        Runtime.getRuntime().addShutdownHook(Thread { proc?.destroyForcibly() })
    }

    /** Starts the engine (if installed) so the models of [quality] load while the song is still downloading. */
    @Synchronized
    fun warmUp(quality: String) {
        idleStop?.cancel(false)
        if (proc?.isAlive == true || !installed) return
        val l = location
        val script = File(l.scripts, "engine.py")
        if (!script.exists()) error(tr("Motor de separação não encontrado em %s", l.scripts.path))
        val pb = ProcessBuilder(l.python.path, "-u", script.path, "--serve", "--quality", quality, "--models", l.models.path).redirectErrorStream(true)
        pb.environment()["PYTHONIOENCODING"] = "utf-8"
        val p = pb.start()
        proc = p
        reader = p.inputStream.bufferedReader(Charsets.UTF_8)
        writer = p.outputStream.writer(Charsets.UTF_8)
        tail.clear()
    }

    /**
     * Separates [source] into stems in [out]. [onProgress] gets a stage key (load, download, decode,
     * vocals, backing, instruments, save) and 0..1. Blocks until done.
     */
    fun separate(source: File, out: File, quality: String, onProgress: (String, Float) -> Unit) {
        synchronized(this) {
            warmUp(quality)
            val w = writer ?: error(tr("Motor de separação não iniciou"))
            w.write(JSONObject().put("src", source.absolutePath).put("out", out.absolutePath).put("quality", quality).toString() + "\n")
            w.flush()
        }
        val r = reader ?: error(tr("Motor de separação não iniciou"))
        try {
            while (true) {
                val line = r.readLine() ?: run {
                    val ended = synchronized(this) { proc.also { proc = null; reader = null; writer = null } }
                    if (ended == null || ended !== killed) Log.error("O motor de separação fechou:\n" + tail.joinToString("\n"))
                    error(tr("O motor de separação fechou: %s", tail.lastOrNull { "Error" in it } ?: tail.lastOrNull() ?: "?"))
                }
                when {
                    line.startsWith("PROGRESS ") -> {
                        val parts = line.removePrefix("PROGRESS ").split(" ")
                        onProgress(parts.getOrElse(1) { "" }, parts[0].toFloatOrNull() ?: 0f)
                    }
                    line.startsWith("DOWNLOAD ") -> {
                        val (done, total) = line.removePrefix("DOWNLOAD ").split(" ").map { it.toLongOrNull() ?: 0L }
                        onProgress("download", if (total > 0) done.toFloat() / total else 0f)
                    }
                    line.startsWith("DEVICE ") -> Prefs.engineDevice = line.removePrefix("DEVICE ").trim()
                    line.startsWith("DONE") -> return
                    line.startsWith("ERROR ") -> {
                        Log.error("Motor: $line\n" + tail.joinToString("\n"))
                        error(line.removePrefix("ERROR "))
                    }
                    line == "READY" -> {}
                    line.isNotBlank() -> { tail.addLast(line); if (tail.size > 8) tail.removeFirst() }
                }
            }
        } finally {
            scheduleStop()
        }
    }

    @Synchronized
    private fun scheduleStop() {
        idleStop?.cancel(false)
        idleStop = idle.schedule({ stop() }, IDLE_MINUTES, TimeUnit.MINUTES)
    }

    /** Asks the engine to finish (it exits when its input closes). */
    @Synchronized
    fun stop() {
        idleStop?.cancel(false)
        val p = proc ?: return
        runCatching { writer?.close() }
        proc = null; reader = null; writer = null
        thread(isDaemon = true) { if (!p.waitFor(20, TimeUnit.SECONDS)) p.destroyForcibly() }
    }

    /** Stops the song being separated right now. */
    fun kill() {
        val p = synchronized(this) { proc }
        killed = p
        p?.destroyForcibly()
    }
}

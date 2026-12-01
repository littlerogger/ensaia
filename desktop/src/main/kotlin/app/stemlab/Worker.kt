package app.stemlab

import java.io.File
import java.util.concurrent.LinkedBlockingQueue
import kotlin.concurrent.thread

/** Processes queued songs one at a time: download, separation by the Python engine, beat analysis. */
object Worker {
    private val queue = LinkedBlockingQueue<String>()
    private val pending = HashSet<String>()
    @Volatile var current: String? = null
        private set
    @Volatile private var process: Process? = null

    fun start() {
        Library.songs.value.filter { it.status == "queued" }.sortedBy { it.createdAt }.forEach { enqueue(it.id) }
        thread(name = "worker", isDaemon = true) {
            while (true) {
                val id = queue.take()
                synchronized(pending) { pending.remove(id) }
                current = id
                try { process(id) } finally { current = null }
            }
        }
    }

    fun enqueue(id: String) {
        synchronized(pending) { if (!pending.add(id)) return }
        queue.put(id)
    }

    /** Stops the song being processed (if [id] is it) and drops it from the queue. */
    fun cancel(id: String) {
        queue.remove(id)
        synchronized(pending) { pending.remove(id) }
        if (current == id) process?.destroyForcibly()
    }

    private fun report(id: String, stage: String, f: Float) = Library.setProgress(id, stage, f.coerceIn(0f, 1f))

    private fun process(id: String) {
        var song = Library.get(id) ?: return
        val dir = Library.dir(id)
        try {
            song = song.copy(status = "processing", error = null)
            Library.save(song)
            val source = Library.source(id)
            if (!source.exists()) {
                val url = song.url ?: error("Arquivo de áudio não encontrado")
                report(id, "Baixando", 0f)
                val part = File(dir, "source.part")
                YouTube.download(url, part) { report(id, "Baixando", it) }
                part.renameTo(source)
            }
            val cover = File(dir, Library.COVER)
            if (!cover.exists()) song.url?.let { u -> YouTube.coverFor(u)?.let { cover.writeBytes(it) } }
            separate(id, source, dir)
            if (Library.get(id) == null) return // deleted meanwhile
            val stems = ALL_STEMS.map { it.id }.filter { File(dir, "$it.flac").exists() }
            if (stems.isEmpty()) error("A separação não gerou faixas")
            song = song.copy(stems = stems)
            report(id, "Preparando faixas", 0f)
            StemCache.prepare(song) { report(id, "Preparando faixas", it) }
            val frames = StemCache.pcm(id, stems.first()).length() / 4
            report(id, "Analisando batidas", 0f)
            val bpm = runCatching { Beats.analyze(song).bpm }.getOrDefault(0f)
            source.delete()
            Library.save(song.copy(status = "done", durationMs = frames * 1000 / SAMPLE_RATE, bpm = bpm, error = null))
        } catch (t: Throwable) {
            if (Library.get(id) != null) Library.save(song.copy(status = "error", error = t.message ?: t.javaClass.simpleName))
        } finally {
            Library.clearProgress(id)
        }
    }

    private fun separate(id: String, source: File, out: File) {
        val root = Paths.engineRoot
        val python = File(root, ".tools/pyenv-sep/Scripts/python.exe")
        val script = File(root, "engine/engine.py")
        if (!python.exists() || !script.exists()) error("Motor de separação não encontrado em ${root.path}")
        report(id, "Carregando modelos", 0f)
        val pb = ProcessBuilder(python.path, "-u", script.path, source.path, out.path).redirectErrorStream(true)
        pb.environment()["PYTHONIOENCODING"] = "utf-8"
        val p = pb.start()
        process = p
        val tail = ArrayDeque<String>()
        try {
            p.inputStream.bufferedReader(Charsets.UTF_8).forEachLine { line ->
                if (line.startsWith("PROGRESS ")) {
                    val parts = line.removePrefix("PROGRESS ").split(" ", limit = 2)
                    val f = parts[0].toFloatOrNull() ?: 0f
                    val label = parts.getOrNull(1)?.substringBefore(" t=") ?: "Separando"
                    report(id, label, f)
                } else if (line.isNotBlank()) {
                    tail.addLast(line)
                    if (tail.size > 8) tail.removeFirst()
                }
            }
            val code = p.waitFor()
            if (code != 0) error("Erro na separação: ${tail.lastOrNull { "Error" in it } ?: tail.lastOrNull() ?: "código $code"}")
        } finally {
            process = null
        }
    }
}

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

    /** The song being processed, once the user cancelled it. */
    @Volatile private var cancelled: String? = null
    private var timeLeft = TimeLeft()
    private class Cancelled : RuntimeException("cancelada")

    fun start() {
        Library.songs.value.filter { it.status == "queued" }.sortedBy { it.createdAt }.forEach { enqueue(it.id) }
        thread(name = "worker", isDaemon = true) {
            while (true) {
                val id = queue.take()
                synchronized(pending) { pending.remove(id) }
                current = id
                try { process(id) } finally { current = null; cancelled = null }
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
        if (current == id) { cancelled = id; SepEngine.cancelInstall(); SepEngine.kill() }
    }

    /** Updates the progress; throws [Cancelled] once the user cancelled this song, which stops the work. */
    private fun report(id: String, stage: String, f: Float) {
        if (cancelled == id) throw Cancelled()
        val fraction = f.coerceIn(0f, 1f)
        Library.setProgress(id, Progress.of(stage, fraction, qualityOf(id), stageLabel(stage), timeLeft.update(stage, fraction, System.currentTimeMillis())))
    }

    private fun process(id: String) {
        var song = Library.get(id) ?: return
        val dir = Library.dir(id)
        try {
            timeLeft = TimeLeft()
            song = song.copy(status = "processing", error = null)
            Library.save(song)
            // Load the models while the song downloads.
            runCatching { SepEngine.warmUp(qualityOf(id)) }
            val source = Library.source(id)
            if (!source.exists()) {
                val url = song.url ?: error(tr("Arquivo de áudio não encontrado"))
                report(id, "source", 0f)
                val part = File(dir, "source.part")
                YouTube.download(url, part) { report(id, "source", it) }
                part.renameTo(source)
            }
            val cover = File(dir, Library.COVER)
            if (!cover.exists()) song.url?.let { u -> YouTube.coverFor(u)?.let { cover.writeBytes(it) } }
            separate(id, source, dir)
            if (Library.get(id) == null) return // deleted meanwhile
            val stems = ALL_STEMS.map { it.id }.filter { File(dir, "$it.flac").exists() }
            if (stems.isEmpty()) error(tr("A separação não gerou faixas"))
            song = song.copy(stems = stems)
            report(id, "tracks", 0f)
            StemCache.prepare(song) { report(id, "tracks", it) }
            val frames = StemCache.pcm(id, stems.first()).length() / 4
            report(id, "beats", 0f)
            val bpm = runCatching { Beats.analyze(song).bpm }.getOrDefault(0f)
            val key = runCatching { Keys.analyze(song).name }.getOrDefault("")
            source.delete()
            Library.save(song.copy(status = "done", durationMs = frames * 1000 / SAMPLE_RATE, bpm = bpm, key = key, error = null))
        } catch (t: Throwable) {
            if (cancelled == id) { // on purpose, even when it shows up as the engine closing
                Log.info("\"${song.title}\" cancelada")
                if (Library.get(id) != null) Library.save(song.copy(status = "error", error = tr("Cancelada")))
                return
            }
            Log.error("Falha ao processar \"${song.title}\" ($id)", t)
            if (Library.get(id) != null) Library.save(song.copy(status = "error", error = t.message ?: t.javaClass.simpleName))
        } finally {
            Library.clearProgress(id)
        }
    }

    private fun separate(id: String, source: File, out: File) {
        if (!SepEngine.installed) SepEngine.install { stage, f -> report(id, stage, f) }
        SepEngine.separate(source, out, qualityOf(id)) { stage, f -> report(id, stage, f) }
    }

    fun qualityOf(id: String) = Quality.forSong(Library.get(id)?.quality ?: "", Prefs.quality, SepEngine.hasNvidia)

    /** Text shown for each step the engine reports. */
    fun stageLabel(stage: String): String = when (stage) {
        "source" -> tr("Baixando")
        "tracks" -> tr("Preparando faixas")
        "beats" -> tr("Analisando batidas")
        "libs" -> tr("Baixando o motor de separação (só na primeira vez)")
        "download" -> tr("Baixando os modelos (só na primeira vez)")
        "load" -> tr("Carregando modelos")
        "decode" -> tr("Lendo áudio")
        "vocals" -> tr("Separando a voz")
        "backing" -> tr("Separando os backing vocals")
        "instruments" -> tr("Separando os instrumentos")
        "save" -> tr("Salvando as faixas")
        else -> tr("Separando")
    }
}

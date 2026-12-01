package app.stemlab

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Keeps the phone in step with the Ensaia PC app on the home Wi-Fi: the PC library shows up here
 * (songs are downloaded only when asked), setlists and per-song settings follow the most recent edit.
 */
object Sync {
    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    private var pending: Job? = null
    private var loop: Job? = null

    /** What the library header shows: null when idle and fine. */
    val status = MutableStateFlow<String?>(null)
    /** Name of the PC last synced with, null when none answered. */
    val connected = MutableStateFlow<String?>(null)

    fun init(ctx: Context) {
        app = ctx.applicationContext
    }

    /** Syncs now and then every 30 s (every 4 s while the PC is separating a song for us). */
    fun startLoop() {
        if (loop?.isActive == true) return
        loop = scope.launch {
            while (true) {
                refreshNow()
                val waiting = Library.songs.value.any { it.status == "pc" }
                delay(if (waiting) 4_000 else 30_000)
            }
        }
    }

    fun stopLoop() {
        loop?.cancel()
        loop = null
    }

    fun refresh() {
        scope.launch { refreshNow() }
    }

    /** Local edits are pushed a moment later so a burst of changes goes in one request. */
    fun setlistsChanged() = debounce()
    fun settingsChanged() = debounce()

    private fun debounce() {
        if (!::app.isInitialized) return
        pending?.cancel()
        pending = scope.launch { delay(2_000); refreshNow() }
    }

    /** The PC to talk to: the chosen one, or the first that answers on the network. */
    private fun pc(): Remote.Pc? {
        Prefs.pc(app)?.let { return it }
        return runCatching { Remote.discover(1500).firstOrNull() }.getOrNull()?.also { Prefs.setPc(app, it) }
    }

    fun base(pc: Remote.Pc) = "http://${pc.host}:${pc.port}"

    suspend fun refreshNow() = lock.withLock {
        val pc = pc() ?: run { connected.value = null; return@withLock }
        try {
            val lib = getJson("${base(pc)}/library")
            connected.value = pc.name
            mergeSongs(pc, lib.getJSONArray("songs"))
            pushPull(pc)
            status.value = null
        } catch (t: Throwable) {
            // A chosen PC that stopped answering may have a new address: look again next time.
            connected.value = null
            runCatching { Remote.discover(1200).firstOrNull { it.name == pc.name } }.getOrNull()?.let { Prefs.setPc(app, it) }
        }
    }

    private fun mergeSongs(pc: Remote.Pc, songs: JSONArray) {
        val onPc = HashSet<String>()
        for (i in 0 until songs.length()) {
            val j = songs.getJSONObject(i)
            val id = j.getString("id")
            val pcStatus = j.getString("status")
            if (pcStatus == "error") continue
            onPc.add(id)
            val stems = j.optJSONArray("stems")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
            val done = pcStatus == "done" && stems.isNotEmpty()
            val local = Library.get(id)
            if (local == null || local.onPcOnly) {
                val s = Song(
                    id, j.getString("title"), j.optLong("durationMs"), if (done) "remote" else "pc",
                    createdAt = j.optLong("createdAt"), artist = j.optString("artist"), url = j.optString("url").ifEmpty { null },
                    stems = stems, origin = "pc", autoDownload = local?.autoDownload ?: false, sizeBytes = j.optLong("sizeBytes"),
                )
                if (local != s) Library.save(app, s)
                if (!done) Library.setProgress(id, j.optString("stage").ifEmpty { "Na fila do computador" }, j.optDouble("progress", 0.0).toFloat())
                else Library.clearProgress(id)
                if (j.optBoolean("hasCover") && !File(Library.dir(app, id), Library.COVER).exists()) {
                    runCatching { File(Library.dir(app, id), Library.COVER).writeBytes(getBytes("${base(pc)}/songs/$id/${Library.COVER}")) }
                }
                if (done && s.autoDownload) SeparationService.download(app, id)
            }
        }
        // Songs deleted on the PC disappear here unless they were downloaded.
        Library.songs.value.filter { it.onPcOnly && it.id !in onPc }.forEach {
            Library.clearProgress(it.id)
            Library.delete(app, it.id)
        }
    }

    private fun pushPull(pc: Remote.Pc) {
        val mixes = JSONObject()
        val want = JSONArray()
        Library.songs.value.filter { it.status == "done" && it.origin == "pc" }.forEach { s ->
            val f = File(Library.dir(app, s.id), "mix.json")
            val j = runCatching { JSONObject(f.readText()) }.getOrNull()
            if (j != null && j.has("updatedAt")) mixes.put(s.id, j) else want.put(s.id)
        }
        val req = JSONObject().put("setlists", Setlists.toJson()).put("deleted", Setlists.deletedJson())
            .put("mixes", mixes).put("want", want)
        val res = postJson("${base(pc)}/sync", req)
        Setlists.applySync(app, res.getJSONArray("setlists"), res.optJSONObject("deleted") ?: JSONObject())
        val got = res.optJSONObject("mixes") ?: return
        for (id in got.keys()) {
            val dir = Library.dir(app, id)
            if (!dir.isDirectory) continue
            File(dir, "mix.json").writeText(got.getJSONObject(id).toString())
            if (Playback.currentId == id) android.os.Handler(android.os.Looper.getMainLooper()).post {
                Playback.engine?.takeIf { Playback.currentId == id }?.let { SongSettings.load(dir, it); Playback.revision++ }
            }
        }
    }

    /** Hands a queued song to the PC. Returns the PC's id, or null when the PC is not reachable. */
    fun sendToPc(song: Song, source: File?): String? {
        val pc = pc() ?: return null
        return runCatching {
            if (song.url != null) {
                postJson("${base(pc)}/songs", JSONObject().put("title", song.title).put("artist", song.artist).put("url", song.url)).getString("id")
            } else {
                val f = source?.takeIf { it.exists() } ?: return null
                val q = "title=${URLEncoder.encode(song.title, "UTF-8")}&artist=${URLEncoder.encode(song.artist, "UTF-8")}"
                val c = open("${base(pc)}/upload?$q", "POST")
                c.doOutput = true
                c.setFixedLengthStreamingMode(f.length())
                c.outputStream.use { out -> f.inputStream().use { it.copyTo(out, 1 shl 16) } }
                json(c).getString("id")
            }
        }.getOrNull()
    }

    /** Downloads the stems of a PC song and turns them into the WAV files the player reads. */
    fun download(id: String, report: (String, Float) -> Unit) {
        val song = Library.get(id) ?: return
        val pc = pc() ?: error("Computador não encontrado no Wi-Fi")
        val dir = Library.dir(app, id).apply { mkdirs() }
        Library.save(app, song.copy(status = "downloading", autoDownload = false))
        try {
            val stems = song.stems
            stems.forEachIndexed { i, stem ->
                val flac = File(dir, "$stem.dl.flac")
                val c = open("${base(pc)}/songs/$id/$stem.flac")
                try {
                    if (c.responseCode != 200) error("Falha ao baixar ${stemLabel(stem, stems)} (HTTP ${c.responseCode})")
                    val total = c.contentLengthLong.coerceAtLeast(1)
                    var got = 0L
                    val buf = ByteArray(1 shl 16)
                    flac.outputStream().use { out ->
                        c.inputStream.use { input ->
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                got += n
                                report("Baixando do computador", (i + 0.8f * got / total) / stems.size)
                            }
                        }
                    }
                } finally { c.disconnect() }
                val pcm = File(dir, "$stem.pcm")
                Decoder.decodeToPcm(flac, pcm) { report("Preparando faixas", (i + 0.8f + 0.2f * it) / stems.size) }
                flac.delete()
                pcmToWav(pcm, File(dir, "$stem.wav"))
            }
            for (name in listOf("beats2.bin", "mix.json")) {
                runCatching { File(dir, name).writeBytes(getBytes("${base(pc)}/songs/$id/$name")) }
            }
            val frames = (File(dir, "${stems.first()}.wav").length() - WAV_HEADER) / 4
            Library.save(app, song.copy(status = "done", durationMs = frames * 1000 / SAMPLE_RATE, autoDownload = false))
        } catch (t: Throwable) {
            stems(dir).forEach { it.delete() }
            Library.save(app, song.copy(status = "remote", autoDownload = false))
            throw t
        }
    }

    /** Removes the downloaded stems; the song stays listed as available on the PC. */
    fun removeDownload(id: String) {
        val song = Library.get(id) ?: return
        stems(Library.dir(app, id)).forEach { it.delete() }
        Library.save(app, song.copy(status = "remote"))
    }

    private fun stems(dir: File) = (dir.listFiles() ?: emptyArray()).filter { it.name.endsWith(".wav") || it.name.endsWith(".pcm") || it.name.endsWith(".flac") }

    private fun pcmToWav(pcm: File, wav: File) {
        WavWriter(wav).use { w ->
            val buf = ByteArray(1 shl 16)
            pcm.inputStream().use { input ->
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    w.write(buf, 0, n)
                }
            }
        }
        pcm.delete()
    }

    // ---- HTTP helpers

    private fun open(url: String, method: String = "GET"): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 4_000
            readTimeout = 30_000
        }

    private fun json(c: HttpURLConnection): JSONObject = try {
        if (c.responseCode != 200) error("O computador respondeu HTTP ${c.responseCode}")
        JSONObject(c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) })
    } finally {
        c.disconnect()
    }

    private fun getJson(url: String) = json(open(url))

    private fun getBytes(url: String): ByteArray {
        val c = open(url)
        try {
            if (c.responseCode != 200) error("HTTP ${c.responseCode}")
            return c.inputStream.use { it.readBytes() }
        } finally { c.disconnect() }
    }

    private fun postJson(url: String, body: JSONObject): JSONObject {
        val c = open(url, "POST")
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        c.outputStream.use { it.write(body.toString().toByteArray()) }
        return json(c)
    }

    @Suppress("unused")
    private fun touch(f: File) = RandomAccessFile(f, "rw").close()
}

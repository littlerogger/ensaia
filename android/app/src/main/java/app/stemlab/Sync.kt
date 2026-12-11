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

    /** A PC answered but this phone is not allowed yet: tap to ask permission. */
    val needsPair = MutableStateFlow<Remote.Pc?>(null)

    /** Pairing in progress: (code shown on both screens, status: waiting | approved | refused | expired | error). */
    val pairing = MutableStateFlow<Pair<String, String>?>(null)

    @Volatile private var currentPc: Remote.Pc? = null

    private class Unpaired : Exception()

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
        val pc = Prefs.pc(app) ?: runCatching { Remote.discover(1500).firstOrNull() }.getOrNull()?.also { Prefs.setPc(app, it) }
        currentPc = pc
        return pc
    }

    fun base(pc: Remote.Pc) = "http://${pc.host}:${pc.port}"

    suspend fun refreshNow() = lock.withLock {
        val pc = pc() ?: run { connected.value = null; return@withLock }
        try {
            val lib = getJson("${base(pc)}/library")
            connected.value = pc.name
            needsPair.value = null
            mergeSongs(pc, lib.getJSONArray("songs"))
            pushPull(pc)
            status.value = null
        } catch (u: Unpaired) {
            connected.value = null
            needsPair.value = pc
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
                if (!done) Library.setProgress(id, j.optString("stage").ifEmpty { tr("Na fila do computador") }, j.optDouble("progress", 0.0).toFloat())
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

    /** Asks the PC to stop and delete a song this phone sent to it. True when the PC answered. */
    fun cancelOnPc(id: String): Boolean {
        val pc = pc() ?: return false
        return runCatching { postJson("${base(pc)}/songs/$id/cancel", JSONObject()) }.isSuccess
    }

    /** Hands a queued song to the PC. Returns the PC's id, or null when the PC is not reachable. */
    fun sendToPc(song: Song, source: File?): String? {
        val pc = pc() ?: return null
        return runCatching {
            if (song.url != null) {
                postJson("${base(pc)}/songs", JSONObject().put("title", song.title).put("artist", song.artist).put("url", song.url)
                    .put("quality", Prefs.pcQuality(app))).getString("id")
            } else {
                val f = source?.takeIf { it.exists() } ?: return null
                val q = "title=${URLEncoder.encode(song.title, "UTF-8")}&artist=${URLEncoder.encode(song.artist, "UTF-8")}&quality=${Prefs.pcQuality(app)}"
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
        val pc = pc() ?: error(tr("Computador não encontrado no Wi-Fi"))
        val dir = Library.dir(app, id).apply { mkdirs() }
        Library.save(app, song.copy(status = "downloading", autoDownload = false))
        val t0 = System.nanoTime()
        try {
            val stems = song.stems
            stems.forEachIndexed { i, stem ->
                val flac = File(dir, "$stem.dl.flac")
                val c = open("${base(pc)}/songs/$id/$stem.flac")
                try {
                    if (c.responseCode == 401) error(tr("Este celular não está autorizado no computador"))
                    if (c.responseCode != 200) error(tr("Falha ao baixar %s (HTTP %d)", stemLabel(stem, stems), c.responseCode))
                    val total = c.contentLengthLong.coerceAtLeast(1)
                    var got = 0L
                    val buf = ByteArray(1 shl 16)
                    timed("transferir $stem ${total / 1000} KB") { flac.outputStream().use { out ->
                        c.inputStream.use { input ->
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                got += n
                                report(tr("Baixando do computador"), (i + 0.8f * got / total) / stems.size)
                            }
                        }
                    } }
                } finally { c.disconnect() }
                val pcm = File(dir, "$stem.pcm")
                timed("converter $stem") {
                    Decoder.decodeToPcm(flac, pcm) { report(tr("Preparando faixas"), (i + 0.8f + 0.2f * it) / stems.size) }
                    flac.delete()
                    pcmToWav(pcm, File(dir, "$stem.wav"))
                }
            }
            for (name in listOf("beats2.bin", "mix.json")) {
                runCatching { File(dir, name).writeBytes(getBytes("${base(pc)}/songs/$id/$name")) }
            }
            val frames = (File(dir, "${stems.first()}.wav").length() - WAV_HEADER) / 4
            Library.save(app, song.copy(status = "done", durationMs = frames * 1000 / SAMPLE_RATE, autoDownload = false))
            Log.info("Tempo: receber do PC \"${song.title}\" (%d s de música) %.2fs".format(java.util.Locale.US, frames / SAMPLE_RATE, (System.nanoTime() - t0) / 1e9))
        } catch (t: Throwable) {
            // Failed or cancelled: drop what was half-downloaded, the song stays on the PC.
            stems(dir).forEach { it.delete() }
            dir.listFiles { f -> f.name.endsWith(".dl.flac") || f.name.endsWith(".pcm") }?.forEach { it.delete() }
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

    /** Asks the PC for permission; the PC shows a window with the same code the phone shows. */
    fun pair(pc: Remote.Pc) {
        scope.launch {
            try {
                val name = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".trim()
                val r = postJson("${base(pc)}/pair", JSONObject().put("deviceId", Prefs.deviceId(app)).put("name", name))
                val code = r.getString("code")
                val id = r.getString("requestId")
                pairing.value = code to "waiting"
                val deadline = System.currentTimeMillis() + 125_000
                while (System.currentTimeMillis() < deadline) {
                    delay(1_000)
                    val st = getJson("${base(pc)}/pair/$id")
                    when (st.getString("status")) {
                        "approved" -> {
                            Prefs.setToken(app, pc.name, st.getString("token"))
                            Prefs.setPc(app, pc)
                            pairing.value = code to "approved"
                            needsPair.value = null
                            refreshNow()
                            return@launch
                        }
                        "refused" -> { pairing.value = code to "refused"; return@launch }
                        "expired" -> { pairing.value = code to "expired"; return@launch }
                    }
                }
                pairing.value = code to "expired"
            } catch (t: Throwable) {
                pairing.value = "" to "error"
            }
        }
    }

    // ---- HTTP helpers

    private fun open(url: String, method: String = "GET"): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 4_000
            readTimeout = 30_000
            currentPc?.let { pc ->
                setRequestProperty("X-Ensaia-Device", Prefs.deviceId(app))
                Prefs.token(app, pc.name)?.let { setRequestProperty("X-Ensaia-Token", it) }
            }
        }

    private fun json(c: HttpURLConnection): JSONObject = try {
        if (c.responseCode == 401) throw Unpaired()
        if (c.responseCode != 200) error(tr("O computador respondeu HTTP %d", c.responseCode))
        JSONObject(c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) })
    } finally {
        c.disconnect()
    }

    private fun getJson(url: String) = json(open(url))

    private fun getBytes(url: String): ByteArray {
        val c = open(url)
        try {
            if (c.responseCode == 401) throw Unpaired()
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

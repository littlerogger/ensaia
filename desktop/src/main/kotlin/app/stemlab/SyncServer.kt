package app.stemlab

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.Executors
import kotlin.concurrent.thread

/**
 * The PC side of the phone sync, on the home network.
 *
 *   UDP 8758  "STEMLAB_DISCOVER" -> {"name", "port", "sync": 2}
 *   GET  /info
 *   GET  /library                      songs (done ones with stems) + setlists + deleted setlists
 *   GET  /songs/<id>/<file>            cover.jpg, beats2.bin, mix.json, <stem>.flac
 *   POST /sync                         {setlists, deleted, mixes:{id: mix}} -> merged setlists + newer PC mixes
 *   POST /songs                        {title, artist, url} -> queues a YouTube song on the PC
 *   POST /upload?title=..&artist=..    raw audio file -> queues it on the PC
 */
object SyncServer {
    const val HTTP_PORT = 8757
    private const val DISCOVERY_PORT = 8758
    private val name: String = runCatching { InetAddress.getLocalHost().hostName }.getOrDefault("PC")

    /** null while running fine, otherwise why the server could not start. */
    val problem = MutableStateFlow<String?>(null)

    /** Phones seen recently: address -> last contact time. */
    val phones = MutableStateFlow<Map<String, Long>>(emptyMap())

    fun start() {
        try {
            val server = HttpServer.create(InetSocketAddress(HTTP_PORT), 16)
            server.executor = Executors.newFixedThreadPool(6)
            server.createContext("/") { ex ->
                try {
                    phones.value = phones.value + (ex.remoteAddress.address.hostAddress to System.currentTimeMillis())
                    route(ex)
                } catch (t: Throwable) {
                    runCatching { sendJson(ex, 500, JSONObject().put("error", t.message ?: t.javaClass.simpleName)) }
                } finally {
                    ex.close()
                }
            }
            server.start()
        } catch (t: Throwable) {
            problem.value = "A porta $HTTP_PORT está ocupada. Feche o outro programa que usa essa porta e abra o Ensaia de novo."
            return
        }
        thread(name = "discovery", isDaemon = true) { discovery() }
    }

    private fun discovery() {
        runCatching {
            DatagramSocket(null).use { sock ->
                sock.reuseAddress = true
                sock.bind(InetSocketAddress(DISCOVERY_PORT))
                val reply = JSONObject().put("name", name).put("port", HTTP_PORT).put("sync", 2).toString().toByteArray()
                val buf = ByteArray(256)
                while (true) {
                    val p = DatagramPacket(buf, buf.size)
                    sock.receive(p)
                    if (String(p.data, 0, p.length).trim() == "STEMLAB_DISCOVER") {
                        sock.send(DatagramPacket(reply, reply.size, p.address, p.port))
                    }
                }
            }
        }.onFailure { problem.value = "A descoberta na rede (porta $DISCOVERY_PORT) não iniciou: ${it.message}" }
    }

    private fun route(ex: HttpExchange) {
        val path = ex.requestURI.path.trim('/').split('/')
        when {
            ex.requestMethod == "GET" && path == listOf("info") ->
                sendJson(ex, 200, JSONObject().put("name", name).put("sync", 2).put("stems", JSONArray(ALL_STEMS.map { it.id })))
            ex.requestMethod == "GET" && path == listOf("library") -> sendJson(ex, 200, library())
            ex.requestMethod == "GET" && path.size == 3 && path[0] == "songs" -> sendSongFile(ex, path[1], path[2])
            ex.requestMethod == "POST" && path == listOf("sync") -> sendJson(ex, 200, sync(JSONObject(body(ex))))
            ex.requestMethod == "POST" && path == listOf("songs") -> {
                val j = JSONObject(body(ex))
                val url = j.getString("url")
                val existing = Library.songs.value.firstOrNull { it.url == url }
                val song = existing ?: Library.addRemote(j.optString("title", "Música"), j.optString("artist"), url,
                    j.optString("thumb").takeIf { it.isNotEmpty() }?.let { runCatching { YouTube.fetchBytes(it) }.getOrNull() })
                if (existing == null) Worker.enqueue(song.id)
                sendJson(ex, 200, JSONObject().put("id", song.id))
            }
            ex.requestMethod == "POST" && path == listOf("upload") -> {
                val q = query(ex)
                val tmp = File.createTempFile("upload", ".bin")
                try {
                    ex.requestBody.use { input -> tmp.outputStream().use { input.copyTo(it, 1 shl 16) } }
                    val song = Library.importAs(tmp, q["title"] ?: "Música", q["artist"] ?: "")
                    Worker.enqueue(song.id)
                    sendJson(ex, 200, JSONObject().put("id", song.id))
                } finally { tmp.delete() }
            }
            else -> sendJson(ex, 404, JSONObject().put("error", "not found"))
        }
    }

    private fun library(): JSONObject {
        val songs = JSONArray()
        Library.songs.value.forEach { s ->
            val j = Library.toJson(s)
            val dir = Library.dir(s.id)
            j.put("hasCover", File(dir, Library.COVER).exists())
            j.put("mixUpdatedAt", runCatching { JSONObject(File(dir, "mix.json").readText()).optLong("updatedAt") }.getOrDefault(0L))
            j.put("sizeBytes", s.stems.sumOf { File(dir, "$it.flac").length() })
            Library.progress.value[s.id]?.let { (stage, f) -> j.put("stage", stage).put("progress", f.toDouble()) }
            songs.put(j)
        }
        return JSONObject().put("songs", songs).put("setlists", Setlists.toJson()).put("deleted", Setlists.deletedJson())
    }

    /** Last edit wins for every setlist and every song's mixer settings. */
    private fun sync(req: JSONObject): JSONObject {
        req.optJSONArray("setlists")?.let { Setlists.merge(it, req.optJSONObject("deleted") ?: JSONObject()) }
        val out = JSONObject()
        val mixes = req.optJSONObject("mixes") ?: JSONObject()
        for (id in mixes.keys()) {
            val dir = Library.dir(id)
            if (!dir.isDirectory) continue
            val theirs = mixes.getJSONObject(id)
            val file = File(dir, "mix.json")
            val mine = runCatching { JSONObject(file.readText()) }.getOrNull()
            val mineAt = mine?.optLong("updatedAt") ?: 0L
            val theirsAt = theirs.optLong("updatedAt")
            when {
                theirsAt > mineAt -> {
                    file.writeText(theirs.toString())
                    if (Playback.song?.id == id) Playback.reloadSettings()
                }
                mine != null && mineAt > theirsAt -> out.put(id, mine)
            }
        }
        // Mixes of songs the phone has but did not send (never touched there).
        req.optJSONArray("want")?.let { a ->
            for (i in 0 until a.length()) {
                val id = a.getString(i)
                if (out.has(id) || mixes.has(id)) continue
                runCatching { JSONObject(File(Library.dir(id), "mix.json").readText()) }.getOrNull()?.let { out.put(id, it) }
            }
        }
        return JSONObject().put("setlists", Setlists.toJson()).put("deleted", Setlists.deletedJson()).put("mixes", out)
    }

    private fun sendSongFile(ex: HttpExchange, id: String, file: String) {
        val allowed = file == Library.COVER || file == "beats2.bin" || file == "mix.json" ||
            (file.endsWith(".flac") && ALL_STEMS.any { "${it.id}.flac" == file })
        val f = File(Library.dir(id), file)
        if (!allowed || id.contains("..") || !f.isFile) return sendJson(ex, 404, JSONObject().put("error", "not found"))
        val type = when {
            file.endsWith(".flac") -> "audio/flac"
            file.endsWith(".jpg") -> "image/jpeg"
            file.endsWith(".json") -> "application/json"
            else -> "application/octet-stream"
        }
        ex.responseHeaders.add("Content-Type", type)
        ex.sendResponseHeaders(200, f.length())
        ex.responseBody.use { out -> f.inputStream().use { it.copyTo(out, 1 shl 16) } }
    }

    private fun body(ex: HttpExchange) = ex.requestBody.use { it.readBytes().toString(Charsets.UTF_8) }

    private fun query(ex: HttpExchange): Map<String, String> =
        (ex.requestURI.rawQuery ?: "").split('&').filter { '=' in it }.associate {
            val (k, v) = it.split('=', limit = 2)
            java.net.URLDecoder.decode(k, "UTF-8") to java.net.URLDecoder.decode(v, "UTF-8")
        }

    private fun sendJson(ex: HttpExchange, code: Int, j: JSONObject) {
        val b = j.toString().toByteArray()
        ex.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
        ex.sendResponseHeaders(code, b.size.toLong())
        ex.responseBody.use { it.write(b) }
    }
}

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
 *   UDP 8758  "STEMLAB_DISCOVER" -> {"name", "port", "sync": 3}
 *   GET  /info
 *   POST /pair                         {deviceId, name} -> {requestId, code}; the PC asks the user
 *   GET  /pair/<requestId>             -> {status: waiting|approved|refused|expired, token}
 *
 * Everything below needs the headers X-Ensaia-Device and X-Ensaia-Token of a paired phone.
 *   GET  /library                      songs (done ones with stems) + setlists + deleted setlists
 *   GET  /songs/<id>/<file>            cover.jpg, beats2.bin, mix.json, <stem>.flac
 *   POST /sync                         {setlists, deleted, mixes:{id: mix}} -> merged setlists + newer PC mixes
 *   POST /songs                        {title, artist, url} -> queues a YouTube song on the PC
 *   POST /upload?title=..&artist=..    raw audio file -> queues it on the PC
 */
object SyncServer {
    const val HTTP_PORT = 8757
    /** Largest audio file a phone may send for separation. */
    private const val MAX_UPLOAD = 300L * 1024 * 1024
    /** Largest JSON body (sync, pairing, new song). */
    private const val MAX_JSON = 4L * 1024 * 1024
    private const val DISCOVERY_PORT = 8758
    private val name: String = runCatching { InetAddress.getLocalHost().hostName }.getOrDefault("PC")

    /** null while running fine, otherwise why the server could not start. */
    val problem = MutableStateFlow<String?>(null)

    /** Phones seen recently: address -> last contact time. */
    val phones = MutableStateFlow<Map<String, Long>>(emptyMap())

    fun start() {
        try {
            listen(InetSocketAddress(HTTP_PORT))
        } catch (t: Throwable) {
            Log.error("Servidor do celular não iniciou", t)
            problem.value = "A porta $HTTP_PORT está ocupada. Feche o outro programa que usa essa porta e abra o Ensaia de novo."
            return
        }
        thread(name = "discovery", isDaemon = true) { discovery() }
    }

    /** Answers the phones at [address]. */
    internal fun listen(address: InetSocketAddress): HttpServer {
        val server = HttpServer.create(address, 16)
        server.executor = Executors.newFixedThreadPool(6)
        server.createContext("/") { ex ->
            try {
                route(ex)
            } catch (t: Throwable) {
                Log.error("Servidor do celular: ${ex.requestMethod} ${ex.requestURI.path}", t)
                runCatching { sendJson(ex, 500, JSONObject().put("error", t.message ?: t.javaClass.simpleName)) }
            } finally {
                ex.close()
            }
        }
        server.start()
        return server
    }

    private fun discovery() {
        runCatching {
            DatagramSocket(null).use { sock ->
                sock.reuseAddress = true
                sock.bind(InetSocketAddress(DISCOVERY_PORT))
                val reply = JSONObject().put("name", name).put("port", HTTP_PORT).put("sync", 3).toString().toByteArray()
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
        // Open to anyone on the network: who this PC is, and asking to pair.
        when {
            ex.requestMethod == "GET" && path == listOf("info") ->
                return sendJson(ex, 200, JSONObject().put("name", name).put("sync", 3).put("stems", JSONArray(ALL_STEMS.map { it.id }))
                    .put("paired", Devices.check(ex.requestHeaders.getFirst("X-Ensaia-Device"), ex.requestHeaders.getFirst("X-Ensaia-Token"))))
            ex.requestMethod == "POST" && path == listOf("pair") -> {
                val j = JSONObject(body(ex))
                val r = Devices.request(j.getString("deviceId").take(64), j.optString("name"), ex.remoteAddress.address.hostAddress)
                    ?: return sendJson(ex, 429, JSONObject().put("error", "busy"))
                PairPrompt.show()
                return sendJson(ex, 200, JSONObject().put("requestId", r.id).put("code", r.code).put("name", name))
            }
            ex.requestMethod == "GET" && path.size == 2 && path[0] == "pair" -> {
                val a = Devices.answer(path[1])
                val st = when {
                    a == null && Devices.isWaiting(path[1]) -> JSONObject().put("status", "waiting")
                    a == null -> JSONObject().put("status", "expired")
                    a.isEmpty() -> JSONObject().put("status", "refused")
                    else -> JSONObject().put("status", "approved").put("token", a)
                }
                return sendJson(ex, 200, st)
            }
        }
        // Everything else only for paired phones.
        if (!Devices.check(ex.requestHeaders.getFirst("X-Ensaia-Device"), ex.requestHeaders.getFirst("X-Ensaia-Token"))) {
            return sendJson(ex, 401, JSONObject().put("error", "unpaired"))
        }
        phones.value = phones.value + (ex.remoteAddress.address.hostAddress to System.currentTimeMillis())
        when {
            ex.requestMethod == "GET" && path == listOf("library") -> sendJson(ex, 200, library())
            ex.requestMethod == "GET" && path.size == 3 && path[0] == "songs" -> sendSongFile(ex, path[1], path[2])
            ex.requestMethod == "POST" && path == listOf("sync") -> sendJson(ex, 200, sync(JSONObject(body(ex))))
            ex.requestMethod == "POST" && path == listOf("songs") -> {
                val j = JSONObject(body(ex))
                val url = j.getString("url")
                val existing = Library.songs.value.firstOrNull { it.url == url }
                val song = existing ?: Library.addRemote(j.optString("title", "Música"), j.optString("artist"), url,
                    j.optString("thumb").takeIf { it.isNotEmpty() }?.let { runCatching { YouTube.fetchBytes(it) }.getOrNull() },
                    Quality.parse(j.optString("quality")))
                if (existing == null) Worker.enqueue(song.id)
                sendJson(ex, 200, JSONObject().put("id", song.id))
            }
            ex.requestMethod == "POST" && path.size == 3 && path[0] == "songs" && path[2] == "cancel" -> {
                // The phone gave up on a song it sent: stop it and forget it.
                val id = path[1]
                if (Library.get(id) != null) { Worker.cancel(id); Library.delete(id) }
                sendJson(ex, 200, JSONObject().put("ok", true))
            }
            ex.requestMethod == "POST" && path == listOf("upload") -> {
                val q = query(ex)
                val declared = ex.requestHeaders.getFirst("Content-Length")?.toLongOrNull() ?: -1
                if (declared > MAX_UPLOAD) return sendJson(ex, 413, JSONObject().put("error", "Arquivo grande demais (máximo 300 MB)"))
                val tmp = File.createTempFile("upload", ".bin")
                try {
                    var total = 0L
                    ex.requestBody.use { input ->
                        tmp.outputStream().use { out ->
                            val buf = ByteArray(1 shl 16)
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                total += n
                                if (total > MAX_UPLOAD) return sendJson(ex, 413, JSONObject().put("error", "Arquivo grande demais (máximo 300 MB)"))
                                out.write(buf, 0, n)
                            }
                        }
                    }
                    if (total == 0L) return sendJson(ex, 400, JSONObject().put("error", "Arquivo vazio"))
                    val song = Library.importAs(tmp, q["title"] ?: "Música", q["artist"] ?: "", Quality.parse(q["quality"]))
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
            Library.progress.value[s.id]?.let { p -> j.put("stage", p.label).put("progress", p.fraction.toDouble()) }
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

    /** Reads a JSON body, refusing anything larger than [MAX_JSON]. */
    private fun body(ex: HttpExchange): String = ex.requestBody.use { input ->
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(1 shl 14)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            if (out.size() > MAX_JSON) error("Pedido grande demais")
        }
        out.toString(Charsets.UTF_8)
    }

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

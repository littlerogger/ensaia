package app.stemlab

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.SocketTimeoutException
import java.net.URL

/** Where the separation runs, and which computer was picked. */
object Prefs {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun usePc(ctx: Context) = sp(ctx).getBoolean("usePc", false)
    fun setUsePc(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("usePc", v).apply()

    /** Separation preset asked of the PC for songs sent from here: max, balanced or fast. */
    fun pcQuality(ctx: Context) = sp(ctx).getString("pcQuality", "max") ?: "max"
    fun setPcQuality(ctx: Context, v: String) = sp(ctx).edit().putString("pcQuality", v).apply()

    /** Separation preset when the phone separates by itself: max or fast. */
    fun phoneQuality(ctx: Context) = sp(ctx).getString("phoneQuality", "max") ?: "max"
    fun setPhoneQuality(ctx: Context, v: String) = sp(ctx).edit().putString("phoneQuality", v).apply()

    /** ONNX execution provider on the phone: cpu, xnnpack, or nnapi (FP16 GPU/NPU). */
    fun phoneBackend(ctx: Context) = sp(ctx).getString("phoneBackend", "cpu") ?: "cpu"
    fun setPhoneBackend(ctx: Context, v: String) = sp(ctx).edit().putString("phoneBackend", v).apply()

    /** Latest isolated speed test summary string (e.g. "cpu=12300;xnnpack=9800;nnapi=-1"). */
    fun lastBenchRaw(ctx: Context): String? = sp(ctx).getString("lastBenchRaw", null)
    fun setLastBenchRaw(ctx: Context, v: String?) =
        sp(ctx).edit().apply { if (v == null) remove("lastBenchRaw") else putString("lastBenchRaw", v) }.apply()

    /** Whether NNAPI failed on this phone during the last isolated benchmark. */
    fun nnapiFailed(ctx: Context) = sp(ctx).getBoolean("nnapiFailed", false)
    fun setNnapiFailed(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("nnapiFailed", v).apply()

    /** Last song played and the frame it was at, for the "continue" card. */
    fun last(ctx: Context): Pair<String, Long>? =
        sp(ctx).getString("lastId", null)?.let { it to sp(ctx).getLong("lastPos", 0) }

    fun setLast(ctx: Context, id: String, pos: Long) =
        sp(ctx).edit().putString("lastId", id).putLong("lastPos", pos).apply()

    /** Whether opening a song starts playback right away. */
    fun autoPlay(ctx: Context) = sp(ctx).getBoolean("autoPlay", true)
    fun setAutoPlay(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("autoPlay", v).apply()

    /** Count-in used for every song (0 off, 1 = 4 beats, 2 = 8 beats); a song's own choice is kept when this is off. */
    fun countIn(ctx: Context) = sp(ctx).getInt("countIn", 0).coerceIn(0, 2)
    fun setCountIn(ctx: Context, v: Int) = sp(ctx).edit().putInt("countIn", v.coerceIn(0, 2)).apply()

    fun playMode(ctx: Context): PlayMode =
        PlayMode.entries.firstOrNull { it.name == sp(ctx).getString("playMode", null) } ?: PlayMode.ALL
    fun setPlayMode(ctx: Context, m: PlayMode) = sp(ctx).edit().putString("playMode", m.name).apply()

    fun pc(ctx: Context): Remote.Pc? {
        val host = sp(ctx).getString("pcHost", null) ?: return null
        return Remote.Pc(sp(ctx).getString("pcName", host) ?: host, host, sp(ctx).getInt("pcPort", Remote.HTTP_PORT))
    }

    /** Random id of this phone, sent when pairing and with every request to the PC. */
    fun deviceId(ctx: Context): String = sp(ctx).getString("deviceId", null)
        ?: java.util.UUID.randomUUID().toString().also { sp(ctx).edit().putString("deviceId", it).apply() }

    /** Token the PC gave this phone when the user allowed it, per PC name. */
    fun token(ctx: Context, pcName: String): String? = sp(ctx).getString("token:$pcName", null)
    fun setToken(ctx: Context, pcName: String, token: String?) =
        sp(ctx).edit().apply { if (token == null) remove("token:$pcName") else putString("token:$pcName", token) }.apply()

    fun setPc(ctx: Context, pc: Remote.Pc) =
        sp(ctx).edit().putString("pcHost", pc.host).putString("pcName", pc.name).putInt("pcPort", pc.port).apply()
}

/** Client for the Ensaia PC app on the local network. */
object Remote {
    const val HTTP_PORT = 8757
    private const val DISCOVERY_PORT = 8758
    private val QUERY = "STEMLAB_DISCOVER".toByteArray()

    data class Pc(val name: String, val host: String, val port: Int)

    /** Broadcasts a query and collects the computers that answer within [waitMs]. */
    fun discover(waitMs: Int = 1200): List<Pc> {
        val found = LinkedHashMap<String, Pc>()
        DatagramSocket().use { sock ->
            sock.broadcast = true
            val targets = HashSet<InetAddress>()
            targets.add(InetAddress.getByName("255.255.255.255"))
            runCatching {
                for (ni in NetworkInterface.getNetworkInterfaces()) {
                    if (!ni.isUp || ni.isLoopback) continue
                    ni.interfaceAddresses.mapNotNullTo(targets) { it.broadcast }
                }
            }
            for (t in targets) runCatching { sock.send(DatagramPacket(QUERY, QUERY.size, t, DISCOVERY_PORT)) }
            val buf = ByteArray(512)
            val deadline = System.currentTimeMillis() + waitMs
            while (true) {
                val left = (deadline - System.currentTimeMillis()).toInt()
                if (left <= 0) break
                sock.soTimeout = left
                try {
                    val p = DatagramPacket(buf, buf.size)
                    sock.receive(p)
                    val j = JSONObject(String(p.data, 0, p.length))
                    val host = p.address.hostAddress ?: continue
                    found[host] = Pc(j.optString("name", host), host, j.optInt("port", HTTP_PORT))
                } catch (_: SocketTimeoutException) {
                    break
                } catch (_: Exception) {
                }
            }
        }
        return found.values.toList()
    }

    private fun open(url: String, method: String = "GET"): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 4_000
            readTimeout = 30_000
        }

    private fun json(c: HttpURLConnection): JSONObject = try {
        if (c.responseCode != 200) error(tr("O computador respondeu HTTP %d", c.responseCode))
        JSONObject(c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) })
    } finally {
        c.disconnect()
    }

    /**
     * Sends the decoded mix to the computer, waits for the separation and downloads the four stems.
     * [onProgress] gets a stage label and a 0..1 fraction.
     */
    fun separate(pc: Pc, mixPcm: File, outDir: File, onProgress: (String, Float) -> Unit) {
        val base = "http://${pc.host}:${pc.port}"
        val size = mixPcm.length()

        onProgress(tr("Enviando ao computador"), 0f)
        val up = open("$base/jobs", "POST")
        up.doOutput = true
        up.setFixedLengthStreamingMode(size)
        up.setRequestProperty("Content-Type", "application/octet-stream")
        up.outputStream.use { out ->
            val buf = ByteArray(1 shl 16)
            var sent = 0L
            mixPcm.inputStream().use { input ->
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    sent += n
                    onProgress(tr("Enviando ao computador"), sent.toFloat() / size)
                }
            }
        }
        val id = json(up).getString("id")

        try {
            while (true) {
                val st = json(open("$base/jobs/$id"))
                when (st.getString("status")) {
                    "done" -> break
                    "error" -> error(tr("Erro no computador: %s", st.optString("error")))
                }
                onProgress(tr("Separando no computador"), st.optDouble("progress", 0.0).toFloat())
                Thread.sleep(300)
            }
            STEM_FILES.forEachIndexed { i, name ->
                val c = open("$base/jobs/$id/$name.wav")
                try {
                    if (c.responseCode != 200) error(tr("Falha ao baixar a faixa %s (HTTP %d)", name, c.responseCode))
                    val total = c.contentLengthLong.coerceAtLeast(1)
                    var got = 0L
                    val buf = ByteArray(1 shl 16)
                    File(outDir, "$name.wav").outputStream().use { out ->
                        c.inputStream.use { input ->
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                got += n
                                onProgress(tr("Recebendo faixas"), (i + got.toFloat() / total) / STEM_FILES.size)
                            }
                        }
                    }
                    if (got != total) error(tr("Faixa %s incompleta", name))
                } finally {
                    c.disconnect()
                }
            }
        } finally {
            runCatching { open("$base/jobs/$id", "DELETE").let { it.responseCode; it.disconnect() } }
        }
    }
}

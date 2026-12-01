package app.stemlab

import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID

/**
 * Phones allowed to sync with this PC. A new phone asks to pair, the PC shows a window with a
 * 4-digit code (the phone shows the same code) and the user allows or refuses. An allowed phone
 * gets a random token it sends with every request; only a hash of it is stored here.
 */
object Devices {
    data class Device(val id: String, val name: String, val tokenHash: String, val approvedAt: Long, val lastSeen: Long = 0)

    /** A phone waiting for the user's answer. */
    data class Request(val id: String, val deviceId: String, val name: String, val code: String, val address: String, val createdAt: Long)

    private const val REQUEST_TTL = 2 * 60_000L
    private const val MAX_PENDING = 3
    private val random = SecureRandom()
    private val file get() = File(Paths.home, "devices.json")

    val approved = MutableStateFlow<List<Device>>(emptyList())
    val pending = MutableStateFlow<List<Request>>(emptyList())

    /** Results for phones that are polling: requestId -> token (approved) or "" (refused). */
    private val answers = HashMap<String, String>()

    fun load() {
        approved.value = runCatching {
            val a = JSONArray(file.readText())
            (0 until a.length()).map { i ->
                val j = a.getJSONObject(i)
                Device(j.getString("id"), j.getString("name"), j.getString("tokenHash"), j.optLong("approvedAt"), j.optLong("lastSeen"))
            }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    private fun save(list: List<Device>) {
        approved.value = list
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("id", it.id).put("name", it.name).put("tokenHash", it.tokenHash).put("approvedAt", it.approvedAt).put("lastSeen", it.lastSeen)) }
        val tmp = File(Paths.home, "devices.json.tmp")
        tmp.writeText(a.toString())
        file.delete()
        tmp.renameTo(file)
    }

    private fun hash(token: String): String =
        MessageDigest.getInstance("SHA-256").digest(token.toByteArray()).joinToString("") { "%02x".format(it) }

    /** True when [deviceId] + [token] belong to an allowed phone. */
    fun check(deviceId: String?, token: String?): Boolean {
        if (deviceId.isNullOrBlank() || token.isNullOrBlank()) return false
        val d = approved.value.firstOrNull { it.id == deviceId } ?: return false
        val ok = MessageDigest.isEqual(d.tokenHash.toByteArray(), hash(token).toByteArray())
        if (ok && System.currentTimeMillis() - d.lastSeen > 60_000) {
            save(approved.value.map { if (it.id == deviceId) it.copy(lastSeen = System.currentTimeMillis()) else it })
        }
        return ok
    }

    /** A phone asks to pair. Returns the request (with the code to show), or null when too many are waiting. */
    @Synchronized
    fun request(deviceId: String, name: String, address: String): Request? {
        val now = System.currentTimeMillis()
        pending.value = pending.value.filter { now - it.createdAt < REQUEST_TTL && it.deviceId != deviceId }
        if (pending.value.size >= MAX_PENDING) return null
        val r = Request(UUID.randomUUID().toString(), deviceId, name.take(60).ifBlank { "Celular" }, "%04d".format(random.nextInt(10_000)), address, now)
        pending.value = pending.value + r
        return r
    }

    /** What the polling phone gets: token when allowed, "" when refused, null while waiting or expired. */
    @Synchronized
    fun answer(requestId: String): String? = answers.remove(requestId)

    @Synchronized
    fun isWaiting(requestId: String): Boolean =
        pending.value.any { it.id == requestId && System.currentTimeMillis() - it.createdAt < REQUEST_TTL }

    @Synchronized
    fun decide(requestId: String, allow: Boolean) {
        val r = pending.value.firstOrNull { it.id == requestId } ?: return
        pending.value = pending.value - r
        if (!allow) { answers[requestId] = ""; return }
        val bytes = ByteArray(32).also { random.nextBytes(it) }
        val token = bytes.joinToString("") { "%02x".format(it) }
        save(approved.value.filter { it.id != r.deviceId } + Device(r.deviceId, r.name, hash(token), System.currentTimeMillis(), System.currentTimeMillis()))
        answers[requestId] = token
    }

    fun remove(deviceId: String) = save(approved.value.filter { it.id != deviceId })
}

/** Brings the app forward when a phone asks to pair (set by the window code). */
object PairPrompt {
    var onShow: () -> Unit = {}
    fun show() = onShow()
}

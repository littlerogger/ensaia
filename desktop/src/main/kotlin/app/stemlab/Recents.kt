package app.stemlab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** The last songs played and where each one stopped, for "Continuar ensaiando". Only on this PC, in recent.json. */
object Recents {
    /** [frame] is the position in samples. */
    data class Entry(val id: String, val frame: Long)

    private const val KEEP = 12
    private val file get() = File(Paths.home, "recent.json")

    var all by mutableStateOf(read())
        private set

    private fun read(): List<Entry> = runCatching {
        val a = JSONArray(file.readText())
        (0 until a.length()).map { i -> a.getJSONObject(i).let { Entry(it.getString("id"), it.getLong("frame")) } }
    }.getOrElse {
        // First run of this version: the song that was open before the update.
        listOfNotNull(Prefs.lastId?.let { Entry(it, Prefs.lastPos) })
    }

    @Synchronized
    fun stopped(id: String, frame: Long) {
        val next = (listOf(Entry(id, frame)) + all.filter { it.id != id }).take(KEEP)
        if (next == all) return
        all = next
        runCatching { file.writeText(JSONArray(next.map { JSONObject().put("id", it.id).put("frame", it.frame) }).toString()) }
    }

    /** Where to start from: the beginning when the song had just started or was at its end. */
    fun resumeAt(e: Entry, durationMs: Long): Long {
        val total = durationMs * SAMPLE_RATE / 1000
        return if (e.frame < SAMPLE_RATE * 3L || (total > 0 && e.frame > total - SAMPLE_RATE * 5L)) 0 else e.frame
    }
}

/** Names of the parts that can separate songs, read from the Windows registry. */
object Hardware {
    private const val VIDEO = "SYSTEM\\CurrentControlSet\\Control\\Class\\{4d36e968-e325-11ce-bfc1-08002be10318}"
    private const val CPU = "HARDWARE\\DESCRIPTION\\System\\CentralProcessor\\0"

    private fun value(key: String, name: String): String? = runCatching {
        com.sun.jna.platform.win32.Advapi32Util.registryGetStringValue(com.sun.jna.platform.win32.WinReg.HKEY_LOCAL_MACHINE, key, name)
    }.getOrNull()?.trim()?.ifEmpty { null }

    val cards: List<String> by lazy {
        (0..9).mapNotNull { value("$VIDEO\\%04d".format(it), "DriverDesc") }
            .filter { n -> listOf("NVIDIA", "AMD", "Radeon", "Intel").any { it in n } }.distinct()
    }

    val processor: String? by lazy { value(CPU, "ProcessorNameString")?.replace(Regex("\\s+"), " ") }
}

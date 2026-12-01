package app.stemlab

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class Setlist(val id: String, val name: String, val songs: List<String>, val updatedAt: Long = System.currentTimeMillis())

/** Ordered song lists, stored in a single setlists.json file (same format as the phone, plus updatedAt). */
object Setlists {
    private val _all = MutableStateFlow<List<Setlist>>(emptyList())
    val all: StateFlow<List<Setlist>> = _all

    private val file get() = File(Paths.home, "setlists.json")

    fun load() {
        loadDeleted()
        _all.value = runCatching {
            val arr = JSONArray(file.readText())
            (0 until arr.length()).map { i ->
                val j = arr.getJSONObject(i)
                val s = j.getJSONArray("songs")
                Setlist(j.getString("id"), j.getString("name"), (0 until s.length()).map { s.getString(it) }, j.optLong("updatedAt"))
            }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    private fun update(list: List<Setlist>) {
        _all.value = list
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("id", it.id).put("name", it.name).put("songs", JSONArray(it.songs)).put("updatedAt", it.updatedAt))
        }
        val tmp = File(Paths.home, "setlists.json.tmp")
        tmp.writeText(arr.toString())
        file.delete()
        tmp.renameTo(file)
    }

    private fun edit(id: String, f: (Setlist) -> Setlist) =
        update(_all.value.map { if (it.id == id) f(it).copy(updatedAt = System.currentTimeMillis()) else it })

    fun get(id: String) = _all.value.firstOrNull { it.id == id }

    fun create(name: String, songs: List<String> = emptyList()): Setlist {
        val s = Setlist(UUID.randomUUID().toString(), name, songs)
        update(_all.value + s)
        return s
    }

    fun rename(id: String, name: String) = edit(id) { it.copy(name = name) }

    fun delete(id: String) {
        deleted[id] = System.currentTimeMillis()
        saveDeleted()
        update(_all.value.filter { it.id != id })
    }

    // ---- Sync: last edit wins per setlist; deletions are remembered so they spread too. ----

    private val deleted = HashMap<String, Long>()
    private val deletedFile get() = File(Paths.home, "setlists-deleted.json")

    private fun loadDeleted() {
        runCatching { JSONObject(deletedFile.readText()) }.getOrNull()?.let { j -> j.keys().forEach { deleted[it] = j.getLong(it) } }
    }

    private fun saveDeleted() = runCatching { deletedFile.writeText(JSONObject(deleted as Map<*, *>).toString()) }

    fun toJson(): JSONArray = JSONArray().apply {
        _all.value.forEach { put(JSONObject().put("id", it.id).put("name", it.name).put("songs", JSONArray(it.songs)).put("updatedAt", it.updatedAt)) }
    }

    @Synchronized
    fun deletedJson(): JSONObject = JSONObject(deleted as Map<*, *>)

    @Synchronized
    fun merge(theirs: JSONArray, theirDeleted: JSONObject) {
        theirDeleted.keys().forEach { id -> deleted[id] = maxOf(deleted[id] ?: 0L, theirDeleted.getLong(id)) }
        val byId = LinkedHashMap<String, Setlist>()
        _all.value.forEach { byId[it.id] = it }
        for (i in 0 until theirs.length()) {
            val j = theirs.getJSONObject(i)
            val s = j.getJSONArray("songs")
            val t = Setlist(j.getString("id"), j.getString("name"), (0 until s.length()).map { s.getString(it) }, j.optLong("updatedAt"))
            val mine = byId[t.id]
            if (mine == null || t.updatedAt > mine.updatedAt) byId[t.id] = t
        }
        val result = byId.values.filter { s -> (deleted[s.id] ?: -1L) < s.updatedAt }
        saveDeleted()
        update(result)
    }

    fun addSong(id: String, songId: String) = edit(id) { if (songId in it.songs) it else it.copy(songs = it.songs + songId) }

    fun removeSong(id: String, songId: String) = edit(id) { it.copy(songs = it.songs - songId) }

    fun move(id: String, from: Int, to: Int) = edit(id) {
        if (from !in it.songs.indices || to !in it.songs.indices) it
        else it.copy(songs = it.songs.toMutableList().apply { add(to, removeAt(from)) })
    }

    fun purgeSong(songId: String) {
        if (_all.value.any { songId in it.songs }) update(_all.value.map { if (songId in it.songs) it.copy(songs = it.songs - songId) else it })
    }
}

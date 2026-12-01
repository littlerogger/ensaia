package app.stemlab

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class Setlist(val id: String, val name: String, val songs: List<String>, val updatedAt: Long = System.currentTimeMillis())

/**
 * Ordered song lists, stored in setlists.json. Synced with the PC: the most recent edit of each
 * setlist wins, and deletions are remembered (setlists-deleted.json) so they reach the other side.
 */
object Setlists {
    private val _all = MutableStateFlow<List<Setlist>>(emptyList())
    val all: StateFlow<List<Setlist>> = _all
    private val deleted = HashMap<String, Long>()

    private fun file(ctx: Context) = File(ctx.filesDir, "setlists.json")
    private fun deletedFile(ctx: Context) = File(ctx.filesDir, "setlists-deleted.json")

    fun load(ctx: Context) {
        _all.value = runCatching { parse(JSONArray(file(ctx).readText())) }.getOrDefault(emptyList())
        runCatching { JSONObject(deletedFile(ctx).readText()) }.getOrNull()?.let { j -> j.keys().forEach { deleted[it] = j.getLong(it) } }
    }

    private fun parse(arr: JSONArray): List<Setlist> = (0 until arr.length()).map { i ->
        val j = arr.getJSONObject(i)
        val s = j.getJSONArray("songs")
        Setlist(j.getString("id"), j.getString("name"), (0 until s.length()).map { s.getString(it) }, j.optLong("updatedAt"))
    }

    fun toJson(): JSONArray = JSONArray().apply {
        _all.value.forEach { put(JSONObject().put("id", it.id).put("name", it.name).put("songs", JSONArray(it.songs)).put("updatedAt", it.updatedAt)) }
    }

    @Synchronized
    fun deletedJson(): JSONObject = JSONObject(deleted as Map<*, *>)

    @Synchronized
    private fun update(ctx: Context, list: List<Setlist>, fromSync: Boolean = false) {
        _all.value = list
        val tmp = File(ctx.filesDir, "setlists.json.tmp")
        tmp.writeText(toJson().toString())
        tmp.renameTo(file(ctx))
        if (!fromSync) Sync.setlistsChanged()
    }

    private fun edit(ctx: Context, id: String, f: (Setlist) -> Setlist) =
        update(ctx, _all.value.map { if (it.id == id) f(it).copy(updatedAt = System.currentTimeMillis()) else it })

    fun create(ctx: Context, name: String): Setlist {
        val s = Setlist(UUID.randomUUID().toString(), name, emptyList())
        update(ctx, _all.value + s)
        return s
    }

    fun rename(ctx: Context, id: String, name: String) = edit(ctx, id) { it.copy(name = name) }

    fun delete(ctx: Context, id: String) {
        synchronized(this) {
            deleted[id] = System.currentTimeMillis()
            deletedFile(ctx).writeText(JSONObject(deleted as Map<*, *>).toString())
        }
        update(ctx, _all.value.filter { it.id != id })
    }

    fun addSong(ctx: Context, id: String, songId: String) =
        edit(ctx, id) { if (songId in it.songs) it else it.copy(songs = it.songs + songId) }

    fun removeSong(ctx: Context, id: String, songId: String) = edit(ctx, id) { it.copy(songs = it.songs - songId) }

    fun move(ctx: Context, id: String, from: Int, to: Int) = edit(ctx, id) {
        if (from !in it.songs.indices || to !in it.songs.indices) it
        else it.copy(songs = it.songs.toMutableList().apply { add(to, removeAt(from)) })
    }

    /** Drops a song deleted from the library out of every setlist. */
    fun purgeSong(ctx: Context, songId: String) {
        if (_all.value.any { songId in it.songs }) {
            update(ctx, _all.value.map { if (songId in it.songs) it.copy(songs = it.songs - songId, updatedAt = System.currentTimeMillis()) else it })
        }
    }

    /** A song handed to the PC gets the PC's id; setlists follow. */
    fun replaceSong(ctx: Context, old: String, new: String) {
        if (_all.value.any { old in it.songs }) {
            update(ctx, _all.value.map { s ->
                if (old in s.songs) s.copy(songs = s.songs.map { if (it == old) new else it }.distinct(), updatedAt = System.currentTimeMillis()) else s
            })
        }
    }

    /** Takes the merged state the PC sent back. */
    @Synchronized
    fun applySync(ctx: Context, setlists: JSONArray, deletedOnPc: JSONObject) {
        deletedOnPc.keys().forEach { id -> deleted[id] = maxOf(deleted[id] ?: 0L, deletedOnPc.getLong(id)) }
        deletedFile(ctx).writeText(JSONObject(deleted as Map<*, *>).toString())
        val theirs = parse(setlists).associateBy { it.id }
        // Keep local edits made while the request was in flight.
        val merged = LinkedHashMap<String, Setlist>()
        theirs.values.forEach { merged[it.id] = it }
        _all.value.forEach { mine -> val t = merged[mine.id]; if (t == null || mine.updatedAt > t.updatedAt) merged[mine.id] = mine }
        update(ctx, merged.values.filter { (deleted[it.id] ?: -1L) < it.updatedAt }, fromSync = true)
    }
}

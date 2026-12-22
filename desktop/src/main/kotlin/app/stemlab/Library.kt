package app.stemlab

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class Song(
    val id: String,
    val title: String,
    val durationMs: Long,
    val status: String, // queued | processing | done | error
    val error: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val artist: String = "",
    /** Page address to download the audio from when there is no local source file yet. */
    val url: String? = null,
    /** Stem ids present in the song folder as <id>.flac, in mixer order. */
    val stems: List<String> = emptyList(),
    val bpm: Float = 0f,
    /** Separation preset asked for this song (max, balanced, fast); empty uses the one in Settings. */
    val quality: String = "",
    val key: String = "",
)

/** Song library: one folder per song with meta.json, the stems as FLAC and an optional cover.jpg. */
object Library {
    const val COVER = "cover.jpg"
    private const val SOURCE = "source.bin"

    private val _songs = MutableStateFlow<List<Song>>(emptyList())
    val songs: StateFlow<List<Song>> = _songs

    /** songId -> (stage label, fraction 0..1) */
    private val _progress = MutableStateFlow<Map<String, Pair<String, Float>>>(emptyMap())
    val progress: StateFlow<Map<String, Pair<String, Float>>> = _progress

    fun dir(id: String) = File(Paths.songs, id)
    fun source(id: String) = File(dir(id), SOURCE)

    fun load() {
        _songs.value = (Paths.songs.listFiles() ?: emptyArray()).mapNotNull { d ->
            runCatching { parse(JSONObject(File(d, "meta.json").readText())) }.getOrNull()?.let { s ->
                if (s.key.isEmpty()) Keys.load(d)?.let { s.copy(key = it.name) } ?: s else s
            }
        }.map { s ->
            // A song that was processing when the app closed goes back to the queue.
            if (s.status == "processing") s.copy(status = "queued") else s
        }.sortedByDescending { it.createdAt }
    }

    private fun parse(j: JSONObject): Song {
        val stems = j.optJSONArray("stems")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
        return Song(
            j.getString("id"), j.getString("title"), j.optLong("durationMs"),
            j.getString("status"), j.optString("error").ifEmpty { null }, j.optLong("createdAt"),
            j.optString("artist"), j.optString("url").ifEmpty { null }, stems, j.optDouble("bpm", 0.0).toFloat(),
            Quality.parse(j.optString("quality")), j.optString("key"),
        )
    }

    fun toJson(song: Song): JSONObject =
        JSONObject().put("id", song.id).put("title", song.title).put("durationMs", song.durationMs)
            .put("status", song.status).put("error", song.error ?: "").put("createdAt", song.createdAt)
            .put("artist", song.artist).put("url", song.url ?: "").put("stems", JSONArray(song.stems))
            .put("bpm", song.bpm.toDouble()).put("quality", song.quality).put("key", song.key)

    @Synchronized
    fun save(song: Song) {
        val d = dir(song.id).apply { mkdirs() }
        val tmp = File(d, "meta.json.tmp")
        tmp.writeText(toJson(song).toString())
        File(d, "meta.json").delete()
        tmp.renameTo(File(d, "meta.json"))
        _songs.value = (_songs.value.filter { it.id != song.id } + song).sortedByDescending { it.createdAt }
    }

    fun get(id: String) = _songs.value.firstOrNull { it.id == id }

    fun setProgress(id: String, stage: String, fraction: Float) {
        _progress.value = _progress.value + (id to (stage to fraction))
    }

    fun clearProgress(id: String) {
        _progress.value = _progress.value - id
    }

    fun delete(id: String) {
        dir(id).deleteRecursively()
        StemCache.forget(id)
        _songs.value = _songs.value.filter { it.id != id }
        Setlists.purgeSong(id)
    }

    /** Copies a local audio file into the library and returns the queued song. */
    fun import(file: File): Song {
        val song = Song(UUID.randomUUID().toString(), file.nameWithoutExtension, 0, "queued")
        dir(song.id).mkdirs()
        file.copyTo(source(song.id), overwrite = true)
        save(song)
        return song
    }

    /** Like [import] with a given title, for files sent by the phone. */
    fun importAs(file: File, title: String, artist: String, quality: String = ""): Song {
        val song = Song(UUID.randomUUID().toString(), title, 0, "queued", artist = artist, quality = quality)
        dir(song.id).mkdirs()
        file.copyTo(source(song.id), overwrite = true)
        save(song)
        return song
    }

    /** Registers a song whose audio will be downloaded by the worker. */
    fun addRemote(title: String, artist: String, url: String, cover: ByteArray?, quality: String = ""): Song {
        val song = Song(UUID.randomUUID().toString(), title, 0, "queued", artist = artist, url = url, quality = quality)
        val d = dir(song.id).apply { mkdirs() }
        cover?.let { File(d, COVER).writeBytes(it) }
        save(song)
        return song
    }
}

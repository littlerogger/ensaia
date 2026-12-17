package app.stemlab

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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
    /** Stem ids in the folder as <id>.wav; empty means the phone's own four. */
    val stems: List<String> = emptyList(),
    /** "pc" when the song lives in the PC library (same id on both). */
    val origin: String = "",
    /** Download from the PC as soon as it finishes separating there. */
    val autoDownload: Boolean = false,
    /** Size of the stems on the PC, for the download button. */
    val sizeBytes: Long = 0,
) {
    val stemIds: List<String> get() = orderedStems(stems.ifEmpty { STEM_FILES })

    /** On the PC only: in its library (remote) or still being separated there (pc). */
    val onPcOnly: Boolean get() = status == "remote" || status == "pc"
}

/** Song library stored as one folder per song with a meta.json file. */
object Library {
    const val SOURCE = "source.bin"
    const val COVER = "cover.jpg"

    private val _songs = MutableStateFlow<List<Song>>(emptyList())
    val songs: StateFlow<List<Song>> = _songs

    /** songId -> (stage label, fraction 0..1) */
    private val _progress = MutableStateFlow<Map<String, Pair<String, Float>>>(emptyMap())
    val progress: StateFlow<Map<String, Pair<String, Float>>> = _progress

    private fun root(ctx: Context) = File(ctx.filesDir, "songs").apply { mkdirs() }
    fun dir(ctx: Context, id: String) = File(root(ctx), id)

    fun load(ctx: Context) {
        _songs.value = (root(ctx).listFiles() ?: emptyArray()).mapNotNull { d ->
            runCatching {
                val j = JSONObject(File(d, "meta.json").readText())
                Song(
                    j.getString("id"), j.getString("title"), j.optLong("durationMs"),
                    j.getString("status"), j.optString("error").ifEmpty { null }, j.optLong("createdAt"),
                    j.optString("artist"), j.optString("url").ifEmpty { null },
                    j.optJSONArray("stems")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
                    j.optString("origin"), j.optBoolean("autoDownload"), j.optLong("sizeBytes"),
                )
            }.getOrNull()
        }.sortedByDescending { it.createdAt }
    }

    @Synchronized
    fun save(ctx: Context, song: Song) {
        val d = dir(ctx, song.id).apply { mkdirs() }
        val tmp = File(d, "meta.json.tmp")
        tmp.writeText(
            JSONObject().put("id", song.id).put("title", song.title).put("durationMs", song.durationMs)
                .put("status", song.status).put("error", song.error ?: "").put("createdAt", song.createdAt)
                .put("artist", song.artist).put("url", song.url ?: "")
                .put("stems", org.json.JSONArray(song.stems)).put("origin", song.origin)
                .put("autoDownload", song.autoDownload).put("sizeBytes", song.sizeBytes)
                .toString()
        )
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

    fun delete(ctx: Context, id: String) {
        dir(ctx, id).deleteRecursively()
        _songs.value = _songs.value.filter { it.id != id }
    }

    /** Copies the picked file into the library and returns the queued song. */
    fun import(ctx: Context, uri: Uri): Song {
        var name = tr("Música")
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0)?.let { name = it.substringBeforeLast('.') }
        }
        val song = Song(UUID.randomUUID().toString(), name, 0, "queued")
        val d = dir(ctx, song.id).apply { mkdirs() }
        ctx.contentResolver.openInputStream(uri)!!.use { input ->
            File(d, SOURCE).outputStream().use { input.copyTo(it) }
        }
        save(ctx, song)
        return song
    }

    /** Registers a song whose audio will be downloaded by the service. */
    fun addRemote(ctx: Context, title: String, artist: String, url: String, cover: ByteArray?): Song {
        val song = Song(UUID.randomUUID().toString(), title, 0, "queued", artist = artist, url = url)
        val d = dir(ctx, song.id).apply { mkdirs() }
        cover?.let { File(d, COVER).writeBytes(it) }
        save(ctx, song)
        return song
    }
}

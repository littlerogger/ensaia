package app.stemlab

import org.json.JSONObject
import java.io.File

/**
 * Mixer, metronome, tempo, pitch, loop and count-in of one song, kept in mix.json beside its stems.
 * Same format as the PC app (per-stem values keyed by stem id) so the file can be synced; values the
 * phone has no control for (pan, master) are kept as they came. [updatedAt] decides which side wins.
 */
object SongSettings {
    private const val FILE = "mix.json"
    private var lastPath: String? = null
    private var lastJson: String? = null
    private var base: JSONObject = JSONObject()

    private fun snapshot(e: PlayerEngine): JSONObject {
        val p = e.params
        val stems = base.optJSONObject("stems")?.let { JSONObject(it.toString()) } ?: JSONObject()
        p.stems.forEachIndexed { i, id ->
            val s = stems.optJSONObject(id) ?: JSONObject()
            s.put("gain", p.gains[i].toDouble()).put("muted", p.muted[i]).put("solo", p.solo[i])
            stems.put(id, s)
        }
        return JSONObject()
            .put("stems", stems)
            .put("master", base.optDouble("master", 1.0))
            .put("speed", p.speed.toDouble())
            .put("semitones", p.semitones)
            .put("loopA", e.loopA)
            .put("loopB", e.loopB)
            .put("metroOn", e.metroOn)
            .put("metroGain", e.metroGain.toDouble())
            .put("metroSub", e.metroSub.toDouble())
            .put("countIn", e.countIn)
    }

    /** Applies the saved settings to a freshly created engine. */
    @Synchronized
    fun load(dir: File, e: PlayerEngine) {
        base = JSONObject()
        val text = runCatching { File(dir, FILE).readText() }.getOrNull()
        if (text != null) runCatching {
            val j = JSONObject(text)
            base = j
            val p = e.params
            val stems = j.optJSONObject("stems")
            if (stems != null) {
                p.stems.forEachIndexed { i, id ->
                    stems.optJSONObject(id)?.let { s ->
                        p.gains[i] = s.optDouble("gain", 1.0).toFloat().coerceIn(0f, 1.5f)
                        p.muted[i] = s.optBoolean("muted")
                        p.solo[i] = s.optBoolean("solo")
                    }
                }
            } else {
                // Older phone format: arrays in the order drums, bass, other, vocals.
                val legacy = STEM_FILES
                fun idx(i: Int) = p.stems.indexOf(legacy[i])
                j.optJSONArray("gains")?.let { a -> for (i in 0 until minOf(4, a.length())) idx(i).takeIf { it >= 0 }?.let { p.gains[it] = a.optDouble(i, 1.0).toFloat().coerceIn(0f, 1.5f) } }
                j.optJSONArray("muted")?.let { a -> for (i in 0 until minOf(4, a.length())) idx(i).takeIf { it >= 0 }?.let { p.muted[it] = a.optBoolean(i) } }
                j.optJSONArray("solo")?.let { a -> for (i in 0 until minOf(4, a.length())) idx(i).takeIf { it >= 0 }?.let { p.solo[it] = a.optBoolean(i) } }
            }
            p.speed = j.optDouble("speed", 1.0).toFloat().coerceIn(0.5f, 1.5f)
            p.semitones = j.optInt("semitones").coerceIn(-12, 12)
            val a = j.optLong("loopA", -1)
            val b = j.optLong("loopB", -1)
            if (a in 0 until e.totalFrames) {
                e.loopA = a
                e.loopB = if (b > a) b else -1
            }
            e.metroOn = j.optBoolean("metroOn")
            e.metroGain = j.optDouble("metroGain", 0.6).toFloat().coerceIn(0f, 1f)
            e.setSub(j.optDouble("metroSub", 1.0).toFloat())
            e.countIn = j.optInt("countIn").coerceIn(0, 2)
            e.paramsChanged()
        }
        lastPath = dir.path
        lastJson = snapshot(e).toString()
    }

    /** Writes the settings when they changed since the last load or save of this song. */
    @Synchronized
    fun save(dir: File, e: PlayerEngine) {
        if (!dir.isDirectory) return
        val s = snapshot(e)
        val text = s.toString()
        if (dir.path == lastPath && text == lastJson) return
        if (dir.path != lastPath) return // engine belongs to another song than the last load
        runCatching {
            val tmp = File(dir, "$FILE.tmp")
            tmp.writeText(JSONObject(text).put("updatedAt", System.currentTimeMillis()).toString())
            tmp.renameTo(File(dir, FILE))
        }
        base = s
        lastJson = text
        Sync.settingsChanged()
    }
}

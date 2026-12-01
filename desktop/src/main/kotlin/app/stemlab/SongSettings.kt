package app.stemlab

import org.json.JSONObject
import java.io.File

/**
 * Mixer, metronome, tempo, pitch, loop and count-in of one song, in mix.json beside its stems.
 * Per-stem values are keyed by stem id so the phone and the PC can share the file; [updatedAt]
 * lets sync keep the most recent edit.
 */
object SongSettings {
    private const val FILE = "mix.json"
    private var lastPath: String? = null
    private var lastJson: String? = null

    private fun snapshot(e: PlayerEngine): JSONObject {
        val p = e.params
        val stems = JSONObject()
        p.stems.forEachIndexed { i, id ->
            stems.put(id, JSONObject().put("gain", p.gains[i].toDouble()).put("pan", p.pans[i].toDouble())
                .put("muted", p.muted[i]).put("solo", p.solo[i]))
        }
        return JSONObject()
            .put("stems", stems)
            .put("master", p.master.toDouble())
            .put("speed", p.speed.toDouble())
            .put("semitones", p.semitones)
            .put("loopA", e.loopA)
            .put("loopB", e.loopB)
            .put("metroOn", e.metroOn)
            .put("metroGain", e.metroGain.toDouble())
            .put("metroSub", e.metroSub.toDouble())
            .put("countIn", e.countIn)
    }

    fun load(dir: File, e: PlayerEngine) {
        val text = runCatching { File(dir, FILE).readText() }.getOrNull()
        if (text != null) runCatching {
            val j = JSONObject(text)
            val p = e.params
            val stems = j.optJSONObject("stems")
            p.stems.forEachIndexed { i, id ->
                stems?.optJSONObject(id)?.let { s ->
                    p.gains[i] = s.optDouble("gain", 1.0).toFloat().coerceIn(0f, 1.5f)
                    p.pans[i] = s.optDouble("pan", 0.0).toFloat().coerceIn(-1f, 1f)
                    p.muted[i] = s.optBoolean("muted")
                    p.solo[i] = s.optBoolean("solo")
                }
            }
            p.master = j.optDouble("master", 1.0).toFloat().coerceIn(0f, 1.5f)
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
        val s = snapshot(e).toString()
        if (dir.path == lastPath && s == lastJson) return
        runCatching { File(dir, FILE).writeText(JSONObject(s).put("updatedAt", System.currentTimeMillis()).toString()) }
        lastPath = dir.path
        lastJson = s
    }
}

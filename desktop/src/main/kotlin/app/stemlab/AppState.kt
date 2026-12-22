package app.stemlab

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** App preferences in settings.json. */
object Prefs {
    private var json: JSONObject = runCatching { JSONObject(Paths.settings.readText()) }.getOrDefault(JSONObject())

    private fun write() = runCatching { Paths.settings.writeText(json.toString(2)) }

    var output: String?
        get() = json.optString("output").ifEmpty { null }
        set(v) { json.put("output", v ?: ""); write() }

    var autoPlay: Boolean
        get() = json.optBoolean("autoPlay", true)
        set(v) { json.put("autoPlay", v); write() }

    var playMode: PlayMode
        get() = PlayMode.entries.firstOrNull { it.name == json.optString("playMode") } ?: PlayMode.ALL
        set(v) { json.put("playMode", v.name); write() }

    /** Count-in used for every song (0 off, 1 = 4 beats, 2 = 8 beats); a song's own choice is kept when this is off. */
    var countIn: Int
        get() = json.optInt("countIn", 0).coerceIn(0, 2)
        set(v) { json.put("countIn", v.coerceIn(0, 2)); write() }

    /** Separation preset for new songs: max, fast or turbo (see engine.py). */
    var quality: String
        get() = Quality.parse(json.optString("quality")).ifEmpty { Quality.default(SepEngine.hasNvidia) }
        set(v) { json.put("quality", v); write() }

    /** Where the engine ran last time: cuda, directml (any other card), cpu, or empty before the first run. */
    var engineDevice: String
        get() = json.optString("engineDevice")
        set(v) { if (v != engineDevice) { json.put("engineDevice", v); write() } }

    /** Library shown as a grid of covers instead of a list. */
    var libraryGrid: Boolean
        get() = json.optBoolean("libraryGrid")
        set(v) { json.put("libraryGrid", v); write() }

    /** Chosen language, or null to follow Windows. */
    var language: Lang?
        get() = Lang.entries.firstOrNull { it.code == json.optString("language") }
        set(v) { json.put("language", v?.code ?: ""); write() }

    var lastId: String?
        get() = json.optString("lastId").ifEmpty { null }
        set(v) { json.put("lastId", v ?: ""); write() }

    var lastPos: Long
        get() = json.optLong("lastPos")
        set(v) { json.put("lastPos", v); write() }
}

/** Live playback clock shared across Player, Stage Mode and TransportBar without full-tree recompositions. */
object PlaybackClock {
    var pos by mutableLongStateOf(0L)
    var playing by mutableStateOf(false)
    var levels by mutableStateOf(FloatArray(0))
    var countBeat by mutableIntStateOf(0)
    var beatInBar by mutableIntStateOf(0)

    fun reset(stemCount: Int = 0, startAt: Long = 0L) {
        pos = startAt
        playing = false
        levels = FloatArray(stemCount)
        countBeat = 0
        beatInBar = 0
    }
}

/** What is loaded in the player, shared by every screen. */
object Playback {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    var engine by mutableStateOf<PlayerEngine?>(null)
        private set
    var song by mutableStateOf<Song?>(null)
        private set
    var songKey by mutableStateOf<MusicKey?>(null)
        private set

    /** Non-null while the stems of a song are being prepared: (title, fraction). */
    var loading by mutableStateOf<Pair<String, Float>?>(null)
        private set

    /** Songs to play in order (a setlist); empty when a single song was opened. */
    var queue by mutableStateOf<List<String>>(emptyList())
    var queueName by mutableStateOf("")

    /** Bumped whenever the mixer settings change from outside the player screen. */
    var revision by mutableStateOf(0)

    fun open(
        id: String,
        queue: List<String> = emptyList(),
        queueName: String = "",
        startAt: Long = 0,
        play: Boolean? = null,
        onReady: () -> Unit = {},
    ) {
        val s = Library.get(id)?.takeIf { it.status == "done" && it.stems.isNotEmpty() } ?: return
        scope.launch {
            close()
            loading = s.title to 0f
            var detectedKey: MusicKey? = null
            val e = try {
                withContext(Dispatchers.IO) {
                    StemCache.prepare(s) { f -> scope.launch { loading = s.title to f } }
                    // Songs that came without a beat grid or key get them now.
                    val grid = Beats.load(Library.dir(s.id)) ?: runCatching { Beats.analyze(s) }.getOrNull()?.also { g ->
                        Library.get(s.id)?.let { Library.save(it.copy(bpm = g.bpm)) }
                    }
                    detectedKey = Keys.load(Library.dir(s.id)) ?: runCatching { Keys.analyze(s) }.getOrNull()
                    detectedKey?.let { k ->
                        Library.get(s.id)?.takeIf { it.key != k.name }?.let { Library.save(it.copy(key = k.name)) }
                    }
                    PlayerEngine(s, Prefs.output).also { e ->
                        SongSettings.load(Library.dir(s.id), e)
                        e.params.applyMode(Prefs.playMode)
                        if (Prefs.countIn > 0) e.countIn = Prefs.countIn
                        e.setGrid(grid)
                        if (startAt > 0) e.seek(startAt)
                    }
                }
            } catch (t: Throwable) {
                loading = null
                return@launch
            }
            this@Playback.queue = queue
            this@Playback.queueName = queueName
            song = Library.get(s.id) ?: s
            songKey = detectedKey
            PlaybackClock.reset(s.stems.size, startAt)
            engine = e
            loading = null
            Prefs.lastId = s.id
            onReady()
            if (play ?: Prefs.autoPlay) e.play()
        }
    }

    fun close() {
        val e = engine ?: return
        save()
        engine = null
        song = null
        songKey = null
        PlaybackClock.reset()
        Thread { e.release() }.start()
    }

    fun save() {
        val e = engine ?: return
        val s = song ?: return
        SongSettings.save(Library.dir(s.id), e)
        Prefs.lastPos = e.position
        Recents.stopped(s.id, e.position)
    }

    /** Re-reads mix.json of the open song after the phone changed it. */
    fun reloadSettings() {
        val e = engine ?: return
        val s = song ?: return
        scope.launch {
            SongSettings.load(Library.dir(s.id), e)
            revision++
        }
    }

    fun nextId(): String? {
        val i = queue.indexOf(song?.id)
        return if (i >= 0 && i < queue.size - 1) queue[i + 1] else null
    }

    fun prevId(): String? {
        val i = queue.indexOf(song?.id)
        return if (i > 0) queue[i - 1] else null
    }

    fun skip(next: Boolean) {
        val id = (if (next) nextId() else prevId()) ?: return
        open(id, queue, queueName, play = true)
    }
}

/** Separation presets understood by engine.py. */
object Quality {
    const val MAX = "max"
    const val FAST = "fast"
    const val TURBO = "turbo"

    /** A known preset, or empty for anything else. "balanced" (up to 0.5.7) became today's max. */
    fun parse(v: String?): String = when (v) {
        MAX, FAST, TURBO -> v
        "balanced" -> MAX
        else -> ""
    }

    /** Without an NVIDIA card every other preset takes half an hour or more per song. */
    fun default(nvidia: Boolean): String = if (nvidia) MAX else TURBO

    /**
     * The preset to separate a song with. A phone always asks for one ("max" unless changed there) without
     * knowing this PC, so without an NVIDIA card the PC's own choice wins.
     */
    fun forSong(requested: String, own: String, nvidia: Boolean): String = if (nvidia) requested.ifEmpty { own } else own
}

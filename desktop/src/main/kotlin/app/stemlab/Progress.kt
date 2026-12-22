package app.stemlab

/**
 * How far a song in the queue is. [label] and [fraction] describe the current stage alone (what the phone shows);
 * [overall] covers the whole song and [step] is the index in [steps] of the running step, [stepFraction] of it done.
 */
data class Progress(
    val label: String,
    val fraction: Float,
    val overall: Float = fraction,
    val step: Int = 0,
    val stepFraction: Float = fraction,
    /** Seconds left, or null while there is not enough done to tell. */
    val secondsLeft: Int? = null,
) {
    companion object {
        private val PREPARE = tk("Preparar")
        private val VOICE = tk("Voz")
        private val BACKING = tk("Backing")
        private val INSTRUMENTS = tk("Instrumentos")
        private val SAVE = tk("Salvar")

        /** Steps shown for a preset: Rápida does not split the backing vocals, Turbo takes the voice out with the instruments. */
        fun steps(quality: String): List<String> = when (quality) {
            Quality.TURBO -> listOf(PREPARE, INSTRUMENTS, SAVE)
            Quality.FAST -> listOf(PREPARE, VOICE, INSTRUMENTS, SAVE)
            else -> listOf(PREPARE, VOICE, BACKING, INSTRUMENTS, SAVE)
        }

        /** Where each separation stage starts in the engine's own progress; same numbers as Engine.separate in engine.py. */
        private fun starts(quality: String): Pair<Float, Float> {
            val voice = if (quality == Quality.TURBO) 0f else 27f
            val backing = if (quality == Quality.TURBO || quality == Quality.FAST) 0f else 24f
            val all = voice + backing + 8f
            val afterVoice = 0.02f + 0.93f * voice / all
            return afterVoice to afterVoice + 0.93f * backing / all
        }

        private const val PREPARED = 0.08f
        private const val SEPARATED = 0.94f

        /** [stage] is an engine stage, or "source" (download of the song), "tracks" and "beats" (after the separation). */
        fun of(stage: String, f: Float, quality: String, label: String, secondsLeft: Int? = null): Progress {
            val steps = steps(quality)
            val (afterVoice, afterBacking) = starts(quality)
            fun within(a: Float, b: Float) = if (b > a) ((f - a) / (b - a)).coerceIn(0f, 1f) else 0f
            fun separating(name: String, a: Float, b: Float) =
                Progress(label, f, PREPARED + (SEPARATED - PREPARED) * (f / 0.95f).coerceIn(0f, 1f), steps.indexOf(name).coerceAtLeast(0), within(a, b), secondsLeft)
            fun saving(done: Float) = Progress(label, f, SEPARATED + (1 - SEPARATED) * done, steps.size - 1, done, secondsLeft)
            return when (stage) {
                "source" -> Progress(label, f, PREPARED * 0.7f * f, 0, 0.7f * f)
                // Only on the first use, and long: the bar shows the download itself.
                "libs", "download" -> Progress(label, f, f, 0, f)
                "load", "decode" -> Progress(label, f, PREPARED * 0.85f, 0, 0.85f)
                "vocals" -> separating(VOICE, 0.02f, afterVoice)
                "backing" -> separating(BACKING, afterVoice, afterBacking)
                "instruments" -> separating(INSTRUMENTS, afterBacking, 0.95f)
                "save" -> saving(0.1f)
                "tracks" -> saving(0.2f + 0.6f * f)
                "beats" -> saving(0.85f)
                else -> Progress(label, f)
            }
        }
    }
}

/** Estimates how long the separation still takes from how fast it went so far. */
class TimeLeft {
    private var since = 0L
    private var from = 0f

    fun update(stage: String, f: Float, now: Long): Int? {
        if (stage != "vocals" && stage != "backing" && stage != "instruments") return null
        if (since == 0L) { since = now; from = f; return null }
        val done = f - from
        // Too early to tell: the first steps of a model are slower.
        if (done < 0.06f || now - since < 2000) return null
        return ((now - since) / 1000f * (0.97f - f) / done).toInt().coerceAtLeast(1)
    }
}

fun leftText(seconds: Int): String =
    if (seconds < 90) tr("cerca de %d s restantes", ((seconds + 4) / 5) * 5) else tr("cerca de %d min restantes", (seconds + 30) / 60)

/** "hoje", "ontem", "há 3 dias"...; an ordinary date after a month. */
fun relativeDate(time: Long, now: Long = System.currentTimeMillis()): String {
    val zone = java.time.ZoneId.systemDefault()
    fun day(t: Long) = java.time.Instant.ofEpochMilli(t).atZone(zone).toLocalDate()
    val days = java.time.temporal.ChronoUnit.DAYS.between(day(time), day(now)).toInt()
    return when {
        days <= 0 -> tr("hoje")
        days == 1 -> tr("ontem")
        days < 7 -> tr("há %d dias", days)
        days < 14 -> tr("há 1 semana")
        days < 31 -> tr("há %d semanas", days / 7)
        else -> java.text.DateFormat.getDateInstance(java.text.DateFormat.SHORT, I18n.locale).format(java.util.Date(time))
    }
}

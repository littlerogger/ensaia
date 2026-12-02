package app.stemlab

import androidx.compose.ui.graphics.Color
import java.io.File

const val SAMPLE_RATE = 44100

/** One separated instrument. [id] is the file name (id.flac) and the key used in settings and sync. */
data class StemDef(val id: String, val label: String, val color: Color)

/** Every stem the PC engine produces, in mixer order. Songs from the phone use a subset. */
val ALL_STEMS = listOf(
    // Same colours as the phone app for the stems both have.
    StemDef("vocals", "Voz", Color(0xFFED93B1)),
    StemDef("backing", "Backing vocals", Color(0xFFF4C0D1)),
    StemDef("drums", "Bateria", Color(0xFFEF9F27)),
    StemDef("bass", "Baixo", Color(0xFF85B7EB)),
    StemDef("guitar", "Guitarra", Color(0xFF5DCAA5)),
    StemDef("piano", "Piano / teclado", Color(0xFFAFA9EC)),
    StemDef("other", "Outros", Color(0xFFB4B2A9)),
)

fun stemDef(id: String): StemDef = ALL_STEMS.firstOrNull { it.id == id } ?: StemDef(id, id, Color(0xFF9AA3AE))

/** Which instrument the user plays: its stems start muted in every song. Kept per device. */
enum class PlayMode(val label: String, val text: String) {
    ALL("Padrão", "Cada música abre como você a deixou."),
    SINGER("Cantor", "Abre sem a voz principal."),
    DRUMMER("Baterista", "Abre sem a bateria."),
    BASSIST("Baixista", "Abre sem o baixo."),
    GUITARIST("Guitarrista", "Abre sem a guitarra (base e solo juntas)."),
    KEYS("Tecladista", "Abre sem o piano e o teclado.");

    fun mutes(id: String, stems: List<String>): Boolean = when (this) {
        ALL -> false
        SINGER -> id == "vocals"
        DRUMMER -> id == "drums"
        BASSIST -> id == "bass"
        // Songs separated on the phone keep the guitar in "other".
        GUITARIST -> id == "guitar" || (id == "other" && "guitar" !in stems)
        KEYS -> id == "piano"
    }
}

/** Where everything lives. Songs sit in the user's folder so they are easy to find and back up. */
object Paths {
    val home: File = File(System.getProperty("user.home"), "Ensaia").also { dir ->
        // The app used to be called StemLab: keep the songs where they were, under the new name.
        val old = File(System.getProperty("user.home"), "StemLab")
        if (!dir.exists() && File(old, "songs").isDirectory) old.renameTo(dir)
        dir.mkdirs()
    }
    val songs: File = File(home, "songs").apply { mkdirs() }
    val cache: File = File(System.getenv("LOCALAPPDATA") ?: home.path, "Ensaia\\cache").apply { mkdirs() }
    val settings: File = File(home, "settings.json")

    /** The project folder with the Python separation engine (dev layout; the installer will set this). */
    val engineRoot: File by lazy {
        System.getProperty("stemlab.engine")?.let { File(it) }
            ?: generateSequence(File(".").absoluteFile) { it.parentFile }
                .firstOrNull { File(it, "engine/engine.py").exists() }
            ?: File(".").absoluteFile
    }
}

package app.stemlab

import androidx.compose.runtime.mutableStateOf
import org.json.JSONObject
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.net.HttpURLConnection
import java.net.URI
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.concurrent.thread

/** Version of this build, written into the app by the build ("dev" when run from the project). */
object AppInfo {
    const val REPO = "littlerogger/ensaia"

    val version: String by lazy {
        System.getProperty("compose.application.resources.dir")
            ?.let { File(it, "version.txt") }
            ?.takeIf { it.isFile }
            ?.readText()?.trim()?.ifEmpty { null }
            ?: "dev"
    }

    fun openIssues() = open("https://github.com/$REPO/issues/new/choose")

    fun open(url: String) {
        runCatching { java.awt.Desktop.getDesktop().browse(URI(url)) }
    }
}

/**
 * The app's error log, `~/Ensaia/ensaia.log`. Kept small (the previous one is kept as ensaia.old.log) so
 * testers can send it along with a bug report.
 */
object Log {
    val file = File(Paths.home, "ensaia.log")
    private val old = File(Paths.home, "ensaia.old.log")
    private val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    /** Records crashes from any thread. The app keeps its normal behavior after logging. */
    fun install() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            error("Erro não tratado na thread ${t.name}", e)
            previous?.uncaughtException(t, e) ?: e.printStackTrace()
        }
        info("Ensaia ${AppInfo.version} aberto · ${System.getProperty("os.name")} ${System.getProperty("os.version")}")
    }

    fun info(msg: String) = write("INFO", msg)

    fun error(msg: String, t: Throwable? = null) {
        val trace = t?.let { StringWriter().also { w -> it.printStackTrace(PrintWriter(w)) }.toString() }
        write("ERRO", if (trace == null) msg else "$msg\n$trace")
    }

    @Synchronized
    private fun write(level: String, msg: String) {
        runCatching {
            if (file.length() > 1_000_000) { old.delete(); file.renameTo(old) }
            file.appendText("${LocalDateTime.now().format(stamp)} $level $msg\n")
        }
    }

    fun lastLines(n: Int): List<String> = runCatching { file.readLines().takeLast(n) }.getOrDefault(emptyList())
}

/** Text with what helps answer a bug report: versions, machine, engine state and the end of the log. */
object Support {
    fun report(): String = buildString {
        appendLine("Ensaia ${AppInfo.version} (Windows)")
        appendLine("Sistema: ${System.getProperty("os.name")} ${System.getProperty("os.version")} ${System.getProperty("os.arch")}")
        appendLine("Java: ${System.getProperty("java.version")} · memória máx. ${Runtime.getRuntime().maxMemory() / 1_048_576} MB")
        appendLine("Idioma: ${I18n.lang.code} · placa NVIDIA: ${if (SepEngine.hasNvidia) "sim" else "não"}")
        appendLine("Motor instalado: ${if (SepEngine.installed) "sim" else "não"} · modelos: ${if (SepEngine.modelsReady) "sim" else "não"}")
        val songs = Library.songs.value
        appendLine("Músicas: ${songs.size} (${songs.count { it.status == "error" }} com erro)")
        appendLine()
        appendLine("--- últimas linhas de ${Log.file.name} ---")
        Log.lastLines(80).forEach { appendLine(it) }
    }

    fun copy() {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(report()), null)
    }
}

/** Looks for a newer release on GitHub once per start. Nothing about the user is sent. */
object Updates {
    data class Release(val version: String, val url: String)

    /** Set when GitHub has a newer version than this one. */
    val available = mutableStateOf<Release?>(null)

    fun check() {
        if (AppInfo.version == "dev") return
        thread(name = "update-check", isDaemon = true) {
            runCatching {
                val c = URI("https://api.github.com/repos/${AppInfo.REPO}/releases/latest").toURL().openConnection() as HttpURLConnection
                c.connectTimeout = 8000
                c.readTimeout = 8000
                c.setRequestProperty("Accept", "application/vnd.github+json")
                c.setRequestProperty("User-Agent", "Ensaia")
                val j = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                val tag = j.getString("tag_name").removePrefix("v")
                if (newer(tag, AppInfo.version)) available.value = Release(tag, j.getString("html_url"))
            }.onFailure { Log.info("Não foi possível procurar atualizações: ${it.message}") }
        }
    }

    /** True when version [a] is after [b] ("0.10.0" > "0.9.1"). */
    fun newer(a: String, b: String): Boolean {
        val x = a.split('.', '-').map { it.toIntOrNull() ?: 0 }
        val y = b.split('.', '-').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 } - y.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }
}

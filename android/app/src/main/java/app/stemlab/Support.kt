package app.stemlab

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.mutableStateOf
import org.json.JSONObject
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

/** Version of this app, as in build.gradle.kts. */
object AppInfo {
    const val REPO = "littlerogger/ensaia"
    var version = "?"
        private set

    fun init(ctx: Context) {
        version = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "?"
    }

    fun open(ctx: Context, url: String) {
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun openIssues(ctx: Context) = open(ctx, "https://github.com/$REPO/issues/new/choose")
}

/** The app's error log, kept small inside the app's private folder. */
/** Runs [block] and records how long it took, for the speed measurements ("Tempo:" lines in the log). */
inline fun <T> timed(label: String, block: () -> T): T {
    val t0 = System.nanoTime()
    try { return block() } finally {
        val msg = "Tempo: %s %.2fs".format(java.util.Locale.US, label, (System.nanoTime() - t0) / 1e9)
        android.util.Log.i("EnsaiaTempo", msg)
        Log.info(msg)
    }
}

object Log {
    private var file: File? = null
    private var old: File? = null
    private val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)

    /** Called by the activity and the service; records crashes from any thread, then lets Android handle them. */
    fun init(ctx: Context) {
        if (file != null) return
        file = File(ctx.filesDir, "ensaia.log")
        old = File(ctx.filesDir, "ensaia.old.log")
        AppInfo.init(ctx)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            error("Erro não tratado na thread ${t.name}", e)
            previous?.uncaughtException(t, e)
        }
        info("Ensaia ${AppInfo.version} aberto · Android ${Build.VERSION.RELEASE} · ${Build.MANUFACTURER} ${Build.MODEL}")
    }

    fun info(msg: String) = write("INFO", msg)

    fun error(msg: String, t: Throwable? = null) {
        val trace = t?.let { StringWriter().also { w -> it.printStackTrace(PrintWriter(w)) }.toString() }
        write("ERRO", if (trace == null) msg else "$msg\n$trace")
    }

    @Synchronized
    private fun write(level: String, msg: String) {
        val f = file ?: return
        runCatching {
            if (f.length() > 500_000) { old?.delete(); f.renameTo(old!!) }
            f.appendText("${stamp.format(Date())} $level $msg\n")
        }
    }

    fun lastLines(n: Int): List<String> = runCatching { file!!.readLines().takeLast(n) }.getOrDefault(emptyList())
}

/** Text with what helps answer a bug report: versions, phone, settings and the end of the log. */
object Support {
    fun report(ctx: Context): String = buildString {
        appendLine("Ensaia ${AppInfo.version} (Android)")
        appendLine("Aparelho: ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine("Processador: ${Build.SUPPORTED_ABIS.joinToString()} · ${Runtime.getRuntime().availableProcessors()} núcleos · memória máx. ${Runtime.getRuntime().maxMemory() / 1_048_576} MB")
        appendLine("Idioma: ${I18n.lang.code} · separação: ${if (Prefs.usePc(ctx)) "computador" else "celular"} · PC: ${Sync.connected.value ?: "desconectado"}")
        val songs = Library.songs.value
        appendLine("Músicas: ${songs.size} (${songs.count { it.status == "error" }} com erro)")
        appendLine()
        appendLine("--- últimas linhas do registro ---")
        Log.lastLines(80).forEach { appendLine(it) }
    }

    fun copy(ctx: Context) {
        val cm = ctx.getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("Ensaia", report(ctx)))
    }
}

/** Looks for a newer release on GitHub once per start. Nothing about the user is sent. */
object Updates {
    data class Release(val version: String, val url: String)

    /** Set when GitHub has a newer version than this one. */
    val available = mutableStateOf<Release?>(null)
    private var checked = false

    fun check() {
        if (checked) return
        checked = true
        thread(name = "update-check", isDaemon = true) {
            runCatching {
                val c = URL("https://api.github.com/repos/${AppInfo.REPO}/releases/latest").openConnection() as HttpURLConnection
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

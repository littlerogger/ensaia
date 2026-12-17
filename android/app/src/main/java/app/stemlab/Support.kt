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
        val prof = Separator.autoProfile()
        val bench = BenchmarkRunner.decodeResults(Prefs.lastBenchRaw(ctx)).takeIf { it.isNotEmpty() }
            ?.joinToString(" · ") { r ->
                val name = Separator.backendShortName(r.backend)
                if (r.ms != null) "$name=%.1fs".format(Locale.US, r.ms / 1000f) else "$name=falhou"
            } ?: "não executado"
        appendLine("Motor celular: ${Prefs.phoneBackend(ctx)} · threads=${prof.threads} · afinidade=${prof.affinity ?: "auto"} · bench: $bench")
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
    /** [apk] is the direct download of the Android app, when the release has one. */
    data class Release(val version: String, val url: String, val apk: String? = null)

    /** Set when GitHub has a newer version than this one. */
    val available = mutableStateOf<Release?>(null)
    /** Download progress of the update (0..1) while it is being downloaded, else null. */
    val downloading = mutableStateOf<Float?>(null)
    private var checked = false

    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    /**
     * Downloads the new version inside the app and opens Android's own "update this app?" screen.
     * Without a direct APK (or if the download fails) it falls back to the release page.
     */
    fun install(ctx: Context, r: Release) {
        val app = ctx.applicationContext
        val apkUrl = r.apk ?: return AppInfo.open(ctx, r.url)
        if (downloading.value != null) return
        downloading.value = 0f
        thread(name = "update-download", isDaemon = true) {
            val dir = File(app.cacheDir, "update").apply { deleteRecursively(); mkdirs() }
            val apk = File(dir, "Ensaia-${r.version}.apk")
            val ok = runCatching {
                val c = URL(apkUrl).openConnection() as HttpURLConnection
                c.connectTimeout = 15000
                c.readTimeout = 30000
                c.setRequestProperty("User-Agent", "Ensaia")
                try {
                    if (c.responseCode != 200) error("HTTP ${c.responseCode}")
                    val total = c.contentLengthLong.coerceAtLeast(1)
                    var got = 0L
                    var lastPct = -1
                    val buf = ByteArray(1 shl 16)
                    apk.outputStream().use { out ->
                        c.inputStream.use { input ->
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                got += n
                                val f = (got.toFloat() / total).coerceAtMost(1f)
                                val pct = (f * 100).toInt()
                                if (pct != lastPct) {
                                    lastPct = pct
                                    main.post { downloading.value = f }
                                }
                            }
                        }
                    }
                } finally { c.disconnect() }
                val uri = androidx.core.content.FileProvider.getUriForFile(app, "${app.packageName}.update", apk)
                app.startActivity(
                    Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }.onFailure { Log.error("Falha ao baixar a atualização ${r.version}", it) }.isSuccess
            main.post {
                downloading.value = null
                if (!ok) {
                    android.widget.Toast.makeText(app, tr("Não foi possível baixar a atualização. Abrindo a página de download."), android.widget.Toast.LENGTH_LONG).show()
                    AppInfo.open(app, r.url)
                }
            }
        }
    }

    fun check() {
        if (checked) return
        checked = true
        thread(name = "update-check", isDaemon = true) {
            runCatching {
                val c = URL("https://api.github.com/repos/${AppInfo.REPO}/releases/latest").openConnection() as HttpURLConnection
                try {
                    c.connectTimeout = 8000
                    c.readTimeout = 8000
                    c.setRequestProperty("Accept", "application/vnd.github+json")
                    c.setRequestProperty("User-Agent", "Ensaia")
                    val j = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                    val tag = j.getString("tag_name").removePrefix("v")
                    val assets = j.optJSONArray("assets")
                    val apk = assets?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
                        ?.firstOrNull { it.optString("name").endsWith(".apk") }?.optString("browser_download_url")
                    if (newer(tag, AppInfo.version)) {
                        val rel = Release(tag, j.getString("html_url"), apk)
                        main.post { available.value = rel }
                    }
                } finally { c.disconnect() }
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

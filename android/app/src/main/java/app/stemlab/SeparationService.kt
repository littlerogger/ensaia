package app.stemlab

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/** Foreground service that separates queued songs one at a time. */
class SeparationService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val queue = Channel<String>(Channel.UNLIMITED)
    private val pending = AtomicInteger(0)
    @Volatile private var lastStartId = 0
    private var separator: Separator? = null
    private var lastNotify = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Log.init(this)
        I18n.init(this)
        Sync.init(this)
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, tr("Separação de faixas"), NotificationManager.IMPORTANCE_LOW)
        )
        val n = notification(tr("Preparando…"), 0f)
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, n)
        }
        scope.launch {
            val wake = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "stemlab:separation")
            for (id in queue) {
                wake.acquire(60 * 60 * 1000L)
                try {
                    if (id.startsWith(DL)) downloadFromPc(id.removePrefix(DL)) else process(id)
                } finally {
                    if (wake.isHeld) runCatching { wake.release() }
                }
                val done = synchronized(queued) { pending.decrementAndGet() == 0 }
                if (done) break
            }
            separator?.close()
            separator = null
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf(lastStartId)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        intent?.getStringExtra(EXTRA_CANCEL)?.let { cancel(it); return START_NOT_STICKY }
        intent?.getStringExtra(EXTRA_ID)?.let {
            val key = if (intent.getBooleanExtra(EXTRA_DOWNLOAD, false)) DL + it else it
            synchronized(queued) {
                if (!queued.add(key)) return START_NOT_STICKY
                pending.incrementAndGet()
            }
            queue.trySend(key)
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        Log.info("Tempo limite do serviço em segundo plano atingido; encerrando.")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf(startId)
    }

    private val queued = HashSet<String>()

    private fun downloadFromPc(id: String) {
        val title = Library.get(id)?.title ?: return
        try {
            report(id, title, tr("Baixando do computador"), 0f)
            Sync.download(id) { stage, f -> report(id, title, stage, f) }
        } catch (_: Cancelled) {
            Log.info("Download de \"$title\" cancelado")
        } catch (t: Throwable) {
            Log.error("Falha ao baixar \"$title\" do computador", t)
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                android.widget.Toast.makeText(this, tr("Falha ao baixar \"%s\": %s", title, t.message), android.widget.Toast.LENGTH_LONG).show()
            }
        } finally {
            Library.clearProgress(id)
            cancelled.remove(id)
            synchronized(queued) { queued.remove(DL + id) }
        }
    }

    /** Gives the song to the PC app; it shows up as "separating on the PC" and downloads when ready. */
    private fun handToPc(id: String, song: Song): Boolean {
        val dir = Library.dir(this, id)
        val pcId = Sync.sendToPc(song, File(dir, Library.SOURCE)) ?: return false
        val cover = File(dir, Library.COVER).takeIf { it.exists() }?.readBytes()
        Library.delete(this, id)
        val moved = song.copy(id = pcId, status = "pc", origin = "pc", autoDownload = true, error = null, url = song.url)
        Library.dir(this, pcId).mkdirs()
        cover?.let { File(Library.dir(this, pcId), Library.COVER).writeBytes(it) }
        Library.save(this, moved)
        Library.setProgress(pcId, tr("Na fila do computador"), 0f)
        Setlists.replaceSong(this, id, pcId)
        if (Playback.currentId == id) Playback.currentId = null
        Sync.startLoop()
        return true
    }

    private fun process(id: String) {
        try { processInner(id) } finally {
            cancelled.remove(id)
            synchronized(queued) { queued.remove(id) }
        }
    }

    private fun processInner(id: String) {
        val song = Library.get(id) ?: return
        if (Prefs.usePc(this)) {
            report(id, song.title, tr("Enviando ao computador"), 0f)
            if (handToPc(id, song)) { Library.clearProgress(id); return }
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                android.widget.Toast.makeText(this, tr("Computador não encontrado. Separando no celular."), android.widget.Toast.LENGTH_LONG).show()
            }
        }
        activeLocal.incrementAndGet()
        val dir = Library.dir(this, id)
        val mix = File(dir, "mix.pcm")
        try {
            Library.save(this, song.copy(status = "processing", error = null))
            val source = File(dir, Library.SOURCE)
            if (!source.exists() && song.url != null) {
                report(id, song.title, tr("Baixando"), 0f)
                val part = File(dir, "source.part")
                timed("baixar do YouTube") { YouTube.download(song.url, part) { report(id, song.title, tr("Baixando"), it) } }
                part.renameTo(source)
            }
            report(id, song.title, tr("Lendo áudio"), 0f)
            val frames = timed("ler áudio") { Decoder.decodeToPcm(source, mix) { report(id, song.title, tr("Lendo áudio"), it) } }
            val durationMs = frames * 1000 / SAMPLE_RATE

            run {
                val prevPrio = runCatching { android.os.Process.getThreadPriority(android.os.Process.myTid()) }
                    .getOrDefault(android.os.Process.THREAD_PRIORITY_DEFAULT)
                runCatching { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_MORE_FAVORABLE) }
                try {
                    report(id, song.title, tr("Carregando modelo"), 0f)
                    val wantBackend = Prefs.phoneBackend(this@SeparationService)
                    val current = separator
                    val sep = if (current != null && current.activeBackend == wantBackend) current else {
                        current?.close()
                        timed("carregar modelo ($wantBackend)") {
                            Separator(ensureModelFile(this@SeparationService).absolutePath, backend = wantBackend)
                        }.also { separator = it }
                    }

                    report(id, song.title, tr("Separando"), 0f)
                    timed("separar no celular (${durationMs / 1000} s de música, ${sep.activeBackend})") {
                        sep.separate(mix, dir, Separator.overlapFor(Prefs.phoneQuality(this@SeparationService))) { report(id, song.title, tr("Separando"), it) }
                    }
                } finally {
                    runCatching { android.os.Process.setThreadPriority(prevPrio) }
                }
            }

            source.delete()
            report(id, song.title, tr("Analisando batidas"), 0f)
            runCatching { timed("batidas") { Beats.analyze(dir) } }
            runCatching { Keys.analyze(dir) }
            Library.save(this, song.copy(status = "done", durationMs = durationMs, error = null))
        } catch (_: Cancelled) {
            // Added by mistake: the song goes away completely.
            Log.info("Separação de \"${song.title}\" cancelada")
            Setlists.purgeSong(this, id)
            Library.delete(this, id)
        } catch (t: Throwable) {
            Log.error("Falha ao processar \"${song.title}\" ($id)", t)
            STEM_FILES.forEach { File(dir, "$it.wav").delete() }
            Library.save(this, song.copy(status = "error", error = t.message ?: t.javaClass.simpleName))
        } finally {
            activeLocal.decrementAndGet()
            mix.delete()
            Library.clearProgress(id)
        }
    }

    /** Updates the progress; throws [Cancelled] once the user cancelled this song, which stops the work. */
    private fun report(id: String, title: String, stage: String, fraction: Float) {
        if (id in cancelled) throw Cancelled()
        Library.setProgress(id, stage, fraction)
        val now = System.currentTimeMillis()
        if (now - lastNotify > 1000 || fraction == 0f) {
            lastNotify = now
            getSystemService(NotificationManager::class.java)
                .notify(NOTIF_ID, notification("$stage: $title", fraction, id))
        }
    }

    private fun notification(text: String, fraction: Float, id: String? = null): Notification =
        Notification.Builder(this, CHANNEL)
            .apply {
                if (id != null) {
                    val cancel = PendingIntent.getService(
                        this@SeparationService, id.hashCode(),
                        Intent(this@SeparationService, SeparationService::class.java).putExtra(EXTRA_CANCEL, id),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    )
                    addAction(Notification.Action.Builder(null, tr("Cancelar"), cancel).build())
                }
            }
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Ensaia")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, (fraction * 100).toInt(), false)
            .build()

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "separation"
        private const val NOTIF_ID = 1
        private const val EXTRA_ID = "songId"
        private const val EXTRA_DOWNLOAD = "download"
        private const val EXTRA_CANCEL = "cancel"

        /** Tracks songs currently executing local on-device separation. */
        private val activeLocal = AtomicInteger(0)
        val isBusy: Boolean get() = activeLocal.get() > 0

        /** Songs whose running job should stop at its next progress update. */
        private val cancelled = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

        private class Cancelled : RuntimeException("cancelada")

        /**
         * Stops the separation or download of [songId]. A song being separated here is deleted;
         * a download from the PC stops and the song stays on the PC.
         */
        fun cancel(songId: String) { cancelled.add(songId) }
        private const val DL = "dl:"
        private const val MODEL = "htdemucs.onnx"

        fun ensureModelFile(ctx: Context): File {
            val f = File(ctx.filesDir, MODEL)
            val expected = ctx.assets.openFd(MODEL).use { it.length }
            if (!f.exists() || f.length() != expected) {
                val tmp = File(ctx.filesDir, "$MODEL.tmp")
                ctx.assets.open(MODEL).use { input -> tmp.outputStream().use { input.copyTo(it, 1 shl 20) } }
                tmp.renameTo(f)
            }
            return f
        }

        fun enqueue(ctx: Context, songId: String) {
            runCatching {
                ctx.startForegroundService(Intent(ctx, SeparationService::class.java).putExtra(EXTRA_ID, songId))
            }.onFailure { Log.error("Não foi possível iniciar o serviço para $songId", it) }
        }

        /** Downloads a song from the PC library. */
        fun download(ctx: Context, songId: String) {
            runCatching {
                ctx.startForegroundService(
                    Intent(ctx, SeparationService::class.java).putExtra(EXTRA_ID, songId).putExtra(EXTRA_DOWNLOAD, true),
                )
            }.onFailure { Log.error("Não foi possível iniciar download em segundo plano para $songId", it) }
        }
    }
}

package app.stemlab

import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.Process
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Isolated helper service running in the `:bench` process.
 * Each backend is benchmarked inside a fresh process so a native NNAPI HAL abort or native OOM
 * can only terminate `:bench`, leaving the main Ensaia app alive and freeing 100% of native memory.
 *
 * IMPORTANT: Never call `Log.init(this)` here, so `ensaia.log` is written solely by the main process.
 */
class BenchmarkService : Service() {
    private val executor = Executors.newSingleThreadExecutor()
    private val started = AtomicBoolean(false)
    private val messenger = Messenger(IncomingHandler())

    private inner class IncomingHandler : Handler(Looper.getMainLooper()) {
        override fun handleMessage(msg: Message) {
            when (msg.what) {
                MSG_RUN -> {
                    val replyTo = msg.replyTo ?: return
                    val data = msg.data
                    val modelPath = data.getString(EXTRA_MODEL) ?: return
                    val backend = data.getString(EXTRA_BACKEND) ?: return
                    if (!started.compareAndSet(false, true)) return
                    executor.execute {
                        val prevPrio = runCatching { Process.getThreadPriority(Process.myTid()) }
                            .getOrDefault(Process.THREAD_PRIORITY_DEFAULT)
                        runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_MORE_FAVORABLE) }
                        var loadMs = -1L
                        val res = try {
                            val t0 = System.nanoTime()
                            Separator(modelPath, backend = backend, allowFallback = false).use { sep ->
                                loadMs = (System.nanoTime() - t0) / 1_000_000L
                                if (sep.activeBackend != backend) error("não suportado")
                                Result.success(sep.benchmarkOneChunkMs())
                            }
                        } catch (t: Throwable) {
                            Result.failure(t)
                        } finally {
                            runCatching { Process.setThreadPriority(prevPrio) }
                        }
                        android.util.Log.i(
                            "EnsaiaBench",
                            "[$backend] " + (res.getOrNull()?.let { "load=${loadMs}ms run=${it}ms" }
                                ?: "falhou: ${res.exceptionOrNull()?.message}"),
                        )
                        val reply = Message.obtain(null, MSG_RESULT).apply {
                            this.data = Bundle().apply {
                                putString(EXTRA_BACKEND, backend)
                                putBoolean(EXTRA_OK, res.isSuccess)
                                putLong(EXTRA_MS, res.getOrDefault(-1L))
                                putLong(EXTRA_LOAD_MS, loadMs)
                                putString(EXTRA_ERROR, res.exceptionOrNull()?.let { it.message ?: it.javaClass.simpleName })
                            }
                        }
                        runCatching { replyTo.send(reply) }
                    }
                }
                MSG_SHUTDOWN -> {
                    stopSelf()
                    Process.killProcess(Process.myPid())
                }
                else -> super.handleMessage(msg)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder = messenger.binder

    override fun onUnbind(intent: Intent?): Boolean = false

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
        Process.killProcess(Process.myPid())
    }

    companion object {
        const val MSG_RUN = 1
        const val MSG_RESULT = 2
        const val MSG_SHUTDOWN = 3

        const val EXTRA_MODEL = "model"
        const val EXTRA_BACKEND = "backend"
        const val EXTRA_OK = "ok"
        const val EXTRA_MS = "ms"
        const val EXTRA_LOAD_MS = "loadMs"
        const val EXTRA_ERROR = "error"
    }
}

/** Coordinates sequential, crash-proof backend benchmarking from Settings in the main process. */
object BenchmarkRunner {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var activeJob: Job? = null

    val stage = mutableStateOf<String?>(null)
    val results = mutableStateOf<List<Separator.BenchResult>>(emptyList())
    val warning = mutableStateOf<String?>(null)

    fun start(ctx: Context, onComplete: (bestBackend: String?) -> Unit = {}) {
        if (stage.value != null) return
        if (SeparationService.isBusy) {
            warning.value = tr("Aguarde a separação atual terminar antes de testar a velocidade.")
            return
        }
        warning.value = null
        results.value = emptyList()
        stage.value = tr("Preparando modelo…")
        val appCtx = ctx.applicationContext
        activeJob = scope.launch {
            try {
                val modelPath = withContext(Dispatchers.IO) {
                    val path = SeparationService.ensureModelFile(appCtx).absolutePath
                    Separator.cleanupLegacyCache(path)
                    path
                }
                val collected = ArrayList<Separator.BenchResult>()
                val backends = Separator.ALL_BACKENDS
                backends.forEachIndexed { idx, backend ->
                    stage.value = tr("Testando %s (%d/%d)…", Separator.backendName(backend), idx + 1, backends.size)
                    val r = runSingleIsolated(appCtx, modelPath, backend, timeoutMs = 180_000L)
                    if (r.ms != null) {
                        val loadPart = r.loadMs?.let { "carga=${it}ms, " } ?: ""
                        Log.info("Bench isolado [$backend]: ${loadPart}trecho=${r.ms}ms")
                    } else {
                        Log.info("Bench isolado [$backend]: falhou (${r.error ?: "desconhecido"})")
                    }
                    collected.add(r)
                    results.value = collected.toList()
                }
                Prefs.setLastBenchRaw(appCtx, encodeResults(collected))
                Prefs.setNnapiFailed(appCtx, collected.any { it.backend == Separator.BACKEND_NNAPI && it.ms == null })
                val best = collected.filter { it.ms != null }.minByOrNull { it.ms!! }
                if (best != null) Prefs.setPhoneBackend(appCtx, best.backend)
                onComplete(best?.backend)
            } catch (_: CancellationException) {
                Log.info("Bench isolado cancelado")
            } catch (t: Throwable) {
                Log.error("Falha no benchmark isolado", t)
            } finally {
                stage.value = null
                activeJob = null
            }
        }
    }

    fun cancel() {
        activeJob?.cancel()
    }

    private suspend fun runSingleIsolated(
        appCtx: Context,
        modelPath: String,
        backend: String,
        timeoutMs: Long,
    ): Separator.BenchResult {
        val resultDeferred = CompletableDeferred<Separator.BenchResult>()
        val diedDeferred = CompletableDeferred<Unit>()
        val bound = AtomicBoolean(false)
        val serviceRef = AtomicReference<Messenger?>(null)
        val binderRef = AtomicReference<IBinder?>(null)

        val replyHandler = Handler(Looper.getMainLooper(), Handler.Callback { msg ->
            if (msg.what == BenchmarkService.MSG_RESULT) {
                val b = msg.data
                val ok = b.getBoolean(BenchmarkService.EXTRA_OK, false)
                val ms = b.getLong(BenchmarkService.EXTRA_MS, -1L).takeIf { ok && it >= 0L }
                val loadMs = b.getLong(BenchmarkService.EXTRA_LOAD_MS, -1L).takeIf { it >= 0L }
                val err = b.getString(BenchmarkService.EXTRA_ERROR)
                resultDeferred.complete(Separator.BenchResult(backend, ms, err, loadMs))
                true
            } else {
                false
            }
        })
        val replyMessenger = Messenger(replyHandler)
        val deathRecipient = IBinder.DeathRecipient {
            diedDeferred.complete(Unit)
            resultDeferred.complete(Separator.BenchResult(backend, null, "processo encerrado (driver/memória)"))
        }

        val conn = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                if (service == null) {
                    resultDeferred.complete(Separator.BenchResult(backend, null, "serviço indisponível"))
                    return
                }
                binderRef.set(service)
                runCatching { service.linkToDeath(deathRecipient, 0) }
                val m = Messenger(service)
                serviceRef.set(m)
                val runMsg = Message.obtain(null, BenchmarkService.MSG_RUN).apply {
                    replyTo = replyMessenger
                    data = Bundle().apply {
                        putString(BenchmarkService.EXTRA_MODEL, modelPath)
                        putString(BenchmarkService.EXTRA_BACKEND, backend)
                    }
                }
                runCatching { m.send(runMsg) }.onFailure { err ->
                    resultDeferred.complete(Separator.BenchResult(backend, null, err.message ?: "falha de comunicação"))
                }
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                diedDeferred.complete(Unit)
                resultDeferred.complete(Separator.BenchResult(backend, null, "processo encerrado (driver/memória)"))
            }

            override fun onBindingDied(name: ComponentName?) {
                diedDeferred.complete(Unit)
                resultDeferred.complete(Separator.BenchResult(backend, null, "processo encerrado (driver/memória)"))
            }
        }

        return try {
            val ok = appCtx.bindService(
                Intent(appCtx, BenchmarkService::class.java),
                conn,
                Context.BIND_AUTO_CREATE,
            )
            bound.set(ok)
            if (!ok) {
                Separator.BenchResult(backend, null, "não foi possível iniciar serviço")
            } else {
                withTimeoutOrNull(timeoutMs) { resultDeferred.await() }
                    ?: Separator.BenchResult(backend, null, "tempo esgotado")
            }
        } finally {
            withContext(NonCancellable) {
                // Unbind BEFORE asking :bench to exit so ActivityManager does not auto-restart it.
                if (bound.getAndSet(false)) {
                    runCatching { appCtx.unbindService(conn) }
                }
                serviceRef.getAndSet(null)?.let { m ->
                    runCatching { m.send(Message.obtain(null, BenchmarkService.MSG_SHUTDOWN)) }
                }
                val binder = binderRef.getAndSet(null)
                if (binder != null) {
                    withTimeoutOrNull(1500L) { diedDeferred.await() }
                    runCatching { binder.unlinkToDeath(deathRecipient, 0) }
                }
                delay(300L)
            }
        }
    }

    fun encodeResults(list: List<Separator.BenchResult>): String =
        list.joinToString(";") { "${it.backend}=${it.ms ?: -1L}" }

    fun decodeResults(raw: String?): List<Separator.BenchResult> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(';').mapNotNull { entry ->
            val parts = entry.split('=', limit = 2)
            if (parts.size != 2) return@mapNotNull null
            val backend = parts[0]
            if (backend !in Separator.ALL_BACKENDS) return@mapNotNull null
            val ms = parts[1].toLongOrNull() ?: return@mapNotNull null
            if (ms >= 0L) Separator.BenchResult(backend, ms) else Separator.BenchResult(backend, null, "falhou")
        }
    }

    fun formatSummary(list: List<Separator.BenchResult>): String =
        list.joinToString(" · ") { r ->
            val name = Separator.backendShortName(r.backend)
            if (r.ms != null) "$name: %.1fs".format(Locale.US, r.ms / 1000f)
            else "$name: ${tr("incompatível")}"
        }
}

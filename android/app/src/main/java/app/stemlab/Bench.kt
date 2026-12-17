package app.stemlab

import android.content.Context
import android.util.Log
import java.io.File
import java.io.RandomAccessFile
import kotlin.concurrent.thread

/**
 * Debug-only timing of the separator under different session settings.
 * Started with: am start -n app.stemlab/.MainActivity --es bench "4,0,|5,0,|4,1,"
 * Each entry is threads,unused,affinity (the middle field was the old XNNPACK switch).
 */
object Bench {
    private const val CHUNKS = 4

    fun run(ctx: Context, spec: String) = thread(name = "bench") {
        try {
            val model = File(ctx.filesDir, "htdemucs.onnx")
            val stem = Library.songs.value.firstOrNull { it.status == "done" }
                ?.let { File(Library.dir(ctx, it.id), "other.wav") } ?: error("no song")
            val pcm = File(ctx.cacheDir, "bench.pcm")
            val bytes = (Separator.STRIDE.toLong() * (CHUNKS - 1) + Separator.N) * 4
            RandomAccessFile(stem, "r").use { raf ->
                raf.seek(WAV_HEADER + 30L * SAMPLE_RATE * 4) // skip the intro
                val buf = ByteArray(bytes.toInt())
                raf.readFully(buf)
                pcm.writeBytes(buf)
            }
            val out = File(ctx.cacheDir, "bench").apply { mkdirs() }
            for (entry in spec.split('|')) {
                val f = entry.split(',')
                val t0 = System.nanoTime()
                val result = runCatching {
                    Separator(model.absolutePath, f[0].toInt(), f.getOrNull(2)?.ifEmpty { null }).use { sep ->
                        val loaded = System.nanoTime()
                        val marks = ArrayList<Long>()
                        marks.add(loaded)
                        sep.separate(pcm, out) { marks.add(System.nanoTime()) }
                        val per = (1 until marks.size).map { (marks[it] - marks[it - 1]) / 1e6 }
                        "load=%.0fms chunks=%s avgAfterFirst=%.0fms".format(
                            (loaded - t0) / 1e6, per.joinToString(",") { "%.0f".format(it) }, per.drop(1).average(),
                        )
                    }
                }
                Log.i("StemBench", "[$entry] " + (result.getOrNull() ?: "FAILED ${result.exceptionOrNull()}"))
            }
            out.deleteRecursively()
            pcm.delete()
        } catch (t: Throwable) {
            Log.i("StemBench", "FAILED $t")
        }
        Log.i("StemBench", "DONE")
    }
}

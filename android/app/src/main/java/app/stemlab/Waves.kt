package app.stemlab

import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteOrder
import java.nio.channels.FileChannel

/** Waveform overview of each stem, drawn in the studio player. Kept beside the stem as "<stem>.peaks". */
object Waves {
    /** Columns of one overview: one byte (0..255) each. */
    const val BUCKETS = 480
    private const val VERSION = 1

    private val memory = HashMap<String, FloatArray>()

    /** Peaks (0..1) of [stem], from the cache file or computed from its WAV; null if the stem is missing. */
    fun load(dir: File, stem: String): FloatArray? {
        val wav = File(dir, "$stem.wav")
        if (!wav.exists()) return null
        val key = wav.path + ":" + wav.lastModified()
        synchronized(memory) { memory[key] }?.let { return it }
        val file = File(dir, "$stem.peaks")
        val cached = if (file.exists() && file.lastModified() >= wav.lastModified()) {
            runCatching {
                val b = file.readBytes()
                if (b.size == BUCKETS + 1 && b[0].toInt() == VERSION) FloatArray(BUCKETS) { (b[it + 1].toInt() and 0xFF) / 255f } else null
            }.getOrNull()
        } else null
        val peaks = cached ?: runCatching { timed("forma de onda ${wav.nameWithoutExtension}") { compute(wav) } }.getOrNull()?.also { p ->
            runCatching {
                file.writeBytes(byteArrayOf(VERSION.toByte()) + ByteArray(BUCKETS) { (p[it] * 255).toInt().coerceIn(0, 255).toByte() })
            }
        } ?: return null
        synchronized(memory) { memory[key] = peaks }
        return peaks
    }

    /** Peak of each column, sampled sparsely: enough for a picture and fast on a phone. */
    private fun compute(wav: File): FloatArray = RandomAccessFile(wav, "r").use { f ->
        val buf = f.channel.map(FileChannel.MapMode.READ_ONLY, WAV_HEADER.toLong(), f.length() - WAV_HEADER)
            .order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val frames = buf.capacity() / 2
        val out = FloatArray(BUCKETS)
        if (frames == 0) return out
        val per = frames.toDouble() / BUCKETS
        val step = maxOf(1, (per / 600).toInt())
        for (b in 0 until BUCKETS) {
            val start = (b * per).toInt()
            val end = minOf(frames, ((b + 1) * per).toInt())
            var peak = 0
            var i = start
            while (i < end) {
                val l = buf.get(2 * i).toInt().let { if (it < 0) -it else it }
                val r = buf.get(2 * i + 1).toInt().let { if (it < 0) -it else it }
                if (l > peak) peak = l
                if (r > peak) peak = r
                i += step
            }
            // Square root so quiet passages still show, as on the PC.
            out[b] = kotlin.math.sqrt(peak / 32768f).coerceIn(0f, 1f)
        }
        out
    }
}

/** Waveform overviews of a song's stems, loaded off the main thread; null entries while loading or missing. */
@Composable
fun rememberPeaks(dir: File, stems: List<String>): List<FloatArray?> {
    val state = produceState<List<FloatArray?>>(List(stems.size) { null }, dir, stems) {
        val list = MutableList<FloatArray?>(stems.size) { null }
        for (i in stems.indices) {
            list[i] = withContext(Dispatchers.IO) { Waves.load(dir, stems[i]) }
            value = list.toList()
        }
    }
    return state.value
}

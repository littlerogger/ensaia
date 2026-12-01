package app.stemlab

import org.jflac.FLACDecoder
import org.jflac.PCMProcessor
import org.jflac.metadata.StreamInfo
import org.jflac.util.ByteData
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

/**
 * The stems are stored as FLAC (lossless, small). For playback each one is decoded once into a raw
 * 16-bit stereo file in the cache folder, which the mixer memory-maps. Also builds waveform peaks.
 */
object StemCache {
    const val PEAK_HOP = 512
    private const val KEEP_SONGS = 12
    private val pool = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors().coerceIn(2, 8))

    fun dir(songId: String) = File(Paths.cache, songId)
    fun pcm(songId: String, stem: String) = File(dir(songId), "$stem.pcm")
    fun peaks(songId: String, stem: String) = File(dir(songId), "$stem.peaks")

    /** Makes sure every stem of [song] has a decoded file; [onProgress] gets 0..1. */
    fun prepare(song: Song, onProgress: (Float) -> Unit = {}) {
        val d = dir(song.id).apply { mkdirs() }
        d.setLastModified(System.currentTimeMillis())
        val todo = song.stems.filter { !File(d, "$it.done").exists() }
        if (todo.isNotEmpty()) {
            var done = 0
            onProgress(0f)
            todo.map { stem ->
                pool.submit {
                    decode(File(Library.dir(song.id), "$stem.flac"), pcm(song.id, stem), peaks(song.id, stem))
                    File(d, "$stem.done").writeText("")
                    synchronized(this) { done++; onProgress(done.toFloat() / todo.size) }
                }
            }.forEach { it.get() }
        }
        trim()
    }

    fun forget(songId: String) {
        dir(songId).deleteRecursively()
    }

    /** Keeps the cache to the most recently opened songs. */
    private fun trim() {
        val dirs = (Paths.cache.listFiles() ?: return).filter { it.isDirectory }.sortedByDescending { it.lastModified() }
        dirs.drop(KEEP_SONGS).forEach { it.deleteRecursively() }
    }

    fun loadPeaks(songId: String, stem: String): ByteArray =
        runCatching { peaks(songId, stem).readBytes() }.getOrDefault(ByteArray(0))

    /** FLAC (16 or 24 bit, mono or stereo) -> interleaved 16-bit stereo little-endian, plus peaks (0..255 per hop). */
    private fun decode(src: File, dst: File, peaksOut: File) {
        val tmp = File(dst.path + ".tmp")
        val peaks = java.io.ByteArrayOutputStream()
        BufferedOutputStream(FileOutputStream(tmp), 1 shl 18).use { out ->
            src.inputStream().buffered(1 shl 18).use { input ->
                val dec = FLACDecoder(input)
                var bits = 16
                var channels = 2
                var peak = 0
                var inHop = 0
                val two = ByteArray(4)
                dec.addPCMProcessor(object : PCMProcessor {
                    override fun processStreamInfo(info: StreamInfo) {
                        bits = info.bitsPerSample
                        channels = info.channels
                        if (info.sampleRate != SAMPLE_RATE) error("Taxa de amostragem inesperada: ${info.sampleRate}")
                    }

                    override fun processPCM(pcm: ByteData) {
                        val data = pcm.data
                        val bytesPer = bits / 8
                        val frameBytes = bytesPer * channels
                        val frames = pcm.len / frameBytes
                        var o = 0
                        for (f in 0 until frames) {
                            var l = 0
                            var r = 0
                            for (c in 0 until minOf(channels, 2)) {
                                val b = o + c * bytesPer
                                val v = if (bytesPer == 3) {
                                    ((data[b + 2].toInt() shl 16) or ((data[b + 1].toInt() and 0xFF) shl 8) or (data[b].toInt() and 0xFF)) shr 8
                                } else {
                                    (data[b + 1].toInt() shl 8) or (data[b].toInt() and 0xFF)
                                }
                                if (c == 0) l = v else r = v
                            }
                            if (channels == 1) r = l
                            o += frameBytes
                            two[0] = l.toByte(); two[1] = (l shr 8).toByte()
                            two[2] = r.toByte(); two[3] = (r shr 8).toByte()
                            out.write(two)
                            val a = maxOf(kotlin.math.abs(l), kotlin.math.abs(r))
                            if (a > peak) peak = a
                            if (++inHop == PEAK_HOP) {
                                peaks.write(minOf(255, peak shr 7))
                                peak = 0
                                inHop = 0
                            }
                        }
                    }
                })
                dec.decode()
            }
        }
        dst.delete()
        tmp.renameTo(dst)
        peaksOut.writeBytes(peaks.toByteArray())
    }
}

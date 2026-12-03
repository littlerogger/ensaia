package app.stemlab

import kotlinx.coroutines.flow.MutableStateFlow
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Saves stems or the current mix as WAV / FLAC (24-bit) or MP3 (320 kbps).
 * Stems without tempo or pitch changes come straight from the stored FLAC (no quality loss);
 * anything that needs mixing or processing is rendered here and then encoded by export.py.
 */
object Export {
    enum class Format(val ext: String, val label: String) { WAV("wav", "WAV"), FLAC("flac", "FLAC"), MP3("mp3", "MP3") }

    /** (label, 0..1) while an export runs. */
    val progress = MutableStateFlow<Pair<String, Float>?>(null)

    fun defaultDir(song: Song): File {
        val music = File(System.getProperty("user.home"), "Music").takeIf { it.isDirectory } ?: File(System.getProperty("user.home"))
        val name = listOf(song.artist, song.title).filter { it.isNotBlank() }.joinToString(" - ")
        return File(File(music, "Ensaia"), safe(name.ifBlank { song.id }))
    }

    private fun safe(s: String) = s.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(120)

    /**
     * [stems]: indices to export one file each; empty = one file with the current mix.
     * [applyFx]: apply the player's speed and pitch. Returns the written files.
     */
    fun run(song: Song, params: MixParams, stems: List<Int>, format: Format, applyFx: Boolean, dir: File): List<File> {
        dir.mkdirs()
        val fx = applyFx && params.needsStretch
        val out = ArrayList<File>()
        val jobs: List<Pair<String, Int>> = if (stems.isEmpty()) listOf("Mix" to -1) else stems.map { stemDef(song.stems[it]).label to it }
        try {
            jobs.forEachIndexed { k, (label, idx) ->
                fun report(f: Float) { progress.value = tr("Exportando %s", label) to (k + f) / jobs.size }
                report(0f)
                val target = File(dir, safe("${song.title} - $label") + ".${format.ext}")
                val stored = if (idx >= 0) File(Library.dir(song.id), "${song.stems[idx]}.flac") else null
                when {
                    stored != null && !fx && format == Format.FLAC -> stored.copyTo(target, overwrite = true)
                    stored != null && !fx -> convert(stored, target, format) { report(it) }
                    else -> {
                        val tmp = File.createTempFile("stemlab-export", ".wav")
                        try {
                            render(song, params, idx, fx, tmp) { report(it * 0.7f) }
                            convert(tmp, target, format) { report(0.7f + it * 0.3f) }
                        } finally { tmp.delete() }
                    }
                }
                out.add(target)
            }
        } finally {
            progress.value = null
        }
        return out
    }

    /** Renders the mix (or one stem) to a 32-bit float WAV. */
    private fun render(song: Song, params: MixParams, only: Int, fx: Boolean, dst: File, onProgress: (Float) -> Unit) {
        val mixer = StemMixer(song.id, song.stems)
        val gains = if (only >= 0) FloatArray(song.stems.size) { if (it == only) 1f else 0f } else params.effectiveGains()
        val pans = if (only >= 0) FloatArray(song.stems.size) else params.pans
        val stretch = if (fx) TimePitch(params.speed, params.semitones) else null
        val block = FloatArray(StemMixer.BLOCK * 2)
        val buf = FloatArray(StemMixer.BLOCK * 8)
        var frames = 0L
        val bb = ByteBuffer.allocate(StemMixer.BLOCK * 8 * 4).order(ByteOrder.LITTLE_ENDIAN)
        try {
            BufferedOutputStream(FileOutputStream(dst), 1 shl 18).use { o ->
                o.write(ByteArray(44))
                fun put(a: FloatArray, n: Int) {
                    bb.clear()
                    for (i in 0 until n * 2) bb.putFloat(a[i])
                    o.write(bb.array(), 0, n * 8)
                    frames += n
                }
                var p = 0L
                val total = mixer.totalFrames
                while (p < total) {
                    val n = minOf(StemMixer.BLOCK.toLong(), total - p).toInt()
                    mixer.mix(p, n, gains, pans, block)
                    p += n
                    if (stretch != null) {
                        stretch.feed(block, n)
                        while (true) { val got = stretch.pull(buf, buf.size / 2); if (got == 0) break; put(buf, got) }
                    } else put(block, n)
                    if ((p / StemMixer.BLOCK) % 200 == 0L) onProgress(p.toFloat() / total)
                }
            }
        } finally {
            mixer.close()
        }
        val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        val data = frames * 8
        h.put("RIFF".toByteArray()).putInt((36 + data).toInt()).put("WAVE".toByteArray())
        h.put("fmt ".toByteArray()).putInt(16).putShort(3).putShort(2) // IEEE float, stereo
        h.putInt(SAMPLE_RATE).putInt(SAMPLE_RATE * 8).putShort(8).putShort(32)
        h.put("data".toByteArray()).putInt(data.toInt())
        RandomAccessFile(dst, "rw").use { it.write(h.array()) }
    }

    private fun convert(src: File, dst: File, format: Format, onProgress: (Float) -> Unit) {
        val engine = SepEngine.location
        val python = engine.python
        val script = File(engine.scripts, "export.py")
        if (!python.exists()) error(tr("Para salvar em %s, separe uma música primeiro: o motor é baixado na primeira separação. WAV funciona sem ele.", format.ext.uppercase()))
        val p = ProcessBuilder(python.path, "-u", script.path, src.path, dst.path, format.ext).redirectErrorStream(true).start()
        val tail = ArrayDeque<String>()
        p.inputStream.bufferedReader().forEachLine { line ->
            if (line.startsWith("PROGRESS ")) line.removePrefix("PROGRESS ").toFloatOrNull()?.let(onProgress)
            else if (line.isNotBlank()) { tail.addLast(line); if (tail.size > 5) tail.removeFirst() }
        }
        if (p.waitFor() != 0 || !dst.exists()) error(tr("Falha ao salvar %s: %s", dst.name, tail.lastOrNull() ?: ""))
    }
}

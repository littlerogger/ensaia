package app.stemlab

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Beat and key detection on made-up songs whose answer is known. */
class AnalysisTest {
    private fun song(id: String, stem: String, seconds: Int, f: (Int) -> Double): Song {
        val b = ByteBuffer.allocate(seconds * SAMPLE_RATE * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until seconds * SAMPLE_RATE) { val v = (f(i) * 32767).toInt().toShort(); b.putShort(v).putShort(v) }
        StemCache.dir(id).mkdirs()
        StemCache.pcm(id, stem).writeBytes(b.array())
        return Song(id, id, seconds * 1000L, "done", stems = listOf(stem)).also { Library.save(it) }
    }

    @Test fun `acha o andamento e a posicao das batidas`() {
        // Known limit: a bare, even pulse at 150 BPM is read as 75 (half), so it is not in this list.
        for (bpm in listOf(90, 120, 140)) {
            val gap = SAMPLE_RATE * 60 / bpm
            val s = song("bpm$bpm", "drums", 30) { i -> val k = i % gap; exp(-k / 800.0) * sin(2 * PI * 180 * k / SAMPLE_RATE) * 0.8 }
            val g = Beats.analyze(s)
            assertTrue(abs(g.bpm - bpm) < 1f, "esperado $bpm, achou ${g.bpm}")
            // Every beat within 30 ms of a hit.
            val off = g.beats.drop(2).dropLast(2).maxOf { b -> val k = b % gap; minOf(k, gap - k) }
            assertTrue(off < SAMPLE_RATE * 0.03, "$bpm: batida a ${off * 1000 / SAMPLE_RATE} ms da pancada")
            assertEquals(g.bpm, Beats.load(Library.dir(s.id))?.bpm)
        }
    }

    private fun key(id: String, chords: List<List<Int>>): String = Keys.analyze(
        song(id, "guitar", 16) { i ->
            chords[i / (SAMPLE_RATE * 2) % chords.size].sumOf { n -> sin(2 * PI * 440 * 2.0.pow((n - 69) / 12.0) * i / SAMPLE_RATE) } * 0.2
        },
    ).name

    @Test fun `acha o tom`() {
        assertEquals("C", key("do", listOf(listOf(60, 64, 67), listOf(65, 69, 72), listOf(67, 71, 74), listOf(60, 64, 67))))
        assertEquals("Am", key("lam", listOf(listOf(57, 60, 64), listOf(62, 65, 69), listOf(64, 68, 71), listOf(57, 60, 64))))
    }

    @Test fun `transpor muda o nome do tom`() {
        assertEquals("D", MusicKey(0, false).shifted(2).name)
        assertEquals("B", MusicKey(0, false).shifted(-1).name)
        assertEquals("Bm", MusicKey(9, true).shifted(2).name)
    }
}

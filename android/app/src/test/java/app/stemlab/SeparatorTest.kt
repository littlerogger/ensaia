package app.stemlab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Cutting the song into segments and joining them again, with a stand-in model that returns the mix
 * itself at a different volume for each stem (modelo-eco.bin, made by
 * modelo-eco.py). Any gap,
 * repeated or misplaced piece shows up as a difference from the original.
 */
class SeparatorTest {
    @get:Rule val tmp = TemporaryFolder()
    private val gains = listOf(1f, 0.5f, 0.25f, 0.125f)

    private fun model(name: String) =
        tmp.newFile().apply { writeBytes(SeparatorTest::class.java.getResource("/$name.bin")!!.readBytes()) }

    private fun check(frames: Int, quality: String, signal: (Int) -> Double) {
        val model = model("modelo-eco")
        val pcm = ByteBuffer.allocate(frames * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) { pcm.putShort((signal(i) * 30000).toInt().toShort()); pcm.putShort((signal(i) * -15000).toInt().toShort()) }
        val mix = tmp.newFile().apply { writeBytes(pcm.array()) }
        val out = tmp.newFolder()
        var last = 0f
        Separator(model.path, 2, null).use { it.separate(mix, out, Separator.overlapFor(quality)) { p -> last = p } }
        assertEquals(1f, last, 0f)

        val src = pcm.apply { rewind() }.asShortBuffer()
        STEM_FILES.forEachIndexed { s, name ->
            val bytes = File(out, "$name.wav").readBytes()
            assertEquals("$name: tamanho", WAV_HEADER + frames * 4, bytes.size)
            val got = ByteBuffer.wrap(bytes, WAV_HEADER, frames * 4).slice().order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            var worst = 0f
            for (k in 0 until frames * 2) worst = maxOf(worst, abs(got[k] - src[k] * gains[s]))
            assertTrue("$name: diferença de $worst", worst <= 3f)
        }
    }

    private fun tone(i: Int) = sin(2 * PI * 220 * i / SAMPLE_RATE) * 0.9

    @Test fun `emenda os trechos sem falha na qualidade maxima`() = check(Separator.N * 2 + 12345, "max", ::tone)
    @Test fun `emenda os trechos sem falha na qualidade rapida`() = check(Separator.N * 2 + 12345, "fast", ::tone)
    @Test fun `musica menor que um trecho`() = check(50_000, "max", ::tone)

    @Test fun `silencio no comeco no meio e no fim nao estraga o resto`() {
        val n = Separator.N
        check(n * 7, "max") { i -> if (i in n * 3 / 2 until n * 2 || i in n * 4 until n * 5) tone(i) else 0.0 }
    }

    @Test fun `a passagem de um trecho para o outro e suave`() {
        // modelo-rampa.bin makes neighbouring segments disagree by more than a third of the volume.
        val frames = Separator.N * 2
        val pcm = ByteBuffer.allocate(frames * 4).order(ByteOrder.LITTLE_ENDIAN)
        repeat(frames * 2) { pcm.putShort(20000) }
        val mix = tmp.newFile().apply { writeBytes(pcm.array()) }
        val out = tmp.newFolder()
        Separator(model("modelo-rampa").path, 2, null).use { it.separate(mix, out) {} }
        val got = ByteBuffer.wrap(File(out, "drums.wav").readBytes(), WAV_HEADER, frames * 4).slice().order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        for (k in 2 until frames * 2) {
            val jump = abs(got[k] - got[k - 2])
            assertTrue("salto de $jump na amostra ${k / 2}", jump <= 3)
        }
    }
}

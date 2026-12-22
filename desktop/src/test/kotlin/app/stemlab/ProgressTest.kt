package app.stemlab

import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProgressTest {
    private fun time(d: LocalDate) = d.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test fun `a barra da musica nunca anda para tras`() {
        for (q in listOf(Quality.MAX, Quality.FAST, Quality.TURBO)) {
            val order = buildList {
                add("source" to 0f); add("source" to 1f); add("load" to 0f)
                if (q != Quality.TURBO) { add("vocals" to 0.02f); add("vocals" to 0.4f) }
                if (q == Quality.MAX) { add("backing" to 0.45f); add("backing" to 0.75f) }
                add("instruments" to 0.8f); add("instruments" to 0.95f); add("save" to 0.95f); add("tracks" to 0f); add("tracks" to 1f); add("beats" to 0f)
            }.map { (s, f) -> Progress.of(s, f, q, "") }
            order.zipWithNext { a, b ->
                assertTrue(b.overall >= a.overall, "$q: ${a.overall} -> ${b.overall}")
                assertTrue(b.step >= a.step, "$q: etapa ${a.step} -> ${b.step}")
            }
            assertEquals(Progress.steps(q).lastIndex, order.last().step)
        }
    }

    @Test fun `tempo restante sai da velocidade medida`() {
        val t = TimeLeft()
        assertNull(t.update("load", 0f, 1000))
        assertNull(t.update("vocals", 0.07f, 10_000))
        assertNull(t.update("vocals", 0.10f, 11_000), "cedo demais para dizer")
        // 30% in 10 s: the remaining 60% takes about 20 s.
        assertTrue(t.update("instruments", 0.37f, 20_000) in 19..20)
    }

    @Test fun `datas da biblioteca`() {
        I18n.choose(Lang.PT)
        val now = LocalDate.of(2026, 12, 22)
        fun d(days: Long) = relativeDate(time(now.minusDays(days)), time(now))
        assertEquals(listOf("hoje", "ontem", "há 6 dias", "há 1 semana", "há 2 semanas"), listOf(0L, 1, 6, 7, 14).map(::d))
        assertTrue("/26" in d(40) || "2026" in d(40), d(40))
    }

    @Test fun `continuar ensaiando volta onde parou`() {
        val minute = SAMPLE_RATE * 60L
        assertEquals(minute, Recents.resumeAt(Recents.Entry("a", minute), 240_000))
        assertEquals(0, Recents.resumeAt(Recents.Entry("a", SAMPLE_RATE * 2L), 240_000))
        assertEquals(0, Recents.resumeAt(Recents.Entry("a", minute * 4 - SAMPLE_RATE), 240_000))
        repeat(20) { Recents.stopped("m$it", it.toLong()) }
        Recents.stopped("m15", 99)
        assertEquals(12, Recents.all.size)
        assertEquals(Recents.Entry("m15", 99), Recents.all.first())
        assertEquals(1, Recents.all.count { it.id == "m15" })
    }
}

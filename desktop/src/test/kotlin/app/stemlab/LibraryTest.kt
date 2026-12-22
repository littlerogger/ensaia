package app.stemlab

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LibraryTest {
    @Test fun `os testes nao usam a biblioteca de verdade`() {
        assertTrue("test-home" in Paths.home.path, Paths.home.path)
        assertTrue("test-home" in Paths.cache.path, Paths.cache.path)
    }

    @Test fun `musica salva volta igual ao abrir o app`() {
        val song = Song("lib1", "Óculos \"ao vivo\"", 1234, "done", null, 5, "Os Paralamas", "https://x/y", listOf("vocals", "drums"), 98.5f, "fast", "Am")
        Library.save(song)
        Library.load()
        assertEquals(song, Library.get("lib1"))
    }

    @Test fun `musica interrompida volta para a fila`() {
        Library.save(Song("lib2", "Pela metade", 0, "processing"))
        Library.load()
        assertEquals("queued", Library.get("lib2")?.status)
    }

    @Test fun `pasta estragada nao impede as outras musicas de abrir`() {
        Library.save(Song("lib3", "Boa", 0, "done"))
        File(Library.dir("estragada").apply { mkdirs() }, "meta.json").writeText("{ isto não é")
        Library.load()
        assertEquals("Boa", Library.get("lib3")?.title)
    }

    @Test fun `excluir apaga os arquivos e tira do repertorio`() {
        Library.save(Song("lib4", "Vai embora", 0, "done"))
        val list = Setlists.create("Show", listOf("lib4", "outra"))
        Library.delete("lib4")
        assertFalse(Library.dir("lib4").exists())
        assertNull(Library.get("lib4"))
        assertEquals(listOf("outra"), Setlists.get(list.id)?.songs)
    }
}

class SetlistSyncTest {
    private fun theirs(id: String, name: String, at: Long) =
        JSONArray().put(JSONObject().put("id", id).put("name", name).put("songs", JSONArray(listOf("a", "b"))).put("updatedAt", at))

    @Test fun `vale a edicao mais recente`() {
        Setlists.merge(theirs("s1", "celular", 100), JSONObject())
        Setlists.merge(theirs("s1", "mais nova", 200), JSONObject())
        Setlists.merge(theirs("s1", "atrasada", 150), JSONObject())
        assertEquals("mais nova", Setlists.get("s1")?.name)
        Setlists.load()
        assertEquals(listOf("a", "b"), Setlists.get("s1")?.songs)
    }

    @Test fun `repertorio apagado no celular nao volta`() {
        Setlists.merge(theirs("s2", "x", 100), JSONObject())
        Setlists.merge(JSONArray(), JSONObject().put("s2", 150L))
        assertNull(Setlists.get("s2"))
        Setlists.merge(theirs("s2", "x", 100), JSONObject())
        assertNull(Setlists.get("s2"))
    }

    @Test fun `editado depois de apagado continua existindo`() {
        Setlists.merge(theirs("s3", "salvo", 200), JSONObject().put("s3", 150L))
        assertEquals("salvo", Setlists.get("s3")?.name)
    }
}

class UpdatesTest {
    @Test fun `compara versoes`() {
        assertTrue(Updates.newer("0.5.7", "0.5.6"))
        assertTrue(Updates.newer("0.10.0", "0.9.1"))
        assertTrue(Updates.newer("1.0", "0.5.6"))
        assertFalse(Updates.newer("0.5.6", "0.5.6"))
        assertFalse(Updates.newer("0.5.6", "0.5.6.0"))
        assertFalse(Updates.newer("0.5.5", "0.5.6"))
    }
}

class QualityTest {
    @Test fun `sem placa NVIDIA o padrao e o turbo`() {
        assertEquals("max", Quality.default(nvidia = true))
        assertEquals("turbo", Quality.default(nvidia = false))
        assertEquals("turbo", Quality.parse("turbo"))
        assertEquals("max", Quality.parse("balanced"))
        assertEquals("", Quality.parse("outra"))
    }

    @Test fun `pedido do celular vale so com placa NVIDIA`() {
        assertEquals("max", Quality.forSong("max", own = "turbo", nvidia = true))
        assertEquals("fast", Quality.forSong("", own = "fast", nvidia = true))
        assertEquals("turbo", Quality.forSong("max", own = "turbo", nvidia = false))
    }
}

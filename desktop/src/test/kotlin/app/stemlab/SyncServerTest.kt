package app.stemlab

import org.json.JSONObject
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse.BodyHandlers
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** The phone's side of the conversation, against the real server on a free port. */
class SyncServerTest {
    // Port 0: any free one, so an open Ensaia does not get in the way.
    private val server = SyncServer.listen(InetSocketAddress(InetAddress.getLoopbackAddress(), 0))
    private val client = HttpClient.newHttpClient()

    @AfterTest fun stop() = server.stop(0)

    private fun call(path: String, body: String? = null, device: String? = null, token: String? = null): Pair<Int, ByteArray> {
        val b = HttpRequest.newBuilder(URI("http://127.0.0.1:${server.address.port}$path"))
        if (body != null) b.POST(HttpRequest.BodyPublishers.ofString(body))
        if (device != null) b.header("X-Ensaia-Device", device)
        if (token != null) b.header("X-Ensaia-Token", token)
        val r = client.send(b.build(), BodyHandlers.ofByteArray())
        return r.statusCode() to r.body()
    }

    private fun json(r: Pair<Int, ByteArray>) = JSONObject(r.second.toString(Charsets.UTF_8))

    /** Pairs [device] as the phone does and returns its token. */
    private fun pair(device: String): String {
        val id = json(call("/pair", JSONObject().put("deviceId", device).put("name", "Celular").toString())).getString("requestId")
        assertEquals("waiting", json(call("/pair/$id")).getString("status"))
        Devices.decide(id, true)
        val a = json(call("/pair/$id"))
        assertEquals("approved", a.getString("status"))
        return a.getString("token")
    }

    @Test fun `celular nao pareado nao ve nem manda nada`() {
        Library.save(Song("sv1", "Segredo", 0, "done"))
        val token = pair("d1")
        assertEquals(401, call("/library").first)
        assertEquals(401, call("/library", device = "d1", token = "errado").first)
        assertEquals(401, call("/library", device = "outro", token = token).first)
        assertEquals(401, call("/songs/sv1/mix.json").first)
        assertEquals(401, call("/sync", "{}").first)
        assertEquals(401, call("/upload?title=x", "abc").first)
        assertEquals(200, call("/library", device = "d1", token = token).first)
    }

    @Test fun `pareamento recusado nao da acesso e remover o celular corta o acesso`() {
        val id = json(call("/pair", """{"deviceId":"d2","name":"X"}""")).getString("requestId")
        Devices.decide(id, false)
        assertEquals("refused", json(call("/pair/$id")).getString("status"))

        val token = pair("d3")
        assertFalse(token in File(Paths.home, "devices.json").readText())
        Devices.remove("d3")
        assertEquals(401, call("/library", device = "d3", token = token).first)
    }

    @Test fun `celular baixa as faixas mas nao outros arquivos`() {
        val token = pair("d4")
        Library.save(Song("sv2", "Faixas", 0, "done", stems = listOf("drums")))
        val audio = ByteArray(200_000) { it.toByte() }
        File(Library.dir("sv2"), "drums.flac").writeBytes(audio)
        val ok = call("/songs/sv2/drums.flac", device = "d4", token = token)
        assertEquals(200, ok.first)
        assertContentEquals(audio, ok.second)
        for (p in listOf("/songs/sv2/meta.json", "/songs/%2e%2e/devices.json", "/songs/%2e%2e/mix.json", "/songs/sv2/%2e%2e%2fmeta.json", "/songs/sv2/bass.flac")) {
            assertEquals(404, call(p, device = "d4", token = token).first, p)
        }
    }

    @Test fun `ajustes do mixer vale o mais recente dos dois lados`() {
        val token = pair("d5")
        listOf("m1", "m2").forEach {
            Library.save(Song(it, it, 0, "done"))
            File(Library.dir(it), "mix.json").writeText("""{"updatedAt":100,"de":"pc"}""")
        }
        val r = json(call("/sync", """{"mixes":{"m1":{"updatedAt":200,"de":"celular"},"m2":{"updatedAt":50,"de":"celular"}}}""", "d5", token))
        assertEquals("celular", JSONObject(File(Library.dir("m1"), "mix.json").readText()).getString("de"))
        assertEquals("pc", JSONObject(File(Library.dir("m2"), "mix.json").readText()).getString("de"))
        assertEquals(setOf("m2"), r.getJSONObject("mixes").keySet())
    }

    @Test fun `musica enviada pelo celular entra na fila com o nome certo`() {
        val token = pair("d6")
        val r = json(call("/upload?title=Lanterna%20dos%20Afogados&artist=Paralamas&quality=fast", "audio", "d6", token))
        val song = Library.get(r.getString("id"))!!
        assertEquals(listOf("Lanterna dos Afogados", "Paralamas", "fast", "queued"), listOf(song.title, song.artist, song.quality, song.status))
        assertEquals("audio", Library.source(song.id).readText())
        assertEquals(400, call("/upload?title=vazio", "", "d6", token).first)
        call("/songs/${song.id}/cancel", "", "d6", token)
        assertEquals(null, Library.get(song.id))
    }
}

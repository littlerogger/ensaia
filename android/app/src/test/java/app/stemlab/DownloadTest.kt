package app.stemlab

import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.util.Collections
import kotlin.concurrent.thread
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The download against a local server that misbehaves as YouTube does. No internet needed. */
class DownloadTest {
    private val audio = ByteArray(5_000_000) { (it * 31 + it / 977).toByte() }
    private val requests = Collections.synchronizedList(ArrayList<String>())
    /** What to answer to request number n (1, 2, ...): a status code, or 0 to send the audio. */
    private var answer: (Int) -> Int = { 0 }
    private var links = 0

    private val server = ServerSocket(0, 50, InetAddress.getLoopbackAddress())

    init {
        thread(isDaemon = true) { runCatching { while (true) server.accept().use { serve(it) } } }
    }

    private fun serve(s: java.net.Socket) {
        val head = generateSequence(s.getInputStream().bufferedReader()::readLine).takeWhile { it.isNotEmpty() }.toList()
        val range = head.first { it.startsWith("Range:", ignoreCase = true) }.substringAfter(':').trim()
        requests.add(range)
        val code = answer(requests.size)
        val out = s.getOutputStream()
        if (code != 0) out.write("HTTP/1.1 $code No\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
        else {
            val (a, b) = range.removePrefix("bytes=").split("-").map { it.toInt() }
            val end = minOf(b, audio.size - 1)
            out.write("HTTP/1.1 206 OK\r\nContent-Range: bytes $a-$end/${audio.size}\r\nContent-Length: ${end - a + 1}\r\nConnection: close\r\n\r\n".toByteArray())
            runCatching { out.write(audio, a, end - a + 1) } // the app may hang up halfway, when cancelled
        }
        out.flush()
    }

    private val dst = File.createTempFile("ensaia", ".m4a")

    @After fun stop() { server.close(); dst.delete() }

    private fun download(itag: (Int) -> Int = { 140 }, onProgress: (Float) -> Unit = {}) = YouTube.save(
        dst, onProgress, { links++; YouTube.Link(itag(links), "http://127.0.0.1:${server.localPort}/audio") }, pause = {},
    )

    private fun assertSaved() = assertTrue(audio.contentEquals(dst.readBytes()))

    @Test fun `baixa em pedacos e o arquivo sai inteiro`() {
        var last = 0f
        download { assertTrue(it >= last); last = it }
        assertSaved()
        assertEquals(1f, last, 0f)
        assertEquals(3, requests.size)
        assertEquals(1, links)
    }

    @Test fun `erro 403 pede link novo e continua de onde parou`() {
        answer = { if (it == 1 || it == 3) 403 else 0 }
        download()
        assertSaved()
        assertEquals(3, links)
        // Refused, first piece, refused, second and third pieces: the first one is not downloaded again.
        assertEquals(listOf("0", "0", "2097152", "2097152", "4194304"), requests.map { it.removePrefix("bytes=").substringBefore('-') })
    }

    @Test fun `se vier outro formato comeca do zero`() {
        answer = { if (it == 2) 403 else 0 }
        download(itag = { if (it == 1) 140 else 251 })
        assertSaved()
        assertEquals(2, requests.count { it.startsWith("bytes=0-") })
    }

    @Test fun `desiste depois de varias recusas com um aviso claro`() {
        answer = { 403 }
        val e = runCatching { download() }.exceptionOrNull()
        assertEquals(tr("O YouTube recusou o download. Espere alguns minutos e tente de novo."), e?.message)
        assertEquals(YouTube.ATTEMPTS, links)
    }

    @Test fun `cancelar para na hora e nao tenta de novo`() {
        val e = runCatching { download { if (it > 0.1f) throw IllegalStateException("cancelada") } }.exceptionOrNull()
        assertEquals("cancelada", e?.message)
        assertEquals(1, links)
    }
}

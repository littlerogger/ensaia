package app.stemlab

import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL

/** Search and audio download through the NewPipe extractor. */
object YouTube {
    data class Album(val title: String, val artist: String, val url: String, val thumb: String?)

    data class Result(val title: String, val uploader: String, val url: String, val durationSec: Long, val thumb: String?)

    private const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"
    private const val CHUNK = 2L shl 20
    private var ready = false

    @Synchronized
    private fun init() {
        if (!ready) {
            NewPipe.init(Http, Localization("pt", "BR"), ContentCountry("BR"))
            ready = true
        }
    }

    /** [music] searches the YouTube Music song catalogue (studio audio) instead of regular videos. */
    fun search(query: String, music: Boolean): List<Result> {
        init()
        val yt = ServiceList.YouTube
        val info = SearchInfo.getInfo(yt, yt.searchQHFactory.fromQuery(query, listOf(if (music) "music_songs" else "videos"), ""))
        return info.relatedItems.filterIsInstance<StreamInfoItem>().filter { it.duration > 0 }.map {
            Result(
                it.name, it.uploaderName ?: "", it.url, it.duration,
                it.thumbnails.maxByOrNull { t -> t.height }?.url,
            )
        }
    }

    fun searchAlbums(query: String): List<Album> {
        init()
        val yt = ServiceList.YouTube
        val info = SearchInfo.getInfo(yt, yt.searchQHFactory.fromQuery(query, listOf("music_albums"), ""))
        return info.relatedItems.filterIsInstance<PlaylistInfoItem>().map {
            Album(it.name, it.uploaderName ?: "", it.url, it.thumbnails.maxByOrNull { t -> t.height }?.url)
        }
    }

    /** Tracks of an album, in album order. */
    fun albumTracks(album: Album): List<Result> {
        init()
        val yt = ServiceList.YouTube
        val info = PlaylistInfo.getInfo(yt, album.url)
        val items = ArrayList(info.relatedItems)
        var page = info.nextPage
        while (page != null && items.size < 300) {
            val more = PlaylistInfo.getMoreItems(yt, album.url, page)
            items.addAll(more.items)
            page = more.nextPage
        }
        return items.filterIsInstance<StreamInfoItem>().filter { it.duration > 0 }.distinctBy { it.url }.map {
            Result(it.name, it.uploaderName?.ifEmpty { null } ?: album.artist, it.url, it.duration, album.thumb)
        }
    }

    /** The server refused the audio link, or the connection dropped: worth asking for a new link. */
    private class Refused(val code: Int) : IOException("HTTP $code")

    internal const val ATTEMPTS = 10

    /**
     * Downloads the best audio-only stream of [pageUrl] into [dst].
     *
     * Now and then YouTube hands out links that all answer 403, whatever the format; asking for the
     * page again gives working ones. So each retry gets new links and continues where it stopped.
     */
    fun download(pageUrl: String, dst: File, onProgress: (Float) -> Unit) {
        init()
        save(dst, onProgress, { audioLink(pageUrl) })
    }

    /** Address of an audio stream; [itag] tells which of the video's formats it is. */
    internal class Link(val itag: Int, val url: String)

    /** [link] is asked again on every attempt. [pause] gets the attempt that just failed. */
    internal fun save(
        dst: File, onProgress: (Float) -> Unit, link: () -> Link,
        pause: (Int) -> Unit = { Thread.sleep(1000L * minOf(it, 3)) },
    ) {
        RandomAccessFile(dst, "rw").use { out ->
            out.setLength(0)
            val state = Partial()
            var attempt = 1
            while (true) {
                try {
                    fetch(link, out, state, onProgress)
                    return
                } catch (e: IOException) {
                    if (attempt >= ATTEMPTS) {
                        if (e is Refused && e.code == 403) {
                            error(tr("O YouTube recusou o download. Espere alguns minutos e tente de novo."))
                        }
                        if (e is Refused) error(tr("Falha no download (HTTP %d)", e.code))
                        throw e
                    }
                    Log.info("Download recusado ou interrompido (${e.message}); tentativa ${attempt + 1} de $ATTEMPTS")
                    pause(attempt)
                    attempt++
                }
            }
        }
    }

    /** How much of which stream is already in the file. */
    private class Partial {
        var itag = -1
        var total = -1L
        var done = 0L
    }

    /** The best audio-only stream of the video, with a link valid for now. */
    private fun audioLink(pageUrl: String): Link {
        val info = StreamInfo.getInfo(ServiceList.YouTube, pageUrl)
        var streams = info.audioStreams.filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
        streams.filter { it.audioTrackType == AudioTrackType.ORIGINAL }.takeIf { it.isNotEmpty() }?.let { streams = it }
        val best = streams.filter { it.format == MediaFormat.M4A }.maxByOrNull { it.averageBitrate }
            ?: streams.maxByOrNull { it.averageBitrate }
            ?: error(tr("Nenhuma faixa de áudio disponível para este vídeo"))
        return Link(best.itag, best.content)
    }

    private fun fetch(link: () -> Link, out: RandomAccessFile, st: Partial, onProgress: (Float) -> Unit) {
        // Also lets a cancelled song stop between attempts.
        onProgress(if (st.total > 0) st.done.toFloat() / st.total else 0f)
        val best = link()

        fun restart() {
            st.total = -1
            st.done = 0
            out.setLength(0)
        }
        if (best.itag != st.itag) { restart(); st.itag = best.itag }

        // Ranged requests: a single open-ended request gets throttled by the server.
        val buf = ByteArray(1 shl 16)
        while (st.total < 0 || st.done < st.total) {
            val c = URL(best.url).openConnection() as HttpURLConnection
            c.connectTimeout = 30_000
            c.readTimeout = 30_000
            c.setRequestProperty("User-Agent", UA)
            c.setRequestProperty("Range", "bytes=${st.done}-${st.done + CHUNK - 1}")
            try {
                val code = c.responseCode
                if (code != 206 && code != 200) throw Refused(code)
                val size = if (code == 200) c.contentLengthLong
                else c.getHeaderField("Content-Range")?.substringAfter('/')?.toLongOrNull() ?: -1
                if (size <= 0) error(tr("Tamanho do áudio desconhecido"))
                if (st.total > 0 && size != st.total) { restart(); throw IOException("o arquivo mudou") }
                if (code == 200) restart() // the whole file, from the start
                st.total = size
                out.seek(st.done)
                val before = st.done
                c.inputStream.use { input ->
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        st.done += n
                        onProgress(st.done.toFloat() / st.total)
                    }
                }
                if (st.done == before) throw IOException(tr("Download interrompido"))
            } finally {
                c.disconnect()
            }
        }
    }

    /** Thumbnail of a video page, for songs added without a cover (e.g. sent by the phone). */
    fun coverFor(pageUrl: String): ByteArray? = runCatching {
        init()
        StreamInfo.getInfo(ServiceList.YouTube, pageUrl).thumbnails.maxByOrNull { it.height }?.url?.let { fetchBytes(it) }
    }.getOrNull()

    fun fetchBytes(url: String): ByteArray {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 15_000
        c.setRequestProperty("User-Agent", UA)
        return try { c.inputStream.use { it.readBytes() } } finally { c.disconnect() }
    }

    private object Http : Downloader() {
        override fun execute(request: Request): Response {
            val c = URL(request.url()).openConnection() as HttpURLConnection
            c.requestMethod = request.httpMethod()
            c.connectTimeout = 30_000
            c.readTimeout = 30_000
            c.setRequestProperty("User-Agent", UA)
            request.headers().forEach { (k, vs) ->
                vs.forEachIndexed { i, v -> if (i == 0) c.setRequestProperty(k, v) else c.addRequestProperty(k, v) }
            }
            try {
                request.dataToSend()?.let { data ->
                    c.doOutput = true
                    c.outputStream.use { it.write(data) }
                }
                val code = c.responseCode
                if (code == 429) throw ReCaptchaException("reCaptcha Challenge requested", request.url())
                val body = (if (code >= 400) c.errorStream else c.inputStream)
                    ?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
                val headers = HashMap<String, List<String>>()
                c.headerFields.forEach { (k, v) -> if (k != null) headers[k] = v }
                return Response(code, c.responseMessage ?: "", headers, body, c.url.toString())
            } finally {
                c.disconnect()
            }
        }
    }
}

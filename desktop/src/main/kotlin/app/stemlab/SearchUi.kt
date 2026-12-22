package app.stemlab

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val ALL = 0
private const val ALBUMS = 1
private const val VIDEOS = 2

/** Songs shown beside the best result; the others come after the albums. */
private const val BESIDE = 5

/** Search state survives switching screens. */
object SearchState {
    var query by mutableStateOf("")
    var mode by mutableIntStateOf(ALL)
    var results by mutableStateOf<List<YouTube.Result>>(emptyList())
    var albums by mutableStateOf<List<YouTube.Album>>(emptyList())
    var error by mutableStateOf<String?>(null)
    var loading by mutableStateOf(false)
    /** Addresses being added to the library (the cover is downloaded first). */
    var adding by mutableStateOf<Set<String>>(emptySet())

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var run = 0

    fun clear() { results = emptyList(); albums = emptyList(); error = null }

    fun search() {
        val q = query.trim()
        if (q.isEmpty()) return
        // Only the last search fills the screen.
        val mine = ++run
        val m = mode
        loading = true
        error = null
        scope.launch {
            val r = runCatching {
                coroutineScope {
                    val songs = async(Dispatchers.IO) { runCatching { if (m == ALBUMS) emptyList() else YouTube.search(q, m == ALL) } }
                    val found = async(Dispatchers.IO) { runCatching { if (m == VIDEOS) emptyList() else YouTube.searchAlbums(q) } }
                    val s = songs.await()
                    val a = found.await()
                    // Songs without albums (or the other way round) are still worth showing.
                    if (s.getOrDefault(emptyList()).isEmpty() && a.getOrDefault(emptyList()).isEmpty()) (s.exceptionOrNull() ?: a.exceptionOrNull())?.let { throw it }
                    s.getOrDefault(emptyList()) to a.getOrDefault(emptyList())
                }
            }
            if (mine != run) return@launch
            loading = false
            r.onSuccess {
                results = it.first.distinctBy { s -> s.url }
                albums = it.second.distinctBy { a -> a.url }
                if (results.isEmpty() && albums.isEmpty()) error = tr("Nada encontrado.")
            }.onFailure { clear(); error = tr("Falha na busca: %s", it.message ?: it.javaClass.simpleName) }
        }
    }

    fun add(r: YouTube.Result) {
        if (r.url in adding) return
        adding = adding + r.url
        scope.launch { try { addResult(r) } finally { adding = adding - r.url } }
    }
}

/** Adds a search result to the library and the processing queue. */
suspend fun addResult(r: YouTube.Result, artist: String = r.uploader, cover: ByteArray? = null): Song {
    val img = cover ?: withContext(Dispatchers.IO) { r.thumb?.let { runCatching { YouTube.fetchBytes(it) }.getOrNull() } }
    val song = Library.addRemote(r.title, artist, r.url, img)
    Worker.enqueue(song.id)
    return song
}

@Composable
private fun Working() = CircularProgressIndicator(Modifier.size(22.dp), color = Accent, strokeWidth = 2.5.dp)

/** What can be done with a result: download it, or how far it already is. */
@Composable
private fun ResultState(r: YouTube.Result, songs: List<Song>, main: Boolean = false) {
    val song = songs.firstOrNull { it.url == r.url }
    val progress by Library.progress.collectAsState()
    val h = if (main) 46.dp else 40.dp
    val m = if (main) Modifier.fillMaxWidth() else Modifier
    when {
        r.url in SearchState.adding -> Box(Modifier.height(h), contentAlignment = Alignment.Center) { Working() }
        song == null -> Btn(if (main) tr("Baixar e separar") else tr("Baixar"), { SearchState.add(r) }, m, Ico.download, if (main) Kind.PRIMARY else Kind.NORMAL, height = h, fill = main)
        song.status == "done" && main -> Btn(tr("Abrir"), { Playback.open(song.id) }, m, Ico.play, Kind.PRIMARY, height = h, fill = true)
        song.status == "done" -> Row(Modifier.height(h), verticalAlignment = Alignment.CenterVertically) {
            Icon(Ico.check, null, Modifier.size(16.dp), tint = Accent)
            Spacer(Modifier.width(6.dp))
            Line1(tr("Na biblioteca"), color = AccentText, weight = FontWeight.SemiBold)
        }
        song.status == "error" -> Btn(tr("Tentar de novo"), { retry(song) }, m, Ico.reset, height = h, fill = main)
        else -> Row(Modifier.height(h), verticalAlignment = Alignment.CenterVertically) {
            Line1(progress[song.id]?.let { tr("Separando, %d%%", (it.overall * 100).roundToInt()) } ?: tr("Na fila"), color = Muted, weight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun ResultRow(r: YouTube.Result, songs: List<Song>, video: Boolean = false) {
    Row(Modifier.fillMaxWidth().height(if (video) 74.dp else 62.dp), verticalAlignment = Alignment.CenterVertically) {
        Cover(r.thumb, if (video) Modifier.width(104.dp).aspectRatio(16f / 9f) else Modifier.size(44.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Line1(r.title, size = Fs.item, weight = FontWeight.SemiBold)
            Line1("${r.uploader} · ${fmtSec(r.durationSec)}", color = Muted)
        }
        Spacer(Modifier.width(14.dp))
        ResultState(r, songs)
    }
}

@Composable
private fun AlbumCard(a: YouTube.Album) {
    val src = remember { MutableInteractionSource() }
    val hovered by src.collectIsHoveredAsState()
    Column(Modifier.width(164.dp).hoverable(src).clickable(src, indication = null) { Nav.album = a }) {
        Cover(a.thumb, Modifier.size(164.dp), 14.dp)
        Line1(a.title, Modifier.padding(top = 9.dp), color = if (hovered) AccentText else Ink, weight = FontWeight.SemiBold)
        Line1(a.artist.ifEmpty { tr("Álbum") }, color = Muted)
    }
}

@Composable
fun SearchScreen() {
    Nav.album?.let { AlbumScreen(it); return }
    val songs by Library.songs.collectAsState()
    val st = SearchState

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 32.dp, end = 32.dp, top = 28.dp, bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            SearchField(st.query, if (st.mode == VIDEOS) tr("Buscar no YouTube") else tr("Música, álbum ou artista"), { st.query = it }, Modifier.weight(1f), big = true, onSearch = st::search)
            Btn(tr("Buscar"), st::search, kind = Kind.PRIMARY, height = 52.dp, padding = 26.dp, enabled = st.query.isNotBlank())
            Segmented(listOf(ALL to tr("Tudo"), ALBUMS to tr("Álbuns"), VIDEOS to tr("Vídeos")), st.mode, { if (it != st.mode) { st.mode = it; st.clear(); st.search() } }, height = 44.dp)
        }
        val found = st.results.isNotEmpty() || st.albums.isNotEmpty()
        when {
            st.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Accent) }
            st.error != null -> EmptyState(Ico.search, st.error!!, tr("Confira o nome e a internet, e busque de novo."))
            !found -> EmptyState(
                Ico.search, tr("O que você quer ensaiar?"),
                tr("Digite o nome da música, do álbum ou do artista. As músicas e os álbuns vêm do YouTube Music; em \"Vídeos\" aparecem clipes, shows e outros vídeos do YouTube."),
            )
            else -> Results(st, songs)
        }
    }
}

@Composable
private fun Results(st: SearchState, songs: List<Song>) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 32.dp, end = 32.dp, bottom = 28.dp)) {
        if (st.mode == VIDEOS) {
            items(st.results, key = { it.url }) { ResultRow(it, songs, video = true) }
            return@LazyColumn
        }
        if (st.mode == ALBUMS) {
            items(st.albums, key = { it.url }) { a ->
                val src = remember { MutableInteractionSource() }
                val hovered by src.collectIsHoveredAsState()
                Row(
                    Modifier.fillMaxWidth().height(76.dp).rowSurface(hovered).hoverable(src).clickable(src, indication = null) { Nav.album = a }.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Cover(a.thumb, Modifier.size(56.dp), 10.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Line1(a.title, size = Fs.item, weight = FontWeight.SemiBold)
                        Line1(a.artist.ifEmpty { tr("Álbum") }, color = Muted)
                    }
                    Icon(Ico.right, null, Modifier.size(20.dp), tint = Muted)
                }
            }
            return@LazyColumn
        }
        val best = st.results.firstOrNull()
        if (best != null) item(key = "best") {
            Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                Column(Modifier.width(360.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionTitle(tr("Melhor resultado"))
                    Column(Modifier.fillMaxWidth().raised(18.dp).padding(24.dp)) {
                        Cover(best.thumb, Modifier.size(148.dp), 16.dp)
                        Spacer(Modifier.height(18.dp))
                        Text(best.title, fontSize = Fs.big, fontWeight = FontWeight.Bold, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        Line1("${best.uploader} · ${fmtSec(best.durationSec)}", Modifier.padding(top = 4.dp, bottom = 18.dp), color = Muted)
                        ResultState(best, songs, main = true)
                    }
                }
                if (st.results.size > 1) Column(Modifier.weight(1f)) {
                    SectionTitle(tr("Músicas"), Modifier.padding(bottom = 6.dp))
                    st.results.drop(1).take(BESIDE).forEach { ResultRow(it, songs) }
                }
            }
        }
        if (st.albums.isNotEmpty()) item(key = "albums") {
            Column(Modifier.padding(top = if (best != null) 24.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle(tr("Álbuns"))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(18.dp)) { st.albums.take(12).forEach { AlbumCard(it) } }
            }
        }
        val more = st.results.drop(1 + BESIDE)
        if (more.isNotEmpty()) {
            item(key = "more") { SectionTitle(tr("Mais músicas"), Modifier.padding(top = 24.dp, bottom = 6.dp)) }
            items(more, key = { it.url }) { ResultRow(it, songs) }
        }
    }
}

@Composable
private fun AlbumScreen(album: YouTube.Album) {
    val scope = rememberCoroutineScope()
    val songs by Library.songs.collectAsState()
    var tracks by remember(album.url) { mutableStateOf<List<YouTube.Result>?>(null) }
    var error by remember(album.url) { mutableStateOf<String?>(null) }
    var skipped by remember(album.url) { mutableStateOf<Set<String>>(emptySet()) }
    var working by remember { mutableStateOf(false) }

    LaunchedEffect(album.url) {
        withContext(Dispatchers.IO) { runCatching { YouTube.albumTracks(album) } }
            .onSuccess { tracks = it.distinctBy { t -> t.url }; if (it.isEmpty()) error = tr("Este álbum não tem faixas disponíveis.") }
            .onFailure { error = tr("Falha ao abrir o álbum: %s", it.message ?: it.javaClass.simpleName) }
    }
    val list = tracks ?: emptyList()
    val toDownload = list.filter { t -> t.url !in skipped && songs.none { it.url == t.url } }

    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        Row(Modifier.padding(top = 28.dp, bottom = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Btn("", { Nav.album = null }, icon = Ico.back, kind = Kind.QUIET, tip = tr("Voltar"))
            Spacer(Modifier.width(12.dp))
            Cover(album.thumb, Modifier.size(96.dp), 14.dp)
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Line1(album.title, size = Fs.title, weight = FontWeight.Bold)
                Line1(
                    listOfNotNull(album.artist.ifEmpty { null }, if (list.isNotEmpty()) tr("%d faixas · %d min", list.size, Math.round(list.sumOf { it.durationSec } / 60.0)) else null)
                        .joinToString(" · "),
                    color = Muted,
                )
                Text(tr("O álbum vira uma setlist com o mesmo nome, na ordem das faixas."), Modifier.widthIn(max = 560.dp), color = Muted)
            }
            Spacer(Modifier.width(12.dp))
            Btn(
                when {
                    tracks == null && error == null -> tr("Carregando faixas…")
                    toDownload.isEmpty() -> tr("Nada para baixar")
                    toDownload.size == list.size -> tr("Baixar álbum")
                    else -> tr("Baixar %d faixas", toDownload.size)
                },
                {
                    working = true
                    scope.launch {
                        val cover = withContext(Dispatchers.IO) { album.thumb?.let { runCatching { YouTube.fetchBytes(it) }.getOrNull() } }
                        val ids = ArrayList<String>()
                        for (t in list) {
                            val existing = Library.songs.value.firstOrNull { it.url == t.url }
                            if (existing != null) ids.add(existing.id)
                            else if (t.url !in skipped) ids.add(addResult(t, t.uploader.ifEmpty { album.artist }, cover).id)
                        }
                        val setlist = Setlists.all.value.firstOrNull { it.name == album.title } ?: Setlists.create(album.title)
                        ids.forEach { Setlists.addSong(setlist.id, it) }
                        working = false
                        Nav.album = null
                        Nav.screen = Screen.Queue
                    }
                },
                icon = Ico.download, kind = Kind.PRIMARY, enabled = toDownload.isNotEmpty() && !working,
            )
        }
        error?.let { EmptyState(Ico.search, it, tr("Volte e tente outro álbum.")); return@Column }
        if (tracks == null) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Accent) }; return@Column }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            itemsIndexed(list, key = { _, t -> t.url }) { i, t ->
                val inLibrary = songs.any { it.url == t.url }
                val on = t.url !in skipped
                val src = remember { MutableInteractionSource() }
                val hovered by src.collectIsHoveredAsState()
                Row(
                    Modifier.fillMaxWidth().height(50.dp).rowSurface(hovered && !inLibrary).hoverable(src)
                        .clickable(src, indication = null, enabled = !inLibrary) { skipped = if (on) skipped + t.url else skipped - t.url }.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (inLibrary) Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) { Icon(Ico.check, null, Modifier.size(16.dp), tint = Accent) } else Check(on)
                    Line1("${i + 1}", Modifier.width(38.dp), color = Muted, weight = FontWeight.SemiBold, align = TextAlign.End)
                    Spacer(Modifier.width(16.dp))
                    Line1(t.title, Modifier.weight(1f), Fs.item, if (on || inLibrary) Ink else Muted, FontWeight.SemiBold)
                    if (inLibrary) { Line1(tr("Na biblioteca"), color = AccentText); Spacer(Modifier.width(18.dp)) }
                    Line1(fmtSec(t.durationSec), color = Muted)
                }
            }
        }
    }
}

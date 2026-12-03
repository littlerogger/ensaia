package app.stemlab

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SONGS = 0
private const val ALBUMS = 1
private const val VIDEOS = 2

/** Search state survives switching screens. */
private object SearchState {
    var query by mutableStateOf("")
    var mode by mutableIntStateOf(SONGS)
    var results by mutableStateOf<List<YouTube.Result>>(emptyList())
    var albums by mutableStateOf<List<YouTube.Album>>(emptyList())
    var error by mutableStateOf<String?>(null)
}

/** Adds a search result to the library and the processing queue. */
suspend fun addResult(r: YouTube.Result, artist: String = r.uploader, cover: ByteArray? = null): Song {
    val img = cover ?: withContext(Dispatchers.IO) { r.thumb?.let { runCatching { YouTube.fetchBytes(it) }.getOrNull() } }
    val song = Library.addRemote(r.title, artist, r.url, img)
    Worker.enqueue(song.id)
    return song
}

@Composable
fun SearchScreen() {
    Nav.album?.let { AlbumScreen(it); return }
    val scope = rememberCoroutineScope()
    val songs by Library.songs.collectAsState()
    var loading by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf<Set<String>>(emptySet()) }
    val st = SearchState

    fun search() {
        val q = st.query.trim()
        if (q.isEmpty() || loading) return
        loading = true
        st.error = null
        val m = st.mode
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    if (m == ALBUMS) emptyList<YouTube.Result>() to YouTube.searchAlbums(q) else YouTube.search(q, m == SONGS) to emptyList()
                }
            }
            loading = false
            r.onSuccess {
                st.results = it.first; st.albums = it.second
                if (it.first.isEmpty() && it.second.isEmpty()) st.error = tr("Nada encontrado.")
            }.onFailure { st.error = tr("Falha na busca: %s", it.message ?: it.javaClass.simpleName) }
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp)) {
        Text(tr("Buscar"), Modifier.padding(top = 24.dp, bottom = 14.dp), fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            SearchField(
                st.query, if (st.mode == VIDEOS) tr("Buscar no YouTube") else tr("Buscar no YouTube Music"), { st.query = it },
                Modifier.width(520.dp), onSearch = ::search,
            )
            Spacer(Modifier.width(10.dp))
            Pill(tr("Buscar"), ::search, primary = true)
            Spacer(Modifier.width(24.dp))
            for ((label, v) in listOf(tr("Músicas") to SONGS, tr("Álbuns") to ALBUMS, tr("Vídeos") to VIDEOS)) {
                Pill(label, {
                    if (st.mode != v) { st.mode = v; st.results = emptyList(); st.albums = emptyList(); st.error = null; search() }
                }, active = st.mode == v)
                Spacer(Modifier.width(6.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
        if (loading) Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Accent) }
        st.error?.let { Text(it, Modifier.padding(vertical = 16.dp), color = Muted) }
        if (!loading && st.error == null && st.results.isEmpty() && st.albums.isEmpty()) {
            Text(
                tr("Digite o nome da música, do álbum ou do artista. \"Músicas\" e \"Álbuns\" buscam as gravações de estúdio do YouTube Music; \"Vídeos\" busca clipes e outros vídeos."),
                Modifier.padding(vertical = 16.dp).width(640.dp), color = Muted,
            )
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(st.albums, key = { it.url }) { a ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(CardBg).clickable { Nav.album = a }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Cover(a.thumb, Modifier.size(56.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(a.title, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(a.artist.ifEmpty { tr("Álbum") }, fontSize = 13.sp, color = Muted, maxLines = 1)
                    }
                    Icon(Icons.Rounded.KeyboardArrowRight, null, tint = Muted)
                }
            }
            items(st.results, key = { it.url }) { r ->
                val inLibrary = songs.any { it.url == r.url }
                val busy = r.url in adding
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(CardBg).clickable(enabled = !inLibrary && !busy) {
                        adding = adding + r.url
                        scope.launch { addResult(r); adding = adding - r.url }
                    }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Cover(r.thumb, if (st.mode == VIDEOS) Modifier.width(96.dp).aspectRatio(16f / 9f) else Modifier.size(52.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(r.title, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${r.uploader} · ${fmtSec(r.durationSec)}", fontSize = 13.sp, color = Muted, maxLines = 1)
                    }
                    when {
                        inLibrary -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(tr("Na biblioteca"), fontSize = 13.sp, color = Accent); Spacer(Modifier.width(6.dp))
                            Icon(Icons.Rounded.Check, null, tint = Accent)
                        }
                        busy -> CircularProgressIndicator(Modifier.size(20.dp), color = Accent, strokeWidth = 2.dp)
                        else -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(tr("Baixar e separar"), fontSize = 13.sp, color = Muted); Spacer(Modifier.width(6.dp))
                            Icon(Icons.Rounded.FileDownload, null, tint = Muted)
                        }
                    }
                }
            }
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
            .onSuccess { tracks = it; if (it.isEmpty()) error = tr("Este álbum não tem faixas disponíveis.") }
            .onFailure { error = tr("Falha ao abrir o álbum: %s", it.message ?: it.javaClass.simpleName) }
    }
    val list = tracks ?: emptyList()
    val toDownload = list.filter { t -> t.url !in skipped && songs.none { it.url == t.url } }

    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp)) {
        Row(Modifier.padding(top = 20.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(18.dp)).clickable { Nav.album = null }, contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.KeyboardArrowLeft, tr("Voltar"), Modifier.size(28.dp))
            }
            Spacer(Modifier.width(8.dp))
            Cover(album.thumb, Modifier.size(84.dp), 10.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(album.title, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                Text(
                    listOfNotNull(album.artist.ifEmpty { null }, if (list.isNotEmpty()) tr("%d faixas · %d min", list.size, Math.round(list.sumOf { it.durationSec } / 60.0)) else null)
                        .joinToString(" · "),
                    color = Muted,
                )
            }
            Pill(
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
                icon = Icons.Rounded.FileDownload, primary = toDownload.isNotEmpty() && !working, enabled = toDownload.isNotEmpty() && !working,
            )
        }
        if (tracks == null && error == null) Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Accent) }
        error?.let { Text(it, Modifier.padding(16.dp), color = Muted) }
        Text(tr("O álbum vira uma setlist com o mesmo nome, na ordem das faixas."), fontSize = 13.sp, color = Muted)
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            itemsIndexed(list, key = { _, t -> t.url }) { i, t ->
                val inLibrary = songs.any { it.url == t.url }
                val on = t.url !in skipped
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(CardBg)
                        .clickable(enabled = !inLibrary) { skipped = if (on) skipped + t.url else skipped - t.url }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${i + 1}", Modifier.width(32.dp), color = Muted)
                    Text(t.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (on || inLibrary) Color.White else Muted)
                    Text(if (inLibrary) tr("Já está na biblioteca") else fmtSec(t.durationSec), fontSize = 13.sp, color = if (inLibrary) Accent else Muted)
                    Spacer(Modifier.width(12.dp))
                    when {
                        inLibrary -> Icon(Icons.Rounded.Check, null, tint = Accent)
                        on -> Icon(Icons.Rounded.CheckBox, null, tint = Accent)
                        else -> Icon(Icons.Rounded.CheckBoxOutlineBlank, null, tint = Muted)
                    }
                }
            }
        }
    }
}


package app.stemlab

import androidx.compose.foundation.layout.fillMaxHeight
import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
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

@Composable
fun SearchScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val songs by Library.songs.collectAsState()
    var query by remember { mutableStateOf("") }
    var mode by remember { mutableIntStateOf(SONGS) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var results by remember { mutableStateOf<List<YouTube.Result>>(emptyList()) }
    var albums by remember { mutableStateOf<List<YouTube.Album>>(emptyList()) }
    var openAlbum by remember { mutableStateOf<YouTube.Album?>(null) }
    var adding by remember { mutableStateOf<Set<String>>(emptySet()) }
    var searchJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    openAlbum?.let { album ->
        AlbumScreen(album, onBack = { openAlbum = null })
        return
    }
    BackHandler(onBack = onBack)

    fun search() {
        val q = query.trim()
        searchJob?.cancel()
        if (q.isEmpty()) { loading = false; return }
        loading = true
        error = null
        val m = mode
        searchJob = scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    if (m == ALBUMS) emptyList<YouTube.Result>() to YouTube.searchAlbums(q)
                    else YouTube.search(q, m == SONGS) to emptyList()
                }
            }
            if (mode != m) return@launch
            loading = false
            r.onSuccess {
                results = it.first
                albums = it.second
                if (it.first.isEmpty() && it.second.isEmpty()) error = tr("Nada encontrado.")
            }.onFailure { error = tr("Falha na busca: %s", it.message ?: it.javaClass.simpleName) }
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, top = 20.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.KeyboardArrowLeft, tr("Voltar"), Modifier.size(32.dp), tint = Color.White)
            }
            Text(tr("Buscar"), Modifier.padding(start = 6.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        SearchField(
            query, if (mode == VIDEOS) tr("Buscar no YouTube") else tr("Buscar no YouTube Music"), { query = it },
            Modifier.padding(horizontal = 16.dp), onSearch = ::search,
        )
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth().height(40.dp)
                .clip(RoundedCornerShape(12.dp)).background(LaneBg).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for ((label, v) in listOf(tr("Músicas") to SONGS, tr("Álbuns") to ALBUMS, tr("Vídeos") to VIDEOS)) {
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(9.dp))
                        .background(if (mode == v) Color.White else Color.Transparent)
                        .clickable {
                            if (mode != v) {
                                mode = v
                                results = emptyList()
                                albums = emptyList()
                                error = null
                                search()
                            }
                        }
                        ,
                    contentAlignment = Alignment.Center,
                ) { Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = if (mode == v) Bg else Color.White) }
            }
        }
        if (loading) {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Accent)
            }
        }
        error?.let { Text(it, Modifier.padding(24.dp), color = Muted, fontSize = 16.sp) }
        if (!loading && error == null && results.isEmpty() && albums.isEmpty()) {
            Text(
                tr("Digite o nome da música, do álbum ou do artista. \"Músicas\" e \"Álbuns\" buscam as gravações de estúdio do YouTube Music; \"Vídeos\" busca clipes e outros vídeos."),
                Modifier.padding(24.dp), color = Muted, fontSize = 16.sp,
            )
        }
        LazyColumn(
            Modifier.fillMaxSize().navigationBarsPadding(), contentPadding = PaddingValues(start = 16.dp, end = 12.dp, bottom = 24.dp),
        ) {
            items(albums, key = { it.url }) { a ->
                Row(
                    Modifier.fillMaxWidth().clickable { openAlbum = a }.hairline().padding(vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Cover(a.thumb, Modifier.size(60.dp), corner = 8.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(a.title, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 20.sp)
                        Text(a.artist.ifEmpty { tr("Álbum") }, fontSize = 14.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.Rounded.KeyboardArrowRight, null, tint = Muted)
                }
            }
            items(results, key = { it.url }) { r ->
                val inLibrary = songs.any { it.url == r.url }
                val busy = r.url in adding
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = !inLibrary && !busy) {
                        if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        adding = adding + r.url
                        scope.launch {
                            val cover = withContext(Dispatchers.IO) {
                                r.thumb?.let { runCatching { YouTube.fetchBytes(it) }.getOrNull() }
                            }
                            val song = Library.addRemote(ctx, r.title, r.uploader, r.url, cover)
                            SeparationService.enqueue(ctx, song.id)
                            adding = adding - r.url
                            Toast.makeText(ctx, tr("Adicionada à fila"), Toast.LENGTH_SHORT).show()
                        }
                    }.hairline().padding(vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Cover(r.thumb, if (mode == VIDEOS) Modifier.width(104.dp).aspectRatio(16f / 9f) else Modifier.size(56.dp), corner = 8.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(r.title, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 20.sp)
                        Text(
                            "${r.uploader} · ${fmtSec(r.durationSec)}", fontSize = 14.sp, color = Muted,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    when {
                        inLibrary -> Icon(Icons.Rounded.Check, tr("Na biblioteca"), tint = Accent)
                        busy -> CircularProgressIndicator(Modifier.size(22.dp), color = Accent, strokeWidth = 2.dp)
                        else -> Box(
                            Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(Panel),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.Add, tr("Baixar e separar"), Modifier.size(22.dp), tint = Color.White) }
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumScreen(album: YouTube.Album, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val songs by Library.songs.collectAsState()
    var tracks by remember { mutableStateOf<List<YouTube.Result>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var skipped by remember { mutableStateOf<Set<String>>(emptySet()) }
    var working by remember { mutableStateOf(false) }
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    BackHandler(onBack = onBack)

    LaunchedEffect(album.url) {
        withContext(Dispatchers.IO) { runCatching { YouTube.albumTracks(album) } }
            .onSuccess { tracks = it; if (it.isEmpty()) error = tr("Este álbum não tem faixas disponíveis.") }
            .onFailure { error = tr("Falha ao abrir o álbum: %s", it.message ?: it.javaClass.simpleName) }
    }

    val list = tracks ?: emptyList()
    val toDownload = list.filter { t -> t.url !in skipped && songs.none { it.url == t.url } }
    val totalSec = list.sumOf { it.durationSec }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.KeyboardArrowLeft, tr("Voltar"), Modifier.size(32.dp), tint = Color.White)
            }
            Cover(album.thumb, Modifier.padding(start = 6.dp).size(72.dp), corner = 12.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(album.title, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 23.sp)
                Text(
                    listOfNotNull(
                        album.artist.ifEmpty { null },
                        if (list.isNotEmpty()) tr("%d faixas · %d min", list.size, Math.round(totalSec / 60.0)) else null,
                    ).joinToString(" · "),
                    fontSize = 14.sp, color = Muted, maxLines = 2,
                )
            }
        }
        Row(
            Modifier.padding(16.dp).fillMaxWidth().height(50.dp).clip(RoundedCornerShape(14.dp))
                .background(if (toDownload.isEmpty() || working) Panel else Accent)
                .clickable(enabled = toDownload.isNotEmpty() && !working) {
                    if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    working = true
                    scope.launch {
                        val cover = withContext(Dispatchers.IO) {
                            album.thumb?.let { runCatching { YouTube.fetchBytes(it) }.getOrNull() }
                        }
                        // The setlist keeps the album order, including tracks that were already in the library.
                        val ids = ArrayList<String>()
                        var added = 0
                        for (t in list) {
                            val existing = Library.songs.value.firstOrNull { it.url == t.url }
                            if (existing != null) {
                                ids.add(existing.id)
                            } else if (t.url !in skipped) {
                                val song = Library.addRemote(ctx, t.title, t.uploader.ifEmpty { album.artist }, t.url, cover)
                                SeparationService.enqueue(ctx, song.id)
                                ids.add(song.id)
                                added++
                            }
                        }
                        val setlist = Setlists.all.value.firstOrNull { it.name == album.title } ?: Setlists.create(ctx, album.title)
                        ids.forEach { Setlists.addSong(ctx, setlist.id, it) }
                        working = false
                        Toast.makeText(ctx, tr("%d faixas na fila. Setlist \"%s\" criada.", added, album.title), Toast.LENGTH_LONG).show()
                        onBack()
                    }
                },
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            val fg = if (toDownload.isEmpty() || working) Muted else Color(0xFF04342C)
            Icon(Icons.Rounded.FileDownload, null, Modifier.size(24.dp), tint = fg)
            Spacer(Modifier.width(8.dp))
            Text(
                when {
                    tracks == null && error == null -> tr("Carregando faixas…")
                    toDownload.isEmpty() -> tr("Nada para baixar")
                    toDownload.size == list.size -> tr("Baixar álbum")
                    else -> tr("Baixar %d faixas", toDownload.size)
                },
                fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = fg,
            )
        }
        if (tracks == null && error == null) {
            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Accent)
            }
        }
        error?.let { Text(it, Modifier.padding(24.dp), color = Muted, fontSize = 16.sp) }
        LazyColumn(
            Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        ) {
            itemsIndexed(list, key = { _, t -> t.url }) { i, t ->
                val inLibrary = songs.any { it.url == t.url }
                val on = t.url !in skipped
                Row(
                    Modifier.fillMaxWidth()
                        .clickable(enabled = !inLibrary) { skipped = if (on) skipped + t.url else skipped - t.url }
                        .hairline().padding(horizontal = 4.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${i + 1}", Modifier.width(28.dp), fontSize = 15.sp, color = Muted)
                    Column(Modifier.weight(1f)) {
                        Text(
                            t.title, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = if (on || inLibrary) Color.White else Muted,
                        )
                        Text(
                            if (inLibrary) tr("Já está na biblioteca") else fmtSec(t.durationSec),
                            fontSize = 13.sp, color = if (inLibrary) Accent else Muted,
                        )
                    }
                    when {
                        inLibrary -> Icon(Icons.Rounded.Check, tr("Na biblioteca"), tint = Accent)
                        on -> Icon(Icons.Rounded.CheckBox, tr("Marcada"), tint = Accent)
                        else -> Icon(Icons.Rounded.CheckBoxOutlineBlank, tr("Desmarcada"), tint = Muted)
                    }
                }
            }
        }
    }
}

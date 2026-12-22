package app.stemlab

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import kotlin.math.roundToInt

val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "wav", "flac", "ogg", "opus", "aac", "webm", "mp4", "wma")

fun isAudioFile(f: File): Boolean = f.isFile && f.extension.lowercase() in AUDIO_EXTENSIONS

private enum class SortCol { TITLE, KEY, BPM, STEMS, DURATION, ADDED }

private val KEY_W = 72.dp
private val NUM_W = 80.dp
private val DATE_W = 128.dp

/** Opens the Windows file picker for audio files and queues each one. */
fun pickAndImport() {
    val d = FileDialog(null as Frame?, tr("Adicionar músicas"), FileDialog.LOAD)
    d.isMultipleMode = true
    d.setFilenameFilter { _, name -> name.substringAfterLast('.').lowercase() in AUDIO_EXTENSIONS }
    d.isVisible = true
    d.files.forEach { f -> Worker.enqueue(Library.import(f).id) }
    if (d.files.isNotEmpty()) Nav.screen = Screen.Queue
}

fun Song.matches(filter: String) = filter.isBlank() || title.contains(filter.trim(), true) || artist.contains(filter.trim(), true) || key.contains(filter.trim(), true)

private fun sorted(songs: List<Song>, col: SortCol, asc: Boolean): List<Song> {
    // Songs without a key or BPM go to the end, whatever the order.
    fun <T : Comparable<T>> known(value: (Song) -> T?): Comparator<Song> = Comparator { a, b ->
        val x = value(a)
        val y = value(b)
        if (x == null || y == null) (if (x == null) 1 else 0) - (if (y == null) 1 else 0)
        else if (asc) x.compareTo(y) else y.compareTo(x)
    }
    return songs.sortedWith(
        when (col) {
            SortCol.TITLE -> known { it.title.lowercase() }
            SortCol.KEY -> known { it.key.ifEmpty { null } }
            SortCol.BPM -> known { it.bpm.takeIf { b -> b > 0f } }
            SortCol.STEMS -> known { it.stems.size }
            SortCol.DURATION -> known { it.durationMs }
            SortCol.ADDED -> known { it.createdAt }
        },
    )
}

@Composable
fun LibraryScreen() {
    val songs by Library.songs.collectAsState()
    val progress by Library.progress.collectAsState()
    var filter by remember { mutableStateOf("") }
    var sortCol by remember { mutableStateOf(SortCol.ADDED) }
    var sortAsc by remember { mutableStateOf(false) }
    var grid by remember { mutableStateOf(Prefs.libraryGrid) }
    var confirmDelete by remember { mutableStateOf<Song?>(null) }
    val shown = remember(songs, filter, sortCol, sortAsc) { sorted(songs.filter { it.matches(filter) }, sortCol, sortAsc) }

    fun toggleSort(col: SortCol) {
        if (sortCol == col) sortAsc = !sortAsc else {
            sortCol = col
            sortAsc = col == SortCol.TITLE || col == SortCol.KEY
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            ScreenTitle(tr("Biblioteca"), if (songs.isEmpty()) "" else songCount(songs.count { it.status == "done" })) {
                if (songs.isNotEmpty()) {
                    SearchField(filter, tr("Filtrar"), { filter = it }, Modifier.width(230.dp))
                    SegmentedIcons(listOf(Triple(false, Ico.rows, tr("Lista")), Triple(true, Ico.grid, tr("Capas"))), grid) { grid = it; Prefs.libraryGrid = it }
                }
                Btn(tr("Adicionar arquivo"), ::pickAndImport, icon = Ico.file)
                Btn(tr("Buscar música"), { Nav.screen = Screen.Search }, icon = Ico.search, kind = Kind.PRIMARY)
            }
            if (songs.isEmpty()) {
                EmptyState(Ico.library, tr("Sua biblioteca está vazia"), tr("Busque uma música no YouTube Music ou adicione um arquivo do computador. Também dá para arrastar arquivos para esta janela."))
                return@Column
            }
            if (filter.isBlank()) KeepRehearsing(songs)
            if (shown.isEmpty()) {
                EmptyState(Ico.search, tr("Nada encontrado"), tr("Nenhuma música da biblioteca combina com \"%s\".", filter))
            } else if (grid) {
                LazyVerticalGrid(
                    GridCells.Adaptive(168.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 32.dp, end = 32.dp, top = 4.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp),
                ) { items(shown, key = { it.id }) { s -> SongCard(s, progress[s.id]) { confirmDelete = s } } }
            } else {
                Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                    Row(Modifier.fillMaxWidth().height(36.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        @Composable
                        fun head(text: String, col: SortCol, m: Modifier, align: TextAlign = TextAlign.End) = SortHeader(text, sortCol == col, sortAsc, m, align) { toggleSort(col) }
                        head(tr("Título"), SortCol.TITLE, Modifier.weight(1f), TextAlign.Start)
                        head(tr("Tom"), SortCol.KEY, Modifier.width(KEY_W))
                        head("BPM", SortCol.BPM, Modifier.width(NUM_W))
                        head(tr("Faixas"), SortCol.STEMS, Modifier.width(NUM_W))
                        head(tr("Duração"), SortCol.DURATION, Modifier.width(NUM_W + 8.dp))
                        head(tr("Adicionada"), SortCol.ADDED, Modifier.width(DATE_W))
                        Spacer(Modifier.width(48.dp))
                    }
                    HLine()
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp)) {
                        items(shown, key = { it.id }) { s -> SongRow(s, progress[s.id]) { confirmDelete = s } }
                    }
                }
            }
        }
        confirmDelete?.let { s ->
            Modal(tr("Excluir música"), { confirmDelete = null }, footer = {
                Btn(tr("Cancelar"), { confirmDelete = null })
                Btn(tr("Excluir"), {
                    if (Playback.song?.id == s.id) Playback.close()
                    Worker.cancel(s.id)
                    Library.delete(s.id)
                    confirmDelete = null
                }, icon = Ico.trash, danger = true)
            }) { Text(tr("\"%s\" e as faixas separadas serão apagadas do computador. Não dá para desfazer.", s.title), color = Muted) }
        }
    }
}

/** The last three songs played, each with a button that goes on from where it stopped. */
@Composable
private fun KeepRehearsing(songs: List<Song>) {
    val last = Recents.all.mapNotNull { r -> songs.firstOrNull { it.id == r.id && it.status == "done" }?.let { it to r } }.take(3)
    if (last.isEmpty()) return
    Column(Modifier.padding(start = 32.dp, end = 32.dp, bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(tr("Continuar ensaiando"))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            last.forEachIndexed { i, (s, r) ->
                val open = Playback.song?.id == s.id
                val from = Recents.resumeAt(r, s.durationMs)
                fun go() { if (open) { Nav.screen = Screen.Player; Playback.engine?.play() } else Playback.open(s.id, startAt = from, play = true) }
                Row(
                    Modifier.weight(1f).height(84.dp).raised(14.dp).clip(RoundedCornerShape(14.dp))
                        .clickable(remember { MutableInteractionSource() }, indication = null, onClick = ::go).padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Cover(coverPath(s.id), Modifier.size(56.dp), 10.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Line1(s.title, size = Fs.item, weight = FontWeight.SemiBold)
                        Line1(if (open) tr("Aberta agora") else if (from > 0) tr("Parou em %s", fmtSec(from / SAMPLE_RATE)) else tr("Do começo"), color = Muted)
                    }
                    Spacer(Modifier.width(10.dp))
                    Btn("", ::go, icon = Ico.play, kind = if (i == 0) Kind.PRIMARY else Kind.NORMAL, corner = 20.dp, tip = tr("Tocar"))
                }
            }
            repeat(3 - last.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** Artist, or how the separation is going. */
@Composable
private fun SongStatus(s: Song, p: Progress?) {
    when (s.status) {
        "done" -> Line1(s.artist.ifEmpty { " " }, color = Muted)
        "error" -> Line1(s.error ?: tr("Erro"), color = Danger)
        else -> if (p == null) Line1(tr("Na fila"), color = Muted) else Row(verticalAlignment = Alignment.CenterVertically) {
            Bar(p.overall, Modifier.width(90.dp), 5.dp)
            Spacer(Modifier.width(10.dp))
            Line1("${(p.overall * 100).roundToInt()}%", color = Muted)
        }
    }
}

@Composable
private fun SongRow(s: Song, progress: Progress?, onDelete: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val hovered by src.collectIsHoveredAsState()
    val playing = Playback.song?.id == s.id
    val done = s.status == "done"
    Row(
        Modifier.fillMaxWidth().height(60.dp).rowSurface(hovered).hoverable(src)
            .clickable(src, indication = null, enabled = done) { Playback.open(s.id) }.padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlayCover(s.id, hovered && done, Modifier.size(42.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Line1(s.title, Modifier.weight(1f, fill = false), Fs.item, if (playing) Accent else Ink, FontWeight.SemiBold)
                if (playing) { Spacer(Modifier.width(8.dp)); Icon(Ico.wave, tr("Aberta agora"), Modifier.size(16.dp), tint = Accent) }
            }
            SongStatus(s, progress)
        }
        // Unknown values stay blank instead of a dash.
        Line1(s.key, Modifier.width(KEY_W), align = TextAlign.End, weight = FontWeight.SemiBold)
        Line1(if (s.bpm > 0) "${s.bpm.roundToInt()}" else "", Modifier.width(NUM_W), color = Muted, align = TextAlign.End)
        Line1(if (s.stems.isNotEmpty()) "${s.stems.size}" else "", Modifier.width(NUM_W), color = Muted, align = TextAlign.End)
        Line1(if (s.durationMs > 0) fmtSec(s.durationMs / 1000) else "", Modifier.width(NUM_W + 8.dp), color = Muted, align = TextAlign.End)
        Line1(relativeDate(s.createdAt), Modifier.width(DATE_W), color = Muted, align = TextAlign.End)
        Spacer(Modifier.width(12.dp))
        SongMenuButton(s, onDelete)
    }
}

@Composable
private fun SongCard(s: Song, progress: Progress?, onDelete: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val hovered by src.collectIsHoveredAsState()
    val done = s.status == "done"
    Column(Modifier.hoverable(src).clickable(src, indication = null, enabled = done) { Playback.open(s.id) }) {
        PlayCover(s.id, hovered && done, Modifier.fillMaxWidth().aspectRatio(1f), 14.dp, 44.dp)
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Line1(s.title, size = Fs.item, color = if (Playback.song?.id == s.id) Accent else Ink, weight = FontWeight.SemiBold)
                SongStatus(s, progress)
            }
            SongMenuButton(s, onDelete)
        }
    }
}

@Composable
private fun SortHeader(label: String, active: Boolean, asc: Boolean, modifier: Modifier, align: TextAlign, onClick: () -> Unit) {
    Line1(
        label + if (active) (if (asc) " ↑" else " ↓") else "",
        modifier.clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick).padding(vertical = 6.dp),
        color = if (active) Ink else Muted, weight = FontWeight.SemiBold, align = align,
    )
}

@Composable
private fun SongMenuButton(s: Song, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Btn("", { open = true }, icon = Ico.more, kind = Kind.QUIET, height = 36.dp, tip = tr("Opções"))
        Menu(open, { open = false }) {
            fun item(action: () -> Unit) = { open = false; action() }
            if (s.status == "done") {
                MenuItem(tr("Tocar"), Ico.play, onClick = item { Playback.open(s.id, play = true) })
                MenuItem(tr("Adicionar à setlist"), Ico.setlist, onClick = item { Nav.addToSetlist = s.id })
                MenuItem(tr("Exportar"), Ico.export, onClick = item {
                    if (Playback.song?.id == s.id) Nav.export = true else Playback.open(s.id, play = false) { Nav.export = true }
                })
            }
            MenuItem(tr("Abrir pasta"), Ico.folder, onClick = item { runCatching { java.awt.Desktop.getDesktop().open(Library.dir(s.id)) } })
            if (s.status == "error" || s.status == "done") {
                val canRedo = s.url != null || Library.source(s.id).exists()
                MenuItem(if (s.status == "error") tr("Tentar de novo") else tr("Separar de novo"), Ico.reset, enabled = canRedo, onClick = item {
                    if (Playback.song?.id == s.id) Playback.close()
                    StemCache.forget(s.id)
                    Library.save(s.copy(status = "queued", error = null))
                    Worker.enqueue(s.id)
                })
            }
            MenuItem(tr("Excluir"), Ico.trash, danger = true, onClick = item(onDelete))
        }
    }
}

/** Dialog listing the setlists, plus a field to create a new one. */
@Composable
fun SetlistPicker(songId: String, onClose: () -> Unit) {
    val lists by Setlists.all.collectAsState()
    var name by remember { mutableStateOf("") }
    fun create() { if (name.isNotBlank()) { Setlists.addSong(Setlists.create(name.trim()).id, songId); onClose() } }
    Modal(tr("Adicionar à setlist"), onClose) {
        Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState())) {
            lists.forEach { l ->
                val has = songId in l.songs
                val src = remember { MutableInteractionSource() }
                val hovered by src.collectIsHoveredAsState()
                Row(
                    Modifier.fillMaxWidth().height(56.dp).rowSurface(hovered && !has).hoverable(src)
                        .clickable(src, indication = null, enabled = !has) { Setlists.addSong(l.id, songId); onClose() }.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Mosaic(l.songs, Modifier.size(40.dp), 8.dp)
                    Spacer(Modifier.width(12.dp))
                    Line1(l.name, Modifier.weight(1f), Fs.item, if (has) Muted else Ink, FontWeight.SemiBold)
                    Line1(if (has) tr("Já está") else songCount(l.songs.size), color = Muted)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            SearchField(name, tr("Nova setlist"), { name = it }, Modifier.weight(1f), icon = Ico.plus, onSearch = ::create)
            Spacer(Modifier.width(10.dp))
            Btn(tr("Criar"), ::create, enabled = name.isNotBlank())
        }
    }
}

package app.stemlab

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt

/** Every setlist on the left, the songs of the chosen one on the right. */
@Composable
fun SetlistsScreen() {
    val lists by Setlists.all.collectAsState()
    val songs by Library.songs.collectAsState()
    var creating by remember { mutableStateOf(false) }
    val current = lists.firstOrNull { it.id == Nav.setlistId } ?: lists.firstOrNull()

    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize()) {
            if (current == null) {
                EmptyState(Ico.setlist, tr("Nenhuma setlist ainda"), tr("Crie uma setlist para tocar as músicas em ordem, como num show.")) {
                    Btn(tr("Nova setlist"), { creating = true }, icon = Ico.plus, kind = Kind.PRIMARY)
                }
                return@Row
            }
            Column(Modifier.width(320.dp).fillMaxHeight().padding(horizontal = 16.dp)) {
                Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 28.dp, bottom = 18.dp).height(40.dp), verticalAlignment = Alignment.CenterVertically) {
                    Line1("Setlists", Modifier.weight(1f), Fs.title, weight = FontWeight.Bold)
                    Btn(tr("Nova"), { creating = true }, icon = Ico.plus)
                }
                LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(lists, key = { it.id }) { l -> SetlistRow(l, songs, l.id == current.id) { Nav.setlistId = l.id } }
                }
            }
            Box(Modifier.width(1.dp).fillMaxHeight().background(Line))
            Box(Modifier.weight(1f)) { key(current.id) { SetlistDetail(current, songs) } }
        }
        if (creating) NameDialog(tr("Nova setlist"), "") { name -> creating = false; name?.let { Nav.setlistId = Setlists.create(it).id } }
    }
}

private fun minutes(songs: List<Song>) = (songs.sumOf { it.durationMs } / 60000f).roundToInt()

@Composable
private fun SetlistRow(l: Setlist, songs: List<Song>, selected: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val hovered by src.collectIsHoveredAsState()
    val here = songs.filter { it.id in l.songs }
    Row(
        Modifier.fillMaxWidth().rowSurface(hovered, selected, 14.dp).hoverable(src).clickable(src, indication = null, onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Mosaic(l.songs, Modifier.size(56.dp))
        Spacer(Modifier.width(14.dp))
        Column {
            Line1(l.name, size = Fs.item, weight = FontWeight.SemiBold)
            Line1(songCount(here.size) + if (here.isEmpty()) "" else tr(" · %d min", minutes(here)), color = Muted)
        }
    }
}

private val ROW_H = 60.dp

@Composable
private fun SetlistDetail(l: Setlist, songs: List<Song>) {
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(false) }
    val items = l.songs.mapNotNull { id -> songs.firstOrNull { it.id == id } }
    val playable = items.filter { it.status == "done" }.map { it.id }
    val phoneOnly = l.songs.size - items.size

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = 28.dp)) {
            Row(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Mosaic(l.songs, Modifier.size(96.dp), 14.dp)
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    val working = items.count { it.status == "queued" || it.status == "processing" }
                    Line1(l.name, size = Fs.title, weight = FontWeight.Bold)
                    Line1(
                        songCount(items.size) + tr(" · %d min", minutes(items)) + when {
                            phoneOnly > 0 -> tr(" · %d só no celular", phoneOnly)
                            working > 0 -> tr(" · %d ainda separando", working)
                            else -> ""
                        },
                        color = Muted,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        Btn("", { more = true }, icon = Ico.more, kind = Kind.QUIET, tip = tr("Opções"))
                        Menu(more, { more = false }) {
                            MenuItem(tr("Renomear"), Ico.edit) { more = false; renaming = true }
                            MenuItem(tr("Excluir"), Ico.trash, danger = true) { more = false; deleting = true }
                        }
                    }
                    Btn(tr("Adicionar"), { adding = true }, icon = Ico.plus)
                    Btn("", {
                        // Already playing this setlist: only opens the stage. Otherwise loads the first song, stopped.
                        if (Playback.song?.id in playable && Playback.queue == playable) Nav.stage = true
                        else Playback.open(playable.first(), playable, l.name, play = false) { Nav.stage = true }
                    }, icon = Ico.stage, enabled = playable.isNotEmpty(), tip = tr("Abrir no modo palco"))
                    Btn(tr("Tocar em ordem"), { Playback.open(playable.first(), playable, l.name, play = true) }, icon = Ico.play, kind = Kind.PRIMARY, enabled = playable.isNotEmpty())
                }
            }
            if (items.isEmpty()) {
                EmptyState(Ico.setlist, tr("Setlist vazia"), tr("Adicione músicas da biblioteca e arraste para deixar na ordem do show.")) {
                    Btn(tr("Adicionar músicas"), { adding = true }, icon = Ico.plus, kind = Kind.PRIMARY)
                }
            } else SetlistSongs(l, items, playable)
        }
        if (renaming) NameDialog(tr("Renomear setlist"), l.name) { name -> renaming = false; name?.let { Setlists.rename(l.id, it) } }
        if (deleting) Modal(tr("Excluir setlist"), { deleting = false }, footer = {
            Btn(tr("Cancelar"), { deleting = false })
            Btn(tr("Excluir"), { deleting = false; Nav.setlistId = null; Setlists.delete(l.id) }, icon = Ico.trash, danger = true)
        }) { Text(tr("A setlist \"%s\" será apagada. As músicas continuam na biblioteca.", l.name), color = Muted) }
        if (adding) AddSongsDialog(l) { adding = false }
    }
}

/** The songs in order. The handle on the left drags a song to another place. */
@Composable
private fun SetlistSongs(l: Setlist, items: List<Song>, playable: List<String>) {
    val rowPx = with(LocalDensity.current) { ROW_H.toPx() }
    val scroll = rememberScrollState()
    var viewH by remember { mutableIntStateOf(0) }
    var dragId by remember { mutableStateOf<String?>(null) }
    var from by remember { mutableIntStateOf(0) }
    var offset by remember { mutableFloatStateOf(0f) }
    val count by rememberUpdatedState(items.size)
    val order by rememberUpdatedState(items)
    val list by rememberUpdatedState(l)
    fun target() = (from + (offset / rowPx).roundToInt()).coerceIn(0, count - 1)

    // Near the top or bottom edge the list scrolls along with the song being dragged.
    LaunchedEffect(dragId) {
        while (dragId != null) {
            withFrameNanos { }
            val y = from * rowPx + offset - scroll.value
            val by = if (y < rowPx * 0.4f) -9f else if (y + rowPx > viewH - rowPx * 0.4f) 9f else 0f
            if (by != 0f) offset += scroll.scrollBy(by)
        }
    }
    Column(Modifier.fillMaxSize().onSizeChanged { viewH = it.height }.verticalScroll(scroll).padding(bottom = 24.dp)) {
        items.forEachIndexed { i, s ->
            key(s.id) {
                val dragging = dragId == s.id
                val src = remember { MutableInteractionSource() }
                val hovered by src.collectIsHoveredAsState()
                val index by rememberUpdatedState(i)
                // The songs between the old and the new place step aside.
                val shift = if (dragId == null || dragging) 0f else {
                    val to = target()
                    if (i in (from + 1)..to) -rowPx else if (i in to until from) rowPx else 0f
                }
                val current = Playback.song?.id == s.id
                val lifted = if (dragging) Modifier.shadow(18.dp, RoundedCornerShape(10.dp)).background(Selected, RoundedCornerShape(10.dp)).border(1.dp, PanelLine, RoundedCornerShape(10.dp)) else Modifier
                Row(
                    Modifier.fillMaxWidth().height(ROW_H).zIndex(if (dragging) 1f else 0f).graphicsLayer { translationY = if (dragging) offset else shift }
                        .then(lifted).rowSurface(hovered && dragId == null).hoverable(src)
                        .clickable(src, indication = null, enabled = s.status == "done") { Playback.open(s.id, playable, l.name, play = true) }
                        .padding(start = 8.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(28.dp, 44.dp).pointerInput(s.id) {
                            fun drop() {
                                val to = target()
                                if (dragId == s.id && to != from) Setlists.move(list.id, list.songs.indexOf(s.id), list.songs.indexOf(order[to].id))
                                dragId = null
                                offset = 0f
                            }
                            detectDragGestures(
                                onDragStart = { from = index; offset = 0f; dragId = s.id },
                                onDragEnd = ::drop, onDragCancel = { dragId = null; offset = 0f },
                            ) { change, d -> change.consume(); offset += d.y }
                        },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Ico.drag, tr("Arraste para mudar a ordem"), Modifier.size(18.dp), tint = if (hovered || dragging) Ink else Grip) }
                    Line1("${i + 1}", Modifier.width(26.dp), color = if (current) Accent else Muted, weight = FontWeight.SemiBold, align = TextAlign.End)
                    Spacer(Modifier.width(14.dp))
                    PlayCover(s.id, hovered && s.status == "done" && dragId == null, Modifier.size(42.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Line1(s.title, size = Fs.item, color = if (current) Accent else Ink, weight = FontWeight.SemiBold)
                        Line1(when (s.status) { "done" -> s.artist.ifEmpty { " " }; "error" -> tr("Com erro"); else -> tr("Ainda processando") }, color = if (s.status == "error") Danger else Muted)
                    }
                    Line1(if (s.bpm > 0) "${s.bpm.roundToInt()} BPM" else "", Modifier.width(90.dp), color = Muted, align = TextAlign.End)
                    Line1(s.key, Modifier.width(56.dp), weight = FontWeight.SemiBold, align = TextAlign.End)
                    Line1(if (s.durationMs > 0) fmtSec(s.durationMs / 1000) else "", Modifier.width(64.dp), color = Muted, align = TextAlign.End)
                    Spacer(Modifier.width(10.dp))
                    Btn("", { Setlists.removeSong(l.id, s.id) }, icon = Ico.close, kind = Kind.QUIET, height = 36.dp, iconSize = 16.dp, tip = tr("Tirar da setlist"))
                }
            }
        }
    }
}

private val Grip = androidx.compose.ui.graphics.Color(0xFF7C8590)

@Composable
private fun AddSongsDialog(l: Setlist, onClose: () -> Unit) {
    val songs by Library.songs.collectAsState()
    var filter by remember { mutableStateOf("") }
    val lists by Setlists.all.collectAsState()
    val current = lists.firstOrNull { it.id == l.id } ?: l
    Modal(tr("Adicionar músicas"), onClose, width = 600.dp, subtitle = l.name, footer = {
        Line1(tr("%d na setlist", current.songs.size), Modifier.weight(1f), color = Muted)
        Btn(tr("Pronto"), onClose, kind = Kind.PRIMARY)
    }) {
        SearchField(filter, tr("Filtrar"), { filter = it }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(10.dp))
        LazyColumn(Modifier.weight(1f, fill = false).height(420.dp)) {
            items(songs.filter { it.matches(filter) }, key = { it.id }) { s ->
                val has = s.id in current.songs
                val src = remember { MutableInteractionSource() }
                val hovered by src.collectIsHoveredAsState()
                Row(
                    Modifier.fillMaxWidth().height(54.dp).rowSurface(hovered).hoverable(src)
                        .clickable(src, indication = null) { if (has) Setlists.removeSong(l.id, s.id) else Setlists.addSong(l.id, s.id) }.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Check(has)
                    Spacer(Modifier.width(14.dp))
                    Cover(coverPath(s.id), Modifier.size(38.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Line1(s.title, weight = FontWeight.SemiBold)
                        if (s.artist.isNotEmpty()) Line1(s.artist, size = Fs.label, color = Muted)
                    }
                }
            }
        }
    }
}

@Composable
fun NameDialog(title: String, initial: String, onDone: (String?) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    fun save() { if (name.isNotBlank()) onDone(name.trim()) }
    Modal(title, { onDone(null) }, footer = {
        Btn(tr("Cancelar"), { onDone(null) })
        Btn(tr("Salvar"), ::save, kind = Kind.PRIMARY, enabled = name.isNotBlank())
    }) { SearchField(name, tr("Nome"), { name = it }, Modifier.fillMaxWidth(), icon = null, onSearch = ::save) }
}

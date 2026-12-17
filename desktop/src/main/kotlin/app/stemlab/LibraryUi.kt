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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.util.Date
import kotlin.math.roundToInt

val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "wav", "flac", "ogg", "opus", "aac", "webm", "mp4", "wma")

fun isAudioFile(f: File): Boolean = f.isFile && f.extension.lowercase() in AUDIO_EXTENSIONS

private enum class SortCol { TITLE, KEY, BPM, STEMS, DURATION, ADDED }

private fun dateFmt() = java.text.DateFormat.getDateInstance(java.text.DateFormat.SHORT, I18n.locale)

/** Opens the Windows file picker for audio files and queues each one. */
fun pickAndImport() {
    val d = FileDialog(null as Frame?, tr("Adicionar músicas"), FileDialog.LOAD)
    d.isMultipleMode = true
    d.setFilenameFilter { _, name -> name.substringAfterLast('.').lowercase() in AUDIO_EXTENSIONS }
    d.isVisible = true
    d.files.forEach { f -> Worker.enqueue(Library.import(f).id) }
    if (d.files.isNotEmpty()) Nav.screen = Screen.Queue
}

@Composable
fun LibraryScreen() {
    val songs by Library.songs.collectAsState()
    val progress by Library.progress.collectAsState()
    var filter by remember { mutableStateOf("") }
    var sortCol by remember { mutableStateOf(SortCol.ADDED) }
    var sortAsc by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<Song?>(null) }

    val filtered = songs.filter {
        filter.isBlank() || it.title.contains(filter, true) || it.artist.contains(filter, true) || it.key.contains(filter, true)
    }
    val shown = remember(filtered, sortCol, sortAsc) {
        val cmp: Comparator<Song> = when (sortCol) {
            SortCol.TITLE -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }
            SortCol.KEY -> Comparator { a, b ->
                when {
                    a.key.isEmpty() && b.key.isEmpty() -> 0
                    a.key.isEmpty() -> 1
                    b.key.isEmpty() -> -1
                    else -> a.key.compareTo(b.key, ignoreCase = true)
                }
            }
            SortCol.BPM -> Comparator { a, b ->
                when {
                    a.bpm <= 0f && b.bpm <= 0f -> 0
                    a.bpm <= 0f -> 1
                    b.bpm <= 0f -> -1
                    else -> a.bpm.compareTo(b.bpm)
                }
            }
            SortCol.STEMS -> compareBy { it.stems.size }
            SortCol.DURATION -> compareBy { it.durationMs }
            SortCol.ADDED -> compareBy { it.createdAt }
        }
        val ordered = filtered.sortedWith(cmp)
        if (sortAsc) ordered else ordered.reversed()
    }

    fun toggleSort(col: SortCol) {
        if (sortCol == col) sortAsc = !sortAsc else {
            sortCol = col
            sortAsc = col == SortCol.TITLE || col == SortCol.KEY
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 28.dp)) {
            Row(Modifier.padding(top = 24.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Biblioteca"), fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(12.dp))
                Text(tr("%d músicas", songs.count { it.status == "done" }), color = Muted)
                Spacer(Modifier.weight(1f))
                SearchField(filter, tr("Filtrar"), { filter = it }, Modifier.width(260.dp))
                Spacer(Modifier.width(10.dp))
                Pill(tr("Adicionar arquivo"), ::pickAndImport, icon = Icons.Rounded.UploadFile)
                Spacer(Modifier.width(8.dp))
                Pill(tr("Buscar música"), { Nav.screen = Screen.Search }, icon = Icons.Rounded.Search, primary = true)
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                SortHeader(tr("Título"), SortCol.TITLE, sortCol, sortAsc, Modifier.weight(1f), TextAlign.Start) { toggleSort(SortCol.TITLE) }
                SortHeader(tr("Tom"), SortCol.KEY, sortCol, sortAsc, Modifier.width(64.dp), TextAlign.End) { toggleSort(SortCol.KEY) }
                SortHeader("BPM", SortCol.BPM, sortCol, sortAsc, Modifier.width(70.dp), TextAlign.End) { toggleSort(SortCol.BPM) }
                SortHeader(tr("Faixas"), SortCol.STEMS, sortCol, sortAsc, Modifier.width(70.dp), TextAlign.End) { toggleSort(SortCol.STEMS) }
                SortHeader(tr("Duração"), SortCol.DURATION, sortCol, sortAsc, Modifier.width(80.dp), TextAlign.End) { toggleSort(SortCol.DURATION) }
                SortHeader(tr("Adicionada"), SortCol.ADDED, sortCol, sortAsc, Modifier.width(100.dp), TextAlign.End) { toggleSort(SortCol.ADDED) }
                Spacer(Modifier.width(40.dp))
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
            if (songs.isEmpty()) {
                Column(Modifier.fillMaxWidth().padding(top = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(tr("Sua biblioteca está vazia"), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text(tr("Busque uma música no YouTube Music ou adicione um arquivo do computador."), color = Muted)
                }
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                items(shown, key = { it.id }) { s ->
                    SongRow(s, progress[s.id], onDelete = { confirmDelete = s })
                }
            }
        }
        confirmDelete?.let { s ->
            Modal(tr("Excluir música"), { confirmDelete = null }) {
                Text(tr("\"%s\" e as faixas separadas serão apagadas do computador. Não dá para desfazer.", s.title), color = Muted)
                Spacer(Modifier.height(18.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Pill(tr("Cancelar"), { confirmDelete = null })
                    Spacer(Modifier.width(8.dp))
                    Pill(tr("Excluir"), {
                        if (Playback.song?.id == s.id) Playback.close()
                        Worker.cancel(s.id)
                        Library.delete(s.id)
                        confirmDelete = null
                    }, icon = Icons.Rounded.Delete)
                }
            }
        }
    }
}

@Composable
private fun SongRow(s: Song, progress: Pair<String, Float>?, onDelete: () -> Unit) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    var menu by remember { mutableStateOf(false) }
    val playing = Playback.song?.id == s.id
    val done = s.status == "done"
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if (hovered) CardBg else Color.Transparent)
            .hoverable(hover).clickable(enabled = done) { Playback.open(s.id) }.padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(42.dp)) {
            Cover(coverPath(s.id), Modifier.fillMaxSize(), 6.dp)
            if (hovered && done) Box(Modifier.fillMaxSize().clip(RoundedCornerShape(6.dp)).background(Color(0x99000000)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.PlayArrow, tr("Tocar"), tint = Color.White)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(s.title, fontSize = 14.sp, color = if (playing) Accent else Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            when (s.status) {
                "done" -> Text(s.artist.ifEmpty { " " }, fontSize = 12.sp, color = Muted, maxLines = 1)
                "error" -> Text(tr("Erro: %s", s.error ?: ""), fontSize = 12.sp, color = Danger, maxLines = 1, overflow = TextOverflow.Ellipsis)
                else -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(progress?.first ?: tr("Na fila"), fontSize = 12.sp, color = Accent)
                    if (progress != null) {
                        Spacer(Modifier.width(8.dp))
                        LinearProgressIndicator(progress = { progress.second }, modifier = Modifier.width(140.dp), color = Accent, trackColor = Panel)
                    }
                }
            }
        }
        Text(s.key.ifEmpty { "–" }, Modifier.width(64.dp), fontSize = 13.sp, color = if (s.key.isNotEmpty()) Color(0xFFB8C0C8) else Muted, textAlign = TextAlign.End)
        Text(if (s.bpm > 0) "${s.bpm.roundToInt()}" else "–", Modifier.width(70.dp), fontSize = 13.sp, color = Muted, textAlign = TextAlign.End)
        Text(if (s.stems.isNotEmpty()) "${s.stems.size}" else "–", Modifier.width(70.dp), fontSize = 13.sp, color = Muted, textAlign = TextAlign.End)
        Text(if (s.durationMs > 0) fmtSec(s.durationMs / 1000) else "–", Modifier.width(80.dp), fontSize = 13.sp, color = Muted, textAlign = TextAlign.End)
        Text(dateFmt().format(Date(s.createdAt)), Modifier.width(100.dp), fontSize = 13.sp, color = Muted, textAlign = TextAlign.End)
        Spacer(Modifier.width(8.dp))
        Box {
            Box(Modifier.size(32.dp).clip(RoundedCornerShape(16.dp)).clickable { menu = true }, contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.MoreVert, tr("Opções"), tint = Muted)
            }
            SongMenu(s, menu, { menu = false }, onDelete)
        }
    }
}

@Composable
private fun SortHeader(
    label: String,
    col: SortCol,
    current: SortCol,
    asc: Boolean,
    modifier: Modifier,
    align: TextAlign,
    onClick: () -> Unit,
) {
    val active = col == current
    val arrow = if (active) (if (asc) " ↑" else " ↓") else ""
    Text(
        label + arrow,
        modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 4.dp),
        fontSize = 12.sp,
        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
        color = if (active) Accent else Muted,
        textAlign = align,
        maxLines = 1,
    )
}

@Composable
fun SongMenu(s: Song, open: Boolean, onClose: () -> Unit, onDelete: () -> Unit) {
    var pickSetlist by remember { mutableStateOf(false) }
    DropdownMenu(open, onClose, Modifier.background(Surface)) {
        if (s.status == "done") {
            DropdownMenuItem({ Text(tr("Tocar")) }, { onClose(); Playback.open(s.id, play = true) }, leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) })
            DropdownMenuItem({ Text(tr("Adicionar à setlist")) }, { onClose(); pickSetlist = true }, leadingIcon = { Icon(Icons.Rounded.PlaylistAdd, null) })
            DropdownMenuItem({ Text(tr("Exportar")) }, {
                onClose()
                if (Playback.song?.id == s.id) Nav.export = true
                else Playback.open(s.id, play = false) { Nav.export = true }
            }, leadingIcon = { Icon(Icons.Rounded.FileDownload, null) })
        }
        DropdownMenuItem({ Text(tr("Abrir pasta")) }, {
            onClose()
            runCatching { java.awt.Desktop.getDesktop().open(Library.dir(s.id)) }
        }, leadingIcon = { Icon(Icons.Rounded.FolderOpen, null) })
        if (s.status == "error" || s.status == "done") {
            DropdownMenuItem({ Text(if (s.status == "error") tr("Tentar de novo") else tr("Separar de novo")) }, {
                onClose()
                if (Playback.song?.id == s.id) Playback.close()
                val canRedo = s.url != null || Library.source(s.id).exists()
                if (canRedo) {
                    StemCache.forget(s.id)
                    Library.save(s.copy(status = "queued", error = null))
                    Worker.enqueue(s.id)
                }
            }, leadingIcon = { Icon(Icons.Rounded.Refresh, null) }, enabled = s.url != null || Library.source(s.id).exists())
        }
        DropdownMenuItem({ Text(tr("Excluir"), color = Danger) }, { onClose(); onDelete() }, leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = Danger) })
    }
    if (pickSetlist) SetlistPicker(s.id) { pickSetlist = false }
}

/** Dialog listing the setlists, plus a field to create a new one. */
@Composable
fun SetlistPicker(songId: String, onClose: () -> Unit) {
    val lists by Setlists.all.collectAsState()
    var name by remember { mutableStateOf("") }
    Modal(tr("Adicionar à setlist"), onClose) {
        lists.forEach { l ->
            val has = songId in l.songs
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(enabled = !has) { Setlists.addSong(l.id, songId); onClose() }
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(l.name, Modifier.weight(1f), color = if (has) Muted else Color.White)
                Text(if (has) tr("Já está") else tr("%d músicas", l.songs.size), fontSize = 12.sp, color = Muted)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            SearchField(name, tr("Nova setlist"), { name = it }, Modifier.weight(1f)) {
                if (name.isNotBlank()) { Setlists.addSong(Setlists.create(name.trim()).id, songId); onClose() }
            }
            Spacer(Modifier.width(8.dp))
            Pill(tr("Criar"), { if (name.isNotBlank()) { Setlists.addSong(Setlists.create(name.trim()).id, songId); onClose() } }, icon = Icons.Rounded.Add)
        }
    }
}

@Suppress("unused")
private fun File.sizeMb() = length() / 1_048_576

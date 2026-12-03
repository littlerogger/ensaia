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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SetlistsScreen() {
    val lists by Setlists.all.collectAsState()
    Nav.setlistId?.let { id -> Setlists.get(id)?.let { SetlistDetail(it); return } }
    var creating by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 28.dp)) {
            Row(Modifier.padding(top = 24.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Setlists", fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Pill(tr("Nova setlist"), { creating = true }, icon = Icons.Rounded.Add, primary = true)
            }
            if (lists.isEmpty()) Text(tr("Crie uma setlist para tocar as músicas em ordem, como num show."), color = Muted)
            LazyVerticalGrid(GridCells.Adaptive(190.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                items(lists, key = { it.id }) { l ->
                    Column(Modifier.clip(RoundedCornerShape(10.dp)).clickable { Nav.setlistId = l.id }.padding(6.dp)) {
                        Collage(l.songs, Modifier.fillMaxWidth().aspectRatio(1f))
                        Spacer(Modifier.height(8.dp))
                        Text(l.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val here = l.songs.count { Library.get(it) != null }
                        val phoneOnly = l.songs.size - here
                        Text(tr("%d músicas", here) + if (phoneOnly > 0) tr(" · %d só no celular", phoneOnly) else "", fontSize = 12.sp, color = Muted)
                    }
                }
            }
        }
        if (creating) NameDialog(tr("Nova setlist"), "") { name -> creating = false; name?.let { Nav.setlistId = Setlists.create(it).id } }
    }
}

@Composable
private fun Collage(ids: List<String>, modifier: Modifier) {
    val covers = ids.mapNotNull { coverPath(it) }.distinct().take(4)
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(Panel)) {
        when {
            covers.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { MetronomeIcon(Muted, Modifier.size(40.dp)) }
            covers.size < 4 -> Cover(covers[0], Modifier.fillMaxSize(), 0.dp)
            else -> Column {
                Row(Modifier.weight(1f)) { Cover(covers[0], Modifier.weight(1f).fillMaxSize(), 0.dp); Cover(covers[1], Modifier.weight(1f).fillMaxSize(), 0.dp) }
                Row(Modifier.weight(1f)) { Cover(covers[2], Modifier.weight(1f).fillMaxSize(), 0.dp); Cover(covers[3], Modifier.weight(1f).fillMaxSize(), 0.dp) }
            }
        }
    }
}

@Composable
private fun SetlistDetail(l: Setlist) {
    val songs by Library.songs.collectAsState()
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    val items = l.songs.mapNotNull { id -> songs.firstOrNull { it.id == id } }
    val playable = items.filter { it.status == "done" }.map { it.id }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 28.dp)) {
            Row(Modifier.padding(top = 20.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(18.dp)).clickable { Nav.setlistId = null }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.KeyboardArrowLeft, tr("Voltar"), Modifier.size(28.dp))
                }
                Spacer(Modifier.width(8.dp))
                Collage(l.songs, Modifier.size(84.dp))
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(l.name, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    val mins = items.sumOf { it.durationMs } / 60000
                    val phoneOnly = l.songs.size - items.size
                    Text(tr("%d músicas · %d min", items.size, mins) + if (phoneOnly > 0) tr(" · %d separadas só no celular", phoneOnly) else "", color = Muted)
                }
                Pill(tr("Tocar em ordem"), { playable.firstOrNull()?.let { Playback.open(it, playable, l.name, play = true) } },
                    icon = Icons.Rounded.PlayArrow, primary = playable.isNotEmpty(), enabled = playable.isNotEmpty())
                Spacer(Modifier.width(8.dp))
                Pill(tr("Adicionar músicas"), { adding = true }, icon = Icons.Rounded.Add)
                Spacer(Modifier.width(8.dp))
                Pill("", { renaming = true }, icon = Icons.Rounded.Edit)
                Spacer(Modifier.width(8.dp))
                Pill("", { deleting = true }, icon = Icons.Rounded.Delete)
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                itemsIndexed(items, key = { _, s -> s.id }) { i, s ->
                    val current = Playback.song?.id == s.id
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(CardBg)
                            .clickable(enabled = s.status == "done") { Playback.open(s.id, playable, l.name, play = true) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${i + 1}", Modifier.width(30.dp), color = if (current) Accent else Muted)
                        Cover(coverPath(s.id), Modifier.size(40.dp), 6.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.title, fontSize = 14.sp, color = if (current) Accent else Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (s.status == "done") s.artist.ifEmpty { " " } else tr("Ainda processando"), fontSize = 12.sp, color = Muted, maxLines = 1)
                        }
                        if (s.bpm > 0) { Tag("${Math.round(s.bpm)} BPM"); Spacer(Modifier.width(10.dp)) }
                        Text(if (s.durationMs > 0) fmtSec(s.durationMs / 1000) else "–", Modifier.width(50.dp), fontSize = 13.sp, color = Muted)
                        IconBtn(Icons.Rounded.KeyboardArrowUp, tr("Subir"), i > 0) { Setlists.move(l.id, l.songs.indexOf(s.id), l.songs.indexOf(items[i - 1].id)) }
                        IconBtn(Icons.Rounded.KeyboardArrowDown, tr("Descer"), i < items.size - 1) { Setlists.move(l.id, l.songs.indexOf(s.id), l.songs.indexOf(items[i + 1].id)) }
                        IconBtn(Icons.Rounded.Close, tr("Tirar da setlist")) { Setlists.removeSong(l.id, s.id) }
                    }
                }
            }
        }
        if (renaming) NameDialog(tr("Renomear setlist"), l.name) { name -> renaming = false; name?.let { Setlists.rename(l.id, it) } }
        if (deleting) Modal(tr("Excluir setlist"), { deleting = false }) {
            Text(tr("A setlist \"%s\" será apagada. As músicas continuam na biblioteca.", l.name), color = Muted)
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Pill(tr("Cancelar"), { deleting = false })
                Spacer(Modifier.width(8.dp))
                Pill(tr("Excluir"), { deleting = false; Nav.setlistId = null; Setlists.delete(l.id) }, icon = Icons.Rounded.Delete)
            }
        }
        if (adding) AddSongsDialog(l) { adding = false }
    }
}

@Composable
private fun AddSongsDialog(l: Setlist, onClose: () -> Unit) {
    val songs by Library.songs.collectAsState()
    var filter by remember { mutableStateOf("") }
    val current = Setlists.get(l.id) ?: l
    Modal(tr("Adicionar músicas"), onClose, width = 560.dp) {
        SearchField(filter, tr("Filtrar"), { filter = it }, Modifier.fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.height(420.dp)) {
            itemsIndexed(songs.filter { filter.isBlank() || it.title.contains(filter, true) || it.artist.contains(filter, true) }, key = { _, s -> s.id }) { _, s ->
                val has = s.id in current.songs
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                        .clickable { if (has) Setlists.removeSong(l.id, s.id) else Setlists.addSong(l.id, s.id) }.padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Cover(coverPath(s.id), Modifier.size(36.dp), 6.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(s.title, Modifier.weight(1f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (has) tr("Na setlist") else tr("Adicionar"), fontSize = 12.sp, color = if (has) Accent else Muted)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { Pill(tr("Pronto"), onClose, primary = true) }
    }
}

@Composable
fun NameDialog(title: String, initial: String, onDone: (String?) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    Modal(title, { onDone(null) }) {
        SearchField(name, tr("Nome"), { name = it }, Modifier.fillMaxWidth()) { if (name.isNotBlank()) onDone(name.trim()) }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Pill(tr("Cancelar"), { onDone(null) })
            Spacer(Modifier.width(8.dp))
            Pill(tr("Salvar"), { if (name.isNotBlank()) onDone(name.trim()) }, primary = true)
        }
    }
}

@Composable
private fun IconBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(Modifier.size(32.dp).clip(RoundedCornerShape(16.dp)).clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, Modifier.size(20.dp), tint = if (enabled) Color.White else Muted.copy(alpha = 0.3f))
    }
}

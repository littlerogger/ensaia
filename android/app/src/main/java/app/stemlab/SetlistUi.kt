package app.stemlab

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The setlist open in the Setlists tab. Kept here, outside the screen, so closing the player goes back to it. */
object SetlistNav {
    var openId by mutableStateOf<String?>(null)
}

@Composable
fun SetlistsTab(onOpen: (String) -> Unit, currentId: String?) {
    val ctx = LocalContext.current
    val setlists by Setlists.all.collectAsState()
    val library by Library.songs.collectAsState()
    var openId by SetlistNav::openId
    var naming by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<Setlist?>(null) }
    var renaming by remember { mutableStateOf<Setlist?>(null) }
    var confirmDelete by remember { mutableStateOf<Setlist?>(null) }

    val open = setlists.firstOrNull { it.id == openId }
    if (open != null) {
        SetlistDetail(open, onBack = { openId = null }, currentId = currentId, onMenu = { menuFor = open })
    } else {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 20.dp, top = 28.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Setlists", Modifier.weight(1f), fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Box(
                    Modifier.size(42.dp).clip(CircleShape).background(Accent).clickable { naming = true },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Add, tr("Nova setlist"), Modifier.size(28.dp), tint = Color(0xFF04342C)) }
            }
            if (setlists.isEmpty()) {
                Text(
                    tr("Crie setlists para organizar suas músicas em pastas, na ordem que quiser."),
                    Modifier.padding(horizontal = 24.dp).padding(bottom = 16.dp), color = Muted, fontSize = 16.sp,
                )
            }
            LazyVerticalGrid(
                GridCells.Fixed(2), Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 220.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                gridItems(setlists, key = { it.id }) { s ->
                    val songs = s.songs.mapNotNull { id -> library.firstOrNull { it.id == id } }
                    Column(
                        Modifier.clip(RoundedCornerShape(18.dp)).background(CardBg).clickable { openId = s.id }.padding(10.dp),
                    ) {
                        // 2x2 collage of the first covers
                        Column(Modifier.fillMaxWidth().aspectRatio(1.6f).clip(RoundedCornerShape(12.dp)), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            for (r in 0..1) {
                                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    for (c in 0..1) {
                                        val song = songs.getOrNull(r * 2 + c)
                                        if (song != null) Cover(coverPath(ctx, song.id), Modifier.weight(1f).fillMaxSize(), corner = 0.dp)
                                        else Box(Modifier.weight(1f).fillMaxSize().background(Panel))
                                    }
                                }
                            }
                        }
                        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(s.name, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(summary(songs), fontSize = 13.sp, color = Muted, maxLines = 1)
                            }
                            IconButton(onClick = { menuFor = s }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Rounded.MoreVert, tr("Opções"), tint = Muted)
                            }
                        }
                    }
                }
                item(key = "new") {
                    Column(
                        Modifier.fillMaxWidth().aspectRatio(1.05f).clip(RoundedCornerShape(18.dp))
                            .border(1.dp, Track, RoundedCornerShape(18.dp)).clickable { naming = true },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(Icons.Rounded.Add, null, Modifier.size(30.dp), tint = Muted)
                        Text(tr("Nova setlist"), Modifier.padding(top = 6.dp), fontSize = 14.sp, color = Muted)
                    }
                }
            }
        }
    }

    if (naming) NameSheet(tr("Nova setlist"), "", onDismiss = { naming = false }) {
        naming = false
        openId = Setlists.create(ctx, it).id
    }
    renaming?.let { s ->
        NameSheet(tr("Renomear setlist"), s.name, onDismiss = { renaming = null }) {
            Setlists.rename(ctx, s.id, it)
            renaming = null
        }
    }
    menuFor?.let { s ->
        AppSheet(s.name, onDismiss = { menuFor = null }) {
            SheetItem(Icons.Rounded.Edit, tr("Renomear")) { menuFor = null; renaming = s }
            SheetItem(Icons.Outlined.DeleteOutline, tr("Excluir setlist")) { menuFor = null; confirmDelete = s }
        }
    }
    confirmDelete?.let { s ->
        AppSheet(tr("Excluir \"%s\"?", s.name), onDismiss = { confirmDelete = null }) {
            Text(
                tr("As músicas continuam na biblioteca."),
                Modifier.padding(horizontal = 28.dp, vertical = 8.dp), color = Muted, fontSize = 16.sp,
            )
            SheetItem(Icons.Outlined.DeleteOutline, tr("Excluir"), tint = Danger) {
                confirmDelete = null
                if (openId == s.id) openId = null
                Setlists.delete(ctx, s.id)
            }
            SheetItem(Icons.Rounded.Close, tr("Cancelar")) { confirmDelete = null }
        }
    }
}

private fun countLabel(n: Int) = if (n == 1) tr("1 música") else tr("%d músicas", n)

private fun summary(songs: List<Song>): String {
    val min = Math.round(songs.sumOf { it.durationMs } / 60000.0)
    return countLabel(songs.size) + if (min > 0) " · $min min" else ""
}

private val ROW_STEP = 74.dp

@Composable
private fun SetlistDetail(setlist: Setlist, onBack: () -> Unit, currentId: String?, onMenu: () -> Unit) {
    val ctx = LocalContext.current
    val library by Library.songs.collectAsState()
    var adding by remember { mutableStateOf(false) }
    var dragId by remember { mutableStateOf<String?>(null) }
    var dragDy by remember { mutableFloatStateOf(0f) }
    BackHandler(onBack = onBack)
    val songs = setlist.songs.mapNotNull { id -> library.firstOrNull { it.id == id } }
    val ready = songs.filter { it.status == "done" }.map { it.id }
    val playingHere = Playback.queueName == setlist.name && currentId in ready

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.KeyboardArrowLeft, tr("Voltar"), Modifier.size(32.dp), tint = Color.White)
            }
            Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                Text(setlist.name, fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(summary(songs), fontSize = 14.sp, color = Muted)
            }
            IconButton(onClick = onMenu) { Icon(Icons.Rounded.MoreVert, tr("Opções"), tint = Color.White) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(26.dp))
                    .background(if (ready.isEmpty()) Panel else Accent)
                    .clickable(enabled = ready.isNotEmpty()) { Playback.playNow(ready.first(), ready, setlist.name, 0L) },
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
            ) {
                val fg = if (ready.isEmpty()) Muted else Color(0xFF04342C)
                Icon(Icons.Rounded.PlayArrow, null, Modifier.size(26.dp), tint = fg)
                Spacer(Modifier.width(6.dp))
                Text(tr("Tocar em ordem"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = fg)
            }
            val remote = songs.filter { it.status == "remote" }
            if (remote.isNotEmpty()) {
                Box(
                    Modifier.size(52.dp).clip(CircleShape).background(CardBg).clickable { remote.forEach { SeparationService.download(ctx, it.id) } },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.FileDownload, tr("Baixar todas do computador"), Modifier.size(26.dp), tint = Accent) }
            }
            Box(
                Modifier.size(52.dp).clip(CircleShape).background(CardBg).clickable { adding = true },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.Add, tr("Adicionar músicas"), Modifier.size(26.dp), tint = Color.White) }
        }
        if (songs.isEmpty()) {
            Text(tr("Esta setlist está vazia. Toque em + para adicionar músicas."), Modifier.padding(24.dp), color = Muted, fontSize = 16.sp)
        }
        LazyColumn(
            Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 220.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(songs, key = { _, s -> s.id }) { i, song ->
                val isReady = song.status == "done"
                val current = playingHere && song.id == currentId
                val dragging = dragId == song.id
                Row(
                    (if (dragging) Modifier else Modifier.animateItem())
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer { translationY = if (dragging) dragDy else 0f }
                        .fillMaxWidth().height(ROW_STEP - 8.dp).clip(RoundedCornerShape(16.dp))
                        .background(if (dragging) Color(0xFF2A2F36) else CardBg)
                        .then(if (current) Modifier.border(1.dp, Accent.copy(alpha = 0.7f), RoundedCornerShape(16.dp)) else Modifier)
                        .clickable(enabled = isReady || song.status == "remote") {
                            if (song.status == "remote") SeparationService.download(ctx, song.id) else Playback.open(song.id, ready, setlist.name, 0)
                        }
                        .padding(start = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(24.dp), contentAlignment = Alignment.Center) {
                        if (current) Icon(Icons.Rounded.GraphicEq, tr("Tocando"), Modifier.size(20.dp), tint = Accent)
                        else Text("${i + 1}", fontSize = 15.sp, color = Muted)
                    }
                    Spacer(Modifier.width(8.dp))
                    Cover(coverPath(ctx, song.id), Modifier.size(46.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            song.title, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = if (current) Accent else Color.White,
                        )
                        val bpm = if (isReady) rememberBpm(song.id) else null
                        Text(
                            if (isReady) listOfNotNull(bpm?.let { "$it BPM" }, fmtSec(song.durationMs / 1000)).joinToString(" · ")
                            else when (song.status) {
                                "remote" -> tr("No computador · toque para baixar")
                                "downloading" -> tr("Baixando do computador…")
                                "pc" -> tr("Separando no computador…")
                                else -> tr("Ainda processando")
                            },
                            fontSize = 13.sp, color = Muted, maxLines = 1,
                        )
                    }
                    IconButton(onClick = { Setlists.removeSong(ctx, setlist.id, song.id) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Close, tr("Remover da setlist"), Modifier.size(18.dp), tint = Muted)
                    }
                    Box(
                        Modifier.size(width = 44.dp, height = 66.dp).pointerInput(song.id, setlist.id) {
                            val step = ROW_STEP.toPx()
                            detectDragGestures(
                                onDragStart = { dragId = song.id; dragDy = 0f },
                                onDragEnd = { dragId = null; dragDy = 0f },
                                onDragCancel = { dragId = null; dragDy = 0f },
                            ) { change, amount ->
                                change.consume()
                                dragDy += amount.y
                                val order = Setlists.all.value.firstOrNull { it.id == setlist.id }?.songs ?: return@detectDragGestures
                                val idx = order.indexOf(song.id)
                                if (dragDy > step / 2 && idx < order.size - 1) {
                                    Setlists.move(ctx, setlist.id, idx, idx + 1)
                                    dragDy -= step
                                } else if (dragDy < -step / 2 && idx > 0) {
                                    Setlists.move(ctx, setlist.id, idx, idx - 1)
                                    dragDy += step
                                }
                            }
                        },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.DragIndicator, tr("Arrastar para reordenar"), tint = if (dragging) Color.White else Muted) }
                }
            }
        }
    }

    if (adding) {
        AppSheet(tr("Adicionar a \"%s\"", setlist.name), onDismiss = { adding = false }) {
            if (library.isEmpty()) {
                Text(tr("Sua biblioteca está vazia."), Modifier.padding(28.dp), color = Muted, fontSize = 16.sp)
            }
            LazyColumn(Modifier.fillMaxWidth().height(420.dp)) {
                items(library, key = { it.id }) { song ->
                    val inList = song.id in setlist.songs
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            if (inList) Setlists.removeSong(ctx, setlist.id, song.id) else Setlists.addSong(ctx, setlist.id, song.id)
                        }.padding(horizontal = 24.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Cover(coverPath(ctx, song.id), Modifier.size(46.dp))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(song.title, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (song.artist.isNotEmpty()) Text(song.artist, fontSize = 14.sp, color = Muted, maxLines = 1)
                        }
                        if (inList) Icon(Icons.Rounded.Check, tr("Na setlist"), tint = Accent)
                        else Icon(Icons.Rounded.Add, tr("Adicionar"), tint = Muted)
                    }
                }
            }
        }
    }
}

/** Sheet to pick which setlist a library song goes into. */
@Composable
fun SetlistPicker(song: Song, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val setlists by Setlists.all.collectAsState()
    var naming by remember { mutableStateOf(false) }
    if (naming) {
        NameSheet(tr("Nova setlist"), "", onDismiss = { naming = false }) {
            Setlists.addSong(ctx, Setlists.create(ctx, it).id, song.id)
            naming = false
            onDismiss()
        }
        return
    }
    AppSheet(tr("Adicionar à setlist"), onDismiss = onDismiss) {
        SheetItem(Icons.Rounded.Add, tr("Nova setlist")) { naming = true }
        setlists.forEach { s ->
            val inList = song.id in s.songs
            SheetItem(
                if (inList) Icons.Rounded.Check else Icons.Rounded.LibraryMusic, s.name,
                tint = if (inList) Accent else Color.White, trailing = countLabel(s.songs.size),
            ) {
                if (inList) Setlists.removeSong(ctx, s.id, song.id) else Setlists.addSong(ctx, s.id, song.id)
            }
        }
    }
}

@Composable
fun NameSheet(title: String, initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    fun save() { name.trim().takeIf { it.isNotEmpty() }?.let(onSave) }
    AppSheet(title, onDismiss) {
        Box(
            Modifier.padding(horizontal = 24.dp, vertical = 8.dp).fillMaxWidth().height(56.dp)
                .clip(RoundedCornerShape(16.dp)).background(Color(0xFF34373C)).padding(horizontal = 18.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (name.isEmpty()) Text(tr("Nome da setlist"), color = Muted, fontSize = 18.sp)
            BasicTextField(
                name, { name = it.take(60) }, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 18.sp),
                cursorBrush = SolidColor(Accent),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
            )
        }
        Box(
            Modifier.padding(horizontal = 24.dp, vertical = 12.dp).fillMaxWidth().height(56.dp)
                .clip(RoundedCornerShape(28.dp)).background(if (name.isBlank()) Track else Color.White)
                .clickable(enabled = name.isNotBlank()) { save() },
            contentAlignment = Alignment.Center,
        ) { Text(tr("Salvar"), color = Color.Black, fontSize = 18.sp, fontWeight = FontWeight.SemiBold) }
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}

package app.stemlab

import android.Manifest
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material.icons.rounded.RecordVoiceOver

private val Scheme = darkColorScheme(
    primary = Accent, onPrimary = Color.Black,
    secondary = Accent, background = Bg, surface = Bg, surfaceVariant = Panel,
    surfaceContainer = Panel, onSurface = Color.White,
)

private const val MAX_GAIN = 1.5f
private val Type = androidx.compose.material3.Typography().let { t ->
    t.copy(bodyLarge = t.bodyLarge.copy(letterSpacing = 0.sp), bodyMedium = t.bodyMedium.copy(letterSpacing = 0.sp))
}

class MainActivity : ComponentActivity() {
    private var engine: PlayerEngine?
        get() = Playback.engine
        set(v) { Playback.engine = v }
    private var currentId: String?
        get() = Playback.currentId
        set(v) { Playback.currentId = v }
    private var screen by mutableStateOf("library") // library | setlists | queue | search | add | settings | player
    private var home = "library"

    override fun onCreate(savedInstanceState: Bundle?) {
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        super.onCreate(savedInstanceState)
        // Hands are on the instrument: the screen stays on while the app is open.
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Library.load(this)
        Setlists.load(this)
        Log.init(this)
        I18n.init(this)
        Updates.check()
        Sync.init(this)
        Playback.open = { id, queue, name, startAt -> openSong(id, queue, name, startAt) }
        Playback.skipNext = {
            Playback.neighbor(1)?.let { openSong(it, Playback.queue, Playback.queueName, show = false, play = engine?.playing != false) }
        }
        Playback.skipPrev = {
            val e = engine
            val prev = Playback.neighbor(-1)
            // Like a music player: first back to the start, then to the previous song.
            if (e != null && (e.position > 3L * SAMPLE_RATE || prev == null)) e.seek(0)
            else if (prev != null) openSong(prev, Playback.queue, Playback.queueName, show = false, play = e?.playing != false)
        }
        Playback.playNow = { id, queue, name -> openSong(id, queue, name, play = true) }
        if (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            intent.getStringExtra("bench")?.let {
                window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                Bench.run(this, it)
            }
        }
        if (savedInstanceState == null) {
            // Resume songs left unfinished if the app was closed mid-processing.
            val busy = Library.progress.value.keys
            Library.songs.value.filter { it.status == "downloading" }.forEach { Library.save(this, it.copy(status = "remote")) }
            Library.songs.value.filter { it.status == "queued" || it.status == "processing" }.filter { it.id !in busy }.forEach {
                if (File(Library.dir(this, it.id), Library.SOURCE).exists() || it.url != null) {
                    SeparationService.enqueue(this, it.id)
                } else {
                    Library.save(this, it.copy(status = "error", error = tr("Processamento interrompido")))
                }
            }
        }
        setContent {
            MaterialTheme(colorScheme = Scheme, typography = Type) {
                Surface(Modifier.fillMaxSize(), color = Bg, contentColor = Color.White) {
                    val eng = engine
                    val id = currentId
                    // Remember where playback is, and move on to the next song of a setlist when one ends.
                    LaunchedEffect(eng, id) {
                        var n = 0
                        while (eng != null && id != null) {
                            if (eng.ended) {
                                eng.ended = false
                                // Only a setlist moves on by itself; a single song stops at its end.
                                Playback.nextId()?.let { openSong(it, Playback.queue, Playback.queueName, show = false, play = true) }
                            }
                            if (n++ % 7 == 0) {
                                Prefs.setLast(this@MainActivity, id, eng.position)
                                SongSettings.save(Library.dir(this@MainActivity, id), eng)
                            }
                            delay(300)
                        }
                    }
                    when {
                        screen == "player" && eng != null && id != null ->
                            PlayerScreen(id, eng, onCollapse = { screen = home }, onDelete = { deleteSong(id) })
                        screen == "settings" -> SettingsScreen(onClose = { screen = "library" })
                        screen == "search" -> SearchScreen(onBack = { screen = home })
                        screen == "add" -> AddScreen(onClose = { screen = "library" }, onYouTube = { screen = "search" })
                        else -> HomeScreen(
                            tab = when (screen) { "setlists" -> 1; "queue" -> 2; else -> 0 },
                            onTab = { home = listOf("library", "setlists", "queue")[it]; screen = home },
                            onSearch = { screen = "search" },
                            onAdd = { screen = "add" },
                            onSettings = { screen = "settings" },
                            onOpen = { openSong(it) },
                            onDelete = ::deleteSong,
                            engine = eng,
                            currentId = id,
                            onExpand = { screen = "player" },
                        )
                    }
                }
            }
        }
    }

    private fun openSong(
        id: String,
        queue: List<String> = emptyList(),
        name: String = "",
        startAt: Long = 0,
        show: Boolean = true,
        play: Boolean? = null, // null = follow the "start playing / start paused" setting
    ) {
        Playback.queue = queue
        Playback.queueName = name
        if (currentId != id || engine == null) {
            closeEngine()
            val dir = Library.dir(this, id)
            val stems = Library.get(id)?.stemIds ?: STEM_FILES
            val e = runCatching { PlayerEngine(dir, stems) }.getOrElse {
                Toast.makeText(this, tr("Não foi possível abrir: %s", it.message), Toast.LENGTH_LONG).show()
                return
            }
            engine = e
            currentId = id
            // Restore how this song was left, and its beat grid, before anything plays.
            SongSettings.load(dir, e)
            e.params.applyMode(Prefs.playMode(this))
            Prefs.countIn(this).let { if (it > 0) e.countIn = it }
            Beats.load(dir)?.let { e.setGrid(it) }
            if (startAt > 0 && startAt < e.totalFrames) e.seek(startAt)
            if (play ?: Prefs.autoPlay(this)) e.play()
        } else if (play == true) {
            engine?.play()
        }
        if (show) screen = "player"
    }

    /** Saves the loaded song's settings and stops its engine. */
    private fun closeEngine() {
        val e = engine ?: return
        currentId?.let { SongSettings.save(Library.dir(this, it), e) }
        e.release()
        engine = null
    }

    override fun onStart() {
        super.onStart()
        Sync.startLoop()
    }

    override fun onStop() {
        Sync.stopLoop()
        val e = engine
        val id = currentId
        if (e != null && id != null) {
            SongSettings.save(Library.dir(this, id), e)
            Prefs.setLast(this, id, e.position)
        }
        super.onStop()
    }

    private fun deleteSong(id: String) {
        if (currentId == id) {
            closeEngine()
            currentId = null
            if (screen == "player") screen = home
        }
        val song = Library.get(id)
        if (song?.origin == "pc") {
            // Still in the PC library: only the downloaded copy goes away.
            Sync.removeDownload(id)
        } else {
            Setlists.purgeSong(this, id)
            Library.delete(this, id)
        }
    }

    override fun onDestroy() {
        closeEngine()
        super.onDestroy()
    }
}

fun coverPath(ctx: Context, id: String): String? =
    File(Library.dir(ctx, id), Library.COVER).takeIf { it.exists() }?.absolutePath

// ---------------------------------------------------------------- Home (library + search)

@Composable
private fun HomeScreen(
    tab: Int,
    onTab: (Int) -> Unit,
    onSearch: () -> Unit,
    onAdd: () -> Unit,
    onSettings: () -> Unit,
    onOpen: (String) -> Unit,
    onDelete: (String) -> Unit,
    engine: PlayerEngine?,
    currentId: String?,
    onExpand: () -> Unit,
) {
    BackHandler(enabled = tab != 0) { onTab(0) }
    val allSongs by Library.songs.collectAsState()
    val pending = allSongs.count { it.status == "queued" || it.status == "processing" || it.status == "downloading" || it.status == "pc" }
    Box(Modifier.fillMaxSize()) {
        when (tab) {
            0 -> LibraryTab(onSettings, onOpen, onDelete, currentId)
            1 -> SetlistsTab(onOpen, currentId)
            else -> QueueTab(onDelete)
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            if (tab == 0) {
                // One button to add music: YouTube or a file, chosen on the next screen.
                Box(
                    Modifier.align(Alignment.End).padding(end = 16.dp, bottom = 12.dp).size(56.dp)
                        .clip(RoundedCornerShape(16.dp)).background(Accent).clickable(onClick = onAdd),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Add, tr("Adicionar"), Modifier.size(30.dp), tint = Color(0xFF04342C)) }
            }
            if (engine != null && currentId != null && tab != 0) {
                Box(Modifier.padding(horizontal = 12.dp).padding(bottom = 8.dp)) { MiniPlayer(engine, currentId, onExpand) }
            }
            StudioNav(
                listOf(
                    Triple("Ensaia", Icons.Rounded.Tune, tab == 0),
                    Triple("Setlists", Icons.Rounded.LibraryMusic, tab == 1),
                    Triple(if (pending > 0) tr("Fila (%d)", pending) else tr("Fila"), Icons.Rounded.FileDownload, tab == 2),
                ),
                onSelect = onTab,
            )
        }
    }
}

/** "2 de 8 · próxima: X" while a setlist is playing. */
/** Not on this phone yet: kept on the PC, or still being separated there. */
private val Song.onPcOnly get() = status == "remote" || status == "pc"

private fun queueLine(id: String, songs: List<Song>): String? {
    val q = Playback.queue
    val i = q.indexOf(id)
    if (i < 0 || q.size < 2) return null
    val next = Playback.nextId(id)?.let { n -> songs.firstOrNull { it.id == n }?.title }
    return tr("%d de %d", i + 1, q.size) + (next?.let { tr(" · próxima: %s", it) } ?: tr(" · última"))
}

@Composable
private fun ContinueCard(song: Song, startAt: Long) {
    val ctx = LocalContext.current
    val engine = Playback.engine.takeIf { Playback.currentId == song.id }
    var playing by remember(engine) { mutableStateOf(engine?.playing ?: false) }
    var pos by remember(engine) { mutableLongStateOf(engine?.position ?: startAt) }
    LaunchedEffect(engine) {
        while (engine != null) {
            playing = engine.playing
            pos = engine.position
            delay(200)
        }
    }
    val total = engine?.totalFrames ?: (song.durationMs * SAMPLE_RATE / 1000)
    fun open() = if (engine != null) Playback.open(song.id, Playback.queue, Playback.queueName, 0)
    else Playback.open(song.id, emptyList(), "", startAt)
    Column(
        Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(LaneBg)
            .clickable { open() }.padding(14.dp),
    ) {
        Text(if (playing) tr("Tocando agora") else tr("Continuar tocando"), fontSize = 13.sp, color = Muted)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Cover(coverPath(ctx, song.id), Modifier.size(52.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(song.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOf(song.artist, fmtSec(pos / SAMPLE_RATE)).filter { it.isNotEmpty() }.joinToString(" · "),
                    fontSize = 14.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(Accent).clickable {
                    if (engine != null) { if (engine.playing) engine.pause() else engine.play() }
                    else Playback.playNow(song.id, emptyList(), "")
                },
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, tr("Tocar"), Modifier.size(30.dp), tint = Color(0xFF04342C))
            }
        }
        Spacer(Modifier.height(12.dp))
        LinearProgressIndicator(
            progress = { if (total > 0) (pos.toFloat() / total).coerceIn(0f, 1f) else 0f },
            modifier = Modifier.fillMaxWidth().height(3.dp), color = Accent, trackColor = Panel, gapSize = 0.dp, drawStopIndicator = {},
        )
    }
}

@Composable
private fun MiniPlayer(engine: PlayerEngine, id: String, onExpand: () -> Unit) {
    val ctx = LocalContext.current
    val songs by Library.songs.collectAsState()
    val song = songs.firstOrNull { it.id == id }
    var playing by remember { mutableStateOf(engine.playing) }
    LaunchedEffect(engine) {
        while (true) {
            playing = engine.playing
            delay(200)
        }
    }
    Row(
        Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(14.dp)).background(LaneBg)
            .clickable(onClick = onExpand).padding(start = 10.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(coverPath(ctx, id), Modifier.size(44.dp), corner = 8.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(song?.title ?: "", fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(queueLine(id, songs) ?: song?.artist?.ifEmpty { "-" } ?: "-", fontSize = 13.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = { if (engine.playing) engine.pause() else engine.play() }, modifier = Modifier.size(48.dp)) {
            Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, tr("Tocar"), Modifier.size(34.dp), tint = Color.White)
        }
        if (Playback.nextId(id) != null) {
            IconButton(onClick = { Playback.skipNext() }, modifier = Modifier.size(44.dp)) {
                Icon(Icons.Rounded.SkipNext, tr("Próxima"), Modifier.size(28.dp), tint = Color.White)
            }
        }
    }
}

@Composable
private fun LibraryTab(
    onSettings: () -> Unit,
    onOpen: (String) -> Unit,
    onDelete: (String) -> Unit,
    currentId: String?,
) {
    val ctx = LocalContext.current
    val songs by Library.songs.collectAsState()
    val progress by Library.progress.collectAsState()
    var filtering by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf("") }
    var byName by remember { mutableStateOf(false) }
    var where by remember { mutableIntStateOf(0) } // 0 all, 1 on this phone, 2 only on the PC
    var menuFor by remember { mutableStateOf<Song?>(null) }
    var confirmDelete by remember { mutableStateOf<Song?>(null) }
    var pickFor by remember { mutableStateOf<Song?>(null) }

    val shown = songs
        .filter { filter.isBlank() || it.title.contains(filter, true) || it.artist.contains(filter, true) }
        .filter { when (where) { 1 -> !it.onPcOnly; 2 -> it.onPcOnly; else -> true } }
        .let { l -> if (byName) l.sortedBy { it.title.lowercase() } else l }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 16.dp, top = 20.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LogoMark()
            Spacer(Modifier.width(12.dp))
            val pcName by Sync.connected.collectAsState()
            val toPair by Sync.needsPair.collectAsState()
            Column(Modifier.weight(1f)) {
                Text("Ensaia", fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 26.sp)
                Row(
                    Modifier.clip(RoundedCornerShape(8.dp)).clickable { toPair?.let { Sync.pair(it) } ?: Sync.refresh() }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val on = pcName != null || toPair != null
                    Box(Modifier.size(7.dp).clip(CircleShape).background(if (pcName != null) Accent else if (toPair != null) Color(0xFFFFC233) else Track))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        pcName ?: toPair?.let { tr("Conectar ao %s", it.name) } ?: tr("PC desconectado"),
                        fontSize = 12.sp, color = if (on) Color(0xFFB5BAC1) else Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            PairSheet()
            RoundIconButton(if (filtering) Icons.Rounded.Close else Icons.Rounded.Search, tr("Filtrar"), { filtering = !filtering; if (!filtering) filter = "" }, active = filtering)
            Spacer(Modifier.width(4.dp))
            RoundIconButton(Icons.Outlined.Settings, tr("Configurações"), onSettings)
        }
        Updates.available.value?.let { r ->
            Row(
                Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(Accent.copy(alpha = 0.18f)).clickable { Updates.install(ctx, r) }.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val dl = Updates.downloading.value
                Text(
                    if (dl == null) tr("Nova versão disponível: %s", r.version) else tr("Baixando a versão %s… %d%%", r.version, (dl * 100).toInt()),
                    Modifier.weight(1f), fontSize = 14.sp,
                )
                if (dl == null) Text(tr("Atualizar"), color = Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                IconButton(onClick = { Updates.available.value = null }, Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Close, tr("Agora não"), Modifier.size(18.dp), tint = Muted)
                }
            }
        }
        if (filtering) {
            SearchField(filter, tr("Filtrar biblioteca"), { filter = it }, Modifier.padding(horizontal = 24.dp).padding(bottom = 12.dp))
        }
        val lastPlayed = remember(Playback.currentId) { Prefs.last(ctx) }
        val contId = Playback.currentId ?: lastPlayed?.first
        val contSong = songs.firstOrNull { it.id == contId && it.status == "done" }
        // The card and the filters scroll away with the list, so the songs get the whole screen.
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 170.dp)) {
            item(key = "head") {
                Column {
                    if (contSong != null && !filtering) {
                        ContinueCard(contSong, if (Playback.currentId == null) lastPlayed?.second ?: 0 else 0)
                }
                // Where the songs are, and the order
                val onPhone = songs.count { !it.onPcOnly }
                val onPcOnly = songs.size - onPhone
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, top = 4.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PlaceChip(tr("Todas %d", songs.size), where == 0) { where = 0 }
                    if (onPcOnly > 0) {
                        PlaceChip(tr("No celular %d", onPhone), where == 1) { where = 1 }
                        PlaceChip(tr("Só no PC %d", onPcOnly), where == 2) { where = 2 }
                    }
                    Spacer(Modifier.weight(1f))
                    Row(
                        Modifier.clip(RoundedCornerShape(8.dp)).clickable { byName = !byName }.padding(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.ArrowDownward, null, Modifier.size(16.dp), tint = Muted)
                        Spacer(Modifier.width(4.dp))
                        Text(if (byName) tr("Nome") else tr("Data"), fontSize = 13.sp, color = Muted)
                    }
                }
                }
            }
            if (songs.isEmpty()) item(key = "empty") {
                Text(
                    tr("Nenhuma música ainda.\nBusque no YouTube ou adicione um arquivo para separar em vocais, bateria, baixo e guitarra."),
                    Modifier.padding(24.dp), color = Muted, fontSize = 16.sp,
                )
            }
            items(shown, key = { it.id }) { song ->
                val prog = progress[song.id]
                val busy = song.status != "done" && song.status != "error" && song.status != "remote"
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp)
                        .clickable(enabled = song.status == "done" || song.status == "remote") {
                            if (song.status == "remote") SeparationService.download(ctx, song.id) else onOpen(song.id)
                        }
                        .drawBehind { drawLine(Hairline, Offset(68.dp.toPx(), size.height), Offset(size.width, size.height), 1f) }
                        .padding(top = 9.dp, bottom = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Cover(coverPath(ctx, song.id), Modifier.size(52.dp), corner = 8.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            song.title, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = if (song.id == currentId) Accent else Color.White,
                        )
                        val sub = when (song.status) {
                            "done" -> listOf(song.artist.ifEmpty { tr("Arquivo do aparelho") }, fmtSec(song.durationMs / 1000)).joinToString(" · ")
                            "error" -> tr("Erro: %s", song.error ?: tr("desconhecido"))
                            "remote" -> tr("No computador · %d faixas · %d MB · toque para baixar", song.stemIds.size, song.sizeBytes / 1_000_000)
                            "pc" -> prog?.let { tr("No PC: %s · %d%%", it.first, (it.second * 100).toInt()) } ?: tr("Na fila do computador")
                            else -> prog?.let { "${it.first} · ${(it.second * 100).toInt()}%" } ?: tr("Na fila")
                        }
                        Text(
                            sub, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = when { song.status == "error" -> Danger; busy -> Accent; else -> Muted },
                        )
                        if (busy) {
                            LinearProgressIndicator(
                                progress = { prog?.second ?: 0f },
                                modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(3.dp),
                                color = Accent, trackColor = Panel, gapSize = 0.dp, drawStopIndicator = {},
                            )
                        }
                    }
                    if (song.status == "remote") {
                        Icon(Icons.Rounded.FileDownload, tr("Baixar do computador"), Modifier.padding(start = 8.dp), tint = Accent)
                    }
                    if (song.status == "done") {
                        Row(Modifier.padding(start = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            rememberBpm(song.id)?.let { Tag("$it BPM") }
                            rememberKey(song.id)?.let { Tag(it.name) }
                        }
                    }
                    IconButton(onClick = { menuFor = song }, enabled = !busy && song.status != "remote") {
                        Icon(Icons.Rounded.MoreVert, tr("Opções"), tint = if (busy) Track else Muted)
                    }
                }
            }
        }
    }

    menuFor?.let { song ->
        AppSheet(song.title, onDismiss = { menuFor = null }) {
            if (song.status == "error") {
                SheetItem(Icons.Rounded.Refresh, tr("Tentar novamente")) {
                    menuFor = null
                    Library.save(ctx, song.copy(status = "queued", error = null))
                    SeparationService.enqueue(ctx, song.id)
                }
            }
            SheetItem(Icons.Rounded.LibraryMusic, tr("Adicionar à setlist")) {
                menuFor = null
                pickFor = song
            }
            SheetItem(Icons.Outlined.DeleteOutline, if (song.origin == "pc") tr("Remover do celular") else tr("Excluir da biblioteca")) {
                menuFor = null
                confirmDelete = song
            }
        }
    }
    pickFor?.let { song -> SetlistPicker(song, onDismiss = { pickFor = null }) }
    confirmDelete?.let { song ->
        AppSheet(tr("Excluir \"%s\"?", song.title), onDismiss = { confirmDelete = null }) {
            Text(
                if (song.origin == "pc") tr("As faixas baixadas saem do celular. A música continua no computador e pode ser baixada de novo.")
                else tr("A música e suas faixas separadas serão apagadas do aparelho."),
                Modifier.padding(horizontal = 28.dp, vertical = 8.dp), color = Muted, fontSize = 16.sp,
            )
            SheetItem(Icons.Outlined.DeleteOutline, tr("Excluir"), tint = Danger) {
                confirmDelete = null
                onDelete(song.id)
            }
            SheetItem(Icons.Rounded.Close, tr("Cancelar")) { confirmDelete = null }
        }
    }
}

@Composable
fun BigButton(label: String, modifier: Modifier, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Row(
        modifier.height(54.dp).clip(RoundedCornerShape(16.dp)).background(CardBg).clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Spacer(Modifier.width(14.dp))
        Text(label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
    }
}

// ---------------------------------------------------------------- Add

@Composable
private fun AddScreen(onClose: () -> Unit, onYouTube: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    BackHandler(onBack = onClose)
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                val song = withContext(Dispatchers.IO) { Library.import(ctx, uri) }
                SeparationService.enqueue(ctx, song.id)
                onClose()
            }.onFailure { Log.error("Falha ao importar", it); Toast.makeText(ctx, tr("Falha ao importar: %s", it.message), Toast.LENGTH_LONG).show() }
        }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, top = 20.dp, bottom = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, tr("Fechar"), Modifier.size(28.dp), tint = Color.White)
            }
            Text(tr("Adicione uma música"), Modifier.padding(start = 6.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        SourceCard(
            tr("Arquivos do aparelho"), tr("Músicas do app Arquivos, Google Drive e outros."),
            Color(0xFF2B6DE0), Icons.Rounded.Folder, Color.White,
        ) {
            if (Build.VERSION.SDK_INT >= 33) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            picker.launch(arrayOf("audio/*", "video/*"))
        }
        SourceCard(
            "YouTube", tr("Busque uma música, baixe o áudio e separe as faixas."),
            Danger, Icons.Rounded.PlayArrow, Color.White, onYouTube,
        )
        Text(
            tr("Formatos compatíveis") + ": MP3, WAV, FLAC, M4A, OGG, MP4",
            Modifier.padding(horizontal = 24.dp, vertical = 20.dp), fontSize = 13.sp, color = Muted,
        )
    }
}

@Composable
private fun SourceCard(title: String, text: String, tile: Color, icon: ImageVector, iconTint: Color, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp)
            .hairline().padding(vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(tile), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(28.dp), tint = iconTint)
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text(text, fontSize = 13.sp, color = Muted, lineHeight = 18.sp)
        }
        Icon(Icons.Rounded.KeyboardArrowRight, null, tint = Muted)
    }
}

// ---------------------------------------------------------------- Player

@Composable
private fun PlayerScreen(songId: String, engine: PlayerEngine, onCollapse: () -> Unit, onDelete: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val song = Library.get(songId)
    val dir = remember(songId) { Library.dir(ctx, songId) }
    BackHandler(onBack = onCollapse)

    var position by remember { mutableLongStateOf(engine.position) }
    var playing by remember { mutableStateOf(engine.playing) }
    var dragging by remember { mutableStateOf<Float?>(null) }
    var tick by remember { mutableIntStateOf(0) } // forces recomposition after engine edits
    var sheet by remember { mutableStateOf("") } // options | export | speed | pitch | loop | delete
    var exportChoice by remember { mutableIntStateOf(-1) }
    var exporting by remember { mutableStateOf(false) }
    var stemMenu by remember { mutableIntStateOf(-1) }

    var counting by remember(engine) { mutableIntStateOf(0) }
    val stems = engine.params.stems
    val nStems = stems.size
    var levels by remember(engine) { mutableStateOf(FloatArray(nStems)) }
    LaunchedEffect(engine) {
        while (true) {
            position = engine.position
            playing = engine.playing
            val now = engine.levels
            val old = levels
            levels = FloatArray(nStems) { maxOf(now[it], old[it] * 0.82f) } // fast attack, slow release
            counting = engine.countBeat
            delay(50)
        }
    }
    var analyzing by remember(engine) { mutableStateOf(engine.grid == null) }
    LaunchedEffect(engine) {
        if (engine.grid == null) {
            val g = withContext(Dispatchers.Default) { Beats.load(dir) ?: runCatching { Beats.analyze(dir) }.getOrNull() }
            engine.setGrid(g)
            analyzing = false
            tick++
        }
    }

    // Key of the song, detected once and kept beside it; shown transposed as the key changes.
    var key by remember(engine) { mutableStateOf<MusicKey?>(null) }
    LaunchedEffect(engine) {
        key = withContext(Dispatchers.Default) { Keys.load(dir) ?: runCatching { Keys.analyze(dir) }.getOrNull() }
    }

    tick // read so edits to the plain engine fields below are picked up
    Playback.revision // and settings replaced by a sync with the PC
    val p = engine.params
    val total = engine.totalFrames.coerceAtLeast(1)
    val effective = p.effectiveGains()
    fun sec(frames: Long) = frames / SAMPLE_RATE
    fun changed() = p.speed != 1f || p.semitones != 0 || engine.loopA >= 0 || engine.metroOn || engine.countIn != 0 ||
        stems.indices.any { p.gains[it] != 1f || p.isMuted(it) || p.solo[it] }

    Column(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0C1015), Color(0xFF242930))))
            .statusBarsPadding().navigationBarsPadding(),
    ) {
        // Header
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onCollapse) {
                Icon(Icons.Rounded.KeyboardArrowDown, tr("Minimizar"), Modifier.size(32.dp), tint = Color.White)
            }
            Spacer(Modifier.width(6.dp))
            Cover(coverPath(ctx, songId), Modifier.size(54.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(song?.title ?: "", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(
                        song?.artist?.ifEmpty { null },
                        engine.grid?.let { "%.0f BPM".format(it.bpm) },
                        Playback.queue.indexOf(songId).takeIf { it >= 0 && Playback.queue.size > 1 }
                            ?.let { tr("%d de %d", it + 1, Playback.queue.size) },
                    ).joinToString(" · ").ifEmpty { "Ensaia" },
                    fontSize = 15.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = { sheet = "options" }) { Icon(Icons.Rounded.MoreVert, tr("Opções"), tint = Color.White) }
        }

        // Studio: a bar ruler, then one lane per stem with its waveform, as on the PC.
        val peaks = rememberPeaks(dir, stems)
        val shown = dragging?.let { (it * total).toLong() } ?: position
        val progress = shown.toFloat() / total
        val loopStart = if (engine.loopA >= 0) engine.loopA.toFloat() / total else -1f
        val loopEnd = if (engine.loopB >= 0) engine.loopB.toFloat() / total else -1f
        val seek = Modifier.seekGesture(
            onChange = { dragging = it },
            onFinish = {
                dragging?.let { engine.seek((it * total).toLong()) }
                dragging = null
            },
        )
        // With few stems (4 on the phone) the lanes keep the height they have with 7, centred, instead of stretching.
        Column(Modifier.fillMaxWidth().weight(1f).padding(start = 10.dp, end = 10.dp, top = 12.dp), verticalArrangement = Arrangement.Center) {
            Row(Modifier.fillMaxWidth().height(22.dp), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(LANE_HEAD))
                TimeRuler(total, progress, loopStart, loopEnd, Modifier.weight(1f).fillMaxHeight().then(seek))
            }
            Spacer(Modifier.height(4.dp))
            Column(Modifier.fillMaxWidth().weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (i in stems.indices) {
                    val id = stems[i]
                    val label = stemLabel(id, stems)
                    val silent = effective[i] == 0f
                    val color = stemColor(id, stems)
                    val tint = if (silent) Color(0xFF6B7078) else color
                    Row(Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 76.dp).clip(RoundedCornerShape(10.dp)).background(LaneBg)) {
                        Column(
                            Modifier.width(LANE_HEAD).fillMaxHeight().padding(start = 8.dp, end = 6.dp),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.weight(1f)) {
                                    Row(
                                        Modifier.clip(RoundedCornerShape(6.dp)).clickable { stemMenu = i }
                                            .padding(vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                                            val m = Modifier.size(18.dp)
                                            when (id) {
                                                "vocals" -> Icon(Icons.Outlined.Mic, label, m, tint = tint)
                                                "backing" -> Icon(Icons.Rounded.RecordVoiceOver, label, m, tint = tint)
                                                "piano" -> Icon(Icons.Rounded.Piano, label, m, tint = tint)
                                                "drums" -> DrumIcon(tint, m)
                                                "bass" -> BassIcon(tint, m, hole = LaneBg)
                                                "other" -> if ("guitar" in stems) Icon(Icons.Rounded.Tune, label, m, tint = tint) else GuitarIcon(tint, m, hole = LaneBg)
                                                else -> GuitarIcon(tint, m, hole = LaneBg)
                                            }
                                        }
                                        Spacer(Modifier.width(5.dp))
                                        Text(label, fontSize = 13.sp, color = if (silent) Color(0xFF6B7078) else Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    DropdownMenu(expanded = stemMenu == i, onDismissRequest = { stemMenu = -1 }, containerColor = Color(0xFF34373C)) {
                                        DropdownMenuItem(text = { Text(label, color = Muted) }, onClick = {}, enabled = false)
                                        DropdownMenuItem(
                                            text = { Text(tr("Exportar"), fontSize = 17.sp) },
                                            trailingIcon = { Icon(Icons.Rounded.FileDownload, null) },
                                            onClick = { stemMenu = -1; exportChoice = i; sheet = "export" },
                                        )
                                    }
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ThinSlider(
                                    value = if (p.isMuted(i)) 0f else p.gains[i] / MAX_GAIN,
                                    onChange = { p.gains[i] = it * MAX_GAIN; p.setMuted(i, false); tick++ },
                                    modifier = Modifier.weight(1f).height(26.dp),
                                    dim = silent, thumb = 7.dp, fill = color,
                                )
                                Spacer(Modifier.width(4.dp))
                                MixChip("M", p.isMuted(i), Danger) { p.setMuted(i, !p.isMuted(i)); tick++ }
                                Spacer(Modifier.width(4.dp))
                                MixChip("S", p.solo[i], color) { p.solo[i] = !p.solo[i]; tick++ }
                            }
                        }
                        LaneWave(
                            peaks.getOrNull(i), color, progress,
                            scale = kotlin.math.sqrt((effective[i] / MAX_GAIN).coerceIn(0f, 1f)) * 1.15f,
                            silent = silent, level = levels[i], loopStart = loopStart, loopEnd = loopEnd,
                            modifier = Modifier.weight(1f).fillMaxHeight().then(seek),
                        )
                    }
                }
            }
        }

        if (exporting) {
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp).height(3.dp), color = Accent, trackColor = Track)
        }

        // Time
        Row(
            Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(fmtSec(sec(shown)), Modifier.weight(1f), fontSize = 14.sp, color = Muted)
            Text(fmtSec(sec(total)), Modifier.weight(1f), fontSize = 14.sp, color = Muted, textAlign = TextAlign.End)
        }

        // Transport: like any music player, with previous and next song
        val hasNext = Playback.neighbor(1) != null
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { sheet = "loop" }, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Rounded.Repeat, tr("Repetir trecho"), Modifier.size(28.dp), tint = if (engine.loopA >= 0) Accent else Color.White)
            }
            IconButton(onClick = { Playback.skipPrev() }, modifier = Modifier.size(64.dp)) {
                Icon(Icons.Rounded.SkipPrevious, tr("Anterior"), Modifier.size(42.dp), tint = Color.White)
            }
            Box(
                Modifier.size(72.dp).clip(RoundedCornerShape(22.dp)).background(Accent)
                    .clickable { if (engine.playing) engine.pause() else engine.play() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, tr("Tocar"), Modifier.size(46.dp), tint = Color(0xFF04342C))
            }
            IconButton(onClick = { Playback.skipNext() }, enabled = hasNext, modifier = Modifier.size(64.dp)) {
                Icon(Icons.Rounded.SkipNext, tr("Próxima"), Modifier.size(42.dp), tint = if (hasNext) Color.White else Track)
            }
            IconButton(
                onClick = { if (engine.grid != null) { engine.metroOn = !engine.metroOn; tick++ } else sheet = "speed" },
                modifier = Modifier.size(56.dp),
            ) { MetronomeIcon(if (engine.metroOn) Accent else Color.White) }
        }

        // Song settings, one tap away
        Row(
            Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val bpmNow = engine.grid?.let { Math.round(it.bpm * p.speed) }
            val keyLabel = key?.shifted(p.semitones)?.name?.let { k -> if (p.semitones != 0) "$k ${semis(p.semitones)}" else k }
            StudioChip(keyLabel ?: (tr("Tom") + " " + semis(p.semitones)), p.semitones != 0, Modifier.weight(1f)) { sheet = "pitch" }
            StudioChip(bpmNow?.let { "$it BPM" } ?: "%d%%".format(Math.round(p.speed * 100)), p.speed != 1f || engine.metroOn, Modifier.weight(1f)) { sheet = "speed" }
            StudioChip(tr("Exportar"), false, Modifier.weight(1f)) { exportChoice = -1; sheet = "export" }
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Panel).clickable(enabled = changed()) {
                    resetAll(engine); tick++
                },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Rounded.RestartAlt, tr("Voltar ao original"), Modifier.size(24.dp), tint = if (changed()) Color.White else Muted) }
        }
    }

    if (counting > 0) {
        androidx.compose.ui.window.Popup(alignment = Alignment.Center) {
            Box(
                Modifier.size(190.dp).clip(CircleShape).background(Color(0xF0131519)).border(3.dp, Accent, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Text("$counting", fontSize = 104.sp, fontWeight = FontWeight.Bold, color = Color.White) }
        }
    }

    // ---- Sheets
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/wav")) { uri ->
        val req = pendingExport
        pendingExport = null
        if (uri != null && req != null) {
            exporting = true
            scope.launch {
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        val tmp = File(ctx.cacheDir, "export.wav")
                        exportWav(dir, engine.params, req.first, req.second, tmp)
                        ctx.contentResolver.openOutputStream(uri)!!.use { out -> tmp.inputStream().use { it.copyTo(out) } }
                        tmp.delete()
                    }
                }
                exporting = false
                Toast.makeText(
                    ctx,
                    if (result.isSuccess) tr("Exportado") else tr("Falha ao exportar: %s", result.exceptionOrNull()?.message),
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    when (sheet) {
        "options" -> AppSheet(tr("Opções da música"), onDismiss = { sheet = "" }) {
            SheetItem(Icons.Rounded.RestartAlt, tr("Voltar ao original")) { resetAll(engine); tick++; sheet = "" }
            SheetItem(Icons.Rounded.FileDownload, tr("Exportar")) { exportChoice = -1; sheet = "export" }
            SheetItem(Icons.Rounded.Speed, tr("Metrônomo e velocidade"), trailing = if (engine.metroOn) "ON" else "OFF") { sheet = "speed" }
            SheetItem(Icons.Rounded.Tag, tr("Tom da Música"), trailing = semis(p.semitones)) { sheet = "pitch" }
            SheetItem(Icons.Rounded.Repeat, tr("Repetir trecho"), trailing = if (engine.loopA >= 0) "ON" else "OFF") { sheet = "loop" }
            SheetItem(Icons.Outlined.DeleteOutline, tr("Excluir da biblioteca")) { sheet = "delete" }
        }
        "delete" -> AppSheet(tr("Excluir \"%s\"?", song?.title ?: ""), onDismiss = { sheet = "" }) {
            SheetItem(Icons.Outlined.DeleteOutline, tr("Excluir"), tint = Danger) { sheet = ""; onDelete() }
            SheetItem(Icons.Rounded.Close, tr("Cancelar")) { sheet = "" }
        }
        "speed" -> {
            val g = engine.grid
            val bpmNow = g?.let { Math.round(it.bpm * p.speed) }
            StepperSheet(
                tr("Metrônomo Inteligente"), bpmNow?.toString() ?: "%.2fx".format(p.speed),
                caption = bpmNow?.let { tempoName(it) } ?: tr("Velocidade"),
                changed = p.speed != 1f,
                onMinus = {
                    if (g != null && bpmNow != null) setSpeedRaw(engine, (bpmNow - 1) / g.bpm) else setSpeed(engine, p.speed - 0.05f)
                    tick++
                },
                onPlus = {
                    if (g != null && bpmNow != null) setSpeedRaw(engine, (bpmNow + 1) / g.bpm) else setSpeed(engine, p.speed + 0.05f)
                    tick++
                },
                onReset = { setSpeedRaw(engine, 1f); tick++ },
                onDismiss = { sheet = "" },
            ) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 28.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        when {
                            g != null -> tr("Clique nas batidas · %.0f BPM detectado", g.bpm)
                            analyzing -> tr("Analisando batidas…")
                            else -> tr("Não foi possível detectar as batidas")
                        },
                        Modifier.weight(1f), fontSize = 15.sp, color = Muted,
                    )
                    Switch(
                        checked = engine.metroOn, enabled = g != null,
                        onCheckedChange = { engine.metroOn = it; tick++ },
                        colors = SwitchDefaults.colors(checkedTrackColor = Accent, checkedThumbColor = Color.White),
                    )
                }
                Row(Modifier.fillMaxWidth().padding(start = 28.dp, end = 18.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Volume"), fontSize = 16.sp, color = Muted)
                    Spacer(Modifier.width(12.dp))
                    ThinSlider(engine.metroGain, { engine.metroGain = it; tick++ }, Modifier.weight(1f), dim = !engine.metroOn)
                }
                Text(tr("Subdivisão"), Modifier.padding(start = 28.dp, top = 6.dp, bottom = 8.dp), fontSize = 16.sp, color = Muted)
                Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for ((label, v) in listOf("0.5x" to 0.5f, "1x" to 1f, "2x" to 2f)) {
                        LoopButton(label, engine.metroSub == v, Modifier.weight(1f)) { engine.setSub(v); tick++ }
                    }
                }
                Text(
                    if (g != null) tr("Contagem antes de tocar (batidas)") else tr("Contagem antes de tocar: precisa das batidas detectadas"),
                    Modifier.padding(start = 28.dp, top = 14.dp, bottom = 8.dp), fontSize = 16.sp, color = Muted,
                )
                Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for ((label, v) in listOf(tr("Não") to 0, "4" to 1, "8" to 2)) {
                        LoopButton(label, engine.countIn == v, Modifier.weight(1f)) { engine.countIn = v; tick++ }
                    }
                }
                Box(Modifier.padding(horizontal = 24.dp).padding(top = 18.dp).fillMaxWidth().height(1.dp).background(Track))
            }
        }
        "pitch" -> StepperSheet(
            tr("Tom da Música"), key?.shifted(p.semitones)?.name ?: semis(p.semitones),
            caption = when {
                key != null && p.semitones != 0 -> tr("%s semitons · original %s", semis(p.semitones), key!!.name)
                p.semitones == 0 -> "Original"
                else -> tr("semitons")
            },
            changed = p.semitones != 0,
            onMinus = { if (p.semitones > -12) { p.semitones--; engine.paramsChanged(); tick++ } },
            onPlus = { if (p.semitones < 12) { p.semitones++; engine.paramsChanged(); tick++ } },
            onReset = { p.semitones = 0; engine.paramsChanged(); tick++ },
            onDismiss = { sheet = "" },
        )
        "loop" -> AppSheet(tr("Repetir trecho"), onDismiss = { sheet = "" }) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                LoopButton(if (engine.loopA >= 0) "A  ${fmtSec(sec(engine.loopA))}" else tr("Marcar A"), engine.loopA >= 0, Modifier.weight(1f)) {
                    engine.loopA = engine.position
                    if (engine.loopB <= engine.loopA) engine.loopB = -1
                    tick++
                }
                LoopButton(if (engine.loopB >= 0) "B  ${fmtSec(sec(engine.loopB))}" else tr("Marcar B"), engine.loopB >= 0, Modifier.weight(1f)) {
                    if (engine.loopA >= 0 && engine.position > engine.loopA) { engine.loopB = engine.position; tick++ }
                }
            }
            Text(
                tr("Toque em A no início e em B no fim do trecho enquanto a música toca."),
                Modifier.padding(horizontal = 28.dp), color = Muted, fontSize = 15.sp,
            )
            SheetItem(Icons.Rounded.Close, tr("Limpar repetição"), tint = if (engine.loopA >= 0) Color.White else Muted) {
                engine.loopA = -1; engine.loopB = -1; tick++
            }
        }
        "export" -> {
            var withFx by remember { mutableStateOf(true) }
            AppSheet(tr("Exportar"), onDismiss = { sheet = "" }) {
                (listOf(tr("Mixagem atual")) + stems.map { stemLabel(it, stems) }).forEachIndexed { idx, label ->
                    val v = idx - 1
                    Row(
                        Modifier.fillMaxWidth().clickable { exportChoice = v }.padding(horizontal = 28.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(label, Modifier.weight(1f), fontSize = 16.sp)
                        if (exportChoice == v) Icon(Icons.Rounded.Check, null, tint = Accent)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Aplicar tom e velocidade"), Modifier.weight(1f), fontSize = 15.sp, color = Muted)
                    Switch(
                        checked = withFx, onCheckedChange = { withFx = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = Accent, checkedThumbColor = Color.White),
                    )
                }
                Box(
                    Modifier.padding(horizontal = 24.dp, vertical = 12.dp).fillMaxWidth().height(56.dp)
                        .clip(RoundedCornerShape(28.dp)).background(Color.White).clickable(enabled = !exporting) {
                            sheet = ""
                            pendingExport = exportChoice to withFx
                            val suffix = if (exportChoice < 0) "mix" else stemLabel(stems[exportChoice], stems).lowercase()
                            saver.launch("${song?.title ?: tr("musica")} - $suffix.wav")
                        },
                    contentAlignment = Alignment.Center,
                ) { Text(tr("Salvar WAV"), color = Color.Black, fontSize = 18.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

/** Survives the document picker round trip, which may recreate the composition. */
private var pendingExport: Pair<Int, Boolean>? = null

private fun tempoName(bpm: Int) = when {
    bpm < 60 -> "Largo"
    bpm < 76 -> "Adagio"
    bpm < 108 -> "Andante"
    bpm < 120 -> "Moderato"
    bpm < 156 -> "Allegro"
    bpm < 176 -> "Vivace"
    else -> "Presto"
}

private fun setSpeedRaw(engine: PlayerEngine, v: Float) {
    engine.params.speed = v.coerceIn(0.5f, 1.5f)
    engine.paramsChanged()
}

private fun semis(n: Int) = if (n > 0) "+$n" else "$n"

private fun setSpeed(engine: PlayerEngine, v: Float) {
    engine.params.speed = (Math.round(v.coerceIn(0.5f, 1.5f) * 20) / 20f)
    engine.paramsChanged()
}

private fun resetAll(engine: PlayerEngine) {
    val p = engine.params
    for (i in p.stems.indices) {
        p.gains[i] = 1f
        p.setMuted(i, false)
        p.solo[i] = false
    }
    p.speed = 1f
    p.semitones = 0
    engine.loopA = -1
    engine.loopB = -1
    engine.metroOn = false
    engine.countIn = 0
    engine.paramsChanged()
}

/** Mute / solo toggle beside each stem slider. */
@Composable
private fun MixChip(label: String, on: Boolean, color: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(26.dp).clip(RoundedCornerShape(7.dp))
            .background(if (on) color else Color.White.copy(alpha = 0.09f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (on) Color.Black else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun LoopButton(label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(60.dp).clip(RoundedCornerShape(30.dp)).background(if (on) Color.White else Color(0xFF34373C))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (on) Color.Black else Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium) }
}

/** Shows the pairing code while the PC asks the user to allow this phone. */
@Composable
private fun PairSheet() {
    val state by Sync.pairing.collectAsState()
    val (code, status) = state ?: return
    AppSheet(tr("Conectar ao computador"), onDismiss = { Sync.pairing.value = null }) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            when (status) {
                "waiting" -> {
                    Text(tr("No computador, confira se aparece o mesmo código e toque em Permitir."), color = Muted, fontSize = 16.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    Spacer(Modifier.height(18.dp))
                    Text(code.toCharArray().joinToString("  "), fontSize = 44.sp, fontWeight = FontWeight.Bold, color = Accent)
                    Spacer(Modifier.height(18.dp))
                    CircularProgressIndicator(Modifier.size(28.dp), color = Accent, strokeWidth = 3.dp)
                }
                "approved" -> Text(tr("Pronto! Este celular agora sincroniza com o computador."), fontSize = 17.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                "refused" -> Text(tr("O computador recusou a conexão."), fontSize = 17.sp, color = Danger)
                "expired" -> Text(tr("O tempo acabou. Toque no nome do computador para tentar de novo."), fontSize = 17.sp, color = Muted,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                else -> Text(tr("Não foi possível falar com o computador."), fontSize = 17.sp, color = Danger)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

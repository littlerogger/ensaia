package app.stemlab

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import java.awt.datatransfer.DataFlavor
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTarget
import java.awt.dnd.DropTargetAdapter
import java.awt.dnd.DropTargetDragEvent
import java.awt.dnd.DropTargetDropEvent
import java.awt.dnd.DropTargetEvent
import java.io.File
import kotlin.concurrent.thread
import kotlin.math.roundToInt

enum class Screen(private val pt: String, val icon: ImageVector) {
    Player(tk("Tocando"), Icons.Rounded.Tune),
    Library(tk("Biblioteca"), Icons.Rounded.LibraryMusic),
    Setlists(tk("Setlists"), Icons.Rounded.QueueMusic),
    Queue(tk("Fila"), Icons.Rounded.Download),
    Search(tk("Buscar"), Icons.Rounded.Search),
    Settings(tk("Configurações"), Icons.Rounded.Settings);

    val label: String get() = tr(pt)
}

/** Navigation shared by the screens. */
object Nav {
    private var current by mutableStateOf(Screen.Library)
    /** The screen shown before the current one, where the player's back button goes. */
    var previous = Screen.Library
        private set
    var screen: Screen
        get() = current
        set(value) { if (value != current) { previous = current; current = value } }

    /** Back to the screen shown before the current one. */
    fun back() { screen = if (previous == current) Screen.Library else previous }
    var setlistId by mutableStateOf<String?>(null)
    var album by mutableStateOf<YouTube.Album?>(null)
    /** Full-screen stage view. */
    var stage by mutableStateOf(false)
    /** Export dialog of the open song. */
    var export by mutableStateOf(false)
}

/** Lets a second launch (Start menu, desktop shortcut) bring the running app to the front instead. */
private object SingleInstance {
    private const val PORT = 8756
    var onShow: () -> Unit = {}

    /** Returns false when another Ensaia is already running (and was asked to show itself). */
    fun claim(): Boolean {
        val server = try {
            java.net.ServerSocket(PORT, 4, java.net.InetAddress.getLoopbackAddress())
        } catch (_: Exception) {
            runCatching { java.net.Socket(java.net.InetAddress.getLoopbackAddress(), PORT).use { it.getOutputStream().write("show".toByteArray()) } }
            return false
        }
        kotlin.concurrent.thread(name = "single-instance", isDaemon = true) {
            while (true) runCatching { server.accept().use { onShow() } }
        }
        return true
    }
}

fun main(args: Array<String>) {
    if (!SingleInstance.claim()) return
    Log.install()
    // Started with Windows: stay as an icon by the clock, the server and the queue keep working.
    val startHidden = "--minimized" in args
    Updates.check()
    Library.load()
    Setlists.load()
    Devices.load()
    Worker.start()
    SyncServer.start()
    application {
        val state = rememberWindowState(size = DpSize(1440.dp, 900.dp), position = WindowPosition(Alignment.Center))
        var visible by remember { mutableStateOf(!startHidden) }
        val trayState = androidx.compose.ui.window.rememberTrayState()
        var toldAboutTray by remember { mutableStateOf(false) }
        SingleInstance.onShow = { visible = true; java.awt.EventQueue.invokeLater { state.isMinimized = false } }
        PairPrompt.onShow = {
            val wasHidden = !visible
            visible = true
            java.awt.EventQueue.invokeLater { state.isMinimized = false }
            if (wasHidden) trayState.sendNotification(
                androidx.compose.ui.window.Notification(tr("Um celular quer se conectar"), tr("Abra o Ensaia para permitir ou recusar.")),
            )
        }
        fun quit() { Playback.save(); exitApplication() }

        Tray(
            icon = androidx.compose.ui.res.painterResource("tray.png"),
            state = trayState,
            tooltip = "Ensaia",
            onAction = { visible = true; state.isMinimized = false },
            menu = {
                Item(tr("Abrir Ensaia"), onClick = { visible = true; state.isMinimized = false })
                Separator()
                Item(tr("Sair"), onClick = ::quit)
            },
        )
        Window(
            onCloseRequest = {
                // Closing only hides the window: the phone sync and the separation queue keep running.
                Playback.save()
                visible = false
                if (!toldAboutTray) {
                    toldAboutTray = true
                    trayState.sendNotification(
                        androidx.compose.ui.window.Notification(
                            tr("O Ensaia continua aberto"),
                            tr("Ele fica perto do relógio para o celular sincronizar. Para fechar de vez, use \"Sair\" no ícone."),
                        ),
                    )
                }
            },
            visible = visible,
            state = state,
            title = "Ensaia",
            icon = androidx.compose.ui.res.painterResource("icon.png"),
            onPreviewKeyEvent = { handleKey(it) },
        ) {
            window.minimumSize = java.awt.Dimension(1100, 680)
            var preStagePlacement by remember { mutableStateOf(WindowPlacement.Floating) }
            var draggingFiles by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                DarkTitleBar.apply(window)
                DropTarget(window, DnDConstants.ACTION_COPY, object : DropTargetAdapter() {
                    private fun canAccept(dtde: DropTargetDragEvent) =
                        runCatching { dtde.isDataFlavorSupported(DataFlavor.javaFileListFlavor) }.getOrDefault(false)

                    override fun dragEnter(dtde: DropTargetDragEvent) {
                        if (canAccept(dtde)) { dtde.acceptDrag(DnDConstants.ACTION_COPY); draggingFiles = true }
                        else dtde.rejectDrag()
                    }

                    override fun dragOver(dtde: DropTargetDragEvent) {
                        if (canAccept(dtde)) dtde.acceptDrag(DnDConstants.ACTION_COPY) else dtde.rejectDrag()
                    }

                    override fun dragExit(dte: DropTargetEvent) { draggingFiles = false }

                    override fun drop(dtde: DropTargetDropEvent) {
                        draggingFiles = false
                        val files = runCatching {
                            if (!dtde.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) return@runCatching emptyList()
                            dtde.acceptDrop(DnDConstants.ACTION_COPY)
                            val raw = (dtde.transferable.getTransferData(DataFlavor.javaFileListFlavor) as? List<*>)
                                ?.filterIsInstance<File>() ?: emptyList()
                            raw.flatMap { f -> if (f.isDirectory) (f.listFiles()?.toList() ?: emptyList()) else listOf(f) }
                                .filter { isAudioFile(it) }
                        }.getOrDefault(emptyList())
                        dtde.dropComplete(files.isNotEmpty())
                        if (files.isNotEmpty()) {
                            thread(name = "drop-import", isDaemon = true) {
                                files.forEach { Worker.enqueue(Library.import(it).id) }
                            }
                            Nav.screen = Screen.Queue
                        }
                    }
                }, true)
            }
            LaunchedEffect(visible) { if (visible) { window.toFront(); DarkTitleBar.apply(window) } }
            // Stage mode takes the whole screen; leaving it restores the previous placement (Floating or Maximized).
            LaunchedEffect(Nav.stage) {
                if (Nav.stage) {
                    if (state.placement != WindowPlacement.Fullscreen) preStagePlacement = state.placement
                    state.placement = WindowPlacement.Fullscreen
                } else if (state.placement == WindowPlacement.Fullscreen) {
                    state.placement = preStagePlacement
                }
            }
            MaterialTheme(colorScheme = darkColorScheme(primary = Accent, background = Bg, surface = Surface)) {
                androidx.compose.material3.Surface(color = Bg, contentColor = Color.White) { App(draggingFiles) }
            }
        }
    }
}

/** Global shortcuts. Ignored while typing in a text field is handled by the fields themselves. */
private fun handleKey(e: androidx.compose.ui.input.key.KeyEvent): Boolean {
    if (e.type != KeyEventType.KeyDown) return false
    if (FocusState.typing) return false
    if (e.key == Key.Escape && Nav.stage) { Nav.stage = false; return true }
    if (e.key == Key.P && !e.isCtrlPressed) { Nav.stage = !Nav.stage; return true }
    val eng = Playback.engine ?: return false
    if (e.key == Key.E && e.isCtrlPressed) { Nav.export = true; return true }
    if (Nav.stage && (e.key == Key.DirectionLeft || e.key == Key.DirectionRight)) {
        Playback.skip(e.key == Key.DirectionRight); return true
    }
    when (e.key) {
        Key.PageDown -> { Playback.skip(true); return true }
        Key.PageUp -> { Playback.skip(false); return true }
        Key.L -> {
            if (eng.loopA in 0 until eng.loopB) { eng.loopA = -1; eng.loopB = -1 } else {
                val g = eng.grid?.beats
                val p = eng.position
                if (g != null && g.size > 16) {
                    val i = (g.binarySearch(p).let { if (it < 0) -it - 2 else it }.coerceAtLeast(0) / 4) * 4
                    eng.loopA = g[i]; eng.loopB = g[minOf(i + 16, g.size - 1)]
                } else { eng.loopA = p; eng.loopB = minOf(eng.totalFrames, p + SAMPLE_RATE * 10L) }
            }
            Playback.revision++; Playback.save(); return true
        }
        Key.DirectionUp -> { eng.params.master = (eng.params.master + 0.05f).coerceAtMost(1.5f); Playback.revision++; return true }
        Key.DirectionDown -> { eng.params.master = (eng.params.master - 0.05f).coerceAtLeast(0f); Playback.revision++; return true }
        Key.Spacebar -> { eng.toggle(); return true }
        Key.DirectionLeft -> { eng.seek(eng.position - SAMPLE_RATE * 5L); return true }
        Key.DirectionRight -> { eng.seek(eng.position + SAMPLE_RATE * 5L); return true }
        Key.Home -> { eng.seek(0); return true }
        Key.M -> if (!e.isCtrlPressed) { eng.metroOn = !eng.metroOn; Playback.revision++; return true }
        Key.Zero -> if (!e.isCtrlPressed) {
            eng.params.muted.fill(false)
            eng.params.modeMuted.fill(false)
            eng.params.solo.fill(false)
            Playback.revision++
            Playback.save()
            return true
        }
        else -> {
            val n = listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine).indexOf(e.key)
            if (n >= 0 && n < eng.params.stems.size) {
                if (e.isShiftPressed) {
                    eng.params.solo[n] = !eng.params.solo[n]
                } else {
                    eng.params.setMuted(n, !eng.params.isMuted(n))
                }
                Playback.revision++
                Playback.save()
                return true
            }
        }
    }
    return false
}

/** Set by text fields while they have focus so shortcuts do not steal key presses. */
object FocusState { @Volatile var typing = false }

@Composable
fun App(draggingFiles: Boolean = false) {
    val loading = Playback.loading
    LaunchedEffect(Playback.engine) { if (Playback.engine != null) Nav.screen = Screen.Player }
    LaunchedEffect(Playback.engine) {
        val e = Playback.engine ?: return@LaunchedEffect
        var lastSave = System.currentTimeMillis()
        while (true) {
            withFrameNanos { }
            val p = e.position
            val pl = e.playing
            val cb = e.countBeat
            val bib = e.currentBeatInBar(p)
            if (PlaybackClock.pos != p) PlaybackClock.pos = p
            if (PlaybackClock.playing != pl) PlaybackClock.playing = pl
            if (PlaybackClock.countBeat != cb) PlaybackClock.countBeat = cb
            if (PlaybackClock.beatInBar != bib) PlaybackClock.beatInBar = bib
            if (pl || PlaybackClock.levels.any { it > 0.001f }) {
                PlaybackClock.levels = e.levels.copyOf()
            }
            if (e.ended) {
                e.ended = false
                if (Playback.nextId() != null) Playback.skip(true)
            }
            if (pl && System.currentTimeMillis() - lastSave > 5000) {
                Playback.save()
                lastSave = System.currentTimeMillis()
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            UpdateBanner()
            Row(Modifier.weight(1f).fillMaxWidth()) {
                NavRail()
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    when (Nav.screen) {
                        Screen.Player -> if (Playback.engine != null) PlayerScreen() else EmptyPlayer()
                        Screen.Library -> LibraryScreen()
                        Screen.Setlists -> SetlistsScreen()
                        Screen.Queue -> QueueScreen()
                        Screen.Search -> SearchScreen()
                        Screen.Settings -> SettingsScreen()
                    }
                }
            }
            TransportBar()
        }
        if (Nav.export) {
            val e = Playback.engine
            val s = Playback.song
            if (e != null && s != null) ExportDialog(s, e) { Nav.export = false } else Nav.export = false
        }
        if (Nav.stage) StageScreen()
        PairRequestDialog()
        if (loading != null) {
            Box(Modifier.fillMaxSize().background(Color(0x88000000)), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.clip(RoundedCornerShape(12.dp)).background(Surface).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(tr("Abrindo %s", loading.first), fontSize = 16.sp)
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { loading.second }, modifier = Modifier.width(260.dp), color = Accent, trackColor = Panel,
                    )
                }
            }
        }
        if (draggingFiles) {
            Box(Modifier.fillMaxSize().background(Color(0xB8000000)), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.clip(RoundedCornerShape(16.dp)).background(Surface)
                        .border(2.dp, Accent, RoundedCornerShape(16.dp))
                        .padding(horizontal = 42.dp, vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Rounded.UploadFile, null, Modifier.size(44.dp), tint = Accent)
                    Spacer(Modifier.height(12.dp))
                    Text(tr("Solte os arquivos de áudio aqui para separar"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun NavRail() {
    val progress by Library.progress.collectAsState()
    val songs by Library.songs.collectAsState()
    val pending = songs.count { it.status == "queued" || it.status == "processing" }
    Column(
        Modifier.width(88.dp).fillMaxHeight().background(Rail).padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource("icon.png"), "Ensaia",
            Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)),
        )
        Spacer(Modifier.height(12.dp))
        Screen.entries.forEach { s ->
            if (s == Screen.Settings) Spacer(Modifier.weight(1f))
            val selected = Nav.screen == s
            Column(
                Modifier.width(76.dp).clip(RoundedCornerShape(10.dp)).background(if (selected) Panel else Color.Transparent)
                    .clickable { Nav.screen = s; if (s == Screen.Setlists) Nav.setlistId = null; if (s == Screen.Search) Nav.album = null }
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box {
                    Icon(s.icon, s.label, Modifier.size(22.dp), tint = if (selected) Accent else Muted)
                    if (s == Screen.Queue && pending > 0) {
                        Box(
                            Modifier.align(Alignment.TopEnd).padding(start = 14.dp).size(15.dp).clip(RoundedCornerShape(8.dp)).background(Accent),
                            contentAlignment = Alignment.Center,
                        ) { Text("$pending", fontSize = 9.sp, color = Color(0xFF06343A), fontWeight = FontWeight.Bold) }
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    s.label, Modifier.wrapContentWidth(unbounded = true), fontSize = if (s.label.length > 11) 9.5.sp else 10.5.sp,
                    color = if (selected) Color.White else Muted, maxLines = 1, softWrap = false,
                )
            }
        }
        if (progress.isEmpty()) Unit
    }
}

/** Thin bar shown when GitHub has a newer version; downloads and runs the installer directly inside the app. */
@Composable
private fun UpdateBanner() {
    val release = Updates.available.value ?: return
    val dl = Updates.downloading.value
    Row(
        Modifier.fillMaxWidth().background(AccentDim).padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dl != null) {
            Text(tr("Baixando a versão %s (%d%%)...", release.version, (dl * 100).roundToInt()), Modifier.weight(1f), fontSize = 13.sp)
            LinearProgressIndicator(progress = { dl }, modifier = Modifier.width(180.dp), color = Accent, trackColor = Panel)
        } else {
            Text(tr("Nova versão do Ensaia disponível: %s", release.version), Modifier.weight(1f), fontSize = 13.sp)
            Pill(tr("Atualizar"), { Updates.install(release) }, primary = true)
            Spacer(Modifier.width(8.dp))
            Pill(tr("Agora não"), { Updates.available.value = null })
        }
    }
}

@Composable
private fun EmptyPlayer() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(tr("Nenhuma música aberta"), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Text(tr("Escolha uma música na biblioteca ou busque uma nova."), color = Muted)
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill(tr("Biblioteca"), { Nav.screen = Screen.Library }, icon = Icons.Rounded.LibraryMusic)
                Pill(tr("Buscar música"), { Nav.screen = Screen.Search }, icon = Icons.Rounded.Search, primary = true)
            }
        }
    }
}

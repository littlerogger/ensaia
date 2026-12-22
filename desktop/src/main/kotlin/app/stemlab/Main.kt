package app.stemlab

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.offset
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
    Player(tk("Tocando"), Ico.wave),
    Library(tk("Biblioteca"), Ico.library),
    Setlists(tk("Setlists"), Ico.setlist),
    Queue(tk("Fila"), Ico.download),
    Search(tk("Buscar"), Ico.search),
    Settings(tk("Ajustes"), Ico.gear);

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
    /** Song waiting for a setlist to be chosen for it. */
    var addToSetlist by mutableStateOf<String?>(null)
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
            EnsaiaTheme { App(draggingFiles) }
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
            eng.toggleLoop()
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
        Nav.addToSetlist?.let { SetlistPicker(it) { Nav.addToSetlist = null } }
        if (Nav.stage) StageScreen()
        PairRequestDialog()
        if (loading != null) Overlay {
            SectionTitle(tr("Abrindo %s", loading.first))
            Spacer(Modifier.height(16.dp))
            Bar(loading.second, Modifier.width(300.dp))
        }
        if (draggingFiles) Overlay(Accent) {
            Icon(Ico.file, null, Modifier.size(48.dp), tint = Accent)
            Spacer(Modifier.height(14.dp))
            SectionTitle(tr("Solte os arquivos de áudio aqui para separar"))
        }
    }
}

/** Message over the whole window. */
@Composable
private fun Overlay(line: Color = SelectedLine, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0xB806080A)), contentAlignment = Alignment.Center) {
        Column(
            Modifier.clip(RoundedCornerShape(20.dp)).background(Surface).border(1.5.dp, line, RoundedCornerShape(20.dp)).padding(horizontal = 40.dp, vertical = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally, content = content,
        )
    }
}

@Composable
private fun NavRail() {
    val songs by Library.songs.collectAsState()
    val pending = songs.count { it.status == "queued" || it.status == "processing" }
    Row(Modifier.fillMaxHeight()) {
        Column(
            Modifier.width(96.dp).fillMaxHeight().background(Rail).padding(vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource("icon.png"), "Ensaia", Modifier.padding(bottom = 12.dp).size(40.dp).clip(RoundedCornerShape(11.dp)),
            )
            Screen.entries.forEach { s ->
                if (s == Screen.Settings) Spacer(Modifier.weight(1f))
                NavItem(s, if (s == Screen.Queue) pending else 0)
            }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(Color(0xFF1D2228)))
    }
}

@Composable
private fun NavItem(s: Screen, badge: Int) {
    val selected = Nav.screen == s
    val src = remember { MutableInteractionSource() }
    val hovered by src.collectIsHoveredAsState()
    Column(
        Modifier.size(80.dp, 62.dp).rowSurface(hovered, selected, 12.dp).hoverable(src).clickable(src, indication = null) {
            Nav.screen = s
            if (s == Screen.Search) Nav.album = null
        },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
    ) {
        Box {
            Icon(s.icon, null, Modifier.size(22.dp), tint = if (selected) Accent else if (hovered) Ink else Muted)
            if (badge > 0) Box(
                Modifier.align(Alignment.TopEnd).offset(x = 11.dp, y = (-6).dp).height(17.dp).clip(RoundedCornerShape(9.dp)).background(Accent).padding(horizontal = 5.dp),
                contentAlignment = Alignment.Center,
            ) { Line1("$badge", size = 11.sp, color = AccentInk, weight = FontWeight.Bold) }
        }
        Line1(s.label, size = Fs.label, color = if (selected || hovered) Ink else Muted, weight = FontWeight.SemiBold)
    }
}

/** Thin bar shown when GitHub has a newer version; downloads and runs the installer directly inside the app. */
@Composable
private fun UpdateBanner() {
    val release = Updates.available.value ?: return
    val dl = Updates.downloading.value
    Row(Modifier.fillMaxWidth().background(AccentSoft).padding(horizontal = 24.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (dl != null) {
            Line1(tr("Baixando a versão %s (%d%%)...", release.version, (dl * 100).roundToInt()), Modifier.weight(1f))
            Bar(dl, Modifier.width(200.dp))
        } else {
            Line1(tr("Nova versão do Ensaia disponível: %s", release.version), Modifier.weight(1f))
            Btn(tr("Agora não"), { Updates.available.value = null }, kind = Kind.QUIET, height = 34.dp)
            Btn(tr("Atualizar"), { Updates.install(release) }, kind = Kind.PRIMARY, height = 34.dp)
        }
    }
}

@Composable
private fun EmptyPlayer() {
    EmptyState(Ico.wave, tr("Nenhuma música aberta"), tr("Escolha uma música na biblioteca ou busque uma nova.")) {
        Btn(tr("Biblioteca"), { Nav.screen = Screen.Library }, icon = Ico.library)
        Btn(tr("Buscar música"), { Nav.screen = Screen.Search }, icon = Ico.search, kind = Kind.PRIMARY)
    }
}

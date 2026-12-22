package app.stemlab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt

/** Width of the column with the track controls, and the free space after the waveforms. */
private val HEADER_W = 272.dp
private val END_PAD = 14.dp
private const val MAX_ZOOM = 16f

@Composable
fun PlayerScreen() {
    val e = Playback.engine ?: return
    val song = Playback.song ?: return
    @Suppress("UNUSED_VARIABLE") val r = Playback.revision
    val total = e.totalFrames.coerceAtLeast(1)
    val peaks = remember(song.id) { song.stems.associateWith { StemCache.loadPeaks(song.id, it) } }

    var zoom by remember(song.id) { mutableFloatStateOf(1f) }
    var viewStart by remember(song.id) { mutableFloatStateOf(0f) }
    var timelineWidthPx by remember { mutableFloatStateOf(1f) }
    val viewSpan = 1f / zoom

    fun clampStart(s: Float, z: Float): Float = s.coerceIn(0f, (1f - 1f / z).coerceAtLeast(0f))

    fun applyZoom(newZoom: Float, anchorFrac: Float = 0.5f) {
        val z = newZoom.coerceIn(1f, MAX_ZOOM)
        val anchorSongFrac = viewStart + anchorFrac.coerceIn(0f, 1f) * (1f / zoom)
        val nextStart = anchorSongFrac - anchorFrac.coerceIn(0f, 1f) * (1f / z)
        zoom = z
        viewStart = clampStart(nextStart, z)
    }

    // Keep the playhead in view while playing when zoomed in, without reading PlaybackClock during composition.
    LaunchedEffect(e, zoom) {
        if (zoom <= 1f) return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(100)
            if (e.playing) {
                val f = (e.position.toFloat() / total).coerceIn(0f, 1f)
                val span = 1f / zoom
                if (f < viewStart || f > viewStart + span * 0.92f) viewStart = clampStart(f - span * 0.1f, zoom)
            }
        }
    }

    fun touched() { Playback.revision++; Playback.save() }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            PlayerHeader(song, e, ::touched)
            HLine()

            // Timeline area: handles Ctrl+scroll zoom and horizontal pan
            val currentZoom by rememberUpdatedState(zoom)
            val currentViewStart by rememberUpdatedState(viewStart)
            val sidePx = with(LocalDensity.current) { HEADER_W.toPx() }
            val endPx = with(LocalDensity.current) { END_PAD.toPx() }
            Box(
                Modifier.weight(1f).fillMaxWidth()
                    .onSizeChanged { timelineWidthPx = (it.width - sidePx - endPx).coerceAtLeast(1f) }
                    .pointerInput(song.id) {
                        awaitPointerEventScope {
                            while (true) {
                                // Before the list of tracks, which would scroll with the same wheel.
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.type != PointerEventType.Scroll) continue
                                val change = event.changes.firstOrNull() ?: continue
                                val delta = change.scrollDelta
                                val mods = event.keyboardModifiers
                                if (mods.isCtrlPressed) {
                                    applyZoom(currentZoom * 1.25f.pow(-delta.y), ((change.position.x - sidePx) / timelineWidthPx).coerceIn(0f, 1f))
                                    change.consume()
                                } else if (currentZoom > 1f && (abs(delta.x) > 0.001f || mods.isShiftPressed)) {
                                    val step = (if (abs(delta.x) > 0.001f) delta.x else delta.y) * (1f / currentZoom) * 0.14f
                                    viewStart = clampStart(currentViewStart + step, currentZoom)
                                    change.consume()
                                }
                            }
                        }
                    },
            ) {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().height(36.dp)) {
                        Row(Modifier.width(HEADER_W).fillMaxHeight().padding(start = 16.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Line1(tr("Compassos"), Modifier.weight(1f), color = Muted, weight = FontWeight.SemiBold)
                            Btn("", { applyZoom(zoom / 1.5f) }, icon = Ico.minus, kind = Kind.QUIET, enabled = zoom > 1f, height = 28.dp, corner = 8.dp, iconSize = 15.dp, tip = tr("Afastar"))
                            Box(Modifier.width(36.dp).clickable(enabled = zoom > 1f) { zoom = 1f; viewStart = 0f }, contentAlignment = Alignment.Center) {
                                Line1(if (zoom <= 1.05f) "1x" else "${"%.1f".format(java.util.Locale.ROOT, zoom).removeSuffix(".0")}x", color = if (zoom > 1.05f) AccentText else Muted, weight = FontWeight.SemiBold)
                            }
                            Btn("", { applyZoom(zoom * 1.5f) }, icon = Ico.plus, kind = Kind.QUIET, enabled = zoom < MAX_ZOOM, height = 28.dp, corner = 8.dp, iconSize = 15.dp, tip = tr("Aproximar"))
                        }
                        Ruler(e, total, viewStart, viewSpan, Modifier.weight(1f).fillMaxHeight()) { touched() }
                        Spacer(Modifier.width(END_PAD))
                    }
                    HLine()
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                        // Every track fits the window; with too little room the list scrolls instead of squeezing the controls.
                        val metro = 72.dp
                        val lines = (song.stems.size + 1).dp
                        val rowH = ((maxHeight - metro - lines) / song.stems.size).coerceIn(64.dp, 118.dp)
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                            song.stems.forEachIndexed { i, id ->
                                val def = stemDef(id)
                                val p = e.params
                                val audible = !p.isMuted(i) && (p.solo.none { it } || p.solo[i])
                                Row(Modifier.fillMaxWidth().height(rowH)) {
                                    TrackHeader(
                                        java.io.File(Library.dir(song.id), "$id.flac"), rowH,
                                        def, p.gains[i], p.pans[i], p.isMuted(i), p.solo[i], audible,
                                        levelProvider = { PlaybackClock.levels.getOrElse(i) { 0f } },
                                        onGain = { p.gains[i] = it; touched() },
                                        onPan = { p.pans[i] = it; touched() },
                                        onMute = { p.setMuted(i, !p.isMuted(i)); touched() },
                                        onSolo = { p.solo[i] = !p.solo[i]; touched() },
                                    )
                                    Lane(
                                        peaks[id] ?: ByteArray(0), def.color, audible, total, viewStart, viewSpan,
                                        Modifier.weight(1f).fillMaxHeight().padding(vertical = if (rowH < 76.dp) 4.dp else 7.dp),
                                    ) { e.seek(it) }
                                    Spacer(Modifier.width(END_PAD))
                                }
                                Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF20262C)))
                            }
                            MetronomeLane(e, total, viewStart, viewSpan, Modifier.height(metro)) { touched() }
                        }
                    }
                    if (zoom > 1.02f) TimelineScrollBar(viewStart, viewSpan) { next -> viewStart = clampStart(next, zoom) }
                }
                Playhead(e, total, viewStart, viewSpan, Modifier.fillMaxSize().padding(start = HEADER_W, end = END_PAD))
            }
        }
        CountInOverlay()
    }
}

@Composable
private fun PlayerHeader(song: Song, e: PlayerEngine, touched: () -> Unit) {
    @Suppress("UNUSED_VARIABLE") val r = Playback.revision
    Row(Modifier.fillMaxWidth().height(84.dp).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        Cover(coverPath(song.id), Modifier.size(52.dp), 10.dp)
        Spacer(Modifier.width(14.dp))
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f, fill = false)) {
                Line1(song.title, size = Fs.big, weight = FontWeight.Bold)
                Line1(
                    listOf(song.artist, Playback.queueName.takeIf { it.isNotEmpty() }?.let { "Setlist: $it" } ?: "").filter { it.isNotEmpty() }.joinToString("  ·  "),
                    color = Muted,
                )
            }
            Spacer(Modifier.width(20.dp))
            Playback.songKey?.shifted(e.params.semitones)?.name?.let {
                Chip(tr("Tom %s", it), if (e.params.semitones != 0) AccentText else Muted)
                Spacer(Modifier.width(8.dp))
            }
            e.grid?.let { Chip("${(it.bpm * e.params.speed).roundToInt()} BPM", if (e.params.speed != 1f) AccentText else Muted) }
        }
        Spacer(Modifier.width(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Btn(tr("Resetar mix"), { e.params.resetMix(Prefs.playMode); touched() }, icon = Ico.reset, kind = Kind.QUIET, enabled = e.params.isMixModified(Prefs.playMode))
            Btn(tr("Exportar"), { Nav.export = true }, icon = Ico.export)
            Btn(tr("Modo palco"), { Nav.stage = true }, icon = Ico.stage)
        }
    }
}

@Composable
private fun TimelineScrollBar(viewStart: Float, viewSpan: Float, onMove: (Float) -> Unit) {
    val move by rememberUpdatedState(onMove)
    val span by rememberUpdatedState(viewSpan)
    Row(Modifier.fillMaxWidth().height(16.dp)) {
        Spacer(Modifier.width(HEADER_W))
        Canvas(
            Modifier.weight(1f).fillMaxHeight().padding(vertical = 4.dp).pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    fun setCenter(x: Float) = move((x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f) - span / 2f)
                    setCenter(down.position.x)
                    drag(down.id) { it.consume(); setCenter(it.position.x) }
                }
            },
        ) {
            val round = CornerRadius(size.height / 2)
            drawRoundRect(Panel, cornerRadius = round)
            val thumbW = (span * size.width).coerceAtLeast(24f)
            val thumbX = (viewStart * size.width).coerceIn(0f, (size.width - thumbW).coerceAtLeast(0f))
            drawRoundRect(Color(0xFF5A626C), Offset(thumbX, 0f), Size(thumbW, size.height), round)
        }
        Spacer(Modifier.width(END_PAD))
    }
}

@Composable
private fun CountInOverlay() {
    val countBeat = PlaybackClock.countBeat
    if (countBeat > 0) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(Modifier.size(160.dp).clip(CircleShape).background(Color(0xE60C0E11)), contentAlignment = Alignment.Center) {
            Text("$countBeat", fontSize = 84.sp, fontWeight = FontWeight.Bold, color = Accent)
        }
    }
}

@Composable
private fun TrackHeader(
    file: java.io.File, rowH: Dp,
    def: StemDef, gain: Float, pan: Float, muted: Boolean, solo: Boolean, audible: Boolean, levelProvider: () -> Float,
    onGain: (Float) -> Unit, onPan: (Float) -> Unit, onMute: () -> Unit, onSolo: () -> Unit,
) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    Row(Modifier.width(HEADER_W).fillMaxHeight().hoverable(hover), verticalAlignment = Alignment.CenterVertically) {
        // The handle that drags the file into another program only shows under the mouse.
        Box(Modifier.width(16.dp).alpha(if (hovered) 1f else 0f)) { DragOutHandle(file, def.color) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(((rowH - 56.dp) / 3).coerceIn(0.dp, 10.dp))) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) { StemIcon(def.id, if (audible) def.color else Muted) }
                Spacer(Modifier.width(8.dp))
                Line1(def.label, Modifier.weight(1f), Fs.item, if (audible) Ink else Muted, FontWeight.SemiBold)
                MiniToggle("M", if (muted) tr("Ligar o som") else tr("Mutar"), muted, MuteOrange, onMute)
                Spacer(Modifier.width(6.dp))
                MiniToggle("S", if (solo) tr("Tirar o solo") else tr("Ouvir só esta"), solo, Accent, onSolo)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                ThinSlider(gain / 1.5f, { onGain(it * 1.5f) }, Modifier.weight(1f), color = def.color, dim = !audible, defaultValue = 1f / 1.5f)
                Line1("${(gain * 100).roundToInt()}", Modifier.width(34.dp), Fs.label, Muted, FontWeight.SemiBold, TextAlign.End)
                Spacer(Modifier.width(10.dp))
                val side = when {
                    abs(pan) < 0.04f -> tr("No centro")
                    pan < 0f -> tr("%d%% para a esquerda", (-pan * 100).roundToInt())
                    else -> tr("%d%% para a direita", (pan * 100).roundToInt())
                }
                Tip(side) { PanKnob(pan, onPan, color = if (audible) def.color else Color(0xFF8A939D)) }
            }
        }
        Spacer(Modifier.width(10.dp))
        LevelMeter(levelProvider, def.color, Modifier.fillMaxHeight().padding(vertical = 10.dp))
        Spacer(Modifier.width(8.dp))
    }
}

/** Waveform of a track as rounded bars: the played part bright, the rest dimmed; click or drag to seek. */
@Composable
private fun Lane(peaks: ByteArray, color: Color, audible: Boolean, total: Long, viewStart: Float, viewSpan: Float, modifier: Modifier, onSeek: (Long) -> Unit) {
    val seek by rememberUpdatedState(onSeek)
    val totalNow by rememberUpdatedState(total)
    val vs by rememberUpdatedState(viewStart)
    val vspan by rememberUpdatedState(viewSpan)

    BoxWithConstraints(modifier.clip(RoundedCornerShape(10.dp)).background(color.copy(alpha = if (audible) 0.08f else 0.03f))) {
        val stepPx = with(LocalDensity.current) { 4.5.dp.toPx() }
        // Peaks per bar. Bars are counted from the start of the song, so they keep their shape while the view moves.
        val perBar = (peaks.size * viewSpan * stepPx / constraints.maxWidth.coerceAtLeast(1)).coerceAtLeast(1f)
        val bars = remember(peaks, perBar) {
            FloatArray((peaks.size / perBar).toInt() + 1) { b ->
                var m = 0
                for (k in (b * perBar).toInt() until minOf(((b + 1) * perBar).toInt(), peaks.size)) m = maxOf(m, peaks[k].toInt() and 0xFF)
                kotlin.math.sqrt(m / 255f)
            }
        }
        Canvas(
            Modifier.fillMaxSize().pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    fun at(x: Float) = ((vs + (x / size.width.coerceAtLeast(1)) * vspan) * totalNow).toLong().coerceIn(0, totalNow)
                    seek(at(down.position.x))
                    drag(down.id) { it.consume(); seek(at(it.position.x)) }
                }
            }
        ) {
            if (peaks.isEmpty()) return@Canvas
            val mid = size.height / 2
            val playX = ((PlaybackClock.pos.toFloat() / total - viewStart) / viewSpan) * size.width
            val bright = if (audible) color else color.copy(alpha = 0.30f)
            val dim = color.copy(alpha = if (audible) 0.36f else 0.13f)
            val barW = perBar / (peaks.size * viewSpan) * size.width
            val stroke = barW * 0.62f
            val amp = (size.height - 6.dp.toPx()) / 2 - stroke / 2
            var b = floor(viewStart * peaks.size / perBar).toInt().coerceAtLeast(0)
            while (b < bars.size) {
                val x = ((b + 0.5f) * perBar / peaks.size - viewStart) / viewSpan * size.width
                if (x - barW > size.width) break
                val h = (bars[b] * amp).coerceAtLeast(0.5f)
                drawLine(if (x <= playX) bright else dim, Offset(x, mid - h), Offset(x, mid + h), stroke, StrokeCap.Round)
                b++
            }
        }
    }
}

/** Loop region and playback position over the ruler and every track. Takes no clicks. */
@Composable
private fun Playhead(e: PlayerEngine, total: Long, viewStart: Float, viewSpan: Float, modifier: Modifier) {
    @Suppress("UNUSED_VARIABLE") val r = Playback.revision
    val loopA = e.loopA
    val loopB = e.loopB
    Canvas(modifier) {
        fun frameToX(f: Long) = (((f.toFloat() / total) - viewStart) / viewSpan) * size.width
        val line = 1.5.dp.toPx()
        if (loopA in 0 until loopB) {
            val ax = frameToX(loopA)
            val bx = frameToX(loopB)
            val a = ax.coerceIn(0f, size.width)
            val b = bx.coerceIn(0f, size.width)
            if (b > a) drawRect(Accent.copy(alpha = 0.13f), Offset(a, 0f), Size(b - a, size.height))
            for (x in listOf(ax, bx)) if (x in 0f..size.width) {
                drawLine(Accent, Offset(x, 0f), Offset(x, size.height), line)
                drawRoundRect(Accent, Offset(x - 4.dp.toPx(), 20.dp.toPx()), Size(8.dp.toPx(), 16.dp.toPx()), CornerRadius(3.dp.toPx()))
            }
        }
        val px = frameToX(PlaybackClock.pos)
        if (px in -2f..(size.width + 2f)) {
            drawLine(Color.White.copy(alpha = 0.16f), Offset(px, 0f), Offset(px, size.height), 7.dp.toPx())
            drawLine(Color.White, Offset(px, 0f), Offset(px, size.height), 2.dp.toPx())
            drawRoundRect(Color.White, Offset(px - 7.dp.toPx(), 0f), Size(14.dp.toPx(), 10.dp.toPx()), CornerRadius(3.dp.toPx()))
        }
    }
}

private const val RULER_NEW = 0
private const val RULER_DRAG_A = 1
private const val RULER_DRAG_B = 2

/** Bar numbers and beat ticks from the detected grid; drag to mark a loop or move A/B handles, double-click loop to clear, click to seek. */
@Composable
private fun Ruler(e: PlayerEngine, total: Long, viewStart: Float, viewSpan: Float, modifier: Modifier, onChanged: () -> Unit) {
    val measurer = rememberTextMeasurer()
    val changed by rememberUpdatedState(onChanged)
    val vs by rememberUpdatedState(viewStart)
    val vspan by rememberUpdatedState(viewSpan)

    Canvas(
        modifier.clipToBounds().pointerInput(e) {
            var lastClick = 0L
            awaitEachGesture {
                val down = awaitFirstDown()
                val w = size.width.toFloat().coerceAtLeast(1f)
                fun frameToX(f: Long) = (((f.toFloat() / e.totalFrames.coerceAtLeast(1)) - vs) / vspan) * w
                fun at(x: Float) = ((vs + (x / w).coerceIn(0f, 1f) * vspan) * e.totalFrames).toLong().coerceIn(0, e.totalFrames)

                val minLoop = SAMPLE_RATE / 4L
                val hitPx = 12.dp.toPx()
                val hasLoop = e.loopA in 0 until e.loopB
                val ax = if (hasLoop) frameToX(e.loopA) else Float.NEGATIVE_INFINITY
                val bx = if (hasLoop) frameToX(e.loopB) else Float.NEGATIVE_INFINITY
                val mode = when {
                    hasLoop && abs(down.position.x - ax) <= hitPx -> RULER_DRAG_A
                    hasLoop && abs(down.position.x - bx) <= hitPx -> RULER_DRAG_B
                    else -> RULER_NEW
                }

                val now = System.currentTimeMillis()
                if (mode == RULER_NEW && hasLoop && down.position.x in ax..bx && now - lastClick < 320) {
                    e.loopA = -1
                    e.loopB = -1
                    changed()
                    lastClick = 0
                    return@awaitEachGesture
                }
                lastClick = now

                val start = at(down.position.x)
                var moved = false
                drag(down.id) {
                    it.consume()
                    val cur = at(it.position.x)
                    when (mode) {
                        RULER_DRAG_A -> {
                            moved = true
                            e.loopA = minOf(cur, e.loopB - minLoop).coerceAtLeast(0)
                            changed()
                        }
                        RULER_DRAG_B -> {
                            moved = true
                            e.loopB = maxOf(cur, e.loopA + minLoop).coerceAtMost(e.totalFrames)
                            changed()
                        }
                        else -> if (abs(cur - start) > minLoop) {
                            moved = true
                            e.loopA = minOf(start, cur)
                            e.loopB = maxOf(start, cur)
                            changed()
                        }
                    }
                }
                if (!moved && mode == RULER_NEW) e.seek(start)
                else if (moved && mode == RULER_NEW) e.seek(e.loopA)
            }
        }
    ) {
        val beats = e.grid?.beats
        val style = TextStyle(color = Muted, fontSize = Fs.label, fontFamily = Plex, fontWeight = FontWeight.SemiBold)
        fun frameToX(f: Long) = (((f.toFloat() / total) - viewStart) / viewSpan) * size.width
        fun mark(x: Float, label: String) {
            drawLine(WellLine, Offset(x, size.height * 0.28f), Offset(x, size.height), 1f)
            if (x + 30.dp.toPx() < size.width) drawText(measurer, label, Offset(x + 6.dp.toPx(), size.height / 2 - 8.dp.toPx()), style)
        }

        if (beats != null && beats.size > 4) {
            // A number every 1, 2, 4, 8, 16 or 32 bars, whatever leaves room to read them.
            val barPx = frameToX(beats[4]) - frameToX(beats[0])
            val every = generateSequence(1) { it * 2 }.first { it * barPx > 58.dp.toPx() || it >= 64 }
            beats.forEachIndexed { i, b ->
                val x = frameToX(b)
                if (x < -40f || x > size.width) return@forEachIndexed
                val bar = i / 4
                when {
                    i % 4 == 0 && bar % every == 0 -> mark(x, "${bar + 1}")
                    i % 4 == 0 && barPx > 12.dp.toPx() -> drawLine(Line, Offset(x, size.height * 0.65f), Offset(x, size.height), 1f)
                    i % 4 != 0 && barPx > 44.dp.toPx() -> drawLine(Line, Offset(x, size.height * 0.8f), Offset(x, size.height), 1f)
                }
            }
        } else {
            val secs = total / SAMPLE_RATE
            val step = if (viewSpan < 0.25f) 5L else 15L
            for (s in 0 until secs step step) {
                val x = frameToX(s * SAMPLE_RATE)
                if (x in -40f..size.width) mark(x, fmtSec(s))
            }
        }
    }
}

@Composable
private fun MetronomeLane(e: PlayerEngine, total: Long, viewStart: Float, viewSpan: Float, modifier: Modifier, onChanged: () -> Unit) {
    val vs by rememberUpdatedState(viewStart)
    val vspan by rememberUpdatedState(viewSpan)
    val totalNow by rememberUpdatedState(total)
    Row(modifier.fillMaxWidth()) {
        Column(Modifier.width(HEADER_W).fillMaxHeight().padding(start = 16.dp, end = 21.dp), verticalArrangement = Arrangement.Center) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) { StemIcon("metronome", if (e.metroOn) Accent else Muted) }
                Spacer(Modifier.width(8.dp))
                Line1(tr("Metrônomo"), Modifier.weight(1f), Fs.item, if (e.metroOn) Ink else Muted, FontWeight.SemiBold)
                Toggle(e.metroOn, { e.metroOn = it; onChanged() }, if (e.metroOn) tr("Desligar o metrônomo") else tr("Ligar o metrônomo"))
            }
            Spacer(Modifier.height(4.dp))
            ThinSlider(e.metroGain, { e.metroGain = it; onChanged() }, Modifier.fillMaxWidth(), color = Accent, dim = !e.metroOn, defaultValue = 0.6f)
        }
        Canvas(
            Modifier.weight(1f).fillMaxHeight().clipToBounds().pointerInput(e) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    fun at(x: Float) = ((vs + (x / size.width.coerceAtLeast(1)) * vspan) * totalNow).toLong().coerceIn(0, totalNow)
                    e.seek(at(down.position.x))
                    drag(down.id) { it.consume(); e.seek(at(it.position.x)) }
                }
            },
        ) {
            val beats = e.grid?.beats ?: return@Canvas
            if (beats.size < 5) return@Canvas
            fun frameToX(f: Long) = (((f.toFloat() / total) - viewStart) / viewSpan) * size.width
            val barPx = frameToX(beats[4]) - frameToX(beats[0])
            val c = if (e.metroOn) Accent.copy(alpha = 0.55f) else Color(0xFF2C343C)
            beats.forEachIndexed { i, b ->
                // Single beats only when they are far enough apart to be seen.
                if (i % 4 != 0 && barPx < 24.dp.toPx()) return@forEachIndexed
                val x = frameToX(b)
                if (x !in 0f..size.width) return@forEachIndexed
                val h = size.height * if (i % 4 == 0) 0.22f else 0.1f
                drawLine(c, Offset(x, size.height / 2 - h), Offset(x, size.height / 2 + h), 2.dp.toPx(), StrokeCap.Round)
            }
        }
        Spacer(Modifier.width(END_PAD))
    }
}

// ---------------- Transport bar ----------------

@Composable
fun TransportBar() {
    val e = Playback.engine
    val song = Playback.song
    if (e == null || song == null) return
    @Suppress("UNUSED_VARIABLE") val r = Playback.revision
    fun touched() { Playback.revision++; Playback.save() }

    Box(Modifier.fillMaxWidth().height(104.dp).background(Brush.verticalGradient(listOf(Color(0xFF1A1F25), Color(0xFF14181C))))) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
            val narrow = maxWidth < 1180.dp
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { if (Nav.screen == Screen.Player) BigTime(e) else NowPlaying(e, song) }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    val looping = e.loopA in 0 until e.loopB
                    Btn("", { e.toggleLoop(); touched() }, icon = Ico.loop, kind = if (looping) Kind.ON else Kind.NORMAL, height = 44.dp, tip = if (looping) tr("Tirar o loop") else tr("Repetir 4 compassos"))
                    Btn("", {
                        if (e.position > SAMPLE_RATE * 3L || Playback.prevId() == null) e.seek(0) else Playback.skip(false)
                    }, icon = Ico.prev, kind = Kind.QUIET, height = 44.dp, iconSize = 22.dp, tip = tr("Anterior"))
                    PlayButton(e)
                    Btn("", { Playback.skip(true) }, icon = Ico.next, kind = Kind.QUIET, height = 44.dp, iconSize = 22.dp, enabled = Playback.nextId() != null, tip = tr("Próxima"))
                    MetronomeButton(e) { touched() }
                }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                    val w = if (narrow) 122.dp else 138.dp
                    val keyName = Playback.songKey?.shifted(e.params.semitones)?.name
                    val semis = e.params.semitones
                    val shift = if (semis > 0) "+$semis" else "$semis"
                    Stepper(
                        tr("Tom"), if (keyName == null) shift else if (semis != 0 && !narrow) "$keyName ($shift)" else keyName, semis != 0,
                        onMinus = { if (semis > -12) { e.params.semitones--; e.paramsChanged(); touched() } },
                        onPlus = { if (semis < 12) { e.params.semitones++; e.paramsChanged(); touched() } },
                        onReset = { e.params.semitones = 0; e.paramsChanged(); touched() }, width = w + 6.dp,
                    )
                    fun speed(d: Float) { e.params.speed = ((e.params.speed + d) * 100).roundToInt() / 100f; e.paramsChanged(); touched() }
                    Stepper(
                        tr("Velocidade"), "${(e.params.speed * 100).roundToInt()}%", e.params.speed != 1f,
                        onMinus = { if (e.params.speed > 0.51f) speed(-0.05f) },
                        onPlus = { if (e.params.speed < 1.49f) speed(0.05f) },
                        onReset = { e.params.speed = 1f; e.paramsChanged(); touched() }, width = w,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Line1(tr("Volume"), size = Fs.label, color = Muted, weight = FontWeight.SemiBold)
                        Row(Modifier.height(40.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Ico.volume, null, Modifier.size(20.dp), tint = Muted)
                            Spacer(Modifier.width(8.dp))
                            ThinSlider(e.params.master / 1.5f, { e.params.master = it * 1.5f; touched() }, Modifier.width(if (narrow) 64.dp else 92.dp), defaultValue = 1f / 1.5f)
                        }
                    }
                }
            }
        }
        TransportSeekBar(e)
    }
}

@Composable
private fun PlayButton(e: PlayerEngine) {
    val playing = PlaybackClock.playing
    val src = remember { MutableInteractionSource() }
    val hovered by src.collectIsHoveredAsState()
    Box(
        Modifier.size(60.dp).shadow(16.dp, CircleShape, clip = false, ambientColor = Accent, spotColor = Accent)
            .raised(30.dp, if (hovered) Color(0xFF6CF0FA) else Color(0xFF45E3F0), if (hovered) Color(0xFF22CEDE) else Color(0xFF14BFCF), Color(0xFF6CEDF7), 0f)
            .clip(CircleShape).hoverable(src).clickable(src, indication = null) { e.toggle() },
        contentAlignment = Alignment.Center,
    ) { Icon(if (playing) Ico.pause else Ico.play, if (playing) tr("Pausar") else tr("Tocar"), Modifier.size(30.dp), tint = AccentInk) }
}

/** Time and bar, large, while the player is open (the song's name is already on top of it). */
@Composable
private fun BigTime(e: PlayerEngine) {
    val sec by remember(e) { derivedStateOf { PlaybackClock.pos / SAMPLE_RATE } }
    val bar by remember(e, e.grid) { derivedStateOf { e.barAt(PlaybackClock.pos) } }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Line1(fmtSec(sec), size = Fs.title, weight = FontWeight.Bold)
        Spacer(Modifier.width(10.dp))
        Line1(tr("de %s", fmtSec(e.totalFrames / SAMPLE_RATE)), Modifier.padding(top = 6.dp), color = Muted)
        bar?.let {
            Box(Modifier.padding(horizontal = 16.dp).size(1.dp, 26.dp).background(Color(0xFF2F363F)))
            Line1(tr("Compasso %d", it), Modifier.padding(top = 2.dp), Fs.item, Muted, FontWeight.SemiBold)
        }
    }
}

/** Cover, name and time on the other screens; a click goes back to the player. */
@Composable
private fun NowPlaying(e: PlayerEngine, song: Song) {
    val sec by remember(e) { derivedStateOf { PlaybackClock.pos / SAMPLE_RATE } }
    Row(
        Modifier.clip(RoundedCornerShape(10.dp)).clickable(remember { MutableInteractionSource() }, indication = null) { Nav.screen = Screen.Player },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(coverPath(song.id), Modifier.size(48.dp), 10.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.padding(end = 12.dp)) {
            Line1(song.title, size = Fs.item, weight = FontWeight.SemiBold)
            Line1(listOf(song.artist, "${fmtSec(sec)} / ${fmtSec(e.totalFrames / SAMPLE_RATE)}").filter { it.isNotEmpty() }.joinToString("  ·  "), color = Muted)
        }
    }
}

/** Thin progress line on top of the bar; grows under the mouse, click or drag to seek. */
@Composable
private fun TransportSeekBar(e: PlayerEngine) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val total = e.totalFrames.coerceAtLeast(1)
    Box(
        Modifier.fillMaxWidth().height(12.dp).hoverable(hover).pointerInput(e) {
            awaitEachGesture {
                fun at(x: Float) = ((x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f) * e.totalFrames).toLong()
                val down = awaitFirstDown()
                e.seek(at(down.position.x))
                drag(down.id) { it.consume(); e.seek(at(it.position.x)) }
            }
        },
        contentAlignment = Alignment.TopCenter,
    ) {
        Canvas(Modifier.fillMaxWidth().height(if (hovered) 6.dp else 3.dp)) {
            drawRect(Line)
            if (e.loopA in 0 until e.loopB) {
                val ax = size.width * e.loopA / total
                val bx = size.width * e.loopB / total
                drawRect(AccentSoftLine, Offset(ax, 0f), Size((bx - ax).coerceAtLeast(2f), size.height))
            }
            val px = (size.width * PlaybackClock.pos / total).coerceIn(0f, size.width)
            drawRect(Accent, Offset.Zero, Size(px, size.height))
            if (hovered) drawCircle(Color.White, 6.dp.toPx(), Offset(px, size.height / 2f))
        }
    }
}

@Composable
private fun MetronomeButton(e: PlayerEngine, onChanged: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Btn("", { open = true }, icon = Ico.metronome, kind = if (e.metroOn) Kind.ON else Kind.NORMAL, height = 44.dp, tip = tr("Metrônomo"))
        Menu(open, { open = false }, Modifier.width(320.dp)) {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle(tr("Metrônomo"), Modifier.weight(1f))
                    Toggle(e.metroOn, { e.metroOn = it; onChanged() }, if (e.metroOn) tr("Desligar o metrônomo") else tr("Ligar o metrônomo"))
                }
                if (e.grid == null) Text(tr("Batidas ainda não detectadas nesta música."), color = Muted)
                Line1(tr("Volume"), Modifier.padding(top = 4.dp), Fs.label, Muted, FontWeight.SemiBold)
                ThinSlider(e.metroGain, { e.metroGain = it; onChanged() }, Modifier.fillMaxWidth(), color = Accent, defaultValue = 0.6f)
                Line1(tr("Batidas"), Modifier.padding(top = 4.dp), Fs.label, Muted, FontWeight.SemiBold)
                Segmented(listOf(0.5f to tr("Metade"), 1f to "Normal", 2f to tr("Dobro")), e.metroSub, { e.setSub(it); onChanged() }, Modifier.fillMaxWidth(), fill = true)
                Line1(tr("Contagem antes de começar"), Modifier.padding(top = 4.dp), Fs.label, Muted, FontWeight.SemiBold)
                Segmented(listOf(0 to tr("Não"), 1 to "4", 2 to "8"), e.countIn, { e.countIn = it; onChanged() }, Modifier.fillMaxWidth(), fill = true)
            }
        }
    }
}

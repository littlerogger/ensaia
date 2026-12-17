package app.stemlab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

private val HEADER_W = 250.dp
private const val MAX_ZOOM = 16f

private fun formatPan(pan: Float): String = when {
    abs(pan) < 0.04f -> ""
    pan < 0f -> "L${(-pan * 100).roundToInt()}"
    else -> "R${(pan * 100).roundToInt()}"
}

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
                if (f < viewStart || f > viewStart + span * 0.92f) {
                    viewStart = clampStart(f - span * 0.1f, zoom)
                }
            }
        }
    }

    fun touched() { Playback.revision++; Playback.save() }

    val keyTag = Playback.songKey?.shifted(e.params.semitones)?.name
    val mixDirty = e.params.isMixModified(Prefs.playMode)

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            // Title row
            Row(
                Modifier.fillMaxWidth().background(HeaderBg).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.IconButton(onClick = { Nav.back() }, Modifier.size(36.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, tr("Voltar"), tint = Color.White)
                }
                Spacer(Modifier.width(8.dp))
                Cover(coverPath(song.id), Modifier.size(40.dp), 6.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(song.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOf(song.artist, Playback.queueName.takeIf { it.isNotEmpty() }?.let { "Setlist: $it" }).filterNotNull()
                            .filter { it.isNotEmpty() }.joinToString("  ·  "),
                        fontSize = 12.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (keyTag != null) {
                    Tag(keyTag, color = if (e.params.semitones != 0) Accent else Color.White)
                    Spacer(Modifier.width(8.dp))
                }
                e.grid?.let { Tag("${(it.bpm * e.params.speed).roundToInt()} BPM") }
                Spacer(Modifier.width(8.dp))
                Tag(tr("%d faixas", song.stems.size))
                Spacer(Modifier.width(12.dp))
                Pill(
                    tr("Resetar mix"),
                    { e.params.resetMix(Prefs.playMode); touched() },
                    icon = Icons.Rounded.RestartAlt,
                    enabled = mixDirty,
                )
                Spacer(Modifier.width(8.dp))
                Pill(tr("Exportar"), { Nav.export = true }, icon = Icons.Rounded.FileDownload)
                Spacer(Modifier.width(8.dp))
                Pill(tr("Modo palco"), { Nav.stage = true }, icon = Icons.Rounded.Fullscreen)
            }

            // Timeline area: handles Ctrl+scroll zoom and horizontal pan
            val currentZoom by rememberUpdatedState(zoom)
            val currentViewStart by rememberUpdatedState(viewStart)
            val currentHeaderPx = with(androidx.compose.ui.platform.LocalDensity.current) { HEADER_W.toPx() }
            Column(
                Modifier.weight(1f).fillMaxWidth()
                    .onSizeChanged { timelineWidthPx = (it.width - currentHeaderPx).coerceAtLeast(1f) }
                    .pointerInput(song.id) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.type == PointerEventType.Scroll) {
                                    val change = event.changes.firstOrNull() ?: continue
                                    val delta = change.scrollDelta
                                    val mods = event.keyboardModifiers
                                    if (mods.isCtrlPressed) {
                                        val factor = 1.25f.pow(-delta.y)
                                        val anchor = ((change.position.x - currentHeaderPx) / timelineWidthPx).coerceIn(0f, 1f)
                                        applyZoom(currentZoom * factor, anchor)
                                        change.consume()
                                    } else if (currentZoom > 1f && (abs(delta.x) > 0.001f || mods.isShiftPressed)) {
                                        val step = (if (abs(delta.x) > 0.001f) delta.x else delta.y) * (1f / currentZoom) * 0.14f
                                        viewStart = clampStart(currentViewStart + step, currentZoom)
                                        change.consume()
                                    }
                                }
                            }
                        }
                    },
            ) {
                // Ruler
                Row(Modifier.fillMaxWidth().height(34.dp).background(HeaderBg)) {
                    Row(
                        Modifier.width(HEADER_W).fillMaxHeight().padding(start = 14.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(tr("Compassos"), Modifier.weight(1f), fontSize = 12.sp, color = Muted)
                        ZoomBadge("-", enabled = zoom > 1f) { applyZoom(zoom / 1.5f) }
                        Spacer(Modifier.width(4.dp))
                        Text(
                            if (zoom <= 1.05f) "1x" else "${"%.1f".format(zoom).removeSuffix(".0")}x",
                            Modifier.clip(RoundedCornerShape(4.dp)).clickable(enabled = zoom > 1f) { zoom = 1f; viewStart = 0f }
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                            fontSize = 11.sp,
                            color = if (zoom > 1.05f) Accent else Muted,
                        )
                        Spacer(Modifier.width(4.dp))
                        ZoomBadge("+", enabled = zoom < MAX_ZOOM) { applyZoom(zoom * 1.5f) }
                    }
                    Ruler(e, { PlaybackClock.pos }, total, viewStart, viewSpan, Modifier.weight(1f).fillMaxHeight()) { touched() }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Line))

                // Lanes
                Column(Modifier.weight(1f).fillMaxWidth()) {
                    song.stems.forEachIndexed { i, id ->
                        val def = stemDef(id)
                        val p = e.params
                        val anySolo = p.solo.any { it }
                        val audible = !p.isMuted(i) && (!anySolo || p.solo[i])
                        Row(Modifier.weight(1f).heightIn(min = 52.dp).fillMaxWidth()) {
                            TrackHeader(
                                java.io.File(Library.dir(song.id), "$id.flac"),
                                def, p.gains[i], p.pans[i], p.isMuted(i), p.solo[i],
                                levelProvider = { PlaybackClock.levels.getOrElse(i) { 0f } },
                                onGain = { p.gains[i] = it; touched() },
                                onPan = { p.pans[i] = it; touched() },
                                onMute = { p.setMuted(i, !p.isMuted(i)); touched() },
                                onSolo = { p.solo[i] = !p.solo[i]; touched() },
                            )
                            Lane(
                                peaks[id] ?: ByteArray(0), def.color, audible,
                                { PlaybackClock.pos }, total, e.loopA, e.loopB, viewStart, viewSpan,
                                Modifier.weight(1f).fillMaxHeight(),
                            ) { e.seek(it) }
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(Bg))
                    }
                    MetronomeLane(e, { PlaybackClock.pos }, total, viewStart, viewSpan) { touched() }
                }

                // Horizontal overview scrollbar when zoomed in
                if (zoom > 1.02f) {
                    TimelineScrollBar(viewStart, viewSpan) { next -> viewStart = clampStart(next, zoom) }
                }
            }
        }
        CountInOverlay()
    }
}

@Composable
private fun ZoomBadge(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(20.dp).clip(RoundedCornerShape(4.dp)).background(Panel).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (enabled) Color.White else Muted.copy(alpha = 0.4f))
    }
}

@Composable
private fun TimelineScrollBar(viewStart: Float, viewSpan: Float, onMove: (Float) -> Unit) {
    val move by rememberUpdatedState(onMove)
    val span by rememberUpdatedState(viewSpan)
    Row(Modifier.fillMaxWidth().height(12.dp).background(HeaderBg)) {
        Spacer(Modifier.width(HEADER_W))
        Canvas(
            Modifier.weight(1f).fillMaxHeight().padding(horizontal = 4.dp, vertical = 2.dp)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        fun setCenter(x: Float) {
                            val center = (x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            move(center - span / 2f)
                        }
                        setCenter(down.position.x)
                        drag(down.id) { it.consume(); setCenter(it.position.x) }
                    }
                },
        ) {
            drawRoundRect(Color(0xFF22262C), cornerRadius = CornerRadius(4f, 4f))
            val thumbW = (span * size.width).coerceAtLeast(18f)
            val thumbX = (viewStart * size.width).coerceIn(0f, (size.width - thumbW).coerceAtLeast(0f))
            drawRoundRect(Accent.copy(alpha = 0.65f), Offset(thumbX, 0f), Size(thumbW, size.height), CornerRadius(4f, 4f))
        }
    }
}

@Composable
private fun CountInOverlay() {
    val countBeat = PlaybackClock.countBeat
    if (countBeat > 0) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Box(Modifier.size(150.dp).clip(CircleShape).background(Color(0xDD000000)), contentAlignment = Alignment.Center) {
                Text("$countBeat", fontSize = 80.sp, fontWeight = FontWeight.Bold, color = Accent)
            }
        }
    }
}

@Composable
private fun TrackHeader(
    file: java.io.File,
    def: StemDef, gain: Float, pan: Float, muted: Boolean, solo: Boolean, levelProvider: () -> Float,
    onGain: (Float) -> Unit, onPan: (Float) -> Unit, onMute: () -> Unit, onSolo: () -> Unit,
) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val panText = formatPan(pan)
    val gainPct = "${(gain * 100).roundToInt()}%"

    Row(
        Modifier.width(HEADER_W).fillMaxHeight().background(HeaderBg).hoverable(hover)
            .padding(start = 2.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DragOutHandle(file, def.color)
        Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) { StemIcon(def.id, def.color) }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(def.label, Modifier.weight(1f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (hovered || abs(gain - 1f) > 0.02f || panText.isNotEmpty()) {
                    val info = if (panText.isNotEmpty()) "$gainPct · $panText" else gainPct
                    Text(info, fontSize = 10.sp, color = Muted, maxLines = 1)
                    Spacer(Modifier.width(5.dp))
                }
                MiniToggle("M", muted, Color(0xFFFFC233), onMute)
                Spacer(Modifier.width(4.dp))
                MiniToggle("S", solo, Accent, onSolo)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                ThinSlider(
                    gain / 1.5f,
                    { onGain(it * 1.5f) },
                    Modifier.weight(1f),
                    color = def.color,
                    dim = muted,
                    defaultValue = 1f / 1.5f,
                )
                Spacer(Modifier.width(6.dp))
                PanKnob(pan, onPan, color = def.color)
            }
        }
        Spacer(Modifier.width(6.dp))
        LevelMeter(levelProvider, def.color, Modifier.height(36.dp))
    }
}

/** Waveform lane: played part bright, the rest dimmed; click or drag to seek. */
@Composable
private fun Lane(
    peaks: ByteArray, color: Color, audible: Boolean, posProvider: () -> Long, total: Long,
    loopA: Long, loopB: Long, viewStart: Float, viewSpan: Float,
    modifier: Modifier, onSeek: (Long) -> Unit,
) {
    val seek by rememberUpdatedState(onSeek)
    val totalNow by rememberUpdatedState(total)
    val vs by rememberUpdatedState(viewStart)
    val vspan by rememberUpdatedState(viewSpan)

    BoxWithConstraints(modifier.background(color.copy(alpha = if (audible) 0.10f else 0.04f))) {
        val widthPx = constraints.maxWidth
        // Quantize peak window indices slightly to avoid redundant allocations on tiny scroll deltas.
        val startIdx = (viewStart * peaks.size).toInt().coerceIn(0, peaks.size)
        val endIdx = ((viewStart + viewSpan) * peaks.size).toInt().coerceIn(startIdx, peaks.size)
        val cols = remember(peaks, widthPx, startIdx, endIdx) {
            val w = widthPx.coerceAtLeast(1)
            val spanCount = (endIdx - startIdx).coerceAtLeast(0)
            FloatArray(w) { x ->
                if (spanCount == 0) 0f else {
                    val a = startIdx + (x.toLong() * spanCount / w).toInt()
                    val b = (startIdx + ((x + 1L) * spanCount / w).toInt()).coerceAtLeast(a + 1).coerceAtMost(endIdx)
                    var m = 0
                    for (k in a until b) { val v = peaks[k].toInt() and 0xFF; if (v > m) m = v }
                    m / 255f
                }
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
            val mid = size.height / 2
            val pos = posProvider()
            fun frameToX(f: Long) = (((f.toFloat() / total) - viewStart) / viewSpan) * size.width
            val playX = frameToX(pos)

            if (loopA in 0 until loopB) {
                val ax = frameToX(loopA)
                val bx = frameToX(loopB)
                if (bx > 0f && ax < size.width) {
                    val clA = ax.coerceIn(0f, size.width)
                    val clB = bx.coerceIn(0f, size.width)
                    drawRect(Accent.copy(alpha = 0.10f), Offset(clA, 0f), Size(clB - clA, size.height))
                    if (ax in 0f..size.width) drawLine(Accent.copy(alpha = 0.45f), Offset(ax, 0f), Offset(ax, size.height), 1f)
                    if (bx in 0f..size.width) drawLine(Accent.copy(alpha = 0.45f), Offset(bx, 0f), Offset(bx, size.height), 1f)
                }
            }
            val bright = if (audible) color else color.copy(alpha = 0.35f)
            val dim = if (audible) color.copy(alpha = 0.45f) else color.copy(alpha = 0.18f)
            val amp = size.height * 0.46f
            for (x in cols.indices) {
                val v = cols[x]
                if (v <= 0.003f) continue
                val h = (kotlin.math.sqrt(v) * amp).coerceAtLeast(0.5f)
                drawLine(if (x <= playX) bright else dim, Offset(x + 0.5f, mid - h), Offset(x + 0.5f, mid + h), 1f)
            }
            if (playX in -2f..(size.width + 2f)) {
                drawLine(Color.White, Offset(playX, 0f), Offset(playX, size.height), 2f)
            }
        }
    }
}

private const val RULER_NEW = 0
private const val RULER_DRAG_A = 1
private const val RULER_DRAG_B = 2

/** Bar numbers and beat ticks from the detected grid; drag to mark a loop or move A/B handles, double-click loop to clear, click to seek. */
@Composable
private fun Ruler(
    e: PlayerEngine, posProvider: () -> Long, total: Long,
    viewStart: Float, viewSpan: Float,
    modifier: Modifier, onChanged: () -> Unit,
) {
    val measurer = rememberTextMeasurer()
    val changed by rememberUpdatedState(onChanged)
    val vs by rememberUpdatedState(viewStart)
    val vspan by rememberUpdatedState(viewSpan)

    Canvas(
        modifier.pointerInput(e) {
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
        val style = TextStyle(color = Muted, fontSize = 10.sp)
        fun frameToX(f: Long) = (((f.toFloat() / total) - viewStart) / viewSpan) * size.width

        if (beats != null && beats.isNotEmpty()) {
            val barPx = if (beats.size > 4) frameToX(beats[4]) - frameToX(beats[0]) else size.width
            val every = when { barPx > 40 -> 1; barPx > 18 -> 2; barPx > 9 -> 4; else -> 8 }
            beats.forEachIndexed { i, b ->
                val x = frameToX(b)
                if (x < -10f || x > size.width + 10f) return@forEachIndexed
                val bar = i % 4 == 0
                if (bar) {
                    val n = i / 4 + 1
                    drawLine(Color(0xFF4A4F57), Offset(x, size.height * 0.45f), Offset(x, size.height), 1f)
                    if ((n - 1) % every == 0 && x + 3 < size.width - 16) {
                        drawText(measurer, "$n", Offset(x + 3, 2f), style)
                    }
                } else if (barPx > 30) {
                    drawLine(Color(0xFF2E3238), Offset(x, size.height * 0.75f), Offset(x, size.height), 1f)
                }
            }
        } else {
            val secs = total / SAMPLE_RATE
            val step = if (viewSpan < 0.25f) 5L else 15L
            var s = 0L
            while (s < secs) {
                val x = frameToX(s * SAMPLE_RATE)
                if (x in 0f..size.width) {
                    drawLine(Color(0xFF4A4F57), Offset(x, size.height * 0.5f), Offset(x, size.height), 1f)
                    if (x + 3 < size.width - 30) drawText(measurer, fmtSec(s), Offset(x + 3, 2f), style)
                }
                s += step
            }
        }
        if (e.loopA in 0 until e.loopB) {
            val ax = frameToX(e.loopA)
            val bx = frameToX(e.loopB)
            if (bx > 0f && ax < size.width) {
                val clA = ax.coerceIn(0f, size.width)
                val clB = bx.coerceIn(0f, size.width)
                drawRect(Accent.copy(alpha = 0.35f), Offset(clA, size.height - 6), Size(clB - clA, 6f))
            }
            if (ax in -6f..(size.width + 6f)) {
                drawLine(Accent, Offset(ax, 0f), Offset(ax, size.height), 2f)
                drawRoundRect(Accent, Offset(ax - 4f, size.height - 14f), Size(8f, 14f), CornerRadius(3f, 3f))
            }
            if (bx in -6f..(size.width + 6f)) {
                drawLine(Accent, Offset(bx, 0f), Offset(bx, size.height), 2f)
                drawRoundRect(Accent, Offset(bx - 4f, size.height - 14f), Size(8f, 14f), CornerRadius(3f, 3f))
            }
        }
        val px = frameToX(posProvider())
        if (px in -8f..(size.width + 8f)) {
            val tri = Path().apply {
                moveTo(px - 6, 0f); lineTo(px + 6, 0f); lineTo(px, 9f); close()
            }
            drawPath(tri, Color.White)
            drawLine(Color.White, Offset(px, 0f), Offset(px, size.height), 2f)
        }
    }
}

@Composable
private fun MetronomeLane(
    e: PlayerEngine, posProvider: () -> Long, total: Long,
    viewStart: Float, viewSpan: Float,
    onChanged: () -> Unit,
) {
    val vs by rememberUpdatedState(viewStart)
    val vspan by rememberUpdatedState(viewSpan)
    val totalNow by rememberUpdatedState(total)

    Row(Modifier.fillMaxWidth().height(46.dp)) {
        Row(
            Modifier.width(HEADER_W).fillMaxHeight().background(HeaderBg).padding(start = 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) { StemIcon("metronome", if (e.metroOn) Accent else Muted) }
            Spacer(Modifier.width(8.dp))
            Text(tr("Metrônomo"), Modifier.weight(1f), fontSize = 13.sp)
            ThinSlider(
                e.metroGain,
                { e.metroGain = it; onChanged() },
                Modifier.width(70.dp),
                color = Accent,
                dim = !e.metroOn,
                defaultValue = 0.6f,
            )
            Spacer(Modifier.width(6.dp))
            MiniToggle(if (e.metroOn) "On" else "Off", e.metroOn, Accent) { e.metroOn = !e.metroOn; onChanged() }
        }
        Canvas(
            Modifier.weight(1f).fillMaxHeight().background(Color(0xFF15181B))
                .pointerInput(e) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        fun at(x: Float) = ((vs + (x / size.width.coerceAtLeast(1)) * vspan) * totalNow).toLong().coerceIn(0, totalNow)
                        e.seek(at(down.position.x))
                        drag(down.id) { it.consume(); e.seek(at(it.position.x)) }
                    }
                },
        ) {
            fun frameToX(f: Long) = (((f.toFloat() / total) - viewStart) / viewSpan) * size.width
            if (e.loopA in 0 until e.loopB) {
                val clA = frameToX(e.loopA).coerceIn(0f, size.width)
                val clB = frameToX(e.loopB).coerceIn(0f, size.width)
                if (clB > clA) drawRect(Accent.copy(alpha = 0.08f), Offset(clA, 0f), Size(clB - clA, size.height))
            }
            val beats = e.grid?.beats
            if (beats != null) {
                val c = if (e.metroOn) Color(0xFF5A6068) else Color(0xFF30343A)
                beats.forEachIndexed { i, b ->
                    val x = frameToX(b)
                    if (x in 0f..size.width) {
                        val h = if (i % 4 == 0) size.height * 0.6f else size.height * 0.3f
                        drawLine(c, Offset(x, (size.height - h) / 2), Offset(x, (size.height + h) / 2), 1f)
                    }
                }
            }
            val px = frameToX(posProvider())
            if (px in -2f..(size.width + 2f)) {
                drawLine(Color.White, Offset(px, 0f), Offset(px, size.height), 2f)
            }
        }
    }
}

// ---------------- Transport bar ----------------

@Composable
fun TransportBar() {
    val e = Playback.engine
    val song = Playback.song
    Column(Modifier.fillMaxWidth().background(HeaderBg)) {
        if (e != null && song != null) {
            TransportSeekBar(e)
        } else {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
        }
        Row(
            Modifier.fillMaxWidth().height(70.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (e == null || song == null) {
                Text(tr("Nenhuma música tocando"), color = Muted, fontSize = 13.sp)
                return@Row
            }
            @Suppress("UNUSED_VARIABLE") val r = Playback.revision
            fun touched() { Playback.revision++; Playback.save() }

            Row(
                Modifier.weight(1f).clickable { Nav.screen = Screen.Player },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Cover(coverPath(song.id), Modifier.size(46.dp), 6.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(song.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.artist.ifEmpty { " " }, fontSize = 12.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.width(12.dp))
            TransportCenterControls(e) { touched() }
            Spacer(Modifier.width(12.dp))
            Row(
                Modifier.weight(1.35f),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MetronomeButton(e) { touched() }
                Spacer(Modifier.width(10.dp))
                val keyName = Playback.songKey?.shifted(e.params.semitones)?.name
                val semiText = if (e.params.semitones > 0) "+${e.params.semitones}" else "${e.params.semitones}"
                val pitchDisplay = when {
                    keyName != null && e.params.semitones != 0 -> "$keyName ($semiText)"
                    keyName != null -> keyName
                    else -> semiText
                }
                Stepper(
                    tr("Tom"),
                    pitchDisplay,
                    e.params.semitones != 0,
                    onMinus = { if (e.params.semitones > -12) { e.params.semitones--; e.paramsChanged(); touched() } },
                    onPlus = { if (e.params.semitones < 12) { e.params.semitones++; e.paramsChanged(); touched() } },
                    onReset = { e.params.semitones = 0; e.paramsChanged(); touched() },
                )
                Spacer(Modifier.width(10.dp))
                Stepper(
                    tr("Velocidade"),
                    "${(e.params.speed * 100).roundToInt()}%",
                    e.params.speed != 1f,
                    onMinus = { if (e.params.speed > 0.51f) { e.params.speed = ((e.params.speed - 0.05f) * 100).roundToInt() / 100f; e.paramsChanged(); touched() } },
                    onPlus = { if (e.params.speed < 1.49f) { e.params.speed = ((e.params.speed + 0.05f) * 100).roundToInt() / 100f; e.paramsChanged(); touched() } },
                    onReset = { e.params.speed = 1f; e.paramsChanged(); touched() },
                )
                Spacer(Modifier.width(12.dp))
                Icon(Icons.Rounded.VolumeUp, null, Modifier.size(18.dp), tint = Muted)
                ThinSlider(
                    e.params.master / 1.5f,
                    { e.params.master = it * 1.5f; touched() },
                    Modifier.width(88.dp),
                    defaultValue = 1f / 1.5f,
                )
            }
        }
    }
}

@Composable
private fun TransportSeekBar(e: PlayerEngine) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val total = e.totalFrames.coerceAtLeast(1)

    Box(
        Modifier.fillMaxWidth().height(8.dp).hoverable(hover).pointerInput(e) {
            awaitEachGesture {
                fun at(x: Float) = ((x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f) * e.totalFrames).toLong()
                val down = awaitFirstDown()
                e.seek(at(down.position.x))
                drag(down.id) { it.consume(); e.seek(at(it.position.x)) }
            }
        },
        contentAlignment = Alignment.TopCenter,
    ) {
        Canvas(Modifier.fillMaxWidth().height(if (hovered) 5.dp else 3.dp)) {
            drawRect(Line)
            if (e.loopA in 0 until e.loopB) {
                val ax = size.width * e.loopA / total
                val bx = size.width * e.loopB / total
                drawRect(Accent.copy(alpha = 0.35f), Offset(ax, 0f), Size((bx - ax).coerceAtLeast(2f), size.height))
            }
            val px = (size.width * PlaybackClock.pos / total).coerceIn(0f, size.width)
            drawRect(Accent, Offset.Zero, Size(px, size.height))
            if (hovered) {
                drawCircle(Color.White, 5.dp.toPx(), Offset(px, size.height / 2f))
            }
        }
    }
}

@Composable
private fun TransportCenterControls(e: PlayerEngine, onChanged: () -> Unit) {
    val playing = PlaybackClock.playing
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(Icons.Rounded.SkipPrevious, tr("Anterior")) {
                if (e.position > SAMPLE_RATE * 3L || Playback.prevId() == null) e.seek(0) else Playback.skip(false)
            }
            Spacer(Modifier.width(10.dp))
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(Accent).clickable { e.toggle() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, tr("Tocar"), Modifier.size(28.dp), tint = Color(0xFF06343A))
            }
            Spacer(Modifier.width(10.dp))
            RoundIcon(Icons.Rounded.SkipNext, tr("Próxima"), enabled = Playback.nextId() != null) { Playback.skip(true) }
            Spacer(Modifier.width(10.dp))
            val looping = e.loopA in 0 until e.loopB
            RoundIcon(Icons.Rounded.Repeat, "Loop", tint = if (looping) Accent else Muted) {
                if (looping) { e.loopA = -1; e.loopB = -1 } else {
                    val g = e.grid?.beats
                    val p = e.position
                    if (g != null && g.size > 16) {
                        val i = (g.binarySearch(p).let { if (it < 0) -it - 2 else it }.coerceAtLeast(0) / 4) * 4
                        e.loopA = g[i]; e.loopB = g[minOf(i + 16, g.size - 1)]
                    } else { e.loopA = p; e.loopB = minOf(e.totalFrames, p + SAMPLE_RATE * 10L) }
                }
                onChanged()
            }
        }
        TimeReadout(e.totalFrames)
    }
}

@Composable
private fun TimeReadout(totalFrames: Long) {
    Text(
        "${fmtSec(PlaybackClock.pos / SAMPLE_RATE)} / ${fmtSec(totalFrames / SAMPLE_RATE)}",
        fontSize = 11.sp,
        color = Muted,
    )
}

@Composable
private fun RoundIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean = true, tint: Color = Color.White, onClick: () -> Unit) {
    Box(
        Modifier.size(34.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(24.dp), tint = if (enabled) tint else Muted.copy(alpha = 0.4f)) }
}

@Composable
private fun Stepper(label: String, value: String, changed: Boolean, onMinus: () -> Unit, onPlus: () -> Unit, onReset: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 10.sp, color = Muted)
        Row(
            Modifier.clip(RoundedCornerShape(8.dp)).background(Panel).height(30.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(28.dp).clickable(onClick = onMinus), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Remove, tr("Diminuir"), Modifier.size(16.dp))
            }
            Text(
                value, Modifier.padding(horizontal = 6.dp).clickable(enabled = changed, onClick = onReset),
                fontSize = 12.5.sp, color = if (changed) Accent else Color.White, textAlign = TextAlign.Center, maxLines = 1,
            )
            Box(Modifier.size(28.dp).clickable(onClick = onPlus), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Add, tr("Aumentar"), Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun MetronomeButton(e: PlayerEngine, onChanged: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.clip(RoundedCornerShape(8.dp)).background(if (e.metroOn) AccentDim else Panel).clickable { open = true }
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MetronomeIcon(if (e.metroOn) Accent else Color.White, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(e.grid?.let { "${(it.bpm * e.params.speed).roundToInt()} BPM" } ?: tr("Metrônomo"), fontSize = 13.sp)
        }
        DropdownMenu(open, { open = false }, Modifier.background(Surface).width(280.dp)) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Metrônomo"), Modifier.weight(1f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Pill(if (e.metroOn) tr("Ligado") else tr("Desligado"), { e.metroOn = !e.metroOn; onChanged() }, active = e.metroOn)
                }
                if (e.grid == null) Text(tr("Batidas ainda não detectadas nesta música."), fontSize = 12.sp, color = Muted)
                Spacer(Modifier.height(10.dp))
                Text(tr("Volume"), fontSize = 12.sp, color = Muted)
                ThinSlider(e.metroGain, { e.metroGain = it; onChanged() }, Modifier.fillMaxWidth(), color = Accent, defaultValue = 0.6f)
                Spacer(Modifier.height(10.dp))
                Text(tr("Batidas"), fontSize = 12.sp, color = Muted)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0.5f to tr("Metade"), 1f to "Normal", 2f to tr("Dobro")).forEach { (v, l) ->
                        Pill(l, { e.setSub(v); onChanged() }, active = e.metroSub == v)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(tr("Contagem antes de começar"), fontSize = 12.sp, color = Muted)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(0 to tr("Não"), 1 to "4", 2 to "8").forEach { (v, l) ->
                        Pill(l, { e.countIn = v; onChanged() }, active = e.countIn == v)
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

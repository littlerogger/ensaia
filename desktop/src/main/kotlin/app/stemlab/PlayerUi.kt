package app.stemlab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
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
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val HEADER_W = 250.dp

/** Live playback state polled once per frame. */
private class Live {
    var pos by mutableLongStateOf(0L)
    var playing by mutableStateOf(false)
    var levels by mutableStateOf(FloatArray(0))
    var countBeat by mutableStateOf(0)
    var rev by mutableStateOf(0)
}

@Composable
private fun rememberLive(e: PlayerEngine): Live {
    val live = remember(e) { Live() }
    LaunchedEffect(e) {
        var lastSave = System.currentTimeMillis()
        while (true) {
            withFrameNanos { }
            live.pos = e.position
            live.playing = e.playing
            live.levels = e.levels.copyOf()
            live.countBeat = e.countBeat
            if (e.ended) {
                e.ended = false
                if (Playback.nextId() != null) Playback.skip(true)
            }
            if (System.currentTimeMillis() - lastSave > 5000) { Playback.save(); lastSave = System.currentTimeMillis() }
        }
    }
    return live
}

@Composable
fun PlayerScreen() {
    val e = Playback.engine ?: return
    val song = Playback.song ?: return
    val live = rememberLive(e)
    @Suppress("UNUSED_VARIABLE") val r = Playback.revision + live.rev
    val total = e.totalFrames.coerceAtLeast(1)
    val peaks = remember(song.id) { song.stems.associateWith { StemCache.loadPeaks(song.id, it) } }

    fun touched() { live.rev++; Playback.save() }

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
                    Text(song.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(
                        listOf(song.artist, Playback.queueName.takeIf { it.isNotEmpty() }?.let { "Setlist: $it" }).filterNotNull()
                            .filter { it.isNotEmpty() }.joinToString("  ·  "),
                        fontSize = 12.sp, color = Muted, maxLines = 1,
                    )
                }
                e.grid?.let { Tag("${it.bpm.roundToInt()} BPM") }
                Spacer(Modifier.width(8.dp))
                Tag(tr("%d faixas", song.stems.size))
                Spacer(Modifier.width(14.dp))
                Pill(tr("Exportar"), { Nav.export = true }, icon = Icons.Rounded.FileDownload)
                Spacer(Modifier.width(8.dp))
                Pill(tr("Modo palco"), { Nav.stage = true }, icon = Icons.Rounded.Fullscreen)
            }
            // Ruler
            Row(Modifier.fillMaxWidth().height(34.dp).background(HeaderBg)) {
                Box(Modifier.width(HEADER_W).fillMaxHeight().padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
                    Text(tr("Compassos"), fontSize = 12.sp, color = Muted)
                }
                Ruler(e, live.pos, total, Modifier.weight(1f).fillMaxHeight()) { touched() }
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
                            def, p.gains[i], p.pans[i], p.isMuted(i), p.solo[i], live.levels.getOrElse(i) { 0f },
                            onGain = { p.gains[i] = it; touched() },
                            onPan = { p.pans[i] = it; touched() },
                            onMute = { p.setMuted(i, !p.isMuted(i)); touched() },
                            onSolo = { p.solo[i] = !p.solo[i]; touched() },
                        )
                        Lane(
                            peaks[id] ?: ByteArray(0), def.color, audible, live.pos, total, e.loopA, e.loopB,
                            Modifier.weight(1f).fillMaxHeight(),
                        ) { e.seek(it) }
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Bg))
                }
                MetronomeLane(e, live.pos, total) { touched() }
            }
        }
        if (live.countBeat > 0) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Box(Modifier.size(150.dp).clip(CircleShape).background(Color(0xDD000000)), contentAlignment = Alignment.Center) {
                    Text("${live.countBeat}", fontSize = 80.sp, fontWeight = FontWeight.Bold, color = Accent)
                }
            }
        }
    }
}

@Composable
private fun TrackHeader(
    file: java.io.File,
    def: StemDef, gain: Float, pan: Float, muted: Boolean, solo: Boolean, level: Float,
    onGain: (Float) -> Unit, onPan: (Float) -> Unit, onMute: () -> Unit, onSolo: () -> Unit,
) {
    Row(
        Modifier.width(HEADER_W).fillMaxHeight().background(HeaderBg).padding(start = 2.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DragOutHandle(file, def.color)
        Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) { StemIcon(def.id, def.color) }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(def.label, Modifier.weight(1f), fontSize = 13.sp, maxLines = 1)
                MiniToggle("M", muted, Color(0xFFFFC233), onMute)
                Spacer(Modifier.width(4.dp))
                MiniToggle("S", solo, Accent, onSolo)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                ThinSlider(gain / 1.5f, { onGain(it * 1.5f) }, Modifier.weight(1f), color = def.color, dim = muted)
                Spacer(Modifier.width(6.dp))
                PanKnob(pan, onPan, color = def.color)
            }
        }
        Spacer(Modifier.width(6.dp))
        LevelMeter(level, def.color, Modifier.height(36.dp))
    }
}

/** Waveform lane: played part bright, the rest dimmed; click or drag to seek. */
@Composable
private fun Lane(
    peaks: ByteArray, color: Color, audible: Boolean, pos: Long, total: Long, loopA: Long, loopB: Long,
    modifier: Modifier, onSeek: (Long) -> Unit,
) {
    val seek by rememberUpdatedState(onSeek)
    val totalNow by rememberUpdatedState(total)
    BoxWithConstraints(modifier.background(color.copy(alpha = if (audible) 0.10f else 0.04f))) {
        val widthPx = constraints.maxWidth
        // Peak per pixel column for the current width.
        val cols = remember(peaks, widthPx) {
            val w = widthPx.coerceAtLeast(1)
            FloatArray(w) { x ->
                val a = (x.toLong() * peaks.size / w).toInt()
                val b = ((x + 1L) * peaks.size / w).toInt().coerceAtLeast(a + 1).coerceAtMost(peaks.size)
                var m = 0
                for (k in a until b) { val v = peaks[k].toInt() and 0xFF; if (v > m) m = v }
                m / 255f
            }
        }
        Canvas(
            Modifier.fillMaxSize().pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    fun at(x: Float) = (x / size.width * totalNow).toLong()
                    seek(at(down.position.x))
                    drag(down.id) { it.consume(); seek(at(it.position.x)) }
                }
            }
        ) {
            val mid = size.height / 2
            val playX = size.width * pos / total
            if (loopA in 0 until loopB) {
                val ax = size.width * loopA / total
                val bx = size.width * loopB / total
                drawRect(Accent.copy(alpha = 0.10f), Offset(ax, 0f), Size(bx - ax, size.height))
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
            drawLine(Color.White, Offset(playX, 0f), Offset(playX, size.height), 2f)
        }
    }
}

/** Bar numbers and beat ticks from the detected grid; drag to mark a loop, click to seek. */
@Composable
private fun Ruler(e: PlayerEngine, pos: Long, total: Long, modifier: Modifier, onChanged: () -> Unit) {
    val measurer = rememberTextMeasurer()
    val changed by rememberUpdatedState(onChanged)
    Canvas(
        modifier.pointerInput(e) {
            awaitEachGesture {
                val down = awaitFirstDown()
                fun at(x: Float) = (x.coerceIn(0f, size.width.toFloat()) / size.width * e.totalFrames).toLong()
                val start = at(down.position.x)
                var moved = false
                drag(down.id) {
                    it.consume()
                    val cur = at(it.position.x)
                    if (kotlin.math.abs(cur - start) > SAMPLE_RATE / 4) {
                        moved = true
                        e.loopA = minOf(start, cur)
                        e.loopB = maxOf(start, cur)
                        changed()
                    }
                }
                if (!moved) e.seek(start) else e.seek(e.loopA)
            }
        }
    ) {
        val beats = e.grid?.beats
        val style = TextStyle(color = Muted, fontSize = 10.sp)
        if (beats != null && beats.isNotEmpty()) {
            val barPx = if (beats.size > 4) size.width * (beats[4] - beats[0]) / total else size.width
            val every = when { barPx > 40 -> 1; barPx > 18 -> 2; barPx > 9 -> 4; else -> 8 }
            beats.forEachIndexed { i, b ->
                val x = size.width * b / total
                // The beat grid can run past the end of the audio; drawText also needs room on the right.
                if (x > size.width) return@forEachIndexed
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
            var s = 0L
            while (s < secs) {
                val x = size.width * s * SAMPLE_RATE / total
                drawLine(Color(0xFF4A4F57), Offset(x, size.height * 0.5f), Offset(x, size.height), 1f)
                if (x + 3 < size.width - 30) drawText(measurer, fmtSec(s), Offset(x + 3, 2f), style)
                s += 15
            }
        }
        if (e.loopA in 0 until e.loopB) {
            val ax = size.width * e.loopA / total
            val bx = size.width * e.loopB / total
            drawRect(Accent.copy(alpha = 0.35f), Offset(ax, size.height - 6), Size(bx - ax, 6f))
        }
        val px = size.width * pos / total
        val tri = androidx.compose.ui.graphics.Path().apply {
            moveTo(px - 6, 0f); lineTo(px + 6, 0f); lineTo(px, 9f); close()
        }
        drawPath(tri, Color.White)
        drawLine(Color.White, Offset(px, 0f), Offset(px, size.height), 2f)
    }
}

@Composable
private fun MetronomeLane(e: PlayerEngine, pos: Long, total: Long, onChanged: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(46.dp)) {
        Row(
            Modifier.width(HEADER_W).fillMaxHeight().background(HeaderBg).padding(start = 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(30.dp), contentAlignment = Alignment.Center) { StemIcon("metronome", if (e.metroOn) Accent else Muted) }
            Spacer(Modifier.width(8.dp))
            Text(tr("Metrônomo"), Modifier.weight(1f), fontSize = 13.sp)
            ThinSlider(e.metroGain, { e.metroGain = it; onChanged() }, Modifier.width(70.dp), color = Accent, dim = !e.metroOn)
            Spacer(Modifier.width(6.dp))
            MiniToggle(if (e.metroOn) "On" else "Off", e.metroOn, Accent) { e.metroOn = !e.metroOn; onChanged() }
        }
        Canvas(Modifier.weight(1f).fillMaxHeight().background(Color(0xFF15181B))) {
            val beats = e.grid?.beats ?: return@Canvas
            val c = if (e.metroOn) Color(0xFF5A6068) else Color(0xFF30343A)
            beats.forEachIndexed { i, b ->
                val x = size.width * b / total
                val h = if (i % 4 == 0) size.height * 0.6f else size.height * 0.3f
                drawLine(c, Offset(x, (size.height - h) / 2), Offset(x, (size.height + h) / 2), 1f)
            }
            val px = size.width * pos / total
            drawLine(Color.White, Offset(px, 0f), Offset(px, size.height), 2f)
        }
    }
}

// ---------------- Transport bar ----------------

@Composable
fun TransportBar() {
    val e = Playback.engine
    val song = Playback.song
    Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
    Row(
        Modifier.fillMaxWidth().height(72.dp).background(HeaderBg).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (e == null || song == null) {
            Text(tr("Nenhuma música tocando"), color = Muted, fontSize = 13.sp)
            return@Row
        }
        val live = rememberLive(e)
        @Suppress("UNUSED_VARIABLE") val r = Playback.revision + live.rev
        fun touched() { live.rev++; Playback.save() }

        Row(Modifier.width(300.dp).clickable { Nav.screen = Screen.Player }, verticalAlignment = Alignment.CenterVertically) {
            Cover(coverPath(song.id), Modifier.size(46.dp), 6.dp)
            Spacer(Modifier.width(10.dp))
            Column {
                Text(song.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(song.artist.ifEmpty { " " }, fontSize = 12.sp, color = Muted, maxLines = 1)
            }
        }
        Spacer(Modifier.weight(1f))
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
                    Icon(if (live.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, tr("Tocar"), Modifier.size(28.dp), tint = Color(0xFF06343A))
                }
                Spacer(Modifier.width(10.dp))
                RoundIcon(Icons.Rounded.SkipNext, tr("Próxima"), enabled = Playback.nextId() != null) { Playback.skip(true) }
                Spacer(Modifier.width(10.dp))
                val looping = e.loopA in 0 until e.loopB
                RoundIcon(Icons.Rounded.Repeat, "Loop", tint = if (looping) Accent else Muted) {
                    if (looping) { e.loopA = -1; e.loopB = -1 } else {
                        val g = e.grid?.beats
                        val p = e.position
                        // Default loop: the next 4 bars from the bar the cursor is in.
                        if (g != null && g.size > 16) {
                            val i = (g.binarySearch(p).let { if (it < 0) -it - 2 else it }.coerceAtLeast(0) / 4) * 4
                            e.loopA = g[i]; e.loopB = g[minOf(i + 16, g.size - 1)]
                        } else { e.loopA = p; e.loopB = minOf(e.totalFrames, p + SAMPLE_RATE * 10L) }
                    }
                    touched()
                }
            }
            Text(
                "${fmtSec(live.pos / SAMPLE_RATE)} / ${fmtSec(e.totalFrames / SAMPLE_RATE)}",
                fontSize = 11.sp, color = Muted,
            )
        }
        Spacer(Modifier.weight(1f))
        Row(Modifier.width(520.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            MetronomeButton(e) { touched() }
            Spacer(Modifier.width(10.dp))
            Stepper(tr("Tom"), if (e.params.semitones > 0) "+${e.params.semitones}" else "${e.params.semitones}", e.params.semitones != 0,
                onMinus = { if (e.params.semitones > -12) { e.params.semitones--; e.paramsChanged(); touched() } },
                onPlus = { if (e.params.semitones < 12) { e.params.semitones++; e.paramsChanged(); touched() } },
                onReset = { e.params.semitones = 0; e.paramsChanged(); touched() })
            Spacer(Modifier.width(10.dp))
            Stepper(tr("Velocidade"), "${(e.params.speed * 100).roundToInt()}%", e.params.speed != 1f,
                onMinus = { if (e.params.speed > 0.51f) { e.params.speed = ((e.params.speed - 0.05f) * 100).roundToInt() / 100f; e.paramsChanged(); touched() } },
                onPlus = { if (e.params.speed < 1.49f) { e.params.speed = ((e.params.speed + 0.05f) * 100).roundToInt() / 100f; e.paramsChanged(); touched() } },
                onReset = { e.params.speed = 1f; e.paramsChanged(); touched() })
            Spacer(Modifier.width(12.dp))
            Icon(Icons.Rounded.VolumeUp, null, Modifier.size(18.dp), tint = Muted)
            ThinSlider(e.params.master / 1.5f, { e.params.master = it * 1.5f; touched() }, Modifier.width(90.dp))
        }
    }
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
            Box(Modifier.size(30.dp).clickable(onClick = onMinus), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Remove, tr("Diminuir"), Modifier.size(16.dp))
            }
            Text(
                value, Modifier.width(48.dp).clickable(enabled = changed, onClick = onReset),
                fontSize = 13.sp, color = if (changed) Accent else Color.White, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Box(Modifier.size(30.dp).clickable(onClick = onPlus), contentAlignment = Alignment.Center) {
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
            Text(e.grid?.let { "${it.bpm.roundToInt()} BPM" } ?: tr("Metrônomo"), fontSize = 13.sp)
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
                ThinSlider(e.metroGain, { e.metroGain = it; onChanged() }, Modifier.fillMaxWidth(), color = Accent)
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

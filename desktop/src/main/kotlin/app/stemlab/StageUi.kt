package app.stemlab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val StagePanel = Color(0xFF0A0C0F)
private val StageKey = Color(0xFF14191E)
private val StageKeyLine = Color(0xFF2A3038)

/** Full-screen black view for playing live, readable from far away: the setlist on the left, the current song on the right. */
@Composable
fun StageScreen() {
    val e = Playback.engine
    val song = Playback.song
    @Suppress("UNUSED_VARIABLE") val rev = Playback.revision

    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).clickable(remember { MutableInteractionSource() }, indication = null) {}) {
        val low = maxHeight < 800.dp
        val panel = if (maxWidth < 1300.dp) 400.dp else 520.dp
        Row(Modifier.fillMaxSize()) {
            if (Playback.queue.size > 1) StageSetlist(Modifier.width(panel))
            Column(Modifier.weight(1f).fillMaxHeight().padding(start = 44.dp, end = 44.dp, top = if (low) 24.dp else 36.dp, bottom = if (low) 28.dp else 40.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    StageButton(Ico.close, tr("Sair do modo palco (Esc)"), 64.dp) { Nav.stage = false }
                }
                if (e == null || song == null) {
                    if (Playback.loading == null) EmptyState(Ico.stage, tr("Modo palco"), tr("Abra uma música ou toque uma setlist para usar o modo palco."))
                } else StageSong(e, song, low)
            }
        }
    }
}

@Composable
private fun StageSetlist(modifier: Modifier) {
    val q = Playback.queue
    val at = q.indexOf(Playback.song?.id)
    val list = rememberLazyListState()
    // Keep the current song in view, with the one before it above.
    LaunchedEffect(at) { if (at > 0) list.animateScrollToItem((at - 1).coerceAtLeast(0)) }
    Column(modifier.fillMaxHeight().background(StagePanel).padding(start = 24.dp, end = 24.dp, top = 36.dp)) {
        Row(Modifier.padding(start = 22.dp, end = 22.dp, bottom = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Line1(Playback.queueName, Modifier.weight(1f), 26.sp, Color.White, FontWeight.Bold)
            if (at >= 0) Line1(tr("%d de %d", at + 1, q.size), size = 22.sp, color = Muted, weight = FontWeight.SemiBold)
        }
        LazyColumn(Modifier.weight(1f), list, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(q, key = { _, id -> id }) { i, id ->
                val s = Library.get(id) ?: return@itemsIndexed
                val now = i == at
                val done = i < at
                val src = remember { MutableInteractionSource() }
                val hovered by src.collectIsHoveredAsState()
                val fg = when { now -> AccentInk; done -> Color(0xFF7F8893); else -> Color(0xFFE3E7EB) }
                Row(
                    Modifier.fillMaxWidth().height(if (now) 96.dp else 76.dp).clip(RoundedCornerShape(16.dp))
                        .background(if (now) Accent else if (hovered) Color(0xFF171C21) else Color.Transparent).hoverable(src)
                        .clickable(src, indication = null, enabled = !now) { Playback.open(id, q, Playback.queueName, play = true) }.padding(horizontal = 22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Line1("${i + 1}", Modifier.width(48.dp), 24.sp, fg, FontWeight.Bold)
                    Line1(s.title, Modifier.weight(1f), if (now) 30.sp else 26.sp, fg, if (now) FontWeight.Bold else FontWeight.SemiBold)
                    Spacer(Modifier.width(16.dp))
                    if (done) Icon(Ico.check, null, Modifier.size(26.dp), tint = fg)
                    else if (s.durationMs > 0) Line1(fmtSec(s.durationMs / 1000), size = 22.sp, color = fg, weight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.StageSong(e: PlayerEngine, song: Song, low: Boolean) {
    val total = e.totalFrames.coerceAtLeast(1)
    var dragging by remember(e) { mutableStateOf<Float?>(null) }
    val remaining by remember(e) {
        derivedStateOf { (total - (dragging?.let { (it * total).toLong() } ?: PlaybackClock.pos)).coerceAtLeast(0L) / SAMPLE_RATE }
    }
    fun touched() { Playback.revision++; Playback.save() }

    Spacer(Modifier.weight(0.6f))
    // Long names get smaller letters before they are cut.
    val size = when { song.title.length > 34 -> 52; song.title.length > 20 -> 66; else -> 84 } - if (low) 14 else 0
    Text(song.title, color = Color.White, fontSize = size.sp, fontWeight = FontWeight.Bold, lineHeight = 1.05.em, letterSpacing = (-0.02).em, maxLines = 2, overflow = TextOverflow.Ellipsis)
    if (song.artist.isNotEmpty()) Line1(song.artist, Modifier.padding(top = 10.dp), 28.sp, Muted)
    Spacer(Modifier.weight(1f))
    StageBeats(if (low) 64.dp else 86.dp)
    Spacer(Modifier.weight(1f))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        val semis = e.params.semitones
        StageStat(e.grid?.let { "${(it.bpm * e.params.speed).roundToInt()}" } ?: "–", "BPM", Modifier.weight(1f))
        StageStat(Playback.songKey?.shifted(semis)?.name ?: if (semis > 0) "+$semis" else if (semis < 0) "$semis" else "–", tr("Tom"), Modifier.weight(1f))
        StageStat(fmtSec(remaining), tr("Restante"), Modifier.weight(1f))
    }
    Spacer(Modifier.weight(1f))
    Canvas(
        Modifier.fillMaxWidth().height(36.dp).pointerInput(e) {
            awaitEachGesture {
                fun at(x: Float) = (x / this@pointerInput.size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                val down = awaitFirstDown()
                dragging = at(down.position.x)
                drag(down.id) { it.consume(); dragging = at(it.position.x) }
                dragging?.let { e.seek((it * total).toLong()) }
                dragging = null
            }
        },
    ) {
        val h = 12.dp.toPx()
        val y = (this.size.height - h) / 2
        val w = this.size.width
        val r = CornerRadius(h / 2)
        drawRoundRect(Color(0xFF1D232A), Offset(0f, y), Size(w, h), r)
        if (e.loopA in 0 until e.loopB) {
            val a = w * e.loopA / total
            drawRoundRect(AccentSoftLine, Offset(a, y), Size((w * e.loopB / total - a).coerceAtLeast(h), h), r)
        }
        val done = (dragging ?: (PlaybackClock.pos.toFloat() / total)).coerceIn(0f, 1f)
        drawRoundRect(Accent, Offset(0f, y), Size((w * done).coerceAtLeast(h), h), r)
    }
    Spacer(Modifier.weight(1f))
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val big = if (low) 80.dp else 92.dp
        val roomy = maxWidth > 860.dp
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            val playing = PlaybackClock.playing
            StageButton(Ico.prev, tr("Música anterior"), big, enabled = Playback.prevId() != null) { Playback.skip(false) }
            StageButton(if (playing) Ico.pause else Ico.play, null, big, main = true, text = if (playing) tr("Pausar") else tr("Tocar")) { e.toggle() }
            StageButton(Ico.next, tr("Próxima música"), big, enabled = Playback.nextId() != null) { Playback.skip(true) }
            Spacer(Modifier.weight(1f))
            // The instrument the user plays (Ajustes > Áudio) can be switched on and off during the show.
            val mode = Prefs.playMode
            val p = e.params
            val mine = remember(mode, p.stems) { p.stems.indices.filter { mode.mutes(p.stems[it], p.stems) } }
            if (mode != PlayMode.ALL && mine.isNotEmpty()) {
                val def = stemDef(p.stems[mine.first()])
                val muted = mine.all { p.isMuted(it) }
                val label = if (muted) tr("Sem %s", def.label.lowercase()) else tr("Com %s", def.label.lowercase())
                StageButton(null, if (roomy) null else label, big, on = !muted, text = if (roomy) label else "", stem = def.id) {
                    mine.forEach { p.setMuted(it, !muted) }
                    touched()
                }
            }
            StageButton(Ico.metronome, tr("Metrônomo"), big, on = e.metroOn) { e.metroOn = !e.metroOn; touched() }
            StageButton(Ico.loop, "Loop", big, on = e.loopA in 0 until e.loopB) { e.toggleLoop(); touched() }
        }
    }
}

/** The four beats of the bar; during the count-in the lit one shows the number. */
@Composable
private fun StageBeats(height: Dp) {
    val beat = PlaybackClock.beatInBar
    val counting = PlaybackClock.countBeat
    val running = PlaybackClock.playing || counting > 0
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        for (i in 1..4) {
            val lit = running && beat == i
            Box(
                Modifier.weight(1f).height(height).clip(RoundedCornerShape(18.dp)).background(if (!lit) StageKey else if (i == 1) Accent else Color(0xFF9DF2FA)),
                contentAlignment = Alignment.Center,
            ) { if (counting > 0 && lit) Text("$counting", fontSize = 48.sp, fontWeight = FontWeight.Bold, color = AccentInk) }
        }
    }
}

@Composable
private fun StageStat(value: String, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.Bold, lineHeight = 1.05.em, letterSpacing = (-0.02).em, maxLines = 1)
        Line1(label, size = 20.sp, color = Muted, weight = FontWeight.SemiBold)
    }
}

@Composable
private fun StageButton(
    icon: ImageVector?, tip: String?, size: Dp, main: Boolean = false, on: Boolean = false, enabled: Boolean = true,
    text: String = "", stem: String? = null, onClick: () -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val hovered by src.collectIsHoveredAsState()
    val shape = RoundedCornerShape(20.dp)
    val fg = if (main) AccentInk else if (on) AccentText else Color.White
    val bg = when {
        main -> if (hovered) Color(0xFF55E4F1) else Accent
        on -> AccentSoft
        else -> if (hovered) Color(0xFF20272E) else StageKey
    }
    Tip(tip) {
        Row(
            Modifier.height(size).widthIn(min = if (main) 184.dp else size).alpha(if (enabled) 1f else 0.35f).clip(shape).background(bg)
                .border(1.dp, if (main) Color(0xFF6CEDF7) else if (on) AccentSoftLine else StageKeyLine, shape).hoverable(src, enabled)
                .clickable(src, indication = null, enabled = enabled, onClick = onClick).padding(horizontal = if (text.isEmpty()) 0.dp else 26.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            if (stem != null) StemIcon(stem, if (on) stemDef(stem).color else Muted, 30.dp)
            else if (icon != null) Icon(icon, tip, Modifier.size(if (main) 34.dp else 30.dp), tint = fg)
            if (text.isNotEmpty()) { Spacer(Modifier.width(14.dp)); Line1(text, size = 24.sp, color = fg, weight = FontWeight.SemiBold) }
        }
    }
}

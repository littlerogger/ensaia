package app.stemlab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

private val StageBlack = Color(0xFF050608)
private val StageCard = Color(0xFF10141A)
private val StageBorder = Color(0xFF232832)

/** Full-screen OLED view for playing live: big title, 4-beat pulse bar, BPM/Key/remaining, quick toggles and next song. */
@Composable
fun StageScreen() {
    val e = Playback.engine
    val song = Playback.song
    @Suppress("UNUSED_VARIABLE") val rev = Playback.revision

    val pos = PlaybackClock.pos
    val playing = PlaybackClock.playing
    val beat = PlaybackClock.beatInBar
    val counting = PlaybackClock.countBeat

    var dragging by remember(e) { mutableStateOf<Float?>(null) }

    val q = Playback.queue
    val idx = song?.let { q.indexOf(it.id) } ?: -1
    val headerTag = buildList {
        add(tr("Modo palco").uppercase())
        if (Playback.queueName.isNotEmpty()) add(Playback.queueName.uppercase())
        if (idx >= 0 && q.size > 1) add(tr("%d de %d", idx + 1, q.size).uppercase())
    }.joinToString(" · ")

    Box(Modifier.fillMaxSize().background(StageBlack).padding(horizontal = 48.dp, vertical = 28.dp)) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            // Top bar
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(if (playing) Accent else Track))
                Spacer(Modifier.width(10.dp))
                Text(
                    headerTag,
                    Modifier.weight(1f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Muted,
                    letterSpacing = 1.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(StageCard).border(1.dp, StageBorder, CircleShape)
                        .clickable { Nav.stage = false },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Close, tr("Sair do modo palco (Esc)"), Modifier.size(22.dp), tint = Color.White) }
            }

            if (e == null || song == null) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(tr("Abra uma música ou toque uma setlist para usar o modo palco."), color = Muted, fontSize = 22.sp)
                }
                return@Column
            }

            val total = e.totalFrames.coerceAtLeast(1)
            val shown = dragging?.let { (it * total).toLong() } ?: pos
            val progress = (shown.toFloat() / total).coerceIn(0f, 1f)
            val remainingSec = ((total - shown).coerceAtLeast(0L) / SAMPLE_RATE)
            val bpmNow = e.grid?.let { (it.bpm * e.params.speed).roundToInt() }
            val keyLabel = Playback.songKey?.shifted(e.params.semitones)?.name
                ?: if (e.params.semitones == 0) "—" else (if (e.params.semitones > 0) "+${e.params.semitones}" else "${e.params.semitones}")
            val next = Playback.nextId()?.let { Library.get(it) }

            Spacer(Modifier.weight(1f))

            Text(
                song.title,
                fontSize = 68.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center,
                lineHeight = 76.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (song.artist.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(song.artist, fontSize = 26.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            Spacer(Modifier.height(34.dp))

            // 4-beat visual pulse bar
            Row(
                Modifier.fillMaxWidth(0.70f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                for (i in 1..4) {
                    val lit = beat == i && (playing || counting > 0)
                    val isDownbeat = i == 1
                    val fill = when {
                        lit && isDownbeat -> Accent
                        lit -> Color(0xFF9DF2FA)
                        else -> Color(0xFF151920)
                    }
                    Box(
                        Modifier.weight(1f).height(34.dp)
                            .drawBehind {
                                if (lit) {
                                    drawRoundRect(
                                        brush = Brush.radialGradient(
                                            listOf(Accent.copy(alpha = if (isDownbeat) 0.45f else 0.22f), Color.Transparent),
                                            center = Offset(size.width / 2f, size.height / 2f),
                                            radius = maxOf(size.width, size.height) * 0.9f,
                                        ),
                                        topLeft = Offset(-8.dp.toPx(), -8.dp.toPx()),
                                        size = Size(size.width + 16.dp.toPx(), size.height + 16.dp.toPx()),
                                        cornerRadius = CornerRadius(24.dp.toPx()),
                                    )
                                }
                            }
                            .clip(RoundedCornerShape(18.dp))
                            .background(fill)
                            .border(1.dp, if (lit) Accent else StageBorder, RoundedCornerShape(18.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (counting > 0 && lit) {
                            Text("$counting", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFF06343A))
                        }
                    }
                }
            }

            Spacer(Modifier.height(32.dp))

            // Telemetry row: BPM | TOM | RESTANTE
            Row(Modifier.fillMaxWidth(0.70f), verticalAlignment = Alignment.CenterVertically) {
                StageStat(bpmNow?.toString() ?: "—", "BPM", Modifier.weight(1f))
                Box(Modifier.width(1.dp).height(50.dp).background(StageBorder))
                StageStat(keyLabel, tr("Tom").uppercase(), Modifier.weight(1f))
                Box(Modifier.width(1.dp).height(50.dp).background(StageBorder))
                StageStat("-${fmtSec(remainingSec)}", tr("Restante").uppercase(), Modifier.weight(1f))
            }

            Spacer(Modifier.height(28.dp))

            // Interactive seek bar
            val loopAFrac = if (e.loopA >= 0) e.loopA.toFloat() / total else -1f
            val loopBFrac = if (e.loopB > e.loopA) e.loopB.toFloat() / total else -1f
            val onChangePos by rememberUpdatedState<(Float) -> Unit> { dragging = it }
            val onCommitPos by rememberUpdatedState<() -> Unit> {
                dragging?.let { e.seek((it * total).toLong()) }
                dragging = null
            }
            Box(
                Modifier.fillMaxWidth(0.78f).height(26.dp).pointerInput(e) {
                    awaitEachGesture {
                        fun at(x: Float) = (x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                        val down = awaitFirstDown()
                        onChangePos(at(down.position.x))
                        drag(down.id) { it.consume(); onChangePos(at(it.position.x)) }
                        onCommitPos()
                    }
                },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.fillMaxWidth().height(8.dp)) {
                    val h = size.height
                    val w = size.width
                    val r = CornerRadius(h / 2f)
                    drawRoundRect(Color(0xFF1D222B), size = Size(w, h), cornerRadius = r)
                    if (loopAFrac >= 0f && loopBFrac > loopAFrac) {
                        drawRoundRect(
                            Accent.copy(alpha = 0.35f),
                            topLeft = Offset(loopAFrac * w, 0f),
                            size = Size(((loopBFrac - loopAFrac) * w).coerceAtLeast(4f), h),
                            cornerRadius = r,
                        )
                    }
                    val px = progress * w
                    drawRoundRect(Accent, size = Size(px.coerceAtLeast(h), h), cornerRadius = r)
                    drawCircle(Accent, 7.dp.toPx(), Offset(px.coerceIn(7.dp.toPx(), (w - 7.dp.toPx()).coerceAtLeast(7.dp.toPx())), h / 2f))
                }
            }

            Spacer(Modifier.height(18.dp))

            // Quick live toggles: Metronome, Loop, PlayMode stem toggle
            val mode = Prefs.playMode
            val p = e.params
            val modeStemIndices = remember(mode, p.stems) { p.stems.indices.filter { mode.mutes(p.stems[it], p.stems) } }
            val modeStemId = modeStemIndices.firstOrNull()?.let { p.stems[it] }
            val modeMutedNow = modeStemIndices.isNotEmpty() && modeStemIndices.all { p.isMuted(it) }
            val modeColor = modeStemId?.let { stemDef(it).color } ?: Accent
            val looping = e.loopA in 0 until e.loopB

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                StageQuickPill(
                    active = e.metroOn,
                    activeColor = Accent,
                    onClick = { e.metroOn = !e.metroOn; Playback.revision++; Playback.save() },
                ) {
                    MetronomeIcon(if (e.metroOn) Accent else Muted, Modifier.size(16.dp))
                    Spacer(Modifier.width(7.dp))
                    Text(tr("Metrônomo"), fontSize = 13.sp, color = if (e.metroOn) Color.White else Muted)
                }

                StageQuickPill(
                    active = looping,
                    activeColor = Accent,
                    onClick = {
                        if (looping) { e.loopA = -1; e.loopB = -1 } else {
                            val g = e.grid?.beats
                            val cur = e.position
                            if (g != null && g.size > 16) {
                                val i = (g.binarySearch(cur).let { if (it < 0) -it - 2 else it }.coerceAtLeast(0) / 4) * 4
                                e.loopA = g[i]; e.loopB = g[minOf(i + 16, g.size - 1)]
                            } else { e.loopA = cur; e.loopB = minOf(e.totalFrames, cur + SAMPLE_RATE * 10L) }
                        }
                        Playback.revision++; Playback.save()
                    },
                ) {
                    Icon(Icons.Rounded.Repeat, null, Modifier.size(17.dp), tint = if (looping) Accent else Muted)
                    Spacer(Modifier.width(7.dp))
                    Text("Loop", fontSize = 13.sp, color = if (looping) Color.White else Muted)
                }

                if (mode != PlayMode.ALL && modeStemId != null) {
                    val def = stemDef(modeStemId)
                    StageQuickPill(
                        active = !modeMutedNow,
                        activeColor = modeColor,
                        onClick = {
                            val mute = !modeMutedNow
                            modeStemIndices.forEach { p.setMuted(it, mute) }
                            Playback.revision++; Playback.save()
                        },
                    ) {
                        StemIcon(modeStemId, if (!modeMutedNow) modeColor else Muted, Modifier.size(17.dp))
                        Spacer(Modifier.width(7.dp))
                        Text(
                            if (modeMutedNow) tr("Sem %s", def.label) else tr("Com %s", def.label),
                            fontSize = 13.sp,
                            color = if (!modeMutedNow) Color.White else Muted,
                        )
                    }
                }
            }

            Spacer(Modifier.weight(1f))

            // Transport controls
            Row(verticalAlignment = Alignment.CenterVertically) {
                val hasPrev = Playback.prevId() != null
                Box(
                    Modifier.size(64.dp).clip(CircleShape).clickable(enabled = hasPrev) { Playback.skip(false) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.SkipPrevious, tr("Música anterior"), Modifier.size(44.dp), tint = if (hasPrev) Color.White else Muted.copy(alpha = 0.3f))
                }
                Spacer(Modifier.width(28.dp))
                Box(
                    Modifier.size(94.dp).clip(CircleShape).background(Accent).clickable { e.toggle() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, tr("Tocar"), Modifier.size(58.dp), tint = Color(0xFF06343A))
                }
                Spacer(Modifier.width(28.dp))
                Box(
                    Modifier.size(64.dp).clip(CircleShape).clickable(enabled = next != null) { Playback.skip(true) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.SkipNext, tr("Próxima música"), Modifier.size(44.dp), tint = if (next != null) Color.White else Muted.copy(alpha = 0.3f))
                }
            }

            Spacer(Modifier.height(22.dp))

            if (next != null) {
                Row(
                    Modifier.widthIn(max = 620.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(StageCard)
                        .border(1.dp, StageBorder, RoundedCornerShape(14.dp))
                        .clickable { Playback.skip(true) }
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (q.size > 1) tr("Próxima da setlist").uppercase() else tr("Próxima").uppercase(),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Accent,
                            letterSpacing = 0.8.sp,
                        )
                        Spacer(Modifier.height(2.dp))
                        val meta = listOfNotNull(
                            next.title,
                            next.bpm.takeIf { it > 0f }?.let { "${it.roundToInt()} BPM" },
                            next.key.ifEmpty { null },
                        ).joinToString(" · ")
                        Text(meta, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.Rounded.SkipNext, tr("Próxima música"), Modifier.size(22.dp), tint = Muted)
                }
            } else if (idx >= 0 && q.size > 1) {
                Text(tr("Última música da setlist"), fontSize = 18.sp, color = Muted)
            }

            Spacer(Modifier.height(14.dp))
            Text(
                tr("Espaço: tocar/pausar   ·   ← →: música anterior/próxima   ·   M: metrônomo   ·   L: loop   ·   Esc: sair"),
                fontSize = 13.sp,
                color = Muted.copy(alpha = 0.65f),
            )
        }
    }
}

@Composable
private fun StageStat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 54.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Muted, letterSpacing = 1.sp)
    }
}

@Composable
private fun StageQuickPill(
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Row(
        Modifier.clip(RoundedCornerShape(10.dp))
            .background(if (active) activeColor.copy(alpha = 0.16f) else StageCard)
            .border(1.dp, if (active) activeColor else StageBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

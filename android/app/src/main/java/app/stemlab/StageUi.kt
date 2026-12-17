package app.stemlab

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val StageBlack = Color(0xFF050608)
private val StageCard = Color(0xFF10141A)
private val StageBorder = Color(0xFF232832)

/**
 * High-contrast OLED Stage Mode for live gigs and rehearsals on a stand.
 * Displays huge song title, 4-beat visual pulse bar, BPM/Key/remaining time,
 * next song card, and error-proof transport + quick live toggles.
 */
@Composable
fun StageScreen(songId: String, engine: PlayerEngine, onExit: () -> Unit) {
    KeepScreenOn()
    BackHandler(onBack = onExit)

    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val songs by Library.songs.collectAsState()
    val song = songs.firstOrNull { it.id == songId }
    val dir = remember(songId) { Library.dir(ctx, songId) }

    var position by remember(engine) { mutableLongStateOf(engine.position) }
    var playing by remember(engine) { mutableStateOf(engine.playing) }
    var beat by remember(engine) { mutableIntStateOf(0) }
    var counting by remember(engine) { mutableIntStateOf(0) }
    var dragging by remember(engine) { mutableStateOf<Float?>(null) }
    var tick by remember(engine) { mutableIntStateOf(0) }

    LaunchedEffect(engine) {
        while (true) {
            position = engine.position
            playing = engine.playing
            beat = engine.currentBeatInBar()
            counting = engine.countBeat
            delay(40)
        }
    }

    var key by remember(engine) { mutableStateOf<MusicKey?>(null) }
    LaunchedEffect(engine) {
        key = withContext(Dispatchers.Default) { Keys.load(dir) ?: runCatching { Keys.analyze(dir) }.getOrNull() }
    }

    tick
    Playback.revision
    val p = engine.params
    val total = engine.totalFrames.coerceAtLeast(1)
    val shown = dragging?.let { (it * total).toLong() } ?: position
    val progress = (shown.toFloat() / total).coerceIn(0f, 1f)
    val remainingSec = ((total - shown).coerceAtLeast(0) / SAMPLE_RATE)
    val bpmNow = engine.grid?.let { Math.round(it.bpm * p.speed) }
    val keyLabel = key?.shifted(p.semitones)?.name ?: if (p.semitones == 0) "—" else (if (p.semitones > 0) "+${p.semitones}" else "${p.semitones}")

    val queueIdx = Playback.queue.indexOf(songId)
    val nextId = Playback.neighbor(1, songId)
    val nextSong = nextId?.let { id -> songs.firstOrNull { it.id == id } }
    val nextBpm = nextId?.let { rememberBpm(it) }
    val nextKey = nextId?.let { rememberKey(it) }

    // Identify the stem(s) matching the user's current PlayMode for quick on-stage mute toggle.
    val mode = Playback.playMode
    val modeStemIndices = remember(mode, p.stems) {
        p.stems.indices.filter { mode.mutes(p.stems[it], p.stems) }
    }
    val modeStemId = modeStemIndices.firstOrNull()?.let { p.stems[it] }
    val modeMutedNow = modeStemIndices.isNotEmpty() && modeStemIndices.all { p.isMuted(it) }
    val modeColor = modeStemId?.let { stemColor(it, p.stems) } ?: Accent

    val headerTag = buildList {
        add(tr("Modo palco").uppercase())
        if (Playback.queueName.isNotEmpty()) add(Playback.queueName.uppercase())
        if (queueIdx >= 0 && Playback.queue.size > 1) add(tr("%d de %d", queueIdx + 1, Playback.queue.size).uppercase())
    }.joinToString(" · ")

    Box(
        Modifier.fillMaxSize().background(StageBlack).statusBarsPadding().navigationBarsPadding()
            .padding(horizontal = if (landscape) 28.dp else 20.dp, vertical = if (landscape) 12.dp else 14.dp),
    ) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            // Top bar
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(if (playing) Accent else Track))
                Spacer(Modifier.width(10.dp))
                Text(
                    headerTag, Modifier.weight(1f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    color = Muted, letterSpacing = 1.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(StageCard).border(1.dp, StageBorder, CircleShape)
                        .clickable(onClick = onExit),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Close, tr("Fechar"), Modifier.size(20.dp), tint = Color.White) }
            }

            Spacer(Modifier.weight(if (landscape) 0.5f else 0.9f))

            // Title & artist
            Text(
                song?.title ?: "",
                fontSize = if (landscape) 28.sp else 34.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = TextAlign.Center,
                lineHeight = if (landscape) 32.sp else 39.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!song?.artist.isNullOrEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    song!!.artist, fontSize = if (landscape) 15.sp else 17.sp, color = Muted,
                    textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(if (landscape) 14.dp else 26.dp))

            // 4-beat visual pulse bar
            Row(
                Modifier.fillMaxWidth(if (landscape) 0.72f else 1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                        Modifier.weight(1f).height(if (landscape) 28.dp else 40.dp)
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
                            .clip(RoundedCornerShape(20.dp))
                            .background(fill)
                            .border(1.dp, if (lit) Accent else StageBorder, RoundedCornerShape(20.dp)),
                    )
                }
            }

            Spacer(Modifier.height(if (landscape) 14.dp else 28.dp))

            // Telemetry row: BPM | KEY | REMAINING
            Row(
                Modifier.fillMaxWidth(if (landscape) 0.72f else 1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StageStat(bpmNow?.toString() ?: "—", "BPM", Modifier.weight(1f), landscape)
                Box(Modifier.width(1.dp).height(if (landscape) 36.dp else 46.dp).background(StageBorder))
                StageStat(keyLabel, tr("Tom").uppercase(), Modifier.weight(1f), landscape)
                Box(Modifier.width(1.dp).height(if (landscape) 36.dp else 46.dp).background(StageBorder))
                StageStat("-${fmtSec(remainingSec)}", tr("Restante").uppercase(), Modifier.weight(1f), landscape)
            }

            Spacer(Modifier.height(if (landscape) 14.dp else 24.dp))

            // Interactive progress bar
            val loopAFrac = if (engine.loopA >= 0) engine.loopA.toFloat() / total else -1f
            val loopBFrac = if (engine.loopB > engine.loopA) engine.loopB.toFloat() / total else -1f
            Box(
                Modifier.fillMaxWidth().height(26.dp).seekGesture(
                    onChange = { dragging = it },
                    onFinish = {
                        dragging?.let { engine.seek((it * total).toLong()) }
                        dragging = null
                    },
                ),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(8.dp)) {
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

            if (nextSong != null && !landscape) {
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(StageCard)
                        .border(1.dp, StageBorder, RoundedCornerShape(16.dp))
                        .clickable { Playback.skipNext() }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (Playback.queue.size > 1) tr("Próxima da setlist").uppercase() else tr("Próxima").uppercase(),
                            fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Accent, letterSpacing = 0.8.sp,
                        )
                        Spacer(Modifier.height(3.dp))
                        val meta = listOfNotNull(nextSong.title, nextBpm?.let { "$it BPM" }, nextKey?.name).joinToString(" · ")
                        Text(meta, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.Rounded.SkipNext, tr("Próxima"), Modifier.size(24.dp), tint = Muted)
                }
            }

            Spacer(Modifier.weight(1f))

            // Transport controls
            val hasNext = nextId != null
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(if (landscape) 50.dp else 58.dp).clip(CircleShape).background(StageCard)
                        .border(1.dp, StageBorder, CircleShape)
                        .clickable { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); Playback.skipPrev() },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.SkipPrevious, tr("Anterior"), Modifier.size(30.dp), tint = Color.White) }
                Spacer(Modifier.width(24.dp))
                Box(
                    Modifier.size(if (landscape) 64.dp else 80.dp)
                        .drawBehind {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    listOf(Accent.copy(alpha = 0.35f), Color.Transparent),
                                    radius = size.width * 0.78f,
                                ),
                            )
                        }
                        .clip(CircleShape).background(Accent)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (engine.playing) engine.pause() else engine.play()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        tr("Tocar"),
                        Modifier.size(if (landscape) 36.dp else 46.dp),
                        tint = Color(0xFF04342C),
                    )
                }
                Spacer(Modifier.width(24.dp))
                Box(
                    Modifier.size(if (landscape) 50.dp else 58.dp).clip(CircleShape).background(StageCard)
                        .border(1.dp, StageBorder, CircleShape)
                        .clickable(enabled = hasNext) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); Playback.skipNext() },
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.SkipNext, tr("Próxima"), Modifier.size(30.dp), tint = if (hasNext) Color.White else Track) }
            }

            Spacer(Modifier.height(if (landscape) 12.dp else 18.dp))

            // Quick live toggle pills
            Row(
                Modifier.fillMaxWidth(if (landscape) 0.72f else 1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val metroOn = engine.metroOn && engine.grid != null
                StagePill(
                    label = if (metroOn) tr("Metrônomo ON") else tr("Metrônomo OFF"),
                    active = metroOn,
                    accent = Accent,
                    enabled = engine.grid != null,
                    modifier = Modifier.weight(1f),
                    icon = { Icon(Icons.Rounded.GraphicEq, null, Modifier.size(18.dp), tint = if (metroOn) Accent else Muted) },
                ) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    engine.metroOn = !engine.metroOn
                    tick++
                }

                if (modeStemId != null) {
                    val stemName = stemLabel(modeStemId, p.stems)
                    StagePill(
                        label = if (modeMutedNow) tr("Sem %s", stemName) else tr("Com %s", stemName),
                        active = modeMutedNow,
                        accent = modeColor,
                        modifier = Modifier.weight(1f),
                        icon = { StemBadgeIcon(modeStemId, p.stems, if (modeMutedNow) modeColor else Muted, StageCard) },
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val nextMute = !modeMutedNow
                        modeStemIndices.forEach { p.setMuted(it, nextMute) }
                        tick++
                    }
                } else {
                    val loopOn = engine.loopA >= 0 && engine.loopB > engine.loopA
                    StagePill(
                        label = if (loopOn) tr("Loop ON") else tr("Loop 4 comp."),
                        active = loopOn,
                        accent = Accent,
                        modifier = Modifier.weight(1f),
                        icon = { Icon(Icons.Rounded.Repeat, null, Modifier.size(18.dp), tint = if (loopOn) Accent else Muted) },
                    ) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (loopOn) { engine.loopA = -1; engine.loopB = -1 } else engine.setLoopBars(4)
                        tick++
                    }
                }
            }
        }

        // Giant count-in overlay
        if (counting > 0) {
            Box(
                Modifier.align(Alignment.Center).size(200.dp).clip(CircleShape)
                    .background(Color(0xF2050608)).border(3.dp, Accent, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text("$counting", fontSize = 112.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }
    }
}

@Composable
private fun StageStat(value: String, label: String, modifier: Modifier, compact: Boolean) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            fontSize = if (compact) 28.sp else 36.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
        )
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Muted, letterSpacing = 1.sp)
    }
}

@Composable
private fun StagePill(
    label: String,
    active: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    Row(
        modifier.height(48.dp).clip(RoundedCornerShape(24.dp))
            .background(if (active) accent.copy(alpha = 0.14f) else StageCard)
            .border(1.dp, if (active) accent.copy(alpha = 0.7f) else StageBorder, RoundedCornerShape(24.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Spacer(Modifier.width(8.dp))
        Text(
            label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            color = if (!enabled) Track else if (active) accent else Color.White,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun StemBadgeIcon(id: String, stems: List<String>, tint: Color, hole: Color, modifier: Modifier = Modifier.size(18.dp)) {
    when (id) {
        "vocals" -> Icon(androidx.compose.material.icons.Icons.Outlined.Mic, null, modifier, tint = tint)
        "backing" -> Icon(androidx.compose.material.icons.Icons.Rounded.RecordVoiceOver, null, modifier, tint = tint)
        "piano" -> Icon(androidx.compose.material.icons.Icons.Rounded.Piano, null, modifier, tint = tint)
        "drums" -> DrumIcon(tint, modifier)
        "bass" -> BassIcon(tint, modifier, hole = hole)
        "other" -> if ("guitar" in stems) Icon(androidx.compose.material.icons.Icons.Rounded.Tune, null, modifier, tint = tint)
        else GuitarIcon(tint, modifier, hole = hole)
        else -> GuitarIcon(tint, modifier, hole = hole)
    }
}

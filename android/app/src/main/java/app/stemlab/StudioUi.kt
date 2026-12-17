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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

/** Width of the name, mute/solo and volume column at the left of each lane. */
val LANE_HEAD = 148.dp
val LANE_HEAD_LANDSCAPE = 184.dp
val LaneBg = Color(0xFF1A1D21)

/** Tap or drag across the song to move the playhead; [onChange] gets 0..1, [onFinish] runs on release. */
fun Modifier.seekGesture(onChange: (Float) -> Unit, onFinish: () -> Unit): Modifier = composed {
    val change by rememberUpdatedState(onChange)
    val finish by rememberUpdatedState(onFinish)
    pointerInput(Unit) {
        awaitEachGesture {
            fun at(x: Float) = (x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
            val down = awaitFirstDown()
            change(at(down.position.x))
            drag(down.id) {
                it.consume()
                change(at(it.position.x))
            }
            finish()
        }
    }
}

/**
 * One stem's waveform across the whole song. Reads [progressProvider] and [levelProvider] inside
 * the draw phase so 20 fps playback updates do not recompose the full player tree.
 */
@Composable
fun LaneWave(
    peaks: FloatArray?,
    color: Color,
    progressProvider: () -> Float,
    scale: Float,
    silent: Boolean,
    levelProvider: () -> Float,
    loopStart: Float,
    loopEnd: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val mid = h / 2
        val progress = progressProvider()
        val level = levelProvider()

        drawRect(color.copy(alpha = if (silent) 0.02f else 0.07f))
        if (loopStart >= 0f) {
            val end = if (loopEnd > loopStart) loopEnd else progress
            val x1 = loopStart * w
            val x2 = maxOf(x1 + 2f, end * w)
            drawRect(Accent.copy(alpha = 0.14f), Offset(x1, 0f), Size(x2 - x1, h))
            drawLine(Accent.copy(alpha = 0.55f), Offset(x1, 0f), Offset(x1, h), 1.dp.toPx())
            if (loopEnd > loopStart) {
                drawLine(Accent.copy(alpha = 0.55f), Offset(x2, 0f), Offset(x2, h), 1.dp.toPx())
            }
        }
        val px = progress * w
        if (peaks == null) {
            drawLine(color.copy(alpha = 0.3f), Offset(0f, mid), Offset(w, mid), 1.dp.toPx())
        } else {
            val n = peaks.size
            val col = w / n
            val stroke = maxOf(1f, col * 0.72f)
            val amp = (mid - 3.dp.toPx()) * scale.coerceIn(0.08f, 1f)
            val played = if (silent) Color(0xFF555A61) else color
            val ahead = if (silent) Color(0xFF34383E) else color.copy(alpha = 0.45f)
            for (b in 0 until n) {
                val x = b * col + col / 2
                val a = maxOf(peaks[b] * amp, 0.6f)
                drawLine(if (x <= px) played else ahead, Offset(x, mid - a), Offset(x, mid + a), stroke)
            }
        }
        // Level meter on the left edge, so you can see the stem is sounding
        if (!silent && level > 0.01f) {
            val m = kotlin.math.sqrt(level.coerceIn(0f, 1f)) * (h - 4.dp.toPx())
            drawRoundRect(
                color,
                Offset(1.dp.toPx(), h - 2.dp.toPx() - m),
                Size(3.dp.toPx(), m),
                CornerRadius(1.5.dp.toPx()),
            )
        }
        drawLine(Color.White, Offset(px, 0f), Offset(px, h), 1.5.dp.toPx())
    }
}

/**
 * Interactive ruler over the lanes: shows minutes (or bar numbers when [showBars] is true and [grid] exists),
 * playhead, and draggable A / B loop handles whenever a loop is active.
 */
@Composable
fun TimeRuler(
    total: Long,
    progressProvider: () -> Float,
    loopStart: Float,
    loopEnd: Float,
    onSeekChange: (Float) -> Unit,
    onSeekFinish: () -> Unit,
    onLoopChange: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
    grid: BeatGrid? = null,
    showBars: Boolean = false,
) {
    val measurer = rememberTextMeasurer()
    val style = TextStyle(fontSize = 10.sp, color = Muted)
    val handleStyle = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF04342C))
    val seekChange by rememberUpdatedState(onSeekChange)
    val seekFinish by rememberUpdatedState(onSeekFinish)
    val loopChange by rememberUpdatedState(onLoopChange)
    val curLoopStart by rememberUpdatedState(loopStart)
    val curLoopEnd by rememberUpdatedState(loopEnd)
    val haptic = LocalHapticFeedback.current

    Canvas(
        modifier.pointerInput(Unit) {
            awaitEachGesture {
                val w = size.width.coerceAtLeast(1).toFloat()
                fun at(x: Float) = (x / w).coerceIn(0f, 1f)
                val down = awaitFirstDown()
                val hitSlop = 24.dp.toPx()
                val ls = curLoopStart
                val le = curLoopEnd
                val hasLoop = ls >= 0f && le > ls
                val target = when {
                    hasLoop && abs(down.position.x - ls * w) <= hitSlop -> 1 // drag A
                    hasLoop && abs(down.position.x - le * w) <= hitSlop -> 2 // drag B
                    else -> 0 // normal seek
                }
                if (target != 0) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    var a = ls
                    var b = le
                    val minSpan = 0.02f
                    drag(down.id) {
                        it.consume()
                        val v = at(it.position.x)
                        if (target == 1) a = v.coerceIn(0f, (b - minSpan).coerceAtLeast(0f))
                        else b = v.coerceIn((a + minSpan).coerceAtMost(1f), 1f)
                        loopChange(a, b)
                    }
                } else {
                    seekChange(at(down.position.x))
                    drag(down.id) {
                        it.consume()
                        seekChange(at(it.position.x))
                    }
                    seekFinish()
                }
            }
        }
    ) {
        val w = size.width
        val h = size.height
        val progress = progressProvider()
        val beats = grid?.beats

        if (showBars && beats != null && beats.size >= 8 && total > 0) {
            val totalBars = beats.size / 4
            val minGap = 32.dp.toPx()
            val barStep = listOf(1, 2, 4, 8, 16, 32).firstOrNull { step ->
                val avgBarW = w * step / totalBars.coerceAtLeast(1)
                avgBarW >= minGap
            } ?: 32
            var bar = 0
            while (bar * 4 < beats.size) {
                val x = w * beats[bar * 4].toFloat() / total.toFloat()
                val major = bar % barStep == 0
                if (major || barStep <= 4) {
                    drawLine(Track, Offset(x, if (major) h * 0.45f else h * 0.72f), Offset(x, h), 1f)
                }
                if (major) {
                    val label = measurer.measure("${bar + 1}", style)
                    if (x + 2.dp.toPx() + label.size.width <= w) {
                        drawText(label, topLeft = Offset(x + 2.dp.toPx(), 0f))
                    }
                }
                bar++
            }
        } else {
            val secs = (total / SAMPLE_RATE).coerceAtLeast(1)
            val minGap = 36.dp.toPx()
            val step = listOf(15L, 30L, 60L, 120L).firstOrNull { w * it / secs >= minGap } ?: 300L
            val minor = step / 3
            var t = 0L
            while (t < secs) {
                val x = w * t / secs
                val major = t % step == 0L
                drawLine(Track, Offset(x, if (major) h * 0.5f else h * 0.75f), Offset(x, h), 1f)
                if (major) {
                    val label = measurer.measure(fmtSec(t), style)
                    if (x + 2.dp.toPx() + label.size.width <= w) drawText(label, topLeft = Offset(x + 2.dp.toPx(), 0f))
                }
                t += minor
            }
        }

        // Loop bar + draggable A / B handles
        if (loopStart >= 0f) {
            val end = if (loopEnd > loopStart) loopEnd else progress
            val x1 = loopStart * w
            val x2 = maxOf(x1 + 2f, end * w)
            val barH = if (loopEnd > loopStart) 16.dp.toPx() else 4.dp.toPx()
            val barY = h - barH
            drawRoundRect(
                Accent.copy(alpha = if (loopEnd > loopStart) 0.92f else 0.55f),
                Offset(x1, barY),
                Size((x2 - x1).coerceAtLeast(4f), barH),
                CornerRadius(4.dp.toPx()),
            )
            if (loopEnd > loopStart) {
                val badgeW = 16.dp.toPx()
                val labelA = measurer.measure("A", handleStyle)
                val labelB = measurer.measure("B", handleStyle)
                // Handle A
                val ax = (x1 - badgeW / 2f).coerceIn(0f, (w - badgeW).coerceAtLeast(0f))
                drawRoundRect(Accent, Offset(ax, barY), Size(badgeW, barH), CornerRadius(4.dp.toPx()))
                drawText(labelA, topLeft = Offset(ax + (badgeW - labelA.size.width) / 2f, barY + (barH - labelA.size.height) / 2f))
                // Handle B
                val bx = (x2 - badgeW / 2f).coerceIn(0f, (w - badgeW).coerceAtLeast(0f))
                if (bx - ax >= badgeW * 0.85f) {
                    drawRoundRect(Accent, Offset(bx, barY), Size(badgeW, barH), CornerRadius(4.dp.toPx()))
                    drawText(labelB, topLeft = Offset(bx + (badgeW - labelB.size.width) / 2f, barY + (barH - labelB.size.height) / 2f))
                }
            }
        }

        // Playhead marker
        val px = progress * w
        val s = 5.dp.toPx()
        drawPath(Path().apply { moveTo(px - s, h - s * 1.4f); lineTo(px + s, h - s * 1.4f); lineTo(px, h); close() }, Color.White)
    }
}

/** Four tiny beat-pulse lights showing beats 1..4 of the current bar. */
@Composable
fun BeatDots(beat: Int, active: Boolean, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 1..4) {
            val lit = active && beat == i
            val col = when {
                lit && i == 1 -> Accent
                lit -> Color.White
                else -> Track.copy(alpha = 0.65f)
            }
            Box(Modifier.size(if (lit && i == 1) 6.dp else 5.dp).clip(CircleShape).background(col))
        }
    }
}

/** Compact mini waveform progress bar used inside the Library "Continue playing" card. */
@Composable
fun MiniWaveformProgress(peaks: FloatArray?, progress: Float, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val mid = h / 2f
        val bars = 64
        val step = w / bars
        val stroke = maxOf(1.5.dp.toPx(), step * 0.48f)
        val px = progress.coerceIn(0f, 1f) * w
        for (i in 0 until bars) {
            val amp = if (peaks != null && peaks.isNotEmpty()) {
                val pIdx = (i * peaks.size / bars).coerceIn(0, peaks.lastIndex)
                peaks[pIdx].coerceIn(0.12f, 1f)
            } else {
                // Clean placeholder wave envelope while peaks load
                val t = i / bars.toFloat()
                (0.25f + 0.55f * abs(kotlin.math.sin(t * 17f) * kotlin.math.cos(t * 7f))).coerceIn(0.15f, 0.9f)
            }
            val x = i * step + step / 2f
            val a = amp * (mid - 1.dp.toPx())
            drawLine(
                if (x <= px) Accent else Track.copy(alpha = 0.7f),
                Offset(x, mid - a),
                Offset(x, mid + a),
                stroke,
                StrokeCap.Round,
            )
        }
    }
}

/** Flat button in the row under the transport: key, tempo, export. */
@Composable
fun StudioChip(label: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(44.dp).clip(RoundedCornerShape(12.dp))
            .background(if (on) Accent.copy(alpha = 0.16f) else Panel)
            .then(if (on) Modifier.border(1.dp, Accent.copy(alpha = 0.55f), RoundedCornerShape(12.dp)) else Modifier)
            .clickable(onClick = onClick).padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 14.sp, color = if (on) Accent else Color.White, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

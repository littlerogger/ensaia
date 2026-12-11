package app.stemlab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Width of the name, mute/solo and volume column at the left of each lane. */
val LANE_HEAD = 132.dp
val LaneBg = Color(0xFF1A1D21)

/** Tap or drag across the song to move the playhead; [onChange] gets 0..1, [onFinish] runs on release. */
fun Modifier.seekGesture(onChange: (Float) -> Unit, onFinish: () -> Unit): Modifier = composed {
    val change by rememberUpdatedState(onChange)
    val finish by rememberUpdatedState(onFinish)
    pointerInput(Unit) {
        awaitEachGesture {
            fun at(x: Float) = (x / size.width).coerceIn(0f, 1f)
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
 * One stem's waveform across the whole song. What was already played is drawn in full colour;
 * the height follows the stem's volume and a muted stem goes grey. Positions are 0..1 of the song.
 */
@Composable
fun LaneWave(
    peaks: FloatArray?,
    color: Color,
    progress: Float,
    scale: Float,
    silent: Boolean,
    level: Float,
    loopStart: Float,
    loopEnd: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val mid = h / 2
        drawRect(color.copy(alpha = if (silent) 0.02f else 0.07f))
        if (loopStart >= 0) {
            val end = if (loopEnd > loopStart) loopEnd else progress
            drawRect(Accent.copy(alpha = 0.14f), Offset(loopStart * w, 0f), Size(((end - loopStart) * w).coerceAtLeast(2f), h))
        }
        val px = progress * w
        if (peaks == null) {
            drawLine(color.copy(alpha = 0.3f), Offset(0f, mid), Offset(w, mid), 1.dp.toPx())
        } else {
            val n = peaks.size
            val col = w / n
            val stroke = maxOf(1f, col * 0.7f)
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
            val m = kotlin.math.sqrt(level.coerceIn(0f, 1f)) * h
            drawRect(color, Offset(0f, h - m), Size(3.dp.toPx(), m))
        }
        drawLine(Color.White, Offset(px, 0f), Offset(px, h), 1.5.dp.toPx())
    }
}

/** Minutes over the lanes, with the playhead and the loop marked. */
@Composable
fun TimeRuler(total: Long, progress: Float, loopStart: Float, loopEnd: Float, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val style = TextStyle(fontSize = 10.sp, color = Muted)
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        if (loopStart >= 0) {
            val end = if (loopEnd > loopStart) loopEnd else progress
            drawRect(Accent.copy(alpha = 0.5f), Offset(loopStart * w, h - 4.dp.toPx()), Size(((end - loopStart) * w).coerceAtLeast(2f), 4.dp.toPx()))
        }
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
        // Playhead marker
        val px = progress * w
        val s = 5.dp.toPx()
        drawPath(Path().apply { moveTo(px - s, h - s * 1.4f); lineTo(px + s, h - s * 1.4f); lineTo(px, h); close() }, Color.White)
    }
}

/** Flat button in the row under the transport: key, tempo, export. */
@Composable
fun StudioChip(label: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.height(44.dp).clip(RoundedCornerShape(12.dp))
            .background(if (on) Accent.copy(alpha = 0.18f) else Panel).clickable(onClick = onClick).padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 14.sp, color = if (on) Accent else Color.White, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

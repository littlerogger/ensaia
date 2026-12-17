package app.stemlab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

// Same palette as the phone app.
val Bg = Color(0xFF131519)
val Rail = Color(0xFF0E1013)
val Panel = Color(0xFF2A2D31)
val Surface = Color(0xFF1A1D21)
val HeaderBg = Color(0xFF181B1F)
val Line = Color(0xFF24282D)
val Muted = Color(0xFF8B9097)
val Track = Color(0xFF4A4F57)
val Accent = Color(0xFF00D8E8)
val AccentDim = Color(0xFF1F6E78)
val Danger = Color(0xFFFF5A52)
val CardBg = Color(0xFF1C1F24)

fun fmtSec(s: Long): String = "%d:%02d".format(s / 60, s % 60)

private val bitmapCache = object : LinkedHashMap<String, ImageBitmap>(64, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?) = size > 150
}

/** Loads an image from a file path or an http(s) address, cached in memory. */
@Composable
fun rememberImage(src: String?): ImageBitmap? {
    val state = produceState(initialValue = src?.let { synchronized(bitmapCache) { bitmapCache[it] } }, src) {
        if (value == null && src != null) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = if (src.startsWith("http")) YouTube.fetchBytes(src) else File(src).takeIf { it.exists() }?.readBytes()
                    bytes?.let { org.jetbrains.skia.Image.makeFromEncoded(it).toComposeImageBitmap() }
                        ?.also { synchronized(bitmapCache) { bitmapCache[src] = it } }
                }.getOrNull()
            }
        }
    }
    return state.value
}

fun coverPath(id: String): String? = File(Library.dir(id), Library.COVER).takeIf { it.exists() }?.path

@Composable
fun Cover(src: String?, modifier: Modifier = Modifier, corner: Dp = 8.dp) {
    val img = rememberImage(src)
    Box(modifier.clip(RoundedCornerShape(corner)).background(Panel), contentAlignment = Alignment.Center) {
        if (img != null) Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Icon(Icons.Rounded.GraphicEq, null, tint = Muted)
    }
}

@Composable
fun Tag(text: String, modifier: Modifier = Modifier, color: Color = Color.White, bg: Color = Panel) {
    Text(
        text, modifier.clip(RoundedCornerShape(6.dp)).background(bg).padding(horizontal = 7.dp, vertical = 2.dp),
        fontSize = 12.sp, color = color, maxLines = 1,
    )
}

/** Rounded button used across the app. */
@Composable
fun Pill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    primary: Boolean = false,
    active: Boolean = false,
    enabled: Boolean = true,
) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val bg = when {
        primary -> Accent
        active -> AccentDim
        hovered -> Color(0xFF33373C)
        else -> Panel
    }
    Row(
        modifier.clip(RoundedCornerShape(8.dp)).background(bg).hoverable(hover)
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val fg = if (primary) Color(0xFF06343A) else if (enabled) Color.White else Muted
        if (icon != null) {
            Icon(icon, null, Modifier.size(17.dp), tint = fg)
            if (text.isNotEmpty()) Spacer(Modifier.width(6.dp))
        }
        if (text.isNotEmpty()) Text(text, fontSize = 13.sp, color = fg, fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Normal)
    }
}

/** Small square toggle (M / S). */
@Composable
fun MiniToggle(label: String, on: Boolean, onColor: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(22.dp).clip(RoundedCornerShape(4.dp)).background(if (on) onColor else Panel).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (on) Color(0xFF101214) else Color(0xFFB5BAC1)) }
}

/** Thin horizontal slider with a round thumb. [value] is 0..1. Double-click resets when [defaultValue] is given. */
@Composable
fun ThinSlider(
    value: Float,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    onFinish: () -> Unit = {},
    dim: Boolean = false,
    thumb: Dp = 6.dp,
    defaultValue: Float? = null,
) {
    val change by rememberUpdatedState(onChange)
    val finish by rememberUpdatedState(onFinish)
    val resetTo by rememberUpdatedState(defaultValue)
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    Canvas(
        modifier.height(22.dp).hoverable(hover).pointerInput(Unit) {
            var lastClick = 0L
            awaitEachGesture {
                val pad = thumb.toPx()
                fun at(x: Float) = ((x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f)
                val down = awaitFirstDown()
                val now = System.currentTimeMillis()
                val def = resetTo
                if (def != null && now - lastClick < 350) {
                    change(def)
                    finish()
                    lastClick = 0
                    return@awaitEachGesture
                }
                lastClick = now
                change(at(down.position.x))
                drag(down.id) { it.consume(); change(at(it.position.x)) }
                finish()
            }
        }
    ) {
        val pad = thumb.toPx()
        val y = size.height / 2
        val x = pad + (size.width - 2 * pad) * value.coerceIn(0f, 1f)
        val w = 3.dp.toPx()
        drawLine(Track, Offset(pad, y), Offset(size.width - pad, y), w, StrokeCap.Round)
        drawLine(if (dim) Color(0xFF5A5F66) else color, Offset(pad, y), Offset(x, y), w, StrokeCap.Round)
        drawCircle(if (dim) Color(0xFF6B7078) else Color.White, if (hovered) pad * 1.18f else pad, Offset(x, y))
    }
}

/** Pan knob: drag up/down or left/right; double-click centres it. [value] is -1..1. */
@Composable
fun PanKnob(value: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier, color: Color = Accent) {
    val change by rememberUpdatedState(onChange)
    val current by rememberUpdatedState(value)
    Canvas(
        modifier.size(26.dp).pointerInput(Unit) {
            var lastClick = 0L
            awaitEachGesture {
                val down = awaitFirstDown()
                val now = System.currentTimeMillis()
                if (now - lastClick < 350) { change(0f); lastClick = 0; return@awaitEachGesture }
                lastClick = now
                var v = current
                var last = down.position
                drag(down.id) {
                    it.consume()
                    val d = (it.position.x - last.x) - (it.position.y - last.y)
                    last = it.position
                    v = (v + d / 120f).coerceIn(-1f, 1f)
                    if (kotlin.math.abs(v) < 0.04f) v = 0f
                    change(v)
                }
            }
        }
    ) {
        val r = size.minDimension / 2 - 2.dp.toPx()
        val c = Offset(size.width / 2, size.height / 2)
        val sw = 2.5.dp.toPx()
        drawArc(Track, 135f, 270f, false, Offset(c.x - r, c.y - r), Size(r * 2, r * 2), style = Stroke(sw, cap = StrokeCap.Round))
        if (value != 0f) {
            drawArc(color, 270f, value * 135f, false, Offset(c.x - r, c.y - r), Size(r * 2, r * 2), style = Stroke(sw, cap = StrokeCap.Round))
        }
        val a = Math.toRadians((270 + value * 135).toDouble())
        drawLine(Color.White, c, Offset(c.x + (r - 3.dp.toPx()) * kotlin.math.cos(a).toFloat(), c.y + (r - 3.dp.toPx()) * kotlin.math.sin(a).toFloat()), 2.dp.toPx(), StrokeCap.Round)
    }
}

/** Vertical level meter reading [levelProvider] inside draw phase to avoid recompositions. */
@Composable
fun LevelMeter(levelProvider: () -> Float, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.width(4.dp)) {
        val r = CornerRadius(size.width / 2)
        drawRoundRect(Color(0xFF2A2D31), cornerRadius = r)
        val lv = kotlin.math.sqrt(levelProvider().coerceIn(0f, 1f))
        if (lv > 0.01f) drawRoundRect(color, Offset(0f, size.height * (1 - lv)), Size(size.width, size.height * lv), r)
    }
}

/** Vertical level meter, [level] 0..1 (peak). */
@Composable
fun LevelMeter(level: Float, color: Color, modifier: Modifier = Modifier) {
    LevelMeter({ level }, color, modifier)
}

@Composable
fun SearchField(value: String, hint: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, onSearch: () -> Unit = {}) {
    Row(
        modifier.height(40.dp).clip(RoundedCornerShape(8.dp)).background(Panel).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, Modifier.size(18.dp), tint = Muted)
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(hint, color = Muted, fontSize = 14.sp)
            BasicTextField(
                value, onChange,
                Modifier.fillMaxWidth().onFocusChanged { FocusState.typing = it.isFocused }.onPreviewKeyEvent {
                    if (it.type == KeyEventType.KeyDown && (it.key == Key.Enter || it.key == Key.NumPadEnter)) { onSearch(); true } else false
                },
                singleLine = true, textStyle = TextStyle(color = Color.White, fontSize = 14.sp), cursorBrush = SolidColor(Accent),
            )
        }
    }
}

/** Simple centred dialog card drawn over the window. */
@Composable
fun Modal(title: String, onDismiss: () -> Unit, width: Dp = 420.dp, content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color(0x99000000)).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = width).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Surface)
                .border(1.dp, Line, RoundedCornerShape(14.dp))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .padding(20.dp),
        ) {
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(14.dp))
            content()
        }
    }
}

// ---------- Instrument icons (same drawings as the phone app) ----------

@Composable
fun StemIcon(id: String, tint: Color, modifier: Modifier = Modifier) {
    when (id) {
        "drums" -> DrumIcon(tint, modifier.size(22.dp))
        "bass" -> BassIcon(tint, modifier.size(24.dp))
        "guitar" -> GuitarIcon(tint, modifier.size(24.dp))
        "vocals" -> Icon(Icons.Rounded.Mic, null, modifier.size(22.dp), tint = tint)
        "backing" -> Icon(Icons.Rounded.RecordVoiceOver, null, modifier.size(22.dp), tint = tint)
        "piano" -> Icon(Icons.Rounded.Piano, null, modifier.size(22.dp), tint = tint)
        "metronome" -> MetronomeIcon(tint, modifier.size(20.dp))
        else -> Icon(Icons.Rounded.Tune, null, modifier.size(22.dp), tint = tint)
    }
}

@Composable
fun DrumIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val s = size.width
        val w = s * 0.075f
        val stroke = Stroke(w, cap = StrokeCap.Round)
        drawOval(tint, Offset(s * .12f, s * .38f), Size(s * .76f, s * .26f), style = stroke)
        drawLine(tint, Offset(s * .12f, s * .51f), Offset(s * .12f, s * .78f), w, StrokeCap.Round)
        drawLine(tint, Offset(s * .88f, s * .51f), Offset(s * .88f, s * .78f), w, StrokeCap.Round)
        drawArc(tint, 0f, 180f, false, Offset(s * .12f, s * .65f), Size(s * .76f, s * .26f), style = stroke)
        drawLine(tint, Offset(s * .18f, s * .08f), Offset(s * .44f, s * .42f), w, StrokeCap.Round)
        drawLine(tint, Offset(s * .82f, s * .08f), Offset(s * .56f, s * .42f), w, StrokeCap.Round)
    }
}

@Composable
fun YouTubeIcon(modifier: Modifier = Modifier) {
    Canvas(modifier.size(width = 26.dp, height = 18.dp)) {
        val w = size.width
        val h = size.height
        drawRoundRect(Color(0xFFFF0033), size = size, cornerRadius = CornerRadius(h * 0.3f))
        val tri = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.40f, h * 0.28f); lineTo(w * 0.40f, h * 0.72f); lineTo(w * 0.67f, h * 0.50f); close()
        }
        drawPath(tri, Color.White)
    }
}

@Composable
fun GuitarIcon(tint: Color, modifier: Modifier = Modifier, hole: Color = HeaderBg) {
    Canvas(modifier) {
        val s = size.width
        drawLine(tint, Offset(s * .50f, s * .50f), Offset(s * .80f, s * .20f), s * .085f, StrokeCap.Butt)
        drawLine(tint, Offset(s * .78f, s * .22f), Offset(s * .89f, s * .11f), s * .16f, StrokeCap.Round)
        drawCircle(tint, s * .235f, Offset(s * .32f, s * .68f))
        drawCircle(tint, s * .16f, Offset(s * .50f, s * .50f))
        drawCircle(hole, s * .075f, Offset(s * .39f, s * .61f))
        drawLine(hole, Offset(s * .20f, s * .70f), Offset(s * .30f, s * .80f), s * .045f, StrokeCap.Round)
    }
}

@Composable
fun BassIcon(tint: Color, modifier: Modifier = Modifier, hole: Color = HeaderBg) {
    Canvas(modifier) {
        val s = size.width
        drawLine(tint, Offset(s * .42f, s * .58f), Offset(s * .80f, s * .20f), s * .065f, StrokeCap.Butt)
        drawLine(tint, Offset(s * .76f, s * .24f), Offset(s * .92f, s * .08f), s * .10f, StrokeCap.Round)
        for (k in 0..1) {
            val c = Offset(s * (.80f + k * .08f), s * (.20f - k * .08f))
            drawCircle(tint, s * .04f, Offset(c.x - s * .075f, c.y - s * .075f))
            drawCircle(tint, s * .04f, Offset(c.x + s * .075f, c.y + s * .075f))
        }
        drawCircle(tint, s * .20f, Offset(s * .28f, s * .72f))
        drawCircle(tint, s * .13f, Offset(s * .43f, s * .57f))
        drawCircle(tint, s * .09f, Offset(s * .16f, s * .58f))
        drawLine(hole, Offset(s * .22f, s * .66f), Offset(s * .34f, s * .78f), s * .05f, StrokeCap.Round)
        drawLine(hole, Offset(s * .31f, s * .57f), Offset(s * .43f, s * .69f), s * .05f, StrokeCap.Round)
    }
}

@Composable
fun MetronomeIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val s = size.width
        val w = s * 0.08f
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(tint, Offset(s * x1, s * y1), Offset(s * x2, s * y2), w, StrokeCap.Round)
        line(.36f, .1f, .64f, .1f); line(.64f, .1f, .84f, .9f); line(.84f, .9f, .16f, .9f)
        line(.16f, .9f, .36f, .1f); line(.22f, .66f, .78f, .66f); line(.5f, .66f, .86f, .2f)
    }
}

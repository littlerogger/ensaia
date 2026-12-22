package app.stemlab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.TooltipArea
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

// ---------- Colours ----------

val Bg = Color(0xFF111418)
val Rail = Color(0xFF0C0E11)
val Surface = Color(0xFF171B20)
val CardBg = Color(0xFF1C2127)
/** Background of the selected or hovered row. */
val Selected = Color(0xFF1F252C)
val SelectedLine = Color(0xFF323B45)
/** Inside of fields, steppers and segmented controls. */
val Well = Color(0xFF13171B)
val WellLine = Color(0xFF323A43)
/** Small neutral pieces: cover placeholder, M/S, knobs. */
val Panel = Color(0xFF252B32)
val PanelLine = Color(0xFF37404A)
val Line = Color(0xFF2A3038)
val Ink = Color(0xFFEEF1F4)
val Muted = Color(0xFFA0A8B2)
val Track = Color(0xFF343C45)
/** Cyan means "on", "playing" or the main action of the screen, nothing else. */
val Accent = Color(0xFF22D3E3)
val AccentInk = Color(0xFF04262A)
val AccentSoft = Color(0xFF12363B)
val AccentSoftLine = Color(0xFF23717A)
val AccentText = Color(0xFF8DEAF2)
val MuteOrange = Color(0xFFEFA62F)
val Danger = Color(0xFFFF9A92)

// ---------- Text ----------

/** The six text sizes of the app. Stage mode has its own, made to be read from far away. */
object Fs {
    val label = 12.sp
    val body = 14.sp
    val item = 15.sp
    val section = 17.sp
    val big = 22.sp
    val title = 28.sp
}

val Plex = FontFamily(
    Font("font/IBMPlexSans-Regular.ttf", FontWeight.Normal),
    Font("font/IBMPlexSans-Medium.ttf", FontWeight.Medium),
    Font("font/IBMPlexSans-SemiBold.ttf", FontWeight.SemiBold),
    Font("font/IBMPlexSans-Bold.ttf", FontWeight.Bold),
)

private val baseText = TextStyle(
    fontFamily = Plex, fontSize = Fs.body, lineHeight = 1.35.em, letterSpacing = 0.sp,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)

/** Colours and font for everything drawn by the app. */
@Composable
fun EnsaiaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(primary = Accent, onPrimary = AccentInk, background = Bg, surface = Surface, onSurface = Ink, onBackground = Ink),
        typography = Typography(bodyLarge = baseText, bodyMedium = baseText, bodySmall = baseText, labelLarge = baseText, labelMedium = baseText, labelSmall = baseText),
    ) {
        androidx.compose.material3.Surface(color = Bg, contentColor = Ink) {
            CompositionLocalProvider(LocalTextStyle provides baseText, content = content)
        }
    }
}

/** One line of text, cut with "..." when it does not fit. */
@Composable
fun Line1(
    text: String, modifier: Modifier = Modifier, size: TextUnit = Fs.body, color: Color = Ink,
    weight: FontWeight = FontWeight.Medium, align: TextAlign? = null,
) = Text(text, modifier, color, size, fontWeight = weight, textAlign = align, maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) = Line1(text, modifier, Fs.section, weight = FontWeight.SemiBold)

/** Title of a screen, with the screen's actions on the right. */
@Composable
fun ScreenTitle(text: String, note: String = "", actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 32.dp, end = 32.dp, top = 28.dp, bottom = 20.dp).height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        Line1(text, size = Fs.title, weight = FontWeight.Bold)
        Spacer(Modifier.width(14.dp))
        Line1(note, Modifier.weight(1f).padding(top = 6.dp), color = Muted)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

fun fmtSec(s: Long): String = "%d:%02d".format(s / 60, s % 60)

fun songCount(n: Int): String = if (n == 1) tr("1 música") else tr("%d músicas", n)

// ---------- Pictures ----------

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
        else Icon(Ico.wave, null, Modifier.fillMaxSize(0.45f), tint = Muted)
    }
}

/** Cover with a play sign over it while the mouse is on its row. */
@Composable
fun PlayCover(id: String, playSign: Boolean, modifier: Modifier, corner: Dp = 8.dp, sign: Dp = 22.dp) {
    Box(modifier) {
        Cover(coverPath(id), Modifier.fillMaxSize(), corner)
        if (playSign) Box(Modifier.fillMaxSize().clip(RoundedCornerShape(corner)).background(Color(0x9E080A0C)), contentAlignment = Alignment.Center) {
            Icon(Ico.play, tr("Tocar"), Modifier.size(sign), tint = Color.White)
        }
    }
}

/** Up to four covers of a setlist in one square. */
@Composable
fun Mosaic(ids: List<String>, modifier: Modifier, corner: Dp = 10.dp) {
    val covers = ids.mapNotNull { coverPath(it) }.distinct().take(4)
    Box(modifier.clip(RoundedCornerShape(corner)).background(Panel), contentAlignment = Alignment.Center) {
        when {
            covers.isEmpty() -> Icon(Ico.setlist, null, Modifier.fillMaxSize(0.45f), tint = Muted)
            covers.size < 4 -> Cover(covers[0], Modifier.fillMaxSize(), 0.dp)
            else -> Column {
                covers.chunked(2).forEach { pair ->
                    Row(Modifier.weight(1f)) { pair.forEach { Cover(it, Modifier.weight(1f).fillMaxHeight(), 0.dp) } }
                }
            }
        }
    }
}

// ---------- Surfaces ----------

/** A piece that stands out of the background: soft gradient, light edge on top, thin border. */
fun Modifier.raised(
    corner: Dp, top: Color = Color(0xFF20262D), bottom: Color = Color(0xFF1A1F25), line: Color = Color(0xFF2D353E), shine: Float = 0.07f,
): Modifier = drawBehind {
    val r = CornerRadius(corner.toPx())
    drawRoundRect(Color.Black.copy(alpha = 0.35f), Offset(0f, 1.dp.toPx()), size, r)
    drawRoundRect(Brush.verticalGradient(listOf(top, bottom)), cornerRadius = r)
    val w = 1.dp.toPx()
    drawRoundRect(line, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), r, style = Stroke(w))
    if (shine > 0f) {
        val x = minOf(corner.toPx(), size.width / 2)
        drawLine(Color.White.copy(alpha = shine), Offset(x, w * 1.5f), Offset(size.width - x, w * 1.5f), w)
    }
}

/** A sunken box: fields, steppers, segmented controls. */
fun Modifier.well(corner: Dp = 10.dp): Modifier =
    clip(RoundedCornerShape(corner)).background(Brush.verticalGradient(0f to Color(0xFF0D1013), 0.18f to Well, 1f to Well))
        .border(1.dp, WellLine, RoundedCornerShape(corner))

/** Row of a list: highlights under the mouse and when selected. */
@Composable
fun Modifier.rowSurface(hovered: Boolean, selected: Boolean = false, corner: Dp = 10.dp): Modifier {
    val shape = RoundedCornerShape(corner)
    return clip(shape).background(if (selected || hovered) Selected else Color.Transparent)
        .border(1.dp, if (selected) SelectedLine else Color.Transparent, shape)
}

@Composable
fun HLine(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(Line))

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Tip(text: String?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    if (text == null) { Box(modifier) { content() }; return }
    TooltipArea(
        tooltip = {
            Line1(
                text, Modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xFF2B323A)).border(1.dp, PanelLine, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                Fs.label,
            )
        },
        modifier = modifier, delayMillis = 450, content = content,
    )
}

// ---------- Buttons ----------

/** NORMAL for most actions, PRIMARY for the main one of the screen, QUIET for the ones that should not call attention, ON for a switch that is on. */
enum class Kind { NORMAL, PRIMARY, QUIET, ON }

/** The app's button. Without [text] it is a square icon button, and [tip] says what it does. */
@Composable
fun Btn(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    kind: Kind = Kind.NORMAL,
    enabled: Boolean = true,
    height: Dp = 40.dp,
    corner: Dp = 10.dp,
    tip: String? = null,
    iconSize: Dp = 18.dp,
    padding: Dp = 16.dp,
    danger: Boolean = false,
    fill: Boolean = false,
    drawIcon: (@Composable (Color) -> Unit)? = null,
) {
    val src = remember { MutableInteractionSource() }
    val hovered by src.collectIsHoveredAsState()
    val pressed by src.collectIsPressedAsState()
    val hot = hovered && enabled
    val down = pressed && enabled
    val surface = when (kind) {
        Kind.PRIMARY -> when {
            down -> Modifier.raised(corner, Color(0xFF16AEBC), Color(0xFF16AEBC), Color(0xFF3FD3DF), 0f)
            hot -> Modifier.raised(corner, Color(0xFF5FEAF6), Color(0xFF24D0E0), Color(0xFF8CF3FB), 0.35f)
            else -> Modifier.raised(corner, Color(0xFF3FE0EE), Color(0xFF17C3D3), Color(0xFF5CE9F4), 0.35f)
        }
        Kind.QUIET -> if (hot || down) Modifier.clip(RoundedCornerShape(corner)).background(if (down) Color(0xFF1B2025) else Color(0xFF232A31)) else Modifier
        Kind.ON -> Modifier.raised(corner, if (hot) Color(0xFF184850) else AccentSoft, AccentSoft, AccentSoftLine)
        Kind.NORMAL -> when {
            down -> Modifier.raised(corner, Color(0xFF14181C), Color(0xFF1B2025), PanelLine, 0f)
            hot -> Modifier.raised(corner, Color(0xFF363E48), Color(0xFF2C333B), Color(0xFF4C5763))
            else -> Modifier.raised(corner, Color(0xFF2A3038), Color(0xFF232930), PanelLine)
        }
    }
    val fg = when {
        danger -> Danger
        kind == Kind.PRIMARY -> AccentInk
        kind == Kind.ON -> AccentText
        kind == Kind.QUIET -> if (hot) Ink else Muted
        else -> Ink
    }
    val glow = if (kind == Kind.PRIMARY && enabled) Modifier.shadow(10.dp, RoundedCornerShape(corner), clip = false, ambientColor = Accent, spotColor = Accent) else Modifier
    val body: @Composable () -> Unit = {
        Row(
            Modifier.height(height).then(if (text.isEmpty()) Modifier.width(height) else if (fill) Modifier.fillMaxWidth() else Modifier)
                .alpha(if (enabled) 1f else 0.4f).offset(y = if (down) 1.dp else 0.dp).then(glow).then(surface)
                .clip(RoundedCornerShape(corner)).hoverable(src, enabled)
                .clickable(src, indication = null, enabled = enabled, onClick = onClick)
                .padding(horizontal = if (text.isEmpty()) 0.dp else padding),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            if (drawIcon != null) drawIcon(fg) else if (icon != null) Icon(icon, tip, Modifier.size(iconSize), tint = fg)
            if ((icon != null || drawIcon != null) && text.isNotEmpty()) Spacer(Modifier.width(8.dp))
            if (text.isNotEmpty()) Line1(text, color = fg, weight = FontWeight.SemiBold)
        }
    }
    Tip(tip, modifier, body)
}

/** Options side by side in one box; the chosen one stands out. */
@Composable
fun <V> Segmented(options: List<Pair<V, String>>, selected: V, onSelect: (V) -> Unit, modifier: Modifier = Modifier, fill: Boolean = false, height: Dp = 34.dp) {
    Row(modifier.well(11.dp).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        options.forEach { (v, label) ->
            Btn(label, { onSelect(v) }, if (fill) Modifier.weight(1f) else Modifier, kind = if (v == selected) Kind.NORMAL else Kind.QUIET, height = height, corner = 8.dp, fill = fill, padding = 14.dp)
        }
    }
}

/** Like [Segmented], with icons. */
@Composable
fun <V> SegmentedIcons(options: List<Triple<V, ImageVector, String>>, selected: V, onSelect: (V) -> Unit) {
    Row(Modifier.well(10.dp).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        options.forEach { (v, icon, tip) ->
            Btn("", { onSelect(v) }, icon = icon, tip = tip, kind = if (v == selected) Kind.NORMAL else Kind.QUIET, height = 34.dp, corner = 7.dp)
        }
    }
}

/** On/off switch. */
@Composable
fun Toggle(on: Boolean, onChange: (Boolean) -> Unit, tip: String) {
    Tip(tip) {
        Box(
            Modifier.size(44.dp, 26.dp).clip(RoundedCornerShape(13.dp)).background(if (on) Accent else Panel)
                .border(1.dp, if (on) Color(0xFF5CE9F4) else Color(0xFF3A434D), RoundedCornerShape(13.dp))
                .clickable(remember { MutableInteractionSource() }, indication = null) { onChange(!on) }.padding(3.dp),
            contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
        ) { Box(Modifier.size(20.dp).clip(CircleShape).background(if (on) AccentInk else Muted)) }
    }
}

/** Square check mark of the export and album lists. */
@Composable
fun Check(on: Boolean) {
    val shape = RoundedCornerShape(6.dp)
    Box(
        Modifier.size(20.dp).clip(shape).background(if (on) Accent else Color.Transparent).border(1.5.dp, if (on) Accent else Color(0xFF56606B), shape),
        contentAlignment = Alignment.Center,
    ) { if (on) Icon(Ico.check, null, Modifier.size(14.dp), tint = AccentInk) }
}

/** Round mark of a choice where only one can be picked. */
@Composable
fun Radio(on: Boolean) {
    Box(
        Modifier.size(20.dp).clip(CircleShape).background(if (on) Accent else Color.Transparent).border(1.5.dp, if (on) Accent else Color(0xFF56606B), CircleShape),
        contentAlignment = Alignment.Center,
    ) { if (on) Icon(Ico.check, null, Modifier.size(13.dp), tint = AccentInk) }
}

/** Mute / solo button of a track. */
@Composable
fun MiniToggle(label: String, tip: String, on: Boolean, onColor: Color, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val hovered by src.collectIsHoveredAsState()
    Tip(tip) {
        Box(
            Modifier.size(30.dp, 26.dp).then(
                if (on) Modifier.raised(8.dp, onColor, onColor, onColor, 0.3f)
                else Modifier.raised(8.dp, if (hovered) Color(0xFF363E48) else Color(0xFF2A3038), if (hovered) Color(0xFF2C333B) else Color(0xFF232930), PanelLine),
            ).clip(RoundedCornerShape(8.dp)).hoverable(src).clickable(src, indication = null, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Text(label, fontSize = Fs.label, fontWeight = FontWeight.Bold, color = if (on) Color(0xFF1A1204) else Color(0xFFC4CAD1)) }
    }
}

/** Short fact in a thin box ("158 BPM"). */
@Composable
fun Chip(text: String, color: Color = Muted) {
    Box(Modifier.height(28.dp).border(1.dp, Color(0xFF2F3740), RoundedCornerShape(8.dp)).padding(horizontal = 11.dp), contentAlignment = Alignment.Center) {
        Line1(text, color = color, weight = FontWeight.SemiBold)
    }
}

/** Value with - and +. Clicking a changed value brings the normal one back. */
@Composable
fun Stepper(label: String, value: String, changed: Boolean, onMinus: () -> Unit, onPlus: () -> Unit, onReset: () -> Unit, width: Dp = 138.dp) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Line1(label, size = Fs.label, color = Muted, weight = FontWeight.SemiBold)
        Row(Modifier.width(width).height(40.dp).well(), verticalAlignment = Alignment.CenterVertically) {
            Btn("", onMinus, Modifier.padding(start = 3.dp), Ico.minus, Kind.QUIET, height = 32.dp, corner = 8.dp, tip = tr("Diminuir"), iconSize = 16.dp)
            Box(
                Modifier.weight(1f).fillMaxHeight().clickable(remember { MutableInteractionSource() }, indication = null, enabled = changed, onClick = onReset),
                contentAlignment = Alignment.Center,
            ) { Line1(value, size = Fs.item, color = if (changed) AccentText else Ink, weight = FontWeight.Bold) }
            Btn("", onPlus, Modifier.padding(end = 3.dp), Ico.plus, Kind.QUIET, height = 32.dp, corner = 8.dp, tip = tr("Aumentar"), iconSize = 16.dp)
        }
    }
}

// ---------- Sliders, knobs and bars ----------

/** Thin horizontal slider with a round thumb. [value] is 0..1. Double-click resets when [defaultValue] is given. */
@Composable
fun ThinSlider(
    value: Float,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Color(0xFFDCE1E6),
    dim: Boolean = false,
    defaultValue: Float? = null,
) {
    val change by rememberUpdatedState(onChange)
    val resetTo by rememberUpdatedState(defaultValue)
    val src = remember { MutableInteractionSource() }
    val hovered by src.collectIsHoveredAsState()
    Canvas(
        modifier.height(24.dp).hoverable(src).pointerInput(Unit) {
            var lastClick = 0L
            awaitEachGesture {
                val pad = 8.dp.toPx()
                fun at(x: Float) = ((x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f)
                val down = awaitFirstDown()
                val now = System.currentTimeMillis()
                val def = resetTo
                if (def != null && now - lastClick < 350) {
                    change(def)
                    lastClick = 0
                    return@awaitEachGesture
                }
                lastClick = now
                change(at(down.position.x))
                drag(down.id) { it.consume(); change(at(it.position.x)) }
            }
        }
    ) {
        val r = 8.dp.toPx()
        val y = size.height / 2
        val x = r + (size.width - 2 * r) * value.coerceIn(0f, 1f)
        val w = 4.dp.toPx()
        drawLine(Track, Offset(w / 2, y), Offset(size.width - w / 2, y), w, StrokeCap.Round)
        drawLine(if (dim) Color(0xFF5A626C) else color, Offset(w / 2, y), Offset(x, y), w, StrokeCap.Round)
        drawCircle(Color.Black.copy(alpha = 0.35f), r + 1.dp.toPx(), Offset(x, y + 1.dp.toPx()))
        val knob = if (hovered) r * 1.1f else r
        drawCircle(
            Brush.verticalGradient(if (dim) listOf(Color(0xFFC3C9D0), Color(0xFF9AA2AC)) else listOf(Color.White, Color(0xFFD5DAE0)), y - r, y + r),
            knob, Offset(x, y),
        )
    }
}

/** Pan knob: drag up/down or left/right; double-click centres it. [value] is -1..1. */
@Composable
fun PanKnob(value: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier, color: Color = Accent) {
    val change by rememberUpdatedState(onChange)
    val current by rememberUpdatedState(value)
    Canvas(
        modifier.size(28.dp).pointerInput(Unit) {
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
        val c = Offset(size.width / 2, size.height / 2)
        val r = 11.5.dp.toPx()
        drawCircle(Brush.verticalGradient(listOf(Color(0xFF2E353D), Color(0xFF222830))), r, c)
        drawCircle(Color(0xFF3A434D), r, c, style = Stroke(1.dp.toPx()))
        rotate(value * 135f, c) { drawLine(color, Offset(c.x, c.y - 3.dp.toPx()), Offset(c.x, c.y - 9.dp.toPx()), 2.6.dp.toPx(), StrokeCap.Round) }
    }
}

/** Vertical level meter reading [levelProvider] inside draw phase to avoid recompositions. */
@Composable
fun LevelMeter(levelProvider: () -> Float, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.width(3.dp)) {
        val r = CornerRadius(size.width / 2)
        drawRoundRect(Panel, cornerRadius = r)
        val lv = kotlin.math.sqrt(levelProvider().coerceIn(0f, 1f))
        if (lv > 0.01f) drawRoundRect(color, Offset(0f, size.height * (1 - lv)), Size(size.width, size.height * lv), r)
    }
}

/** Progress bar. */
@Composable
fun Bar(fraction: Float, modifier: Modifier = Modifier, height: Dp = 6.dp) {
    Canvas(modifier.height(height)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(Color(0xFF2C343C), cornerRadius = r)
        val w = size.width * fraction.coerceIn(0f, 1f)
        if (w > 0f) drawRoundRect(Accent, size = Size(maxOf(w, size.height), size.height), cornerRadius = r)
    }
}

// ---------- Fields, menus and windows ----------

@Composable
fun SearchField(
    value: String, hint: String, onChange: (String) -> Unit, modifier: Modifier = Modifier,
    icon: ImageVector? = Ico.search, big: Boolean = false, onSearch: () -> Unit = {},
) {
    val size = if (big) Fs.section else Fs.body
    // A field that leaves the screen while focused must give the keyboard shortcuts back.
    DisposableEffect(Unit) { onDispose { FocusState.typing = false } }
    Row(modifier.height(if (big) 52.dp else 40.dp).well().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Icon(icon, null, Modifier.size(18.dp), tint = Muted); Spacer(Modifier.width(10.dp)) }
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Line1(hint, color = Muted, size = size)
            BasicTextField(
                value, onChange,
                Modifier.fillMaxWidth().onFocusChanged { FocusState.typing = it.isFocused }.onPreviewKeyEvent {
                    if (it.type == KeyEventType.KeyDown && (it.key == Key.Enter || it.key == Key.NumPadEnter)) { onSearch(); true } else false
                },
                singleLine = true, textStyle = baseText.copy(color = Ink, fontSize = size, fontWeight = FontWeight.Medium), cursorBrush = SolidColor(Accent),
            )
        }
    }
}

@Composable
fun Menu(open: Boolean, onClose: () -> Unit, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    DropdownMenu(
        open, onClose, modifier, shape = RoundedCornerShape(12.dp), containerColor = Color(0xFF1C2127),
        border = androidx.compose.foundation.BorderStroke(1.dp, SelectedLine), content = content,
    )
}

@Composable
fun MenuItem(text: String, icon: ImageVector?, enabled: Boolean = true, danger: Boolean = false, onClick: () -> Unit) {
    val c = if (danger) Danger else if (enabled) Ink else Muted.copy(alpha = 0.5f)
    DropdownMenuItem(
        { Line1(text, color = c) }, onClick, Modifier.height(40.dp), enabled = enabled,
        leadingIcon = icon?.let { { Icon(it, null, Modifier.size(18.dp), tint = if (danger) Danger else if (enabled) Muted else c) } },
    )
}

/** Window drawn over the app: title and close button on top, [footer] with the actions at the bottom. */
@Composable
fun Modal(
    title: String, onDismiss: () -> Unit, width: Dp = 460.dp, subtitle: String = "",
    footer: (@Composable RowScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        Modifier.fillMaxSize().background(Color(0xB806080A)).clickable(remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(24.dp).widthIn(max = width).fillMaxWidth().shadow(40.dp, shape).clip(shape).background(Color(0xFF181C21))
                .border(1.dp, SelectedLine, shape).clickable(remember { MutableInteractionSource() }, indication = null) {},
        ) {
            Row(Modifier.padding(start = 24.dp, end = 18.dp, top = 18.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Line1(title, size = Fs.big, weight = FontWeight.Bold)
                    if (subtitle.isNotEmpty()) Line1(subtitle, color = Muted)
                }
                Btn("", onDismiss, icon = Ico.close, kind = Kind.QUIET, tip = tr("Fechar"))
            }
            Column(Modifier.weight(1f, fill = false).padding(start = 24.dp, end = 24.dp, bottom = 24.dp), content = content)
            if (footer != null) {
                HLine()
                Row(
                    Modifier.fillMaxWidth().background(Color(0xFF14181C)).padding(horizontal = 24.dp, vertical = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically, content = footer,
                )
            }
        }
    }
}

/** Message in the middle of an empty screen, with what to do next. */
@Composable
fun EmptyState(icon: ImageVector, title: String, text: String, modifier: Modifier = Modifier.fillMaxSize(), actions: @Composable RowScope.() -> Unit = {}) {
    Column(modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(72.dp).raised(20.dp), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(32.dp), tint = Muted) }
        Spacer(Modifier.height(18.dp))
        Text(title, fontSize = Fs.big, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(text, Modifier.widthIn(max = 520.dp), color = Muted, textAlign = TextAlign.Center)
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), content = actions)
    }
}

// ---------- Instrument icons ----------

@Composable
fun StemIcon(id: String, tint: Color, size: Dp = 20.dp) {
    when (id) {
        // These three keep the drawings of the phone app.
        "drums" -> DrumIcon(tint, Modifier.size(size))
        "bass" -> BassIcon(tint, Modifier.size(size + 2.dp))
        "guitar" -> GuitarIcon(tint, Modifier.size(size + 2.dp))
        "vocals" -> Icon(Ico.mic, null, Modifier.size(size), tint = tint)
        "backing" -> Icon(Ico.voices, null, Modifier.size(size), tint = tint)
        "piano" -> Icon(Ico.piano, null, Modifier.size(size), tint = tint)
        "metronome" -> Icon(Ico.metronome, null, Modifier.size(size), tint = tint)
        else -> Icon(Ico.tune, null, Modifier.size(size), tint = tint)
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
fun GuitarIcon(tint: Color, modifier: Modifier = Modifier, hole: Color = Bg) {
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
fun BassIcon(tint: Color, modifier: Modifier = Modifier, hole: Color = Bg) {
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

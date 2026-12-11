package app.stemlab

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.draw.drawBehind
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

val Bg = Color(0xFF131519)
val Panel = Color(0xFF2A2D31)
val Sheet = Color(0xFF25292D)
val Muted = Color(0xFF8B9097)
val Track = Color(0xFF4A4F57)
val Accent = Color(0xFF00D8E8)
val AccentDim = Color(0xFF1F6E78)
val Danger = Color(0xFFFF5A52)
val CardBg = Color(0xFF1C1F24)

/** Colour of each stem, the same on the PC app. */
fun stemColor(id: String, stems: List<String>): Color = when (id) {
    "drums" -> Color(0xFFEF9F27)
    "bass" -> Color(0xFF85B7EB)
    "guitar" -> Color(0xFF5DCAA5)
    "other" -> if ("guitar" in stems) Color(0xFFB4B2A9) else Color(0xFF5DCAA5)
    "vocals" -> Color(0xFFED93B1)
    "backing" -> Color(0xFFF4C0D1)
    "piano" -> Color(0xFFAFA9EC)
    else -> Color(0xFFB4B2A9)
}

/** What is loaded in the player, shared by every screen. */
object Playback {
    var engine by androidx.compose.runtime.mutableStateOf<PlayerEngine?>(null)
    var currentId by androidx.compose.runtime.mutableStateOf<String?>(null)

    /** Songs to play in order (a setlist); empty when a single song was opened. */
    var queue by androidx.compose.runtime.mutableStateOf<List<String>>(emptyList())
    var queueName by androidx.compose.runtime.mutableStateOf("")

    /** Bumped when the open song's settings were replaced by a sync, so the player redraws. */
    var revision by androidx.compose.runtime.mutableStateOf(0)

    /** Opens the player on a song: id, queue, queue name, start frame. Set by the activity. */
    var open: (String, List<String>, String, Long) -> Unit = { _, _, _, _ -> }
    var skipNext: () -> Unit = {}

    /** Back to the start of the song, or to the previous one when already near the start. Set by the activity. */
    var skipPrev: () -> Unit = {}

    /**
     * Song [delta] places away from [current] for the previous and next buttons: in the setlist that is
     * playing, or in the library when a single song was opened.
     */
    fun neighbor(delta: Int, current: String? = currentId): String? {
        val order = queue.ifEmpty { Library.songs.value.filter { it.status == "done" }.map { it.id } }
        val i = order.indexOf(current)
        return if (i < 0) null else order.getOrNull(i + delta)
    }

    /** Like [open] but always starts playing, whatever the "start paused" setting says. */
    var playNow: (String, List<String>, String) -> Unit = { _, _, _ -> }

    fun nextId(current: String? = currentId): String? {
        val i = queue.indexOf(current)
        return if (i >= 0 && i < queue.size - 1) queue[i + 1] else null
    }
}

private val bpmCache = HashMap<String, Int>()

/** Detected tempo of a song, read from its beat file; null while unknown. */
@Composable
fun rememberBpm(id: String): Int? {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val state = produceState(initialValue = bpmCache[id], id) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                Beats.load(Library.dir(ctx, id))?.bpm?.let { Math.round(it) }?.also { bpmCache[id] = it }
            }
        }
    }
    return state.value
}

@Composable
fun Tag(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier.clip(RoundedCornerShape(7.dp)).background(Panel).padding(horizontal = 7.dp, vertical = 2.dp),
        fontSize = 12.sp, color = Color.White, maxLines = 1,
    )
}

/** Vertical channel fader with a level meter beside it. [value] and [level] are 0..1. */
@Composable
fun VFader(
    value: Float,
    level: Float,
    color: Color,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    dim: Boolean = false,
) {
    val change by rememberUpdatedState(onChange)
    Canvas(
        modifier.pointerInput(Unit) {
            awaitEachGesture {
                val pad = 14.dp.toPx()
                fun at(y: Float) = (1f - (y - pad) / (size.height - 2 * pad)).coerceIn(0f, 1f)
                val down = awaitFirstDown()
                change(at(down.position.y))
                drag(down.id) {
                    it.consume()
                    change(at(it.position.y))
                }
            }
        }
    ) {
        val pad = 14.dp.toPx()
        val h = size.height - 2 * pad
        val trackW = 14.dp.toPx()
        val meterW = 5.dp.toPx()
        val gap = 9.dp.toPx()
        val tx = size.width / 2 + (meterW + gap) / 2 - trackW / 2
        val mx = tx - gap - meterW
        val groove = Color(0xFF2A2D31)
        val r = androidx.compose.ui.geometry.CornerRadius(trackW / 2)
        val mr = androidx.compose.ui.geometry.CornerRadius(meterW / 2)

        drawRoundRect(groove, Offset(mx, pad), Size(meterW, h), mr)
        val lv = kotlin.math.sqrt(level.coerceIn(0f, 1f))
        if (lv > 0.01f) drawRoundRect(color, Offset(mx, pad + h * (1 - lv)), Size(meterW, h * lv), mr)

        drawRoundRect(groove, Offset(tx, pad), Size(trackW, h), r)
        val y = pad + h * (1 - value.coerceIn(0f, 1f))
        drawRoundRect(if (dim) Color(0xFF3A3F45) else color.copy(alpha = 0.55f), Offset(tx, y), Size(trackW, pad + h - y), r)

        val tw = 34.dp.toPx()
        val th = 18.dp.toPx()
        drawRoundRect(
            if (dim) Color(0xFF6B7078) else Color.White,
            Offset(tx + trackW / 2 - tw / 2, y - th / 2), Size(tw, th),
            androidx.compose.ui.geometry.CornerRadius(7.dp.toPx()),
        )
    }
}

fun fmtSec(s: Long): String = "%d:%02d".format(s / 60, s % 60)

private val bitmapCache = LruCache<String, ImageBitmap>(80)

/** Loads an image from a file path or an http(s) address, cached in memory. */
@Composable
fun rememberImage(src: String?): ImageBitmap? {
    val state = produceState(initialValue = src?.let { bitmapCache.get(it) }, src) {
        value = src?.let { bitmapCache.get(it) }
        if (value == null && src != null) {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    val bmp = if (src.startsWith("http")) {
                        YouTube.fetchBytes(src).let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                    } else {
                        BitmapFactory.decodeFile(src)
                    }
                    bmp?.asImageBitmap()?.also { bitmapCache.put(src, it) }
                }.getOrNull()
            }
        }
    }
    return state.value
}

@Composable
fun Cover(src: String?, modifier: Modifier = Modifier, corner: Dp = 10.dp) {
    val img = rememberImage(src)
    Box(modifier.clip(RoundedCornerShape(corner)).background(Panel), contentAlignment = Alignment.Center) {
        if (img != null) {
            Image(img, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Icon(Icons.Rounded.GraphicEq, null, tint = Muted)
        }
    }
}

/** Thin line slider with a round thumb. [value] is 0..1. */
@Composable
fun ThinSlider(
    value: Float,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onFinish: () -> Unit = {},
    dim: Boolean = false,
    thumb: Dp = 9.dp,
    fill: Color = Color.White,
) {
    val change by rememberUpdatedState(onChange)
    val finish by rememberUpdatedState(onFinish)
    Canvas(
        modifier.height(44.dp).pointerInput(Unit) {
            awaitEachGesture {
                val pad = thumb.toPx()
                fun at(x: Float) = ((x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f)
                val down = awaitFirstDown()
                change(at(down.position.x))
                drag(down.id) {
                    it.consume()
                    change(at(it.position.x))
                }
                finish()
            }
        }
    ) {
        val pad = thumb.toPx()
        val y = size.height / 2
        val x = pad + (size.width - 2 * pad) * value.coerceIn(0f, 1f)
        val w = 2.dp.toPx()
        drawLine(Track, Offset(pad, y), Offset(size.width - pad, y), w, StrokeCap.Round)
        if (!dim) drawLine(fill, Offset(pad, y), Offset(x, y), w, StrokeCap.Round)
        drawCircle(if (dim) Color(0xFF6B7078) else Color.White, pad, Offset(x, y))
    }
}

@Composable
fun DrumIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(28.dp)) {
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

/** Red rounded play badge for the YouTube entry points. */
@Composable
fun YouTubeIcon(modifier: Modifier = Modifier) {
    Canvas(modifier.size(width = 34.dp, height = 24.dp)) {
        val w = size.width
        val h = size.height
        drawRoundRect(Color(0xFFFF0033), size = size, cornerRadius = androidx.compose.ui.geometry.CornerRadius(h * 0.3f))
        val tri = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.40f, h * 0.28f)
            lineTo(w * 0.40f, h * 0.72f)
            lineTo(w * 0.67f, h * 0.50f)
            close()
        }
        drawPath(tri, Color.White)
    }
}

/** Electric guitar: two-bout body with a sound hole, neck and a short headstock. */
@Composable
fun GuitarIcon(tint: Color, modifier: Modifier = Modifier, hole: Color = CardBg) {
    Canvas(modifier.size(40.dp)) {
        val s = size.width
        drawLine(tint, Offset(s * .50f, s * .50f), Offset(s * .80f, s * .20f), s * .085f, StrokeCap.Butt)
        drawLine(tint, Offset(s * .78f, s * .22f), Offset(s * .89f, s * .11f), s * .16f, StrokeCap.Round)
        drawCircle(tint, s * .235f, Offset(s * .32f, s * .68f))
        drawCircle(tint, s * .16f, Offset(s * .50f, s * .50f))
        drawCircle(hole, s * .075f, Offset(s * .39f, s * .61f))
        drawLine(hole, Offset(s * .20f, s * .70f), Offset(s * .30f, s * .80f), s * .045f, StrokeCap.Round)
    }
}

/** Bass guitar: slimmer offset body with two pickups, long neck and four tuning pegs. */
@Composable
fun BassIcon(tint: Color, modifier: Modifier = Modifier, hole: Color = CardBg) {
    Canvas(modifier.size(40.dp)) {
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

/** The app icon (four coloured faders), drawn in code so it stays sharp at any size. */
@Composable
fun LogoMark(modifier: Modifier = Modifier) {
    Canvas(modifier.size(36.dp)) {
        val k = size.width / 160f
        drawRoundRect(Color(0xFF1C1F24), cornerRadius = androidx.compose.ui.geometry.CornerRadius(36 * k))
        val colors = listOf(Color(0xFFED93B1), Color(0xFFEF9F27), Color(0xFF85B7EB), Color(0xFF5DCAA5))
        val levels = listOf(70f, 55f, 85f, 62f)
        fun rr(x: Float, y: Float, w: Float, h: Float, r: Float, c: Color) =
            drawRoundRect(c, Offset(x * k, y * k), Size(w * k, h * k), androidx.compose.ui.geometry.CornerRadius(r * k))
        for (i in 0..3) {
            val x = 28f + i * 28f
            rr(x, 40f, 16f, 92f, 8f, Color(0xFF2A2D31))
            rr(x, levels[i], 16f, 132f - levels[i], 8f, colors[i])
            rr(x - 6f, levels[i] - 6f, 28f, 12f, 6f, Color.White)
        }
    }
}

/** Round tonal button for the top bars (settings, search). */
@Composable
fun RoundIconButton(icon: ImageVector, label: String, onClick: () -> Unit, active: Boolean = false) {
    Box(
        Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(if (active) AccentDim else Color.Transparent).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, Modifier.size(22.dp), tint = if (active) Accent else Color.White) }
}

@Composable
fun MetronomeIcon(tint: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(30.dp)) {
        val s = size.width
        val w = s * 0.075f
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(tint, Offset(s * x1, s * y1), Offset(s * x2, s * y2), w, StrokeCap.Round)
        line(.36f, .1f, .64f, .1f)
        line(.64f, .1f, .84f, .9f)
        line(.84f, .9f, .16f, .9f)
        line(.16f, .9f, .36f, .1f)
        line(.22f, .66f, .78f, .66f)
        line(.5f, .66f, .86f, .2f)
    }
}

@Composable
private fun Ruler(modifier: Modifier = Modifier) {
    Canvas(modifier.height(56.dp)) {
        val n = 17
        val mid = n / 2
        for (i in 0 until n) {
            val x = size.width * i / (n - 1)
            if (i == mid) {
                drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx(), StrokeCap.Round)
            } else {
                val a = (1f - abs(i - mid) / mid.toFloat()) * 0.45f + 0.03f
                drawLine(
                    Color.White.copy(alpha = a), Offset(x, size.height * .2f), Offset(x, size.height * .85f),
                    1.5.dp.toPx(), StrokeCap.Round,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSheet(title: String, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss, containerColor = Sheet, contentColor = Color.White,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 20.dp)) {
            Text(
                title, Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
                fontSize = 20.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 2,
            )
            content()
        }
    }
}

@Composable
fun SheetItem(icon: ImageVector, label: String, tint: Color = Color.White, trailing: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 28.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(28.dp), tint = tint)
        Spacer(Modifier.width(22.dp))
        Text(label, Modifier.weight(1f), fontSize = 17.sp, color = tint)
        if (trailing != null) Text(trailing, fontSize = 15.sp, color = Muted)
    }
}

/** Sheet with a value bubble, a ruler and minus/plus steppers. */
@Composable
fun StepperSheet(
    title: String,
    value: String,
    caption: String?,
    changed: Boolean,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
    header: @Composable () -> Unit = {},
) {
    AppSheet(title, onDismiss) {
        header()
        Column(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(caption ?: " ", fontSize = 16.sp, color = Color.White)
            Spacer(Modifier.height(12.dp))
            Box(Modifier.size(84.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                Text(value, color = Color.Black, fontSize = 22.sp, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onMinus, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Rounded.Remove, tr("Diminuir"), Modifier.size(32.dp), tint = Color.White)
                }
                Ruler(Modifier.weight(1f).padding(horizontal = 12.dp))
                IconButton(onClick = onPlus, modifier = Modifier.size(56.dp)) {
                    Icon(Icons.Rounded.Add, tr("Aumentar"), Modifier.size(32.dp), tint = Color.White)
                }
            }
            Spacer(Modifier.height(28.dp))
            Text(
                tr("Voltar ao original"),
                Modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled = changed, onClick = onReset).padding(12.dp),
                fontSize = 18.sp, color = if (changed) Color.White else Muted.copy(alpha = 0.6f),
            )
        }
    }
}

@Composable
fun SearchField(value: String, hint: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, onSearch: () -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(12.dp)).background(LaneBg).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, null, tint = Muted)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(hint, color = Muted, fontSize = 16.sp)
            BasicTextField(
                value, onChange, Modifier.fillMaxWidth(), singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
                cursorBrush = SolidColor(Accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            )
        }
    }
}

/** Flat bottom bar: the open tab is white, with a stripe in the logo's colours above its icon. */
@Composable
fun StudioNav(items: List<Triple<String, ImageVector, Boolean>>, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().background(Bg)
            .drawBehind { drawLine(Hairline, Offset(0f, 0f), Offset(size.width, 0f), 1f) }
            .navigationBarsPadding().height(64.dp),
    ) {
        items.forEachIndexed { i, (label, icon, selected) ->
            Column(
                Modifier.weight(1f).fillMaxSize().clickable { onSelect(i) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(Modifier.width(40.dp).height(3.dp).clip(RoundedCornerShape(bottomStart = 2.dp, bottomEnd = 2.dp))) {
                    if (selected) LOGO_COLORS.forEach { Box(Modifier.weight(1f).fillMaxSize().background(it)) }
                }
                Spacer(Modifier.height(9.dp))
                Icon(icon, null, Modifier.size(24.dp), tint = if (selected) Color.White else Muted)
                Text(label, fontSize = 12.sp, color = if (selected) Color.White else Muted, maxLines = 1)
            }
        }
    }
}

/** The four colours of the logo's faders. */
val LOGO_COLORS = listOf(Color(0xFFED93B1), Color(0xFFEF9F27), Color(0xFF85B7EB), Color(0xFF5DCAA5))

/** Thin separator lines between rows. */
val Hairline = Color(0xFF22252A)

/** A separator line under a list row. */
fun Modifier.hairline(): Modifier = drawBehind { drawLine(Hairline, Offset(0f, size.height), Offset(size.width, size.height), 1f) }

/** Small toggle in a row of filters: white when on. */
@Composable
fun PlaceChip(label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.height(30.dp).clip(RoundedCornerShape(15.dp))
            .background(if (on) Color.White else Color.Transparent)
            .border(1.dp, if (on) Color.White else Track, RoundedCornerShape(15.dp))
            .clickable(onClick = onClick).padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, fontSize = 12.sp, color = if (on) Bg else Color(0xFFC9CDD2), maxLines = 1) }
}

private val keyCache = HashMap<String, MusicKey>()
private val keyWorker = Dispatchers.Default.limitedParallelism(1)

/** Detected key of a song; analysed in the background, one song at a time, the first time it is needed. */
@Composable
fun rememberKey(id: String): MusicKey? {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val state = produceState(initialValue = keyCache[id], id) {
        if (value == null) {
            value = withContext(keyWorker) {
                val dir = Library.dir(ctx, id)
                (Keys.load(dir) ?: runCatching { Keys.analyze(dir) }.getOrNull())?.also { keyCache[id] = it }
            }
        }
    }
    return state.value
}

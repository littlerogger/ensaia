package app.stemlab

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** The app's own icons: thin rounded strokes on a 24x24 grid, so every button has the same drawing weight. */
object Ico {
    private fun circle(cx: Double, cy: Double, r: Double) = "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z"
    private fun rect(x: Double, y: Double, w: Double, h: Double, r: Double) =
        "M${x + r} ${y}h${w - 2 * r}a$r $r 0 0 1 $r ${r}v${h - 2 * r}a$r $r 0 0 1 ${-r} ${r}h${-(w - 2 * r)}a$r $r 0 0 1 ${-r} ${-r}v${-(h - 2 * r)}a$r $r 0 0 1 $r ${-r}z"

    /** [stroke] paths are outlined, [fill] paths are solid. */
    private fun icon(stroke: String = "", fill: String = "", width: Float = 1.7f): ImageVector {
        val b = ImageVector.Builder("ico", 24.dp, 24.dp, 24f, 24f)
        val ink = SolidColor(Color.White)
        if (fill.isNotEmpty()) b.addPath(addPathNodes(fill), fill = ink, stroke = ink, strokeLineWidth = 1f, strokeLineJoin = StrokeJoin.Round)
        if (stroke.isNotEmpty()) b.addPath(
            addPathNodes(stroke), stroke = ink, strokeLineWidth = width, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        )
        return b.build()
    }

    val mic = icon(rect(9.0, 3.0, 6.0, 11.0, 3.0) + "M5.5 11.5a6.5 6.5 0 0 0 13 0M12 18v3")
    val voices = icon(circle(9.0, 8.0, 3.2) + "M3 19c.6-3.6 3-5.4 6-5.4s5.4 1.8 6 5.4M16.5 6a4 4 0 0 1 0 5M19 3.8a7.5 7.5 0 0 1 0 9.4")
    val piano = icon(rect(3.5, 5.0, 17.0, 14.0, 2.0) + "M9.2 12v7M14.8 12v7M7.7 5v7h3V5M13.3 5v7h3V5")
    val tune = icon("M4 7h9M17 7h3M4 17h3M11 17h9" + circle(15.0, 7.0, 2.0) + circle(9.0, 17.0, 2.0))
    val play = icon(fill = "M8 5.2v13.6L19 12z")
    val pause = icon(fill = rect(7.0, 5.5, 3.2, 13.0, 1.0) + rect(13.8, 5.5, 3.2, 13.0, 1.0))
    val prev = icon("M6.5 6v12", "M18 6v12l-9-6z")
    val next = icon("M17.5 6v12", "M6 6v12l9-6z")
    val loop = icon("M17 3l3 3-3 3M20 6H8a4 4 0 0 0-4 4v1M7 21l-3-3 3-3M4 18h12a4 4 0 0 0 4-4v-1")
    val metronome = icon("M9 3.5h6l3.5 17h-13zM6.7 15h10.6M12 15l5-9")
    val library = icon(rect(3.5, 4.0, 4.0, 16.0, 1.0) + rect(10.0, 4.0, 4.0, 16.0, 1.0) + "M16.8 5.2l3.8 14.3")
    val setlist = icon("M4 6h11M4 11h11M4 16h6M18 17.5V8l3 1.5" + circle(16.0, 17.5, 2.0))
    val download = icon("M12 4v11M7.5 11l4.5 4.5L16.5 11M5 20h14")
    val search = icon(circle(11.0, 11.0, 6.5) + "M16 16l4.5 4.5")
    val gear = icon(circle(12.0, 12.0, 3.0) + "M12 3v2.5M12 18.5V21M3 12h2.5M18.5 12H21M5.6 5.6l1.8 1.8M16.6 16.6l1.8 1.8M5.6 18.4l1.8-1.8M16.6 7.4l1.8-1.8")
    val wave = icon("M4 10v4M8 6v12M12 9v6M16 4v16M20 10v4")
    val export = icon("M12 15V4M8 7.5L12 3.5l4 4M5 13v5.5A1.5 1.5 0 0 0 6.5 20h11a1.5 1.5 0 0 0 1.5-1.5V13")
    val stage = icon("M4 9V5.5A1.5 1.5 0 0 1 5.5 4H9M15 4h3.5A1.5 1.5 0 0 1 20 5.5V9M20 15v3.5a1.5 1.5 0 0 1-1.5 1.5H15M9 20H5.5A1.5 1.5 0 0 1 4 18.5V15")
    val more = icon(fill = circle(12.0, 5.5, 1.1) + circle(12.0, 12.0, 1.1) + circle(12.0, 18.5, 1.1))
    val plus = icon("M12 5v14M5 12h14")
    val minus = icon("M5 12h14")
    val close = icon("M6 6l12 12M18 6L6 18")
    val check = icon("M5 12.5l4.5 4.5L19 7.5", width = 2.4f)
    val reset = icon("M5 5v5h5M5.5 10a7.5 7.5 0 1 1-1 5")
    val volume = icon("M4 9.5v5h3.5L12 18.5v-13L7.5 9.5zM15.5 9a4 4 0 0 1 0 6M18 6.5a8 8 0 0 1 0 11")
    val phone = icon(rect(7.0, 3.0, 10.0, 18.0, 2.0) + "M11 18h2")
    val info = icon(circle(12.0, 12.0, 8.5) + "M12 11v5M12 8v.1")
    val globe = icon(circle(12.0, 12.0, 8.5) + "M3.5 12h17M12 3.5c3 3 3 14 0 17M12 3.5c-3 3-3 14 0 17")
    val folder = icon("M3.5 7A1.5 1.5 0 0 1 5 5.5h4l2 2.5h8A1.5 1.5 0 0 1 20.5 9.5v8A1.5 1.5 0 0 1 19 19H5a1.5 1.5 0 0 1-1.5-1.5z")
    val back = icon("M19 12H5M11 6l-6 6 6 6")
    val drag = icon("M9 6v.1M15 6v.1M9 12v.1M15 12v.1M9 18v.1M15 18v.1", width = 2.4f)
    val down = icon("M6 9.5l6 6 6-6")
    val right = icon("M9.5 6l6 6-6 6")
    val file = icon("M6 3.5h8l4 4v13H6zM14 3.5v4h4M12 17v-5M9.8 14l2.2-2.2 2.2 2.2")
    val keyboard = icon(rect(3.0, 6.5, 18.0, 11.0, 2.0) + "M7 10.5v.1M11 10.5v.1M15 10.5v.1M8 14h8")
    val grid = icon(rect(4.0, 4.0, 6.5, 6.5, 1.0) + rect(13.5, 4.0, 6.5, 6.5, 1.0) + rect(4.0, 13.5, 6.5, 6.5, 1.0) + rect(13.5, 13.5, 6.5, 6.5, 1.0))
    val rows = icon("M4 6.5h16M4 12h16M4 17.5h16")
    val edit = icon("M4.5 19.5l1-4.5L16 4.5l3.5 3.5L9 18.5zM13.5 7l3.5 3.5")
    val trash = icon("M4.5 6.5h15M9.5 6.5V4h5v2.500M6.500 6.500l.8 13.500h9.400l.8-13.500M10 10.500v6M14 10.500v6")
    val copy = icon(rect(8.5, 8.5, 11.5, 11.5, 2.0) + "M15.500 8.500V5.500A1.500 1.500 0 0 0 14 4H5.500A1.500 1.500 0 0 0 4 5.500V14a1.500 1.500 0 0 0 1.500 1.500h3")
    val bug = icon(rect(8.0, 8.0, 8.0, 12.0, 4.0) + "M9 8a3 3 0 0 1 6 0M4 14h4M16 14h4M5 8.500l3 2.500M19 8.500L16 11M5 19.500L8 17M19 19.500L16 17")
}

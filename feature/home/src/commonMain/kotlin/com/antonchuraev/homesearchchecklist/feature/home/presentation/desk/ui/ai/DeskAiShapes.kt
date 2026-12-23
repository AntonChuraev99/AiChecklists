package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTileColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiDrawing
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiMeasure
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiObject
import kotlin.math.ceil
import kotlin.math.min

// The seven objects of an AI widget (DESIGN_SPEC ai-widget-2026-12-23 §4). Each is a list of rounded rectangles in
// dp: pure functions, so the desk draws them on a canvas, the phone widget into a bitmap, and motion is a blend of
// two lists. The numbers are units of the drawing, not layout spacing.

/** One rounded rectangle, in dp of its box. [rotation] is in degrees around its centre. */
internal data class DeskAiShape(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val rx: Float,
    val ry: Float = rx,
    val rotation: Float = 0f,
    val fill: Color = Color.Transparent,
    val stroke: Color = Color.Transparent,
    val strokeWidth: Float = 0f,
    val dashed: Boolean = false,
)

private fun shape(
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    r: Float,
    fill: Color,
    rotation: Float = 0f,
    ry: Float = r,
    stroke: Color = Color.Transparent,
    strokeWidth: Float = 0f,
    dashed: Boolean = false,
): DeskAiShape {
    val width = w.coerceAtLeast(0f)
    val height = h.coerceAtLeast(0f)
    return DeskAiShape(x, y, width, height, min(r, width / 2), min(ry, height / 2), rotation, fill, stroke, strokeWidth, dashed)
}

// ─── Which object ───────────────────────────────────────────────────────────

/** Fewer balls than this and the jar looks empty, so it is not offered. */
internal const val JAR_MIN = 8
private const val JAR_MAX = 30
private const val SHELF_MAX = 20
private const val BASKET_MAX = 7
private const val PLANT_MAX = 12
private val BarbellRange = 2..6

/**
 * What is drawn for the chosen object: itself while the number fits it, else the next one in the table of the spec.
 * The stored recipe does not change by itself.
 *
 * @param hasTotal the measure has a goal or a total, so a share can be painted.
 */
internal fun DeskAiObject.drawnFor(measure: DeskAiMeasure, drawing: DeskAiDrawing, hasTotal: Boolean): DeskAiObject {
    if (measure == DeskAiMeasure.Countdown) return DeskAiObject.Calendar
    val whole = drawing.done + drawing.ahead
    return when (this) {
        // A sheet of a calendar without a date says nothing.
        DeskAiObject.Calendar -> measure.defaultObject.drawnFor(measure, drawing, hasTotal)
        DeskAiObject.Shelf -> if (drawing.done <= SHELF_MAX) this else DeskAiObject.Jar.drawnFor(measure, drawing, hasTotal)
        DeskAiObject.Barbell -> when {
            hasTotal && whole in BarbellRange -> this
            hasTotal -> DeskAiObject.Roller
            else -> DeskAiObject.Jar
        }
        DeskAiObject.Roller -> if (hasTotal) this else DeskAiObject.Jar
        DeskAiObject.Jar -> if (hasTotal && drawing.done > JAR_MAX) DeskAiObject.Roller else this
        DeskAiObject.Basket, DeskAiObject.Plant -> this
    }
}

/** The objects to choose from in the Change panel: those that would be drawn as themselves. */
internal fun deskAiObjectChoices(measure: DeskAiMeasure, drawing: DeskAiDrawing, hasTotal: Boolean, current: DeskAiObject): List<DeskAiObject> =
    DeskAiObject.entries.filter { it == current || it.drawnFor(measure, drawing, hasTotal) == it && (it != DeskAiObject.Jar || drawing.done >= JAR_MIN) }

// ─── The objects ────────────────────────────────────────────────────────────

/** [w] × [h] in dp. */
internal fun deskAiShapes(tileObject: DeskAiObject, drawing: DeskAiDrawing, c: AppTileColors, w: Float, h: Float): List<DeskAiShape> = when (tileObject) {
    DeskAiObject.Calendar -> calendar(c, w, h)
    DeskAiObject.Shelf -> shelf(drawing.done, c, w, h)
    DeskAiObject.Barbell -> barbell(drawing.done, drawing.done + drawing.ahead, c, w, h)
    DeskAiObject.Basket -> basket(drawing.done, c, w, h)
    DeskAiObject.Roller -> roller(drawing.share, c, w, h)
    DeskAiObject.Plant -> plant(drawing.done, c, w, h)
    DeskAiObject.Jar -> jar(drawing.done, c, w, h)
}

/** Where the words of the calendar stand, in dp of its box: the only text on an object. */
internal class DeskAiCalendarText(val centerX: Float, val monthY: Float, val dayY: Float, val daySize: Float, val width: Float)

private fun calendarWidth(w: Float) = min(w, 122f)
private fun calendarBand(h: Float) = min(28f, 0.27f * h)

internal fun deskAiCalendarText(w: Float, h: Float): DeskAiCalendarText = DeskAiCalendarText(
    centerX = w / 2,
    monthY = 8f + 0.72f * calendarBand(h),
    dayY = 0.5f * (8f + calendarBand(h) + h - 14f),
    daySize = min(50f, 0.46f * h),
    width = calendarWidth(w) - 12f,
)

private fun calendar(c: AppTileColors, w: Float, h: Float): List<DeskAiShape> {
    val width = calendarWidth(w)
    val x = (w - width) / 2
    val band = calendarBand(h)
    return listOfNotNull(
        shape(x + 6, 16f, width - 12, h - 14, 12f, c.dim),
        shape(x, 8f, width, h - 16, 12f, AppTilePalette.Paper),
        shape(x, 8f, width, band, 12f, c.mark),
        shape(x, 8 + band / 2, width, band / 2, 0f, c.mark),
        shape(x + 0.24f * width, 0f, 8f, 19f, 4f, AppTilePalette.Ink),
        shape(x + 0.76f * width - 8, 0f, 8f, 19f, 4f, AppTilePalette.Ink),
        // On a low sheet the number stands on this line: it goes, the number stays.
        shape(x + width / 2 - 12, h - 19, 24f, 3f, 1.5f, c.soft).takeIf { h >= 100f },
    )
}

private val BookWidths = listOf(13f, 10f, 15f, 11f, 12f, 14f, 10f, 13f, 12f, 11f)
private val BookHeights = listOf(0.92f, 0.76f, 0.86f, 1f, 0.7f, 0.9f, 0.8f, 0.96f, 0.74f, 0.88f)

private fun shelf(count: Int, c: AppTileColors, w: Float, h: Float): List<DeskAiShape> {
    val colors = listOf(c.mark, AppTilePalette.Paper, c.dim, c.soft, c.mark, AppTilePalette.Sun, c.dim, AppTilePalette.Paper, c.soft, c.mark)
    val rows = if (count > 9) 2 else 1
    val rowHeight = h / rows
    val out = ArrayList<DeskAiShape>()
    repeat(rows) { out += shape(0f, rowHeight * (it + 1) - 5, w, 5f, 2.5f, c.soft) }
    val slots = if (count == 0) 4 else count
    var row = 0
    var x = 4f
    for (i in 0 until slots) {
        val thick = BookWidths[i % 10] + if (rows == 2) 0f else 3f
        val tall = (rowHeight - 13) * BookHeights[i % 10] * if (rows == 2) 1f else 0.8f
        // On a wide tile all of them would fit the upper board and leave the lower one bare.
        val halfDone = rows == 2 && row == 0 && i == 10
        if (halfDone || x + thick + 1 > w - (if (rows == 2) 0f else 4f)) {
            // Past the last board there is no more room: the phrase has the number.
            if (row == rows - 1) break
            row++
            x = 4f
        }
        val foot = rowHeight * (row + 1) - 5
        if (count == 0) {
            out += shape(x + 1, foot - tall, thick, tall, 3f, c.box, stroke = c.dim, strokeWidth = 2f, dashed = true)
        } else {
            val leans = i == slots - 1 && slots > 1 && x + thick + 18 < w
            out += shape(
                x + if (leans) 0.12f * tall else 0f,
                foot - tall + if (leans) 1f else 0f,
                thick,
                tall,
                3f,
                colors[(i * 7 + row) % 10],
                rotation = if (leans) -13f else 0f,
            )
        }
        x += thick + if (count == 0) 5f else 1.5f
    }
    return out
}

private fun barbell(done: Int, total: Int, c: AppTileColors, w: Float, h: Float): List<DeskAiShape> {
    val y = h / 2
    val pairs = ceil(total / 2f).toInt().coerceAtLeast(1)
    val thick = min(20f, (w / 2 - 24) / pairs - 4).coerceAtLeast(4f)
    val out = ArrayList<DeskAiShape>()
    out += shape(0f, y - 4, w, 8f, 4f, c.soft)
    for (i in 0 until total) {
        val layer = i / 2
        val tall = h * (0.94f - 0.2f * layer).coerceAtLeast(0.2f)
        val x = if (i % 2 == 1) w / 2 + 22 + layer * (thick + 4) else w / 2 - 22 - thick - layer * (thick + 4)
        out += if (i < done) {
            shape(x, y - tall / 2, thick, tall, 6f, if (layer % 2 == 1) AppTilePalette.Paper else c.mark)
        } else {
            shape(x + 1, y - tall / 2 + 1, thick - 2, tall - 2, 5f, c.box, stroke = c.dim, strokeWidth = 2f, dashed = true)
        }
    }
    val edge = 22 + pairs * (thick + 4)
    out += shape(w / 2 - edge - 5, y - 8, 5f, 16f, 2f, c.dim)
    out += shape(w / 2 + edge, y - 8, 5f, 16f, 2f, c.dim)
    return out
}

/** One thing in the basket: where it stands from the middle of the rim, its size, corner and lean. */
private class Good(val dx: Float, val w: Float, val h: Float, val r: Float, val fill: (AppTileColors) -> Color, val rotation: Float)

private val Goods = listOf(
    Good(-34f, 30f, 30f, 15f, { AppTilePalette.Paper }, 0f),
    Good(20f, 22f, 46f, 4f, { it.soft }, 8f),
    Good(-6f, 28f, 28f, 14f, { AppTilePalette.Sun }, 0f),
    Good(-56f, 15f, 52f, 7f, { AppTilePalette.Paper }, -14f),
    Good(42f, 26f, 26f, 13f, { it.dim }, 0f),
    Good(4f, 18f, 38f, 5f, { it.mark }, -7f),
    Good(-20f, 24f, 24f, 12f, { it.soft }, 0f),
)

private fun basket(count: Int, c: AppTileColors, w: Float, h: Float): List<DeskAiShape> {
    val m = w / 2
    val rim = 0.5f * h
    val slat = (h - rim - 4) / 3
    val out = ArrayList<DeskAiShape>()
    out += shape(m - 46, 2f, 92f, rim + 4, 46f, Color.Transparent, stroke = c.soft, strokeWidth = 5f)
    Goods.take(count.coerceIn(0, BASKET_MAX)).forEach { good ->
        out += shape(m + good.dx, rim - good.h + 12, good.w, good.h, good.r, good.fill(c), rotation = good.rotation)
    }
    listOf(136f, 126f, 114f).forEachIndexed { i, width ->
        val fits = min(width, w - i * 10)
        out += shape(m - fits / 2, rim + i * (slat + 2), fits, slat, if (i == 0) 7f else 5f, if (i == 0) c.mark else c.dim)
    }
    return out
}

private fun roller(share: Float, c: AppTileColors, w: Float, h: Float): List<DeskAiShape> {
    val x = share.coerceIn(0f, 1f) * (w - 46)
    val y = 6f
    val tall = min(66f, 0.62f * h)
    val handle = y + tall / 2 + 0.3f * h
    return listOf(
        shape(0f, y, w, tall, 10f, c.box),
        // A finished wall has no unpainted end behind the handle.
        shape(0f, y, if (share >= 1f) w else maxOf(x + 8, 16f), tall, 10f, c.mark),
        shape(x, y - 4, 18f, tall + 8, 6f, AppTilePalette.Paper),
        shape(x + 17, y + tall / 2 - 3, 18f, 6f, 3f, c.soft),
        shape(x + 29, y + tall / 2 - 3, 6f, 0.35f * h, 3f, c.soft),
        shape(x + 24, handle, 16f, h - handle, 7f, AppTilePalette.Sun),
    )
}

private fun plant(days: Int, c: AppTileColors, w: Float, h: Float): List<DeskAiShape> {
    val leaves = days.coerceIn(0, PLANT_MAX)
    val m = w / 2
    val pot = min(32f, 0.3f * h)
    val top = h - pot - 9
    val layers = ceil(leaves / 2f).toInt()
    val stem = min(top - 4, 10f + layers * 13)
    val step = min(13f, (top - 14) / maxOf(1, layers))
    val out = ArrayList<DeskAiShape>()
    out += shape(m - 24, h - pot, 48f, pot, 10f, AppTilePalette.Paper)
    out += shape(m - 29, h - pot - 9, 58f, 13f, 5f, AppTilePalette.Sun)
    out += shape(m - 2, top - stem, 4f, stem, 2f, c.soft)
    for (i in 0 until leaves) {
        val side = if (i % 2 == 1) 1 else -1
        val layer = i / 2
        val width = 38 - 2.6f * layer
        val y = top - 12 - layer * step
        val fill = when {
            i >= leaves - 2 -> c.mark
            layer % 2 == 1 -> c.dim
            else -> lerp(c.dim, c.mark, 0.45f)
        }
        out += shape(m + if (side > 0) 1f else -width - 1, y - 8 - 0.13f * width, width, 15f, width / 2, fill, rotation = side * -26f, ry = 7.5f)
    }
    return out
}

private fun jar(count: Int, c: AppTileColors, w: Float, h: Float): List<DeskAiShape> {
    val x = (w - 108) / 2
    val ball = 16f
    val colors = listOf(c.mark, AppTilePalette.Paper, c.dim, c.soft, AppTilePalette.Sun)
    val out = ArrayList<DeskAiShape>()
    out += shape(x, 12f, 108f, h - 12, 20f, c.box, stroke = c.soft, strokeWidth = 3f)
    out += shape(x + 8, 2f, 92f, 12f, 5f, c.soft)
    // A low tile holds fewer rows: a ball never stands on the lid.
    val rows = ((h - 6 - 16 - ball) / (ball - 1.5f)).toInt() + 1
    for (i in 0 until count.coerceIn(0, min(JAR_MAX, rows.coerceAtLeast(1) * 6))) {
        val row = i / 6
        val column = i % 6
        val shift = if (row % 2 == 1) 1.5f else -1f
        out += shape(x + 6 + column * ball + shift + 0.5f, h - 6 - ball - row * (ball - 1.5f), ball - 1, ball - 1, 8f, colors[(i * 3 + row) % 5])
    }
    return out
}

// ─── The build: loose shapes that keep turning into objects ─────────────────

private const val SEGMENT_MILLIS = 1500f
private const val PIECE_MILLIS = 620f
private const val PIECE_STAGGER = 45f
internal const val BUILD_PIECES = 7

/** x and y as shares of the box, then width, height, corner and lean at a box 154 wide. */
private val Loose = listOf(
    floatArrayOf(0.04f, 0.52f, 38f, 38f, 8f, -14f),
    floatArrayOf(0.34f, 0.2f, 30f, 30f, 15f, 0f),
    floatArrayOf(0.58f, 0.56f, 46f, 18f, 9f, 12f),
    floatArrayOf(0.8f, 0.16f, 20f, 42f, 6f, 18f),
    floatArrayOf(0.3f, 0.72f, 52f, 14f, 7f, -6f),
    floatArrayOf(0.12f, 0.12f, 18f, 34f, 5f, 10f),
    floatArrayOf(0.74f, 0.76f, 26f, 26f, 6f, -20f),
)

private val PaperColors = listOf(
    AppTilePalette.Paper,
    AppTilePalette.Sun,
    AppTilePalette.Blue.mark,
    AppTilePalette.Pink.mark,
    AppTilePalette.Green.mark,
    AppTilePalette.Lilac.mark,
    AppTilePalette.Peach.mark,
)

private val LoopObjects = listOf(
    DeskAiObject.Shelf to DeskAiDrawing(done = 6),
    DeskAiObject.Plant to DeskAiDrawing(done = 4),
    DeskAiObject.Roller to DeskAiDrawing(done = 3, ahead = 3, share = 0.5f),
    DeskAiObject.Calendar to DeskAiDrawing(done = 0),
    DeskAiObject.Barbell to DeskAiDrawing(done = 4),
)

/** Composition [index] of the loop: the loose shapes first, then the objects in turn, each made of the same seven papers. */
private fun composition(index: Int, w: Float, h: Float): List<DeskAiShape> {
    val shapes = if (index <= 0) {
        Loose.map { s ->
            val k = w / 154f
            shape(s[0] * w, s[1] * h, s[2] * k, s[3] * k, s[4] * k, Color.Transparent, rotation = s[5])
        }
    } else {
        val (tileObject, drawing) = LoopObjects[(index - 1) % LoopObjects.size]
        deskAiShapes(tileObject, drawing, AppTilePalette.Graphite, w, h).take(BUILD_PIECES)
    }
    return shapes.mapIndexed { i, s -> s.copy(fill = PaperColors[i % PaperColors.size], stroke = Color.Transparent, strokeWidth = 0f) }
}

/** The still picture under reduced motion, and the first thing a test sees. */
internal fun deskAiBuildStill(w: Float, h: Float): List<DeskAiShape> = composition(1, w, h)

/** The loop at [millis] since the build came on screen. */
internal fun deskAiBuildShapes(millis: Float, w: Float, h: Float): List<DeskAiShape> {
    val segment = (millis / SEGMENT_MILLIS).toInt().coerceAtLeast(0)
    val inSegment = millis - segment * SEGMENT_MILLIS
    val from = composition(segment, w, h)
    val to = composition(segment + 1, w, h)
    return List(maxOf(from.size, to.size)) { i ->
        blend(from.getOrNull(i), to.getOrNull(i), overshoot((inSegment - i * PIECE_STAGGER) / PIECE_MILLIS))
    }
}

/** Ease-out that goes a little past its end, as paper pushed into place. */
internal fun overshoot(progress: Float): Float {
    val t = progress.coerceIn(0f, 1f) - 1f
    return 1f + 2.25f * t * t * t + 1.25f * t * t
}

// ─── Blending and drawing ───────────────────────────────────────────────────

/**
 * [t] of the way from [from] to [to]. A shape that only one of the lists has fades in its own place; it is never
 * stretched out of a neighbour.
 */
internal fun blend(from: DeskAiShape?, to: DeskAiShape?, t: Float): DeskAiShape {
    val k = t.coerceIn(0f, 1f)
    if (to == null) return requireNotNull(from).faded(1f - k)
    if (from == null) return to.faded(k)
    return DeskAiShape(
        x = mix(from.x, to.x, t),
        y = mix(from.y, to.y, t),
        w = mix(from.w, to.w, t).coerceAtLeast(0f),
        h = mix(from.h, to.h, t).coerceAtLeast(0f),
        rx = mix(from.rx, to.rx, t).coerceAtLeast(0f),
        ry = mix(from.ry, to.ry, t).coerceAtLeast(0f),
        rotation = mix(from.rotation, to.rotation, t),
        fill = tint(from.fill, to.fill, k),
        stroke = tint(from.stroke, to.stroke, k),
        strokeWidth = mix(from.strokeWidth, to.strokeWidth, k),
        dashed = if (k < 0.5f) from.dashed else to.dashed,
    )
}

internal fun DeskAiShape.faded(alpha: Float): DeskAiShape =
    if (alpha >= 1f) this else copy(fill = fill.copy(alpha = fill.alpha * alpha), stroke = stroke.copy(alpha = stroke.alpha * alpha))

private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t

/** "No colour" is black under its zero alpha: such an end takes the other end's colour, or the blend turns muddy. */
private fun tint(a: Color, b: Color, t: Float): Color = lerp(
    if (a.alpha == 0f) b.copy(alpha = 0f) else a,
    if (b.alpha == 0f) a.copy(alpha = 0f) else b,
    t,
)

internal fun DrawScope.drawDeskAiShape(s: DeskAiShape, dyDp: Float = 0f) {
    val u = density
    val topLeft = Offset(s.x * u, (s.y + dyDp) * u)
    val size = Size(s.w * u, s.h * u)
    val corner = CornerRadius(s.rx * u, s.ry * u)
    rotate(s.rotation, pivot = Offset(topLeft.x + size.width / 2, topLeft.y + size.height / 2)) {
        if (s.fill.alpha > 0f) drawRoundRect(s.fill, topLeft, size, corner)
        if (s.stroke.alpha > 0f && s.strokeWidth > 0f) {
            val dash = if (s.dashed) PathEffect.dashPathEffect(floatArrayOf(5f * u, 4f * u)) else null
            drawRoundRect(s.stroke, topLeft, size, corner, style = Stroke(s.strokeWidth * u, pathEffect = dash))
        }
    }
}

package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTileColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDayMark
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskMarkState
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// The drawing of the things on the Home tiles (R6): pure functions of their arguments, no Composition, no
// text, no clock of their own. The composables of DeskTileObjects.kt and the launcher widgets' bitmaps both
// call them. Each one fills the scope's `size`; shapes and offsets are the approved canvas's, 1px = 1dp.

// ─── The day's arc ──────────────────────────────────────────────────────────

/** The hours the arc covers; anything outside sits on its end. */
private const val ArcFrom = 7f
private const val ArcTo = 22f

/** Where the sun rests when it does not show the hour. */
object DeskSun {
    /** Just up: nothing planned yet, or the day shown is tomorrow. */
    const val Rising = 7.2f

    /** Almost down: everything is done. */
    const val Setting = 21.6f
}

/**
 * The nearest task ahead: the earliest open mark at or after [nowMillis], whichever tile shows its row;
 * `null` = nothing timed is ahead. Its ring is the sun's colour, here and at its row.
 */
fun deskNearestOpenMark(marks: List<DeskDayMark>, nowMillis: Long): DeskDayMark? =
    marks.filter { it.state == DeskMarkState.Open && it.atMillis != null && it.atMillis >= nowMillis }.minByOrNull { it.atMillis ?: Long.MAX_VALUE }

/**
 * The day as the sun's path: the sun is [nowMillis], a white ring an open task, a sun-coloured one the
 * nearest of them, a filled dot a done task, a coral ring an overdue one.
 *
 * @param dayStartMillis local midnight of the day drawn.
 * @param restAt an hour the sun rests at instead of now ([DeskSun]).
 * @param small the one-row form: a smaller sun and dots.
 */
fun DrawScope.drawDeskDayArc(
    colors: AppTileColors,
    marks: List<DeskDayMark>,
    dayStartMillis: Long,
    nowMillis: Long,
    restAt: Float? = null,
    small: Boolean = false,
) = drawDayArc(colors, marks, marks, 1f, dayStartMillis, nowMillis, restAt ?: ((nowMillis - dayStartMillis) / MillisPerHour), small)

/** [drawDeskDayArc] between two sets of marks: [fade] of the way from [from] to [to], the sun at [sunHour]. */
internal fun DrawScope.drawDayArc(
    colors: AppTileColors,
    from: List<DeskDayMark>,
    to: List<DeskDayMark>,
    fade: Float,
    dayStartMillis: Long,
    nowMillis: Long,
    sunHour: Float,
    small: Boolean,
) {
    val u = density
    val sun = (if (small) 7f else 8.5f) * u
    val base = size.height - 3f * u
    val side = sun + 3f * u
    val rise = base - sun - 4f * u
    if (rise <= 0f || size.width <= side * 2) return
    fun at(hour: Float): Offset {
        val f = ((hour - ArcFrom) / (ArcTo - ArcFrom)).coerceIn(0f, 1f)
        return Offset(side + (size.width - 2 * side) * f, base - rise * sin(PI.toFloat() * f))
    }
    fun path(a: Float, b: Float) = Path().apply {
        for (i in 0..ArcSteps) {
            val p = at(a + (b - a) * i / ArcSteps)
            if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
        }
    }
    val passed = sunHour.coerceIn(ArcFrom, ArcTo)
    if (passed > ArcFrom) {
        val walked = path(ArcFrom, passed)
        drawPath(
            Path().apply {
                addPath(walked)
                lineTo(at(passed).x, base)
                lineTo(at(ArcFrom).x, base)
                close()
            },
            colors.box,
        )
    }
    if (passed < ArcTo) {
        drawPath(
            path(passed, ArcTo),
            colors.dim,
            style = Stroke(2.5f * u, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f * u, 6f * u))),
        )
    }
    if (passed > ArcFrom) drawPath(path(ArcFrom, passed), colors.mark, style = Stroke(3f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))

    val hourPerPx = (ArcTo - ArcFrom) / (size.width - 2 * side)
    fun dots(marks: List<DeskDayMark>, alpha: Float) {
        if (alpha <= 0f) return
        val nearest = deskNearestOpenMark(marks, nowMillis)
        val timed = marks.mapNotNull { m -> m.atMillis?.let { ((it - dayStartMillis) / MillisPerHour).coerceIn(ArcFrom, ArcTo) to m } }.sortedBy { it.first }
        val (past, ahead) = timed.partition { passed > DeskSun.Rising && it.first <= passed }
        // Dots give way to the sun and to each other; many of them stand closer.
        val nearAhead = passed + (sun + (if (small) 7f else 7.5f) * u) * hourPerPx
        val stepAhead = min((if (small) 10f else 11f) * u * hourPerPx, (ArcTo - nearAhead).coerceAtLeast(0f) / ahead.size.coerceAtLeast(1))
        var low = nearAhead
        val placed = ArrayList<Pair<Float, DeskDayMark>>(timed.size)
        ahead.forEach { (h, m) ->
            val x = maxOf(h, low)
            placed += x to m
            low = x + stepAhead
        }
        val nearPast = passed - (sun + 6f * u) * hourPerPx
        val stepPast = min(10f * u * hourPerPx, (nearPast - ArcFrom).coerceAtLeast(0f) / past.size.coerceAtLeast(1))
        var high = nearPast
        past.asReversed().forEach { (h, m) ->
            val x = min(h, high)
            placed += x to m
            high = x - stepPast
        }
        placed.forEach { (h, m) ->
            val p = at(h)
            when (m.state) {
                DeskMarkState.Done -> {
                    drawCircle(colors.ground, 5.25f * u, p, alpha)
                    drawCircle(colors.mark, 3.75f * u, p, alpha)
                }
                DeskMarkState.Overdue -> {
                    drawCircle(AppTilePalette.Alert, 7.75f * u, p, alpha)
                    drawCircle(AppTilePalette.AlertGround, 5.25f * u, p, alpha)
                }
                DeskMarkState.Open -> {
                    val r = (if (small) 4f else 5f) * u
                    drawCircle(colors.ground, r, p, alpha)
                    drawCircle(if (m === nearest) AppTilePalette.Sun else AppTilePalette.Ink, r, p, alpha, Stroke((if (small) 2f else 2.5f) * u))
                }
            }
        }
    }
    if (fade < 1f) dots(from, 1f - fade)
    dots(to, fade)

    clipRect(bottom = base) {
        val p = at(passed)
        drawCircle(colors.ground, sun + 1.5f * u, p)
        drawCircle(AppTilePalette.Sun, sun - 1.5f * u, p)
    }
    drawLine(colors.soft, Offset(1f * u, base), Offset(size.width - 1f * u, base), 2f * u, StrokeCap.Round)
}

private const val ArcSteps = 40
internal const val MillisPerHour = 3_600_000f

// ─── The dial ───────────────────────────────────────────────────────────────

/** What the reminder's dial shows. */
sealed interface DeskDial {
    /** No reminder: a dashed, empty face. */
    data object Empty : DeskDial

    /** Within the hour (or missed): a sector from now to [dueMinute]; the hand is now. */
    data class Countdown(val dueMinute: Int, val dueAtMillis: Long, val missed: Boolean) : DeskDial

    /** Later: the hands stand at the reminder's own time. */
    data class At(val hour: Int, val minute: Int) : DeskDial
}

/** The reminder's round face, as large as the scope's smaller side; the hand of a countdown is [nowMillis]. */
fun DrawScope.drawDeskDial(colors: AppTileColors, dial: DeskDial, nowMillis: Long) {
    val u = density * (size.minDimension / density / 58f).coerceIn(0.8f, 1.4f)
    val c = center
    val r = size.minDimension / 2 - 1.5f * density
    fun point(minute: Float, reach: Float): Offset {
        val a = minute * 6f * PI.toFloat() / 180f
        return Offset(c.x + reach * sin(a), c.y - reach * cos(a))
    }
    drawCircle(colors.box, r, c)
    var sector: ClosedFloatingPointRange<Float>? = null
    var hand: Float? = null
    when (dial) {
        DeskDial.Empty -> drawCircle(
            colors.dim,
            r - 1f * density,
            c,
            style = Stroke(2f * density, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f * density, 5f * density))),
        )
        is DeskDial.Countdown -> {
            val left = (dial.dueAtMillis - nowMillis) / 60_000f
            val due = dial.dueMinute.toFloat()
            if (left > 0f) {
                val open = left.coerceAtMost(60f)
                sector = (due - open)..due
                hand = due - open
            } else {
                val late = (-left).coerceAtMost(60f)
                if (dial.missed) sector = due..(due + late)
                hand = due - left
            }
            sector?.let { s ->
                drawArc(
                    color = if (dial.missed) AppTilePalette.AlertGround else colors.mark,
                    startAngle = s.start * 6f - 90f,
                    sweepAngle = (s.endInclusive - s.start) * 6f,
                    useCenter = true,
                    topLeft = Offset(c.x - r, c.y - r),
                    size = Size(r * 2, r * 2),
                )
            }
        }
        is DeskDial.At -> Unit
    }
    for (i in 0 until 12) {
        val m = i * 5f
        val inside = sector?.let { s -> m in s || m + 60f in s || m - 60f in s } == true
        val main = i % 3 == 0
        drawLine(
            if (inside) colors.box else colors.soft,
            point(m, r - 3f * u),
            point(m, r - (if (main) 8f else 6f) * u),
            (if (main) 2f else 1.5f) * u,
            StrokeCap.Round,
        )
    }
    hand?.let { drawLine(AppTilePalette.Ink, c, point(it, r - 9f * u), 3f * u, StrokeCap.Round) }
    if (dial is DeskDial.At) {
        drawLine(colors.mark, c, point((dial.hour % 12 + dial.minute / 60f) * 5f, r - 15f * u), 3f * u, StrokeCap.Round)
        drawLine(colors.mark, c, point(dial.minute.toFloat(), r - 9f * u), 3f * u, StrokeCap.Round)
    }
    drawCircle(AppTilePalette.Ink, 3.5f * u, c)
}

// ─── The ring pad ───────────────────────────────────────────────────────────

/** How much of a pad's top its rings take. */
val DeskPadRings: Dp = 18.dp

/**
 * A ring-bound paper pad. Its foot runs 14dp past the scope's bounds, so it looks torn off by the tile's
 * edge: clip to the tile. The content starts [DeskPadRings] from the top.
 */
fun DrawScope.drawDeskPad(colors: AppTileColors) {
    val u = density
    val corner = CornerRadius(14f * u)
    drawRoundRect(AppTilePalette.Paper, Offset(0f, 6f * u), Size(size.width, size.height + 14f * u), corner)
    val w = size.width / u
    val n = maxOf(5, ((w - 24f) / 18f).toInt())
    val step = (w - 28f) / (n - 1)
    repeat(n) { i ->
        val x = (14f + i * step) * u
        drawCircle(colors.ground, 3f * u, Offset(x, 13.5f * u))
        drawRoundRect(colors.mark, Offset(x - 1.75f * u, 1f * u), Size(3.5f * u, 13f * u), CornerRadius(1.75f * u))
    }
}

// ─── The abacus ─────────────────────────────────────────────────────────────

/** Above this many items a bead is too small to be one; a solid bar takes over. */
const val DeskAbacusMax = 12

/** One bead per item in rods of [perRow]; [done] beads stand at the left post (a fraction is one on its way). */
fun DrawScope.drawDeskAbacus(colors: AppTileColors, done: Float, total: Int, perRow: Int) {
    val u = density
    val post = 7f * u
    val rows = ceil(total / perRow.toFloat()).toInt().coerceAtLeast(1)
    val rowH = size.height / rows
    val gap = 2f * u
    val bw = min(22f * u, (size.width - 2 * post - 16f * u) / perRow - gap)
    val bh = min(rowH - 7f * u, 30f * u)
    val corner = CornerRadius(min(7f * u, bw / 2.2f))
    for (r in 0 until rows) {
        val inRow = min(perRow, total - r * perRow)
        val y = rowH * r + rowH / 2
        drawLine(colors.soft, Offset(post, y), Offset(size.width - post, y), 2f * u)
        for (i in 0 until inRow) {
            val p = (done - (r * perRow + i)).coerceIn(0f, 1f)
            val left = post + gap + i * (bw + gap)
            val right = size.width - post - (inRow - i) * (bw + gap)
            val at = Offset(right + (left - right) * p, y - bh / 2)
            drawRoundRect(lerp(colors.box, colors.mark, p), at, Size(bw, bh), corner)
            if (p < 1f) {
                val e = 1f * u
                drawRoundRect(colors.dim, Offset(at.x + e, at.y + e), Size(bw - 2 * e, bh - 2 * e), corner, Stroke(2f * u), 1f - p)
            }
        }
    }
    listOf(0f, size.width - post).forEach { x -> drawRoundRect(colors.soft, Offset(x, 0f), Size(post, size.height), CornerRadius(3.5f * u)) }
}

/** Progress of a long list, as tall as the scope. */
fun DrawScope.drawDeskBar(colors: AppTileColors, fraction: Float) {
    val corner = CornerRadius(size.height / 2)
    drawRoundRect(colors.box, cornerRadius = corner)
    val w = (size.width * fraction).coerceAtLeast(if (fraction > 0f) size.height else 0f)
    if (w > 0f) drawRoundRect(colors.mark, size = Size(w, size.height), cornerRadius = corner)
}

// ─── Bricks ─────────────────────────────────────────────────────────────────

/** Bricks a day's column holds; above it the top slot says how many more. */
const val DeskBricksMax = 4

/** Bricks drawn for [count] things: all of them, or one fewer than fit, leaving the top slot for "+N". */
fun deskBricksDrawn(count: Int): Int = if (count > DeskBricksMax) DeskBricksMax - 1 else count

/** One day of the week: a brick per thing from the foot up, a flat line for none. The caller writes "+N" in the top slot. */
fun DrawScope.drawDeskBricks(colors: AppTileColors, count: Int, today: Boolean, brickWidth: Dp) {
    val u = density
    val bw = min(brickWidth.toPx(), size.width - 4f * u)
    val x = (size.width - bw) / 2
    val gap = 3f * u
    val bh = size.height / DeskBricksMax - gap
    if (count == 0) {
        drawRoundRect(colors.dim, Offset(x, size.height - gap), Size(bw, gap), CornerRadius(gap / 2))
    }
    repeat(deskBricksDrawn(count)) { k ->
        drawRoundRect(
            if (today) AppTilePalette.Paper else colors.dim,
            Offset(x, size.height - (k + 1) * bh - k * gap),
            Size(bw, bh),
            CornerRadius(4f * u),
        )
    }
}

// ─── Folders ────────────────────────────────────────────────────────────────

/**
 * A project folder: the darker part of its front is the share done. The front runs [runOff] past the
 * scope's foot (the next folder or the tile's edge covers it); a [ghost] is a dashed outline within it.
 *
 * @param tab 0 · 1 · 2 = the tab at the start, in the middle, at the end.
 */
fun DrawScope.drawDeskFolder(colors: AppTileColors, fraction: Float, tab: Int, ghost: Boolean = false, runOff: Dp = 34.dp) {
    val u = density
    val w = size.width
    val tabAt = when (tab % 3) {
        0 -> 0f
        1 -> (w / u - 52f) / 2f
        else -> w / u - 60f
    }
    val front = folderPath(w / u, size.height / u + if (ghost) -4f else runOff.value, tabAt, 52f, 10f, 8f, u)
    if (ghost) {
        drawPath(front, colors.dim, style = Stroke(2f * u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f * u, 6f * u))))
    } else {
        drawPath(front, colors.ground, style = Stroke(5f * u))
        drawFolderFront(front, w * fraction)
    }
}

/** Up to three folders, one behind another: the projects at a glance. They run off the scope's foot. */
fun DrawScope.drawDeskFolderStack(colors: AppTileColors, fractions: List<Float>) {
    val u = density
    val w = size.width / u
    // On a narrow stack the tabs step less, so the last one stays on its folder.
    val last = (w - 34f).coerceIn(0f, 26f)
    val tabs = floatArrayOf(0f, last * 0.58f, last)
    fractions.take(3).forEachIndexed { k, f ->
        val front = folderPath(w, 62f, tabs[k], 28f, 6f, 5f, u)
        val dy = k * 24f * u
        front.translate(Offset(0f, dy))
        drawPath(front, colors.ground, style = Stroke(4f * u))
        drawFolderFront(front, size.width * f)
    }
}

private fun DrawScope.drawFolderFront(front: Path, doneWidth: Float) {
    drawPath(front, AppTilePalette.FolderRest, style = Fill)
    if (doneWidth > 0f) {
        clipPath(front) { drawRect(AppTilePalette.FolderDone, size = Size(doneWidth, size.height + 200f * density)) }
    }
}

/** A folder's front with its tab at [tab]; all values in dp, scaled by [u]. */
private fun folderPath(w: Float, h: Float, tab: Float, tabWidth: Float, tabHeight: Float, r: Float, u: Float): Path = Path().apply {
    fun x(v: Float) = v * u
    moveTo(0f, x(h))
    if (tab > r) {
        lineTo(0f, x(tabHeight + r))
        quadraticTo(0f, x(tabHeight), x(r), x(tabHeight))
        lineTo(x(tab), x(tabHeight))
        lineTo(x(tab + tabHeight * 0.5f), x(tabHeight * 0.3f))
        quadraticTo(x(tab + tabHeight * 0.7f), 0f, x(tab + tabHeight * 1.1f), 0f)
    } else {
        lineTo(0f, x(r))
        quadraticTo(0f, 0f, x(r), 0f)
    }
    lineTo(x(tab + tabWidth - tabHeight), 0f)
    quadraticTo(x(tab + tabWidth - tabHeight * 0.6f), 0f, x(tab + tabWidth - tabHeight * 0.4f), x(tabHeight * 0.3f))
    lineTo(x(tab + tabWidth + tabHeight * 0.1f), x(tabHeight))
    lineTo(x(w - r), x(tabHeight))
    quadraticTo(x(w), x(tabHeight), x(w), x(tabHeight + r))
    lineTo(x(w), x(h))
    close()
}

// ─── What a checklist can start from ────────────────────────────────────────

/** A printed photo: paper with a rounded edge, the picture, and [labelHeight] of paper left for its name. */
fun DrawScope.drawDeskSnapshot(labelHeight: Dp = 34.dp) {
    val u = density
    val frame = 6f * u
    val h = size.height - labelHeight.toPx()
    drawRoundRect(AppTilePalette.Paper, cornerRadius = CornerRadius(10f * u))
    if (h <= frame * 2) return
    val picture = Path().apply {
        addRoundRect(RoundRect(frame, frame, size.width - frame, h, CornerRadius(6f * u)))
    }
    clipPath(picture) {
        val w = size.width
        drawRect(AppTilePalette.PhotoSky, size = Size(w, h))
        drawCircle(AppTilePalette.Sun, min(w, h) * 0.13f, Offset(w * 0.7f, h * 0.36f))
        drawPath(
            Path().apply {
                moveTo(0f, h * 0.8f)
                lineTo(w * 0.34f, h * 0.42f)
                lineTo(w * 0.62f, h * 0.78f)
                lineTo(w * 0.78f, h * 0.62f)
                lineTo(w, h * 0.86f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            },
            AppTilePalette.PhotoHills,
        )
    }
}

/** A sheet of paper with a folded corner and two lines of text; the caller writes its name at the foot. */
fun DrawScope.drawDeskSheet(colors: AppTileColors = AppTilePalette.Pink) {
    val u = density
    val w = size.width
    val h = size.height
    val fold = 18f * u
    val r = 10f * u
    val sheet = Path().apply {
        moveTo(0f, r)
        arcTo(Rect(0f, 0f, r * 2, r * 2), 180f, 90f, false)
        lineTo(w - fold, 0f)
        lineTo(w, fold)
        lineTo(w, h - r)
        arcTo(Rect(w - r * 2, h - r * 2, w, h), 0f, 90f, false)
        lineTo(r, h)
        arcTo(Rect(0f, h - r * 2, r * 2, h), 90f, 90f, false)
        close()
    }
    val corner = Path().apply {
        moveTo(w - fold, 0f)
        lineTo(w, fold)
        lineTo(w - fold + 5f * u, fold)
        quadraticTo(w - fold, fold, w - fold, fold - 5f * u)
        close()
    }
    drawPath(sheet, colors.mark)
    drawPath(corner, colors.dim)
    val y = h * 0.26f
    drawLine(colors.tick, Offset(12f * u, y), Offset(w - fold - 10f * u, y), 3f * u, StrokeCap.Round)
    drawLine(colors.tick, Offset(12f * u, y + 8f * u), Offset(w * 0.56f, y + 8f * u), 3f * u, StrokeCap.Round)
}

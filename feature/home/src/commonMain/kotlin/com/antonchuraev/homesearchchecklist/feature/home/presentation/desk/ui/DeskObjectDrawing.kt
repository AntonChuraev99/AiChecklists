package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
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
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

// The drawing of the things on the Home tiles (R6): pure functions of their arguments, no Composition, no
// text, no clock of their own. The composables of DeskTileObjects.kt and the launcher widgets' bitmaps both
// call them. Each one fills the scope's `size`; shapes and offsets are the approved canvas's, 1px = 1dp.

// ─── The day's arc ──────────────────────────────────────────────────────────

/** The hours the arc covers; anything outside sits on its end. */
private const val ArcFrom = 7f
private const val ArcTo = 22f

/** Hours from the start of the path within which nothing is behind the sun yet. */
private const val SunUp = 0.2f

/**
 * The nearest task ahead: the earliest open mark at or after [nowMillis], whichever tile shows its row;
 * `null` = nothing timed is ahead. Its ring is the sun's colour, here and at its row.
 */
fun deskNearestOpenMark(marks: List<DeskDayMark>, nowMillis: Long): DeskDayMark? =
    marks.filter { it.state == DeskMarkState.Open && it.atMillis != null && it.atMillis >= nowMillis }.minByOrNull { it.atMillis ?: Long.MAX_VALUE }

/** The path the sun and the moon travel in a scope of this size: half an ellipse, from the horizon over the top and down to it. */
private class SkyPath(scope: DrawScope, small: Boolean, private val from: Float, private val to: Float) {
    private val width = scope.size.width
    val u = scope.density
    /** The radius of the disc that travels it. */
    val disc = (if (small) 7f else 8.5f) * u
    val base = scope.size.height - 3f * u
    private val side = disc + 3f * u
    private val rise = base - disc - 4f * u
    val fits = rise > 0f && width > side * 2
    val hourPerPx = (to - from) / (width - 2 * side)

    /** The place across is the hour's, so the time axis stays even. */
    fun at(hour: Float): Offset = onArc(angle(hour))

    /** Even steps of the angle, not of the hour: the path stands upright at the horizon, where hours are too coarse. */
    fun points(a: Float, b: Float): List<Offset> {
        val start = angle(a)
        val end = angle(b)
        return List(ArcSteps + 1) { onArc(start + (end - start) * it / ArcSteps) }
    }

    private fun angle(hour: Float): Float = acos(1f - 2f * ((hour - from) / (to - from)).coerceIn(0f, 1f))

    private fun onArc(angle: Float) = Offset(side + (width - 2 * side) * (1f - cos(angle)) / 2f, base - rise * sin(angle))

    fun path(a: Float, b: Float) = Path().apply {
        points(a, b).forEachIndexed { i, p -> if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y) }
    }
}

/**
 * The day as the sun's path: the sun is [nowMillis], a white ring an open task, a sun-coloured one the
 * nearest of them, a filled dot a done task, a coral ring an overdue one.
 *
 * @param dayStartMillis local midnight of the day drawn.
 * @param small the one-row form: a smaller sun and dots.
 * @param sun the sun's colour ([DeskSky.sun]).
 * @param closed everything of the day is done: the rest of its path is a solid line, down to the horizon.
 */
fun DrawScope.drawDeskDayArc(
    colors: AppTileColors,
    marks: List<DeskDayMark>,
    dayStartMillis: Long,
    nowMillis: Long,
    small: Boolean = false,
    sun: Color = AppTilePalette.Sun,
    closed: Boolean = false,
) = drawDayArc(
    colors, marks, marks, 1f, dayStartMillis, nowMillis, (nowMillis - dayStartMillis) / MillisPerHour, small, sun,
    line = if (closed) 1f else 0f,
)

/**
 * [drawDeskDayArc] between two sets of marks: [fade] of the way from [from] to [to], the sun at [sunHour].
 *
 * @param line how much of a closed day's solid line shows, 0..1; [run] how far from the sun it has run.
 * @param pop how much a done dot stands out, 0..1, by its place in time and how many of them there are.
 */
internal fun DrawScope.drawDayArc(
    colors: AppTileColors,
    from: List<DeskDayMark>,
    to: List<DeskDayMark>,
    fade: Float,
    dayStartMillis: Long,
    nowMillis: Long,
    sunHour: Float,
    small: Boolean,
    sun: Color = AppTilePalette.Sun,
    line: Float = 0f,
    run: Float = 1f,
    pop: (index: Int, count: Int) -> Float = { _, _ -> 0f },
) {
    val sky = SkyPath(this, small, ArcFrom, ArcTo)
    if (!sky.fits) return
    val u = sky.u
    val base = sky.base
    val passed = sunHour.coerceIn(ArcFrom, ArcTo)
    if (passed > ArcFrom) {
        val walked = sky.path(ArcFrom, passed)
        drawPath(
            Path().apply {
                addPath(walked)
                lineTo(sky.at(passed).x, base)
                lineTo(sky.at(ArcFrom).x, base)
                close()
            },
            colors.box,
        )
    }
    if (passed < ArcTo) {
        drawPath(
            sky.path(passed, ArcTo),
            colors.dim,
            style = Stroke(2.5f * u, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f * u, 6f * u))),
        )
    }
    val walkedLine = Stroke(3f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
    if (passed > ArcFrom) drawPath(sky.path(ArcFrom, passed), colors.mark, style = walkedLine)
    if (line > 0f && run > 0f && passed < ArcTo) drawPath(sky.path(passed, passed + (ArcTo - passed) * run), colors.mark, line, walkedLine)

    fun dots(marks: List<DeskDayMark>, alpha: Float) {
        if (alpha <= 0f) return
        val nearest = deskNearestOpenMark(marks, nowMillis)
        val spots = deskMarkSpots(
            marks = marks.filter { it.atMillis != null },
            hourOf = { (((it.atMillis ?: 0L) - dayStartMillis) / MillisPerHour).coerceIn(ArcFrom, ArcTo) },
            sunHour = passed,
            sunHalf = sky.disc + SunGap * u,
            halfOf = { markHalf(it, small) * u },
            hourPerPx = sky.hourPerPx,
        )
        val done = spots.count { it.second.state == DeskMarkState.Done }
        var index = 0
        spots.forEach { (h, m) ->
            val out = if (m.state == DeskMarkState.Done) pop(index++, done) else 0f
            drawMark(colors, m, sky.at(h), nearest = m === nearest, small, alpha, out)
        }
    }
    // The horizon goes under the marks that stand on it; the sun sets behind it.
    drawHorizon(colors, base)
    if (fade < 1f) dots(from, 1f - fade)
    dots(to, fade)

    clipRect(bottom = base - 1f * u) {
        val p = sky.at(passed)
        drawCircle(colors.ground, sky.disc + 1.5f * u, p)
        drawCircle(sun, sky.disc - 1.5f * u, p)
    }
}

private fun DrawScope.drawHorizon(colors: AppTileColors, base: Float) =
    drawLine(colors.soft, Offset(1f * density, base), Offset(size.width - 1f * density, base), 2f * density, StrokeCap.Round)

/** Half a mark's width, dp. */
private fun markHalf(mark: DeskDayMark, small: Boolean): Float = when (mark.state) {
    DeskMarkState.Overdue -> 7.75f
    DeskMarkState.Done -> 4.5f
    DeskMarkState.Open -> if (small) 5f else 6.25f
}

/** One mark at [p]: a dot, a ring or a coral ring; [out] 0..1 = a done dot at the moment the day closes. */
private fun DrawScope.drawMark(colors: AppTileColors, mark: DeskDayMark, p: Offset, nearest: Boolean, small: Boolean, alpha: Float, out: Float) {
    val u = density
    when (mark.state) {
        DeskMarkState.Done -> {
            drawCircle(colors.ground, (5.25f + out) * u, p, alpha)
            drawCircle(if (out > 0f) lerp(colors.mark, AppTilePalette.Ink, out) else colors.mark, (3.75f + out) * u, p, alpha)
        }
        DeskMarkState.Overdue -> {
            drawCircle(AppTilePalette.Alert, 7.75f * u, p, alpha)
            drawCircle(AppTilePalette.AlertGround, 5.25f * u, p, alpha)
        }
        DeskMarkState.Open -> {
            val r = (if (small) 4f else 5f) * u
            drawCircle(colors.ground, r, p, alpha)
            drawCircle(if (nearest) AppTilePalette.Sun else AppTilePalette.Ink, r, p, alpha, Stroke((if (small) 2f else 2.5f) * u))
        }
    }
}

/** The hours of the moon's path: 22:00 and, past midnight, 07:00. */
private const val NightFrom = 22f
private const val NightTo = 31f

/**
 * The night on the same path: the moon is [nowMillis] (before 22:00 it stands where it rises), a ring a thing due before
 * the morning, a star one of the coming day.
 *
 * @param phase how far the moon is through its month ([deskMoonPhase]); [southern] turns its light around ([deskIsSouthern]).
 * @param small the one-row form: a smaller moon, rings and stars.
 */
fun DrawScope.drawDeskNightArc(colors: AppTileColors, night: DeskNight, nowMillis: Long, phase: Float, southern: Boolean = false, small: Boolean = false) {
    val sky = SkyPath(this, small, NightFrom, NightTo)
    if (!sky.fits) return
    val u = sky.u
    // By the share of the night, so a night with a clock change still ends at 07:00.
    fun hourOf(millis: Long) =
        (NightFrom + (NightTo - NightFrom) * ((millis - night.fromMillis).toFloat() / (night.toMillis - night.fromMillis))).coerceIn(NightFrom, NightTo)

    val moonHour = hourOf(nowMillis)
    val moon = sky.at(moonHour)
    val halo = sky.disc + 2f * u
    val nearest = deskNearestOpenMark(night.rings, nowMillis)
    val rings = deskMarkSpots(
        marks = night.rings.sortedBy { it.atMillis },
        hourOf = { hourOf(it.atMillis ?: night.fromMillis) },
        sunHour = moonHour,
        sunHalf = halo,
        halfOf = { markHalf(it, small) * u },
        hourPerPx = sky.hourPerPx,
        arcFrom = NightFrom,
        arcTo = NightTo,
    ).map { (hour, mark) -> sky.at(hour) to mark }

    drawPath(
        sky.path(NightFrom, NightTo),
        colors.dim,
        0.8f,
        Stroke(2f * u, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.5f * u, 6f * u))),
    )
    val radius = { i: Int -> (if (i == 0) 2.75f else 2f) * if (small) 1f else 1.3f }
    deskStarSpots(
        count = night.stars,
        width = size.width / u,
        base = sky.base / u,
        moon = DeskSkyDisc(moon / u, sky.disc / u),
        rings = rings.map { (p, mark) -> DeskSkyDisc(p / u, markHalf(mark, small)) },
        path = sky.points(NightFrom, NightTo).map { it / u },
        starRadius = radius,
    ).forEachIndexed { i, p -> drawCircle(if (i == 0) AppTilePalette.Sun else AppTilePalette.Paper, radius(i) * u, p * u) }

    drawHorizon(colors, sky.base)
    rings.forEach { (p, mark) -> drawMark(colors, mark, p, nearest = mark === nearest, small, alpha = 1f, out = 0f) }
    clipRect(bottom = sky.base - 1f * u) {
        drawCircle(colors.ground, halo, moon)
        drawMoon(moon, sky.disc, deskMoonLit(phase, southern))
    }
}

private fun DrawScope.drawMoon(center: Offset, radius: Float, lit: ClosedFloatingPointRange<Float>) {
    drawCircle(AppTilePalette.MoonDark, radius, center)
    if (lit.endInclusive - lit.start < 0.02f) return
    // Both edges of the light are half ellipses through the poles.
    fun edge(share: Float, step: Int): Offset {
        val a = PI.toFloat() * step / MoonSteps
        return Offset(center.x + share * radius * sin(a), center.y - radius * cos(a))
    }
    drawPath(
        Path().apply {
            for (i in 0..MoonSteps) edge(lit.start, i).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) }
            for (i in MoonSteps downTo 0) edge(lit.endInclusive, i).let { lineTo(it.x, it.y) }
            close()
        },
        AppTilePalette.Paper,
    )
}

private const val MoonSteps = 24
private const val ArcSteps = 40

/** Between the sun and the marks beside it, dp. */
private const val SunGap = 1.5f

/**
 * Where the marks of a day stand on its arc, as hours. Each at its own hour, moved aside by as much as it would lie on
 * the sun or on another mark: what is behind stays behind the sun, what is ahead stays ahead of it. Marks that have
 * no room there are left out, the farthest from now first and what is done before what is overdue: every one of them
 * is counted in the words beside the arc.
 *
 * @param sunHalf half the sun's width; [halfOf] half a mark's.
 * @param hourPerPx how much of the arc a pixel is; [arcFrom] and [arcTo] are the hours at its ends.
 */
internal fun deskMarkSpots(
    marks: List<DeskDayMark>,
    hourOf: (DeskDayMark) -> Float,
    sunHour: Float,
    sunHalf: Float,
    halfOf: (DeskDayMark) -> Float,
    hourPerPx: Float,
    arcFrom: Float = ArcFrom,
    arcTo: Float = ArcTo,
): List<Pair<Float, DeskDayMark>> {
    fun wide(mark: DeskDayMark) = halfOf(mark) * hourPerPx

    // From the sun outwards, as distances from it; [room] is how far the arc goes that way.
    fun side(marks: List<DeskDayMark>, room: Float, wanted: List<DeskDayMark>): List<Pair<Float, DeskDayMark>> {
        fun span(kept: List<DeskDayMark>) = sunHalf * hourPerPx + kept.sumOf { 2.0 * wide(it) }.toFloat() - wide(kept.last())
        val kept = mutableSetOf<Int>()
        wanted.forEach { mark ->
            val next = marks.indices.first { marks[it] === mark && it !in kept }
            if (span((kept + next).sorted().map { marks[it] }) <= room) kept += next
        }
        val shown = kept.sorted().map { marks[it] }
        val away = FloatArray(shown.size)
        shown.forEachIndexed { i, mark ->
            val free = if (i == 0) sunHalf * hourPerPx + wide(mark) else away[i - 1] + wide(shown[i - 1]) + wide(mark)
            away[i] = maxOf(abs(hourOf(mark) - sunHour), free)
        }
        for (i in shown.indices.reversed()) {
            val end = if (i == shown.lastIndex) room else away[i + 1] - wide(shown[i + 1]) - wide(shown[i])
            away[i] = min(away[i], end)
        }
        return shown.mapIndexed { i, mark -> away[i] to mark }
    }

    val (past, ahead) = marks.sortedBy(hourOf).partition { sunHour > arcFrom + SunUp && hourOf(it) <= sunHour }
    val behind = past.asReversed()
    return side(behind, sunHour - arcFrom, behind.sortedBy { it.state != DeskMarkState.Overdue }).map { (away, mark) -> sunHour - away to mark } +
        side(ahead, arcTo - sunHour, ahead).map { (away, mark) -> sunHour + away to mark }
}
internal const val MillisPerHour = 3_600_000f

// ─── The clock ──────────────────────────────────────────────────────────────

// The reminder's clock: the hands show the present, the mark on the rim shows where the hour hand will stand at the
// reminder's time. In hundredths of the smaller side. A launcher widget's hands are the system's AnalogClock with
// pictures of the same measures (`desk_clock_hour.xml`, `desk_clock_minute.xml` in composeApp): change both together.

/** Where the reminder stands on the rim. */
data class DeskClockMark(val hour: Int, val minute: Int, val missed: Boolean) {

    /** Degrees from twelve, as the hour hand stands at that time: 18:30 is six and a half hours of twelve. */
    val degrees: Float get() = hourHandDegrees(hour, minute)
}

/** Degrees from twelve of both hands at a time of day. */
internal data class DeskClockHands(val hour: Float, val minute: Float)

internal fun deskClockHands(nowMillis: Long, timeZone: TimeZone): DeskClockHands {
    val t = Instant.fromEpochMilliseconds(nowMillis).toLocalDateTime(timeZone)
    return DeskClockHands(hourHandDegrees(t.hour, t.minute), t.minute * 6f)
}

private fun hourHandDegrees(hour: Int, minute: Int): Float = (hour % 12 + minute / 60f) * 30f

private fun DrawScope.clockPoint(degrees: Float, reach: Float): Offset {
    val a = degrees * PI.toFloat() / 180f
    return Offset(center.x + reach * sin(a), center.y - reach * cos(a))
}

/** The face with its [mark], without hands. [small], under 40dp across: thicker, and only four hours are marked. */
fun DrawScope.drawClockFace(colors: AppTileColors, mark: DeskClockMark, small: Boolean = false) {
    val u = size.minDimension / 100f
    fun point(degrees: Float, reach: Float) = clockPoint(degrees, reach * u)
    drawCircle(colors.box, ClockFace * u, center)
    val dot = if (small) 8f else 6.5f
    for (hour in 0 until 12 step if (small) 3 else 1) {
        val degrees = hour * 30f
        // An hour the mark stands on gives way to it.
        if (abs((degrees - mark.degrees + 540f) % 360f - 180f) < if (small) 20f else 16f) continue
        val main = hour % 3 == 0
        val from = ClockFace - 4f
        drawLine(
            colors.soft,
            point(degrees, from),
            point(degrees, from - if (small) 7f else if (main) 6f else 4f),
            (if (small) 4.5f else if (main) 3.5f else 2.5f) * u,
            StrokeCap.Round,
        )
    }
    val at = point(mark.degrees, ClockFace - 2f - dot)
    if (mark.missed) {
        // The alarm red is dark; its pale ground parts it from the face.
        drawCircle(AppTilePalette.AlertGround, (dot + 1f) * u, at)
        drawCircle(AppTilePalette.Alert, (dot - if (small) 1.5f else 1f) * u, at)
    } else {
        drawCircle(AppTilePalette.Sun, dot * u, at)
    }
}

/** The hands and their axis, over [drawClockFace]. */
internal fun DrawScope.drawClockHands(hands: DeskClockHands) {
    val u = size.minDimension / 100f
    drawLine(AppTilePalette.Ink, center, clockPoint(hands.hour, 17.5f * u), 7.5f * u, StrokeCap.Round)
    drawLine(AppTilePalette.Ink, center, clockPoint(hands.minute, 28f * u), 5f * u, StrokeCap.Round)
    drawCircle(AppTilePalette.Ink, 6f * u, center)
}

/** Nothing is coming: a dashed face with no hands. */
fun DrawScope.drawEmptyClock(colors: AppTileColors) {
    val u = density * (size.minDimension / density / 58f).coerceIn(0.8f, 1.4f)
    val r = size.minDimension / 2 - 1.5f * density
    drawCircle(colors.box, r, center)
    drawCircle(
        colors.dim,
        r - 1f * density,
        center,
        style = Stroke(2f * density, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f * density, 5f * density))),
    )
    for (hour in 0 until 12) {
        val main = hour % 3 == 0
        drawLine(
            colors.soft,
            clockPoint(hour * 30f, r - 3f * u),
            clockPoint(hour * 30f, r - (if (main) 8f else 6f) * u),
            (if (main) 2f else 1.5f) * u,
            StrokeCap.Round,
        )
    }
    drawCircle(AppTilePalette.Ink, 3.5f * u, center)
}

/** The face's radius. */
private const val ClockFace = 48f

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
    val view = deskPhotoView(Rect(frame, frame, size.width - frame, h))
    clipPath(picture) {
        drawRect(AppTilePalette.PhotoSky, size = Size(size.width, h))
        drawCircle(AppTilePalette.Sun, PhotoSunRadius * view.scale, view.at(PhotoSun))
        drawPath(
            Path().apply {
                moveTo(view.at(PhotoHills.first()).x, h)
                PhotoHills.forEach { view.at(it).let { p -> lineTo(p.x, p.y) } }
                lineTo(view.at(PhotoHills.last()).x, h)
                close()
            },
            AppTilePalette.PhotoHills,
        )
    }
}

// The landscape is one scene, 1 high and [PhotoSceneWidth] wide: two peaks and the sun in its middle, lower hills
// to both sides, which only a wide picture shows.
private const val PhotoSceneWidth = 2.4f
private const val PhotoSunRadius = 0.13f
private val PhotoSun = Offset(1.33f, 0.36f)
private val PhotoHills = listOf(
    Offset(0f, 0.84f), Offset(0.32f, 0.6f), Offset(0.6f, 0.8f), Offset(1.01f, 0.42f), Offset(1.34f, 0.78f),
    Offset(1.54f, 0.62f), Offset(1.8f, 0.86f), Offset(2.12f, 0.64f), Offset(2.4f, 0.82f),
)

/** Where the scene lies in a picture: one [scale] for both axes, so no shape in it is ever stretched. */
internal class DeskPhotoView(val scale: Float, private val left: Float, private val top: Float) {
    fun at(point: Offset): Offset = Offset(left + point.x * scale, top + point.y * scale)
}

/** The scene fills [picture] and is cut evenly where it is larger, as `ContentScale.Crop` does. */
internal fun deskPhotoView(picture: Rect): DeskPhotoView {
    val scale = max(picture.width / PhotoSceneWidth, picture.height)
    return DeskPhotoView(
        scale,
        left = picture.left + (picture.width - PhotoSceneWidth * scale) / 2,
        top = picture.top + (picture.height - scale) / 2,
    )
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

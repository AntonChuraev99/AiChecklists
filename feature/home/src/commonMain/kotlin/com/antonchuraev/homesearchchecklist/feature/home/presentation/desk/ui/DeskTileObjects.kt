package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTileColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskCaptureKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDayMark
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskMarkState
import org.jetbrains.compose.resources.stringResource
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// The things that carry data on the Home tiles (R6): each one is drawn, each one says a number or a
// time. Shapes and offsets are the approved canvas's, 1px = 1dp.

@Composable
private fun floatSpec(spec: AnimationSpec<Float>): AnimationSpec<Float> = if (LocalReducedMotion.current) snap() else spec

// ─── The day's arc ──────────────────────────────────────────────────────────

/** The hours the arc covers; anything outside sits on its end. */
private const val ArcFrom = 7f
private const val ArcTo = 22f

/** Where the sun rests when it does not show the hour. */
internal object DeskSun {
    /** Just up: nothing planned yet, or the day shown is tomorrow. */
    const val Rising = 7.2f

    /** Almost down: everything is done. */
    const val Setting = 21.6f
}

/**
 * The day as the sun's path: x is the time of day, the sun is now, a ring is an open task, a filled dot a
 * done one, a coral ring an overdue one. The clock is read while drawing, so a minute's tick redraws this
 * canvas and recomposes nothing.
 *
 * @param dayStartMillis local midnight of the day drawn.
 * @param restAt an hour the sun rests at instead of now ([DeskSun]).
 * @param small the one-row form: a smaller sun and dots.
 */
@Composable
internal fun DeskDayArc(
    colors: AppTileColors,
    marks: List<DeskDayMark>,
    now: () -> Long,
    dayStartMillis: Long,
    modifier: Modifier = Modifier,
    restAt: Float? = null,
    small: Boolean = false,
) {
    val spec = floatSpec(AppMotion.spatialSlow)
    val resting = animateFloatAsState(if (restAt != null) 1f else 0f, spec)
    var lastRest by remember { mutableStateOf(restAt ?: DeskSun.Setting) }
    if (restAt != null) lastRest = restAt
    // A tick turns a ring into a dot: the old and the new set of dots cross-fade.
    val fade = remember { Animatable(1f) }
    var from by remember { mutableStateOf(marks) }
    var to by remember { mutableStateOf(marks) }
    val fadeSpec = floatSpec(AppMotion.effectsDefault)
    LaunchedEffect(marks) {
        if (marks != to) {
            from = to
            fade.snapTo(0f)
            to = marks
            fade.animateTo(1f, fadeSpec)
        }
    }
    Canvas(modifier) {
        val live = (now() - dayStartMillis) / MillisPerHour
        val hour = live + (lastRest - live) * resting.value
        drawDayArc(colors, from, to, fade.value, dayStartMillis, hour, small)
    }
}

private fun DrawScope.drawDayArc(
    colors: AppTileColors,
    from: List<DeskDayMark>,
    to: List<DeskDayMark>,
    fade: Float,
    dayStartMillis: Long,
    nowHour: Float,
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
    val passed = nowHour.coerceIn(ArcFrom, ArcTo)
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
        val timed = marks.mapNotNull { m -> m.atMillis?.let { ((it - dayStartMillis) / MillisPerHour).coerceIn(ArcFrom, ArcTo) to m.state } }.sortedBy { it.first }
        val (past, ahead) = timed.partition { passed > DeskSun.Rising && it.first <= passed }
        // Dots give way to the sun and to each other; many of them stand closer.
        val nearAhead = passed + (sun + (if (small) 7f else 7.5f) * u) * hourPerPx
        val stepAhead = min((if (small) 10f else 11f) * u * hourPerPx, (ArcTo - nearAhead).coerceAtLeast(0f) / ahead.size.coerceAtLeast(1))
        var low = nearAhead
        val placed = ArrayList<Pair<Float, DeskMarkState>>(timed.size)
        ahead.forEach { (h, s) ->
            val x = maxOf(h, low)
            placed += x to s
            low = x + stepAhead
        }
        val nearPast = passed - (sun + 6f * u) * hourPerPx
        val stepPast = min(10f * u * hourPerPx, (nearPast - ArcFrom).coerceAtLeast(0f) / past.size.coerceAtLeast(1))
        var high = nearPast
        past.asReversed().forEach { (h, s) ->
            val x = min(h, high)
            placed += x to s
            high = x - stepPast
        }
        placed.forEach { (h, s) ->
            val p = at(h)
            when (s) {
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
                    drawCircle(AppTilePalette.Ink, r, p, alpha, Stroke((if (small) 2f else 2.5f) * u))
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
private const val MillisPerHour = 3_600_000f

// ─── The dial ───────────────────────────────────────────────────────────────

/** What the reminder's dial shows. */
internal sealed interface DeskDial {
    /** No reminder: a dashed, empty face. */
    data object Empty : DeskDial

    /** Within the hour (or missed): a sector from now to [dueMinute]; the hand is now. */
    data class Countdown(val dueMinute: Int, val dueAtMillis: Long, val missed: Boolean) : DeskDial

    /** Later: the hands stand at the reminder's own time. */
    data class At(val hour: Int, val minute: Int) : DeskDial
}

@Composable
internal fun DeskClock(colors: AppTileColors, dial: DeskDial, now: () -> Long, size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val u = density * (size / 58.dp).coerceIn(0.8f, 1.4f)
        val c = center
        val r = this.size.minDimension / 2 - 1.5f * density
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
                val left = (dial.dueAtMillis - now()) / 60_000f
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
}

// ─── The ring pad ───────────────────────────────────────────────────────────

/** How much of a pad's top its rings take. */
internal val DeskPadRings: Dp = 18.dp

/** A ring-bound pad under the content; it runs off the tile's foot. */
internal fun Modifier.deskPad(colors: AppTileColors): Modifier = drawBehind {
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
internal const val DeskAbacusMax = 12

/** One bead per item; a done bead slides to the left post. */
@Composable
internal fun DeskAbacus(colors: AppTileColors, done: Int, total: Int, perRow: Int, modifier: Modifier = Modifier) {
    val pushed = animateFloatAsState(done.toFloat(), floatSpec(AppMotion.spatialDefault))
    Canvas(modifier) {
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
                val p = (pushed.value - (r * perRow + i)).coerceIn(0f, 1f)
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
}

/** Progress of a long list. */
@Composable
internal fun DeskBar(colors: AppTileColors, fraction: Float, modifier: Modifier = Modifier) {
    val shown = animateFloatAsState(fraction.coerceIn(0f, 1f), floatSpec(AppMotion.spatialDefault))
    Canvas(modifier.fillMaxWidth().height(16.dp)) {
        val corner = CornerRadius(size.height / 2)
        drawRoundRect(colors.box, cornerRadius = corner)
        val w = (size.width * shown.value).coerceAtLeast(if (shown.value > 0f) size.height else 0f)
        if (w > 0f) drawRoundRect(colors.mark, size = Size(w, size.height), cornerRadius = corner)
    }
}

// ─── Bricks ─────────────────────────────────────────────────────────────────

/** Bricks a day's column holds; above it the top slot says how many more. */
internal const val DeskBricksMax = 4

/** One day of the week: a brick per thing, a flat line for none. */
@Composable
internal fun DeskBrickColumn(colors: AppTileColors, count: Int, today: Boolean, brickWidth: Dp, modifier: Modifier = Modifier) {
    val drawn = if (count > DeskBricksMax) DeskBricksMax - 1 else count
    Box(
        modifier.drawBehind {
            val u = density
            val bw = min(brickWidth.toPx(), size.width - 4f * u)
            val x = (size.width - bw) / 2
            val gap = 3f * u
            val bh = size.height / DeskBricksMax - gap
            if (count == 0) {
                drawRoundRect(colors.dim, Offset(x, size.height - gap), Size(bw, gap), CornerRadius(gap / 2))
            }
            repeat(drawn) { k ->
                drawRoundRect(
                    if (today) AppTilePalette.Paper else colors.dim,
                    Offset(x, size.height - (k + 1) * bh - k * gap),
                    Size(bw, bh),
                    CornerRadius(4f * u),
                )
            }
        },
        contentAlignment = Alignment.TopCenter,
    ) {
        if (count > DeskBricksMax) {
            // The top slot, never a silent cut.
            CappedFontScale(1f) {
                Text(
                    stringResource(Res.string.desk_week_brick_more, count - drawn),
                    style = deskText(12.sp, FontWeight.Bold).copy(lineHeight = 13.sp),
                    color = if (today) AppTilePalette.Ink else colors.soft,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Visible,
                )
            }
        }
    }
}

// ─── Folders ────────────────────────────────────────────────────────────────

/**
 * A project folder: the darker part of its front is the share done. [content] sits in the part the next
 * folder leaves visible; the folder itself runs on below its own box.
 *
 * @param tab 0 · 1 · 2 = the tab at the start, in the middle, at the end.
 */
@Composable
internal fun DeskFolder(
    colors: AppTileColors,
    fraction: Float,
    tab: Int,
    modifier: Modifier = Modifier,
    ghost: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier.drawWithCache {
            val u = density
            val w = size.width
            val tabAt = when (tab % 3) {
                0 -> 0f
                1 -> (w / u - 52f) / 2f
                else -> w / u - 60f
            }
            val front = folderPath(w / u, size.height / u + if (ghost) -4f else 34f, tabAt, 52f, 10f, 8f, u)
            onDrawBehind {
                if (ghost) {
                    drawPath(front, colors.dim, style = Stroke(2f * u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f * u, 6f * u))))
                } else {
                    drawPath(front, colors.ground, style = Stroke(5f * u))
                    drawFolderFront(front, w * fraction)
                }
            }
        },
    ) { Box(Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = 10.dp), content = content) }
}

/** Three folders, one behind another: the projects at a glance on a one-row tile. */
@Composable
internal fun DeskFolderStack(colors: AppTileColors, fractions: List<Float>, modifier: Modifier = Modifier) {
    Canvas(modifier) {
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

/** A snapshot, a sheet with a folded corner, a chain link: three ways in, three things to tap. */
@Composable
internal fun DeskCaptureObject(kind: DeskCaptureKind, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    when (kind) {
        DeskCaptureKind.Photo -> Snapshot(enabled, onClick, modifier)
        DeskCaptureKind.Pdf -> Sheet(enabled, onClick, modifier)
        DeskCaptureKind.Link -> ChainLink(enabled, onClick, modifier)
    }
}

@Composable
private fun ObjectLabel(text: String, color: Color, modifier: Modifier = Modifier) {
    DeskShrinkText(text, deskCappedSp(15f), color, modifier.padding(horizontal = 6.dp), FontWeight.SemiBold)
}

@Composable
private fun Snapshot(enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(AppTilePalette.Paper)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .drawBehind {
                val u = density
                val frame = 6f * u
                val h = size.height - 34f * u
                if (h <= frame * 2) return@drawBehind
                val picture = Path().apply {
                    addRoundRect(androidx.compose.ui.geometry.RoundRect(frame, frame, size.width - frame, h, CornerRadius(6f * u)))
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
            },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(Modifier.height(34.dp), contentAlignment = Alignment.Center) {
            ObjectLabel(stringResource(Res.string.desk_capture_photo), AppTilePalette.Graphite.onPaper)
        }
    }
}

@Composable
private fun Sheet(enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val pink = AppTilePalette.Pink
    Box(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .drawWithCache {
                val u = density
                val w = size.width
                val h = size.height
                val fold = 18f * u
                val sheet = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(w - fold, 0f)
                    lineTo(w, fold)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                val corner = Path().apply {
                    moveTo(w - fold, 0f)
                    lineTo(w, fold)
                    lineTo(w - fold + 5f * u, fold)
                    quadraticTo(w - fold, fold, w - fold, fold - 5f * u)
                    close()
                }
                onDrawBehind {
                    drawPath(sheet, pink.mark)
                    drawPath(corner, pink.dim)
                    val y = h * 0.26f
                    drawLine(pink.tick, Offset(12f * u, y), Offset(w - fold - 10f * u, y), 3f * u, StrokeCap.Round)
                    drawLine(pink.tick, Offset(12f * u, y + 8f * u), Offset(w * 0.56f, y + 8f * u), 3f * u, StrokeCap.Round)
                }
            },
        contentAlignment = Alignment.BottomCenter,
    ) { ObjectLabel(stringResource(Res.string.desk_capture_pdf), pink.onPaper, Modifier.padding(bottom = 6.dp)) }
}

@Composable
private fun ChainLink(enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val green = AppTilePalette.Green
    Column(
        modifier
            .clip(CircleShape)
            .background(green.mark)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(DeskTileIcons.Link, null, tint = green.onPaper, modifier = Modifier.size(24.dp))
        ObjectLabel(stringResource(Res.string.desk_capture_link), green.onPaper)
    }
}

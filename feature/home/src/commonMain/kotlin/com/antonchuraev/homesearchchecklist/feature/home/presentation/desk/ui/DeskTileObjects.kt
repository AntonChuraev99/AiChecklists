package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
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
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import kotlin.math.PI
import kotlin.math.sin
import kotlin.time.Instant

// The things that carry data on the Home tiles (R6): each one is drawn, each one says a number or a
// time. Shapes and offsets are the approved canvas's, 1px = 1dp.

@Composable
private fun floatSpec(spec: AnimationSpec<Float>): AnimationSpec<Float> = if (LocalReducedMotion.current || !isTileShown()) snap() else spec

// ─── The day's arc ──────────────────────────────────────────────────────────

/**
 * The day as the sun's path: see [drawDeskDayArc]. The clock is read while drawing, so a minute's tick redraws this
 * canvas and recomposes nothing.
 *
 * @param dayStartMillis local midnight of the day drawn.
 * @param small the one-row form: a smaller sun and dots.
 * @param closed the day is done: its path is a solid line to the end. [closing] is that line on its way.
 */
@Composable
internal fun DeskDayArc(
    colors: AppTileColors,
    marks: List<DeskDayMark>,
    now: () -> Long,
    dayStartMillis: Long,
    modifier: Modifier = Modifier,
    small: Boolean = false,
    sun: Color = AppTilePalette.Sun,
    closed: Boolean = false,
    closing: DayClosing? = null,
) {
    // A tick turns a ring into a dot: the old and the new set of dots cross-fade.
    val fade = remember { Animatable(1f) }
    var from by remember { mutableStateOf(marks) }
    var to by remember { mutableStateOf(marks) }
    val fadeSpec = if (closing?.playing == true) tween(DayClosing.DotMillis) else floatSpec(AppMotion.effectsDefault)
    LaunchedEffect(marks) {
        if (marks != to) {
            from = to
            fade.snapTo(0f)
            to = marks
            fade.animateTo(1f, fadeSpec)
        }
    }
    val line = animateFloatAsState(if (closed) 1f else 0f, fadeOf(AppMotion.EffectsDefaultMillis))
    Canvas(modifier) {
        val hour = (now() - dayStartMillis) / MillisPerHour
        drawDayArc(
            colors, from, to, fade.value, dayStartMillis, now(), hour, small, sun,
            line = line.value,
            run = closing?.run() ?: 1f,
            pop = { i, n -> closing?.pop(i, n) ?: 0f },
        )
    }
}

/** A fade of [millis], cut short when motion is reduced; none while the desk is hidden. */
@Composable
internal fun <T> fadeOf(millis: Int): FiniteAnimationSpec<T> =
    if (!isTileShown()) snap() else tween(if (LocalReducedMotion.current) AppMotion.ReducedMotionMillis else millis, easing = AppMotion.EffectsEasing)

/**
 * The moment the last thing of today is ticked, once a day: the done dots answer one after another, the phrase changes,
 * then the rest of the day's path is drawn out to its end. One clock for all of it.
 *
 * @param before the tile a moment ago: its phrase is still fading out.
 */
@Stable
internal class DayClosing(val before: DeskTileData.Today) {
    private val clock = Animatable(0f)
    var playing by mutableStateOf(true)
        private set

    suspend fun play() {
        clock.animateTo(EndMillis.toFloat(), tween(EndMillis, easing = LinearEasing))
        playing = false
    }

    /** An undo: the clock stops where it is, so the line fades out as long as it got. */
    fun stop() {
        playing = false
    }

    fun oldPhrase(): Float = 1f - part(300, 420)
    fun newPhrase(): Float = part(340, 540)
    fun run(): Float = AppMotion.SpatialEasing.transform(part(420, EndMillis))

    /** The [index]-th of [count] done dots; only the latest [Dots] answer. */
    fun pop(index: Int, count: Int): Float {
        val turn = index - (count - Dots).coerceAtLeast(0)
        if (turn < 0) return 0f
        val start = DotMillis + turn * 60
        return sin(PI.toFloat() * part(start, start + 200)).coerceAtLeast(0f)
    }

    private fun part(from: Int, to: Int) = ((clock.value - from) / (to - from)).coerceIn(0f, 1f)

    companion object {
        const val DotMillis = 120
        private const val EndMillis = 1020
        private const val Dots = 8
    }
}

/** The night on the same path: see [drawDeskNightArc]. */
@Composable
internal fun DeskNightArc(colors: AppTileColors, night: (nowMillis: Long) -> DeskNight, now: () -> Long, timeZone: TimeZone, modifier: Modifier = Modifier, small: Boolean = false) {
    val southern = remember(timeZone) { deskIsSouthern(timeZone) }
    Canvas(modifier) {
        val date = Instant.fromEpochMilliseconds(now()).toLocalDateTime(timeZone).date
        drawDeskNightArc(colors, night(now()), now(), deskMoonPhase(date), southern, small)
    }
}

// ─── The clock ──────────────────────────────────────────────────────────────

/** The present on the hands, the reminder on the rim; without a [mark] an empty face. The minute is read while drawing. */
@Composable
internal fun DeskClock(colors: AppTileColors, mark: DeskClockMark?, now: () -> Long, timeZone: TimeZone, size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        if (mark == null) {
            drawEmptyClock(colors)
        } else {
            drawClockFace(colors, mark)
            drawClockHands(deskClockHands(now(), timeZone))
        }
    }
}

// ─── The ring pad ───────────────────────────────────────────────────────────

/** A ring-bound pad under the content; it runs off the tile's foot. */
internal fun Modifier.deskPad(colors: AppTileColors): Modifier = drawBehind { drawDeskPad(colors) }

// ─── The abacus ─────────────────────────────────────────────────────────────

/** One bead per item; a done bead slides to the left post. */
@Composable
internal fun DeskAbacus(colors: AppTileColors, done: Int, total: Int, perRow: Int, modifier: Modifier = Modifier) {
    val pushed = animateFloatAsState(done.toFloat(), floatSpec(AppMotion.spatialDefault))
    Canvas(modifier) { drawDeskAbacus(colors, pushed.value, total, perRow) }
}

/** Progress of a long list. */
@Composable
internal fun DeskBar(colors: AppTileColors, fraction: Float, modifier: Modifier = Modifier) {
    val shown = animateFloatAsState(fraction.coerceIn(0f, 1f), floatSpec(AppMotion.spatialDefault))
    Canvas(modifier.fillMaxWidth().height(16.dp)) { drawDeskBar(colors, shown.value) }
}

// ─── Bricks ─────────────────────────────────────────────────────────────────

/** One day of the week: a brick per thing, a flat line for none. */
@Composable
internal fun DeskBrickColumn(colors: AppTileColors, count: Int, today: Boolean, brickWidth: Dp, modifier: Modifier = Modifier) {
    Box(modifier.drawBehind { drawDeskBricks(colors, count, today, brickWidth) }, contentAlignment = Alignment.TopCenter) {
        if (count > DeskBricksMax) {
            // The top slot, never a silent cut.
            CappedFontScale(1f) {
                Text(
                    stringResource(Res.string.desk_week_brick_more, count - deskBricksDrawn(count)),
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
    Box(modifier.drawBehind { drawDeskFolder(colors, fraction, tab, ghost) }) {
        Box(Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = 10.dp), content = content)
    }
}

/** Three folders, one behind another: the projects at a glance on a one-row tile. */
@Composable
internal fun DeskFolderStack(colors: AppTileColors, fractions: List<Float>, modifier: Modifier = Modifier) {
    Canvas(modifier) { drawDeskFolderStack(colors, fractions) }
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
            .drawBehind { drawDeskSnapshot() }
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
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
            .drawBehind { drawDeskSheet(pink) }
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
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

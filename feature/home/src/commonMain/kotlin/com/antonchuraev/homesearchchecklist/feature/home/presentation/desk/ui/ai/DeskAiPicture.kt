package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTileColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiDrawing
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiObject
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.deskText
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.isTileShown
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.monthAbbrRes
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import org.jetbrains.compose.resources.stringResource

/** Foot of the object and of the build picture, and their sides: both stand in the same place of the tile. */
internal val PictureStart = 15.dp
internal val PictureInset = 12.dp

/**
 * The moment a build becomes a tile (DESIGN_SPEC §9): the loose papers of [buildMillis] turn into the real object,
 * the ground floods, the words come up, the paper slides in. Every reader asks for [millis] while drawing.
 */
@Stable
internal class DeskAiReveal(val buildMillis: Float) {
    private val clock = Animatable(0f)
    val millis: Float get() = clock.value

    suspend fun run() = clock.animateTo(REVEAL_MILLIS, tween(REVEAL_MILLIS.toInt(), easing = LinearEasing))

    /** For still frames in tests. */
    suspend fun standAt(millis: Float) = clock.snapTo(millis)

    fun flood(): Float = AppMotion.SpatialEasing.transform((millis / 560f).coerceIn(0f, 1f))
    fun piece(index: Int): Float = overshoot((millis - index * 30f) / 560f)

    /** A shape of the real object beyond the papers of the build; [extras] is how many of those there are. */
    fun extra(index: Int, extras: Int): Float {
        val step = minOf(60f, 560f / extras.coerceAtLeast(1))
        return AppMotion.SpatialEasing.transform(((millis - 380f - index * step) / 300f).coerceIn(0f, 1f))
    }

    fun text(line: Int): Float = ((millis - 300f - line * 90f) / 220f).coerceIn(0f, 1f)
    fun sheet(): Float = AppMotion.SpatialEasing.transform(((millis - 560f) / 380f).coerceIn(0f, 1f))
}

internal const val REVEAL_MILLIS = 1_100f

/** A line of text that comes up in the reveal: a fade and a short rise. */
internal fun Modifier.revealLine(reveal: DeskAiReveal?, line: Int): Modifier =
    if (reveal == null) this else graphicsLayer {
        val t = reveal.text(line)
        alpha = t
        translationY = (1f - t) * 8.dp.toPx()
    }

private data class Picture(val tileObject: DeskAiObject, val drawing: DeskAiDrawing, val epochDay: Long?)

/**
 * The object of a tile. A new number or another object turns into it from the one on screen: shapes meet by index,
 * the ones without a partner fall in or fade. All of the motion is in the draw phase.
 *
 * @param epochDay the day on the calendar.
 * @param buildHeight the height of the build picture in dp, while [reveal] starts from it.
 */
@Composable
internal fun DeskAiObjectPicture(
    tileObject: DeskAiObject,
    drawing: DeskAiDrawing,
    epochDay: Long?,
    colors: AppTileColors,
    modifier: Modifier = Modifier,
    reveal: DeskAiReveal? = null,
    buildHeight: Float = 0f,
) {
    val target = Picture(tileObject, drawing, epochDay)
    var shown by remember { mutableStateOf(target) }
    var from by remember { mutableStateOf<Picture?>(null) }
    val progress = remember { Animatable(1f) }
    val still = LocalReducedMotion.current || !isTileShown()
    LaunchedEffect(target) {
        if (target == shown) return@LaunchedEffect
        if (!still) {
            progress.snapTo(0f)
            from = shown
        }
        shown = target
        if (!still) progress.animateTo(1f, tween(OBJECT_MILLIS, easing = LinearEasing))
        from = null
    }

    val measurer = rememberTextMeasurer()
    // Only the font: the sizes below are dp of the drawing, whatever the font scale.
    val font = deskText(14.sp)
    val date = shown.epochDay?.let { LocalDate.fromEpochDays(it.toInt()) }
    val month = date?.let { stringResource(monthAbbrRes(it.month.number)) }.orEmpty()
    val day = date?.day?.toString().orEmpty()

    Spacer(
        modifier.drawWithCache {
            val w = size.width / density
            val h = size.height / density
            val next = deskAiShapes(shown.tileObject, shown.drawing, colors, w, h)
            val old = from?.let { deskAiShapes(it.tileObject, it.drawing, colors, w, h) }
            val papers = if (reveal != null) {
                deskAiBuildShapes(reveal.buildMillis, w, buildHeight).map { it.copy(y = it.y + h - buildHeight) }
            } else {
                emptyList()
            }
            val calendar = if (shown.tileObject == DeskAiObject.Calendar && day.isNotEmpty()) deskAiCalendarText(w, h) else null
            fun words(text: String, height: Float, weight: FontWeight) = measurer.measure(
                text,
                font.copy(fontSize = height.dp.toSp(), lineHeight = height.dp.toSp(), fontWeight = weight, color = colors.onPaper),
                softWrap = false,
                maxLines = 1,
            )
            val monthText = calendar?.let { words(month, minOf(14f, it.monthY * 0.5f), FontWeight.SemiBold) }
            val dayText = calendar?.let { words(day, it.daySize, FontWeight.Bold) }
            onDrawBehind {
                val textAlpha: Float
                if (reveal != null) {
                    next.forEachIndexed { i, s ->
                        val paper = papers.getOrNull(i)
                        if (paper != null) {
                            drawDeskAiShape(blend(paper, s, reveal.piece(i)))
                        } else {
                            val t = reveal.extra(i - papers.size, next.size - papers.size)
                            drawDeskAiShape(s.faded(t), dyDp = (t - 1f) * DROP_DP)
                        }
                    }
                    for (i in next.size until papers.size) drawDeskAiShape(blend(papers[i], null, reveal.piece(i)))
                    textAlpha = reveal.text(1)
                } else if (old != null) {
                    val t = progress.value
                    val eased = AppMotion.SpatialEasing.transform(t)
                    for (i in 0 until maxOf(next.size, old.size)) {
                        val falls = i >= old.size
                        drawDeskAiShape(blend(old.getOrNull(i), next.getOrNull(i), eased), dyDp = if (falls) (eased - 1f) * DROP_DP else 0f)
                    }
                    textAlpha = eased
                } else {
                    next.forEach { drawDeskAiShape(it) }
                    textAlpha = 1f
                }
                if (calendar != null && monthText != null && dayText != null) {
                    listOf(monthText to calendar.monthY - 14f * 0.36f, dayText to calendar.dayY).forEach { (text, centerY) ->
                        drawText(
                            text,
                            topLeft = Offset(calendar.centerX * density - text.size.width / 2f, centerY * density - text.size.height / 2f),
                            alpha = textAlpha,
                        )
                    }
                }
            }
        },
    )
}

private const val OBJECT_MILLIS = 560
private const val DROP_DP = 14f

/**
 * The seven papers of a build that keep turning into one object after another. The clock belongs to the caller, so
 * the reveal can start from where the papers are.
 *
 * Under reduced motion no loop exists at all: one still picture.
 */
@Composable
internal fun DeskAiBuildPicture(millis: MutableFloatState, modifier: Modifier = Modifier) {
    val still = LocalReducedMotion.current
    if (!still) {
        val lifecycle = LocalLifecycleOwner.current.lifecycle
        LaunchedEffect(lifecycle) {
            // A hidden page asks for no frames; back on it, the papers go on from where they stood.
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                var last = withFrameMillis { it }
                while (true) {
                    withFrameMillis { now ->
                        millis.floatValue += now - last
                        last = now
                    }
                }
            }
        }
    }
    Box(
        modifier.drawWithCache {
            val w = size.width / density
            val h = size.height / density
            val fixed = if (still) deskAiBuildStill(w, h) else null
            onDrawBehind { (fixed ?: deskAiBuildShapes(millis.floatValue, w, h)).forEach { drawDeskAiShape(it) } }
        },
    )
}

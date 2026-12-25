package com.antonchuraev.homesearchchecklist.desingsystem.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion

/**
 * Progress as one segment per task. When the width cannot give every segment
 * [SegmentedProgressDefaults.MinSegmentWidth], it becomes one solid bar with the same fraction.
 *
 * Fills the given width. A change of [done] animates in the draw phase (nothing recomposes); under
 * [LocalReducedMotion] it snaps. Announced as a progress bar from 0 to [total].
 *
 * @param height bar thickness: 5dp on a card, 12dp under a screen title.
 */
@Composable
fun SegmentedProgress(
    done: Int,
    total: Int,
    color: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
    height: Dp = SegmentedProgressDefaults.Height,
    gap: Dp = SegmentedProgressDefaults.Gap,
) {
    val max = total.coerceAtLeast(0)
    val current = done.coerceIn(0, max)
    val animated = animateFloatAsState(
        targetValue = current.toFloat(),
        animationSpec = if (LocalReducedMotion.current) {
            snap()
        } else {
            tween(SegmentedProgressDefaults.FillMillis, easing = AppMotion.SpatialEasing)
        },
        label = "segmentedProgress",
    )
    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = current.toFloat(),
                    range = 0f..max.coerceAtLeast(1).toFloat(),
                )
            },
    ) {
        val value = animated.value
        val radius = CornerRadius(minOf(size.height / 2f, SegmentedProgressDefaults.MaxCorner.toPx()))
        val gapPx = gap.toPx()
        val segment = segmentWidth(max, size.width, gapPx, SegmentedProgressDefaults.MinSegmentWidth.toPx())
        if (segment == null) {
            val fraction = if (max == 0) 0f else (value / max).coerceIn(0f, 1f)
            drawSegment(0f, size.width, fraction, color, trackColor, radius)
        } else {
            for (index in 0 until max) {
                drawSegment(index * (segment + gapPx), segment, segmentFill(index, value), color, trackColor, radius)
            }
        }
    }
}

/** Sizing for [SegmentedProgress]. */
object SegmentedProgressDefaults {
    val Height: Dp = 5.dp
    val Gap: Dp = 4.dp

    /** Narrower than this a segment reads as a dash, so the bar turns solid. */
    val MinSegmentWidth: Dp = 10.dp
    val MaxCorner: Dp = 4.dp
    const val FillMillis: Int = 360
}

/** Width of one segment in px, or null when the bar has to be solid (no tasks, or too many). */
internal fun segmentWidth(total: Int, width: Float, gap: Float, minWidth: Float): Float? {
    if (total <= 0) return null
    val segment = (width - gap * (total - 1)) / total
    return segment.takeIf { it >= minWidth }
}

/** How much of segment [index] is filled at the (possibly fractional, mid-animation) [done]. */
internal fun segmentFill(index: Int, done: Float): Float = (done - index).coerceIn(0f, 1f)

/** One slot: the track, and the filled [fraction] of it from the start edge, mirrored in RTL. */
private fun DrawScope.drawSegment(
    start: Float,
    width: Float,
    fraction: Float,
    color: Color,
    trackColor: Color,
    radius: CornerRadius,
) {
    val rtl = layoutDirection == LayoutDirection.Rtl
    val left = if (rtl) size.width - start - width else start
    val slot = Size(width, size.height)
    if (fraction < 1f) drawRoundRect(trackColor, Offset(left, 0f), slot, radius)
    if (fraction >= 1f) {
        drawRoundRect(color, Offset(left, 0f), slot, radius)
    } else if (fraction > 0f) {
        val filled = width * fraction
        val shape = Path().apply { addRoundRect(RoundRect(left, 0f, left + width, size.height, radius)) }
        clipPath(shape) {
            drawRoundRect(color, Offset(if (rtl) left + width - filled else left, 0f), Size(filled, size.height), radius)
        }
    }
}

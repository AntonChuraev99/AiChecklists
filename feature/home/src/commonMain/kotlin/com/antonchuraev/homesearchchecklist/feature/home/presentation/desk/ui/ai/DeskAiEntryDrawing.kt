package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette

// The two pictures of the way in to an own widget (DESIGN_SPEC ai-widget-2026-12-23 §2). Both are drawn on a
// 100×100 grid scaled to the scope's shorter side; every number below is in that grid.

/** Words become a widget: a speech bubble, a spark, and a widget with a finished ring growing out of it. */
internal fun DrawScope.drawWordsBecomeWidget() = onGrid {
    turned(35.1f, 27.1f, -9f) {
        val bubble = AppTilePalette.Pink.mark
        drawRoundRect(bubble, Offset(-33.25f, -23.3f), Size(66.5f, 46.6f), CornerRadius(13.3f))
        val tail = polyline(-24f, 16f, -27.3f, 30.8f, -13f, 21f).apply { close() }
        drawPath(tail, bubble)
        drawPath(tail, bubble, style = Stroke(2.8f, join = StrokeJoin.Round))
        val words = AppTilePalette.Pink.box
        drawLine(words, Offset(-20.4f, -6.8f), Offset(20.4f, -6.8f), 5.6f, StrokeCap.Round)
        drawLine(words, Offset(-20.4f, 4f), Offset(8.4f, 4f), 5.6f, StrokeCap.Round)
    }
    turned(67.4f, 68.6f, -9f) {
        drawSquare(AppTilePalette.Blue.tick, side = 57.8f, corner = 12f)
        val line = Stroke(5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val radius = 18.4f
        // The gap at the top end: the last bit of the ring is the widget's own.
        drawArc(AppTilePalette.Paper, -45f, 335f, false, Offset(-radius, -radius), Size(radius * 2, radius * 2), style = line)
        drawPath(polyline(-7.3f, 0.5f, -2.6f, 5.6f, 8.4f, -5f), AppTilePalette.Paper, style = line)
    }
    turned(42.8f, 45.7f, 0f) {
        val tip = 11.7f
        val waist = 2.8f
        val spark = Path().apply {
            moveTo(0f, -tip)
            quadraticTo(waist, -waist, tip, 0f)
            quadraticTo(waist, waist, 0f, tip)
            quadraticTo(-waist, waist, -tip, 0f)
            quadraticTo(-waist, -waist, 0f, -tip)
            close()
        }
        drawPath(spark, AppTilePalette.Sun)
        drawPath(spark, AppTilePalette.Sun, style = Stroke(1.4f, join = StrokeJoin.Round))
    }
}

/** What can come out: a fan of three finished widgets (books, a sun, a ring with a tick) and a plus. */
internal fun DrawScope.drawWidgetFan() = onGrid {
    turned(26.8f, 27.2f, -FanTurn) {
        drawSquare(AppTilePalette.Green.ground, side = FanSide, corner = FanCorner)
        for (book in Books) {
            // The foot goes under the shelf, so only the two top corners are round.
            drawRoundRect(book.color, Offset(book.x, ShelfTop - book.height), Size(book.width, book.height + 1.6f), CornerRadius(1.5f))
        }
        drawRoundRect(AppTilePalette.Paper, Offset(-18.1f, ShelfTop), Size(36.2f, 3.4f), CornerRadius(1f))
    }
    turned(73.2f, 27.2f, FanTurn) {
        drawSquare(AppTilePalette.Lilac.ground, side = FanSide, corner = FanCorner)
        drawCircle(AppTilePalette.Sun, 14.3f, Offset.Zero)
    }
    turned(49.1f, 69.8f, 0f) {
        drawSquare(AppTilePalette.Blue.tick, side = 60f, corner = 11f)
        drawCircle(AppTilePalette.Pink.mark, 19.7f, Offset.Zero, style = Stroke(4.7f))
        drawPath(
            polyline(-9.6f, 1f, -3.1f, 7.6f, 10.1f, -6.8f),
            AppTilePalette.Paper,
            style = Stroke(5.9f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
    turned(68.7f, 86.9f, 0f) {
        drawCircle(AppTilePalette.Green.mark, 12.65f, Offset.Zero)
        val plus = AppTilePalette.Blue.onPaper
        drawLine(plus, Offset(0f, -5.5f), Offset(0f, 5.5f), 4f, StrokeCap.Round)
        drawLine(plus, Offset(-5.5f, 0f), Offset(5.5f, 0f), 4f, StrokeCap.Round)
    }
}

private const val FanTurn = 13.5f
private const val FanSide = 47.4f
private const val FanCorner = 9.7f
private const val ShelfTop = 8f

private class Book(val color: Color, val x: Float, val width: Float, val height: Float)

private val Books = listOf(
    Book(AppTilePalette.Peach.dim, x = -16.3f, width = 7.6f, height = 18.4f),
    Book(AppTilePalette.Sun, x = -7.7f, width = 7.6f, height = 19.9f),
    Book(AppTilePalette.Blue.dim, x = 0.9f, width = 6.8f, height = 16.5f),
    Book(AppTilePalette.Lilac.mark, x = 8.7f, width = 7.6f, height = 20.2f),
)

private inline fun DrawScope.onGrid(crossinline draw: DrawScope.() -> Unit) {
    val side = size.minDimension
    withTransform({
        translate((size.width - side) / 2f, (size.height - side) / 2f)
        scale(side / 100f, side / 100f, Offset.Zero)
    }) { draw() }
}

/** [draw] around its own zero, which lies at ([x], [y]) and is turned by [degrees]. */
private inline fun DrawScope.turned(x: Float, y: Float, degrees: Float, crossinline draw: DrawScope.() -> Unit) {
    withTransform({
        translate(x, y)
        rotate(degrees, Offset.Zero)
    }) { draw() }
}

private fun DrawScope.drawSquare(color: Color, side: Float, corner: Float) =
    drawRoundRect(color, Offset(-side / 2f, -side / 2f), Size(side, side), CornerRadius(corner))

/** x, y pairs. */
private fun polyline(vararg points: Float) = Path().apply {
    for (i in points.indices step 2) if (i == 0) moveTo(points[0], points[1]) else lineTo(points[i], points[i + 1])
}

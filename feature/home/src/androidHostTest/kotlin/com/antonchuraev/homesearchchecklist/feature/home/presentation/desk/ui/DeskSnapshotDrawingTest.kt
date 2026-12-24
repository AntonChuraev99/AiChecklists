package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** The landscape on the snapshot is cut by its frame, never stretched to it (owner, 2026-12-23). Measured on pixels. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskSnapshotDrawingTest {

    @Test
    fun theSunIsRoundAndTheHillsAreEquallySteepInEveryFrame() {
        val problems = mutableListOf<String>()
        // A post, a print, a square, a strip and the widest widget, with the 34dp of paper for the name.
        listOf(74 to 200, 72 to 130, 100 to 128, 148 to 90, 330 to 140).forEach { (w, h) ->
            val pixels = draw(w, h)
            val sun = pixels.bounds(AppTilePalette.Sun)
            val edges = 6 * SCALE to pixels.width - 6 * SCALE - 1
            // By its half: the post's edge cuts the other one.
            val centre = (0 until pixels.width).filter { pixels[it, sun[1]] == AppTilePalette.Sun }.average()
            val halves = listOf(centre - sun[0]) + if (sun[2] < edges.second) listOf(sun[2] - centre) else emptyList()
            val high = (sun[3] - sun[1]) / 2.0
            if (sun[0] <= edges.first || halves.any { abs(it - high) > 2 }) problems += "${w}x$h: the sun is $halves to the sides, $high up"
            val peak = pixels.bounds(AppTilePalette.PhotoHills)[1]
            // The two slopes apart, 20px of height each: a narrow frame may cut one, and what it cut says nothing of its slope.
            val (left, right) = pixels.peak(AppTilePalette.PhotoHills, peak + 8)
            val (leftBelow, rightBelow) = pixels.peak(AppTilePalette.PhotoHills, peak + 28)
            if (leftBelow > edges.first && abs(left - leftBelow - 21.6f) > 2f) problems += "${w}x$h: the left slope runs ${left - leftBelow}px over 20, not 21.6"
            if (rightBelow < edges.second && abs(rightBelow - right - 18.3f) > 2f) problems += "${w}x$h: the right slope runs ${rightBelow - right}px over 20, not 18.3"
            if (leftBelow <= edges.first && rightBelow >= edges.second) problems += "${w}x$h: neither slope is seen"
        }
        assertEquals("", problems.joinToString("\n"))
    }

    private fun draw(widthDp: Int, heightDp: Int): PixelMap {
        val image = ImageBitmap(widthDp * SCALE, heightDp * SCALE)
        CanvasDrawScope().draw(Density(SCALE.toFloat()), LayoutDirection.Ltr, Canvas(image), Size(image.width.toFloat(), image.height.toFloat())) { drawDeskSnapshot() }
        return image.toPixelMap()
    }

    private fun PixelMap.bounds(color: Color): IntArray {
        val out = intArrayOf(width, height, -1, -1)
        for (y in 0 until height) for (x in 0 until width) if (this[x, y] == color) {
            out[0] = minOf(out[0], x)
            out[1] = minOf(out[1], y)
            out[2] = maxOf(out[2], x)
            out[3] = maxOf(out[3], y)
        }
        return out
    }

    /** Where the highest peak of [color] begins and ends on line [y]. */
    private fun PixelMap.peak(color: Color, y: Int): Pair<Int, Int> {
        val top = bounds(color)[1]
        val summit = (0 until width).first { this[it, top] == color }
        val left = (summit downTo 0).takeWhile { this[it, y] == color }.last()
        val right = (summit until width).takeWhile { this[it, y] == color }.last()
        return left to right
    }

    private companion object {
        const val SCALE = 4
    }
}

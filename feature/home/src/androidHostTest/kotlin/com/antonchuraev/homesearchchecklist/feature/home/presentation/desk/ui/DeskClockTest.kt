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
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** The clock of the Next reminder tile: where its hands and its mark stand, as degrees and as drawn. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskClockTest {

    @Test
    fun theHandsShowTheLocalTime() {
        assertEquals(DeskClockHands(270f, 0f), hands(9, 0))
        assertEquals(DeskClockHands(0f, 0f), hands(12, 0))
        assertEquals(DeskClockHands(0f, 0f), hands(0, 0))
        assertEquals(DeskClockHands(195f, 180f), hands(18, 30))
        assertEquals(DeskClockHands(352.5f, 270f), hands(23, 45))
        // The same moment, half past five hours east.
        assertEquals(DeskClockHands(75f, 180f), deskClockHands(at(9, 0), TimeZone.of("Asia/Kolkata")))
    }

    @Test
    fun theHourHandComesToTheMark() {
        for (hour in 0..23) for (minute in listOf(0, 17, 59)) {
            assertEquals("$hour:$minute", DeskClockMark(hour, minute, missed = false).degrees, hands(hour, minute).hour, 0.001f)
        }
    }

    @Test
    fun drawn_theMarkStandsAtItsTime_yellowOrRed() {
        for ((hour, minute) in listOf(0 to 0, 9 to 0, 15 to 15, 18 to 17, 23 to 45)) for (missed in listOf(false, true)) {
            val mark = DeskClockMark(hour, minute, missed)
            val map = draw(mark, hands(12, 0))
            val where = "$hour:$minute, missed $missed"
            assertEquals(where, 0f, apart(map.direction(if (missed) AppTilePalette.Alert else AppTilePalette.Sun), mark.degrees), 1.5f)
            assertEquals(where, 0, map.places(if (missed) AppTilePalette.Sun else AppTilePalette.Alert).size)
        }
    }

    /** The hour hand is the short one, and no minute of the hour lays a hand on the mark. */
    @Test
    fun drawn_theHandsPointAtTheTime_andNeverCoverTheMark() {
        val mark = DeskClockMark(18, 30, missed = false)
        val whole = draw(mark, null).places(AppTilePalette.Sun).size
        for (minute in 0 until 60) {
            val hands = hands(18, minute)
            val map = draw(mark, hands)
            assertEquals("18:$minute, the mark", whole, map.places(AppTilePalette.Sun).size)
            assertEquals("18:$minute, the hour hand", AppTilePalette.Ink, map.at(hands.hour, 19f))
            assertEquals("18:$minute, the minute hand", AppTilePalette.Ink, map.at(hands.minute, 28f))
            if (apart(hands.hour, hands.minute) > 15f) assertEquals("18:$minute, the hour hand's end", AppTilePalette.Peach.box, map.at(hands.hour, 25f))
        }
    }

    private fun at(hour: Int, minute: Int) = LocalDateTime(2026, 12, 22, hour, minute).toInstant(TimeZone.UTC).toEpochMilliseconds()
    private fun hands(hour: Int, minute: Int) = deskClockHands(at(hour, minute), TimeZone.UTC)

    private fun draw(mark: DeskClockMark, hands: DeskClockHands?): PixelMap {
        val image = ImageBitmap(SIDE, SIDE)
        CanvasDrawScope().draw(Density(3f), LayoutDirection.Ltr, Canvas(image), Size(SIDE.toFloat(), SIDE.toFloat())) {
            drawClockFace(AppTilePalette.Peach, mark)
            if (hands != null) drawClockHands(hands)
        }
        return image.toPixelMap()
    }

    private fun PixelMap.places(color: Color) = (0 until height).flatMap { y -> (0 until width).map { it to y } }.filter { (x, y) -> this[x, y] == color }

    /** [reach] in hundredths of the side, as the clock is measured. */
    private fun PixelMap.at(degrees: Float, reach: Float): Color {
        val a = degrees * PI / 180
        val r = reach * SIDE / 100
        return this[(SIDE / 2 + r * sin(a)).toInt(), (SIDE / 2 - r * cos(a)).toInt()]
    }

    /** Degrees from twelve at which [color] lies, seen from the middle. */
    private fun PixelMap.direction(color: Color): Float {
        val places = places(color)
        val x = places.map { it.first + 0.5 }.average() - SIDE / 2.0
        val y = places.map { it.second + 0.5 }.average() - SIDE / 2.0
        return (atan2(x, -y) * 180 / PI).toFloat()
    }

    private fun apart(a: Float, b: Float) = abs((a - b + 900f) % 360f - 180f)

    private companion object {
        const val SIDE = 174
    }
}

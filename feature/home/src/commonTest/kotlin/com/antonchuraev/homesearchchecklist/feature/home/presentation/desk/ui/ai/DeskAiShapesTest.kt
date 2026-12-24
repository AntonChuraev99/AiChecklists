package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai

import androidx.compose.ui.graphics.Color
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiDrawing
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiMeasure
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Which object a number is drawn as, and what the lists of shapes promise to the motion between them.
 *
 *   ./gradlew :feature:home:testAndroidHostTest --tests "com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.DeskAiShapesTest"
 */
class DeskAiShapesTest {

    private fun DeskAiObject.at(done: Int, ahead: Int = 0, hasTotal: Boolean = false, measure: DeskAiMeasure = DeskAiMeasure.Done) =
        drawnFor(measure, DeskAiDrawing(done, ahead), hasTotal)

    @Test
    fun shelfGivesWayToTheJarPastItsLastBook() {
        assertEquals(DeskAiObject.Shelf, DeskAiObject.Shelf.at(20))
        assertEquals(DeskAiObject.Jar, DeskAiObject.Shelf.at(21))
        assertEquals(DeskAiObject.Roller, DeskAiObject.Shelf.at(31, ahead = 5, hasTotal = true))
    }

    @Test
    fun barbellTakesTwoToSixPlates() {
        assertEquals(DeskAiObject.Roller, DeskAiObject.Barbell.at(1, hasTotal = true))
        assertEquals(DeskAiObject.Barbell, DeskAiObject.Barbell.at(0, ahead = 2, hasTotal = true))
        assertEquals(DeskAiObject.Barbell, DeskAiObject.Barbell.at(4, ahead = 2, hasTotal = true))
        assertEquals(DeskAiObject.Roller, DeskAiObject.Barbell.at(4, ahead = 3, hasTotal = true))
        assertEquals(DeskAiObject.Jar, DeskAiObject.Barbell.at(4))
    }

    @Test
    fun aCalendarIsForACountdownOnly() {
        DeskAiObject.entries.forEach { assertEquals(DeskAiObject.Calendar, it.at(3, measure = DeskAiMeasure.Countdown)) }
        assertEquals(DeskAiObject.Plant, DeskAiObject.Calendar.at(3, measure = DeskAiMeasure.ActiveDays))
    }

    @Test
    fun onlyObjectsDrawnAsThemselvesAreOffered() {
        val few = deskAiObjectChoices(DeskAiMeasure.Done, DeskAiDrawing(3), hasTotal = false, current = DeskAiObject.Shelf)
        assertEquals(listOf(DeskAiObject.Shelf, DeskAiObject.Basket, DeskAiObject.Plant), few)
        val many = deskAiObjectChoices(DeskAiMeasure.Done, DeskAiDrawing(JAR_MIN), hasTotal = false, current = DeskAiObject.Shelf)
        assertTrue(DeskAiObject.Jar in many)
        assertEquals(
            listOf(DeskAiObject.Calendar),
            deskAiObjectChoices(DeskAiMeasure.Countdown, DeskAiDrawing(0), hasTotal = false, current = DeskAiObject.Calendar),
        )
    }

    @Test
    fun everyBuildPictureIsMadeOfTheSamePapers() {
        for (millis in 0..9_000 step 250) assertEquals(BUILD_PIECES, deskAiBuildShapes(millis.toFloat(), 154f, 120f).size, "at $millis ms")
        assertEquals(BUILD_PIECES, deskAiBuildStill(154f, 120f).size)
    }

    @Test
    fun everyObjectSurvivesAnyNumberInALowTile() {
        for (tileObject in DeskAiObject.entries) for (done in listOf(0, 1, 6, 7, 20, 21, 30, 31, 999)) {
            deskAiShapes(tileObject, DeskAiDrawing(done, share = 0.5f), AppTilePalette.Blue, 118f, 60f).forEach {
                assertTrue(it.w >= 0f && it.h >= 0f && it.x.isFinite() && it.y.isFinite(), "$tileObject at $done: $it")
            }
        }
    }

    @Test
    fun twoBoardsBothHoldBooksOnAWideTile() {
        val books = deskAiShapes(DeskAiObject.Shelf, DeskAiDrawing(14), AppTilePalette.Lilac, 250f, 120f).drop(2)
        assertEquals(14, books.size)
        assertEquals(4, books.count { it.y > 60f })
    }

    @Test
    fun aBlendStartsAndEndsWithItsShapes() {
        val a = DeskAiShape(0f, 0f, 10f, 10f, 2f, fill = Color.Red)
        val b = DeskAiShape(20f, 4f, 30f, 6f, 3f, fill = Color.Blue)
        assertEquals(a, blend(a, b, 0f))
        assertEquals(b, blend(a, b, 1f))
        assertEquals(0f, blend(a, null, 1f).fill.alpha)
        assertEquals(0f, blend(null, b, 0f).fill.alpha)
        assertEquals(20f, blend(null, b, 0f).x)
        assertEquals(1f, overshoot(1f))
        assertEquals(0f, overshoot(0f))
    }
}

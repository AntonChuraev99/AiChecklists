package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import kotlin.test.Test
import kotlin.test.assertEquals

/** Pure decisions behind the desk's row capacity, reveal scroll and test tags. */
class DeskUiLogicTest {

    // ─── deskFitRowCount ─────────────────────────────────────────────────────

    @Test
    fun allRowsShownWhenTheyFitAndNothingIsHiddenBeyond() {
        assertEquals(3, deskFitRowCount(listOf(48, 48, 48), available = 144, hiddenBeyond = 0, overflowHeight = 30))
    }

    @Test
    fun overflowLineTakesARowsPlaceWhenRowsDoNotFit() {
        // 4 × 48 = 192 > 144: two rows + the 30px line (126) fit, a third row (174) does not.
        assertEquals(2, deskFitRowCount(listOf(48, 48, 48, 48), available = 144, hiddenBeyond = 0, overflowHeight = 30))
    }

    @Test
    fun itemsHiddenAtTheSourceAlwaysReserveTheOverflowLine() {
        // 13 projects, 6 delivered: even though 2 rows fit alone, the line must be there.
        assertEquals(1, deskFitRowCount(listOf(48, 48), available = 96, hiddenBeyond = 7, overflowHeight = 30))
    }

    @Test
    fun optionalTailRowJoinsOnlyWhenEveryRequiredRowFits() {
        // 3 pending + the struck "recently done": all four fit → 4, no overflow needed.
        assertEquals(4, deskFitRowCount(listOf(48, 48, 48, 48), available = 192, hiddenBeyond = 0, overflowHeight = 48, optionalTail = 1))
        // Room for 3: the done row is dropped silently, the pending rows stay whole.
        assertEquals(3, deskFitRowCount(listOf(48, 48, 48, 48), available = 146, hiddenBeyond = 0, overflowHeight = 48, optionalTail = 1))
        // Pending rows themselves overflow: the done row never takes a place before them.
        assertEquals(1, deskFitRowCount(listOf(48, 48, 48, 48), available = 100, hiddenBeyond = 0, overflowHeight = 48, optionalTail = 1))
    }

    @Test
    fun nothingFitsGivesZeroRows() {
        assertEquals(0, deskFitRowCount(listOf(48), available = 40, hiddenBeyond = 0, overflowHeight = 30))
    }

    // ─── deskRevealScrollDelta ───────────────────────────────────────────────

    @Test
    fun tileBelowTheBandScrollsUntilItsBottomClears() {
        assertEquals(200f, deskRevealScrollDelta(top = 900f, bottom = 1100f, visibleTop = 60f, visibleBottom = 900f))
    }

    @Test
    fun aTileTallerThanTheBandKeepsItsTopInView() {
        assertEquals(840f, deskRevealScrollDelta(top = 900f, bottom = 2000f, visibleTop = 60f, visibleBottom = 900f))
    }

    @Test
    fun visibleTileDoesNotScroll() {
        assertEquals(0f, deskRevealScrollDelta(top = 100f, bottom = 400f, visibleTop = 60f, visibleBottom = 900f))
    }

    @Test
    fun tileAboveTheBandScrollsUp() {
        assertEquals(-110f, deskRevealScrollDelta(top = -50f, bottom = 150f, visibleTop = 60f, visibleBottom = 900f))
    }

    // ─── tagName ─────────────────────────────────────────────────────────────

    @Test
    fun kindTagNamesAreSnakeCase() {
        assertEquals("today", DeskTileKind.Today.tagName())
        assertEquals("next_reminder", DeskTileKind.NextReminder.tagName())
        assertEquals("week_ahead", DeskTileKind.WeekAhead.tagName())
        assertEquals("quick_capture", DeskTileKind.QuickCapture.tagName())
    }
}

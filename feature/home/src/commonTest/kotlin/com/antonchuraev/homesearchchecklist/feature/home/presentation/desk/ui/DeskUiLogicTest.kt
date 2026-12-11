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
    fun requiredRowThatFitsOnlyCompactIsDrawnCompactInsteadOfLeftOut() {
        // 4 two-line rows (76) with one-line forms (48), overflow line 40, room 170:
        // row 0 full (76) + row 1 compact (48) + line (40) = 164 — one more row than without compact.
        val fit = deskFitRows(listOf(76, 76, 76, 76), available = 170, hiddenBeyond = 0, overflowHeight = 40, compactHeights = listOf(48, 48, 48, 48))
        assertEquals(listOf(0, 1), fit.drawn)
        assertEquals(setOf(1), fit.compact)
        assertEquals(true, fit.overflowLine)
        // Without the compact forms only one row shows.
        assertEquals(listOf(0), deskFitRows(listOf(76, 76, 76, 76), available = 170, hiddenBeyond = 0, overflowHeight = 40).drawn)
        // Compacting lets every row fit: no "N more" line at all.
        val all = deskFitRows(listOf(76, 76), available = 130, hiddenBeyond = 0, overflowHeight = 40, compactHeights = listOf(48, 48))
        assertEquals(listOf(0, 1), all.drawn)
        assertEquals(false, all.overflowLine)
    }

    @Test
    fun optionalRungThatDoesNotFitIsSkippedAndSmallerOnesAfterItAreTried() {
        // Rungs: 1 pending (72) · two-line done (100) · one-line "Tomorrow" (48) · add (48).
        // Room 130: the done rung does not fit after the pending row, "Tomorrow" does — the ladder goes on
        // past the rung it skipped instead of leaving a 58px band.
        assertEquals(listOf(0, 2), deskFitRows(listOf(72, 100, 48, 48), available = 130, hiddenBeyond = 0, overflowHeight = 48, optionalTail = 3).drawn)
        // Room 168: done skipped, then "Tomorrow" and the add row both fit.
        assertEquals(listOf(0, 2, 3), deskFitRows(listOf(72, 100, 48, 48), available = 168, hiddenBeyond = 0, overflowHeight = 48, optionalTail = 3).drawn)
        // Room 172: the done rung fits; the smaller ones after it are still tried (none fit here).
        assertEquals(listOf(0, 1), deskFitRows(listOf(72, 100, 48, 48), available = 172, hiddenBeyond = 0, overflowHeight = 48, optionalTail = 3).drawn)
    }

    /**
     * Owner's device (Projects Wide at 1.3×, 460dpi): ~178px under the header, a 138px row and a 109px
     * "4 more projects" line. Row + line do not fit, the row alone does — it was "4 more projects"
     * over zero rows. The row wins; the header already says "4".
     */
    @Test
    fun theOverflowLineNeverTakesTheLastRow() {
        assertEquals(DeskRowFit(1, overflowLine = false), deskFitRows(listOf(138, 138, 138, 138), available = 178, hiddenBeyond = 0, overflowHeight = 109))
        assertEquals(DeskRowFit(1, overflowLine = false), deskFitRows(listOf(138), available = 178, hiddenBeyond = 3, overflowHeight = 109))
        // Room for one row AND the line: the line stays.
        assertEquals(DeskRowFit(1, overflowLine = true), deskFitRows(listOf(138, 138), available = 250, hiddenBeyond = 0, overflowHeight = 109))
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

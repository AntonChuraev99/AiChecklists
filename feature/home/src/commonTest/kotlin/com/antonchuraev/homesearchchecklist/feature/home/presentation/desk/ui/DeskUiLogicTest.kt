package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskOpKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskSnackbar
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Pure decisions behind the desk's row capacity, new-tile reveal and test tags. */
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
    fun nothingFitsGivesZeroRows() {
        assertEquals(0, deskFitRowCount(listOf(48), available = 40, hiddenBeyond = 0, overflowHeight = 30))
    }

    // ─── DeskRevealMemory ────────────────────────────────────────────────────

    private fun snack(op: Long, kind: DeskOpKind) = DeskSnackbar(opId = op, kind = kind, subject = null)

    @Test
    fun firstStateOnlyPrimes() {
        val m = DeskRevealMemory()
        assertNull(m.next(setOf(1, 2), snack(1, DeskOpKind.Add)))
    }

    @Test
    fun addedTileWithItsAddSnackbarInOneStateIsRevealedOnce() {
        val m = DeskRevealMemory()
        m.next(setOf(1, 2), null)
        assertEquals(7L, m.next(setOf(1, 2, 7), snack(5, DeskOpKind.Add)))
        assertNull(m.next(setOf(1, 2, 7), snack(5, DeskOpKind.Add)))
    }

    @Test
    fun snackbarFirstThenTileStillReveals() {
        val m = DeskRevealMemory()
        m.next(setOf(1), null)
        assertNull(m.next(setOf(1), snack(5, DeskOpKind.Add)))
        assertEquals(9L, m.next(setOf(1, 9), snack(5, DeskOpKind.Add)))
    }

    @Test
    fun presetRevealsItsFirstTile() {
        val m = DeskRevealMemory()
        m.next(setOf(1), null)
        assertEquals(10L, m.next(setOf(1, 10, 11, 12), snack(3, DeskOpKind.AddPreset)))
    }

    @Test
    fun tilesFromAnotherKindOfOpNeverScroll() {
        val m = DeskRevealMemory()
        m.next(setOf(1), null)
        // A synced layout brings tile 4 with no snackbar, then an unrelated Remove snackbar.
        assertNull(m.next(setOf(1, 4), null))
        assertNull(m.next(setOf(1, 4), snack(8, DeskOpKind.Remove)))
        // A later Undo-able Add of something else reveals only that tile, not the synced one.
        assertEquals(6L, m.next(setOf(1, 4, 6), snack(9, DeskOpKind.Add)))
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

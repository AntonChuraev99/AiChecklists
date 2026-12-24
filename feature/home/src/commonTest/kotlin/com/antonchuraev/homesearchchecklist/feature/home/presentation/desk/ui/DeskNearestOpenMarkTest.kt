package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDayMark
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskMarkState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DeskNearestOpenMarkTest {

    private fun mark(at: Long?, state: DeskMarkState = DeskMarkState.Open) = DeskDayMark(at, state)

    @Test
    fun theEarliestOpenMarkAhead_notPastNotDoneNotOverdueNotUntimed() {
        val marks = listOf(mark(50), mark(110, DeskMarkState.Done), mark(105, DeskMarkState.Overdue), mark(140), mark(120), mark(null))
        assertEquals(mark(120), deskNearestOpenMark(marks, nowMillis = 100))
    }

    @Test
    fun dueThisMinute_isStillAhead_andAllBehindIsNone() {
        assertEquals(mark(100), deskNearestOpenMark(listOf(mark(100)), nowMillis = 100))
        assertNull(deskNearestOpenMark(listOf(mark(99), mark(null)), nowMillis = 100))
    }
}

package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.yearToShow
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DeskDateYearTest {

    @Test
    fun aDateOfTheCurrentYearHasNoYear() {
        assertNull(yearToShow(LocalDate(2026, 12, 28), today = LocalDate(2026, 1, 1)))
        assertNull(yearToShow(LocalDate(2026, 1, 1), today = LocalDate(2026, 12, 31)))
    }

    @Test
    fun aDateOfAnotherYearSaysIt() {
        assertEquals(2027, yearToShow(LocalDate(2027, 12, 22), today = LocalDate(2026, 12, 30)))
        // Overdue since December, seen in January.
        assertEquals(2026, yearToShow(LocalDate(2026, 12, 28), today = LocalDate(2027, 1, 3)))
    }
}

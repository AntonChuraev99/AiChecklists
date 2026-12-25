package com.antonchuraev.homesearchchecklist.feature.checklist.domain.model

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class NewTaskWeekdayTest {

    private fun weekday(mode: ChecklistViewMode, day: Int) =
        Checklist(id = 1L, name = "Home", items = emptyList(), viewMode = mode).weekdayForNewTask(LocalDate(2026, 12, day))

    @Test
    fun weeklyList_givesTheIsoDayOfToday() {
        assertEquals(1, weekday(ChecklistViewMode.Weekly, 21))
        assertEquals(7, weekday(ChecklistViewMode.Weekly, 27))
    }

    @Test
    fun standardList_hasNoDays() = assertEquals(null, weekday(ChecklistViewMode.Standard, 21))
}

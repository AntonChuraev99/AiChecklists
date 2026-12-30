package com.antonchuraev.homesearchchecklist.feature.checklist.ui.format

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A task row shows the time apart from the day: a time must never get lost, nor be invented for a bare date. */
class DueLabelTimePartTest {

    private val dated = listOf(
        DueLabelForm.Today("18:00"),
        DueLabelForm.Tomorrow("18:00"),
        DueLabelForm.ThisWeek(5, "18:00"),
        DueLabelForm.DateTime(5, 5, "18:00"),
    )
    private val repeating = listOf(
        DueLabelForm.RepeatDaily("18:00"),
        DueLabelForm.RepeatWeekly(listOf(1, 3), "18:00"),
        DueLabelForm.RepeatWeeklyNamed(listOf(1, 3), "18:00"),
        DueLabelForm.RepeatWeeklyAny("18:00"),
        DueLabelForm.RepeatMonthly("18:00"),
        DueLabelForm.RepeatYearly("18:00"),
    )
    private val timeless = listOf(
        DueLabelForm.Someday,
        DueLabelForm.Date(9, 14),
        DueLabelForm.OverdueDate(9, 14),
        DueLabelForm.Missed(9, 14),
    )

    @Test
    fun aLabelWithATimeGivesIt() = (dated + repeating).forEach { assertEquals("18:00", it.timePart(), "$it") }

    @Test
    fun aBareDateHasNoTime() = timeless.forEach { assertNull(it.timePart(), "$it") }

    @Test
    fun onlyARuleIsARepeat() {
        repeating.forEach { assertTrue(it.isRepeat, "$it") }
        (dated + timeless).forEach { assertFalse(it.isRepeat, "$it") }
    }
}

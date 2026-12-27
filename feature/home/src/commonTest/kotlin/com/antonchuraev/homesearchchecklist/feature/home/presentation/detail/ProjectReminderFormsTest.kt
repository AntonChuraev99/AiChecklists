package com.antonchuraev.homesearchchecklist.feature.home.presentation.detail

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.DueLabelForm
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals

/** The line under a project's title: when the project itself reminds. */
class ProjectReminderFormsTest {

    @Test
    fun nothingSet_noLine() = assertEquals(emptyList(), project().forms())

    @Test
    fun aDateThatHasPassed_noLine() = assertEquals(emptyList(), project(reminderAt = NOW - HOUR).forms())

    @Test
    fun aNearDate_saysTheDayAndTheHour() =
        assertEquals<List<DueLabelForm>>(listOf(DueLabelForm.Tomorrow("09:00")), project(reminderAt = NOW + 25 * HOUR).forms())

    @Test
    fun aFarDate_keepsItsHour_andOfAnotherYearSaysIt() =
        assertEquals<List<DueLabelForm>>(listOf(DueLabelForm.DateTime(1, 24, "08:00", year = 2026)),project(reminderAt = NOW + 30 * 24 * HOUR).forms())

    @Test
    fun aRepeat_saysItsRule_afterTheDate() = assertEquals(
        listOf(DueLabelForm.Today("10:00"), DueLabelForm.RepeatDaily("07:30")),
        project(reminderAt = NOW + 2 * HOUR, repeatNextAt = NOW + 24 * HOUR).forms(),
    )

    @Test
    fun aSeriesThatRanOut_noLine() = assertEquals(emptyList(), project(repeatNextAt = null, repeats = true).forms())

    private fun Checklist.forms() = reminderForms(NOW, TimeZone.UTC)

    private fun project(reminderAt: Long? = null, repeatNextAt: Long? = null, repeats: Boolean = repeatNextAt != null) = Checklist(
        name = "Trip",
        items = emptyList(),
        reminderAt = reminderAt,
        repeatRule = if (repeats) ReminderRepeatRule(RepeatType.DAILY) else null,
        repeatTimeOfDayMinutes = if (repeats) 7 * 60 + 30 else null,
        repeatNextAt = repeatNextAt,
    )

    private companion object {
        /** 2025-12-25, 08:00 UTC. */
        const val NOW = 1_766_649_600_000L
        const val HOUR = 3_600_000L
    }
}

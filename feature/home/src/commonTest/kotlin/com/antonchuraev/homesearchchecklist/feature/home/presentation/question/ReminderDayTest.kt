package com.antonchuraev.homesearchchecklist.feature.home.presentation.question

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class ReminderDayTest {

    @Test
    fun aReminderIsNamedByItsDay() {
        val now = Instant.parse("2026-12-25T08:00:00Z").toEpochMilliseconds()
        fun day(due: String) = reminderDay(Instant.parse(due).toEpochMilliseconds(), now, TimeZone.UTC)
        assertEquals(ReminderDay.Today, day("2026-12-25T20:00:00Z"))
        assertEquals(ReminderDay.Tomorrow, day("2026-12-26T00:00:00Z"))
        assertEquals(ReminderDay.On(LocalDate(2026, 12, 27)), day("2026-12-27T09:00:00Z"))
    }
}

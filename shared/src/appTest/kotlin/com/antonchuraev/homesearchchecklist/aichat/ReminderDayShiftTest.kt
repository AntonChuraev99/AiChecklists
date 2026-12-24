package com.antonchuraev.homesearchchecklist.aichat

import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals

class ReminderDayShiftTest {

    private fun assertNineStaysNine(zone: String, from: LocalDate, to: LocalDate) {
        val timeZone = TimeZone.of(zone)
        fun nine(day: LocalDate) =
            LocalDateTime(day.year, day.month, day.day, 9, 0).toInstant(timeZone).toEpochMilliseconds()

        assertEquals(
            nine(to),
            shiftReminderToDay(
                at = nine(from),
                fromDayStart = from.atStartOfDayIn(timeZone).toEpochMilliseconds(),
                toDayStart = to.atStartOfDayIn(timeZone).toEpochMilliseconds(),
                timeZone = timeZone,
            ),
        )
    }

    @Test
    fun ordinaryDay_keepsTheTime() =
        assertNineStaysNine("Asia/Kolkata", LocalDate(2026, 12, 22), LocalDate(2026, 12, 23))

    /** The clocks go back on 25 October and forward on 28 March. */
    @Test
    fun clockChange_keepsTheTimeInBothDirections() {
        assertNineStaysNine("Europe/Berlin", LocalDate(2026, 10, 25), LocalDate(2026, 10, 26))
        assertNineStaysNine("Europe/Berlin", LocalDate(2027, 3, 28), LocalDate(2027, 3, 29))
    }

    /** In Cuba the clocks go forward at midnight, so 8 March 2026 starts at 01:00. */
    @Test
    fun dayWithoutAMidnight_keepsTheTime() {
        assertNineStaysNine("America/Havana", LocalDate(2026, 3, 7), LocalDate(2026, 3, 8))
        assertNineStaysNine("America/Havana", LocalDate(2026, 3, 8), LocalDate(2026, 3, 9))
    }
}

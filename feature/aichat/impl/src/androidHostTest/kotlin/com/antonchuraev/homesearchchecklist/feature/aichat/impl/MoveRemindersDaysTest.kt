package com.antonchuraev.homesearchchecklist.feature.aichat.impl

import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ToolCall
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Instant

class MoveRemindersDaysTest {

    private fun ms(iso: String): Long = Instant.parse(iso).toEpochMilliseconds()

    /** 03:00 in India is still the previous day in UTC. */
    @Test
    fun earlyMorning_isTheLocalDay() {
        assertEquals(
            ToolCall.MoveAllReminders(
                fromDayStartMs = ms("2026-12-22T18:30:00Z"),
                fromDayEndMs = ms("2026-12-23T18:30:00Z") - 1,
                toDayStartMs = ms("2026-12-23T18:30:00Z"),
            ),
            moveTodayToTomorrow(ms("2026-12-22T21:30:00Z"), TimeZone.of("Asia/Kolkata")),
        )
    }

    /** The clocks go back on 25 October: the day is 25 hours long. */
    @Test
    fun clockChangeDay_endsAtTheNextLocalMidnight() {
        assertEquals(
            ToolCall.MoveAllReminders(
                fromDayStartMs = ms("2026-10-24T22:00:00Z"),
                fromDayEndMs = ms("2026-10-25T23:00:00Z") - 1,
                toDayStartMs = ms("2026-10-25T23:00:00Z"),
            ),
            moveTodayToTomorrow(ms("2026-10-25T12:00:00Z"), TimeZone.of("Europe/Berlin")),
        )
    }
}

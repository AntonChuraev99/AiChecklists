package com.antonchuraev.homesearchchecklist.retention

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class MorningSummaryTimingTest {

    private val berlin = TimeZone.of("Europe/Berlin")

    private fun at(local: String, zone: TimeZone = berlin): Instant = LocalDateTime.parse(local).toInstant(zone)

    private fun next(
        now: String,
        minutes: Int = 480,
        handledToday: Boolean = false,
        changedAt: String = "2026-01-01T00:00",
        zone: TimeZone = berlin,
    ) = MorningSummaryTiming.next(minutes, at(now, zone), zone, handledToday, at(changedAt, zone))

    @Test
    fun todayWhenAhead_tomorrowWhenHandled() {
        assertEquals(at("2026-12-25T08:00"), next("2026-12-25T07:59"))
        assertEquals(at("2026-12-26T08:00"), next("2026-12-25T08:00", handledToday = true))
        // The time was moved later after today's summary: one a day.
        assertEquals(at("2026-12-26T09:00"), next("2026-12-25T08:30", minutes = 540, handledToday = true))
    }

    @Test
    fun staysOnTheLocalHour_overAClockChange() {
        // Clocks go forward on 2027-03-28 and back on 2026-10-25: 23 and 25 hours to the next 8:00.
        assertEquals(at("2027-03-28T08:00"), next("2027-03-27T08:00", handledToday = true))
        assertEquals(23, (at("2027-03-28T08:00") - at("2027-03-27T08:00")).inWholeHours)
        assertEquals(at("2026-10-25T08:00"), next("2026-10-24T08:00", handledToday = true))
        assertEquals(25, (at("2026-10-25T08:00") - at("2026-10-24T08:00")).inWholeHours)
        // 02:30 does not exist on that night: it moves forward by the jump.
        assertEquals(at("2027-03-28T03:30"), next("2027-03-27T12:00", minutes = 150))
    }

    @Test
    fun missedByLessThanTwoHours_comesSoon_laterWaitsForTomorrow() {
        assertEquals(at("2026-12-25T08:41"), next("2026-12-25T08:40"))
        assertEquals(at("2026-12-26T08:00"), next("2026-12-25T10:00"))
    }

    @Test
    fun turnedOnAfterItsTime_startsTomorrow_notAtOnce() {
        assertEquals(at("2026-12-26T08:00"), next("2026-12-25T08:30", changedAt = "2026-12-25T08:30"))
    }

    @Test
    fun anotherZone_meansItsOwnEight() {
        val tokyo = TimeZone.of("Asia/Tokyo")
        val now = at("2026-12-25T06:00")
        val next = MorningSummaryTiming.next(480, now, tokyo, handledToday = false, changedAt = at("2026-01-01T00:00"))
        assertEquals(at("2026-12-26T08:00", tokyo), next)
    }

    @Test
    fun nudgesWait_onlyWhileTheSummaryIsStillToCome() {
        fun ahead(now: String, minutes: Int? = 480, handled: Boolean = false) =
            MorningSummaryTiming.isAhead(minutes, at(now), berlin, handled)

        assertTrue(ahead("2026-12-25T07:00"))
        assertTrue(ahead("2026-12-25T08:00"), "the same minute: the summary goes first")
        assertFalse(ahead("2026-12-25T08:01", handled = true))
        assertFalse(ahead("2026-12-25T19:00"), "its alarm was lost: the day is free")
        assertFalse(ahead("2026-12-25T07:00", minutes = null))
    }
}

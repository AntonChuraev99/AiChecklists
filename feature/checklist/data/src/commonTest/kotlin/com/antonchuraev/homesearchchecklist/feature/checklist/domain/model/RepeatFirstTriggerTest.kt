package com.antonchuraev.homesearchchecklist.feature.checklist.domain.model

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals

/** 2026-08-19 is a Wednesday. */
class RepeatFirstTriggerTest {

    private val tz = TimeZone.of("Europe/Moscow")

    private fun at(day: Int, hour: Int) = LocalDateTime(2026, 8, day, hour, 0).toInstant(tz)

    private fun first(day: Int, hour: Int, weekDays: Set<Int>?) =
        firstRepeatTriggerAt(
            rule = ReminderRepeatRule(type = RepeatType.WEEKLY, weekDays = weekDays),
            timeOfDayMinutes = 10 * 60,
            now = at(day, hour),
            timeZone = tz,
        )

    @Test
    fun aWeeklyRule_firstRingsOnItsOwnDay_notTomorrow() {
        assertEquals(at(22, 10).toEpochMilliseconds(), first(day = 19, hour = 14, weekDays = setOf(6)))
    }

    @Test
    fun theNearestOfSeveralDays_isTaken() {
        assertEquals(at(21, 10).toEpochMilliseconds(), first(day = 19, hour = 14, weekDays = setOf(1, 5)))
    }

    @Test
    fun onItsOwnDay_itRingsTodayBeforeTheHour_andInAWeekAfterIt() {
        assertEquals(at(22, 10).toEpochMilliseconds(), first(day = 22, hour = 8, weekDays = setOf(6)))
        assertEquals(at(29, 10).toEpochMilliseconds(), first(day = 22, hour = 10, weekDays = setOf(6)))
    }

    @Test
    fun withoutDays_itIsTodayOrTomorrow() {
        assertEquals(at(19, 10).toEpochMilliseconds(), first(day = 19, hour = 9, weekDays = null))
        assertEquals(at(20, 10).toEpochMilliseconds(), first(day = 19, hour = 14, weekDays = emptySet()))
    }
}

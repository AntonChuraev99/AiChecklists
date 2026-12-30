package com.antonchuraev.homesearchchecklist.feature.checklist.domain.model

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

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

    // ── Out of the task's own date ──

    private fun moment(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0) =
        LocalDateTime(year, month, day, hour, minute).toInstant(tz)

    private fun from(start: Instant, rule: ReminderRepeatRule, minutes: Int = 17 * 60 + 36, now: Instant = at(19, 14)) =
        Instant.fromEpochMilliseconds(firstRepeatTriggerAt(rule, minutes, now, tz, startAt = start))

    /** 2026-09-05 is a Saturday. */
    @Test
    fun theTasksDate_isTheFirstDay_andWorkingDaysWaitForMonday() {
        val saturday = moment(2026, 9, 5, 17, 36)
        for (type in RepeatType.entries) assertEquals(saturday, from(saturday, ReminderRepeatRule(type)), "$type")

        val workingDays = ReminderRepeatRule(RepeatType.WEEKLY, weekDays = setOf(1, 2, 3, 4, 5))
        assertEquals(moment(2026, 9, 7, 17, 36), from(saturday, workingDays))
        assertEquals(moment(2026, 9, 4, 17, 36), from(moment(2026, 9, 4, 17, 36), workingDays))
    }

    @Test
    fun anotherTimeOfDay_keepsTheDate() {
        assertEquals(moment(2026, 9, 5, 8), from(moment(2026, 9, 5, 17, 36), ReminderRepeatRule(RepeatType.MONTHLY), minutes = 8 * 60))
    }

    @Test
    fun whenTheNewTimeOfTodaysDateHasPassed_theRulesNextDayIsTaken() {
        fun next(rule: ReminderRepeatRule) = from(at(19, 18), rule, minutes = 9 * 60)

        assertEquals(moment(2026, 8, 20, 9), next(ReminderRepeatRule(RepeatType.DAILY)))
        assertEquals(moment(2026, 8, 26, 9), next(ReminderRepeatRule(RepeatType.WEEKLY)))
        assertEquals(moment(2026, 9, 19, 9), next(ReminderRepeatRule(RepeatType.MONTHLY)))
        assertEquals(moment(2027, 8, 19, 9), next(ReminderRepeatRule(RepeatType.YEARLY)))
        assertEquals(moment(2026, 8, 21, 9), next(ReminderRepeatRule(RepeatType.WEEKLY, weekDays = setOf(3, 5))))
    }

    @Test
    fun whenTheHourOfTheStartDayHasPassed_theStepIsTheRulesInterval() {
        fun next(type: RepeatType, interval: Int, days: Set<Int>? = null) =
            from(at(19, 18), ReminderRepeatRule(type, interval = interval, weekDays = days), minutes = 9 * 60)

        assertEquals(moment(2026, 9, 18, 9), next(RepeatType.DAILY, 30))
        assertEquals(moment(2026, 9, 2, 9), next(RepeatType.WEEKLY, 2))
        assertEquals(moment(2026, 11, 19, 9), next(RepeatType.MONTHLY, 3))
        assertEquals(moment(2028, 8, 19, 9), next(RepeatType.YEARLY, 2))
        assertEquals(moment(2026, 9, 2, 9), next(RepeatType.WEEKLY, 2, setOf(3)))
        assertEquals(moment(2026, 8, 21, 9), next(RepeatType.WEEKLY, 2, setOf(3, 5)), "the same week still has its Friday")
    }

    @Test
    fun aDateThatHasPassed_isNoStart() {
        assertEquals(moment(2026, 8, 19, 17, 36), from(at(18, 9), ReminderRepeatRule(RepeatType.MONTHLY)))
    }

    /** The month end is clamped by the next step, not by the first ring. */
    @Test
    fun theLastDaysOfAMonth_ringOnThemselvesFirst() {
        for (day in listOf(moment(2026, 12, 31, 9), moment(2028, 2, 29, 9))) {
            assertEquals(day, from(day, ReminderRepeatRule(RepeatType.MONTHLY), minutes = 9 * 60))
            assertEquals(day, from(day, ReminderRepeatRule(RepeatType.YEARLY), minutes = 9 * 60))
        }
    }
}

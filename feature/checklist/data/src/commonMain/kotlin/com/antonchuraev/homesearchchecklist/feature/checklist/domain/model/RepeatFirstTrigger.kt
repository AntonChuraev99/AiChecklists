package com.antonchuraev.homesearchchecklist.feature.checklist.domain.model

import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/**
 * First fire time of [rule] at [timeOfDayMinutes]: today when that time is still ahead of [now] and
 * the rule allows today, otherwise the same time on the next day the rule allows.
 *
 * Only a WEEKLY rule with week days restricts the day; the next allowed day comes from
 * [findNextWeekday], the same search [computeNextOccurrence] runs. Every other rule allows any day:
 * today or tomorrow.
 *
 * [ReminderRepeatRule.interval] counts from the first occurrence, so it does not delay it: "every
 * 2 weeks on Monday" saved on a Friday starts on the coming Monday.
 *
 * The boundary is strict: saving a 09:00 daily repeat AT 09:00 schedules the next day — a trigger
 * equal to "now" would be handed to AlarmManager as already past and fire immediately.
 */
fun firstRepeatTriggerAt(
    rule: ReminderRepeatRule,
    timeOfDayMinutes: Int,
    now: Instant,
    timeZone: TimeZone,
    weekDays: Set<Int>? = null,
): Long {
    val today = now.toLocalDateTime(timeZone).date
    val triggerTime = LocalTime(timeOfDayMinutes / 60, timeOfDayMinutes % 60)
    fun triggerOn(date: LocalDate): Long =
        LocalDateTime(date, triggerTime).toInstant(timeZone).toEpochMilliseconds()

    val weekDays = rule.weekDays?.takeIf { rule.type == RepeatType.WEEKLY }.orEmpty()
    val todayAllowed = weekDays.isEmpty() || today.dayOfWeek.isoDayNumber in weekDays
    val todayTrigger = triggerOn(today)
    if (todayAllowed && todayTrigger > now.toEpochMilliseconds()) return todayTrigger

    val nextDate = if (weekDays.isEmpty()) {
        today.plus(1, DateTimeUnit.DAY)
    } else {
        findNextWeekday(today, weekDays, intervalWeeks = 1)
    }
    return triggerOn(nextDate)
}

package com.antonchuraev.homesearchchecklist.feature.checklist.domain.model

import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/**
 * First fire time for a repeat scheduled at [timeOfDayMinutes]: today when that time is still ahead
 * of [now], otherwise the same time tomorrow.
 *
 * The one copy of a rule that used to live in four places (checklist detail ×2, Inbox, create form).
 * The boundary is strict: saving a 09:00 daily repeat AT 09:00 schedules tomorrow — a trigger equal to
 * "now" would be handed to AlarmManager as already past and fire immediately.
 */
fun firstRepeatTriggerAt(
    timeOfDayMinutes: Int,
    now: Instant,
    timeZone: TimeZone,
): Long {
    val today = now.toLocalDateTime(timeZone).date
    val triggerTime = LocalTime(timeOfDayMinutes / 60, timeOfDayMinutes % 60)
    val todayTrigger = LocalDateTime(today, triggerTime).toInstant(timeZone).toEpochMilliseconds()
    return if (todayTrigger > now.toEpochMilliseconds()) {
        todayTrigger
    } else {
        LocalDateTime(today.plus(1, DateTimeUnit.DAY), triggerTime)
            .toInstant(timeZone)
            .toEpochMilliseconds()
    }
}

package com.antonchuraev.homesearchchecklist.feature.aichat.impl

import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ToolCall
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * "Move my reminders": from the user's current day to the next one. Local midnight to local midnight,
 * never start + 24h: on a clock-change day the day is 23 or 25 hours long.
 */
internal fun moveTodayToTomorrow(nowMillis: Long, timeZone: TimeZone): ToolCall.MoveAllReminders {
    val today = Instant.fromEpochMilliseconds(nowMillis).toLocalDateTime(timeZone).date
    val tomorrowStart = today.plus(1, DateTimeUnit.DAY).atStartOfDayIn(timeZone).toEpochMilliseconds()
    return ToolCall.MoveAllReminders(
        fromDayStartMs = today.atStartOfDayIn(timeZone).toEpochMilliseconds(),
        fromDayEndMs = tomorrowStart - 1,
        toDayStartMs = tomorrowStart,
    )
}

package com.antonchuraev.homesearchchecklist.aichat

import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * [at] moved from the day that starts at [fromDayStart] to the one that starts at [toDayStart], with the
 * same time on the clock. Plain `at + (toDayStart - fromDayStart)` is an hour off when the clocks change
 * between the two days: 09:00 would become 08:00 or 10:00.
 */
internal fun shiftReminderToDay(at: Long, fromDayStart: Long, toDayStart: Long, timeZone: TimeZone): Long {
    val movedClock = clockMillis(at, timeZone) +
        dayStartClockMillis(toDayStart, timeZone) - dayStartClockMillis(fromDayStart, timeZone)
    return Instant.fromEpochMilliseconds(movedClock)
        .toLocalDateTime(TimeZone.UTC)
        .toInstant(timeZone)
        .toEpochMilliseconds()
}

/** What the clock on the wall shows at [millis], as if it were UTC: a scale without clock changes. */
private fun clockMillis(millis: Long, timeZone: TimeZone): Long =
    Instant.fromEpochMilliseconds(millis).toLocalDateTime(timeZone).toInstant(TimeZone.UTC).toEpochMilliseconds()

/** Where the clocks change at midnight a day starts at 01:00; it still counts as 00:00 here. */
private fun dayStartClockMillis(dayStart: Long, timeZone: TimeZone): Long {
    val date = Instant.fromEpochMilliseconds(dayStart).toLocalDateTime(timeZone).date
    return if (date.atStartOfDayIn(timeZone).toEpochMilliseconds() == dayStart) {
        date.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
    } else {
        clockMillis(dayStart, timeZone)
    }
}

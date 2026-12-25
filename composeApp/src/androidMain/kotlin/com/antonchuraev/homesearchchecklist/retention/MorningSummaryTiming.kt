package com.antonchuraev.homesearchchecklist.retention

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** When the morning summary comes, in local time: 8:00 stays 8:00 over a clock change. */
internal object MorningSummaryTiming {

    /** How late today's summary may still come: an inexact alarm in Doze, a phone that was off. Later it is not morning news. */
    val Late = 2.hours

    /** A late summary comes this soon, and not at once: its own alarm may be starting the process right now. */
    val CatchUpAfter = 1.minutes

    /**
     * @param handledToday today's summary was shown, or there was nothing to show.
     * @param changedAt when the time was chosen: a time already past then starts tomorrow, not at once.
     */
    fun next(minutes: Int, now: Instant, zone: TimeZone, handledToday: Boolean, changedAt: Instant): Instant {
        val today = now.toLocalDateTime(zone).date
        val due = at(today, minutes, zone)
        return when {
            handledToday -> at(today.plus(1, DateTimeUnit.DAY), minutes, zone)
            due > now -> due
            now - due < Late && changedAt < due -> now + CatchUpAfter
            else -> at(today.plus(1, DateTimeUnit.DAY), minutes, zone)
        }
    }

    /**
     * Whether today's summary is still to come. Then our other notifications of the day wait for it: the user
     * asked for the summary, and it must not lose the day's one place to a nudge at 7:00.
     */
    fun isAhead(minutes: Int?, now: Instant, zone: TimeZone, handledToday: Boolean): Boolean =
        minutes != null && !handledToday && now < at(now.toLocalDateTime(zone).date, minutes, zone) + Late

    private fun at(date: LocalDate, minutes: Int, zone: TimeZone): Instant =
        LocalDateTime(date, LocalTime(minutes / 60, minutes % 60)).toInstant(zone)
}

/** Key of a local day ("2026-12-25") in [RetentionPrefs]. */
internal fun localDayKey(now: Instant, zone: TimeZone = TimeZone.currentSystemDefault()): String =
    now.toLocalDateTime(zone).date.toString()

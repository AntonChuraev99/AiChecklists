package com.antonchuraev.homesearchchecklist.feature.home.presentation.question

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** The day a reminder is named by. */
internal sealed interface ReminderDay {
    data object Today : ReminderDay
    data object Tomorrow : ReminderDay
    data class On(val date: LocalDate) : ReminderDay
}

internal fun reminderDay(dueAt: Long, now: Long, zone: TimeZone = TimeZone.currentSystemDefault()): ReminderDay {
    val due = Instant.fromEpochMilliseconds(dueAt).toLocalDateTime(zone).date
    return when (Instant.fromEpochMilliseconds(now).toLocalDateTime(zone).date.daysUntil(due)) {
        0 -> ReminderDay.Today
        1 -> ReminderDay.Tomorrow
        else -> ReminderDay.On(due)
    }
}

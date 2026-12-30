package com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar

import androidx.compose.runtime.Immutable
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

// The week view of the v2 Calendar page, without Compose. All day maths is on LocalDate: adding
// 24 hours instead would slip a day over a clock change.

internal const val DAYS_PER_WEEK = 7

/** The week pager covers these years; the date picker offers the same ones. */
internal val CalendarYears = 1970..2100

/** What the page always loads: a week back and a month ahead. */
private const val WINDOW_PAST_DAYS = 7
private const val WINDOW_FUTURE_DAYS = 30

/** 1 = Sunday … 7 = Saturday, as java.util.Calendar and NSCalendar count. */
internal fun dayOfWeekFromSundayBased(number: Int): DayOfWeek =
    if (number == 1) DayOfWeek.SUNDAY else DayOfWeek(number - 1)

internal fun weekStart(day: LocalDate, first: DayOfWeek): LocalDate =
    day.minus((day.dayOfWeek.isoDayNumber - first.isoDayNumber + DAYS_PER_WEEK) % DAYS_PER_WEEK, DateTimeUnit.DAY)

internal fun weekDays(start: LocalDate): List<LocalDate> = List(DAYS_PER_WEEK) { start.plus(it, DateTimeUnit.DAY) }

private fun firstWeek(first: DayOfWeek): LocalDate = weekStart(LocalDate(CalendarYears.first, 1, 1), first)

/** Position of [day]'s week in the pager. */
internal fun weekPage(day: LocalDate, first: DayOfWeek): Int =
    (firstWeek(first).daysUntil(weekStart(day, first)) / DAYS_PER_WEEK).coerceIn(0, weekPageCount(first) - 1)

internal fun weekOfPage(page: Int, first: DayOfWeek): LocalDate =
    firstWeek(first).plus(page * DAYS_PER_WEEK, DateTimeUnit.DAY)

internal fun weekPageCount(first: DayOfWeek): Int =
    firstWeek(first).daysUntil(weekStart(LocalDate(CalendarYears.last, 12, 31), first)) / DAYS_PER_WEEK + 1

/** Both ends included. */
internal data class DayRange(val from: LocalDate, val to: LocalDate) {
    fun millis(zone: TimeZone): Pair<Long, Long> =
        from.atStartOfDayIn(zone).toEpochMilliseconds() to
            to.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone).toEpochMilliseconds() - 1
}

internal fun windowRange(today: LocalDate): DayRange =
    DayRange(today.minus(WINDOW_PAST_DAYS, DateTimeUnit.DAY), today.plus(WINDOW_FUTURE_DAYS, DateTimeUnit.DAY))

/**
 * What to load on top of [window] for the week starting at [shownWeek] and its two neighbours, which
 * a swipe reveals; null while the window covers them.
 */
internal fun extraRange(window: DayRange, shownWeek: LocalDate): DayRange? {
    val shown = DayRange(
        shownWeek.minus(DAYS_PER_WEEK, DateTimeUnit.DAY),
        shownWeek.plus(2 * DAYS_PER_WEEK - 1, DateTimeUnit.DAY),
    )
    return shown.takeUnless { it.from >= window.from && it.to <= window.to }
}

/** The loaded days. [overdue] is what the user missed: one-shot, still open, due before [today]. */
@Immutable
data class CalendarDays(
    val today: LocalDate,
    val byDay: Map<LocalDate, List<TodayReminderInfo>> = emptyMap(),
    val overdue: List<TodayReminderInfo> = emptyList(),
)

internal fun calendarDays(infos: List<TodayReminderInfo>, today: LocalDate, zone: TimeZone): CalendarDays {
    val byDay = infos.distinctBy { it.calendarKey }
        .sortedWith(compareBy<TodayReminderInfo> { it.reminderAt }.thenByDescending { it.priority })
        .groupBy { Instant.fromEpochMilliseconds(it.reminderAt).toLocalDateTime(zone).date }
    val overdue = byDay.entries.filter { it.key < today }.flatMap { it.value }
        .filter { !it.isRecurring && !it.isDone }
        .sortedBy { it.reminderAt }
    return CalendarDays(today, byDay, overdue)
}

/** One entry of the calendar; a task that repeats and has a date of its own is two entries. */
internal val TodayReminderInfo.calendarKey: String
    get() = when (this) {
        is TodayReminderInfo.ItemLevel -> "item_${fillId}_${itemId}_$reminderAt"
        is TodayReminderInfo.ChecklistLevel -> "list_${checklistId}_$reminderAt"
    }

/** What the page draws for one day, top to bottom. */
internal data class DayPlan(
    /** Missed on earlier days; today only. */
    val overdue: List<TodayReminderInfo>,
    val open: List<TodayReminderInfo>,
    /** Folded under the open ones. */
    val done: List<TodayReminderInfo>,
    /** What is ahead tomorrow; today only. */
    val tomorrow: List<TodayReminderInfo>,
)

internal fun CalendarDays.planOf(day: LocalDate): DayPlan {
    val (done, open) = byDay[day].orEmpty().partition { it.isDone }
    val isToday = day == today
    return DayPlan(
        overdue = if (isToday) overdue else emptyList(),
        open = open,
        done = done,
        tomorrow = if (isToday) byDay[today.plus(1, DateTimeUnit.DAY)].orEmpty().filterNot { it.isDone } else emptyList(),
    )
}

/** The time a task captured for a later [day] gets: 09:00, the "morning" of the capture presets. */
internal fun captureTimeOn(day: LocalDate, zone: TimeZone): Long =
    LocalDateTime(day, LocalTime(CAPTURE_HOUR, 0)).toInstant(zone).toEpochMilliseconds()

private const val CAPTURE_HOUR = 9

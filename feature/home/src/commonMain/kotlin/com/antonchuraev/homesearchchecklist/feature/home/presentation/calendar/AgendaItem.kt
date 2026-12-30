package com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo

/**
 * A single item in the Calendar agenda list.
 *
 * The agenda is a flat list alternating [DateHeader] and [ReminderRow] entries,
 * produced by [CalendarViewModel.buildAgenda]. This sealed interface allows
 * LazyColumn to use a stable key per item type without boxing.
 *
 * Variants:
 * - [DateHeader] — section separator rendered as a date label row, worded by the screen in the
 *   app's language. [DateHeader.isPastDue] distinguishes the synthetic past-due group from real dates.
 * - [ReminderRow] — a tappable reminder entry backed by [TodayReminderInfo].
 */
sealed interface AgendaItem {

    /**
     * Section header separating reminders by date.
     *
     * @param epochDay A unique key derived from the date (or a negative sentinel
     *   for the synthetic "Past due" group). Used as LazyColumn item key.
     * @param isPastDue True for the synthetic past-due group header.
     */
    data class DateHeader(
        val epochDay: Long,
        val isPastDue: Boolean = false,
    ) : AgendaItem

    /**
     * A tappable reminder entry.
     *
     * @param info Domain model carrying all navigation and display data.
     */
    data class ReminderRow(
        val info: TodayReminderInfo,
    ) : AgendaItem
}

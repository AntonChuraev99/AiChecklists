package com.antonchuraev.homesearchchecklist.feature.checklist.domain.model

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.todayIn
import kotlin.time.Clock

/**
 * The weekday of a task that gets into this list without a day of its own: today in a Weekly list,
 * none elsewhere.
 *
 * A Weekly list groups its rows by day and draws a row without one nowhere, so the task would look
 * lost. Give the same value to the template item and to the fill item.
 */
fun Checklist.weekdayForNewTask(today: LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault())): Int? =
    if (viewMode == ChecklistViewMode.Weekly) today.dayOfWeek.isoDayNumber else null

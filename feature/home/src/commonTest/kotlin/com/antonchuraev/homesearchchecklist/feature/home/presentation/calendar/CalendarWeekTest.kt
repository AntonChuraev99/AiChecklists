package com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant

class CalendarWeekTest {

    private val berlin = TimeZone.of("Europe/Berlin")
    private val today = LocalDate(2026, 12, 24)

    private fun at(text: String, zone: TimeZone = berlin) = LocalDateTime.parse(text).toInstant(zone).toEpochMilliseconds()

    private fun task(id: String, at: Long, done: Boolean = false, recurring: Boolean = false, priority: Int = 0) =
        TodayReminderInfo.ItemLevel(
            checklistId = 1L, checklistName = "Home", fillId = 1L, itemId = id, itemText = id,
            reminderAt = at, isRecurring = recurring, isDone = done, priority = priority,
        )

    private fun List<TodayReminderInfo>.ids() = map { (it as TodayReminderInfo.ItemLevel).itemId }

    @Test
    fun weekStart_followsTheRegion() {
        assertEquals(LocalDate(2026, 12, 21), weekStart(today, DayOfWeek.MONDAY))
        assertEquals(LocalDate(2026, 12, 20), weekStart(today, DayOfWeek.SUNDAY))
        assertEquals(LocalDate(2026, 12, 19), weekStart(today, DayOfWeek.SATURDAY))
        assertEquals(today, weekStart(today, DayOfWeek.THURSDAY))
    }

    @Test
    fun dayOfWeek_isReadFromTheSundayBasedPlatformNumber() {
        assertEquals(DayOfWeek.SUNDAY, dayOfWeekFromSundayBased(1))
        assertEquals(DayOfWeek.MONDAY, dayOfWeekFromSundayBased(2))
        assertEquals(DayOfWeek.SATURDAY, dayOfWeekFromSundayBased(7))
    }

    @Test
    fun weekDays_crossTheMonthAndTheYear() {
        assertEquals(
            listOf(28, 29, 30, 31, 1, 2, 3),
            weekDays(weekStart(LocalDate(2027, 1, 1), DayOfWeek.MONDAY)).map { it.day },
        )
    }

    @Test
    fun weekPage_andBack_forEveryDayAndFirstDay() {
        for (first in listOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY, DayOfWeek.SATURDAY)) {
            for (offset in 0..800) {
                val day = LocalDate(2026, 1, 1).plus(offset, DateTimeUnit.DAY)
                assertEquals(weekStart(day, first), weekOfPage(weekPage(day, first), first), "$day from $first")
            }
            assertEquals(0, weekPage(LocalDate(1970, 1, 1), first))
            assertEquals(weekPageCount(first) - 1, weekPage(LocalDate(2100, 12, 31), first))
        }
    }

    @Test
    fun range_ofAShortDay_andOfALongOne() {
        // 29 Mar 2026 has 23 hours in Berlin, 25 Oct 2026 has 25.
        fun hours(day: LocalDate): Long = DayRange(day, day).millis(berlin).let { (from, to) -> (to - from + 1) / 3_600_000 }
        assertEquals(23, hours(LocalDate(2026, 3, 29)))
        assertEquals(25, hours(LocalDate(2026, 10, 25)))
        assertEquals(24, hours(today))
    }

    @Test
    fun extraRange_startsWhereTheWindowEnds() {
        val window = windowRange(today)
        assertEquals(DayRange(LocalDate(2026, 12, 17), LocalDate(2027, 1, 23)), window)
        // 28 Dec: 21 Dec … 10 Jan, all inside.
        assertNull(extraRange(window, LocalDate(2026, 12, 28)))
        // The neighbour before the current week is outside already.
        assertEquals(DayRange(LocalDate(2026, 12, 14), LocalDate(2027, 1, 3)), extraRange(window, LocalDate(2026, 12, 21)))
        assertEquals(DayRange(LocalDate(2027, 5, 31), LocalDate(2027, 6, 20)), extraRange(window, LocalDate(2027, 6, 7)))
    }

    @Test
    fun days_groupByLocalDate_onceAndInOrder() {
        val late = task("late", at("2026-12-24T23:59"))
        val early = task("early", at("2026-12-24T09:00"), done = true)
        val next = task("next", at("2026-12-25T00:00"))
        val days = calendarDays(listOf(late, next, early, late), today, berlin)

        assertEquals(listOf("early", "late"), days.byDay.getValue(today).ids())
        assertEquals(listOf("next"), days.byDay.getValue(LocalDate(2026, 12, 25)).ids())
        // The same moments are other days further west.
        assertEquals(
            setOf(today),
            calendarDays(listOf(late, next, early), today, TimeZone.of("America/New_York")).byDay.keys,
        )
    }

    @Test
    fun aStarredTaskIsFirstAtItsTime() {
        val at = at("2026-12-24T10:00")
        assertEquals(
            listOf("star", "plain"),
            calendarDays(listOf(task("plain", at), task("star", at, priority = 1)), today, berlin).byDay.getValue(today).ids(),
        )
    }

    @Test
    fun overdue_isOpenOneShotTasksOfPastDays() {
        val days = calendarDays(
            listOf(
                task("yesterday", at("2026-12-23T18:00")),
                task("older", at("2026-12-20T18:00")),
                task("done", at("2026-12-23T09:00"), done = true),
                task("repeats", at("2026-12-23T09:00"), recurring = true),
                task("this morning", at("2026-12-24T00:00")),
            ),
            today,
            berlin,
        )
        assertEquals(listOf("older", "yesterday"), days.overdue.ids())
    }

    @Test
    fun time_isShownOncePerMinute() {
        val rows = listOf(
            task("a", at("2026-12-24T20:00")),
            task("b", at("2026-12-24T20:00") + 30_000),
            task("c", at("2026-12-24T20:01")),
        )
        assertEquals(listOf(true, false, true), rows.indices.map { timeShownAt(rows, it) })
    }

    @Test
    fun captureTime_isNineLocal_alsoOnTheDayOfAClockChange() {
        assertEquals(at("2026-03-29T09:00"), captureTimeOn(LocalDate(2026, 3, 29), berlin))
    }
}

package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Home desk headline + Today hero derivation (DESIGN_SPEC §1.4, §3.1).
 *
 * Clock and zone are both pinned (UTC, 2026-08-13), for the reason InboxSectionsTest gives.
 *
 * Run:
 *   ./gradlew :feature:home:testAndroidHostTest --tests "com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTodaySummaryTest"
 */
class DeskTodaySummaryTest {

    // ── Headline: the four cases ─────────────────────────────────────────────

    @Test
    fun zeroItems_isNothingPlanned_withZeroCounts() {
        val s = summary(today = emptyList(), tomorrow = emptyList(), now = at(10, 0))

        assertEquals(DeskHeadline.NothingPlanned, s.headline)
        assertEquals(DeskHeroDay.Today, s.heroDay)
        assertEquals(0, s.done)
        assertEquals(0, s.total)
        assertEquals(emptyList(), s.rows)
        assertEquals(0, s.overflowCount)
    }

    @Test
    fun oneLeft_isItemsLeftOne() {
        val s = summary(today = listOf(task("a", at(15, 0))), now = at(10, 0))

        assertEquals(DeskHeadline.ItemsLeft(1), s.headline)
    }

    @Test
    fun manyLeft_countsOnlyUndone_andTotalCountsBoth() {
        val today = listOf(
            task("a", at(9, 0), checked = true),
            task("b", at(11, 0)),
            task("c", at(13, 0)),
            task("d", at(16, 0), checked = true),
            task("e", at(20, 0)),
        )

        val s = summary(today = today, now = at(10, 0))

        assertEquals(DeskHeadline.ItemsLeft(3), s.headline)
        assertEquals(2, s.done, "\"2 of 5 done\"")
        assertEquals(5, s.total)
        assertEquals(listOf("b", "c", "e"), s.rows.texts(), "done items are never rows")
    }

    @Test
    fun allDone_beforeEvening_isAllDone_heroStaysToday() {
        val today = listOf(task("a", at(9, 0), checked = true), task("b", at(11, 0), checked = true))

        val s = summary(today = today, tomorrow = listOf(task("t", tomorrowAt(9, 0))), now = at(17, 0))

        assertEquals(DeskHeadline.AllDone, s.headline)
        assertEquals(DeskHeroDay.Today, s.heroDay)
        assertEquals(2, s.done)
        assertEquals(2, s.total)
        assertEquals(emptyList(), s.rows)
    }

    // ── Evening boundary: 18:00 is evening ───────────────────────────────────

    @Test
    fun at1759_todayClear_isNotEvening_staysAllDone() {
        val s = eveningCase(now = at(17, 59))

        assertEquals(DeskHeadline.AllDone, s.headline)
        assertEquals(DeskHeroDay.Today, s.heroDay)
    }

    /** 18:00:00 already reads "6 PM" on the clock, so it falls on the evening side. */
    @Test
    fun at1800_todayClear_isEvening_switchesToTomorrow() {
        val s = eveningCase(now = at(18, 0))

        assertEquals(DeskHeadline.Tomorrow(1), s.headline)
        assertEquals(DeskHeroDay.Tomorrow, s.heroDay)
        assertEquals(listOf("t"), s.rows.texts(), "the hero lists TOMORROW's pending rows")
        assertEquals(1, s.done, "counts stay today's: \"1 of 1 done\" under \"Today is clear\"")
        assertEquals(1, s.total)
    }

    @Test
    fun at1801_todayClear_isEvening_switchesToTomorrow() {
        val s = eveningCase(now = at(18, 1))

        assertEquals(DeskHeadline.Tomorrow(1), s.headline)
        assertEquals(DeskHeroDay.Tomorrow, s.heroDay)
    }

    @Test
    fun evening_withItemsLeftToday_staysOnToday() {
        val s = summary(
            today = listOf(task("a", at(19, 0))),
            tomorrow = listOf(task("t", tomorrowAt(9, 0))),
            now = at(18, 30),
        )

        assertEquals(DeskHeadline.ItemsLeft(1), s.headline)
        assertEquals(DeskHeroDay.Today, s.heroDay)
    }

    @Test
    fun evening_nothingTomorrow_fallsThroughToAllDone() {
        val s = summary(
            today = listOf(task("a", at(9, 0), checked = true)),
            tomorrow = listOf(task("t", tomorrowAt(9, 0), checked = true)),
            now = at(21, 0),
        )

        assertEquals(DeskHeadline.AllDone, s.headline, "no \"0 things tomorrow\"")
        assertEquals(DeskHeroDay.Today, s.heroDay)
    }

    @Test
    fun evening_nothingToday_manyTomorrow_isTomorrowCount() {
        val s = summary(
            today = emptyList(),
            tomorrow = listOf(task("t1", tomorrowAt(9, 0)), task("t2", tomorrowAt(10, 0))),
            now = at(20, 0),
        )

        assertEquals(DeskHeadline.Tomorrow(2), s.headline)
        assertEquals(0, s.total)
    }

    @Test
    fun beforeEvening_nothingToday_isNothingPlanned_evenWithTomorrow() {
        val s = summary(today = emptyList(), tomorrow = listOf(task("t", tomorrowAt(9, 0))), now = at(12, 0))

        assertEquals(DeskHeadline.NothingPlanned, s.headline)
    }

    // ── Rows: order and overflow ─────────────────────────────────────────────

    @Test
    fun rows_timedAscending_untimedLast_tiesKeepInputOrder() {
        val today = listOf(
            task("untimed-1", null),
            task("t15", at(15, 0)),
            task("t09", at(9, 0)),
            task("untimed-2", null),
            task("t15-second", at(15, 0)),
        )

        val s = summary(today = today, now = at(8, 0), visibleRows = 10)

        assertEquals(listOf("t09", "t15", "t15-second", "untimed-1", "untimed-2"), s.rows.texts())
        assertEquals(0, s.overflowCount)
    }

    @Test
    fun rows_overflow_exactFit_hasNoOverflowRow() {
        val today = (0 until 3).map { task("t$it", at(9 + it, 0)) }

        val s = summary(today = today, now = at(8, 0), visibleRows = 3)

        assertEquals(3, s.rows.size)
        assertEquals(0, s.overflowCount)
    }

    @Test
    fun rows_bigCount_shows3_and126More() {
        val today = (0 until 129).map { task("t$it", at(9, 0) + it * 1_000L) }

        val s = summary(today = today, now = at(8, 0), visibleRows = 3)

        assertEquals(DeskHeadline.ItemsLeft(129), s.headline)
        assertEquals(listOf("t0", "t1", "t2"), s.rows.texts())
        assertEquals(126, s.overflowCount, "\"126 more today\"")
    }

    @Test
    fun rows_negativeVisibleRows_isZeroRows_allOverflow() {
        val s = summary(today = listOf(task("a", at(9, 0))), now = at(8, 0), visibleRows = -1)

        assertEquals(emptyList(), s.rows)
        assertEquals(1, s.overflowCount)
    }

    // ── Buckets: the Inbox's notion of "due today" ───────────────────────────

    @Test
    fun buckets_fileByLocalDay_passedTodayStaysToday_earlierDaysAndUndatedOut() {
        val passedToday = task("passed-today", at(0, 30))
        val laterToday = task("later-today", at(23, 59))
        val tomorrow = task("tomorrow", tomorrowAt(0, 0))
        val yesterday = task("yesterday", at(9, 0) - DAY)
        val dayAfter = task("day-after", tomorrowAt(9, 0) + DAY)
        val undated = task("undated", null)

        val b = deskDayBuckets(
            tasks = listOf(passedToday, laterToday, tomorrow, yesterday, dayAfter, undated),
            nowMillis = at(12, 0),
            timeZone = ZONE,
        )

        assertEquals(listOf("passed-today", "later-today"), b.today.texts())
        assertEquals(listOf("tomorrow"), b.tomorrow.texts())
    }

    /** A repeat is filed under its NEXT occurrence, not its stale one-shot stamp — as on the Inbox. */
    @Test
    fun buckets_repeatUsesNextOccurrence() {
        val repeat = DeskTask(
            item = ChecklistFillItem(text = "repeat", checked = false)
                .withReminderAt(at(9, 0) - DAY)
                .withRepeatRule(
                    rule = ReminderRepeatRule(type = RepeatType.DAILY),
                    timeOfDayMinutes = 9 * 60,
                    nextAt = tomorrowAt(9, 0),
                ),
            checklistId = 1L,
            listTitle = "List",
        )

        val b = deskDayBuckets(listOf(repeat), nowMillis = at(12, 0), timeZone = ZONE)

        assertEquals(emptyList(), b.today)
        assertEquals(listOf("repeat"), b.tomorrow.texts())
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private fun eveningCase(now: Long) = summary(
        today = listOf(task("a", at(9, 0), checked = true)),
        tomorrow = listOf(task("t", tomorrowAt(9, 0))),
        now = now,
    )

    private fun summary(
        today: List<DeskTask>,
        tomorrow: List<DeskTask> = emptyList(),
        now: Long,
        visibleRows: Int = 5,
    ) = deskTodaySummary(
        today = today,
        tomorrow = tomorrow,
        nowMillis = now,
        timeZone = ZONE,
        visibleRows = visibleRows,
    )

    private fun task(text: String, dueAt: Long?, checked: Boolean = false): DeskTask {
        val base = ChecklistFillItem(text = text, checked = checked)
        return DeskTask(
            item = if (dueAt != null) base.withReminderAt(dueAt) else base,
            checklistId = 1L,
            listTitle = "List",
        )
    }

    private fun List<DeskTask>.texts() = map { it.item.text }

    private companion object {
        val ZONE = TimeZone.of("UTC")
        const val DAY = 24L * 60L * 60L * 1000L

        fun at(hour: Int, minute: Int): Long =
            LocalDateTime(2026, 8, 13, hour, minute).toInstant(ZONE).toEpochMilliseconds()

        fun tomorrowAt(hour: Int, minute: Int): Long =
            LocalDateTime(2026, 8, 14, hour, minute).toInstant(ZONE).toEpochMilliseconds()
    }
}

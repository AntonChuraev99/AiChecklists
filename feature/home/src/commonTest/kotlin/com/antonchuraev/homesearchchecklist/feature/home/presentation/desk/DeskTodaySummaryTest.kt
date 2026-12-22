package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Home desk headline + Today hero derivation (FEATURE_SPEC §4.1, owner decisions 2, 3, 5).
 *
 * Step 0 pinned an 18:00 evening and counted "done" from checked items that still carried a due date
 * (the app never produces those: a tick clears the reminder). Owner decisions 2026-11-29 changed the
 * contract — evening at 20:00, overdue inside Today, "done" = `completedAt` today — so those cases are
 * rewritten here to the new rules, not weakened; the step-4 report lists each one.
 *
 * Clock and zone are pinned (UTC, 2026-08-13).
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

    /** Rewritten (decision 5): "done" comes from the completed stream, not from dated checked rows. */
    @Test
    fun manyLeft_countsOnlyUndone_doneFromCompletedToday_totalIsDonePlusPending() {
        val today = listOf(task("b", at(11, 0)), task("c", at(13, 0)), task("e", at(20, 0)))
        val completed = listOf(doneTask("a", completedAt = at(9, 0)), doneTask("d", completedAt = at(9, 30)))

        val s = summary(today = today, completed = completed, now = at(10, 0))

        assertEquals(DeskHeadline.ItemsLeft(3), s.headline)
        assertEquals(2, s.done, "\"2 of 5 done\"")
        assertEquals(5, s.total)
        assertEquals(listOf("b", "c", "e"), s.rows.texts(), "done items are never rows")
    }

    /** Rewritten (decisions 2, 5): 19:00 is still day under the 20:00 rule; done from completedAt. */
    @Test
    fun allDone_beforeEvening_isAllDone_heroStaysToday() {
        val completed = listOf(doneTask("a", at(9, 0)), doneTask("b", at(11, 0)))

        val s = summary(today = emptyList(), tomorrow = listOf(task("t", tomorrowAt(9, 0))), completed = completed, now = at(19, 0))

        assertEquals(DeskHeadline.AllDone, s.headline)
        assertEquals(DeskHeroDay.Today, s.heroDay)
        assertEquals(2, s.done)
        assertEquals(2, s.total)
        assertEquals(emptyList(), s.rows)
    }

    // ── Evening boundary: 20:00 is evening (decision 2) ──────────────────────

    /** Rewritten from 17:59 (Step 0's 18:00 rule) to 19:59 under the 20:00 rule. */
    @Test
    fun at1959_todayClear_isNotEvening_staysAllDone() {
        val s = eveningCase(now = at(19, 59))

        assertEquals(DeskHeadline.AllDone, s.headline)
        assertEquals(DeskHeroDay.Today, s.heroDay)
    }

    /** Rewritten from 18:00: 20:00:00 already reads "8 PM", so it falls on the evening side. */
    @Test
    fun at2000_todayClear_isEvening_switchesToTomorrow() {
        val s = eveningCase(now = at(20, 0))

        assertEquals(DeskHeadline.Tomorrow(1), s.headline)
        assertEquals(DeskHeroDay.Tomorrow, s.heroDay)
        assertEquals(listOf("t"), s.rows.texts(), "the hero lists TOMORROW's pending rows")
        assertEquals(1, s.done, "counts stay today's: \"1 of 1 done\" under \"Today is clear\"")
        assertEquals(1, s.total)
    }

    /** Rewritten from 18:01. */
    @Test
    fun at2001_todayClear_isEvening_switchesToTomorrow() {
        val s = eveningCase(now = at(20, 1))

        assertEquals(DeskHeadline.Tomorrow(1), s.headline)
        assertEquals(DeskHeroDay.Tomorrow, s.heroDay)
    }

    /** Rewritten from 18:30 to 20:30 — the same case on the evening side of the new boundary. */
    @Test
    fun evening_withItemsLeftToday_staysOnToday() {
        val s = summary(
            today = listOf(task("a", at(21, 0))),
            tomorrow = listOf(task("t", tomorrowAt(9, 0))),
            now = at(20, 30),
        )

        assertEquals(DeskHeadline.ItemsLeft(1), s.headline)
        assertEquals(DeskHeroDay.Today, s.heroDay)
    }

    /** Rewritten (decision 5): today's tick comes from the completed stream; tomorrow's only item is done. */
    @Test
    fun evening_nothingTomorrow_fallsThroughToAllDone() {
        val s = summary(
            today = emptyList(),
            tomorrow = listOf(task("t", tomorrowAt(9, 0), checked = true)),
            completed = listOf(doneTask("a", at(9, 0))),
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

    // ── Overdue in Today (decision 3) ────────────────────────────────────────

    @Test
    fun overdue_leadsRows_oldestFirst_outsideDoneTotal_insideHeadline() {
        val overdue = listOf(task("y", at(9, 0) - DAY), task("old", at(9, 0) - 3 * DAY))
        val today = listOf(task("t", at(15, 0)))

        val s = summary(today = today, overdue = overdue, completed = emptyList(), now = at(10, 0), visibleRows = 5)

        assertEquals(DeskHeadline.ItemsLeft(3), s.headline, "overdue counts as left today")
        assertEquals(listOf("old", "y", "t"), s.rows.texts())
        assertEquals(2, s.overdueRowCount)
        assertEquals(2, s.overdueCount)
        assertEquals(0, s.done)
        assertEquals(1, s.total, "undone overdue stays out of done/total")
    }

    @Test
    fun overdue_blocksTheEveningSwitch() {
        val s = summary(
            today = emptyList(),
            tomorrow = listOf(task("t", tomorrowAt(9, 0))),
            overdue = listOf(task("y", at(9, 0) - DAY)),
            now = at(21, 0),
        )

        assertEquals(DeskHeadline.ItemsLeft(1), s.headline)
        assertEquals(DeskHeroDay.Today, s.heroDay)
        assertEquals(listOf("y"), s.rows.texts())
    }

    /** §4.1 example: 2 overdue, 0 due today, both ticked today → done 2, total 2, AllDone. */
    @Test
    fun overdueTickedToday_countsAsDone_byCompletedAt() {
        val s = summary(
            today = emptyList(),
            completed = listOf(doneTask("y1", at(8, 0)), doneTask("y2", at(9, 0))),
            now = at(10, 0),
        )

        assertEquals(DeskHeadline.AllDone, s.headline)
        assertEquals(2, s.done)
        assertEquals(2, s.total)
    }

    /** §4.1 example: 3 overdue + 1 today, capacity 2 → the 2 oldest overdue, overflow 2. */
    @Test
    fun overflowInvariant_rowsPlusOverflowEqualsOverduePlusHeroDayPending() {
        val overdue = listOf(task("o1", at(9, 0) - 1 * DAY), task("o2", at(9, 0) - 2 * DAY), task("o3", at(9, 0) - 3 * DAY))
        val today = listOf(task("t", at(15, 0)))

        val s = summary(today = today, overdue = overdue, now = at(10, 0), visibleRows = 2)

        assertEquals(listOf("o3", "o2"), s.rows.texts())
        assertEquals(2, s.overflowCount)
        assertEquals(overdue.size + today.size, s.rows.size + s.overflowCount)
        assertEquals(3, s.overdueCount, "the header's \"N overdue\" counts every overdue item, not only rows")
    }

    /**
     * Emulator pass 2026-11-29: an item the Next-reminder tile shows is already on Home, so "N more
     * today" (which opens the Inbox to find more) must not count it. It still counts in the headline.
     */
    @Test
    fun itemOwnedByNextReminder_isSkippedAsRow_andNotCountedInOverflow() {
        val dentist = task("dentist", at(10, 30))
        val today = listOf(dentist, task("a", at(12, 0)), task("b", at(13, 0)), task("c", at(14, 0)))

        val s = summary(today = today, now = at(10, 0), visibleRows = 2, owned = dentist.key)

        assertEquals(listOf("a", "b"), s.rows.texts())
        assertEquals(1, s.overflowCount, "only c is off Home: \"1 more today\"")
        assertEquals(DeskHeadline.ItemsLeft(4), s.headline, "still in the headline")
    }

    @Test
    fun ownedItemThatWasTheOnlyCandidate_leavesNoOverflowRow() {
        val dentist = task("dentist", at(10, 30))

        val s = summary(today = listOf(dentist), now = at(10, 0), visibleRows = 2, owned = dentist.key)

        assertEquals(0, s.overflowCount, "no \"1 more today\" pointing at an item already on Home")
    }

    @Test
    fun moreTomorrow_countsTomorrowsItemsOnly() {
        val tomorrow = (0 until 4).map { task("t$it", tomorrowAt(9 + it, 0)) }

        val s = summary(today = emptyList(), tomorrow = tomorrow, now = at(21, 0), visibleRows = 2)

        assertEquals(DeskHeroDay.Tomorrow, s.heroDay)
        assertEquals(2, s.overflowCount, "\"2 more tomorrow\"")
    }

    // ── Recently done (decision 1) ───────────────────────────────────────────

    @Test
    fun recentlyDone_within59Minutes_shown_61Minutes_not() {
        val now = at(12, 0)
        val fresh = summary(today = emptyList(), completed = listOf(doneTask("x", now - 59 * MINUTE)), now = now)
        val stale = summary(today = emptyList(), completed = listOf(doneTask("x", now - 61 * MINUTE)), now = now)

        assertEquals("x", fresh.recentlyDone?.item?.text)
        assertNull(stale.recentlyDone)
        assertEquals(1, stale.done, "expiry from the row never changes the count")
    }

    @Test
    fun recentlyDone_neverDisplacesAPendingRow() {
        val now = at(12, 0)
        val s = summary(
            today = listOf(task("a", at(13, 0)), task("b", at(14, 0))),
            completed = listOf(doneTask("x", now - MINUTE)),
            now = now,
            visibleRows = 2,
        )

        assertNull(s.recentlyDone)
        assertEquals(listOf("a", "b"), s.rows.texts())
    }

    // ── Legacy caller (the launcher widget has no completed stream) ──────────

    @Test
    fun noCompletedStream_countsCheckedTodayItems_asBefore() {
        val today = listOf(task("a", at(9, 0), checked = true), task("b", at(11, 0)))

        val s = summary(today = today, completed = null, now = at(10, 0))

        assertEquals(1, s.done)
        assertEquals(2, s.total)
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

    /** Extended (decision 3): the pending item due yesterday is now in `overdue`, not dropped. */
    @Test
    fun buckets_fileByLocalDay_passedTodayStaysToday_earlierDaysOverdue_undatedOut() {
        val passedToday = task("passed-today", at(0, 30))
        val laterToday = task("later-today", at(23, 59))
        val tomorrow = task("tomorrow", tomorrowAt(0, 0))
        val yesterday = task("yesterday", at(9, 0) - DAY)
        val yesterdayDone = task("yesterday-done", at(9, 0) - DAY, checked = true)
        val dayAfter = task("day-after", tomorrowAt(9, 0) + DAY)
        val undated = task("undated", null)

        val b = deskDayBuckets(
            tasks = listOf(passedToday, laterToday, tomorrow, yesterday, yesterdayDone, dayAfter, undated),
            nowMillis = at(12, 0),
            timeZone = ZONE,
        )

        assertEquals(listOf("passed-today", "later-today"), b.today.texts())
        assertEquals(listOf("tomorrow"), b.tomorrow.texts())
        assertEquals(listOf("yesterday"), b.overdue.texts(), "a checked item is never overdue")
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
        assertEquals(emptyList(), b.overdue)
    }

    /** "Done today" = completedAt today in ANY fill; legacy (null) excluded; a future stamp reads as now. */
    @Test
    fun completedOnDay_includesAnyFill_excludesLegacy_clampsFuture() {
        val now = at(12, 0)
        val tasks = listOf(
            doneTask("today-default", at(9, 0), fillId = 1L),
            doneTask("today-extra-fill", at(10, 0), fillId = 99L),
            doneTask("yesterday", at(9, 0) - DAY),
            doneTask("future", now + 2 * DAY),
            DeskTask(ChecklistFillItem(text = "legacy", checked = true), checklistId = 1L, listTitle = "L"),
        )

        val done = completedOnDay(tasks, now, ZONE)

        assertEquals(listOf("today-default", "today-extra-fill", "future"), done.texts())
    }

    // ── R6 day arc: dayMarks + leftCount ─────────────────────────────────────

    @Test
    fun dayMarks_doneOpenOverdue_sortedByTime_ownedItemKept_leftCountIsTheHeadlineNumber() {
        val owned = task("owned", at(15, 0))
        val s = summary(
            today = listOf(task("later", at(18, 0)), owned, task("untimed", null)),
            overdue = listOf(task("old", at(9, 0) - DAY)),
            completed = listOf(doneTask("a", at(9, 0)), doneTask("b", at(11, 0))),
            now = at(12, 0),
            owned = owned.key,
        )

        assertEquals(
            listOf(
                DeskDayMark(at(9, 0) - DAY, DeskMarkState.Overdue),
                DeskDayMark(at(9, 0), DeskMarkState.Done),
                DeskDayMark(at(11, 0), DeskMarkState.Done),
                DeskDayMark(at(15, 0), DeskMarkState.Open),
                DeskDayMark(at(18, 0), DeskMarkState.Open),
                DeskDayMark(null, DeskMarkState.Open),
            ),
            s.dayMarks,
            "the owned reminder item is still a mark; untimed last",
        )
        assertEquals(4, s.leftCount, "overdue 1 + pending 3")
        assertEquals((s.headline as DeskHeadline.ItemsLeft).count, s.leftCount)
        assertEquals(listOf("old", "later"), s.rows.texts().take(2), "the owned item is still not a row")
    }

    @Test
    fun dayMarks_doneStampAheadOfNow_clampedToNow_dayBoundaryExcludesYesterdaysDone() {
        val s = summary(
            today = emptyList(),
            completed = listOf(doneTask("future", at(12, 0) + 3 * DAY), doneTask("midnight", at(0, 0))),
            now = at(12, 0),
        )

        assertEquals(listOf(DeskDayMark(at(0, 0), DeskMarkState.Done), DeskDayMark(at(12, 0), DeskMarkState.Done)), s.dayMarks)
        assertEquals(0, s.leftCount, "all done")
    }

    @Test
    fun tomorrowMarks_everyPendingOne_byTime_whicheverDayTheHeroShows() {
        val tomorrow = listOf(task("t2", tomorrowAt(14, 0)), task("t1", tomorrowAt(9, 0)))
        val expected = listOf(DeskDayMark(tomorrowAt(9, 0), DeskMarkState.Open), DeskDayMark(tomorrowAt(14, 0), DeskMarkState.Open))

        assertEquals(expected, summary(today = listOf(task("a", at(23, 0))), tomorrow = tomorrow, now = at(22, 30)).tomorrowMarks)
        assertEquals(expected, summary(today = emptyList(), tomorrow = tomorrow, now = at(21, 0)).tomorrowMarks)
    }

    @Test
    fun dayMarks_tomorrowHero_isTomorrowsPendingOnly_leftCountIsTomorrowCount() {
        val s = summary(
            today = emptyList(),
            tomorrow = listOf(task("t2", tomorrowAt(14, 0)), task("t1", tomorrowAt(9, 0))),
            completed = listOf(doneTask("a", at(9, 0))),
            now = at(21, 0),
        )

        assertEquals(DeskHeroDay.Tomorrow, s.heroDay)
        assertEquals(listOf(DeskDayMark(tomorrowAt(9, 0), DeskMarkState.Open), DeskDayMark(tomorrowAt(14, 0), DeskMarkState.Open)), s.dayMarks)
        assertEquals(2, s.leftCount)
    }

    @Test
    fun dayMarks_empty_andCapped() {
        assertEquals(emptyList(), summary(today = emptyList(), now = at(10, 0)).dayMarks)
        assertEquals(0, summary(today = emptyList(), now = at(10, 0)).leftCount)

        val many = (0 until DESK_DAY_MARKS_CAP + 5).map { task("t$it", at(11, 0) + it * MINUTE) }
        val s = summary(today = many, now = at(10, 0))

        assertEquals(DESK_DAY_MARKS_CAP, s.dayMarks.size)
        assertEquals(DESK_DAY_MARKS_CAP + 5, s.leftCount, "the cap trims dots, never the number")
    }

    /** 24 things ticked by 11:00 must not push the day's open and overdue rings off the arc. */
    @Test
    fun dayMarks_overTheCap_dropsTheEarliestDone_neverOpenOrOverdue() {
        val doneAt = (0 until DESK_DAY_MARKS_CAP).map { at(10, 0) + it * MINUTE }
        val s = summary(
            today = listOf(task("later", at(18, 0)), task("next", at(14, 0))),
            overdue = listOf(task("old", at(9, 0) - DAY)),
            completed = doneAt.mapIndexed { i, millis -> doneTask("d$i", millis) },
            now = at(11, 0),
        )

        assertEquals(
            listOf(DeskDayMark(at(9, 0) - DAY, DeskMarkState.Overdue)) +
                doneAt.drop(3).map { DeskDayMark(it, DeskMarkState.Done) } +
                listOf(DeskDayMark(at(14, 0), DeskMarkState.Open), DeskDayMark(at(18, 0), DeskMarkState.Open)),
            s.dayMarks,
            "the latest done ones fill what the open ones leave, in time order",
        )
        assertEquals(DESK_DAY_MARKS_CAP, s.dayMarks.size)
    }

    /** An abandoned list: a pile of overdue items must not push today's own rings off the arc. */
    @Test
    fun dayMarks_overTheCap_overdueGivesWayToToday() {
        val s = summary(
            today = listOf(task("next", at(14, 0))),
            overdue = (1..DESK_DAY_MARKS_CAP).map { task("old$it", at(9, 0) - it * DAY) },
            now = at(11, 0),
        )

        assertEquals(DeskDayMark(at(14, 0), DeskMarkState.Open), s.dayMarks.last())
        assertEquals(DESK_DAY_MARKS_CAP, s.dayMarks.size)
    }

    @Test
    fun dayMarks_widgetCaller_withoutCompletedStream_usesCheckedTodayItems() {
        val s = summary(today = listOf(task("x", at(8, 0), checked = true), task("y", at(15, 0))), completed = null, now = at(12, 0))

        assertEquals(listOf(DeskDayMark(at(8, 0), DeskMarkState.Done), DeskDayMark(at(15, 0), DeskMarkState.Open)), s.dayMarks)
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private fun eveningCase(now: Long) = summary(
        today = emptyList(),
        tomorrow = listOf(task("t", tomorrowAt(9, 0))),
        completed = listOf(doneTask("a", at(9, 0))),
        now = now,
    )

    private fun summary(
        today: List<DeskTask>,
        tomorrow: List<DeskTask> = emptyList(),
        overdue: List<DeskTask> = emptyList(),
        completed: List<DeskTask>? = emptyList(),
        now: Long,
        visibleRows: Int = 5,
        owned: DeskTaskKey? = null,
    ) = deskTodaySummary(
        today = today,
        tomorrow = tomorrow,
        nowMillis = now,
        timeZone = ZONE,
        visibleRows = visibleRows,
        overdue = overdue,
        completedToday = completed,
        ownedByReminder = owned,
    )

    private fun task(text: String, dueAt: Long?, checked: Boolean = false): DeskTask {
        val base = ChecklistFillItem(text = text, checked = checked)
        return DeskTask(
            item = if (dueAt != null) base.withReminderAt(dueAt) else base,
            checklistId = 1L,
            listTitle = "List",
            fillId = 1L,
        )
    }

    private fun doneTask(text: String, completedAt: Long, fillId: Long = 1L) = DeskTask(
        item = ChecklistFillItem(text = text, checked = false).withChecked(true, completedAt),
        checklistId = 1L,
        listTitle = "List",
        fillId = fillId,
    )

    private fun List<DeskTask>.texts() = map { it.item.text }

    private companion object {
        val ZONE = TimeZone.of("UTC")
        const val DAY = 24L * 60L * 60L * 1000L
        const val MINUTE = 60L * 1000L

        fun at(hour: Int, minute: Int): Long =
            LocalDateTime(2026, 8, 13, hour, minute).toInstant(ZONE).toEpochMilliseconds()

        fun tomorrowAt(hour: Int, minute: Int): Long =
            LocalDateTime(2026, 8, 14, hour, minute).toInstant(ZONE).toEpochMilliseconds()
    }
}

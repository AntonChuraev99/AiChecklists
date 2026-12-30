package com.antonchuraev.homesearchchecklist.feature.home.presentation.nexttask

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxTask
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiColors
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType

class NextTaskTest {

    private val zone = TimeZone.of("Europe/Moscow")
    private val now = at(16, 20)

    private fun at(hour: Int, minute: Int, day: Int = 23): Long =
        LocalDateTime(2026, 12, day, hour, minute).toInstant(zone).toEpochMilliseconds()

    private fun task(id: String, dueAt: Long?, checked: Boolean = false) =
        InboxTask(ChecklistFillItem(text = id, checked = checked).withReminderAt(dueAt))

    private fun next(vararg tasks: InboxTask, nowMillis: Long = now): String? =
        splitNextTask(tasks.toList(), nowMillis, zone).next?.item?.text

    @Test
    fun nearestTaskOfToday_wins_whateverTheListOrder() {
        assertEquals("near", next(task("late", at(21, 0)), task("near", at(17, 0)), task("tomorrow", at(9, 0, day = 24))))
    }

    @Test
    fun cardColour_isTheChosenOne_elseTheAutomatic_andTheInboxKeepsItsOwn() {
        assertEquals(GistiColors.projectSolid(1L, 4), nextTaskColor(1L, isInbox = false, colorIndex = 4))
        assertEquals(GistiColors.projectSolid(1L), nextTaskColor(1L, isInbox = false, colorIndex = null))
        assertEquals(GistiColors.inboxSolid, nextTaskColor(1L, isInbox = true, colorIndex = 4))
    }

    @Test
    fun overdueByExactlyAnHour_isStillNext_aMinuteMoreIsNot() {
        assertEquals("edge", next(task("edge", at(15, 20)), task("later", at(17, 0))))
        assertEquals("later", next(task("old", at(15, 19)), task("later", at(17, 0))))
    }

    @Test
    fun midnight_splitsTheDays_onBothSides() {
        val justAfterMidnight = at(0, 10, day = 24)
        assertNull(next(task("yesterday", at(23, 50)), nowMillis = justAfterMidnight))
        assertEquals("today", next(task("today", at(0, 0, day = 24)), nowMillis = justAfterMidnight))
        assertNull(next(task("tomorrow", at(0, 0, day = 24)), nowMillis = at(23, 50)))
    }

    @Test
    fun doneAndUndated_areNeverNext() {
        assertNull(next(task("done", at(17, 0), checked = true), task("undated", null)))
    }

    @Test
    fun recurringTask_isTakenByItsNextOccurrence() {
        val item = ChecklistFillItem(text = "repeat", checked = false)
            .withRepeatRule(ReminderRepeatRule(RepeatType.DAILY), timeOfDayMinutes = 18 * 60, nextAt = at(18, 0))
        assertEquals("repeat", next(InboxTask(item)))
        assertNull(next(InboxTask(item.withRepeatAdvanced(nextAt = null, newCount = 1))))
    }

    @Test
    fun candidateWithoutADue_likeAListLevelReminder_isSkipped() {
        val picked = pickNextTask(listOf("list" to null, "item" to at(18, 0)), now, zone) { it.second }
        assertEquals("item", picked?.first)
    }

    @Test
    fun theCardTask_leavesTheSections_andTheRestKeepsItsOrder() {
        val tasks = listOf(task("a", null), task("next", at(17, 0)), task("b", at(20, 0)))
        assertEquals(listOf("a", "b"), splitNextTask(tasks, now, zone).rest.map { it.item.text })
    }

    @Test
    fun withoutACard_theSectionsGetTheWholeList() {
        val tasks = listOf(task("a", null), task("b", at(9, 0, day = 25)))
        assertEquals(NextTaskSplit(next = null, rest = tasks), splitNextTask(tasks, now, zone))
    }

    @Test
    fun oneHourLater_countsFromTheTaskTime_orFromNowWhenItIsLate() {
        assertEquals(at(18, 0), oneHourLater(at(17, 0), now))
        assertEquals(at(17, 20), oneHourLater(at(15, 40), now))
    }

    @Test
    fun theButtonOfTheCard_namesTheTimeTheTaskMovesTo() {
        // In the device's zone: the label is for the person, not for a test zone.
        fun local(hour: Int, minute: Int) = LocalDateTime(2026, 12, 23, hour, minute).toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
        val now = local(8, 0)
        assertEquals("09:40", nextTaskLaterTime(local(8, 40), now))
        // Late: an hour from now, not from its own time.
        assertEquals("09:00", nextTaskLaterTime(local(7, 20), now))
        assertEquals("00:30", nextTaskLaterTime(local(23, 30), now))
    }

    @Test
    fun oneHourLater_crossesMidnight_andTheTaskIsNoLongerTodays() {
        val moved = oneHourLater(at(23, 30), at(23, 10))
        assertEquals(at(0, 30, day = 24), moved)
        assertNull(next(task("moved", moved), nowMillis = at(23, 10)))
    }

    @Test
    fun todayPreset_neverSlidesIntoTomorrow() {
        assertEquals(at(23, 59), keepWithinToday(at(0, 10, day = 24), at(23, 10), zone))
        assertEquals(at(23, 59), keepWithinToday(at(0, 0, day = 24), at(23, 0), zone))
        assertEquals(at(18, 0), keepWithinToday(at(18, 0), now, zone))
        // The last minute of the day: 23:59 is already gone, a time in the past would never ring.
        assertEquals(at(0, 59, day = 24), keepWithinToday(at(0, 59, day = 24), at(23, 59), zone))
    }

    @Test
    fun relativeTime_roundsUpAhead_andDownWhenPassed() {
        assertEquals(RelativeDue.InMinutes(40), relativeDue(at(17, 0), now))
        assertEquals(RelativeDue.InMinutes(1), relativeDue(now + 1, now))
        assertEquals(RelativeDue.Now, relativeDue(now, now))
        assertEquals(RelativeDue.Now, relativeDue(now - 59_000, now))
        assertEquals(RelativeDue.MinutesAgo(20), relativeDue(at(16, 0), now))
        assertEquals(RelativeDue.InHours(1), relativeDue(at(17, 20), now))
        assertEquals(RelativeDue.InHours(5), relativeDue(at(21, 0), now))
    }

    @Test
    fun relativeTime_hoursAreTheNearestWholeNumber_andNeverZeroOrSixtyMinutes() {
        val minute = 60_000L
        assertEquals(RelativeDue.InMinutes(59), relativeDue(now + 59 * minute, now))
        assertEquals(RelativeDue.InHours(1), relativeDue(now + 59 * minute + 1, now))
        assertEquals(RelativeDue.InHours(1), relativeDue(now + 89 * minute, now))
        assertEquals(RelativeDue.InHours(2), relativeDue(now + 90 * minute, now))
        assertEquals(RelativeDue.InHours(2), relativeDue(now + 119 * minute, now))
    }
}

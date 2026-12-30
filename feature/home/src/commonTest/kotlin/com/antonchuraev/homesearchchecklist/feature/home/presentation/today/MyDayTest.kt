package com.antonchuraev.homesearchchecklist.feature.home.presentation.today

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistNodeType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MyDayTest {

    private val zone = TimeZone.of("Europe/Moscow")
    private val now = at(16, 20)

    private fun at(hour: Int, minute: Int = 0, day: Int = 23): Long =
        LocalDateTime(2026, 12, day, hour, minute).toInstant(zone).toEpochMilliseconds()

    private fun task(id: String, dueAt: Long, itemId: String? = id, priority: Int = 0) = MyDayTask(
        id = id,
        checklistId = 1L,
        fillId = 1L,
        itemId = itemId,
        title = id,
        checklistName = "List",
        isInbox = false,
        dueAt = dueAt,
        isRecurring = false,
        priority = priority,
    )

    @Test
    fun listLevelReminder_isNeverTheCard_andStaysInTheDay() {
        val plan = planMyDay(listOf(task("list", at(16, 30), itemId = null), task("item", at(18))), now, zone)
        assertEquals("item", plan.next?.id)
        assertEquals(listOf("list"), plan.later.map { it.id })
    }

    @Test
    fun theCardLeavesTheRows_andPastDueIsSplitFromLater() {
        val plan = planMyDay(listOf(task("late", at(21)), task("old", at(9)), task("next", at(17))), now, zone)
        assertEquals("next", plan.next?.id)
        assertEquals(listOf("old"), plan.pastDue.map { it.id })
        assertEquals(listOf("late"), plan.later.map { it.id })
    }

    @Test
    fun earlierDays_areAGroupOfTheirOwn_andWhatWasMissedTodayStaysWithToday() {
        val tasks = listOf(
            task("yesterday", at(23, 59, day = 22)),
            task("monday", at(9, day = 21)),
            task("this morning", at(0, 0)),
            task("next", at(17)),
            task("evening", at(21)),
        )
        val plan = planMyDay(tasks, now, zone)
        assertEquals(listOf("monday", "yesterday"), plan.earlierDays.map { it.id })
        assertEquals(listOf("this morning"), plan.pastDue.map { it.id })
        assertEquals(listOf("evening"), plan.later.map { it.id })
    }

    @Test
    fun onlyEarlierDays_leaveTodayWithoutRowsAndWithoutACard() {
        // Yesterday 23:50 is within the card's grace hour, but it is not today's task.
        val plan = planMyDay(listOf(task("yesterday", at(23, 50, day = 22))), at(0, 10), zone)
        assertEquals(MyDayPlan(next = null, earlierDays = listOf(task("yesterday", at(23, 50, day = 22))), pastDue = emptyList(), later = emptyList()), plan)
    }

    @Test
    fun starredRowsComeFirst_thenByTime() {
        val plan = planMyDay(
            listOf(task("next", at(17)), task("b", at(19)), task("a", at(18)), task("star", at(21), priority = 1)),
            now,
            zone,
        )
        assertEquals(listOf("star", "a", "b"), plan.later.map { it.id })
    }

    @Test
    fun overdue_showsThree_andNeverHidesASingleOne() {
        assertEquals(listOf(0, 1, 2, 3, 4, 3, 3), listOf(0, 1, 2, 3, 4, 5, 30).map { overdueRowsShown(it, expanded = false) })
        assertEquals(listOf(4, 5, 30), listOf(4, 5, 30).map { overdueRowsShown(it, expanded = true) })
        assertEquals(listOf(false, false, true, true), listOf(3, 4, 5, 30).map { overdueFolds(it) })
    }

    @Test
    fun allDone_needsAnEmptyDay_andAtLeastOneTaskDone() {
        assertTrue(MyDayState.Content(now, emptyList(), doneToday = 1).allDone)
        assertFalse(MyDayState.Content(now, emptyList(), doneToday = 0).allDone)
        assertFalse(MyDayState.Content(now, listOf(task("item", at(18))), doneToday = 3).allDone)
    }

    @Test
    fun undated_skipsDoneDatedAndRepeatingTasks_andFolderRows() {
        val folder = ChecklistItem(text = "Folder", type = ChecklistNodeType.FOLDER)
        val list = Checklist(id = 5L, name = "Home", items = listOf(folder))
        val repeating = ChecklistFillItem(text = "repeating", checked = false)
            .withRepeatRule(ReminderRepeatRule(RepeatType.DAILY), timeOfDayMinutes = 600, nextAt = at(18))
        val fill = ChecklistFill(
            id = 1L,
            checklistId = 5L,
            name = "Home",
            isDefault = true,
            items = listOf(
                ChecklistFillItem(text = "open", checked = false),
                ChecklistFillItem(text = "done", checked = true),
                ChecklistFillItem(text = "dated", checked = false).withReminderAt(at(18)),
                repeating,
                ChecklistFillItem(text = "Folder", checked = false, templateItemId = folder.id),
            ),
        )
        assertEquals(listOf("open"), undatedTasks(listOf(list to fill)).map { it.title })
    }

    @Test
    fun undated_offersTheInboxFirst_andAtMostTheLimit() {
        fun fill(vararg texts: String) = ChecklistFill(
            id = 1L,
            checklistId = 1L,
            name = "",
            isDefault = true,
            items = texts.map { ChecklistFillItem(text = it, checked = false) },
        )
        val project = Checklist(id = 1L, name = "Project", items = emptyList()) to fill("p1", "p2", "p3")
        val inbox = Checklist(id = 2L, name = "Inbox", items = emptyList(), isInbox = true) to fill("i1", "i2")
        val missing = Checklist(id = 3L, name = "No fill", items = emptyList()) to null

        assertEquals(listOf("i1", "i2", "p1", "p2"), undatedTasks(listOf(project, missing, inbox)).map { it.title })
        assertNull(undatedTasks(listOf(missing)).firstOrNull())
    }
}

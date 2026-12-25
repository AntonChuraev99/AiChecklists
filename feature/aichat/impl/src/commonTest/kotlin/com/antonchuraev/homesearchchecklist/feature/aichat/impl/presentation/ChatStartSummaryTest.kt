package com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistNodeType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import kotlin.test.Test
import kotlin.test.assertEquals

class ChatStartSummaryTest {

    private val endOfToday = 10_000L

    private val daily = ReminderRepeatRule(type = RepeatType.DAILY)

    private fun item(checked: Boolean = false) = ChecklistFillItem(text = "t", checked = checked)

    private fun lists(vararg items: ChecklistFillItem, template: List<ChecklistItem> = emptyList()) = listOf(
        Checklist(id = 1L, name = "List", items = template) to
            ChecklistFill(id = 1L, checklistId = 1L, name = "List", items = items.toList(), isDefault = true),
    )

    /** A folder has its own mirror row in the fill; it is not a task, dated or not. */
    @Test
    fun foldersCountNowhere() {
        val folder = ChecklistItem(text = "Folder", type = ChecklistNodeType.FOLDER)
        val datedFolder = ChecklistItem(text = "Dated folder", type = ChecklistNodeType.FOLDER)
        val task = ChecklistItem(text = "Task")
        val summary = chatStartSummary(
            lists(
                item().withTemplateItemId(folder.id),
                item().withTemplateItemId(datedFolder.id).withReminderAt(1L),
                item().withTemplateItemId(task.id),
                item().withTemplateItemId(task.id).withReminderAt(1L),
                template = listOf(folder, datedFolder, task),
            ),
            endOfToday,
        )
        assertEquals(ChatStartSummary(leftToday = 1, undated = 1), summary)
    }

    @Test
    fun countsOverdueAndTodayButNotTomorrow() {
        val summary = chatStartSummary(
            lists(
                item().withReminderAt(1L),
                item().withReminderAt(endOfToday - 1),
                item().withReminderAt(endOfToday),
            ),
            endOfToday,
        )
        assertEquals(ChatStartSummary(leftToday = 2, undated = 0), summary)
    }

    /** "Next" is a moment still ahead today: not an overdue task, not tomorrow's. */
    @Test
    fun nextIsTheNearestTaskStillAheadToday() {
        val rows = lists(
            ChecklistFillItem(text = "overdue", checked = false).withReminderAt(1L),
            ChecklistFillItem(text = "later", checked = false).withReminderAt(9_000L),
            ChecklistFillItem(text = "soon", checked = false).withReminderAt(6_000L),
            ChecklistFillItem(text = "tomorrow", checked = false).withReminderAt(endOfToday),
        )
        assertEquals(ChatStartNext("soon", 6_000L), chatStartSummary(rows, endOfToday, nowMillis = 5_000L).next)
        assertEquals(null, chatStartSummary(rows, endOfToday, nowMillis = 9_500L).next)
    }

    @Test
    fun checkedTasksCountNowhere() {
        val summary = chatStartSummary(
            lists(item(checked = true), item(checked = true).withReminderAt(1L), item()),
            endOfToday,
        )
        assertEquals(ChatStartSummary(leftToday = 0, undated = 1), summary)
    }

    @Test
    fun repeatOutranksOneShotDate() {
        val summary = chatStartSummary(
            lists(
                // An old one-shot date beside a repeat that fires later: due later, not today.
                item().withReminderAt(1L).withRepeatRule(daily, 0, endOfToday + 1),
                item().withRepeatRule(daily, 0, 5L),
            ),
            endOfToday,
        )
        assertEquals(ChatStartSummary(leftToday = 1, undated = 0), summary)
    }
}

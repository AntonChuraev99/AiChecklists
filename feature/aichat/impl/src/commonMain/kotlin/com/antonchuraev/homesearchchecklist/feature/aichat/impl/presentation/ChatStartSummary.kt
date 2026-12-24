package com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill

/**
 * The two real numbers behind the chat's start screen ("5 left today", "3 tasks have no date").
 * Null in [ChatScreenState.start] = not known yet → the neutral headline, never an invented count.
 */
data class ChatStartSummary(
    /** Open tasks that are overdue or due today — the same rule as the Home desk's "N left today". */
    val leftToday: Int,
    /** Open tasks with neither a date nor a repeat. */
    val undated: Int,
)

/**
 * Counts the open tasks of [lists] (every list with its default fill, the Inbox included).
 * [endOfTodayMillis] is the next local midnight, exclusive. A repeat outranks a one-shot date, like the
 * due label on the task's own row.
 */
internal fun chatStartSummary(lists: List<Pair<Checklist, ChecklistFill>>, endOfTodayMillis: Long): ChatStartSummary {
    val open = lists.flatMap { (checklist, fill) ->
        // A folder has a mirror row in the fill; it is not a task (same rule as My day).
        val folderIds = checklist.items.filter { it.isFolder }.map { it.id }.toSet()
        fill.items.filter { !it.checked && it.templateItemId !in folderIds }
    }
    return ChatStartSummary(
        leftToday = open.count { item ->
            val due = if (item.repeatRule != null) item.repeatNextAt else item.reminderAt
            due != null && due < endOfTodayMillis
        },
        undated = open.count { it.reminderAt == null && it.repeatRule == null },
    )
}

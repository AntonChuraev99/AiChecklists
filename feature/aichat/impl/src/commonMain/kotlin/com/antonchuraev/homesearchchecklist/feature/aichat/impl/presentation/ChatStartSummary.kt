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
    /** The next task still ahead today; null when the rest of the day has no time on it. */
    val next: ChatStartNext? = null,
)

data class ChatStartNext(val text: String, val atMillis: Long)

/**
 * Counts the open tasks of [lists] (every list with its default fill, the Inbox included).
 * [endOfTodayMillis] is the next local midnight, exclusive. A repeat outranks a one-shot date, like the
 * due label on the task's own row.
 *
 * @param nowMillis null = the next task is not looked for.
 */
internal fun chatStartSummary(
    lists: List<Pair<Checklist, ChecklistFill>>,
    endOfTodayMillis: Long,
    nowMillis: Long? = null,
): ChatStartSummary {
    val open = lists.flatMap { (checklist, fill) ->
        // A folder has a mirror row in the fill; it is not a task (same rule as My day).
        val folderIds = checklist.items.filter { it.isFolder }.map { it.id }.toSet()
        fill.items.filter { !it.checked && it.templateItemId !in folderIds }
    }
    val dueToday = open.mapNotNull { item ->
        val due = if (item.repeatRule != null) item.repeatNextAt else item.reminderAt
        due?.takeIf { it < endOfTodayMillis }?.let { ChatStartNext(item.text, it) }
    }
    return ChatStartSummary(
        leftToday = dueToday.size,
        undated = open.count { it.reminderAt == null && it.repeatRule == null },
        next = nowMillis?.let { now -> dueToday.filter { it.atMillis > now }.minByOrNull { it.atMillis } },
    )
}

package com.antonchuraev.homesearchchecklist.retention

import android.content.Context
import android.text.format.DateFormat
import com.antonchuraev.aichecklists.R
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import java.util.Date

/** What the morning summary says; [canMove] = "Move all" is offered. */
internal data class MorningSummaryText(val title: String, val body: String, val stayed: Int, val canMove: Boolean = true)

/**
 * The nearest task with its time, the one after it, and how many tasks stayed from the days before.
 *
 * @param ahead what is due today from now on, in any order; folders cannot be done and are left out.
 * @param stayed how many tasks "Move all" would move.
 * @param canMove false when "Move all" does not fit under the free reminder limit: the text then does not ask.
 * @return null when there is nothing to say: then nothing is sent.
 */
internal fun morningSummaryText(
    context: Context,
    ahead: List<TodayReminderInfo>,
    stayed: Int,
    canMove: Boolean = true,
): MorningSummaryText? {
    val tasks = ahead.filterNot { it is TodayReminderInfo.ItemLevel && it.isFolder }.sortedBy { it.reminderAt }
    val res = context.resources
    if (tasks.isEmpty()) {
        if (stayed == 0) return null
        return MorningSummaryText(
            title = res.getQuantityString(R.plurals.morning_summary_stayed, stayed, stayed),
            body = if (canMove) {
                res.getQuantityString(R.plurals.morning_summary_move_question, stayed)
            } else {
                context.getString(R.string.morning_summary_choose_in_app)
            },
            stayed = stayed,
            canMove = canMove,
        )
    }
    val format = DateFormat.getTimeFormat(context)
    val first = tasks[0].name(context)
    val time = format.format(Date(tasks[0].reminderAt))
    return MorningSummaryText(
        title = if (tasks.size == 1) {
            context.getString(R.string.morning_summary_next, first, time)
        } else {
            context.getString(R.string.morning_summary_next_then, first, time, tasks[1].name(context))
        },
        body = when {
            stayed == 0 -> res.getQuantityString(R.plurals.morning_summary_today_count, tasks.size, tasks.size)
            canMove -> res.getQuantityString(R.plurals.morning_summary_stayed_move, stayed, stayed)
            else -> res.getQuantityString(R.plurals.morning_summary_stayed, stayed, stayed)
        },
        stayed = stayed,
        canMove = canMove,
    )
}

/** "Move all 3"; for one task there is no "all". */
internal fun moveAllLabel(context: Context, stayed: Int): String =
    if (stayed == 1) context.getString(R.string.morning_summary_move_one) else context.getString(R.string.morning_summary_move_all, stayed)

private fun TodayReminderInfo.name(context: Context): String {
    val full = when (this) {
        is TodayReminderInfo.ItemLevel -> itemText
        // The stored name of the Inbox is frozen in the language that created it.
        is TodayReminderInfo.ChecklistLevel -> if (isInbox) context.getString(R.string.morning_summary_inbox) else checklistName
    }.trim().replace(LineBreaks, " ")
    if (full.length <= MAX_NAME) return full
    // Never in the middle of an emoji.
    val cut = if (full[MAX_NAME - 1].isHighSurrogate()) MAX_NAME - 1 else MAX_NAME
    return full.take(cut).trimEnd() + "…"
}

private val LineBreaks = Regex("\\s+")
private const val MAX_NAME = 40

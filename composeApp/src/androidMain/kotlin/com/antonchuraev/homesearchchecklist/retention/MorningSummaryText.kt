package com.antonchuraev.homesearchchecklist.retention

import android.content.Context
import android.text.format.DateFormat
import com.antonchuraev.aichecklists.R
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import java.util.Date
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/**
 * What the morning summary says; [canMove] = "Move all" is offered.
 *
 * @param opensInbox the text is about tasks without a date: "Today" shows none of them, so a tap opens the Inbox.
 */
internal data class MorningSummaryText(
    val title: String,
    val body: String,
    val stayed: Int,
    val canMove: Boolean = true,
    val opensInbox: Boolean = false,
)

/**
 * The nearest task with its time, the one after it, and how many tasks stayed from the days before. A day
 * without times names a task without one. What stayed is asked about first: the button is about it.
 *
 * @param ahead what is due today from now on, in any order; folders cannot be done and are left out.
 * @param stayed how many tasks "Move all" would move.
 * @param canMove false when "Move all" does not fit under the free reminder limit: the text then does not ask.
 * @param untimed the open tasks without a date, in the order of their list.
 * @return null when there is nothing to say: then nothing is sent.
 */
internal fun morningSummaryText(
    context: Context,
    ahead: List<TodayReminderInfo>,
    stayed: Int,
    canMove: Boolean = true,
    untimed: List<String> = emptyList(),
): MorningSummaryText? {
    val tasks = ahead.tasks()
    val res = context.resources
    if (tasks.isEmpty()) {
        if (stayed == 0) return untimedText(context, untimed)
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
            stayed == 0 && untimed.isEmpty() -> res.getQuantityString(R.plurals.morning_summary_today_count, tasks.size, tasks.size)
            stayed == 0 -> res.getQuantityString(R.plurals.morning_summary_today_and_untimed, tasks.size, tasks.size, untimed.size)
            canMove -> res.getQuantityString(R.plurals.morning_summary_stayed_move, stayed, stayed)
            else -> res.getQuantityString(R.plurals.morning_summary_stayed, stayed, stayed)
        },
        stayed = stayed,
        canMove = canMove,
    )
}

private fun untimedText(context: Context, untimed: List<String>): MorningSummaryText? {
    val first = untimed.firstOrNull()?.shortened() ?: return null
    return MorningSummaryText(
        title = if (untimed.size == 1) first else context.getString(R.string.morning_summary_untimed_more, first, untimed.size - 1),
        body = context.resources.getQuantityString(R.plurals.morning_summary_untimed_count, untimed.size, untimed.size),
        stayed = 0,
        opensInbox = true,
    )
}

/**
 * Whether the day's only open task rings by itself within two hours of the summary: a second notification about
 * the same thing is noise. A task whose alarm is off does not ring, so the summary is still sent.
 */
internal fun isCoveredByItsReminder(ahead: List<TodayReminderInfo>, stayed: Int, untimed: Int, now: Instant): Boolean {
    val only = ahead.tasks().singleOrNull() ?: return false
    val rings = only !is TodayReminderInfo.ItemLevel || only.alarmEnabled
    return stayed == 0 && untimed == 0 && rings && Instant.fromEpochMilliseconds(only.reminderAt) - now <= SoonEnough
}

private fun List<TodayReminderInfo>.tasks(): List<TodayReminderInfo> =
    filterNot { it is TodayReminderInfo.ItemLevel && it.isFolder }.sortedBy { it.reminderAt }

/** "Move all 3"; for one task there is no "all". */
internal fun moveAllLabel(context: Context, stayed: Int): String =
    if (stayed == 1) context.getString(R.string.morning_summary_move_one) else context.getString(R.string.morning_summary_move_all, stayed)

private fun TodayReminderInfo.name(context: Context): String = when (this) {
    is TodayReminderInfo.ItemLevel -> itemText
    // The stored name of the Inbox is frozen in the language that created it.
    is TodayReminderInfo.ChecklistLevel -> if (isInbox) context.getString(R.string.morning_summary_inbox) else checklistName
}.shortened()

private fun String.shortened(): String {
    val full = trim().replace(LineBreaks, " ")
    if (full.length <= MAX_NAME) return full
    // Never in the middle of an emoji.
    val cut = if (full[MAX_NAME - 1].isHighSurrogate()) MAX_NAME - 1 else MAX_NAME
    return full.take(cut).trimEnd() + "…"
}

private val LineBreaks = Regex("\\s+")
private const val MAX_NAME = 40
private val SoonEnough = 2.hours

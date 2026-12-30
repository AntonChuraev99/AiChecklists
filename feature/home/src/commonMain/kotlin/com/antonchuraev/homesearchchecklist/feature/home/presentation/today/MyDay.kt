package com.antonchuraev.homesearchchecklist.feature.home.presentation.today

import androidx.compose.runtime.Immutable
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.epochDayOf
import com.antonchuraev.homesearchchecklist.feature.home.presentation.nexttask.pickNextTask
import kotlinx.datetime.TimeZone

/**
 * What the "My day" page of the v2 Calendar tab shows. The classic hosts of [TodayBody] (the standalone
 * Today route, the v1 Calendar) pass none and keep their own look.
 */
sealed interface MyDayState {
    data object Loading : MyDayState

    /** The stream failed (already logged): the page falls back to [TodayScreenState]. */
    data object Failed : MyDayState

    /**
     * @property nowMillis ticks once a minute; the page settles it before it moves a row.
     * @property today every reminder of the local day that is still open, items and lists, after every one-shot
     *   task still open from the days before, however old.
     * @property tomorrow the next day's reminders; read only when nothing is left.
     * @property undated open tasks without a date; read only when the day is empty.
     */
    @Immutable
    data class Content(
        val nowMillis: Long,
        val today: List<MyDayTask>,
        val doneToday: Int = 0,
        val tomorrow: List<MyDayTask> = emptyList(),
        val undated: List<UndatedTask> = emptyList(),
    ) : MyDayState {
        /** Nothing left, and something was done: the day is finished rather than empty. */
        val allDone: Boolean get() = today.isEmpty() && doneToday > 0

        /** The page starts with its own add row ([MyDayBody]). */
        val showsFirstRow: Boolean get() = today.isEmpty() && !allDone
    }
}

/** One reminder of the day. [itemId] and [fillId] are null for a reminder of the whole list. */
@Immutable
data class MyDayTask(
    val id: String,
    val checklistId: Long,
    val fillId: Long?,
    val itemId: String?,
    val title: String?,
    val checklistName: String,
    val isInbox: Boolean,
    val dueAt: Long,
    val isRecurring: Boolean,
    val priority: Int = 0,
    /** The project's chosen colour and emoji; null = not chosen. */
    val colorIndex: Int? = null,
    val emoji: String? = null,
    /** The rule of a repeating task: its words stand on the row ("Daily"). */
    val repeatRule: ReminderRepeatRule? = null,
    /** False = the task has a date, but nothing will ring. */
    val alarmEnabled: Boolean = true,
)

/** An open task without a date, offered on an empty day. */
@Immutable
data class UndatedTask(
    val checklistId: Long,
    val itemId: String,
    val title: String,
    val checklistName: String,
    val isInbox: Boolean,
    val colorIndex: Int? = null,
    val emoji: String? = null,
)

/**
 * The day as the page draws it.
 *
 * @property earlierDays missed before today: a group of its own under "Overdue", never counted as today's.
 * @property pastDue missed earlier today.
 * @property later still ahead today.
 */
internal data class MyDayPlan(
    val next: MyDayTask?,
    val earlierDays: List<MyDayTask>,
    val pastDue: List<MyDayTask>,
    val later: List<MyDayTask>,
)

/** The next task apart, then the days before today, then today split at [nowMillis]; starred first, then by time. */
internal fun planMyDay(
    today: List<MyDayTask>,
    nowMillis: Long,
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
): MyDayPlan {
    val next = pickNextTask(today, nowMillis, timeZone) { task -> task.dueAt.takeIf { task.itemId != null } }
    val day = epochDayOf(nowMillis, timeZone)
    val (earlierDays, ofToday) = today
        .filterNot { it.id == next?.id }
        .sortedWith(compareByDescending<MyDayTask> { it.priority }.thenBy { it.dueAt })
        .partition { epochDayOf(it.dueAt, timeZone) < day }
    val (pastDue, later) = ofToday.partition { it.dueAt < nowMillis }
    return MyDayPlan(next, earlierDays, pastDue, later)
}

/**
 * How many of [count] tasks of earlier days the page shows. The line that opens the rest is as tall as a
 * task, so it never stands for a single one.
 */
internal fun overdueRowsShown(count: Int, expanded: Boolean): Int =
    if (expanded || !overdueFolds(count)) count else OVERDUE_SHOWN

internal fun overdueFolds(count: Int): Boolean = count > OVERDUE_SHOWN + 1

private const val OVERDUE_SHOWN = 3

internal fun TodayReminderInfo.toMyDayTask(): MyDayTask = when (this) {
    is TodayReminderInfo.ChecklistLevel -> MyDayTask(
        id = "cl_${checklistId}_$reminderAt",
        checklistId = checklistId,
        fillId = null,
        itemId = null,
        title = null,
        checklistName = checklistName,
        isInbox = isInbox,
        dueAt = reminderAt,
        isRecurring = isRecurring,
        priority = priority,
        colorIndex = colorIndex,
        emoji = emoji,
        repeatRule = repeatRule,
    )
    is TodayReminderInfo.ItemLevel -> MyDayTask(
        id = "il_${fillId}_${itemId}_$reminderAt",
        checklistId = checklistId,
        fillId = fillId,
        itemId = itemId,
        title = itemText,
        checklistName = checklistName,
        isInbox = isInbox,
        dueAt = reminderAt,
        isRecurring = isRecurring,
        priority = priority,
        colorIndex = colorIndex,
        emoji = emoji,
        repeatRule = repeatRule,
        alarmEnabled = alarmEnabled,
    )
}

/** How many undated tasks an empty day offers. */
internal const val UNDATED_OFFER_LIMIT = 4

/** The open undated tasks of [lists], Inbox first, folders' own rows left out. */
internal fun undatedTasks(
    lists: List<Pair<Checklist, ChecklistFill?>>,
    limit: Int = UNDATED_OFFER_LIMIT,
): List<UndatedTask> = lists
    .sortedByDescending { (checklist, _) -> checklist.isInbox }
    .flatMap { (checklist, fill) ->
        val folderIds = checklist.items.filter { it.isFolder }.map { it.id }.toSet()
        fill?.items.orEmpty()
            .filter { !it.checked && it.reminderAt == null && it.repeatRule == null && it.templateItemId !in folderIds }
            .map { item ->
                UndatedTask(
                    checklistId = checklist.id,
                    itemId = item.id,
                    title = item.text,
                    checklistName = checklist.name,
                    isInbox = checklist.isInbox,
                    colorIndex = checklist.colorIndex,
                    emoji = checklist.emoji,
                )
            }
    }
    .take(limit)

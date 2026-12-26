package com.antonchuraev.homesearchchecklist.feature.checklist.domain.model

import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/*
 * A task's date is its data; the OS alarm is a separate thing (owner decision 2026-12-22). Neither a
 * reminder that rang nor a tick erases the date: an undone task stays on its day and becomes overdue
 * the next one, and unticking brings the reminder back. The functions here are the only place that
 * decides what happens to the reminder fields on those two events.
 *
 * A done repeating task is done for its day only. The tick stores nothing about that: the day it comes
 * back on follows from the repeat and [ChecklistFillItem.completedAt] ([nextRoundAt]), so every device
 * finds the same one, and "Undo" gives back exactly what was there.
 */

/**
 * Ticks of repeating tasks from this moment on come back, however long ago they were made. Older ones, and those without
 * a time, stay done: they were made when a tick was for good, and must not ring all at once after the update. The date
 * does not move on purpose: a tick that comes again from the cloud must not close a task that is open here for weeks.
 *
 * The same moment: `REPEAT_RETURNS_SINCE` in firebase-functions/reminder_schedule.py.
 */
private val REPEAT_RETURNS_SINCE = Instant.parse("2026-12-26T00:00:00Z").toEpochMilliseconds()

/** More daily rounds than anyone skips; a bound for a damaged date, not a limit anybody meets. */
private const val MAX_ROUNDS = 20_000

/**
 * Whether this item's reminder can still ring: its one-shot is ahead or its repeat has a next occurrence.
 * Of a done item only the repeat can, if it comes back. The free-tier limit, the folder bell and the Projects count
 * use this, never [ChecklistFillItem.hasActiveReminder], which only says that reminder data is stored.
 */
fun ChecklistFillItem.isReminderActive(nowMillis: Long): Boolean {
    if (checked) return nextRoundAt() != null
    val oneShotAhead = reminderAt?.let { it > nowMillis } == true
    return oneShotAhead || (repeatRule != null && repeatNextAt != null)
}

/**
 * Whether an alarm that just went off for this item's one-shot should still be shown. False for a done
 * item, and for a stale alarm whose reminder was removed by a write that could not cancel it.
 */
fun ChecklistFillItem.shouldNotifyOneShot(): Boolean = !checked && reminderAt != null

/**
 * The item after its one-shot reminder rang: a task keeps its date. A folder's row is not a task: it
 * can never be ticked, so a kept date would stay past due forever, and its reminder is cleared.
 */
fun ChecklistFillItem.afterOneShotFired(isFolder: Boolean): ChecklistFillItem =
    if (isFolder) withReminderAt(null) else this

/**
 * The item after its scheduled occurrence passed at [nowMillis]: moved to the next future occurrence,
 * or, when the series ended, turned into a plain task dated by that last occurrence. The rule is
 * dropped then, because a rule outranks the one-shot date everywhere the due date is read.
 */
fun ChecklistFillItem.afterRepeatPassed(nowMillis: Long, isFolder: Boolean): ChecklistFillItem {
    val rule = repeatRule ?: return this
    val passedAt = repeatNextAt ?: nowMillis
    val next = rule.computeNextOccurrence(
        currentTriggerMillis = passedAt,
        currentCount = repeatOccurrenceCount,
        nowMillis = nowMillis,
    )
    if (next != null) return withRepeatAdvanced(nextAt = next, newCount = repeatOccurrenceCount + 1)
    if (isFolder) return withReminderCleared()
    // A one-shot of its own that is still ahead outlives the series.
    val date = reminderAt?.takeIf { it > nowMillis } ?: passedAt
    return withReminderCleared()
        .withReminderAt(date)
        .withAlarmEnabled(alarmEnabled)
        .withReminderFullScreen(reminderFullScreen)
}

/**
 * The item after the user ticked or unticked it at [nowMillis]. Ticking keeps the reminder fields.
 * Unticking brings them back as they were, except that a repeat whose occurrence passed meanwhile
 * moves on ([afterRepeatPassed]). Alarms are not touched here, see `applyItemCheck`.
 */
fun ChecklistFillItem.afterTick(checked: Boolean, nowMillis: Long): ChecklistFillItem {
    val ticked = withChecked(checked, nowMillis)
    val passed = !checked && this.checked && (repeatNextAt?.let { it <= nowMillis } == true)
    return if (passed) ticked.afterRepeatPassed(nowMillis, isFolder = false) else ticked
}

/**
 * When a done repeating task is due again: its first occurrence on a later day than the one it was ticked on, however
 * many it was late. Null for an undone item, and when it stays done: no repeat, the series is over, or it was ticked
 * before [REPEAT_RETURNS_SINCE].
 */
fun ChecklistFillItem.nextRoundAt(): Long? {
    val tickedAt = completedAt?.takeIf { checked && it >= REPEAT_RETURNS_SINCE } ?: return null
    val tickedOn = localDay(tickedAt)
    return occurrences().firstOrNull { localDay(it) > tickedOn }
}

/** Whether a tick at [nowMillis] leaves the task done for its day only. A list that deletes done tasks keeps such a one. */
fun ChecklistFillItem.returnsAfterTick(nowMillis: Long): Boolean = withChecked(true, nowMillis).nextRoundAt() != null

/** Done, and not for its day only: what "Delete completed" may remove. */
fun ChecklistFillItem.isDoneForGood(): Boolean = checked && nextRoundAt() == null

/** When the repeat rings next; for a done task that is its [nextRoundAt]. */
fun ChecklistFillItem.repeatDueAt(): Long? =
    if (checked) nextRoundAt() else repeatNextAt.takeIf { repeatRule != null }

/**
 * The item, undone once the day of its [nextRoundAt] has come: from that day's midnight, not from the minute it rings.
 * Of several missed days only the last one is left. A one-shot date of the previous round goes, as in [afterRoundReset].
 * Any other item comes back as it is.
 */
fun ChecklistFillItem.reopenedIfDue(nowMillis: Long): ChecklistFillItem {
    val next = nextRoundAt() ?: return this
    val today = localDay(nowMillis)
    if (localDay(next) > today) return this
    val at = occurrences().takeWhile { localDay(it) <= today }.last()
    val undone = withChecked(false, atMillis = null).withReminderAt(reminderAt?.takeIf { it > nowMillis })
    return if (at == repeatNextAt) undone else undone.withRepeatAdvanced(nextAt = at, newCount = repeatOccurrenceCount + 1)
}

/**
 * The occurrence a done repeating task was ticked at, for a calendar that keeps it on its day. When it had rung before
 * the tick, [ChecklistFillItem.repeatNextAt] is already a later one.
 */
fun ChecklistFillItem.tickedOccurrenceAt(): Long? {
    val rule = repeatRule ?: return null
    val stored = repeatNextAt ?: return null
    val tickedOn = tickedOn()?.takeIf { checked } ?: return null
    if (localDay(stored) <= tickedOn) return occurrences().takeWhile { localDay(it) <= tickedOn }.lastOrNull() ?: stored
    return rule.previousOccurrence(stored)?.takeIf { localDay(it) <= tickedOn } ?: completedAt
}

/** A tick without a time (an older version) is shown on the stored occurrence; it does not come back ([nextRoundAt]). */
private fun ChecklistFillItem.tickedOn(): LocalDate? = (completedAt ?: repeatNextAt)?.let(::localDay)

/** From the stored occurrence on, up to the end of the series. Missed ones count as one, as in [afterRepeatPassed]. */
private fun ChecklistFillItem.occurrences(): Sequence<Long> {
    val rule = repeatRule?.takeIf { it.interval > 0 } ?: return emptySequence()
    return generateSequence(repeatNextAt) { at ->
        rule.computeNextOccurrence(currentTriggerMillis = at, currentCount = repeatOccurrenceCount, nowMillis = at)?.takeIf { it > at }
    }.take(MAX_ROUNDS)
}

private fun localDay(millis: Long): LocalDate =
    Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.currentSystemDefault()).date

/**
 * The item in a new round of its list: undone. A done item starts it without the date it had in the
 * previous round, or that would come back as overdue; a date still ahead and a repeat stay, the repeat
 * moving on if it has passed ([afterTick]). An undone item keeps all of its own.
 */
fun ChecklistFillItem.afterRoundReset(nowMillis: Long): ChecklistFillItem {
    if (!checked) return this
    val undone = afterTick(checked = false, nowMillis)
    val dateAhead = undone.reminderAt?.takeIf { it > nowMillis }
    return when {
        undone.repeatRule != null && undone.repeatNextAt != null -> undone.withReminderAt(dateAhead)
        dateAhead != null -> undone
        else -> undone.withReminderCleared()
    }
}

package com.antonchuraev.homesearchchecklist.feature.checklist.domain.model

/*
 * A task's date is its data; the OS alarm is a separate thing (owner decision 2026-12-22). Neither a
 * reminder that rang nor a tick erases the date: an undone task stays on its day and becomes overdue
 * the next one, and unticking brings the reminder back. The functions here are the only place that
 * decides what happens to the reminder fields on those two events.
 */

/**
 * Whether this item's reminder can still ring: not done, and its one-shot is ahead or its repeat has a
 * next occurrence. The free-tier limit, the folder bell and the Projects count use this, never
 * [ChecklistFillItem.hasActiveReminder], which only says that reminder data is stored.
 */
fun ChecklistFillItem.isReminderActive(nowMillis: Long): Boolean {
    if (checked) return false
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

package com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.afterRepeatPassed
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.firstRepeatTriggerAt
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ItemReminderChange
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.armItemAlarms
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.cancelItemAlarms
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

/**
 * The one place that decides what happens AFTER "yes, this reminder may exist": which row is written,
 * which platform alarm is armed or disarmed, and in what order. Every screen (checklist detail, Inbox,
 * Calendar/Today, create form, activation sheet) calls this instead of [ChecklistReminderScheduler]
 * directly, so the web build (3.3) gets the same rules through the `:shared` facade.
 *
 * Whether the reminder is ALLOWED (free-tier caps) is not decided here — that is the paywall gates'.
 * Analytics and UI state stay with the callers: they differ per surface on purpose (`source` values).
 *
 * Ordering contract, kept exactly as the screens had it before the extraction:
 * - **Set**: write the row first, then arm. An alarm for a row the UI says has no reminder is worse
 *   than a missing alarm.
 * - **Change an item reminder**: disarm the old alarms (both kinds) first, then write, then arm.
 * - **Remove / delete**: disarm first, then write. A throw in the write must not leave an alarm that
 *   rings for a reminder the user just removed.
 *
 * Sync dirtiness is the repository's job: [ChecklistRepository.updateFill], `setReminder`,
 * `setRepeatSchedule` and `clearRepeatSchedule` all touch the parent checklist for sync.
 *
 * Reminder fields of a task live only on the FILL row ([ChecklistFillItem]); nothing here writes the
 * template (rule `checklist-domain`).
 *
 * The tick (alarms follow the checkbox, the reminder fields stay) is `applyItemCheck` in
 * `ItemCheckAlarms.kt`; this class shares its `cancelItemAlarms`, so "cancel if it has one" is one rule.
 */
class ReminderCoordinator(
    private val repository: ChecklistRepository,
    private val scheduler: ChecklistReminderScheduler,
    private val now: () -> Instant = { Clock.System.now() },
    private val timeZone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {

    // ── Checklist-level ────────────────────────────────────────────────────

    /** Writes the checklist's one-shot reminder, then arms it. */
    suspend fun setChecklistReminder(checklistId: Long, triggerAtMillis: Long) {
        repository.setReminder(checklistId, triggerAtMillis)
        scheduler.scheduleReminder(checklistId, triggerAtMillis)
    }

    /** Clears the checklist's one-shot reminder, then cancels its alarm. Leaves the repeat alone. */
    suspend fun removeChecklistReminder(checklistId: Long) {
        repository.setReminder(checklistId, null)
        scheduler.cancelReminder(checklistId)
    }

    /**
     * Writes a checklist-level repeat schedule whose first occurrence is [firstRepeatTriggerAt] —
     * then arms that occurrence.
     *
     * @return the first trigger time that was written and armed (callers mirror it into UI state).
     */
    suspend fun setChecklistRepeat(
        checklistId: Long,
        rule: ReminderRepeatRule,
        timeOfDayMinutes: Int,
    ): Long {
        val firstTriggerAt = firstRepeatTriggerAt(rule, timeOfDayMinutes, now(), timeZone())
        repository.setRepeatSchedule(checklistId, rule, timeOfDayMinutes, firstTriggerAt)
        scheduler.scheduleRepeat(checklistId, firstTriggerAt)
        return firstTriggerAt
    }

    /** Clears the checklist-level repeat schedule, then cancels its alarm. */
    suspend fun removeChecklistRepeat(checklistId: Long) {
        repository.clearRepeatSchedule(checklistId)
        scheduler.cancelRepeat(checklistId)
    }

    /**
     * Cancels both checklist-level alarms. Called BEFORE the checklist is deleted (and even when the
     * row is already gone — a broken row may still have alarms registered against its id).
     * Per-item alarms of the checklist's tasks are not touched — same as before the extraction.
     */
    fun disarmChecklist(checklistId: Long) {
        scheduler.cancelReminder(checklistId)
        scheduler.cancelRepeat(checklistId)
    }

    /** Re-arms every stored reminder and repeat (e.g. after the exact-alarm permission was granted). */
    suspend fun rearmAllActive() {
        scheduler.rescheduleAllActiveReminders()
        scheduler.rescheduleAllActiveRepeats()
    }

    // ── Per task (fill item) ───────────────────────────────────────────────

    /**
     * Sets a task's reminder from the reminder sheet: one-shot [reminderAt] and/or a repeat
     * ([repeatRule] at [repeatTimeOfDayMinutes]).
     *
     * Sequence: disarm the old alarms if the task had any (it may be switching kinds) → write the
     * fill → arm the one-shot if [reminderAt] is set → arm the repeat's first occurrence.
     * Without a repeat rule any previous repeat is cleared; `reminderAt = null` clears the one-shot.
     * A done task becomes undone: asking to be reminded of it means it is to be done again, now and
     * not on the next day of its old repeat.
     *
     * @param repeatStartAt see `startAt` of [firstRepeatTriggerAt]. A start put off later than the rule would ring by
     *   itself begins the series anew: what the task rang before is not a past of the new one.
     * @return the task as written.
     */
    suspend fun setItemReminder(
        checklistId: Long,
        fill: ChecklistFill,
        item: ChecklistFillItem,
        reminderAt: Long?,
        repeatRule: ReminderRepeatRule?,
        repeatTimeOfDayMinutes: Int?,
        fullScreen: Boolean,
        repeatStartAt: Long? = null,
    ): ChecklistFillItem {
        if (repeatRule == null || repeatTimeOfDayMinutes == null) {
            return setItemReminders(checklistId, fill, listOf(ItemReminderChange(item, reminderAt, fullScreen))).single()
        }
        disarmItemIfActive(checklistId, fill.id, item)

        val nextAt = firstRepeatTriggerAt(
            rule = repeatRule,
            timeOfDayMinutes = repeatTimeOfDayMinutes,
            now = now(),
            timeZone = timeZone(),
            startAt = repeatStartAt?.let(Instant::fromEpochMilliseconds),
        )
        val putOff = nextAt > firstRepeatTriggerAt(repeatRule, repeatTimeOfDayMinutes, now(), timeZone())
        val updatedItem = item
            .withRepeatRule(repeatRule, repeatTimeOfDayMinutes, nextAt)
            .withRepeatAdvanced(nextAt, newCount = if (putOff) 0 else item.repeatOccurrenceCount)
            .withReminderAt(reminderAt)
            .withReminderFullScreen(fullScreen)
            .withChecked(false, atMillis = null)

        repository.updateFill(fill.copy(items = fill.items.map { if (it.id == item.id) updatedItem else it }))

        armItem(checklistId, fill.id, item.id, reminderAt, nextAt)
        return updatedItem
    }

    /**
     * One-shot dates of several tasks of one [fill] in ONE write of the row, so no change overwrites
     * another: disarm all → write → arm those with [ItemReminderChange.ring]. The rules per task are
     * those of [setItemReminder] without a repeat.
     *
     * @return the tasks as written, in the order of [changes].
     */
    suspend fun setItemReminders(
        checklistId: Long,
        fill: ChecklistFill,
        changes: List<ItemReminderChange>,
    ): List<ChecklistFillItem> {
        if (changes.isEmpty()) return emptyList()
        val updated = changes.map { change ->
            change.target
                .withChecked(false, atMillis = null)
                .withReminderCleared()
                .withReminderAt(change.reminderAt)
                .withAlarmEnabled(change.alarmEnabled)
                .withReminderFullScreen(change.fullScreen)
        }
        changes.forEach { disarmItemIfActive(checklistId, fill.id, it.target) }
        val byId = updated.associateBy { it.id }
        repository.updateFill(fill.copy(items = fill.items.map { byId[it.id] ?: it }))
        changes.forEach { change ->
            if (change.ring) armItem(checklistId, fill.id, change.target.id, change.reminderAt, repeatAt = null)
        }
        return updated
    }

    /**
     * Gives [item] back the reminder it had as [series], before it was taken off: the rule, its next occurrence, the
     * count, the one-time date and full screen. [setItemReminder] would start the rule anew from today and move
     * "every month on the 1st" to today's number. An occurrence that passed meanwhile gives way to the rule's next one.
     *
     * @return the task as written.
     */
    suspend fun putItemSeriesBack(
        checklistId: Long,
        fill: ChecklistFill,
        item: ChecklistFillItem,
        series: ChecklistFillItem,
    ): ChecklistFillItem {
        val nowMillis = now().toEpochMilliseconds()
        val asItWas = item.withReminderFrom(series).withAlarmEnabled(true).withChecked(false, atMillis = null)
        val passed = asItWas.repeatNextAt?.let { it <= nowMillis } == true
        val updated = if (passed) asItWas.afterRepeatPassed(nowMillis, isFolder = false) else asItWas

        disarmItemIfActive(checklistId, fill.id, item)
        repository.updateFill(fill.copy(items = fill.items.map { if (it.id == item.id) updated else it }))
        scheduler.armItemAlarms(checklistId, fill.id, updated, nowMillis)
        return updated
    }

    /**
     * Moves only the one-time date of a task (the buttons of its notification and their undo). The rest
     * of the task stays as it is: a repeat keeps its rule, its next occurrence and its alarm, so "In
     * 1 hour" on a repeating task moves this one occurrence. [reminderAt] is armed if it is still ahead;
     * null, or a date that has passed, is only written.
     *
     * @return the task as written, or null when [fill] has no such task: nothing is written then.
     */
    suspend fun moveItemDate(
        checklistId: Long,
        fill: ChecklistFill,
        itemId: String,
        reminderAt: Long?,
    ): ChecklistFillItem? {
        val moved = fill.items.firstOrNull { it.id == itemId }?.withReminderAt(reminderAt) ?: return null
        scheduler.cancelItemReminder(checklistId, fill.id, itemId)
        repository.updateFill(fill.copy(items = fill.items.map { if (it.id == itemId) moved else it }))
        reminderAt?.takeIf { it > now().toEpochMilliseconds() }
            ?.let { scheduler.scheduleItemReminder(checklistId, fill.id, itemId, it) }
        return moved
    }

    /**
     * Removes a task's reminder: cancels BOTH alarm kinds unconditionally (a row can hold a one-shot
     * and a repeat at once, and the stored fields may already disagree with the registered alarms),
     * then writes the cleared fields.
     */
    suspend fun removeItemReminder(checklistId: Long, fill: ChecklistFill, itemId: String) {
        disarmItem(checklistId, fill.id, itemId)
        repository.updateFill(
            fill.copy(items = fill.items.map { if (it.id == itemId) it.withReminderCleared() else it }),
        )
    }

    /**
     * Takes away the one-time date ([oneShot]), the repeat ([repeat]) or both. Taking away is not
     * asking to be reminded: `checked` and `completedAt` stay, and what is left of the reminder is
     * armed again only for an unmuted task and a time still ahead; of a done one, that is its repeat's
     * next round. When nothing is left this is [removeItemReminder].
     */
    suspend fun removeItemReminderParts(
        checklistId: Long,
        fill: ChecklistFill,
        itemId: String,
        oneShot: Boolean,
        repeat: Boolean,
    ) {
        val item = fill.items.firstOrNull { it.id == itemId }
        val withoutRepeat = if (repeat) item?.withRepeatCleared() else item
        val left = if (oneShot) withoutRepeat?.withReminderAt(null) else withoutRepeat
        if (left == null || (left.reminderAt == null && left.repeatRule == null)) {
            removeItemReminder(checklistId, fill, itemId)
            return
        }
        disarmItem(checklistId, fill.id, itemId)
        repository.updateFill(fill.copy(items = fill.items.map { if (it.id == itemId) left else it }))
        scheduler.armItemAlarms(checklistId, fill.id, left, now().toEpochMilliseconds())
    }

    /**
     * Arms the alarms of a task the caller has ALREADY written (quick-add, Smart-Add, activation
     * sheet). Each non-null time is armed independently: [reminderAt] as the one-shot, [repeatAt] as
     * the repeat's next occurrence.
     */
    fun armItem(checklistId: Long, fillId: Long, itemId: String, reminderAt: Long?, repeatAt: Long?) {
        reminderAt?.let { scheduler.scheduleItemReminder(checklistId, fillId, itemId, it) }
        repeatAt?.let { scheduler.scheduleItemRepeat(checklistId, fillId, itemId, it) }
    }

    /** Cancels both alarm kinds of a task. No-op on the platform side when none was registered. */
    fun disarmItem(checklistId: Long, fillId: Long, itemId: String) {
        scheduler.cancelItemReminder(checklistId, fillId, itemId)
        scheduler.cancelItemRepeat(checklistId, fillId, itemId)
    }

    /**
     * Cancels the task's alarms only when its stored fields say it has a reminder — the check
     * screens run before completing or deleting a task.
     */
    fun disarmItemIfActive(checklistId: Long, fillId: Long, item: ChecklistFillItem) {
        scheduler.cancelItemAlarms(checklistId, fillId, item)
    }
}

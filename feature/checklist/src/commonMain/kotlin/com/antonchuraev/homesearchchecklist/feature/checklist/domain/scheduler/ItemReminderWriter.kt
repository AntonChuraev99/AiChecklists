package com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * A new one-shot date for one task; the task's repeat, if any, is dropped.
 *
 * @param reminderAt null takes the date off.
 * @param alarmEnabled stored on the task: false keeps the date without an alarm.
 * @param ring whether to set the alarm now. False for a date already past: an alarm set in the past
 *   goes off at once.
 */
data class ItemReminderChange(
    val target: ChecklistFillItem,
    val reminderAt: Long?,
    val fullScreen: Boolean = target.reminderFullScreen,
    val alarmEnabled: Boolean = true,
    val ring: Boolean = alarmEnabled,
)

/**
 * The ONE reminder write of the v2 surfaces: the item sheet, "My day" ("1 hour later", "Today") and the
 * carry-over of a day (`CarryOverUseCase`).
 *
 * Persists the reminder onto the fill row AND registers the alarm, the two halves that must stay
 * together. Throws on a failed write: the caller logs and tells the user.
 */
class ItemReminderWriter(
    private val repository: ChecklistRepository,
    private val reminderScheduler: ChecklistReminderScheduler,
    private val analytics: AnalyticsTracker,
) {

    /** @param source `AnalyticsParams.SOURCE` of the emitted event. */
    suspend fun write(
        checklistId: Long,
        fill: ChecklistFill,
        target: ChecklistFillItem,
        reminderAt: Long?,
        source: String,
        repeatRule: ReminderRepeatRule? = null,
        repeatTimeOfDayMinutes: Int? = null,
        fullScreen: Boolean = target.reminderFullScreen,
    ) {
        if (repeatRule == null || repeatTimeOfDayMinutes == null) {
            writeAll(checklistId, fill, listOf(ItemReminderChange(target, reminderAt, fullScreen)), source)
            return
        }
        val nextAt = firstRepeatTriggerAt(repeatTimeOfDayMinutes, Clock.System.now(), TimeZone.currentSystemDefault())
        val updated = target
            // A done task never rings: asking to be reminded of it means it is to be done again.
            .withChecked(false, atMillis = null)
            .withRepeatRule(repeatRule, repeatTimeOfDayMinutes, nextAt)
            .withReminderAt(reminderAt)
            .withReminderFullScreen(fullScreen)
        // Cancel both kinds first: a one-shot → repeat switch must not leave a stale alarm.
        reminderScheduler.cancelItemAlarms(checklistId, fill.id, target)
        repository.updateFill(fill.withItems(mapOf(target.id to updated)))
        if (reminderAt != null) reminderScheduler.scheduleItemReminder(checklistId, fill.id, target.id, reminderAt)
        reminderScheduler.scheduleItemRepeat(checklistId, fill.id, target.id, nextAt)
        report(checklistId, updated, source)
    }

    /** Several tasks of one [fill] in ONE write of the row, so no change overwrites another. */
    suspend fun writeAll(checklistId: Long, fill: ChecklistFill, changes: List<ItemReminderChange>, source: String) {
        if (changes.isEmpty()) return
        val updated = changes.associate { change ->
            change.target.id to change.target
                .withChecked(false, atMillis = null)
                .withReminderCleared()
                .withReminderAt(change.reminderAt)
                .withAlarmEnabled(change.alarmEnabled)
                .withReminderFullScreen(change.fullScreen)
        }
        changes.forEach { reminderScheduler.cancelItemAlarms(checklistId, fill.id, it.target) }
        repository.updateFill(fill.withItems(updated))
        changes.forEach { change ->
            if (change.reminderAt != null && change.ring) {
                reminderScheduler.scheduleItemReminder(checklistId, fill.id, change.target.id, change.reminderAt)
            }
        }
        updated.values.forEach { report(checklistId, it, source) }
    }

    private fun ChecklistFill.withItems(updated: Map<String, ChecklistFillItem>): ChecklistFill =
        copy(items = items.map { updated[it.id] ?: it })

    private fun report(checklistId: Long, item: ChecklistFillItem, source: String) {
        val params = mapOf(AnalyticsParams.CHECKLIST_ID to checklistId.toString(), AnalyticsParams.SOURCE to source)
        if (item.hasActiveReminder) {
            analytics.event(AnalyticsEvents.Reminder.ITEM_SET, params + ("has_repeat" to (item.repeatRule != null).toString()))
        } else {
            analytics.event(AnalyticsEvents.Reminder.ITEM_REMOVED, params)
        }
    }
}

/**
 * First fire time for a repeat scheduled at [timeOfDayMinutes]: today when that time is still ahead,
 * otherwise the same time tomorrow.
 *
 * [now] is a parameter rather than `Clock.System.now()` so the boundary (saving a 09:00 daily repeat
 * AT 09:00) is pinned by a test. Getting it wrong in the "already past" direction hands AlarmManager
 * a trigger in the past, which it fires immediately: a daily reminder that rings the instant it is
 * created and then never again today.
 */
fun firstRepeatTriggerAt(
    timeOfDayMinutes: Int,
    now: Instant,
    timeZone: TimeZone,
): Long {
    val today = now.toLocalDateTime(timeZone).date
    val triggerTime = LocalTime(timeOfDayMinutes / 60, timeOfDayMinutes % 60)
    val todayTrigger = LocalDateTime(today, triggerTime).toInstant(timeZone).toEpochMilliseconds()
    return if (todayTrigger > now.toEpochMilliseconds()) {
        todayTrigger
    } else {
        LocalDateTime(today.plus(1, DateTimeUnit.DAY), triggerTime)
            .toInstant(timeZone)
            .toEpochMilliseconds()
    }
}

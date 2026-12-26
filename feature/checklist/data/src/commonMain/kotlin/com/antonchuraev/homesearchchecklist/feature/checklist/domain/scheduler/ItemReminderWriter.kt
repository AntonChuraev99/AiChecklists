package com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder.ReminderCoordinator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository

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
 * The row and its alarm are [ReminderCoordinator]'s; this class adds the event that says so. Throws on a
 * failed write: the caller logs and tells the user.
 */
class ItemReminderWriter(
    private val coordinator: ReminderCoordinator,
    private val analytics: AnalyticsTracker,
) {
    /** For a caller that holds no coordinator of its own. */
    constructor(
        repository: ChecklistRepository,
        reminderScheduler: ChecklistReminderScheduler,
        analytics: AnalyticsTracker,
    ) : this(ReminderCoordinator(repository, reminderScheduler), analytics)

    /**
     * @param source `AnalyticsParams.SOURCE` of the emitted event.
     * @param repeatStartAt see [ReminderCoordinator.setItemReminder].
     */
    suspend fun write(
        checklistId: Long,
        fill: ChecklistFill,
        target: ChecklistFillItem,
        reminderAt: Long?,
        source: String,
        repeatRule: ReminderRepeatRule? = null,
        repeatTimeOfDayMinutes: Int? = null,
        fullScreen: Boolean = target.reminderFullScreen,
        repeatStartAt: Long? = null,
    ) {
        val written = coordinator.setItemReminder(
            checklistId, fill, target, reminderAt, repeatRule, repeatTimeOfDayMinutes, fullScreen, repeatStartAt,
        )
        report(checklistId, written, source)
    }

    /** Several tasks of one [fill] in ONE write of the row, so no change overwrites another. */
    suspend fun writeAll(checklistId: Long, fill: ChecklistFill, changes: List<ItemReminderChange>, source: String) {
        coordinator.setItemReminders(checklistId, fill, changes).forEach { report(checklistId, it, source) }
    }

    /** The "Remind me" switch of a series, on again. See [ReminderCoordinator.putItemSeriesBack]. */
    suspend fun putSeriesBack(
        checklistId: Long,
        fill: ChecklistFill,
        item: ChecklistFillItem,
        series: ChecklistFillItem,
        source: String,
    ) = report(checklistId, coordinator.putItemSeriesBack(checklistId, fill, item, series), source)

    /**
     * Moves only the one-time date of a task to [reminderAt]; its repeat stays.
     * See [ReminderCoordinator.moveItemDate].
     *
     * @return the task as written, or null when [fill] has no such task.
     */
    suspend fun moveDate(
        checklistId: Long,
        fill: ChecklistFill,
        itemId: String,
        reminderAt: Long,
        source: String,
    ): ChecklistFillItem? =
        coordinator.moveItemDate(checklistId, fill, itemId, reminderAt)?.also { report(checklistId, it, source) }

    private fun report(checklistId: Long, item: ChecklistFillItem, source: String) {
        val params = mapOf(AnalyticsParams.CHECKLIST_ID to checklistId.toString(), AnalyticsParams.SOURCE to source)
        if (item.hasActiveReminder) {
            analytics.event(AnalyticsEvents.Reminder.ITEM_SET, params + ("has_repeat" to (item.repeatRule != null).toString()))
        } else {
            analytics.event(AnalyticsEvents.Reminder.ITEM_REMOVED, params)
        }
    }
}

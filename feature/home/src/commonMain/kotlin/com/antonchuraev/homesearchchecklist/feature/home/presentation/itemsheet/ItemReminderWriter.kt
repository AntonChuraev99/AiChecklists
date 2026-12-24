package com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.firstRepeatTriggerAt
import kotlinx.datetime.TimeZone
import kotlin.time.Clock

/**
 * The ONE reminder write of the v2 surfaces: the item sheet and "My day" ("1 hour later", "Today").
 *
 * Persists a one-shot and/or repeating reminder onto the fill row AND registers the alarm — the two
 * halves that must stay together (mirrors `ChecklistDetailViewModel.saveItemReminder`). Lifted out of
 * [ItemSheetController] unchanged. Throws on a failed write: the caller logs and tells the user.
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
        // Cancel both kinds first: a one-shot → repeat switch must not leave a stale alarm.
        if (target.hasActiveReminder) {
            reminderScheduler.cancelItemReminder(checklistId, fill.id, target.id)
            reminderScheduler.cancelItemRepeat(checklistId, fill.id, target.id)
        }

        // A done task never rings: asking to be reminded of it means it is to be done again.
        val item = target.withChecked(false, atMillis = null)
        val updatedItem = if (repeatRule != null && repeatTimeOfDayMinutes != null) {
            item
                .withRepeatRule(
                    repeatRule,
                    repeatTimeOfDayMinutes,
                    firstRepeatTriggerAt(
                        timeOfDayMinutes = repeatTimeOfDayMinutes,
                        now = Clock.System.now(),
                        timeZone = TimeZone.currentSystemDefault(),
                    ),
                )
                .withReminderAt(reminderAt)
        } else {
            item.withReminderCleared().withReminderAt(reminderAt)
        }.withReminderFullScreen(fullScreen)

        repository.updateFill(
            fill.copy(items = fill.items.map { if (it.id == target.id) updatedItem else it }),
        )

        if (reminderAt != null) {
            reminderScheduler.scheduleItemReminder(checklistId, fill.id, target.id, reminderAt)
        }
        val nextAt = updatedItem.repeatNextAt
        if (repeatRule != null && nextAt != null) {
            reminderScheduler.scheduleItemRepeat(checklistId, fill.id, target.id, nextAt)
        }

        analytics.event(
            AnalyticsEvents.Reminder.ITEM_SET,
            mapOf(
                AnalyticsParams.CHECKLIST_ID to checklistId.toString(),
                "has_repeat" to (repeatRule != null).toString(),
                AnalyticsParams.SOURCE to source,
            ),
        )
    }
}

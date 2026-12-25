package com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.computeNextOccurrence
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler

/**
 * Recovers repeat schedules that were missed while they had no alarm: the device was off, or the exact
 * alarm permission was taken away and the process killed.
 *
 * AlarmManager alarms are lost on reboot. For one-shot reminders,
 * [ChecklistReminderScheduler.rescheduleAllActiveReminders] handles rescheduling
 * (they are still in the future). Repeat schedules may have their
 * [repeatNextAt] in the past if they were due while the device was off.
 *
 * This use case finds all past-due repeat schedules and advances them
 * to the next future occurrence using [computeNextOccurrence].
 *
 * One whose alarm may still ring is not advanced here: its alarm is set again for the time that has
 * passed, so that it rings now, and whoever handles the ring advances it.
 */
class RecoverRecurringRemindersUseCase(
    private val repository: ChecklistRepository,
    private val scheduler: ChecklistReminderScheduler,
    private val analyticsTracker: AnalyticsTracker? = null
) {
    suspend operator fun invoke(nowMillis: Long) {
        val pastDue = repository.getPastDueRepeatSchedules(nowMillis)

        pastDue.forEach { info ->
            val rule = info.repeatRule ?: return@forEach
            if (scheduler.mayHaveRepeatAlarm(info.id)) {
                scheduler.scheduleRepeat(info.id, info.repeatNextAt)
                return@forEach
            }

            val nextMillis = rule.computeNextOccurrence(
                currentTriggerMillis = info.repeatNextAt,
                currentCount = info.repeatOccurrenceCount,
                nowMillis = nowMillis
            )

            if (nextMillis != null) {
                val newCount = info.repeatOccurrenceCount + 1
                repository.advanceRepeatSchedule(
                    checklistId = info.id,
                    nextAt = nextMillis,
                    newCount = newCount
                )
                scheduler.scheduleRepeat(info.id, nextMillis)

                // Out-of-session: this runs on every start of the process, with nobody looking.
                analyticsTracker?.eventOutOfSession(AnalyticsEvents.Reminder.RECURRING_RECOVERED, mapOf(
                    "checklist_id" to info.id.toString(),
                    "skipped_occurrences" to (newCount - info.repeatOccurrenceCount).toString(),
                    "next_at" to nextMillis.toString()
                ))
            } else {
                // End condition reached while device was off
                repository.clearFinishedRepeatSchedule(info.id)

                analyticsTracker?.eventOutOfSession(AnalyticsEvents.Reminder.RECURRING_ENDED, mapOf(
                    "checklist_id" to info.id.toString(),
                    "end_reason" to rule.endCondition::class.simpleName.orEmpty(),
                    "total_occurrences" to info.repeatOccurrenceCount.toString()
                ))
            }
        }
    }
}

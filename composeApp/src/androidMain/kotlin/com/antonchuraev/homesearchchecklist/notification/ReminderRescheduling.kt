package com.antonchuraev.homesearchchecklist.notification

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ItemReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import kotlinx.coroutines.CancellationException
import org.koin.core.Koin

private const val TAG = "ReminderRescheduling"

/**
 * Sets the alarms of all reminders ahead anew, the lists' and the items', one-shot and repeating: exact if that is
 * allowed now, inexact if not. A part that fails is logged and does not stop the others.
 *
 * @return the items' reminders, those that have passed too.
 */
internal suspend fun rescheduleAllReminders(koin: Koin): List<ItemReminderInfo> {
    var items = emptyList<ItemReminderInfo>()
    suspend fun part(what: String, block: suspend (ChecklistReminderScheduler) -> Unit) {
        runCatching { block(koin.get()) }.onFailure { e ->
            if (e is CancellationException) throw e
            koin.getOrNull<AppLogger>()?.error(TAG, "$what not set anew: ${e.message}", e)
        }
    }
    part("lists' reminders") { it.rescheduleAllActiveReminders() }
    part("lists' repeats") { it.rescheduleAllActiveRepeats() }
    part("items' reminders") {
        items = koin.get<ChecklistRepository>().getAllItemRemindersForRescheduling()
        it.scheduleItems(items, System.currentTimeMillis())
    }
    return items
}

/** Sets the alarms of those [items] that are still ahead of [nowMillis]. */
internal fun ChecklistReminderScheduler.scheduleItems(items: List<ItemReminderInfo>, nowMillis: Long) {
    for (info in items) {
        val reminderAt = info.reminderAt
        if (reminderAt != null && reminderAt > nowMillis) {
            scheduleItemReminder(info.checklistId, info.fillId, info.itemId, reminderAt)
        }
        val repeatNextAt = info.repeatNextAt
        if (info.repeatRule != null && repeatNextAt != null && repeatNextAt > nowMillis) {
            scheduleItemRepeat(info.checklistId, info.fillId, info.itemId, repeatNextAt)
        }
    }
}

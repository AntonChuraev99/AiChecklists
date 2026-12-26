package com.antonchuraev.homesearchchecklist.notification

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ItemReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.afterRepeatPassed
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.RecoverRecurringRemindersUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.koin.core.Koin

private const val TAG = "ReminderRescheduling"

/**
 * Held while reminders are read and their alarms set, and while a repeat is moved to its next occurrence. The alarm's
 * receiver, the start of the process (which the same alarm may have caused) and [followReminders] do that at the same
 * time, and after a reboot two starts do.
 */
internal val repeatsLock = Mutex()

private const val MINUTE_MILLIS = 60_000L

/**
 * Whether a reminder due at [dueAtMillis] is still ahead, so that the alarm that has just come is not for it. Either this
 * ring was already handled (a start of the process sets a repeat's alarm that may still be waiting again), or a sync has
 * brought a later date from another device, and a sync sets no alarm. The two look the same here, so whoever ignores the
 * ring sets the alarm for [dueAtMillis]; if it was set already, nothing changes. An alarm may come a second early, but
 * not a minute, and no repeat is shorter than a day.
 */
internal fun dueIsAhead(dueAtMillis: Long, nowMillis: Long): Boolean = dueAtMillis > nowMillis + MINUTE_MILLIS

/**
 * Sets the alarms of all reminders ahead anew, the lists' and the items', one-shot and repeating: exact if that is
 * allowed now, inexact if not. A repeat whose time passed while it had no alarm moves on to its first occurrence ahead;
 * nothing else would ever move it. A done repeating task whose next day has come is opened first. A part that fails is
 * logged and does not stop the others.
 *
 * @return the items' reminders as they were before that, those that have passed too.
 */
internal suspend fun rescheduleAllReminders(koin: Koin): List<ItemReminderInfo> {
    var found = emptyList<ItemReminderInfo>()
    suspend fun part(what: String, block: suspend (ChecklistReminderScheduler) -> Unit) {
        runCatching { block(koin.get()) }.onFailure { e ->
            if (e is CancellationException) throw e
            koin.getOrNull<AppLogger>()?.error(TAG, "$what not set anew: ${e.message}", e)
        }
    }
    repeatsLock.withLock {
        val now = System.currentTimeMillis()
        part("lists' reminders") { it.rescheduleAllActiveReminders() }
        part("lists' passed repeats") { koin.get<RecoverRecurringRemindersUseCase>()(now) }
        part("lists' repeats") { it.rescheduleAllActiveRepeats() }
        koin.reopenDoneRepeats(now)
        part("items' reminders") { scheduler ->
            val repository = koin.get<ChecklistRepository>()
            found = repository.getAllItemRemindersForRescheduling()
            var moved = false
            for (info in found) {
                val passedAt = info.repeatNextAt?.takeIf { info.repeatRule != null && it <= now } ?: continue
                part("item ${info.itemId}'s passed repeat") {
                    if (scheduler.mayHaveItemRepeatAlarm(info.fillId, info.itemId)) {
                        // Rings now; its receiver moves the repeat on.
                        scheduler.scheduleItemRepeat(info.checklistId, info.fillId, info.itemId, passedAt)
                    } else if (repository.movePassedRepeat(info.checklistId, info.fillId, info.itemId, passedAt, now)) {
                        moved = true
                    }
                }
            }
            scheduler.scheduleItems(if (moved) repository.getAllItemRemindersForRescheduling() else found, now)
        }
    }
    return found
}

/** Moves the item's repeat on in silence, if nobody has changed it since it was read as due at [passedAt]. */
internal suspend fun ChecklistRepository.movePassedRepeat(checklistId: Long, fillId: Long, itemId: String, passedAt: Long, nowMillis: Long): Boolean {
    val checklist = getChecklistById(checklistId)
    var moved = false
    updateItemLocalOnlyFromAlarm(fillId, itemId) { item ->
        if (item.checked || !item.alarmEnabled || item.repeatRule == null || item.repeatNextAt != passedAt) {
            item
        } else {
            moved = true
            item.afterRepeatPassed(nowMillis, isFolder = checklist.hasFolderRow(item))
        }
    }
    return moved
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

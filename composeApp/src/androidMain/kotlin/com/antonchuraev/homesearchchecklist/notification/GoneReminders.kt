package com.antonchuraev.homesearchchecklist.notification

import android.app.NotificationManager
import android.content.Context
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistFillDao
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.merge

private const val TAG = "Reminders"

/** No row has this id: the query costs nothing, and Room still runs it again after every write to its table. */
private const val NO_ID = -1L

/**
 * Takes a reminder out of the shade once its task is done or deleted, or its list or fill is deleted. Never returns.
 *
 * It follows the tables, not the callers: ticks and deletions are written from a dozen places, a sync and the launcher's
 * widgets among them, and several of those cancel no alarm. For the same reason an alarm that is cancelled or set anew
 * takes nothing down. The first look comes at once, for what was written right before the process died.
 *
 * Every notification says itself what it is about ([ReminderReceiver] puts that into its extras), so one of another kind
 * that happens to have the same id is not touched.
 */
internal suspend fun takeDownGoneReminders(context: Context, checklists: ChecklistDao, fills: ChecklistFillDao, logger: AppLogger?) {
    val manager = context.getSystemService(NotificationManager::class.java)
    runCatching {
        merge(checklists.observeChecklistById(NO_ID), fills.observeFillsByChecklistId(NO_ID)).conflate().collect {
            runCatching {
                manager.activeNotifications.forEach { shown ->
                    // A button is at work on it, and its answer takes the same place.
                    if (shown.id in AnsweredReminders) return@forEach
                    val extras = shown.notification.extras
                    val checklistId = extras.getLong(ReminderReceiver.EXTRA_CHECKLIST_ID, NO_ID)
                    if (checklistId == NO_ID) return@forEach
                    val itemId = extras.getString(ReminderReceiver.EXTRA_ITEM_ID)
                    val stands = checklists.getById(checklistId) != null &&
                        (itemId == null || fills.hasOpenItem(extras.getLong(ReminderReceiver.EXTRA_FILL_ID), itemId))
                    if (!stands) manager.cancel(shown.tag, shown.id)
                }
            }.onFailure { e ->
                if (e is CancellationException) throw e
                logger?.error(TAG, "gone reminders not taken down: ${e.message}", e)
            }
        }
    }.onFailure { e ->
        if (e is CancellationException) throw e
        logger?.error(TAG, "gone reminders are not watched any more: ${e.message}", e)
    }
}

private suspend fun ChecklistFillDao.hasOpenItem(fillId: Long, itemId: String): Boolean =
    getById(fillId)?.takeUnless { it.isDeleted }?.items?.any { it.id == itemId && !it.checked } == true

package com.antonchuraev.homesearchchecklist.feature.home.presentation.question

import com.antonchuraev.homesearchchecklist.core.common.api.ReminderTarget
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder.ReminderCoordinator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository

/**
 * After a failed change of [task]'s time: the time it had [before], with its alarm, because that one was cancelled
 * before the write. Without one the row must not show a time that no alarm stands behind.
 */
suspend fun ReminderCoordinator.restoreItemDate(
    repository: ChecklistRepository,
    task: ReminderTarget.Item,
    before: ChecklistFillItem,
    nowMillis: Long,
) {
    val fill = repository.getFillById(task.fillId) ?: return
    val stored = fill.items.firstOrNull { it.id == task.itemId } ?: return
    if (stored.reminderAt != before.reminderAt) {
        moveItemDate(task.checklistId, fill, task.itemId, before.reminderAt)
    } else {
        val ahead = before.reminderAt?.takeIf { before.alarmEnabled && it > nowMillis }
        armItem(task.checklistId, task.fillId, task.itemId, reminderAt = ahead, repeatAt = null)
    }
}

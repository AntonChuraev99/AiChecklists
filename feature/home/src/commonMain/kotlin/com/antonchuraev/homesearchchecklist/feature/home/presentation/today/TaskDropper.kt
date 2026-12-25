package com.antonchuraev.homesearchchecklist.feature.home.presentation.today

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.cancelItemAlarms
import kotlin.coroutines.cancellation.CancellationException

/** A dropped task and where it stood, enough to put it back. */
internal data class DroppedTask(
    val checklistId: Long,
    val fillId: Long,
    val item: ChecklistFillItem,
    val position: Int,
    val templateItem: ChecklistItem?,
    val templatePosition: Int,
)

/** [skipped]: done, moved or deleted since the list was read. */
internal data class DropResult(val dropped: List<DroppedTask>, val skipped: Int, val failed: Int)

/** Deletes tasks the way the item sheet does (alarm, fill row, template row), and puts them back. */
internal class TaskDropper(
    private val repository: ChecklistRepository,
    private val reminderScheduler: ChecklistReminderScheduler,
    private val logger: AppLogger,
) {
    suspend fun drop(tasks: List<TodayReminderInfo.ItemLevel>): DropResult {
        val dropped = mutableListOf<DroppedTask>()
        var failed = 0
        for (task in tasks) {
            attempt("drop ${task.itemId}", onFailure = { failed++ }) { dropOne(task)?.let(dropped::add) }
        }
        return DropResult(dropped, skipped = tasks.size - dropped.size - failed, failed = failed)
    }

    private suspend fun dropOne(task: TodayReminderInfo.ItemLevel): DroppedTask? {
        val fill = repository.getFillById(task.fillId)?.takeUnless { it.isDeleted } ?: return null
        val position = fill.items.indexOfFirst { it.id == task.itemId }
        val item = fill.items.getOrNull(position) ?: return null
        if (item.checked || item.reminderAt != task.reminderAt) return null
        val checklist = if (fill.isDefault) repository.getChecklistById(fill.checklistId) else null
        val templatePosition = checklist?.items?.indexOfFirst { row ->
            if (item.templateItemId != null) row.id == item.templateItemId else !row.isFolder && row.text == item.text
        } ?: -1
        val templateItem = checklist?.items?.getOrNull(templatePosition)

        reminderScheduler.cancelItemAlarms(fill.checklistId, fill.id, item)
        repository.updateFill(fill.copy(items = fill.items.filterNot { it.id == item.id }))
        if (checklist != null && templateItem != null) {
            repository.updateChecklistTemplate(checklist.copy(items = checklist.items.filterNot { it.id == templateItem.id }))
        }
        return DroppedTask(fill.checklistId, fill.id, item, position, templateItem, templatePosition)
    }

    /** Last dropped first, so every position means what it meant then. @return how many could not be put back. */
    suspend fun restore(tasks: List<DroppedTask>, nowMillis: Long): Int {
        var failed = 0
        for (task in tasks.asReversed()) {
            attempt("restore ${task.item.id}", onFailure = { failed++ }) { restoreOne(task, nowMillis) }
        }
        return failed
    }

    private suspend fun restoreOne(task: DroppedTask, nowMillis: Long) {
        val fill = repository.getFillById(task.fillId)?.takeUnless { it.isDeleted } ?: error("fill ${task.fillId} is gone")
        if (fill.items.none { it.id == task.item.id }) {
            repository.updateFill(fill.copy(items = fill.items.inserted(task.position, task.item)))
        }
        val checklist = task.templateItem?.let { repository.getChecklistById(task.checklistId) }
        if (checklist != null && checklist.items.none { it.id == task.templateItem.id }) {
            repository.updateChecklistTemplate(
                checklist.copy(items = checklist.items.inserted(task.templatePosition, task.templateItem)),
            )
        }
        val at = task.item.reminderAt
        // An alarm set in the past goes off at once.
        if (at != null && at > nowMillis && task.item.alarmEnabled) {
            reminderScheduler.scheduleItemReminder(task.checklistId, task.fillId, task.item.id, at)
        }
    }

    private suspend fun attempt(what: String, onFailure: () -> Unit, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, "$what failed: ${e.message}", e)
            onFailure()
        }
    }

    private fun <T> List<T>.inserted(position: Int, element: T): List<T> =
        toMutableList().apply { add(position.coerceIn(0, size), element) }

    private companion object {
        const val TAG = "TaskDropper"
    }
}

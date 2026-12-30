package com.antonchuraev.homesearchchecklist.feature.home.presentation.projectmenu

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.currentTimeMillis
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistNodeType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistViewMode
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder.ReminderCoordinator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.isDoneForGood
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.UserLimits
import kotlinx.coroutines.flow.firstOrNull

/**
 * The writes behind the project's settings sheet (`OverflowMenuSheet`), one implementation for the
 * project's own screen and its page in the Inbox tab. Every structural change updates the template and
 * the default fill together. Failures throw: the caller logs and tells the user.
 *
 * @param source `source` param of every event; null omits it (the project's own screen).
 */
internal class ProjectMenuWriter(
    private val repository: ChecklistRepository,
    private val reminderCoordinator: ReminderCoordinator,
    private val analytics: AnalyticsTracker,
    private val source: String? = null,
) {

    /** "Keep completed apart" and "delete after completion" exclude each other. */
    suspend fun setSeparateCompleted(checklistId: Long, enabled: Boolean) {
        track("separate_completed_toggled", mapOf("enabled" to enabled.toString()))
        repository.setSeparateCompleted(checklistId, enabled)
        if (enabled) repository.setAutoDeleteCompleted(checklistId, false)
    }

    suspend fun setAutoDeleteCompleted(checklistId: Long, enabled: Boolean) {
        track("auto_delete_completed_toggled", mapOf("enabled" to enabled.toString()))
        repository.setAutoDeleteCompleted(checklistId, enabled)
        if (enabled) repository.setSeparateCompleted(checklistId, false)
    }

    suspend fun setFoldersEnabled(checklistId: Long, enabled: Boolean) {
        track(AnalyticsEvents.Folder.ENABLED_TOGGLED, mapOf("enabled" to enabled.toString()))
        repository.setFoldersEnabled(checklistId, enabled)
    }

    /** Persists [flat] and turns folders off; the removed folders' alarms go with them. */
    suspend fun flattenFolders(flat: FlattenedProject) {
        val id = flat.checklist.id
        if (flat.fill != null) {
            flat.armedFolderRows.forEach { reminderCoordinator.disarmItem(id, flat.fill.id, it.id) }
            repository.updateFill(flat.fill)
        }
        repository.updateChecklistTemplate(flat.checklist)
        repository.setFoldersEnabled(id, false)
        track(
            AnalyticsEvents.Folder.FLATTENED,
            mapOf(AnalyticsParams.CHECKLIST_ID to id.toString(), "removed_folders" to flat.removedFolders.toString()),
        )
    }

    /** Persists a pair made by [withNewFolder]. */
    suspend fun saveNewFolder(checklist: Checklist, fill: ChecklistFill, nested: Boolean) {
        repository.updateFill(fill)
        repository.updateChecklistTemplate(checklist)
        track(
            AnalyticsEvents.Folder.CREATED,
            mapOf(AnalyticsParams.CHECKLIST_ID to checklist.id.toString(), "depth" to if (nested) "nested" else "root"),
        )
    }

    /** @return what was removed, for [restoreCompleted]; null when there was nothing to remove ([isDoneForGood]). */
    suspend fun deleteCompleted(checklistId: Long): RemovedTasks? {
        val rows = repository.getDefaultFillByChecklistId(checklistId).firstOrNull()?.items.orEmpty()
        val (completed, open) = rows.partition { it.isDoneForGood() }
        if (completed.isEmpty()) return null
        val template = repository.getChecklistById(checklistId)?.items.orEmpty()
        repository.deleteCompletedItems(checklistId)
        val left = repository.getChecklistById(checklistId)?.items.orEmpty().mapTo(HashSet()) { it.id }
        track(
            AnalyticsEvents.Item.COMPLETED_ITEMS_DELETED,
            mapOf(
                AnalyticsParams.CHECKLIST_ID to checklistId.toString(),
                "deleted_count" to completed.size.toString(),
                "remaining_count" to open.size.toString(),
            ),
        )
        return RemovedTasks(
            checklistId = checklistId,
            rows = rows.withIndex().filter { it.value.isDoneForGood() },
            templateRows = template.withIndex().filter { it.value.id !in left },
        )
    }

    /**
     * Puts the tasks back where they stood, in the template and the default fill, as the undo of one deleted
     * task does. They come back completed, so there is no alarm to set.
     */
    suspend fun restoreCompleted(removed: RemovedTasks) {
        val id = removed.checklistId
        val fill = repository.getDefaultFillByChecklistId(id).firstOrNull() ?: error("no default fill of $id")
        val checklist = repository.getChecklistById(id) ?: error("checklist $id not found")
        repository.updateFill(fill.copy(items = fill.items.withPutBack(removed.rows) { it.id }))
        repository.updateChecklistTemplate(checklist.copy(items = checklist.items.withPutBack(removed.templateRows) { it.id }))
        track(AnalyticsEvents.Item.UNDO_DELETE, mapOf(AnalyticsParams.CHECKLIST_ID to id.toString()))
    }

    private inline fun <T> List<T>.withPutBack(rows: List<IndexedValue<T>>, id: (T) -> Any): List<T> {
        val here = mapTo(HashSet()) { id(it) }
        val all = toMutableList()
        // Smallest place first, so each index means what it meant before the delete.
        rows.forEach { (index, row) -> if (id(row) !in here) all.add(index.coerceAtMost(all.size), row) }
        return all
    }

    /** A new empty fill of [checklist]; @return its id. */
    suspend fun createFill(checklist: Checklist, name: String): Long = repository.addFill(
        ChecklistFill(
            checklistId = checklist.id,
            name = name,
            items = checklist.items.map {
                ChecklistFillItem(text = it.text, checked = false, note = null, templateItemId = it.id)
            },
            createdAt = currentTimeMillis(),
            isDefault = false,
        ),
    )

    /** Alarms first: they are keyed on the id and would outlive the row. */
    suspend fun deleteProject(checklist: Checklist, itemCount: Int, source: String) {
        reminderCoordinator.disarmChecklist(checklist.id)
        repository.deleteChecklist(checklist)
        analytics.event(
            AnalyticsEvents.Checklist.DELETED,
            mapOf(
                AnalyticsParams.CHECKLIST_ID to checklist.id.toString(),
                AnalyticsParams.ITEM_COUNT to itemCount.toString(),
                AnalyticsParams.SOURCE to source,
            ),
        )
    }

    private fun track(event: String, params: Map<String, Any>) =
        analytics.event(event, if (source == null) params else params + (AnalyticsParams.SOURCE to source))
}

/** Tasks removed together and the places they had. */
data class RemovedTasks(
    val checklistId: Long,
    val rows: List<IndexedValue<ChecklistFillItem>>,
    val templateRows: List<IndexedValue<ChecklistItem>>,
) {
    val count: Int get() = rows.size
}

/** What a tap on the "Folders" switch does. */
internal enum class FoldersTap { Enable, Disable, ConfirmFlatten, BlockedByWeekly }

internal fun Checklist.foldersTap(enabled: Boolean = foldersEnabled): FoldersTap = when {
    enabled && items.any { it.isFolder } -> FoldersTap.ConfirmFlatten
    enabled -> FoldersTap.Disable
    viewMode == ChecklistViewMode.Weekly -> FoldersTap.BlockedByWeekly
    else -> FoldersTap.Enable
}

/** @property armedFolderRows removed fill rows whose alarms have to be cancelled. */
internal data class FlattenedProject(
    val checklist: Checklist,
    val fill: ChecklistFill?,
    val armedFolderRows: List<ChecklistFillItem>,
    val removedFolders: Int,
)

/** Folders go, every task stays and moves to the top level with its tick, note and reminder. */
internal fun Checklist.flattened(fill: ChecklistFill?): FlattenedProject {
    val folderIds = items.filter { it.isFolder }.map { it.id }.toSet()
    val (folderRows, taskRows) = fill?.items.orEmpty().partition { it.templateItemId in folderIds }
    return FlattenedProject(
        checklist = copy(
            items = items.filterNot { it.id in folderIds }.map { if (it.parentId != null) it.withParentId(null) else it },
            foldersEnabled = false,
        ),
        fill = fill?.copy(items = taskRows),
        armedFolderRows = folderRows.filter { it.hasActiveReminder },
        removedFolders = folderIds.size,
    )
}

/** The template and its default fill with a new folder at the end of level [parentId] (null = top). */
internal fun Checklist.withNewFolder(fill: ChecklistFill, name: String, parentId: String?): Pair<Checklist, ChecklistFill> {
    val folder = ChecklistItem(text = name, type = ChecklistNodeType.FOLDER, parentId = parentId)
    val row = ChecklistFillItem(text = name, checked = false, note = null, templateItemId = folder.id)
    return copy(items = items + folder) to fill.copy(items = fill.items + row)
}

/** The default fill counts too. Limits not loaded yet do not block. */
internal fun UserLimits?.allowsOneMoreFill(additionalFills: Int): Boolean =
    this == null || canCreateFill(additionalFills + 1)

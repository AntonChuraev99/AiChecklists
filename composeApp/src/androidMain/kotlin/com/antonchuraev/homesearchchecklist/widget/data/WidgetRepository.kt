package com.antonchuraev.homesearchchecklist.widget.data

import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistFillDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistFillEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.toDomain
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.CompletedFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.CompletedItemsRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.applyItemCheck
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskListData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.leafItems
import com.antonchuraev.homesearchchecklist.widget.desk.DeskWidgetBindingLookup
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Which item a widget tick addresses in [items], or null when it addresses nothing.
 *
 * With an [itemId] the id is the ONLY address: an id that no longer resolves (item deleted or moved
 * on another device) hits nothing — falling back to [itemIndex] would tick whatever item now sits
 * at that position. The index is used only by callers that pass no id (the classic widget).
 */
internal fun resolveToggleIndex(items: List<ChecklistFillItem>, itemId: String?, itemIndex: Int): Int? {
    val index = if (itemId != null) items.indexOfFirst { it.id == itemId } else itemIndex
    return index.takeIf { it in items.indices }
}

/** Result of a widget tick: the fill that was written and the item's new checked state. */
data class WidgetToggleResult(val fillId: Long, val checked: Boolean, val changed: Boolean = true)

/** One project row on the Projects launcher widget. */
data class WidgetProjectSummary(val checklistId: Long, val name: String, val openCount: Int, val totalCount: Int)

/**
 * One list as the desk widgets count it: its leaf items, as on the Home tile, never its folders. [fill] `null` =
 * the list has no fill yet, so its template stands in for one, all unchecked.
 */
internal fun deskListData(checklist: Checklist, fill: ChecklistFill?): ChecklistWidgetData {
    val source = fill ?: ChecklistFill(
        checklistId = checklist.id,
        name = checklist.name,
        items = checklist.items.map { ChecklistFillItem(text = it.text, checked = false, templateItemId = it.id) },
    )
    return ChecklistWidgetData(
        checklistId = checklist.id,
        name = checklist.name,
        items = source.leafItems(checklist),
        fillId = fill?.id,
        fillName = fill?.takeUnless { it.isDefault }?.name,
    )
}

/** How many items the list picker promises for a widget of [kind]; `null` = the classic one, which lists folders too. */
internal fun pickerItemCount(checklist: Checklist, kind: DeskTileKind?): Int =
    if (kind == null) checklist.items.size else deskListData(checklist, fill = null).totalCount

/**
 * Repository for widget data access — the classic checklist widget and the desk launcher widgets.
 * CRITICAL: Always read progress from ChecklistFill, NOT from Checklist template!
 *
 * @param completedItems the ticks of named fills, read by AI widgets only; without it they count default fills alone.
 */
class WidgetRepository(
    private val checklistDao: ChecklistDao,
    private val fillDao: ChecklistFillDao,
    private val reminderScheduler: ChecklistReminderScheduler,
    private val completedItems: CompletedItemsRepository? = null,
) : DeskWidgetBindingLookup {

    /**
     * Get all checklists for configuration screen.
     *
     * Uses [ChecklistDao.observeProjects] (Inbox excluded) rather than `observeChecklists()`: the
     * widget reads the DAO directly and never passes through ChecklistRepository, so the
     * repository-level `projects` filter does not reach it — without this the widget configuration
     * screen would let a user bind the v2 system Inbox to a home-screen widget.
     * Identical output in the control arm, where no row is flagged.
     */
    fun observeAllChecklists(): Flow<List<Checklist>> {
        return checklistDao.observeProjects().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    /**
     * Observe checklist with default fill for widget display.
     * Returns Flow<ChecklistWidgetData> that emits new data when fill changes.
     * Used with collectAsState() in widget composable.
     */
    fun observeChecklistWithDefaultFill(checklistId: Long): Flow<ChecklistWidgetData> {
        return combine(
            checklistDao.observeChecklistById(checklistId),
            fillDao.observeDefaultFillByChecklistId(checklistId)
        ) { checklist, defaultFill ->
            if (checklist == null) {
                return@combine ChecklistWidgetData.notFound(checklistId)
            }

            val items = defaultFill?.items ?: checklist.items.map { templateItem ->
                ChecklistFillItem(
                    text = templateItem.text,
                    checked = false,
                    note = null
                )
            }

            ChecklistWidgetData(
                checklistId = checklist.id,
                name = checklist.name,
                items = items,
                fillId = defaultFill?.id
            )
        }
    }

    /**
     * Get checklist with its default fill for widget display.
     * Returns ChecklistWidgetData with items from default fill (user progress).
     */
    suspend fun getChecklistWithDefaultFill(checklistId: Long): ChecklistWidgetData {
        val checklist = checklistDao.getById(checklistId)
            ?: return ChecklistWidgetData.notFound(checklistId)

        val defaultFill = fillDao.getDefaultFillByChecklistId(checklistId)

        // Use items from default fill if exists, otherwise fallback to template items (all unchecked)
        val items = defaultFill?.items ?: checklist.items.map { templateItem ->
            ChecklistFillItem(
                text = templateItem.text,
                checked = false,
                note = null
            )
        }

        return ChecklistWidgetData(
            checklistId = checklist.id,
            name = checklist.name,
            items = items,
            fillId = defaultFill?.id
        )
    }

    /**
     * One list for a desk launcher widget (Checklist / Progress kinds), see [deskListData]. [fillId] `null` =
     * the default fill; a non-null fill is the "Shopping Saturday" case and carries its name in
     * [ChecklistWidgetData.fillName]. A fill deleted meanwhile falls back to the default fill rather than
     * showing nothing.
     */
    fun observeChecklistWithFill(checklistId: Long, fillId: Long?): Flow<ChecklistWidgetData> = combine(
        checklistDao.observeChecklistById(checklistId),
        fillDao.observeDefaultFillByChecklistId(checklistId),
        if (fillId == null) flowOf(emptyList()) else fillDao.observeFillsByChecklistId(checklistId),
    ) { checklist, defaultFill, fills ->
        if (checklist == null) return@combine ChecklistWidgetData.notFound(checklistId)
        val fill = fills.firstOrNull { it.id == fillId && !it.isDeleted && !it.isDefault } ?: defaultFill
        deskListData(checklist.toDomain(), fill?.toDomain())
    }

    /**
     * Every list's default-fill items as desk tasks — the input of `deskDayBuckets` /
     * `deskTodaySummary`, so the launcher's Today and Next reminder use the desk's own rules. The Inbox
     * is included (its tasks are the most "today" there is). One combined Room flow, no per-list query.
     */
    fun observeDeskTasks(): Flow<List<DeskTask>> = combine(
        checklistDao.observeChecklists(),
        fillDao.observeAllDefaultFills(),
    ) { checklists, fills ->
        val fillByList = fills.filterNot { it.isDeleted }.associateBy { it.checklistId }
        checklists.flatMap { checklist ->
            fillByList[checklist.id]?.toDomain()?.leafItems(checklist.toDomain()).orEmpty().map { item ->
                DeskTask(item = item, checklistId = checklist.id, listTitle = checklist.name)
            }
        }
    }

    /** Projects (Inbox excluded) with their open/total counts, in the user's order. */
    fun observeProjectSummaries(): Flow<List<WidgetProjectSummary>> = combine(
        checklistDao.observeProjects(),
        fillDao.observeAllDefaultFills(),
    ) { projects, fills ->
        val fillByList = fills.filterNot { it.isDeleted }.associateBy { it.checklistId }
        projects.map { project ->
            val list = deskListData(project.toDomain(), fillByList[project.id]?.toDomain())
            WidgetProjectSummary(
                checklistId = project.id,
                name = project.name,
                openCount = list.totalCount - list.checkedCount,
                totalCount = list.totalCount,
            )
        }
    }

    /** Every list with its default fill, the Inbox included: what an AI widget is counted over. */
    fun observeDeskLists(): Flow<List<DeskListData>> = combine(
        checklistDao.observeChecklists(),
        fillDao.observeAllDefaultFills(),
    ) { checklists, fills ->
        val fillByList = fills.filterNot { it.isDeleted }.associateBy { it.checklistId }
        checklists.map { DeskListData(it.toDomain(), fillByList[it.id]?.toDomain()) }
    }

    /** The fill [fillId] of a list by its id; empty when there is none, or none is asked for. */
    fun observeNamedFill(checklistId: Long?, fillId: Long?): Flow<Map<Long, ChecklistFill>> =
        if (checklistId == null || fillId == null) {
            flowOf(emptyMap())
        } else {
            fillDao.observeFillsByChecklistId(checklistId).map { fills ->
                fills.filter { it.id == fillId && !it.isDeleted }.associate { it.id to it.toDomain() }
            }
        }

    /** What was ticked since [sinceMillis] in any list and fill. */
    fun observeCompletedSince(sinceMillis: Long): Flow<List<CompletedFillItem>> =
        completedItems?.observeItemsCompletedSince(sinceMillis) ?: flowOf(emptyList())

    // ─── DeskWidgetBindingLookup ───

    override suspend fun checklistExists(checklistId: Long): Boolean = checklistDao.getById(checklistId) != null

    override suspend fun fillBelongsTo(fillId: Long, checklistId: Long): Boolean =
        fillDao.getById(fillId)?.let { it.checklistId == checklistId && !it.isDeleted } == true

    override suspend fun checklistIdByCloudId(cloudId: String): Long? =
        checklistDao.getByCloudId(cloudId)?.takeUnless { it.isDeleted }?.id

    override suspend fun fillIdByCloudId(cloudId: String): Long? =
        fillDao.getByCloudId(cloudId)?.takeUnless { it.isDeleted }?.id

    /**
     * Toggle item checked state in the fill.
     * If fillId is null, creates a new default fill first.
     *
     * [itemId], when given, is the only address (see [resolveToggleIndex]): a desk widget row (Today
     * mixes lists) may have been drawn before another device reordered or deleted items, and an index
     * would then tick the wrong item. The classic checklist widget passes only the index, as before.
     *
     * [checked], when given, is the state to save instead of the opposite of the stored one; if it is stored already,
     * nothing is written.
     *
     * @return the fill written and the item's NEW checked state, or null when nothing was toggled.
     */
    suspend fun toggleItem(
        checklistId: Long,
        fillId: Long?,
        itemIndex: Int,
        itemId: String? = null,
        checked: Boolean? = null,
    ): WidgetToggleResult? {
        val actualFillId = fillId ?: createDefaultFill(checklistId) ?: return null
        val fill = fillDao.getById(actualFillId) ?: return null

        val index = resolveToggleIndex(fill.items, itemId, itemIndex) ?: return null

        val updatedItems = fill.items.toMutableList()
        val currentItem = updatedItems[index]
        val nowChecked = checked ?: !currentItem.checked
        if (nowChecked == currentItem.checked) return WidgetToggleResult(actualFillId, nowChecked, changed = false)
        updatedItems[index] = reminderScheduler.applyItemCheck(
            checklistId = checklistId,
            fillId = actualFillId,
            item = currentItem,
            checked = nowChecked,
            nowMillis = System.currentTimeMillis(),
        )

        val updatedFill = fill.copy(items = updatedItems)
        fillDao.insert(updatedFill)

        return WidgetToggleResult(fillId = actualFillId, checked = nowChecked)
    }

    /**
     * Create a default fill for checklist if it doesn't exist.
     * Returns the fill ID.
     */
    private suspend fun createDefaultFill(checklistId: Long): Long? {
        val checklist = checklistDao.getById(checklistId) ?: return null

        // Check if default fill already exists
        val existingFill = fillDao.getDefaultFillByChecklistId(checklistId)
        if (existingFill != null) return existingFill.id

        // Create new default fill from template items
        val newFill = ChecklistFillEntity(
            checklistId = checklistId,
            name = "Default",
            coverImagePath = null,
            items = checklist.items.map { templateItem ->
                ChecklistFillItem(
                    text = templateItem.text,
                    checked = false,
                    note = null
                )
            },
            createdAt = System.currentTimeMillis(),
            isDefault = true
        )

        return fillDao.insert(newFill)
    }
}

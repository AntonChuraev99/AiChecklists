package com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.currentTimeMillis
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.returnsAfterTick
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.applyItemCheck
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.cancelItemAlarms
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What [ItemCheckWriter.setChecked] did. */
enum class ItemCheckOutcome {
    /** The item now carries the requested state. */
    Written,

    /** The item already carried it (double tap, a stale row) — nothing written, nothing logged. */
    Unchanged,

    /** `autoDeleteCompleted`: the checked item left the fill and the template. */
    AutoDeleted,
}

/**
 * The ONE tick write of the v2 surfaces — the Inbox and the Home desk (FEATURE_SPEC §11.2, "the same
 * write as Inbox"). Lifted out of `InboxViewModel.setTaskChecked` unchanged, so the two hosts cannot
 * drift:
 * - the tick itself is the shared `applyItemCheck`: checking cancels the alarms and keeps the reminder
 *   fields, unchecking arms them again; surfaces hide the reminder of a checked item;
 * - `completedAt` follows `withChecked(checked, now)`;
 * - `autoDeleteCompleted` removes a checked row from the default fill AND the template (the pair rule
 *   of `.claude/rules/checklist-domain.md`); a non-default fill has no template mirror, so there the
 *   item is only checked, and so is a repeating task that comes back on its next day;
 * - `item_checked` / `item_unchecked` and `fill_completed` carry the Inbox's param shapes, plus an
 *   optional `surface` (FEATURE_SPEC §12) so the desk stays in the same series.
 *
 * A write reads the whole fill and puts it back whole, so the writes of every host go one after another, in
 * the order of the taps: two at once would each keep only their own tick.
 *
 * Throws on a missing checklist / fill / item or a failed write: the caller logs and tells the user.
 *
 * @param clock injectable for tests; production passes the wall clock.
 */
class ItemCheckWriter(
    private val repository: ChecklistRepository,
    private val reminderScheduler: ChecklistReminderScheduler,
    private val analytics: AnalyticsTracker,
    private val logger: AppLogger,
    private val clock: () -> Long = ::currentTimeMillis,
) {

    /**
     * @param fillId the fill holding the item; `null` = the list's default fill (the Inbox).
     * @param source `AnalyticsParams.SOURCE` of the emitted events.
     * @param surface `surface` param of the emitted events, or null to omit it (the Inbox).
     * @param atMillis the moment of the tap; null = when the write begins.
     */
    suspend fun setChecked(
        checklistId: Long,
        fillId: Long?,
        itemId: String,
        checked: Boolean,
        source: String,
        surface: String? = null,
        atMillis: Long? = null,
    ): ItemCheckOutcome = writes.withLock {
        write(checklistId, fillId, itemId, checked, source, surface, atMillis ?: clock())
    }

    private suspend fun write(
        checklistId: Long,
        fillId: Long?,
        itemId: String,
        checked: Boolean,
        source: String,
        surface: String?,
        now: Long,
    ): ItemCheckOutcome {
        val checklist = repository.getChecklistById(checklistId)
            ?: error("Checklist $checklistId not found")
        val fill = if (fillId != null) {
            repository.getFillById(fillId)
        } else {
            repository.getDefaultFillByChecklistId(checklistId).first()
        } ?: error("Fill ${fillId ?: "default"} of checklist $checklistId not found")
        val target = fill.items.firstOrNull { it.id == itemId }
            ?: error("Item $itemId not found in fill ${fill.id}")
        if (target.checked == checked) return ItemCheckOutcome.Unchanged

        // A repeating task is done for its day only: deleting it would take its next days away too.
        if (checked && checklist.autoDeleteCompleted && fill.isDefault && !target.returnsAfterTick(now)) {
            reminderScheduler.cancelItemAlarms(checklistId, fill.id, target)
            deleteCheckedItem(checklist, fill, target, source)
            return ItemCheckOutcome.AutoDeleted
        }
        val updated = reminderScheduler.applyItemCheck(checklistId, fill.id, target, checked, now)
        val updatedItems = fill.items.map { item -> if (item.id == itemId) updated else item }
        repository.updateFill(fill.copy(items = updatedItems))
        trackChecked(checklistId, checked, updatedItems, source, surface)
        return ItemCheckOutcome.Written
    }

    /**
     * Template-row matching is the detail screen's: the stable link first, text only as the legacy
     * fallback. When neither matches, the template row is left in place and logged.
     */
    private suspend fun deleteCheckedItem(
        checklist: Checklist,
        fill: ChecklistFill,
        target: ChecklistFillItem,
        source: String,
    ) {
        val removedTemplateId = target.templateItemId
            ?: checklist.items.firstOrNull { !it.isFolder && it.text == target.text }?.id
        if (removedTemplateId == null) {
            logger.warning(TAG, "auto-delete of task ${target.id}: no template row matched — template left intact")
        }
        repository.updateFill(fill.copy(items = fill.items.filterNot { it.id == target.id }))
        repository.updateChecklistTemplate(
            checklist.copy(items = checklist.items.filterNot { it.id == removedTemplateId }),
        )
        analytics.event(
            AnalyticsEvents.Item.AUTO_DELETED,
            mapOf(
                AnalyticsParams.CHECKLIST_ID to checklist.id.toString(),
                AnalyticsParams.SOURCE to source,
            ),
        )
    }

    /**
     * Same events, same param shapes, as `ChecklistDetailViewModel.updateItemChecked`: PROGRESS is the
     * share of checked rows across the WHOLE fill (folder mirror rows included).
     */
    private fun trackChecked(
        checklistId: Long,
        checked: Boolean,
        items: List<ChecklistFillItem>,
        source: String,
        surface: String?,
    ) {
        val totalItems = items.size
        val checkedCount = items.count { it.checked }
        val progress = if (totalItems > 0) "${checkedCount * 100 / totalItems}" else "0"
        analytics.event(
            if (checked) AnalyticsEvents.Item.CHECKED else AnalyticsEvents.Item.UNCHECKED,
            buildMap {
                put(AnalyticsParams.CHECKLIST_ID, checklistId.toString())
                put(AnalyticsParams.PROGRESS, progress)
                put(AnalyticsParams.SOURCE, source)
                if (surface != null) put(AnalyticsEvents.Desk.PARAM_SURFACE, surface)
            },
        )
        if (checked && totalItems > 0 && checkedCount == totalItems) {
            analytics.event(
                AnalyticsEvents.Checklist.FILL_COMPLETED,
                mapOf(
                    AnalyticsParams.CHECKLIST_ID to checklistId.toString(),
                    AnalyticsParams.ITEM_COUNT to totalItems.toString(),
                    AnalyticsParams.SOURCE to source,
                ),
            )
        }
    }

    private companion object {
        const val TAG = "ItemCheckWriter"

        /** Shared by the hosts, each of which has its own writer: the list, the desk, "My day", a notification. */
        val writes = Mutex()
    }
}

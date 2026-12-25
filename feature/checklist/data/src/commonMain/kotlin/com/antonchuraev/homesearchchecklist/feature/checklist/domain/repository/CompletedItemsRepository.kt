package com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import kotlinx.coroutines.flow.Flow

/**
 * One checked item with a completion time, and where it lives.
 *
 * @property completedAt the item's `completedAt` as stored — it MAY be later than now (another
 *   device's clock ran ahead); the desk reads such a value as now (FEATURE_SPEC §4.1, §11.4).
 */
data class CompletedFillItem(
    val checklistId: Long,
    val fillId: Long,
    val isDefaultFill: Boolean,
    val item: ChecklistFillItem,
    val completedAt: Long,
)

/**
 * The desk's second input stream (FEATURE_SPEC §4.1 "completed stream"): checked items with a
 * `completedAt` from EVERY fill — default and additional — of every live checklist.
 *
 * Its own interface rather than a member of [ChecklistRepository]: it is a desk read model, and adding
 * it there would force a stub into every test fake of that interface.
 */
interface CompletedItemsRepository {

    /**
     * Emits on every write to the fills or checklists tables: every checked item whose `completedAt` is
     * at or after [sinceMillis] (normally the start of the local day). Items completed "in the future"
     * are INCLUDED, not dropped — the clamp to now is the reader's rule. Legacy checked items without a
     * `completedAt` are never included ("done long ago").
     *
     * Re-subscribe with a new [sinceMillis] when the local day changes.
     */
    fun observeItemsCompletedSince(sinceMillis: Long): Flow<List<CompletedFillItem>>
}

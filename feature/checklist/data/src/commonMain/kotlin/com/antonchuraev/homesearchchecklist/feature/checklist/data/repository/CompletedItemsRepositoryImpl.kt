package com.antonchuraev.homesearchchecklist.feature.checklist.data.repository

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistFillEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.DeskDao
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.CompletedFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.CompletedItemsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

internal class CompletedItemsRepositoryImpl(
    private val deskDao: DeskDao,
    private val logger: AppLogger,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : CompletedItemsRepository {

    override fun observeItemsCompletedSince(sinceMillis: Long): Flow<List<CompletedFillItem>> =
        deskDao.observeFillsWithCompletions()
            .map { fills -> filterItemsCompletedSince(fills, sinceMillis) }
            .distinctUntilChanged()
            // Decoding every fill is the cost the SPEC Risks name ("Today reads every list") — off main.
            .flowOn(dispatcher)
            // NOT caught here: a corrupt fill row throws while Room maps the cursor, and swallowing it
            // into an empty list would end the flow and freeze "done today" at 0 with no way back. The
            // failure reaches the collector, which logs it and shows the tile's Error + Retry
            // (FEATURE_SPEC §8 "Read failure"); Retry re-subscribes. The log line here names the stream.
            .catch { e ->
                logger.error(TAG, "completed stream failed: ${e.message}", e)
                throw e
            }

    private companion object {
        const val TAG = "CompletedItems"
    }
}

/**
 * The completed-stream filter (FEATURE_SPEC §4.1): checked items whose `completedAt` is at or after
 * [sinceMillis], from every fill given. Future values are kept (the reader clamps them to now); a
 * checked item without `completedAt` (legacy, AI-prefilled) and an unchecked item are dropped.
 * Output order: fills in input order, items in fill order.
 */
internal fun filterItemsCompletedSince(
    fills: List<ChecklistFillEntity>,
    sinceMillis: Long,
): List<CompletedFillItem> = fills.flatMap { fill ->
    fill.items.mapNotNull { item ->
        val completedAt = item.completedAt
        if (item.checked && completedAt != null && completedAt >= sinceMillis) {
            CompletedFillItem(
                checklistId = fill.checklistId,
                fillId = fill.id,
                isDefaultFill = fill.isDefault,
                item = item,
                completedAt = completedAt,
            )
        } else {
            null
        }
    }
}

package com.antonchuraev.homesearchchecklist.feature.home.presentation

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** [fills] by checklist id; null = the list has no default fill yet. */
internal data class ListsWithFills(val lists: List<Checklist>, val fills: Map<Long, ChecklistFill?>)

/**
 * Each list with its default fill, the fills subscribed to once per SET of lists.
 *
 * Every write to an item touches the parent's `updatedAt`, so the lists emit on every tick. A plain
 * `flatMapLatest` over them would re-read and re-parse the fill of every list each time.
 * A list that has just joined waits for its fill. Never completes.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun Flow<List<Checklist>>.withDefaultFills(repository: ChecklistRepository): Flow<ListsWithFills> = channelFlow {
    val lists = MutableStateFlow<List<Checklist>?>(null)
    // Fails the whole flow when the source fails, so a `catch` after it still hears of it.
    launch { this@withDefaultFills.collect { lists.value = it } }
    val fills = lists.filterNotNull()
        .map { all -> all.mapTo(LinkedHashSet()) { it.id } }
        .distinctUntilChanged()
        .flatMapLatest { ids ->
            // An empty combine never emits.
            if (ids.isEmpty()) {
                flowOf(emptyMap())
            } else {
                combine(ids.map { id -> repository.getDefaultFillByChecklistId(id).map { id to it } }) { it.toMap() }
            }
        }
    combine(lists.filterNotNull(), fills) { all, byId ->
        ListsWithFills(all, byId).takeIf { all.all { it.id in byId } }
    }.filterNotNull().collect { send(it) }
}

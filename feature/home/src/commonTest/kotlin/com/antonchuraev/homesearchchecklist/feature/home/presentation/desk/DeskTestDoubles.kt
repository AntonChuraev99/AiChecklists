package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistFillEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.DeskDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.DeskStateEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.DeskTileEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

internal class RecordingAnalytics : AnalyticsTracker {
    val events = mutableListOf<Pair<String, Map<String, Any>>>()
    val userProperties = mutableListOf<Map<String, Any>>()
    override fun setUserId(userId: String) = Unit
    override fun setUserProperties(properties: Map<String, Any>) { userProperties += properties }
    override fun screenView(name: String) = Unit
    override fun event(name: String, params: Map<String, Any>) { events += name to params }
}

internal class RecordingLogger : AppLogger {
    val errors = mutableListOf<String>()
    val warnings = mutableListOf<String>()
    override fun debug(tag: String, message: String) = Unit
    override fun info(tag: String, message: String) = Unit
    override fun warning(tag: String, message: String) { warnings += message }
    override fun error(tag: String, message: String, throwable: Throwable?) { errors += message }
}

/** In-memory [DeskDao]: REPLACE-by-id inserts, autoincrement ids, like Room. */
internal class FakeDeskDao : DeskDao {
    val tiles = MutableStateFlow<List<DeskTileEntity>>(emptyList())
    val state = MutableStateFlow<DeskStateEntity?>(null)
    private var nextId = 1L

    override fun observeTiles(): Flow<List<DeskTileEntity>> = tiles
    override suspend fun getTiles(): List<DeskTileEntity> = tiles.value.sortedWith(compareBy({ it.position }, { it.id }))
    override suspend fun insertTiles(tiles: List<DeskTileEntity>): List<Long> {
        val withIds = tiles.map { t -> if (t.id == 0L) t.copy(id = nextId++) else t.also { nextId = maxOf(nextId, it.id + 1) } }
        val byId = this.tiles.value.associateBy { it.id }.toMutableMap()
        withIds.forEach { byId[it.id] = it }
        this.tiles.value = byId.values.sortedWith(compareBy({ it.position }, { it.id }))
        return withIds.map { it.id }
    }
    override suspend fun deleteAllTiles() { tiles.value = emptyList() }
    override suspend fun updateResolvedBinding(id: Long, checklistId: Long?, fillId: Long?) = Unit
    override fun observeState(): Flow<DeskStateEntity?> = state
    override suspend fun getState(): DeskStateEntity? = state.value
    override suspend fun upsertState(state: DeskStateEntity) { this.state.value = state }
    override suspend fun markSyncedIfUnchanged(readUpdatedAt: Long, pushedAt: Long, userId: String): Int = 0
    override suspend fun updatePushedTile(tileKey: String, rawJson: String, checklistCloudId: String?, fillCloudId: String?) = Unit
    override fun observeFillsWithCompletions(): Flow<List<ChecklistFillEntity>> = flowOf(emptyList())
}

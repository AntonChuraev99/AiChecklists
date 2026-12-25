package com.antonchuraev.homesearchchecklist.feature.checklist.data.db

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow

/**
 * Home desk tables (FEATURE_SPEC §5.1). Multi-statement edits (an op rewrites positions AND bumps
 * `desk_state`) run inside [ChecklistTransactionRunner] so observers see one post-commit emission.
 */
@Dao
interface DeskDao {

    @Query("SELECT * FROM desk_tile ORDER BY position ASC, id ASC")
    fun observeTiles(): Flow<List<DeskTileEntity>>

    @Query("SELECT * FROM desk_tile ORDER BY position ASC, id ASC")
    suspend fun getTiles(): List<DeskTileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTiles(tiles: List<DeskTileEntity>): List<Long>

    @Query("DELETE FROM desk_tile")
    suspend fun deleteAllTiles()

    /** Binding resolution after a checklist pull: a synced cloud id found its local row. */
    @Query("UPDATE desk_tile SET checklist_id = :checklistId, fill_id = :fillId WHERE id = :id")
    suspend fun updateResolvedBinding(id: Long, checklistId: Long?, fillId: Long?)

    @Query("SELECT * FROM desk_state WHERE id = 1")
    fun observeState(): Flow<DeskStateEntity?>

    @Query("SELECT * FROM desk_state WHERE id = 1")
    suspend fun getState(): DeskStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertState(state: DeskStateEntity)

    /**
     * Marks the desk SYNCED only if no local edit landed while the push was in flight: an edit bumps
     * `updated_at`, so the push that read [readUpdatedAt] no longer matches and the row stays
     * PENDING_UPLOAD for the next push. On a match `updated_at` becomes [pushedAt], the `updatedAt`
     * the document was written with. Returns the number of rows changed (0 or 1).
     */
    @Query(
        "UPDATE desk_state SET sync_status = 0, user_id = :userId, updated_at = :pushedAt, " +
            "last_remote_updated_at = :pushedAt " +
            "WHERE id = 1 AND updated_at = :readUpdatedAt AND sync_status = 1",
    )
    suspend fun markSyncedIfUnchanged(readUpdatedAt: Long, pushedAt: Long, userId: String): Int

    /** After a successful push the stored raw object becomes what the cloud now holds. */
    @Query(
        "UPDATE desk_tile SET raw_json = :rawJson, checklist_cloud_id = :checklistCloudId, " +
            "fill_cloud_id = :fillCloudId WHERE tile_key = :tileKey",
    )
    suspend fun updatePushedTile(tileKey: String, rawJson: String, checklistCloudId: String?, fillCloudId: String?)

    /**
     * Every fill of every LIVE checklist whose items JSON mentions `completedAt` — the source of the
     * desk's "done today" (FEATURE_SPEC §4.1, completed stream). ALL fills, default and additional, so
     * a tick in a non-default fill counts.
     *
     * The LIKE is only a cheap pre-filter: items live in one JSON column, so the real test (checked,
     * `completedAt` inside the window) runs after decoding, in `filterItemsCompletedSince`. A fill
     * whose items never carried the key (every legacy row) is not decoded at all.
     */
    @Query(
        "SELECT f.* FROM checklist_fills AS f INNER JOIN checklists AS c ON c.id = f.checklistId " +
            "WHERE c.isDeleted = 0 AND f.isDeleted = 0 AND f.items LIKE '%completedAt%'",
    )
    fun observeFillsWithCompletions(): Flow<List<ChecklistFillEntity>>
}

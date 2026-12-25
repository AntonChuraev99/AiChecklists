package com.antonchuraev.homesearchchecklist.feature.checklist.data.db

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Update
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistRepeatInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import kotlinx.coroutines.flow.Flow

@Dao
interface ChecklistDao {
    @Query("SELECT * FROM checklists WHERE isDeleted = 0 ORDER BY position ASC")
    fun observeChecklists(): Flow<List<ChecklistEntity>>

    /**
     * Crash-tolerant variant of [observeChecklists] used by the public `checklists` stream.
     *
     * Returns raw, nullable [ChecklistRow]s so a single corrupt row (NULL `name`/`items`, or invalid
     * `items` JSON) can never throw during cursor mapping and take down every collector — the prod
     * web-origin infinite-spinner incident. The safe raw→domain recovery lives in
     * [ChecklistRow.toChecklistSafe]. Keep the WHERE/ORDER identical to [observeChecklists].
     */
    @Query("SELECT * FROM checklists WHERE isDeleted = 0 ORDER BY position ASC")
    fun observeChecklistRows(): Flow<List<ChecklistRow>>

    // ─── Projects (everything except the system Inbox) ───
    //
    // These are ADDITIVE siblings of the queries above, deliberately NOT a `AND isInbox = 0` patch
    // on them: [observeChecklists] / [observeChecklistRows] / [getAllActive] /
    // [getAllOrderedByPosition] are what the CONTROL arm of the nav experiment runs on, and touching
    // their WHERE clause would change the SQL, the query plan, the exported schema and every DAO
    // test for control too — which invalidates the A/B comparison.
    //
    // In the control arm no row ever has isInbox = 1, so these return exactly the same data as their
    // unfiltered twins.

    /**
     * [observeChecklistRows] minus the system Inbox — backs `ChecklistRepository.projects`.
     * Keep the ORDER identical to [observeChecklistRows] so the Projects list order is unchanged.
     */
    @Query("SELECT * FROM checklists WHERE isDeleted = 0 AND isInbox = 0 ORDER BY position ASC")
    fun observeProjectRows(): Flow<List<ChecklistRow>>

    /**
     * Entity-typed twin of [observeProjectRows], for the Android home-screen widget, which reads the
     * DAO directly and therefore never sees a repository-level filter. Without it the widget
     * configuration screen would happily let a user bind the system Inbox to a widget.
     */
    @Query("SELECT * FROM checklists WHERE isDeleted = 0 AND isInbox = 0 ORDER BY position ASC")
    fun observeProjects(): Flow<List<ChecklistEntity>>

    /**
     * [getAllOrderedByPosition] minus the system Inbox — used by position re-indexing so the
     * Projects order stays dense even though the Inbox's own `position` is allowed to drift.
     */
    @Query("SELECT * FROM checklists WHERE isDeleted = 0 AND isInbox = 0 ORDER BY position ASC")
    suspend fun getAllProjectsOrderedByPosition(): List<ChecklistEntity>

    /**
     * The single system-Inbox row, or null before it has been created.
     * `LIMIT 1` is a safety net: the Inbox is created idempotently, but a cross-device sync race
     * could in principle land two flagged rows and this must still resolve to one.
     */
    @Query("SELECT * FROM checklists WHERE isInbox = 1 AND isDeleted = 0 LIMIT 1")
    suspend fun getInbox(): ChecklistEntity?

    @Query("SELECT * FROM checklists WHERE id = :id AND isDeleted = 0")
    suspend fun getById(id: Long): ChecklistEntity?

    @Query("SELECT * FROM checklists WHERE id = :id")
    fun observeChecklistById(id: Long): Flow<ChecklistEntity?>

    // ─── Sync ───

    @Query("SELECT * FROM checklists WHERE syncStatus != 0")
    suspend fun getPendingSync(): List<ChecklistEntity>

    @Query("SELECT * FROM checklists WHERE cloudId = :cloudId")
    suspend fun getByCloudId(cloudId: String): ChecklistEntity?

    /**
     * Cloud IDs of all locally-synced checklists (syncStatus == SYNCED).
     * Used by pull reconciliation to detect rows that were hard-deleted in
     * Firestore on another device: SYNCED locally but absent from the cloud
     * fetch => stale => remove locally. Deliberately excludes PENDING_UPLOAD(1)
     * and PENDING_DELETE(2) so local-only changes are never reconciled away.
     */
    @Query("SELECT cloudId FROM checklists WHERE syncStatus = 0 AND cloudId IS NOT NULL")
    suspend fun getSyncedCloudIds(): List<String>

    @Query("UPDATE checklists SET syncStatus = :status WHERE id = :id")
    suspend fun updateSyncStatus(id: Long, status: Int)

    @Query("UPDATE checklists SET syncStatus = :status, updatedAt = :updatedAt WHERE id = :id")
    suspend fun markSynced(id: Long, status: Int = 0, updatedAt: Long)

    @Query("UPDATE checklists SET userId = :userId WHERE userId IS NULL")
    suspend fun assignUserIdToAll(userId: String)

    /**
     * Assigns a cloudId to a single row. Used by the sync push to backfill legacy
     * checklists created before cloud sync existed: cloudId is a nullable column, and
     * such rows were silently skipped at upload time, so they never reached Firestore.
     */
    @Query("UPDATE checklists SET cloudId = :cloudId WHERE id = :id")
    suspend fun assignCloudId(id: Long, cloudId: String)

    @Query("SELECT * FROM checklists WHERE isDeleted = 0 ORDER BY position ASC")
    suspend fun getAllActive(): List<ChecklistEntity>

    @Query("UPDATE checklists SET isDeleted = 1, syncStatus = 2, updatedAt = :updatedAt WHERE id = :id")
    suspend fun softDelete(id: Long, updatedAt: Long)

    /** Lists the user has deleted whose rows, and fills, are still here until a sync removes them. */
    @Query("SELECT id FROM checklists WHERE isDeleted = 1")
    suspend fun getDeletedIds(): List<Long>

    /**
     * Marks a checklist dirty (PENDING_UPLOAD) and bumps its updatedAt without touching
     * any content. Used when a child fill changes in a way that must propagate through
     * the parent's Firestore document (e.g. a whole fill deleted): fills are embedded in
     * the checklist document, so the parent must be re-uploaded with a newer timestamp
     * for other devices' Last-Write-Wins merge to pick up the change. Skips rows already
     * pending delete (syncStatus = 2) so a queued deletion is never resurrected.
     */
    @Query("UPDATE checklists SET syncStatus = 1, updatedAt = :updatedAt WHERE id = :id AND syncStatus != 2")
    suspend fun touchForSync(id: Long, updatedAt: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(checklist: ChecklistEntity): Long

    @Update
    suspend fun update(checklist: ChecklistEntity)

    @Query("DELETE FROM checklists WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("UPDATE checklists SET separateCompleted = :value WHERE id = :id")
    suspend fun setSeparateCompleted(id: Long, value: Boolean)

    @Query("UPDATE checklists SET autoDeleteCompleted = :value WHERE id = :id")
    suspend fun setAutoDeleteCompleted(id: Long, value: Boolean)

    @Query("UPDATE checklists SET foldersEnabled = :value WHERE id = :id")
    suspend fun setFoldersEnabled(id: Long, value: Boolean)

    /**
     * The one write of the project's colour and emoji. A null removes a choice that is there and stays
     * NULL where there was none, so setting only the emoji never tells other devices that the colour
     * was taken off (see `ProjectAppearanceColumns.kt`). Marks the row for sync in the same statement;
     * a list waiting for deletion is not touched.
     */
    @Query("""
        UPDATE checklists
        SET colorIndex = COALESCE(:colorIndex, CASE WHEN colorIndex IS NULL THEN NULL ELSE $CLEARED_COLOR_INDEX END),
            emoji = COALESCE(:emoji, CASE WHEN emoji IS NULL THEN NULL ELSE '$CLEARED_EMOJI' END),
            syncStatus = 1,
            updatedAt = :updatedAt
        WHERE id = :id AND syncStatus != 2
    """)
    suspend fun updateAppearance(id: Long, colorIndex: Int?, emoji: String?, updatedAt: Long): Int

    @Query("UPDATE checklists SET position = :position WHERE id = :id")
    suspend fun updatePosition(id: Long, position: Int)

    @Query("UPDATE checklists SET position = position + 1")
    suspend fun incrementAllPositions()

    @Query("SELECT * FROM checklists WHERE isDeleted = 0 ORDER BY position ASC")
    suspend fun getAllOrderedByPosition(): List<ChecklistEntity>

    // ─── One-shot reminders ───

    @Query("UPDATE checklists SET reminderAt = :reminderAt WHERE id = :id")
    suspend fun updateReminder(id: Long, reminderAt: Long?)

    @Query("UPDATE checklists SET reminderFullScreen = :fullScreen WHERE id = :id")
    suspend fun updateReminderFullScreen(id: Long, fullScreen: Boolean)

    @Query("SELECT COUNT(*) FROM checklists WHERE isDeleted = 0 AND reminderAt IS NOT NULL AND reminderAt > :nowMillis")
    suspend fun countActiveReminders(nowMillis: Long): Int

    @Query("SELECT id, name, reminderAt FROM checklists WHERE isDeleted = 0 AND reminderAt IS NOT NULL AND reminderAt > :nowMillis")
    suspend fun getActiveReminders(nowMillis: Long): List<ChecklistReminderInfo>

    // ─── Independent repeat schedule ───

    @Query("""
        UPDATE checklists
        SET repeatRule = :repeatRuleJson,
            repeatTimeOfDayMinutes = :timeMinutes,
            repeatNextAt = :nextAt,
            repeatOccurrenceCount = 0
        WHERE id = :id
    """)
    suspend fun setRepeatSchedule(id: Long, repeatRuleJson: String?, timeMinutes: Int?, nextAt: Long?)

    @Query("""
        UPDATE checklists
        SET repeatNextAt = :nextAt, repeatOccurrenceCount = :newCount
        WHERE id = :id
    """)
    suspend fun advanceRepeatSchedule(id: Long, nextAt: Long?, newCount: Int)

    @Query("""
        UPDATE checklists
        SET repeatRule = NULL, repeatTimeOfDayMinutes = NULL, repeatNextAt = NULL, repeatOccurrenceCount = 0
        WHERE id = :id
    """)
    suspend fun clearRepeatSchedule(id: Long)

    @Query("SELECT COUNT(*) FROM checklists WHERE isDeleted = 0 AND repeatRule IS NOT NULL AND repeatNextAt IS NOT NULL")
    suspend fun countActiveRepeatSchedules(): Int

    @Query("""
        SELECT id, name, repeatNextAt, repeatRule, repeatOccurrenceCount
        FROM checklists
        WHERE isDeleted = 0
          AND repeatNextAt IS NOT NULL
          AND repeatRule IS NOT NULL
          AND repeatNextAt > :nowMillis
    """)
    suspend fun getActiveRepeatSchedules(nowMillis: Long): List<ChecklistRepeatInfo>

    @Query("""
        SELECT id, name, repeatNextAt, repeatRule, repeatOccurrenceCount
        FROM checklists
        WHERE isDeleted = 0
          AND repeatNextAt IS NOT NULL
          AND repeatRule IS NOT NULL
          AND repeatNextAt <= :nowMillis
    """)
    suspend fun getPastDueRepeatSchedules(nowMillis: Long): List<ChecklistRepeatInfo>

    // ─── Weekly mode ───

    @Query("SELECT COUNT(*) FROM checklists WHERE isDeleted = 0 AND viewMode = 'Weekly'")
    suspend fun getWeeklyChecklistCount(): Int

    @Query("SELECT COUNT(*) FROM checklists WHERE isDeleted = 0 AND viewMode = 'Weekly'")
    fun observeWeeklyChecklistCount(): Flow<Int>
}

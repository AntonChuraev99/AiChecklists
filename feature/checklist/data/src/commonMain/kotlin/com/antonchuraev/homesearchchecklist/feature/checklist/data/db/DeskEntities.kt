package com.antonchuraev.homesearchchecklist.feature.checklist.data.db

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * One tile of the Home desk (database version 20, FEATURE_SPEC §5.1 —
 * `docs/designs/home-desk-2026-11-27/FEATURE_SPEC.md`).
 *
 * The typed columns are a DECODED VIEW for queries and rendering. [rawJson] is the tile's JSON object
 * exactly as last received from the cloud (or as first written locally) and is the base of every push:
 * the sync layer overlays the modelled keys on it, so an unknown kind AND unknown fields of a known kind
 * from a newer build survive an edit by this one.
 *
 * [kind] / [size] are raw strings, not enums, for the same reason: a newer build's kind must round-trip.
 *
 * Bindings: [bindingType] is `none` | `checklist` | `example` ([DESK_BINDING_NONE] …).
 * - `checklist` with a non-null [checklistId] → a resolved local list (it may since have been deleted:
 *   the caller renders `SourceGone`, never removes the tile);
 * - `checklist` with a null [checklistId] and a [checklistCloudId] → arrived through sync, not pulled on
 *   this device yet (`PendingChecklist`);
 * - `checklist` with [checklistId] set but [fillId] null while [fillCloudId] is set → the list is here,
 *   the bound additional fill is not: ALSO `PendingChecklist`, never the default fill
 *   (`DeskTileEntity.isBindingUnresolved()` covers both halves);
 * - `example` → [templateId] is the bundled template behind a virtual Example.
 *
 * No foreign key to `checklists`: a deleted list must surface as `SourceGone`, not cascade a tile away.
 */
@Entity(
    tableName = "desk_tile",
    indices = [Index(value = ["tile_key"], unique = true)],
)
data class DeskTileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    /** The synced `DeskTileSyncData.id`, client-generated at creation, unique per desk. */
    @ColumnInfo(name = "tile_key") val tileKey: String,
    val kind: String,
    val size: String,
    @ColumnInfo(name = "raw_json", defaultValue = "'{}'") val rawJson: String = "{}",
    val position: Int,
    @ColumnInfo(name = "brief_slot") val briefSlot: Int? = null,
    @ColumnInfo(name = "binding_type") val bindingType: String = DESK_BINDING_NONE,
    @ColumnInfo(name = "checklist_id") val checklistId: Long? = null,
    @ColumnInfo(name = "fill_id") val fillId: Long? = null,
    @ColumnInfo(name = "checklist_cloud_id") val checklistCloudId: String? = null,
    @ColumnInfo(name = "fill_cloud_id") val fillCloudId: String? = null,
    @ColumnInfo(name = "template_id") val templateId: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

const val DESK_BINDING_NONE: String = "none"
const val DESK_BINDING_CHECKLIST: String = "checklist"
const val DESK_BINDING_EXAMPLE: String = "example"

/**
 * The desk as a synced unit — exactly one row, [id] = [DESK_STATE_ID] (FEATURE_SPEC §5.1).
 *
 * Its existence replaces a `desk_seeded` flag: no row = never seeded on this device.
 *
 * Sync columns follow the checklist pattern at the level of the whole desk (the synced unit is ONE
 * Firestore document, so there are no per-tile sync status or tombstones):
 * @property userId Firebase uid the layout was last synced for; null = guest.
 * @property updatedAt LWW key, bumped by every local edit; also the `updatedAt` of the pushed document.
 * @property syncStatus [com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.SyncStatus]
 *   SYNCED / PENDING_UPLOAD.
 * @property briefEnabled the Morning brief switch — travels with the layout.
 * @property editedSinceSeed false while the layout is the untouched default / onboarding seed; decides
 *   the first-sign-in reconcile (adopt silently vs adopt + Undo).
 * @property lastRemoteUpdatedAt `updatedAt` of the last remote document applied — diagnostics and the
 *   listener echo filter.
 */
@Entity(tableName = "desk_state")
data class DeskStateEntity(
    @PrimaryKey val id: Int = DESK_STATE_ID,
    @ColumnInfo(name = "user_id") val userId: String? = null,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "sync_status") val syncStatus: Int,
    @ColumnInfo(name = "brief_enabled") val briefEnabled: Boolean = true,
    @ColumnInfo(name = "edited_since_seed") val editedSinceSeed: Boolean = false,
    @ColumnInfo(name = "last_remote_updated_at") val lastRemoteUpdatedAt: Long = 0L,
)

const val DESK_STATE_ID: Int = 1

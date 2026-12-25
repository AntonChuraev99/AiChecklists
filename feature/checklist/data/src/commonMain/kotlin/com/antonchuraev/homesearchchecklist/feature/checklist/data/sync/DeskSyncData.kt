package com.antonchuraev.homesearchchecklist.feature.checklist.data.sync

import kotlinx.serialization.Serializable

/**
 * The Home desk layout as ONE Firestore document: `users/{firebaseUid}/desk/main` — the same
 * account-scoped parent (`users/{google_uid}`) the checklists live under. Contract for the platform
 * data sources (Android manual map, React web app Firebase JS); see
 * `docs/designs/home-desk-2026-11-27/FEATURE_SPEC.md` §5.4.
 *
 * One document, not one per tile: a single edit (move) rewrites the order of many tiles, and a
 * layout is only meaningful as a whole — per-tile documents would sync half-applied reorders (the
 * race checklist reorder already hit). Last write wins on [updatedAt] for the WHOLE document.
 *
 * Every field defaulted, appended at the end only: older builds and absent keys must keep decoding.
 * The Android map MUST carry every top-level field in BOTH directions (`toMap` and `toDeskSyncData`).
 *
 * **Forward compatibility is a storage rule, not a decode rule.** A reader must never drop or truncate
 * what a newer writer put here:
 * - each tile's JSON object is stored verbatim in `desk_tile.raw_json`, and a push MERGES the fields
 *   this build models over that stored object instead of rebuilding the tile from typed columns — so
 *   an unknown kind and unknown fields of a known kind both survive an edit by an older client;
 * - the document is written with a merge-set, so an unknown top-level key survives on the server.
 *
 * @property schemaVersion [DESK_SYNC_SCHEMA_VERSION] of the writer.
 * @property tilesJson JSON array of tile objects (the modelled subset is [DeskTileSyncData]), in desk
 *   order — always the FULL set, so a tile absent from it is deleted. A string for the same reason
 *   fills use `itemsJson`: one opaque field, no nested-map decoding on three platforms.
 * @property briefEnabled the Home settings switch (account-wide, travels with the layout).
 * @property updatedAt client epoch millis of the last local edit; the LWW key.
 * @property updatedByPlatform `android` / `web` / `ios` — diagnostics only, never read for logic.
 */
@Serializable
data class DeskSyncData(
    val schemaVersion: Int = DESK_SYNC_SCHEMA_VERSION,
    val tilesJson: String = "[]",
    val briefEnabled: Boolean = true,
    val updatedAt: Long = 0L,
    val updatedByPlatform: String? = null,
)

/**
 * The fields this build models of one tile inside [DeskSyncData.tilesJson] — a VIEW of the tile
 * object, never the whole of it: encode by overlaying these keys on the stored `raw_json`, never by
 * serialising this class alone (that would erase keys a newer build added). Bindings travel as CLOUD
 * ids — local Room ids differ per device. [kind] and [size] are the enum names as strings.
 *
 * @property id client-generated stable id (same generator family as item ids), unique per desk.
 * @property bindingType `none` | `checklist` | `example`.
 */
@Serializable
data class DeskTileSyncData(
    val id: String,
    val kind: String,
    val size: String,
    val briefSlot: Int? = null,
    val bindingType: String = "none",
    val checklistCloudId: String? = null,
    val fillCloudId: String? = null,
    val templateId: String? = null,
)

/** Bumped only on a breaking change of [DeskSyncData] / [DeskTileSyncData]. */
const val DESK_SYNC_SCHEMA_VERSION: Int = 1

package com.antonchuraev.homesearchchecklist.core.datastore.api

import kotlinx.coroutines.flow.Flow

/**
 * Per-device Home Deck flags (FEATURE_SPEC §5.2). The layout itself is in Room (`desk_tile` /
 * `desk_state`) and syncs; nothing here does.
 *
 * Reads never throw: an unreadable store degrades to the defaults below and is logged. Writes throw
 * on failure, so the caller decides whether the user has to be told.
 */
interface DeskPrefsRepository {

    /**
     * The brief-day key (days since epoch, 04:00 local boundary) of the last Morning brief
     * composition; 0 = never composed.
     */
    suspend fun getBriefDay(): Long
    suspend fun setBriefDay(briefDay: Long)

    /** The first tick from any surface happened — hides the "Tick the circle" hint. Default false. */
    val firstTickDone: Flow<Boolean>
    suspend fun markFirstTickDone()

    /** Glance "Match wallpaper": dynamic colour on API 31+. Default true. */
    val glanceMatchWallpaper: Flow<Boolean>
    suspend fun setGlanceMatchWallpaper(enabled: Boolean)

    /** The first-sign-in desk reconcile (§5.4) has completed for [uid]. Per uid, like `initialUploadGate`. */
    suspend fun isDeskInitialSyncDone(uid: String): Boolean
    suspend fun markDeskInitialSyncDone(uid: String)
}

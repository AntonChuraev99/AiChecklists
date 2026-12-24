package com.antonchuraev.homesearchchecklist.core.datastore.api

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Repository for persisting one-time UX hint states.
 *
 * Each hint is shown once (on first install or first upgrade that ships it)
 * and never again after the user dismisses or completes it.
 */
interface HintsRepository {
    /**
     * Emits `true` once the hamburger-pulse hint has been shown and
     * acknowledged (user completed 3 animation cycles or opened the drawer).
     * Defaults to `false` for new installs.
     * Never throws.
     */
    val hamburgerHintShown: Flow<Boolean>

    /** Mark the hamburger-pulse hint as permanently shown. Idempotent. */
    suspend fun markHamburgerHintShown()

    /**
     * Emits the lifetime number of times the user has dismissed the sync-account
     * banner. While the count is below the permanent-hide threshold the banner can
     * reappear after a process restart; once the user has dismissed it enough times
     * it is hidden forever. Defaults to `0` for new installs. Never throws.
     */
    val syncBannerDismissCount: Flow<Int>

    /** Increment the persistent sync-banner dismiss count by one. */
    suspend fun incrementSyncBannerDismissCount()

    /**
     * Emits `true` once a Telegram link was EVER observed on this device: the Telegram promo
     * banner is then gone for good, even after an unlink. Written by the Telegram link cache
     * writer, not by the Inbox. Defaults to `false`. Never throws.
     */
    val telegramPromoRetired: Flow<Boolean>

    /** Permanently retire the Telegram promo banner. Idempotent. */
    suspend fun markTelegramPromoRetired()

    // Home hints. Default bodies so that the test fakes of the older hints keep compiling.

    /** What is remembered about the Home hints. Never throws: an unreadable record has no group, so no hint shows. */
    val homeHints: Flow<HomeHintRecord> get() = flowOf(HomeHintRecord())

    /** One read-change-write at a time. Returns the stored result; throws when it could not be stored. */
    suspend fun updateHomeHints(transform: (HomeHintRecord) -> HomeHintRecord): HomeHintRecord = transform(HomeHintRecord())

    /** What has been offered on Home on the last day that had any offer. Never throws. */
    val homeOfferDay: Flow<HomeOfferDay> get() = flowOf(HomeOfferDay())

    /** Check-and-mark in one step: false = something else was offered [today]. Throws when it could not be stored. */
    suspend fun claimHomeOffer(offer: HomeOffer, today: Long): Boolean = true

    /** Marks without asking. Throws when it could not be stored. */
    suspend fun markHomeOffer(offer: HomeOffer, today: Long) = Unit
}

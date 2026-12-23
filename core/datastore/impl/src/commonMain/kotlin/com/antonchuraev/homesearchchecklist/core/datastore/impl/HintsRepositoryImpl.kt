package com.antonchuraev.homesearchchecklist.core.datastore.impl

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.core.datastore.api.HintsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeHintRecord
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeOffer
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeOfferDay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val TAG = "HintsRepository"
private const val KEY_HAMBURGER_HINT_SHOWN = "hamburger_hint_shown"
private const val KEY_TELEGRAM_PROMO_RETIRED = "telegram_promo_retired"
private const val KEY_SYNC_BANNER_DISMISS_COUNT = "sync_banner_dismiss_count"
private const val KEY_HOME_HINTS = "home_hints"
private const val KEY_HOME_OFFER_DAY = "home_offer_day"

class HintsRepositoryImpl(
    private val dataStore: AppDatastore,
    private val logger: AppLogger,
) : HintsRepository {

    override val hamburgerHintShown: Flow<Boolean> =
        dataStore.observeBoolean(KEY_HAMBURGER_HINT_SHOWN, defaultValue = false)

    override suspend fun markHamburgerHintShown() {
        dataStore.saveBoolean(KEY_HAMBURGER_HINT_SHOWN, true)
    }

    override val syncBannerDismissCount: Flow<Int> =
        dataStore.observeInt(KEY_SYNC_BANNER_DISMISS_COUNT, defaultValue = 0)

    override suspend fun incrementSyncBannerDismissCount() {
        // Read-modify-write is safe here: dismissing removes the banner from the UI immediately
        // (the in-memory session flag), so a second tap on the same banner cannot race this.
        val current = dataStore.observeInt(KEY_SYNC_BANNER_DISMISS_COUNT, defaultValue = 0).first()
        dataStore.saveInt(KEY_SYNC_BANNER_DISMISS_COUNT, current + 1)
    }

    override val telegramPromoRetired: Flow<Boolean> =
        dataStore.observeBoolean(KEY_TELEGRAM_PROMO_RETIRED, defaultValue = false)
            .catch { e ->
                // false = the promo may show again; the reason must reach the logs, not vanish.
                logger.error(TAG, "telegramPromoRetired read failed, assuming false: ${e.message}", e)
                emit(false)
            }

    override suspend fun markTelegramPromoRetired() {
        dataStore.saveBoolean(KEY_TELEGRAM_PROMO_RETIRED, true)
    }

    private val homeLock = Mutex()

    private fun storedHomeHints(): Flow<HomeHintRecord> = dataStore.observeString(KEY_HOME_HINTS, "").map(::decodeHomeHintRecord)

    private fun storedOfferDay(): Flow<HomeOfferDay> = dataStore.observeString(KEY_HOME_OFFER_DAY, "").map(::decodeHomeOfferDay)

    override val homeHints: Flow<HomeHintRecord> = storedHomeHints().catch { e ->
        logger.error(TAG, "home hints read failed, no hints: ${e.message}", e)
        emit(HomeHintRecord())
    }

    override suspend fun updateHomeHints(transform: (HomeHintRecord) -> HomeHintRecord): HomeHintRecord = homeLock.withLock {
        val before = storedHomeHints().first()
        transform(before).also { if (it != before) dataStore.saveString(KEY_HOME_HINTS, it.encode()) }
    }

    override val homeOfferDay: Flow<HomeOfferDay> = storedOfferDay().catch { e ->
        logger.error(TAG, "home offer day read failed, assuming none: ${e.message}", e)
        emit(HomeOfferDay())
    }

    override suspend fun claimHomeOffer(offer: HomeOffer, today: Long): Boolean = homeLock.withLock {
        val before = storedOfferDay().first()
        before.allows(offer, today).also { allowed -> if (allowed) saveOffer(before, offer, today) }
    }

    override suspend fun markHomeOffer(offer: HomeOffer, today: Long) = homeLock.withLock {
        saveOffer(storedOfferDay().first(), offer, today)
    }

    private suspend fun saveOffer(before: HomeOfferDay, offer: HomeOffer, today: Long) {
        val after = before.after(offer, today)
        if (after != before) dataStore.saveString(KEY_HOME_OFFER_DAY, after.encode())
    }
}

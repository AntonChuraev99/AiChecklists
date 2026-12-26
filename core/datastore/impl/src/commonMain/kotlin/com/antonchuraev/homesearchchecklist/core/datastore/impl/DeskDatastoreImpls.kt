package com.antonchuraev.homesearchchecklist.core.datastore.impl

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.DeskOnboardingPicksStore
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.core.datastore.api.DeskPrefsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewPrefsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewPrefsRepository.Companion.HOME_VIEW_DESK
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewPrefsRepository.Companion.HOME_VIEW_INBOX
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewResolution
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewResolveReason
import com.antonchuraev.homesearchchecklist.core.datastore.api.WidgetOfferGate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.cancellation.CancellationException

// Home Deck per-device DataStore keys — FEATURE_SPEC §5.2. The ONLY place these strings live.
internal const val KEY_HOME_VIEW = "home_view"
internal const val KEY_DESK_BRIEF_DAY = "desk_brief_day"
internal const val KEY_DESK_AUTO_ADDED = "desk_auto_added"

/** Leads the stored value, so "new desk, nothing added yet" differs from "no value". */
private const val AUTO_ADDED_MARK = "v1"
internal const val KEY_DESK_FIRST_TICK_DONE = "desk_first_tick_done"
internal const val KEY_DESK_ONBOARDING_PICKS = "desk_onboarding_picks"
internal const val KEY_GLANCE_MATCH_WALLPAPER = "glance_match_wallpaper"
internal const val KEY_DESK_INITIAL_SYNC_DONE_PREFIX = "desk_initial_sync_done:"

/** Pre-existing key (was `private const val WIDGET_PROMO_SHOWN_KEY` in `App.kt`); value unchanged. */
internal const val KEY_WIDGET_PROMO_SHOWN = "widget_promo_shown"

/** Picks are category keys (lower-case ASCII); a newline never appears in one. */
private const val PICKS_SEPARATOR = "\n"

private const val TAG = "DeskPrefs"

/**
 * Same as `runCatching`, but a coroutine cancellation is rethrown instead of being swallowed as a
 * read failure — a cancelled caller must stop, not continue on a default.
 */
private suspend inline fun <T> readOr(
    logger: AppLogger,
    what: String,
    default: T,
    block: () -> T,
): T = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    logger.error(TAG, "$what read failed, using default: ${e.message}", e)
    default
}

class HomeViewPrefsRepositoryImpl(
    private val dataStore: AppDatastore,
    private val logger: AppLogger,
) : HomeViewPrefsRepository {

    override suspend fun getHomeView(): String? = readOr(logger, KEY_HOME_VIEW, null) {
        val stored = dataStore.observeString(KEY_HOME_VIEW, defaultValue = "").first()
        when (stored) {
            HOME_VIEW_INBOX, HOME_VIEW_DESK -> stored
            "" -> null
            else -> {
                logger.warning(TAG, "unknown home_view '$stored' — treated as unresolved")
                null
            }
        }
    }

    override suspend fun setHomeView(value: String) {
        require(value == HOME_VIEW_INBOX || value == HOME_VIEW_DESK) { "not a home_view value: $value" }
        dataStore.saveString(KEY_HOME_VIEW, value)
    }

    override suspend fun resolveHomeView(isOnboardingPassed: Boolean): HomeViewResolution {
        getHomeView()?.let { return HomeViewResolution(it, HomeViewResolveReason.Stored) }
        // The list for everyone: the desk has no place for a task due tomorrow, so a newcomer who wrote
        // one would not find it on the next launch. The desk stays one tap away, in the switch.
        val view = HOME_VIEW_INBOX
        val reason = if (isOnboardingPassed) HomeViewResolveReason.Existing else HomeViewResolveReason.NewInstall
        val persisted = try {
            dataStore.saveString(KEY_HOME_VIEW, view)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, "home_view resolve write failed (view=$view): ${e.message}", e)
            false
        }
        return HomeViewResolution(view, reason, persisted)
    }
}

class DeskPrefsRepositoryImpl(
    private val dataStore: AppDatastore,
    private val logger: AppLogger,
) : DeskPrefsRepository {

    override suspend fun getBriefDay(): Long = readOr(logger, KEY_DESK_BRIEF_DAY, 0L) {
        dataStore.observeLong(KEY_DESK_BRIEF_DAY, 0L).first()
    }

    override suspend fun setBriefDay(briefDay: Long) {
        dataStore.saveLong(KEY_DESK_BRIEF_DAY, briefDay)
    }

    override suspend fun getAutoAddedTiles(): Set<String>? = readOr(logger, KEY_DESK_AUTO_ADDED, null) {
        val stored = dataStore.observeString(KEY_DESK_AUTO_ADDED, "").first()
        if (stored.isEmpty()) null else stored.split(PICKS_SEPARATOR).drop(1).toSet()
    }

    override suspend fun setAutoAddedTiles(kinds: Set<String>) {
        dataStore.saveString(KEY_DESK_AUTO_ADDED, (listOf(AUTO_ADDED_MARK) + kinds).joinToString(PICKS_SEPARATOR))
    }

    override val firstTickDone: Flow<Boolean> =
        dataStore.observeBoolean(KEY_DESK_FIRST_TICK_DONE, false).catch { e ->
            logger.error(TAG, "$KEY_DESK_FIRST_TICK_DONE read failed, using false: ${e.message}", e)
            emit(false)
        }

    override suspend fun markFirstTickDone() {
        dataStore.saveBoolean(KEY_DESK_FIRST_TICK_DONE, true)
    }

    override val glanceMatchWallpaper: Flow<Boolean> =
        dataStore.observeBoolean(KEY_GLANCE_MATCH_WALLPAPER, true).catch { e ->
            logger.error(TAG, "$KEY_GLANCE_MATCH_WALLPAPER read failed, using true: ${e.message}", e)
            emit(true)
        }

    override suspend fun setGlanceMatchWallpaper(enabled: Boolean) {
        dataStore.saveBoolean(KEY_GLANCE_MATCH_WALLPAPER, enabled)
    }

    override suspend fun isDeskInitialSyncDone(uid: String): Boolean =
        readOr(logger, KEY_DESK_INITIAL_SYNC_DONE_PREFIX, false) {
            dataStore.observeBoolean(initialSyncKey(uid), false).first()
        }

    override suspend fun markDeskInitialSyncDone(uid: String) {
        dataStore.saveBoolean(initialSyncKey(uid), true)
    }

    private fun initialSyncKey(uid: String): String {
        require(uid.isNotBlank()) { "blank uid" }
        return KEY_DESK_INITIAL_SYNC_DONE_PREFIX + uid
    }
}

class DeskOnboardingPicksStoreImpl(
    private val dataStore: AppDatastore,
    private val logger: AppLogger,
) : DeskOnboardingPicksStore {

    override suspend fun getPicks(): List<String> = readOr(logger, KEY_DESK_ONBOARDING_PICKS, emptyList()) {
        dataStore.observeString(KEY_DESK_ONBOARDING_PICKS, "").first()
            .split(PICKS_SEPARATOR)
            .filter { it.isNotBlank() }
    }

    override suspend fun setPicks(keys: List<String>) {
        val cleaned = keys.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleaned.size > DeskOnboardingPicksStore.MAX_PICKS) {
            logger.warning(TAG, "setPicks: ${cleaned.size} picks, keeping the first ${DeskOnboardingPicksStore.MAX_PICKS}")
        }
        dataStore.saveString(
            KEY_DESK_ONBOARDING_PICKS,
            cleaned.take(DeskOnboardingPicksStore.MAX_PICKS).joinToString(PICKS_SEPARATOR),
        )
    }

    override suspend fun clearPicks() {
        dataStore.saveString(KEY_DESK_ONBOARDING_PICKS, "")
    }
}

class WidgetOfferGateImpl(
    private val dataStore: AppDatastore,
    private val logger: AppLogger,
) : WidgetOfferGate {

    private val claimLock = Mutex()

    override suspend fun isShown(): Boolean = readOr(logger, KEY_WIDGET_PROMO_SHOWN, true) {
        dataStore.observeBoolean(KEY_WIDGET_PROMO_SHOWN, false).first()
    }

    override suspend fun markShown() {
        dataStore.saveBoolean(KEY_WIDGET_PROMO_SHOWN, true)
    }

    override suspend fun tryClaim(): Boolean = claimLock.withLock {
        if (isShown()) return@withLock false
        try {
            markShown()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, "widget offer claim write failed — offer not shown: ${e.message}", e)
            false
        }
    }
}

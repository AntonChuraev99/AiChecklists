package com.antonchuraev.homesearchchecklist.core.datastore.impl

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewPrefsRepository.Companion.HOME_VIEW_DESK
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewPrefsRepository.Companion.HOME_VIEW_INBOX
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewResolveReason
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Home Deck per-device prefs (FEATURE_SPEC §5.2, §6, §10.1). */
class DeskDatastoreImplsTest {

    // ─── home_view resolver (§6) ───

    @Test
    fun resolve_storedValueWins_andIsNotRewritten() = runTest {
        val store = InMemoryStore().apply { put(stringPreferencesKey(KEY_HOME_VIEW), HOME_VIEW_INBOX) }
        val repo = HomeViewPrefsRepositoryImpl(ds(store, testScheduler), Logger())
        // Onboarding not passed would mean "desk" for a new install — the stored choice still wins.
        val result = repo.resolveHomeView(isOnboardingPassed = false)
        assertEquals(HOME_VIEW_INBOX, result.view)
        assertEquals(HomeViewResolveReason.Stored, result.reason)
    }

    @Test
    fun resolve_absentAndOnboardingPassed_isAnExistingUser_inbox() = runTest {
        val store = InMemoryStore()
        val repo = HomeViewPrefsRepositoryImpl(ds(store, testScheduler), Logger())
        val result = repo.resolveHomeView(isOnboardingPassed = true)
        assertEquals(HOME_VIEW_INBOX, result.view)
        assertEquals(HomeViewResolveReason.Existing, result.reason)
        assertEquals(HOME_VIEW_INBOX, repo.getHomeView(), "persisted, so the next launch reads Stored")
        assertEquals(HomeViewResolveReason.Stored, repo.resolveHomeView(isOnboardingPassed = false).reason)
    }

    @Test
    fun resolve_absentAndNotPassed_isANewInstall_desk() = runTest {
        val repo = HomeViewPrefsRepositoryImpl(ds(InMemoryStore(), testScheduler), Logger())
        val result = repo.resolveHomeView(isOnboardingPassed = false)
        assertEquals(HOME_VIEW_DESK, result.view)
        assertEquals(HomeViewResolveReason.NewInstall, result.reason)
        assertTrue(result.persisted)
    }

    @Test
    fun resolve_writeFailure_stillAnswers_notPersisted_andLogs() = runTest {
        val logger = Logger()
        val repo = HomeViewPrefsRepositoryImpl(AppDatastore(ReadOnlyStore(), StandardTestDispatcher(testScheduler)), logger)
        val result = repo.resolveHomeView(isOnboardingPassed = false)
        assertEquals(HOME_VIEW_DESK, result.view)
        assertFalse(result.persisted)
        assertEquals(1, logger.errors)
    }

    @Test
    fun setHomeView_writeFailure_throws_soTheViewDoesNotSwitch() = runTest {
        val repo = HomeViewPrefsRepositoryImpl(AppDatastore(ReadOnlyStore(), StandardTestDispatcher(testScheduler)), Logger())
        assertFailsWith<IllegalStateException> { repo.setHomeView(HOME_VIEW_DESK) }
    }

    @Test
    fun setHomeView_rejectsAnythingButTheTwoValues() = runTest {
        val repo = HomeViewPrefsRepositoryImpl(ds(InMemoryStore(), testScheduler), Logger())
        assertFailsWith<IllegalArgumentException> { repo.setHomeView("Desk") }
    }

    @Test
    fun unknownStoredValue_readsAsUnresolved() = runTest {
        val store = InMemoryStore().apply { put(stringPreferencesKey(KEY_HOME_VIEW), "grid") }
        val logger = Logger()
        val repo = HomeViewPrefsRepositoryImpl(ds(store, testScheduler), logger)
        assertNull(repo.getHomeView())
        assertEquals(1, logger.warnings)
    }

    // ─── widget offer (§10.1) ───

    @Test
    fun widgetOffer_usesTheExistingKey_soAPromoAlreadyShownBlocksTheDeskOffer() = runTest {
        // An install that already saw the old promo carries `widget_promo_shown = true` (App.kt key).
        val store = InMemoryStore().apply { put(booleanPreferencesKey("widget_promo_shown"), true) }
        val gate = WidgetOfferGateImpl(ds(store, testScheduler), Logger())
        assertTrue(gate.isShown())
        assertFalse(gate.tryClaim())
    }

    @Test
    fun widgetOffer_claimedOnce_markedBeforeShowing() = runTest {
        val store = InMemoryStore()
        val gate = WidgetOfferGateImpl(ds(store, testScheduler), Logger())
        assertTrue(gate.tryClaim())
        assertEquals(true, store.state.value[booleanPreferencesKey("widget_promo_shown")], "flag written before the caller shows")
        assertFalse(gate.tryClaim(), "the other trigger never fires afterwards")
    }

    @Test
    fun widgetOffer_failedWrite_doesNotShow() = runTest {
        val logger = Logger()
        val gate = WidgetOfferGateImpl(AppDatastore(ReadOnlyStore(), StandardTestDispatcher(testScheduler)), logger)
        assertFalse(gate.tryClaim())
        assertEquals(1, logger.errors)
    }

    // ─── desk flags + onboarding hand-off (§5.2, §9) ───

    @Test
    fun deskFlags_defaults_andWrites() = runTest {
        val repo = DeskPrefsRepositoryImpl(ds(InMemoryStore(), testScheduler), Logger())
        assertEquals(0L, repo.getBriefDay())
        assertFalse(repo.firstTickDone.first())
        assertTrue(repo.glanceMatchWallpaper.first())
        repo.setBriefDay(20_421L)
        repo.markFirstTickDone()
        repo.setGlanceMatchWallpaper(false)
        assertEquals(20_421L, repo.getBriefDay())
        assertTrue(repo.firstTickDone.first())
        assertFalse(repo.glanceMatchWallpaper.first())
    }

    @Test
    fun initialSyncGate_isPerUid() = runTest {
        val repo = DeskPrefsRepositoryImpl(ds(InMemoryStore(), testScheduler), Logger())
        repo.markDeskInitialSyncDone("uid-a")
        assertTrue(repo.isDeskInitialSyncDone("uid-a"))
        assertFalse(repo.isDeskInitialSyncDone("uid-b"), "a different account runs its own reconcile")
    }

    @Test
    fun picks_keepOrder_capAtThree_dedupe_andClear() = runTest {
        val store = DeskOnboardingPicksStoreImpl(ds(InMemoryStore(), testScheduler), Logger())
        assertEquals(emptyList(), store.getPicks())
        store.setPicks(listOf("study", "home", "study", "fitness", "travel"))
        assertEquals(listOf("study", "home", "fitness"), store.getPicks())
        store.clearPicks()
        assertEquals(emptyList(), store.getPicks())
    }

    @Test
    fun unreadableStore_degradesToDefaults_andLogs() = runTest {
        val logger = Logger()
        val broken = AppDatastore(BrokenStore(), StandardTestDispatcher(testScheduler))
        assertEquals(emptyList(), DeskOnboardingPicksStoreImpl(broken, logger).getPicks())
        assertNull(HomeViewPrefsRepositoryImpl(broken, logger).getHomeView())
        assertTrue(WidgetOfferGateImpl(broken, logger).isShown(), "unreadable → treat as shown, never twice")
        assertEquals(3, logger.errors)
    }

    // ─── fakes ───

    private fun ds(store: InMemoryStore, scheduler: TestCoroutineScheduler) =
        AppDatastore(store, StandardTestDispatcher(scheduler))

    private class InMemoryStore : DataStore<Preferences> {
        val state = MutableStateFlow<Preferences>(mutablePreferencesOf())
        fun <T> put(key: Preferences.Key<T>, value: T) {
            state.value = state.value.toMutablePreferences().apply { this[key] = value }
        }
        override val data: Flow<Preferences> get() = state
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            transform(state.value).also { state.value = it }
    }

    private class ReadOnlyStore : DataStore<Preferences> {
        override val data: Flow<Preferences> = MutableStateFlow(mutablePreferencesOf())
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            throw IllegalStateException("disk full")
    }

    private class BrokenStore : DataStore<Preferences> {
        override val data: Flow<Preferences> = kotlinx.coroutines.flow.flow { throw IllegalStateException("corrupt") }
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences = error("read only")
    }

    private class Logger : AppLogger {
        var errors = 0
        var warnings = 0
        override fun debug(tag: String, message: String) {}
        override fun info(tag: String, message: String) {}
        override fun warning(tag: String, message: String) { warnings++ }
        override fun error(tag: String, message: String, throwable: Throwable?) { errors++ }
    }
}

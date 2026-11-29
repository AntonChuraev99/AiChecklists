package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewPrefsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewResolution
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewResolveReason
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * FEATURE_SPEC §6 / §13 `HomeViewResolverTest` at the holder: stored / passed / not passed, a failed
 * switch keeps the view, and the platform gate (owner decision 13) pins the Inbox off Android.
 *
 * Run:
 *   ./gradlew :feature:home:testAndroidHostTest --tests "com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeViewHolderTest"
 */
class HomeViewHolderTest {

    private class FakePrefs(var stored: String? = null, var failWrites: Boolean = false) : HomeViewPrefsRepository {
        override suspend fun getHomeView(): String? = stored
        override suspend fun setHomeView(value: String) {
            if (failWrites) error("disk full")
            stored = value
        }
        override suspend fun resolveHomeView(isOnboardingPassed: Boolean): HomeViewResolution {
            stored?.let { return HomeViewResolution(it, HomeViewResolveReason.Stored) }
            val view = if (isOnboardingPassed) HomeViewPrefsRepository.HOME_VIEW_INBOX else HomeViewPrefsRepository.HOME_VIEW_DESK
            stored = view
            return HomeViewResolution(view, if (isOnboardingPassed) HomeViewResolveReason.Existing else HomeViewResolveReason.NewInstall)
        }
    }

    private val analytics = RecordingAnalytics()

    private fun holder(prefs: FakePrefs, supported: Boolean = true) =
        HomeViewHolder(prefs = prefs, analytics = analytics, logger = RecordingLogger(), deskSupported = supported)

    @Test
    fun newInstall_resolvesToDesk_andLogsTheResolve() = runTest {
        val h = holder(FakePrefs())
        h.resolveBeforeOnboarding(isOnboardingPassed = false)

        assertEquals(HomeView.Desk, h.view.value)
        assertEquals(
            AnalyticsEvents.Desk.HOME_VIEW_RESOLVED to mapOf<String, Any>(
                AnalyticsEvents.Desk.PARAM_VIEW to "desk",
                AnalyticsEvents.Desk.PARAM_REASON to AnalyticsEvents.Desk.REASON_NEW_INSTALL,
            ),
            analytics.events.single(),
        )
    }

    @Test
    fun existingUser_resolvesToInbox() = runTest {
        val h = holder(FakePrefs())
        h.resolveBeforeOnboarding(isOnboardingPassed = true)

        assertEquals(HomeView.Inbox, h.view.value)
        assertEquals(AnalyticsEvents.Desk.REASON_EXISTING, analytics.events.single().second[AnalyticsEvents.Desk.PARAM_REASON])
    }

    @Test
    fun storedChoice_wins_noResolveEvent() = runTest {
        val h = holder(FakePrefs(stored = "desk"))
        h.resolveBeforeOnboarding(isOnboardingPassed = true)

        assertEquals(HomeView.Desk, h.view.value)
        assertTrue(analytics.events.isEmpty())
    }

    @Test
    fun failedSwitch_keepsTheView_andReportsFalse() = runTest {
        val prefs = FakePrefs(stored = "inbox", failWrites = true)
        val h = holder(prefs)
        h.resolveBeforeOnboarding(isOnboardingPassed = true)

        assertFalse(h.switchTo(HomeView.Desk, HomeViewSwitchEntry.InboxHeader))
        assertEquals(HomeView.Inbox, h.view.value)
        assertTrue(analytics.events.none { it.first == AnalyticsEvents.Desk.HOME_VIEW_SWITCHED })
    }

    @Test
    fun switch_persists_thenApplies_andLogsFromToEntry() = runTest {
        val prefs = FakePrefs(stored = "inbox")
        val h = holder(prefs)
        h.resolveBeforeOnboarding(isOnboardingPassed = true)

        assertTrue(h.switchTo(HomeView.Desk, HomeViewSwitchEntry.InboxHeader))
        assertEquals("desk", prefs.stored)
        assertEquals(HomeView.Desk, h.view.value)
        assertEquals(
            AnalyticsEvents.Desk.HOME_VIEW_SWITCHED to mapOf<String, Any>(
                AnalyticsEvents.Desk.PARAM_FROM to "inbox",
                AnalyticsEvents.Desk.PARAM_TO to "desk",
                AnalyticsEvents.Desk.PARAM_ENTRY to "inbox_header",
            ),
            analytics.events.last(),
        )
    }

    @Test
    fun transientList_onlyOverTheDesk_andNeverPersisted() = runTest {
        val prefs = FakePrefs(stored = "desk")
        val h = holder(prefs)
        h.resolveBeforeOnboarding(isOnboardingPassed = true)

        h.openTransientList()
        assertTrue(h.transientList.value)
        assertEquals("desk", prefs.stored)
        h.closeTransientList()
        assertFalse(h.transientList.value)
    }

    @Test
    fun unsupportedPlatform_pinsInbox_writesNothing_offersNoSwitch() = runTest {
        val prefs = FakePrefs()
        val h = holder(prefs, supported = false)
        h.resolveBeforeOnboarding(isOnboardingPassed = false)

        assertEquals(HomeView.Inbox, h.view.value)
        assertEquals(null, prefs.stored, "the web keeps today's Home: no home_view is written")
        assertFalse(h.switchTo(HomeView.Desk, HomeViewSwitchEntry.InboxHeader))
    }

    @Test
    fun ensureLoaded_withoutSplash_readsTheStoredChoice() = runTest {
        val h = holder(FakePrefs(stored = "desk"))
        h.ensureLoaded()

        assertEquals(HomeView.Desk, h.view.value)
    }
}

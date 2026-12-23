package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewPrefsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewResolution
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewResolveReason
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureDay
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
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

    /**
     * Owner report 2026-12-10: "+ Add for today" on the desk → close the creation → left on the list
     * with no way back to the desk. The add flow borrows the Inbox's dock through the transient list;
     * closing that dock must end the borrow, and the stored choice must never move.
     */
    @Test
    fun captureTransient_endsWhenTheDockCloses_andNeverPersists() = runTest {
        val prefs = FakePrefs(stored = "desk")
        val h = holder(prefs)
        h.resolveBeforeOnboarding(isOnboardingPassed = true)

        h.openTransientCapture(dockAlreadyOpen = false)
        assertTrue(h.transientList.value, "the list carries the dock while the add flow is open")
        h.onCaptureDockChanged(open = true)
        assertTrue(h.transientList.value, "the dock just opened: still on the list")

        h.onCaptureDockChanged(open = false)

        assertFalse(h.transientList.value, "closing the dock started from the desk must return to the desk")
        assertEquals(HomeView.Desk, h.view.value)
        assertEquals("desk", prefs.stored)
    }

    /**
     * QA 2026-12-10 frame 35: "+ Add for today" opened the dock with "When?" unset. The day the flow is
     * for rides with the borrow and ends with it, so a later plain "+" on the list is not pre-dated.
     */
    @Test
    fun captureDay_livesExactlyAsLongAsTheBorrow() = runTest {
        val h = holder(FakePrefs(stored = "desk"))
        h.resolveBeforeOnboarding(isOnboardingPassed = true)

        h.openTransientCapture(dockAlreadyOpen = false, day = CaptureDay.Tomorrow)
        assertEquals(CaptureDay.Tomorrow, h.captureDay.value)
        h.onCaptureDockChanged(open = true)
        h.onCaptureDockChanged(open = false)

        assertNull(h.captureDay.value)
    }

    /** A plain add (the Inbox list tile) and "N more today" carry no day. */
    @Test
    fun captureDay_isNullForAPlainAddAndForMoreToday() = runTest {
        val h = holder(FakePrefs(stored = "desk"))
        h.resolveBeforeOnboarding(isOnboardingPassed = true)

        h.openTransientCapture(dockAlreadyOpen = false, day = null)
        assertNull(h.captureDay.value)
        h.openTransientCapture(dockAlreadyOpen = false, day = CaptureDay.Today)
        h.openTransientList()

        assertNull(h.captureDay.value)
    }

    /**
     * Gate review 2026-12-10: the dock dedupes by request, and it can miss the flow's end — so two
     * starts for the SAME day must still be two different requests, and the end must be null.
     */
    @Test
    fun captureRequest_isNewOnEveryStart_evenForTheSameDay() = runTest {
        val h = holder(FakePrefs(stored = "desk"))
        h.resolveBeforeOnboarding(isOnboardingPassed = true)

        h.openTransientCapture(dockAlreadyOpen = false, day = CaptureDay.Today)
        val first = h.captureRequest.value
        h.closeTransientList()
        assertNull(h.captureRequest.value)
        h.openTransientCapture(dockAlreadyOpen = false, day = CaptureDay.Today)
        val second = h.captureRequest.value

        assertEquals(CaptureDay.Today, first?.day)
        assertEquals(CaptureDay.Today, second?.day)
        assertTrue(first != second, "a repeat start must be a new request: $first vs $second")
    }

    /** The dock flag was already up (shared with the Calendar tab): the close still returns. */
    @Test
    fun captureTransient_dockAlreadyOpen_stillEndsOnClose() = runTest {
        val h = holder(FakePrefs(stored = "desk"))
        h.resolveBeforeOnboarding(isOnboardingPassed = true)

        h.openTransientCapture(dockAlreadyOpen = true)
        h.onCaptureDockChanged(open = false)

        assertFalse(h.transientList.value)
    }

    /** A dock closed BEFORE it opened (the effect's first run) is not the end of the flow. */
    @Test
    fun captureTransient_ignoresTheClosedValueBeforeTheDockOpens() = runTest {
        val h = holder(FakePrefs(stored = "desk"))
        h.resolveBeforeOnboarding(isOnboardingPassed = true)

        h.openTransientCapture(dockAlreadyOpen = false)
        h.onCaptureDockChanged(open = false)

        assertTrue(h.transientList.value)
    }

    /** "N more today" is a list visit, not a borrow: the Inbox's own add flow there keeps the list. */
    @Test
    fun moreTodayTransient_survivesTheInboxOwnDock() = runTest {
        val h = holder(FakePrefs(stored = "desk"))
        h.resolveBeforeOnboarding(isOnboardingPassed = true)

        h.openTransientList()
        h.onCaptureDockChanged(open = true)
        h.onCaptureDockChanged(open = false)

        assertTrue(h.transientList.value, "Back, not the dock, ends the \"N more today\" list")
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

    /** Neither the value the first launch wrote nor a switch made elsewhere proves a page was opened. */
    @Test
    fun bothPagesOpened_onlyOnceEachWasOnScreen() = runTest {
        val h = holder(FakePrefs())
        h.resolveBeforeOnboarding(isOnboardingPassed = true)
        h.onPageOpened(HomeView.Inbox)
        h.onPageOpened(HomeView.Inbox)
        assertTrue(h.switchTo(HomeView.Desk, HomeViewSwitchEntry.Settings))
        assertFalse(h.bothPagesOpened)

        h.onPageOpened(HomeView.Desk)
        assertTrue(h.bothPagesOpened)
    }

    @Test
    fun ensureLoaded_withoutSplash_readsTheStoredChoice() = runTest {
        val h = holder(FakePrefs(stored = "desk"))
        h.ensureLoaded()

        assertEquals(HomeView.Desk, h.view.value)
    }
}

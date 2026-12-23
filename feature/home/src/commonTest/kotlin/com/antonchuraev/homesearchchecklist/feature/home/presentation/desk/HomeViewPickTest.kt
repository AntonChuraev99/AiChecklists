package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewPrefsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewResolution
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewResolveReason
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureDay
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The Home switch answers the tap at once and gives the old view back when the choice was not saved. */
class HomeViewPickTest {

    /** Each write waits for its turn in [writes]; false = it fails. */
    private class SlowPrefs(var stored: String = "inbox") : HomeViewPrefsRepository {
        val writes = mutableListOf<CompletableDeferred<Boolean>>()
        override suspend fun getHomeView(): String = stored
        override suspend fun setHomeView(value: String) {
            val turn = CompletableDeferred<Boolean>().also { writes += it }
            if (!turn.await()) error("disk full")
            stored = value
        }
        override suspend fun resolveHomeView(isOnboardingPassed: Boolean) = HomeViewResolution(stored, HomeViewResolveReason.Stored)
    }

    private val analytics = RecordingAnalytics()
    private val prefs = SlowPrefs()
    private val holder = HomeViewHolder(prefs, analytics, RecordingLogger(), deskSupported = true)
    private val pick = HomeViewPick(holder)

    @Test
    fun theTappedViewShowsBeforeTheWriteLands() = runTest {
        holder.ensureLoaded()
        val saved = async { pick.pick(HomeView.Desk) }
        runCurrent()
        assertEquals(HomeView.Desk, pick.picked)
        assertEquals(HomeView.Inbox, holder.view.value)

        prefs.writes.single().complete(true)
        assertTrue(saved.await())
        assertNull(pick.picked)
        assertEquals(HomeView.Desk, holder.view.value)
        assertEquals(HomeViewSwitchEntry.InboxHeader.wire, analytics.events.single().second[AnalyticsEvents.Desk.PARAM_ENTRY])

        val back = async { pick.pick(HomeView.Inbox) }
        runCurrent()
        prefs.writes.last().complete(true)
        assertTrue(back.await())
        assertEquals("inbox", prefs.stored)
        assertEquals(HomeViewSwitchEntry.DeskHeader.wire, analytics.events.last().second[AnalyticsEvents.Desk.PARAM_ENTRY])
    }

    @Test
    fun aSwipe_isTheSameChoice_reportedAsASwipe() = runTest {
        prefs.stored = "desk"
        holder.ensureLoaded()
        val saved = async { pick.pick(HomeView.Inbox, HomeViewSwitchEntry.DeskSwipe) }
        runCurrent()
        assertEquals(HomeView.Inbox, pick.picked)
        prefs.writes.single().complete(true)
        assertTrue(saved.await())
        assertEquals("inbox", prefs.stored)
        assertEquals("desk_swipe", analytics.events.single().second[AnalyticsEvents.Desk.PARAM_ENTRY])
    }

    @Test
    fun aFailedWrite_givesTheOldViewBack() = runTest {
        holder.ensureLoaded()
        val saved = async { pick.pick(HomeView.Desk) }
        runCurrent()
        prefs.writes.single().complete(false)
        assertFalse(saved.await())
        assertNull(pick.picked)
        assertEquals(HomeView.Inbox, holder.view.value)
    }

    @Test
    fun quickTaps_onlyTheLastOneDecides() = runTest {
        holder.ensureLoaded()
        val first = async { pick.pick(HomeView.Desk) }
        runCurrent()
        val second = async { pick.pick(HomeView.Inbox) }
        runCurrent()
        prefs.writes[0].complete(true)
        first.await()
        assertEquals(HomeView.Inbox, pick.picked, "the first write must not drag the view back to the desk")

        prefs.writes[1].complete(true)
        second.await()
        assertNull(pick.picked)
        assertEquals(HomeView.Inbox, holder.view.value)
    }

    // ── The desk is on screen, its write is not done yet ──────────────────────

    @Test
    fun addOnTheDeskBeforeItIsSaved_waitsForTheWrite_thenRaisesTheDock() = runTest {
        holder.ensureLoaded()
        val saved = async { pick.pick(HomeView.Desk) }
        runCurrent()
        var docks = 0
        holder.openTransientCapture(dockAlreadyOpen = false, day = CaptureDay.Today) { docks++ }
        assertEquals(0, docks, "no list to carry the dock yet: raising it only hides the navigation")
        assertFalse(holder.transientList.value)

        prefs.writes.single().complete(true)
        saved.await()
        assertTrue(holder.transientList.value)
        assertEquals(CaptureDay.Today, holder.captureRequest.value?.day)
        assertEquals(1, docks)

        holder.onCaptureDockChanged(open = true)
        holder.onCaptureDockChanged(open = false)
        assertFalse(holder.transientList.value, "closing the dock returns to the desk")
    }

    @Test
    fun moreTodayBeforeTheDeskIsSaved_opensTheListOnceItIs() = runTest {
        holder.ensureLoaded()
        val saved = async { pick.pick(HomeView.Desk) }
        runCurrent()
        holder.openTransientList()
        prefs.writes.single().complete(true)
        saved.await()
        assertTrue(holder.transientList.value)
        assertNull(holder.captureRequest.value)
    }

    @Test
    fun addOnTheDesk_isDroppedWithAFailedWrite() = runTest {
        holder.ensureLoaded()
        val failed = async { pick.pick(HomeView.Desk) }
        runCurrent()
        var docks = 0
        holder.openTransientCapture(dockAlreadyOpen = false) { docks++ }
        prefs.writes[0].complete(false)
        assertFalse(failed.await())
        assertEquals(0, docks)
        assertFalse(holder.transientList.value)

        val saved = async { pick.pick(HomeView.Desk) }
        runCurrent()
        prefs.writes[1].complete(true)
        assertTrue(saved.await())
        assertEquals(0, docks, "a dropped tap must not come back with the next switch")
        assertFalse(holder.transientList.value)
    }

    @Test
    fun addOnTheDesk_isDroppedWhenTheUserGoesBackToTheList() = runTest {
        holder.ensureLoaded()
        val desk = async { pick.pick(HomeView.Desk) }
        runCurrent()
        var docks = 0
        holder.openTransientCapture(dockAlreadyOpen = false) { docks++ }
        val list = async { pick.pick(HomeView.Inbox) }
        runCurrent()
        prefs.writes.forEach { it.complete(true) }
        desk.await()
        list.await()
        assertEquals(0, docks)
        assertFalse(holder.transientList.value)
    }

    @Test
    fun addOnTheDesk_isDroppedWhenTheTabIsLeftBeforeTheWriteEnds() = runTest {
        holder.ensureLoaded()
        val desk = async { pick.pick(HomeView.Desk) }
        runCurrent()
        var docks = 0
        holder.openTransientCapture(dockAlreadyOpen = false) { docks++ }
        desk.cancelAndJoin()
        assertEquals(0, docks)

        // Nothing is on its way any more: on the stored list these stay no-ops.
        holder.openTransientCapture(dockAlreadyOpen = false) { docks++ }
        assertEquals(0, docks)
        assertFalse(holder.transientList.value)
    }
}

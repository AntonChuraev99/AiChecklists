package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewPrefsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewResolution
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewResolveReason
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.DeskLayoutSnapshot
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.DeskSyncEvent
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What may be built on the Home tab before the user opens it, and what such a desk must not take. */
class HomePagesWithDataTest {

    private val logger = RecordingLogger()

    private fun holder(deskSupported: Boolean = true) =
        HomeViewHolder(Prefs, RecordingAnalytics(), logger, deskSupported = deskSupported)

    @Test
    fun onlyPagesWithStoredDataAreInTheSet() = runTest {
        assertEquals(setOf(HomeView.Desk), homePagesWithData(flowOf(true), flowOf(false), logger).toList().last())
        assertEquals(setOf(HomeView.Inbox), homePagesWithData(flowOf(false), flowOf(true), logger).toList().last())
    }

    @Test
    fun aPageNotReadYet_isNotInTheSet_andDoesNotHoldTheOther() = runTest {
        val seen = mutableListOf<Set<HomeView>>()
        backgroundScope.launch { homePagesWithData(flow { awaitCancellation() }, flowOf(true), logger).collect { seen += it } }
        runCurrent()
        assertEquals(setOf(HomeView.Inbox), seen.last())
    }

    @Test
    fun anUnreadableStore_isLogged_andBuildsNothing() = runTest {
        val broken = flow<Boolean> { error("disk") }
        assertEquals(setOf(HomeView.Inbox), homePagesWithData(broken, flowOf(true), logger).toList().last())
        assertEquals(1, logger.errors.size)
    }

    @Test
    fun theOtherPageDecides_notTheOneOnScreen() {
        val h = holder()
        assertTrue(h.buildsAhead(HomeView.Inbox, setOf(HomeView.Desk)))
        assertFalse(h.buildsAhead(HomeView.Inbox, setOf(HomeView.Inbox)))
        assertTrue(h.buildsAhead(HomeView.Desk, setOf(HomeView.Inbox)))
        assertFalse(h.buildsAhead(HomeView.Desk, setOf(HomeView.Desk)))
        assertFalse(h.buildsAhead(null, HomeView.entries.toSet()))
    }

    @Test
    fun bothPagesOpened_isEnoughWithoutData_andNothingIsBuiltWhereThereIsNoDesk() {
        val h = holder()
        HomeView.entries.forEach(h::onPageOpened)
        assertTrue(h.buildsAhead(HomeView.Inbox, emptySet()))
        assertFalse(holder(deskSupported = false).buildsAhead(HomeView.Inbox, HomeView.entries.toSet()))
    }

    /** `RestoredFromAccount` holds the only Undo of a hand-edited layout: a desk nobody sees must not use it up. */
    @Test
    fun theAccountRestore_waitsUntilTheDeskIsSeen() = runTest {
        val restored = DeskSyncEvent.RestoredFromAccount(DeskLayoutSnapshot(emptyList(), null))
        val pending = MutableStateFlow<DeskSyncEvent?>(DeskSyncEvent.RemoteApplied)
        val visible = MutableStateFlow(false)
        val seen = mutableListOf<DeskSyncEvent>()
        backgroundScope.launch { pending.heldUntilSeen(visible).collect { seen += it } }
        runCurrent()
        assertEquals(listOf<DeskSyncEvent>(DeskSyncEvent.RemoteApplied), seen)

        pending.value = restored
        runCurrent()
        assertEquals(1, seen.size, "the desk is not on screen")

        visible.value = true
        runCurrent()
        assertEquals(listOf(DeskSyncEvent.RemoteApplied, restored), seen)
    }

    private object Prefs : HomeViewPrefsRepository {
        override suspend fun getHomeView(): String = "inbox"
        override suspend fun setHomeView(value: String) = Unit
        override suspend fun resolveHomeView(isOnboardingPassed: Boolean) = HomeViewResolution("inbox", HomeViewResolveReason.Stored)
    }
}

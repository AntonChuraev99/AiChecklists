package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewPrefsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewResolution
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewResolveReason
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Both Home pages stay built between switches; only the one on screen acts like it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomePagesKeptTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private class Page {
        var builds = 0
        var seen = 0
        var clicks = 0
        var backs = 0
        val life = mutableListOf<Lifecycle.Event>()
    }

    private var pane by mutableStateOf(HomeHeaderScene.LIST)
    private val desk = Page()
    private val list = Page()

    @Composable
    private fun PageBody(page: Page, tag: String) {
        remember { page.builds++ }
        WhilePageShown { LaunchedEffect(Unit) { page.seen++ } }
        LifecycleEventEffect(Lifecycle.Event.ON_START) { page.life += Lifecycle.Event.ON_START }
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) { page.life += Lifecycle.Event.ON_STOP }
        PageBackHandler(enabled = true) { page.backs++ }
        Box(Modifier.testTag(tag).fillMaxSize().clickable { page.clicks++ })
    }

    /** @param opened both pages were opened before this composition. */
    private fun show(opened: Boolean = false) = show(ready = { true }) { opened }

    private fun show(ready: () -> Boolean, buildAhead: @Composable () -> Boolean) {
        rule.setContent {
            AppTheme {
                HomePaneSwitcher(
                    pane = pane,
                    desk = { PageBody(desk, "desk") },
                    list = { PageBody(list, "list") },
                    modifier = Modifier.testTag("root").fillMaxSize(),
                    buildAhead = buildAhead(),
                    pageReady = { ready() },
                )
            }
        }
        rule.waitForIdle()
    }

    private fun switchTo(next: HomePane) {
        pane = next
        rule.waitForIdle()
    }

    /** Long enough for the other page to be built ahead. */
    private fun quiet() {
        rule.mainClock.advanceTimeBy(2_000)
        rule.waitForIdle()
    }

    @Test
    fun aTapNeverBuildsAPageAgain() {
        show()
        repeat(6) { switchTo(if (pane.desk) HomeHeaderScene.LIST else HomeHeaderScene.DESK) }
        assertEquals("desk and list builds over six switches", 1 to 1, desk.builds to list.builds)
    }

    @Test
    fun aPageNeverOpenedIsNotBuiltAhead_andTheFirstSwitchKeepsBoth() {
        show()
        quiet()
        assertEquals("nobody opened the desk", 0, desk.builds)
        switchTo(HomeHeaderScene.DESK)
        quiet()
        switchTo(HomeHeaderScene.LIST)
        switchTo(HomeHeaderScene.DESK)
        assertEquals("desk and list builds", 1 to 1, desk.builds to list.builds)
    }

    /** The first run of the process: the user is on the list and has not been on the desk. */
    private fun showFirstVisit(deskSeeded: Flow<Boolean>) {
        val holder = HomeViewHolder(StoredInbox, RecordingAnalytics(), RecordingLogger(), deskSupported = true)
        holder.onPageOpened(HomeView.Inbox)
        show(ready = { true }) {
            val withData by remember { homePagesWithData(deskSeeded, flowOf(true), RecordingLogger()) }.collectAsState(emptySet())
            holder.buildsAhead(HomeView.Inbox, withData)
        }
    }

    @Test
    fun aPageWithItsData_isBuiltAheadOfItsFirstVisit() {
        showFirstVisit(deskSeeded = flowOf(true))
        quiet()
        assertEquals("desk builds", 1, desk.builds)
        assertEquals("the desk was not seen", 0, desk.seen)
    }

    @Test
    fun aPageWithoutData_waitsForTheUser() {
        val seeded = MutableStateFlow(false)
        showFirstVisit(seeded)
        quiet()
        assertEquals("no layout stored", 0, desk.builds)
        seeded.value = true // another device's layout arrived
        quiet()
        assertEquals(1, desk.builds)
    }

    @Test
    fun dataNotReadYet_buildsNothing() {
        showFirstVisit(deskSeeded = flow { awaitCancellation() })
        quiet()
        assertEquals(0, desk.builds)
    }

    @Test
    fun theQuietTimeStartsOnceThePageShowsItsData() {
        var ready by mutableStateOf(false)
        show(ready = { ready }) { true }
        quiet()
        assertEquals("the list is still loading", 0, desk.builds)
        ready = true
        rule.mainClock.advanceTimeBy(600)
        rule.waitForIdle()
        assertEquals("the data has just appeared", 0, desk.builds)
        quiet()
        assertEquals(1, desk.builds)
    }

    @Test
    fun theOtherPageIsBuiltAhead_butNotShown() {
        show(opened = true)
        assertEquals(0, desk.builds)
        quiet()
        assertEquals(1, desk.builds)
        rule.onNodeWithTag("desk").assertDoesNotExist()
        assertEquals("a page built ahead was not seen", 0, desk.seen)
        assertEquals(emptyList<Lifecycle.Event>(), desk.life)
    }

    @Test
    fun aFingerOnTheScreenPutsTheBuildOff() {
        show(opened = true)
        repeat(4) {
            rule.mainClock.advanceTimeBy(500)
            rule.onNodeWithTag("root").performTouchInput { click(center) }
        }
        assertEquals(0, desk.builds)
        quiet()
        assertEquals(1, desk.builds)
    }

    @Test
    fun eachVisitIsCountedOnce_andSoIsLeaving() {
        show(opened = true)
        quiet()
        switchTo(HomeHeaderScene.DESK)
        switchTo(HomeHeaderScene.LIST)
        switchTo(HomeHeaderScene.DESK)
        val start = Lifecycle.Event.ON_START
        val stop = Lifecycle.Event.ON_STOP
        assertEquals("desk visits", 2, desk.seen)
        assertEquals(listOf(start, stop, start), desk.life)
        assertEquals("list visits", 2, list.seen)
        assertEquals(listOf(start, stop, start, stop), list.life)
    }

    @Test
    fun backAndTouchesReachTheShownPageOnly() {
        show(opened = true)
        quiet()
        fun act() {
            rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
            rule.onNodeWithTag("root").performTouchInput { click(Offset(centerX, centerY)) }
            rule.waitForIdle()
        }
        act()
        assertEquals("on the list: list, desk", listOf(1, 1, 0, 0), listOf(list.backs, list.clicks, desk.backs, desk.clicks))
        switchTo(HomeHeaderScene.DESK)
        act()
        assertEquals("on the desk: list, desk", listOf(1, 1, 1, 1), listOf(list.backs, list.clicks, desk.backs, desk.clicks))
    }

    private object StoredInbox : HomeViewPrefsRepository {
        override suspend fun getHomeView(): String = "inbox"
        override suspend fun setHomeView(value: String) = Unit
        override suspend fun resolveHomeView(isOnboardingPassed: Boolean) = HomeViewResolution("inbox", HomeViewResolveReason.Stored)
    }
}

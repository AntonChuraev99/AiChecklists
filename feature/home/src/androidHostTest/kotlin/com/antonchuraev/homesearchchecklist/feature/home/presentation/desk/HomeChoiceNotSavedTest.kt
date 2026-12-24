package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import androidx.activity.ComponentActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewPrefsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewResolution
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeViewResolveReason
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The storage refuses the view at once, before the next recomposition: the pane never changes, and the tab
 * must still come to rest on it. Chosen the way `HomeTabRoute` does, through [HomeViewPick].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeChoiceNotSavedTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val scene = HomeHeaderScene()
    private val prefs = Prefs()

    @Before
    fun setUp() = scene.startKoinStubs()

    @After
    fun tearDown() = stopKoin()

    private fun show(stored: HomeView) {
        prefs.stored = stored.storageKey
        val holder = HomeViewHolder(prefs, RecordingAnalytics(), RecordingLogger(), deskSupported = true)
        runBlocking { holder.ensureLoaded() }
        rule.setContent {
            val view by holder.view.collectAsState()
            val pick = remember { HomeViewPick(holder) }
            val shown = pick.picked ?: view
            val scope = rememberCoroutineScope()
            scene.pane = if (shown == HomeView.Desk) HomeHeaderScene.DESK else HomeHeaderScene.LIST
            scene.onChoose = { target -> if (target != shown) scope.launch { pick.pick(target) } }
            scene.Content()
        }
        rule.waitForIdle()
    }

    private fun swipe() {
        rule.onNodeWithTag(HomeHeaderScene.TAG).performTouchInput {
            down(center)
            repeat(20) { moveBy(Offset(6 * density, 0f)) }
            repeat(8) { advanceEventTime(16); move() }
            up()
        }
        rule.waitForIdle()
    }

    private fun assertRestsOn(view: HomeView, writes: Int) {
        val desk = view == HomeView.Desk
        assertEquals("writes tried", writes, prefs.writes)
        assertEquals("the page at rest is the widgets", desk, scene.motion!!.restingDesk)
        assertEquals("progress", if (desk) 1f else 0f, scene.motion!!.progress, 0f)
        rule.onNodeWithTag(if (desk) "desk_view_toggle_home" else "desk_view_toggle_list").assertIsSelected()
    }

    @Test
    fun aSwipe_comesBackToTheWidgets_andWorksAgain() {
        show(HomeView.Desk)
        swipe()
        assertRestsOn(HomeView.Desk, writes = 1)
        prefs.broken = false
        swipe()
        assertRestsOn(HomeView.Inbox, writes = 2)
    }

    @Test
    fun aTapOnTheSwitch_staysWhereItWas_andWorksAgain() {
        show(HomeView.Desk)
        rule.onNodeWithTag("desk_view_toggle_list").performClick()
        rule.waitForIdle()
        assertRestsOn(HomeView.Desk, writes = 1)
        prefs.broken = false
        rule.onNodeWithTag("desk_view_toggle_list").performClick()
        rule.waitForIdle()
        assertRestsOn(HomeView.Inbox, writes = 2)
        prefs.broken = true
        rule.onNodeWithTag("desk_view_toggle_home").performClick()
        rule.waitForIdle()
        assertRestsOn(HomeView.Inbox, writes = 3)
    }

    private class Prefs : HomeViewPrefsRepository {
        var stored = ""
        var broken = true
        var writes = 0

        override suspend fun getHomeView(): String = stored
        override suspend fun setHomeView(value: String) {
            writes++
            check(!broken) { "storage is broken" }
            stored = value
        }
        override suspend fun resolveHomeView(isOnboardingPassed: Boolean) = HomeViewResolution(stored, HomeViewResolveReason.Stored)
    }
}

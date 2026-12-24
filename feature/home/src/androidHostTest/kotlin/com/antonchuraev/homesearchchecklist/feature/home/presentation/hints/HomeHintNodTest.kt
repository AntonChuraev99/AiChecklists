package com.antonchuraev.homesearchchecklist.feature.home.presentation.hints

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeHeaderHost
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeHeaderScene
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomePane
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomePaneSwitcher
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeSharedHeader
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeView
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.HomeViewMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The switch nods once for its hint, alone: the pages neither move nor recompose, and a touch wins. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeHintNodTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val host = HomeHeaderHost()
    private var pane by mutableStateOf(HomeHeaderScene.LIST)
    private lateinit var motion: HomeViewMotion

    @Composable
    private fun Tab(reduced: Boolean) = AppTheme {
        CompositionLocalProvider(LocalReducedMotion provides reduced) {
            HomePaneSwitcher(
                pane = pane,
                desk = { Box(Modifier.fillMaxSize()) },
                list = { Box(Modifier.fillMaxSize()) },
                motion = motion,
                header = { shown, moving ->
                    HomeSharedHeader(
                        host = host,
                        selected = if (shown.desk) HomeView.Desk else HomeView.Inbox,
                        motion = moving,
                        onSelect = { pane = if (it == HomeView.Desk) HomeHeaderScene.DESK else HomeHeaderScene.LIST },
                        creditsSource = null,
                    )
                },
            )
        }
    }

    /** The tab at rest, then the hint; from here on the clock is ours. */
    private fun start(on: HomePane, reduced: Boolean = false) {
        pane = on
        motion = HomeViewMotion(on)
        rule.setContent { Tab(reduced) }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        showHint()
    }

    private fun showHint() = rule.runOnUiThread {
        host.hint = HomeHintUi(HomeHintId.Switch, if (pane.desk) HomeView.Desk else HomeView.Inbox, showId = 7L)
        Snapshot.sendApplyNotifications()
    }

    /** The thumb's start edge, frame by frame. */
    private fun edges(frames: Int, each: () -> Unit = {}): List<Float> = List(frames) {
        rule.mainClock.advanceTimeByFrame()
        each()
        motion.leftEdge
    }

    @Test
    fun list_leansAQuarterOfTheWay_andOnlyTheSwitch() {
        start(HomeHeaderScene.LIST)
        assertEquals("the row settles first", 0f, edges(35).max(), 0f)
        val recomposer = Recomposer.runningRecomposers.value.single()
        val before = recomposer.changeCount
        val edges = edges(70) {
            assertEquals(0f, motion.progress, 0f)
            assertEquals(1f, motion.listAlpha(), 0f)
            assertEquals(0f, motion.deskAlpha(), 0f)
            assertEquals(false, motion.restingDesk)
        }
        assertEquals(0.24f, edges.max(), 0.005f)
        assertEquals("back in its place", 0f, edges.last(), 0f)
        assertEquals("recompositions during the nod", before, recomposer.changeCount)
        assertEquals("once", 0f, edges(200).max(), 0f)
    }

    @Test
    fun widgets_leanBackTowardsTheList() {
        start(HomeHeaderScene.DESK)
        val edges = edges(110)
        assertEquals(0.76f, edges.min(), 0.005f)
        assertEquals(1f, edges.last(), 0f)
    }

    @Test
    fun reducedMotion_noNod() {
        start(HomeHeaderScene.LIST, reduced = true)
        assertEquals(0f, edges(150).max(), 0f)
    }

    @Test
    fun afterARotation_noSecondNod() {
        motion = HomeViewMotion(HomeHeaderScene.LIST)
        val restoration = StateRestorationTester(rule)
        restoration.setContent { Tab(reduced = false) }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        showHint()
        assertTrue(edges(110).max() > 0.2f)

        rule.mainClock.autoAdvance = true
        restoration.emulateSavedInstanceStateRestore()
        rule.mainClock.autoAdvance = false
        assertEquals(0f, edges(150).max(), 0f)
    }

    @Test
    fun touchOnTheOpenSide_stopsTheNod() {
        start(HomeHeaderScene.LIST)
        val touched = edges(50).last()
        assertTrue("the nod is under way: $touched", touched > 0.05f)
        rule.onNodeWithTag("desk_view_toggle_list").performTouchInput { down(center) }
        assertEquals("it waits under the finger", touched, edges(10).last(), 0.02f)
        rule.onNodeWithTag("desk_view_toggle_list").performTouchInput { up() }
        val after = edges(60)
        assertTrue("it goes on to ${after.max()}", after.max() <= touched + 0.02f)
        assertEquals(0f, after.last(), 0f)
    }

    @Test
    fun touchOnTheOtherSide_carriesTheThumbOn_withoutAStepBack() {
        start(HomeHeaderScene.LIST)
        val touched = edges(60).last()
        assertTrue(touched > 0.05f)
        rule.onNodeWithTag("desk_view_toggle_home").performTouchInput {
            down(center)
            up()
        }
        val after = edges(120)
        assertTrue("it falls back to ${after.min()} from $touched", after.min() >= touched - 0.03f)
        assertEquals(1f, after.last(), 0.002f)
        assertEquals(true, motion.restingDesk)
    }
}

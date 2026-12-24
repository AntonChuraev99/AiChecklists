package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.AppWindowSizeClass
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskFixtures
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskItemActions
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskLocalUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.HomeViewMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The desk kept under the list asks for no frames; on screen its countdown, arc and beads live. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HiddenDeskIsStillTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var pane by mutableStateOf(HomeHeaderScene.DESK)
    private var desk by mutableStateOf(DeskFixtures.active())
    private val motion = HomeViewMotion(HomeHeaderScene.DESK)

    /** The desk with a reminder 25 minutes away, then [hidden] or not; from here on the clock is ours. */
    private fun show(hidden: Boolean) {
        rule.setContent {
            AppTheme {
                CompositionLocalProvider(LocalReducedMotion provides false) {
                    HomePaneSwitcher(
                        pane = pane,
                        desk = {
                            DeskContent(
                                state = desk,
                                onIntent = {},
                                actions = DeskItemActions.Preview,
                                nowMillis = DeskFixtures.NowMorning,
                                local = DeskLocalUi(),
                                onLocalChange = {},
                                windowSizeClass = AppWindowSizeClass.Compact,
                                timeZone = DeskFixtures.Tz,
                                skeletonDelayMillis = 0L,
                                wallClock = { DeskFixtures.NowMorning + rule.mainClock.currentTime },
                            )
                        },
                        list = { Box(Modifier.fillMaxSize()) },
                        motion = motion,
                    )
                }
            }
        }
        rule.waitForIdle()
        if (hidden) change { pane = HomeHeaderScene.LIST }
        rule.waitForIdle()
        assertEquals(!hidden, motion.restingDesk)
        rule.mainClock.autoAdvance = false
        frames(SETTLE)
    }

    private fun change(block: () -> Unit) = rule.runOnUiThread {
        block()
        Snapshot.sendApplyNotifications()
    }

    private fun recomposer() = Recomposer.runningRecomposers.value.single()

    /** Of [count] frames, how many ended with something waiting for one more. */
    private fun frames(count: Int): Int = (1..count).count {
        rule.mainClock.advanceTimeByFrame()
        recomposer().hasPendingWork
    }

    /** Things get done, and it is evening: beads, dots, the day's line and the sky all have somewhere to go. */
    private fun doneFromTheList() = change {
        val later = DeskFixtures.allDone()
        desk = later.copy(nowMillis = DeskFixtures.NowEvening)
    }

    @Test
    fun hidden_nothingAsksForAFrame() {
        show(hidden = true)
        val before = recomposer().changeCount
        assertEquals("frames asked for in 10 s", 0, frames(TEN_SECONDS))
        assertEquals("recompositions in 10 s", before, recomposer().changeCount)
    }

    @Test
    fun shown_theCountdownGoesOn() {
        show(hidden = false)
        val before = recomposer().changeCount
        frames(TEN_SECONDS)
        assertTrue("a change a second, was ${recomposer().changeCount - before}", recomposer().changeCount - before >= 9)
    }

    @Test
    fun hidden_newDataIsTakenWithoutAnimating() {
        show(hidden = true)
        doneFromTheList()
        frames(SETTLE)
        assertEquals("frames asked for once the data is in", 0, frames(TEN_SECONDS))
    }

    @Test
    fun shown_newDataAnimates() {
        show(hidden = false)
        doneFromTheList()
        frames(SETTLE)
        assertTrue(recomposer().hasPendingWork)
    }

    /** The glow of a row just added waits for eyes. */
    @Test
    fun hidden_theGlowWaits_andRunsWhenTheDeskShows() {
        show(hidden = true)
        val row = DeskFixtures.todayActive.candidateRows.first().task.item.id
        change { desk = desk.copy(highlightItemId = row) }
        frames(SETTLE)
        assertEquals("frames asked for while hidden", 0, frames(TEN_SECONDS))
        change { pane = HomeHeaderScene.DESK }
        var waited = 0
        while (motion.restingDesk != true && waited++ < TWO_SECONDS) rule.mainClock.advanceTimeByFrame()
        assertEquals("the switch came to rest", true, motion.restingDesk)
        frames(SETTLE)
        assertEquals("the glow runs: every frame asks for the next", SETTLE, frames(SETTLE))
        frames(TWO_SECONDS)
        // A second of the countdown may fall on one of them.
        assertTrue("and ends", frames(SETTLE) <= 1)
    }

    private companion object {
        /** Enough to compose new data and jump to it; the shortest of the desk's animations takes longer. */
        const val SETTLE = 6
        const val TWO_SECONDS = 125
        const val TEN_SECONDS = 625
    }
}

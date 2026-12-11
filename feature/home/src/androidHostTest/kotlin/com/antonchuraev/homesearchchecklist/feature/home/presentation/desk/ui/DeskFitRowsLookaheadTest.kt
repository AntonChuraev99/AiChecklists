package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.layout.approachLayout
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Emulator QA blocker, 2026-12-10 (ANR on Edit Home → Projects → Resize Large → Square): under
 * `animateBounds` a list tile is measured twice a frame — the lookahead pass at its target height,
 * the approach pass at the animated one. When the two heights disagree on whether rows are left out,
 * the rows must still settle instead of spinning the main thread. The animated height is pinned here
 * (an approach that never finishes) so the disagreement holds on every frame; a hang fails on the
 * timeout instead of blocking the suite.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskFitRowsLookaheadTest {

    @get:Rule
    val composeRule = createComposeRule()

    /** Large → Square: the target leaves a row out ("1 more"), the animated, taller frame shows all. */
    @Test(timeout = 60_000)
    fun fitRowsSettleWhenTheTargetHidesRowsTheAnimatedFrameShows() = measureApart(target = 90, animated = 300)

    /** Square → Large: the target shows every row, the animated, shorter frame leaves one out. */
    @Test(timeout = 60_000)
    fun fitRowsSettleWhenTheAnimatedFrameHidesRowsTheTargetShows() = measureApart(target = 300, animated = 90)

    /**
     * R5 word-safe title (gate review S1): the target width is too narrow for the widest word (one ellipsized
     * line), the animated width wraps it — the title flips its child between the two passes inside a header
     * that reads its intrinsics. It must settle, as the fit rows do.
     */
    @Test(timeout = 60_000)
    fun wordSafeTitleSettlesWhenTheTwoPassesPickDifferentChildren() = titleApart(targetWidth = 60, animatedWidth = 320)

    @Test(timeout = 60_000)
    fun wordSafeTitleSettlesWhenTheAnimatedPassIsTheNarrowOne() = titleApart(targetWidth = 320, animatedWidth = 60)

    private fun titleApart(targetWidth: Int, animatedWidth: Int) {
        composeRule.setContent {
            LookaheadScope {
                Box(Modifier.width(targetWidth.dp).height(120.dp)) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .approachLayout(isMeasurementApproachInProgress = { true }) { measurable, constraints ->
                                val w = animatedWidth.dp.roundToPx()
                                val p = measurable.measure(Constraints(maxWidth = w, maxHeight = constraints.maxHeight))
                                layout(p.width, p.height) { p.place(0, 0) }
                            },
                    ) {
                        DeskQuietHeader(null, "Passportholderbag and documents", titleMaxLines = 2)
                    }
                }
            }
        }
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithText("Passportholderbag and documents", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }

    private fun measureApart(target: Int, animated: Int) {
        composeRule.setContent {
            LookaheadScope {
                Box(Modifier.width(200.dp).height(target.dp)) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            // What animateBounds does mid-resize: the content is laid out at the animated
                            // size while the lookahead pass measures it at the target.
                            .approachLayout(isMeasurementApproachInProgress = { true }) { measurable, constraints ->
                                val h = animated.dp.roundToPx()
                                val p = measurable.measure(Constraints.fixed(constraints.maxWidth, h))
                                layout(p.width, p.height) { p.place(0, 0) }
                            },
                    ) {
                        DeskFitRows(
                            count = 3,
                            modifier = Modifier.fillMaxSize(),
                            overflow = { hidden -> Text("$hidden more") },
                        ) { i -> Text("Row $i", Modifier.height(40.dp)) }
                    }
                }
            }
        }
        // Settled (no crash, no endless lookahead) and laid out: the pinned approach frame overhangs the
        // test box, so "displayed" would measure the harness, not the rows.
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Row 0").assertExists()
    }
}

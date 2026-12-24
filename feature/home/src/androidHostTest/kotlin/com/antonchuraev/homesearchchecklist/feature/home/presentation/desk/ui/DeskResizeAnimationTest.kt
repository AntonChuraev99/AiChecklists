package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertIsDisplayed
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.AppWindowSizeClass
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPackInput
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskProjectSummary
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.FirstFitDeskPacker
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Emulator QA blocker, 2026-12-10: Edit Home → Projects → Resize Large, then Resize Square froze the
 * main thread (ANR) while the tile's bounds animated. The live resize — the tile measured by the
 * lookahead pass at its new size and by the approach pass at the animated one — must settle.
 * A hang fails on the timeout instead of blocking the suite.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskResizeAnimationTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @Test(timeout = 60_000)
    fun projectsTileSettlesWhenResizedLargeThenSquareWhileAnimating() = settles(1.3f)

    /** Past 1.15× a lone Square renders Large (the orphan rule): the bounds change only at this scale. */
    @Test(timeout = 60_000)
    fun projectsTileSettlesWhenItsBoundsReallyShrink() = settles(1f)

    private fun settles(fontScale: Float) {
        val density = DeskDensity.of(fontScale)
        val qaProjects = DeskTileData.Projects(
            3,
            listOf(DeskProjectSummary(91L, "QA Five", 3), DeskProjectSummary(92L, "Grocery List", 1), DeskProjectSummary(93L, "QA Empty", 0)),
        )
        val base = DeskFixtures.deviceEditing(density)
        val start = base.copy(tiles = base.tiles + (DeskFixtures.ProjectsId to DeskTileContent.Ready(qaProjects)))
        val state = mutableStateOf<DeskScreenState>(start)
        render(state, fontScale)

        state.value = resized(start, DeskTileSize.Large, density)
        composeRule.waitForIdle()
        state.value = resized(start, DeskTileSize.Square, density)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("QA Five").assertIsDisplayed()
    }

    private fun resized(content: DeskScreenState.Content, size: DeskTileSize, density: DeskDensity): DeskScreenState.Content {
        val placements = content.pack.tiles.map { it.placement }
            .filter { it.briefSlot == null }
            .map { if (it.id == DeskFixtures.ProjectsId) it.copy(size = size) else it }
        return content.copy(pack = FirstFitDeskPacker.pack(DeskPackInput(placements, density)))
    }

    private fun render(state: MutableState<DeskScreenState>, fontScale: Float) {
        RuntimeEnvironment.setQualifiers("w375dp-h843dp-port-460dpi")
        RuntimeEnvironment.setFontScale(fontScale)
        ActivityScenario.launch(ComponentActivity::class.java).onActivity { activity ->
            activity.setContent {
                AppTheme {
                    // Motion on: the freeze lives in the animated bounds (animateBounds + LookaheadScope).
                    CompositionLocalProvider(LocalReducedMotion provides false) {
                        DeskContent(
                            state = state.value,
                            onIntent = {},
                            actions = DeskItemActions.Preview,
                            nowMillis = DeskFixtures.NowMorning,
                            local = DeskLocalUi(),
                            onLocalChange = {},
                            windowSizeClass = AppWindowSizeClass.Compact,
                            timeZone = DeskFixtures.Tz,
                            skeletonDelayMillis = 0L,
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }
}

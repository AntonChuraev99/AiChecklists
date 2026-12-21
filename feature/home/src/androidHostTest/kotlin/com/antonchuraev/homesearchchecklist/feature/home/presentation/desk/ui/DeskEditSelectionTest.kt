package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.AppWindowSizeClass
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskEditEntry
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskEditMode
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPlacement
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Edit Home promises "drag the corner to resize": a tap anywhere on a tile must select it and bring the
 * corner handle, whatever the tile draws under the finger (emulator QA, 2026-12-21: the tiles' own
 * disabled buttons swallowed the tap and no handle ever came).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskEditSelectionTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private val intents = mutableListOf<DeskIntent>()

    @Test
    fun aTapAnywhereOnEveryTileShowsItsResizeHandle() {
        val state = mutableStateOf(everyTile())
        render(state)

        val dead = mutableListOf<String>()
        state.value.pack.tiles.forEach { packed ->
            TapPoints.forEach { point ->
                select(state, null)
                composeRule.onNodeWithTag(deskTileTag(packed.placement.kind, packed.placement.id))
                    .performTouchInput { click(Offset(width * point.x, height * point.y)) }
                composeRule.waitForIdle()
                val handles = composeRule.onAllNodesWithContentDescription(ResizeLabel, substring = true).fetchSemanticsNodes().size
                if (state.value.editMode?.selectedTileId != packed.placement.id || handles != 1) {
                    dead += "${packed.placement.kind} ${packed.renderSize} at $point"
                }
            }
        }
        assertEquals("taps that did not bring the handle", emptyList<String>(), dead)
        assertEquals("nothing in a tile acts in Edit Home", emptyList<DeskIntent>(), intents.filterNot { it is DeskIntent.SelectTile })
    }

    @Test
    fun draggingTheCornerOfATappedTileResizesIt() {
        val state = mutableStateOf(everyTile())
        render(state)
        val week = state.value.pack.tiles.first { it.placement.kind == DeskTileKind.WeekAhead && it.placement.size == DeskTileSize.Wide }.placement
        select(state, null)
        composeRule.onNodeWithTag(deskTileTag(week.kind, week.id)).performTouchInput { click(center) }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription(ResizeLabel, substring = true).performTouchInput { swipe(center, center + Offset(0f, 300f), 400) }
        composeRule.waitForIdle()

        val resize = intents.filterIsInstance<DeskIntent.ResizeTile>().single()
        assertEquals(week.id to DeskTileSize.Large, resize.tileId to resize.size)
    }

    private fun select(state: MutableState<DeskScreenState.Content>, id: Long?) {
        state.value = state.value.copy(editMode = DeskEditMode(DeskEditEntry.Overflow, selectedTileId = id))
        composeRule.waitForIdle()
    }

    /** Every kind at every size it has, in Edit Home. */
    private fun everyTile(): DeskScreenState.Content {
        val catalog = DeskFixtures.catalog()
        val samples: Map<DeskTileKind, DeskTileContent> =
            catalog.pack.tiles.associate { it.placement.kind to catalog.tiles.getValue(it.placement.id) } +
                (DeskTileKind.Today to DeskTileContent.Ready(DeskFixtures.todayActive))
        val placements = DeskTileKind.entries.flatMap { kind -> kind.sizes.map { kind to it } }
            .mapIndexed { i, (kind, size) -> DeskPlacement(200L + i, kind, size, i) }
        return catalog.copy(
            pack = DeskFixtures.pack(placements, DeskDensity.Regular),
            tiles = placements.associate { it.id to samples.getValue(it.kind) },
            editMode = DeskEditMode(DeskEditEntry.Overflow),
        )
    }

    private fun render(state: MutableState<DeskScreenState.Content>) {
        RuntimeEnvironment.setQualifiers("w412dp-h4000dp-port-xhdpi")
        ActivityScenario.launch(ComponentActivity::class.java).onActivity { activity ->
            activity.setContent {
                AppTheme {
                    CompositionLocalProvider(LocalReducedMotion provides true) {
                        DeskContent(
                            state = state.value,
                            onIntent = { intent ->
                                intents += intent
                                if (intent is DeskIntent.SelectTile) {
                                    state.value = state.value.copy(editMode = state.value.editMode?.copy(selectedTileId = intent.tileId))
                                }
                            },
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

    private companion object {
        const val ResizeLabel = "Resize"

        /** The header, the middle, the foot at both ends — clear of the ⋮ in the top end corner. */
        val TapPoints = listOf(Offset(0.2f, 0.25f), Offset(0.5f, 0.5f), Offset(0.25f, 0.8f), Offset(0.75f, 0.8f))
    }
}

package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.AppWindowSizeClass
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Ticking a row on a list tile shrinks its rows while the tile stays on screen (emulator QA blocker,
 * 2026-12-10: IndexOutOfBoundsException in the Checklist tile's row slot). The tile must recompose
 * from N rows to N-1 without touching the row that no longer exists.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskFitRowsShrinkTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @Test
    fun projectsTileSurvivesLosingARowWhileShown() {
        val state = mutableStateOf<DeskScreenState>(DeskFixtures.live())
        render(state)
        val content = state.value as DeskScreenState.Content
        val projects = (content.tiles.getValue(DeskFixtures.ProjectsId) as DeskTileContent.Ready).data as DeskTileData.Projects
        // A project closed: the tile lists one fewer.
        val fewer = projects.copy(top = projects.top.drop(1))
        state.value = content.copy(tiles = content.tiles + (DeskFixtures.ProjectsId to DeskTileContent.Ready(fewer)))
        composeRule.waitForIdle()
    }

    /**
     * Emulator crash, 2026-12-21: an overdue task ticked on the launcher widget leaves `pending` for `done`,
     * so the panel's row COUNT stays 2 while its open rows drop to one. The one-line form exists for open
     * rows only, and its slot for the old second one was recomposed: "Index 1 out of bounds for length 1".
     */
    @Test
    fun todayTileSurvivesARowMovingFromOpenToDone() {
        val state = mutableStateOf<DeskScreenState>(DeskFixtures.overdue())
        val content = state.value as DeskScreenState.Content
        val today = ((content.tiles.getValue(DeskFixtures.TodayId) as DeskTileContent.Ready).data as DeskTileData.Today).copy(overflowCount = 0)
        fun put(data: DeskTileData.Today) = content.copy(tiles = content.tiles + (DeskFixtures.TodayId to DeskTileContent.Ready(data)))
        state.value = put(today)
        render(state)
        val (ticked, open) = today.rows.map { it.task }
        composeRule.onAllNodesWithTag("desk_today_row_${open.item.id}_check").assertCountEquals(1)

        state.value = put(
            today.copy(done = 2, rows = today.rows.drop(1), doneToday = listOf(ticked), leftCount = 1, overdueCount = 1),
        )
        composeRule.waitForIdle()

        composeRule.onAllNodesWithTag("desk_today_row_${open.item.id}_check").assertCountEquals(1)
        composeRule.onAllNodesWithTag("desk_today_row_${ticked.item.id}_check").assertCountEquals(1)
    }

    private fun render(state: androidx.compose.runtime.MutableState<DeskScreenState>) {
        RuntimeEnvironment.setQualifiers("w412dp-h2400dp-port-xhdpi")
        ActivityScenario.launch(ComponentActivity::class.java).onActivity { activity ->
            activity.setContent {
                AppTheme {
                    CompositionLocalProvider(LocalReducedMotion provides true) {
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

    @Test
    fun checklistTileSurvivesLosingARowWhileShown() {
        val state = mutableStateOf<DeskScreenState>(DeskFixtures.liveTwoChecklists())
        RuntimeEnvironment.setQualifiers("w412dp-h2400dp-port-xhdpi")
        ActivityScenario.launch(ComponentActivity::class.java).onActivity { activity ->
            activity.setContent {
                AppTheme {
                    CompositionLocalProvider(LocalReducedMotion provides true) {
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
        val packing = (state.value as DeskScreenState.Content).tiles.getValue(DeskFixtures.LiveSecondChecklistId)
        val data = (packing as DeskTileContent.Ready).data as DeskTileData.Checklist
        composeRule.onAllNodesWithTag("desk_checklist_row_${data.uncheckedRows[1].id}_check").assertCountEquals(1)

        // "Passport" ticked: one unchecked row left, the tile still lists it.
        val ticked = data.copy(done = 1, uncheckedRows = data.uncheckedRows.take(1))
        val content = state.value as DeskScreenState.Content
        state.value = content.copy(tiles = content.tiles + (DeskFixtures.LiveSecondChecklistId to DeskTileContent.Ready(ticked)))
        composeRule.waitForIdle()

        composeRule.onAllNodesWithTag("desk_checklist_row_${data.uncheckedRows[0].id}_check").assertCountEquals(1)
        composeRule.onAllNodesWithTag("desk_checklist_row_${data.uncheckedRows[1].id}_check").assertCountEquals(0)
    }
}

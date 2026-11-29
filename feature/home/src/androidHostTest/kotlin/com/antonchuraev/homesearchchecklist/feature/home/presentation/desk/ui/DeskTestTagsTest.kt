package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.AppWindowSizeClass
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskEditEntry
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskEditMode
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
 * The device-flow scripts (`tests/device-flows/`) select desk controls by these test tags, not by
 * screen position: each tag must exist exactly once on the rendered desk.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskTestTagsTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private fun render(state: DeskScreenState) {
        RuntimeEnvironment.setQualifiers("w412dp-h2400dp-port-xhdpi")
        ActivityScenario.launch(ComponentActivity::class.java).onActivity { activity ->
            activity.setContent {
                AppTheme {
                    CompositionLocalProvider(LocalReducedMotion provides true) {
                        DeskContent(
                            state = state,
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

    private fun assertOne(tag: String) = composeRule.onAllNodesWithTag(tag).assertCountEquals(1)

    @Test
    fun viewModeControlsAndRowChecksAreTagged() {
        val state = DeskFixtures.active()
        render(state)
        assertOne("desk_view_toggle_home")
        assertOne("desk_view_toggle_list")
        assertOne("desk_more_options")
        assertOne("desk_next_reminder_done")
        val today = (state.tiles.getValue(DeskFixtures.TodayId) as DeskTileContent.Ready).data as DeskTileData.Today
        today.rows.forEach { assertOne("desk_today_row_${it.task.item.id}_check") }
    }

    @Test
    fun checklistRowChecksAreTagged() {
        val state = DeskFixtures.live()
        render(state)
        val grocery = (state.tiles.getValue(DeskFixtures.LiveGroceryId) as DeskTileContent.Ready).data as DeskTileData.Checklist
        grocery.uncheckedRows.forEach { assertOne("desk_checklist_row_${it.id}_check") }
    }

    @Test
    fun editModeControlsAreTaggedAndOptionsNameTheirTile() {
        render(DeskFixtures.live().copy(editMode = DeskEditMode(DeskEditEntry.Overflow)))
        assertOne("desk_edit_done")
        assertOne("desk_tile_projects_options")
        assertOne("desk_tile_week_ahead_options")
        assertOne("desk_tile_quick_capture_options")
        // The options button says which widget it belongs to.
        composeRule.onAllNodes(hasTestTag("desk_tile_checklist_options") and hasContentDescription("Grocery List widget options"))
            .assertCountEquals(1)
    }
}

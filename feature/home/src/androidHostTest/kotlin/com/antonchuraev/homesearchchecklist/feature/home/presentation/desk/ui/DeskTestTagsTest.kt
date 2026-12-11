package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.AppWindowSizeClass
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskEditEntry
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskEditMode
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import org.junit.Assert.assertEquals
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
        render(DeskFixtures.liveTwoChecklists().copy(editMode = DeskEditMode(DeskEditEntry.Overflow)))
        assertOne("desk_edit_done")
        assertOne(deskTileOptionsTag(DeskTileKind.Projects, DeskFixtures.ProjectsId))
        assertOne(deskTileOptionsTag(DeskTileKind.WeekAhead, DeskFixtures.WeekId))
        assertOne(deskTileOptionsTag(DeskTileKind.QuickCapture, DeskFixtures.CaptureId))
        // Two Checklist tiles: one tag each, and the label names the tile ON the clickable node itself
        // (unmerged tree) — not on an icon child that accessibility services may report separately.
        listOf(DeskFixtures.LiveGroceryId to "Grocery List", DeskFixtures.LiveSecondChecklistId to "Packing").forEach { (id, name) ->
            composeRule.onAllNodes(
                hasTestTag(deskTileOptionsTag(DeskTileKind.Checklist, id)) and hasClickAction() and hasContentDescription("$name widget options"),
                useUnmergedTree = true,
            ).assertCountEquals(1)
        }
    }

    @Test
    fun wideTodayCarriesItsAddInTheHeaderAndLargeKeepsTheFooter() {
        render(DeskFixtures.device(DeskDensity.Large))
        // Wide Today (one row): the round "+" is the only add — 48dp target, named like the footer.
        composeRule.onAllNodes(
            hasTestTag("desk_today_add") and hasClickAction() and hasContentDescription("Add for today"),
            useUnmergedTree = true,
        ).assertCountEquals(1)
        composeRule.onNodeWithTag("desk_today_add", useUnmergedTree = true)
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
        composeRule.onAllNodesWithText("Add for today").assertCountEquals(0)
    }

    @Test
    fun largeTodayAddIsAlwaysReachableOnce() {
        // (a) A full Large (rows + "N more today"): the "Add for today" row does not fit, so the round
        // header "+" carries the add — the only one (owner decision 2026-12-11).
        render(DeskFixtures.active())
        composeRule.onAllNodes(
            hasTestTag("desk_today_add") and hasClickAction() and hasContentDescription("Add for today"),
            useUnmergedTree = true,
        ).assertCountEquals(1)
        composeRule.onAllNodesWithText("Add for today").assertCountEquals(0)
    }

    @Test
    fun largeTodayWithRoomKeepsTheAddRowAndNoHeaderAdd() {
        // (b) One task in a Large: the add row fits, so there is no header "+".
        val s = DeskFixtures.active()
        render(
            s.copy(
                tiles = s.tiles + (
                    DeskFixtures.TodayId to DeskTileContent.Ready(
                        DeskFixtures.todayActive.copy(rows = DeskFixtures.todayActive.rows.take(1), overflowCount = 0),
                    )
                ),
            ),
        )
        composeRule.onAllNodesWithTag("desk_today_add", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("Add for today").assertCountEquals(1)
    }

    @Test
    fun everyTileContainerAndTheCaptureTitleAreTagged() {
        val state = DeskFixtures.live()
        render(state)
        state.pack.tiles.forEach { assertOne(deskTileTag(it.placement.kind, it.placement.id)) }
        assertOne("desk_capture_title")
    }

    @Test
    fun optionsTagKeepsAStableKindPrefix() {
        assertEquals("desk_tile_projects_7", deskTileTag(DeskTileKind.Projects, 7L))
        assertEquals("desk_tile_next_reminder_42_options", deskTileOptionsTag(DeskTileKind.NextReminder, 42L))
    }
}

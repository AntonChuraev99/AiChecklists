package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.AppWindowSizeClass
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskEditEntry
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskEditMode
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeDeskHeader
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeHeaderHost
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomePane
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeSharedHeader
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
                        // The Home tab draws the header over the desk (one header for both views).
                        val scroll = rememberScrollState()
                        val host = remember {
                            HomeHeaderHost().apply {
                                desk = HomeDeskHeader(mutableStateOf(state), mutableStateOf(DeskLocalUi()), scroll) {}
                            }
                        }
                        HomeSharedHeader(
                            host = host,
                            selected = HomeView.Desk,
                            motion = remember { HomeViewMotion(HomePane(desk = true, transient = false, resolved = true)) },
                            onSelect = {},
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

    /** R6 (owner, 2026-12-21): the pad shows the rows that fit whole and counts the rest. */
    @Test
    fun checklistRowChecksAreTagged() {
        val state = DeskFixtures.live()
        render(state)
        val tile = state.pack.tiles.first { it.placement.id == DeskFixtures.LiveGroceryId }
        assertEquals(DeskTileSize.Large, tile.renderSize)
        val grocery = (state.tiles.getValue(DeskFixtures.LiveGroceryId) as DeskTileContent.Ready).data as DeskTileData.Checklist
        val inTile = hasAnyAncestor(hasTestTag(deskTileTag(DeskTileKind.Checklist, DeskFixtures.LiveGroceryId)))
        val (visible, hidden) = grocery.uncheckedRows.partition { row ->
            composeRule.onAllNodes(inTile and hasText(row.text)).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals("the visible rows lead the list", grocery.uncheckedRows.take(visible.size), visible)
        assertTrue("at least one row is visible", visible.isNotEmpty())
        visible.forEach { assertOne("desk_checklist_row_${it.id}_check") }
        hidden.forEach { composeRule.onAllNodesWithTag("desk_checklist_row_${it.id}_check").assertCountEquals(0) }
        val more = composeRule.onAllNodes(inTile and hasText(" more", substring = true)).fetchSemanticsNodes()
            .map { node -> node.config[SemanticsProperties.Text].joinToString("").substringBefore(" more").toInt() }
        assertEquals("rows + \"N more\" = open items", grocery.uncheckedRows.size, visible.size + more.sum())
        assertEquals("one \"N more\" line, only for hidden rows", if (hidden.isEmpty()) 0 else 1, more.size)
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
        // (a) A full Large: the add stands on the panel's foot beside "N more" (R6, owner 2026-12-21).
        val s = DeskFixtures.active()
        render(s.copy(tiles = s.tiles + (DeskFixtures.TodayId to DeskTileContent.Ready(DeskFixtures.todayFull))))
        composeRule.onAllNodesWithText("1 more").assertCountEquals(1)
        assertOneReachableTodayAdd()
    }

    /** The reminder tile's task is one of the "4 left" and has its row: three rows and "1 more" (FEATURE_SPEC §4.2). */
    @Test
    fun largeTodayRowsAndMoreAddUpToLeft_theReminderTilesTaskIncluded() {
        render(DeskFixtures.active())
        assertEquals(DeskFixtures.todayActive.candidateRows.size, DeskFixtures.todayActive.leftCount)
        composeRule.onAllNodesWithText("4 left").assertCountEquals(1)
        composeRule.onAllNodesWithText("1 more").assertCountEquals(1)
    }

    @Test
    fun largeTodayWithOneTaskKeepsExactlyOneAddInTheSky() {
        // (b) One task in a Large: the round plus over the sheet, and no second add anywhere.
        val s = DeskFixtures.active()
        val one = DeskFixtures.todayActive.rows.take(1)
        render(
            s.copy(
                tiles = s.tiles + (
                    DeskFixtures.TodayId to DeskTileContent.Ready(
                        DeskFixtures.todayActive.copy(rows = one, candidateRows = one, overflowCount = 0, leftCount = 1),
                    )
                ),
            ),
        )
        assertOne("desk_today_add")
        composeRule.onNodeWithTag("desk_today_add").assertIsDisplayed().assertHasClickAction()
        composeRule.onAllNodes(hasText("Add for today") or hasContentDescription("Add for today")).assertCountEquals(1)
    }

    /**
     * Exactly one add in the accessibility tree, named and clickable. The merged tree is the one a screen
     * reader gets: the footer's measuring probe is cleared from it and is never placed.
     */
    private fun assertOneReachableTodayAdd() {
        assertOne("desk_today_add")
        composeRule.onNodeWithTag("desk_today_add").assertIsDisplayed().assertHasClickAction().assertTextContains("Add for today")
        composeRule.onAllNodes(hasText("Add for today") or hasContentDescription("Add for today")).assertCountEquals(1)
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

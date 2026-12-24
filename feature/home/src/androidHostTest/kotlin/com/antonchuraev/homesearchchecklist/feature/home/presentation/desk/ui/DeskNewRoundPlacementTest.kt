package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskCellRect
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskItemSurface
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPackedTile
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPlacement
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The circle that ticks a list's LAST open item and the "New round" that replaces it never share a place:
 * a second quick tap would reset the list the user has just finished.
 *
 *   ./gradlew :feature:home:testAndroidHostTest --tests "*DeskNewRoundPlacementTest*"
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
class DeskNewRoundPlacementTest(private val case: Case) {

    data class Case(val kind: DeskTileKind, val size: DeskTileSize, val width: Int, val fontScale: Float)

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private val last = ChecklistFillItem(text = "Olive oil", checked = false)
    private val checkTag = if (case.kind == DeskTileKind.Progress) "desk_progress_next_${last.id}_check" else "desk_checklist_row_${last.id}_check"

    private fun data(done: Boolean): DeskTileData {
        val struck = List(if (done) 9 else 8) { ChecklistFillItem(text = "Done $it", checked = true) }
        return if (case.kind == DeskTileKind.Progress) {
            DeskTileData.Progress(6L, "Groceries", null, struck.size, 9, last.takeIf { !done }, fillId = 5L)
        } else {
            DeskTileData.Checklist(6L, "Groceries", null, struck.size, 9, listOfNotNull(last.takeIf { !done }), isExample = false, fillId = 5L, doneRows = struck)
        }
    }

    @Test
    fun newRoundIsNotWhereTheLastItemWasTicked() {
        val intents = mutableListOf<DeskIntent>()
        val state = mutableStateOf(data(done = false))
        val density = DeskDensity.of(case.fontScale)
        val unit = deskRowUnit(density)
        RuntimeEnvironment.setQualifiers("w${case.width}dp-h800dp-port-xhdpi")
        RuntimeEnvironment.setFontScale(case.fontScale)
        val env = DeskTileEnv(0L, TimeZone.UTC, density, intents::add, DeskItemActions.Preview, 0L)
        ActivityScenario.launch(ComponentActivity::class.java).onActivity { activity ->
            activity.setContent {
                AppTheme {
                    CompositionLocalProvider(LocalReducedMotion provides true) {
                        DeskTile(
                            DeskPackedTile(DeskPlacement(1L, case.kind, case.size, 0), case.size, DeskCellRect(0, 0, case.size.cols, 2)),
                            DeskTileContent.Ready(state.value),
                            env,
                            Modifier.requiredSize(if (case.size.cols == 4) (case.width - 32).dp else ((case.width - 40) / 2).dp, unit * 2 + DeskGutter),
                        )
                    }
                }
            }
        }
        val circle: Rect = composeRule.onNodeWithTag(checkTag).fetchSemanticsNode().boundsInRoot
        if (case.kind == DeskTileKind.Progress) {
            composeRule.onNodeWithTag(checkTag).assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
            composeRule.onNode(hasTestTag(checkTag) and hasContentDescription("Mark Olive oil done")).performClick()
            assertEquals(listOf(DeskIntent.ToggleItem(6L, 5L, last.id, checked = true, surface = DeskItemSurface.Checklist)), intents)
        }

        state.value = data(done = true)
        composeRule.waitForIdle()

        val button = composeRule.onNodeWithTag("desk_checklist_6_new_round").assertHeightIsAtLeast(48.dp).fetchSemanticsNode().boundsInRoot
        assertFalse("New round $button under the last circle $circle", button.overlaps(circle))
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun cases(): List<Case> = listOf(
            DeskTileKind.Progress to DeskTileSize.Square,
            DeskTileKind.Checklist to DeskTileSize.Square,
            DeskTileKind.Checklist to DeskTileSize.Large,
        ).flatMap { (kind, size) -> listOf(412 to 1f, 360 to 1f, 360 to 1.3f, 360 to 2f).map { (w, fs) -> Case(kind, size, w, fs) } }
    }
}

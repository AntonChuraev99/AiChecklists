package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskCellRect
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPackedTile
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPlacement
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Progress has no deadline (R6 States): an item due yesterday is just the next one. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h800dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskProgressNextRowTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @Test
    fun itemDueYesterday_isLabelledNext_withoutItsDate() {
        val now = DeskFixtures.NowMorning
        val item = ChecklistFillItem(text = "Olive oil", checked = false).withReminderAt(now - 24L * 60L * 60L * 1000L)
        val size = DeskTileSize.Square
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    AppTheme {
                        CompositionLocalProvider(LocalReducedMotion provides true) {
                            DeskTile(
                                packed = DeskPackedTile(DeskPlacement(id = 1L, kind = DeskTileKind.Progress, size = size, order = 0), size, DeskCellRect(0, 0, size.cols, size.rows)),
                                content = DeskTileContent.Ready(DeskTileData.Progress(6L, "Groceries", null, 6, 9, item, fillId = 5L)),
                                env = DeskTileEnv(
                                    nowMillis = now,
                                    timeZone = DeskFixtures.Tz,
                                    density = DeskDensity.Regular,
                                    onIntent = {},
                                    actions = DeskItemActions.Preview,
                                    skeletonDelayMillis = 0L,
                                ),
                                modifier = Modifier.requiredSize(190.dp, 210.dp),
                            )
                        }
                    }
                }
            }
            composeRule.waitForIdle()

            composeRule.onAllNodesWithText("Olive oil", useUnmergedTree = true).assertCountEquals(1)
            composeRule.onAllNodesWithText("Yesterday", substring = true, useUnmergedTree = true).assertCountEquals(0)
            composeRule.onAllNodesWithText("Next", useUnmergedTree = true).assertCountEquals(1)
        }
    }
}

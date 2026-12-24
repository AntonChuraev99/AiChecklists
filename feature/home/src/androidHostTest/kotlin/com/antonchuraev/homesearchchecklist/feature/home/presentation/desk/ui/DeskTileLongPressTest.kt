package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.AppWindowSizeClass
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskIntent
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
 * A long press anywhere on a tile opens the tile menu and fires nothing else — on the header too,
 * whose own click opens the list (emulator QA, 2026-12-10: the list opened under the menu).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskTileLongPressTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @Test
    fun longPressOnAChecklistHeaderOpensTheMenuWithoutOpeningTheList() {
        val intents = mutableListOf<DeskIntent>()
        val menus = mutableListOf<Long?>()
        RuntimeEnvironment.setQualifiers("w412dp-h2400dp-port-xhdpi")
        ActivityScenario.launch(ComponentActivity::class.java).onActivity { activity ->
            activity.setContent {
                AppTheme {
                    CompositionLocalProvider(LocalReducedMotion provides true) {
                        DeskContent(
                            state = DeskFixtures.live(),
                            onIntent = { intents += it },
                            actions = DeskItemActions.Preview,
                            nowMillis = DeskFixtures.NowMorning,
                            local = DeskLocalUi(),
                            onLocalChange = { menus += it.menuTileId },
                            windowSizeClass = AppWindowSizeClass.Compact,
                            timeZone = DeskFixtures.Tz,
                            skeletonDelayMillis = 0L,
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onAllNodesWithText("Grocery List", useUnmergedTree = true).onFirst().performTouchInput { longClick() }
        composeRule.waitForIdle()

        assertTrue("the long press opens the tile menu", DeskFixtures.LiveGroceryId in menus)
        assertEquals("no click under the long press", emptyList<DeskIntent>(), intents.filterIsInstance<DeskIntent.OpenChecklist>())
    }
}

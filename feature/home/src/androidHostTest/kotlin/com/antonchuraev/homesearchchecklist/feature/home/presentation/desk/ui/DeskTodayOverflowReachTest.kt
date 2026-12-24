package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.AppWindowSizeClass
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHeroDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskIntent
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Diff review, 2026-12-10: the rows' fit never lets "N more today" take the last row — when only one of
 * them fits, the row stays and the line goes (`deskFitRows(listOf(138, 138), 178, 0, 109)` → 1 row, no
 * line: Today Large at 1.3× with two-line rows). The Large / Square Today header carries no count of its
 * own, so the hidden tasks must stay reachable from the tile: its header opens the day's list
 * ([DeskIntent.OpenOverflow]) whatever the rows' fit decided.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskTodayOverflowReachTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @Test
    fun largeTodayHeaderOpensTheDaysListSoHiddenRowsStayReachable() {
        val intents = mutableListOf<DeskIntent>()
        RuntimeEnvironment.setQualifiers("w412dp-h2400dp-port-xhdpi")
        ActivityScenario.launch(ComponentActivity::class.java).onActivity { activity ->
            activity.setContent {
                AppTheme {
                    CompositionLocalProvider(LocalReducedMotion provides true) {
                        DeskContent(
                            state = DeskFixtures.active(),
                            onIntent = { intents += it },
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

        composeRule.onNodeWithTag("desk_today_header").assertHasClickAction().performClick()
        composeRule.waitForIdle()

        assertEquals(listOf(DeskIntent.OpenOverflow(DeskHeroDay.Today)), intents.filterIsInstance<DeskIntent.OpenOverflow>())
    }
}

package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The big preview in the "Add a widget" and "Add to home screen" sheets is a picture of a tile: a drag that
 * starts on it scrolls the sheet (emulator QA, 2026-12-21: it did not, and "Add" stayed off the screen), and
 * a tap on it does not reach the tile's own buttons.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h800dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskPreviewScrollTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private val intents = mutableListOf<DeskIntent>()
    private val scroll = ScrollState(0)

    @Test
    fun aDragOnTheGalleryPreviewScrollsTheSheet() = assertDragScrolls { Gallery() }

    @Test
    fun aDragOnTheExportPreviewScrollsTheSheet() = assertDragScrolls { Export() }

    @Test
    fun aTapOnThePreviewDoesNotReachTheTile() {
        show { Gallery() }
        composeRule.onNodeWithTag(TileButton).performScrollTo().performTouchInput { click(center) }
        composeRule.waitForIdle()
        assertEquals(emptyList<DeskIntent>(), intents)
    }

    private fun assertDragScrolls(sheet: @Composable () -> Unit) {
        show(sheet)
        // The tile's own "+ Add for today" marks where the preview is.
        composeRule.onNodeWithTag(TileButton).performScrollTo()
        composeRule.waitForIdle()
        val before = scroll.value
        assertTrue("nothing left to scroll: $before of ${scroll.maxValue}", scroll.maxValue - before > 50)

        composeRule.onNodeWithTag(TileButton).performTouchInput { swipe(center, center - Offset(0f, 300f), 400) }
        composeRule.waitForIdle()

        assertTrue("a drag on the preview did not scroll the sheet (still at $before px)", scroll.value > before)
        assertEquals(emptyList<DeskIntent>(), intents)
    }

    @Composable
    private fun Gallery() = DeskGalleryContent(
        kinds = DeskTileKind.entries,
        selectedKind = DeskTileKind.Today,
        selectedSize = DeskTileSize.Large,
        presets = emptyList(),
        previewContent = { kind -> Today.takeIf { kind == DeskTileKind.Today } },
        env = env(),
        onSelectKind = {},
        onSelectSize = {},
        onAdd = {},
        onPreset = {},
        onSeeAllPresets = {},
        modifier = Modifier.verticalScroll(scroll),
    )

    @Composable
    private fun Export() = DeskExportContent(
        tileTitle = "Today",
        kind = DeskTileKind.Today,
        selectedSize = DeskTileSize.Large,
        content = Today,
        env = env(),
        onSelectSize = {},
        onAdd = {},
        modifier = Modifier.verticalScroll(scroll),
    )

    private fun env() = DeskTileEnv(
        nowMillis = DeskFixtures.NowMorning,
        timeZone = DeskFixtures.Tz,
        density = DeskDensity.Regular,
        onIntent = { intents += it },
        actions = DeskItemActions.Preview,
        skeletonDelayMillis = 0L,
    )

    private fun show(sheet: @Composable () -> Unit) {
        ActivityScenario.launch(ComponentActivity::class.java).onActivity { activity ->
            activity.setContent {
                AppTheme {
                    CompositionLocalProvider(LocalReducedMotion provides true) {
                        Box(Modifier.requiredHeight(400.dp)) { sheet() }
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private companion object {
        const val TileButton = "desk_today_add"
        val Today = DeskTileContent.Ready(DeskFixtures.todayActive)
    }
}

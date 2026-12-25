package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.AppWindowSizeClass
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPlacement
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * "Add to home screen": Android takes no size with a pin request — the launcher places the widget at its
 * provider's own size — so the sheet offers none (owner, 2026-12-21).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h900dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskExportSheetTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private val intents = mutableListOf<DeskIntent>()

    @Test
    fun theSheetOfASquareProjectsTileOffersNoSize_andAddsIt() {
        val catalog = DeskFixtures.catalog()
        val projects = DeskPlacement(ProjectsId, DeskTileKind.Projects, DeskTileSize.Square, 0)
        val sample = catalog.pack.tiles.first { it.placement.kind == DeskTileKind.Projects }.placement.id
        val state = catalog.copy(
            pack = DeskFixtures.pack(listOf(projects), DeskDensity.Regular),
            tiles = mapOf(ProjectsId to catalog.tiles.getValue(sample)),
            exportSupported = true,
        )
        ActivityScenario.launch(ComponentActivity::class.java).onActivity { activity ->
            activity.setContent {
                AppTheme {
                    CompositionLocalProvider(LocalReducedMotion provides true) {
                        DeskContent(
                            state = state,
                            onIntent = { intents += it },
                            actions = DeskItemActions.Preview,
                            nowMillis = DeskFixtures.NowMorning,
                            local = DeskLocalUi(exportTileId = ProjectsId),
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

        val add = composeRule.onNode(hasText("Add to phone screen") and hasClickAction())
        add.performScrollTo().assertIsDisplayed()
        val sizes = SizeNames.filter { name -> composeRule.onAllNodes(hasText(name) and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        assertEquals("sizes offered in the sheet", emptyList<String>(), sizes)

        add.performClick()
        composeRule.waitForIdle()
        assertEquals(ProjectsId, intents.filterIsInstance<DeskIntent.RequestExport>().single().tileId)
    }

    private companion object {
        const val ProjectsId = 7L
        val SizeNames = listOf("Small", "Square", "Wide", "Large")
    }
}

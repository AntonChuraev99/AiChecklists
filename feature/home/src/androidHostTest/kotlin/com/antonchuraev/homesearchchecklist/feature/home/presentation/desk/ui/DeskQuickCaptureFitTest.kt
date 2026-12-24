package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskCellRect
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPackedTile
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPlacement
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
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
 * Quick capture keeps all three actions whole: every capture button is at least [MinButton] tall and
 * lies inside the tile — in the gallery preview (the tile drawn at the Regular box) and on the desk,
 * at the owner's Pixel 9 (375dp, 460dpi, fontScale 1.3). Owner report 2026-12-10: the preview of the
 * Square tile squeezed "Link" into a 13dp green sliver with no text.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskQuickCaptureFitTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private fun render(fontScale: Float, content: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers("w375dp-h843dp-port-460dpi")
        RuntimeEnvironment.setFontScale(fontScale)
        ActivityScenario.launch(ComponentActivity::class.java).onActivity { activity ->
            activity.setContent {
                AppTheme {
                    CompositionLocalProvider(LocalReducedMotion provides true) { content() }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun env(fontScale: Float) = DeskTileEnv(
        nowMillis = DeskFixtures.NowMorning,
        timeZone = DeskFixtures.Tz,
        density = DeskDensity.of(fontScale),
        onIntent = {},
        actions = DeskItemActions.Preview,
        skeletonDelayMillis = 0L,
    )

    /**
     * The three capture buttons inside [tag]: whole height, inside the tile's bounds. [picture] = the gallery
     * preview, whose semantics are cleared: its buttons are only in the unmerged tree.
     */
    private fun assertThreeWholeButtons(tag: String, scale: Float = 1f, picture: Boolean = false) {
        val tile = composeRule.onNodeWithTag(tag).getBoundsInRoot()
        val inTile: SemanticsMatcher = hasAnyAncestor(hasTestTag(tag))
        val buttons = composeRule.onAllNodes(hasClickAction() and inTile, useUnmergedTree = picture).fetchSemanticsNodes()
        assertEquals("three capture actions", 3, buttons.size)
        buttons.forEach { node ->
            val b = with(composeRule.density) {
                val r = node.boundsInRoot
                Triple(r.top.toDp(), r.bottom.toDp(), r.height.toDp())
            }
            assertTrue("button ${node.config} is ${b.third} tall, min $MinButton", b.third >= MinButton * scale - 0.5.dp)
            assertTrue("button ${node.config} ends at ${b.second}, tile at ${tile.bottom}", b.second <= tile.bottom + 0.5.dp)
            assertTrue("button ${node.config} starts at ${b.first}, tile at ${tile.top}", b.first >= tile.top - 0.5.dp)
        }
    }

    private fun previewWell(size: DeskTileSize) {
        render(1.3f) {
            Box(Modifier.width(311.dp)) {
                Box(Modifier.testTag(TILE)) {
                    DeskTilePreviewWell(DeskTileKind.QuickCapture, size, DeskTileContent.Ready(DeskTileData.QuickCapture), env(1.3f))
                }
            }
        }
        // The well scales a tile wider than its room (311 − 24dp) down, exactly as DeskTilePreviewWell does.
        val tileW = 76f * size.cols + 8f * (size.cols - 1)
        assertThreeWholeButtons(TILE, scale = minOf(1f, (311f - 24f) / tileW), picture = true)
    }

    private fun deskTile(size: DeskTileSize, fontScale: Float, w: Dp, h: Dp) {
        render(fontScale) {
            DeskTile(
                packed = DeskPackedTile(
                    DeskPlacement(id = 1L, kind = DeskTileKind.QuickCapture, size = size, order = 0),
                    renderSize = size,
                    cells = DeskCellRect(0, 0, size.cols, size.rows),
                ),
                content = DeskTileContent.Ready(DeskTileData.QuickCapture),
                env = env(fontScale),
                modifier = Modifier.requiredSize(w, h).testTag(TILE),
            )
        }
        assertThreeWholeButtons(TILE)
    }

    @Test
    fun galleryPreview_square_keepsLinkWhole() = previewWell(DeskTileSize.Square)

    @Test
    fun galleryPreview_wide_keepsButtonsWhole() = previewWell(DeskTileSize.Wide)

    /** Owner's desk: col = (375 − 32 − 24) / 4, R = 104 at 1.3×. */
    @Test
    fun desk_square_atOwnerConfig() = deskTile(DeskTileSize.Square, 1.3f, 167.5.dp, 216.dp)

    @Test
    fun desk_wide_atOwnerConfig() = deskTile(DeskTileSize.Wide, 1.3f, 343.dp, 104.dp)

    /** The smallest Square: 360dp at 1.0× (R = 88). */
    @Test
    fun desk_square_at360() = deskTile(DeskTileSize.Square, 1.0f, 160.dp, 184.dp)

    private companion object {
        const val TILE = "audit_tile"
        val MinButton = 40.dp
    }
}

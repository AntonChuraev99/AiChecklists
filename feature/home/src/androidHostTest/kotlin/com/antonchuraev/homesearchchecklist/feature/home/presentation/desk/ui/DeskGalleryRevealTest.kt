package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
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
import kotlin.math.abs

/**
 * A tap on a sample opens its block under the row, often below the fold: the owner did not see it (2026-12-23).
 * The sheet scrolls to it, so "Add" is always on the screen. 360×640, the smallest screen; [show]'s height is what
 * the sheet leaves for the scroll.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskGalleryRevealTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private val scroll = ScrollState(0)
    private var kind by mutableStateOf<DeskTileKind?>(null)
    private var size by mutableStateOf(DeskTileSize.Square)

    @Test
    fun addIsOnTheScreenAfterATapOnTheLastRow() {
        show()
        tap(DeskTileKind.QuickCapture)
        assertRevealed()
    }

    @Test
    fun withReducedMotionToo() {
        show(reducedMotion = true)
        tap(DeskTileKind.QuickCapture)
        assertRevealed()
    }

    @Test
    fun withLargeLettersToo() {
        RuntimeEnvironment.setFontScale(1.3f)
        show()
        tap(DeskTileKind.QuickCapture)
        assertRevealed()
    }

    /** Down the grid and back up: the block that was open closes above, below or in the same row. */
    @Test
    fun downTheGridAndBackUp() {
        show()
        (DeskTileKind.catalog + DeskTileKind.catalog.reversed()).zipWithNext().filter { (a, b) -> a != b }.forEach { (_, next) ->
            tap(next)
            assertRevealed()
        }
    }

    @Test
    fun aBlockTallerThanTheSheetShowsItsFoot() {
        show(height = 320.dp)
        tap(DeskTileKind.QuickCapture)
        assertRevealed(height = 320.dp)
    }

    @Test
    fun aLargerSizeKeepsAddOnTheScreen() {
        show()
        tap(DeskTileKind.Checklist)
        DeskTileKind.Checklist.sizes.forEach {
            size = it
            composeRule.waitForIdle()
            assertRevealed()
        }
    }

    @Test
    fun theGalleryOpenedWithAWidgetChosenShowsIt() {
        kind = DeskTileKind.QuickCapture
        size = DeskTileKind.QuickCapture.defaultSize
        show()
        assertRevealed()
    }

    @Test
    @Config(qualifiers = "w360dp-h1400dp-port-xhdpi")
    fun aBlockAlreadyWholeOnTheScreenDoesNotMoveTheSheet() {
        show(height = 1200.dp)
        tap(DeskTileKind.catalog.first { it in FIRST_ROW })
        assertEquals("the sheet moved with the block in full view", 0, scroll.value)
    }

    /** The sheet glides there; with reduced motion it is there at once. */
    @Test
    fun theSheetGlidesUnlessMotionIsReduced() {
        show()
        assertTrue("it jumps", stopsOnTheWay() > 3)
    }

    @Test
    fun reducedMotionJumps() {
        show(reducedMotion = true)
        assertEquals("stops on the way", 0, stopsOnTheWay())
    }

    /** How many places the sheet is seen at between where it was and where it stops. */
    private fun stopsOnTheWay(): Int {
        composeRule.onNodeWithTag(DeskTileKind.QuickCapture.tag()).performScrollTo()
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false
        val seen = mutableListOf(scroll.value)
        composeRule.runOnUiThread {
            kind = DeskTileKind.QuickCapture
            size = DeskTileKind.QuickCapture.defaultSize
            // The clock is stopped, so nothing else tells the composition that they changed.
            Snapshot.sendApplyNotifications()
        }
        repeat(120) {
            composeRule.mainClock.advanceTimeByFrame()
            // Runs what the frame posted to the main thread; the clock stands.
            composeRule.waitForIdle()
            seen += scroll.value
        }
        composeRule.mainClock.autoAdvance = true
        assertRevealed()
        assertTrue("nothing to scroll", seen.last() > seen.first())
        return seen.distinct().size - 2
    }

    private fun DeskTileKind.tag() = "desk_gallery_${tagName()}"

    private fun tap(next: DeskTileKind) {
        composeRule.onNodeWithTag(next.tag()).performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(next, kind)
    }

    private fun assertRevealed(height: Dp = SHEET) {
        val add = composeRule.onNodeWithTag("desk_gallery_add").getUnclippedBoundsInRoot()
        assertTrue("$kind $size: 'Add' is at ${add.top}..${add.bottom} of $height", add.top >= (-0.5).dp && add.bottom <= height + 0.5.dp)
        val block = composeRule.onNodeWithTag("desk_gallery_details").getUnclippedBoundsInRoot()
        if (block.height + 20.dp <= height) {
            assertTrue("$kind $size: the block is at ${block.top}..${block.bottom} of $height", block.top >= (-0.5).dp && block.bottom <= height + 0.5.dp)
        } else {
            val blank = height - block.bottom
            assertTrue("$kind $size: $blank under a block too tall for the sheet, not 20dp", abs(blank.value - 20f) <= 1f)
        }
    }

    private fun show(height: Dp = SHEET, reducedMotion: Boolean = false) {
        ActivityScenario.launch(ComponentActivity::class.java).onActivity { activity ->
            activity.setContent {
                AppTheme {
                    CompositionLocalProvider(LocalReducedMotion provides reducedMotion) {
                        Box(Modifier.fillMaxSize()) {
                            Box(Modifier.height(height)) {
                                DeskGalleryContent(
                                    kinds = DeskTileKind.catalog,
                                    selectedKind = kind,
                                    selectedSize = size,
                                    presets = emptyList(),
                                    previewContent = { null },
                                    env = DeskTileEnv(DeskFixtures.NowMorning, DeskFixtures.Tz, DeskDensity.Regular, onIntent = {}, actions = DeskItemActions.Preview, skeletonDelayMillis = 0L),
                                    onSelectKind = {
                                        kind = it
                                        size = it.defaultSize
                                    },
                                    onSelectSize = { size = it },
                                    onAdd = {},
                                    onPreset = {},
                                    onSeeAllPresets = {},
                                    modifier = Modifier.verticalScroll(scroll),
                                )
                            }
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private companion object {
        /** 640dp less the status bar, the sheet's handle and the navigation bar. */
        val SHEET = 520.dp
        val FIRST_ROW = setOf(DeskTileKind.Today, DeskTileKind.NextReminder)
    }
}

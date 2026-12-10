package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import androidx.activity.ComponentActivity
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppCreditsChip
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppCreditsChipDefaults
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The Home tab's animated List ⇄ desk swap ([HomePaneSwitcher]) and the header-height coupling it
 * ships with (owner 2026-12-10).
 *
 * The desk stand-in scrolls with `rememberScrollState()` exactly like `DeskScreen`, so the scroll
 * survival below is the production `SaveableStateProvider` path, not a fake of it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomePaneSwitcherTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var pane by mutableStateOf(DESK)
    private var deskScroll: ScrollState? = null
    private var deskStarts = 0

    private fun setSwitcher() {
        rule.setContent {
            AppTheme {
                HomePaneSwitcher(
                    pane = pane,
                    desk = {
                        val scroll = rememberScrollState()
                        deskScroll = scroll
                        LaunchedEffect(Unit) { deskStarts++ }
                        Column(Modifier.testTag(DESK_TAG).fillMaxSize().verticalScroll(scroll)) {
                            repeat(60) { Box(Modifier.height(80.dp)) { Text("Tile $it") } }
                        }
                    },
                    list = { Box(Modifier.testTag(LIST_TAG).fillMaxSize()) },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    @Test
    fun deskScroll_survivesSwitchToListAndBack_withTheAnimationRunToTheEnd() {
        setSwitcher()
        rule.waitForIdle()
        runBlocking { deskScroll!!.scrollTo(1_500) }
        rule.waitForIdle()

        pane = LIST
        rule.waitForIdle() // the clock auto-advances: the exit animation runs to completion
        rule.onNodeWithTag(DESK_TAG).assertDoesNotExist() // the desk really left composition

        pane = DESK
        rule.waitForIdle()
        rule.onNodeWithTag(DESK_TAG).assertExists()
        assertEquals(1_500, deskScroll!!.value)
        assertEquals("the desk re-entered once per switch, not once per frame", 2, deskStarts)
    }

    @Test
    fun midSwitch_bothPanesAreOnScreen_noBlankFrame() {
        setSwitcher()
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false

        pane = LIST
        Snapshot.sendApplyNotifications()
        rule.mainClock.advanceTimeBy(64)
        rule.onNodeWithTag(DESK_TAG).assertExists()
        rule.onNodeWithTag(LIST_TAG).assertExists()

        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        rule.onNodeWithTag(DESK_TAG).assertDoesNotExist()
        rule.onNodeWithTag(LIST_TAG).assertExists()
    }

    @Test
    fun reversingMidSwitch_keepsOneDesk_andItsScroll() {
        setSwitcher()
        rule.waitForIdle()
        runBlocking { deskScroll!!.scrollTo(900) }
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false

        pane = LIST
        Snapshot.sendApplyNotifications()
        rule.mainClock.advanceTimeBy(64)
        rule.onNodeWithTag(LIST_TAG).assertExists() // the swap really started
        pane = DESK // tap back before the swap settles: the exiting desk is re-targeted, not re-created
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()

        rule.onNodeWithTag(DESK_TAG).assertExists()
        rule.onNodeWithTag(LIST_TAG).assertDoesNotExist()
        assertEquals(900, deskScroll!!.value)
        assertEquals(1, deskStarts)
    }

    /**
     * The switch's track is DRAWN at [AppCreditsChipDefaults.visualHeight]; it must equal the chip's
     * drawn pill. Measured in pixels, not layout: the chip's clickable lays out at the 48dp touch
     * target while painting only its pill in the middle.
     */
    @Test
    @Config(qualifiers = "w375dp-h843dp-460dpi")
    fun creditsChipDrawsItsDeclaredVisualHeight_atEveryFontScale() {
        val scales = listOf(1.0f, 1.3f, 2.0f)
        var scale by mutableStateOf(scales.first())
        var declared = 0.dp
        var densityValue = 1f
        rule.setContent {
            val base = LocalDensity.current
            densityValue = base.density
            CompositionLocalProvider(LocalDensity provides Density(base.density, scale)) {
                AppTheme {
                    declared = AppCreditsChipDefaults.visualHeight()
                    Column(Modifier.background(Color.White)) {
                        Box(Modifier.testTag("chip_count")) { AppCreditsChip(credits = 85, onClick = {}) }
                        Box(Modifier.testTag("chip_cta")) { AppCreditsChip(credits = 0, onClick = {}) }
                    }
                }
            }
        }
        for (s in scales) {
            scale = s
            rule.waitForIdle()
            for (tag in listOf("chip_count", "chip_cta")) {
                val drawnPx = paintedRows(rule.onNodeWithTag(tag).captureToImage().asAndroidBitmap())
                assertEquals("$tag drawn height at fontScale $s", declared.value, drawnPx / densityValue, 1f)
            }
        }
    }

    /** Rows holding any non-white pixel, first to last. */
    private fun paintedRows(bitmap: android.graphics.Bitmap): Int {
        val painted = (0 until bitmap.height).filter { y ->
            (0 until bitmap.width).any { x -> bitmap.getPixel(x, y) != android.graphics.Color.WHITE }
        }
        return if (painted.isEmpty()) 0 else painted.last() - painted.first() + 1
    }

    private companion object {
        val DESK = HomePane(desk = true, transient = false, resolved = true)
        val LIST = HomePane(desk = false, transient = false, resolved = true)
        const val DESK_TAG = "pane_desk"
        const val LIST_TAG = "pane_list"
    }
}

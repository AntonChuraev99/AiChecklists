package com.antonchuraev.homesearchchecklist.navigation

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.activation.WidgetPromoSheet
import com.antonchuraev.homesearchchecklist.csat.CsatBottomSheet
import com.antonchuraev.homesearchchecklist.csat.CsatRating
import com.antonchuraev.homesearchchecklist.csat.CsatState
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AdaptiveSheetOrDialog
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.updatefeed.presentation.components.WidgetInstructionOverlay
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * In a short window the sheets of the app shell can be scrolled to their last control, whole and not
 * squeezed. Frames of both ends go to `build/sheet-report`, they are not goldens.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppSheetReachabilityTest(private val window: Window, private val sheet: Sheet) {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @After
    fun restoreFontScale() = RuntimeEnvironment.setFontScale(1f)

    @OptIn(ExperimentalRoborazziApi::class)
    @Test
    fun theLastControlIsReachable() {
        RuntimeEnvironment.setQualifiers(window.qualifiers)
        RuntimeEnvironment.setFontScale(window.fontScale)
        ActivityScenario.launch(ComponentActivity::class.java).onActivity { activity ->
            activity.setContent { AppTheme(darkTheme = false) { sheet.show() } }
        }
        composeRule.waitForIdle()
        val name = "build/sheet-report/${sheet.name}_${window.name}"
        captureScreenRoboImage("${name}_top.png", RoborazziOptions(taskType = RoborazziTaskType.Record))

        repeat(6) {
            composeRule.onAllNodes(isRoot()).onLast().performTouchInput {
                swipe(Offset(centerX, height * 0.75f), Offset(centerX, height * 0.35f), durationMillis = 100)
            }
            composeRule.waitForIdle()
        }
        captureScreenRoboImage("${name}_end.png", RoborazziOptions(taskType = RoborazziTaskType.Record))

        val last = composeRule.onNodeWithText(sheet.last, useUnmergedTree = true).fetchSemanticsNode()
        val laidOut = mutableListOf<TextLayoutResult>()
        last.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(laidOut)
        val line = laidOut.single()
        assertTrue("'${sheet.last}' got ${last.size.height}px of ${line.multiParagraph.height}", last.size.height >= line.multiParagraph.height - 1)
        assertTrue("'${sheet.last}' is cut: ${last.boundsInRoot}", last.boundsInRoot.height >= last.size.height - 1)
    }

    enum class Window(val qualifiers: String, val fontScale: Float) {
        Short("w360dp-h560dp-port-xhdpi", 1.6f),
        Landscape("w760dp-h360dp-land-xhdpi", 1.3f),
    }

    enum class Sheet(val last: String, val show: @Composable () -> Unit) {
        WidgetPromo("Not now", { WidgetPromoSheet({}, {}, {}) }),
        VoiceSpeed("Slower", { VoiceSpeedSheet(slower = false, onSelect = {}, onDismiss = {}) }),
        Csat("Submit", { CsatBottomSheet(CsatState(showBottomSheet = true, selectedRating = CsatRating.NotGood), {}) }),
        // App.kt hosts it in a raw sheet; the scroll is the overlay's own.
        WidgetInstruction("Got it", { AdaptiveSheetOrDialog(onDismiss = {}, scrollable = false) { WidgetInstructionOverlay({}) } }),
        AddWidget("Got it", {
            AdaptiveSheetOrDialog(onDismiss = {}, scrollable = false) {
                // The widget's own drawing needs Koin; it is no part of the scroll.
                AddWidgetContent(byHand = true, asking = false, onAdd = {}, onDone = {}, preview = {})
            }
        }),
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}_{1}")
        fun cases(): List<Array<Any>> = Window.entries.flatMap { window -> Sheet.entries.map { arrayOf(window, it) } }
    }
}

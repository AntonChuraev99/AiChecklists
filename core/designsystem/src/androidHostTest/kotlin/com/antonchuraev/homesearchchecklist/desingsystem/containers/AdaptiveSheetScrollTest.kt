package com.antonchuraev.homesearchchecklist.desingsystem.containers

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Scrolling inside the shared sheet: every row can be reached, and a fling that runs out at an edge of
 * the content leaves the sheet where it is.
 *
 * Material3 1.4.0 hands the leftover fling velocity to the sheet's own settle spring even when the sheet
 * already rests at its anchor (`ConsumeSwipeWithinBottomSheetBoundsNestedScrollConnection.onPostFling`),
 * so the whole sheet jumps off its place and back.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h560dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AdaptiveSheetScrollTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private var dismissed = 0

    @Test
    fun theLastRowOfAPlainColumnIsReachable_phone() = assertLastRowReachable { Rows() }

    @Test
    @Config(qualifiers = "w760dp-h360dp-land-xhdpi")
    fun theLastRowOfAPlainColumnIsReachable_dialog() = assertLastRowReachable { Rows() }

    /** A host that brings its own scroll must keep working inside the container's one. */
    @Test
    fun theLastRowIsReachable_whenTheContentScrollsItself() = assertLastRowReachable { ScrollingRows() }

    @Test
    fun theLastRowIsReachable_whenTheContentIsALazyColumn() = assertLastRowReachable {
        LazyColumn { items(ROWS) { Row(it) } }
    }

    @Test
    fun aFlingThatEndsAtTheTopLeavesTheSheetInPlace() {
        show { ScrollingRows() }
        fling(up = true)
        composeRule.waitForIdle()
        assertStaysPut("fling down to the top") { fling(up = false) }
    }

    @Test
    fun aFlingThatEndsAtTheBottomLeavesTheSheetInPlace() {
        show { ScrollingRows() }
        assertStaysPut("fling up to the end") { repeat(3) { fling(up = true) } }
    }

    /** What must survive: at the top of the content a swipe down closes the sheet. */
    @Test
    fun aSwipeDownFromTheTopOfTheContentClosesTheSheet() {
        show { ScrollingRows() }
        fling(up = false)
        composeRule.waitForIdle()
        assertEquals(1, dismissed)
    }

    /** A slow short pull from the top moves the sheet and lets it return. */
    @Test
    fun aShortPullFromTheTopReturnsTheSheet() {
        show { ScrollingRows() }
        val rest = handleTop()
        composeRule.onNodeWithTag(BODY).performTouchInput {
            swipe(Offset(centerX, 100f), Offset(centerX, 180f), durationMillis = 1200)
        }
        composeRule.waitForIdle()
        assertEquals(0, dismissed)
        assertEquals(rest, handleTop(), 0.5f)
    }

    private fun assertLastRowReachable(content: @Composable () -> Unit) {
        show(content)
        repeat(12) { fling(up = true) }
        composeRule.waitForIdle()
        val last = composeRule.onNodeWithTag("row${ROWS - 1}").fetchSemanticsNode()
        val window = last.root!!.semanticsOwner.rootSemanticsNode.boundsInRoot
        val shown: Rect = last.boundsInRoot
        // Its own size too: a Column that ran out of height lays the rows below out with none.
        assertEquals("the last row was squeezed", ROW_PX, last.size.height)
        assertTrue("the last row is cut: $shown in $window", shown.height >= ROW_PX - 1 && shown.bottom <= window.bottom)
    }

    private fun assertStaysPut(what: String, gesture: () -> Unit) {
        val rest = handleTop()
        composeRule.mainClock.autoAdvance = false
        gesture()
        var worst = 0f
        repeat(120) {
            composeRule.mainClock.advanceTimeByFrame()
            val moved = handleTop() - rest
            if (abs(moved) > abs(worst)) worst = moved
        }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        assertTrue("$what moved the sheet by $worst px", abs(worst) <= 1f)
        assertEquals("$what closed the sheet", 0, dismissed)
    }

    private fun handleTop(): Float =
        composeRule.onNodeWithContentDescription("Drag handle", useUnmergedTree = true).fetchSemanticsNode().positionInRoot.y

    private fun fling(up: Boolean) {
        composeRule.onNodeWithTag(BODY).performTouchInput {
            val low = Offset(centerX, visibleSize.height * 0.8f)
            val high = Offset(centerX, visibleSize.height * 0.2f)
            swipe(if (up) low else high, if (up) high else low, durationMillis = 60)
        }
    }

    private fun show(content: @Composable () -> Unit) {
        ActivityScenario.launch(ComponentActivity::class.java).onActivity { activity ->
            activity.setContent {
                AppTheme {
                    AdaptiveSheetOrDialog(onDismiss = { dismissed++ }) {
                        Column(Modifier.testTag(BODY)) { content() }
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Composable
    private fun Rows() = Column { repeat(ROWS) { Row(it) } }

    @Composable
    private fun ScrollingRows() = Column(Modifier.verticalScroll(rememberScrollState())) { repeat(ROWS) { Row(it) } }

    @Composable
    private fun Row(index: Int) = Text("Row $index", Modifier.testTag("row$index").fillMaxWidth().height(56.dp).padding(16.dp))

    private companion object {
        const val ROWS = 20

        /** 56dp at xhdpi. */
        const val ROW_PX = 112
        const val BODY = "sheet_body"
    }
}

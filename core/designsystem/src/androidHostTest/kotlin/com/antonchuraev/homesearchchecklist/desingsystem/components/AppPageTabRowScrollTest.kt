package com.antonchuraev.homesearchchecklist.desingsystem.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** When the tabs move by themselves: only to bring a selected tab wholly into view, clear of the dissolving edges. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppPageTabRowScrollTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var selected by mutableIntStateOf(0)

    private fun show(vararg titles: String) {
        rule.setContent {
            AppTheme {
                AppPageTabRow(
                    pages = titles.map { PageTab(it) },
                    selectedIndex = selected,
                    onSelect = {},
                    modifier = Modifier.width(RowWidth),
                    trailing = { Box(Modifier.size(MenuWidth)) },
                )
            }
        }
        rule.waitForIdle()
    }

    private fun tab(index: Int) = rule.onNodeWithTag("page_tab_$index").getUnclippedBoundsInRoot()

    private fun assertClearOfTheEdges(index: Int) {
        rule.onNodeWithTag("page_tab_$index").assertIsDisplayed()
        assertTrue("starts at ${tab(index).left}", tab(index).left >= AppPageTabRowDefaults.StartInset)
        assertTrue("ends at ${tab(index).right}", tab(index).right <= SolidEnd)
    }

    @Test
    fun aTabInViewMovesNothing() {
        show("Inbox", "Repairs", "Holiday in the mountains", "Work")
        assertEquals(AppPageTabRowDefaults.StartInset, tab(0).left)
        selected = 1
        rule.waitForIdle()
        assertEquals("the first tab stays where it was", AppPageTabRowDefaults.StartInset, tab(0).left)
    }

    @Test
    fun aHiddenTabComesIntoView_andTheWayBackToo() {
        show("Inbox", "Repairs", "Groceries", "Holiday", "Work", "Garden")
        selected = 3
        rule.waitForIdle()
        assertClearOfTheEdges(3)
        selected = 0
        rule.waitForIdle()
        assertEquals(AppPageTabRowDefaults.StartInset, tab(0).left)
    }

    @Test
    fun aTabUnderTheDissolvingEdgeComesOutOfIt() {
        // The third title fits the row, but not the part of it that is drawn solid.
        show("Inbox", "Repairs", "Plan 2027", "Groceries", "Work")
        val before = tab(2).right
        assertTrue("the case itself: ends at $before", before > SolidEnd)
        selected = 2
        rule.waitForIdle()
        assertClearOfTheEdges(2)
    }

    /** "Work" was wholly past the edge and "Groceries" ended just before it: nothing said the row scrolls. */
    @Test
    fun aRowThatScrollsAlwaysHasATabAcrossItsEnd() {
        for (viewport in 200..420) for (second in 60..160 step 5) {
            val widths = listOf(100.dp, second.dp, 80.dp, 90.dp, 70.dp, 120.dp)
            val inset = AppPageTabRowDefaults.StartInset
            val gap = tabGapWithPeek(widths, viewport.dp, inset, inset)
            val ends = widths.runningFold(inset) { start, width -> start + width + gap }
            val across = widths.indices.any { ends[it] <= (viewport - 32).dp && ends[it] + widths[it] >= (viewport + 8).dp }
            val fits = ends.last() - gap + inset <= viewport.dp
            assertTrue("viewport $viewport, second $second, gap $gap", across || fits)
        }
    }

    @Test
    fun theEdgeOfAHiddenTabIsThereToSee() {
        show("Inbox today", "Groceries list", "Work", "Garden")
        val edge = RowWidth - MenuWidth
        val seen = (0..3).filter { rule.onAllNodesWithTag("page_tab_$it").fetchSemanticsNodes().isNotEmpty() }.map { tab(it) }
        assertTrue("edge $edge, tabs ${seen.map { it.left to it.right }}", (0..3).any { index ->
            rule.onAllNodesWithTag("page_tab_$index").fetchSemanticsNodes().isNotEmpty() &&
                tab(index).left <= edge - 32.dp && tab(index).right >= edge + 7.dp
        })
    }

    private companion object {
        val RowWidth: Dp = 300.dp
        val MenuWidth: Dp = 48.dp
        val SolidEnd: Dp = RowWidth - MenuWidth - AppPageTabRowDefaults.EdgeFade
    }
}

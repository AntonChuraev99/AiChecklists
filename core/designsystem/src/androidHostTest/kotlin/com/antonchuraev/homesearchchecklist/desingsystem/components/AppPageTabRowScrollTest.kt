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
        assertTrue("the case itself: ends at $before", before > SolidEnd && before <= RowWidth - MenuWidth)
        selected = 2
        rule.waitForIdle()
        assertClearOfTheEdges(2)
    }

    private companion object {
        val RowWidth: Dp = 300.dp
        val MenuWidth: Dp = 48.dp
        val SolidEnd: Dp = RowWidth - MenuWidth - AppPageTabRowDefaults.EdgeFade
    }
}

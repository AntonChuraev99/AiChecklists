package com.antonchuraev.homesearchchecklist.feature.home.presentation.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.antonchuraev.homesearchchecklist.desingsystem.components.GroupPosition
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.MyDayTask
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertTrue

/**
 * An unticked task must lose its line. Taking a decoration off with `null` left the line on the reused
 * text paint; only the pixels show it, so the text of a row ticked and unticked is compared with the text
 * of a row that was never ticked.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-any-420dpi-keyshidden-nonav")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TaskStrikeOffTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun taskRow_unticked_drawsItsTextLikeANeverTickedRow() = assertLineComesOff { done, modifier ->
        TaskRow(
            item = ChecklistFillItem(text = Title, checked = done),
            compact = false,
            onCheckedChange = {},
            onDetailsClick = {},
            modifier = modifier.fillMaxWidth(),
            nowMillis = 0L,
        )
    }

    @Test
    fun dayTaskRow_unticked_drawsItsTextLikeANeverTickedRow() = assertLineComesOff { done, modifier ->
        DayTaskRow(
            task = MyDayTask(
                id = "1",
                checklistId = 1L,
                fillId = 1L,
                itemId = "1",
                title = Title,
                checklistName = "Inbox",
                isInbox = true,
                dueAt = 0L,
                isRecurring = false,
            ),
            due = null,
            position = GroupPosition.Single,
            onToggle = {},
            onOpen = {},
            modifier = modifier,
            done = done,
        )
    }

    private fun assertLineComesOff(row: @Composable (done: Boolean, modifier: Modifier) -> Unit) {
        var done by mutableStateOf(true)
        composeTestRule.setContent {
            AppTheme(darkTheme = false) {
                Column {
                    row(done, Modifier.testTag(Toggled))
                    row(false, Modifier.testTag(Fresh))
                }
            }
        }
        composeTestRule.waitForIdle()
        // The ticked row has to be drawn once: the line is left over from that draw.
        textPixels(Toggled)

        done = false
        composeTestRule.waitForIdle()

        val toggled = textPixels(Toggled)
        val fresh = textPixels(Fresh)
        assertTrue(toggled.size == fresh.size, "text sizes differ: ${toggled.size} vs ${fresh.size}")
        val differing = toggled.indices.count { toggled[it] != fresh[it] }
        assertTrue(differing == 0, "unticked text differs from a never ticked one in $differing pixels (line left on it)")
    }

    private fun textPixels(rowTag: String): IntArray {
        val bitmap = composeTestRule
            .onNode(hasText(Title) and hasAnyAncestor(hasTestTag(rowTag)), useUnmergedTree = true)
            .captureToImage()
            .asAndroidBitmap()
        return IntArray(bitmap.width * bitmap.height).also {
            bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        }
    }
}

private const val Title = "Call the dentist"
private const val Toggled = "toggled"
private const val Fresh = "fresh"

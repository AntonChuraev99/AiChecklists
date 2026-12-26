package com.antonchuraev.homesearchchecklist.desingsystem.components

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.ChatComposerCard
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/**
 * A text the app puts into a field (an example of the first screen, the words after "Skip", dictation) leaves the
 * caret at its END: at the start the person's next words landed before it, "|Call Mom". Typing never moves the caret.
 *
 * Run:
 *   ./gradlew :core:designsystem:testAndroidHostTest --tests "*TextFieldCaretTest*"
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-420dpi")
class TextFieldCaretTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private var text by mutableStateOf("")

    private fun show(tag: String): SemanticsNodeInteraction {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            AppTheme {
                if (tag == APP_FIELD) {
                    AppTextField(value = text, onValueChange = { text = it }, modifier = Modifier.testTag(APP_FIELD))
                } else {
                    ChatComposerCard(
                        text = text,
                        onTextChange = { text = it },
                        onSend = {},
                        placeholder = "",
                        onPlusClick = {},
                        onVoiceRecordingStarted = {},
                        onVoiceRecordingStopped = {},
                        onVoiceRecordingCancelled = {},
                    )
                }
            }
        }
        settle()
        return composeTestRule.onNodeWithTag(tag)
    }

    // A focused field blinks for ever, so the clock is driven by hand.
    private fun settle() = repeat(3) { composeTestRule.mainClock.advanceTimeByFrame() }

    private fun put(words: String) {
        composeTestRule.runOnUiThread {
            text = words
            Snapshot.sendApplyNotifications()
        }
        settle()
    }

    private fun SemanticsNodeInteraction.assertField(expected: String, caret: Int) {
        val config = fetchSemanticsNode().config
        assertEquals(expected, config[SemanticsProperties.EditableText].text)
        assertEquals(TextRange(caret), config[SemanticsProperties.TextSelectionRange])
    }

    private fun check(tag: String) {
        val field = show(tag)
        // Put in from outside, into an empty field and over other words.
        put("Call Mom")
        field.assertField("Call Mom", caret = 8)
        put("Pay the bill")
        field.assertField("Pay the bill", caret = 12)

        // Typed at the end and in the middle.
        field.performTextInput("s")
        settle()
        field.assertField("Pay the bills", caret = 13)
        field.performTextInputSelection(TextRange(4))
        settle()
        field.performTextInput("a")
        settle()
        field.performTextInput("ll ")
        settle()
        field.assertField("Pay all the bills", caret = "Pay all ".length)

        // Cleared by Send, then filled again.
        put("")
        put("Water")
        field.assertField("Water", caret = 5)
    }

    @Test
    fun appTextField() = check(APP_FIELD)

    @Test
    fun chatComposer() = check("chat_composer_field")

    /** The host may refuse a change (a length limit): the field shows the host's text, the caret stays by the edit. */
    @Test
    fun aRefusedEdit_leavesTheHostsText() {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            AppTheme { AppTextField(value = "Pay the bill", onValueChange = {}, modifier = Modifier.testTag(APP_FIELD)) }
        }
        settle()
        val field = composeTestRule.onNodeWithTag(APP_FIELD)
        field.performTextInputSelection(TextRange(4))
        settle()
        field.performTextInput("x")
        settle()
        assertEquals("Pay the bill", field.fetchSemanticsNode().config[SemanticsProperties.EditableText].text)
    }

    private companion object {
        const val APP_FIELD = "app_field"
    }
}

package com.antonchuraev.homesearchchecklist.feature.analyze.presentation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.antonchuraev.homesearchchecklist.core.filepicker.api.picker.FilePickerLauncher
import com.antonchuraev.homesearchchecklist.core.filepicker.api.picker.FilePickerResult
import com.antonchuraev.homesearchchecklist.core.filepicker.api.picker.FilePickerType
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.InputDataType
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** One tap on a source is the choice itself: the picker, the field or the recorder opens at once. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp")
class AnalyzeSourceListTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val koinRule = NoOpLoggerKoinRule()

    private val opened = mutableListOf<FilePickerType>()
    private val answers = mutableMapOf<FilePickerType, (FilePickerResult?) -> Unit>()
    private val intents = mutableListOf<AnalyzeScreenIntent>()

    private fun showList() = composeTestRule.setContent {
        val pickers = rememberSourcePickers(
            onIntent = { intents += it },
            rememberLauncher = { type, onResult ->
                answers[type] = onResult
                remember(type) { FilePickerLauncher { opened += type } }
            },
        )
        AppTheme {
            AnalyzeContent(AnalyzeScreenState(), { intents += it }, pickers.photo, pickers.document)
        }
    }

    @Test
    fun oneTapOnPhoto_opensOnePicker_evenWhenTappedTwice() {
        showList()
        composeTestRule.onNodeWithTag("analyze_source_photo").performClick()
        composeTestRule.onNodeWithTag("analyze_source_photo").performClick()
        composeTestRule.runOnIdle {
            assertEquals(listOf(FilePickerType.IMAGE), opened)
            answers.getValue(FilePickerType.IMAGE)(FilePickerResult("/n.jpg", "n.jpg", "image/jpeg"))
            assertEquals(listOf<AnalyzeScreenIntent>(AnalyzeScreenIntent.OnPhotoPicked("/n.jpg", "n.jpg")), intents)
        }
    }

    @Test
    fun theFileRow_asksForBothKinds_andPassesTheTypeOn() {
        showList()
        composeTestRule.onNodeWithTag("analyze_source_file").performClick()
        composeTestRule.runOnIdle {
            assertEquals(listOf(FilePickerType.DOCUMENT), opened)
            answers.getValue(FilePickerType.DOCUMENT)(FilePickerResult("/l.pdf", "l.pdf", "application/pdf"))
            answers.getValue(FilePickerType.DOCUMENT)(null)
            assertEquals(
                listOf(
                    AnalyzeScreenIntent.OnDocumentPicked("/l.pdf", "l.pdf", "application/pdf"),
                    AnalyzeScreenIntent.OnPickerCancelled(setOf(InputDataType.PDF, InputDataType.TEXT_FILE)),
                ),
                intents,
            )
        }
    }

    @Test
    fun theLinkPage_opensWithTheCaretInTheField() {
        composeTestRule.setContent {
            AppTheme {
                AnalyzeScreenContent(AnalyzeScreenState(selectedInputType = InputDataType.WEB_LINK), { intents += it })
            }
        }
        composeTestRule.onNodeWithTag("analyze_url_field").assertIsFocused()
    }

    @Test
    fun shortOfCredits_theButtonOfTheListAsksForMore() {
        composeTestRule.setContent {
            AppTheme { AnalyzeScreenContent(AnalyzeScreenState(aiCredits = 8, aiActionCost = 20), { intents += it }) }
        }
        composeTestRule.onNodeWithTag("analyze_get_credits").assertIsDisplayed().performClick()
        composeTestRule.runOnIdle { assertEquals(listOf<AnalyzeScreenIntent>(AnalyzeJobIntent.OnUpgradeClick), intents) }
    }
}

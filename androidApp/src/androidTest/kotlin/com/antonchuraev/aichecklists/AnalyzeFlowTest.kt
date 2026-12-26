package com.antonchuraev.aichecklists

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Test

/**
 * UI tests for the AI Analysis flow.
 *
 * Note: Test Orchestrator clears app data; the wallet is whatever registration gave this install.
 *
 * Tests cover:
 * 1. Navigate to analyze screen and verify input types
 * 2. Select input types and verify cost info
 * 3. The main button works for any wallet
 * 4. Back navigation
 * 5. Input type selection changes
 */
class AnalyzeFlowTest : BaseUiTest() {

    private fun goToAnalyze() {
        skipOnboardingAndGoToMain()
        navigateToAnalyze()
    }

    @Test
    @Smoke
    fun analyzeScreen_displaysInputTypeOptions() {
        goToAnalyze()

        // All five sources are offered, each by its own visible label ("File" takes PDF and text).
        listOf(
            ANALYZE_SOURCE_PHOTO,
            ANALYZE_SOURCE_FILE,
            ANALYZE_SOURCE_LINK,
            ANALYZE_SOURCE_TEXT,
            ANALYZE_SOURCE_VOICE,
        ).forEach { label ->
            composeTestRule
                .onNodeWithText(label)
                .assertIsDisplayed()
        }
    }

    @Test
    fun analyzeScreen_selectInputTypeShowsCostAndAnalyzeButton() {
        goToAnalyze()

        // Select the paste-text material
        composeTestRule
            .onNodeWithText(ANALYZE_SOURCE_TEXT)
            .performClick()
        waitForIdle()

        // Cost info should appear
        composeTestRule
            .onNodeWithText("You have", substring = true)
            .assertIsDisplayed()

        assertAnalyzeMainButtonShown()
    }

    @Test
    fun analyzeScreen_selectWebLinkShowsCostInfo() {
        goToAnalyze()

        // Select the web-link material
        composeTestRule
            .onNodeWithText(ANALYZE_SOURCE_LINK)
            .performClick()
        waitForIdle()

        // Cost info should appear
        composeTestRule
            .onNodeWithText("You have", substring = true)
            .assertIsDisplayed()

        assertAnalyzeMainButtonShown()
    }

    @Test
    fun analyzeScreen_hasOneWorkingMainButton_forAnyWallet() {
        goToAnalyze()

        // Select an input type to show the bottom bar
        composeTestRule
            .onNodeWithText(ANALYZE_SOURCE_TEXT)
            .performClick()
        waitForIdle()

        // A short wallet used to disable the button; now it leads to more credits.
        assertAnalyzeMainButtonShown()
    }

    @Test
    fun analyzeScreen_showsCostInfoWithCreditsAmount() {
        goToAnalyze()

        // Select an input type
        composeTestRule
            .onNodeWithText(ANALYZE_SOURCE_TEXT)
            .performClick()
        waitForIdle()

        // Cost info should be displayed (e.g., "Costs 20 credits. You have 100.")
        composeTestRule
            .onNodeWithText("You have", substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun analyzeScreen_backNavigatesToTemplates() {
        goToAnalyze()

        // Verify we're on analyze screen — its list of sources.
        composeTestRule
            .onNodeWithText(ANALYZE_SOURCE_LIST_ANCHOR)
            .assertIsDisplayed()

        // Press back - goes from Analyze to Templates
        pressBack()
        waitForIdle()

        // Should be on Templates screen
        waitUntil(3000) {
            composeTestRule.onAllNodesWithText("Create Manually")
                .fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun analyzeScreen_inputTypeSelectionChanges() {
        goToAnalyze()

        // A photo or a file would open the system picker, so the round goes over the other sources.
        composeTestRule
            .onNodeWithText(ANALYZE_SOURCE_LINK)
            .performClick()
        waitForIdle()

        reopenAnalyzeSourceList()
        composeTestRule
            .onNodeWithText(ANALYZE_SOURCE_TEXT)
            .performClick()
        waitForIdle()

        assertAnalyzeMainButtonShown()
    }
}

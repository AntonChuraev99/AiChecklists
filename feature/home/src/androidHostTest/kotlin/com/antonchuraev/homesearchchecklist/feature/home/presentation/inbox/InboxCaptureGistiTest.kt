package com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox

import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.core.common.api.AiEntrySource
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyzeInputKind
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureAskGistiTag
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureProjectChipTag
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.TaskDraft
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NoOpAppLogger
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/**
 * What the cloud and the project mark of the capture dock do, through the real [InboxScreen]. Focus stands in
 * for the keyboard, which Robolectric does not raise, see [InboxCapturePlannerFocusTest].
 *
 *   ./gradlew :feature:home:testAndroidHostTest --tests "*InboxCaptureGistiTest*"
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class InboxCaptureGistiTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val intents = mutableListOf<InboxIntent>()
    private var dockOpen by mutableStateOf(true)
    private var dockClosed = false

    @Before
    fun setUp() {
        stopKoin()
        startKoin {
            modules(
                module {
                    single<AnalyticsTracker> { InboxAiEntryAnalyticsTest.NoOpAnalytics }
                    single<AppLogger> { NoOpAppLogger }
                },
            )
        }
    }

    @After
    fun tearDown() = stopKoin()

    @Test
    fun withText_theCloudAsksAtOnce() {
        show("Pay the invoice")
        rule.onNodeWithTag(CaptureAskGistiTag).performClick()
        rule.waitForIdle()
        assertEquals(1, intents.count { it == InboxIntent.OnAskGistiClick })
        rule.onNodeWithTag(SHEET_ASK).assertDoesNotExist()
    }

    @Test
    fun withText_theCloudOpensTheSheet_andSendsNothing() {
        show(TEXT)
        openSheet()
        assertEquals(0, intents.count { it == InboxIntent.OnAskGistiClick })
        rule.onNodeWithText(ASK_ABOUT_TEXT).assertExists()
    }

    @Test
    fun withText_theRowOfTheSheetSendsOnce() {
        show(TEXT)
        openSheet()
        rule.onNodeWithTag(SHEET_ASK).performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(1, intents.count { it == InboxIntent.OnAskGistiClick })
        rule.onNodeWithTag(SHEET_ASK).assertDoesNotExist()
    }

    @Test
    fun withText_closingTheSheetReturnsTheFieldAndItsText() {
        show(TEXT)
        openSheet()
        rule.runOnUiThread { @Suppress("DEPRECATION") ShadowDialog.getLatestDialog().onBackPressed() }
        rule.waitForIdle()
        rule.onNodeWithTag(SHEET_ASK).assertDoesNotExist()
        assertEquals(0, intents.count { it == InboxIntent.OnAskGistiClick })
        assertEquals(0, intents.count { it is InboxIntent.OnQuickAddTextChanged })
        assertEquals("the dock stays", false, dockClosed)
        field().assertIsFocused().assertTextEquals(TEXT)
    }

    @Test
    fun emptyField_theCloudOpensTheSheet_andBackReturnsToTheField() {
        show()
        field().assertIsFocused()
        openSheet()
        assertEquals("nothing is asked yet", 0, intents.count { it == InboxIntent.OnAskGistiClick })
        field().assertIsNotFocused()

        rule.runOnUiThread { @Suppress("DEPRECATION") ShadowDialog.getLatestDialog().onBackPressed() }
        rule.waitForIdle()
        rule.onNodeWithTag(SHEET_ASK).assertDoesNotExist()
        assertEquals("the dock stays", false, dockClosed)
        field().assertIsFocused()
    }

    @Test
    fun theFirstRowOfTheSheetAsks() {
        show()
        openSheet()
        rule.onNodeWithTag(SHEET_ASK).performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(1, intents.count { it == InboxIntent.OnAskGistiClick })
        rule.onNodeWithTag(SHEET_ASK).assertDoesNotExist()
    }

    @Test
    fun everySourceOfTheSheetOpensItsOwnInput() {
        show()
        val kinds = listOf(AnalyzeInputKind.PHOTO, AnalyzeInputKind.PDF, AnalyzeInputKind.WEB_LINK, AnalyzeInputKind.VOICE)
        kinds.forEach { kind ->
            openSheet()
            rule.onNodeWithTag("capture_source_${kind.name.lowercase()}").performScrollTo().performClick()
            rule.waitForIdle()
        }
        assertEquals(kinds.map { InboxIntent.OnAiSourceTapped(it, AiEntrySource.CAPTURE_DOCK_INBOX) }, intents.filterIsInstance<InboxIntent.OnAiSourceTapped>())
    }

    @Test
    fun theProjectMarkOpensTheProjectPicker() {
        show()
        rule.onNodeWithTag(CaptureProjectChipTag).performClick()
        rule.waitForIdle()
        assertEquals(1, intents.count { it == InboxIntent.OnCapturePickerOpen })
    }

    @Test
    fun theSheetDoesNotWaitForTheNextDock() {
        show()
        openSheet()
        dockOpen = false
        rule.waitForIdle()
        dockOpen = true
        rule.waitForIdle()
        rule.onNodeWithTag(SHEET_ASK).assertDoesNotExist()
        field().assertIsFocused()
    }

    private fun field() = rule.onNode(hasSetTextAction())

    private fun openSheet() {
        rule.onNodeWithTag(CaptureAskGistiTag).performClick()
        rule.waitForIdle()
        rule.onNodeWithTag(SHEET_ASK).assertExists()
    }

    private fun show(text: String = "") {
        rule.setContent {
            AppTheme(darkTheme = false) {
                InboxScreen(
                    state = InboxScreenState.Content(
                        pages = listOf(InboxPage(checklistId = 1L, title = "Inbox", isInbox = true, tasks = emptyList())),
                        draft = TaskDraft(text = text),
                    ),
                    contentBottomPadding = 0.dp,
                    onIntent = { intents += it },
                    snackbarHostState = SnackbarHostState(),
                    swallowRootBack = false,
                    createDockOpen = dockOpen,
                    onCreateDockDismiss = { dockClosed = true },
                )
            }
        }
        rule.waitForIdle()
    }

    private companion object {
        const val SHEET_ASK = "capture_gisti_ask"
        const val TEXT = "Pay the invoice"
        const val ASK_ABOUT_TEXT = "Ask Gisti about this text"
    }
}

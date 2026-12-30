package com.antonchuraev.homesearchchecklist.feature.home.presentation.detail

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentOpener
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.SmartDateParserImpl
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.PendingRepeatConfig
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderTab
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureAskGistiTag
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.ItemCreateReminderPreset
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.PendingItemAttachment
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest
import kotlinx.datetime.TimeZone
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
 * The capture dock of the project screen, through the real [ChecklistDetailContent]: the "when" pill, the
 * paperclip and the cloud. Its twin for the tabs is `InboxCaptureGistiTest`.
 *
 *   ./gradlew :feature:home:testAndroidHostTest --tests "*DetailCaptureDockTest*"
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class DetailCaptureDockTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val intents = mutableListOf<ChecklistDetailIntent>()
    private val asked = mutableListOf<String>()
    private var state by mutableStateOf(
        ChecklistDetailState.Content(
            checklist = Checklist(id = 2L, name = "Groceries", items = emptyList()),
            defaultFill = ChecklistFill(id = 1L, checklistId = 2L, name = "Groceries", items = emptyList()),
            itemCreateMode = true,
        ),
    )

    @Before
    fun setUp() {
        stopKoin()
        startKoin {
            modules(
                module {
                    single<AnalyticsTracker> { InboxAiEntryAnalyticsTest.NoOpAnalytics }
                    single<AppLogger> { NoOpAppLogger }
                    single { AttachmentOpener() }
                },
            )
        }
    }

    @After
    fun tearDown() = stopKoin()

    // ── "When" ──

    @Test
    fun theCalendarAsksForTheSheet_notForTheBarePicker() {
        show()
        rule.onNodeWithTag("capture_calendar").performClick()
        assertEquals(listOf(ChecklistDetailIntent.OnItemCreateReminderSheetRequested), dockIntents())
    }

    @Test
    fun aRepeatStandsInThePill_opensItsTab_andTheCrossTakesItBack() {
        show { copy(itemCreateRepeat = PendingRepeatConfig()) }
        rule.onNodeWithTag("capture_today").assertDoesNotExist()
        rule.onNodeWithTag("capture_tomorrow").assertDoesNotExist()
        rule.onNodeWithTag("capture_calendar").performClick()
        rule.onNodeWithTag("capture_calendar_clear").performClick()
        assertEquals(
            listOf(ChecklistDetailIntent.OnItemCreateRepeatRequested, ChecklistDetailIntent.OnItemCreateRepeatRemoved),
            dockIntents(),
        )
    }

    @Test
    fun aDateOfTheWordsHasNoCross_aChosenOneHas() {
        val words = "Call mum tomorrow at 10:00"
        val token = SmartDateParserImpl(NoOpAppLogger).parse(words, System.currentTimeMillis(), TimeZone.currentSystemDefault())
        show { copy(pendingItemInput = words, parsedToken = token) }
        rule.onNodeWithTag("capture_tomorrow").assertExists()
        rule.onNodeWithTag("capture_tomorrow_clear").assertDoesNotExist()

        state = state.copy(
            itemCreateReminderAt = System.currentTimeMillis() + 5 * 86_400_000L,
            itemCreateReminderPreset = ItemCreateReminderPreset.CUSTOM,
        )
        rule.waitForIdle()
        rule.onNodeWithTag("capture_calendar_clear").performClick()
        assertEquals(listOf(ChecklistDetailIntent.OnItemCreateReminderSet(null)), dockIntents())
    }

    /** One pill, one answer: a repeat out of sight behind a date would still ring. */
    @Test
    fun aDateFromTheSheetTakesThePlaceOfTheRepeat() {
        show { copy(itemCreateRepeat = PendingRepeatConfig(), itemCreateRepeatSheetOpen = true, activeReminderTab = ReminderTab.ONCE) }
        rule.onNodeWithTag("reminder_sheet_once_tomorrowmorning").performScrollTo().performClick()
        val sent = dockIntents()
        assertEquals(ChecklistDetailIntent.OnItemCreateRepeatRemoved, sent.first())
        assertEquals(1, sent.count { it is ChecklistDetailIntent.OnItemCreateReminderSet && it.at != null })
        assertEquals(2, sent.size)
    }

    /** The pill names what Send will save: the repeat of the words with its hour, not its first date. */
    @Test
    fun aRepeatOfTheWordsStandsInThePillAsARepeat() {
        showTyped("Water plants every day at 9")
        rule.onNodeWithTag("capture_tomorrow").assertDoesNotExist()
        rule.onNodeWithTag("capture_today").assertDoesNotExist()
        rule.onNodeWithTag("capture_calendar").assertTextContains("day 09:00", substring = true)
        rule.onNodeWithTag("capture_calendar_clear").assertDoesNotExist()
    }

    /** A repeat without an hour is not saved, so the pill has no answer. */
    @Test
    fun aRepeatOfTheWordsWithoutAnHourLeavesThePillEmpty() {
        showTyped("Water plants every day")
        rule.onNodeWithTag("capture_tomorrow").assertTextEquals("Tomorrow")
    }

    private fun showTyped(words: String) {
        val token = SmartDateParserImpl(NoOpAppLogger).parse(words, System.currentTimeMillis(), TimeZone.currentSystemDefault())
        show { copy(pendingItemInput = words, parsedToken = token) }
    }

    @Test
    fun theSheetPausesTheField() {
        show(text = TEXT)
        field().assertIsFocused()
        state = state.copy(itemCreateRepeatSheetOpen = true)
        rule.waitForIdle()
        field().assertIsNotFocused()
        state = state.copy(itemCreateRepeatSheetOpen = false)
        rule.waitForIdle()
        field().assertIsFocused().assertTextEquals(TEXT)
    }

    // ── The paperclip ──

    @Test
    fun thePaperclipOfTheFieldAttaches() {
        show()
        rule.onNodeWithTag("capture_attach").assertContentDescriptionEquals("Add file").performClick()
        assertEquals(listOf(ChecklistDetailIntent.OnItemCreateAttachClick), dockIntents())
    }

    // ── The cloud ──

    @Test
    fun emptyField_theCloudOpensTheChatAtOnce_withNothingToSend() {
        show()
        rule.onNodeWithTag(CaptureAskGistiTag).performClick()
        rule.waitForIdle()
        assertEquals(listOf(""), asked)
        rule.onNodeWithTag(SHEET_ASK).assertDoesNotExist()
    }

    @Test
    fun withText_theCloudOpensTheSheet_andOnlyItsRowSendsOnce() {
        show(text = TEXT)
        openSheet()
        assertEquals(emptyList<String>(), asked)
        rule.onNodeWithText("Ask Gisti about this text").assertExists()
        rule.onNodeWithTag("capture_source_photo").assertDoesNotExist()
        rule.onNodeWithText("Or a list from").assertDoesNotExist()

        rule.onNodeWithTag(SHEET_ASK).performClick()
        rule.waitForIdle()
        assertEquals(listOf(TEXT), asked)
        rule.onNodeWithTag(SHEET_ASK).assertDoesNotExist()
    }

    @Test
    fun withText_closingTheSheetReturnsTheFieldAndItsText() {
        show(text = TEXT)
        openSheet()
        field().assertIsNotFocused()
        rule.runOnUiThread { @Suppress("DEPRECATION") ShadowDialog.getLatestDialog().onBackPressed() }
        rule.waitForIdle()
        rule.onNodeWithTag(SHEET_ASK).assertDoesNotExist()
        assertEquals(emptyList<String>(), asked)
        assertEquals("the plate stays, the draft too", emptyList<ChecklistDetailIntent>(), dockIntents())
        field().assertIsFocused().assertTextEquals(TEXT)
    }

    @Test
    fun withAFile_thereIsNoCloud() {
        show { copy(itemCreatePendingAttachments = listOf(PendingItemAttachment("/tmp/a.pdf", "a.pdf", "application/pdf"))) }
        rule.onNodeWithTag(CaptureAskGistiTag).assertDoesNotExist()
        rule.onNodeWithTag("capture_important").assertExists()
    }

    private fun field() = rule.onNode(hasSetTextAction())

    private fun openSheet() {
        rule.onNodeWithTag(CaptureAskGistiTag).performClick()
        rule.waitForIdle()
        rule.onNodeWithTag(SHEET_ASK).assertExists()
    }

    /** What the dock and its sheets sent; the screen's own status checks are not of interest. */
    private fun dockIntents() = intents.filterNot { it is ChecklistDetailIntent.OnNotificationsStatusCheck }

    private fun show(text: String = "", change: ChecklistDetailState.Content.() -> ChecklistDetailState.Content = { this }) {
        state = state.copy(pendingItemInput = text).change()
        rule.setContent {
            AppTheme(darkTheme = false) {
                ChecklistDetailContent(
                    state = state,
                    onIntent = { intents += it },
                    useInlineAddRow = true,
                    onAskGisti = { asked += it },
                )
            }
        }
        rule.waitForIdle()
    }

    private companion object {
        const val SHEET_ASK = "capture_gisti_ask"
        const val TEXT = "Pay the invoice"
    }
}

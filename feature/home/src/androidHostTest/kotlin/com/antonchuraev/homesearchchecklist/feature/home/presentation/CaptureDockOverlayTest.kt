package com.antonchuraev.homesearchchecklist.feature.home.presentation

import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentOpener
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarContentTag
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.ChecklistDetailContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.ChecklistDetailState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.DetailContentTag
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxContentTag
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxPage
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodayScreenState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The capture dock is an OVERLAY: opening it must not resize, move or clip the screen beneath.
 *
 * ## The defect (owner, Pixel 9, 2026-12-10)
 * Inbox with the dock open and the keyboard up: the project-chip row under the header was cut in
 * half by the dock's top edge. The dock was hosted in `AppScaffold(bottomBar = …)`, and a Scaffold
 * sizes its content slot as `window − bottomBar`, with the slot itself padded by `ime ∪ navigationBars`
 * — so the taller the dock and the keyboard, the shorter the page, until the header and the chip row
 * were clipped. The checklist detail's capture plate and the Calendar tab hosted the same dock the
 * same way.
 *
 * ## Why a short window stands in for the keyboard
 * Robolectric never raises an IME (`WindowInsets.ime` is 0 in every frame), but the keyboard is not
 * the cause, only one way of reaching it: what clips the page is the dock taking its height out of
 * the scaffold. 375 × 412dp at 460dpi and fontScale 1.3 is the owner's Pixel 9 with its keyboard
 * subtracted — 843dp tall, a ~430dp keyboard — so the dock lands where it landed on the device.
 *
 * ## What is asserted
 * The page container's bounds in the root (clipped by its ancestors, which is what a user sees) are
 * the same with the dock closed and open. On the Inbox, additionally, the project-chip row itself —
 * the element the owner reported.
 *
 * Run:
 *   ./gradlew :feature:home:testAndroidHostTest --tests "*CaptureDockOverlayTest*"
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = KeyboardUpPixel9)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CaptureDockOverlayTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun setUp() {
        RuntimeEnvironment.setFontScale(OwnerFontScale)
        stopKoin()
        startKoin {
            modules(
                module {
                    single<AnalyticsTracker> { NoopAnalytics }
                    single<AppLogger> { NoopLogger }
                    single { AttachmentOpener() }
                },
            )
        }
    }

    @After
    fun tearDown() {
        RuntimeEnvironment.setFontScale(1f)
        stopKoin()
    }

    @Test
    fun inbox_openingTheDock_doesNotResizeOrClipThePage() {
        var open by mutableStateOf(false)
        composeTestRule.setContent {
            AppTheme {
                InboxScreen(
                    state = inboxState(),
                    contentBottomPadding = 0.dp,
                    onIntent = {},
                    snackbarHostState = SnackbarHostState(),
                    swallowRootBack = false,
                    createDockOpen = open,
                    onCreateDockDismiss = {},
                )
            }
        }
        val pageClosed = bounds(InboxContentTag)
        val chipsClosed = chipRowBounds()

        open = true
        composeTestRule.waitForIdle()

        assertTrue("the chip row did not render with the dock closed", chipsClosed.isNotEmpty())
        assertEquals(
            "the Inbox page changed size when the capture dock opened — the dock is taking its " +
                "height out of the page instead of being drawn over it",
            pageClosed,
            bounds(InboxContentTag),
        )
        assertEquals(
            "the project-chip row is clipped or moved by the open capture dock (owner report: " +
                "chips cut in half by the dock's top edge)",
            chipsClosed,
            chipRowBounds(),
        )
    }

    @Test
    fun calendar_openingTheDock_doesNotResizeOrClipThePage() {
        var open by mutableStateOf(false)
        composeTestRule.setContent {
            AppTheme {
                CalendarScreen(
                    todayState = TodayScreenState.Empty,
                    calendarState = CalendarState.Empty,
                    drawerState = null,
                    onTodayReminderClick = { _, _ -> },
                    onTodayRetry = {},
                    onCalendarIntent = {},
                    captureDockOpen = open,
                    captureEnabled = true,
                    onAddTaskRowClick = {},
                )
            }
        }
        val pageClosed = bounds(CalendarContentTag)

        open = true
        composeTestRule.waitForIdle()

        assertEquals(
            "the Calendar page changed size when the capture dock opened",
            pageClosed,
            bounds(CalendarContentTag),
        )
    }

    @Test
    fun detail_openingTheCapturePlate_doesNotResizeOrClipThePage() {
        var open by mutableStateOf(false)
        composeTestRule.setContent {
            AppTheme {
                ChecklistDetailContent(
                    state = detailState().copy(itemCreateMode = open),
                    onIntent = {},
                    useInlineAddRow = true,
                    onOpenChat = {},
                    weeklyTodayWeekday = 3,
                )
            }
        }
        val pageClosed = bounds(DetailContentTag)

        open = true
        composeTestRule.waitForIdle()

        assertEquals(
            "the checklist page changed size when the capture plate opened into the dock",
            pageClosed,
            bounds(DetailContentTag),
        )
    }

    private fun bounds(tag: String): DpRect =
        composeTestRule.onNodeWithTag(tag, useUnmergedTree = true).getBoundsInRoot()

    /** Every chip of the project row, as rendered (clipped) — the owner's element. */
    private fun chipRowBounds(): List<Rect> =
        composeTestRule.onAllNodes(
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab),
            useUnmergedTree = true,
        ).fetchSemanticsNodes().map { it.boundsInRoot }

    private fun inboxState() = InboxScreenState.Content(
        pages = listOf(
            InboxPage(checklistId = 1L, title = "Inbox", isInbox = true, tasks = emptyList()),
            // A second page is what makes the chip row render at all (hidden on one page).
            InboxPage(checklistId = 2L, title = "Renovation", isInbox = false, tasks = listOf(task("Call the plumber"))),
            InboxPage(checklistId = 3L, title = "Gisti", isInbox = false, tasks = emptyList()),
        ),
    )

    private fun task(text: String) = InboxTask(
        item = ChecklistFillItem(text = text, checked = false, priority = 0, templateItemId = "t-$text"),
    )

    private fun detailState(): ChecklistDetailState.Content {
        val rows = listOf("Eggs", "Milk", "Orange juice", "Olive oil")
        val template = rows.map { ChecklistItem(text = it) }
        val fill = template.map { ChecklistFillItem(text = it.text, checked = false, templateItemId = it.id) }
        return ChecklistDetailState.Content(
            checklist = Checklist(id = 1L, name = "Weekly groceries", items = template),
            defaultFill = ChecklistFill(id = 1L, checklistId = 1L, name = "Weekly groceries", items = fill, isDefault = true),
            separateCompleted = true,
        )
    }

    private object NoopLogger : AppLogger {
        override fun debug(tag: String, message: String) {}
        override fun info(tag: String, message: String) {}
        override fun warning(tag: String, message: String) {}
        override fun error(tag: String, message: String, throwable: Throwable?) {}
    }

    private object NoopAnalytics : AnalyticsTracker {
        override fun setUserId(userId: String) {}
        override fun setUserProperties(properties: Map<String, Any>) {}
        override fun screenView(name: String) {}
        override fun event(name: String, params: Map<String, Any>) {}
    }
}

/** The owner's Pixel 9 (375dp wide, 460dpi) with the keyboard's height taken off the window. */
private const val KeyboardUpPixel9 = "w375dp-h412dp-normal-notlong-notround-any-460dpi-keyshidden-nonav"

/** The owner's system font scale. */
private const val OwnerFontScale = 1.3f

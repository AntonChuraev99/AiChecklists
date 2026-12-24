package com.antonchuraev.homesearchchecklist.feature.home.presentation

import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentOpener
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.DraftDueUiState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.ChecklistDetailContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.ChecklistDetailState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxPage
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodayScreenState
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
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
 * Scratch frames of the three capture-dock hosts at the owner's config (Pixel 9: 375dp, 460dpi,
 * fontScale 1.3) — the full window, and the window with the keyboard's height taken off (Robolectric
 * raises no IME, see [CaptureDockOverlayTest]). Written outside every golden directory and not
 * compared: they exist to be LOOKED AT, before and after a change to how the dock is hosted.
 *
 *   ./gradlew :feature:home:testAndroidHostTest --tests "*CaptureDockOverlayShotsTest*"
 *   → feature/home/build/dock-overlay-probe/
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = Pixel9Tall)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CaptureDockOverlayShotsTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun setUp() {
        RuntimeEnvironment.setFontScale(1.3f)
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

    @Test fun inbox_closed_tall() = shot("inbox_closed_tall") { Inbox(open = false) }
    @Test fun inbox_open_tall() = shot("inbox_open_tall") { Inbox(open = true) }
    @Test @Config(qualifiers = Pixel9KeyboardUp)
    fun inbox_open_kbd() = shot("inbox_open_kbd") { Inbox(open = true) }
    @Test fun inbox_planner_tall() = shot("inbox_planner_tall") { Inbox(open = true, planner = true) }
    @Test @Config(qualifiers = Pixel9KeyboardUp)
    fun inbox_planner_kbd() = shot("inbox_planner_kbd") { Inbox(open = true, planner = true) }
    @Test fun inbox_open_tall_dark() = shot("inbox_open_tall_dark", dark = true) { Inbox(open = true) }

    @Test fun calendar_open_tall() = shot("calendar_open_tall") { Calendar() }
    @Test @Config(qualifiers = Pixel9KeyboardUp)
    fun calendar_open_kbd() = shot("calendar_open_kbd") { Calendar() }
    @Test fun calendar_planner_tall() = shot("calendar_planner_tall") { Calendar(planner = true) }

    @Test fun detail_resting_tall() = shot("detail_resting_tall") { Detail(open = false) }
    @Test fun detail_open_tall() = shot("detail_open_tall") { Detail(open = true) }
    @Test @Config(qualifiers = Pixel9KeyboardUp)
    fun detail_open_kbd() = shot("detail_open_kbd") { Detail(open = true) }
    @Test @Config(qualifiers = Pixel9KeyboardUp)
    fun detail_resting_kbd() = shot("detail_resting_kbd") { Detail(open = false) }

    private fun shot(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        composeTestRule.setContent { AppTheme(darkTheme = dark) { content() } }
        composeTestRule.onRoot().captureRoboImage(
            filePath = "build/dock-overlay-probe/$name.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }

    @Composable
    private fun Inbox(open: Boolean, planner: Boolean = false) {
        InboxScreen(
            state = InboxScreenState.Content(
                pages = listOf(
                    InboxPage(
                        checklistId = 1L,
                        title = "Inbox",
                        isInbox = true,
                        tasks = (1..9).map { task("Task number $it") },
                    ),
                    InboxPage(checklistId = 2L, title = "Renovation", isInbox = false, tasks = emptyList()),
                    InboxPage(checklistId = 3L, title = "Gisti", isInbox = false, tasks = emptyList()),
                ),
                due = DraftDueUiState(plannerExpanded = planner),
            ),
            contentBottomPadding = 0.dp,
            onIntent = {},
            snackbarHostState = SnackbarHostState(),
            swallowRootBack = false,
            createDockOpen = open,
            onCreateDockDismiss = {},
        )
    }

    @Composable
    private fun Calendar(planner: Boolean = false) {
        CalendarScreen(
            todayState = TodayScreenState.Empty,
            calendarState = CalendarState.Empty,
            drawerState = null,
            onTodayReminderClick = { _, _ -> },
            onTodayRetry = {},
            onCalendarIntent = {},
            due = DraftDueUiState(plannerExpanded = planner),
            captureDockOpen = true,
            captureEnabled = true,
            onAddTaskRowClick = {},
        )
    }

    @Composable
    private fun Detail(open: Boolean) {
        val rows = (1..9).map { "Item $it" }
        val template = rows.map { ChecklistItem(text = it) }
        val fill = template.map { ChecklistFillItem(text = it.text, checked = false, templateItemId = it.id) }
        ChecklistDetailContent(
            state = ChecklistDetailState.Content(
                checklist = Checklist(id = 1L, name = "Weekly groceries", items = template),
                defaultFill = ChecklistFill(id = 1L, checklistId = 1L, name = "Weekly groceries", items = fill, isDefault = true),
                separateCompleted = true,
                itemCreateMode = open,
            ),
            onIntent = {},
            useInlineAddRow = true,
            onOpenChat = {},
            weeklyTodayWeekday = 3,
        )
    }

    private fun task(text: String) = InboxTask(
        item = ChecklistFillItem(text = text, checked = false, priority = 0, templateItemId = "t-$text"),
    )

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

private const val Pixel9Tall = "w375dp-h843dp-normal-long-notround-any-460dpi-keyshidden-nonav"
private const val Pixel9KeyboardUp = "w375dp-h412dp-normal-notlong-notround-any-460dpi-keyshidden-nonav"

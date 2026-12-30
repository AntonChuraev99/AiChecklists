package com.antonchuraev.homesearchchecklist.navigation

import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarWeekState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.MyDayState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodayScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxPage
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxTask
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

/** "Add task" in the plate: on every page, empty or not, always one, raising the capture of the screen it is on. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-port-xhdpi")
class V2PinnedAddTaskTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun setUp() {
        stopKoin()
        startKoin {
            modules(
                module {
                    single<AnalyticsTracker> { NoopAnalytics }
                    single<AppLogger> { NoopLogger }
                },
            )
        }
    }

    @After
    fun tearDown() {
        stopKoin()
    }

    private fun page(vararg checked: Boolean) = InboxPage(
        checklistId = 1L,
        title = "Inbox",
        isInbox = true,
        tasks = checked.mapIndexed { i, done -> InboxTask(item = ChecklistFillItem(text = "Task $i", checked = done)) },
    )

    @Test
    fun buttonStaysOnAnEmptyPage_andRaisesTheCapture() {
        var current by mutableStateOf(page(false))
        val intents = mutableListOf<InboxIntent>()
        rule.setContent {
            AppTheme(darkTheme = false) {
                V2NavigationShell(
                    selectedTab = V2Destination.Inbox,
                    onNavigate = {},
                    onOpenChat = {},
                    onOpenSettings = {},
                    onOpenUpdates = {},
                    content = {
                        InboxScreen(
                            state = InboxScreenState.Content(pages = listOf(current), nowMillis = 0L),
                            contentBottomPadding = V2ShellMetrics.FabBandPadding,
                            onIntent = { intents += it },
                            snackbarHostState = remember { SnackbarHostState() },
                            swallowRootBack = false,
                            createDockOpen = false,
                            onCreateDockDismiss = {},
                        )
                    },
                )
            }
        }

        // With tasks, with nothing yet, with everything done: the same button, the same dock.
        listOf(page(false), page(), page(true, true)).forEachIndexed { i, next ->
            current = next
            rule.waitForIdle()
            rule.onNodeWithTag(TAG).performClick()
            rule.waitForIdle()
            assertEquals("page $i", i + 1, intents.count { it == InboxIntent.OnAddTaskRowClick })
        }
    }

    /** My day and Calendar: whatever the page shows, the button is there and opens this tab's capture. */
    @Test
    fun calendarButtonStaysOnEveryPage() {
        var doneToday by mutableStateOf(3)
        var taps = 0
        rule.setContent {
            AppTheme(darkTheme = false) {
                V2NavigationShell(
                    selectedTab = V2Destination.Calendar,
                    onNavigate = {},
                    onOpenChat = {},
                    onOpenSettings = {},
                    onOpenUpdates = {},
                    content = {
                        CalendarScreen(
                            todayState = TodayScreenState.Loading,
                            calendarState = CalendarState.Empty,
                            drawerState = null,
                            onTodayReminderClick = { _, _ -> },
                            onTodayRetry = {},
                            onCalendarIntent = {},
                            captureEnabled = true,
                            onPinnedAddClick = { taps++ },
                            myDay = MyDayState.Content(nowMillis = 0L, today = emptyList(), doneToday = doneToday),
                            week = CalendarWeekState.Failed,
                        )
                    },
                )
            }
        }

        rule.onNodeWithTag(TAG).performClick()
        rule.waitForIdle()
        assertEquals(1, taps)

        // An empty day starts with its own add row; the plate does not change under the thumb.
        doneToday = 0
        rule.waitForIdle()
        rule.onNodeWithTag(TAG).performClick()
        rule.waitForIdle()
        assertEquals(2, taps)

        // The week page that failed to load offers no add of its own. "Calendar" is the page tab first.
        rule.onAllNodesWithText("Calendar").onFirst().performClick()
        rule.waitForIdle()
        rule.onNodeWithTag(TAG).performClick()
        rule.waitForIdle()
        assertEquals(3, taps)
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

    private companion object {
        const val TAG = "plate_add_task"
    }
}

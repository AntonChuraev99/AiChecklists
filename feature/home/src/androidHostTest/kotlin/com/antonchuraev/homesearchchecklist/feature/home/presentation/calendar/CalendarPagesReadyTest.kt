package com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NoOpAppLogger
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.MyDayState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodayScreenState
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** The week is built behind "My day" while the screen is quiet, and is silent until it is opened. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-port-xhdpi")
class CalendarPagesReadyTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun setUp() {
        stopKoin()
        startKoin {
            modules(module {
                single<AnalyticsTracker> { InboxAiEntryAnalyticsTest.NoOpAnalytics }
                single<AppLogger> { NoOpAppLogger }
            })
        }
    }

    @After
    fun tearDown() = stopKoin()

    @Test
    fun theWeekIsBuiltAfterTheFirstFrame_andBeforeTheTap() {
        rule.setContent {
            AppTheme(darkTheme = false) {
                CalendarScreen(
                    todayState = TodayScreenState.Loading,
                    calendarState = CalendarState.Empty,
                    drawerState = null,
                    onTodayReminderClick = { _, _ -> },
                    onTodayRetry = {},
                    onCalendarIntent = {},
                    captureEnabled = true,
                    myDay = MyDayState.Content(nowMillis = 1_766_600_000_000L, today = emptyList()),
                    week = CalendarWeekState.Content(CalendarDays(LocalDate(2025, 12, 24))),
                )
            }
        }
        rule.waitForIdle()
        assertEquals(0, weeksBuilt(), "the first frame builds My day alone")

        rule.mainClock.advanceTimeBy(5_000)
        rule.waitForIdle()
        assertEquals(1, weeksBuilt(), "ready before the tap")
        assertEquals(0, rule.onAllNodesWithTag(CalendarWeekPagerTag).fetchSemanticsNodes().size, "and not read aloud")

        rule.onNode(hasText("Calendar") and isSelectable()).performClick()
        rule.waitForIdle()
        rule.onNodeWithTag(CalendarWeekPagerTag).assertIsDisplayed()
    }

    private fun weeksBuilt() =
        rule.onAllNodesWithTag(CalendarWeekPagerTag, useUnmergedTree = true).fetchSemanticsNodes().size
}

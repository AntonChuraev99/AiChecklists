package com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.calendar_nav_label
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.filterToOne
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodayScreenState
import kotlin.time.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A day of another year in the agenda says its year.
 *
 *   ./gradlew :feature:home:testAndroidHostTest --tests "*CalendarAgendaYearTest*"
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class CalendarAgendaYearTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun theHeaderOfAnotherYearCarriesIt() {
        val today = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
        val nextYear = LocalDate(today.year + 1, 1, 5)
        var calendarTab = ""
        rule.setContent {
            calendarTab = stringResource(Res.string.calendar_nav_label)
            AppTheme(darkTheme = false) {
                CalendarScreen(
                    todayState = TodayScreenState.Error,
                    calendarState = CalendarState.Content(
                        agenda = listOf(today, nextYear).map { AgendaItem.DateHeader(epochDay = it.toEpochDays()) },
                    ),
                    drawerState = null,
                    onTodayReminderClick = { _, _ -> },
                    onTodayRetry = {},
                    onCalendarIntent = {},
                )
            }
        }
        rule.waitForIdle()
        rule.onAllNodesWithText(calendarTab).filterToOne(hasClickAction()).performClick()
        rule.waitForIdle()

        rule.onNodeWithText("Jan 5, ${nextYear.year}", substring = true).assertExists()
        rule.onNodeWithText(", ${today.year}", substring = true).assertDoesNotExist()
    }
}

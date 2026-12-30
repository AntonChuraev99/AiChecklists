package com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/**
 * One calendar at every width: a wide window turns the week by arrows AND by a swipe, a phone by a swipe alone.
 *
 * Run:
 *   ./gradlew :feature:home:testAndroidHostTest --tests "*CalendarWeekTurnTest*"
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w800dp-h1024dp-xhdpi")
class CalendarWeekTurnTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate(2025, 12, 25)
    private var selected by mutableStateOf(today)

    private fun show() {
        composeTestRule.setContent {
            AppTheme {
                CalendarWeekPage(
                    state = CalendarWeekState.Content(CalendarDays(today)),
                    today = today,
                    nowMillis = 0L,
                    selected = selected,
                    firstDay = DayOfWeek.SUNDAY,
                    onSelect = { selected = it },
                    onPickDate = {},
                    onRetry = {},
                    entryActions = CalendarEntryActions(onOpen = {}, onTick = {}),
                    onAddForDay = null,
                    contentBottomPadding = 0.dp,
                    dockReservePx = { 0 },
                )
            }
        }
        composeTestRule.waitForIdle()
    }

    private fun assertDay(expected: LocalDate) {
        composeTestRule.waitForIdle()
        assertEquals(expected, selected)
    }

    @Test
    fun wideWindow_turnsTheWeekByArrowsAndBySwipe() {
        show()
        val next = composeTestRule.onNodeWithTag("calendar_next_week")
        val previous = composeTestRule.onNodeWithTag("calendar_prev_week")
        val pager = composeTestRule.onNodeWithTag(CalendarWeekPagerTag)

        next.performClick()
        assertDay(LocalDate(2026, 1, 1))
        pager.performTouchInput { swipeLeft() }
        assertDay(LocalDate(2026, 1, 8))
        previous.performClick()
        assertDay(LocalDate(2026, 1, 1))
        pager.performTouchInput { swipeRight() }
        assertDay(today)
    }

    @Test
    fun quickTapsOnAnArrow_eachTurnAWeek() {
        show()
        val next = composeTestRule.onNodeWithTag("calendar_next_week")
        composeTestRule.mainClock.autoAdvance = false
        repeat(3) {
            next.performClick()
            // Mid-turn: the week before it is still moving.
            composeTestRule.mainClock.advanceTimeBy(64)
        }
        composeTestRule.mainClock.autoAdvance = true
        assertDay(LocalDate(2026, 1, 15))
    }

    @Test
    @Config(qualifiers = "w360dp-h780dp-xhdpi")
    fun phone_hasNoArrows() {
        show()
        composeTestRule.onAllNodesWithTag("calendar_next_week").assertCountEquals(0)
        composeTestRule.onNodeWithTag(CalendarWeekPagerTag).performTouchInput { swipeLeft() }
        assertDay(LocalDate(2026, 1, 1))
    }
}

package com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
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

/** The morning notification lands on "My day", whichever page of the tab was open last. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-port-xhdpi")
class CalendarOpenMyDayTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var openMyDay by mutableStateOf(false)
    private var onScreen by mutableStateOf(true)
    private var opened = 0

    @Before
    fun setUp() {
        stopKoin()
        startKoin {
            modules(
                module {
                    single<AnalyticsTracker> { Analytics }
                    single<AppLogger> { Logger }
                },
            )
        }
        compose.setContent {
            AppTheme(darkTheme = false) {
                val saved = rememberSaveableStateHolder()
                if (onScreen) {
                    saved.SaveableStateProvider("calendar") {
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
                            openMyDay = openMyDay,
                            onMyDayOpened = {
                                opened++
                                openMyDay = false
                            },
                        )
                    }
                }
            }
        }
    }

    @After
    fun tearDown() = stopKoin()

    private fun tab(name: String) =
        compose.onNode(hasText(name) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))

    private fun openTheWeek() {
        tab("Calendar").performClick()
        compose.waitForIdle()
        tab("Calendar").assertIsSelected()
    }

    @Test
    fun theWeekIsOpen_myDayTakesItsPlace_andTheWeekCanBeOpenedAgain() {
        openTheWeek()
        openMyDay = true
        compose.waitForIdle()
        tab("My day").assertIsSelected()
        assertEquals(1, opened, "the request is spent once")

        openTheWeek()
    }

    /** A list was open over the week: the tab comes back with its saved page. */
    @Test
    fun theWeekWasLeftUnderAnotherScreen_myDayIsShown() {
        openTheWeek()
        onScreen = false
        compose.waitForIdle()
        openMyDay = true
        onScreen = true
        compose.waitForIdle()
        tab("My day").assertIsSelected()
        assertEquals(1, opened)
    }

    private object Logger : AppLogger {
        override fun debug(tag: String, message: String) = Unit
        override fun info(tag: String, message: String) = Unit
        override fun warning(tag: String, message: String) = Unit
        override fun error(tag: String, message: String, throwable: Throwable?) = Unit
    }

    private object Analytics : AnalyticsTracker {
        override fun setUserId(userId: String) = Unit
        override fun setUserProperties(properties: Map<String, Any>) = Unit
        override fun screenView(name: String) = Unit
        override fun event(name: String, params: Map<String, Any>) = Unit
    }
}

package com.antonchuraev.homesearchchecklist.feature.home.presentation.create

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.PendingRepeatConfig
import kotlinx.datetime.TimeZone
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale
import kotlin.test.assertEquals

/**
 * The capture chip of a staged repeat: it is the only place the rule shows, so it must read as a repeat and carry
 * its hour. A bare "Sat" there read as one Saturday.
 *
 * Run:
 *   ./gradlew :feature:home:testAndroidHostTest --tests "*RepeatWithTimeLabelTest*"
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
class RepeatWithTimeLabelTest(private val language: String, private val expected: List<String>) {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val previous = Locale.getDefault()

    @Before
    fun setLanguage() = Locale.setDefault(Locale.forLanguageTag(language))

    @After
    fun restoreLanguage() = Locale.setDefault(previous)

    @Test
    fun theChipSaysTheRuleAndTheHour() {
        val repeats = listOf(
            PendingRepeatConfig(type = RepeatType.WEEKLY, weekDays = setOf(6), timeHour = 10),
            PendingRepeatConfig(type = RepeatType.WEEKLY, weekDays = setOf(3, 1), timeHour = 10, timeMinute = 5),
            PendingRepeatConfig(type = RepeatType.DAILY, timeHour = 9),
            PendingRepeatConfig(type = RepeatType.WEEKLY, weekDays = setOf(1, 2, 3, 4, 5), timeHour = 8, timeMinute = 30),
            PendingRepeatConfig(type = RepeatType.MONTHLY, timeHour = 18),
        )
        val actual = arrayOfNulls<String>(repeats.size)
        composeTestRule.setContent {
            repeats.forEachIndexed { i, repeat ->
                actual[i] = dueLeadLabel(TaskDraft(text = "x", repeat = repeat), resolvedDueAt = null, nowMillis = 0L, TimeZone.UTC)
            }
        }
        composeTestRule.waitForIdle()

        assertEquals(expected, actual.toList())
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Array<Any>> = listOf(
            arrayOf("en", listOf("Saturdays 10:00", "Every Mon, Wed 10:05", "Every day 09:00", "Mon\u2013Fri 08:30", "Every month 18:00")),
            arrayOf("ru", listOf("По сб, 10:00", "По пн, ср, 10:05", "Каждый день, 09:00", "Пн\u2013Пт, 08:30", "Каждый месяц, 18:00")),
            arrayOf("hi", listOf("हर शनि 10:00", "हर सोम, बुध 10:05", "हर दिन 09:00", "सोम\u2013शुक्र 08:30", "हर महीने 18:00")),
        )
    }
}

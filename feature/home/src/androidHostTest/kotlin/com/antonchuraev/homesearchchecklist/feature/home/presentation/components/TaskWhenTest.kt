package com.antonchuraev.homesearchchecklist.feature.home.presentation.components

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/**
 * The end of a row must never show an hour of ANOTHER day by itself: "08:00" there reads as today's.
 *
 * Run:
 *   ./gradlew :feature:home:testAndroidHostTest --tests "*TaskWhenTest*"
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-w411dp-h891dp-normal-long-notround-any-420dpi-keyshidden-nonav")
class TaskWhenTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    /** Tuesday 2026-05-05, 12:00 local. */
    private val now = local(5, 12, 0)

    private fun local(day: Int, hour: Int, minute: Int): Long =
        LocalDateTime(2026, 5, day, hour, minute).toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()

    private data class Case(
        val dueAt: Long?,
        val rule: ReminderRepeatRule? = null,
        val nearest: Boolean = false,
        val lateWord: Boolean = true,
        val compact: Boolean = false,
    )

    @Test
    fun theEndOfTheRow_isTheHourTodayAndTheDayOtherwise() {
        val daily = ReminderRepeatRule(RepeatType.DAILY)
        val sundays = ReminderRepeatRule(RepeatType.WEEKLY, weekDays = setOf(7))
        val expected = linkedMapOf(
            Case(local(5, 18, 0)) to ("18:00" to null),
            Case(local(6, 9, 0)) to ("Tomorrow" to "09:00"),
            Case(local(8, 9, 0)) to ("Fri" to "09:00"),
            Case(local(20, 9, 0)) to ("May 20" to "09:00"),
            // Late: today keeps the hour, an earlier day its date.
            Case(local(5, 9, 0)) to ("09:00" to "Overdue"),
            Case(local(4, 9, 0)) to ("May 4" to "Overdue"),
            Case(local(4, 9, 0), lateWord = false) to ("May 4" to null),
            // Repeats: the next day at the end, the rule and the hour below.
            Case(local(5, 18, 0), daily) to ("18:00" to "Daily"),
            Case(local(6, 9, 0), daily) to ("Tomorrow" to "Daily \u00B7 09:00"),
            Case(local(10, 9, 0), sundays) to ("Sun" to "Weekly Sun \u00B7 09:00"),
            Case(local(4, 9, 0), daily) to ("May 4" to "Overdue \u00B7 Daily \u00B7 09:00"),
            // The next task may be tonight's or tomorrow's.
            Case(local(5, 12, 40), nearest = true) to ("12:40" to "In 40 minutes"),
            // A compact row has one line, so the hour stays beside the day.
            Case(local(6, 9, 0), compact = true) to ("Tomorrow 09:00" to null),
        )
        val actual = mutableMapOf<Case, Pair<String, String?>?>()
        composeTestRule.setContent {
            expected.keys.forEach { case ->
                actual[case] = taskWhen(
                    dueAt = case.dueAt,
                    repeatRule = case.rule,
                    repeatTimeOfDayMinutes = case.rule?.let { 9 * 60 },
                    alarmEnabled = true,
                    nowMillis = now,
                    nearest = case.nearest,
                    lateWord = case.lateWord,
                    compact = case.compact,
                )?.let { it.time to it.note }
            }
        }
        composeTestRule.waitForIdle()

        expected.forEach { (case, words) -> assertEquals(words, actual[case], "$case") }
    }
}

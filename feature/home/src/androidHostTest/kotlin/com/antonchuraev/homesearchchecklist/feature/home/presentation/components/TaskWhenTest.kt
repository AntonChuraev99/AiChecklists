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

    /** @property clock the hour of another day, under the day. */
    private data class Words(val time: String, val note: String?, val clock: String? = null)

    @Test
    fun theEndOfTheRow_isTheHourTodayAndTheDayOtherwise() {
        val daily = ReminderRepeatRule(RepeatType.DAILY)
        val sundays = ReminderRepeatRule(RepeatType.WEEKLY, weekDays = setOf(7))
        val expected = linkedMapOf(
            Case(local(5, 18, 0)) to Words("18:00", null),
            Case(local(6, 9, 0)) to Words("Tomorrow", null, clock = "09:00"),
            Case(local(8, 9, 0)) to Words("Fri", null, clock = "09:00"),
            Case(local(20, 9, 0)) to Words("May 20", null, clock = "09:00"),
            // Late: today keeps the hour, an earlier day its date.
            Case(local(5, 9, 0)) to Words("09:00", "Overdue"),
            Case(local(4, 9, 0)) to Words("May 4", "Overdue"),
            Case(local(4, 9, 0), lateWord = false) to Words("May 4", null),
            // Repeats: the next day and its hour at the end, only the rule below the title.
            Case(local(5, 18, 0), daily) to Words("18:00", "Daily"),
            Case(local(6, 9, 0), daily) to Words("Tomorrow", "Daily", clock = "09:00"),
            Case(local(10, 9, 0), sundays) to Words("Sun", "Weekly Sun", clock = "09:00"),
            Case(local(4, 9, 0), daily) to Words("May 4", "Overdue \u00B7 Daily", clock = "09:00"),
            // The next task may be tonight's or tomorrow's.
            Case(local(5, 12, 40), nearest = true) to Words("12:40", "In 40 minutes"),
            // A compact row has one line, so the hour stays beside the day.
            Case(local(6, 9, 0), compact = true) to Words("Tomorrow 09:00", null),
        )
        val actual = mutableMapOf<Case, Words?>()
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
                )?.let { Words(it.time, it.note, it.clock) }
            }
        }
        composeTestRule.waitForIdle()

        expected.forEach { (case, words) -> assertEquals(words, actual[case], "$case") }
    }
}

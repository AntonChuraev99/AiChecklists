package com.antonchuraev.homesearchchecklist.feature.checklist.domain.model

import java.util.TimeZone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant

/**
 * For how long a tick of a repeating task lasts: for its day. In androidHostTest, since the local day is the point and
 * only the JVM can set the time zone.
 *
 * Run:
 *   ./gradlew :feature:checklist:data:testAndroidHostTest --tests "*ItemRepeatAfterTickTest"
 */
class ItemRepeatAfterTickTest {

    private val before = TimeZone.getDefault()
    private val daily = ReminderRepeatRule(RepeatType.DAILY)

    @BeforeTest
    fun setUp() = zone("Europe/Berlin")

    @AfterTest
    fun tearDown() = TimeZone.setDefault(before)

    @Test
    fun tickedToday_staysDoneTillMidnight_thenStandsOnItsDay_alsoBeforeItsHour() {
        val tablets = task(daily, "2027-01-20T21:00").tickedAt("2027-01-20T21:05")

        assertEquals(tablets, tablets.reopenedIfDue(ms("2027-01-20T23:59")))
        val open = tablets.reopenedIfDue(ms("2027-01-21T00:00"))
        assertFalse(open.checked)
        assertNull(open.completedAt)
        assertEquals(ms("2027-01-21T21:00"), open.repeatNextAt)
    }

    @Test
    fun rangAndThenTicked_theSeriesHasMovedAlready() {
        // The ring at 9:00 moved it on to the next day.
        val rung = task(daily, "2027-01-21T09:00", count = 1)
        val tablets = rung.tickedAt("2027-01-20T09:05")

        assertEquals(ms("2027-01-21T09:00"), tablets.nextRoundAt())
        assertEquals(rung, tablets.reopenedIfDue(ms("2027-01-21T07:00")))
        assertEquals(ms("2027-01-20T09:00"), tablets.tickedOccurrenceAt())
    }

    @Test
    fun tickedAheadOfItsHour_isNotDueAgainToday() {
        val tablets = task(daily, "2027-01-20T21:00").tickedAt("2027-01-20T08:00")
        assertEquals(ms("2027-01-21T21:00"), tablets.nextRoundAt())
        assertEquals(ms("2027-01-20T21:00"), tablets.tickedOccurrenceAt())
    }

    @Test
    fun tickedDaysLate_theMissedOnesDoNotPileUp() {
        val tablets = task(daily, "2027-01-20T09:00").tickedAt("2027-01-24T18:00")
        assertEquals(ms("2027-01-25T09:00"), tablets.nextRoundAt())
        assertEquals(1, tablets.reopenedIfDue(ms("2027-01-25T00:10")).repeatOccurrenceCount)
    }

    @Test
    fun notOpenedForDays_onlyTheLastRoundIsLeft() {
        val open = task(daily, "2027-01-20T09:00").tickedAt("2027-01-20T09:05").reopenedIfDue(ms("2027-01-25T07:00"))
        assertEquals(ms("2027-01-25T09:00"), open.repeatNextAt)
        assertEquals(open, open.reopenedIfDue(ms("2027-01-25T07:00")), "once is enough")
    }

    @Test
    fun aRuleOfWeekdaysOrMonths_waitsForItsOwnDay() {
        val saturdays = task(ReminderRepeatRule(RepeatType.WEEKLY, weekDays = setOf(6)), "2027-01-23T10:00").tickedAt("2027-01-23T10:30")
        assertEquals(saturdays, saturdays.reopenedIfDue(ms("2027-01-29T23:00")))
        assertEquals(ms("2027-01-30T10:00"), saturdays.reopenedIfDue(ms("2027-01-30T00:01")).repeatNextAt)

        val monthly = task(ReminderRepeatRule(RepeatType.MONTHLY), "2027-02-05T10:00").tickedAt("2027-02-05T10:30")
        assertEquals(ms("2027-03-05T10:00"), monthly.nextRoundAt())
    }

    @Test
    fun aSeriesThatIsOver_staysDone_andTakesNoPlaceUnderTheLimit() {
        val twice = daily.copy(endCondition = RepeatEndCondition.AfterCount(2))
        val first = task(twice, "2027-01-20T09:00").tickedAt("2027-01-20T10:00")
        assertEquals(ms("2027-01-21T09:00"), first.nextRoundAt())
        val last = first.reopenedIfDue(ms("2027-01-21T00:00")).tickedAt("2027-01-21T10:00")
        val until = task(daily.copy(endCondition = RepeatEndCondition.UntilDate(ms("2027-01-20T23:00"))), "2027-01-20T09:00").tickedAt("2027-01-20T10:00")
        for (over in listOf(last, until)) {
            assertNull(over.nextRoundAt())
            assertEquals(over, over.reopenedIfDue(ms("2027-06-01T12:00")))
            assertFalse(over.isReminderActive(ms("2027-01-21T12:00")))
        }
        assertTrue(first.isReminderActive(ms("2027-01-20T12:00")), "it will ring tomorrow")
        assertFalse(last.withChecked(false, null).returnsAfterTick(ms("2027-01-21T10:00")))
    }

    @Test
    fun theHourStaysWhenTheClocksChange() {
        // Berlin: summer time starts on 2027-03-28.
        val tablets = task(daily, "2027-03-27T09:00").tickedAt("2027-03-27T09:05")
        assertEquals(ms("2027-03-28T09:00"), tablets.nextRoundAt())
    }

    @Test
    fun inAnotherTimeZone_theDayIsTheOneThatIsThere() {
        val tablets = task(daily, "2027-01-20T09:00").tickedAt("2027-01-20T09:05")
        val now = ms("2027-01-20T22:00")
        assertTrue(tablets.reopenedIfDue(now).checked)
        zone("Asia/Tokyo")
        assertFalse(tablets.reopenedIfDue(now).checked, "already the 21st there")
    }

    @Test
    fun theDateOfThePassedRoundGoes_oneAheadStays() {
        val dated = task(daily, "2027-01-20T09:00").withReminderAt(ms("2027-01-20T08:00")).tickedAt("2027-01-20T09:05")
        assertNull(dated.reopenedIfDue(ms("2027-01-21T07:00")).reminderAt)
        val ahead = dated.withReminderAt(ms("2027-01-23T08:00"))
        assertEquals(ms("2027-01-23T08:00"), ahead.reopenedIfDue(ms("2027-01-21T07:00")).reminderAt)
    }

    @Test
    fun aRoundResetOfItsList_leavesNothingToOpen() {
        val now = ms("2027-01-21T07:00")
        val reset = task(daily, "2027-01-20T09:00").tickedAt("2027-01-20T09:05").afterRoundReset(now)
        assertFalse(reset.checked)
        assertEquals(reset, reset.reopenedIfDue(now))
    }

    @Test
    fun whatDoesNotRepeat_staysDone() {
        val once = ChecklistFillItem(text = "Bread", checked = false).withReminderAt(ms("2027-01-20T09:00")).tickedAt("2027-01-20T09:05")
        assertEquals(once, once.reopenedIfDue(ms("2028-01-20T09:00")))
        assertFalse(once.returnsAfterTick(ms("2027-01-20T09:05")))
        val damaged = task(daily.copy(interval = 0), "2027-01-20T09:00").tickedAt("2027-01-20T09:05")
        assertNull(damaged.nextRoundAt())
    }

    /** The same examples are in test_reminder_schedule.py, test_ticks_come_back_from_the_date_on_however_old. */
    @Test
    fun ticksComeBackFromTheDateOn_howeverOld() {
        val since = 1_798_243_200_000L // 2026-12-26T00:00:00Z
        val dayMs = 86_400_000L
        val tablets = task(daily, "2026-12-25T01:00")
        for (now in listOf(since + 2 * dayMs, since + 367 * dayMs)) {
            for (old in listOf(tablets.withChecked(true, since - 1), tablets.withChecked(true, null))) {
                assertEquals(old, old.reopenedIfDue(now))
                assertNull(old.repeatDueAt())
                assertFalse(old.isReminderActive(now), "takes no place under the limit")
                assertTrue(old.isDoneForGood())
            }
            val done = tablets.withChecked(true, since)
            assertFalse(done.isDoneForGood())
            assertTrue(done.isReminderActive(now))
            val open = done.reopenedIfDue(now)
            assertFalse(open.checked)
            assertEquals(now, open.repeatDueAt(), "of all the missed days only this one is left")
        }
    }

    @Test
    fun anOldTickUntickedByHand_goesOnFromNow() {
        val done = task(daily, "2026-11-20T09:00").tickedAt("2026-11-20T09:05")
        assertEquals(ms("2027-01-20T09:00"), done.afterTick(checked = false, nowMillis = ms("2027-01-20T08:00")).repeatDueAt())
        val open = done.afterTick(checked = false, nowMillis = ms("2027-01-20T10:00"))
        assertEquals(ms("2027-01-21T09:00"), open.repeatDueAt())
        // And from then on it is an ordinary repeat again.
        assertFalse(open.tickedAt("2027-01-20T10:05").reopenedIfDue(ms("2027-01-21T00:00")).checked)
    }

    private fun task(rule: ReminderRepeatRule, nextAt: String, count: Int = 0): ChecklistFillItem {
        val time = LocalDateTime.parse(nextAt)
        return ChecklistFillItem(text = "Tablets", checked = false)
            .withRepeatRule(rule, time.hour * 60 + time.minute, ms(nextAt))
            .withRepeatAdvanced(ms(nextAt), count)
    }

    private fun ChecklistFillItem.tickedAt(time: String) = afterTick(checked = true, nowMillis = ms(time))
    private fun zone(id: String) = TimeZone.setDefault(TimeZone.getTimeZone(id))
    private fun ms(local: String): Long =
        LocalDateTime.parse(local).toInstant(kotlinx.datetime.TimeZone.currentSystemDefault()).toEpochMilliseconds()
}

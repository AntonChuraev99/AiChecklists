package com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatEndCondition
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.nextRoundAt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The one tick every surface goes through: ticking silences, unticking brings everything back
 * (`docs/archive/untick-does-not-restore-reminder-2026-12-21.md`).
 *
 * Run:
 *   ./gradlew :feature:checklist:testAndroidHostTest --tests "com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ItemCheckAlarmsTest"
 */
class ItemCheckAlarmsTest {

    private val scheduler = Scheduler()
    private val item = ChecklistFillItem(text = "pay rent", checked = false)
    private val daily = ReminderRepeatRule(type = RepeatType.DAILY)

    @Test
    fun tick_cancelsBothAlarmsAndKeepsTheReminder() {
        val ticked = tick(item.withReminderAt(NOW + HOUR), at = NOW)

        assertEquals(item.withReminderAt(NOW + HOUR).withChecked(true, NOW), ticked)
        assertEquals(listOf("cancel reminder", "cancel repeat"), scheduler.log)
    }

    @Test
    fun tickOfAnItemWithoutAReminder_touchesNoAlarm() {
        tick(item, at = NOW)
        assertTrue(scheduler.log.isEmpty())
    }

    @Test
    fun tickOfARepeatingTask_setsTheAlarmOfItsNextDay() {
        val now = 1_800_000_000_000L // 2027-01-15: ticks come back from 2026-12-26 on
        val ticked = tick(item.withRepeatRule(daily, 540, now + HOUR).withReminderAt(now + 2 * HOUR), at = now)

        assertTrue(ticked.nextRoundAt()!! > now + HOUR)
        assertEquals(listOf("cancel reminder", "cancel repeat", "repeat ${ticked.nextRoundAt()}"), scheduler.log)
    }

    /** Too old a tick to come back by itself ([ChecklistFillItem.reopenedIfDue]). */
    @Test
    fun untickOfARepeatDoneLongAgo_setsTheAlarmOfItsNextTimeFromNow() {
        val done = item.withRepeatRule(daily, 540, NOW - 60 * 24 * HOUR).withChecked(true, NOW - 60 * 24 * HOUR)
        val open = untick(done, at = NOW)

        val next = open.repeatNextAt!!
        assertTrue(next > NOW && next <= NOW + 25 * HOUR)
        assertEquals(listOf("repeat $next"), scheduler.log)
    }

    @Test
    fun untick_futureOneShotAndRepeat_comeBackWithTheirAlarms() {
        val dated = item.withRepeatRule(daily, 540, NOW + 2 * HOUR).withReminderAt(NOW + HOUR)

        assertEquals(dated, untick(tick(dated, at = NOW), at = NOW + 1))
        assertEquals(listOf("reminder ${NOW + HOUR}", "repeat ${NOW + 2 * HOUR}"), scheduler.log)
    }

    @Test
    fun untick_pastOneShot_isADateWithoutAnAlarm() {
        val dated = item.withReminderAt(NOW + HOUR)

        assertEquals(dated, untick(tick(dated, at = NOW), at = NOW + 2 * HOUR))
        assertTrue(scheduler.log.isEmpty())
    }

    @Test
    fun untick_repeatWhoseTimePassed_movesToTheNextFutureOccurrence() {
        val back = untick(tick(item.withRepeatRule(daily, 540, NOW + HOUR), at = NOW), at = NOW + 50 * HOUR)

        val next = back.repeatNextAt!!
        assertTrue(next > NOW + 50 * HOUR && next <= NOW + 75 * HOUR, "the nearest one ahead, got $next")
        assertEquals(daily, back.repeatRule)
        assertEquals(listOf("repeat $next"), scheduler.log)
    }

    @Test
    fun untick_repeatThatEndedMeanwhile_isADateWithoutAnAlarm() {
        val once = ReminderRepeatRule(type = RepeatType.DAILY, endCondition = RepeatEndCondition.AfterCount(1))

        val back = untick(tick(item.withRepeatRule(once, 540, NOW + HOUR), at = NOW), at = NOW + 2 * HOUR)

        assertNull(back.repeatRule)
        assertEquals(NOW + HOUR, back.reminderAt)
        assertTrue(scheduler.log.isEmpty())
    }

    @Test
    fun untick_withTheAlarmTurnedOff_bringsTheDateBackSilently() {
        val muted = item.withRepeatRule(daily, 540, NOW + 2 * HOUR).withReminderAt(NOW + HOUR).withAlarmEnabled(false)

        assertEquals(muted, untick(tick(muted, at = NOW), at = NOW + 1))
        assertTrue(scheduler.log.isEmpty())
    }

    @Test
    fun repeatedTickWithTheSameValue_changesNothing() {
        val ticked = item.withReminderAt(NOW + HOUR).withChecked(true, NOW)
        assertEquals(ticked, tick(ticked, at = NOW + 1))
        assertTrue(scheduler.log.isEmpty())
    }

    private fun tick(item: ChecklistFillItem, at: Long) = scheduler.applyItemCheck(1, 10, item, checked = true, nowMillis = at)

    /** The log is cleared first, so it holds only what unticking did. */
    private fun untick(item: ChecklistFillItem, at: Long): ChecklistFillItem {
        scheduler.log.clear()
        return scheduler.applyItemCheck(1, 10, item, checked = false, nowMillis = at)
    }

    private class Scheduler : ChecklistReminderScheduler {
        val log = mutableListOf<String>()
        override fun scheduleReminder(checklistId: Long, triggerAtMillis: Long) = Unit
        override fun cancelReminder(checklistId: Long) = Unit
        override suspend fun rescheduleAllActiveReminders() = Unit
        override fun scheduleRepeat(checklistId: Long, triggerAtMillis: Long) = Unit
        override fun cancelRepeat(checklistId: Long) = Unit
        override suspend fun rescheduleAllActiveRepeats() = Unit
        override fun scheduleItemReminder(checklistId: Long, fillId: Long, itemId: String, triggerAtMillis: Long) { log += "reminder $triggerAtMillis" }
        override fun cancelItemReminder(checklistId: Long, fillId: Long, itemId: String) { log += "cancel reminder" }
        override fun scheduleItemRepeat(checklistId: Long, fillId: Long, itemId: String, triggerAtMillis: Long) { log += "repeat $triggerAtMillis" }
        override fun cancelItemRepeat(checklistId: Long, fillId: Long, itemId: String) { log += "cancel repeat" }
    }

    private companion object {
        const val NOW = 1_700_000_000_000L
        const val HOUR = 3_600_000L
    }
}

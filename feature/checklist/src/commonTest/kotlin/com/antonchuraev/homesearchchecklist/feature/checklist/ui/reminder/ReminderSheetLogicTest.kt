package com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatEndCondition
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class ReminderSheetLogicTest {

    private val berlin = TimeZone.of("Europe/Berlin")

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0, zone: TimeZone = berlin): Long =
        LocalDateTime(year, month, day, hour, minute).toInstant(zone).toEpochMilliseconds()

    private fun local(millis: Long, zone: TimeZone = berlin): LocalDateTime =
        Instant.fromEpochMilliseconds(millis).toLocalDateTime(zone)

    // 2026-12-25 is a Friday.
    private val fridayAfternoon = at(2026, 12, 25, 14, 20)

    // ── Once ──────────────────────────────────────────────────────

    @Test
    fun afternoon_offersFourTimes_andEachSaysWhenItRings() {
        val choices = onceChoices(fridayAfternoon, berlin)

        assertEquals(
            listOf(
                OnceOption.InOneHour to LocalDateTime(2026, 12, 25, 15, 20),
                OnceOption.Tonight to LocalDateTime(2026, 12, 25, 19, 0),
                OnceOption.TomorrowMorning to LocalDateTime(2026, 12, 26, 9, 0),
                OnceOption.TomorrowEvening to LocalDateTime(2026, 12, 26, 19, 0),
            ),
            choices.map { it.option to local(it.at) },
        )
        assertEquals(listOf("15:20", "19:00", "09:00", "19:00"), choices.map { clockTime(it.at, berlin) })
    }

    @Test
    fun tonight_isGoneFromSevenOnTheDot() {
        fun options(hour: Int, minute: Int) = onceChoices(at(2026, 12, 25, hour, minute), berlin).map { it.option }

        assertTrue(OnceOption.Tonight in options(18, 59))
        assertFalse(OnceOption.Tonight in options(19, 0))
        assertFalse(OnceOption.Tonight in options(23, 30))
    }

    @Test
    fun lateEvening_inOneHourCrossesMidnight_andTomorrowIsTheNextDay() {
        val choices = onceChoices(at(2026, 12, 31, 23, 30), berlin)

        assertEquals(LocalDateTime(2027, 1, 1, 0, 30), local(choices.first().at))
        assertEquals(LocalDateTime(2027, 1, 1, 9, 0), local(choices.first { it.option == OnceOption.TomorrowMorning }.at))
    }

    /** The night of 28 March 2027 has 23 hours in Berlin; nine in the morning stays nine. */
    @Test
    fun tomorrowMorning_isNineOnTheClock_alsoWhenTheClocksChange() {
        val choices = onceChoices(at(2027, 3, 27, 12), berlin)

        assertEquals(LocalDateTime(2027, 3, 28, 9, 0), local(choices.first { it.option == OnceOption.TomorrowMorning }.at))
    }

    @Test
    fun storedDate_ticksItsRow_andAnOwnDateTicksNone() {
        val choices = onceChoices(fridayAfternoon, berlin)

        assertEquals(OnceOption.Tonight, choices.chosenFor(at(2026, 12, 25, 19)))
        assertEquals(OnceOption.TomorrowMorning, choices.chosenFor(at(2026, 12, 26, 9)))
        assertNull(choices.chosenFor(at(2026, 12, 29, 10)))
        assertNull(choices.chosenFor(null))
    }

    @Test
    fun atSix_theStoredEvening_isTonight_notInOneHour() {
        val choices = onceChoices(at(2026, 12, 25, 18), berlin)

        assertEquals(OnceOption.Tonight, choices.chosenFor(at(2026, 12, 25, 19)))
    }

    // ── Repeat: which row ─────────────────────────────────────────

    @Test
    fun aSchedule_findsItsRow() {
        fun choice(type: RepeatType, interval: Int = 1, days: Set<Int> = emptySet(), custom: Boolean = false) =
            PendingRepeatConfig(type = type, interval = interval, weekDays = days, isCustom = custom).choice()

        assertEquals(RepeatChoice.Daily, choice(RepeatType.DAILY))
        assertEquals(RepeatChoice.Weekly, choice(RepeatType.WEEKLY))
        assertEquals(RepeatChoice.Monthly, choice(RepeatType.MONTHLY))
        // Hosts seed a saved "Weekdays" with isCustom = true.
        assertEquals(RepeatChoice.Weekdays, choice(RepeatType.WEEKLY, days = setOf(1, 2, 3, 4, 5), custom = true))
        assertEquals(RepeatChoice.Other, choice(RepeatType.WEEKLY, days = setOf(1, 4)))
        // The three rows that are gone: every 2 weeks, every 3 months, every year.
        assertEquals(RepeatChoice.Other, choice(RepeatType.WEEKLY, interval = 2))
        assertEquals(RepeatChoice.Other, choice(RepeatType.MONTHLY, interval = 3))
        assertEquals(RepeatChoice.Other, choice(RepeatType.YEARLY))
    }

    @Test
    fun pickingARow_keepsTheTimeTheEndAndTheReset() {
        val config = PendingRepeatConfig(
            type = RepeatType.WEEKLY,
            interval = 2,
            weekDays = setOf(1, 4),
            endCondition = RepeatEndCondition.AfterCount(7),
            resetChecks = true,
            isCustom = true,
            timeHour = 21,
            timeMinute = 5,
        )

        RepeatChoice.entries.forEach { choice ->
            val picked = config.withChoice(choice, todayIsoDay = 5)
            assertEquals(choice, picked.choice(), "$choice")
            assertEquals(RepeatEndCondition.AfterCount(7), picked.endCondition, "$choice")
            assertTrue(picked.resetChecks, "$choice")
            assertEquals(21 to 5, picked.timeHour to picked.timeMinute, "$choice")
        }
        assertEquals(config, config.withChoice(RepeatChoice.Other, todayIsoDay = 5))
    }

    @Test
    fun weeksInOther_startWithTodaysDay_butKeepDaysAlreadyChosen() {
        val daily = PendingRepeatConfig()

        assertEquals(setOf(5), daily.withUnit(RepeatType.WEEKLY, todayIsoDay = 5).weekDays)
        assertEquals(setOf(2), daily.copy(weekDays = setOf(2)).withUnit(RepeatType.WEEKLY, todayIsoDay = 5).weekDays)
        assertEquals(emptySet(), daily.withUnit(RepeatType.MONTHLY, todayIsoDay = 5).weekDays)
    }

    // ── Repeat: Save ──────────────────────────────────────────────

    @Test
    fun save_isOffOnlyForWeeksWithoutADay() {
        val weeks = PendingRepeatConfig(type = RepeatType.WEEKLY, interval = 2)

        assertFalse(weeks.canSave(RepeatChoice.Other, saved = null))
        assertTrue(weeks.copy(weekDays = setOf(3)).canSave(RepeatChoice.Other, saved = null))
        assertTrue(weeks.copy(type = RepeatType.MONTHLY).canSave(RepeatChoice.Other, saved = null))
        assertTrue(PendingRepeatConfig(type = RepeatType.WEEKLY).canSave(RepeatChoice.Weekly, saved = null))
        assertFalse(PendingRepeatConfig(type = RepeatType.WEEKLY).canSave(RepeatChoice.Other, saved = null))
    }

    /** "Every 2 weeks" was a row of its own and stored no days: its time must stay editable. */
    @Test
    fun anOldEveryTwoWeeks_staysSavable_untilItsIntervalChanges() {
        val saved = ReminderRepeatRule(type = RepeatType.WEEKLY, interval = 2)
        val config = PendingRepeatConfig(type = RepeatType.WEEKLY, interval = 2, isCustom = true, timeHour = 20)

        assertTrue(config.canSave(RepeatChoice.Other, saved))
        assertFalse(config.copy(interval = 3).canSave(RepeatChoice.Other, saved))
        assertFalse(config.canSave(RepeatChoice.Other, saved.copy(weekDays = setOf(1))))
    }

    // ── Repeat: "First one" ───────────────────────────────────────

    @Test
    fun firstOne_isTodayWhileTheTimeIsAhead_elseTomorrow() {
        val daily = PendingRepeatConfig(timeHour = 18)

        assertEquals(LocalDateTime(2026, 12, 25, 18, 0), local(daily.firstTriggerAt(fridayAfternoon, berlin)))
        assertEquals(LocalDateTime(2026, 12, 26, 9, 0), local(daily.copy(timeHour = 9).firstTriggerAt(fridayAfternoon, berlin)))
    }

    @Test
    fun firstOne_ofWeekdaysOnFridayEvening_isMonday() {
        val config = PendingRepeatConfig().withChoice(RepeatChoice.Weekdays, todayIsoDay = 5)

        assertEquals(LocalDateTime(2026, 12, 28, 9, 0), local(config.firstTriggerAt(fridayAfternoon, berlin)))
    }

    private val task = ChecklistFillItem(text = "Pay the rent", checked = false)

    private fun first(config: PendingRepeatConfig, choice: RepeatChoice) =
        local(config.withChoice(choice, config.weekSeedDay(fridayAfternoon, berlin)).firstTriggerAt(fridayAfternoon, berlin))

    /** 2027-01-02 is a Saturday. */
    @Test
    fun firstOne_isTheTasksOwnDateAndTime() {
        val config = repeatSeedOf(task.withReminderAt(at(2027, 1, 2, 17, 36)), fridayAfternoon, berlin)
        val own = LocalDateTime(2027, 1, 2, 17, 36)

        assertEquals(17 to 36, config.timeHour to config.timeMinute)
        for (choice in RepeatChoice.entries - RepeatChoice.Weekdays) assertEquals(own, first(config, choice), "$choice")
        assertEquals(LocalDateTime(2027, 1, 4, 17, 36), first(config, RepeatChoice.Weekdays))
        assertEquals(
            LocalDateTime(2027, 1, 2, 8, 0),
            first(config.copy(timeHour = 8, timeMinute = 0), RepeatChoice.Monthly),
            "the date stays when the time is changed",
        )
        assertEquals(setOf(6), config.copy(type = RepeatType.WEEKLY).withUnit(RepeatType.WEEKLY, config.weekSeedDay(fridayAfternoon, berlin)).weekDays)
    }

    @Test
    fun withoutADateAhead_theRepeatStartsAsBefore() {
        for (item in listOf(null, task, task.withReminderAt(fridayAfternoon - 1))) {
            assertEquals(PendingRepeatConfig(), repeatSeedOf(item, fridayAfternoon, berlin))
        }
        assertEquals(LocalDateTime(2026, 12, 26, 9, 0), first(PendingRepeatConfig(), RepeatChoice.Monthly))
    }

    @Test
    fun aStoredSeries_keepsItsDays_untilItsRuleIsChanged() {
        val next = at(2027, 1, 12, 20)
        fun seed(rule: ReminderRepeatRule) = repeatSeedOf(task.withRepeatRule(rule, 20 * 60, next), fridayAfternoon, berlin)

        for (rule in listOf(
            ReminderRepeatRule(RepeatType.MONTHLY),
            ReminderRepeatRule(RepeatType.YEARLY),
            ReminderRepeatRule(RepeatType.WEEKLY),
            ReminderRepeatRule(RepeatType.WEEKLY, interval = 2, weekDays = setOf(2)),
            ReminderRepeatRule(RepeatType.DAILY, interval = 30),
        )) {
            assertEquals(next, seed(rule).firstTriggerAt(fridayAfternoon, berlin), "$rule")
            assertEquals(LocalDateTime(2027, 1, 12, 8, 0), local(seed(rule).copy(timeHour = 8).firstTriggerAt(fridayAfternoon, berlin)), "$rule")
        }
        assertEquals(LocalDateTime(2026, 12, 25, 20, 0), first(seed(ReminderRepeatRule(RepeatType.MONTHLY)), RepeatChoice.Daily))
    }

    /** 2026-12-25 is a Friday, 2027-01-01 the next one. */
    @Test
    fun aSeriesThatStartsLaterThanItsRuleWould_keepsItsStartForAnotherTime() {
        val next = at(2027, 1, 1, 9)
        for (rule in listOf(ReminderRepeatRule(RepeatType.DAILY), ReminderRepeatRule(RepeatType.WEEKLY, weekDays = setOf(1, 2, 3, 4, 5)))) {
            val config = repeatSeedOf(task.withRepeatRule(rule, 9 * 60, next), fridayAfternoon, berlin)

            assertEquals(next, config.firstTriggerAt(fridayAfternoon, berlin), "$rule")
            assertEquals(LocalDateTime(2027, 1, 1, 10, 0), local(config.copy(timeHour = 10).firstTriggerAt(fridayAfternoon, berlin)), "$rule")
        }
    }

    @Test
    fun aRunningSeries_ringsTodayAtALaterHour_unlessTickedToday() {
        val daily = ReminderRepeatRule(RepeatType.DAILY)
        val running = repeatSeedOf(task.withRepeatRule(daily, 9 * 60, at(2026, 12, 26, 9)), fridayAfternoon, berlin)
        assertEquals(LocalDateTime(2026, 12, 25, 20, 0), local(running.copy(timeHour = 20).firstTriggerAt(fridayAfternoon, berlin)))

        // A tick counts from 2026-12-26 on, and its day is read in the zone of the device.
        val zone = TimeZone.currentSystemDefault()
        val monday = at(2026, 12, 28, 14, 20, zone)
        val ticked = task.withRepeatRule(daily, 20 * 60, at(2026, 12, 28, 20, zone = zone)).withChecked(true, monday - 60_000L)
        val config = repeatSeedOf(ticked, monday, zone)
        assertEquals(LocalDateTime(2026, 12, 29, 21, 0), local(config.copy(timeHour = 21).firstTriggerAt(monday, zone), zone))
    }

    // ── "Ends on date" ────────────────────────────────────────────

    /** The picker speaks UTC midnights; the day chosen must still ring, west and east of Greenwich. */
    @Test
    fun endDate_isTheLastMomentOfTheChosenDay_inTheUsersZone() {
        val picked = LocalDate(2027, 1, 10).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()

        listOf("America/Los_Angeles", "Europe/Berlin", "Asia/Kolkata", "Pacific/Auckland").forEach { id ->
            val zone = TimeZone.of(id)
            val end = endOfPickedDay(picked, zone)

            assertEquals(LocalDateTime(2027, 1, 10, 23, 59), local(end, zone).let { LocalDateTime(it.year, it.month, it.day, it.hour, it.minute) }, id)
            assertEquals(picked, pickerDay(end, zone), "$id: opened again, the picker stands on the same day")
        }
    }
}

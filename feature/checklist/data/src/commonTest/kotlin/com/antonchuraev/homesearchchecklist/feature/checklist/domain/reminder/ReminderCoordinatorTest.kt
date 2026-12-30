package com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistRepeatInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ItemReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.firstRepeatTriggerAt
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ItemReminderChange
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone

/**
 * Pins the reminder sequence every screen used to run by hand: which row is written, which alarm is
 * armed or cancelled, with which arguments, and in which order (one shared [log] for repository AND
 * scheduler, so "write before arm" / "disarm before write" is asserted, not assumed).
 */
class ReminderCoordinatorTest {

    /** A task that already rang, moved to start on the 1st of January, has rung by the new schedule not once. */
    @Test
    fun setItemReminder_aStartPutOff_beginsTheCountAnew_aNewHourKeepsIt() = runTest {
        val rang = ChecklistFillItem(text = "Water", checked = false).withRepeatRule(daily, 9 * 60, today0900).withRepeatAdvanced(today0900, 5)
        val fill = ChecklistFill(id = 70L, checklistId = 7L, name = "", items = listOf(rang))
        suspend fun countFrom(startIso: String?) = coordinator.setItemReminder(
            7L, fill, rang, reminderAt = null, repeatRule = daily, repeatTimeOfDayMinutes = 10 * 60, fullScreen = false,
            repeatStartAt = startIso?.let(::millis),
        ).repeatOccurrenceCount
        assertEquals(0, countFrom("2027-01-01T10:00:00Z"))
        assertEquals(5, countFrom("2026-12-11T10:00:00Z"))
        assertEquals(5, countFrom(null))
    }

    private val log = mutableListOf<String>()
    private val repository = RecordingRepository(log)
    private val scheduler = RecordingScheduler(log)

    // 2026-12-11 08:00 UTC — a fixed clock so first-occurrence math is deterministic.
    private val now = Instant.parse("2026-12-11T08:00:00Z")
    private val coordinator = ReminderCoordinator(repository, scheduler, now = { now }, timeZone = { TimeZone.UTC })

    private val today0900 = Instant.parse("2026-12-11T09:00:00Z").toEpochMilliseconds()
    private val tomorrow0700 = Instant.parse("2026-12-12T07:00:00Z").toEpochMilliseconds()
    private val daily = ReminderRepeatRule(type = RepeatType.DAILY)

    // ── A series switched off and on again ─────────────────────────────────

    /** Today is the 11th; none of the three may move to it. */
    @Test
    fun putItemSeriesBack_keepsTheDayOfTheRule_andArmsIt() = runTest {
        val cases = mapOf(
            ReminderRepeatRule(type = RepeatType.MONTHLY) to "2027-01-01T09:00:00Z",
            ReminderRepeatRule(type = RepeatType.YEARLY) to "2027-05-20T09:00:00Z",
            ReminderRepeatRule(type = RepeatType.WEEKLY, interval = 2) to "2026-12-22T09:00:00Z",
        )
        for ((rule, nextIso) in cases) {
            val off = ChecklistFillItem(text = "Pay the rent", checked = false)
            val series = off.withRepeatRule(rule, 9 * 60, millis(nextIso))
                .withRepeatAdvanced(nextAt = millis(nextIso), newCount = 4)
                .withReminderAt(tomorrow0700)
                .withReminderFullScreen(true)
            log.clear()
            val written = coordinator.putItemSeriesBack(7L, ChecklistFill(id = 70L, checklistId = 7L, name = "", items = listOf(off)), off, series)

            assertEquals(series, written, "$rule")
            assertEquals(
                listOf("alarm.scheduleItemReminder(7,70,${off.id},$tomorrow0700)", "alarm.scheduleItemRepeat(7,70,${off.id},${millis(nextIso)})"),
                log.filter { it.startsWith("alarm.schedule") },
                "$rule",
            )
        }
    }

    @Test
    fun putItemSeriesBack_passedOccurrence_goesOnByTheRule() = runTest {
        val off = ChecklistFillItem(text = "Pay the rent", checked = false)
        val passed = Instant.parse("2026-12-11T07:30:00Z").toEpochMilliseconds()
        val series = off.withRepeatRule(ReminderRepeatRule(type = RepeatType.MONTHLY), 9 * 60, passed)
        val written = coordinator.putItemSeriesBack(7L, ChecklistFill(id = 70L, checklistId = 7L, name = "", items = listOf(off)), off, series)
        assertEquals(millis("2027-01-11T07:30:00Z"), written.repeatNextAt)
        assertEquals("alarm.scheduleItemRepeat(7,70,${off.id},${written.repeatNextAt})", log.last())
    }

    // ── firstRepeatTriggerAt ───────────────────────────────────────────────

    @Test
    fun firstRepeatTrigger_timeStillAhead_isToday() {
        assertEquals(today0900, firstRepeatTriggerAt(daily, 9 * 60, now, TimeZone.UTC))
    }

    @Test
    fun firstRepeatTrigger_timeAlreadyPast_isTomorrow() {
        assertEquals(tomorrow0700, firstRepeatTriggerAt(daily, 7 * 60, now, TimeZone.UTC))
    }

    @Test
    fun firstRepeatTrigger_exactlyNow_isTomorrow_neverAPastAlarm() {
        val tomorrow0800 = Instant.parse("2026-12-12T08:00:00Z").toEpochMilliseconds()
        assertEquals(tomorrow0800, firstRepeatTriggerAt(daily, 8 * 60, now, TimeZone.UTC))
    }

    // ── First occurrence of a rule with week days (2026-12-11 is a Friday) ──

    private val weekdays = ReminderRepeatRule(type = RepeatType.WEEKLY, weekDays = setOf(1, 2, 3, 4, 5))
    private val monThu = ReminderRepeatRule(type = RepeatType.WEEKLY, weekDays = setOf(1, 4))

    private fun millis(iso: String): Long = Instant.parse(iso).toEpochMilliseconds()

    private suspend fun firstOccurrence(
        rule: ReminderRepeatRule,
        nowIso: String,
        minutes: Int = 9 * 60,
        zone: TimeZone = TimeZone.UTC,
    ): Long = ReminderCoordinator(repository, scheduler, now = { Instant.parse(nowIso) }, timeZone = { zone })
        .setChecklistRepeat(7L, rule, minutes)

    @Test
    fun firstOccurrence_weekdays_fridayEvening_isMonday() = runTest {
        assertEquals(millis("2026-12-14T09:00:00Z"), firstOccurrence(weekdays, "2026-12-11T20:00:00Z"))
        assertEquals("alarm.scheduleRepeat(7,${millis("2026-12-14T09:00:00Z")})", log.last())
    }

    @Test
    fun firstOccurrence_monThu_onFriday_isMonday() = runTest {
        assertEquals(millis("2026-12-14T09:00:00Z"), firstOccurrence(monThu, "2026-12-11T20:00:00Z"))
    }

    @Test
    fun firstOccurrence_weekdays_saturdayMorning_isMonday_thoughTheTimeIsStillAhead() = runTest {
        assertEquals(millis("2026-12-14T09:00:00Z"), firstOccurrence(weekdays, "2026-12-12T07:00:00Z"))
    }

    @Test
    fun firstOccurrence_matchingDayWithTimeAhead_isToday() = runTest {
        assertEquals(today0900, firstOccurrence(weekdays, "2026-12-11T08:00:00Z"))
    }

    @Test
    fun firstOccurrence_exactlyNowOnAMatchingDay_isTheNextMatchingDay() = runTest {
        // Monday 09:00 sharp: Monday's slot is not "ahead", the next one is Thursday.
        assertEquals(millis("2026-12-17T09:00:00Z"), firstOccurrence(monThu, "2026-12-14T09:00:00Z"))
    }

    @Test
    fun firstOccurrence_theDayIsTheUsersDay_notTheUtcOne() = runTest {
        // Friday 20:00 UTC is already Saturday 05:00 in Tokyo: the next weekday there is Monday.
        assertEquals(
            millis("2026-12-14T00:00:00Z"),
            firstOccurrence(weekdays, "2026-12-11T20:00:00Z", zone = TimeZone.of("Asia/Tokyo")),
        )
        // Saturday 02:00 UTC is still Friday 18:00 in Los Angeles: 20:00 today is a weekday slot.
        assertEquals(
            millis("2026-12-12T04:00:00Z"),
            firstOccurrence(
                weekdays,
                "2026-12-12T02:00:00Z",
                minutes = 20 * 60,
                zone = TimeZone.of("America/Los_Angeles"),
            ),
        )
    }

    @Test
    fun firstOccurrence_everyOtherWeek_startsOnTheNearestChosenDay() = runTest {
        // The interval counts from the first occurrence, as it does for "every 3 days".
        assertEquals(
            millis("2026-12-14T09:00:00Z"),
            firstOccurrence(monThu.copy(interval = 2), "2026-12-11T20:00:00Z"),
        )
    }

    @Test
    fun firstOccurrence_weeklyWithoutDays_staysTodayOrTomorrow() = runTest {
        val weekly = ReminderRepeatRule(type = RepeatType.WEEKLY)
        assertEquals(millis("2026-12-12T09:00:00Z"), firstOccurrence(weekly, "2026-12-11T20:00:00Z"))
    }

    @Test
    fun itemRepeat_weekdays_fridayEvening_isWrittenAndArmedForMonday() = runTest {
        val task = ChecklistFillItem(text = "Stand-up", checked = false)
        val monday = millis("2026-12-14T09:00:00Z")

        val written = ReminderCoordinator(
            repository, scheduler, now = { Instant.parse("2026-12-11T20:00:00Z") }, timeZone = { TimeZone.UTC },
        ).setItemReminder(
            7L, fillOf(task), task,
            reminderAt = null, repeatRule = weekdays, repeatTimeOfDayMinutes = 9 * 60, fullScreen = false,
        )

        assertEquals(monday, written.repeatNextAt)
        assertEquals("alarm.scheduleItemRepeat(7,70,${task.id},$monday)", log.last())
    }

    // ── Checklist level ────────────────────────────────────────────────────

    @Test
    fun setChecklistReminder_writesRowThenArms() = runTest {
        coordinator.setChecklistReminder(checklistId = 7L, triggerAtMillis = 1_000L)

        assertEquals(listOf("repo.setReminder(7,1000)", "alarm.scheduleReminder(7,1000)"), log)
    }

    @Test
    fun removeChecklistReminder_clearsRowThenCancels_andLeavesRepeatAlone() = runTest {
        coordinator.removeChecklistReminder(7L)

        assertEquals(listOf("repo.setReminder(7,null)", "alarm.cancelReminder(7)"), log)
    }

    @Test
    fun setChecklistRepeat_writesFirstOccurrenceThenArmsTheSameOne() = runTest {
        val first = coordinator.setChecklistRepeat(7L, daily, timeOfDayMinutes = 9 * 60)

        assertEquals(today0900, first)
        assertEquals(
            listOf("repo.setRepeatSchedule(7,DAILY,540,$today0900)", "alarm.scheduleRepeat(7,$today0900)"),
            log,
        )
    }

    @Test
    fun setChecklistRepeat_pastTimeOfDay_startsTomorrow() = runTest {
        val first = coordinator.setChecklistRepeat(7L, daily, timeOfDayMinutes = 7 * 60)

        assertEquals(tomorrow0700, first)
        assertEquals("alarm.scheduleRepeat(7,$tomorrow0700)", log.last())
    }

    @Test
    fun removeChecklistRepeat_clearsRowThenCancels() = runTest {
        coordinator.removeChecklistRepeat(7L)

        assertEquals(listOf("repo.clearRepeatSchedule(7)", "alarm.cancelRepeat(7)"), log)
    }

    @Test
    fun disarmChecklist_cancelsBothKinds_withoutWriting() {
        coordinator.disarmChecklist(7L)

        assertEquals(listOf("alarm.cancelReminder(7)", "alarm.cancelRepeat(7)"), log)
    }

    @Test
    fun rearmAllActive_reschedulesRemindersThenRepeats() = runTest {
        coordinator.rearmAllActive()

        assertEquals(listOf("alarm.rescheduleAllReminders", "alarm.rescheduleAllRepeats"), log)
    }

    // ── Item: set from the sheet ───────────────────────────────────────────

    @Test
    fun setItemReminder_oneShotOnNewTask_writesFillThenArmsOnlyTheOneShot() = runTest {
        val task = ChecklistFillItem(text = "Call mom", checked = false)
        val fill = fillOf(task)

        val written = coordinator.setItemReminder(
            checklistId = 7L, fill = fill, item = task,
            reminderAt = 5_000L, repeatRule = null, repeatTimeOfDayMinutes = null, fullScreen = true,
        )

        assertEquals(5_000L, written.reminderAt)
        assertNull(written.repeatRule)
        assertEquals(true, written.reminderFullScreen)
        assertEquals(
            listOf("repo.updateFill(70)", "alarm.scheduleItemReminder(7,70,${task.id},5000)"),
            log,
            "No cancel for a task that had no reminder; write before arm",
        )
        assertEquals(written, repository.lastFill!!.items.single())
    }

    @Test
    fun setItemReminder_repeat_armsFirstOccurrenceAsNextAt() = runTest {
        val task = ChecklistFillItem(text = "Water plants", checked = false)

        val written = coordinator.setItemReminder(
            7L, fillOf(task), task,
            reminderAt = null, repeatRule = daily, repeatTimeOfDayMinutes = 7 * 60, fullScreen = false,
        )

        assertEquals(daily, written.repeatRule)
        assertEquals(7 * 60, written.repeatTimeOfDayMinutes)
        assertEquals(tomorrow0700, written.repeatNextAt, "07:00 is past at 08:00 → first fire tomorrow")
        assertNull(written.reminderAt)
        assertEquals(
            listOf("repo.updateFill(70)", "alarm.scheduleItemRepeat(7,70,${task.id},$tomorrow0700)"),
            log,
        )
    }

    @Test
    fun setItemReminders_disarmsAllThenWritesOnceThenArmsOnlyWhatRings() = runTest {
        val moved = ChecklistFillItem(text = "Pay rent", checked = false).withReminderAt(1_000L)
        val muted = ChecklistFillItem(text = "Buy milk", checked = false)
        val undated = ChecklistFillItem(text = "Call mom", checked = false).withReminderAt(2_000L)
        val untouched = ChecklistFillItem(text = "Read", checked = true)
        val fill = fillOf(moved).copy(items = listOf(moved, muted, untouched, undated))

        val written = coordinator.setItemReminders(
            7L,
            fill,
            listOf(
                ItemReminderChange(moved, reminderAt = 9_000L),
                ItemReminderChange(muted, reminderAt = 9_500L, alarmEnabled = false),
                ItemReminderChange(undated, reminderAt = null),
            ),
        )

        assertEquals(
            listOf(
                "alarm.cancelItemReminder(7,70,${moved.id})",
                "alarm.cancelItemRepeat(7,70,${moved.id})",
                "alarm.cancelItemReminder(7,70,${undated.id})",
                "alarm.cancelItemRepeat(7,70,${undated.id})",
                "repo.updateFill(70)",
                "alarm.scheduleItemReminder(7,70,${moved.id},9000)",
            ),
            log,
        )
        assertEquals(listOf(9_000L, 9_500L, null), written.map { it.reminderAt })
        assertEquals(listOf(true, false, true), written.map { it.alarmEnabled })
        assertEquals(listOf(written[0], written[1], untouched, written[2]), repository.lastFill!!.items)
    }

    @Test
    fun setItemReminder_changingAnExistingReminder_disarmsOldBeforeWritingAndArming() = runTest {
        val task = ChecklistFillItem(text = "Pay rent", checked = false).withReminderAt(1_000L)

        coordinator.setItemReminder(
            7L, fillOf(task), task,
            reminderAt = 9_000L, repeatRule = null, repeatTimeOfDayMinutes = null, fullScreen = false,
        )

        assertEquals(
            listOf(
                "alarm.cancelItemReminder(7,70,${task.id})",
                "alarm.cancelItemRepeat(7,70,${task.id})",
                "repo.updateFill(70)",
                "alarm.scheduleItemReminder(7,70,${task.id},9000)",
            ),
            log,
        )
    }

    @Test
    fun setItemReminder_switchingRepeatToOneShot_clearsTheRepeatFields() = runTest {
        val task = ChecklistFillItem(text = "Gym", checked = false).withRepeatRule(daily, 540, today0900)

        val written = coordinator.setItemReminder(
            7L, fillOf(task), task,
            reminderAt = 9_000L, repeatRule = null, repeatTimeOfDayMinutes = null, fullScreen = false,
        )

        assertNull(written.repeatRule)
        assertNull(written.repeatNextAt)
        assertEquals(9_000L, written.reminderAt)
        assertFalse(log.any { it.startsWith("alarm.scheduleItemRepeat") }, "No repeat alarm may be re-armed")
    }

    @Test
    fun setItemReminder_writesOnlyTheFillRow_andOnlyTheTargetTask() = runTest {
        val other = ChecklistFillItem(text = "Other", checked = true).withReminderAt(3_000L)
        val task = ChecklistFillItem(text = "Target", checked = false)

        coordinator.setItemReminder(
            7L, fillOf(other, task), task,
            reminderAt = 5_000L, repeatRule = null, repeatTimeOfDayMinutes = null, fullScreen = false,
        )

        assertFalse(log.any { it.startsWith("repo.updateChecklist") }, "Reminder fields live on the fill only")
        assertEquals(other, repository.lastFill!!.items.first(), "A sibling task must be written back untouched")
    }

    // ── Item: remove / complete / delete ───────────────────────────────────

    @Test
    fun removeItemReminder_cancelsBothKindsUnconditionallyThenWritesClearedFields() = runTest {
        // Stored fields already say "no reminder", yet a stale alarm may still be registered.
        val task = ChecklistFillItem(text = "Stale", checked = false)

        coordinator.removeItemReminder(7L, fillOf(task), task.id)

        assertEquals(
            listOf(
                "alarm.cancelItemReminder(7,70,${task.id})",
                "alarm.cancelItemRepeat(7,70,${task.id})",
                "repo.updateFill(70)",
            ),
            log,
        )
    }

    @Test
    fun removeItemReminder_clearsOneShotAndRepeat() = runTest {
        val task = ChecklistFillItem(text = "Both", checked = false)
            .withRepeatRule(daily, 540, today0900)
            .withReminderAt(1_000L)

        coordinator.removeItemReminder(7L, fillOf(task), task.id)

        val written = repository.lastFill!!.items.single()
        assertNull(written.reminderAt)
        assertNull(written.repeatRule)
        assertNull(written.repeatNextAt)
    }

    // ── Item: remove one of the two parts ──────────────────────────────────

    private val oneShotAhead = Instant.parse("2026-12-11T10:00:00Z").toEpochMilliseconds()

    private fun dated() = ChecklistFillItem(text = "Both", checked = false)
        .withRepeatRule(daily, 540, today0900)
        .withReminderAt(oneShotAhead)

    @Test
    fun removingTheRepeat_keepsADoneTaskDoneAndItsDate_andArmsNothing() = runTest {
        val task = dated().withChecked(true, 500L)

        coordinator.removeItemReminderParts(7L, fillOf(task), task.id, oneShot = false, repeat = true)

        val written = repository.lastFill!!.items.single()
        assertNull(written.repeatRule)
        assertNull(written.repeatNextAt)
        assertEquals(oneShotAhead, written.reminderAt)
        assertEquals(true, written.checked)
        assertEquals(500L, written.completedAt)
        assertFalse(log.any { it.startsWith("alarm.schedule") }, "A done task never rings")
    }

    @Test
    fun removingTheRepeat_ofAnOpenTask_leavesTheOneShotArmed() = runTest {
        val task = dated()

        coordinator.removeItemReminderParts(7L, fillOf(task), task.id, oneShot = false, repeat = true)

        assertEquals(
            listOf(
                "alarm.cancelItemReminder(7,70,${task.id})",
                "alarm.cancelItemRepeat(7,70,${task.id})",
                "repo.updateFill(70)",
                "alarm.scheduleItemReminder(7,70,${task.id},$oneShotAhead)",
            ),
            log,
        )
    }

    @Test
    fun removingTheDate_keepsTheRepeatArmed() = runTest {
        val task = dated()

        coordinator.removeItemReminderParts(7L, fillOf(task), task.id, oneShot = true, repeat = false)

        val written = repository.lastFill!!.items.single()
        assertNull(written.reminderAt)
        assertEquals(daily, written.repeatRule)
        assertEquals(today0900, written.repeatNextAt)
        assertEquals("alarm.scheduleItemRepeat(7,70,${task.id},$today0900)", log.last())
    }

    @Test
    fun removingAPartOfAMutedTask_armsNothing() = runTest {
        val task = dated().withAlarmEnabled(false)

        coordinator.removeItemReminderParts(7L, fillOf(task), task.id, oneShot = false, repeat = true)

        assertEquals(false, repository.lastFill!!.items.single().alarmEnabled)
        assertFalse(log.any { it.startsWith("alarm.schedule") })
    }

    // ── Item: move the one-time date ───────────────────────────────────────

    @Test
    fun movingTheDate_leavesTheRepeatAndItsAlarmAlone() = runTest {
        val task = dated().withReminderAt(1_000L)
        val other = ChecklistFillItem(text = "Other", checked = true)

        val written = coordinator.moveItemDate(7L, fillOf(task, other), task.id, oneShotAhead)

        assertEquals(dated().copyDatesTo(task), written)
        assertEquals(listOf(written, other), repository.lastFill!!.items)
        assertEquals(
            listOf(
                "alarm.cancelItemReminder(7,70,${task.id})",
                "repo.updateFill(70)",
                "alarm.scheduleItemReminder(7,70,${task.id},$oneShotAhead)",
            ),
            log,
        )
    }

    @Test
    fun movingBackToAPastDate_orToNone_armsNothing() = runTest {
        val task = dated()

        assertEquals(1_000L, coordinator.moveItemDate(7L, fillOf(task), task.id, 1_000L)?.reminderAt)
        assertNull(coordinator.moveItemDate(7L, fillOf(task), task.id, null)?.reminderAt)

        assertFalse(log.any { it.startsWith("alarm.schedule") })
    }

    @Test
    fun movingTheDateOfAMissingTask_writesNothing() = runTest {
        assertNull(coordinator.moveItemDate(7L, fillOf(dated()), "gone", oneShotAhead))
        assertEquals(emptyList(), log)
    }

    /** [task] with the date and the repeat of the receiver. */
    private fun ChecklistFillItem.copyDatesTo(task: ChecklistFillItem) =
        task.withRepeatRule(repeatRule!!, repeatTimeOfDayMinutes!!, repeatNextAt!!).withReminderAt(reminderAt)

    @Test
    fun disarmItemIfActive_skipsTaskWithoutReminder() {
        coordinator.disarmItemIfActive(7L, 70L, ChecklistFillItem(text = "Plain", checked = false))

        assertEquals(emptyList(), log)
    }

    @Test
    fun disarmItemIfActive_cancelsBothKindsForTaskWithReminder() {
        val task = ChecklistFillItem(text = "Due", checked = false).withReminderAt(1_000L)

        coordinator.disarmItemIfActive(7L, 70L, task)

        assertEquals(
            listOf("alarm.cancelItemReminder(7,70,${task.id})", "alarm.cancelItemRepeat(7,70,${task.id})"),
            log,
        )
    }

    // ── Item: arm an already-written task ──────────────────────────────────

    @Test
    fun armItem_armsEachNonNullTimeIndependently() {
        coordinator.armItem(7L, 70L, "t1", reminderAt = 1_000L, repeatAt = 2_000L)
        coordinator.armItem(7L, 70L, "t2", reminderAt = null, repeatAt = 3_000L)
        coordinator.armItem(7L, 70L, "t3", reminderAt = null, repeatAt = null)

        assertEquals(
            listOf(
                "alarm.scheduleItemReminder(7,70,t1,1000)",
                "alarm.scheduleItemRepeat(7,70,t1,2000)",
                "alarm.scheduleItemRepeat(7,70,t2,3000)",
            ),
            log,
        )
    }

    private fun fillOf(vararg items: ChecklistFillItem) =
        ChecklistFill(id = 70L, checklistId = 7L, name = "Default", items = items.toList(), isDefault = true)

    // ── Fakes ──────────────────────────────────────────────────────────────

    private class RecordingScheduler(private val log: MutableList<String>) : ChecklistReminderScheduler {
        override fun scheduleReminder(checklistId: Long, triggerAtMillis: Long) {
            log += "alarm.scheduleReminder($checklistId,$triggerAtMillis)"
        }
        override fun cancelReminder(checklistId: Long) {
            log += "alarm.cancelReminder($checklistId)"
        }
        override suspend fun rescheduleAllActiveReminders() {
            log += "alarm.rescheduleAllReminders"
        }
        override fun scheduleRepeat(checklistId: Long, triggerAtMillis: Long) {
            log += "alarm.scheduleRepeat($checklistId,$triggerAtMillis)"
        }
        override fun cancelRepeat(checklistId: Long) {
            log += "alarm.cancelRepeat($checklistId)"
        }
        override suspend fun rescheduleAllActiveRepeats() {
            log += "alarm.rescheduleAllRepeats"
        }
        override fun scheduleItemReminder(checklistId: Long, fillId: Long, itemId: String, triggerAtMillis: Long) {
            log += "alarm.scheduleItemReminder($checklistId,$fillId,$itemId,$triggerAtMillis)"
        }
        override fun cancelItemReminder(checklistId: Long, fillId: Long, itemId: String) {
            log += "alarm.cancelItemReminder($checklistId,$fillId,$itemId)"
        }
        override fun scheduleItemRepeat(checklistId: Long, fillId: Long, itemId: String, triggerAtMillis: Long) {
            log += "alarm.scheduleItemRepeat($checklistId,$fillId,$itemId,$triggerAtMillis)"
        }
        override fun cancelItemRepeat(checklistId: Long, fillId: Long, itemId: String) {
            log += "alarm.cancelItemRepeat($checklistId,$fillId,$itemId)"
        }
    }

    private class RecordingRepository(private val log: MutableList<String>) : ChecklistRepository {
        var lastFill: ChecklistFill? = null

        override suspend fun setReminder(checklistId: Long, reminderAt: Long?) {
            log += "repo.setReminder($checklistId,$reminderAt)"
        }
        override suspend fun setRepeatSchedule(
            checklistId: Long,
            rule: ReminderRepeatRule,
            timeOfDayMinutes: Int,
            firstTriggerAt: Long,
        ) {
            log += "repo.setRepeatSchedule($checklistId,${rule.type},$timeOfDayMinutes,$firstTriggerAt)"
        }
        override suspend fun clearRepeatSchedule(checklistId: Long) {
            log += "repo.clearRepeatSchedule($checklistId)"
        }
        override suspend fun updateFill(fill: ChecklistFill) {
            lastFill = fill
            log += "repo.updateFill(${fill.id})"
        }
        override suspend fun updateChecklist(checklist: Checklist) {
            log += "repo.updateChecklist(${checklist.id})"
        }
        override suspend fun updateChecklistTemplate(checklist: Checklist) {
            log += "repo.updateChecklistTemplate(${checklist.id})"
        }

        // Unused stubs
        override val checklists: Flow<List<Checklist>> = flowOf(emptyList())
        override suspend fun addChecklist(checklist: Checklist): Long = 0L
        override suspend fun deleteChecklist(checklist: Checklist) {}
        override suspend fun getChecklistById(id: Long): Checklist? = null
        override fun observeChecklistById(id: Long): Flow<Checklist?> = flowOf(null)
        override suspend fun reorderChecklists(orderedIds: List<Long>) {}
        override suspend fun setSeparateCompleted(checklistId: Long, value: Boolean) {}
        override suspend fun setAutoDeleteCompleted(checklistId: Long, value: Boolean) {}
        override suspend fun setFoldersEnabled(checklistId: Long, value: Boolean) {}
        override suspend fun countActiveReminders(): Int = 0
        override suspend fun getActiveReminders(): List<ChecklistReminderInfo> = emptyList()
        override suspend fun getDefaultFillOneShot(checklistId: Long): ChecklistFill? = null
        override suspend fun advanceRepeatSchedule(checklistId: Long, nextAt: Long?, newCount: Int) {}
        override suspend fun getPastDueRepeatSchedules(nowMillis: Long): List<ChecklistRepeatInfo> = emptyList()
        override suspend fun resetDefaultFillChecks(checklistId: Long) {}
        override suspend fun countActiveRepeatSchedules(): Int = 0
        override suspend fun getActiveRepeatSchedules(): List<ChecklistRepeatInfo> = emptyList()
        override fun getFillsByChecklistId(checklistId: Long): Flow<List<ChecklistFill>> = flowOf(emptyList())
        override fun getDefaultFillByChecklistId(checklistId: Long): Flow<ChecklistFill?> = flowOf(null)
        override fun getAdditionalFillsByChecklistId(checklistId: Long): Flow<List<ChecklistFill>> = flowOf(emptyList())
        override suspend fun getFillById(id: Long): ChecklistFill? = null
        override suspend fun getFillCountByChecklistId(checklistId: Long): Int = 0
        override suspend fun addFill(fill: ChecklistFill): Long = 0L
        override suspend fun deleteFill(fill: ChecklistFill) {}
        override suspend fun reorderItems(fill: ChecklistFill, checklist: Checklist) {}
        override suspend fun getTotalAdditionalFillCount(): Int = 0
        override suspend fun getWeeklyChecklistCount(): Int = 0
        override val weeklyChecklistCount: Flow<Int> = flowOf(0)
        override suspend fun getAllItemRemindersForRescheduling(): List<ItemReminderInfo> = emptyList()
        override fun observeRemindersInRange(fromMs: Long, toMs: Long): Flow<List<TodayReminderInfo>> = flowOf(emptyList())
        override suspend fun getRemindersInRange(fromMs: Long, toMs: Long): List<TodayReminderInfo> = emptyList()
        override suspend fun togglePriority(fillId: Long, itemId: String): Result<Unit> = Result.success(Unit)
        override suspend fun addAttachment(
            fillId: Long,
            itemId: String,
            attachment: com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Attachment,
        ) = Unit
        override suspend fun removeAttachment(fillId: Long, itemId: String, attachmentId: String) = Unit
    }
}

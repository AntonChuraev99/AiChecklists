package com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Attachment
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistRepeatInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ItemReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ItemReminderWriter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Instant

class CarryOverUseCaseTest {

    private val zone = TimeZone.of("Europe/Berlin")
    private val now = at("2026-12-21T10:07") // Monday

    private fun at(local: String, zone: TimeZone = this.zone): Instant = LocalDateTime.parse(local).toInstant(zone)
    private fun ms(local: String): Long = at(local).toEpochMilliseconds()

    private val repository = FakeRepository()
    private val scheduler = FakeScheduler()
    private val analytics = FakeAnalytics()
    private val useCase = CarryOverUseCase(repository, ItemReminderWriter(repository, scheduler, analytics), SilentLogger)

    // ─── The date rule ───────────────────────────────────────────────

    private fun moveDate(target: CarryOverTarget, due: String, now: String, zone: TimeZone = this.zone): Instant =
        Instant.fromEpochMilliseconds(carryOverDate(target, at(due, zone).toEpochMilliseconds(), at(now, zone), zone)!!)

    @Test
    fun tomorrow_isTheSameLocalTime_theDayAfterNow_alsoOverAClockChange() {
        assertEquals(at("2026-12-22T09:00"), moveDate(CarryOverTarget.Tomorrow, due = "2026-12-18T09:00", now = "2026-12-21T10:07"))
        // Clocks go forward on 2026-03-29 and back on 2026-10-25: those days are 23 and 25 hours long.
        assertEquals(at("2026-03-29T09:00"), moveDate(CarryOverTarget.Tomorrow, due = "2026-03-28T09:00", now = "2026-03-28T20:00"))
        assertEquals(at("2026-10-25T09:00"), moveDate(CarryOverTarget.Tomorrow, due = "2026-10-24T09:00", now = "2026-10-24T20:00"))
        // 02:30 does not exist on that night: it moves forward by the jump.
        assertEquals(at("2026-03-29T03:30"), moveDate(CarryOverTarget.Tomorrow, due = "2026-03-28T02:30", now = "2026-03-28T20:00"))
    }

    @Test
    fun today_keepsTheTimeWhenAhead_elseAnHourFromNowOnAQuarter_neverLaterThanToday() {
        fun today(due: String, now: String) = moveDate(CarryOverTarget.Today, due, now)

        assertEquals(at("2026-12-21T18:00"), today(due = "2026-12-20T18:00", now = "2026-12-21T10:07"))
        assertEquals(at("2026-12-21T11:15"), today(due = "2026-12-20T09:00", now = "2026-12-21T10:07"))
        assertEquals(at("2026-12-21T11:00"), today(due = "2026-12-20T10:00", now = "2026-12-21T10:00"), "exactly now has passed")
        assertEquals(at("2026-12-21T23:59"), today(due = "2026-12-20T09:00", now = "2026-12-21T23:20"))
        assertEquals(at("2026-12-22T01:00"), today(due = "2026-12-20T09:00", now = "2026-12-21T23:59"), "nothing of today is left")
    }

    // ─── What is offered ─────────────────────────────────────────────

    private fun info(
        id: String,
        due: String,
        recurring: Boolean = false,
        rule: ReminderRepeatRule? = null,
        done: Boolean = false,
        folder: Boolean = false,
    ) = TodayReminderInfo.ItemLevel(
        checklistId = 1L,
        checklistName = "Home",
        reminderAt = ms(due),
        isRecurring = recurring,
        fillId = 10L,
        itemId = id,
        itemText = id,
        repeatRule = rule,
        isDone = done,
        isFolder = folder,
    )

    @Test
    fun stayedFromYesterday_takesOpenOneShotTasks_ofTheLastThreeDays_earliestFirst() = runTest {
        val daily = ReminderRepeatRule(type = RepeatType.DAILY)
        repository.reminders = listOf(
            info("yesterday", "2026-12-20T23:59"),
            info("friday", "2026-12-18T00:00"),
            info("too old", "2026-12-17T23:59"),
            info("today", "2026-12-21T00:00"),
            info("recurring", "2026-12-20T09:00", recurring = true, rule = daily),
            info("one-shot of a repeating task", "2026-12-20T09:00", rule = daily),
            info("done", "2026-12-20T09:00", done = true),
            info("folder", "2026-12-20T09:00", folder = true),
            TodayReminderInfo.ChecklistLevel(checklistId = 1L, checklistName = "Home", reminderAt = ms("2026-12-20T09:00"), isRecurring = false),
        )

        assertEquals(listOf("friday", "yesterday"), useCase.observeStayedFromYesterday(now, zone).first().map { it.itemId })
    }

    @Test
    fun overdue_takesOpenOneShotTasks_ofAnyAgeBeforeToday_earliestFirst() = runTest {
        val daily = ReminderRepeatRule(type = RepeatType.DAILY)
        repository.reminders = listOf(
            info("yesterday", "2026-12-20T23:59"),
            info("last year", "2025-03-01T09:00"),
            info("last week", "2026-12-14T09:00"),
            info("today", "2026-12-21T00:00"),
            info("recurring", "2026-12-01T09:00", recurring = true, rule = daily),
            info("one-shot of a repeating task", "2026-12-01T09:00", rule = daily),
            info("done", "2026-12-01T09:00", done = true),
            info("folder", "2026-12-01T09:00", folder = true),
            TodayReminderInfo.ChecklistLevel(checklistId = 1L, checklistName = "Home", reminderAt = ms("2026-12-01T09:00"), isRecurring = false),
        )

        assertEquals(listOf("last year", "last week", "yesterday"), useCase.observeOverdue(now, zone).first().map { it.itemId })
    }

    @Test
    fun leftToday_takesTheWholeLocalDay() = runTest {
        repository.reminders = listOf(
            info("evening", "2026-12-21T23:59"),
            info("passed", "2026-12-21T00:00"),
            info("yesterday", "2026-12-20T23:59"),
            info("tomorrow", "2026-12-22T00:00"),
        )

        assertEquals(listOf("passed", "evening"), useCase.observeLeftToday(now, zone).first().map { it.itemId })
    }

    // ─── Moving ──────────────────────────────────────────────────────

    private fun item(text: String, due: String?) =
        ChecklistFillItem(text = text, checked = false).withReminderAt(due?.let(::ms))

    private fun put(fillId: Long, vararg items: ChecklistFillItem) {
        repository.fills[fillId] = ChecklistFill(id = fillId, checklistId = fillId * 10, name = "", items = items.toList(), isDefault = true)
    }

    private fun task(fillId: Long, item: ChecklistFillItem) = TodayReminderInfo.ItemLevel(
        checklistId = fillId * 10,
        checklistName = "Home",
        reminderAt = item.reminderAt!!,
        isRecurring = false,
        fillId = fillId,
        itemId = item.id,
        itemText = item.text,
    )

    private fun stored(fillId: Long, item: ChecklistFillItem) = repository.fills.getValue(fillId).items.single { it.id == item.id }

    @Test
    fun move_twoTasksOfOneList_bothLand_inOneWrite_withTheirAlarms() = runTest {
        val a = item("A", "2026-12-20T09:00")
        val b = item("B", "2026-12-20T18:00")
        val other = item("Other", "2026-12-24T18:00")
        put(1L, a, b, other)

        val result = useCase.move(listOf(task(1L, a), task(1L, b)), CarryOverTarget.Tomorrow, "test", now, zone)

        assertEquals(ms("2026-12-22T09:00") to ms("2026-12-22T18:00"), stored(1L, a).reminderAt to stored(1L, b).reminderAt)
        assertEquals(other, stored(1L, other))
        assertEquals(1, repository.writes)
        assertEquals(mapOf(a.id to ms("2026-12-22T09:00"), b.id to ms("2026-12-22T18:00")), scheduler.alarms)
        assertEquals(CarryOverResult(result.moved, skipped = 0, failed = 0), result)
        assertEquals(2, result.moved.size)
        assertEquals(listOf(AnalyticsEvents.Reminder.ITEM_SET, AnalyticsEvents.Reminder.ITEM_SET), analytics.events)
    }

    @Test
    fun someday_takesTheDateAndTheAlarmOff() = runTest {
        val a = item("A", "2026-12-21T18:00")
        put(1L, a)
        scheduler.alarms[a.id] = a.reminderAt!!

        useCase.move(listOf(task(1L, a)), CarryOverTarget.Someday, "test", now, zone)

        assertEquals(null, stored(1L, a).reminderAt)
        assertEquals(emptyMap(), scheduler.alarms)
        assertEquals(listOf(AnalyticsEvents.Reminder.ITEM_REMOVED), analytics.events)
    }

    @Test
    fun move_keepsAnAlarmThatIsTurnedOff_off() = runTest {
        val a = item("A", "2026-12-20T09:00").withAlarmEnabled(false)
        put(1L, a)

        useCase.move(listOf(task(1L, a)), CarryOverTarget.Tomorrow, "test", now, zone)

        assertEquals(ms("2026-12-22T09:00") to false, stored(1L, a).let { it.reminderAt to it.alarmEnabled })
        assertEquals(emptyMap(), scheduler.alarms)
    }

    @Test
    fun move_leavesTasksThatChangedMeanwhile_andOneFailedListDoesNotStopTheOthers() = runTest {
        val ticked = item("Ticked", "2026-12-20T09:00")
        val redated = item("Redated", "2026-12-20T09:00")
        val ok = item("Ok", "2026-12-20T09:00")
        val failing = item("Failing", "2026-12-20T09:00")
        put(1L, ticked.withChecked(true, 5L), redated.withReminderAt(ms("2026-12-30T09:00")))
        put(2L, failing)
        put(3L, ok)
        repository.failingFill = 2L
        val tasks = listOf(task(1L, ticked), task(1L, redated), task(2L, failing), task(3L, ok), task(4L, ok))

        val result = useCase.move(tasks, CarryOverTarget.Tomorrow, "test", now, zone)

        assertEquals(Triple(listOf(ok.id), 3, 1), Triple(result.moved.map { it.previous.id }, result.skipped, result.failed))
        assertEquals(ticked.withChecked(true, 5L), stored(1L, ticked))
        assertEquals(ms("2026-12-30T09:00"), stored(1L, redated).reminderAt)
    }

    @Test
    fun move_doesNotSwallowCancellation() = runTest {
        val a = item("A", "2026-12-20T09:00")
        put(1L, a)
        repository.failingFill = 1L
        repository.failure = CancellationException("left the screen")

        assertFailsWith<CancellationException> { useCase.move(listOf(task(1L, a)), CarryOverTarget.Tomorrow, "test", now, zone) }
    }

    // ─── The free limit ──────────────────────────────────────────────

    private suspend fun fits(limit: Int, active: Int?, vararg plan: Pair<String, CarryOverTarget?>): Boolean {
        repository.active = active
        val tasks = plan.withIndex().associate { (i, task) -> info("$i", task.first) to task.second }
        return useCase.fitsReminderLimit(tasks, now) { it < limit }
    }

    @Test
    fun limit_onlyAPassedDateTakesAPlace_andAllOfThemHaveToFit() = runTest {
        val passed = "2026-12-20T09:00"
        val ahead = "2026-12-21T18:00"
        for (limit in listOf(3, 5)) {
            assertEquals(true, fits(limit, limit - 1, passed to CarryOverTarget.Tomorrow), "$limit: the last place")
            assertEquals(false, fits(limit, limit - 1, passed to CarryOverTarget.Today, passed to CarryOverTarget.Tomorrow), "$limit: one of two")
            assertEquals(false, fits(limit, limit, passed to CarryOverTarget.Tomorrow, ahead to CarryOverTarget.Tomorrow), "$limit: full")
            assertEquals(true, fits(limit, limit, passed to CarryOverTarget.Tomorrow, ahead to CarryOverTarget.Someday), "$limit: a date taken off")
            assertEquals(true, fits(limit, limit, passed to CarryOverTarget.Tomorrow, ahead to null), "$limit: a task deleted")
        }
    }

    @Test
    fun limit_isNoConcernOfAMoveThatTakesNoPlace_evenOverIt() = runTest {
        assertEquals(true, fits(3, 9, "2026-12-21T18:00" to CarryOverTarget.Tomorrow, "2026-12-20T09:00" to CarryOverTarget.Someday))
    }

    @Test
    fun limit_countsRepeatsOfListsToo_andAnUnreadableCountLetsThrough() = runTest {
        repository.activeRepeats = 1
        assertEquals(false, fits(3, 2, "2026-12-20T09:00" to CarryOverTarget.Tomorrow))
        assertEquals(true, fits(3, null, "2026-12-20T09:00" to CarryOverTarget.Tomorrow))
    }

    // ─── Undo ────────────────────────────────────────────────────────

    @Test
    fun undo_restoresTheReminder_andRingsOnlyForADateStillAhead() = runTest {
        val past = item("Past", "2026-12-20T09:00").withReminderFullScreen(true)
        val ahead = item("Ahead", "2026-12-21T18:00")
        val muted = item("Muted", "2026-12-21T19:00").withAlarmEnabled(false)
        for (target in CarryOverTarget.entries) {
            put(1L, past, ahead, muted)
            scheduler.alarms.clear()
            val moved = useCase.move(listOf(task(1L, past), task(1L, ahead), task(1L, muted)), target, "test", now, zone).moved

            assertEquals(3, useCase.undo(moved, "test", now), "$target")

            assertEquals(listOf(past, ahead, muted), repository.fills.getValue(1L).items, "$target")
            assertEquals(mapOf(ahead.id to ahead.reminderAt!!), scheduler.alarms, "$target")
        }
    }

    @Test
    fun undo_leavesATaskThatWasTickedOrMovedSince() = runTest {
        val a = item("A", "2026-12-20T09:00")
        val b = item("B", "2026-12-20T09:00")
        put(1L, a, b)
        val moved = useCase.move(listOf(task(1L, a), task(1L, b)), CarryOverTarget.Tomorrow, "test", now, zone).moved
        val tickedA = stored(1L, a).withChecked(true, 5L)
        val redatedB = stored(1L, b).withReminderAt(ms("2026-12-30T09:00"))
        put(1L, tickedA, redatedB)

        assertEquals(0, useCase.undo(moved, "test", now))

        assertEquals(listOf(tickedA, redatedB), repository.fills.getValue(1L).items)
    }

    // ─── Fakes ───────────────────────────────────────────────────────

    private object SilentLogger : AppLogger {
        override fun debug(tag: String, message: String) {}
        override fun info(tag: String, message: String) {}
        override fun warning(tag: String, message: String) {}
        override fun error(tag: String, message: String, throwable: Throwable?) {}
    }

    private class FakeAnalytics : AnalyticsTracker {
        val events = mutableListOf<String>()
        override fun setUserId(userId: String) {}
        override fun setUserProperties(properties: Map<String, Any>) {}
        override fun screenView(name: String) {}
        override fun event(name: String, params: Map<String, Any>) {
            events += name
        }
    }

    private class FakeScheduler : ChecklistReminderScheduler {
        val alarms = mutableMapOf<String, Long>()
        override fun scheduleReminder(checklistId: Long, triggerAtMillis: Long) {}
        override fun cancelReminder(checklistId: Long) {}
        override suspend fun rescheduleAllActiveReminders() {}
        override fun scheduleRepeat(checklistId: Long, triggerAtMillis: Long) {}
        override fun cancelRepeat(checklistId: Long) {}
        override suspend fun rescheduleAllActiveRepeats() {}
        override fun scheduleItemReminder(checklistId: Long, fillId: Long, itemId: String, triggerAtMillis: Long) {
            alarms[itemId] = triggerAtMillis
        }
        override fun cancelItemReminder(checklistId: Long, fillId: Long, itemId: String) {
            alarms.remove(itemId)
        }
        override fun scheduleItemRepeat(checklistId: Long, fillId: Long, itemId: String, triggerAtMillis: Long) {}
        override fun cancelItemRepeat(checklistId: Long, fillId: Long, itemId: String) {}
    }

    private class FakeRepository : ChecklistRepository {
        var reminders: List<TodayReminderInfo> = emptyList()
        val fills = mutableMapOf<Long, ChecklistFill>()
        var failingFill: Long? = null
        var failure: Exception = IllegalStateException("disk full")
        var writes = 0
        var active: Int? = 0
        var activeRepeats = 0

        override fun observeRemindersInRange(fromMs: Long, toMs: Long): Flow<List<TodayReminderInfo>> =
            flowOf(reminders.filter { it.reminderAt in fromMs..toMs })
        override suspend fun getFillById(id: Long): ChecklistFill? = fills[id]
        override suspend fun updateFill(fill: ChecklistFill) {
            if (fill.id == failingFill) throw failure
            writes++
            fills[fill.id] = fill
        }

        // Unused stubs
        override val checklists: Flow<List<Checklist>> = flowOf(emptyList())
        override suspend fun addChecklist(checklist: Checklist): Long = 0L
        override suspend fun updateChecklist(checklist: Checklist) {}
        override suspend fun updateChecklistTemplate(checklist: Checklist) {}
        override suspend fun deleteChecklist(checklist: Checklist) {}
        override suspend fun getChecklistById(id: Long): Checklist? = null
        override fun observeChecklistById(id: Long): Flow<Checklist?> = flowOf(null)
        override suspend fun reorderChecklists(orderedIds: List<Long>) {}
        override suspend fun setSeparateCompleted(checklistId: Long, value: Boolean) {}
        override suspend fun setAutoDeleteCompleted(checklistId: Long, value: Boolean) {}
        override suspend fun setFoldersEnabled(checklistId: Long, value: Boolean) {}
        override suspend fun setReminder(checklistId: Long, reminderAt: Long?) {}
        override suspend fun countActiveReminders(): Int = active ?: error("count unreadable")
        override suspend fun getActiveReminders(): List<ChecklistReminderInfo> = emptyList()
        override suspend fun getDefaultFillOneShot(checklistId: Long): ChecklistFill? = null
        override suspend fun setRepeatSchedule(checklistId: Long, rule: ReminderRepeatRule, timeOfDayMinutes: Int, firstTriggerAt: Long) {}
        override suspend fun advanceRepeatSchedule(checklistId: Long, nextAt: Long?, newCount: Int) {}
        override suspend fun clearRepeatSchedule(checklistId: Long) {}
        override suspend fun resetDefaultFillChecks(checklistId: Long) {}
        override suspend fun countActiveRepeatSchedules(): Int = activeRepeats
        override suspend fun getActiveRepeatSchedules(): List<ChecklistRepeatInfo> = emptyList()
        override suspend fun getPastDueRepeatSchedules(nowMillis: Long): List<ChecklistRepeatInfo> = emptyList()
        override fun getFillsByChecklistId(checklistId: Long): Flow<List<ChecklistFill>> = flowOf(emptyList())
        override fun getDefaultFillByChecklistId(checklistId: Long): Flow<ChecklistFill?> = flowOf(null)
        override fun getAdditionalFillsByChecklistId(checklistId: Long): Flow<List<ChecklistFill>> = flowOf(emptyList())
        override suspend fun getFillCountByChecklistId(checklistId: Long): Int = 0
        override suspend fun addFill(fill: ChecklistFill): Long = 0L
        override suspend fun deleteFill(fill: ChecklistFill) {}
        override suspend fun reorderItems(fill: ChecklistFill, checklist: Checklist) {}
        override suspend fun getTotalAdditionalFillCount(): Int = 0
        override suspend fun getWeeklyChecklistCount(): Int = 0
        override val weeklyChecklistCount: Flow<Int> = flowOf(0)
        override suspend fun getAllItemRemindersForRescheduling(): List<ItemReminderInfo> = emptyList()
        override suspend fun getRemindersInRange(fromMs: Long, toMs: Long): List<TodayReminderInfo> = emptyList()
        override suspend fun togglePriority(fillId: Long, itemId: String): Result<Unit> = Result.success(Unit)
        override suspend fun addAttachment(fillId: Long, itemId: String, attachment: Attachment) = Unit
        override suspend fun removeAttachment(fillId: Long, itemId: String, attachmentId: String) = Unit
    }
}

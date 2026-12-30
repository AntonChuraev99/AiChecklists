package com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Attachment
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistRepeatInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ItemReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatEndCondition
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The shared tick write of the Inbox and the Home desk (FEATURE_SPEC §11.2): `completedAt`, alarm
 * cancel on tick and re-arm on untick, auto-delete only on the default fill, a repeat tap is a no-op, and the
 * desk's `surface` rides on the existing events.
 *
 * Run:
 *   ./gradlew :feature:home:testAndroidHostTest --tests "com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemCheckWriterTest"
 */
class ItemCheckWriterTest {

    private val repo = Repo()
    private val scheduler = Scheduler()
    private val analytics = Analytics()
    private val writer = ItemCheckWriter(repo, scheduler, analytics, NoLog, clock = { NOW })

    @Test
    fun check_setsCompletedAt_cancelsTheAlarm_keepsTheReminder_logsWithSurface() = runTest {
        val item = ChecklistFillItem(text = "pay rent", checked = false).withReminderAt(NOW + 3_600_000)
        repo.seed(Checklist(id = 1, name = "L", items = emptyList()), fill(10, isDefault = true, item))

        val outcome = writer.setChecked(1, 10, item.id, checked = true, source = "desk", surface = AnalyticsEvents.Desk.SURFACE_DESK_TODAY)

        assertEquals(ItemCheckOutcome.Written, outcome)
        val written = repo.fills.getValue(10).items.single()
        assertTrue(written.checked)
        assertEquals(NOW, written.completedAt)
        assertEquals(NOW + 3_600_000, written.reminderAt, "an untick must be able to bring it back")
        assertEquals(listOf("reminder:1/10/${item.id}", "repeat:1/10/${item.id}"), scheduler.cancelled)
        val (name, params) = analytics.events.first()
        assertEquals(AnalyticsEvents.Item.CHECKED, name)
        assertEquals(
            mapOf<String, Any>(
                AnalyticsParams.CHECKLIST_ID to "1",
                AnalyticsParams.PROGRESS to "100",
                AnalyticsParams.SOURCE to "desk",
                AnalyticsEvents.Desk.PARAM_SURFACE to AnalyticsEvents.Desk.SURFACE_DESK_TODAY,
            ),
            params,
        )
    }

    @Test
    fun tickThenUntick_bringsTheReminderAndItsAlarmBack() = runTest {
        val item = ChecklistFillItem(text = "pay rent", checked = false).withReminderAt(NOW + 3_600_000)
        repo.seed(Checklist(id = 1, name = "L", items = emptyList()), fill(10, isDefault = true, item))

        writer.setChecked(1, 10, item.id, checked = true, source = "desk")
        writer.setChecked(1, 10, item.id, checked = false, source = "desk")

        assertEquals(item, repo.fills.getValue(10).items.single())
        assertEquals(listOf("reminder:1/10/${item.id}@${NOW + 3_600_000}"), scheduler.scheduled)
    }

    @Test
    fun uncheck_clearsCompletedAt_inboxEventHasNoSurface() = runTest {
        val item = ChecklistFillItem(text = "a", checked = false).withChecked(true, NOW - 1000)
        repo.seed(Checklist(id = 1, name = "L", items = emptyList()), fill(10, isDefault = true, item))

        writer.setChecked(1, fillId = null, itemId = item.id, checked = false, source = "inbox_tab")

        assertNull(repo.fills.getValue(10).items.single().completedAt)
        assertEquals(AnalyticsEvents.Item.UNCHECKED, analytics.events.single().first)
        assertTrue(AnalyticsEvents.Desk.PARAM_SURFACE !in analytics.events.single().second)
    }

    @Test
    fun repeatTapWithTheSameValue_isANoOp() = runTest {
        val item = ChecklistFillItem(text = "a", checked = false).withChecked(true, NOW - 1000)
        repo.seed(Checklist(id = 1, name = "L", items = emptyList()), fill(10, isDefault = true, item))

        assertEquals(ItemCheckOutcome.Unchanged, writer.setChecked(1, 10, item.id, checked = true, source = "desk"))
        assertEquals(0, repo.writes)
        assertTrue(analytics.events.isEmpty())
    }

    @Test
    fun autoDelete_onTheDefaultFill_removesFillAndTemplateRow() = runTest {
        val templateRow = ChecklistItem(text = "milk")
        val item = ChecklistFillItem(text = "milk", checked = false, templateItemId = templateRow.id)
        repo.seed(Checklist(id = 1, name = "L", items = listOf(templateRow), autoDeleteCompleted = true), fill(10, isDefault = true, item))

        assertEquals(ItemCheckOutcome.AutoDeleted, writer.setChecked(1, 10, item.id, checked = true, source = "desk"))
        assertTrue(repo.fills.getValue(10).items.isEmpty())
        assertTrue(repo.checklist!!.items.isEmpty())
    }

    @Test
    fun autoDelete_cancelsTheAlarmOfTheDeletedItem() = runTest {
        val item = ChecklistFillItem(text = "milk", checked = false).withReminderAt(NOW + 3_600_000)
        repo.seed(Checklist(id = 1, name = "L", items = emptyList(), autoDeleteCompleted = true), fill(10, isDefault = true, item))

        writer.setChecked(1, 10, item.id, checked = true, source = "desk")

        assertEquals(listOf("reminder:1/10/${item.id}", "repeat:1/10/${item.id}"), scheduler.cancelled)
    }

    @Test
    fun autoDelete_keepsARepeatingTask_untilItsSeriesIsOver() = runTest {
        val now = 1_800_000_000_000L // 2027-01-15: ticks come back from 2026-12-26 on
        val writer = ItemCheckWriter(repo, scheduler, analytics, NoLog, clock = { now })
        val daily = ChecklistFillItem(text = "tablets", checked = false)
            .withRepeatRule(ReminderRepeatRule(RepeatType.DAILY), 540, now + 3_600_000)
        val list = Checklist(id = 1, name = "L", items = emptyList(), autoDeleteCompleted = true)
        repo.seed(list, fill(10, isDefault = true, daily))

        assertEquals(ItemCheckOutcome.Written, writer.setChecked(1, 10, daily.id, checked = true, source = "desk"))
        assertTrue(repo.fills.getValue(10).items.single().checked)

        val last = daily.withRepeatRule(ReminderRepeatRule(RepeatType.DAILY, endCondition = RepeatEndCondition.AfterCount(1)), 540, now + 3_600_000)
        repo.seed(list, fill(10, isDefault = true, last))
        assertEquals(ItemCheckOutcome.AutoDeleted, writer.setChecked(1, 10, last.id, checked = true, source = "desk"))
    }

    @Test
    fun autoDelete_onAnAdditionalFill_onlyChecks() = runTest {
        val item = ChecklistFillItem(text = "milk", checked = false)
        repo.seed(Checklist(id = 1, name = "L", items = emptyList(), autoDeleteCompleted = true), fill(11, isDefault = false, item))

        assertEquals(ItemCheckOutcome.Written, writer.setChecked(1, 11, item.id, checked = true, source = "desk"))
        assertEquals(NOW, repo.fills.getValue(11).items.single().completedAt)
    }

    /** The list and the desk each have a writer of their own. */
    @Test
    fun twoTicksAtOnce_fromTwoHosts_areBothKept() = runTest {
        val milk = ChecklistFillItem(text = "milk", checked = false)
        val bread = ChecklistFillItem(text = "bread", checked = false)
        repo.seed(Checklist(id = 1, name = "L", items = emptyList()), fill(10, isDefault = true, milk, bread))
        val gate = CompletableDeferred<Unit>()
        repo.gate = gate
        val desk = ItemCheckWriter(repo, scheduler, analytics, NoLog, clock = { NOW })

        launch { writer.setChecked(1, null, milk.id, checked = true, source = "inbox_tab") }
        launch { desk.setChecked(1, 10, bread.id, checked = true, source = "desk") }
        runCurrent()
        gate.complete(Unit)
        testScheduler.advanceUntilIdle()

        assertEquals(listOf(true, true), repo.fills.getValue(10).items.map { it.checked })
        assertEquals(listOf("50", "100"), analytics.events.mapNotNull { it.second[AnalyticsParams.PROGRESS] })
    }

    @Test
    fun missingItem_throws_soTheCallerTellsTheUser() = runTest {
        repo.seed(Checklist(id = 1, name = "L", items = emptyList()), fill(10, isDefault = true))

        assertFailsWith<IllegalStateException> { writer.setChecked(1, 10, "nope", checked = true, source = "desk") }
    }

    // ── fakes ────────────────────────────────────────────────────────────────

    private fun fill(id: Long, isDefault: Boolean, vararg items: ChecklistFillItem) =
        ChecklistFill(id = id, checklistId = 1, name = "f", isDefault = isDefault, items = items.toList())

    private object NoLog : AppLogger {
        override fun debug(tag: String, message: String) = Unit
        override fun info(tag: String, message: String) = Unit
        override fun warning(tag: String, message: String) = Unit
        override fun error(tag: String, message: String, throwable: Throwable?) = Unit
    }

    private class Analytics : AnalyticsTracker {
        val events = mutableListOf<Pair<String, Map<String, Any>>>()
        override fun setUserId(userId: String) = Unit
        override fun setUserProperties(properties: Map<String, Any>) = Unit
        override fun screenView(name: String) = Unit
        override fun event(name: String, params: Map<String, Any>) { events += name to params }
    }

    private class Scheduler : ChecklistReminderScheduler {
        val cancelled = mutableListOf<String>()
        val scheduled = mutableListOf<String>()
        override fun scheduleReminder(checklistId: Long, triggerAtMillis: Long) = Unit
        override fun cancelReminder(checklistId: Long) = Unit
        override suspend fun rescheduleAllActiveReminders() = Unit
        override fun scheduleRepeat(checklistId: Long, triggerAtMillis: Long) = Unit
        override fun cancelRepeat(checklistId: Long) = Unit
        override suspend fun rescheduleAllActiveRepeats() = Unit
        override fun scheduleItemReminder(checklistId: Long, fillId: Long, itemId: String, triggerAtMillis: Long) { scheduled += "reminder:$checklistId/$fillId/$itemId@$triggerAtMillis" }
        override fun cancelItemReminder(checklistId: Long, fillId: Long, itemId: String) { cancelled += "reminder:$checklistId/$fillId/$itemId" }
        override fun scheduleItemRepeat(checklistId: Long, fillId: Long, itemId: String, triggerAtMillis: Long) { scheduled += "repeat:$checklistId/$fillId/$itemId@$triggerAtMillis" }
        override fun cancelItemRepeat(checklistId: Long, fillId: Long, itemId: String) { cancelled += "repeat:$checklistId/$fillId/$itemId" }
    }

    private class Repo : ChecklistRepository {
        var checklist: Checklist? = null
        val fills = mutableMapOf<Long, ChecklistFill>()
        var writes = 0

        /** Every write waits for it. */
        var gate: CompletableDeferred<Unit>? = null

        fun seed(c: Checklist, f: ChecklistFill) {
            checklist = c
            fills[f.id] = f
        }

        override val checklists: Flow<List<Checklist>> = flowOf(emptyList())
        override suspend fun addChecklist(checklist: Checklist): Long = 0L
        override suspend fun updateChecklist(checklist: Checklist) {}
        override suspend fun updateChecklistTemplate(checklist: Checklist) { this.checklist = checklist }
        override suspend fun deleteChecklist(checklist: Checklist) {}
        override suspend fun getChecklistById(id: Long): Checklist? = checklist?.takeIf { it.id == id }
        override fun observeChecklistById(id: Long): Flow<Checklist?> = flowOf(checklist)
        override suspend fun reorderChecklists(orderedIds: List<Long>) {}
        override suspend fun setSeparateCompleted(checklistId: Long, value: Boolean) {}
        override suspend fun setAutoDeleteCompleted(checklistId: Long, value: Boolean) {}
        override suspend fun setFoldersEnabled(checklistId: Long, value: Boolean) {}
        override suspend fun setReminder(checklistId: Long, reminderAt: Long?) {}
        override suspend fun countActiveReminders(): Int = 0
        override suspend fun getActiveReminders(): List<ChecklistReminderInfo> = emptyList()
        override suspend fun getDefaultFillOneShot(checklistId: Long): ChecklistFill? = fills.values.firstOrNull { it.isDefault }
        override suspend fun getAllItemRemindersForRescheduling(): List<ItemReminderInfo> = emptyList()
        override suspend fun setRepeatSchedule(checklistId: Long, rule: ReminderRepeatRule, timeOfDayMinutes: Int, firstTriggerAt: Long) {}
        override suspend fun advanceRepeatSchedule(checklistId: Long, nextAt: Long?, newCount: Int) {}
        override suspend fun clearRepeatSchedule(checklistId: Long) {}
        override suspend fun resetDefaultFillChecks(checklistId: Long) {}
        override suspend fun countActiveRepeatSchedules(): Int = 0
        override suspend fun getActiveRepeatSchedules(): List<ChecklistRepeatInfo> = emptyList()
        override suspend fun getPastDueRepeatSchedules(nowMillis: Long): List<ChecklistRepeatInfo> = emptyList()
        override suspend fun getTotalAdditionalFillCount(): Int = 0
        override suspend fun getWeeklyChecklistCount(): Int = 0
        override val weeklyChecklistCount: Flow<Int> = flowOf(0)
        override fun getFillsByChecklistId(checklistId: Long): Flow<List<ChecklistFill>> = flowOf(fills.values.toList())
        override fun getDefaultFillByChecklistId(checklistId: Long): Flow<ChecklistFill?> = flowOf(fills.values.firstOrNull { it.isDefault })
        override fun getAdditionalFillsByChecklistId(checklistId: Long): Flow<List<ChecklistFill>> = flowOf(emptyList())
        override suspend fun getFillById(id: Long): ChecklistFill? = fills[id]
        override suspend fun getFillCountByChecklistId(checklistId: Long): Int = fills.size
        override suspend fun addFill(fill: ChecklistFill): Long = 0L
        override suspend fun updateFill(fill: ChecklistFill) { gate?.await(); writes++; fills[fill.id] = fill }
        override suspend fun deleteFill(fill: ChecklistFill) {}
        override suspend fun reorderItems(fill: ChecklistFill, checklist: Checklist) {}
        override fun observeRemindersInRange(fromMs: Long, toMs: Long): Flow<List<TodayReminderInfo>> = flowOf(emptyList())
        override suspend fun getRemindersInRange(fromMs: Long, toMs: Long): List<TodayReminderInfo> = emptyList()
        override suspend fun togglePriority(fillId: Long, itemId: String): Result<Unit> = Result.success(Unit)
        override suspend fun addAttachment(fillId: Long, itemId: String, attachment: Attachment) = Unit
        override suspend fun removeAttachment(fillId: Long, itemId: String, attachmentId: String) = Unit
    }

    private companion object {
        const val NOW = 1_700_000_000_000L
    }
}

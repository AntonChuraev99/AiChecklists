package com.antonchuraev.homesearchchecklist.feature.home.presentation.question

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.antonchuraev.homesearchchecklist.core.common.api.ReminderTarget
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.core.datastore.api.MorningSummaryRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder.ReminderCoordinator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.RecordingAnalytics
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NoOpAppLogger
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.FakeChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.NoOpScheduler
import com.antonchuraev.homesearchchecklist.feature.home.presentation.notifications.NotificationsBannerSession
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.CaptureQuestionSurface.Desk
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.CaptureQuestionSurface.List as OnList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

private fun on(day: Int, time: String) = Instant.parse("2026-12-${day}T$time:00Z").toEpochMilliseconds()

/** "Send your plan at 8:00?" on Home: who is asked, once, and never next to another question (SPEC, section 8). */
@OptIn(ExperimentalCoroutinesApi::class)
class MorningPlanQuestionTest {

    private var due = listOf(task("a", on(26, "09:00")), task("b", on(26, "23:30")))
    private var allowed = true
    private var supported = true
    private var changedAt = 0L
    private var writeFails = false
    private var writeGate: CompletableDeferred<Unit>? = null
    private val planTime = MutableStateFlow<Int?>(null)
    private val chosen = MutableStateFlow(480)
    private val otherTab = MutableStateFlow(false)
    private val analytics = RecordingAnalytics()
    private val store = AppDatastore(MemoryStore(), Dispatchers.Unconfined)
    private val messages = mutableListOf<CaptureQuestionMessage>()

    private val summary = object : MorningSummaryRepository {
        override val isSupported get() = supported
        override val timeMinutes: Flow<Int?> = planTime
        override val chosenTimeMinutes: Flow<Int> = chosen
        override suspend fun setTimeMinutes(minutes: Int?) {
            writeGate?.await()
            if (writeFails) error("disk is full")
            planTime.value = minutes
        }
        override suspend fun changedAtMillis() = changedAt
    }

    private val undated = ChecklistFillItem(text = "Call Mum", checked = false)

    private val repository = object : ChecklistRepository by FakeChecklistRepository(MutableStateFlow(emptyList<Checklist>())) {
        override fun observeRemindersInRange(fromMs: Long, toMs: Long): Flow<List<TodayReminderInfo>> =
            MutableStateFlow(due).map { all -> all.filter { it.reminderAt in fromMs..toMs } }
        override fun getDefaultFillByChecklistId(checklistId: Long): Flow<ChecklistFill?> =
            MutableStateFlow(ChecklistFill(id = 10, checklistId = 1, name = "", items = listOf(undated), isDefault = true))
        override suspend fun countActiveReminders() = 0
        override suspend fun countActiveRepeatSchedules() = 0
    }

    private fun task(id: String, at: Long, done: Boolean = false) = TodayReminderInfo.ItemLevel(
        checklistId = 1, checklistName = "", fillId = 10, itemId = id, itemText = id, reminderAt = at, isRecurring = false, isDone = done,
    )

    private fun TestScope.holder(): CaptureQuestionHolder {
        val now = { Instant.fromEpochMilliseconds(on(25, "14:00")) }
        return CaptureQuestionHolder(
            repository = repository,
            coordinator = ReminderCoordinator(repository, NoOpScheduler(), now) { TimeZone.UTC },
            datastore = store,
            supported = true,
            limits = { null },
            session = NotificationsBannerSession { 0L },
            analytics = analytics,
            logger = NoOpAppLogger,
            scope = backgroundScope,
            otherTab = otherTab,
            now = now,
            zone = { TimeZone.UTC },
            plan = MorningPlanOffer(summary, repository, store, { allowed }, now) { TimeZone.UTC },
        ).also { holder -> backgroundScope.launch { holder.messages.collect { messages += it } } }
    }

    private fun test(body: suspend TestScope.() -> Unit) = runTest(UnconfinedTestDispatcher()) { body() }
    private val CaptureQuestionHolder.morning get() = state.value.morning
    private fun TestScope.asked() = holder().apply { onHomeSettled(); assertNotNull(morning); onMorningShown(OnList) }
    private fun answers() = analytics.events.filter { it.first == "question_answered" }.map { it.second }
    private suspend fun declined() = MorningPlanOffer.declined(store).first()

    @Test
    fun `yes turns the plan on at the time on the button and says so`() {
        for (time in listOf(480, 570)) test {
            store.saveInt(MorningPlanOffer.PREF_PLAN_QUESTION, 0)
            planTime.value = null
            chosen.value = time
            val holder = asked()
            assertEquals(time, holder.morning?.minutes)
            holder.onMorningAnswer(MorningAnswer.Yes, OnList)

            assertEquals(time, planTime.value)
            assertFalse(holder.state.value.busy)
            assertEquals(CaptureQuestionMessage.PlanOn(time), messages.last())
            assertEquals(mapOf<String, Any>("kind" to "morning", "surface" to "list", "answer" to "yes"), answers().last())
        }
    }

    @Test
    fun `asked once, whatever became of it, a restart included`() = test {
        val holder = asked()
        holder.onMorningShown(Desk)
        assertEquals(
            listOf(mapOf<String, Any>("kind" to "morning", "surface" to "list")),
            analytics.events.filter { it.first == "question_shown" }.map { it.second },
        )
        otherTab.value = true
        assertNull(holder.morning, "another tab ends it")
        holder.onHomeSettled()
        assertNull(holder.morning)
        val restarted = holder()
        restarted.onHomeSettled()
        assertNull(restarted.morning)
        assertFalse(declined(), "left without an answer is not a no")
    }

    @Test
    fun `no need is remembered as a refusal`() = test {
        val holder = asked()
        holder.onMorningAnswer(MorningAnswer.NoNeed, OnList)
        assertFalse(holder.state.value.busy)
        assertNull(planTime.value)
        assertTrue(declined())
        assertEquals<Any?>("no_need", answers().single()["answer"])
    }

    @Test
    fun `nobody is asked when it makes no sense`() {
        val cases = mapOf<String, () -> Unit>(
            "one task tomorrow" to { due = due.take(1) },
            "the second one is done" to { due = listOf(due[0], task("b", on(26, "10:00"), done = true)) },
            "the second one is today, the third the day after" to { due = listOf(due[0], task("b", on(25, "20:00")), task("c", on(27, "00:00"))) },
            "the plan is on" to { planTime.value = 420 },
            "it was on once" to { changedAt = 5L },
            "no notifications" to { allowed = false },
            "nothing can deliver it" to { supported = false },
        )
        for ((case, arrange) in cases) {
            test { assertNotNull(holder().apply { onHomeSettled() }.morning, "the fixture asks") }
            arrange()
            test { assertNull(holder().apply { onHomeSettled() }.morning, case) }
            reset()
        }
    }

    private fun reset() {
        due = listOf(task("a", on(26, "09:00")), task("b", on(26, "23:30")))
        planTime.value = null
        changedAt = 0L
        allowed = true
        supported = true
    }

    @Test
    fun `asked in onboarding, Home stays silent`() = test {
        holder().onPlanAsked(declined = true)
        assertTrue(declined())
        assertNull(holder().apply { onHomeSettled() }.morning)
        holder().onPlanAsked(declined = false)
        assertTrue(declined(), "a refusal stays")
    }

    @Test
    fun `the question about a task wins, before and after`() = test {
        val task = ReminderTarget.Item(1, 10, undated.id, undated.text)
        val holder = holder()
        holder.onTaskSaved(task, dueAt = null, repeats = false)
        holder.onHomeSettled()
        assertNotNull(holder.state.value.question)
        assertNull(holder.morning)

        holder.onAnswer(CaptureQuestionAnswer.NoNeed, OnList)
        holder.onHomeSettled()
        assertNotNull(holder.morning, "not shown before, so still to be asked")
        holder.onTaskSaved(task, dueAt = on(26, "09:00"), repeats = false)
        assertNull(holder.morning)
        assertNotNull(holder.state.value.saved)
    }

    @Test
    fun `typing the next task takes it away`() = test {
        val holder = asked()
        holder.onTyping()
        assertNull(holder.morning)
        assertFalse(declined())
    }

    @Test
    fun `other time turns it on at that time, closing the dialog keeps the question`() = test {
        val holder = asked()
        holder.onMorningAnswer(MorningAnswer.OtherTime, OnList)
        assertEquals(true, holder.morning?.picking)
        holder.onMorningPickerClosed(OnList)
        assertEquals(MorningQuestionUi(480), holder.morning)

        holder.onMorningAnswer(MorningAnswer.OtherTime, OnList)
        holder.onMorningPicked(405, OnList)
        assertEquals(405, planTime.value)
        assertEquals(listOf<Any?>("picker_closed", "other_time"), answers().map { it["answer"] })
    }

    @Test
    fun `a failed write says so and leaves the card with the chosen time`() = test {
        val holder = asked()
        writeFails = true
        holder.onMorningAnswer(MorningAnswer.OtherTime, OnList)
        holder.onMorningPicked(405, OnList)
        assertEquals(MorningQuestionUi(405), holder.morning)
        assertEquals(CaptureQuestionMessage.PlanFailed, messages.last())
        writeFails = false
        holder.onMorningAnswer(MorningAnswer.Yes, OnList)
        assertEquals(405, planTime.value)
    }

    @Test
    fun `two quick taps answer once`() = test {
        val holder = asked()
        writeGate = CompletableDeferred()
        holder.onMorningAnswer(MorningAnswer.Yes, OnList)
        holder.onMorningAnswer(MorningAnswer.NoNeed, OnList)
        writeGate!!.complete(Unit)
        assertEquals(480, planTime.value)
        assertEquals(1, answers().size)
        assertFalse(declined())
    }

    @Test
    fun `turned on elsewhere, the question goes`() = test {
        val holder = asked()
        planTime.value = 420
        assertNull(holder.morning)
        assertEquals(emptyList(), answers())
    }

    private class MemoryStore : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
        override val data: Flow<Preferences> = state
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            transform(state.value).also { state.value = it }
    }
}

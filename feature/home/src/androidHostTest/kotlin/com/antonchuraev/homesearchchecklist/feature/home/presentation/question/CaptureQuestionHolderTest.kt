package com.antonchuraev.homesearchchecklist.feature.home.presentation.question

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.antonchuraev.homesearchchecklist.core.common.api.AnsweredTask
import com.antonchuraev.homesearchchecklist.core.common.api.ReminderTarget
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder.ReminderCoordinator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.RecordingAnalytics
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NoOpAppLogger
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NotificationPermissionAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NotificationPermissionResult
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.FakeChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.NoOpScheduler
import com.antonchuraev.homesearchchecklist.feature.home.presentation.notifications.NotificationsBannerSession
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.CaptureQuestionAnswer.First
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.CaptureQuestionAnswer.NoNeed
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.CaptureQuestionAnswer.OtherTime
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.CaptureQuestionAnswer.Second
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.CaptureQuestionSurface.Dock
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.UserLimits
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
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

private fun at(time: String, day: Int = 25) = Instant.parse("2026-12-${day}T$time:00Z").toEpochMilliseconds()

/** "When should I remind you?": when it is asked, what an answer writes, when it stays silent (SPEC, section 4). */
@OptIn(ExperimentalCoroutinesApi::class)
class CaptureQuestionHolderTest {

    private val stored = MutableStateFlow(
        ChecklistFill(id = 10, checklistId = 1, name = "", items = listOf("Call Mum", "Buy milk").map { ChecklistFillItem(it, checked = false) }, isDefault = true),
    )
    private val mum = target("Call Mum")
    private val milk = target("Buy milk")
    private val alarms = mutableMapOf<String, Long>()
    private var writeGate: CompletableDeferred<Unit>? = null
    private var alarmFails = false
    private var alarmFailsAt: Long? = null
    private var writeFails = false
    private var active = 0

    private val analytics = RecordingAnalytics()
    private val store = AppDatastore(MemoryStore(), Dispatchers.Unconfined)
    private val session = NotificationsBannerSession { 0L }
    private val otherTab = MutableStateFlow(false)
    private var start = at("14:00")
    private val messages = mutableListOf<CaptureQuestionMessage>()
    private var exactAsks = 0
    private var exactGate: CompletableDeferred<Unit>? = null

    private fun target(text: String) = ReminderTarget.Item(1, 10, stored.value.items.first { it.text == text }.id, text)

    private val repository = object : ChecklistRepository by FakeChecklistRepository(MutableStateFlow(emptyList<Checklist>())) {
        override suspend fun getFillById(id: Long): ChecklistFill? = stored.value.takeIf { it.id == id }
        override fun getDefaultFillByChecklistId(checklistId: Long): Flow<ChecklistFill?> = stored
        override suspend fun updateFill(fill: ChecklistFill) {
            writeGate?.await()
            if (writeFails) error("disk is full")
            stored.value = fill
        }
        override suspend fun countActiveReminders(): Int = active
        override suspend fun countActiveRepeatSchedules(): Int = 0
    }
    private val scheduler = object : ChecklistReminderScheduler by NoOpScheduler() {
        override fun scheduleItemReminder(checklistId: Long, fillId: Long, itemId: String, triggerAtMillis: Long) {
            if (alarmFails || triggerAtMillis == alarmFailsAt) error("too many alarms")
            alarms[itemId] = triggerAtMillis
        }
        override fun cancelItemReminder(checklistId: Long, fillId: Long, itemId: String) {
            alarms -= itemId
        }
    }

    private fun TestScope.holder(supported: Boolean = true, limits: suspend () -> UserLimits? = { limits(3) }): CaptureQuestionHolder {
        val now = { Instant.fromEpochMilliseconds(start) + testScheduler.currentTime.milliseconds }
        return CaptureQuestionHolder(
            repository = repository,
            coordinator = ReminderCoordinator(repository, scheduler, now) { TimeZone.UTC },
            datastore = store,
            supported = supported,
            limits = limits,
            session = session,
            analytics = analytics,
            logger = NoOpAppLogger,
            scope = backgroundScope,
            otherTab = otherTab,
            now = now,
            zone = { TimeZone.UTC },
            exactAlarm = {
                exactAsks++
                exactGate?.await()
            },
        ).also { holder -> backgroundScope.launch { holder.messages.collect { messages += it } } }
    }

    private fun limits(reminders: Int, premium: Boolean = false) = UserLimits(
        maxChecklists = 5,
        maxFillsPerChecklist = 5,
        currentChecklistCount = 0,
        isPremium = premium,
        maxRecurringReminders = reminders,
    )

    private fun test(body: suspend TestScope.() -> Unit) = runTest(UnconfinedTestDispatcher()) { body() }

    private fun CaptureQuestionHolder.ask(task: ReminderTarget.Item = mum) = onTaskSaved(task, dueAt = null, repeats = false)
    private val CaptureQuestionHolder.question get() = state.value.question
    private fun CaptureQuestionHolder.see() = onShown(assertNotNull(question).id, Dock)
    private fun row(task: ReminderTarget.Item) = stored.value.items.first { it.id == task.itemId }
    private fun events(name: String) = analytics.events.filter { it.first == name }.map { it.second }
    private suspend fun declines() = store.observeInt(CaptureQuestionHolder.PREF_DECLINES, 0).first()

    // ── An answer ─────────────────────────────────────────────────────────────

    @Test
    fun `a tap writes the time, arms one alarm and asks Android only then`() = test {
        val holder = holder()
        holder.ask()
        holder.see()
        assertNull(holder.state.value.saved, "nothing to ask Android about yet")

        holder.onAnswer(First, Dock)

        assertEquals(at("19:00"), row(mum).reminderAt)
        assertEquals(mapOf(mum.itemId to at("19:00")), alarms)
        assertNull(holder.question)
        val saved = assertNotNull(holder.state.value.saved)
        assertTrue(holder.needsPermission(saved.id, NotificationPermissionAction.SystemDialog, refusedBefore = false))
        assertFalse(
            holder.needsPermission(saved.id, NotificationPermissionAction.SystemDialog, refusedBefore = false),
            "a rotation does not open the dialog again",
        )
        holder.onPermissionResult(NotificationPermissionResult(granted = true, permanentlyDenied = false))

        assertEquals(
            CaptureQuestionMessage.Reminding(mum, at("19:00"), CaptureQuestionMessage.Action.Undo),
            messages.last(),
        )
        assertFalse(holder.state.value.busy)
        assertTrue(holder.takesGrantMessage())
        assertFalse(holder.takesGrantMessage(), "one grant, one message")
    }

    @Test
    fun `with permission there is no dialog, only the confirmation`() = test {
        val holder = holder()
        holder.ask()
        holder.onAnswer(Second, Dock)
        assertFalse(holder.needsPermission(holder.state.value.saved!!.id, NotificationPermissionAction.AlreadyEnabled, false))

        assertEquals(at("09:00", day = 26), assertIs<CaptureQuestionMessage.Reminding>(messages.last()).at)
        assertEquals(emptyList(), events("notification_permission_requested"))
    }

    @Test
    fun `refused now, before or for good, the time stays and nobody asks again`() {
        for (case in listOf("now", "before", "for good")) test {
            val holder = holder()
            holder.ask()
            holder.onAnswer(First, Dock)
            val id = holder.state.value.saved!!.id
            when (case) {
                "now" -> {
                    assertTrue(holder.needsPermission(id, NotificationPermissionAction.SystemDialog, refusedBefore = false))
                    holder.onPermissionResult(NotificationPermissionResult(granted = false, permanentlyDenied = false))
                    assertFalse(holder.takesGrantMessage())
                }
                "before" -> assertFalse(holder.needsPermission(id, NotificationPermissionAction.SystemDialog, refusedBefore = true))
                else -> assertFalse(holder.needsPermission(id, NotificationPermissionAction.Settings, refusedBefore = false))
            }
            assertEquals(CaptureQuestionMessage.WithoutNotification(at("19:00")), messages.last(), case)
            assertEquals(at("19:00"), row(mum).reminderAt, case)
            assertFalse(holder.state.value.busy, case)
            stored.value = stored.value.copy(items = stored.value.items.map { it.withReminderAt(null) })
        }
    }

    @Test
    fun `undo takes the time and the alarm away and asks again, even above the limit`() = test {
        val holder = holder()
        holder.ask()
        holder.onAnswer(First, Dock)
        active = 3
        holder.undo(mum)

        assertNull(row(mum).reminderAt)
        assertEquals(emptyMap(), alarms)
        assertEquals(mum, holder.question?.task)
        assertEquals(0, declines())
        assertEquals("capture_question", events("item_reminder_removed").single()["source"])
    }

    @Test
    fun `two quick taps answer once`() = test {
        val holder = holder()
        holder.ask()
        writeGate = CompletableDeferred()
        holder.onAnswer(First, Dock)
        assertEquals(true, holder.question?.saving)
        holder.onAnswer(Second, Dock)
        holder.onAnswer(NoNeed, Dock)
        holder.onTyping()
        writeGate!!.complete(Unit)

        assertEquals(at("19:00"), row(mum).reminderAt)
        assertEquals(listOf<Any?>("first"), events("question_answered").map { it["answer"] })
        assertEquals(0, declines())
    }

    @Test
    fun `an alarm that fails leaves no time on the task`() = test {
        val holder = holder()
        holder.ask()
        alarmFails = true
        holder.onAnswer(First, Dock)

        assertNull(row(mum).reminderAt)
        assertEquals(CaptureQuestionMessage.Failed, messages.last())
        assertFalse(holder.state.value.busy)
    }

    // ── Exact time ────────────────────────────────────────────────────────────

    @Test
    fun `exact time is asked about after the time is stored and notifications are allowed, before the confirmation`() = test {
        val holder = holder()
        exactGate = CompletableDeferred()
        holder.ask()
        holder.onAnswer(First, Dock)
        assertEquals(at("19:00"), row(mum).reminderAt)
        assertEquals(0, exactAsks, "notifications go first")
        holder.needsPermission(holder.state.value.saved!!.id, NotificationPermissionAction.SystemDialog, refusedBefore = false)
        holder.onPermissionResult(NotificationPermissionResult(granted = true, permanentlyDenied = false))

        assertEquals(1, exactAsks)
        assertFalse(messages.any { it is CaptureQuestionMessage.Reminding }, "one thing at a time")
        exactGate!!.complete(Unit)
        assertIs<CaptureQuestionMessage.Reminding>(messages.last())
    }

    @Test
    fun `without notifications there is nothing to be late`() = test {
        val holder = holder()
        holder.onTaskSaved(mum, dueAt = at("18:00"), repeats = false)
        holder.needsPermission(holder.state.value.saved!!.id, NotificationPermissionAction.SystemDialog, refusedBefore = false)
        holder.onPermissionResult(NotificationPermissionResult(granted = false, permanentlyDenied = false))
        assertEquals(0, exactAsks)
        assertIs<CaptureQuestionMessage.WithoutNotification>(messages.last())
    }

    // ── Answered in the onboarding ────────────────────────────────────────────

    private fun answered(dueAt: Long? = at("19:00"), notified: Boolean = true, refused: Boolean = false, planMinutes: Int? = null) =
        AnsweredTask(mum, dueAt, repeats = false, notified = notified, timeDeclined = dueAt == null, refused = refused, planMinutes = planMinutes)

    @Test
    fun `a task answered elsewhere is confirmed and not asked about`() = test {
        val holder = holder()
        holder.onTaskHeld(mum)
        holder.onTaskHeld(null)
        holder.onTaskAnswered(answered(planMinutes = 480))

        assertNull(holder.question)
        assertNull(holder.state.value.saved, "no Android dialog")
        assertEquals(0, exactAsks, "two system windows in a row are one too many")
        assertEquals(CaptureQuestionMessage.Reminding(mum, at("19:00"), CaptureQuestionMessage.Action.Change), messages.last())
    }

    @Test
    fun `what the message says follows the answers`() {
        listOf(
            answered(notified = false, refused = true) to CaptureQuestionMessage.WithoutNotification(at("19:00")),
            answered(dueAt = null, planMinutes = 435) to CaptureQuestionMessage.PlanOn(435),
            answered(dueAt = null, notified = false) to CaptureQuestionMessage.SavedWithoutReminder,
        ).forEach { (answer, message) ->
            test {
                holder().onTaskAnswered(answer)
                assertEquals(message, messages.last())
            }
        }
    }

    @Test
    fun `a no there counts as a no here`() = test {
        val holder = holder()
        holder.onTaskAnswered(answered(dueAt = null, notified = false))
        assertEquals(1, declines())
        holder.ask(milk)
        assertNull(holder.question, "not on the next task of the same visit")
    }

    @Test
    fun `the app killed in the onboarding asks about the task on Home, once`() = test {
        holder().onTaskHeld(mum)

        val next = holder()
        assertEquals(mum, next.question?.task)
        assertNull(holder().question, "asked once")
    }

    @Test
    fun `a held task that has its time by now is not asked about`() = test {
        holder().onTaskHeld(mum)
        giveMumATime()
        assertNull(holder().question)
    }

    private fun giveMumATime() {
        stored.value = stored.value.copy(items = stored.value.items.map { if (it.id == mum.itemId) it.withReminderAt(at("19:00")) else it })
    }

    @Test
    fun `the app killed after the time - the permission is asked for until it is settled`() = test {
        holder().onTaskHeld(mum)
        giveMumATime()
        holder()
        val holder = holder()
        val saved = assertNotNull(holder.state.value.saved, "killed once more before Home could ask")
        assertEquals(mum to at("19:00"), saved.task to saved.at)
        assertTrue(holder.needsPermission(saved.id, NotificationPermissionAction.SystemDialog, refusedBefore = false))
        holder.onPermissionResult(NotificationPermissionResult(granted = false, permanentlyDenied = false))

        assertNull(holder().state.value.saved, "settled")
    }

    @Test
    fun `a task handed over with its time is held until the permission is settled`() = test {
        val first = holder()
        first.onTaskHeld(mum)
        giveMumATime()
        first.onTaskSaved(mum, dueAt = at("19:00"), repeats = false)
        val holder = holder()
        holder.needsPermission(assertNotNull(holder.state.value.saved).id, NotificationPermissionAction.AlreadyEnabled, false)
        assertNull(holder().state.value.saved)
    }

    /** The screens of the onboarding come back after the death too: what they settle is not asked again. */
    @Test
    fun `an answer in the restored onboarding takes the request back`() = test {
        holder().onTaskHeld(mum)
        giveMumATime()
        val holder = holder()
        holder.onTaskAnswered(answered(notified = false, refused = true))
        assertNull(holder.state.value.saved)
        assertNull(holder().state.value.saved)
    }

    // ── Another tab ───────────────────────────────────────────────────────────

    @Test
    fun `a tab opened before the dialog delays the request, it does not lose it`() = test {
        val holder = holder()
        holder.ask()
        holder.onAnswer(First, Dock)
        otherTab.value = true
        val saved = assertNotNull(holder.state.value.saved, "the time is stored, Android has not been asked")
        otherTab.value = false

        assertTrue(holder.needsPermission(saved.id, NotificationPermissionAction.SystemDialog, refusedBefore = false))
        holder.onPermissionResult(NotificationPermissionResult(granted = true, permanentlyDenied = false))
        assertEquals(at("19:00"), assertIs<CaptureQuestionMessage.Reminding>(messages.last()).at)
    }

    @Test
    fun `back after the time has passed there is nothing to confirm`() = test {
        val holder = holder()
        holder.ask()
        holder.onAnswer(First, Dock)
        otherTab.value = true
        testScheduler.advanceTimeBy(5 * 3_600_000L + 1)
        otherTab.value = false

        val saved = assertNotNull(holder.state.value.saved)
        messages.clear()
        assertFalse(holder.needsPermission(saved.id, NotificationPermissionAction.SystemDialog, refusedBefore = false))
        assertNull(holder.state.value.saved)
        assertEquals(emptyList(), messages)
    }

    // ── Another time ──────────────────────────────────────────────────────────

    @Test
    fun `another time - past is not taken, closing the picker keeps the question`() = test {
        val holder = holder()
        holder.ask()
        holder.onAnswer(OtherTime, Dock)
        assertNotNull(holder.state.value.picker)
        assertFalse(holder.onPicked(at("13:59"), Dock))
        assertNotNull(holder.state.value.picker)

        holder.onPickerClosed(Dock)
        assertNull(holder.state.value.picker)
        assertEquals(mum, holder.question?.task)

        holder.onAnswer(OtherTime, Dock)
        assertTrue(holder.onPicked(at("20:15"), Dock))
        assertEquals(at("20:15"), row(mum).reminderAt)
        assertEquals(listOf<Any?>("picker_closed", "other_time"), events("question_answered").map { it["answer"] })
    }

    @Test
    fun `change moves the time and confirms it again`() = test {
        val holder = holder()
        holder.ask()
        holder.onAnswer(First, Dock)
        holder.needsPermission(holder.state.value.saved!!.id, NotificationPermissionAction.AlreadyEnabled, false)
        holder.change(mum)
        holder.onPicked(at("21:00"), Dock)

        assertEquals(mapOf(mum.itemId to at("21:00")), alarms)
        assertEquals(at("21:00"), holder.state.value.saved?.at)
        assertEquals(1, events("question_answered").size, "the question was answered once")
    }

    private fun CaptureQuestionHolder.confirmed(at: Long) {
        stored.value = stored.value.copy(items = stored.value.items.map { if (it.id == mum.itemId) it.withReminderAt(at) else it })
        alarms[mum.itemId] = at
        onTaskSaved(mum, dueAt = at, repeats = false)
        needsPermission(state.value.saved!!.id, NotificationPermissionAction.AlreadyEnabled, false)
    }

    private fun tickMum() {
        stored.value = stored.value.copy(items = stored.value.items.map { if (it.id == mum.itemId) it.withChecked(true, 1L) else it })
        alarms -= mum.itemId
    }

    /** The bar under a ticked task still promised "I'll remind you tomorrow at 09:00". */
    @Test
    fun `the confirmation goes when its task is done, not when another one is`() = test {
        val holder = holder()
        holder.confirmed(at("18:00"))
        val promise = assertIs<CaptureQuestionMessage.Reminding>(messages.last())

        stored.value = stored.value.copy(items = stored.value.items.map { if (it.id == milk.itemId) it.withChecked(true, 1L) else it })
        assertEquals(promise, messages.last())
        tickMum()

        assertEquals(listOf(promise, CaptureQuestionMessage.Clear), messages.takeLast(2))
    }

    @Test
    fun `the confirmation without a notification goes with the tick too`() = test {
        val holder = holder()
        stored.value = stored.value.copy(items = stored.value.items.map { if (it.id == mum.itemId) it.withReminderAt(at("18:00")) else it })
        holder.onTaskSaved(mum, dueAt = at("18:00"), repeats = false)
        holder.needsPermission(holder.state.value.saved!!.id, NotificationPermissionAction.SystemDialog, false)
        holder.onPermissionResult(NotificationPermissionResult(granted = false, permanentlyDenied = false))
        assertEquals(CaptureQuestionMessage.WithoutNotification(at("18:00")), messages.last())
        tickMum()

        assertEquals(CaptureQuestionMessage.Clear, messages.last())
    }

    @Test
    fun `change on a done task says it is done and opens no picker`() = test {
        val holder = holder()
        holder.confirmed(at("18:00"))
        tickMum()
        holder.change(mum)

        assertNull(holder.state.value.picker)
        assertEquals(CaptureQuestionMessage.AlreadyDone("Call Mum"), messages.last())
    }

    @Test
    fun `a task done under the open picker is not promised a reminder`() = test {
        val holder = holder()
        holder.confirmed(at("18:00"))
        holder.change(mum)
        tickMum()
        holder.onPicked(at("21:00"), Dock)

        assertNull(holder.state.value.saved)
        assertEquals(at("18:00"), row(mum).reminderAt)
        assertEquals(emptyMap(), alarms)
        assertEquals(CaptureQuestionMessage.AlreadyDone("Call Mum"), messages.last())
    }

    @Test
    fun `a change that fails keeps the time and the alarm there were`() {
        for (failure in listOf("alarm", "write")) test {
            val holder = holder()
            holder.confirmed(at("18:00"))
            holder.change(mum)
            if (failure == "alarm") alarmFailsAt = at("21:00") else writeFails = true
            holder.onPicked(at("21:00"), Dock)
            writeFails = false

            assertEquals(at("18:00"), row(mum).reminderAt, failure)
            assertEquals(mapOf(mum.itemId to at("18:00")), alarms, failure)
            assertEquals(CaptureQuestionMessage.Failed, messages.last(), failure)
            assertNull(holder.state.value.saved, failure)
        }
    }

    // ── A task that has its time ──────────────────────────────────────────────

    @Test
    fun `a task with its own time is not asked about, a repeat has no change`() = test {
        val holder = holder()
        holder.onTaskSaved(mum, dueAt = at("18:00"), repeats = false)
        assertNull(holder.question)
        holder.needsPermission(holder.state.value.saved!!.id, NotificationPermissionAction.AlreadyEnabled, false)
        assertEquals(CaptureQuestionMessage.Reminding(mum, at("18:00"), CaptureQuestionMessage.Action.Change), messages.last())

        holder.onTaskSaved(milk, dueAt = at("18:00"), repeats = true)
        holder.needsPermission(holder.state.value.saved!!.id, NotificationPermissionAction.AlreadyEnabled, false)
        assertEquals(CaptureQuestionMessage.Reminding(milk, at("18:00"), action = null), messages.last())
    }

    // ── The question goes ─────────────────────────────────────────────────────

    @Test
    fun `the next task takes the question over`() = test {
        val holder = holder()
        holder.ask()
        holder.ask(milk)
        assertEquals(milk, holder.question?.task)
        assertNull(row(mum).reminderAt)
    }

    @Test
    fun `a letter, another tab, or the task being done end it`() = test {
        val holder = holder()
        holder.ask()
        holder.onTyping()
        assertNull(holder.question)

        holder.ask()
        otherTab.value = true
        assertNull(holder.question)
        otherTab.value = false
        assertNull(holder.question, "it does not wait for a return")

        holder.ask()
        stored.value = stored.value.copy(items = stored.value.items.map { if (it.id == mum.itemId) it.withChecked(true, 1L) else it })
        assertNull(holder.question)
        assertEquals(0, declines())
    }

    @Test
    fun `one refusal is quiet until the next start, two for good`() = test {
        holder().run {
            ask()
            onAnswer(NoNeed, Dock)
            assertNull(question)
            ask(milk)
            assertNull(question, "quiet for this run")
        }
        holder().run {
            ask()
            assertNotNull(question, "a new start asks once more")
            onAnswer(NoNeed, Dock)
        }
        holder().run {
            ask()
            assertNull(question)
        }
    }

    @Test
    fun `three seen and unanswered are one refusal, an answer forgets them, an unseen one does not count`() = test {
        val holder = holder()
        repeat(5) {
            holder.ask()
            holder.onTyping()
        }
        assertNotNull(holder.also { it.ask() }.question, "nobody saw the five")

        repeat(2) {
            holder.ask()
            holder.see()
            holder.onTyping()
        }
        holder.ask()
        holder.onAnswer(First, Dock)
        repeat(3) {
            holder.ask(milk)
            assertNotNull(holder.question, "try $it").let { q -> holder.onShown(q.id, Dock) }
            holder.onTyping()
        }
        holder.ask(milk)
        assertNull(holder.question)
        assertEquals(1, declines())
    }

    // ── It is not asked ───────────────────────────────────────────────────────

    @Test
    fun `no free reminder left means no question, whatever the limit is`() {
        for (limit in listOf(1, 3)) test {
            val holder = holder { limits(limit) }
            active = limit
            holder.ask()
            assertNull(holder.question, "limit $limit")
            active = limit - 1
            holder.ask()
            assertNotNull(holder.question, "limit $limit")
        }
        test {
            active = 100
            assertNotNull(holder { limits(3, premium = true) }.also { it.ask() }.question)
        }
    }

    @Test
    fun `limits that do not load do not hold the question for long`() = test {
        val holder = holder { CompletableDeferred<UserLimits?>().await() }
        holder.ask()
        assertNull(holder.question)
        testScheduler.advanceTimeBy(1_100)
        assertNotNull(holder.question)
    }

    @Test
    fun `a platform without notifications hears nothing`() = test {
        val holder = holder(supported = false)
        holder.ask()
        holder.onTaskSaved(mum, dueAt = at("18:00"), repeats = false)
        assertFalse(holder.state.value.busy)
    }

    // ── Time passes ───────────────────────────────────────────────────────────

    @Test
    fun `a question left on screen renames its tiles, and a tap never saves the past`() = test {
        start = at("18:29")
        val holder = holder()
        holder.ask()
        assertEquals(ReminderChoiceDay.Today, holder.question?.first?.day)
        testScheduler.advanceTimeBy(61_000)
        assertEquals(ReminderChoiceDay.InOneHour, holder.question?.first?.day)

        testScheduler.advanceTimeBy(30 * 60_000)
        holder.onAnswer(First, Dock)
        assertTrue(assertNotNull(row(mum).reminderAt) > start + testScheduler.currentTime)
    }

    // ── Events ────────────────────────────────────────────────────────────────

    @Test
    fun `shown once per question, and the task's words go nowhere`() = test {
        val holder = holder()
        holder.ask()
        val id = holder.question!!.id
        holder.onShown(id, Dock)
        holder.onShown(id, CaptureQuestionSurface.List)
        holder.onAnswer(First, CaptureQuestionSurface.List)

        assertEquals(listOf(mapOf<String, Any>("kind" to "when", "surface" to "dock")), events("question_shown"))
        assertEquals(
            listOf(mapOf<String, Any>("kind" to "when", "surface" to "list", "answer" to "first")),
            events("question_answered"),
        )
        assertFalse(analytics.events.any { (_, params) -> params.values.any { "Mum" in it.toString() } })
    }

    private class MemoryStore : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
        override val data: Flow<Preferences> = state.map { it }
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            transform(state.value).also { state.value = it }
    }
}

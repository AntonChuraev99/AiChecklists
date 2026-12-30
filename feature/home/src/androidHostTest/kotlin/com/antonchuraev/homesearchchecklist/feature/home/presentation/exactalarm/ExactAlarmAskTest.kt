package com.antonchuraev.homesearchchecklist.feature.home.presentation.exactalarm

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder.ReminderCoordinator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NoOpAppLogger
import com.antonchuraev.homesearchchecklist.feature.home.presentation.exactalarm.ExactAlarmAsk.Phase
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.FakeChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.NoOpScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** "Turn on precise reminders": once for the whole app, after notifications, never on the first launch. */
@OptIn(ExperimentalCoroutinesApi::class)
class ExactAlarmAskTest {

    private var exact = false
    private var notifications = true
    private var settingsOpen = true
    private var rearmed = 0
    private var settings = 0
    private val store = AppDatastore(MemoryStore(), Dispatchers.Unconfined)

    private val scheduler = object : ChecklistReminderScheduler by NoOpScheduler() {
        override fun canScheduleExactAlarms() = exact
        override fun areNotificationsEnabled() = notifications
        override fun openExactAlarmSettings() {
            if (!settingsOpen) error("no such screen")
            settings++
        }
        override suspend fun rescheduleAllActiveReminders() {
            rearmed++
        }
    }

    private fun TestScope.ask(firstLaunch: Boolean = false) = ExactAlarmAsk(
        scheduler = scheduler,
        coordinator = ReminderCoordinator(FakeChecklistRepository(), scheduler),
        datastore = store,
        logger = NoOpAppLogger,
        scope = backgroundScope,
        firstLaunch = { firstLaunch },
    )

    private fun TestScope.saved(ask: ExactAlarmAsk): Job = backgroundScope.launch { ask.afterReminderSaved() }
    private fun test(body: suspend TestScope.() -> Unit) = runTest(UnconfinedTestDispatcher()) { body() }

    @Test
    fun `it is shown once, a no holds everywhere and after a restart`() = test {
        val ask = ask()
        val waiting = saved(ask)
        assertEquals(Phase.Shown, ask.phase.value)
        assertTrue(waiting.isActive, "the confirmation waits its turn")
        ask.skip()
        assertFalse(waiting.isActive)
        assertTrue(ask.mayBeLate.value)

        saved(ask)
        assertEquals(Phase.Idle, ask.phase.value)
        val restarted = ask()
        saved(restarted)
        assertEquals(Phase.Idle, restarted.phase.value)
        restarted.onResume()
        assertTrue(restarted.mayBeLate.value)
    }

    @Test
    fun `it is not due with exact alarms, without notifications, or on the first launch`() = test {
        exact = true
        ask().let { saved(it); assertEquals(Phase.Idle, it.phase.value, "Android 11 and below, or already granted") }
        exact = false
        notifications = false
        ask().let { saved(it); assertEquals(Phase.Idle, it.phase.value, "notifications first") }
        notifications = true
        ask(firstLaunch = true).let { saved(it); assertEquals(Phase.Idle, it.phase.value, "first launch") }
        ask().let { saved(it); assertEquals(Phase.Shown, it.phase.value, "none of these was an answer") }
    }

    @Test
    fun `granted in settings - alarms are set anew and the message goes before the task's own`() = test {
        val ask = ask()
        val waiting = saved(ask)
        ask.openSettings()
        assertEquals(1, settings)
        assertEquals(0, rearmed)
        exact = true
        ask.onResume()
        assertEquals(Phase.Granted, ask.phase.value)
        assertEquals(1, rearmed)
        assertTrue(waiting.isActive)
        ask.onResultShown()
        assertFalse(waiting.isActive)
        assertFalse(ask.mayBeLate.value)
    }

    @Test
    fun `back from settings without it, or no settings at all, ends the ask`() = test {
        for (opens in listOf(true, false)) {
            settingsOpen = opens
            store.saveBoolean(ExactAlarmAsk.PREF_ANSWERED, false)
            val ask = ask()
            saved(ask)
            ask.openSettings()
            ask.onResume()
            assertEquals(Phase.Denied, ask.phase.value, "opens $opens")
            ask.onResultShown()
            assertEquals(Phase.Idle, ask.phase.value)
            assertTrue(ask.mayBeLate.value)
            assertEquals(0, rearmed)
        }
    }

    private class MemoryStore : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
        override val data: Flow<Preferences> = state
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            transform(state.value).also { state.value = it }
    }
}

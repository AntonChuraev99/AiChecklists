package com.antonchuraev.homesearchchecklist.feature.home.presentation.exactalarm

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder.ReminderCoordinator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * "Turn on precise reminders": without the permission Android may ring up to an hour late. One per process, because
 * a time can be set on any screen and the person is asked ONCE: whatever the answer, it holds everywhere and for good.
 * Someone who said no sees a quiet line in the reminder sheet instead ([mayBeLate]).
 *
 * The callers come here after the reminder is stored, so no answer can lose it. Notifications go first: without them
 * there is nothing to be late.
 *
 * @param firstLaunch read once, when the app starts: the first run has enough questions of its own.
 */
class ExactAlarmAsk(
    private val scheduler: ChecklistReminderScheduler,
    private val coordinator: ReminderCoordinator,
    private val datastore: AppDatastore,
    private val logger: AppLogger,
    private val scope: CoroutineScope,
    firstLaunch: suspend () -> Boolean = { false },
) {
    enum class Phase { Idle, Shown, InSettings, Granted, Denied }

    private val _phase = MutableStateFlow(Phase.Idle)
    val phase: StateFlow<Phase> = _phase.asStateFlow()

    private val _mayBeLate = MutableStateFlow(false)

    /** The person has answered, and precise reminders are still off. */
    val mayBeLate: StateFlow<Boolean> = _mayBeLate.asStateFlow()

    private val firstLaunch = scope.async {
        guarded("first launch was not read", default = true) { firstLaunch() }
    }

    /** Shows the ask if it is due and returns when it is over, its message included; at once if it is not due. */
    suspend fun afterReminderSaved() {
        if (!isDue()) return
        _phase.compareAndSet(Phase.Idle, Phase.Shown)
        _phase.first { it == Phase.Idle }
    }

    fun openSettings() {
        remember()
        _phase.value = Phase.InSettings
        try {
            scheduler.openExactAlarmSettings()
        } catch (e: Exception) {
            logger.error(TAG, "the settings did not open: ${e.message}", e)
            _phase.value = Phase.Denied
        }
    }

    /** "Skip", a swipe or Back: all of them are a no. */
    fun skip() {
        if (_phase.value != Phase.Shown) return
        remember()
        _phase.value = Phase.Idle
    }

    fun onResume() {
        val exact = scheduler.canScheduleExactAlarms()
        if (_phase.value != Phase.InSettings) {
            scope.launch { refreshLate() }
            return
        }
        scope.launch {
            if (exact) guarded("alarms were not set anew", Unit) { coordinator.rearmAllActive() }
            refreshLate()
            _phase.value = if (exact) Phase.Granted else Phase.Denied
        }
    }

    fun onResultShown() {
        if (_phase.value == Phase.Granted || _phase.value == Phase.Denied) _phase.value = Phase.Idle
    }

    private suspend fun isDue(): Boolean = guarded("the ask was skipped", default = false) {
        !scheduler.canScheduleExactAlarms() && scheduler.areNotificationsEnabled() && !firstLaunch.await() && !answered()
    }

    private fun remember() {
        scope.launch {
            guarded("the answer was not stored", Unit) { datastore.saveBoolean(PREF_ANSWERED, true) }
            refreshLate()
        }
    }

    private suspend fun refreshLate() {
        _mayBeLate.value = guarded("the late line was not read", default = false) { !scheduler.canScheduleExactAlarms() && answered() }
    }

    private suspend fun answered(): Boolean = datastore.observeBoolean(PREF_ANSWERED, false).first()

    private suspend fun <T> guarded(what: String, default: T, block: suspend () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.error(TAG, "$what: ${e.message}", e)
        default
    }

    internal companion object {
        const val TAG = "ExactAlarmAsk"

        /** The key of the project screen's old "Don't show again": who ticked it is not asked again. */
        const val PREF_ANSWERED = "exact_alarm_dont_show"
    }
}

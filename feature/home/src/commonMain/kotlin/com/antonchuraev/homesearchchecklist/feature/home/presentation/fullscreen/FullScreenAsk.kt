package com.antonchuraev.homesearchchecklist.feature.home.presentation.fullscreen

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * "Allow full-screen reminders": from Android 14 a reminder set to full screen comes as an ordinary notification until
 * the person allows it in the system settings. One per process, because the switch is on several screens.
 *
 * Turning the switch on always asks, until "Don't show again" is ticked. Saving a time with the switch already on asks
 * only if nothing has asked since the app started: otherwise a "Skip" on the switch would be answered by the same
 * sheet on the next tap.
 */
class FullScreenAsk(
    private val scheduler: ChecklistReminderScheduler,
    private val datastore: AppDatastore,
    private val logger: AppLogger,
    private val scope: CoroutineScope,
) {
    private val _shown = MutableStateFlow(false)
    val shown: StateFlow<Boolean> = _shown.asStateFlow()

    private val _dontShowAgain = MutableStateFlow(false)
    val dontShowAgain: StateFlow<Boolean> = _dontShowAgain.asStateFlow()

    private var asked = false

    /** The switch was turned on. */
    suspend fun afterSwitchedOn() {
        if (!isDue()) return
        asked = true
        _dontShowAgain.value = false
        _shown.value = true
    }

    /** A time that rings is stored; [fullScreen] is the switch of that reminder. Without notifications it says nothing. */
    suspend fun afterReminderSaved(fullScreen: Boolean) {
        if (fullScreen && !asked && scheduler.areNotificationsEnabled()) afterSwitchedOn()
    }

    fun setDontShowAgain(checked: Boolean) {
        _dontShowAgain.value = checked
    }

    fun openSettings() {
        close()
        try {
            scheduler.openFullScreenIntentSettings()
        } catch (e: Exception) {
            logger.error(TAG, "the settings did not open: ${e.message}", e)
        }
    }

    /** "Skip", a swipe or Back. */
    fun skip() = close()

    private fun close() {
        if (_dontShowAgain.value) {
            scope.launch { guarded("the answer was not stored", Unit) { datastore.saveBoolean(PREF_DONT_SHOW, true) } }
        }
        _shown.value = false
    }

    private suspend fun isDue(): Boolean = guarded("the ask was skipped", default = false) {
        !scheduler.canUseFullScreenIntent() && !datastore.observeBoolean(PREF_DONT_SHOW, false).first()
    }

    private suspend fun <T> guarded(what: String, default: T, block: suspend () -> T): T = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.error(TAG, "$what: ${e.message}", e)
        default
    }

    internal companion object {
        const val TAG = "FullScreenAsk"

        /** The key the list screen used when it asked alone: who ticked "Don't show again" there is not asked again. */
        const val PREF_DONT_SHOW = "fsi_dont_show"
    }
}

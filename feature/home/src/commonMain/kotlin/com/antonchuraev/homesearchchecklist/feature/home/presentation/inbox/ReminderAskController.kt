package com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox

import androidx.compose.runtime.Immutable
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** "Not now" keeps the question away for this long. */
internal const val REMINDER_ASK_PAUSE_MILLIS: Long = 7L * 24 * 60 * 60 * 1000

/** After this many refusals the question is not asked again. */
internal const val REMINDER_ASK_MAX_DECLINES: Int = 2

/** Whether "Remind you at 20:00?" may be asked about a task due at [dueAt]. */
internal fun mayAskForReminder(
    supported: Boolean,
    enabled: Boolean,
    settingsRequired: Boolean,
    dueAt: Long,
    now: Long,
    declines: Int,
    lastDeclinedAt: Long,
): Boolean = supported &&
    !enabled &&
    // Only settings can turn notifications on now: the "Notifications are off" card answers that.
    !settingsRequired &&
    dueAt > now &&
    declines < REMINDER_ASK_MAX_DECLINES &&
    (declines == 0 || now - lastDeclinedAt >= REMINDER_ASK_PAUSE_MILLIS)

/** The question's task: its name and when it is due. */
@Immutable
data class ReminderAsk(val dueAt: Long, val title: String)

/** The day part of the question. */
internal sealed interface ReminderAskDay {
    data object Today : ReminderAskDay
    data object Tomorrow : ReminderAskDay
    data class On(val date: LocalDate) : ReminderAskDay
}

internal fun reminderAskDay(dueAt: Long, now: Long, zone: TimeZone = TimeZone.currentSystemDefault()): ReminderAskDay {
    val due = Instant.fromEpochMilliseconds(dueAt).toLocalDateTime(zone).date
    return when (Instant.fromEpochMilliseconds(now).toLocalDateTime(zone).date.daysUntil(due)) {
        0 -> ReminderAskDay.Today
        1 -> ReminderAskDay.Tomorrow
        else -> ReminderAskDay.On(due)
    }
}

/**
 * The card that asks to turn notifications on, about the task the user has just given a time to.
 * Nothing is asked before there is something to remind about.
 */
internal class ReminderAskController(
    private val scope: CoroutineScope,
    private val datastore: AppDatastore,
    private val clock: StateFlow<Long>,
    private val supported: Boolean,
    private val enabled: () -> Boolean,
    private val logger: AppLogger,
) {
    private val pending = MutableStateFlow<ReminderAsk?>(null)
    private var settingsRequired = false

    /** The task the question is about; null = no question. Goes away when its time passes. */
    val ask: Flow<ReminderAsk?> = combine(pending, clock) { ask, now -> ask?.takeIf { it.dueAt > now } }.distinctUntilChanged()

    val isOpen: Boolean get() = pending.value.let { it != null && it.dueAt > clock.value }

    /** A task with a time was added. The first unanswered question stays. */
    fun onTimedTaskAdded(title: String, dueAt: Long, now: Long) {
        if (isOpen) return
        scope.launch {
            guarded {
                val allowed = mayAskForReminder(
                    supported = supported,
                    enabled = enabled(),
                    settingsRequired = settingsRequired,
                    dueAt = dueAt,
                    now = now,
                    declines = datastore.observeInt(PREF_DECLINES, 0).first(),
                    lastDeclinedAt = datastore.observeLong(PREF_DECLINED_AT, 0L).first(),
                )
                if (allowed) pending.value = ReminderAsk(dueAt, title)
            }
        }
    }

    /** ON_RESUME: allowed in settings, or only settings can help now. Either way the question is void. */
    fun onStatusCheck(settingsRequired: Boolean) {
        this.settingsRequired = settingsRequired
        if (settingsRequired || enabled()) pending.value = null
    }

    fun onGranted() {
        pending.value = null
    }

    /** "Not now", or a refusal in the system dialog. */
    fun onDeclined(now: Long) {
        if (pending.value == null) return
        pending.value = null
        scope.launch {
            guarded {
                datastore.saveInt(PREF_DECLINES, datastore.observeInt(PREF_DECLINES, 0).first() + 1)
                datastore.saveLong(PREF_DECLINED_AT, now)
            }
        }
    }

    private suspend fun guarded(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, "reminder question state failed: ${e.message}", e)
        }
    }

    internal companion object {
        const val TAG = "ReminderAsk"
        const val PREF_DECLINES = "reminder_ask_declines"
        const val PREF_DECLINED_AT = "reminder_ask_declined_at"
    }
}

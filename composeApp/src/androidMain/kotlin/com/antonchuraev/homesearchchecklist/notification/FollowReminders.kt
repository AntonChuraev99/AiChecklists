package com.antonchuraev.homesearchchecklist.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistFillDao
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.computeNextOccurrence
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.repeatDueAt
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.sync.withLock
import org.koin.core.Koin

private const val TAG = "Reminders"

/** No row has this id: the query costs nothing, and Room still runs it again after every write to its table. */
private const val NO_ID = -1L

/** One alarm the tables ask for: of a list, or of a task or a folder of one of its fills. */
private data class ReminderAlarm(val checklistId: Long, val fillId: Long?, val itemId: String?, val repeat: Boolean)

/**
 * [start] sets the alarms of all reminders, once; from then on they follow the tables. Never returns.
 *
 * A sync writes dates, ticks and deletions straight into the tables and knows no alarms, so the callers cannot be relied
 * on, as in [takeDownGoneReminders]. Only what differs from the previous look is set or cancelled; where the caller has
 * done that itself, doing it again changes nothing. The first look is taken before [start]: a date that is moved while
 * [start] still works with the old one differs from it, and is set right afterwards.
 *
 * The done repeating tasks are opened here too, at the start, after every write (a sync may bring an old tick back) and
 * on each of [days]; [onReopened] is told, and must not take long: no alarm is set meanwhile.
 *
 * It lives as long as the process does. What a sync brings later is set by the next start.
 */
internal suspend fun followReminders(
    koin: Koin,
    days: Flow<Unit> = emptyFlow(),
    onReopened: suspend () -> Unit = {},
    start: suspend () -> Unit,
) {
    val checklists: ChecklistDao? = koin.getOrNull()
    val fills: ChecklistFillDao? = koin.getOrNull()
    if (checklists == null || fills == null) return start()
    var reopened = koin.reopenDoneRepeats()
    var known: Map<ReminderAlarm, Long>? = null
    koin.logged("reminders not read before the start") { known = dueDates(checklists, fills) }
    start()
    koin.logged("alarms do not follow the reminders any more") {
        merge(checklists.observeChecklistById(NO_ID), fills.observeFillsByChecklistId(NO_ID), days).conflate().collect {
            if (koin.reopenDoneRepeats()) reopened = true
            koin.logged("alarms not set after a change") {
                repeatsLock.withLock {
                    val due = dueDates(checklists, fills)
                    known?.let { koin.setWhatDiffers(it, due) }
                    known = due
                }
            }
            if (reopened) koin.logged("the opened tasks not shown") { onReopened() }
            reopened = false
        }
    }
}

/** Whenever "today" may have become another day: at midnight, and when the clock or the time zone is set. */
internal fun newDays(context: Context): Flow<Unit> = callbackFlow {
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            trySend(Unit)
        }
    }
    val filter = IntentFilter().apply {
        addAction(Intent.ACTION_DATE_CHANGED)
        addAction(Intent.ACTION_TIME_CHANGED)
        addAction(Intent.ACTION_TIMEZONE_CHANGED)
    }
    ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    awaitClose { context.unregisterReceiver(receiver) }
}

/**
 * Opens the done repeating tasks whose next day has come. Besides [followReminders], whoever is about to show the tasks in
 * a process that an alarm may have just started asks for it itself. A failure is logged and stops nothing.
 */
internal suspend fun Koin.reopenDoneRepeats(nowMillis: Long = System.currentTimeMillis()): Boolean {
    var reopened = false
    logged("done repeats not opened") { reopened = getOrNull<ChecklistRepository>()?.reopenDoneRepeats(nowMillis) == true }
    return reopened
}

/** Passed dates are among them: an inexact alarm may be late, and nothing else that changes may take it away. */
private suspend fun dueDates(checklists: ChecklistDao, fills: ChecklistFillDao): Map<ReminderAlarm, Long> = buildMap {
    val lists = checklists.getAllActive()
    for (list in lists) {
        list.reminderAt?.let { put(ReminderAlarm(list.id, null, null, repeat = false), it) }
        if (list.repeatRule != null) list.repeatNextAt?.let { put(ReminderAlarm(list.id, null, null, repeat = true), it) }
    }
    val listIds = lists.mapTo(HashSet()) { it.id }
    for (fill in fills.getAllLiveFills()) {
        if (fill.checklistId !in listIds) continue
        for (item in fill.items) {
            if (!item.alarmEnabled) continue
            if (!item.checked) item.reminderAt?.let { put(ReminderAlarm(fill.checklistId, fill.id, item.id, repeat = false), it) }
            item.repeatDueAt()?.let { put(ReminderAlarm(fill.checklistId, fill.id, item.id, repeat = true), it) }
        }
    }
}

private suspend fun Koin.setWhatDiffers(before: Map<ReminderAlarm, Long>, after: Map<ReminderAlarm, Long>) {
    val now = System.currentTimeMillis()
    val scheduler: ChecklistReminderScheduler = get()
    for (alarm in before.keys + after.keys) {
        val old = before[alarm]
        val new = after[alarm]
        if (old == new) continue
        logged("$alarm not set to $new") {
            when {
                new == null -> scheduler.cancel(alarm)
                new > now -> scheduler.set(alarm, new)
                !alarm.repeat -> scheduler.cancel(alarm)
                // Its alarm may still be waiting; the ring moves it on.
                old != null && old <= now -> Unit
                // From a device that sets no alarms and moves no repeats, such as the web. That occurrence has rung here
                // or is too late for it. The write brings us back here, with a date ahead.
                else -> get<ChecklistRepository>().movePassedRepeat(alarm, new, now)
            }
        }
    }
}

private suspend fun ChecklistRepository.movePassedRepeat(alarm: ReminderAlarm, passedAt: Long, nowMillis: Long) {
    if (alarm.fillId != null && alarm.itemId != null) {
        movePassedRepeat(alarm.checklistId, alarm.fillId, alarm.itemId, passedAt, nowMillis)
        return
    }
    val list = getChecklistById(alarm.checklistId) ?: return
    val rule = list.repeatRule ?: return
    if (list.repeatNextAt != passedAt) return
    val next = rule.computeNextOccurrence(currentTriggerMillis = passedAt, currentCount = list.repeatOccurrenceCount, nowMillis = nowMillis)
    if (next != null) advanceRepeatSchedule(list.id, next, list.repeatOccurrenceCount + 1) else clearFinishedRepeatSchedule(list.id)
}

private fun ChecklistReminderScheduler.set(alarm: ReminderAlarm, atMillis: Long) = when {
    alarm.fillId == null || alarm.itemId == null ->
        if (alarm.repeat) scheduleRepeat(alarm.checklistId, atMillis) else scheduleReminder(alarm.checklistId, atMillis)
    alarm.repeat -> scheduleItemRepeat(alarm.checklistId, alarm.fillId, alarm.itemId, atMillis)
    else -> scheduleItemReminder(alarm.checklistId, alarm.fillId, alarm.itemId, atMillis)
}

private fun ChecklistReminderScheduler.cancel(alarm: ReminderAlarm) = when {
    alarm.fillId == null || alarm.itemId == null ->
        if (alarm.repeat) cancelRepeat(alarm.checklistId) else cancelReminder(alarm.checklistId)
    alarm.repeat -> cancelItemRepeat(alarm.checklistId, alarm.fillId, alarm.itemId)
    else -> cancelItemReminder(alarm.checklistId, alarm.fillId, alarm.itemId)
}

private suspend fun Koin.logged(failure: String, block: suspend () -> Unit) {
    runCatching { block() }.onFailure { e ->
        if (e is CancellationException) throw e
        getOrNull<AppLogger>()?.error(TAG, "$failure: ${e.message}", e)
    }
}

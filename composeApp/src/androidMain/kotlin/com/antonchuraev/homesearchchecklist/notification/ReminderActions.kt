package com.antonchuraev.homesearchchecklist.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import com.antonchuraev.aichecklists.R
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.LanguageRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder.ReminderCoordinator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ItemReminderWriter
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemCheckOutcome
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemCheckWriter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.TimeZone
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.koin.core.context.GlobalContext
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Instant

/**
 * The buttons of a reminder: in its notification and on [FullScreenReminderActivity]. Works in a process that the tap
 * has started, and opens no activity, which Android does not allow from here.
 */
class ReminderActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val target = ReminderTarget.from(intent.extras) ?: return
        val stamp = intent.getLongExtra(ReminderNotifications.EXTRA_STAMP, 0L)
        val action = ReminderAction.entries.find { actionOf(it) == intent.action }
        val undo = intent.getStringExtra(EXTRA_UNDO)
        val pendingResult = goAsync()
        val finished = AtomicBoolean()
        // As soon as the answer is there: until then the system keeps the next tap's broadcast, the "Undo", back.
        val finish = { if (finished.compareAndSet(false, true)) pendingResult.finish() }
        scope.launch {
            runCatching {
                val actions = GlobalContext.get().get<ReminderActions>()
                if (action != null) actions.on(action, target, stamp, undo, finish) else actions.close(target, stamp)
            }.onFailure { e ->
                Log.e(TAG, "reminder button failed", e)
                GlobalContext.getOrNull()?.getOrNull<AppLogger>()?.error(TAG, "reminder button failed: ${e.message}", e)
            }
            finish()
        }
    }

    companion object {
        private const val TAG = "ReminderActionReceiver"
        private const val PREFIX = "com.antonchuraev.aichecklists.reminder."
        private const val ACTION_CLOSE = PREFIX + "CLOSE"
        private const val EXTRA_UNDO = "reminder_undo"

        /** The taps being worked on; internal so that a test can wait for them. */
        internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        private fun actionOf(action: ReminderAction) = PREFIX + action.wire.uppercase(java.util.Locale.ROOT)

        internal fun intent(context: Context, target: ReminderTarget, action: ReminderAction, stamp: Long, undo: String?): Intent =
            base(context, target, stamp).setAction(actionOf(action)).apply { if (undo != null) putExtra(EXTRA_UNDO, undo) }

        internal fun closeIntent(context: Context, target: ReminderTarget, stamp: Long): Intent =
            base(context, target, stamp).setAction(ACTION_CLOSE)

        private fun base(context: Context, target: ReminderTarget, stamp: Long): Intent =
            Intent(context, ReminderActionReceiver::class.java)
                .setData(target.toUri())
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                .putExtras(target.writeTo(Bundle()))
                .putExtra(ReminderNotifications.EXTRA_STAMP, stamp)
    }
}

/**
 * Does what a button of a reminder says and answers in the notification's place. A tap always gets an answer: what was
 * done, with a way back, or that it has failed.
 *
 * The tick is [ItemCheckWriter]'s and the dates are [ItemReminderWriter]'s and [ReminderCoordinator]'s, alarms
 * included. Their events, like the own one, go out of session: no Activity is open here, and a plain event would start
 * a session nobody had.
 *
 * @param refreshWidgets draws the launcher's widgets anew: nothing else does in a process that the tap has started.
 * @param sync sends the change to the cloud: only the open app does that by itself.
 * @param rearm sets all alarms anew, after a write that may have failed between an alarm and its row.
 */
internal class ReminderActions(
    context: Context,
    private val repository: ChecklistRepository,
    scheduler: ChecklistReminderScheduler,
    languages: LanguageRepository?,
    private val analytics: AnalyticsTracker,
    private val logger: AppLogger,
    private val refreshWidgets: suspend () -> Unit,
    private val sync: suspend () -> Unit,
    private val rearm: suspend () -> Unit,
    private val clock: () -> Instant = { kotlin.time.Clock.System.now() },
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {
    private val quietAnalytics = InBackground()
    private val notifications = ReminderNotifications(context, repository, languages) { clock().toEpochMilliseconds() }
    private val checks = ItemCheckWriter(repository, scheduler, quietAnalytics, logger) { clock().toEpochMilliseconds() }
    private val coordinator = ReminderCoordinator(repository, scheduler, now = clock, timeZone = zone)
    private val dates = ItemReminderWriter(coordinator, quietAnalytics)

    private val inTurn = Mutex()

    /** Of the notifications that have had their tap; what is not in the shade any more cannot tell. */
    private val handled = HashSet<Long>()

    /** One after the other: an older upload that ends last would leave the cloud behind the phone. */
    private val syncInTurn = Mutex()

    /**
     * @param stamp of the notification whose button was tapped.
     * @param answered called when the change is stored and the user sees the answer; the rest may take longer.
     */
    suspend fun on(action: ReminderAction, target: ReminderTarget, stamp: Long, undo: String?, answered: () -> Unit = {}) {
        val changed = inTurn.withLock {
            val shown = notifications.shownStamp(target)
            if (!handled.add(stamp) || (shown != null && shown != stamp)) {
                logger.debug(TAG, "second tap ignored: ${action.wire}")
                return
            }
            AnsweredReminders.begin(target.notificationId)
            answering(action, target, undo)
        }
        answered()
        if (!changed) return
        part("widgets not refreshed after ${action.wire}") { refreshWidgets() }
        // What is not sent in time stays marked for the next sync.
        part("not synced after ${action.wire}") {
            withTimeoutOrNull(SYNC_MILLIS) { syncInTurn.withLock { sync() } } ?: logger.warning(TAG, "sync after ${action.wire} not finished in time")
        }
    }

    /** The 15 seconds of an answer are over, on a system that does not count them itself. */
    fun close(target: ReminderTarget, stamp: Long) {
        if (notifications.shownStamp(target) == stamp) notifications.cancel(target)
    }

    /** @return whether something was written. */
    private suspend fun answering(action: ReminderAction, target: ReminderTarget, undo: String?): Boolean {
        val result = runCatching {
            when (action) {
                ReminderAction.Done -> done(target)
                ReminderAction.InAnHour, ReminderAction.Tomorrow -> move(target, action)
                ReminderAction.PutBack -> putBack(target, undo?.let { json.decodeFromString(Undo.serializer(), it) })
                ReminderAction.Undo -> moveBack(target, json.decodeFromString(Undo.serializer(), checkNotNull(undo)))
            }
        }
        val kind = result.getOrElse { e ->
            if (e is CancellationException) throw e
            logger.error(TAG, "reminder button '${action.wire}' failed: ${e.message}", e)
            notifications.failure(target, action.failure)
            part("alarms not set anew") { rearm() }
            return false
        }
        if (kind == null) {
            // Done, deleted or moved elsewhere since it rang: there is nothing to answer.
            notifications.cancel(target)
            return false
        }
        quietAnalytics.event(
            AnalyticsEvents.Reminder.ACTION,
            mapOf(AnalyticsParams.ACTION to action.wire, AnalyticsEvents.Reminder.PARAM_TARGET to kind.wire),
        )
        return true
    }

    private suspend fun done(target: ReminderTarget): ReminderKind? {
        var record: Undo? = null
        val found = repeatsLock.withLock {
            val found = find(target) ?: return null
            val item = found.item ?: return null
            if (found.list.autoDeleteCompleted && found.fill?.isDefault == true) record = found.removal(item)
            val outcome = checks.setChecked(target.checklistId, target.fillId, item.id, checked = true, source = SOURCE)
            if (outcome == ItemCheckOutcome.Unchanged) return null
            found
        }
        val context = notifications.localized()
        notifications.answer(
            target = target,
            title = context.getString(R.string.reminder_done, found.title(context)),
            text = null,
            undoAction = ReminderAction.PutBack,
            undo = record?.let { json.encodeToString(Undo.serializer(), it) },
        )
        return found.kind
    }

    private suspend fun move(target: ReminderTarget, action: ReminderAction): ReminderKind? {
        val now = clock()
        val to = action.movesTo(now, zone())
        val at = to.toEpochMilliseconds()
        var previous: Long? = null
        val found = repeatsLock.withLock {
            val found = find(target) ?: return null
            previous = if (found.item != null) found.item.reminderAt else found.list.reminderAt
            // Moved since it rang, here or on another device: that date is the later wish.
            if (previous?.let { dueIsAhead(it, now.toEpochMilliseconds()) } == true) return null
            if (found.item != null && found.fill != null) {
                dates.moveDate(target.checklistId, found.fill, found.item.id, at, SOURCE)
            } else {
                coordinator.setChecklistReminder(target.checklistId, at)
            }
            found
        }
        val context = notifications.localized()
        notifications.answer(
            target = target,
            title = found.title(context),
            text = movedText(context, to, now, zone()),
            undoAction = ReminderAction.Undo,
            undo = json.encodeToString(Undo.serializer(), Undo(previous = previous, movedTo = at)),
        )
        return found.kind
    }

    private suspend fun putBack(target: ReminderTarget, removed: Undo?): ReminderKind? {
        repeatsLock.withLock {
            if (removed?.item != null) {
                restore(target, removed, removed.item)
            } else {
                if (repository.getChecklistById(target.checklistId) == null) return null
                val fill = target.fillId?.let { repository.getFillById(it) }?.takeUnless { it.isDeleted } ?: return null
                if (fill.items.none { it.id == target.itemId }) return null
                checks.setChecked(target.checklistId, target.fillId, target.itemId!!, checked = false, source = SOURCE)
            }
        }
        val kind = find(target)?.kind ?: return null
        notifications.show(target, again = true)
        return kind
    }

    private suspend fun moveBack(target: ReminderTarget, undo: Undo): ReminderKind? {
        val found = repeatsLock.withLock {
            val found = find(target) ?: return null
            val current = if (found.item != null) found.item.reminderAt else found.list.reminderAt
            if (current != undo.movedTo) return null
            if (found.item != null && found.fill != null) {
                coordinator.moveItemDate(target.checklistId, found.fill, found.item.id, undo.previous)
            } else {
                // A list's date is cleared when it rings, so there is none to bring back.
                coordinator.removeChecklistReminder(target.checklistId)
            }
            found
        }
        notifications.show(target, again = true)
        return found.kind
    }

    // ─── What the tables hold ───

    /** @property item null for the reminder of a whole list. */
    private class Found(val list: Checklist, val fill: ChecklistFill?, val item: ChecklistFillItem?) {
        val kind = reminderKindOf(list, item)

        fun title(context: Context) =
            if (item != null) taskReminderContent(context, list, item, 0L).title else listReminderContent(context, list, fill, 0L).title

        fun removal(item: ChecklistFillItem): Undo {
            // As ItemCheckWriter finds it.
            val row = list.items.firstOrNull { it.id == item.templateItemId }
                ?: list.items.firstOrNull { item.templateItemId == null && !it.isFolder && it.text == item.text }
            return Undo(
                item = item,
                itemIndex = fill?.items?.indexOf(item) ?: 0,
                templateItem = row,
                templateIndex = list.items.indexOf(row),
            )
        }
    }

    /** null when what [target] names is done or deleted. */
    private suspend fun find(target: ReminderTarget): Found? {
        val list = repository.getChecklistById(target.checklistId) ?: return null
        if (target.fillId == null) return Found(list, fill = null, item = null)
        val fill = repository.getFillById(target.fillId)?.takeUnless { it.isDeleted } ?: return null
        val item = fill.items.find { it.id == target.itemId }?.takeUnless { it.checked } ?: return null
        return Found(list, fill, item)
    }

    /** Brings back a task that its list removes when it is done: to its place in both rows, and with its alarms. */
    private suspend fun restore(target: ReminderTarget, removed: Undo, item: ChecklistFillItem) {
        val list = repository.getChecklistById(target.checklistId) ?: return
        val fill = target.fillId?.let { repository.getFillById(it) }?.takeUnless { it.isDeleted } ?: return
        val row = removed.templateItem
        if (row != null && list.items.none { it.id == row.id }) {
            repository.updateChecklistTemplate(list.copy(items = list.items.withInserted(removed.templateIndex, row)))
        }
        if (fill.items.none { it.id == item.id }) {
            repository.updateFill(fill.copy(items = fill.items.withInserted(removed.itemIndex, item)))
        }
        val now = clock().toEpochMilliseconds()
        if (item.alarmEnabled) {
            coordinator.armItem(
                checklistId = target.checklistId,
                fillId = fill.id,
                itemId = item.id,
                reminderAt = item.reminderAt?.takeIf { it > now },
                repeatAt = item.repeatNextAt?.takeIf { item.repeatRule != null && it > now },
            )
        }
    }

    private fun <T> List<T>.withInserted(index: Int, element: T): List<T> =
        toMutableList().apply { add(index.coerceIn(0, size), element) }

    /** A part of the work that must not spoil the rest when it fails. */
    private suspend fun part(failure: String, work: suspend () -> Unit) {
        runCatching { work() }.onFailure { e ->
            if (e is CancellationException) throw e
            logger.error(TAG, "$failure: ${e.message}", e)
        }
    }

    private val ReminderAction.failure: Int
        get() = when (this) {
            ReminderAction.Done -> R.string.reminder_done_failed
            ReminderAction.InAnHour, ReminderAction.Tomorrow -> R.string.reminder_snooze_failed
            ReminderAction.PutBack -> R.string.reminder_put_back_failed
            ReminderAction.Undo -> R.string.reminder_undo_failed
        }

    /**
     * Everything reported here goes out of session. A report that fails says nothing about the write before it,
     * so it must not turn the answer into "Couldn't mark the task".
     */
    private inner class InBackground : AnalyticsTracker by analytics {
        override fun event(name: String, params: Map<String, Any>) = eventOutOfSession(name, params)

        override fun eventOutOfSession(name: String, params: Map<String, Any>) {
            runCatching { analytics.eventOutOfSession(name, params) }
                .onFailure { e -> logger.error(TAG, "$name not reported: ${e.message}", e) }
        }
    }

    /** What the way back needs: the date before the move, or the rows of a task that was removed when done. */
    @Serializable
    private data class Undo(
        val previous: Long? = null,
        val movedTo: Long? = null,
        val item: ChecklistFillItem? = null,
        val itemIndex: Int = 0,
        val templateItem: ChecklistItem? = null,
        val templateIndex: Int = 0,
    )

    private companion object {
        const val TAG = "ReminderActions"
        const val SOURCE = AnalyticsEvents.Reminder.SOURCE_NOTIFICATION

        /** The process may be frozen some 10 seconds after its broadcast is over. */
        const val SYNC_MILLIS = 8_000L

        val json = Json { ignoreUnknownKeys = true }
    }
}

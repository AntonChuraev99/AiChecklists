package com.antonchuraev.homesearchchecklist.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.antonchuraev.aichecklists.R
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.ReminderChannel
import com.antonchuraev.homesearchchecklist.core.datastore.api.ReminderDeliveryPrefsRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.afterOneShotFired
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.afterRepeatPassed
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.computeNextOccurrence
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.reopenedIfDue
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.repeatDueAt
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.shouldNotifyOneShot
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.widget.desk.DeskWidgetAlarm
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import org.koin.core.Koin
import org.koin.core.context.GlobalContext

/**
 * Pure decision for whether a per-item reminder should escalate to a full-screen (alarm-style)
 * notification. Extracted as a top-level function so it can be unit-tested off-device: it is
 * true only when the item opted in AND the OS currently permits full-screen intents.
 *
 * @param fullScreenFlag the item's `reminderFullScreen` opt-in.
 * @param permitted `NotificationManager.canUseFullScreenIntent()` on API 34+, always true below.
 */
internal fun shouldUseFullScreenIntent(fullScreenFlag: Boolean, permitted: Boolean): Boolean =
    fullScreenFlag && permitted

/**
 * Pure decision for whether a fired reminder posts anything on this phone (heads-up notification
 * and, through its full-screen intent, [FullScreenReminderActivity]). Only [ReminderChannel.Telegram]
 * suppresses it — the server delivers that reminder as a Telegram message instead. A null channel
 * (repository not in the graph, unknown wire value) means [ReminderChannel.Push], so the phone never
 * goes quiet by accident. Bookkeeping (clear, advance, re-arm, reset checks) is NOT gated by this.
 */
internal fun shouldPostReminderNotification(channel: ReminderChannel?): Boolean =
    channel != ReminderChannel.Telegram

/** Whether the fill row [item] mirrors a folder of this checklist rather than a task. */
internal fun Checklist?.hasFolderRow(item: ChecklistFillItem): Boolean =
    this?.items?.any { it.isFolder && it.id == item.templateItemId } == true

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val checklistId = intent.getLongExtra(EXTRA_CHECKLIST_ID, -1L)
        if (checklistId == -1L) return

        when (intent.action) {
            ACTION_REMINDER_FIRE -> handleOneShot(context, checklistId)
            ACTION_REPEAT_FIRE -> handleRepeat(context, checklistId)
            ACTION_ITEM_REMINDER_FIRE -> {
                val fillId = intent.getLongExtra(EXTRA_FILL_ID, -1L)
                val itemId = intent.getStringExtra(EXTRA_ITEM_ID) ?: return
                if (fillId == -1L) return
                handleItemOneShot(context, checklistId, fillId, itemId)
            }
            ACTION_ITEM_REPEAT_FIRE -> {
                val fillId = intent.getLongExtra(EXTRA_FILL_ID, -1L)
                val itemId = intent.getStringExtra(EXTRA_ITEM_ID) ?: return
                if (fillId == -1L) return
                handleItemRepeat(context, checklistId, fillId, itemId)
            }
        }
    }

    private fun handleOneShot(context: Context, checklistId: Long) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val koin = GlobalContext.getOrNull() ?: return@launch
                val repository: ChecklistRepository = koin.get()

                // The non-local returns below leave the lock as well.
                repeatsLock.withLock {
                    val checklist = repository.getChecklistById(checklistId) ?: return@launch
                    // Removed on another device: the sync that brought this could not cancel the alarm.
                    val dueAt = checklist.reminderAt ?: return@launch
                    if (dueIsAhead(dueAt, System.currentTimeMillis())) {
                        koin.get<ChecklistReminderScheduler>().scheduleReminder(checklistId, dueAt)
                        koin.logRingIgnored("list $checklistId", dueAt)
                        return@launch
                    }
                    // One-shot: clear reminderAt after firing. Local-only clear — background bookkeeping
                    // must not mark the row dirty over a newer cloud edit.
                    repository.clearFiredReminder(checklistId)
                }

                if (koin.shouldPostReminder("checklist one-shot", checklistId)) {
                    koin.show(context, repository, ReminderTarget(checklistId))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Error processing one-shot reminder", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun handleRepeat(context: Context, checklistId: Long) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val koin = GlobalContext.getOrNull() ?: return@launch
                val repository: ChecklistRepository = koin.get()
                val analytics: AnalyticsTracker? = koin.getOrNull()

                // The non-local returns below leave the lock as well.
                repeatsLock.withLock {
                    val checklist = repository.getChecklistById(checklistId) ?: return@launch
                    val defaultFill = repository.getDefaultFillOneShot(checklistId)
                    val repeatRule = checklist.repeatRule ?: return@launch

                    val now = System.currentTimeMillis()
                    val dueAt = checklist.repeatNextAt
                    if (dueAt != null && dueIsAhead(dueAt, now)) {
                        koin.get<ChecklistReminderScheduler>().scheduleRepeat(checklistId, dueAt)
                        koin.logRingIgnored("list $checklistId", dueAt)
                        return@launch
                    }
                    val nextOccurrence = repeatRule.computeNextOccurrence(
                        currentTriggerMillis = checklist.repeatNextAt ?: now,
                        currentCount = checklist.repeatOccurrenceCount,
                        nowMillis = now
                    )

                    if (nextOccurrence != null) {
                        val newCount = checklist.repeatOccurrenceCount + 1
                        repository.advanceRepeatSchedule(
                            checklistId = checklistId,
                            nextAt = nextOccurrence,
                            newCount = newCount
                        )
                        val scheduler: ChecklistReminderScheduler = koin.get()
                        scheduler.scheduleRepeat(checklistId, nextOccurrence)

                        // Out-of-session, like every emit in this receiver: an AlarmManager broadcast
                        // wakes the process with no Activity, so a plain event() would mint an empty
                        // session. Recurring reminders are the app's highest-frequency background wake,
                        // which makes this the single largest phantom-session source.
                        analytics?.eventOutOfSession(AnalyticsEvents.Reminder.RECURRING_FIRED, mapOf(
                            "checklist_id" to checklistId.toString(),
                            "occurrence_count" to newCount.toString(),
                            "next_at" to nextOccurrence.toString()
                        ))

                        // Auto-reset checkboxes if enabled
                        if (repeatRule.resetChecks) {
                            repository.resetDefaultFillChecks(checklistId)
                            analytics?.eventOutOfSession(AnalyticsEvents.Reminder.RECURRING_CHECKS_RESET, mapOf(
                                "checklist_id" to checklistId.toString(),
                                "items_count" to (defaultFill?.items?.size ?: 0).toString()
                            ))
                        }
                    } else {
                        // End condition reached — stop repeating
                        repository.clearFinishedRepeatSchedule(checklistId)
                        analytics?.eventOutOfSession(AnalyticsEvents.Reminder.RECURRING_ENDED, mapOf(
                            "checklist_id" to checklistId.toString(),
                            "end_reason" to repeatRule.endCondition::class.simpleName.orEmpty(),
                            "total_occurrences" to checklist.repeatOccurrenceCount.toString()
                        ))
                    }
                }

                if (koin.shouldPostReminder("checklist repeat", checklistId)) {
                    koin.show(context, repository, ReminderTarget(checklistId))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Error processing repeat reminder", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun handleItemOneShot(context: Context, checklistId: Long, fillId: Long, itemId: String) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val koin = GlobalContext.getOrNull() ?: return@launch
                val repository: ChecklistRepository = koin.get()

                repeatsLock.withLock {
                    // Gone: its tasks ring no more.
                    val checklist = repository.getChecklistById(checklistId) ?: return@launch
                    val now = System.currentTimeMillis()
                    var rung: ChecklistFillItem? = null
                    // The task keeps its date, so there is usually nothing to write (it cannot re-fire:
                    // rescheduling skips past times). Only a folder's reminder is cleared, local-only:
                    // updateFill would mark the parent PENDING_UPLOAD, and the next sync would push this
                    // stale fill over a newer cloud edit (e.g. "Done" tapped in Telegram).
                    val stored = repository.updateItemLocalOnlyFromAlarm(fillId, itemId) { item ->
                        // Guard: no notification if the item is completed, or its reminder was removed or moved
                        if (item.shouldNotifyOneShot() && item.reminderAt?.let { dueIsAhead(it, now) } != true) {
                            rung = item
                            item.afterOneShotFired(isFolder = checklist.hasFolderRow(item))
                        } else {
                            item
                        }
                    } ?: return@launch
                    val item = rung
                    if (item == null) {
                        val dueAt = stored.reminderAt
                        if (!stored.checked && dueAt != null) {
                            if (stored.alarmEnabled) koin.get<ChecklistReminderScheduler>().scheduleItemReminder(checklistId, fillId, itemId, dueAt)
                            koin.logRingIgnored("item $itemId", dueAt)
                        }
                        return@launch
                    }
                }

                if (koin.shouldPostReminder("item one-shot", checklistId)) {
                    koin.show(context, repository, ReminderTarget(checklistId, fillId, itemId))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Error processing item one-shot reminder", e)
            } finally {
                // After the notification, which must not wait for it, and also when that has failed.
                DeskWidgetAlarm.reminderFired(context)
                pendingResult.finish()
            }
        }
    }

    private fun handleItemRepeat(context: Context, checklistId: Long, fillId: Long, itemId: String) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val koin = GlobalContext.getOrNull() ?: return@launch
                val repository: ChecklistRepository = koin.get()
                val scheduler: ChecklistReminderScheduler = koin.get()

                repeatsLock.withLock {
                    // Gone: its tasks ring no more.
                    val checklist = repository.getChecklistById(checklistId) ?: return@launch
                    val now = System.currentTimeMillis()
                    var rung: ChecklistFillItem? = null
                    // Local-only write — see handleItemOneShot.
                    val stored = repository.updateItemLocalOnlyFromAlarm(fillId, itemId) { saved ->
                        // Done on an earlier day: the alarm may be the first to notice that this is the next one.
                        val item = saved.reopenedIfDue(now)
                        // Guard: no notification if the item is completed, or its repeat was removed or moved
                        if (item.checked || item.repeatRule == null || item.repeatNextAt?.let { dueIsAhead(it, now) } == true) {
                            item
                        } else {
                            rung = item
                            // Next occurrence, or a plain dated task when the series ended.
                            item.afterRepeatPassed(nowMillis = now, isFolder = checklist.hasFolderRow(item))
                        }
                    } ?: return@launch
                    val nextOccurrence = stored.repeatDueAt()
                    if (rung == null) {
                        if (nextOccurrence != null) {
                            if (stored.alarmEnabled) scheduler.scheduleItemRepeat(checklistId, fillId, itemId, nextOccurrence)
                            koin.logRingIgnored("item $itemId", nextOccurrence)
                        }
                        return@launch
                    }

                    // Reschedule next occurrence if schedule continues
                    if (nextOccurrence != null) {
                        scheduler.scheduleItemRepeat(checklistId, fillId, itemId, nextOccurrence)
                    }
                }

                if (koin.shouldPostReminder("item repeat", checklistId)) {
                    koin.show(context, repository, ReminderTarget(checklistId, fillId, itemId))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Error processing item repeat reminder", e)
            } finally {
                // After the notification, which must not wait for it, and also when that has failed.
                DeskWidgetAlarm.reminderFired(context)
                pendingResult.finish()
            }
        }
    }

    /**
     * Reads the delivery channel (one DataStore read, never throws) and decides via
     * [shouldPostReminderNotification]. Called once per fire, AFTER the bookkeeping, so the clear /
     * advance / re-arm never depend on it. A suppressed post is logged, never silent.
     */
    private suspend fun Koin.shouldPostReminder(kind: String, checklistId: Long): Boolean {
        val channel = getOrNull<ReminderDeliveryPrefsRepository>()?.getReminderChannel()
        val post = shouldPostReminderNotification(channel)
        if (!post) {
            val message = "$kind reminder for checklist $checklistId delivered via Telegram — " +
                "local notification suppressed (bookkeeping done)"
            getOrNull<AppLogger>()?.info(LOG_TAG_REMINDERS, message) ?: Log.i(LOG_TAG_REMINDERS, message)
        }
        return post
    }

    private fun Koin.logRingIgnored(what: String, dueAtMillis: Long) {
        getOrNull<AppLogger>()?.info(LOG_TAG_REMINDERS, "not due yet, ring ignored (handled already or moved by a sync): $what, due at $dueAtMillis")
    }

    /**
     * Shows the reminder as its rows are now, after the bookkeeping. A tick or a deletion written before the notification
     * was up is looked for once more: [takeDownGoneReminders] has looked too early for it, and may not look again.
     */
    private suspend fun Koin.show(context: Context, repository: ChecklistRepository, target: ReminderTarget) {
        val notifications = ReminderNotifications(context, repository, getOrNull())
        notifications.show(target)
        if (notifications.contentOf(target) == null && target.notificationId !in AnsweredReminders) notifications.cancel(target)
    }

    companion object {
        private const val TAG = "ReminderReceiver"
        private const val LOG_TAG_REMINDERS = "Reminders"
        const val ACTION_REMINDER_FIRE = "com.antonchuraev.aichecklists.ACTION_REMINDER_FIRE"
        const val ACTION_REPEAT_FIRE = "com.antonchuraev.aichecklists.ACTION_REPEAT_FIRE"
        const val ACTION_ITEM_REMINDER_FIRE = "com.antonchuraev.aichecklists.ACTION_ITEM_REMINDER_FIRE"
        const val ACTION_ITEM_REPEAT_FIRE = "com.antonchuraev.aichecklists.ACTION_ITEM_REPEAT_FIRE"
        const val EXTRA_CHECKLIST_ID = "checklist_id"
        const val EXTRA_FILL_ID = "fill_id"
        const val EXTRA_ITEM_ID = "item_id"
        const val ACTION_OPEN_CHECKLIST = "com.antonchuraev.aichecklists.action.OPEN_CHECKLIST"
        const val EXTRA_NAVIGATE_CHECKLIST_ID = "navigate_to_checklist"

        /**
         * Reminders (functional) channel id. Widened to `internal` so the FCM layer
         * ([com.antonchuraev.homesearchchecklist.push.PushNotificationChannels.channelIdFor]) can
         * route data pushes with `channel="reminders"` into this same high-importance channel —
         * a single source of truth instead of duplicating the literal. Channel creation stays here.
         */
        internal const val CHANNEL_ID = "checklist_reminders"

        fun createNotificationChannel(context: Context) {
            // NotificationChannel exists only on API 26+ (minSdk is 24). Referencing it on
            // API 24/25 throws NoClassDefFoundError — pre-O devices post notifications with no
            // channel, so there is simply nothing to create.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.reminder_notification_channel),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.reminder_notification_channel_desc)
                enableLights(true)
                enableVibration(true)
            }
            context.getSystemService(NotificationManager::class.java)
                .createNotificationChannel(channel)
        }
    }
}

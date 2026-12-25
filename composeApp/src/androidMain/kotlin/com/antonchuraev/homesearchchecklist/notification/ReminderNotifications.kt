package com.antonchuraev.homesearchchecklist.notification

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.core.app.NotificationCompat
import androidx.core.app.TaskStackBuilder
import com.antonchuraev.aichecklists.R
import com.antonchuraev.homesearchchecklist.MainActivity
import com.antonchuraev.homesearchchecklist.core.datastore.api.LanguageRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.widget.inLanguage
import kotlinx.coroutines.flow.first
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** The task, folder or, without [fillId] and [itemId], the list a reminder is about. */
internal data class ReminderTarget(val checklistId: Long, val fillId: Long? = null, val itemId: String? = null) {

    /** One place in the shade for the reminder and for the answers to its buttons. */
    val notificationId: Int
        get() = if (fillId != null && itemId != null) {
            ReminderScheduler.itemReminderRequestCode(fillId, itemId)
        } else {
            ReminderScheduler.reminderRequestCode(checklistId)
        }

    fun writeTo(extras: Bundle) = extras.apply {
        putLong(ReminderReceiver.EXTRA_CHECKLIST_ID, checklistId)
        if (fillId != null) putLong(ReminderReceiver.EXTRA_FILL_ID, fillId)
        if (itemId != null) putString(ReminderReceiver.EXTRA_ITEM_ID, itemId)
    }

    /**
     * Part of a button's intent, because extras play no part in telling two PendingIntents apart: two tasks whose
     * [notificationId] (a hash) is the same must not get each other's buttons.
     */
    fun toUri(): Uri = Uri.Builder().scheme("gisti-reminder").authority(checklistId.toString())
        .apply { if (fillId != null) appendPath(fillId.toString()) }
        .apply { if (itemId != null) appendPath(itemId) }
        .build()

    companion object {
        fun from(extras: Bundle?): ReminderTarget? {
            if (extras == null || !extras.containsKey(ReminderReceiver.EXTRA_CHECKLIST_ID)) return null
            val itemId = extras.getString(ReminderReceiver.EXTRA_ITEM_ID)
            return ReminderTarget(
                checklistId = extras.getLong(ReminderReceiver.EXTRA_CHECKLIST_ID),
                fillId = if (itemId != null) extras.getLong(ReminderReceiver.EXTRA_FILL_ID) else null,
                itemId = itemId,
            )
        }
    }
}

/**
 * The reminders whose place in the shade a button has taken over. The write of the tick wakes [takeDownGoneReminders],
 * which would find the notification of a done task and take away the answer that has just replaced it.
 */
internal object AnsweredReminders {
    private val ids: MutableSet<Int> = ConcurrentHashMap.newKeySet()

    fun begin(notificationId: Int) {
        ids += notificationId
    }

    /** The reminder itself is shown (again), or nothing is. */
    fun end(notificationId: Int) {
        ids -= notificationId
    }

    operator fun contains(notificationId: Int) = notificationId in ids
}

/** Posts the reminders and the answers to their buttons. */
internal class ReminderNotifications(
    context: Context,
    private val repository: ChecklistRepository,
    private val languages: LanguageRepository?,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val appContext = context.applicationContext
    private val manager = appContext.getSystemService(NotificationManager::class.java)

    suspend fun localized(): Context =
        languages?.let { appContext.inLanguage(it.language.first()) } ?: appContext

    /** What the reminder of [target] says now; null when it is done or deleted. */
    suspend fun contentOf(target: ReminderTarget): ReminderContent? {
        val checklist = repository.getChecklistById(target.checklistId) ?: return null
        if (target.fillId == null) {
            return listReminderContent(localized(), checklist, repository.getDefaultFillOneShot(checklist.id), clock())
        }
        val item = repository.getFillById(target.fillId)?.takeUnless { it.isDeleted }?.items?.find { it.id == target.itemId }
        if (item == null || item.checked) return null
        return taskReminderContent(localized(), checklist, item, clock())
    }

    /**
     * Shows the reminder of [target] as it is now, or takes it down when there is nothing to remind of any more.
     *
     * @param again after "Put back" or "Undo": in its place and without a sound, and not over the full screen.
     */
    suspend fun show(target: ReminderTarget, again: Boolean = false) {
        val content = contentOf(target)
        if (content == null) {
            cancel(target)
            return
        }
        val stamp = nextStamp()
        val builder = builder(target, content.title, content.text, stamp, quiet = again)
            // For takeDownGoneReminders.
            .addExtras(target.writeTo(Bundle()))
        content.actions.forEach { action ->
            builder.addAction(0, localized().getString(action.label), button(target, action, stamp, undo = null))
        }
        // Alarm-style: fires the FullScreenReminderActivity over the lock screen. CATEGORY_ALARM is the defensible Play
        // declaration for this app's reminders (NOT CATEGORY_CALL). Without the permission it is a plain heads-up.
        if (!again && shouldUseFullScreenIntent(content.fullScreen, canPostFullScreen())) {
            val activity = FullScreenReminderActivity.createIntent(appContext, target, content, stamp)
            builder.setCategory(NotificationCompat.CATEGORY_ALARM).setFullScreenIntent(
                PendingIntent.getActivity(appContext, target.notificationId, activity, FLAGS),
                true,
            )
        }
        manager.notify(target.notificationId, builder.build())
        AnsweredReminders.end(target.notificationId)
    }

    /**
     * The answer to a button in the place of the reminder: without a sound, and gone after [ANSWER_MILLIS].
     *
     * @param undo what [undoAction] needs to know, kept in its intent: the process may die before it is tapped.
     */
    suspend fun answer(target: ReminderTarget, title: String, text: String?, undoAction: ReminderAction, undo: String?) {
        val stamp = nextStamp()
        val builder = builder(target, title, text, stamp, quiet = true)
            .setTimeoutAfter(ANSWER_MILLIS)
            .addAction(0, localized().getString(undoAction.label), button(target, undoAction, stamp, undo))
        manager.notify(target.notificationId, builder.build())
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) closeLater(target, stamp)
    }

    /** Stays until the user takes it away: nothing was done, and the task must not get lost with it. */
    suspend fun failure(target: ReminderTarget, title: Int) {
        val context = localized()
        val builder = builder(target, context.getString(title), context.getString(R.string.reminder_failed_body), nextStamp(), quiet = true)
        manager.notify(target.notificationId, builder.build())
    }

    fun cancel(target: ReminderTarget) {
        manager.cancel(target.notificationId)
        AnsweredReminders.end(target.notificationId)
    }

    /** The stamp of what the shade shows in the place of [target] now, null when nothing of ours is there. */
    fun shownStamp(target: ReminderTarget): Long? = manager.activeNotifications
        .firstOrNull { it.id == target.notificationId && it.tag == null }
        ?.notification?.extras?.getLong(EXTRA_STAMP, 0L)?.takeIf { it != 0L }

    private suspend fun builder(target: ReminderTarget, title: String, text: String?, stamp: Long, quiet: Boolean): NotificationCompat.Builder =
        NotificationCompat.Builder(appContext, ReminderReceiver.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_checkbox_checked)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openList(target))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            // What the lock screen says when the system hides the contents: neither the task nor the buttons.
            .setPublicVersion(
                NotificationCompat.Builder(appContext, ReminderReceiver.CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_checkbox_checked)
                    .setContentTitle(localized().getString(R.string.reminder_public_title))
                    .build(),
            )
            .addExtras(Bundle().apply { putLong(EXTRA_STAMP, stamp) })
            // Unlike setSilent it lets a heads-up that is still on the screen show the answer. With nothing left to
            // replace (the user has swiped it away meanwhile) the answer would ring as a new notification.
            .setOnlyAlertOnce(quiet)
            .apply { if (quiet && shownStamp(target) == null) setSilent(true) }
            // Before Android has forgotten the timeout of the answer that this one replaces, it would close this one
            // with it. A timeout of its own takes the other's place.
            .apply { if (quiet) setTimeoutAfter(STAY_MILLIS) }

    private fun openList(target: ReminderTarget): PendingIntent {
        val intent = Intent(appContext, MainActivity::class.java).apply {
            action = ReminderReceiver.ACTION_OPEN_CHECKLIST
            putExtra(ReminderReceiver.EXTRA_NAVIGATE_CHECKLIST_ID, target.checklistId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return TaskStackBuilder.create(appContext).addNextIntentWithParentStack(intent).getPendingIntent(target.notificationId, FLAGS)!!
    }

    private fun button(target: ReminderTarget, action: ReminderAction, stamp: Long, undo: String?): PendingIntent =
        PendingIntent.getBroadcast(
            appContext,
            target.notificationId,
            ReminderActionReceiver.intent(appContext, target, action, stamp, undo),
            FLAGS,
        )

    /** Before API 26 the system ignores `setTimeoutAfter`. Exact alarms need no permission there. */
    private fun closeLater(target: ReminderTarget, stamp: Long) {
        val close = PendingIntent.getBroadcast(appContext, target.notificationId, ReminderActionReceiver.closeIntent(appContext, target, stamp), FLAGS)
        appContext.getSystemService(AlarmManager::class.java)
            .setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + ANSWER_MILLIS, close)
    }

    /**
     * Whether the OS currently permits posting a full-screen-intent notification. On API 34+ this
     * is gated by [NotificationManager.canUseFullScreenIntent]; below 34 the (auto-granted) normal
     * permission covers it, so it is always allowed.
     */
    private fun canPostFullScreen(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || manager.canUseFullScreenIntent()

    companion object {
        /** Tells one posted notification from the next in the same place, so that a tap on the former is known as late. */
        const val EXTRA_STAMP = "reminder_stamp"

        const val ANSWER_MILLIS = 15_000L
        private const val STAY_MILLIS = 7 * 24 * 60 * 60_000L
        private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

        private val lastStamp = AtomicLong()

        private fun nextStamp(): Long = lastStamp.updateAndGet { maxOf(it + 1, System.currentTimeMillis()) }
    }
}

private val ReminderAction.label: Int
    get() = when (this) {
        ReminderAction.Done -> R.string.reminder_action_done
        ReminderAction.InAnHour -> R.string.reminder_action_in_1_hour
        ReminderAction.Tomorrow -> R.string.reminder_action_tomorrow
        ReminderAction.PutBack -> R.string.reminder_put_back
        ReminderAction.Undo -> R.string.reminder_undo
    }

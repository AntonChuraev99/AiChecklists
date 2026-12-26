package com.antonchuraev.homesearchchecklist.retention

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.antonchuraev.aichecklists.R
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.LanguageRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.MorningSummaryAlarm
import com.antonchuraev.homesearchchecklist.core.datastore.api.MorningSummaryRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ItemReminderWriter
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.CarryOverMove
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.CarryOverTarget
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.CarryOverUseCase
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.UserLimits
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.canAddReminder
import com.antonchuraev.homesearchchecklist.push.PushAnalytics
import com.antonchuraev.homesearchchecklist.push.PushDismissReceiver
import com.antonchuraev.homesearchchecklist.push.PushDisplayability
import com.antonchuraev.homesearchchecklist.push.PushNotificationChannels
import com.antonchuraev.homesearchchecklist.widget.desk.DeskWidgetAlarm
import com.antonchuraev.homesearchchecklist.widget.desk.DeskWidgetIntents
import com.antonchuraev.homesearchchecklist.widget.inLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * The morning summary notification and its buttons. Called by [RetentionPushReceiver] only, one call at a
 * time, so a double tap finds the first one's work done.
 *
 * The dates are written by [CarryOverUseCase], alarms included. Its events are sent out of session: no Activity
 * is open here, and a plain event would start a session nobody had.
 *
 * @param limits the user's limits as of now; null = unknown, nothing is refused.
 */
internal class MorningSummary(
    context: Context,
    private val repository: ChecklistRepository,
    reminderScheduler: ChecklistReminderScheduler,
    private val settings: MorningSummaryRepository,
    private val alarm: MorningSummaryAlarm,
    private val prefs: RetentionPrefs,
    private val languages: LanguageRepository,
    private val analytics: AnalyticsTracker,
    private val logger: AppLogger,
    private val limits: suspend () -> UserLimits?,
    private val clock: () -> Instant = { Clock.System.now() },
) {
    private val appContext = context.applicationContext
    private val notifications = appContext.getSystemService(NotificationManager::class.java)

    private val carryOver = CarryOverUseCase(
        repository = repository,
        reminderWriter = ItemReminderWriter(repository, reminderScheduler, OutOfSession(analytics)),
        logger = logger,
    )

    /** The alarm rang: shows the summary, or nothing when there is nothing to say. */
    suspend fun onAlarm() {
        val now = clock()
        val today = localDayKey(now)
        val isOurs = settings.timeMinutes.first() != null && !prefs.isMorningHandledOn(today)
        // Before the work: whatever happens below, tomorrow's alarm is set and today's is not repeated.
        if (isOurs) prefs.markMorningHandled(today)
        alarm.rearm()
        if (!isOurs) return

        // The start of this process, which the alarm may have caused, opens yesterday's done repeats at the same time.
        runCatching { repository.reopenDoneRepeats(now.toEpochMilliseconds()) }.onFailure { e ->
            if (e is CancellationException) throw e
            logger.error(TAG, "done repeats not opened: ${e.message}", e)
        }
        // Yesterday's, if it is still there, is wrong today.
        notifications.cancel(NOTIFICATION_ID)
        val day = dayAt(now)
        if (isCoveredByItsReminder(day.ahead, day.stayed.size, day.untimed.size, now)) {
            logger.debug(TAG, "summary: the day's only task rings by itself soon, nothing sent")
            // That reminder is this morning's message: a nudge must not come beside it.
            prefs.markShown(today)
            return
        }
        val text = textOf(day, now)
        if (text == null) {
            logger.debug(TAG, "summary: no tasks, nothing sent")
            return
        }
        // The user asked for the summary and not for the nudge: a nudge already shown today gives way to it.
        notifications.cancel(RetentionPushReceiver.RETENTION_NOTIFICATION_ID)
        show(text, now, quiet = false)
        prefs.markShown(today)
        reportShown()
    }

    /** @param batch when the tapped notification was built: the tasks it counted are looked up as of then. */
    suspend fun onMoveAll(batch: Long) = answering(R.string.morning_summary_failed, retry = moveAction(batch)) {
        val tasks = carryOver.observeStayedFromYesterday(Instant.fromEpochMilliseconds(batch)).first()
        val now = clock()
        if (!hasRoomFor(tasks, now)) {
            reportAction(ACTION_MOVE_ALL_REFUSED, tasks.size)
            val context = localized()
            post(
                title = context.getString(R.string.morning_summary_no_room),
                body = context.getString(R.string.morning_summary_no_room_body),
                actions = listOf(openAction()),
            )
            return@answering
        }
        val result = carryOver.move(tasks, CarryOverTarget.Today, SOURCE, now)
        val before = readUndo()?.takeIf { it.batch == batch }?.moves.orEmpty()
        val moves = before + result.moved.map { Move(it.checklistId, it.fillId, it.previous, it.movedTo) }
        if (result.moved.isNotEmpty()) prefs.saveMorningUndo(json.encodeToString(Undo.serializer(), Undo(batch, moves)))
        reportAction(ACTION_MOVE_ALL, result.moved.size)
        val context = localized()
        when {
            moves.isNotEmpty() -> post(
                title = context.getString(R.string.morning_summary_moved),
                body = if (result.failed > 0) {
                    context.resources.getQuantityString(R.plurals.morning_summary_not_moved_count, result.failed, result.failed)
                } else {
                    context.resources.getQuantityString(R.plurals.morning_summary_moved_count, moves.size, moves.size)
                },
                actions = listOf(undoAction(batch), openAction()),
            )
            result.failed > 0 -> postFailure(R.string.morning_summary_failed, moveAction(batch))
            else -> post(
                title = context.getString(R.string.morning_summary_nothing_left),
                body = context.getString(R.string.morning_summary_nothing_left_body),
                actions = listOf(openAction()),
            )
        }
        if (result.moved.isNotEmpty()) DeskWidgetAlarm.redraw(appContext, DeskWidgetAlarm.DATED)
    }

    /** Puts the tasks back and shows the summary again, as it is now. */
    suspend fun onUndo(batch: Long) = answering(R.string.morning_summary_undo_failed, retry = undoAction(batch)) {
        val undo = readUndo()?.takeIf { it.batch == batch }
        val restored = undo?.let { record ->
            carryOver.undo(record.moves.map { CarryOverMove(it.checklistId, it.fillId, it.previous, it.movedTo) }, SOURCE, clock())
        }
        prefs.saveMorningUndo(null)
        reportAction(ACTION_UNDO, restored ?: 0)
        if (restored == 0) {
            val context = localized()
            post(
                title = context.getString(R.string.morning_summary_undo_failed),
                body = context.getString(R.string.morning_summary_undo_gone_body),
                actions = listOf(openAction()),
            )
            return@answering
        }
        val now = clock()
        val text = textOf(dayAt(now), now)
        if (text == null) notifications.cancel(NOTIFICATION_ID) else show(text, now, quiet = true)
        if (restored != null) DeskWidgetAlarm.redraw(appContext, DeskWidgetAlarm.DATED)
    }

    /** A tap always gets an answer: when [work] fails, the notification says so and offers [retry]. */
    private suspend fun answering(failure: Int, retry: Action, work: suspend () -> Unit) {
        runCatching { work() }.onFailure { e ->
            if (e is CancellationException) throw e
            logger.error(TAG, "summary button failed: ${e.message}", e)
            postFailure(failure, retry)
        }
    }

    private suspend fun postFailure(title: Int, retry: Action) {
        val context = localized()
        post(context.getString(title), context.getString(R.string.morning_summary_failed_body), listOf(retry, openAction()))
    }

    /** The open tasks of a day; [untimed] = the texts of the Inbox tasks without a date, in the list's order. */
    private class Day(
        val ahead: List<TodayReminderInfo>,
        val stayed: List<TodayReminderInfo.ItemLevel>,
        val untimed: List<String>,
    )

    private suspend fun dayAt(now: Instant): Day {
        val zone = TimeZone.currentSystemDefault()
        val tomorrow = now.toLocalDateTime(zone).date.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone)
        val ahead = repository.observeRemindersInRange(now.toEpochMilliseconds(), tomorrow.toEpochMilliseconds() - 1).first()
        return Day(ahead, carryOver.observeStayedFromYesterday(now, zone).first(), untimedInInbox())
    }

    private suspend fun untimedInInbox(): List<String> {
        val inbox = repository.observeInbox().first() ?: return emptyList()
        val folders = inbox.items.filter { it.isFolder }.map { it.id }.toSet()
        return repository.getDefaultFillOneShot(inbox.id)?.items.orEmpty()
            .filter { !it.checked && it.reminderAt == null && it.repeatRule == null && it.templateItemId !in folders }
            .map { it.text }
    }

    private suspend fun textOf(day: Day, now: Instant): MorningSummaryText? = morningSummaryText(
        context = localized(),
        ahead = day.ahead,
        stayed = day.stayed.size,
        canMove = hasRoomFor(day.stayed, now),
        untimed = day.untimed,
    )

    /** Whether "Move all" fits under the free reminder limit; the limits are read only when it takes a place. */
    private suspend fun hasRoomFor(tasks: List<TodayReminderInfo.ItemLevel>, now: Instant): Boolean =
        carryOver.fitsReminderLimit(tasks.associateWith { CarryOverTarget.Today }, now) { limits().canAddReminder(it) }

    private suspend fun show(text: MorningSummaryText, now: Instant, quiet: Boolean) {
        val move = if (text.stayed > 0 && text.canMove) moveAction(now.toEpochMilliseconds(), text.stayed) else null
        post(text.title, text.body, listOfNotNull(move, openAction(text.opensInbox)), quiet, text.opensInbox)
    }

    // ─── The notification ───

    private class Action(val label: (Context) -> String, val intent: PendingIntent)

    private fun moveAction(batch: Long, stayed: Int = 1) =
        Action({ moveAllLabel(it, stayed) }, button(RetentionPushReceiver.ACTION_MORNING_MOVE_ALL, batch))

    private fun undoAction(batch: Long) =
        Action({ it.getString(R.string.morning_summary_undo) }, button(RetentionPushReceiver.ACTION_MORNING_UNDO, batch))

    private fun openAction(inbox: Boolean = false) = Action(
        { it.getString(if (inbox) R.string.morning_summary_open_inbox else R.string.morning_summary_open_today) },
        openPlan(inbox),
    )

    private suspend fun localized(): Context = appContext.inLanguage(languages.language.first())

    private suspend fun post(title: String, body: String, actions: List<Action>, quiet: Boolean = true, opensInbox: Boolean = false) {
        val context = localized()
        val builder = NotificationCompat.Builder(appContext, PushNotificationChannels.channelIdFor(CHANNEL))
            .setSmallIcon(R.drawable.ic_checkbox_checked)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            // An answer to a tap must not ring again.
            .setSilent(quiet)
            .setContentIntent(openPlan(opensInbox))
            .setDeleteIntent(broadcast(marked(Intent(appContext, PushDismissReceiver::class.java))))
        actions.forEach { builder.addAction(0, it.label(context), it.intent) }
        notifications.notify(NOTIFICATION_ID, builder.build())
    }

    private fun button(action: String, batch: Long): PendingIntent = broadcast(
        Intent(appContext, RetentionPushReceiver::class.java).setAction(action).putExtra(RetentionPushReceiver.EXTRA_MORNING_BATCH, batch),
    )

    /** Where the tap leads is fixed here, by what the notification says, not looked up when it is tapped. */
    private fun openPlan(inbox: Boolean): PendingIntent = PendingIntent.getActivity(
        appContext,
        NOTIFICATION_ID,
        marked(
            DeskWidgetIntents.open(
                appContext,
                if (inbox) DeskWidgetIntents.Destination.MorningSummaryInbox else DeskWidgetIntents.Destination.MorningSummary,
            ),
        ),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun broadcast(intent: Intent): PendingIntent =
        PendingIntent.getBroadcast(appContext, NOTIFICATION_ID, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    // ─── Analytics: the shared push funnel, told apart by push_type ───

    /** With the push extras `MainActivity` reports `push_opened`, and [PushDismissReceiver] `push_dismissed`. */
    private fun marked(intent: Intent): Intent = intent.apply {
        PushAnalytics.writeExtras(this, CAMPAIGN, PUSH_TYPE, CHANNEL, AUDIENCE, abExperiment = null, abArm = null)
    }

    private fun pushParams(): Map<String, Any> =
        PushAnalytics.params(CAMPAIGN, PUSH_TYPE, CHANNEL, AUDIENCE, abExperiment = null, abArm = null)

    private fun reportShown() {
        val showable = PushDisplayability.isShowable(appContext, PushNotificationChannels.channelIdFor(CHANNEL), logger)
        report(AnalyticsEvents.Push.RECEIVED, PushDisplayability.withShowable(pushParams(), showable))
    }

    private fun reportAction(action: String, count: Int) =
        report(AnalyticsEvents.Push.ACTION_TAPPED, pushParams() + mapOf(AnalyticsParams.ACTION to action, AnalyticsParams.ITEM_COUNT to count))

    private fun report(event: String, params: Map<String, Any>) {
        runCatching { analytics.eventOutOfSession(event, params) }
            .onFailure { logger.warning(TAG, "$event not reported: ${it.message}") }
    }

    private class OutOfSession(private val tracker: AnalyticsTracker) : AnalyticsTracker by tracker {
        override fun event(name: String, params: Map<String, Any>) = tracker.eventOutOfSession(name, params)
    }

    // ─── Undo, kept over the death of the process ───

    @Serializable
    private data class Undo(val batch: Long, val moves: List<Move>)

    @Serializable
    private data class Move(val checklistId: Long, val fillId: Long, val previous: ChecklistFillItem, val movedTo: Long?)

    private suspend fun readUndo(): Undo? {
        val stored = prefs.morningUndo() ?: return null
        return runCatching { json.decodeFromString(Undo.serializer(), stored) }
            .onFailure { logger.error(TAG, "stored undo unreadable: ${it.message}", it) }
            .getOrNull()
    }

    companion object {
        private const val TAG = "MorningSummary"

        /** Not the nudges' id: a nudge must not take the buttons away, nor the summary's update a nudge. */
        const val NOTIFICATION_ID = 990_002

        const val PUSH_TYPE = AnalyticsEvents.LocalPushType.MORNING_SUMMARY
        const val ACTION_MOVE_ALL = "move_all"

        /** "Move all" tapped with too few free reminders left; nothing was moved. */
        const val ACTION_MOVE_ALL_REFUSED = "move_all_limit"
        const val ACTION_UNDO = "undo"

        /** `AnalyticsParams.SOURCE` of the reminder events of moved tasks. */
        const val SOURCE = "morning_summary"
        private const val CAMPAIGN = "local_morning_summary"
        private const val AUDIENCE = "functional"

        /** The user asked for it, so it comes with the reminders and not with "Tips & Offers". */
        private const val CHANNEL = PushNotificationChannels.DATA_CHANNEL_REMINDERS

        private val json = Json { ignoreUnknownKeys = true }
    }
}

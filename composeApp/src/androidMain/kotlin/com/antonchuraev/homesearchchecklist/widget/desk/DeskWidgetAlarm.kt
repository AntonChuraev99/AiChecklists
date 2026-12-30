package com.antonchuraev.homesearchchecklist.widget.desk

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.glance.appwidget.GlanceAppWidgetManager
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.notification.reopenDoneRepeats
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import org.koin.core.context.GlobalContext

/**
 * Keeps the widgets in step with the clock between the system's own updates, which come every 30 minutes at most.
 * Neither alarm wakes a sleeping phone, which gets it once when it wakes up, and neither is exact:
 * - every 15 minutes, while a widget of [TIMED] is placed: the sun of "Today" moves, "Next reminder" turns to missed;
 * - after midnight, while a widget of [DATED] is placed: "today" is another day now.
 *
 * A reminder's own alarm, which is exact and does wake the phone, redraws the former too: see [reminderFired].
 *
 * While the latter are placed, [DeskWidgetClockChangeReceiver] hears of a clock or a time zone set by hand.
 *
 * All of this starts the app's process, as the system's update does, and builds WorkManager with it (Glance's session):
 * that is what [DeskWidgetSync] must not do for nothing, and here there always is a widget to draw. Nothing on this
 * path sends an event, so no analytics session starts.
 */
object DeskWidgetAlarm {

    /** The kinds that show the time of day. */
    internal val TIMED = listOf(DeskTileKind.Today, DeskTileKind.NextReminder)

    /** The kinds that say "today", "yesterday" or "overdue", or count by days. */
    internal val DATED = TIMED + DeskTileKind.Checklist + DeskTileKind.WeekAhead + DeskTileKind.AiWidget

    internal const val PERIOD_MILLIS = AlarmManager.INTERVAL_FIFTEEN_MINUTES

    /** The shortest window Android grants an inexact alarm. */
    internal const val MIDNIGHT_WINDOW_MILLIS = 10 * 60_000L

    internal const val ACTION_NEW_DAY = "com.antonchuraev.aichecklists.widget.NEW_DAY"

    /** Sets what the placed widgets need and cancels the rest. Doing it again moves nothing. */
    fun sync(context: Context, nowMillis: Long = System.currentTimeMillis()) {
        runCatching {
            val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val quarter = fire(context, action = null)
            if (placed(context, TIMED).isEmpty()) {
                alarms.cancel(quarter)
            } else {
                // On the quarter of an hour, so that an update in between does not put it off.
                alarms.setInexactRepeating(AlarmManager.RTC, (nowMillis / PERIOD_MILLIS + 1) * PERIOD_MILLIS, PERIOD_MILLIS, quarter)
            }
            val newDay = fire(context, ACTION_NEW_DAY)
            val dated = placed(context, DATED).isNotEmpty()
            if (dated) {
                alarms.setWindow(AlarmManager.RTC, nextDayStartMillis(nowMillis, TimeZone.currentSystemDefault()), MIDNIGHT_WINDOW_MILLIS, newDay)
            } else {
                alarms.cancel(newDay)
            }
            hearClockChanges(context, dated)
        }.logDeskFailure(GlobalContext.getOrNull()?.getOrNull<AppLogger>(), "widget alarm sync failed")
    }

    /**
     * An item's reminder has rung: "Next reminder" says so at once. Its countdown would run on below zero, and nothing
     * else tells the widget: a one-shot writes nothing, and [DeskWidgetSync] is not started in a process an alarm woke.
     */
    suspend fun reminderFired(context: Context) = redraw(context.applicationContext, TIMED)

    /** The reminders have become exact: "Next reminder" may count down now. */
    suspend fun countdownChanged(context: Context) = redraw(context.applicationContext, listOf(DeskTileKind.NextReminder))

    /**
     * The process has started without the right to exact alarms. If it was just taken away, nobody was told, and a
     * countdown may still run on the launcher: it is taken down. Without a reminder [dues] so near that one could, this
     * does nothing: the process also starts for a push.
     */
    suspend fun startedWithoutExactAlarms(context: Context, dues: List<Long>, nowMillis: Long = System.currentTimeMillis()) {
        // A countdown past zero stands until the quarter's alarm.
        if (dues.any { it - nowMillis in -PERIOD_MILLIS until COUNTDOWN_FROM_MILLIS }) countdownChanged(context)
    }

    /** Draws the placed widgets of [kinds] anew; without any of them it does nothing. */
    internal suspend fun redraw(context: Context, kinds: List<DeskTileKind>) {
        runCatching {
            val placed = placed(context, kinds)
            if (placed.isEmpty()) return
            val manager = GlanceAppWidgetManager(context)
            updateDeskWidgets(context, *placed.map { manager.getGlanceIdBy(it) }.toTypedArray())
        }.onFailure { e ->
            if (e is CancellationException) throw e
            GlobalContext.getOrNull()?.getOrNull<AppLogger>()?.error(DeskGlanceWidget.TAG, "timed widget update failed: ${e.message}", e)
        }
    }

    private fun fire(context: Context, action: String?): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, DeskWidgetAlarmReceiver::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Off in the manifest: phones correct their clocks by themselves, and that must not start the app of a user without widgets. */
    private fun hearClockChanges(context: Context, on: Boolean) {
        val receiver = ComponentName(context, DeskWidgetClockChangeReceiver::class.java)
        val wanted = if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
        val packages = context.packageManager
        // Set only on a change: each setting tells the launcher that the app's components have changed.
        if (packages.getComponentEnabledSetting(receiver) != wanted) {
            packages.setComponentEnabledSetting(receiver, wanted, PackageManager.DONT_KILL_APP)
        }
    }

    /** The placed widgets of [kinds]. */
    internal fun placed(context: Context, kinds: List<DeskTileKind>): List<Int> {
        val manager = AppWidgetManager.getInstance(context)
        return kinds.flatMap { manager.getAppWidgetIds(ComponentName(context, DeskWidgetKinds.receiverFor(it))).toList() }
    }
}

/** Draws the placed widgets of [kinds] anew and sets the alarms for the new time. */
private fun BroadcastReceiver.redraw(context: Context, kinds: List<DeskTileKind>) {
    val appContext = context.applicationContext
    // The next midnight, or none if the last widget is gone and nobody told us.
    DeskWidgetAlarm.sync(appContext, DeskWidgetMoment.clock())
    if (DeskWidgetAlarm.placed(appContext, kinds).isEmpty()) return
    val async = goAsync()
    redrawScope.launch {
        // After midnight a done repeating task may be open again, and this process may have just started for that.
        GlobalContext.getOrNull()?.reopenDoneRepeats(DeskWidgetMoment.clock())
        DeskWidgetAlarm.redraw(appContext, kinds)
        async.finish()
    }
}

private val redrawScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

/** [DeskWidgetAlarm]'s target: every quarter of an hour the widgets with the time of day, after midnight all with a date. */
class DeskWidgetAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) =
        redraw(context, if (intent.action == DeskWidgetAlarm.ACTION_NEW_DAY) DeskWidgetAlarm.DATED else DeskWidgetAlarm.TIMED)
}

/** The user, or the network, has set the clock or the time zone. Both broadcasts still reach a manifest receiver. */
class DeskWidgetClockChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_TIME_CHANGED || intent.action == Intent.ACTION_TIMEZONE_CHANGED) redraw(context, DeskWidgetAlarm.DATED)
    }
}

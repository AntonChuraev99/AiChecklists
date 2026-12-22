package com.antonchuraev.homesearchchecklist.widget.desk

import android.content.Context
import android.os.SystemClock
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.toArgb
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.layout.wrapContentSize
import com.antonchuraev.aichecklists.R
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.notification.ExactItemAlarms
import com.antonchuraev.homesearchchecklist.notification.rings

// The last hour before a reminder: "in 24:59" instead of "today". It is the system's Chronometer, which runs in the
// launcher's own process, only while it is seen, and wakes nothing.
//
// Past zero a Chronometer goes on into negative time, and only a redraw stops it. The reminder's own alarm does that
// (DeskWidgetAlarm.reminderFired), so nothing counts unless that very alarm is set as an exact one: an inexact one may
// ring minutes late, and a muted reminder has none. The permission alone does not tell (ExactItemAlarms).

internal const val COUNTDOWN_FROM_MILLIS = 3_600_000L

/** Its digits are equally wide: no other time left is wider. */
private const val WIDEST_COUNTDOWN = "59:59"

/** Whether the widget drawn for [now] counts down to the reminder of [itemId] at [dueAtMillis]. */
internal fun Map<ExactItemAlarms.Slot, Long>.deskCountsDown(itemId: String, dueAtMillis: Long, now: Long): Boolean =
    dueAtMillis - now in 1 until COUNTDOWN_FROM_MILLIS && rings(itemId, dueAtMillis)

/** The size at which the countdown stands whole from its first second to its last; `null` = there is no room for it. */
internal fun DeskWidgetFrame.countdownSp(context: Context, widthDp: Float, maxSp: Float): Float? =
    fitSp(context.getString(R.string.desk_widget_in_time, WIDEST_COUNTDOWN), widthDp, maxSp)

/** Counts from the clock anew at every [now] the widget is drawn for: the user may have set the clock since the last. */
@Composable
internal fun Countdown(dueAtMillis: Long, now: Long, sp: Float) {
    val context = LocalContext.current
    val views = remember(context, dueAtMillis, now, sp) {
        RemoteViews(context.packageName, R.layout.desk_widget_countdown).apply {
            val id = R.id.desk_widget_countdown
            // Both clocks are read at once: the moment the widget is drawn for may be some seconds old.
            setChronometer(id, SystemClock.elapsedRealtime() + dueAtMillis - DeskWidgetMoment.clock(), context.getString(R.string.desk_widget_in_time), true)
            setChronometerCountDown(id, true)
            setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, spToDp(context, sp))
            setTextColor(id, AppTilePalette.Paper.toArgb())
            // On the frame: a Chronometer always describes itself by the seconds it shows.
            setContentDescription(R.id.desk_widget_countdown_frame, context.getString(R.string.desk_widget_due_at, timeLabel(context, dueAtMillis)))
        }
    }
    AndroidRemoteViews(views, GlanceModifier.wrapContentSize())
}

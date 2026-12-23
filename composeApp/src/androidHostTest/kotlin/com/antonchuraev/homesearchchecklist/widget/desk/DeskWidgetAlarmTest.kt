package com.antonchuraev.homesearchchecklist.widget.desk

import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.util.TimeZone
import kotlin.test.assertEquals

/** The alarms live as long as the widgets that need them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 34])
class DeskWidgetAlarmTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun alarms(): List<ShadowAlarmManager.ScheduledAlarm> =
        Shadows.shadowOf(context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).scheduledAlarms

    /** Widget [id] is now of [kind]; the shadow cannot remove one, so a removed widget becomes one of another kind. */
    private fun place(id: Int, kind: DeskTileKind) = Shadows.shadowOf(AppWidgetManager.getInstance(context))
        .addBoundWidget(id, AppWidgetProviderInfo().apply { provider = ComponentName(context, DeskWidgetKinds.receiverFor(kind)) })

    private fun quarter() = alarms().filter { it.intervalMs > 0 }
    private fun midnight() = alarms().filter { it.intervalMs == 0L }

    private fun hearsClockChanges() = context.packageManager.getComponentEnabledSetting(ComponentName(context, DeskWidgetClockChangeReceiver::class.java)) ==
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED

    @Test
    fun theQuarterIsSetOnceForBothKinds_andDoesNotWakeThePhone() {
        place(1, DeskTileKind.Today)
        place(2, DeskTileKind.NextReminder)
        val now = 7 * DeskWidgetAlarm.PERIOD_MILLIS + 1
        DeskWidgetAlarm.sync(context, now)
        DeskWidgetAlarm.sync(context, now + 60_000L)

        val alarm = quarter().single()
        assertEquals(AlarmManager.RTC, alarm.getType())
        assertEquals(15 * 60_000L, alarm.intervalMs)
        assertEquals(8 * DeskWidgetAlarm.PERIOD_MILLIS, alarm.triggerAtMs, "an update in between does not put it off")
        assertEquals(DeskWidgetAlarmReceiver::class.java.name, Shadows.shadowOf(alarm.operation).savedIntent.component?.className)
        assertEquals(listOf(1, 2), DeskWidgetAlarm.placed(context, DeskWidgetAlarm.TIMED))
    }

    /** Midnight of the phone's own time zone, for every kind that says "today" or "yesterday". */
    @Test
    fun midnightIsSetForTheKindsWithADate() {
        TimeZone.setDefault(TimeZone.getTimeZone("GMT+03:00"))
        val dated = listOf(DeskTileKind.Today, DeskTileKind.NextReminder, DeskTileKind.Checklist, DeskTileKind.WeekAhead)
        DeskTileKind.catalog.forEach { kind ->
            place(1, kind)
            DeskWidgetAlarm.sync(context, nowMillis = 20 * HOUR)
            assertEquals(if (kind in dated) listOf(21 * HOUR) else emptyList(), midnight().map { it.triggerAtMs }, "$kind")
            assertEquals(kind in dated, hearsClockChanges(), "$kind")
            assertEquals(kind in dated.take(2), quarter().isNotEmpty(), "$kind")
        }
        // Once it has struck, the next one.
        place(1, DeskTileKind.WeekAhead)
        DeskWidgetAlarm.sync(context, nowMillis = 21 * HOUR + 1)
        val next = midnight().single()
        assertEquals(45 * HOUR, next.triggerAtMs)
        assertEquals(AlarmManager.RTC, next.getType())
        assertEquals(DeskWidgetAlarm.ACTION_NEW_DAY, Shadows.shadowOf(next.operation).savedIntent.action)
    }

    @Test
    fun setByTheFirstWidget_cancelledWithTheLast() {
        place(1, DeskTileKind.Today)
        DeskTodayWidgetReceiver().onEnabled(context)
        assertEquals(1 to 1, quarter().size to midnight().size)

        // The other kind has none left, this one has.
        DeskNextReminderWidgetReceiver().onDisabled(context)
        assertEquals(1 to 1, quarter().size to midnight().size)

        place(1, DeskTileKind.Projects)
        DeskTodayWidgetReceiver().onDisabled(context)
        assertEquals(0, alarms().size)
    }

    @Test
    fun anAlarmThatFindsNoWidgetCancelsItself() {
        place(1, DeskTileKind.NextReminder)
        DeskWidgetAlarm.sync(context)
        place(1, DeskTileKind.Projects)
        DeskWidgetAlarmReceiver().onReceive(context, Intent())
        assertEquals(0, alarms().size)
    }

    private companion object {
        const val HOUR = 3_600_000L
    }
}

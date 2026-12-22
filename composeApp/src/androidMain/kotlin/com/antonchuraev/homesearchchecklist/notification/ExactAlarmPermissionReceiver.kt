package com.antonchuraev.homesearchchecklist.notification

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.antonchuraev.homesearchchecklist.widget.desk.DeskWidgetAlarm
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext

/**
 * The user has allowed exact alarms: the reminders set before that as inexact ones, the lists' and the items', are set
 * anew, and "Next reminder" on the launcher starts its countdown.
 *
 * Nothing comes when the permission is taken away: Android then cancels the exact alarms and kills the process, and
 * the next start of it sets them all as inexact (GistiApplication.rescheduleReminders).
 */
class ExactAlarmPermissionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED) return

        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val koin = GlobalContext.getOrNull()
                if (koin == null) {
                    // Application.onCreate starts it before any receiver runs; without it there is no AppLogger either.
                    Log.e("ExactAlarmReceiver", "Koin is not started: the reminders stay inexact")
                    return@launch
                }
                rescheduleAllReminders(koin)
                DeskWidgetAlarm.countdownChanged(appContext)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

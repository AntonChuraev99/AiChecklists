package com.antonchuraev.homesearchchecklist.retention

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext

/**
 * The clock or the time zone was set: 8:00 is another instant now. Off in the manifest and turned on with the
 * summary, so that a phone correcting its clock does not start the app of a user without one.
 */
class MorningSummaryClockReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_TIMEZONE_CHANGED && intent.action != Intent.ACTION_TIME_CHANGED) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            val koin = GlobalContext.getOrNull()
            runCatching { koin?.get<RetentionPushScheduler>()?.rearm() }.onFailure { e ->
                if (e is CancellationException) throw e
                koin?.getOrNull<AppLogger>()?.error(TAG, "summary not moved to the new clock: ${e.message}", e)
            }
            pendingResult.finish()
        }
    }

    companion object {
        private const val TAG = "MorningSummary"

        fun enable(context: Context, on: Boolean) {
            val receiver = ComponentName(context, MorningSummaryClockReceiver::class.java)
            val wanted = if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            // Only on a change: each setting tells the launcher that the app's components have changed.
            if (context.packageManager.getComponentEnabledSetting(receiver) != wanted) {
                context.packageManager.setComponentEnabledSetting(receiver, wanted, PackageManager.DONT_KILL_APP)
            }
        }
    }
}

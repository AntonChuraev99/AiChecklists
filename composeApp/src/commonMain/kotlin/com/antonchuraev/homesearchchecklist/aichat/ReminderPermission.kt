package com.antonchuraev.homesearchchecklist.aichat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.NotificationPermissionSource
import com.antonchuraev.homesearchchecklist.core.common.api.notificationPermissionRequested
import com.antonchuraev.homesearchchecklist.core.common.api.notificationPermissionResult
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NotificationPermissionAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.rememberNotificationPermissionController
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.koin.compose.koinInject

private const val TAG = "ReminderPermission"

/**
 * "A reminder was just set by the assistant, and notifications are off". No replay on purpose: a
 * request made while the app is not on screen (AppFunctions) must not pop a dialog at the next start.
 */
class ReminderPermissionRequests {
    private val _requests = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val requests: SharedFlow<Unit> = _requests.asSharedFlow()

    fun request() {
        _requests.tryEmit(Unit)
    }
}

/**
 * Shows the system notification dialog for [ReminderPermissionRequests], over whatever surface the
 * assistant is on (chat, dock, voice call). Mounted once, at the app root; draws nothing itself.
 *
 * Only while the system can still show the dialog. After a permanent refusal the settings are the only
 * way, and opening them in the middle of a conversation is not this host's call: the notifications-off
 * banner on the Inbox and list screens offers that. One exception, once: a refusal that an older build
 * did not record looks askable here, and the controller answers it by opening the settings.
 */
@Composable
fun ReminderPermissionHost() {
    val requests: ReminderPermissionRequests = koinInject()
    val analytics: AnalyticsTracker = koinInject()
    val logger: AppLogger = koinInject()
    var asking by remember { mutableStateOf(false) }
    val permission by rememberUpdatedState(
        rememberNotificationPermissionController { result ->
            asking = false
            analytics.notificationPermissionResult(
                source = NotificationPermissionSource.ITEM_REMINDER,
                granted = result.granted,
                permanentlyDenied = result.permanentlyDenied,
            )
        },
    )
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            requests.requests.collect {
                // Two reminders in one answer ask once.
                if (asking) return@collect
                when (val action = permission.nextAction()) {
                    NotificationPermissionAction.SystemDialog -> {
                        asking = true
                        analytics.notificationPermissionRequested(NotificationPermissionSource.ITEM_REMINDER)
                        permission.request()
                    }
                    else -> logger.warning(TAG, "assistant set a reminder with notifications off, no dialog possible: ${action.wire}")
                }
            }
        }
    }
}

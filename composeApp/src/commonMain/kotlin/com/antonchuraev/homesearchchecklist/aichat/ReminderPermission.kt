package com.antonchuraev.homesearchchecklist.aichat

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.notif_banner_body_settings
import aichecklists.core.designsystem.generated.resources.notif_banner_title_reminder
import aichecklists.core.designsystem.generated.resources.notif_cta_settings
import aichecklists.core.designsystem.generated.resources.reminder_notification_permission_skip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.NotificationPermissionSource
import com.antonchuraev.homesearchchecklist.core.common.api.notificationPermissionRequested
import com.antonchuraev.homesearchchecklist.core.common.api.notificationPermissionResult
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonText
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NotificationPermissionAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.rememberNotificationPermissionController
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.jetbrains.compose.resources.stringResource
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
 * assistant is on (chat, dock, voice call). Mounted once, at the app root.
 *
 * After a permanent refusal the system shows nothing, so the host says it itself: the reminder will not
 * ring, and the settings are one tap away. It never opens them on its own, the user is in the middle of
 * a conversation. One exception, once: a refusal that an older build did not record looks askable here,
 * and the controller answers it by opening the settings.
 */
@Composable
fun ReminderPermissionHost() {
    val requests: ReminderPermissionRequests = koinInject()
    val analytics: AnalyticsTracker = koinInject()
    val logger: AppLogger = koinInject()
    var asking by remember { mutableStateOf(false) }
    var offerSettings by rememberSaveable { mutableStateOf(false) }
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
                    NotificationPermissionAction.Settings -> {
                        logger.warning(TAG, "assistant set a reminder with notifications off, no system dialog possible: ${action.wire}")
                        offerSettings = true
                    }
                    // Turned on between the alarm and this check: the reminder will ring.
                    NotificationPermissionAction.AlreadyEnabled -> Unit
                }
            }
        }
    }
    if (offerSettings) {
        NotificationsOffDialog(
            onOpenSettings = {
                offerSettings = false
                permission.request()
            },
            onDismiss = { offerSettings = false },
        )
    }
}

/** A dialog and not a snackbar: it has its own window, so the chat sheet and the call do not cover it. */
@Composable
private fun NotificationsOffDialog(onOpenSettings: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.notif_banner_title_reminder)) },
        text = { Text(stringResource(Res.string.notif_banner_body_settings)) },
        confirmButton = {
            AppButtonText(text = stringResource(Res.string.notif_cta_settings), onClick = onOpenSettings)
        },
        dismissButton = {
            AppButtonText(
                text = stringResource(Res.string.reminder_notification_permission_skip),
                onClick = onDismiss,
            )
        },
        containerColor = MaterialTheme.colorScheme.surface,
    )
}

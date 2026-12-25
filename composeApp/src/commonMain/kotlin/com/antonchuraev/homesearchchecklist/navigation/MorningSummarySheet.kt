package com.antonchuraev.homesearchchecklist.navigation

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.cancel
import aichecklists.core.designsystem.generated.resources.morning_summary
import aichecklists.core.designsystem.generated.resources.morning_summary_hint
import aichecklists.core.designsystem.generated.resources.morning_summary_on
import aichecklists.core.designsystem.generated.resources.morning_summary_other
import aichecklists.core.designsystem.generated.resources.night_summary_failed
import aichecklists.core.designsystem.generated.resources.notif_banner_cta
import aichecklists.core.designsystem.generated.resources.notif_banner_title
import aichecklists.core.designsystem.generated.resources.ok
import aichecklists.core.designsystem.generated.resources.remind_denied_body
import aichecklists.core.designsystem.generated.resources.reminder_select_time
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.notificationPermissionRequested
import com.antonchuraev.homesearchchecklist.core.common.api.notificationPermissionResult
import com.antonchuraev.homesearchchecklist.core.datastore.api.MorningSummaryRepository
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonText
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppSwitch
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloud
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloudMood
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AdaptiveSheetOrDialog
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NotificationPermissionAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.rememberNotificationPermissionController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private const val TAG = "MorningSummary"

/** `source` of the notification permission events asked from this sheet. */
private const val PERMISSION_SOURCE = "morning_summary"

/**
 * The morning summary's switch and time. Every choice is saved at once. Turning it on asks for the
 * notification permission first; a refusal leaves it off and says why.
 *
 * @param scope outlives the sheet: a choice made just before Back is still saved.
 */
@Composable
internal fun MorningSummarySheet(
    summary: OverviewMorning,
    repository: MorningSummaryRepository,
    analytics: AnalyticsTracker,
    logger: AppLogger,
    scope: CoroutineScope,
    onDismiss: () -> Unit,
) {
    var raised by rememberSaveable { mutableStateOf<MorningProblem?>(null) }
    // The time to save once notifications are allowed. Saved: the settings screen may outlive this process.
    var pendingMinutes by rememberSaveable { mutableStateOf<Int?>(null) }
    var awaitingSettings by rememberSaveable { mutableStateOf(false) }
    var notificationsOn by remember { mutableStateOf(true) }
    var asking by remember { mutableStateOf(false) }

    fun save(minutes: Int?) {
        scope.launch {
            raised = try {
                repository.setTimeMinutes(minutes)
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG, "saving the morning summary failed: ${e.message}", e)
                MorningProblem.SaveFailed
            }
        }
    }

    fun answered(allowed: Boolean) {
        val minutes = pendingMinutes
        pendingMinutes = null
        awaitingSettings = false
        notificationsOn = allowed
        if (allowed && minutes != null) save(minutes) else if (!allowed) raised = MorningProblem.NotificationsOff
    }

    val permission = rememberNotificationPermissionController { result ->
        asking = false
        analytics.notificationPermissionResult(PERMISSION_SOURCE, result.granted, result.permanentlyDenied)
        // The system had no dialog to show and opened the settings instead: the answer comes on return.
        if (result.openedSettings) awaitingSettings = true else answered(result.granted)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notificationsOn = permission.nextAction() == NotificationPermissionAction.AlreadyEnabled
        if (awaitingSettings) {
            answered(notificationsOn)
        } else if (notificationsOn && raised == MorningProblem.NotificationsOff) {
            raised = null
        }
    }

    fun turnOn(minutes: Int) {
        when (morningTurnOn(permission.nextAction())) {
            MorningTurnOn.Save -> save(minutes)
            MorningTurnOn.AskPermission -> if (!asking) {
                asking = true
                pendingMinutes = minutes
                analytics.notificationPermissionRequested(PERMISSION_SOURCE)
                permission.request()
            }
            MorningTurnOn.OpenSettings -> {
                pendingMinutes = minutes
                awaitingSettings = true
                permission.request()
            }
        }
    }

    AdaptiveSheetOrDialog(onDismiss = onDismiss, scrollable = false) {
        MorningSummaryContent(
            summary = summary,
            problem = morningProblem(raised, isOn = summary.onMinutes != null, notificationsOn = notificationsOn),
            onSwitch = { on -> if (on) turnOn(summary.chosenMinutes) else save(null) },
            onTime = ::turnOn,
            onAllowNotifications = { turnOn(summary.chosenMinutes) },
        )
    }
}

@Composable
internal fun MorningSummaryContent(
    summary: OverviewMorning,
    problem: MorningProblem?,
    onSwitch: (Boolean) -> Unit,
    onTime: (Int) -> Unit,
    onAllowNotifications: () -> Unit,
) {
    val isOn = summary.onMinutes != null
    val minutes = summary.onMinutes ?: summary.chosenMinutes
    var pickingTime by rememberSaveable { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            // Top: the cloud's drawing is taller than its box, and the scroll would cut it.
            .padding(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 24.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(Res.string.morning_summary),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = stringResource(Res.string.morning_summary_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            GistiCloud(width = 72.dp, mood = GistiCloudMood.Happy)
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .toggleable(value = isOn, role = Role.Switch, onValueChange = onSwitch)
                .heightIn(min = 56.dp),
        ) {
            Text(
                text = stringResource(Res.string.morning_summary_on),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            AppSwitch(checked = isOn, onCheckedChange = null)
        }
        TimeTiles(minutes, isOn, onTime = onTime, onOther = { pickingTime = true })
        if (problem != null) ProblemNote(problem, onAllowNotifications)
    }

    if (pickingTime) {
        TimeDialog(minutes, onDismiss = { pickingTime = false }, onPicked = { pickingTime = false; onTime(it) })
    }
}

@Composable
private fun TimeTiles(minutes: Int, isOn: Boolean, onTime: (Int) -> Unit, onOther: () -> Unit) {
    val chosen = morningTileOf(minutes)
    val other = MorningPresets.size
    val labels = MorningPresets.map(::morningClock) +
        if (chosen == other) morningClock(minutes) else stringResource(Res.string.morning_summary_other)
    val otherName = stringResource(Res.string.morning_summary_other)

    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        val columns = if (isTight(maxWidth + 40.dp)) 2 else 4
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            labels.indices.chunked(columns).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    line.forEach { index ->
                        TimeTile(
                            label = labels[index],
                            chosen = isOn && index == chosen,
                            dimmed = !isOn,
                            // A time of its own hides the word "Other" from the eye, not from the screen reader.
                            onClickLabel = otherName.takeIf { index == other },
                            onTap = { if (index == other) onOther() else onTime(MorningPresets[index]) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeTile(label: String, chosen: Boolean, dimmed: Boolean, onClickLabel: String?, onTap: () -> Unit, modifier: Modifier) {
    Surface(
        onClick = onTap,
        shape = RoundedCornerShape(20.dp),
        color = if (chosen) MaterialTheme.colorScheme.primary else AppSurface.recessed(),
        contentColor = when {
            chosen -> MaterialTheme.colorScheme.onPrimary
            dimmed -> MaterialTheme.colorScheme.onSurfaceVariant
            else -> MaterialTheme.colorScheme.onSurface
        },
        modifier = modifier.semantics {
            role = Role.RadioButton
            selected = chosen
            if (onClickLabel != null) onClick(label = onClickLabel, action = null)
        },
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.heightIn(min = 56.dp).padding(horizontal = 4.dp, vertical = 8.dp)) {
            Text(label, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"), textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun ProblemNote(problem: MorningProblem, onAllowNotifications: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
        when (problem) {
            MorningProblem.NotificationsOff -> {
                Text(stringResource(Res.string.notif_banner_title), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(stringResource(Res.string.remind_denied_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                AppButtonText(stringResource(Res.string.notif_banner_cta), onClick = onAllowNotifications, modifier = Modifier.align(Alignment.End))
            }
            MorningProblem.SaveFailed ->
                Text(stringResource(Res.string.night_summary_failed), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }
    }
}

/** The app's time picker dialog, as in the reminder sheet. 24 hours, like every time in the app. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(minutes: Int, onDismiss: () -> Unit, onPicked: (Int) -> Unit) {
    val time = rememberTimePickerState(initialHour = minutes / 60, initialMinute = minutes % 60, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.reminder_select_time)) },
        text = { TimePicker(state = time) },
        confirmButton = { AppButtonText(stringResource(Res.string.ok), onClick = { onPicked(time.hour * 60 + time.minute) }) },
        dismissButton = { AppButtonText(stringResource(Res.string.cancel), onClick = onDismiss) },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
    )
}

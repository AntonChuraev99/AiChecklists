package com.antonchuraev.homesearchchecklist.feature.home.presentation.exactalarm

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.reminder_exact_alarm_denied
import aichecklists.core.designsystem.generated.resources.reminder_exact_alarm_description
import aichecklists.core.designsystem.generated.resources.reminder_exact_alarm_granted
import aichecklists.core.designsystem.generated.resources.reminder_exact_alarm_open_settings
import aichecklists.core.designsystem.generated.resources.reminder_exact_alarm_skip
import aichecklists.core.designsystem.generated.resources.reminder_exact_alarm_step1
import aichecklists.core.designsystem.generated.resources.reminder_exact_alarm_step2
import aichecklists.core.designsystem.generated.resources.reminder_exact_alarm_step3
import aichecklists.core.designsystem.generated.resources.reminder_exact_alarm_title
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButton
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonText
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AdaptiveSheetOrDialog
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** This ask or the one about full screen is up: a task sheet gives way to it, so two sheets never stack. */
val LocalReminderAskShown = compositionLocalOf { false }

/** The one window of [ExactAlarmAsk]. Mounted once, at the app root, over whatever screen the time was set on. */
@Composable
fun ExactAlarmHost(ask: ExactAlarmAsk, snackbars: SnackbarHostState) {
    val phase by ask.phase.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { ask.onResume() }

    if (phase == ExactAlarmAsk.Phase.Shown) {
        AdaptiveSheetOrDialog(onDismiss = ask::skip) {
            ExactAlarmSteps(onOpenSettings = ask::openSettings, onSkip = ask::skip)
        }
    }

    LaunchedEffect(phase) {
        val message = when (phase) {
            ExactAlarmAsk.Phase.Granted -> Res.string.reminder_exact_alarm_granted
            ExactAlarmAsk.Phase.Denied -> Res.string.reminder_exact_alarm_denied
            else -> return@LaunchedEffect
        }
        snackbars.showSnackbar(getString(message))
        ask.onResultShown()
    }
}

@Composable
internal fun ExactAlarmSteps(onOpenSettings: () -> Unit, onSkip: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = AppDimens.ScreenPaddingHorizontal)
            .padding(bottom = AppDimens.SpacingXxl),
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
    ) {
        // The sheet comes up over any screen, so it says what it is about itself.
        Text(
            text = stringResource(Res.string.reminder_exact_alarm_title),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(top = AppDimens.SpacingSm).semantics { heading() },
        )
        InstructionStep(number = 1, text = stringResource(Res.string.reminder_exact_alarm_step1))
        InstructionStep(number = 2, text = stringResource(Res.string.reminder_exact_alarm_step2))
        InstructionStep(number = 3, text = stringResource(Res.string.reminder_exact_alarm_step3))
        Text(
            text = stringResource(Res.string.reminder_exact_alarm_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = AppDimens.SpacingXs),
        )
        AppButton(
            text = stringResource(Res.string.reminder_exact_alarm_open_settings),
            onClick = onOpenSettings,
            modifier = Modifier.fillMaxWidth().testTag("exact_alarm_open_settings"),
        )
        AppButtonText(
            text = stringResource(Res.string.reminder_exact_alarm_skip),
            onClick = onSkip,
            modifier = Modifier.fillMaxWidth().testTag("exact_alarm_skip"),
        )
    }
}

/** A numbered step of the sheets that send the person to the system settings. */
@Composable
internal fun InstructionStep(number: Int, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = number.toString(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

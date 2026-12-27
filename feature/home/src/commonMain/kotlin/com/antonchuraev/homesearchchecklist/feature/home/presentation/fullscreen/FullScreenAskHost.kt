package com.antonchuraev.homesearchchecklist.feature.home.presentation.fullscreen

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.reminder_fsi_description
import aichecklists.core.designsystem.generated.resources.reminder_fsi_dont_show
import aichecklists.core.designsystem.generated.resources.reminder_fsi_open_settings
import aichecklists.core.designsystem.generated.resources.reminder_fsi_skip
import aichecklists.core.designsystem.generated.resources.reminder_fsi_step1
import aichecklists.core.designsystem.generated.resources.reminder_fsi_step2
import aichecklists.core.designsystem.generated.resources.reminder_fsi_step3
import aichecklists.core.designsystem.generated.resources.reminder_fsi_title
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButton
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonText
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AdaptiveSheetOrDialog
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.feature.home.presentation.exactalarm.InstructionStep
import org.jetbrains.compose.resources.stringResource

/** The one window of [FullScreenAsk]. Mounted once, at the app root, over whatever screen the switch is on. */
@Composable
fun FullScreenAskHost(ask: FullScreenAsk) {
    val shown by ask.shown.collectAsStateWithLifecycle()
    val dontShowAgain by ask.dontShowAgain.collectAsStateWithLifecycle()
    if (shown) {
        FullScreenIntentInstructionSheet(
            dontShowAgain = dontShowAgain,
            onDontShowAgainChanged = ask::setDontShowAgain,
            onOpenSettings = ask::openSettings,
            onSkip = ask::skip,
            onDismiss = ask::skip,
        )
    }
}

@Composable
internal fun FullScreenIntentInstructionSheet(
    dontShowAgain: Boolean,
    onDontShowAgainChanged: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onSkip: () -> Unit,
    onDismiss: () -> Unit
) {
    AdaptiveSheetOrDialog(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = AppDimens.ScreenPaddingHorizontal)
                .padding(bottom = AppDimens.SpacingXxl),
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd)
        ) {
            // In the content, not in `title`: that one is drawn in the dialog only, see ExactAlarmSteps.
            Text(
                text = stringResource(Res.string.reminder_fsi_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(top = AppDimens.SpacingSm).semantics { heading() },
            )

            // Steps
            InstructionStep(number = 1, text = stringResource(Res.string.reminder_fsi_step1))
            InstructionStep(number = 2, text = stringResource(Res.string.reminder_fsi_step2))
            InstructionStep(number = 3, text = stringResource(Res.string.reminder_fsi_step3))

            // Description
            Text(
                text = stringResource(Res.string.reminder_fsi_description),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = AppDimens.SpacingXs)
            )

            // Don't show again checkbox
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = dontShowAgain,
                    onCheckedChange = onDontShowAgainChanged
                )
                Text(
                    text = stringResource(Res.string.reminder_fsi_dont_show),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Buttons
            AppButton(
                text = stringResource(Res.string.reminder_fsi_open_settings),
                onClick = onOpenSettings,
                modifier = Modifier.fillMaxWidth()
            )
            AppButtonText(
                text = stringResource(Res.string.reminder_fsi_skip),
                onClick = onSkip,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

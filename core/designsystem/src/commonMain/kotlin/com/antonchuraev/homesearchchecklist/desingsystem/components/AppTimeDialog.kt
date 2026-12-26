package com.antonchuraev.homesearchchecklist.desingsystem.components

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.cancel
import aichecklists.core.designsystem.generated.resources.ok
import aichecklists.core.designsystem.generated.resources.reminder_select_time
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import org.jetbrains.compose.resources.stringResource

/**
 * The app's time picker dialog. 24 hours, like every time in the app. [minutes] count from midnight.
 *
 * @param problem what is wrong with the time on the clock, in words under it; "OK" waits for another one. Null = nothing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppTimeDialog(minutes: Int, onDismiss: () -> Unit, onPicked: (Int) -> Unit, problem: (Int) -> String? = { null }) {
    val time = rememberTimePickerState(initialHour = minutes / 60, initialMinute = minutes % 60, is24Hour = true)
    val chosen = time.hour * 60 + time.minute
    val said = problem(chosen)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.reminder_select_time)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                TimePicker(state = time)
                if (said != null) {
                    Text(
                        text = said,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        },
        confirmButton = { AppButtonText(stringResource(Res.string.ok), onClick = { onPicked(chosen) }, enabled = said == null) },
        dismissButton = { AppButtonText(stringResource(Res.string.cancel), onClick = onDismiss) },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
    )
}

package com.antonchuraev.homesearchchecklist.desingsystem.components

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.cancel
import aichecklists.core.designsystem.generated.resources.ok
import aichecklists.core.designsystem.generated.resources.reminder_select_time
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.stringResource

/** The app's time picker dialog. 24 hours, like every time in the app. [minutes] count from midnight. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppTimeDialog(minutes: Int, onDismiss: () -> Unit, onPicked: (Int) -> Unit) {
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

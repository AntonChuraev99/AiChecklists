package com.antonchuraev.homesearchchecklist.feature.home.presentation.question

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.inbox_reminder_time_in_past
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppTimeDialog
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderDateTimePicker
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.combinePickerResults
import kotlin.time.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import org.jetbrains.compose.resources.stringResource

/**
 * The picker of the reminder sheet: the day, then the time. Its half-made choice lives here and nowhere else.
 *
 * @param onPicked false = the time has passed: the picker stays open.
 */
@Composable
fun ReminderTimePicker(onPicked: (at: Long) -> Boolean, onDismiss: () -> Unit, now: () -> Instant = { Clock.System.now() }) {
    var day by rememberSaveable { mutableStateOf<Long?>(null) }
    // A minute may pass over an open clock: the tap on "OK" looks again.
    var late by remember { mutableStateOf(0) }
    val opened = now().toLocalDateTime(TimeZone.currentSystemDefault())
    // The Material picker counts days in UTC.
    val today = LocalDateTime(opened.date, LocalTime(0, 0)).toInstant(TimeZone.UTC).toEpochMilliseconds()
    val date = day
    if (date == null) {
        ReminderDateTimePicker(
            selectedDateMillis = null,
            minDateMillis = today,
            initialHour = FIRST_HOUR,
            isTimeInPast = false,
            onDateSelected = { day = it },
            onTimeChanged = { _, _ -> },
            onTimeSelected = { _, _ -> },
            onDismiss = onDismiss,
        )
        return
    }
    val inPast = stringResource(Res.string.inbox_reminder_time_in_past)
    AppTimeDialog(
        minutes = 60 * if (date == today) (opened.hour + 1).coerceAtMost(LAST_HOUR) else FIRST_HOUR,
        onDismiss = onDismiss,
        onPicked = { if (!onPicked(combinePickerResults(date, it / 60, it % 60))) late++ },
        problem = {
            late // read, so that a refused tap is said at once
            inPast.takeIf { _ -> combinePickerResults(date, it / 60, it % 60) <= now().toEpochMilliseconds() }
        },
    )
}

private const val FIRST_HOUR = 9
private const val LAST_HOUR = 23

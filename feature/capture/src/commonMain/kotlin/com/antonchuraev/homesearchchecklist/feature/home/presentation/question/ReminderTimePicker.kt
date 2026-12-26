package com.antonchuraev.homesearchchecklist.feature.home.presentation.question

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderDateTimePicker
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.combinePickerResults
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

/**
 * The picker of the reminder sheet: the day, then the time. Its half-made choice lives here and nowhere else.
 *
 * @param onPicked false = the time has passed: the picker stays open.
 */
@Composable
fun ReminderTimePicker(onPicked: (at: Long) -> Boolean, onDismiss: () -> Unit) {
    var day by rememberSaveable { mutableStateOf<Long?>(null) }
    var past by remember { mutableStateOf(false) }
    val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
    // The Material picker counts days in UTC.
    val today = LocalDateTime(now.date, LocalTime(0, 0)).toInstant(TimeZone.UTC).toEpochMilliseconds()
    fun isPast(date: Long, hour: Int, minute: Int) =
        combinePickerResults(date, hour, minute) <= Clock.System.now().toEpochMilliseconds()
    ReminderDateTimePicker(
        selectedDateMillis = day,
        minDateMillis = today,
        initialHour = if (day == today) (now.hour + 1).coerceAtMost(LAST_HOUR) else FIRST_HOUR,
        isTimeInPast = past,
        onDateSelected = { day = it },
        onTimeChanged = { hour, minute -> past = day?.let { isPast(it, hour, minute) } == true },
        // A minute may have passed since the wheel stopped: the button turns off instead of doing nothing.
        onTimeSelected = { hour, minute -> day?.let { past = !onPicked(combinePickerResults(it, hour, minute)) } },
        onDismiss = onDismiss,
    )
}

private const val FIRST_HOUR = 9
private const val LAST_HOUR = 23

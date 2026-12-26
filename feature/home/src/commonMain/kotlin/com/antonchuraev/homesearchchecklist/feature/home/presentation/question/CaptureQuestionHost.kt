package com.antonchuraev.homesearchchecklist.feature.home.presentation.question

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.activation_sheet_reminder_failed
import aichecklists.core.designsystem.generated.resources.chat_dispatch_already_done
import aichecklists.core.designsystem.generated.resources.due_date
import aichecklists.core.designsystem.generated.resources.night_summary_failed
import aichecklists.core.designsystem.generated.resources.plan_question_on
import aichecklists.core.designsystem.generated.resources.question_confirmed
import aichecklists.core.designsystem.generated.resources.question_saved_silent
import aichecklists.core.designsystem.generated.resources.remind_strip_date
import aichecklists.core.designsystem.generated.resources.remind_strip_tomorrow
import aichecklists.core.designsystem.generated.resources.reminder_change
import aichecklists.core.designsystem.generated.resources.reminder_when_date
import aichecklists.core.designsystem.generated.resources.reminder_when_today
import aichecklists.core.designsystem.generated.resources.reminder_when_tomorrow
import aichecklists.core.designsystem.generated.resources.undo
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppTimeDialog
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderDateTimePicker
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.combinePickerResults
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.monthAbbrRes
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.rememberNotificationPermissionController
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodayViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.getString
import kotlin.time.Clock
import kotlin.time.Instant

/** The holder's question for a page to draw; null where there is no holder (web, previews, hand-built tests). */
@Composable
internal fun rememberQuestionSlot(holder: CaptureQuestionHolder?): CaptureQuestionSlot? {
    if (holder == null) return null
    val state by holder.state.collectAsStateWithLifecycle()
    // Until it is known the block stays away: it must not come and go.
    val firstDay by holder.firstDay.collectAsStateWithLifecycle(true)
    return remember(holder, state, firstDay) {
        CaptureQuestionSlot(
            state.question, state.busy, state.picker != null, firstDay, holder::onAnswer, holder::onShown,
            state.morning, holder::onMorningAnswer, holder::onMorningShown,
        )
    }
}

/**
 * What follows an answer: the Android dialog, the confirmation with its Undo or Change, and the picker. Mounted by the
 * page on screen only, over its content; draws nothing but the pickers.
 *
 * @param offersPlan this is Home: a quiet arrival here may be asked "Send your plan at 8:00?".
 */
@Composable
internal fun CaptureQuestionHost(
    holder: CaptureQuestionHolder,
    surface: CaptureQuestionSurface,
    snackbars: SnackbarHostState,
    offersPlan: Boolean = false,
) {
    val state by holder.state.collectAsStateWithLifecycle()
    val permission = rememberNotificationPermissionController(openSettingsWhenBlocked = false, onResult = holder::onPermissionResult)

    val saved = state.saved
    LaunchedEffect(saved?.id) {
        if (saved == null || saved.asking) return@LaunchedEffect
        // The task is seen in the list before the dialog covers it.
        if (saved.ownTime) delay(OWN_TIME_PAUSE_MILLIS)
        if (holder.needsPermission(saved.id, permission.nextAction(), permission.refusedBefore())) permission.request()
    }

    LaunchedEffect(holder, snackbars) {
        holder.messages.collectLatest { message ->
            when (message) {
                CaptureQuestionMessage.Clear -> Unit // collectLatest has just taken the last one down
                CaptureQuestionMessage.Failed -> snackbars.showSnackbar(getString(Res.string.activation_sheet_reminder_failed))
                CaptureQuestionMessage.PlanFailed -> snackbars.showSnackbar(getString(Res.string.night_summary_failed))
                is CaptureQuestionMessage.PlanOn ->
                    snackbars.showSnackbar(getString(Res.string.plan_question_on, clockOf(message.minutes)))
                is CaptureQuestionMessage.AlreadyDone ->
                    snackbars.showSnackbar(getString(Res.string.chat_dispatch_already_done, message.text))
                is CaptureQuestionMessage.WithoutNotification ->
                    snackbars.showSnackbar(getString(Res.string.question_saved_silent, shortWhen(message.at)))
                is CaptureQuestionMessage.Reminding -> {
                    val action = when (message.action) {
                        CaptureQuestionMessage.Action.Undo -> Res.string.undo
                        CaptureQuestionMessage.Action.Change -> Res.string.reminder_change
                        null -> null
                    }
                    val answer = snackbars.showSnackbar(
                        message = getString(Res.string.question_confirmed, spokenWhen(message.at)),
                        actionLabel = action?.let { getString(it) },
                        duration = if (action == null) SnackbarDuration.Short else SnackbarDuration.Long,
                    )
                    if (answer == SnackbarResult.ActionPerformed) {
                        if (message.action == CaptureQuestionMessage.Action.Undo) holder.undo(message.task) else holder.change(message.task)
                    }
                }
            }
        }
    }

    if (state.picker != null) QuestionTimePicker(holder, surface)

    if (offersPlan) {
        val scope = rememberCoroutineScope()
        val dockOpen by rememberUpdatedState(surface == CaptureQuestionSurface.Dock)
        LifecycleResumeEffect(holder) {
            val settling = scope.launch {
                delay(QUIET_ARRIVAL_MILLIS)
                if (!dockOpen && snackbars.currentSnackbarData == null) holder.onHomeSettled()
            }
            onPauseOrDispose { settling.cancel() }
        }
    }
    state.morning?.takeIf { it.picking }?.let { morning ->
        AppTimeDialog(
            minutes = morning.minutes,
            onDismiss = { holder.onMorningPickerClosed(surface) },
            onPicked = { holder.onMorningPicked(it, surface) },
        )
    }
}

/** The picker of the reminder sheet: the day, then the time. Its half-made choice lives here and nowhere else. */
@Composable
private fun QuestionTimePicker(holder: CaptureQuestionHolder, surface: CaptureQuestionSurface) {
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
        initialHour = if (day == today) (now.hour + 1).coerceAtMost(LAST_HOUR) else MORNING_HOUR,
        isTimeInPast = past,
        onDateSelected = { day = it },
        onTimeChanged = { hour, minute -> past = day?.let { isPast(it, hour, minute) } == true },
        // A minute may have passed since the wheel stopped: the button turns off instead of doing nothing.
        onTimeSelected = { hour, minute -> day?.let { past = !holder.onPicked(combinePickerResults(it, hour, minute), surface) } },
        onDismiss = { holder.onPickerClosed(surface) },
    )
}

/** "today at 19:00", for the middle of a sentence. */
private suspend fun spokenWhen(at: Long): String {
    val time = TodayViewModel.formatTime(at)
    return when (val day = dayOf(at)) {
        ReminderDay.Today -> getString(Res.string.reminder_when_today, time)
        ReminderDay.Tomorrow -> getString(Res.string.reminder_when_tomorrow, time)
        is ReminderDay.On -> getString(Res.string.reminder_when_date, day.text(), time)
    }
}

/** "19:00", "tomorrow 9:00", "Jan 5, 9:00". */
private suspend fun shortWhen(at: Long): String {
    val time = TodayViewModel.formatTime(at)
    return when (val day = dayOf(at)) {
        ReminderDay.Today -> time
        ReminderDay.Tomorrow -> getString(Res.string.remind_strip_tomorrow, time)
        is ReminderDay.On -> getString(Res.string.remind_strip_date, day.text(), time)
    }
}

private fun dayOf(at: Long): ReminderDay = reminderDay(at, Clock.System.now().toEpochMilliseconds())

private suspend fun ReminderDay.On.text(): String =
    getString(Res.string.due_date, getString(monthAbbrRes(date.month.number)), date.day.toString())

/** Between a task saved with its own time and the Android dialog. */
private const val OWN_TIME_PAUSE_MILLIS = 400L

/** Home is looked at first; a hint or a sheet of its own has come up by then. */
private const val QUIET_ARRIVAL_MILLIS = 1_500L
private const val MORNING_HOUR = 9
private const val LAST_HOUR = 23

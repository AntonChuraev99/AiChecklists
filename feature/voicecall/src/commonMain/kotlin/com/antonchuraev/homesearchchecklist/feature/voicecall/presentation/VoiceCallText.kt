package com.antonchuraev.homesearchchecklist.feature.voicecall.presentation

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.chat_preview_day_month
import aichecklists.core.designsystem.generated.resources.month_april
import aichecklists.core.designsystem.generated.resources.month_august
import aichecklists.core.designsystem.generated.resources.month_december
import aichecklists.core.designsystem.generated.resources.month_february
import aichecklists.core.designsystem.generated.resources.month_january
import aichecklists.core.designsystem.generated.resources.month_july
import aichecklists.core.designsystem.generated.resources.month_june
import aichecklists.core.designsystem.generated.resources.month_march
import aichecklists.core.designsystem.generated.resources.month_may
import aichecklists.core.designsystem.generated.resources.month_november
import aichecklists.core.designsystem.generated.resources.month_october
import aichecklists.core.designsystem.generated.resources.month_september
import aichecklists.core.designsystem.generated.resources.reminder_weekday_abbr_fri
import aichecklists.core.designsystem.generated.resources.reminder_weekday_abbr_mon
import aichecklists.core.designsystem.generated.resources.reminder_weekday_abbr_sat
import aichecklists.core.designsystem.generated.resources.reminder_weekday_abbr_sun
import aichecklists.core.designsystem.generated.resources.reminder_weekday_abbr_thu
import aichecklists.core.designsystem.generated.resources.reminder_weekday_abbr_tue
import aichecklists.core.designsystem.generated.resources.reminder_weekday_abbr_wed
import aichecklists.core.designsystem.generated.resources.voice_call_action_kind_checklist_created
import aichecklists.core.designsystem.generated.resources.voice_call_action_kind_items_added
import aichecklists.core.designsystem.generated.resources.voice_call_action_kind_task_added
import aichecklists.core.designsystem.generated.resources.voice_call_action_kind_updated
import aichecklists.core.designsystem.generated.resources.voice_call_action_open_a11y
import aichecklists.core.designsystem.generated.resources.voice_call_hint_listening_first
import aichecklists.core.designsystem.generated.resources.voice_call_hint_muted
import aichecklists.core.designsystem.generated.resources.voice_call_hint_paused_background
import aichecklists.core.designsystem.generated.resources.voice_call_hint_paused_interruption
import aichecklists.core.designsystem.generated.resources.voice_call_hint_speaking_interrupt
import aichecklists.core.designsystem.generated.resources.voice_call_mark_items
import aichecklists.core.designsystem.generated.resources.voice_call_mark_new
import aichecklists.core.designsystem.generated.resources.voice_call_mark_new_list
import aichecklists.core.designsystem.generated.resources.voice_call_mark_reminder
import aichecklists.core.designsystem.generated.resources.voice_call_mark_updated
import aichecklists.core.designsystem.generated.resources.voice_call_status_connecting
import aichecklists.core.designsystem.generated.resources.voice_call_status_listening
import aichecklists.core.designsystem.generated.resources.voice_call_status_muted
import aichecklists.core.designsystem.generated.resources.voice_call_status_paused
import aichecklists.core.designsystem.generated.resources.voice_call_status_reconnecting
import aichecklists.core.designsystem.generated.resources.voice_call_status_speaking
import aichecklists.core.designsystem.generated.resources.voice_call_status_thinking
import aichecklists.core.designsystem.generated.resources.voice_call_status_thinking_slow
import aichecklists.core.designsystem.generated.resources.voice_call_status_thinking_very_slow
import aichecklists.core.designsystem.generated.resources.voice_call_tool_adding_tasks
import aichecklists.core.designsystem.generated.resources.voice_call_tool_creating_checklist
import aichecklists.core.designsystem.generated.resources.voice_call_tool_searching
import aichecklists.core.designsystem.generated.resources.voice_call_undo_done
import aichecklists.core.designsystem.generated.resources.voice_call_undo_failed
import aichecklists.core.designsystem.generated.resources.voice_call_undo_gone
import aichecklists.core.designsystem.generated.resources.voice_call_undo_running
import androidx.compose.runtime.Composable
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.OrbMode
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** StatusTitle per phase (DESIGN_SPEC §3). */
@Composable
internal fun statusTitle(phase: VoiceCallPhaseUi): String = stringResource(
    when (phase) {
        VoiceCallPhaseUi.Connecting -> Res.string.voice_call_status_connecting
        is VoiceCallPhaseUi.Listening -> Res.string.voice_call_status_listening
        is VoiceCallPhaseUi.Thinking -> when (phase.delay) {
            VoiceThinkingDelayUi.Slow -> Res.string.voice_call_status_thinking_slow
            VoiceThinkingDelayUi.VerySlow -> Res.string.voice_call_status_thinking_very_slow
            VoiceThinkingDelayUi.Normal -> when (phase.tool) {
                VoiceToolStatusUi.CreatingChecklist -> Res.string.voice_call_tool_creating_checklist
                VoiceToolStatusUi.AddingTasks -> Res.string.voice_call_tool_adding_tasks
                VoiceToolStatusUi.Searching -> Res.string.voice_call_tool_searching
                null -> Res.string.voice_call_status_thinking
            }
        }
        VoiceCallPhaseUi.Speaking -> Res.string.voice_call_status_speaking
        VoiceCallPhaseUi.Muted -> Res.string.voice_call_status_muted
        is VoiceCallPhaseUi.Reconnecting -> Res.string.voice_call_status_reconnecting
        is VoiceCallPhaseUi.Paused -> Res.string.voice_call_status_paused
    },
)

/** StatusHint, or `null` when the phase has none. The layout budget may still drop it. */
@Composable
internal fun statusHint(state: VoiceCallUiState.InCall): String? = when (val phase = state.phase) {
    is VoiceCallPhaseUi.Listening ->
        if (state.firstTurn && !phase.hearing) stringResource(Res.string.voice_call_hint_listening_first) else null
    VoiceCallPhaseUi.Speaking ->
        if (state.interruptible) stringResource(Res.string.voice_call_hint_speaking_interrupt) else null
    VoiceCallPhaseUi.Muted -> stringResource(Res.string.voice_call_hint_muted)
    is VoiceCallPhaseUi.Paused -> stringResource(
        when (phase.reason) {
            VoicePauseReasonUi.Background -> Res.string.voice_call_hint_paused_background
            VoicePauseReasonUi.SystemInterruption -> Res.string.voice_call_hint_paused_interruption
        },
    )
    else -> null
}

/**
 * The short highlighted result on a card: "New", "New list", "+5", "Updated", the time of a reminder
 * ("Fri 20:00"), or where its undo stands.
 */
@Composable
internal fun actionMark(action: VoiceActionUi): String =
    undoStatus(action.undo) ?: action.reminder?.let { reminderMark(it) } ?: kindMark(action)

/** `null` while nothing was asked: the card then says what the call did. */
@Composable
private fun undoStatus(undo: VoiceUndoUi?): String? = when (undo) {
    null, VoiceUndoUi.Available -> null
    VoiceUndoUi.InProgress -> stringResource(Res.string.voice_call_undo_running)
    VoiceUndoUi.Done -> stringResource(Res.string.voice_call_undo_done)
    VoiceUndoUi.Gone -> stringResource(Res.string.voice_call_undo_gone)
    VoiceUndoUi.Failed -> stringResource(Res.string.voice_call_undo_failed)
}

/** 24-hour clock, as everywhere in the app; a date replaces the weekday past the coming week. */
@Composable
private fun reminderMark(at: VoiceReminderUi): String {
    val day = if (at.withinWeek) {
        stringResource(weekdayShort(at.isoDayOfWeek))
    } else {
        stringResource(Res.string.chat_preview_day_month, stringResource(monthName(at.month)), at.dayOfMonth.toString())
    }
    val clock = at.hour.toString().padStart(2, '0') + ":" + at.minute.toString().padStart(2, '0')
    return stringResource(Res.string.voice_call_mark_reminder, day, clock)
}

private fun weekdayShort(isoDay: Int): StringResource = when (isoDay) {
    1 -> Res.string.reminder_weekday_abbr_mon
    2 -> Res.string.reminder_weekday_abbr_tue
    3 -> Res.string.reminder_weekday_abbr_wed
    4 -> Res.string.reminder_weekday_abbr_thu
    5 -> Res.string.reminder_weekday_abbr_fri
    6 -> Res.string.reminder_weekday_abbr_sat
    else -> Res.string.reminder_weekday_abbr_sun
}

private fun monthName(month: Int): StringResource = when (month) {
    1 -> Res.string.month_january
    2 -> Res.string.month_february
    3 -> Res.string.month_march
    4 -> Res.string.month_april
    5 -> Res.string.month_may
    6 -> Res.string.month_june
    7 -> Res.string.month_july
    8 -> Res.string.month_august
    9 -> Res.string.month_september
    10 -> Res.string.month_october
    11 -> Res.string.month_november
    else -> Res.string.month_december
}

@Composable
private fun kindMark(action: VoiceActionUi): String = when (action.kind) {
    VoiceActionKind.ChecklistCreated -> stringResource(Res.string.voice_call_mark_new_list)
    VoiceActionKind.TaskAdded -> stringResource(Res.string.voice_call_mark_new)
    VoiceActionKind.ItemsAdded -> stringResource(Res.string.voice_call_mark_items, action.itemsCount ?: 1)
    VoiceActionKind.Updated -> stringResource(Res.string.voice_call_mark_updated)
}

/** What happened in full words, for TalkBack. */
@Composable
internal fun actionKindLabel(action: VoiceActionUi): String {
    val extra = listOfNotNull(action.reminder?.let { reminderMark(it) }, undoStatus(action.undo))
    return (listOf(kindSentence(action)) + extra).joinToString(". ")
}

@Composable
private fun kindSentence(action: VoiceActionUi): String = when (action.kind) {
    VoiceActionKind.ChecklistCreated -> stringResource(Res.string.voice_call_action_kind_checklist_created)
    VoiceActionKind.TaskAdded -> stringResource(Res.string.voice_call_action_kind_task_added)
    VoiceActionKind.ItemsAdded -> {
        val count = action.itemsCount ?: 1
        pluralStringResource(Res.plurals.voice_call_action_kind_items_added, count, count, action.title)
    }
    VoiceActionKind.Updated -> stringResource(Res.string.voice_call_action_kind_updated)
}

/** «Создал чек-лист. Открыть «Поездка». Звонок завершится» — the card's merged TalkBack label. */
@Composable
internal fun actionA11yLabel(action: VoiceActionUi, kindLabel: String): String =
    if (action.checklistId != null) {
        kindLabel + ". " + stringResource(Res.string.voice_call_action_open_a11y, action.title)
    } else {
        "$kindLabel. ${action.title}"
    }

internal fun orbMode(phase: VoiceCallPhaseUi): OrbMode = when (phase) {
    VoiceCallPhaseUi.Connecting -> OrbMode.Breath
    is VoiceCallPhaseUi.Listening -> if (phase.hearing) OrbMode.Listen1 else OrbMode.Listen0
    is VoiceCallPhaseUi.Thinking -> OrbMode.Think
    VoiceCallPhaseUi.Speaking -> OrbMode.Speak
    VoiceCallPhaseUi.Muted -> OrbMode.Muted
    is VoiceCallPhaseUi.Reconnecting -> OrbMode.Dim
    is VoiceCallPhaseUi.Paused -> OrbMode.Paused
}

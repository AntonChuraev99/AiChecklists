package com.antonchuraev.homesearchchecklist.feature.home.presentation.create

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.create_setting_reminder_none
import aichecklists.core.designsystem.generated.resources.due_planner_repeat_off
import aichecklists.core.designsystem.generated.resources.due_preset_in_1_hour
import aichecklists.core.designsystem.generated.resources.due_preset_next_week
import aichecklists.core.designsystem.generated.resources.due_preset_tomorrow
import aichecklists.core.designsystem.generated.resources.due_preset_tonight
import aichecklists.core.designsystem.generated.resources.due_preset_weekend
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.DuePlannerPanel
import com.antonchuraev.homesearchchecklist.desingsystem.components.DuePresetCell
import com.antonchuraev.homesearchchecklist.desingsystem.components.DuePresetId
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.DueLabelForm
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.label
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.resolveDueLabel
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.resolveRepeatSummaryLabel
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.resolveRepeatWithTimeLabel
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.smartadd.resolveChipLabel
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

/** The planner under the "when" chips: the grid of offers, time and repeat. Its calendar chip closes it. Every capture dock mounts it. */
@Composable
fun DraftDuePlanner(
    draft: TaskDraft,
    due: DraftDueUiState,
    onIntent: (DraftDueIntent) -> Unit,
    nowMillis: Long,
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
    horizontalPadding: Dp = AppDimens.ScreenPaddingHorizontal,
) {
    val now = Instant.fromEpochMilliseconds(nowMillis)
    val resolvedDueAt = draft.resolveReminderAtNow(now, timeZone)
    val labels = duePresetLabels()
    val available = availablePresets(now, timeZone)
    val appliedId = draft.reminderPreset?.takeIf { draft.typedOverChip() == null }?.toDuePresetId()
    val cells = available.mapNotNull { preset ->
        val id = preset.toDuePresetId() ?: return@mapNotNull null
        DuePresetCell(
            id = id,
            label = labels.getValue(id),
            timeLabel = dueTimeLabel(id, computePresetReminderAt(preset, now, timeZone), nowMillis, timeZone),
        )
    }
    DuePlannerPanel(
        expanded = due.plannerExpanded,
        cells = cells,
        // The GRID is the editor, so the current answer is visible in it — the "exactly one
        // visual answer" rule applies to the RAIL, where the lead chip already states it.
        selectedPreset = appliedId,
        timeValueLabel = resolvedDueAt
            ?.let { dueTimeLabel(appliedId, it, nowMillis, timeZone) }
            ?: stringResource(Res.string.create_setting_reminder_none),
        repeatValueLabel = draft.repeat
            ?.let { resolveRepeatSummaryLabel(it) }
            ?: stringResource(Res.string.due_planner_repeat_off),
        onPresetClick = { onIntent(DraftDueIntent.OnPresetClick(it)) },
        onPickDateClick = { onIntent(DraftDueIntent.OnPickDateClick) },
        onTimeClick = { onIntent(DraftDueIntent.OnTimeClick) },
        onRepeatClick = { onIntent(DraftDueIntent.OnRepeatClick) },
        onDoneClick = null,
        horizontalPadding = horizontalPadding,
    )
}

/**
 * The dock's single answer to "when", already localised — or `null` when there is none.
 *
 * Priority, and every step of it is load-bearing:
 *  1. a staged REPEAT. It is reachable from the planner now, and a saved rule that showed nowhere
 *     would be a control that swallows its tap. It cannot coexist with the others — `withRepeat` and
 *     `withCustomReminder` each clear the other — so this branch never hides a competing answer.
 *  2. the resolved one-shot date — which, since Smart-Add was wired to the dock on 2026-08-19, is
 *     ALSO where a recognised phrase arrives: `resolveReminderAtNow` falls back to the token's own
 *     instant, so a typed "tomorrow at 7" reaches this branch and is formatted by the same
 *     formatter as a tapped preset. That is the point — the chip and the send path read one
 *     function, so what is shown and what is written cannot disagree.
 *  3. the Smart-Add token's own display string. A fallback for a token that carries no resolvable
 *     instant, which today's parser barely produces; branch 2 catches the rest.
 */
@Composable
fun dueLeadLabel(
    draft: TaskDraft,
    resolvedDueAt: Long?,
    nowMillis: Long,
    timeZone: TimeZone,
): String? {
    draft.repeat?.let { return resolveRepeatWithTimeLabel(it) }
    if (resolvedDueAt != null) {
        return resolveDueLabel(
            reminderAt = resolvedDueAt,
            repeatRule = null,
            nowMillis = nowMillis,
            timeZone = timeZone,
        )?.label()
    }
    return draft.parsedToken?.let { resolveChipLabel(it.display) }
}

/**
 * The time under a planner cell: bare "19:00" while the day is obvious from the label above it,
 * the full relative form ("Tomorrow 19:00", "Sat 10:00", "Sep 14") once it is not.
 *
 * Built from [resolveDueLabel] rather than from a local formatter so the vocabulary and the
 * day-before-month order stay the translation team's decision, in one place, for the whole app.
 *
 * ## The day word is dropped only by the cell that already said it
 * [id] is what makes that decidable, and it is not decoration. "Tonight" rolls over: past
 * [EVENING_HOUR] the preset resolves to TOMORROW 19:00 (`TaskDraft.computePresetReminderAt`). With
 * the day word stripped from every Tomorrow form alike, the 20:30 cell read
 *
 * ```
 * Tonight
 * 19:00
 * ```
 *
 * for a moment 22.5 hours away — and one tap later the lead chip corrected itself to "Tomorrow
 * 19:00", so the panel contradicted its own result (UI audit, 2026-08-19). Only the cell LABELLED
 * tomorrow may drop the word tomorrow.
 */
@Composable
private fun dueTimeLabel(
    id: DuePresetId?,
    atMillis: Long,
    nowMillis: Long,
    timeZone: TimeZone,
): String {
    val form = resolveDueLabel(
        reminderAt = atMillis,
        repeatRule = null,
        nowMillis = nowMillis,
        timeZone = timeZone,
    )?.form
    return when (form) {
        // Nothing in this set resolves to a same-day moment other than the one whose label says so.
        is DueLabelForm.Today -> form.time
        is DueLabelForm.Tomorrow ->
            if (id == DuePresetId.TOMORROW) form.time else form.label()
        null -> ""
        else -> form.label()
    }
}

/** The SHORT preset copy — see the `due_preset_*` note in `strings.xml` for why it is its own set. */
@Composable
private fun duePresetLabels(): Map<DuePresetId, String> = mapOf(
    DuePresetId.TONIGHT to stringResource(Res.string.due_preset_tonight),
    DuePresetId.TOMORROW to stringResource(Res.string.due_preset_tomorrow),
    DuePresetId.WEEKEND to stringResource(Res.string.due_preset_weekend),
    DuePresetId.IN_1_HOUR to stringResource(Res.string.due_preset_in_1_hour),
    DuePresetId.NEXT_WEEK to stringResource(Res.string.due_preset_next_week),
)

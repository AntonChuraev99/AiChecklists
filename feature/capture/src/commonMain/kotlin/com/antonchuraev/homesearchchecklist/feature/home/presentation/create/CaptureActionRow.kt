package com.antonchuraev.homesearchchecklist.feature.home.presentation.create

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.analyze_source_link_short
import aichecklists.core.designsystem.generated.resources.analyze_source_photo
import aichecklists.core.designsystem.generated.resources.analyze_source_text_file_short
import aichecklists.core.designsystem.generated.resources.analyze_source_voice
import aichecklists.core.designsystem.generated.resources.capture_ask_gisti
import aichecklists.core.designsystem.generated.resources.capture_ask_gisti_a11y
import aichecklists.core.designsystem.generated.resources.capture_picker_title
import aichecklists.core.designsystem.generated.resources.capture_project_a11y
import aichecklists.core.designsystem.generated.resources.capture_sources_inline
import aichecklists.core.designsystem.generated.resources.create_project_title
import aichecklists.core.designsystem.generated.resources.due_planner_pick_date
import aichecklists.core.designsystem.generated.resources.due_preset_tomorrow
import aichecklists.core.designsystem.generated.resources.due_preset_tonight
import aichecklists.core.designsystem.generated.resources.due_rail_clear_a11y
import aichecklists.core.designsystem.generated.resources.due_rail_clear_repeat_a11y
import aichecklists.core.designsystem.generated.resources.due_rail_collapsed_a11y
import aichecklists.core.designsystem.generated.resources.due_rail_expanded_a11y
import aichecklists.core.designsystem.generated.resources.item_create_chip_important
import aichecklists.core.designsystem.generated.resources.smart_add_chip_today
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyzeInputKind
import com.antonchuraev.homesearchchecklist.core.common.api.currentTimeMillis
import com.antonchuraev.homesearchchecklist.desingsystem.components.CaptureChip
import com.antonchuraev.homesearchchecklist.desingsystem.components.CaptureChipStrip
import com.antonchuraev.homesearchchecklist.desingsystem.components.CaptureImportantChip
import com.antonchuraev.homesearchchecklist.desingsystem.components.ProjectMark
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloud
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiIcons
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AdaptiveSheetOrDialog
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.checklistDisplayName
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.TaskSheetIcons
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

/** Where a captured task goes: what the dock's project chip and its picker need to draw a project. */
data class CaptureTarget(
    val checklistId: Long,
    val title: String,
    val isInbox: Boolean = false,
    val colorIndex: Int? = null,
    val emoji: String? = null,
)

/**
 * The "when" chips of the light dock: Today (this evening, after noon), Tomorrow and the calendar. A chosen
 * date takes the place of both days, with its time and a cross; the calendar always stays, for any other one.
 *
 * @param expanded the planner is open under the strip, and the calendar closes it; null = the date opens elsewhere.
 * @param onClear null = the date comes from the typed words, the cross could not take it back.
 */
@Composable
fun CaptureWhenChips(
    draft: TaskDraft,
    onPreset: (ItemCreateReminderPreset) -> Unit,
    onOpen: () -> Unit,
    onClear: (() -> Unit)?,
    nowMillis: Long,
    expanded: Boolean? = null,
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
) {
    val now = Instant.fromEpochMilliseconds(nowMillis)
    val dueAt = draft.resolveReminderAtNow(now, timeZone)
    val answer = dueLeadLabel(draft, dueAt, nowMillis, timeZone)
    val place = captureAnswerPlace(hasAnswer = answer != null, repeats = draft.repeat != null, dueAt, now, timeZone)
    val state = expanded?.let { stringResource(if (it) Res.string.due_rail_expanded_a11y else Res.string.due_rail_collapsed_a11y) }
    val clearLabel = stringResource(if (draft.repeat != null) Res.string.due_rail_clear_repeat_a11y else Res.string.due_rail_clear_a11y)

    @Composable
    fun Answer(tag: String) = CaptureChip(
        label = answer,
        onClick = onOpen,
        tag = tag,
        active = true,
        state = state,
        icon = Icons.Outlined.CalendarMonth.takeIf { place == CaptureAnswerPlace.Calendar },
        onClear = onClear,
        clearLabel = clearLabel,
    )

    val today = todayPreset(now, timeZone)
    when {
        place == CaptureAnswerPlace.Today -> Answer("capture_today")
        answer == null && today != null -> CaptureChip(
            label = stringResource(if (saysTonight(today, now, timeZone)) Res.string.due_preset_tonight else Res.string.smart_add_chip_today),
            onClick = { onPreset(today) },
            tag = "capture_today",
        )
    }
    when {
        place == CaptureAnswerPlace.Tomorrow -> Answer("capture_tomorrow")
        answer == null -> CaptureChip(
            label = stringResource(Res.string.due_preset_tomorrow),
            onClick = { onPreset(ItemCreateReminderPreset.TOMORROW_MORNING) },
            tag = "capture_tomorrow",
        )
    }
    when {
        place == CaptureAnswerPlace.Calendar -> Answer("capture_calendar")
        else -> CaptureChip(
            label = null,
            description = stringResource(Res.string.due_planner_pick_date),
            icon = Icons.Outlined.CalendarMonth,
            state = state,
            active = expanded == true,
            onClick = onOpen,
            tag = "capture_calendar",
        )
    }
}

/** Which "when" chip shows the task's date; a repeat and any day past tomorrow stand on the calendar. */
enum class CaptureAnswerPlace { None, Today, Tomorrow, Calendar }

fun captureAnswerPlace(
    hasAnswer: Boolean,
    repeats: Boolean,
    dueAt: Long?,
    now: Instant,
    timeZone: TimeZone,
): CaptureAnswerPlace {
    if (!hasAnswer) return CaptureAnswerPlace.None
    if (repeats || dueAt == null) return CaptureAnswerPlace.Calendar
    val today = now.toLocalDateTime(timeZone).date
    return when (Instant.fromEpochMilliseconds(dueAt).toLocalDateTime(timeZone).date) {
        today -> CaptureAnswerPlace.Today
        today.plus(1, DateTimeUnit.DAY) -> CaptureAnswerPlace.Tomorrow
        else -> CaptureAnswerPlace.Calendar
    }
}

/** What "Today" means at [now]: this evening, an hour from now once the evening has begun, nothing near midnight. */
fun todayPreset(now: Instant, timeZone: TimeZone): ItemCreateReminderPreset? {
    val today = now.toLocalDateTime(timeZone).date
    return listOf(ItemCreateReminderPreset.TONIGHT, ItemCreateReminderPreset.ONE_HOUR).firstOrNull { preset ->
        Instant.fromEpochMilliseconds(computePresetReminderAt(preset, now, timeZone)).toLocalDateTime(timeZone).date == today
    }
}

/** In the afternoon "Today" is the evening, and says so; the time is the same preset. */
internal fun saysTonight(preset: ItemCreateReminderPreset, now: Instant, timeZone: TimeZone): Boolean =
    preset == ItemCreateReminderPreset.TONIGHT && now.toLocalDateTime(timeZone).hour >= NOON

private const val NOON = 12

/**
 * The line under the field for the tabs (Inbox, My day, Calendar) and the planner it opens. The project
 * screen has its own set of chips, see `DetailCaptureDock`.
 *
 * @param onAskGisti closes the dock and hands the text to the chat; null hides the chip.
 * @param onSource the four doors into Analyze: another way to fill the field, gone once there is text.
 */
@Composable
fun CaptureChips(
    draft: TaskDraft,
    due: DraftDueUiState,
    onDue: (DraftDueIntent) -> Unit,
    onImportant: () -> Unit,
    target: CaptureTarget?,
    onTarget: () -> Unit,
    onAskGisti: (() -> Unit)?,
    onSource: (AnalyzeInputKind) -> Unit,
    nowMillis: Long = currentTimeMillis(),
) {
    CaptureChipStrip {
        CaptureWhenChips(
            draft = draft,
            onPreset = { preset -> preset.toDuePresetId()?.let { onDue(DraftDueIntent.OnPresetClick(it)) } },
            onOpen = { onDue(DraftDueIntent.OnLeadClick) },
            onClear = { onDue(DraftDueIntent.OnClearDate) },
            nowMillis = nowMillis,
            expanded = due.plannerExpanded,
        )
        if (target != null) CaptureProjectChip(target, onTarget)
        CaptureStar(draft.important, onImportant)
        if (due.plannerExpanded) return@CaptureChipStrip
        if (onAskGisti != null) CaptureAskChip(aboutText = draft.text.isNotBlank(), onClick = onAskGisti)
        if (draft.text.isBlank()) CaptureSources(onSource)
    }
    DraftDuePlanner(
        draft = draft,
        due = due,
        onIntent = onDue,
        nowMillis = nowMillis,
        horizontalPadding = AppDimens.SpacingMd,
    )
}

@Composable
fun CaptureStar(selected: Boolean, onClick: () -> Unit) = CaptureImportantChip(
    selected = selected,
    label = stringResource(Res.string.item_create_chip_important),
    onClick = onClick,
    icon = TaskSheetIcons.Star,
    iconOn = TaskSheetIcons.StarFilled,
)

@Composable
fun CaptureAskChip(aboutText: Boolean, onClick: () -> Unit) {
    val label = stringResource(Res.string.capture_ask_gisti)
    CaptureChip(
        label = label,
        description = if (aboutText) stringResource(Res.string.capture_ask_gisti_a11y) else label,
        mark = { GistiCloud(width = 24.dp) },
        onClick = onClick,
        tag = CaptureAskGistiTag,
    )
}

/** The project the next task goes to; a tap opens [CaptureProjectPicker]. */
@Composable
fun CaptureProjectChip(target: CaptureTarget, onClick: () -> Unit) {
    val name = checklistDisplayName(target.title, target.isInbox)
    CaptureChip(
        label = name,
        description = stringResource(Res.string.capture_project_a11y, name),
        mark = { CaptureTargetMark(target, size = 20.dp) },
        onClick = onClick,
        tag = CaptureProjectChipTag,
    )
}

/** Mark of a target: the inbox glyph, or the project's own colour and emoji. */
@Composable
private fun CaptureTargetMark(target: CaptureTarget, size: Dp = 24.dp) {
    if (target.isInbox) {
        Icon(
            imageVector = Icons.Outlined.Inbox,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(size),
        )
    } else {
        ProjectMark(
            colorIndex = target.colorIndex,
            emoji = target.emoji,
            autoKey = target.checklistId,
            size = size,
            showAuto = true,
        )
    }
}

/**
 * The project picker of the capture dock and of "Move to project": one list, one look.
 *
 * The heading is part of the content because `AdaptiveSheetOrDialog` draws its `title` only in the
 * dialog branch, and a phone user would get a bare list of names.
 *
 * @param selectedId the current target, ticked; null for a move, where nothing is chosen yet.
 * @param empty what to say when there is nothing to choose from.
 * @param onCreate the "New project" row at the end; null = no such row.
 */
@Composable
fun CaptureProjectPicker(
    targets: List<CaptureTarget>,
    onSelect: (Long) -> Unit,
    onDismiss: () -> Unit,
    title: String = stringResource(Res.string.capture_picker_title),
    selectedId: Long? = null,
    empty: String? = null,
    onCreate: (() -> Unit)? = null,
) {
    AdaptiveSheetOrDialog(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.ScreenPaddingHorizontal)
                .navigationBarsPadding(),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = AppDimens.SpacingSm)
                    .semantics { heading() },
            )
            HorizontalDivider()
            if (targets.isEmpty() && empty != null) {
                Text(
                    text = empty,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(vertical = AppDimens.SpacingLg),
                )
            }
            targets.forEach { target ->
                val chosen = target.checklistId == selectedId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = AppDimens.MinTouchTarget)
                        .clickable { onSelect(target.checklistId) }
                        .semantics { if (selectedId != null) selected = chosen }
                        .padding(vertical = AppDimens.SpacingMd),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
                ) {
                    CaptureTargetMark(target)
                    Text(
                        text = checklistDisplayName(target.title, target.isInbox),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (chosen) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
            if (onCreate != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(PickerCreateProjectTag)
                        .heightIn(min = AppDimens.MinTouchTarget)
                        .clickable(role = Role.Button, onClick = onCreate)
                        .padding(vertical = AppDimens.SpacingMd),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                    Text(
                        text = stringResource(Res.string.create_project_title),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

/** "Or a list from" and the four Analyze doors, the end of the strip. */
@Composable
private fun CaptureSources(onSelect: (AnalyzeInputKind) -> Unit) {
    Text(
        text = stringResource(Res.string.capture_sources_inline),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        modifier = Modifier.padding(horizontal = AppDimens.SpacingXs),
    )
    SourceChip(GistiIcons.Photo, stringResource(Res.string.analyze_source_photo), AnalyzeInputKind.PHOTO, onSelect)
    SourceChip(GistiIcons.File, stringResource(Res.string.analyze_source_text_file_short), AnalyzeInputKind.PDF, onSelect)
    SourceChip(GistiIcons.Link, stringResource(Res.string.analyze_source_link_short), AnalyzeInputKind.WEB_LINK, onSelect)
    SourceChip(GistiIcons.Mic, stringResource(Res.string.analyze_source_voice), AnalyzeInputKind.VOICE, onSelect)
}

@Composable
private fun SourceChip(icon: ImageVector, label: String, kind: AnalyzeInputKind, onSelect: (AnalyzeInputKind) -> Unit) =
    CaptureChip(label = label, icon = icon, onClick = { onSelect(kind) }, tag = "capture_source_${kind.name.lowercase()}")

const val PickerCreateProjectTag = "picker_create_project"
const val CaptureProjectChipTag = "capture_project_chip"
const val CaptureAskGistiTag = "capture_ask_gisti"

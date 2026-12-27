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
import aichecklists.core.designsystem.generated.resources.detail_open_chat_action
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppSectionHeader
import com.antonchuraev.homesearchchecklist.desingsystem.components.CaptureChip
import com.antonchuraev.homesearchchecklist.desingsystem.components.CaptureChipDivider
import com.antonchuraev.homesearchchecklist.desingsystem.components.CaptureChipGroup
import com.antonchuraev.homesearchchecklist.desingsystem.components.CaptureChipShape
import com.antonchuraev.homesearchchecklist.desingsystem.components.CaptureChipStrip
import com.antonchuraev.homesearchchecklist.desingsystem.components.CaptureImportantChip
import com.antonchuraev.homesearchchecklist.desingsystem.components.GroupPosition
import com.antonchuraev.homesearchchecklist.desingsystem.components.ProjectMark
import com.antonchuraev.homesearchchecklist.desingsystem.components.StartActionRow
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

/** Where a captured task goes: what the mark in the dock's field and its picker need to draw a project. */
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
 * @param grouped the chips are the segments of one pill, "when" at a glance; false = chips among other chips.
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
    grouped: Boolean = false,
) {
    if (grouped) {
        CaptureChipGroup { WhenChips(draft, onPreset, onOpen, onClear, nowMillis, expanded, timeZone, grouped = true) }
    } else {
        WhenChips(draft, onPreset, onOpen, onClear, nowMillis, expanded, timeZone, grouped = false)
    }
}

@Composable
private fun WhenChips(
    draft: TaskDraft,
    onPreset: (ItemCreateReminderPreset) -> Unit,
    onOpen: () -> Unit,
    onClear: (() -> Unit)?,
    nowMillis: Long,
    expanded: Boolean?,
    timeZone: TimeZone,
    grouped: Boolean,
) {
    val now = Instant.fromEpochMilliseconds(nowMillis)
    val dueAt = draft.resolveReminderAtNow(now, timeZone)
    val answer = dueLeadLabel(draft, dueAt, nowMillis, timeZone)
    val place = captureAnswerPlace(hasAnswer = answer != null, repeats = draft.repeat != null, dueAt, now, timeZone)
    val state = expanded?.let { stringResource(if (it) Res.string.due_rail_expanded_a11y else Res.string.due_rail_collapsed_a11y) }
    val clearLabel = stringResource(if (draft.repeat != null) Res.string.due_rail_clear_repeat_a11y else Res.string.due_rail_clear_a11y)

    val today = todayPreset(now, timeZone)
    val hasToday = place == CaptureAnswerPlace.Today || (answer == null && today != null)
    val hasTomorrow = place == CaptureAnswerPlace.Tomorrow || answer == null
    fun shape(first: Boolean, last: Boolean) = when {
        !grouped || (first && last) -> CaptureChipShape.Pill
        first -> CaptureChipShape.Start
        last -> CaptureChipShape.End
        else -> CaptureChipShape.Middle
    }

    @Composable
    fun Answer(tag: String, shape: CaptureChipShape) = CaptureChip(
        label = answer,
        onClick = onOpen,
        tag = tag,
        active = true,
        state = state,
        icon = Icons.Outlined.CalendarMonth.takeIf { place == CaptureAnswerPlace.Calendar },
        onClear = onClear,
        clearLabel = clearLabel,
        shape = shape,
    )

    when {
        place == CaptureAnswerPlace.Today -> Answer("capture_today", shape(first = true, last = false))
        answer == null && today != null -> CaptureChip(
            label = stringResource(if (saysTonight(today, now, timeZone)) Res.string.due_preset_tonight else Res.string.smart_add_chip_today),
            onClick = { onPreset(today) },
            tag = "capture_today",
            shape = shape(first = true, last = false),
        )
    }
    if (grouped && hasToday && hasTomorrow) CaptureChipDivider()
    when {
        place == CaptureAnswerPlace.Tomorrow -> Answer("capture_tomorrow", shape(first = true, last = false))
        answer == null -> CaptureChip(
            label = stringResource(Res.string.due_preset_tomorrow),
            onClick = { onPreset(ItemCreateReminderPreset.TOMORROW_MORNING) },
            tag = "capture_tomorrow",
            shape = shape(first = !hasToday, last = false),
        )
    }
    // Two segments of one fill need a line; a chosen date beside the calendar, or an open planner, does not.
    if (grouped && (hasToday || hasTomorrow) && (answer != null) == (expanded == true)) CaptureChipDivider(active = answer != null)
    when {
        place == CaptureAnswerPlace.Calendar -> Answer("capture_calendar", shape(first = true, last = true))
        else -> CaptureChip(
            label = null,
            description = stringResource(Res.string.due_planner_pick_date),
            icon = Icons.Outlined.CalendarMonth,
            state = state,
            active = expanded == true,
            onClick = onOpen,
            tag = "capture_calendar",
            shape = shape(first = !hasToday && !hasTomorrow, last = true),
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
 * The line under the field for the tabs (Inbox, My day, Calendar) and onboarding, and the planner it opens.
 * The project screen has its own set of chips, see `DetailCaptureDock`.
 *
 * Only three things stand here, each with its own look, and all of them in sight without scrolling: "when" is
 * one pill, "important" and Gisti are two circles at the far end. Eleven equal white chips in a scroll
 * (project, "Ask", "Or a list from" and four sources among them) read as a jumble (owner, 2026-12-27): where
 * the task goes is now [CaptureProjectLead] in the field, the sources are in [CaptureGistiSheet].
 *
 * @param onGistiSheet opens [CaptureGistiSheet], with a text in the field and without one: a circle with no words
 *   must not send a paid request by itself. Null = no cloud (onboarding).
 */
@Composable
fun CaptureChips(
    draft: TaskDraft,
    due: DraftDueUiState,
    onDue: (DraftDueIntent) -> Unit,
    onImportant: () -> Unit,
    onGistiSheet: (() -> Unit)?,
    nowMillis: Long = currentTimeMillis(),
) {
    CaptureChipStrip(
        end = {
            CaptureStar(draft.important, CaptureChipShape.Circle, onImportant)
            if (onGistiSheet != null) CaptureCloud(onGistiSheet)
        },
    ) {
        CaptureWhenChips(
            draft = draft,
            onPreset = { preset -> preset.toDuePresetId()?.let { onDue(DraftDueIntent.OnPresetClick(it)) } },
            onOpen = { onDue(DraftDueIntent.OnLeadClick) },
            onClear = { onDue(DraftDueIntent.OnClearDate) },
            nowMillis = nowMillis,
            expanded = due.plannerExpanded,
            grouped = true,
        )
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
fun CaptureStar(selected: Boolean, shape: CaptureChipShape = CaptureChipShape.Pill, onClick: () -> Unit) = CaptureImportantChip(
    selected = selected,
    label = stringResource(Res.string.item_create_chip_important),
    onClick = onClick,
    icon = TaskSheetIcons.Star,
    iconOn = TaskSheetIcons.StarFilled,
    shape = shape,
)

/** Gisti as a circle: opens [CaptureGistiSheet], and says the same to a screen reader whatever the field holds. */
@Composable
private fun CaptureCloud(onClick: () -> Unit) = CaptureChip(
    label = null,
    description = stringResource(Res.string.detail_open_chat_action),
    mark = { GistiCloud(width = 24.dp) },
    onClick = onClick,
    tag = CaptureAskGistiTag,
    shape = CaptureChipShape.Circle,
)

/** "Ask" as a chip with its word, for the project screen's strip. */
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

/** The project the next task goes to, at the start of the dock's field; a tap opens [CaptureProjectPicker]. */
@Composable
fun CaptureProjectLead(target: CaptureTarget, onClick: () -> Unit) {
    val name = stringResource(Res.string.capture_project_a11y, checklistDisplayName(target.title, target.isInbox))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
            .testTag(CaptureProjectChipTag)
            .size(AppDimens.MinTouchTarget)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = name },
    ) {
        CaptureTargetMark(target, size = if (target.isInbox) 22.dp else 24.dp)
        Icon(
            imageVector = Icons.Filled.ArrowDropDown,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * What the cloud offers: the chat, or a list made from a photo, a file, a link or a voice note. Each row closes
 * the sheet first. The host mounts it beside [CaptureProjectPicker] and keeps the dock's `inputSuspended` on
 * while it is open, so the keyboard comes back with the field.
 *
 * A source leaves the typed text alone: the draft lives in the host's ViewModel and is back with the next dock.
 *
 * @param aboutText the field holds a text: the first row says that it is what goes to the chat.
 * @param onAskGisti sends the text, or opens the chat when there is none; null = no chat here, the sources alone.
 */
@Composable
fun CaptureGistiSheet(
    aboutText: Boolean,
    onAskGisti: (() -> Unit)?,
    onSource: (AnalyzeInputKind) -> Unit,
    onDismiss: () -> Unit,
) {
    AdaptiveSheetOrDialog(onDismiss = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            if (onAskGisti != null) {
                StartActionRow(
                    leading = { GistiCloud(width = 28.dp) },
                    text = stringResource(if (aboutText) Res.string.capture_ask_gisti_a11y else Res.string.detail_open_chat_action),
                    onClick = {
                        onDismiss()
                        onAskGisti()
                    },
                    position = GroupPosition.Middle,
                    color = Color.Transparent,
                    modifier = Modifier.testTag("capture_gisti_ask"),
                )
            }
            AppSectionHeader(label = stringResource(Res.string.capture_sources_inline), topPadding = AppDimens.SpacingSm)
            CaptureSources.forEach { (kind, icon, label) ->
                StartActionRow(
                    icon = icon,
                    text = stringResource(label),
                    onClick = {
                        onDismiss()
                        onSource(kind)
                    },
                    position = GroupPosition.Middle,
                    color = Color.Transparent,
                    modifier = Modifier.testTag("capture_source_${kind.name.lowercase()}"),
                )
            }
        }
    }
}

private val CaptureSources = listOf(
    Triple(AnalyzeInputKind.PHOTO, GistiIcons.Photo, Res.string.analyze_source_photo),
    Triple(AnalyzeInputKind.PDF, GistiIcons.File, Res.string.analyze_source_text_file_short),
    Triple(AnalyzeInputKind.WEB_LINK, GistiIcons.Link, Res.string.analyze_source_link_short),
    Triple(AnalyzeInputKind.VOICE, GistiIcons.Mic, Res.string.analyze_source_voice),
)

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

const val PickerCreateProjectTag = "picker_create_project"
const val CaptureProjectChipTag = "capture_project_chip"
const val CaptureAskGistiTag = "capture_ask_gisti"

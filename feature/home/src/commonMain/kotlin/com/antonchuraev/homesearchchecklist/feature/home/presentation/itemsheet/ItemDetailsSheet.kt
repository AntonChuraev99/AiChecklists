package com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.attachment_add_image_button
import aichecklists.core.designsystem.generated.resources.desk_action_add
import aichecklists.core.designsystem.generated.resources.detail_item_sheet_action_edit_note
import aichecklists.core.designsystem.generated.resources.detail_item_sheet_action_open_link
import aichecklists.core.designsystem.generated.resources.detail_item_sheet_action_reminder
import aichecklists.core.designsystem.generated.resources.task_sheet_attachments
import aichecklists.core.designsystem.generated.resources.activation_sheet_cta
import aichecklists.core.designsystem.generated.resources.folder_move
import aichecklists.core.designsystem.generated.resources.inbox_task_sheet_delete
import aichecklists.core.designsystem.generated.resources.inbox_title
import aichecklists.core.designsystem.generated.resources.item_create_chip_important
import aichecklists.core.designsystem.generated.resources.item_create_chip_repeat
import aichecklists.core.designsystem.generated.resources.item_priority_mark
import aichecklists.core.designsystem.generated.resources.item_priority_unmark
import aichecklists.core.designsystem.generated.resources.next_task_mark_done
import aichecklists.core.designsystem.generated.resources.onboarding_showcase_attach_title
import aichecklists.core.designsystem.generated.resources.reminder_ends_never
import aichecklists.core.designsystem.generated.resources.save
import aichecklists.core.designsystem.generated.resources.task_sheet_add_note
import aichecklists.core.designsystem.generated.resources.task_sheet_mark_not_done
import aichecklists.core.designsystem.generated.resources.task_sheet_no
import aichecklists.core.designsystem.generated.resources.task_sheet_project
import aichecklists.core.designsystem.generated.resources.task_sheet_remind_at
import aichecklists.core.designsystem.generated.resources.task_sheet_yes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.PlatformCapabilities
import com.antonchuraev.homesearchchecklist.core.common.api.currentTimeMillis
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.AppWindowSizeClass
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.rememberAppWindowSizeClass
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonText
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppRoundCheckbox
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppSwitch
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiIcons
import com.antonchuraev.homesearchchecklist.desingsystem.components.ProjectMark
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AdaptiveSheetOrDialog
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiColors
import com.antonchuraev.homesearchchecklist.desingsystem.util.asWholeUrl
import com.antonchuraev.homesearchchecklist.desingsystem.util.displayDomain
import com.antonchuraev.homesearchchecklist.desingsystem.util.extractUrls
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Attachment
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.DueLabelStyle
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.dueLabelSpec
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.label
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.resolveRepeatSummaryLabel
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.AttachmentThumbnail
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.AttachmentsThumbnailRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodayViewModel
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import kotlin.time.Clock
import kotlin.time.Instant

/** The list a task lives in, for the sheet's Project row. The system Inbox is named by the sheet. */
@Immutable
data class ItemSheetProject(
    val checklistId: Long,
    val name: String,
    val isInbox: Boolean,
    val colorIndex: Int? = null,
    val emoji: String? = null,
    /** What a tap on the row does, for a screen reader. */
    val clickLabel: String? = null,
)

/**
 * The date half of the sheet: the due tiles, the Repeat row and the alarm switch.
 *
 * @property onAlarmChange null when the host cannot mute a date: the switch is then not drawn.
 */
@Immutable
internal class ItemSheetDueActions(
    val onSetDate: (Long) -> Unit,
    val onClearDate: () -> Unit,
    val onPickDate: () -> Unit,
    val onRepeatClick: () -> Unit,
    val onAlarmChange: ((Boolean) -> Unit)? = null,
)

/**
 * The task sheet: name edited in place with the round check beside it, note, photos, the due tiles, then
 * one row per property (reminder, project, importance, repeat, files, links) and Delete.
 *
 * One composable for every host (Inbox, My day, Calendar, Home desk, the list screen), on purpose: a
 * host's own copy of it once lost reminders, notes and attachments.
 *
 * Every surface a row raises (reminder sheet, note dialog, pickers, viewer) belongs to the HOST. A
 * control whose callback is null is not drawn, so there is no dead row.
 *
 * @param onCheckedChange ticks the task; null hides the check.
 * @param dueActions null hides the tiles and the Repeat row: the reminder row then carries both.
 * @param project null hides the Project row. [onProjectClick] null leaves it as plain text.
 * @param showMoveAction "Move to…" another folder of the same list.
 * @param hostActions extra rows above Delete; build them with [TaskSheetRow].
 */
@Composable
internal fun ItemDetailsSheet(
    item: ChecklistFillItem,
    isEditingText: Boolean = false,
    editingTextDraft: String = "",
    onStartTextEdit: () -> Unit = {},
    onTextDraftChange: (String) -> Unit = {},
    onConfirmTextEdit: () -> Unit = {},
    onCancelTextEdit: () -> Unit = {},
    onReminderClick: () -> Unit,
    onNoteClick: () -> Unit,
    onTogglePriority: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    onAttachmentClick: (attachmentId: String) -> Unit = {},
    onAddImageClick: () -> Unit = {},
    onAddFileClick: () -> Unit = {},
    canAddAttachment: Boolean = true,
    showMoveAction: Boolean = false,
    onMoveClick: () -> Unit = {},
    hostActions: (@Composable () -> Unit)? = null,
    onCheckedChange: ((Boolean) -> Unit)? = null,
    dueActions: ItemSheetDueActions? = null,
    project: ItemSheetProject? = null,
    onProjectClick: (() -> Unit)? = null,
) {
    val uriHandler = LocalUriHandler.current
    val logger = koinInject<AppLogger>()
    // The AlertDialog of a wide window already adds Material's own bottom padding.
    val isDialog = rememberAppWindowSizeClass() != AppWindowSizeClass.Compact
    // Read again whenever the task changes, so a tile never offers a time that passed meanwhile.
    val nowMillis = remember(item) { currentTimeMillis() }

    AdaptiveSheetOrDialog(onDismiss = onDismiss) {
        ItemDetailsSheetContent(
            item = item,
            nowMillis = nowMillis,
            isEditingText = isEditingText,
            editingTextDraft = editingTextDraft,
            onStartTextEdit = onStartTextEdit,
            onTextDraftChange = onTextDraftChange,
            onConfirmTextEdit = onConfirmTextEdit,
            onReminderClick = onReminderClick,
            onNoteClick = onNoteClick,
            onTogglePriority = onTogglePriority,
            onDelete = onDelete,
            // Synchronous on purpose: a browser blocks a window opened outside the click itself.
            onOpenLink = { url ->
                runCatching { uriHandler.openUri(url) }
                    .onFailure { logger.warning("OpenLink", "openUri failed for $url: ${it.message}") }
            },
            onAttachmentClick = onAttachmentClick,
            onAddImageClick = onAddImageClick,
            onAddFileClick = onAddFileClick,
            canAddAttachment = canAddAttachment,
            showMoveAction = showMoveAction,
            onMoveClick = onMoveClick,
            hostActions = hostActions,
            onCheckedChange = onCheckedChange,
            dueActions = dueActions,
            project = project,
            onProjectClick = onProjectClick,
            modifier = Modifier
                // The row set is not fixed (one row per link, longer RU / HI labels): without the scroll
                // Delete is out of reach on a short phone.
                .verticalScroll(rememberScrollState())
                .padding(horizontal = if (isDialog) 0.dp else SheetPadding)
                .padding(bottom = if (isDialog) 0.dp else AppDimens.SpacingXl),
        )
    }
}

/** The body of [ItemDetailsSheet] without its window, drawn as of [nowMillis]. */
@Composable
internal fun ItemDetailsSheetContent(
    item: ChecklistFillItem,
    nowMillis: Long,
    isEditingText: Boolean,
    editingTextDraft: String,
    onStartTextEdit: () -> Unit,
    onTextDraftChange: (String) -> Unit,
    onConfirmTextEdit: () -> Unit,
    onReminderClick: () -> Unit,
    onNoteClick: () -> Unit,
    onTogglePriority: () -> Unit,
    onDelete: () -> Unit,
    onOpenLink: (String) -> Unit,
    onAttachmentClick: (attachmentId: String) -> Unit,
    onAddImageClick: () -> Unit,
    onAddFileClick: () -> Unit,
    canAddAttachment: Boolean,
    showMoveAction: Boolean,
    onMoveClick: () -> Unit,
    hostActions: (@Composable () -> Unit)?,
    onCheckedChange: ((Boolean) -> Unit)?,
    dueActions: ItemSheetDueActions?,
    project: ItemSheetProject?,
    onProjectClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val links = remember(item.text, item.note) { (extractUrls(item.text) + extractUrls(item.note)).distinct() }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Top) {
            if (isEditingText) {
                TitleEditor(item.text, editingTextDraft, onTextDraftChange, onConfirmTextEdit)
            } else {
                Text(
                    text = item.text,
                    style = titleStyle(),
                    color = if (item.checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = AppDimens.MinTouchTarget)
                        .clickable(onClick = onStartTextEdit)
                        .padding(vertical = 7.dp),
                )
                if (onCheckedChange != null) DoneCheck(item, onCheckedChange)
            }
        }

        NoteText(item.note, onNoteClick)

        if (PlatformCapabilities.attachmentsSupported && item.attachments.isNotEmpty()) {
            val onlyPhoto = item.attachments.singleOrNull()?.takeIf { it.isImage }
            val top = Modifier.padding(top = AppDimens.SpacingSm)
            if (onlyPhoto != null) {
                PhotoBanner(onlyPhoto, { onAttachmentClick(onlyPhoto.id) }, top)
            } else {
                AttachmentsThumbnailRow(
                    attachments = item.attachments,
                    onAttachmentClick = onAttachmentClick,
                    onAddImageClick = onAddImageClick,
                    onAddFileClick = onAddFileClick,
                    canAddMore = canAddAttachment,
                    modifier = top,
                )
            }
        }

        if (dueActions != null) {
            val tiles = dueTiles(item, Instant.fromEpochMilliseconds(nowMillis), TimeZone.currentSystemDefault())
            if (tiles.isNotEmpty()) {
                DueTileRow(
                    tiles = tiles,
                    onTileClick = { tile ->
                        when {
                            // The picker always opens: a date of its own is changed far more than dropped.
                            tile.id == DueTileId.PICK || tile.atMillis == null -> dueActions.onPickDate()
                            tile.selected -> dueActions.onClearDate()
                            else -> dueActions.onSetDate(tile.atMillis)
                        }
                    },
                    modifier = Modifier.padding(top = 14.dp, bottom = 6.dp),
                )
            }
        }

        ReminderRow(item, nowMillis, dueActions, onReminderClick)

        if (project != null) {
            TaskSheetRow(
                icon = GistiIcons.Text,
                label = stringResource(Res.string.task_sheet_project),
                value = if (project.isInbox) stringResource(Res.string.inbox_title) else project.name,
                clickLabel = project.clickLabel,
                onClick = onProjectClick,
                mark = if (project.isInbox) null else {
                    { ProjectMark(project.colorIndex, project.emoji, autoKey = project.checklistId, size = 18.dp) }
                },
            )
        }

        val important = item.priority > 0
        TaskSheetRow(
            icon = if (important) TaskSheetIcons.StarFilled else TaskSheetIcons.Star,
            iconTint = if (important) GistiColors.priorityIndicator else MaterialTheme.colorScheme.onSurface,
            label = stringResource(Res.string.item_create_chip_important),
            value = stringResource(if (important) Res.string.task_sheet_yes else Res.string.task_sheet_no),
            clickLabel = stringResource(if (important) Res.string.item_priority_unmark else Res.string.item_priority_mark),
            onClick = onTogglePriority,
        )

        if (dueActions != null) {
            TaskSheetRow(
                icon = TaskSheetIcons.Repeat,
                label = stringResource(Res.string.item_create_chip_repeat),
                value = item.repeatRule?.let { resolveRepeatSummaryLabel(it) } ?: stringResource(Res.string.reminder_ends_never),
                onClick = dueActions.onRepeatClick,
            )
        }

        if (PlatformCapabilities.attachmentsSupported) {
            FilesRow(item, canAddAttachment, onAddImageClick, onAddFileClick)
        }

        links.forEach { url ->
            TaskSheetRow(
                icon = GistiIcons.Link,
                label = stringResource(Res.string.detail_item_sheet_action_open_link),
                value = displayDomain(url),
                onClick = { onOpenLink(url) },
            )
        }

        if (showMoveAction) {
            TaskSheetRow(icon = TaskSheetIcons.Folder, label = stringResource(Res.string.folder_move), onClick = onMoveClick)
        }

        hostActions?.invoke()

        TaskSheetRow(
            icon = TaskSheetIcons.Trash,
            label = stringResource(Res.string.inbox_task_sheet_delete),
            iconTint = MaterialTheme.colorScheme.error,
            labelColor = MaterialTheme.colorScheme.error,
            onClick = onDelete,
        )
    }
}

@Composable
private fun titleStyle(): TextStyle =
    MaterialTheme.typography.headlineSmall.copy(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Medium)

/** The name as a field, with Save where the check was: ticking a half-typed name is not offered. */
@Composable
private fun RowScope.TitleEditor(
    stored: String,
    draft: String,
    onDraftChange: (String) -> Unit,
    onConfirm: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    var hasGainedFocus by remember { mutableStateOf(false) }
    val canSave = draft.isNotBlank() && draft.trim() != stored.trim()

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    BasicTextField(
        value = draft,
        onValueChange = onDraftChange,
        textStyle = titleStyle().copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = Modifier
            .weight(1f)
            .padding(vertical = 7.dp)
            .focusRequester(focusRequester)
            .onFocusChanged { focusState ->
                if (focusState.isFocused) {
                    hasGainedFocus = true
                } else if (hasGainedFocus) {
                    onConfirm()
                }
            },
    )
    AppButtonText(text = stringResource(Res.string.save), onClick = onConfirm, enabled = canSave)
}

@Composable
private fun DoneCheck(item: ChecklistFillItem, onCheckedChange: (Boolean) -> Unit) {
    val label = stringResource(
        if (item.checked) Res.string.task_sheet_mark_not_done else Res.string.next_task_mark_done,
        item.text,
    )
    Box(
        modifier = Modifier
            .padding(start = AppDimens.SpacingSm)
            .size(AppDimens.MinTouchTarget)
            .clip(CircleShape)
            .toggleable(value = item.checked, role = Role.Checkbox, onValueChange = onCheckedChange)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        AppRoundCheckbox(checked = item.checked, modifier = Modifier.scale(DoneCheckScale))
    }
}

/** The note reads as text under the name; a note that is only a link shows its site. */
@Composable
private fun NoteText(note: String?, onClick: () -> Unit) {
    val text = note?.takeIf { it.isNotBlank() }?.let { it.asWholeUrl()?.let(::displayDomain) ?: it }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AppDimens.MinTouchTarget)
            .clickable(
                onClickLabel = text?.let { stringResource(Res.string.detail_item_sheet_action_edit_note) },
                role = Role.Button,
                onClick = onClick,
            )
            .padding(vertical = AppDimens.SpacingXs),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = text ?: stringResource(Res.string.task_sheet_add_note),
            style = taskSheetText(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = NoteMaxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** One photo fills the width; the thumbnail's own hairline is pushed out of the clip. */
@Composable
private fun PhotoBanner(photo: Attachment, onClick: () -> Unit, modifier: Modifier) {
    BoxWithConstraints(
        modifier = modifier.fillMaxWidth().height(PhotoHeight).clip(RoundedCornerShape(20.dp)),
        contentAlignment = Alignment.Center,
    ) {
        AttachmentThumbnail(
            attachment = photo,
            modifier = Modifier.requiredSize(maxWidth + PhotoBleed, PhotoHeight + PhotoBleed),
            onClick = onClick,
        )
    }
}

/**
 * The reminder: a tap opens the reminder sheet (full screen, Telegram, calendar, remove), the switch
 * mutes the date without taking it off. A series has no switch: nothing would move a muted one on.
 */
@Composable
private fun ReminderRow(item: ChecklistFillItem, nowMillis: Long, due: ItemSheetDueActions?, onClick: () -> Unit) {
    // A done task keeps its reminder for an untick, but nothing will ring and nothing is missed.
    val active = item.hasActiveReminder && !item.checked
    val at = item.reminderAt
    val oneShot = active && item.repeatRule == null && at != null
    val missed = oneShot && at != null && at <= nowMillis
    val time = when {
        !active || missed || due == null -> null
        item.repeatRule != null -> item.repeatTimeOfDayMinutes?.let(::timeOfDay)
        else -> at?.let(TodayViewModel::formatTime)
    }
    val alarmChange = due?.onAlarmChange?.takeIf { oneShot && !missed }
    val label = if (time != null) {
        stringResource(Res.string.task_sheet_remind_at, time)
    } else {
        stringResource(Res.string.activation_sheet_cta)
    }
    TaskSheetRow(
        icon = TaskSheetIcons.Bell,
        iconTint = if (missed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        label = label,
        value = when {
            time != null -> null
            active -> item.dueLabelSpec(nowMillis, DueLabelStyle.Absolute)?.label()
            else -> stringResource(Res.string.task_sheet_no)
        },
        valueColor = if (missed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        clickLabel = stringResource(Res.string.detail_item_sheet_action_reminder),
        onClick = onClick,
        trailing = alarmChange?.let { change ->
            {
                AppSwitch(
                    checked = item.alarmEnabled,
                    onCheckedChange = change,
                    modifier = Modifier.semantics { contentDescription = label },
                )
            }
        },
        modifier = Modifier.heightIn(min = 56.dp),
    )
}

private fun timeOfDay(minutes: Int): String =
    "${(minutes / 60).toString().padStart(2, '0')}:${(minutes % 60).toString().padStart(2, '0')}"

@Composable
private fun FilesRow(
    item: ChecklistFillItem,
    canAdd: Boolean,
    onAddImageClick: () -> Unit,
    onAddFileClick: () -> Unit,
) {
    val count = item.attachments.size
    // The thumbnail row carries its own "add photo" tile.
    val hasOwnTiles = count > 1 || item.attachments.any { !it.isImage }
    TaskSheetRow(
        icon = TaskSheetIcons.Clip,
        label = stringResource(Res.string.onboarding_showcase_attach_title),
        value = if (count == 0) {
            stringResource(Res.string.desk_action_add)
        } else {
            pluralStringResource(Res.plurals.task_sheet_attachments, count, count)
        },
        onClick = onAddFileClick,
        trailing = if (hasOwnTiles) null else {
            {
                IconButton(onClick = onAddImageClick, enabled = canAdd) {
                    Icon(
                        imageVector = GistiIcons.Photo,
                        contentDescription = stringResource(Res.string.attachment_add_image_button),
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        },
    )
}

private val SheetPadding = 20.dp
private val PhotoHeight = 96.dp
private val PhotoBleed = 4.dp
private const val NoteMaxLines = 5

/** The shared round check is 24dp; the sheet's is 34dp. */
private const val DoneCheckScale = 34f / 24f

/**
 * One action row of [ItemDetailsSheet]. `internal` so a host filling the `hostActions` slot renders
 * rows identical to the built-in ones — the v2 Inbox previously kept a private look-alike copy of
 * this that had neither [subtitle] nor [showChevron], which is why its sheet could not even show
 * "Reminder — tomorrow 09:00".
 */
@Composable
internal fun ItemDetailsSheetRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String?,
    showChevron: Boolean,
    onClick: () -> Unit,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AppDimens.MinTouchTarget)
            .clickable(onClick = onClick)
            .padding(vertical = AppDimens.SpacingMd),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(24.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = titleColor,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (showChevron) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * Returns true if the item has a one-shot reminder that has already passed (missed).
 * Recurring reminders never count as missed — they always show the next future trigger.
 */
internal fun isReminderMissed(item: ChecklistFillItem): Boolean {
    if (item.repeatRule != null) return false
    val at = item.reminderAt ?: return false
    return at < Clock.System.now().toEpochMilliseconds()
}

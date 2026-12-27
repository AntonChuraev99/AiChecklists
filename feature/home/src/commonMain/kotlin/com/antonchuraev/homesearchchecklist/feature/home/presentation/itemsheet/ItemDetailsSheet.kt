package com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.activation_sheet_cta
import aichecklists.core.designsystem.generated.resources.attachment_add_file_button
import aichecklists.core.designsystem.generated.resources.attachment_add_image_button
import aichecklists.core.designsystem.generated.resources.detail_item_sheet_action_edit_note
import aichecklists.core.designsystem.generated.resources.detail_item_sheet_action_open_link
import aichecklists.core.designsystem.generated.resources.detail_item_sheet_action_reminder
import aichecklists.core.designsystem.generated.resources.folder_move
import aichecklists.core.designsystem.generated.resources.inbox_open_project_action
import aichecklists.core.designsystem.generated.resources.inbox_task_sheet_delete
import aichecklists.core.designsystem.generated.resources.inbox_title
import aichecklists.core.designsystem.generated.resources.item_create_chip_important
import aichecklists.core.designsystem.generated.resources.item_create_chip_repeat
import aichecklists.core.designsystem.generated.resources.item_priority_mark
import aichecklists.core.designsystem.generated.resources.item_priority_unmark
import aichecklists.core.designsystem.generated.resources.notif_banner_cta
import aichecklists.core.designsystem.generated.resources.notif_banner_title_reminder
import aichecklists.core.designsystem.generated.resources.notif_cta_settings
import aichecklists.core.designsystem.generated.resources.next_task_mark_done
import aichecklists.core.designsystem.generated.resources.onboarding_showcase_attach_title
import aichecklists.core.designsystem.generated.resources.save
import aichecklists.core.designsystem.generated.resources.task_sheet_add_note
import aichecklists.core.designsystem.generated.resources.task_sheet_attachments
import aichecklists.core.designsystem.generated.resources.task_sheet_mark_not_done
import aichecklists.core.designsystem.generated.resources.task_sheet_next_time
import aichecklists.core.designsystem.generated.resources.task_sheet_no
import aichecklists.core.designsystem.generated.resources.task_sheet_project
import aichecklists.core.designsystem.generated.resources.task_sheet_remind_at
import aichecklists.core.designsystem.generated.resources.task_sheet_repeat_off
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.NotificationPermissionSource
import com.antonchuraev.homesearchchecklist.core.common.api.PlatformCapabilities
import com.antonchuraev.homesearchchecklist.core.common.api.currentTimeMillis
import com.antonchuraev.homesearchchecklist.core.common.api.notificationPermissionRequested
import com.antonchuraev.homesearchchecklist.core.common.api.notificationPermissionResult
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.AppWindowSizeClass
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.rememberAppWindowSizeClass
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonText
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppRoundCheckbox
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppSwitch
import com.antonchuraev.homesearchchecklist.desingsystem.components.CaptureChip
import com.antonchuraev.homesearchchecklist.desingsystem.components.CaptureChipLook
import com.antonchuraev.homesearchchecklist.desingsystem.components.ProjectMark
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiIcons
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
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.resolveDueLabel
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.resolveRepeatSummaryLabel
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.AttachmentThumbnail
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.AttachmentsThumbnailRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NotificationPermissionAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.rememberNotificationPermissionController
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodayViewModel
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.getKoin
import org.koin.compose.koinInject
import kotlin.time.Clock
import kotlin.time.Instant

/** The list a task lives in, for the sheet's project chip. The system Inbox is named by the sheet. */
@Immutable
data class ItemSheetProject(
    val checklistId: Long,
    val name: String,
    val isInbox: Boolean,
    val colorIndex: Int? = null,
    val emoji: String? = null,
    /** What a tap on the chip does, for a screen reader. */
    val clickLabel: String? = null,
)

/**
 * The date half of the sheet: the due tiles, the Repeat chip and the alarm switch.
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
 * The task sheet: the round check, the name (edited in place) with the note under it, photos, the due tiles, the
 * reminder row, then a chip per property (project, repeat, importance, files, links) and Delete. A filled
 * chip shows its value, an outlined one is an offer.
 *
 * One composable for every host (Inbox, My day, Calendar, Home desk, the list screen), on purpose: a
 * host's own copy of it once lost reminders, notes and attachments.
 *
 * Every surface a row raises (reminder sheet, note dialog, pickers, viewer) belongs to the HOST. A
 * control whose callback is null is not drawn, so there is no dead row.
 *
 * @param onCheckedChange ticks the task; null hides the check.
 * @param dueActions null hides the tiles and the Repeat chip: the reminder row then carries both.
 * @param project null hides the project chip. [onProjectClick] is what the chip does; with [onOpenProject] or a
 *   folder to choose, the chip asks which.
 * @param onOpenProject "Open project"; null = the host has no such way.
 * @param showMoveAction "Move to…" another folder of the same list.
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
    onOpenProject: (() -> Unit)? = null,
    onCheckedChange: ((Boolean) -> Unit)? = null,
    dueActions: ItemSheetDueActions? = null,
    project: ItemSheetProject? = null,
    onProjectClick: (() -> Unit)? = null,
    /** The task as it was before its repeat was switched off here, so the same switch brings it back. */
    pausedSeries: ChecklistFillItem? = null,
    /** A fixed clock for a drawing; null = the time the task was last changed on screen. */
    nowMillis: Long? = null,
) {
    val uriHandler = LocalUriHandler.current
    val logger = koinInject<AppLogger>()
    // The AlertDialog of a wide window already adds Material's own bottom padding.
    val isDialog = rememberAppWindowSizeClass() != AppWindowSizeClass.Compact
    // Read again whenever the task changes, so a tile never offers a time that passed meanwhile.
    val openedAt = remember(item) { currentTimeMillis() }

    // The same platform check the Inbox strip asks, read here so that every host's card is truthful.
    val analytics = getKoin().getOrNull<AnalyticsTracker>()
    var answered by remember { mutableStateOf<NotificationPermissionAction?>(null) }
    val permission = rememberNotificationPermissionController { result ->
        analytics?.notificationPermissionResult(
            source = NotificationPermissionSource.ITEM_REMINDER,
            granted = result.granted,
            permanentlyDenied = result.permanentlyDenied,
        )
        answered = when {
            result.granted -> NotificationPermissionAction.AlreadyEnabled
            result.permanentlyDenied -> NotificationPermissionAction.Settings
            else -> NotificationPermissionAction.SystemDialog
        }
    }
    var notifications by remember { mutableStateOf(permission.nextAction()) }
    // Back from the system settings (or the dialog): the card must not keep the old warning.
    LifecycleResumeEffect(permission) {
        notifications = permission.nextAction()
        answered = null
        onPauseOrDispose {}
    }

    AdaptiveSheetOrDialog(onDismiss = onDismiss) {
        ItemDetailsSheetContent(
            item = item,
            nowMillis = nowMillis ?: openedAt,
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
            onOpenProject = onOpenProject,
            onCheckedChange = onCheckedChange,
            dueActions = dueActions,
            project = project,
            onProjectClick = onProjectClick,
            pausedSeries = pausedSeries?.takeIf { it.id == item.id && !item.hasActiveReminder && !item.checked },
            notifications = answered ?: notifications,
            onAllowNotifications = {
                if (permission.request() == NotificationPermissionAction.SystemDialog) {
                    analytics?.notificationPermissionRequested(NotificationPermissionSource.ITEM_REMINDER)
                }
            },
            modifier = Modifier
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
    onOpenProject: (() -> Unit)?,
    onCheckedChange: ((Boolean) -> Unit)?,
    dueActions: ItemSheetDueActions?,
    project: ItemSheetProject?,
    onProjectClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    pausedSeries: ChecklistFillItem? = null,
    notifications: NotificationPermissionAction = NotificationPermissionAction.AlreadyEnabled,
    onAllowNotifications: () -> Unit = {},
) {
    val links = remember(item.text, item.note) { (extractUrls(item.text) + extractUrls(item.note)).distinct() }

    Column(modifier = modifier.fillMaxWidth()) {
        // The task's row from the lists, only larger: the check, then the name with the note under it.
        Row(verticalAlignment = Alignment.Top) {
            // Not tickable while the name is edited: the tick closes the card and would drop what was typed.
            if (onCheckedChange != null) DoneCheck(item, enabled = !isEditingText, onCheckedChange)
            Column(modifier = Modifier.weight(1f)) {
                if (isEditingText) {
                    TitleEditor(item.text, editingTextDraft, onTextDraftChange, onConfirmTextEdit)
                } else {
                    Text(
                        text = item.text,
                        style = titleStyle(),
                        color = if (item.checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = AppDimens.MinTouchTarget)
                            .clickable(onClick = onStartTextEdit)
                            .padding(vertical = 9.dp)
                            .testTag("task_sheet_title"),
                    )
                }
                NoteText(item.note, onNoteClick)
            }
        }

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

        // The switch stays where the finger is: no tiles until the sheet is opened again.
        if (dueActions != null && pausedSeries == null) {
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
                    modifier = Modifier.padding(top = AppDimens.SpacingSm, bottom = AppDimens.SpacingSm),
                )
            }
        }

        val series = item.takeIf { it.repeatRule != null && it.hasActiveReminder && !it.checked } ?: pausedSeries
        if (series != null && dueActions?.onAlarmChange != null) {
            SeriesRow(series, on = pausedSeries == null, nowMillis, dueActions.onAlarmChange, onReminderClick)
        } else {
            ReminderRow(item, nowMillis, dueActions, onReminderClick)
        }
        blockedReminderFix(item, notifications, nowMillis)?.let { BlockedReminderLine(it, onAllowNotifications) }

        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = AppDimens.SpacingXs, bottom = AppDimens.SpacingSm),
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
        ) {
            ProjectChip(project, onProjectClick, onOpenProject, onMoveClick.takeIf { showMoveAction })

            if (dueActions != null) {
                val rule = item.repeatRule
                TaskSheetChip(
                    label = rule?.let { resolveRepeatSummaryLabel(it) } ?: stringResource(Res.string.item_create_chip_repeat),
                    icon = TaskSheetIcons.Repeat,
                    filled = rule != null,
                    onClick = dueActions.onRepeatClick,
                    tag = "task_sheet_repeat",
                )
            }

            val important = item.priority > 0
            CaptureChip(
                label = stringResource(Res.string.item_create_chip_important),
                icon = if (important) TaskSheetIcons.StarFilled else TaskSheetIcons.Star,
                iconTint = if (important) GistiColors.star else null,
                active = important,
                toggled = important,
                clickLabel = stringResource(if (important) Res.string.item_priority_unmark else Res.string.item_priority_mark),
                onClick = onTogglePriority,
                look = CaptureChipLook.Sheet,
                tag = "task_sheet_important",
            )

            if (PlatformCapabilities.attachmentsSupported) FilesChip(item.attachments.size, onAddImageClick, onAddFileClick)

            links.forEach { url ->
                TaskSheetChip(
                    label = displayDomain(url),
                    icon = GistiIcons.Link,
                    filled = true,
                    clickLabel = stringResource(Res.string.detail_item_sheet_action_open_link),
                    onClick = { onOpenLink(url) },
                    tag = "task_sheet_link",
                )
            }
        }

        TaskSheetRow(
            icon = TaskSheetIcons.Trash,
            label = stringResource(Res.string.inbox_task_sheet_delete),
            iconTint = MaterialTheme.colorScheme.error,
            labelColor = MaterialTheme.colorScheme.error,
            onClick = onDelete,
            modifier = Modifier.testTag("task_sheet_delete"),
        )
    }
}

@Composable
private fun titleStyle(): TextStyle =
    MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold)

/** The name as a field with Save under it: beside it, Save leaves too little room for a long word. */
@Composable
private fun ColumnScope.TitleEditor(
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
            .fillMaxWidth()
            .padding(vertical = 9.dp)
            .focusRequester(focusRequester)
            .onFocusChanged { focusState ->
                if (focusState.isFocused) {
                    hasGainedFocus = true
                } else if (hasGainedFocus) {
                    onConfirm()
                }
            },
    )
    AppButtonText(
        text = stringResource(Res.string.save),
        onClick = onConfirm,
        enabled = canSave,
        modifier = Modifier.align(Alignment.End),
    )
}

@Composable
private fun DoneCheck(item: ChecklistFillItem, enabled: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val label = stringResource(
        if (item.checked) Res.string.task_sheet_mark_not_done else Res.string.next_task_mark_done,
        item.text,
    )
    Box(
        modifier = Modifier
            .hang(start = DoneCheckHang)
            .padding(end = AppDimens.SpacingXs)
            .size(AppDimens.MinTouchTarget)
            .clip(CircleShape)
            .toggleable(value = item.checked, enabled = enabled, role = Role.Checkbox, onValueChange = onCheckedChange)
            .semantics { contentDescription = label }
            .testTag("task_sheet_done"),
        contentAlignment = Alignment.Center,
    ) {
        AppRoundCheckbox(
            checked = item.checked,
            modifier = Modifier.scale(DoneCheckScale).alpha(if (enabled) 1f else DisabledAlpha),
        )
    }
}

/**
 * Lets a touch target reach into the empty space before it ([start]) or under it ([bottom]): it keeps its
 * size and takes that much less room.
 */
private fun Modifier.hang(start: Dp = 0.dp, bottom: Dp = 0.dp) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val shift = start.roundToPx()
    layout(placeable.width - shift, placeable.height - bottom.roundToPx()) { placeable.placeRelative(-shift, 0) }
}

/** The note is the second line of the task, under the name; a note that is only a link shows its site. */
@Composable
private fun NoteText(note: String?, onClick: () -> Unit) {
    val text = note?.takeIf { it.isNotBlank() }?.let { it.asWholeUrl()?.let(::displayDomain) ?: it }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            // Without it a note of one line leaves half of its 48 dp target as a hole above the date tiles.
            .hang(bottom = AppDimens.SpacingSm)
            .heightIn(min = AppDimens.MinTouchTarget)
            .clickable(
                onClickLabel = text?.let { stringResource(Res.string.detail_item_sheet_action_edit_note) },
                role = Role.Button,
                onClick = onClick,
            )
            .padding(bottom = NoteBottomPadding)
            .testTag("task_sheet_note"),
        contentAlignment = Alignment.TopStart,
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
 * The reminder of a repeating task. Its switch is "Remove repeat" and back, not a mute: nothing would move a
 * silent series on to its next day.
 */
@Composable
private fun SeriesRow(series: ChecklistFillItem, on: Boolean, nowMillis: Long, onSwitch: (Boolean) -> Unit, onClick: () -> Unit) {
    val label = series.repeatTimeOfDayMinutes?.let { stringResource(Res.string.task_sheet_remind_at, timeOfDay(it)) }
        ?: stringResource(Res.string.activation_sheet_cta)
    val next = resolveDueLabel(reminderAt = series.repeatNextAt, repeatRule = null, nowMillis = nowMillis)?.label()
    TaskSheetRow(
        icon = null,
        label = label,
        supporting = if (on) {
            next?.let { stringResource(Res.string.task_sheet_next_time, it) }
        } else {
            stringResource(Res.string.task_sheet_repeat_off)
        },
        clickLabel = stringResource(Res.string.detail_item_sheet_action_reminder),
        onClick = onClick,
        trailing = {
            AppSwitch(
                checked = on,
                onCheckedChange = onSwitch,
                modifier = Modifier.testTag("task_sheet_alarm").semantics { contentDescription = label },
            )
        },
        modifier = Modifier.heightIn(min = 56.dp).testTag("task_sheet_reminder"),
    )
}

/**
 * The reminder: a tap opens the reminder sheet (full screen, Telegram, calendar, remove), the switch
 * mutes the date without taking it off. A repeating task has [SeriesRow].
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
        icon = null,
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
                    modifier = Modifier.testTag("task_sheet_alarm").semantics { contentDescription = label },
                )
            }
        } ?: { SheetChevron() },
        modifier = Modifier.heightIn(min = 56.dp).testTag("task_sheet_reminder"),
    )
}

/**
 * Under a reminder that will not arrive: says so and offers the way out [fix] names. The time and the switch
 * above stay, so allowing notifications is all it takes.
 */
@Composable
private fun BlockedReminderLine(fix: NotificationPermissionAction, onAllow: () -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().testTag("task_sheet_reminder_blocked"),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.align(Alignment.CenterVertically).heightIn(min = AppDimens.MinTouchTarget),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
        ) {
            Icon(
                imageVector = Icons.Outlined.NotificationsOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = stringResource(Res.string.notif_banner_title_reminder),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
        AppButtonText(
            text = stringResource(
                if (fix == NotificationPermissionAction.Settings) Res.string.notif_cta_settings else Res.string.notif_banner_cta,
            ),
            onClick = onAllow,
            modifier = Modifier.align(Alignment.CenterVertically).testTag("task_sheet_reminder_allow"),
        )
    }
}

private fun timeOfDay(minutes: Int): String =
    "${(minutes / 60).toString().padStart(2, '0')}:${(minutes % 60).toString().padStart(2, '0')}"

@Composable
private fun TaskSheetChip(
    label: String,
    filled: Boolean,
    onClick: (() -> Unit)?,
    tag: String,
    icon: ImageVector? = null,
    mark: (@Composable () -> Unit)? = null,
    clickLabel: String? = null,
) = CaptureChip(
    label = label,
    icon = icon,
    mark = mark,
    active = filled,
    onClick = onClick,
    clickLabel = clickLabel,
    look = CaptureChipLook.Sheet,
    tag = tag,
)

/** Where the task lives. One thing to do with it: a tap does it. More than one: a tap asks which. */
@Composable
private fun ProjectChip(
    project: ItemSheetProject?,
    onProjectClick: (() -> Unit)?,
    onOpenProject: (() -> Unit)?,
    onMoveToFolder: (() -> Unit)?,
) {
    val name = project?.let { if (it.isInbox) stringResource(Res.string.inbox_title) else it.name }
    val choices = listOfNotNull(
        onProjectClick?.takeIf { project != null }?.let {
            SheetChoice(project?.clickLabel ?: stringResource(Res.string.task_sheet_project), GistiIcons.Text, "project", it)
        },
        onOpenProject?.let { SheetChoice(stringResource(Res.string.inbox_open_project_action), TaskSheetIcons.Open, "open", it) },
        onMoveToFolder?.let { SheetChoice(stringResource(Res.string.folder_move), TaskSheetIcons.Folder, "folder", it) },
    )
    if (name == null && choices.isEmpty()) return
    ChoiceChip(
        label = name ?: choices.first().label,
        icon = when {
            project == null -> TaskSheetIcons.Folder
            project.isInbox -> GistiIcons.Text
            else -> null
        },
        mark = project?.takeIf { !it.isInbox }?.let {
            { ProjectMark(it.colorIndex, it.emoji, autoKey = it.checklistId, size = 18.dp) }
        },
        filled = project != null,
        choices = choices,
        tag = "task_sheet_project",
    )
}

@Composable
private fun FilesChip(count: Int, onAddImageClick: () -> Unit, onAddFileClick: () -> Unit) = ChoiceChip(
    label = if (count == 0) {
        stringResource(Res.string.onboarding_showcase_attach_title)
    } else {
        pluralStringResource(Res.plurals.task_sheet_attachments, count, count)
    },
    icon = TaskSheetIcons.Clip,
    filled = count > 0,
    choices = listOf(
        SheetChoice(stringResource(Res.string.attachment_add_image_button), GistiIcons.Photo, "photo", onAddImageClick),
        SheetChoice(stringResource(Res.string.attachment_add_file_button), GistiIcons.File, "file", onAddFileClick),
    ),
    tag = "task_sheet_files",
)

private class SheetChoice(val label: String, val icon: ImageVector, val tag: String, val onClick: () -> Unit)

/** A chip with one action does it at once, with more it opens a menu of them, with none it is not a button. */
@Composable
private fun ChoiceChip(
    label: String,
    filled: Boolean,
    choices: List<SheetChoice>,
    tag: String,
    icon: ImageVector? = null,
    mark: (@Composable () -> Unit)? = null,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        TaskSheetChip(
            label = label,
            icon = icon,
            mark = mark,
            filled = filled,
            clickLabel = choices.singleOrNull()?.label,
            onClick = if (choices.isEmpty()) {
                null
            } else {
                { choices.singleOrNull()?.onClick?.invoke() ?: run { open = true } }
            },
            tag = tag,
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            choices.forEach { choice ->
                DropdownMenuItem(
                    text = { Text(choice.label, style = MaterialTheme.typography.bodyLarge) },
                    leadingIcon = { Icon(choice.icon, contentDescription = null, modifier = Modifier.size(22.dp)) },
                    onClick = {
                        open = false
                        choice.onClick()
                    },
                    modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget).testTag("${tag}_${choice.tag}"),
                )
            }
        }
    }
}

private val SheetPadding = 20.dp
private val PhotoHeight = 96.dp
private val PhotoBleed = 4.dp
private const val NoteMaxLines = 5

/** The shared round check is 24dp; the sheet's is 32dp. */
private const val DoneCheckScale = 32f / 24f
/** The empty ring of the target around the drawn 32 dp circle. */
private val DoneCheckHang = 8.dp
private const val DisabledAlpha = 0.38f
/** 12 dp seen under the text, plus the 8 dp the target hangs below. */
private val NoteBottomPadding = 20.dp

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

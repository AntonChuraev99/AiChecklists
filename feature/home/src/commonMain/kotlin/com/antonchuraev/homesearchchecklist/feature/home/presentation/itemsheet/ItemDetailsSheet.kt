package com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.detail_item_sheet_action_attachments
import aichecklists.core.designsystem.generated.resources.detail_item_sheet_action_delete
import aichecklists.core.designsystem.generated.resources.detail_item_sheet_action_edit_note
import aichecklists.core.designsystem.generated.resources.detail_item_sheet_action_note
import aichecklists.core.designsystem.generated.resources.detail_item_sheet_action_open_link
import aichecklists.core.designsystem.generated.resources.detail_item_sheet_action_reminder
import aichecklists.core.designsystem.generated.resources.detail_item_sheet_subtitle_attachment_count_one
import aichecklists.core.designsystem.generated.resources.detail_item_sheet_subtitle_attachment_count_other
import aichecklists.core.designsystem.generated.resources.detail_item_sheet_subtitle_no_attachments
import aichecklists.core.designsystem.generated.resources.detail_item_sheet_subtitle_no_note
import aichecklists.core.designsystem.generated.resources.detail_item_sheet_subtitle_no_reminder
import aichecklists.core.designsystem.generated.resources.folder_move
import aichecklists.core.designsystem.generated.resources.item_priority_mark
import aichecklists.core.designsystem.generated.resources.item_priority_unmark
import aichecklists.core.designsystem.generated.resources.save
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Note
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.NoteAdd
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.PlatformCapabilities
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.AppWindowSizeClass
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.rememberAppWindowSizeClass
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonText
import com.antonchuraev.homesearchchecklist.desingsystem.containers.AdaptiveSheetOrDialog
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.util.asWholeUrl
import com.antonchuraev.homesearchchecklist.desingsystem.util.displayDomain
import com.antonchuraev.homesearchchecklist.desingsystem.util.extractUrls
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.AttachmentsThumbnailRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.formatItemReminderLabel
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import kotlin.time.Clock

/**
 * Things-style detail sheet for a checklist item: editable name plus one row per per-item action —
 * Reminder, Note, Open link (one per URL in the text/note), Attachments, Priority, Move, Delete.
 *
 * Hosted by TWO screens. The checklist detail screen opens it from a `ChecklistItemCard`'s right 70%;
 * the v2 Inbox tab opens it from a task row and adds the [showMoveToProjectAction] row. It stays one
 * composable on purpose — the Inbox previously carried a four-row copy of it, and the copy read to
 * the user as the Inbox having lost reminders, notes and attachments.
 *
 * Every host-specific surface (the reminder sheet, the note dialog, the file pickers, the fullscreen
 * attachment viewer) is raised through a callback and rendered by the HOST, so wiring a row here
 * without wiring its surface there produces a dead row. Both hosts wire all of them.
 */
@OptIn(ExperimentalMaterial3Api::class)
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
    // Attachment callbacks — defaulted so existing call sites compile unchanged
    onAttachmentClick: (attachmentId: String) -> Unit = {},
    onAddImageClick: () -> Unit = {},
    onAddFileClick: () -> Unit = {},
    canAddAttachment: Boolean = true,
    // Move to… — only shown when the checklist has folders enabled (Phase 4). Defaulted off so
    // existing call sites / tests compile unchanged.
    showMoveAction: Boolean = false,
    onMoveClick: () -> Unit = {},
    /**
     * Extra action rows contributed by the HOST, rendered between Move and Delete.
     *
     * A slot rather than one more `showX`/`onX` pair per host row: the Inbox adds two ("Move to
     * project", "Open project"), a third host would add its own, and each pair widens this signature
     * for every call site that will never use it. Build the rows with [ItemDetailsSheetRow] — it is
     * `internal` for exactly this — so a host row is visually identical to a built-in one instead of
     * being a look-alike copy.
     */
    hostActions: (@Composable () -> Unit)? = null,
) {
    val uriHandler = LocalUriHandler.current
    val logger = koinInject<AppLogger>()
    // URLs found in the item text + note (deduped). Each gets its own "Open link" action row.
    val itemUrls = remember(item.text, item.note) {
        (extractUrls(item.text) + extractUrls(item.note)).distinct()
    }

    // Compact → ModalBottomSheet (phone / narrow web); wider → AlertDialog (desktop web / tablet).
    val isDialog = rememberAppWindowSizeClass() != AppWindowSizeClass.Compact

    AdaptiveSheetOrDialog(
        onDismiss = onDismiss,
        // No small title: the editable headline below is the only item name. On Expanded/web the
        // AlertDialog would otherwise also render this title, duplicating the name (user-reported;
        // same fix already applied to FolderActionsSheet).
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // Scrollable because the row set is not fixed: URLs add one row each, and RU/HI
                // titles are 30-50% longer than the English they were laid out against, so the tall
                // case (reminder + note + two links + attachments + priority + both moves + delete)
                // overflows a short phone. Without this the Delete row simply cannot be reached.
                .verticalScroll(rememberScrollState())
                .padding(horizontal = AppDimens.ScreenPaddingHorizontal)
                // The bottom sheet sits flush to the screen edge → keep full breathing room.
                // The AlertDialog already adds Material's own bottom padding; stacking ours on top
                // is what produced the oversized gap on web, so drop it in the dialog branch.
                .padding(bottom = if (isDialog) 0.dp else AppDimens.SpacingXxl)
        ) {
            // Item name as sheet title — tap to enter inline edit mode
            if (isEditingText) {
                val focusRequester = remember { FocusRequester() }
                val keyboardController = LocalSoftwareKeyboardController.current
                var hasGainedFocus by remember { mutableStateOf(false) }
                val canSave = remember(editingTextDraft, item.text) {
                    val trimmed = editingTextDraft.trim()
                    trimmed.isNotEmpty() && trimmed != item.text.trim()
                }

                LaunchedEffect(Unit) {
                    focusRequester.requestFocus()
                    keyboardController?.show()
                }

                // Header: Save action top-right, independent of title width
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    AppButtonText(
                        text = stringResource(Res.string.save),
                        onClick = onConfirmTextEdit,
                        enabled = canSave,
                    )
                }

                BasicTextField(
                    value = editingTextDraft,
                    onValueChange = onTextDraftChange,
                    textStyle = MaterialTheme.typography.headlineSmall.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = AppDimens.SpacingMd)
                        .focusRequester(focusRequester)
                        .onFocusChanged { focusState ->
                            if (focusState.isFocused) {
                                hasGainedFocus = true
                            } else if (hasGainedFocus) {
                                onConfirmTextEdit()
                            }
                        }
                )
            } else {
                Text(
                    text = item.text,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = AppDimens.MinTouchTarget)
                        .clickable(onClick = onStartTextEdit)
                        .padding(bottom = AppDimens.SpacingMd)
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // ── Reminder row ──
            // A done item keeps its reminder for an untick, but nothing will ring and nothing is missed.
            val hasReminder = item.hasActiveReminder && !item.checked
            val reminderMissed = hasReminder && isReminderMissed(item)
            val reminderTitle = stringResource(Res.string.detail_item_sheet_action_reminder)
            val reminderSubtitle = when {
                hasReminder -> formatItemReminderLabel(item)
                else -> stringResource(Res.string.detail_item_sheet_subtitle_no_reminder)
            }
            val reminderIconTint = when {
                reminderMissed -> MaterialTheme.colorScheme.error
                hasReminder -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }

            ItemDetailsSheetRow(
                icon = if (hasReminder) Icons.Filled.Notifications else Icons.Outlined.Notifications,
                iconTint = reminderIconTint,
                title = reminderTitle,
                subtitle = reminderSubtitle,
                showChevron = true,
                onClick = onReminderClick,
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // ── Note row ──
            val hasNote = item.note != null
            val noteTitle = stringResource(
                if (hasNote) Res.string.detail_item_sheet_action_edit_note
                else Res.string.detail_item_sheet_action_note
            )
            // If the note is just a pasted URL, show its domain instead of the long raw link.
            val noteSubtitle = item.note?.let { note -> note.asWholeUrl()?.let(::displayDomain) ?: note }
                ?: stringResource(Res.string.detail_item_sheet_subtitle_no_note)
            val noteIconTint = if (hasNote)
                MaterialTheme.colorScheme.primary
            else
                MaterialTheme.colorScheme.onSurfaceVariant

            ItemDetailsSheetRow(
                icon = if (hasNote) Icons.Filled.Note else Icons.Outlined.NoteAdd,
                iconTint = noteIconTint,
                title = noteTitle,
                subtitle = noteSubtitle,
                showChevron = true,
                onClick = onNoteClick,
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // ── Open link row(s) — one per URL detected in the text/note ──
            // openUri is called synchronously from onClick (NOT a coroutine) so the web build
            // doesn't get the window.open blocked as a popup. runCatching guards a malformed URL.
            val openLinkTitle = stringResource(Res.string.detail_item_sheet_action_open_link)
            itemUrls.forEach { url ->
                ItemDetailsSheetRow(
                    icon = Icons.Filled.Link,
                    iconTint = MaterialTheme.colorScheme.primary,
                    title = openLinkTitle,
                    subtitle = displayDomain(url),
                    showChevron = true,
                    onClick = {
                        runCatching { uriHandler.openUri(url) }
                            .onFailure { logger.warning("OpenLink", "openUri failed for $url: ${it.message}") }
                    },
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            // ── Attachments section (Android only — gated via PlatformCapabilities) ──
            if (PlatformCapabilities.attachmentsSupported) {
                val attachmentCount = item.attachments.size
                val attachmentsSubtitle = when (attachmentCount) {
                    0 -> stringResource(Res.string.detail_item_sheet_subtitle_no_attachments)
                    1 -> stringResource(Res.string.detail_item_sheet_subtitle_attachment_count_one, 1)
                    else -> stringResource(Res.string.detail_item_sheet_subtitle_attachment_count_other, attachmentCount)
                }
                val attachmentsIconTint = if (attachmentCount > 0)
                    MaterialTheme.colorScheme.primary
                else
                    MaterialTheme.colorScheme.onSurfaceVariant

                // Row header — static, no chevron; thumbnails expand inline below
                ItemDetailsSheetRow(
                    icon = if (attachmentCount > 0)
                        Icons.Filled.AttachFile
                    else
                        Icons.Outlined.AttachFile,
                    iconTint = attachmentsIconTint,
                    title = stringResource(Res.string.detail_item_sheet_action_attachments),
                    subtitle = attachmentsSubtitle,
                    showChevron = false,
                    // Tapping the row header opens the any-file/photo picker (same as the "+File" tile),
                    // so the whole "Attachments — tap to add" row is an add affordance, not just the tiles.
                    onClick = onAddFileClick,
                )

                // Inline thumbnails below — not wrapped in ItemDetailsSheetRow.
                // The parent Column has horizontal padding = ScreenPaddingHorizontal (16dp).
                // AttachmentsThumbnailRow uses zero horizontal contentPadding so tiles align
                // with the left edge of the other rows inside the same Column.
                AttachmentsThumbnailRow(
                    attachments = item.attachments,
                    onAttachmentClick = onAttachmentClick,
                    onAddImageClick = onAddImageClick,
                    onAddFileClick = onAddFileClick,
                    canAddMore = canAddAttachment,
                    modifier = Modifier.padding(top = AppDimens.SpacingSm, bottom = AppDimens.SpacingMd),
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            // ── Priority row ──
            val isImportant = item.priority > 0
            val priorityTitle = stringResource(
                if (isImportant) Res.string.item_priority_unmark
                else Res.string.item_priority_mark
            )
            val priorityIconTint = if (isImportant)
                MaterialTheme.colorScheme.primary
            else
                MaterialTheme.colorScheme.onSurfaceVariant

            ItemDetailsSheetRow(
                icon = if (isImportant) Icons.Filled.Star else Icons.Outlined.Star,
                iconTint = priorityIconTint,
                title = priorityTitle,
                subtitle = null,
                showChevron = false,
                onClick = onTogglePriority,
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // ── Move to… row (folder mode only) ──
            if (showMoveAction) {
                ItemDetailsSheetRow(
                    icon = Icons.AutoMirrored.Outlined.DriveFileMove,
                    iconTint = MaterialTheme.colorScheme.onSurfaceVariant,
                    title = stringResource(Res.string.folder_move),
                    subtitle = null,
                    showChevron = true,
                    onClick = onMoveClick,
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            // ── Host-contributed rows (Inbox: "Move to project", "Open project") ──
            hostActions?.invoke()

            Spacer(modifier = Modifier.height(AppDimens.SpacingSm))

            // ── Delete row ──
            ItemDetailsSheetRow(
                icon = Icons.Outlined.Delete,
                iconTint = MaterialTheme.colorScheme.error,
                title = stringResource(Res.string.detail_item_sheet_action_delete),
                subtitle = null,
                showChevron = false,
                titleColor = MaterialTheme.colorScheme.error,
                onClick = onDelete,
            )
        }
    }
}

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

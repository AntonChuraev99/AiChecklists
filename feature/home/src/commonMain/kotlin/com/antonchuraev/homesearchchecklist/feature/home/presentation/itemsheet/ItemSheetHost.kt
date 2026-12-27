package com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.filepicker.api.picker.FilePickerResult
import com.antonchuraev.homesearchchecklist.core.filepicker.api.picker.FilePickerType
import com.antonchuraev.homesearchchecklist.core.filepicker.api.picker.rememberFilePickerLauncher
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderDateTimePicker
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderSheet
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderSheetCallbacks
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderSheetState
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderTab
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.rememberReminderDelivery
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.withDelivery
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.AttachmentFullscreenViewer
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NoteDialog
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NotificationPermissionAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NotificationPermissionSheet
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.rememberNotificationPermissionController
import com.antonchuraev.homesearchchecklist.feature.home.presentation.exactalarm.LocalReminderAskShown
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxItemSheetSurface
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.surface
import org.koin.compose.koinInject

/**
 * Every surface the shared item sheet raises, in one place — for every host (the v2 Inbox, the Home
 * desk). The sheet itself is the checklist detail screen's [ItemDetailsSheet], the SAME composable, so
 * reminder, note, links, attachments and inline rename stay in step forever.
 *
 * [ItemDetailsSheet] renders rows only; each row's target surface is wired here (reminder sheet, note
 * dialog, date/time picker, notification-permission sheet, file pickers, fullscreen viewer) — a row
 * whose surface is missing is a tap that does nothing.
 *
 * Sub-surfaces REPLACE the sheet instead of stacking on it: two simultaneous `ModalBottomSheet`s fight
 * over the scrim and the predictive-back gesture. [ItemSheetUi.surface] arbitrates; the item id
 * survives, so dismissing a sub-surface returns to the item sheet.
 *
 * Compose it unconditionally while the host can have a sheet: the attachment pickers must still be
 * registered when the picker Activity returns.
 *
 * @param telegramSurface the reminder sheet's Telegram-delivery analytics surface.
 * @param onOpenProject "Open project" in the project chip, beside [onProjectClick].
 * @param onCheckedChange the host's own tick (with its undo and message); null hides the check.
 * @param onAlarmChange the "Remind me" switch → [ItemSheetController.setAlarmEnabled]; null hides it.
 * @param project the list the task lives in; [onProjectClick] opens the host's move picker or the list.
 * @param hostSurface a host-only surface ([InboxItemSheetSurface.MOVE_PICKER] on the Inbox).
 */
@Composable
internal fun ItemSheetHost(
    ui: ItemSheetUi,
    onAction: (ItemSheetAction) -> Unit,
    telegramSurface: String,
    onOpenProject: (() -> Unit)? = null,
    onCheckedChange: ((Boolean) -> Unit)? = null,
    onAlarmChange: ((Boolean) -> Unit)? = null,
    project: ItemSheetProject? = null,
    onProjectClick: (() -> Unit)? = null,
    hostSurface: @Composable (InboxItemSheetSurface) -> Unit = {},
) {
    // ── Attachment pickers ───────────────────────────────────────────────────────────────────
    // On the web a picker callback captures Compose state at composition time, so both `onAction` and
    // the pending id are read through rememberUpdatedState — the stale-closure trap hit before.
    val latestOnAction by rememberUpdatedState(onAction)
    val pendingAttachmentTaskId by rememberUpdatedState(ui.pendingAttachmentTaskId)
    val logger: AppLogger = koinInject()

    val onPicked: (String, FilePickerResult?) -> Unit = { launchedIntentTag, result ->
        val taskId = pendingAttachmentTaskId
        if (taskId == null) {
            // Never silent: a dropped result looks exactly like a picker that did nothing.
            logger.warning("ItemSheetAttachments", "$launchedIntentTag: no pending task — result dropped")
        } else if (result != null) {
            latestOnAction(
                ItemSheetAction.AttachmentPicked(
                    taskId = taskId,
                    sourcePath = result.filePath,
                    fileName = result.fileName,
                    mimeType = result.mimeType,
                )
            )
        }
    }

    val imagePicker = rememberFilePickerLauncher(type = FilePickerType.IMAGE) { result ->
        latestOnAction(ItemSheetAction.ImagePickerLaunched)
        onPicked("image picker", result)
    }
    val filePicker = rememberFilePickerLauncher(type = FilePickerType.ANY) { result ->
        latestOnAction(ItemSheetAction.FilePickerLaunched)
        onPicked("file picker", result)
    }
    LaunchedEffect(ui.triggerImagePicker) {
        if (ui.triggerImagePicker) imagePicker.launch()
    }
    LaunchedEffect(ui.triggerFilePicker) {
        if (ui.triggerFilePicker) filePicker.launch()
    }

    val item = ui.item ?: return
    val surface = ui.surface()

    if (surface == InboxItemSheetSurface.ITEM_SHEET && !LocalReminderAskShown.current) {
        ItemDetailsSheet(
            item = item,
            isEditingText = ui.textEditing,
            editingTextDraft = ui.textDraft,
            onStartTextEdit = { onAction(ItemSheetAction.TextEditStart) },
            onTextDraftChange = { onAction(ItemSheetAction.TextDraftChanged(it)) },
            onConfirmTextEdit = { onAction(ItemSheetAction.TextEditConfirm) },
            onReminderClick = { onAction(ItemSheetAction.ReminderClick) },
            onNoteClick = { onAction(ItemSheetAction.NoteClick) },
            onTogglePriority = { onAction(ItemSheetAction.TogglePriority) },
            onDelete = { onAction(ItemSheetAction.Delete) },
            onDismiss = { onAction(ItemSheetAction.Dismiss) },
            onAttachmentClick = { id -> onAction(ItemSheetAction.AttachmentClick(id)) },
            onAddImageClick = { onAction(ItemSheetAction.AddImageAttachment) },
            onAddFileClick = { onAction(ItemSheetAction.AddFileAttachment) },
            canAddAttachment = ui.canAddAttachment,
            onOpenProject = onOpenProject,
            onCheckedChange = onCheckedChange,
            dueActions = ItemSheetDueActions(
                onSetDate = { onAction(ItemSheetAction.ReminderPresetSelected(it)) },
                onClearDate = { onAction(ItemSheetAction.ReminderRemove) },
                onPickDate = { onAction(ItemSheetAction.CustomDateRequested) },
                onRepeatClick = { onAction(ItemSheetAction.ReminderTabSelected(ReminderTab.REPEAT)) },
                onAlarmChange = onAlarmChange,
            ),
            project = project,
            onProjectClick = onProjectClick,
            pausedSeries = ui.pausedSeries,
        )
    }

    hostSurface(surface)

    ui.noteDraft?.takeIf { surface == InboxItemSheetSurface.NOTE_DIALOG }?.let { draft ->
        NoteDialog(
            note = draft,
            onNoteChanged = { onAction(ItemSheetAction.NoteDraftChanged(it)) },
            onDismiss = { onAction(ItemSheetAction.NoteDismiss) },
            onConfirm = { onAction(ItemSheetAction.NoteSave) },
        )
    }

    // Asked BEFORE the reminder sheet is usable: on Android 13+ an alarm scheduled without the
    // notification permission is posted and dropped.
    if (surface == InboxItemSheetSurface.NOTIFICATION_PERMISSION) {
        val permission = rememberNotificationPermissionController { result ->
            onAction(ItemSheetAction.NotificationPermissionResult(result.granted, result.permanentlyDenied))
        }
        NotificationPermissionSheet(
            onEnableClick = {
                when (permission.request()) {
                    NotificationPermissionAction.SystemDialog ->
                        onAction(ItemSheetAction.NotificationPermissionRequested)
                    // Dialog no longer available: settings opened; resolve as a permanent denial so
                    // the sheet closes with the existing "permission denied" message.
                    NotificationPermissionAction.Settings ->
                        onAction(ItemSheetAction.NotificationPermissionResult(granted = false, settingsHandoff = true))
                    NotificationPermissionAction.AlreadyEnabled -> Unit
                }
            },
            onSkip = { onAction(ItemSheetAction.NotificationPermissionSkip) },
            onDismiss = { onAction(ItemSheetAction.NotificationPermissionSkip) },
        )
    }

    // The same shared ReminderSheet the detail screen opens for a per-item reminder. Held back while
    // the permission sheet or the date picker is up; the reminder state survives both.
    ui.reminder?.takeIf { surface == InboxItemSheetSurface.REMINDER_SHEET }?.let { reminder ->
        val delivery = rememberReminderDelivery(telegramSurface)
        ReminderSheet(
            state = ReminderSheetState(
                activeTab = reminder.tab,
                currentReminder = item.reminderAt,
                currentRepeatRule = item.repeatRule,
                pendingRepeatConfig = reminder.pendingRepeatConfig,
                showEndConditionPicker = reminder.showEndConditionPicker,
                lockedAtLimit = reminder.lockedAtLimit,
                showFullScreenOption = true,
                fullScreenEnabled = reminder.fullScreen,
            ).withDelivery(delivery),
            callbacks = ReminderSheetCallbacks(
                onTabSelected = { onAction(ItemSheetAction.ReminderTabSelected(it)) },
                onPresetSelected = { onAction(ItemSheetAction.ReminderPresetSelected(it)) },
                onCustomDateRequested = { onAction(ItemSheetAction.CustomDateRequested) },
                onRemoveReminder = { onAction(ItemSheetAction.ReminderRemove) },
                onSmartPresetSelected = { onAction(ItemSheetAction.SmartPresetSelected(it)) },
                onRepeatIntervalChanged = { onAction(ItemSheetAction.RepeatIntervalChanged(it)) },
                onWeekDayToggled = { onAction(ItemSheetAction.WeekDayToggled(it)) },
                onResetChecksToggled = { onAction(ItemSheetAction.ResetChecksToggled(it)) },
                onRepeatTimeChanged = { h, m -> onAction(ItemSheetAction.RepeatTimeChanged(h, m)) },
                onEndConditionClick = { onAction(ItemSheetAction.EndConditionClick) },
                onEndConditionSelected = { onAction(ItemSheetAction.EndConditionSelected(it)) },
                onDismissEndCondition = { onAction(ItemSheetAction.EndConditionDismiss) },
                onSaveRepeat = { onAction(ItemSheetAction.RepeatSave) },
                onRemoveRepeat = { onAction(ItemSheetAction.RepeatRemove) },
                onAddToCalendar = { onAction(ItemSheetAction.ReminderAddToCalendar) },
                onFullScreenToggled = { onAction(ItemSheetAction.ReminderFullScreenToggled(it)) },
                onDismiss = { onAction(ItemSheetAction.ReminderSheetDismiss) },
                onUpgradeClick = { onAction(ItemSheetAction.ReminderUpgradeClick) },
            ).withDelivery(delivery),
            covered = LocalReminderAskShown.current,
        )
    }

    ui.customPicker?.takeIf { surface == InboxItemSheetSurface.CUSTOM_DATE_PICKER }?.let { picker ->
        ReminderDateTimePicker(
            selectedDateMillis = picker.dateMillis,
            minDateMillis = picker.minDateMillis,
            initialHour = picker.initialHour,
            isTimeInPast = picker.timeInPast,
            onDateSelected = { onAction(ItemSheetAction.CustomDateSelected(it)) },
            onTimeChanged = { h, m -> onAction(ItemSheetAction.CustomTimeChanged(h, m)) },
            onTimeSelected = { h, m -> onAction(ItemSheetAction.CustomTimeSelected(h, m)) },
            onDismiss = { onAction(ItemSheetAction.CustomPickerDismiss) },
        )
    }

    // Drawn ON TOP of the item sheet (a Dialog, not a bottom sheet), matching the detail screen.
    ui.attachmentViewerFor?.let { initialAttachmentId ->
        if (item.attachments.isNotEmpty()) {
            AttachmentFullscreenViewer(
                attachments = item.attachments,
                initialAttachmentId = initialAttachmentId,
                onClose = { onAction(ItemSheetAction.AttachmentViewerClose) },
                onDelete = { id -> onAction(ItemSheetAction.AttachmentDelete(id)) },
                onOpenExternally = { id -> onAction(ItemSheetAction.AttachmentOpenExternally(id)) },
            )
        } else {
            // Last attachment deleted while the viewer was up — close it instead of showing a blank.
            LaunchedEffect(Unit) { onAction(ItemSheetAction.AttachmentViewerClose) }
        }
    }
}

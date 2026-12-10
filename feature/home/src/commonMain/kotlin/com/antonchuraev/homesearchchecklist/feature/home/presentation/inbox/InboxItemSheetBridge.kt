package com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox

import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemSheetAction

/**
 * The shared sheet host speaks [ItemSheetAction]; the Inbox screen keeps its own [InboxIntent] names
 * (tests and the intent channel pin them). Total and compile-checked: a new sheet action that is not
 * mapped here fails to build instead of becoming a dead row on the Inbox.
 */
internal fun ItemSheetAction.toInboxIntent(): InboxIntent = when (this) {
    ItemSheetAction.Dismiss -> InboxIntent.OnTaskSheetDismiss
    ItemSheetAction.TextEditStart -> InboxIntent.OnTaskTextEditStart
    is ItemSheetAction.TextDraftChanged -> InboxIntent.OnTaskTextDraftChanged(text)
    ItemSheetAction.TextEditConfirm -> InboxIntent.OnTaskTextEditConfirm
    ItemSheetAction.NoteClick -> InboxIntent.OnTaskNoteClick
    is ItemSheetAction.NoteDraftChanged -> InboxIntent.OnTaskNoteDraftChanged(text)
    ItemSheetAction.NoteSave -> InboxIntent.OnTaskNoteSave
    ItemSheetAction.NoteDismiss -> InboxIntent.OnTaskNoteDismiss
    ItemSheetAction.TogglePriority -> InboxIntent.OnToggleImportant
    ItemSheetAction.Delete -> InboxIntent.OnDeleteTask
    ItemSheetAction.ReminderClick -> InboxIntent.OnTaskReminderClick
    is ItemSheetAction.ReminderTabSelected -> InboxIntent.OnReminderTabSelected(tab)
    is ItemSheetAction.ReminderPresetSelected -> InboxIntent.OnReminderPresetSelected(triggerAtMillis)
    ItemSheetAction.ReminderRemove -> InboxIntent.OnReminderRemove
    ItemSheetAction.RepeatRemove -> InboxIntent.OnRepeatRemove
    ItemSheetAction.ReminderSheetDismiss -> InboxIntent.OnReminderSheetDismiss
    is ItemSheetAction.ReminderFullScreenToggled -> InboxIntent.OnReminderFullScreenToggled(enabled)
    ItemSheetAction.ReminderAddToCalendar -> InboxIntent.OnReminderAddToCalendar
    ItemSheetAction.ReminderUpgradeClick -> InboxIntent.OnReminderUpgradeClick
    is ItemSheetAction.RepeatTypeSelected -> InboxIntent.OnRepeatTypeSelected(type)
    is ItemSheetAction.SmartPresetSelected -> InboxIntent.OnSmartPresetSelected(config)
    is ItemSheetAction.RepeatIntervalChanged -> InboxIntent.OnRepeatIntervalChanged(interval)
    is ItemSheetAction.WeekDayToggled -> InboxIntent.OnWeekDayToggled(dayNumber)
    is ItemSheetAction.ResetChecksToggled -> InboxIntent.OnResetChecksToggled(enabled)
    is ItemSheetAction.RepeatTimeChanged -> InboxIntent.OnRepeatTimeChanged(hour, minute)
    ItemSheetAction.EndConditionClick -> InboxIntent.OnEndConditionClick
    is ItemSheetAction.EndConditionSelected -> InboxIntent.OnEndConditionSelected(condition)
    ItemSheetAction.EndConditionDismiss -> InboxIntent.OnEndConditionDismiss
    ItemSheetAction.RepeatSave -> InboxIntent.OnRepeatSave
    ItemSheetAction.CustomDateRequested -> InboxIntent.OnCustomDateRequested
    is ItemSheetAction.CustomDateSelected -> InboxIntent.OnCustomDateSelected(dateMillis)
    is ItemSheetAction.CustomTimeChanged -> InboxIntent.OnCustomTimeChanged(hour, minute)
    is ItemSheetAction.CustomTimeSelected -> InboxIntent.OnCustomTimeSelected(hour, minute)
    ItemSheetAction.CustomPickerDismiss -> InboxIntent.OnCustomPickerDismiss
    is ItemSheetAction.NotificationPermissionResult ->
        InboxIntent.OnNotificationPermissionResult(granted, permanentlyDenied, settingsHandoff)
    ItemSheetAction.NotificationPermissionRequested -> InboxIntent.OnNotificationPermissionRequested
    ItemSheetAction.NotificationPermissionSkip -> InboxIntent.OnNotificationPermissionSkip
    ItemSheetAction.AddImageAttachment -> InboxIntent.OnAddImageAttachment
    ItemSheetAction.AddFileAttachment -> InboxIntent.OnAddFileAttachment
    ItemSheetAction.ImagePickerLaunched -> InboxIntent.OnImagePickerLaunched
    ItemSheetAction.FilePickerLaunched -> InboxIntent.OnFilePickerLaunched
    is ItemSheetAction.AttachmentPicked -> InboxIntent.OnAttachmentPicked(taskId, sourcePath, fileName, mimeType)
    is ItemSheetAction.AttachmentClick -> InboxIntent.OnAttachmentClick(attachmentId)
    is ItemSheetAction.AttachmentDelete -> InboxIntent.OnAttachmentDelete(attachmentId)
    is ItemSheetAction.AttachmentOpenExternally -> InboxIntent.OnAttachmentOpenExternally(attachmentId)
    ItemSheetAction.AttachmentViewerClose -> InboxIntent.OnAttachmentViewerClose
}

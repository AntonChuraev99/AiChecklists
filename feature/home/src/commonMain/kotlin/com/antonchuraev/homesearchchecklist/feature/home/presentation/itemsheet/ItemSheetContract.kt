package com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet

import androidx.compose.runtime.Immutable
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatEndCondition
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.PendingRepeatConfig
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderTab
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxCustomPickerUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxItemReminderUi

/**
 * What the shared item-sheet host draws: the v1 [ItemDetailsSheet] and every surface it raises
 * (reminder sheet, note dialog, custom date picker, notification-permission sheet, attachment
 * pickers and viewer).
 *
 * One value for every host (Inbox, Home desk) so the sheet is the SAME interaction wherever it opens.
 * [item] is null while the sheet is shut, or while the row it was opened over is not (yet) readable —
 * the host still composes so the attachment pickers stay registered across the picker Activity.
 *
 * @property canAddAttachment the attachment quota for [item], already resolved against the user's
 *   limits (Remote Config through `UserLimits`), so the host never re-derives a gate.
 * @property pausedSeries the task as it was before its repeat was switched off in this sheet.
 * @property movePickerOpen the Inbox's own "Move to project" surface; the desk never sets it.
 */
@Immutable
data class ItemSheetUi(
    val item: ChecklistFillItem? = null,
    val textEditing: Boolean = false,
    val textDraft: String = "",
    val noteDraft: String? = null,
    val reminder: InboxItemReminderUi? = null,
    val customPicker: InboxCustomPickerUi? = null,
    val notificationPermissionOpen: Boolean = false,
    val attachmentViewerFor: String? = null,
    val triggerImagePicker: Boolean = false,
    val triggerFilePicker: Boolean = false,
    val pendingAttachmentTaskId: String? = null,
    val movePickerOpen: Boolean = false,
    val canAddAttachment: Boolean = true,
    val pausedSeries: ChecklistFillItem? = null,
)

/**
 * Everything the user can do inside the shared item sheet. Hosts forward these to their
 * [ItemSheetController]; the Inbox keeps its own `InboxIntent` names and maps them one to one.
 */
sealed interface ItemSheetAction {
    data object Dismiss : ItemSheetAction

    // Inline rename
    data object TextEditStart : ItemSheetAction
    data class TextDraftChanged(val text: String) : ItemSheetAction
    data object TextEditConfirm : ItemSheetAction

    // Note
    data object NoteClick : ItemSheetAction
    data class NoteDraftChanged(val text: String) : ItemSheetAction
    data object NoteSave : ItemSheetAction
    data object NoteDismiss : ItemSheetAction

    data object TogglePriority : ItemSheetAction
    data object Delete : ItemSheetAction

    // Reminder / repeat
    data object ReminderClick : ItemSheetAction
    data class ReminderTabSelected(val tab: ReminderTab) : ItemSheetAction
    data class ReminderPresetSelected(val triggerAtMillis: Long) : ItemSheetAction
    data object ReminderRemove : ItemSheetAction
    data object RepeatRemove : ItemSheetAction
    data object ReminderSheetDismiss : ItemSheetAction
    data class ReminderFullScreenToggled(val enabled: Boolean) : ItemSheetAction
    data object ReminderAddToCalendar : ItemSheetAction
    data object ReminderUpgradeClick : ItemSheetAction
    data class RepeatTypeSelected(val type: RepeatType) : ItemSheetAction
    data class SmartPresetSelected(val config: PendingRepeatConfig) : ItemSheetAction
    data class RepeatIntervalChanged(val interval: Int) : ItemSheetAction
    data class WeekDayToggled(val dayNumber: Int) : ItemSheetAction
    data class ResetChecksToggled(val enabled: Boolean) : ItemSheetAction
    data class RepeatTimeChanged(val hour: Int, val minute: Int) : ItemSheetAction
    data object EndConditionClick : ItemSheetAction
    data class EndConditionSelected(val condition: RepeatEndCondition) : ItemSheetAction
    data object EndConditionDismiss : ItemSheetAction
    data object RepeatSave : ItemSheetAction

    // Custom date/time picker
    data object CustomDateRequested : ItemSheetAction
    data class CustomDateSelected(val dateMillis: Long) : ItemSheetAction
    data class CustomTimeChanged(val hour: Int, val minute: Int) : ItemSheetAction
    data class CustomTimeSelected(val hour: Int, val minute: Int) : ItemSheetAction
    data object CustomPickerDismiss : ItemSheetAction

    // Notification permission (asked before a reminder can ring)
    data class NotificationPermissionResult(
        val granted: Boolean,
        val permanentlyDenied: Boolean = false,
        /** App settings opened instead of the OS dialog: resolves like a denial, sends no result event. */
        val settingsHandoff: Boolean = false,
    ) : ItemSheetAction
    data object NotificationPermissionRequested : ItemSheetAction
    data object NotificationPermissionSkip : ItemSheetAction

    // Attachments
    data object AddImageAttachment : ItemSheetAction
    data object AddFileAttachment : ItemSheetAction
    data object ImagePickerLaunched : ItemSheetAction
    data object FilePickerLaunched : ItemSheetAction

    /** [taskId] is carried: the picker leaves the app, and the write must target the row picked FOR. */
    data class AttachmentPicked(
        val taskId: String,
        val sourcePath: String,
        val fileName: String,
        val mimeType: String?,
    ) : ItemSheetAction
    data class AttachmentClick(val attachmentId: String) : ItemSheetAction
    data class AttachmentDelete(val attachmentId: String) : ItemSheetAction
    data class AttachmentOpenExternally(val attachmentId: String) : ItemSheetAction
    data object AttachmentViewerClose : ItemSheetAction
}

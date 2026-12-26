package com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox

import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemSheetUi

/**
 * Which ONE modal surface of the Inbox item sheet is on screen.
 *
 * Exists as a single value rather than as a chain of `if`s in the composable because the constraint
 * it enforces is not cosmetic: two simultaneous `ModalBottomSheet`s fight over the scrim and over
 * Android's predictive-back gesture, so at most one of these may ever be composed. Expressed as an
 * enum, "exactly one" is checkable by a test — the composable cannot drift into showing two.
 *
 * Ordering is the interaction order, innermost first: a surface raised FROM the reminder sheet (the
 * permission prompt, the date picker) wins over it, and the item sheet is what everything falls back
 * to. Every sub-surface leaves `sheetForTaskId` set, so dismissing one returns to the item sheet
 * instead of closing the whole stack.
 */
internal enum class InboxItemSheetSurface {
    /** No task sheet open at all. */
    NONE,
    ITEM_SHEET,
    MOVE_PICKER,
    NOTE_DIALOG,
    NOTIFICATION_PERMISSION,
    CUSTOM_DATE_PICKER,
    REMINDER_SHEET,
}

/**
 * @param taskFound whether the row [InboxScreenState.Content.sheetForTaskId] names is still in the
 *   pager. It can vanish under an open sheet — a sync deletes it, or "hide completed" filters it out
 *   the moment it is checked — and every surface below reads that row's data.
 */
internal fun resolveItemSheetSurface(
    content: InboxScreenState.Content,
    taskFound: Boolean,
): InboxItemSheetSurface = resolveItemSheetSurface(
    open = content.sheetForTaskId != null && taskFound,
    notificationPermissionOpen = content.itemSheet.notificationPermissionOpen,
    customPickerOpen = content.itemSheet.customPicker != null,
    reminderOpen = content.itemSheet.reminder != null,
    noteOpen = content.itemSheet.noteDraft != null,
    movePickerOpen = content.itemSheet.movePickerOpen,
)

/** The same arbitration for any host of the shared sheet (Inbox, Home desk) — ONE precedence order. */
internal fun ItemSheetUi.surface(): InboxItemSheetSurface = resolveItemSheetSurface(
    open = item != null,
    notificationPermissionOpen = notificationPermissionOpen,
    customPickerOpen = customPicker != null,
    reminderOpen = reminder != null,
    noteOpen = noteDraft != null,
    movePickerOpen = movePickerOpen,
)

private fun resolveItemSheetSurface(
    open: Boolean,
    notificationPermissionOpen: Boolean,
    customPickerOpen: Boolean,
    reminderOpen: Boolean,
    noteOpen: Boolean,
    movePickerOpen: Boolean,
): InboxItemSheetSurface = when {
    !open -> InboxItemSheetSurface.NONE
    notificationPermissionOpen -> InboxItemSheetSurface.NOTIFICATION_PERMISSION
    customPickerOpen -> InboxItemSheetSurface.CUSTOM_DATE_PICKER
    reminderOpen -> InboxItemSheetSurface.REMINDER_SHEET
    noteOpen -> InboxItemSheetSurface.NOTE_DIALOG
    movePickerOpen -> InboxItemSheetSurface.MOVE_PICKER
    else -> InboxItemSheetSurface.ITEM_SHEET
}

/**
 * The page [taskId] is on. A task is written into ITS list, never into the selected page's: a sync can
 * shift the pager under an open sheet.
 */
internal fun List<InboxPage>.pageOf(taskId: String): InboxPage? =
    firstOrNull { page -> page.tasks.any { it.fillItemId == taskId } }

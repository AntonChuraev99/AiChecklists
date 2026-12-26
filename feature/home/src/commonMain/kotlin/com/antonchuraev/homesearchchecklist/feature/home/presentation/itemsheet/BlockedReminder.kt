package com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NotificationPermissionAction

/**
 * Whether the task card must say that the reminder it shows will not arrive, and how it can be fixed:
 * the answer is [permission] itself (dialog or settings), null = nothing to warn about.
 *
 * Only a reminder that is still going to ring is a promise: a ticked task, a passed or muted one-shot and a
 * task without a time make none.
 */
internal fun blockedReminderFix(
    item: ChecklistFillItem,
    permission: NotificationPermissionAction,
    nowMillis: Long,
): NotificationPermissionAction? {
    if (permission == NotificationPermissionAction.AlreadyEnabled) return null
    if (item.checked || !item.hasActiveReminder) return null
    if (item.repeatRule == null) {
        val at = item.reminderAt ?: return null
        if (at <= nowMillis || !item.alarmEnabled) return null
    }
    return permission
}

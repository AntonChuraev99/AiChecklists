package com.antonchuraev.homesearchchecklist.feature.paywall.domain.model

import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigDefaults

/**
 * Represents the limits for free users.
 * Premium users have no limits.
 */
data class UserLimits(
    val maxChecklists: Int,
    val maxFillsPerChecklist: Int,
    val currentChecklistCount: Int,
    val isPremium: Boolean,
    // Weekly mode limits (separate from standard checklist limit)
    val maxWeeklyChecklists: Int = if (isPremium) Int.MAX_VALUE else 1,
    val currentWeeklyChecklistCount: Int = 0,
    // Free reminder limit, one-off and recurring alike (RC-driven: max_recurring_reminders_free). Premium = unlimited.
    val maxRecurringReminders: Int =
        if (isPremium) Int.MAX_VALUE else RemoteConfigDefaults.MAX_RECURRING_REMINDERS_FREE.toInt(),
    // Per-item attachment limit (RC-driven: max_attachments_per_item_free). Premium = unlimited.
    val maxAttachmentsPerItem: Int = if (isPremium) Int.MAX_VALUE else 3
) {
    val canCreateChecklist: Boolean
        get() = isPremium || currentChecklistCount < maxChecklists

    val remainingChecklists: Int
        get() = if (isPremium) Int.MAX_VALUE else maxOf(0, maxChecklists - currentChecklistCount)

    /** Whether the user can create a new weekly checklist. Free users: max 1, Premium: unlimited. */
    val canCreateWeeklyChecklist: Boolean
        get() = isPremium || currentWeeklyChecklistCount < maxWeeklyChecklists

    /** Whether the user can add another attachment to an item. Free: RC limit, Premium: unlimited. */
    fun canAddAttachment(currentAttachmentCount: Int): Boolean =
        isPremium || currentAttachmentCount < maxAttachmentsPerItem

    fun canCreateFill(currentFillCount: Int): Boolean =
        isPremium || currentFillCount < maxFillsPerChecklist

    fun remainingFills(currentFillCount: Int): Int =
        if (isPremium) Int.MAX_VALUE else maxOf(0, maxFillsPerChecklist - currentFillCount)
}

/**
 * The free-tier gate for one more reminder, one-off or recurring. Every screen asks it here, so none
 * can drift to a limit of its own. Only for a NEW reminder: editing an existing one is never gated.
 *
 * Limits that have not loaded yet (null) allow it: a paying user must not be locked out by a slow read.
 */
fun UserLimits?.canAddReminder(activeCount: Int): Boolean =
    this == null || isPremium || activeCount < maxRecurringReminders

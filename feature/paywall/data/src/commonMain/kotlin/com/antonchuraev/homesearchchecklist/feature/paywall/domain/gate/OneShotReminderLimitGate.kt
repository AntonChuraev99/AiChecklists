package com.antonchuraev.homesearchchecklist.feature.paywall.domain.gate

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository

/**
 * Free-tier ceiling on active reminders set through the reminder sheet (checklist-level and
 * per-item, counted by [ChecklistRepository.countActiveReminders]).
 *
 * No Remote Config key exists for this ceiling — adding one is a product decision — so the value is
 * the compiled-in [FREE_ACTIVE_REMINDERS], kept HERE and nowhere else. It used to be a literal `1` in
 * five places (checklist detail ×3, Inbox, create form); the Inbox and the detail screen show the
 * same sheet, so a divergent copy would let one surface arm what the other refuses.
 *
 * Errors from the count propagate: whether a failed read locks or unlocks the sheet is the caller's
 * UX decision (both current callers that guard it choose "unlocked" and log).
 */
class OneShotReminderLimitGate(
    private val checklistRepository: ChecklistRepository,
) {
    /**
     * True when the sheet must open LOCKED for a new reminder.
     *
     * @param isPremium premium users are never gated.
     * @param targetAlreadyHasReminder editing an existing reminder is never gated — it does not add
     *   one to the count.
     *
     * The count is read only when both of the above let the check through.
     */
    suspend fun isAtLimit(isPremium: Boolean, targetAlreadyHasReminder: Boolean): Boolean {
        if (isPremium || targetAlreadyHasReminder) return false
        val active = checklistRepository.countActiveReminders()
        return !isWithinFreeLimit(isPremium = false, currentCount = active, freeLimit = FREE_ACTIVE_REMINDERS)
    }

    companion object {
        /** Free-tier ceiling. Not in Remote Config — see the class note. */
        const val FREE_ACTIVE_REMINDERS: Int = 1
    }
}

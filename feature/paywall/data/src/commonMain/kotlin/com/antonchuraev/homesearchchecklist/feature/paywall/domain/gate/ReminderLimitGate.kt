package com.antonchuraev.homesearchchecklist.feature.paywall.domain.gate

import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigProvider
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.freeReminderLimit
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.countRemindersUnderFreeLimit
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.UserLimits
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.canAddReminder

/**
 * THE free-tier ceiling on active reminders, one-off and recurring alike.
 *
 * Two entry points, one rule:
 *  - the instance [isAtLimit] — a one-shot check that reads Remote Config itself and counts
 *    [countRemindersUnderFreeLimit] (the AI chat, the web facade): one-off dates and repeats of
 *    lists plus tasks of all fills, the count every screen uses too;
 *  - the companion [isAtLimit] — for holders of a [UserLimits] snapshot (every screen that observes
 *    `GetUserLimitsUseCase`).
 *
 * Both read the number from `freeReminderLimit()` and compare through [isWithinFreeLimit].
 *
 * A target that already has a reminder is never gated: a new time for it takes no extra place.
 * Errors from the count propagate: whether a failed read locks or unlocks the sheet is the caller's
 * UX decision (the callers that guard it choose "unlocked" and log).
 */
class ReminderLimitGate(
    private val remoteConfigProvider: RemoteConfigProvider,
    private val checklistRepository: ChecklistRepository,
) {
    /** Free-tier ceiling currently served by Remote Config (`max_recurring_reminders_free`). */
    fun freeLimit(): Int = remoteConfigProvider.freeReminderLimit()

    /** True when one more reminder is refused. The count is read only for a free user's new reminder. */
    suspend fun isAtLimit(isPremium: Boolean, targetAlreadyHasReminder: Boolean): Boolean {
        if (isPremium || targetAlreadyHasReminder) return false
        val active = checklistRepository.countRemindersUnderFreeLimit()
        return !isWithinFreeLimit(isPremium = false, currentCount = active, freeLimit = freeLimit())
    }

    companion object {
        /**
         * [limits] `null` = not loaded yet → allowed: a paying user must not be locked out by a slow read.
         *
         * @param activeCount what already takes a place; read only when the answer depends on it.
         */
        suspend fun isAtLimit(
            limits: UserLimits?,
            targetAlreadyHasReminder: Boolean,
            activeCount: suspend () -> Int,
        ): Boolean {
            if (limits == null || limits.isPremium || targetAlreadyHasReminder) return false
            return !limits.canAddReminder(activeCount())
        }
    }
}

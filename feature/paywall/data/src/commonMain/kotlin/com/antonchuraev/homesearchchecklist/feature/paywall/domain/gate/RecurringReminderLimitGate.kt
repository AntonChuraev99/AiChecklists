package com.antonchuraev.homesearchchecklist.feature.paywall.domain.gate

import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigProvider

/**
 * Free-tier ceiling on recurring reminders, as a one-shot check.
 *
 * For callers that act once rather than observe a screen — the web facade in `:shared`. Screens
 * observe `GetUserLimitsUseCase` and read `UserLimits.canCreateRecurringReminder`; both read the
 * ceiling through [freeRecurringReminderLimit] and compare through [isWithinFreeLimit].
 *
 * The caller supplies the count, because what counts as an active schedule is the caller's
 * population; it is read only for a free user.
 */
class RecurringReminderLimitGate(
    private val remoteConfigProvider: RemoteConfigProvider,
) {
    /** Free-tier ceiling currently served by Remote Config (`max_recurring_reminders_free`). */
    fun freeLimit(): Int = remoteConfigProvider.freeRecurringReminderLimit()

    /**
     * Whether one more recurring reminder fits. Premium short-circuits before [currentCount] and
     * Remote Config are read.
     */
    suspend fun canCreate(isPremium: Boolean, currentCount: suspend () -> Int): Boolean {
        if (isPremium) return true
        return isWithinFreeLimit(isPremium = false, currentCount = currentCount(), freeLimit = freeLimit())
    }
}

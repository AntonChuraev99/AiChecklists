package com.antonchuraev.homesearchchecklist.feature.paywall.domain.gate

import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigProvider
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.freeFillLimit

/**
 * Free-tier ceiling on the number of fills per checklist, as a one-shot check.
 *
 * For callers that act once rather than observe a screen — the web facade in `:shared`. Screens
 * observe `GetUserLimitsUseCase` and read `UserLimits.canCreateFill`; both read the ceiling through
 * [freeFillLimit] and compare through [isWithinFreeLimit].
 *
 * The premium flag is a parameter: each caller keeps the premium source it already had.
 */
class FillLimitGate(
    private val remoteConfigProvider: RemoteConfigProvider,
) {
    /** Free-tier ceiling currently served by Remote Config (`max_fills_free`). */
    fun freeLimit(): Int = remoteConfigProvider.freeFillLimit()

    /** Whether one more fill fits on a checklist that already has [currentCount] of them. */
    fun canCreate(isPremium: Boolean, currentCount: Int): Boolean =
        isPremium || isWithinFreeLimit(isPremium = false, currentCount = currentCount, freeLimit = freeLimit())
}

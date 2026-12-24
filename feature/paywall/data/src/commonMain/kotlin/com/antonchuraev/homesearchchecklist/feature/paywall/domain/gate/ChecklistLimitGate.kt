package com.antonchuraev.homesearchchecklist.feature.paywall.domain.gate

import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigProvider
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.freeChecklistLimit
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import kotlinx.coroutines.flow.first

/**
 * Free-tier ceiling on the number of checklists, as a one-shot check.
 *
 * For callers that act once rather than observe a screen — the AI chat's create tools. Screens that
 * show the limit observe `GetUserLimitsUseCase` and read `UserLimits.canCreateChecklist`; both read
 * the ceiling from the same Remote Config key ([freeChecklistLimit]) and compare through the same
 * [isWithinFreeLimit], so the chat cannot refuse a checklist the Home screen still offers a slot for.
 *
 * Counts [ChecklistRepository.projects] (system Inbox excluded) — the same population as
 * `GetUserLimitsUseCase`; counting the Inbox would cut free users one list short on the v2 layout.
 *
 * The premium flag is a parameter: each caller keeps the premium source it already had.
 */
class ChecklistLimitGate(
    private val remoteConfigProvider: RemoteConfigProvider,
    private val checklistRepository: ChecklistRepository,
) {
    /** Free-tier ceiling currently served by Remote Config. */
    fun freeLimit(): Int = remoteConfigProvider.freeChecklistLimit()

    /**
     * True when a FREE user already owns as many checklists as the free tier allows.
     * Premium short-circuits before the count is read.
     */
    suspend fun isFreeCeilingReached(isPremium: Boolean): Boolean {
        if (isPremium) return false
        val count = checklistRepository.projects.first().size
        return !isWithinFreeLimit(isPremium = false, currentCount = count, freeLimit = freeLimit())
    }
}

package com.antonchuraev.homesearchchecklist.feature.paywall.domain.gate

import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigDefaults
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigProvider
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.UserLimits

/**
 * Free-tier quota of attachments per checklist item.
 *
 * Two entry points, one rule:
 *  - [canAdd] — a one-shot check that reads Remote Config itself (the AI chat's attach tool);
 *  - [allows] — for holders of a [UserLimits] snapshot (screens observing `GetUserLimitsUseCase`),
 *    including the first frame before that snapshot arrives.
 *
 * The premium flag is a parameter: each caller keeps the premium source it already had.
 */
class AttachmentLimitGate(
    private val remoteConfigProvider: RemoteConfigProvider,
) {
    /** Free-tier quota currently served by Remote Config (`max_attachments_per_item_free`). */
    fun freeLimit(): Int = remoteConfigProvider.freeAttachmentLimitPerItem()

    /** Whether one more attachment fits on an item that already has [currentCount] of them. */
    fun canAdd(isPremium: Boolean, currentCount: Int): Boolean =
        isPremium || isWithinFreeLimit(isPremium = false, currentCount = currentCount, freeLimit = freeLimit())

    companion object {
        /**
         * Quota assumed while no [UserLimits] has been emitted yet: the in-code default of the same
         * Remote Config key, so the fallback cannot drift away from the key's own default.
         */
        val FALLBACK_FREE_LIMIT: Int = RemoteConfigDefaults.MAX_ATTACHMENTS_PER_ITEM_FREE.toInt()

        /**
         * Whether one more attachment fits, given the latest [limits] snapshot. `null` = limits not
         * loaded yet → treated as a free user at [FALLBACK_FREE_LIMIT].
         */
        fun allows(limits: UserLimits?, currentCount: Int): Boolean =
            limits?.canAddAttachment(currentCount)
                ?: isWithinFreeLimit(isPremium = false, currentCount = currentCount, freeLimit = FALLBACK_FREE_LIMIT)
    }
}

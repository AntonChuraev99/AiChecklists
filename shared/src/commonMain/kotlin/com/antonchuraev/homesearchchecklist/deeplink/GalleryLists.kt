package com.antonchuraev.homesearchchecklist.deeplink

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.gate.ChecklistLimitGate
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.premium.isPremiumUser
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.repository.PaywallRepository
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.UserDataRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Which list each gallery link made on this device, and whether a link may make one more. */
class GalleryLists(
    private val store: AppDatastore,
    private val repository: ChecklistRepository,
    private val limitGate: ChecklistLimitGate,
    private val paywallRepository: PaywallRepository,
    private val userDataRepository: UserDataRepository,
    private val logger: AppLogger,
) {
    /** The list the link with [slug] made earlier; null when there is none or it was deleted. */
    suspend fun find(slug: String): Long? {
        val id = store.observeLong(key(slug), NONE).first()
        return id.takeIf { id != NONE && repository.projects.first().any { it.id == id } }
    }

    /** Never fails: without the record the next tap on the link makes a second list, no worse than that. */
    suspend fun remember(slug: String, checklistId: Long) {
        runCatching { store.saveLong(key(slug), checklistId) }.onFailure { e ->
            if (e is CancellationException) throw e
            logger.error(TAG, "remembering the list of '$slug' failed: ${e.message}", e)
        }
    }

    /**
     * Never "yes" on a status that was not asked for: until RevenueCat answers, a subscriber on a cold start
     * reads as free. Without an answer in [STATUS_WAIT_MS] what is known decides.
     */
    suspend fun isFreeLimitReached(): Boolean {
        if (!isLimitReachedByKnownStatus()) return false
        askSubscriptionStatus()
        return isLimitReachedByKnownStatus()
    }

    private suspend fun askSubscriptionStatus() {
        runCatching {
            withTimeoutOrNull(STATUS_WAIT_MS) {
                // The refresh does nothing before RevenueCat is configured, and a link can come earlier.
                while (!paywallRepository.isConfigured()) delay(CONFIGURED_POLL_MS)
                paywallRepository.refreshSubscriptionStatus()
            } ?: logger.warning(TAG, "no subscription status in $STATUS_WAIT_MS ms, the free limit stands")
        }.onFailure { e ->
            if (e is CancellationException) throw e
            logger.error(TAG, "asking for the subscription status failed, the free limit stands: ${e.message}", e)
        }
    }

    /** The same premium rule as every limit on screen (`GetUserLimitsUseCase`). */
    private suspend fun isLimitReachedByKnownStatus(): Boolean = limitGate.isFreeCeilingReached(
        isPremium = isPremiumUser(
            subscriptionStatus = paywallRepository.subscriptionStatus.first(),
            firestorePremium = userDataRepository.getUserData().isPremium,
        ),
    )

    private fun key(slug: String) = "gallery_list_$slug"

    private companion object {
        const val TAG = "GalleryDeepLink"
        const val NONE = -1L
        const val STATUS_WAIT_MS = 3_000L
        const val CONFIGURED_POLL_MS = 100L
    }
}

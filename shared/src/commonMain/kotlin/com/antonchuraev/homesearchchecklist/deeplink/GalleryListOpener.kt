package com.antonchuraev.homesearchchecklist.deeplink

import kotlinx.coroutines.flow.filterNotNull

/**
 * Opens every list a gallery link made ([PendingGalleryDeepLink.offerList]). Never returns.
 *
 * Not opened at creation: on a cold start the splash (and onboarding) end by replacing the whole
 * stack, which wipes a route pushed earlier. A cancelled collector (Activity recreation) leaves the
 * id in [pending] for the next one.
 *
 * @param awaitScreen suspends until the app shell or onboarding is on screen.
 * @param leaveOnboarding ends onboarding when it is on screen, does nothing otherwise.
 */
suspend fun openListsFromGalleryLinks(
    pending: PendingGalleryDeepLink,
    awaitScreen: suspend () -> Unit,
    leaveOnboarding: suspend () -> Unit,
    openList: (checklistId: Long) -> Unit,
) {
    pending.listToOpen.filterNotNull().collect { checklistId ->
        awaitScreen()
        leaveOnboarding()
        if (pending.takeList(checklistId)) openList(checklistId)
    }
}

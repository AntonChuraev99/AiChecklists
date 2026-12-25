package com.antonchuraev.homesearchchecklist.core.common.api

/**
 * A list on its way from a link the app was opened with. The splash asks before it shows onboarding:
 * a person who came for a list gets the list.
 */
interface LinkedListArrival {
    /**
     * Waits out a link that is still being turned into a list. True when a list is waiting to be
     * opened; false at once when no link came, or when it ended without a list.
     */
    suspend fun awaitLinkedList(): Boolean
}

/**
 * `onboarding_completed` for a first run that a linked list ended: by the splash before onboarding
 * was shown, or while it was on screen. No `step_index`: no step finished it.
 */
fun AnalyticsTracker.onboardingCompletedByLink() {
    event(
        AnalyticsEvents.Onboarding.COMPLETED,
        mapOf(
            AnalyticsParams.VARIANT to "ai_welcome",
            AnalyticsParams.CHECKLIST_CREATED to "true",
            AnalyticsParams.SEED to "deeplink",
        ),
    )
}

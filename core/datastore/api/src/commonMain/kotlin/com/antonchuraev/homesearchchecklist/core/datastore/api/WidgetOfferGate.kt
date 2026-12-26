package com.antonchuraev.homesearchchecklist.core.datastore.api

/**
 * The ONE "add a widget to your home screen" offer per install (owner answer 9, FEATURE_SPEC §10.1),
 * backed by the device-global DataStore boolean `widget_promo_shown`.
 *
 * Three triggers share it — the onboarding's "Without notifications", the promo after the second checklist
 * (`App.kt`) and the desk offer after the first tick — and the first one wins. The key string lives only in the implementation:
 * two copies of it are exactly the drift this gate exists to prevent.
 *
 * The menu item "Add to home screen" and the export sheet never read it.
 */
interface WidgetOfferGate {

    /** True once any trigger has claimed the offer. An unreadable store reads as `true` (logged):
     * a missed offer is cheaper than showing it twice. */
    suspend fun isShown(): Boolean

    /** Marks the offer shown. Idempotent. */
    suspend fun markShown()

    /**
     * Check-and-mark in one serialized step: returns true exactly once per install, to the caller that
     * must then show the offer. The flag is written BEFORE this returns true, so a crash between the
     * write and the sheet loses one offer rather than showing it twice. A failed write returns false
     * (logged) — the offer is not shown when it could not be recorded.
     */
    suspend fun tryClaim(): Boolean
}

package com.antonchuraev.homesearchchecklist.core.common.api

// Home Deck values shared by modules that cannot see each other (FEATURE_SPEC §1 finding 5,
// docs/designs/home-desk-2026-11-27/FEATURE_SPEC.md): `feature/onboarding` has no dependency on
// `feature/home`, so the evening rule and the Q1 hand-off live here, below both.

/**
 * Local hour (0..23) from which the day is "evening" — owner decision 2026-11-29.
 *
 * ONE constant for three readers, so they can never disagree: the desk headline's switch to
 * tomorrow, the Today tile's hero day, and onboarding Q2's default "Tomorrow" chip.
 */
const val DESK_EVENING_START_HOUR: Int = 20

/**
 * Hands the onboarding Q1 picks to the first desk seed (FEATURE_SPEC §9). Stored per device in
 * DataStore (`desk_onboarding_picks`); the implementation lives in `core/datastore/impl`.
 *
 * Values are category keys (`DeskStarterCategory.key` in `feature/checklist`). An unknown key — a
 * newer build's category read by an older one — is kept by the store and skipped by the seed.
 *
 * Never throws: a read failure yields an empty list (logged), a write failure is logged and rethrown
 * only by [setPicks], so onboarding can tell the user nothing was saved.
 */
interface DeskOnboardingPicksStore {
    /** The stored picks in pick order; empty when none (Skip, RC `onboarding = none`, already seeded). */
    suspend fun getPicks(): List<String>

    /** Replaces the picks (at most [MAX_PICKS] are kept, in order). */
    suspend fun setPicks(keys: List<String>)

    /** Called by the desk once it has seeded from the picks, so a later re-seed starts clean. */
    suspend fun clearPicks()

    companion object {
        /** Q1 offers "Pick up to three, or skip." */
        const val MAX_PICKS: Int = 3
    }
}

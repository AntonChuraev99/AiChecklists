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
 * Resolves the list ⇄ Home default of this install (FEATURE_SPEC §6) from the splash gate, BEFORE
 * onboarding can mark itself passed — otherwise a new install would resolve as an existing user and
 * land on the Inbox. `feature/splash` cannot see `feature/home`, so the hand-off sits here; the
 * implementation (`HomeViewHolder`) lives in `feature/home`.
 *
 * Never throws: a failed read or write is logged and the install keeps today's Inbox for this session.
 */
fun interface HomeViewStartup {
    suspend fun resolveBeforeOnboarding(isOnboardingPassed: Boolean)
}

/**
 * The item onboarding Q2 just created, handed to the desk it lands on (FEATURE_SPEC §9 "Landing":
 * snackbar "Added · reminder …" with Undo, and the 2 s row highlight). In-process only — the landing
 * happens right after Q2 in the same process; a process death in between simply loses the snackbar.
 */
data class DeskLandingItem(
    val checklistId: Long,
    val fillId: Long,
    val itemId: String,
    val text: String,
    val reminderAtMillis: Long?,
)

/** One-slot, process-wide hand-off of [DeskLandingItem] from onboarding to the desk. */
class DeskOnboardingLanding {
    private var pending: DeskLandingItem? = null

    fun offer(item: DeskLandingItem) {
        pending = item
    }

    /** Returns the pending item once, then forgets it. */
    fun take(): DeskLandingItem? = pending.also { pending = null }
}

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

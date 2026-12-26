package com.antonchuraev.homesearchchecklist.core.datastore.api

/**
 * The list ⇄ Home choice of this install (`home_view`, Home Deck FEATURE_SPEC §6).
 *
 * Per device, never synced: a reinstall resolves again, and sync never rewrites it.
 *
 * Wire values are [HOME_VIEW_INBOX] / [HOME_VIEW_DESK]; they equal `HomeView.storageKey` in
 * `feature/home` (this module cannot see that enum). An unknown stored value reads as absent.
 */
interface HomeViewPrefsRepository {

    /** The stored wire value, or null when unresolved (or unreadable — logged). */
    suspend fun getHomeView(): String?

    /**
     * Persists the user's switch. Throws when the write does not land, so the caller keeps the
     * current view and shows `SaveFailed` (the `NavExperimentResolver.setVariant` failure contract).
     *
     * @throws IllegalArgumentException for a value other than the two wire values.
     */
    suspend fun setHomeView(value: String)

    /**
     * Resolves the default once per install — call it in the splash gate, BEFORE onboarding can mark
     * itself passed:
     * - a stored value wins ([HomeViewResolution.reason] = [HomeViewResolveReason.Stored]);
     * - absent and [isOnboardingPassed] → existing user → [HOME_VIEW_INBOX] is written;
     * - absent and not passed → new install → [HOME_VIEW_INBOX] too since 2026-12-26 (it was the desk),
     *   only the reason differs (covers RC `onboarding = none`, because the resolve runs before that
     *   path marks onboarding passed).
     *
     * [isOnboardingPassed] is the caller's `UserData.isOnboardingPassed` (the `is_onboarding_passed`
     * key is owned by `feature/user`; reading it here would duplicate the key string).
     *
     * Never throws. A write that does not land is logged and the computed view is still returned
     * ([HomeViewResolution.persisted] = false), so the next launch resolves again — the same answer,
     * since neither input changed.
     */
    suspend fun resolveHomeView(isOnboardingPassed: Boolean): HomeViewResolution

    companion object {
        const val HOME_VIEW_INBOX: String = "inbox"
        const val HOME_VIEW_DESK: String = "desk"
    }
}

/** Why [HomeViewResolution.view] was chosen; `home_view_resolved.reason` fires only for the last two. */
enum class HomeViewResolveReason { Stored, NewInstall, Existing }

data class HomeViewResolution(
    val view: String,
    val reason: HomeViewResolveReason,
    val persisted: Boolean = true,
)

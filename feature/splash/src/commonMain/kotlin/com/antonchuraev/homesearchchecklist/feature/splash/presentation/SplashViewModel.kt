package com.antonchuraev.homesearchchecklist.feature.splash.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavigator
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigKeys
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigProvider
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.session.BootUseCase
import com.antonchuraev.homesearchchecklist.feature.user.domain.model.UserData
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.NavExperimentResolver
import com.antonchuraev.homesearchchecklist.core.common.api.FirstInputStartup
import com.antonchuraev.homesearchchecklist.core.common.api.HomeViewStartup
import com.antonchuraev.homesearchchecklist.core.common.api.LinkedListArrival
import com.antonchuraev.homesearchchecklist.core.common.api.onboardingCompletedByLink
import com.antonchuraev.homesearchchecklist.core.datastore.api.ActivationPrefsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.FirstChecklistRepository
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigDefaults
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.user.domain.usecase.CompleteOnboardingUseCase
import com.antonchuraev.homesearchchecklist.feature.user.domain.usecase.GetFirstChecklistVariantUseCase
import com.antonchuraev.homesearchchecklist.feature.user.domain.usecase.GetFirstChecklistVariantUseCase.FirstChecklistVariant
import com.antonchuraev.homesearchchecklist.feature.user.domain.usecase.GetOnboardingVariantUseCase
import com.antonchuraev.homesearchchecklist.feature.user.domain.usecase.GetOnboardingVariantUseCase.OnboardingVariant
import org.jetbrains.compose.resources.getString
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class SplashViewModel(
    private val bootUseCase: BootUseCase,
    private val appNavigator: AppNavigator,
    private val appScope: CoroutineScope,
    private val logger: AppLogger,
    private val analyticsTracker: AnalyticsTracker,
    private val getOnboardingVariant: GetOnboardingVariantUseCase,
    private val completeOnboardingUseCase: CompleteOnboardingUseCase,
    private val remoteConfigProvider: RemoteConfigProvider,
    private val getFirstChecklistVariant: GetFirstChecklistVariantUseCase,
    private val checklistRepository: ChecklistRepository,
    private val firstChecklistRepository: FirstChecklistRepository,
    private val activationPrefsRepository: ActivationPrefsRepository,
    private val navExperimentResolver: NavExperimentResolver,
    private val homeViewStartup: HomeViewStartup,
    private val linkedListArrival: LinkedListArrival,
    private val firstInput: FirstInputStartup,
) : ViewModel() {

    init {
        log("start init")
        viewModelScope.launch {
            // Registration, background refresh (server sync, RevenueCat link, RC refresh) and the
            // awaited onboarding Remote Config fetch — the shared session rules (BootUseCase).
            val boot = bootUseCase()
            val userData = boot.userData
            val isNewUser = boot.isNewUser
            val rc = boot.remoteConfig

            // First-checklist A/B experiment: cohort attribution (all users) + auto-create
            // the starter checklist (new users only). Runs AFTER fetchAndActivate so the
            // variant is read from fresh RC, and BEFORE navigate so the first screen_view
            // already carries the `first_checklist_variant` user property.
            applyFirstChecklistExperiment(userData, isNewUser)

            // Navigation A/B arm — resolved HERE, before navigating, because Splash is the last
            // moment at which no shell is mounted. App.kt latches the arm as soon as a shell
            // appears: resolving it later would swap AdaptiveNavigationShell for V2NavigationShell
            // under a live screen, which disposes and recreates the whole NavDisplay subtree (the
            // user loses scroll position and in-progress edits) and re-roots the back stack
            // mid-task. Deliberately awaited rather than fire-and-forget for the same reason.
            //
            // A DataStore read, or the v2 default for an install that never opened Settings.
            val resolvedVariant = navExperimentResolver.ensureResolved()
            log("nav variant resolved before navigate: $resolvedVariant")

            // NOTE: the v1 Inbox rollback (ReconcileInboxForControlArmUseCase) used to run here and
            // was REMOVED on 2026-08-03. It cleared `isInbox` whenever the user resolved to v1, which
            // was correct while the arm was a permanent RC assignment. Now that v1/v2 is a setting the
            // user can flip back, clearing the flag on every visit to v1 would orphan the Inbox: the
            // next switch to v2 would auto-create a SECOND one and the captured tasks would sit in an
            // ordinary checklist nobody looks at. Reachability in v1 is solved where it belongs, in
            // the screen: MainScreenViewModel lists the unfiltered `checklists` flow, so an Inbox
            // holding tasks shows up as an ordinary row while KEEPING its flag — which is what makes
            // the switch reversible.

            // Home Deck: the list ⇄ Home default resolves HERE, before onboarding (or the RC `none`
            // path below) can mark itself passed — otherwise a new install reads as an existing user
            // and lands on the Inbox (FEATURE_SPEC §6, Risks). Never throws.
            homeViewStartup.resolveBeforeOnboarding(userData.isOnboardingPassed)

            // A first run that came from a gallery link skips onboarding once its list is there.
            val cameForList = !userData.isOnboardingPassed && awaitLinkedList()

            navigateTo(
                isOnboardingPassed = userData.isOnboardingPassed,
                cameForList = cameForList,
                rcActivated = rc?.activated,
                rcFetchMs = rc?.totalMs,
                rcError = rc?.error,
                rcAttempts = rc?.attempts,
                rcRecoveredOnAttempt = rc?.recoveredOnAttempt,
            )
        }
    }

    /**
     * Bounded: on a bad network the user gets the usual first run, and a list created later still
     * opens (App.kt takes them out of onboarding for it).
     */
    private suspend fun awaitLinkedList(): Boolean {
        val hasList = withTimeoutOrNull(LINKED_LIST_WAIT_MS) { linkedListArrival.awaitLinkedList() }
        if (hasList == null) {
            logger.warning(TAG, "linked list not ready after $LINKED_LIST_WAIT_MS ms, going on without it")
        }
        return hasList == true
    }

    /** Fire-and-forget: navigation does not wait for the flag to be written. */
    private fun completeOnboarding() {
        appScope.launch {
            try {
                completeOnboardingUseCase()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG, "completing onboarding failed: ${e.message}", e)
            }
        }
    }

    private suspend fun navigateTo(
        isOnboardingPassed: Boolean,
        cameForList: Boolean,
        rcActivated: Boolean? = null,
        rcFetchMs: Long? = null,
        rcError: String? = null,
        rcAttempts: Int? = null,
        rcRecoveredOnAttempt: Int? = null,
    ) {
        try {
            with(appNavigator) {
                if (isOnboardingPassed) {
                    firstInput.beforeHome(onboardingOff = false)
                    navigateToMainScreen(clearBackStack = true)
                } else {
                    val variant = getOnboardingVariant()
                    val variantName = when (variant) {
                        OnboardingVariant.NONE -> "none"
                        OnboardingVariant.AI_WELCOME -> "ai_welcome"
                    }
                    analyticsTracker.setUserProperties(mapOf("onboarding_type" to variantName))
                    // Surface RC resolution health so a future "experiment never assigns" bug
                    // (slow-network fetch miss → empty default → forced fallback arm) shows up in
                    // analytics, not only in user reports. RC_VALUE_EMPTY=true means the fetch
                    // returned nothing and we fell back to the client default — the exact signal
                    // that silently collapsed the A/B split to 0% none in prod.
                    val rawRcValue = remoteConfigProvider.getString(RemoteConfigKeys.ONBOARDING, "")
                    analyticsTracker.event(
                        AnalyticsEvents.Onboarding.RC_RESOLVED,
                        buildMap {
                            put(AnalyticsParams.VARIANT, variantName)
                            put(AnalyticsParams.RC_VALUE_EMPTY, rawRcValue.isEmpty())
                            rcActivated?.let { put(AnalyticsParams.RC_ACTIVATED, it) }
                            rcFetchMs?.let { put(AnalyticsParams.FETCH_MS, it) }
                            rcError?.let { put(AnalyticsParams.RC_ERROR, it) }
                            rcAttempts?.let { put(AnalyticsParams.RC_ATTEMPTS, it) }
                            rcRecoveredOnAttempt?.let { put(AnalyticsParams.RC_RECOVERED_ON_ATTEMPT, it) }
                        },
                    )
                    when (variant) {
                        OnboardingVariant.AI_WELCOME -> if (cameForList) {
                            analyticsTracker.onboardingCompletedByLink()
                            completeOnboarding()
                            navigateToMainScreen(clearBackStack = true)
                        } else {
                            navigateToWelcomeOnboarding()
                        }
                        OnboardingVariant.NONE -> {
                            // Skip onboarding entirely; persist as passed so future launches
                            // bypass the variant check even if RC flips back to ai_welcome.
                            completeOnboarding()
                            // Someone who came for a list gets the list, not a field over it.
                            if (!cameForList) firstInput.beforeHome(onboardingOff = true)
                            navigateToMainScreen(clearBackStack = true)
                        }
                    }
                }
            }
        } catch (e: IllegalStateException) {
            // Navigation lifecycle conflict after process death restore —
            // restored NavBackStackEntry may not have reached CREATED state yet.
            // Safe to ignore: user is already on the correct destination.
            log("navigateTo skipped: ${e.message}")
        }
    }

    /**
     * New-user activation setup (the `activation_bundle_v1` flag and its OFF arm were deleted on
     * 2026-10-14 — the bundle is the only path now).
     *
     *  - Sets the `first_checklist_variant` user property (legacy cohort attribution survives).
     *  - For a brand-new registration, persists the new-user-pending marker so the user's FIRST own
     *    checklist triggers the activation funnel downstream (reminder opt-in sheet, and the AI path's
     *    FIRST_AI_CHECKLIST_CREATED).
     *  - NO static "Your first checklist" seed any more: a new user lands on the AI first-run hero
     *    (classic layout, empty MainScreen) or on the system Inbox (v2 layout).
     *
     * Guarded so a failure here never blocks or crashes the splash flow.
     */
    private suspend fun applyFirstChecklistExperiment(userData: UserData, isNewUser: Boolean) {
        runCatching {
            val variant = getFirstChecklistVariant()
            analyticsTracker.setUserProperties(mapOf("first_checklist_variant" to variant.name))

            val uid = userData.userId
            if (isNewUser && uid.isNotBlank()) {
                log("mark new-user-pending uid=${uid.take(8)}")
                activationPrefsRepository.setNewUserPending(uid)
            }
        }.onFailure { e ->
            logger.error(TAG, "applyFirstChecklistExperiment failed: ${e.message}", e)
        }
    }

    private fun log(text: String){
        logger.debug(TAG , text)
    }

    companion object {
        private const val TAG = "SplashViewModel"

        /** How long the splash holds for a list from a link: a slow fetch, not a hung one. */
        private const val LINKED_LIST_WAIT_MS = 5_000L
    }
}

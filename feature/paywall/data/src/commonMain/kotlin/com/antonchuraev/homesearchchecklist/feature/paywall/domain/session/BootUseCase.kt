package com.antonchuraev.homesearchchecklist.feature.paywall.domain.session

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigProvider
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.repository.PaywallRepository
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.RestorePurchasesUseCase
import com.antonchuraev.homesearchchecklist.feature.user.domain.model.UserData
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.UserDataRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.measureTimedValue

/**
 * App boot — the session half of what the splash screen used to do inline (ADR 2026-11-18 §3,
 * step 3.2c): device registration, the background server sync + RevenueCat link + Remote Config
 * refresh, and the Remote Config fetch that the onboarding A/B assignment waits for.
 *
 * Compose-free and navigation-free: the caller decides where to go with the returned [BootResult]
 * (Android: `SplashViewModel`; web 3.3: the `:shared` facade). Experiment attribution and routing stay
 * with the caller.
 *
 * Step order, unchanged from the pre-extraction `SplashViewModel`:
 * 1. read the cached user;
 * 2. registered user → launch the background refresh on [appScope] (server sync, RevenueCat link,
 *    Remote Config refresh — three independent jobs);
 * 3. unregistered → `ensureUserRegistered()`; on success set the analytics user id and link
 *    RevenueCat on [appScope] (fire-and-forget);
 * 4. onboarding not passed → fetch + activate Remote Config with fast-only retries, awaited, so the
 *    A/B variant comes from the server and not from the client default.
 *
 * Re-running it is safe: a second boot finds the id the first one stored and never re-registers.
 */
class BootUseCase(
    private val userDataRepository: UserDataRepository,
    private val paywallRepository: PaywallRepository,
    private val restorePurchasesUseCase: RestorePurchasesUseCase,
    private val remoteConfigProvider: RemoteConfigProvider,
    private val analyticsTracker: AnalyticsTracker,
    private val appScope: CoroutineScope,
    private val logger: AppLogger,
) {

    suspend operator fun invoke(): BootResult {
        log("start getUserData()")
        val (cached, duration) = measureTimedValue { userDataRepository.getUserData() }
        log(
            "getUserData() took ${duration.inWholeMilliseconds}ms, userId=${cached.userId.take(8)}, " +
                "isBlank:${cached.userId.isBlank()}",
        )

        // Step 1: ensure we have a userId BEFORE fetching Remote Config so Firebase A/B Testing can
        // attribute the user to an experiment cohort.
        var isNewUser = false
        val userData = if (cached.userId.isNotBlank()) {
            startBackgroundRefresh(cached.userId)
            analyticsTracker.setUserId(cached.userId)
            cached
        } else {
            val result = userDataRepository.ensureUserRegistered()
            result.onSuccess { data ->
                isNewUser = data.isNewUser
                analyticsTracker.setUserId(data.userData.userId)
                appScope.launch { linkWithPaywall(data.userData.userId, isNewUser = data.isNewUser) }
            }.onFailure { e ->
                // The app still opens (offline-first); the next boot or the first AI call registers.
                logger.error(TAG, "boot: ensureUserRegistered failed: ${e.message}", e)
            }
            result.getOrNull()?.userData ?: cached
        }

        val remoteConfig = if (!userData.isOnboardingPassed) {
            // Reactively await the real fetch — NO fixed timeout cap. fetchAndActivate() suspends
            // exactly until the fetch completes; the dead-network ceiling is Firebase RC's own
            // fetchTimeout. A hard 3s cap aborted slow first-launch fetches on real devices, so the
            // A/B assignment never arrived and the onboarding variant silently fell back to the
            // client default.
            val rc = fetchAndActivateWithFastRetry()
            if (!rc.activated) {
                // Recorded, not swallowed: a prod-only signing / App Check fetch rejection must land
                // in Crashlytics AND in the onboarding_rc_resolved.rc_error analytics param.
                logger.error(
                    TAG,
                    "RC fetchAndActivate failed before onboarding (variant falls back to client default) — rcError=${rc.error}",
                    remoteConfigProvider.lastFetchError(),
                )
            }
            log(
                "fetchAndActivate (onboarding pending) activated=${rc.activated} took ${rc.totalMs}ms, " +
                    "attempts=${rc.attempts}, recoveredOnAttempt=${rc.recoveredOnAttempt}, " +
                    "hasUserId=${userData.userId.isNotBlank()}",
            )
            rc
        } else {
            null
        }

        return BootResult(userData = userData, isNewUser = isNewUser, remoteConfig = remoteConfig)
    }

    /**
     * Registered user: refresh the server-side state without holding the splash. Each job is
     * independent, so one failing (offline) never cancels the others.
     */
    private fun startBackgroundRefresh(userId: String) {
        appScope.launch {
            launch {
                backgroundStep("syncWithServer") {
                    userDataRepository.syncWithServer().onFailure { e ->
                        logger.warning(TAG, "background syncWithServer failed: ${e.message}")
                    }
                }
            }
            launch { linkWithPaywall(userId, isNewUser = false) }
            // Refresh Remote Config so A/B variants & feature flags apply on next launch.
            launch { backgroundStep("fetchAndActivate") { remoteConfigProvider.fetchAndActivate() } }
        }
    }

    /**
     * Best-effort background step: a throw is logged and stops only this step. Before the extraction
     * these ran under a bare `runCatching`, which also swallowed cancellation and logged nothing.
     */
    private suspend fun backgroundStep(name: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            logger.warning(TAG, "background $name failed: ${e.message}")
        }
    }

    /**
     * Links the user with RevenueCat.
     *
     * Always calls [PaywallRepository.logIn] regardless of the local linked flag — RevenueCat's logIn
     * is idempotent, so this corrects drift between the anonymous RC customer and our server UUID on
     * every launch. Auto-restore runs exactly once: the first successful link of a returning user
     * whose account was not yet linked locally.
     */
    private suspend fun linkWithPaywall(userId: String, isNewUser: Boolean) {
        try {
            if (!paywallRepository.isConfigured()) return

            // Read before logIn — gates the one-time auto-restore.
            val wasLinked = userDataRepository.isPaywallLinked()

            paywallRepository.logIn(userId)
                .onSuccess { loginResult ->
                    if (!wasLinked) {
                        userDataRepository.setPaywallLinked(true)
                    }
                    // Defensive refresh: logIn may return a cached status.
                    paywallRepository.refreshSubscriptionStatus()

                    if (!wasLinked && !isNewUser && !loginResult.isNewCustomer) {
                        restorePurchasesUseCase()
                    }
                    log(
                        "linkWithPaywall: logIn success, isNewCustomer=${loginResult.isNewCustomer}, " +
                            "wasLinked=$wasLinked",
                    )
                }
                .onFailure { err ->
                    // No throwable on purpose — unchanged from before the extraction, so the
                    // Crashlytics non-fatal volume does not move with this refactor.
                    logger.error(TAG, "linkWithPaywall failed: ${err.message}")
                }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            logger.error(TAG, "linkWithPaywall threw: ${e.message}", e)
        }
    }

    /**
     * Fetch + activate Remote Config for the onboarding gate, with up to [RC_MAX_FAST_ATTEMPTS]
     * fast-only attempts.
     *
     * The biggest transient cause of a failed first fetch is the Firebase Installations token racing
     * the very first fetch on a cold start; it can need more than one retry to settle. Only FAST,
     * transient failures are re-issued: a slow failure means the SDK fetch timeout elapsed (offline),
     * and authorization / throttling failures are not client-recoverable.
     */
    private suspend fun fetchAndActivateWithFastRetry(): RemoteConfigBootFetch {
        var totalMs = 0L
        repeat(RC_MAX_FAST_ATTEMPTS) { attempt ->
            val (ok, d) = measureTimedValue {
                try {
                    remoteConfigProvider.fetchAndActivate()
                } catch (e: CancellationException) {
                    // Never swallow cancellation: retrying inside a cancelled scope is a leak.
                    throw e
                } catch (e: Throwable) {
                    false
                }
            }
            val ms = d.inWholeMilliseconds
            totalMs += ms
            val attemptsSoFar = attempt + 1
            if (ok) {
                return RemoteConfigBootFetch(
                    activated = true,
                    totalMs = totalMs,
                    attempts = attemptsSoFar,
                    recoveredOnAttempt = attemptsSoFar,
                    error = describe(remoteConfigProvider.lastFetchError()),
                )
            }
            if (ms > RC_FAST_FAIL_CEILING_MS || !isTransientFetchError(remoteConfigProvider.lastFetchError())) {
                return RemoteConfigBootFetch(
                    activated = false,
                    totalMs = totalMs,
                    attempts = attemptsSoFar,
                    recoveredOnAttempt = 0,
                    error = describe(remoteConfigProvider.lastFetchError()),
                )
            }
            if (attempt < RC_MAX_FAST_ATTEMPTS - 1) {
                log(
                    "fetchAndActivate failed fast (${ms}ms) — transient retry ${attempt + 1}/" +
                        "${RC_MAX_FAST_ATTEMPTS - 1} (likely FIS token race)",
                )
                delay(RC_RETRY_BACKOFF_MS)
                totalMs += RC_RETRY_BACKOFF_MS
            }
        }
        return RemoteConfigBootFetch(
            activated = false,
            totalMs = totalMs,
            attempts = RC_MAX_FAST_ATTEMPTS,
            recoveredOnAttempt = 0,
            error = describe(remoteConfigProvider.lastFetchError()),
        )
    }

    private fun describe(error: Throwable?): String? = error?.let { "${it::class.simpleName}: ${it.message}" }

    /**
     * A fast failure is worth retrying ONLY if it is a genuine transient (FIS token race). A null
     * error with a false result (e.g. an empty activation) counts as transient — a retry is cheap.
     */
    private fun isTransientFetchError(error: Throwable?): Boolean {
        val message = error?.message?.lowercase() ?: return true
        if ("not authorized" in message || "api key" in message) return false
        if ("throttl" in message) return false
        return true
    }

    private fun log(text: String) {
        logger.debug(TAG, text)
    }

    private companion object {
        // Log tag kept from the pre-extraction class so existing log searches still match.
        const val TAG = "SplashViewModel"

        // A failure faster than this is treated as transient, not the SDK fetch timeout (offline):
        // only fast failures are retried, so an offline first launch is never multi-waited.
        const val RC_FAST_FAIL_CEILING_MS = 3000L

        // Total fast-only attempts before proceeding on client defaults.
        const val RC_MAX_FAST_ATTEMPTS = 3

        // Backoff between fast retries, to let the Firebase Installations token propagate.
        const val RC_RETRY_BACKOFF_MS = 200L
    }
}

/**
 * Outcome of [BootUseCase].
 *
 * @property userData the user after registration (the cached one if registration failed)
 * @property isNewUser true only when THIS boot registered a brand-new server user
 * @property remoteConfig the awaited Remote Config fetch; null when onboarding is already passed
 *   (the fetch then runs in the background and nobody waits for it)
 */
data class BootResult(
    val userData: UserData,
    val isNewUser: Boolean,
    val remoteConfig: RemoteConfigBootFetch?,
)

/**
 * Health of the boot-time Remote Config fetch — feeds the `onboarding_rc_resolved` telemetry.
 *
 * @property activated did fetchAndActivate() ultimately succeed
 * @property totalMs time spent across all attempts and backoffs
 * @property attempts fetch attempts issued (1-based)
 * @property recoveredOnAttempt 1-based index of the succeeding attempt, 0 if none did
 * @property error `"<Class>: <message>"` of the provider's last fetch error, null when none
 */
data class RemoteConfigBootFetch(
    val activated: Boolean,
    val totalMs: Long,
    val attempts: Int,
    val recoveredOnAttempt: Int,
    val error: String?,
)

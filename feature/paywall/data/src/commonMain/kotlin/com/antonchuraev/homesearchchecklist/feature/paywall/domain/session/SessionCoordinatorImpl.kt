package com.antonchuraev.homesearchchecklist.feature.paywall.domain.session

import com.antonchuraev.homesearchchecklist.core.auth.api.GoogleAuthRepository
import com.antonchuraev.homesearchchecklist.core.auth.api.GoogleAuthState
import com.antonchuraev.homesearchchecklist.core.auth.api.SignInException
import com.antonchuraev.homesearchchecklist.core.auth.api.SignInRedirectStartedException
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AppResult
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.FirestoreSyncDataSource
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.SyncRepository
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.SubscriptionStatus
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.premium.isPremiumUser
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.repository.PaywallRepository
import com.antonchuraev.homesearchchecklist.feature.user.data.device.getPlatformName
import com.antonchuraev.homesearchchecklist.feature.user.domain.model.UserData
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.UserDataRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.coroutines.cancellation.CancellationException

/**
 * Production [SessionCoordinator]. Each rule below was moved here unchanged from the screen that
 * used to own it; the origin is named on each member.
 */
@OptIn(ExperimentalAtomicApi::class)
class SessionCoordinatorImpl(
    private val userDataRepository: UserDataRepository,
    private val paywallRepository: PaywallRepository,
    private val googleAuthRepository: GoogleAuthRepository,
    private val syncRepository: SyncRepository,
    private val checklistRepository: ChecklistRepository,
    private val firestoreSyncDataSource: FirestoreSyncDataSource,
    private val analyticsTracker: AnalyticsTracker,
    private val appScope: CoroutineScope,
    private val logger: AppLogger,
    private val platformName: () -> String = { getPlatformName() },
) : SessionCoordinator {

    private val started = AtomicBoolean(false)

    override val session: StateFlow<SessionState> = combine(
        userDataRepository.getUserDataFlow(),
        // RevenueCat may not have answered yet; the Firestore half alone is the honest first value.
        paywallRepository.subscriptionStatus.onStart { emit(SubscriptionStatus.FREE) },
    ) { userData, subscription -> userData.toSession(subscription) }
        .distinctUntilChanged()
        .stateIn(
            scope = appScope,
            started = SharingStarted.WhileSubscribed(SESSION_STOP_TIMEOUT_MS),
            initialValue = userDataRepository.getUserDataFlow().value.toSession(SubscriptionStatus.FREE),
        )

    // ── App-lifetime listeners (was: App.kt → UserCreditsSync.start()) ──────────────────────────

    override fun start() {
        if (!started.compareAndSet(expectedValue = false, newValue = true)) {
            logger.debug(TAG, "start: already started — ignored")
            return
        }
        appScope.launch { observeAndConverge() }
        appScope.launch { observeCreditsDoc() }
    }

    /**
     * Self-healing identity convergence. Credits are keyed by the device-registration id (the
     * `USER_ID_KEY` credit doc), Google identity by `google_uid`. A device that linked Google before
     * id switching shipped is stranded on its own device-id doc; whenever Firebase Auth is
     * authenticated, resolve the canonical `google_uid` doc and switch the stored id to it. The
     * credits listener keys off the same id, so it re-attaches by itself.
     */
    private suspend fun observeAndConverge() {
        googleAuthRepository.authState
            .filterIsInstance<GoogleAuthState.Authenticated>()
            .map { it.user.firebaseUid }
            .distinctUntilChanged()
            .collectLatest { googleUid ->
                if (googleUid.isBlank()) return@collectLatest
                when (val result = firestoreSyncDataSource.findUserIdByGoogleUid(googleUid)) {
                    is AppResult.Success ->
                        result.data?.let { canonical -> userDataRepository.convergeUserIdToCanonical(canonical) }
                    is AppResult.Error ->
                        logger.warning(TAG, "convergence lookup failed: ${result.exception.message}")
                    AppResult.Loading -> Unit
                }
            }
    }

    /**
     * Real-time listener on the (canonical) credit doc `users/{userId}`: AI credits are deducted
     * server-side on every AI call, so a deduction made on another device reaches this one only
     * through this listener.
     */
    private suspend fun observeCreditsDoc() {
        userDataRepository.getUserDataFlow()
            .map { it.userId }
            .distinctUntilChanged()
            .collectLatest { userId ->
                if (userId.isBlank()) return@collectLatest
                logger.debug(TAG, "attaching credit listener for userId=${userId.take(8)}...")
                firestoreSyncDataSource.observeUserDoc(userId).collect { result ->
                    when (result) {
                        is AppResult.Success -> result.data?.let { snapshot ->
                            userDataRepository.updateCachedCredits(
                                aiCredits = snapshot.aiCredits,
                                isPremium = snapshot.isPremium,
                            )
                        }
                        is AppResult.Error ->
                            logger.warning(TAG, "credit listener error: ${result.exception.message}")
                        AppResult.Loading -> Unit
                    }
                }
            }
    }

    // ── Session restore + sync trigger (was: MainScreenViewModel.init) ──────────────────────────

    override suspend fun restoreSession() {
        googleAuthRepository.restoreSession()
    }

    /**
     * [SyncRepository.pushPendingChanges] reports failure as a RETURN value, so it is read here: a
     * failed push stays non-fatal (rows stay dirty, the next emission retries) but is logged, or sync
     * degrades to a silent no-op. It is a documented no-op while signed out.
     */
    override suspend fun pushPendingChangesOnLocalEdits() {
        checklistRepository.checklists.collect {
            val result = syncRepository.pushPendingChanges()
            if (result is AppResult.Error) {
                logger.error(TAG, "main_pending_sync_push_failed", result.exception)
            }
        }
    }

    // ── Google sign-in → link (was: MainScreenViewModel.handleSignInClick + App.kt handleSignIn) ─

    override suspend fun signInWithGoogle(trackFunnel: Boolean): SignInOutcome {
        // login_started pairs with exactly one terminal login_success / login_failed.
        if (trackFunnel) analyticsTracker.event(AnalyticsEvents.Auth.LOGIN_STARTED)
        val funnel = LoginFunnel(trackFunnel)
        try {
            val signIn = googleAuthRepository.signInWithGoogle()
            val signInError = signIn.exceptionOrNull()
            if (signInError != null) {
                if (signInError is SignInRedirectStartedException) {
                    // The page is leaving for Google: completeGoogleLinkAfterRestore closes the pair.
                    funnel.handOff()
                    logger.info(TAG, "signInWithGoogle: redirect started, the next page load finishes it")
                } else {
                    logger.error(TAG, "signInWithGoogle failed: ${signInError.message}", signInError)
                    // error_code = the STABLE SignInError.code the Android provider forwards (R8-safe);
                    // simpleName only for untyped throwables.
                    funnel.failed(
                        code = (signInError as? SignInException)?.error?.code
                            ?: signInError::class.simpleName ?: "unknown",
                        message = signInError.message,
                    )
                }
                return SignInOutcome.Failure(classifySignInError(signInError), signInError)
            }
            return linkAuthenticatedAccount(funnel)
        } finally {
            funnel.closeAsCancelledIfOpen()
        }
    }

    override suspend fun completeGoogleLinkAfterRestore(trackFunnel: Boolean): SignInOutcome? {
        val funnel = LoginFunnel(trackFunnel)
        try {
            if (googleAuthRepository.authState.value !is GoogleAuthState.Authenticated) {
                if (trackFunnel) logger.warning(TAG, "redirect sign-in returned without a Firebase user")
                funnel.failed(code = "redirect_no_user")
                return null
            }
            // getUserData(), not the flow's value: right after boot the flow may still hold its default,
            // which reads as "not linked".
            if (userDataRepository.getUserData().isGoogleLinked) {
                funnel.handOff()
                return null
            }
            return linkAuthenticatedAccount(funnel)
        } finally {
            funnel.closeAsCancelledIfOpen()
        }
    }

    /** Firebase has the user; link that account on the server and close the funnel. */
    private suspend fun linkAuthenticatedAccount(funnel: LoginFunnel): SignInOutcome {
        val idToken = googleAuthRepository.getIdToken()
        if (idToken == null) {
            // Google credential obtained but no Firebase token — distinct from a cancelled
            // sign-in, and surfaced rather than returned silently.
            logger.error(TAG, "signIn: getIdToken() returned null — account link skipped")
            funnel.failed(code = "null_id_token")
            return SignInOutcome.Failure(SignInFailureReason.UNAVAILABLE, null)
        }

        // linkGoogleAccount RETURNS Result.failure (e.g. "User not registered") far more often
        // than it throws; runCatching folds the throwing path into the same Result so both are
        // handled — a dropped failure once showed "Signed in" on an account linked to nothing.
        val link = runCatching { userDataRepository.linkGoogleAccount(idToken, platformName()) }
            .getOrElse { e ->
                if (e is CancellationException) throw e
                Result.failure(e)
            }
        val linkError = link.exceptionOrNull()
        if (linkError != null) {
            logger.error(TAG, "linkGoogleAccount failed: ${linkError.message}", linkError)
            funnel.failed(code = "link_failed", message = linkError.message)
            return SignInOutcome.Failure(SignInFailureReason.UNAVAILABLE, linkError)
        }
        funnel.succeeded()
        return SignInOutcome.Success(link.getOrThrow())
    }

    /** The terminal of one `login_started`: at most one is emitted; a disabled funnel emits none. */
    private inner class LoginFunnel(private val enabled: Boolean) {
        private var closed = false

        fun succeeded() {
            closed = true
            if (enabled) analyticsTracker.event(AnalyticsEvents.Auth.LOGIN_SUCCESS)
        }

        fun failed(code: String, message: String? = null) {
            closed = true
            if (!enabled) return
            analyticsTracker.event(
                AnalyticsEvents.Auth.LOGIN_FAILED,
                buildMap {
                    put(AnalyticsParams.ERROR_CODE, code)
                    message?.let { put(AnalyticsParams.ERROR_MESSAGE, it) }
                },
            )
        }

        /** No terminal here: another page load emits it, or it was already emitted. */
        fun handOff() {
            closed = true
        }

        /** Cancelled before any terminal (screen disposed mid sign-in): still close the pair. */
        suspend fun closeAsCancelledIfOpen() {
            if (!closed) withContext(NonCancellable) { failed(code = "USER_CANCELED") }
        }
    }

    // ── Sign-out (was: MainScreenViewModel.handleSignOutClick + App.kt handleSignOut) ───────────

    override suspend fun signOut(): Result<Unit> = try {
        syncRepository.stopListening()
        googleAuthRepository.signOut()
        userDataRepository.clearGoogleAccountData()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        logger.error(TAG, "signOut failed: ${e.message}", e)
        Result.failure(e)
    }

    private fun UserData.toSession(subscription: SubscriptionStatus) = SessionState(
        userId = userId,
        kind = if (isGoogleLinked) SessionKind.GOOGLE else SessionKind.ANONYMOUS,
        googleEmail = googleEmail,
        googleDisplayName = googleDisplayName,
        googlePhotoUrl = googlePhotoUrl,
        isPremium = isPremiumUser(subscription, firestorePremium = isPremium),
        aiCredits = aiCredits,
        isOnboardingPassed = isOnboardingPassed,
    )

    private companion object {
        const val TAG = "Session"
        const val SESSION_STOP_TIMEOUT_MS = 5_000L
    }
}

/**
 * Maps a Google sign-in failure to a reason with a concrete explanation. Matches on the STABLE
 * Credential Manager type id the Android provider forwards as the message prefix (not R8-obfuscated).
 * Moved verbatim from `MainScreenViewModel.signInErrorSnackbarKey`.
 */
internal fun classifySignInError(error: Throwable): SignInFailureReason {
    val msg = error.message.orEmpty()
    return when {
        msg.contains("TYPE_NO_CREDENTIAL", ignoreCase = true) ||
            msg.contains("No credentials", ignoreCase = true) -> SignInFailureReason.NO_ACCOUNT
        msg.contains("TYPE_USER_CANCELED", ignoreCase = true) ||
            msg.contains("cancel", ignoreCase = true) -> SignInFailureReason.CANCELLED
        msg.contains("SignInWithIdp", ignoreCase = true) ||
            msg.contains("blocked", ignoreCase = true) ||
            msg.contains("internal error", ignoreCase = true) -> SignInFailureReason.UNAVAILABLE
        msg.contains("network", ignoreCase = true) ||
            msg.contains("TYPE_INTERRUPTED", ignoreCase = true) ||
            msg.contains("timeout", ignoreCase = true) -> SignInFailureReason.NETWORK
        else -> SignInFailureReason.GENERIC
    }
}

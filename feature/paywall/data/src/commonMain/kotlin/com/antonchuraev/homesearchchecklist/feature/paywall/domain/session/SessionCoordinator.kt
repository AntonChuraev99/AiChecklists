package com.antonchuraev.homesearchchecklist.feature.paywall.domain.session

import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.LinkGoogleAccountResult
import kotlinx.coroutines.flow.StateFlow

/**
 * The account session of the running app, in one Compose-free place (ADR 2026-11-18 §3, step 3.2c):
 * what the session IS ([session]) and the lifecycle around it — restoring the Firebase session,
 * Google sign-in → account link, sign-out, the live credits listener and the local-edit → push
 * trigger. App boot is [BootUseCase].
 *
 * Android calls it from `MainScreenViewModel` and `App.kt`; the web (3.3) calls the same object through
 * the `:shared` facade (`subscribeSession`, `signInWithGoogle`, `signOut`). Firebase is never touched
 * here directly — only through `GoogleAuthRepository`, `UserDataRepository`, `SyncRepository` and
 * `FirestoreSyncDataSource`, which the web implements on top of its TypeScript ports (ADR §4).
 *
 * Outcomes are typed; user-facing text is the caller's job.
 */
interface SessionCoordinator {

    /** Current session; changes on sign-in / sign-out, premium or credit change. */
    val session: StateFlow<SessionState>

    /**
     * Starts the app-lifetime listeners: identity convergence onto the canonical Google-linked user
     * doc, and the real-time credits / premium listener on that doc. Idempotent — a second call
     * (activity recreation re-running the root composable) starts nothing new.
     */
    fun start()

    /** Re-attaches the persisted Firebase session, if any. */
    suspend fun restoreSession()

    /**
     * Pushes pending local changes to the cloud on every emission of the local checklist list, for as
     * long as the caller's coroutine lives. A failed push is logged and retried on the next emission;
     * a failure of the local stream itself is thrown to the caller.
     */
    suspend fun pushPendingChangesOnLocalEdits()

    /**
     * Google sign-in, then link the account on the server. The checklist sync pipeline starts by
     * itself on the auth change (`SyncRepositoryImpl` listens to the auth state), and the credits
     * listener re-attaches when the linked user id changes.
     *
     * @param trackFunnel emit the `login_started` / `login_success` / `login_failed` funnel. The two
     *   Android entry points differ here today (home screen: yes; drawer in `App.kt`: no) — kept as
     *   it was, see the 3.2c report.
     */
    suspend fun signInWithGoogle(trackFunnel: Boolean = true): SignInOutcome

    /**
     * The second half of a sign-in that left the page (mobile web redirect): call after
     * [restoreSession]. When Firebase has a user but the account is not linked locally, links it —
     * which also repairs a session stranded by an earlier failed link. Not used on Android, where
     * [signInWithGoogle] finishes in place.
     *
     * @param trackFunnel this page load returns from a redirect whose `login_started` is still
     *   open: emit its terminal (`login_failed` / `redirect_no_user` when no Firebase user came back).
     * @return null when there was nothing to link.
     */
    suspend fun completeGoogleLinkAfterRestore(trackFunnel: Boolean = false): SignInOutcome?

    /**
     * Stops the cloud listener, signs out of Firebase and clears the local Google account fields.
     * The anonymous device identity and local data are kept. A failure is logged and returned.
     */
    suspend fun signOut(): Result<Unit>
}

/** Who the session belongs to. Mirrors `SessionDto` of the web contract. */
data class SessionState(
    val userId: String = "",
    val kind: SessionKind = SessionKind.ANONYMOUS,
    val googleEmail: String? = null,
    val googleDisplayName: String? = null,
    val googlePhotoUrl: String? = null,
    /** `premium = revenueCat || firestore` — [com.antonchuraev.homesearchchecklist.feature.paywall.domain.premium.isPremiumUser]. */
    val isPremium: Boolean = false,
    val aiCredits: Int = 0,
    val isOnboardingPassed: Boolean = false,
)

enum class SessionKind { ANONYMOUS, GOOGLE }

sealed interface SignInOutcome {
    data class Success(val link: LinkGoogleAccountResult) : SignInOutcome
    data class Failure(val reason: SignInFailureReason, val cause: Throwable?) : SignInOutcome
}

/**
 * Why a sign-in failed, classified for the user-facing message. The UI maps each value to its own
 * string; the domain never returns text.
 */
enum class SignInFailureReason {
    /** No Google account on the device. */
    NO_ACCOUNT,

    /** The user dismissed the account picker. */
    CANCELLED,

    /** Sign-in is blocked or broken on the backend side, or the account could not be linked. */
    UNAVAILABLE,

    /** Network / timeout. */
    NETWORK,

    /** Anything else. */
    GENERIC,
}

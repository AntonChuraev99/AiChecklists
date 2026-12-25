package com.antonchuraev.homesearchchecklist.shared.web

import com.antonchuraev.homesearchchecklist.core.auth.api.GoogleAuthRepository
import com.antonchuraev.homesearchchecklist.core.auth.api.GoogleAuthState
import com.antonchuraev.homesearchchecklist.core.auth.api.GoogleUser
import com.antonchuraev.homesearchchecklist.core.auth.api.SignInError
import com.antonchuraev.homesearchchecklist.core.auth.api.SignInException
import com.antonchuraev.homesearchchecklist.core.auth.api.SignInRedirectStartedException
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.shared.ports.AuthPort
import com.antonchuraev.homesearchchecklist.shared.ports.WebAuthUser
import com.antonchuraev.homesearchchecklist.shared.ports.WebSignInResult
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.await
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * [GoogleAuthRepository] of the React web app on the TypeScript [AuthPort] (Firebase JS Auth) — the
 * behaviour of the former Compose/wasm web app's `WasmGoogleAuthProvider`, with the typed failure the Android provider
 * already reports ([SignInException] + [SignInError]), so `SessionCoordinatorImpl` classifies a web
 * failure exactly like an Android one.
 *
 * Mobile web: the sign-in leaves the page for Google. [authState] stays `Loading` and the call
 * returns [SignInRedirectStartedException] — after the reload [restoreSession] picks the user up and
 * `SessionCoordinator.completeGoogleLinkAfterRestore` links the account ([WebRedirectSignIn]).
 */
internal class PortGoogleAuthRepository(
    private val port: AuthPort,
    private val logger: AppLogger,
) : GoogleAuthRepository {

    private val _authState = MutableStateFlow<GoogleAuthState>(GoogleAuthState.NotAuthenticated)
    override val authState: StateFlow<GoogleAuthState> = _authState.asStateFlow()

    override suspend fun restoreSession() {
        runCatchingCancellable { port.restoreSession().await() }
            .onSuccess { user ->
                if (user == null) {
                    logger.info(TAG, "restoreSession: no Firebase user in this browser")
                } else {
                    _authState.value = GoogleAuthState.Authenticated(user.toGoogleUser())
                }
            }
            .onFailure { e -> logger.error(TAG, "restoreSession failed: ${e.message}", e) }
    }

    override suspend fun signInWithGoogle(): Result<GoogleUser> {
        _authState.value = GoogleAuthState.Loading
        val result = runCatching { port.signInWithGoogle().await() }
            .getOrElse { e ->
                if (e is CancellationException) {
                    _authState.value = GoogleAuthState.NotAuthenticated
                    throw e
                }
                // The port contract is "never rejects"; a rejection is a broken port, still typed.
                val failure = SignInException(SignInError.Generic, "AuthPort.signInWithGoogle rejected: ${e.message}", e)
                logger.error(TAG, failure.message.orEmpty(), e)
                _authState.value = GoogleAuthState.Error(failure.message ?: "Sign-in error")
                return Result.failure(failure)
            }
        return handleSignInResult(result)
    }

    private fun handleSignInResult(result: WebSignInResult): Result<GoogleUser> {
        if (result.redirecting) {
            logger.info(TAG, "signIn: mobile web redirect started — authState stays Loading until the reload")
            return Result.failure(SignInRedirectStartedException())
        }
        val user = result.user
        if (user != null) {
            val googleUser = user.toGoogleUser()
            _authState.value = GoogleAuthState.Authenticated(googleUser)
            return Result.success(googleUser)
        }
        val failure = webSignInFailure(result.errorCode, result.errorMessage)
        _authState.value = if (failure.error == SignInError.Cancelled) {
            GoogleAuthState.NotAuthenticated
        } else {
            GoogleAuthState.Error(failure.message ?: "Sign-in error")
        }
        return Result.failure(failure)
    }

    override suspend fun signOut() {
        // Propagates: SessionCoordinatorImpl.signOut catches, logs and reports the failure.
        port.signOut().await()
        _authState.value = GoogleAuthState.NotAuthenticated
    }

    override suspend fun getIdToken(): String? =
        runCatchingCancellable { port.getIdToken().await() }
            .onFailure { e -> logger.error(TAG, "getIdToken failed: ${e.message}", e) }
            .getOrNull()

    private fun WebAuthUser.toGoogleUser() = GoogleUser(
        firebaseUid = uid,
        email = email.orEmpty(),
        displayName = displayName.orEmpty(),
        photoUrl = photoUrl,
    )

    private companion object {
        const val TAG = "WebAuth"
    }
}

/**
 * Maps a Firebase JS `AuthError.code` to the typed [SignInError]. The message carries the token
 * `classifySignInError` (`:feature:paywall:data`) matches on, so the user-facing reason is the same
 * as on Android: `TYPE_USER_CANCELED` → cancelled, `network` → network, `blocked` → unavailable.
 */
internal fun webSignInFailure(errorCode: String?, errorMessage: String?): SignInException {
    val code = errorCode ?: "auth/unknown"
    val detail = errorMessage?.let { " — $it" }.orEmpty()
    return when (code) {
        "auth/popup-closed-by-user",
        "auth/cancelled-popup-request",
        "auth/user-cancelled",
        -> SignInException(SignInError.Cancelled, "TYPE_USER_CANCELED: $code$detail")

        "auth/network-request-failed",
        "auth/timeout",
        -> SignInException(SignInError.NetworkOrTimeout, "network error: $code$detail")

        "auth/popup-blocked",
        "auth/operation-not-supported-in-this-environment",
        "auth/unauthorized-domain",
        "auth/web-storage-unsupported",
        -> SignInException(SignInError.Generic, "sign-in blocked: $code$detail")

        else -> SignInException(SignInError.Generic, "$code$detail")
    }
}

package com.antonchuraev.homesearchchecklist.shared.web

import com.antonchuraev.homesearchchecklist.core.auth.api.SignInRedirectStartedException
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.session.SessionCoordinator
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.session.SignInFailureReason
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.session.SignInOutcome
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

/**
 * Google sign-in of the web app across a page reload. On mobile web the sign-in leaves for Google, so
 * the account link and the `login_success` / `login_failed` terminal belong to the NEXT page load:
 * a persisted flag tells that load it is returning from an open sign-in, and the result of that
 * return is kept for the UI ([takeRedirectResult]).
 *
 * One instance per page load; [restore] runs once on it and may overlap a [signIn] the user starts
 * while the restore is still waiting on Firebase.
 */
internal class WebRedirectSignIn(
    private val session: SessionCoordinator,
    private val datastore: AppDatastore,
    private val hasFirebaseUser: () -> Boolean,
) {

    private val flagLock = Mutex()
    private var signInsRunning = 0
    private var leftThePage = false

    private val returnResult = CompletableDeferred<SignInOutcome?>()
    private var returnResultTaken = false

    suspend fun signIn(): SignInOutcome {
        // Counted before the first suspension, so a restore ending meanwhile leaves this sign-in alone.
        // Nothing here waits on the restore: the popup has to open within the user's gesture.
        signInsRunning++
        var redirected = false
        try {
            // Written BEFORE the call: the page can unload inside it, and nothing after it would run.
            flagLock.withLock { datastore.saveBoolean(PENDING_KEY, true) }
            val outcome = session.signInWithGoogle(trackFunnel = true)
            redirected = outcome is SignInOutcome.Failure && outcome.cause is SignInRedirectStartedException
            if (redirected) leftThePage = true
            return outcome
        } finally {
            signInsRunning--
            if (!redirected) withContext(NonCancellable) { datastore.saveBoolean(PENDING_KEY, false) }
        }
    }

    /** Page load: restores the Firebase session, then links it if a redirect (or a failed link) left it unlinked. */
    suspend fun restore() {
        var result: SignInOutcome? = null
        var returning = false
        try {
            // Taken BEFORE the restore: it can hang for seconds, and a sign-in started in that window
            // writes the same flag for its own funnel.
            returning = takePendingFlag()
            session.restoreSession()
            // A sign-in of this page links and reports by itself.
            if (signInsRunning > 0 || leftThePage) return
            val linked = session.completeGoogleLinkAfterRestore(trackFunnel = returning)
            if (returning) {
                result = linked
                    ?: if (hasFirebaseUser()) null else SignInOutcome.Failure(SignInFailureReason.UNAVAILABLE, null)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // Logged by the caller; the UI still has to hear that the sign-in did not finish.
            if (returning) result = SignInOutcome.Failure(SignInFailureReason.GENERIC, e)
            throw e
        } finally {
            returnResult.complete(result)
        }
    }

    /** The app will not restore this page load (boot failed): releases [takeRedirectResult]. */
    fun abandonRestore() {
        returnResult.complete(null)
    }

    /**
     * How the sign-in that left the page ended, once: waits for [restore], then answers the first
     * caller. Null when this page load is not returning from a redirect, the account was already
     * linked, or the result was taken before.
     */
    suspend fun takeRedirectResult(): SignInOutcome? {
        val result = returnResult.await()
        if (returnResultTaken) return null
        returnResultTaken = true
        return result
    }

    private suspend fun takePendingFlag(): Boolean = flagLock.withLock {
        // A running sign-in owns the flag it has just written.
        if (signInsRunning > 0) return@withLock false
        val pending = datastore.observeBoolean(PENDING_KEY, false).first()
        if (pending) datastore.saveBoolean(PENDING_KEY, false)
        pending
    }

    private companion object {
        const val PENDING_KEY = "web_google_redirect_pending"
    }
}

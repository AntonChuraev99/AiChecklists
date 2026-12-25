package com.antonchuraev.homesearchchecklist.shared.web

import com.antonchuraev.homesearchchecklist.core.auth.api.SignInRedirectStartedException
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.session.SessionCoordinator
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.session.SignInOutcome
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Google sign-in of the web app across a page reload. On mobile web the sign-in leaves for Google, so
 * the account link and the `login_success` / `login_failed` terminal belong to the NEXT page load:
 * a persisted flag tells that load it is returning from an open sign-in.
 */
internal class WebRedirectSignIn(
    private val session: SessionCoordinator,
    private val datastore: AppDatastore,
) {

    suspend fun signIn(): SignInOutcome {
        // Written BEFORE the call: the page can unload inside it, and nothing after it would run.
        datastore.saveBoolean(PENDING_KEY, true)
        var leftThePage = false
        try {
            val outcome = session.signInWithGoogle(trackFunnel = true)
            leftThePage = outcome is SignInOutcome.Failure && outcome.cause is SignInRedirectStartedException
            return outcome
        } finally {
            if (!leftThePage) withContext(NonCancellable) { datastore.saveBoolean(PENDING_KEY, false) }
        }
    }

    /** Page load: restores the Firebase session, then links it if a redirect (or a failed link) left it unlinked. */
    suspend fun restore() {
        session.restoreSession()
        val returning = datastore.observeBoolean(PENDING_KEY, false).first()
        if (returning) datastore.saveBoolean(PENDING_KEY, false)
        session.completeGoogleLinkAfterRestore(trackFunnel = returning)
    }

    private companion object {
        const val PENDING_KEY = "web_google_redirect_pending"
    }
}

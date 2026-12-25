package com.antonchuraev.homesearchchecklist.shared.web

import com.antonchuraev.homesearchchecklist.core.auth.api.SignInRedirectStartedException
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.core.datastore.api.createDataStore
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.session.SessionCoordinator
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.session.SessionState
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.session.SignInFailureReason
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.session.SignInOutcome
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest

private class FakeSession(var signInCause: Throwable) : SessionCoordinator {
    val calls = mutableListOf<String>()
    override val session: StateFlow<SessionState> = MutableStateFlow(SessionState())
    override fun start() = Unit
    override suspend fun restoreSession() {
        calls += "restore"
    }
    override suspend fun pushPendingChangesOnLocalEdits() = Unit
    override suspend fun signInWithGoogle(trackFunnel: Boolean): SignInOutcome {
        calls += "signIn:$trackFunnel"
        return SignInOutcome.Failure(SignInFailureReason.GENERIC, signInCause)
    }
    override suspend fun completeGoogleLinkAfterRestore(trackFunnel: Boolean): SignInOutcome? {
        calls += "complete:$trackFunnel"
        return null
    }
    override suspend fun signOut(): Result<Unit> = Result.success(Unit)
}

/**
 * The web wiring around a sign-in that leaves the page. Each test keeps its own `localStorage` entry;
 * a new [WebRedirectSignIn] over the same entry stands for the next page load.
 */
class WebRedirectSignInTest {

    private fun datastore(name: String) = AppDatastore(createDataStore("test/redirect-sign-in/$name"))

    @Test
    fun afterARedirect_theNextLoadRestoresThenLinks_andClosesTheFunnelOnce() = runTest {
        val store = datastore("redirect")
        store.clear()
        val session = FakeSession(SignInRedirectStartedException())
        WebRedirectSignIn(session, store).signIn()
        session.calls.clear()

        WebRedirectSignIn(session, store).restore()
        WebRedirectSignIn(session, store).restore()

        assertEquals(listOf("restore", "complete:true", "restore", "complete:false"), session.calls)
    }

    @Test
    fun aSignInThatEndedInPlace_leavesNoOpenFunnelForTheNextLoad() = runTest {
        val store = datastore("in-place")
        store.clear()
        val session = FakeSession(IllegalStateException("popup closed"))
        WebRedirectSignIn(session, store).signIn()
        session.calls.clear()

        WebRedirectSignIn(session, store).restore()

        assertEquals(listOf("restore", "complete:false"), session.calls)
    }
}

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
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

private class FakeSession(var signInCause: Throwable) : SessionCoordinator {
    val calls = mutableListOf<String>()

    /** When set, the call suspends until it is completed. */
    var restoreGate: CompletableDeferred<Unit>? = null
    var signInGate: CompletableDeferred<Unit>? = null
    var completion: SignInOutcome? = null

    override val session: StateFlow<SessionState> = MutableStateFlow(SessionState())
    override fun start() = Unit
    override suspend fun restoreSession() {
        calls += "restore"
        restoreGate?.await()
    }
    override suspend fun pushPendingChangesOnLocalEdits() = Unit
    override suspend fun signInWithGoogle(trackFunnel: Boolean): SignInOutcome {
        calls += "signIn:$trackFunnel"
        signInGate?.await()
        return SignInOutcome.Failure(SignInFailureReason.GENERIC, signInCause)
    }
    override suspend fun completeGoogleLinkAfterRestore(trackFunnel: Boolean): SignInOutcome? {
        calls += "complete:$trackFunnel"
        return completion
    }
    override suspend fun signOut(): Result<Unit> = Result.success(Unit)
}

/**
 * The web wiring around a sign-in that leaves the page. Each test keeps its own `localStorage` entry;
 * a new [WebRedirectSignIn] over the same entry stands for the next page load.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class WebRedirectSignInTest {

    private suspend fun TestScope.emptyStore(name: String) = AppDatastore(
        createDataStore("test/redirect-sign-in/$name"),
        UnconfinedTestDispatcher(testScheduler),
    ).also { it.clear() }

    private fun pageLoad(session: FakeSession, store: AppDatastore, hasUser: Boolean = true) =
        WebRedirectSignIn(session, store) { hasUser }

    /** A page load that returns from a redirect: the previous one started it. */
    private suspend fun returningLoad(session: FakeSession, store: AppDatastore, hasUser: Boolean = true): WebRedirectSignIn {
        pageLoad(session, store).signIn()
        session.calls.clear()
        return pageLoad(session, store, hasUser)
    }

    @Test
    fun afterARedirect_theNextLoadRestoresThenLinks_andClosesTheFunnelOnce() = runTest(UnconfinedTestDispatcher()) {
        val store = emptyStore("redirect")
        val session = FakeSession(SignInRedirectStartedException())
        returningLoad(session, store).restore()
        pageLoad(session, store).restore()

        assertEquals(listOf("restore", "complete:true", "restore", "complete:false"), session.calls)
    }

    @Test
    fun aSignInThatEndedInPlace_leavesNoOpenFunnelForTheNextLoad() = runTest(UnconfinedTestDispatcher()) {
        val store = emptyStore("in-place")
        val session = FakeSession(IllegalStateException("popup closed"))
        pageLoad(session, store).signIn()
        session.calls.clear()

        pageLoad(session, store).restore()

        assertEquals(listOf("restore", "complete:false"), session.calls)
    }

    @Test
    fun aPopupStillOpenWhenTheRestoreEnds_ownsItsFunnelAndItsLink() = runTest(UnconfinedTestDispatcher()) {
        val store = emptyStore("race-open")
        val session = FakeSession(IllegalStateException("popup closed"))
        session.restoreGate = CompletableDeferred()
        session.signInGate = CompletableDeferred()
        val load = pageLoad(session, store)

        val restore = launch { load.restore() }
        val signIn = launch { load.signIn() }
        session.restoreGate!!.complete(Unit)
        restore.join()
        session.signInGate!!.complete(Unit)
        signIn.join()

        assertEquals(listOf("restore", "signIn:true"), session.calls)
    }

    @Test
    fun aPopupThatEndedWhileTheRestoreHung_doesNotReopenItsFunnel() = runTest(UnconfinedTestDispatcher()) {
        val store = emptyStore("race-ended")
        val session = FakeSession(IllegalStateException("popup closed"))
        session.restoreGate = CompletableDeferred()
        val load = pageLoad(session, store)

        val restore = launch { load.restore() }
        load.signIn()
        session.restoreGate!!.complete(Unit)
        restore.join()

        assertEquals(listOf("restore", "signIn:true", "complete:false"), session.calls)
    }

    @Test
    fun aFailedLinkAfterTheRedirect_isHandedToTheUiOnce_evenWhenAskedBeforeTheRestoreEnds() =
        runTest(UnconfinedTestDispatcher()) {
            val store = emptyStore("outcome-failed")
            val session = FakeSession(SignInRedirectStartedException())
            val failure = SignInOutcome.Failure(SignInFailureReason.UNAVAILABLE, IllegalStateException("link"))
            val load = returningLoad(session, store)
            session.completion = failure

            val asked = async { load.takeRedirectResult() }
            load.restore()

            assertSame(failure, asked.await())
            assertNull(load.takeRedirectResult())
        }

    @Test
    fun aRedirectThatBroughtNoFirebaseUser_isReportedAsAFailure() = runTest(UnconfinedTestDispatcher()) {
        val store = emptyStore("outcome-no-user")
        val load = returningLoad(FakeSession(SignInRedirectStartedException()), store, hasUser = false)

        load.restore()

        val outcome = assertIs<SignInOutcome.Failure>(load.takeRedirectResult())
        assertEquals(SignInFailureReason.UNAVAILABLE, outcome.reason)
    }

    @Test
    fun aSilentRepairOnAnOrdinaryLoad_reportsNothing() = runTest(UnconfinedTestDispatcher()) {
        val store = emptyStore("outcome-silent")
        val session = FakeSession(SignInRedirectStartedException())
        session.completion = SignInOutcome.Failure(SignInFailureReason.UNAVAILABLE, null)
        val load = pageLoad(session, store)

        load.restore()

        assertNull(load.takeRedirectResult())
    }
}

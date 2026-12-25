package com.antonchuraev.homesearchchecklist.feature.paywall.domain.session

import com.antonchuraev.homesearchchecklist.core.auth.api.GoogleAuthState
import com.antonchuraev.homesearchchecklist.core.auth.api.GoogleUser
import com.antonchuraev.homesearchchecklist.core.auth.api.SignInError
import com.antonchuraev.homesearchchecklist.core.auth.api.SignInException
import com.antonchuraev.homesearchchecklist.core.auth.api.SignInRedirectStartedException
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AppResult
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.UserDocSyncData
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.Entitlements
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.SubscriptionStatus
import com.antonchuraev.homesearchchecklist.feature.user.domain.model.UserData
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [SessionCoordinatorImpl] — session rules moved out of `MainScreenViewModel` and `App.kt` in step
 * 3.2c: session state, sign-in → link, sign-out, the local-edit push trigger and the credits listener.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionCoordinatorTest {

    private val journal = CallJournal()
    private val logger = RecordingLogger()
    private val tracker = RecordingTracker()
    private val userData = SessionUserDataRepository(journal, UserData(userId = "dev-1"))
    private val paywall = SessionPaywallRepository(journal)
    private val auth = SessionAuthRepository(journal)
    private val sync = SessionSyncRepository(journal)
    private val firestore = SessionFirestore(journal)

    private fun coordinator(
        scope: CoroutineScope,
        checklistStream: kotlinx.coroutines.flow.Flow<List<Checklist>> = MutableSharedFlow(),
    ) = SessionCoordinatorImpl(
        userDataRepository = userData,
        paywallRepository = paywall,
        googleAuthRepository = auth,
        syncRepository = sync,
        checklistRepository = StreamChecklistRepository(checklistStream),
        firestoreSyncDataSource = firestore,
        analyticsTracker = tracker,
        appScope = scope,
        logger = logger,
        platformName = { "web" },
    )

    private fun eventNames() = tracker.events.map { it.first }

    // ── Session state ───────────────────────────────────────────────────────────────────────────

    @Test
    fun session_anonymousDevice_thenGoogleLinked_thenSignedOut() = runTest(UnconfinedTestDispatcher()) {
        val c = coordinator(backgroundScope)
        val seen = mutableListOf<SessionState>()
        backgroundScope.launch { c.session.collect { seen += it } }

        assertEquals(SessionKind.ANONYMOUS, c.session.value.kind)
        assertEquals("dev-1", c.session.value.userId)

        userData.flow.value = userData.flow.value.copy(isGoogleLinked = true, googleEmail = "u@gmail.com", aiCredits = 80)
        assertEquals(SessionKind.GOOGLE, c.session.value.kind)
        assertEquals("u@gmail.com", c.session.value.googleEmail)
        assertEquals(80, c.session.value.aiCredits)

        c.signOut()
        assertEquals(SessionKind.ANONYMOUS, c.session.value.kind)
        assertEquals("dev-1", c.session.value.userId, "sign-out keeps the anonymous device identity")
    }

    @Test
    fun session_isPremium_isRevenueCatOrFirestore() = runTest(UnconfinedTestDispatcher()) {
        val c = coordinator(backgroundScope)
        backgroundScope.launch { c.session.collect {} }
        assertEquals(false, c.session.value.isPremium)

        paywall.status.value = SubscriptionStatus(isActive = true, activeEntitlements = setOf(Entitlements.PREMIUM))
        assertEquals(true, c.session.value.isPremium, "RevenueCat entitlement alone is premium")

        paywall.status.value = SubscriptionStatus.FREE
        userData.flow.value = userData.flow.value.copy(isPremium = true)
        assertEquals(true, c.session.value.isPremium, "Firestore flag alone is premium")
    }

    // ── Sign-in → link ──────────────────────────────────────────────────────────────────────────

    @Test
    fun signIn_success_runsSignInThenTokenThenLink_andClosesTheFunnel() = runTest {
        val outcome = coordinator(backgroundScope).signInWithGoogle(trackFunnel = true)

        assertIs<SignInOutcome.Success>(outcome)
        assertEquals(listOf("signInWithGoogle", "getIdToken", "linkGoogleAccount"), journal.calls)
        assertEquals(listOf("id-token" to "web"), userData.linkCalls)
        assertEquals(listOf(AnalyticsEvents.Auth.LOGIN_STARTED, AnalyticsEvents.Auth.LOGIN_SUCCESS), eventNames())
        assertTrue(logger.errors.isEmpty(), "got ${logger.errors}")
    }

    @Test
    fun signIn_withoutFunnelTracking_emitsNoLoginEvents() = runTest {
        val outcome = coordinator(backgroundScope).signInWithGoogle(trackFunnel = false)

        assertIs<SignInOutcome.Success>(outcome)
        assertTrue(tracker.events.isEmpty(), "the drawer path never emitted the funnel; got ${tracker.events}")
    }

    @Test
    fun signIn_googleStepFails_classifiedAndLogged_noLinkAttempt() = runTest {
        val cause = SignInException(SignInError.NetworkOrTimeout, "TYPE_INTERRUPTED: timeout while reaching Google")
        auth.signInResult = Result.failure(cause)

        val outcome = coordinator(backgroundScope).signInWithGoogle()

        val failure = assertIs<SignInOutcome.Failure>(outcome)
        assertEquals(SignInFailureReason.NETWORK, failure.reason)
        assertTrue(userData.linkCalls.isEmpty())
        assertTrue(logger.errors.any { it.second === cause })
        val failed = tracker.events.single { it.first == AnalyticsEvents.Auth.LOGIN_FAILED }
        assertEquals(cause.error.code, failed.second[AnalyticsParams.ERROR_CODE])
    }

    @Test
    fun signIn_nullIdToken_isUnavailable_logged_andLinkSkipped() = runTest {
        auth.idToken = null

        val outcome = coordinator(backgroundScope).signInWithGoogle()

        assertEquals(SignInFailureReason.UNAVAILABLE, assertIs<SignInOutcome.Failure>(outcome).reason)
        assertTrue(userData.linkCalls.isEmpty())
        assertTrue(logger.errors.isNotEmpty())
        assertEquals(
            "null_id_token",
            tracker.events.single { it.first == AnalyticsEvents.Auth.LOGIN_FAILED }.second[AnalyticsParams.ERROR_CODE],
        )
    }

    @Test
    fun signIn_linkReturnsFailure_isUnavailable_neverSuccess() = runTest {
        val cause = IllegalStateException("User not registered")
        userData.linkResult = Result.failure(cause)

        val outcome = coordinator(backgroundScope).signInWithGoogle()

        val failure = assertIs<SignInOutcome.Failure>(outcome)
        assertEquals(SignInFailureReason.UNAVAILABLE, failure.reason)
        assertTrue(failure.cause === cause)
        assertTrue(logger.errors.any { it.second === cause })
        assertTrue(AnalyticsEvents.Auth.LOGIN_SUCCESS !in eventNames())
        assertEquals("link_failed", tracker.events.last().second[AnalyticsParams.ERROR_CODE])
    }

    @Test
    fun signIn_linkThrows_isFoldedIntoTheSameFailure() = runTest {
        userData.linkThrows = RuntimeException("socket reset")

        val outcome = coordinator(backgroundScope).signInWithGoogle()

        assertEquals(SignInFailureReason.UNAVAILABLE, assertIs<SignInOutcome.Failure>(outcome).reason)
        assertEquals(1, tracker.events.count { it.first == AnalyticsEvents.Auth.LOGIN_FAILED })
    }

    @Test
    fun signIn_cancelledMidFlight_stillClosesTheFunnelWithUserCanceled() = runTest {
        auth.signInGate = CompletableDeferred()
        val c = coordinator(backgroundScope)
        val job = launch { c.signInWithGoogle() }
        runCurrent()

        job.cancel()
        advanceUntilIdle()

        assertEquals(listOf(AnalyticsEvents.Auth.LOGIN_STARTED, AnalyticsEvents.Auth.LOGIN_FAILED), eventNames())
        assertEquals("USER_CANCELED", tracker.events.last().second[AnalyticsParams.ERROR_CODE])
    }

    /**
     * Sign-in → link → resync: the account link changes the auth state; the coordinator converges
     * the stored id onto the canonical Google-linked doc and the credits listener moves with it.
     * (The checklist pipeline itself restarts inside SyncRepositoryImpl on the same auth change.)
     */
    @Test
    fun signIn_thenAuthChange_convergesOntoTheCanonicalDoc_andCreditsListenerFollows() = runTest {
        firestore.canonicalByGoogleUid = mapOf("uid-1" to AppResult.Success("canon-1"))
        val c = coordinator(backgroundScope)
        c.start()
        runCurrent()
        assertEquals(listOf("dev-1"), firestore.activeUserDocListeners)

        assertIs<SignInOutcome.Success>(c.signInWithGoogle())
        auth.state.value = GoogleAuthState.Authenticated(GoogleUser("uid-1", "u@gmail.com", "U"))
        runCurrent()

        assertTrue("converge:canon-1" in journal.calls, "got ${journal.calls}")
        assertEquals(listOf("canon-1"), firestore.activeUserDocListeners, "listener re-attached to the canonical doc")
        firestore.userDoc("canon-1").emit(AppResult.Success(UserDocSyncData(aiCredits = 42, isPremium = true)))
        runCurrent()
        assertEquals(listOf(42 to true), userData.creditUpdates)
    }

    // ── start(): credits listener ───────────────────────────────────────────────────────────────

    @Test
    fun start_isIdempotent_oneListenerPerDoc() = runTest {
        val c = coordinator(backgroundScope)

        c.start()
        c.start()
        runCurrent()

        assertEquals(1, journal.calls.count { it == "observeUserDoc:dev-1" })
    }

    @Test
    fun start_creditListenerError_isLogged_andLaterSnapshotsStillApply() = runTest {
        val c = coordinator(backgroundScope)
        c.start()
        runCurrent()

        firestore.userDoc("dev-1").emit(AppResult.Error(RuntimeException("PERMISSION_DENIED")))
        firestore.userDoc("dev-1").emit(AppResult.Success(UserDocSyncData(aiCredits = 7)))
        runCurrent()

        assertTrue(logger.warnings.any { it.contains("credit listener error") }, "got ${logger.warnings}")
        assertEquals(listOf(7 to false), userData.creditUpdates)
    }

    @Test
    fun start_convergenceLookupFails_isLogged_andTheDeviceDocStaysAttached() = runTest {
        firestore.canonicalByGoogleUid = mapOf("uid-1" to AppResult.Error(RuntimeException("offline")))
        auth.state.value = GoogleAuthState.Authenticated(GoogleUser("uid-1", "u@gmail.com", "U"))
        val c = coordinator(backgroundScope)

        c.start()
        runCurrent()

        assertTrue(logger.warnings.any { it.contains("convergence lookup failed") }, "got ${logger.warnings}")
        assertEquals(listOf("dev-1"), firestore.activeUserDocListeners)
    }

    // ── Restore + sync trigger ──────────────────────────────────────────────────────────────────

    @Test
    fun restoreSession_delegatesToAuth() = runTest {
        coordinator(backgroundScope).restoreSession()
        assertEquals(listOf("restoreSession"), journal.calls)
    }

    @Test
    fun localEdits_pushOncePerEmission_failedPushIsLoggedAndTheNextEmissionRetries() = runTest {
        val stream = MutableSharedFlow<List<Checklist>>()
        val c = coordinator(backgroundScope, stream)
        val job = launch { c.pushPendingChangesOnLocalEdits() }
        runCurrent()

        sync.pushError = IllegalStateException("network down")
        stream.emit(emptyList())
        runCurrent()
        sync.pushError = null
        stream.emit(emptyList())
        runCurrent()

        assertEquals(2, sync.pushCount)
        assertEquals(1, logger.errors.count { it.first == "main_pending_sync_push_failed" })
        job.cancel()
    }

    @Test
    fun localEdits_streamFailure_isThrownToTheCaller() = runTest {
        val c = coordinator(backgroundScope, flow { throw IllegalStateException("DB failure") })

        assertFailsWith<IllegalStateException> { c.pushPendingChangesOnLocalEdits() }
    }

    // ── Sign-in that left the page (mobile web redirect) ────────────────────────────────────────

    private fun restoredFirebaseUser() {
        auth.state.value = GoogleAuthState.Authenticated(GoogleUser("uid-1", "u@gmail.com", "U"))
    }

    @Test
    fun redirectStart_isNotALoginFailure_theFunnelStaysOpen() = runTest {
        auth.signInResult = Result.failure(SignInRedirectStartedException())

        val outcome = coordinator(backgroundScope).signInWithGoogle(trackFunnel = true)

        assertIs<SignInOutcome.Failure>(outcome)
        assertEquals(listOf(AnalyticsEvents.Auth.LOGIN_STARTED), eventNames())
        assertTrue(logger.errors.isEmpty(), "got ${logger.errors}")
        assertTrue(userData.linkCalls.isEmpty())
    }

    @Test
    fun afterRestore_unlinkedFirebaseUser_isLinkedOnce_andTheSessionBecomesGoogle() = runTest(UnconfinedTestDispatcher()) {
        restoredFirebaseUser()
        userData.linkPersists = true
        val c = coordinator(backgroundScope)
        backgroundScope.launch { c.session.collect {} }

        c.restoreSession()
        c.completeGoogleLinkAfterRestore(trackFunnel = true)

        assertEquals(listOf("id-token" to "web"), userData.linkCalls)
        assertEquals(SessionKind.GOOGLE, c.session.value.kind)
        assertEquals(listOf(AnalyticsEvents.Auth.LOGIN_SUCCESS), eventNames())
    }

    @Test
    fun afterRestore_alreadyLinked_doesNotLinkAgain() = runTest {
        restoredFirebaseUser()
        userData.flow.value = userData.flow.value.copy(isGoogleLinked = true)

        val outcome = coordinator(backgroundScope).completeGoogleLinkAfterRestore(trackFunnel = true)

        assertNull(outcome)
        assertTrue(userData.linkCalls.isEmpty())
        assertTrue(tracker.events.isEmpty())
    }

    @Test
    fun afterRestore_noFirebaseUser_doesNotLink_andOnlyAnOpenFunnelGetsATerminal() = runTest {
        val c = coordinator(backgroundScope)

        assertNull(c.completeGoogleLinkAfterRestore(trackFunnel = false))
        assertTrue(tracker.events.isEmpty())

        assertNull(c.completeGoogleLinkAfterRestore(trackFunnel = true))
        assertTrue(userData.linkCalls.isEmpty())
        assertEquals(listOf(AnalyticsEvents.Auth.LOGIN_FAILED), eventNames())
        assertEquals("redirect_no_user", tracker.events.single().second[AnalyticsParams.ERROR_CODE])
    }

    @Test
    fun afterRestore_linkFails_isLogged_andTheSessionStaysAnonymous() = runTest(UnconfinedTestDispatcher()) {
        restoredFirebaseUser()
        val cause = IllegalStateException("User not registered")
        userData.linkResult = Result.failure(cause)
        userData.linkPersists = true
        val c = coordinator(backgroundScope)
        backgroundScope.launch { c.session.collect {} }

        val outcome = c.completeGoogleLinkAfterRestore(trackFunnel = true)

        assertTrue(assertIs<SignInOutcome.Failure>(outcome).cause === cause)
        assertTrue(logger.errors.any { it.second === cause })
        assertEquals(SessionKind.ANONYMOUS, c.session.value.kind)
        assertEquals("link_failed", tracker.events.single().second[AnalyticsParams.ERROR_CODE])
    }

    @Test
    fun afterRestore_withoutAnOpenFunnel_repairsTheSessionSilently() = runTest {
        restoredFirebaseUser()

        val outcome = coordinator(backgroundScope).completeGoogleLinkAfterRestore()

        assertIs<SignInOutcome.Success>(outcome)
        assertEquals(1, userData.linkCalls.size)
        assertTrue(tracker.events.isEmpty())
    }

    // ── Sign-out ────────────────────────────────────────────────────────────────────────────────

    @Test
    fun signOut_stopsListeningThenSignsOutThenClearsLocalGoogleData() = runTest {
        val result = coordinator(backgroundScope).signOut()

        assertTrue(result.isSuccess)
        assertEquals(listOf("stopListening", "signOut", "clearGoogleAccountData"), journal.calls)
    }

    @Test
    fun signOut_firebaseFailure_isLoggedAndReturned_localDataUntouched() = runTest {
        val cause = RuntimeException("network")
        auth.signOutThrows = cause
        userData.flow.value = userData.flow.value.copy(isGoogleLinked = true)

        val result = coordinator(backgroundScope).signOut()

        assertTrue(result.exceptionOrNull() === cause)
        assertTrue(logger.errors.any { it.second === cause })
        assertTrue(userData.flow.value.isGoogleLinked, "still signed in to Firebase → still linked locally")
    }

    // ── Failure classification ──────────────────────────────────────────────────────────────────

    @Test
    fun classifySignInError_mapsTheCredentialManagerTypeIds() {
        fun reason(message: String) = classifySignInError(RuntimeException(message))
        assertEquals(SignInFailureReason.NO_ACCOUNT, reason("android.credentials.GetCredentialException.TYPE_NO_CREDENTIAL: x"))
        assertEquals(SignInFailureReason.CANCELLED, reason("TYPE_USER_CANCELED"))
        assertEquals(SignInFailureReason.UNAVAILABLE, reason("SignInWithIdp blocked"))
        assertEquals(SignInFailureReason.NETWORK, reason("TYPE_INTERRUPTED"))
        assertEquals(SignInFailureReason.GENERIC, reason("something else"))
    }
}

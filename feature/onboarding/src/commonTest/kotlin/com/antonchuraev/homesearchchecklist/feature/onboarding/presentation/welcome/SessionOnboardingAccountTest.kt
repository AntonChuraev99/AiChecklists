package com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AppResult
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.SyncRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.SyncState
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.session.SessionCoordinator
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.session.SessionState
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.session.SignInFailureReason
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.session.SignInOutcome
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.LinkGoogleAccountResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest

/** What "I have an account" answers: the lists are counted only once they had a chance to come. */
class SessionOnboardingAccountTest {

    private val lists = MutableStateFlow<List<Checklist>>(emptyList())
    private val syncState = MutableStateFlow<SyncState>(SyncState.Idle)
    private val repository = WelcomeOnboardingViewModelTest.FakeChecklistRepository().also { it.checklists = lists }
    private var outcome: SignInOutcome = SignInOutcome.Success(
        LinkGoogleAccountResult("a@example.com", aiCredits = 0, isPremium = false, bonusCreditsGranted = 0, isExistingAccount = true),
    )
    private val warnings = mutableListOf<String>()

    /** The pull is launched by the auth change, beside the sign-in. */
    private fun TestScope.account(sync: suspend () -> Unit) = SessionOnboardingAccount(
        session = object : SessionCoordinator {
            override val session: StateFlow<SessionState> = MutableStateFlow(SessionState())
            override fun start() {}
            override suspend fun restoreSession() {}
            override suspend fun pushPendingChangesOnLocalEdits() {}
            override suspend fun signInWithGoogle(trackFunnel: Boolean): SignInOutcome {
                if (outcome is SignInOutcome.Success) backgroundScope.launch { sync() }
                delay(300)
                return outcome
            }
            override suspend fun completeGoogleLinkAfterRestore(trackFunnel: Boolean): SignInOutcome? = null
            override suspend fun signOut(): Result<Unit> = Result.success(Unit)
        },
        sync = object : SyncRepository {
            override val syncState: StateFlow<SyncState> = this@SessionOnboardingAccountTest.syncState
            override fun observeCloudChecklistIds(): Flow<AppResult<List<String>>> = flowOf()
            override fun observeCloudChecklist(cloudId: String): Flow<AppResult<Checklist>> = flowOf()
            override suspend fun pushPendingChanges() = AppResult.Success(Unit)
            override suspend fun initialUpload() = AppResult.Success(Unit)
            override suspend fun pullAndMerge() = AppResult.Success(Unit)
            override suspend fun startListening() {}
            override suspend fun stopListening() {}
        },
        checklists = repository,
        logger = object : AppLogger {
            override fun debug(tag: String, message: String) {}
            override fun info(tag: String, message: String) {}
            override fun warning(tag: String, message: String) {
                warnings += message
            }
            override fun error(tag: String, message: String, throwable: Throwable?) {}
        },
        syncTimeout = 15.seconds,
    )

    @Test
    fun listsComeInTheSecondStageOfTheSync_areCounted() = runTest {
        val account = account {
            // Upload, a moment of Idle, pull: the pause between them is not the end.
            syncState.value = SyncState.Syncing
            delay(1_000)
            syncState.value = SyncState.Idle
            delay(100)
            syncState.value = SyncState.Syncing
            delay(1_000)
            lists.value = listOf(Checklist(id = 1, name = "Trip", items = emptyList()), Checklist(id = 2, name = "Home", items = emptyList()))
            syncState.value = SyncState.Idle
        }

        assertEquals(OnboardingSignIn.SignedIn(lists = 2), account.signIn())
    }

    @Test
    fun syncIsOverBeforeTheSignInReturns_isNotMissed() = runTest {
        val account = account {
            syncState.value = SyncState.Syncing
            delay(50)
            lists.value = listOf(Checklist(id = 1, name = "Trip", items = emptyList()))
            syncState.value = SyncState.Idle
        }

        assertEquals(OnboardingSignIn.SignedIn(lists = 1), account.signIn())
        assertTrue(currentTime < 2_000, "no waiting for a sync that is over: $currentTime")
    }

    @Test
    fun tasksInTheInbox_countAsAListToo_anEmptyInboxDoesNot() = runTest {
        val account = account {
            syncState.value = SyncState.Syncing
            delay(50)
            syncState.value = SyncState.Idle
        }

        repository.inboxChecklist = Checklist(id = 900, name = "Inbox", items = emptyList(), isInbox = true)
        assertEquals(OnboardingSignIn.SignedIn(lists = 0), account.signIn())
        repository.inboxChecklist = Checklist(id = 900, name = "Inbox", items = listOf(ChecklistItem(text = "Call mum")), isInbox = true)
        assertEquals(OnboardingSignIn.SignedIn(lists = 1), account.signIn())
    }

    @Test
    fun syncFailsOrHangs_emptyIsNotSaidAboutTheAccount() = runTest {
        val failing = account {
            syncState.value = SyncState.Syncing
            delay(50)
            syncState.value = SyncState.Error("offline")
        }
        assertEquals(OnboardingSignIn.ListsOnTheWay, failing.signIn())

        syncState.value = SyncState.Idle
        val hanging = account { syncState.value = SyncState.Syncing }
        assertEquals(OnboardingSignIn.ListsOnTheWay, hanging.signIn())
        assertEquals(2, warnings.size)
    }

    @Test
    fun syncFails_butListsAreHere_theyAreCounted() = runTest {
        val account = account {
            syncState.value = SyncState.Syncing
            lists.value = listOf(Checklist(id = 1, name = "Trip", items = emptyList()))
            delay(50)
            syncState.value = SyncState.Error("offline")
        }

        assertEquals(OnboardingSignIn.SignedIn(lists = 1), account.signIn())
    }

    @Test
    fun everyFailure_hasItsAnswer() = runTest {
        val expected = mapOf(
            SignInFailureReason.CANCELLED to OnboardingSignIn.Cancelled,
            SignInFailureReason.NETWORK to OnboardingSignIn.Offline,
            SignInFailureReason.NO_ACCOUNT to OnboardingSignIn.NoAccountOnDevice,
            SignInFailureReason.UNAVAILABLE to OnboardingSignIn.Failed,
            SignInFailureReason.GENERIC to OnboardingSignIn.Failed,
        )
        assertEquals(SignInFailureReason.entries.toSet(), expected.keys)
        expected.forEach { (reason, answer) ->
            outcome = SignInOutcome.Failure(reason, null)
            assertEquals(answer, account {}.signIn(), "$reason")
        }
    }
}

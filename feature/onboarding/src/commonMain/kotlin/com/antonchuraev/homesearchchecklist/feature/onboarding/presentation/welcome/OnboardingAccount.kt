package com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.SyncRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.SyncState
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.session.SessionCoordinator
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.session.SignInFailureReason
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.session.SignInOutcome
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** "I have an account" on the first screen: Google sign-in, then the account's lists on this device. */
fun interface OnboardingAccount {
    suspend fun signIn(): OnboardingSignIn
}

sealed interface OnboardingSignIn {
    /** [lists] = how many lists the person has now; 0 = the account is empty. */
    data class SignedIn(val lists: Int) : OnboardingSignIn

    /** Signed in, but the lists did not load yet: they will come by themselves. */
    data object ListsOnTheWay : OnboardingSignIn

    /** The account picker was closed. */
    data object Cancelled : OnboardingSignIn
    data object Offline : OnboardingSignIn
    data object NoAccountOnDevice : OnboardingSignIn
    data object Failed : OnboardingSignIn
}

/**
 * [OnboardingAccount] over the app's session. The lists arrive by themselves on the auth change
 * ([SyncRepository]); this waits until the first pull settles, so "no lists yet" is never said about
 * lists that are still on their way.
 */
internal class SessionOnboardingAccount(
    private val session: SessionCoordinator,
    private val sync: SyncRepository,
    private val checklists: ChecklistRepository,
    private val logger: AppLogger,
    private val syncTimeout: Duration = SYNC_TIMEOUT,
) : OnboardingAccount {

    override suspend fun signIn(): OnboardingSignIn = coroutineScope {
        // Watched from before the sign-in: the lists can be here by the time the account is linked.
        val settling = async(start = CoroutineStart.UNDISPATCHED) { firstSettledSync() }
        when (val outcome = session.signInWithGoogle(trackFunnel = true)) {
            is SignInOutcome.Success -> {
                val settled = withTimeoutOrNull(syncTimeout) { settling.await() }
                val lists = countLists()
                if (lists == 0 && (settled == null || settled is SyncState.Error)) {
                    // Nothing came, and nobody knows whether the account is empty.
                    logger.warning(TAG, "lists of the account did not load: ${settled ?: "still syncing after $syncTimeout"}")
                    OnboardingSignIn.ListsOnTheWay
                } else {
                    OnboardingSignIn.SignedIn(lists)
                }
            }
            // The coordinator logs the cause.
            is SignInOutcome.Failure -> when (outcome.reason) {
                SignInFailureReason.CANCELLED -> OnboardingSignIn.Cancelled
                SignInFailureReason.NETWORK -> OnboardingSignIn.Offline
                SignInFailureReason.NO_ACCOUNT -> OnboardingSignIn.NoAccountOnDevice
                SignInFailureReason.UNAVAILABLE, SignInFailureReason.GENERIC -> OnboardingSignIn.Failed
            }
        }.also { settling.cancel() }
    }

    /** The pipeline upload → pull reports Syncing more than once: only a state that stays counts as settled. */
    @OptIn(FlowPreview::class)
    private suspend fun firstSettledSync(): SyncState = sync.syncState
        .dropWhile { it !is SyncState.Syncing }
        .debounce(SETTLED_AFTER)
        .first { it !is SyncState.Syncing }

    /** The Inbox is not a list the person made, but tasks in it are theirs too. */
    private suspend fun countLists(): Int {
        val inbox = checklists.observeInbox().first()
        return checklists.projects.first().size + if (inbox?.items.isNullOrEmpty()) 0 else 1
    }

    private companion object {
        const val TAG = "OnboardingAccount"
        val SYNC_TIMEOUT = 15.seconds
        val SETTLED_AFTER = 800.milliseconds
    }
}

package com.antonchuraev.homesearchchecklist.feature.paywall.domain.session

import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.LoginResult
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.SubscriptionStatus
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.RestorePurchasesUseCase
import com.antonchuraev.homesearchchecklist.feature.user.domain.model.RegistrationData
import com.antonchuraev.homesearchchecklist.feature.user.domain.model.UserData
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [BootUseCase] — the boot rules moved out of `SplashViewModel` in step 3.2c. The splash-level
 * routing and RC-retry scenarios stay pinned by `SplashViewModelTest`, which now runs through this
 * class; these tests pin the order of the steps and what happens when a step fails.
 */
class BootUseCaseTest {

    private val journal = CallJournal()
    private val logger = RecordingLogger()
    private val tracker = RecordingTracker()

    private fun TestScope.boot(
        userData: SessionUserDataRepository,
        paywall: SessionPaywallRepository = SessionPaywallRepository(journal),
        remoteConfig: ScriptedRemoteConfig = ScriptedRemoteConfig(journal),
    ) = BootUseCase(
        userDataRepository = userData,
        paywallRepository = paywall,
        restorePurchasesUseCase = RestorePurchasesUseCase(paywall, userData),
        remoteConfigProvider = remoteConfig,
        analyticsTracker = tracker,
        appScope = this,
        logger = logger,
    )

    @Test
    fun registeredUser_backgroundRefreshRunsAllThreeJobs_andNothingIsAwaited() = runTest {
        val userData = SessionUserDataRepository(journal, UserData(userId = "u-1", isOnboardingPassed = true))
        val paywall = SessionPaywallRepository(journal)

        val result = boot(userData, paywall)()

        assertEquals("u-1", result.userData.userId)
        assertFalse(result.isNewUser)
        assertNull(result.remoteConfig, "onboarding passed → no awaited RC fetch")
        assertEquals(listOf("getUserData"), journal.calls, "nothing but the cache read happens before boot returns")
        assertEquals(listOf("u-1"), tracker.userIds)

        advanceUntilIdle()
        assertEquals(
            listOf("getUserData", "syncWithServer", "logIn:u-1", "fetchAndActivate"),
            journal.calls,
            "background refresh = server sync, RevenueCat link, RC refresh — in launch order",
        )
    }

    @Test
    fun newUser_registersBeforeTheAwaitedRcFetch_thenLinksRevenueCatInTheBackground() = runTest {
        val userData = SessionUserDataRepository(journal, UserData())
        userData.registration = RegistrationData(UserData(userId = "new-1"), isNewUser = true)

        val result = boot(userData)()

        assertEquals("new-1", result.userData.userId)
        assertTrue(result.isNewUser)
        assertEquals(listOf("getUserData", "ensureUserRegistered", "fetchAndActivate"), journal.calls)
        val rc = assertNotNull(result.remoteConfig)
        assertTrue(rc.activated)
        assertEquals(1, rc.attempts)
        assertEquals(listOf("new-1"), tracker.userIds)

        advanceUntilIdle()
        assertEquals("logIn:new-1", journal.calls.last(), "RevenueCat link runs after, without blocking boot")
        assertFalse("syncWithServer" in journal.calls, "a fresh registration is not re-synced")
    }

    @Test
    fun secondBoot_doesNotRegisterAgain_andTakesTheRegisteredPath() = runTest {
        val userData = SessionUserDataRepository(journal, UserData())
        userData.registration = RegistrationData(UserData(userId = "new-1", isOnboardingPassed = true), isNewUser = true)
        val useCase = boot(userData)

        val first = useCase()
        advanceUntilIdle()
        val second = useCase()
        advanceUntilIdle()

        assertEquals(1, journal.calls.count { it == "ensureUserRegistered" })
        assertTrue(first.isNewUser)
        assertFalse(second.isNewUser)
        assertEquals(first.userData.userId, second.userData.userId)
        assertEquals(1, journal.calls.count { it == "syncWithServer" }, "only the second boot refreshes")
    }

    @Test
    fun registrationNetworkError_isLogged_andBootStillCompletesWithTheRcFetch() = runTest {
        val userData = SessionUserDataRepository(journal, UserData())
        userData.registration = null // network down

        val result = boot(userData)()

        assertEquals("", result.userData.userId)
        assertFalse(result.isNewUser)
        assertNotNull(result.remoteConfig, "onboarding still pending → RC fetch still awaited")
        assertTrue(logger.errors.any { it.first.contains("ensureUserRegistered failed") && it.second != null })
        advanceUntilIdle()
        assertFalse(journal.calls.any { it.startsWith("logIn") }, "nothing to link without a user id")
    }

    @Test
    fun backgroundSyncThrows_isLogged_andTheOtherBackgroundJobsStillRun() = runTest {
        val userData = SessionUserDataRepository(journal, UserData(userId = "u-1", isOnboardingPassed = true))
        userData.syncThrows = RuntimeException("socket closed")

        boot(userData)()
        advanceUntilIdle()

        assertTrue("logIn:u-1" in journal.calls)
        assertTrue("fetchAndActivate" in journal.calls)
        assertTrue(logger.warnings.any { it.contains("syncWithServer") }, "got ${logger.warnings}")
    }

    @Test
    fun backgroundSyncReturnsFailure_isLogged() = runTest {
        val userData = SessionUserDataRepository(journal, UserData(userId = "u-1", isOnboardingPassed = true))
        userData.syncFailure = IllegalStateException("503")

        boot(userData)()
        advanceUntilIdle()

        assertTrue(logger.warnings.any { it.contains("syncWithServer failed") }, "got ${logger.warnings}")
    }

    @Test
    fun revenueCatLinkThrows_isLogged_andDoesNotTakeBootDown() = runTest {
        val userData = SessionUserDataRepository(journal, UserData())
        userData.registration = RegistrationData(UserData(userId = "new-1", isOnboardingPassed = true), isNewUser = true)
        val paywall = SessionPaywallRepository(journal).apply { loginThrows = RuntimeException("billing down") }

        val result = boot(userData, paywall)()
        advanceUntilIdle()

        assertEquals("new-1", result.userData.userId)
        assertTrue(logger.errors.any { it.first.contains("linkWithPaywall threw") }, "got ${logger.errors}")
    }

    @Test
    fun revenueCatLinkReturnsFailure_isLogged_andLinkedFlagStaysFalse() = runTest {
        val userData = SessionUserDataRepository(journal, UserData(userId = "u-1", isOnboardingPassed = true))
        val paywall = SessionPaywallRepository(journal).apply { loginResult = Result.failure(RuntimeException("offline")) }

        boot(userData, paywall)()
        advanceUntilIdle()

        assertFalse(userData.paywallLinked)
        assertTrue(logger.errors.any { it.first.contains("linkWithPaywall failed") }, "got ${logger.errors}")
    }

    @Test
    fun rcAuthorizationFailure_isLoggedWithTheProviderError_notRetried() = runTest {
        val error = IllegalStateException("The user is not authorized")
        val userData = SessionUserDataRepository(journal, UserData(userId = "u-1", isOnboardingPassed = false))
        val rc = ScriptedRemoteConfig(journal, outcomes = listOf(false), error = error)

        val result = boot(userData, remoteConfig = rc)()

        val fetch = assertNotNull(result.remoteConfig)
        assertFalse(fetch.activated)
        assertEquals(1, fetch.attempts)
        assertEquals(0, fetch.recoveredOnAttempt)
        assertEquals("IllegalStateException: The user is not authorized", fetch.error)
        assertTrue(logger.errors.any { it.second === error }, "the provider's error must reach Crashlytics")
    }

    @Test
    fun rcTransientFailure_retriedUpToThreeAttempts() = runTest {
        // A NEW user: a registered one also refreshes RC in the background, and that concurrent fetch
        // would consume one of the scripted outcomes (it does so in production too — unchanged).
        val userData = SessionUserDataRepository(journal, UserData())
        userData.registration = RegistrationData(UserData(userId = "new-1"), isNewUser = true)
        val rc = ScriptedRemoteConfig(journal, outcomes = listOf(false, false, true))

        val fetch = assertNotNull(boot(userData, remoteConfig = rc)().remoteConfig)

        assertTrue(fetch.activated)
        assertEquals(3, fetch.attempts)
        assertEquals(3, fetch.recoveredOnAttempt)
    }

    @Test
    fun returningUserFirstLink_marksTheAccountLinked() = runTest {
        val userData = SessionUserDataRepository(journal, UserData(userId = "u-1", isOnboardingPassed = true))
        val paywall = SessionPaywallRepository(journal).apply {
            loginResult = Result.success(LoginResult(SubscriptionStatus.FREE, isNewCustomer = false))
        }

        boot(userData, paywall)()
        advanceUntilIdle()

        assertTrue(userData.paywallLinked, "first successful link marks the account linked")
    }
}

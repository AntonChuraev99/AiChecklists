package com.antonchuraev.homesearchchecklist.feature.paywall.domain.gate

import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigKeys
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.Entitlements
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.SubscriptionStatus
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.UserLimits
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.canAddReminder
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetUserLimitsUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The gates screens observe — checklist count, weekly, fills, recurring reminders, attachments — as
 * produced by [GetUserLimitsUseCase] from Remote Config, end to end. Each rule is checked under two
 * served ceilings (5 and 7) at "under", "at" and premium, so a hardcoded number anywhere on the path
 * from the console to the predicate fails here.
 *
 * Run: ./gradlew :feature:paywall:data:testAndroidHostTest --tests "*UserLimitsGatesFromConfigTest*"
 */
class UserLimitsGatesFromConfigTest {

    private suspend fun limits(
        served: Long,
        ownedChecklists: Int = 0,
        weekly: Int = 0,
        revenueCatPremium: Boolean = false,
        firestorePremium: Boolean = false,
    ): UserLimits = GetUserLimitsUseCase(
        remoteConfigProvider = ServedRemoteConfig(
            mapOf(
                RemoteConfigKeys.MAX_CHECKLISTS_FREE to served,
                RemoteConfigKeys.MAX_FILLS_FREE to served,
                RemoteConfigKeys.MAX_WEEKLY_CHECKLISTS_FREE to served,
                RemoteConfigKeys.MAX_RECURRING_REMINDERS_FREE to served,
                RemoteConfigKeys.MAX_ATTACHMENTS_PER_ITEM_FREE to served,
            ),
        ),
        checklistRepository = CountingChecklistRepository(
            checklists = checklists(ownedChecklists),
            weeklyCount = weekly,
        ),
        paywallRepository = StaticPaywallRepository(
            if (revenueCatPremium) {
                SubscriptionStatus(isActive = true, activeEntitlements = setOf(Entitlements.PREMIUM))
            } else {
                SubscriptionStatus.FREE
            },
        ),
        userDataRepository = StaticUserDataRepository(firestorePremium),
    )().first()

    @Test
    fun checklistCount_followsServedCeiling() = runTest {
        for (served in listOf(5L, 7L)) {
            val n = served.toInt()
            assertTrue(limits(served, ownedChecklists = n - 1).canCreateChecklist, "served=$served under")
            assertFalse(limits(served, ownedChecklists = n).canCreateChecklist, "served=$served at")
        }
        // Six lists: refused under 5, allowed under 7.
        assertFalse(limits(5, ownedChecklists = 6).canCreateChecklist)
        assertTrue(limits(7, ownedChecklists = 6).canCreateChecklist)
    }

    @Test
    fun weekly_followsServedCeiling() = runTest {
        for (served in listOf(5L, 7L)) {
            val n = served.toInt()
            assertTrue(limits(served, weekly = n - 1).canCreateWeeklyChecklist, "served=$served under")
            assertFalse(limits(served, weekly = n).canCreateWeeklyChecklist, "served=$served at")
        }
    }

    @Test
    fun fills_followServedCeiling() = runTest {
        for (served in listOf(5L, 7L)) {
            val l = limits(served)
            val n = served.toInt()
            assertTrue(l.canCreateFill(n - 1), "served=$served under")
            assertFalse(l.canCreateFill(n), "served=$served at")
        }
    }

    @Test
    fun recurringReminders_followServedCeiling() = runTest {
        for (served in listOf(5L, 7L)) {
            val l = limits(served)
            val n = served.toInt()
            assertTrue(l.canAddReminder(n - 1), "served=$served under")
            assertFalse(l.canAddReminder(n), "served=$served at")
        }
    }

    @Test
    fun attachments_followServedQuota() = runTest {
        for (served in listOf(5L, 7L)) {
            val l = limits(served)
            val n = served.toInt()
            assertTrue(AttachmentLimitGate.allows(l, n - 1), "served=$served under")
            assertFalse(AttachmentLimitGate.allows(l, n), "served=$served at")
        }
    }

    /** Premium from EITHER source lifts every gate (`premium = revenueCat || firestore`). */
    @Test
    fun premium_fromEitherSource_liftsEveryGate() = runTest {
        for (l in listOf(
            limits(5, ownedChecklists = 50, weekly = 50, revenueCatPremium = true),
            limits(5, ownedChecklists = 50, weekly = 50, firestorePremium = true),
        )) {
            assertTrue(l.isPremium)
            assertTrue(l.canCreateChecklist)
            assertTrue(l.canCreateWeeklyChecklist)
            assertTrue(l.canCreateFill(50))
            assertTrue(l.canAddReminder(50))
            assertTrue(AttachmentLimitGate.allows(l, 50))
        }
    }
}

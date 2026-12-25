package com.antonchuraev.homesearchchecklist.navigation

import com.antonchuraev.homesearchchecklist.core.common.api.TelegramLinkKnowledge
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.SyncState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NotificationPermissionAction
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.UserLimits
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OverviewStateTest {

    @Test
    fun aGuestIsNotSignedInWhateverSyncSays() {
        listOf(null, SyncState.Idle, SyncState.Syncing, SyncState.Disabled).forEach {
            assertEquals(OverviewSync.SignedOut, overviewSync(signedIn = false, sync = it))
        }
    }

    @Test
    fun aSignedInUserSeesTheRealSyncState() {
        assertEquals(OverviewSync.Synced, overviewSync(true, SyncState.Idle))
        assertEquals(OverviewSync.Syncing, overviewSync(true, SyncState.Syncing))
        assertEquals(OverviewSync.Failed, overviewSync(true, SyncState.Error("offline")))
        // Not started: "Synced" would be a guess.
        assertNull(overviewSync(true, SyncState.Disabled))
        assertNull(overviewSync(true, null))
    }

    @Test
    fun theFreePlanTakesItsLimitsFromTheConfig() {
        // Two different configs: a number written into the code would pass with one.
        listOf(5 to 5, 8 to 3).forEach { (lists, reminders) ->
            assertEquals(
                OverviewPlan.Free(PlanUsage(4, lists), PlanUsage(1, reminders), credits = 80),
                overviewPlan(isPremium = false, limits(lists, reminders), activeReminders = 1, credits = 80),
            )
        }
    }

    @Test
    fun numbersNotReadYetStayBlank() {
        assertEquals(OverviewPlan.Free(null, null, 20), overviewPlan(false, limits = null, activeReminders = 2, credits = 20))
        assertEquals(OverviewPlan.Free(PlanUsage(4, 5), null, 20), overviewPlan(false, limits(5, 5), activeReminders = null, credits = 20))
    }

    @Test
    fun premiumFromEitherSourceHasNoCounters() {
        assertEquals(OverviewPlan.Premium, overviewPlan(isPremium = true, limits(5, 5), 1, 80))
        assertEquals(OverviewPlan.Premium, overviewPlan(isPremium = false, limits(5, 5).copy(isPremium = true), 1, 80))
    }

    @Test
    fun telegramIsConnectedOnlyWhenLinked() {
        assertEquals(true, TelegramLinkKnowledge.Linked(null).isConnected())
        listOf(null, TelegramLinkKnowledge.Unknown, TelegramLinkKnowledge.SignedOut, TelegramLinkKnowledge.NotLinked).forEach {
            assertEquals(false, it.isConnected())
        }
    }

    @Test
    fun aMorningTimeStandsOnItsTile() {
        assertEquals(listOf(0, 1, 2), listOf(420, 480, 540).map(::morningTileOf))
        assertEquals(listOf(3, 3, 3), listOf(0, 481, 1439).map(::morningTileOf))
        assertEquals(listOf("00:00", "07:05", "08:00", "23:59"), listOf(0, 425, 480, 1439).map(::morningClock))
    }

    @Test
    fun turningTheSummaryOnAsksForNotificationsFirst() {
        assertEquals(MorningTurnOn.Save, morningTurnOn(NotificationPermissionAction.AlreadyEnabled))
        assertEquals(MorningTurnOn.AskPermission, morningTurnOn(NotificationPermissionAction.SystemDialog))
        assertEquals(MorningTurnOn.OpenSettings, morningTurnOn(NotificationPermissionAction.Settings))
    }

    @Test
    fun aSummaryThatCannotBeShownSaysSo() {
        assertEquals(MorningProblem.NotificationsOff, morningProblem(null, isOn = true, notificationsOn = false))
        assertNull(morningProblem(null, isOn = true, notificationsOn = true))
        assertNull(morningProblem(null, isOn = false, notificationsOn = false))
        assertEquals(MorningProblem.SaveFailed, morningProblem(MorningProblem.SaveFailed, isOn = true, notificationsOn = false))
    }

    private fun limits(lists: Int, reminders: Int) = UserLimits(
        maxChecklists = lists,
        maxFillsPerChecklist = 5,
        currentChecklistCount = 4,
        isPremium = false,
        maxRecurringReminders = reminders,
    )
}

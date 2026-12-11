package com.antonchuraev.homesearchchecklist.csat

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.csat.MilestoneReviewTrigger.Action
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Logic of [MilestoneReviewTrigger] driven through its `internal` [MilestoneReviewTrigger.processEvent]
 * seam (as [CsatManagerScoredTest] does for CSAT), plus one end-to-end pass through
 * [MilestoneReviewTrigger.startObserving] for the delay / cancel / mark-on-send wiring.
 *
 * A "new session" is a new trigger instance over the SAME datastore — that is what a process restart
 * is in production (Koin singleton, persisted done-flags).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MilestoneReviewTriggerTest {

    // ── Each moment fires, and only once ─────────────────────────────────────────

    @Test
    fun firstItem_eachCaptureSurface_firesFirstItemWithDelay() = runTest {
        for (event in listOf(
            AnalyticsEvents.Item.ADDED_QUICK,
            AnalyticsEvents.Item.WEEKLY_ADDED,
            AnalyticsEvents.Inbox.QUICK_ADDED,
        )) {
            val trigger = MilestoneReviewTrigger(newDatastore())
            val action = assertIs<Action.Fire>(trigger.processEvent(event), "$event must fire")
            assertEquals(ReviewMilestone.FirstItem, action.milestone)
            assertEquals(MilestoneReviewTrigger.ITEM_DELAY_MS, action.delayMs)
        }
    }

    @Test
    fun firstItem_afterSent_neverFiresAgain_evenInANewSession() = runTest {
        val store = newDatastore()
        val first = MilestoneReviewTrigger(store)
        first.processEvent(AnalyticsEvents.Item.ADDED_QUICK)
        first.markSent(ReviewMilestone.FirstItem)

        val nextSession = MilestoneReviewTrigger(store)
        assertNull(nextSession.processEvent(AnalyticsEvents.Item.ADDED_QUICK), "first-item asks once per install")
    }

    @Test
    fun firstItem_notSent_firesAgainOnNextCapture() = runTest {
        val trigger = MilestoneReviewTrigger(newDatastore())
        assertIs<Action.Fire>(trigger.processEvent(AnalyticsEvents.Inbox.QUICK_ADDED))
        // The host refused (CSAT sheet up) → nothing marked → the next capture asks again.
        assertIs<Action.Fire>(trigger.processEvent(AnalyticsEvents.Inbox.QUICK_ADDED))
    }

    // ── First AI answer: armed by an answer, fired by leaving the chat ───────────

    @Test
    fun aiAnswer_armsButDoesNotFire_untilChatCloses() = runTest {
        val trigger = MilestoneReviewTrigger(newDatastore())

        assertNull(trigger.processEvent(AnalyticsEvents.Chat.RESPONSE_RECEIVED, answered("answer")))
        val action = assertIs<Action.Fire>(trigger.processEvent(AnalyticsEvents.Chat.CLOSED))
        assertEquals(ReviewMilestone.FirstAiReply, action.milestone)
        assertEquals(MilestoneReviewTrigger.CHAT_EXIT_DELAY_MS, action.delayMs)
    }

    @Test
    fun aiAnswer_previewOutcome_alsoArms() = runTest {
        val trigger = MilestoneReviewTrigger(newDatastore())
        trigger.processEvent(AnalyticsEvents.Chat.RESPONSE_RECEIVED, answered("preview"))
        assertIs<Action.Fire>(trigger.processEvent(AnalyticsEvents.Chat.CLOSED))
    }

    @Test
    fun chatClosed_withoutAnAnswer_doesNotFire() = runTest {
        val trigger = MilestoneReviewTrigger(newDatastore())
        assertNull(trigger.processEvent(AnalyticsEvents.Chat.CLOSED))
    }

    @Test
    fun errorOutcomes_doNotArm() = runTest {
        val trigger = MilestoneReviewTrigger(newDatastore())
        for (outcome in listOf("error", "insufficient_credits", "input_rejected")) {
            trigger.processEvent(AnalyticsEvents.Chat.RESPONSE_RECEIVED, answered(outcome))
        }
        assertNull(trigger.processEvent(AnalyticsEvents.Chat.CLOSED), "a refused or failed turn is not an AI answer")
    }

    @Test
    fun aiReply_afterSent_closeNoLongerFires_andNewSessionNeedsNoReArm() = runTest {
        val store = newDatastore()
        val trigger = MilestoneReviewTrigger(store)
        trigger.processEvent(AnalyticsEvents.Chat.RESPONSE_RECEIVED, answered("answer"))
        trigger.markSent(ReviewMilestone.FirstAiReply)

        val nextSession = MilestoneReviewTrigger(store)
        nextSession.processEvent(AnalyticsEvents.Chat.RESPONSE_RECEIVED, answered("answer"))
        assertNull(nextSession.processEvent(AnalyticsEvents.Chat.CLOSED), "first-AI-reply asks once per install")
    }

    // ── First voice call ─────────────────────────────────────────────────────────

    @Test
    fun voiceCall_withAnsweredTurn_fires() = runTest {
        val trigger = MilestoneReviewTrigger(newDatastore())
        val action = assertIs<Action.Fire>(trigger.processEvent(AnalyticsEvents.VoiceCall.ENDED, mapOf("turns" to 2)))
        assertEquals(ReviewMilestone.FirstVoiceCall, action.milestone)
        assertEquals(MilestoneReviewTrigger.VOICE_CALL_DELAY_MS, action.delayMs)
    }

    @Test
    fun voiceCall_withZeroTurns_doesNotFire() = runTest {
        val trigger = MilestoneReviewTrigger(newDatastore())
        assertNull(trigger.processEvent(AnalyticsEvents.VoiceCall.ENDED, mapOf("turns" to 0)))
        assertNull(trigger.processEvent(AnalyticsEvents.VoiceCall.ENDED), "no turns param = nothing answered")
    }

    // ── One milestone per session ────────────────────────────────────────────────

    @Test
    fun onePerSession_secondMomentWaits_thenFiresInTheNextSession() = runTest {
        val store = newDatastore()
        val session1 = MilestoneReviewTrigger(store)
        session1.processEvent(AnalyticsEvents.Item.ADDED_QUICK)
        session1.markSent(ReviewMilestone.FirstItem)

        assertNull(
            session1.processEvent(AnalyticsEvents.VoiceCall.ENDED, mapOf("turns" to 3)),
            "a second milestone in the same session must not burn Play's quota",
        )
        session1.processEvent(AnalyticsEvents.Chat.RESPONSE_RECEIVED, answered("answer"))
        assertNull(session1.processEvent(AnalyticsEvents.Chat.CLOSED))

        val session2 = MilestoneReviewTrigger(store)
        val action = assertIs<Action.Fire>(session2.processEvent(AnalyticsEvents.VoiceCall.ENDED, mapOf("turns" to 1)))
        assertEquals(ReviewMilestone.FirstVoiceCall, action.milestone, "the voice moment stayed available")
    }

    // ── Surfaces that cancel a waiting request ───────────────────────────────────

    @Test
    fun chatOpenPaywallAndSurvey_cancelPending() = runTest {
        val trigger = MilestoneReviewTrigger(newDatastore())
        for (event in listOf(AnalyticsEvents.Chat.OPENED, AnalyticsEvents.Paywall.SHOWN, AnalyticsEvents.Csat.SHOWN)) {
            assertEquals(Action.CancelPending, trigger.processEvent(event), event)
        }
    }

    @Test
    fun unrelatedEvents_areIgnored() = runTest {
        val trigger = MilestoneReviewTrigger(newDatastore())
        assertNull(trigger.processEvent(AnalyticsEvents.Checklist.FILL_COMPLETED))
        assertNull(trigger.processEvent("checklist_created", mapOf(AnalyticsParams.SOURCE to "onboarding_sample")))
    }

    // ── Observer wiring: delay, cancel, mark only what was sent ──────────────────

    @Test
    fun observer_firesAfterDelay_andMarksOnlyASentRequest() = runTest {
        val store = newDatastore()
        val trigger = MilestoneReviewTrigger(store)
        val tracker = ObservableAnalyticsTracker(NoOpTracker)
        val requested = mutableListOf<ReviewMilestone>()
        var accept = false
        trigger.startObserving(backgroundScope, tracker) { requested += it; accept }
        runCurrent()

        // Refused by the host → not marked → asks again on the next capture.
        tracker.event(AnalyticsEvents.Item.ADDED_QUICK, emptyMap())
        runCurrent()
        assertTrue(requested.isEmpty(), "no request before the delay")
        advanceTimeBy(MilestoneReviewTrigger.ITEM_DELAY_MS + 1)
        assertEquals(listOf(ReviewMilestone.FirstItem), requested)
        assertTrue(trigger.isEligible(ReviewMilestone.FirstItem), "a refused request must not consume the moment")

        accept = true
        tracker.event(AnalyticsEvents.Item.ADDED_QUICK, emptyMap())
        advanceTimeBy(MilestoneReviewTrigger.ITEM_DELAY_MS + 1)
        assertEquals(2, requested.size)
        assertTrue(!MilestoneReviewTrigger(store).isEligible(ReviewMilestone.FirstItem), "a sent request is persisted")
    }

    @Test
    fun observer_paywallOpenedInTheDelayWindow_cancelsTheChatExitRequest() = runTest {
        val trigger = MilestoneReviewTrigger(newDatastore())
        val tracker = ObservableAnalyticsTracker(NoOpTracker)
        val requested = mutableListOf<ReviewMilestone>()
        trigger.startObserving(backgroundScope, tracker) { requested += it; true }
        runCurrent()

        tracker.event(AnalyticsEvents.Chat.RESPONSE_RECEIVED, answered("answer"))
        tracker.event(AnalyticsEvents.Chat.CLOSED, emptyMap())
        runCurrent()
        tracker.event(AnalyticsEvents.Paywall.SHOWN, emptyMap())
        advanceTimeBy(MilestoneReviewTrigger.CHAT_EXIT_DELAY_MS * 3)
        assertTrue(requested.isEmpty(), "the review must not land on a paywall the same tap opened")

        // Still armed: the next exit asks.
        tracker.event(AnalyticsEvents.Chat.CLOSED, emptyMap())
        advanceTimeBy(MilestoneReviewTrigger.CHAT_EXIT_DELAY_MS + 1)
        assertEquals(listOf(ReviewMilestone.FirstAiReply), requested)
    }

    // ── Harness ──────────────────────────────────────────────────────────────────

    private fun answered(outcome: String): Map<String, Any> = mapOf(AnalyticsParams.OUTCOME to outcome)

    private fun TestScope.newDatastore(): AppDatastore =
        AppDatastore(InMemoryPreferencesDataStore(), UnconfinedTestDispatcher(testScheduler))

    private object NoOpTracker : AnalyticsTracker {
        override fun setUserId(userId: String) = Unit
        override fun setUserProperties(properties: Map<String, Any>) = Unit
        override fun screenView(name: String) = Unit
        override fun event(name: String, params: Map<String, Any>) = Unit
    }

    /** MutableStateFlow-backed [DataStore] — deterministic in-memory prefs, no file IO. */
    private class InMemoryPreferencesDataStore : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
        override val data: Flow<Preferences> = state
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
            val updated = transform(state.value)
            state.value = updated
            return updated
        }
    }
}

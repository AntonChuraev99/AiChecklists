package com.antonchuraev.homesearchchecklist.csat

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A first-time moment worth asking for a store review at. [wire] is the `trigger` analytics value —
 * explicit, never `name` (R8 rewrites enum names in release).
 */
enum class ReviewMilestone(val wire: String, internal val doneKey: String) {
    /** The user typed their first own item (detail quick-add, weekly add, Inbox/Today capture). */
    FirstItem(AnalyticsEvents.ReviewPrompt.TRIGGER_FIRST_ITEM, "review_milestone_first_item_done"),

    /** The first answered AI chat turn — requested when the user LEAVES the chat, not on the reply. */
    FirstAiReply(AnalyticsEvents.ReviewPrompt.TRIGGER_FIRST_AI_REPLY, "review_milestone_first_ai_reply_done"),

    /** The first voice call with at least one answered turn. */
    FirstVoiceCall(AnalyticsEvents.ReviewPrompt.TRIGGER_FIRST_VOICE_CALL, "review_milestone_first_voice_call_done"),
}

/**
 * Fires the native in-app review once per [ReviewMilestone], from the analytics bus — the same
 * zero-coupling pattern as [CsatManager]: the item, chat and voice features are not touched.
 *
 * Rules:
 * - each milestone asks once per install: its "done" flag is persisted when the request is SENT
 *   ([markSent]), so a moment blocked by the CSAT sheet or the session cap stays available;
 * - at most one milestone request per process (app session) — a second moment reached in the same
 *   session waits for a later one instead of being burnt against Play's quota;
 * - the first AI answer only ARMS its moment (in memory — a process death before the user leaves
 *   the chat just re-arms on the next answer); `ai_chat_closed` fires it;
 * - a pending request is cancelled when another surface opens in its delay window (the chat itself,
 *   a paywall, the CSAT survey) — the review must not land on top of it. The milestone is not
 *   marked, so it fires at its next occurrence.
 *
 * Onboarding emits none of the observed events (its creates go out as `checklist_created`, its exits
 * land in the shell before the user can capture, chat or call), so no onboarding filter is needed.
 */
class MilestoneReviewTrigger(
    private val datastore: AppDatastore,
) {

    /** What one analytics event asks the observer to do. */
    sealed interface Action {
        /** Request a review for [milestone] after [delayMs], unless a [CancelPending] arrives first. */
        data class Fire(val milestone: ReviewMilestone, val delayMs: Long) : Action

        /** Another surface opened — drop a request still waiting out its delay. */
        data object CancelPending : Action
    }

    internal companion object {
        // Item: let the card land after the keystroke, not on it.
        const val ITEM_DELAY_MS = 2_500L

        // Chat exit: past the dock's exit animation, and long enough for a paywall opened by the same
        // tap to report paywall_shown and cancel the request.
        const val CHAT_EXIT_DELAY_MS = 1_000L

        // Voice call: the summary settles first.
        const val VOICE_CALL_DELAY_MS = 1_500L

        // `outcome` values of ai_chat_response_received for a turn the server ANSWERED (mirrors
        // ChatViewModel.ANSWERED_OUTCOMES). error / insufficient_credits / input_rejected do not arm.
        val ANSWERED_CHAT_OUTCOMES = setOf("answer", "preview", "action", "options")

        const val PARAM_TURNS = "turns"

        val FIRST_ITEM_EVENTS = setOf(
            AnalyticsEvents.Item.ADDED_QUICK,
            AnalyticsEvents.Item.WEEKLY_ADDED,
            AnalyticsEvents.Inbox.QUICK_ADDED,
        )

        // Surfaces a review card must not be laid over.
        val CANCELLING_EVENTS = setOf(
            AnalyticsEvents.Chat.OPENED,
            AnalyticsEvents.Paywall.SHOWN,
            AnalyticsEvents.Csat.SHOWN,
        )
    }

    // Process-lifetime state: this class is a Koin singleton, so a new process = a new session.
    private var requestedThisSession = false
    private var aiReplyArmed = false

    private suspend fun isDone(milestone: ReviewMilestone): Boolean =
        datastore.observeBoolean(milestone.doneKey, false).first()

    /** True while [milestone] may still be requested in this session. */
    internal suspend fun isEligible(milestone: ReviewMilestone): Boolean =
        !requestedThisSession && !isDone(milestone)

    /**
     * Feeds one analytics event. `internal` so unit tests drive the logic without the analytics
     * SharedFlow and a collector in between (same seam as [CsatManager.processEvent]).
     */
    internal suspend fun processEvent(eventName: String, params: Map<String, Any> = emptyMap()): Action? {
        if (eventName in CANCELLING_EVENTS) return Action.CancelPending
        if (requestedThisSession) return null
        return when (eventName) {
            in FIRST_ITEM_EVENTS -> fireIfEligible(ReviewMilestone.FirstItem, ITEM_DELAY_MS)

            AnalyticsEvents.Chat.RESPONSE_RECEIVED -> {
                if (params[AnalyticsParams.OUTCOME] in ANSWERED_CHAT_OUTCOMES &&
                    !isDone(ReviewMilestone.FirstAiReply)
                ) {
                    aiReplyArmed = true
                }
                null
            }

            AnalyticsEvents.Chat.CLOSED ->
                if (aiReplyArmed) fireIfEligible(ReviewMilestone.FirstAiReply, CHAT_EXIT_DELAY_MS) else null

            AnalyticsEvents.VoiceCall.ENDED ->
                if (turnsOf(params) >= 1) {
                    fireIfEligible(ReviewMilestone.FirstVoiceCall, VOICE_CALL_DELAY_MS)
                } else {
                    null
                }

            else -> null
        }
    }

    /** Persists [milestone] as done and closes the session for further milestone requests. */
    internal suspend fun markSent(milestone: ReviewMilestone) {
        requestedThisSession = true
        if (milestone == ReviewMilestone.FirstAiReply) aiReplyArmed = false
        datastore.saveBoolean(milestone.doneKey, true)
    }

    private suspend fun fireIfEligible(milestone: ReviewMilestone, delayMs: Long): Action? =
        if (isDone(milestone)) null else Action.Fire(milestone, delayMs)

    // `turns` is an Int at the only emit site (VoiceCallViewModel); tolerate a stringified copy.
    private fun turnsOf(params: Map<String, Any>): Int = when (val raw = params[PARAM_TURNS]) {
        is Number -> raw.toInt()
        is String -> raw.toIntOrNull() ?: 0
        else -> 0
    }

    /**
     * Observes analytics events; for each [Action.Fire] waits out its delay, re-checks eligibility and
     * calls [onRequest], which returns whether a review request was actually sent (the host refuses
     * while the CSAT sheet is up or another review is outstanding). Only a sent request is marked.
     *
     * @param claimOffer false = no offers of ours any more today; the milestone stays for its next occurrence.
     */
    fun startObserving(
        scope: CoroutineScope,
        analyticsTracker: AnalyticsTracker,
        claimOffer: suspend () -> Boolean = { true },
        onRequest: (ReviewMilestone) -> Boolean,
    ) {
        val observable = analyticsTracker as? ObservableAnalyticsTracker ?: return
        var pending: Job? = null
        scope.launch {
            observable.events.collect { event ->
                when (val action = processEvent(event.name, event.params)) {
                    Action.CancelPending -> {
                        pending?.cancel()
                        pending = null
                    }

                    is Action.Fire -> {
                        // One request in flight at a time; a moment skipped here was not marked and
                        // comes back at its next occurrence.
                        if (pending?.isActive == true) return@collect
                        pending = scope.launch {
                            delay(action.delayMs)
                            if (isEligible(action.milestone) && claimOffer() && onRequest(action.milestone)) {
                                // The request is already out — a cancel arriving now must not skip
                                // the flag, or the same milestone would ask again next session.
                                withContext(NonCancellable) { markSent(action.milestone) }
                            }
                        }
                    }

                    null -> Unit
                }
            }
        }
    }
}

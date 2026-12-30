package com.antonchuraev.homesearchchecklist.feature.aichat.impl.session

import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatMessage
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatSurface
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.RoutingLayer
import com.antonchuraev.homesearchchecklist.desingsystem.components.credits.OutOfCreditsBannerState
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.PendingChoice

/**
 * The chat THREAD as the session controller owns it — everything that outlives a screen and is
 * the same on every surface (Android dock, Android full screen, the React web app).
 *
 * UI-only state (input text, picked attachments, sheets, the feedback sheet, recording flags) is
 * NOT here: it belongs to the host. Android merges the two in `ChatViewModel.screenState`.
 *
 * @property messages       Ordered chat history (ascending by timestamp).
 * @property pendingChoice  The choice block shown as the last item, or null.
 * @property creditBalance  Remaining AI credits: the live wallet, updated optimistically from
 *                          server responses.
 * @property isBalanceKnown False until the user is registered: [creditBalance] is then a default, not
 *                          a wallet.
 * @property isPremium      Firestore half of `premium = revenueCat || firestore`.
 * @property deepThinkingEnabled Persisted Deep Thinking toggle (mirrored from DataStore).
 * @property isProcessing   True while a turn is classifying / dispatching (a new turn is refused).
 * @property contextChecklistId The checklist open behind the chat, or null.
 * @property contextSurface Which screen the chat was opened over.
 * @property responseLanguage Explicit reply-language override (null = Auto).
 * @property outOfCredits   The out-of-credits banner, or null — see [OutOfCreditsBannerState].
 */
data class ChatSessionState(
    val messages: List<ChatMessage> = emptyList(),
    val pendingChoice: PendingChoice? = null,
    val creditBalance: Int = 0,
    val isBalanceKnown: Boolean = false,
    val isPremium: Boolean = false,
    val deepThinkingEnabled: Boolean = false,
    val isProcessing: Boolean = false,
    val contextChecklistId: Long? = null,
    val contextSurface: ChatSurface = ChatSurface.Unknown,
    val responseLanguage: String? = null,
    val outOfCredits: OutOfCreditsBannerState? = null,
)

/** The Inbox a task added without the AI goes to. */
data class ChatTaskInbox(val id: Long, val name: String)

/** One-shot outputs of a chat turn. The host renders each as visible feedback. */
sealed interface ChatSessionEvent {
    /** Show a snackbar; [messageKey] is a string-resource name. */
    data class ShowSnackbar(val messageKey: String) : ChatSessionEvent

    /**
     * An assistant reply that still has to be localized: [messageKey] is a string-resource name,
     * [args] its positional arguments. The host resolves it and hands the text back through
     * [ChatSessionController.appendAssistantMessage], which persists it — the controller never
     * writes a reply in a language it cannot see.
     */
    data class ShowAssistantMessage(
        val messageKey: String,
        val args: List<String> = emptyList(),
        val linkedChecklistId: Long? = null,
        val askAiForText: String? = null,
        val retryText: String? = null,
        val routedLayer: RoutingLayer? = null,
    ) : ChatSessionEvent

    /**
     * The server refused a send for lack of credits (HTTP 402). [ChatSessionState.outOfCredits]
     * already holds the banner; this is the response to THIS tap (pulse + "Not sent.").
     */
    data object OutOfCreditsRefused : ChatSessionEvent
}

package com.antonchuraev.homesearchchecklist.feature.aichat.api.repository

import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatIntent
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ToolCall
import com.antonchuraev.homesearchchecklist.feature.aichat.api.parser.ChatLocale

/**
 * Network client for the Layer 2 cloud intent classifier.
 *
 * Spends 1 AI credit per successful classification. Called only when
 * [AiChatRepository.classify] produces confidence < [LAYER_1_CONFIDENCE_THRESHOLD].
 */
interface ChatClassifierApiService {
    /**
     * [listNames] are the lists a command can name. For a command that names none of them the server answers
     * [ChatIntent.FreeForm] and takes no credit, so the assistant's own price is all the reply costs. Null when
     * they could not be read: the server then judges without them.
     */
    suspend fun classify(
        userId: String,
        text: String,
        locale: ChatLocale,
        listNames: List<String>? = null,
    ): RemoteClassificationResult
}

/**
 * Result of a remote classification call.
 *
 * [Success] carries a pre-built [toolCall] so the repository does not need to
 * re-run entity extraction from raw text (Gemini already extracted entities server-side).
 * [toolCall] may be null for free-form / unknown intents.
 */
sealed interface RemoteClassificationResult {
    data class Success(
        val intent: ChatIntent,
        val toolCall: ToolCall?,
        val confidence: Float,
        val creditsRemaining: Int,
        /** Credits the server took for this call; null when the server does not say. */
        val creditsCharged: Int? = null,
    ) : RemoteClassificationResult

    /** Server returned 402 — user has no AI credits left. */
    data object InsufficientCredits : RemoteClassificationResult

    /** Connection failure, timeout, or any transient network error. */
    data object NetworkError : RemoteClassificationResult

    /** Server returned a non-402 error (5xx, Gemini failure, parse error). */
    data object ServiceError : RemoteClassificationResult
}

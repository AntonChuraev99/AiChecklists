package com.antonchuraev.homesearchchecklist.navigation

import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatMessage
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatRole
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Sends a captured draft to the chat and waits until it is there as the user's message.
 *
 * The chat may refuse a turn without a word (one is already running), so "sent" is not proof: only a
 * NEW message with this [text] is. The same text sent earlier does not count.
 *
 * @return false = the chat did not take it within [timeoutMillis]; the caller keeps the draft.
 */
internal suspend fun handOverToChat(
    text: String,
    messages: Flow<List<ChatMessage>>,
    timeoutMillis: Long = 5_000L,
    send: () -> Unit,
): Boolean {
    fun List<ChatMessage>.sent() = count { it.role == ChatRole.User && it.content.trim() == text.trim() }
    val before = messages.first().sent()
    send()
    return withTimeoutOrNull(timeoutMillis) { messages.first { it.sent() > before } } != null
}

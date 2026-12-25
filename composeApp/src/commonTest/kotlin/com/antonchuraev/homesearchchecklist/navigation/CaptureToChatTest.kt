package com.antonchuraev.homesearchchecklist.navigation

import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatMessage
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatRole
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The capture dock drops its draft only when the chat really shows it as the user's message. */
class CaptureToChatTest {

    private fun message(role: ChatRole, text: String) =
        ChatMessage(id = "$role-$text", role = role, content = text, timestamp = 0L)

    @Test
    fun aNewUserMessage_isTaken() = runTest {
        val messages = MutableStateFlow(emptyList<ChatMessage>())
        assertTrue(handOverToChat("buy milk ", messages) { messages.value += message(ChatRole.User, "buy milk") })
    }

    @Test
    fun theSameTextFromBefore_doesNotCount() = runTest {
        val messages = MutableStateFlow(listOf(message(ChatRole.User, "buy milk")))
        assertFalse(handOverToChat("buy milk", messages) {})
        assertTrue(handOverToChat("buy milk", messages) { messages.value += message(ChatRole.User, "buy milk") })
    }

    @Test
    fun anAnswerThatRepeatsTheText_doesNotCount() = runTest {
        val messages = MutableStateFlow(emptyList<ChatMessage>())
        assertFalse(handOverToChat("buy milk", messages) { messages.value += message(ChatRole.Assistant, "buy milk") })
    }
}

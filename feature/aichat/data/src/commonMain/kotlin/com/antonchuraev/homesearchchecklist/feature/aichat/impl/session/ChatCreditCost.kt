package com.antonchuraev.homesearchchecklist.feature.aichat.impl.session

/**
 * Credits one chat step costs the user, by routing layer — the client's single copy of the price
 * the chat Cloud Functions charge (`classify_chat_intent`, `chat_agent`).
 *
 * [ChatSessionController] prices its message rows and analytics with it, and the web facade in
 * `:shared` shows the same numbers to the user; a second literal anywhere would drift.
 */
object ChatCreditCost {
    /** Layer 1, the parked local parser: free. */
    const val LOCAL = 0

    /** Layer 2, `classify_chat_intent`. */
    const val CLASSIFY = 1

    /** Layer 3, one `chat_agent` turn. */
    const val AGENT_TURN = 3
}

package com.antonchuraev.homesearchchecklist.feature.aichat.api.repository

import kotlinx.serialization.json.JsonObject

/**
 * The device and data context every `chat_agent` request carries, for a caller outside the chat that
 * talks to the same agent: the voice call's `voice_session` `start` sends it so the server can build
 * the Gemini Live system instruction from exactly what a chat turn would have sent.
 *
 * One builder for both: the fields come from the same code `ChatAgentApiService` serializes, so the
 * chat and the call can never describe the user's lists, language or clock differently.
 */
interface AgentRequestContextProvider {

    /**
     * The top-level `chat_agent` context fields for a request in [language] (ISO 639-1, e.g. `en`):
     * `locale`, `timezone_offset_minutes`, `response_language`, `checklists_summary`. Never throws: a
     * failed read of the lists degrades to an empty `checklists_summary` and is logged.
     */
    suspend fun contextFields(language: String): JsonObject
}

package com.antonchuraev.homesearchchecklist.feature.aichat.impl.data

import com.antonchuraev.homesearchchecklist.feature.aichat.api.parser.ChatLocale
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.AgentRequestContextProvider
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.ChecklistContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/**
 * [AgentRequestContextProvider] over the chat's own pieces: [AgentContextWire] (the same serialization
 * `chat_agent` requests use) and [checklistsSummary] (bound to `AgentChecklistsSummary.load`, which
 * already degrades a failed read to an empty list and logs it).
 *
 * `locale` and `response_language` follow the cascade voice turn (`ChatAgentVoiceTurnGateway`): the
 * locale is [ChatLocale] of [language], the reply language is [language] itself.
 */
internal class AgentRequestContextProviderImpl(
    private val checklistsSummary: suspend () -> List<ChecklistContext>,
) : AgentRequestContextProvider {

    override suspend fun contextFields(language: String): JsonObject {
        val fields = ContextFieldsDto(
            locale = AgentContextWire.locale(ChatLocale.fromLanguageTag(language)),
            timezoneOffsetMinutes = AgentContextWire.timezoneOffsetMinutes(),
            responseLanguage = language.takeIf { it.isNotBlank() },
            checklistsSummary = AgentContextWire.checklistsSummary(checklistsSummary()),
        )
        return wireJson.encodeToJsonElement(ContextFieldsDto.serializer(), fields).jsonObject
    }

    @Serializable
    private data class ContextFieldsDto(
        val locale: String,
        @SerialName("timezone_offset_minutes") val timezoneOffsetMinutes: Int,
        @SerialName("response_language") val responseLanguage: String? = null,
        @SerialName("checklists_summary") val checklistsSummary: List<ChecklistSummaryDto>,
    )

    private companion object {
        // Same settings as ChatAgentApiServiceImpl's client JSON: null keys dropped, defaults kept.
        val wireJson = Json {
            encodeDefaults = true
            explicitNulls = false
        }
    }
}

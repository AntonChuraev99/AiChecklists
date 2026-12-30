package com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.preview

import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ToolCall

/**
 * Port: converts a [ToolCall] into the human-readable object line of the agent batch — the "what"
 * of a proposed action ("Add “Milk” to “Shopping”").
 *
 * Declared here, Compose-free, so the chat session controller can ask for the line without knowing
 * how it is localized; the Android implementation (`ToolCallPreviewRendererImpl`, `:feature:aichat:impl`)
 * resolves Compose Resources. The typed form of the same object is
 * [com.antonchuraev.homesearchchecklist.feature.aichat.impl.preview.ToolCallPreview], which the
 * controller carries next to the line for surfaces that render it themselves (the React web app).
 *
 * `suspend`: resource reads suspend.
 */
interface ToolCallPreviewRenderer {
    suspend fun render(toolCall: ToolCall): String
}

package com.antonchuraev.homesearchchecklist.feature.aichat.impl.agent.voice

import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceAgentAction
import com.antonchuraev.homesearchchecklist.feature.aichat.api.dispatcher.ToolCallDispatcher
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.AgentToolCall
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.agent.AgentToolCallMapper
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.agent.AgentToolResultSerializer
import kotlinx.serialization.json.JsonObject

/**
 * One agent function call of a voice call, run on the client: map it to a [ToolCall][com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ToolCall],
 * dispatch it once through the chat's [ToolCallDispatcher], serialize the outcome for the model and
 * name the card the call screen shows.
 *
 * The ONE path both voice engines run a tool through: the cascade's voice turn
 * ([ChatAgentVoiceTurnGateway], calls that came back from `chat_agent`) and Gemini Live
 * ([LiveVoiceToolExecutor], calls the Live model made). Each caller only wraps an [Outcome.Unmappable]
 * in its own envelope.
 */
internal class VoiceToolCallRunner(private val dispatcher: ToolCallDispatcher) {

    sealed interface Outcome {
        /** Dispatched: [result] goes back to the model, [action] (if anything changed) to the call screen. */
        data class Dispatched(val result: JsonObject, val action: VoiceAgentAction?) : Outcome

        /** Unknown tool name or a required argument missing/blank: nothing was dispatched. */
        data object Unmappable : Outcome
    }

    /** Throws only what [AgentToolCallMapper] or the dispatcher throw; the callers own that boundary. */
    suspend fun run(call: AgentToolCall): Outcome {
        val toolCall = AgentToolCallMapper.map(call) ?: return Outcome.Unmappable
        val outcome = dispatcher.dispatch(toolCall)
        return Outcome.Dispatched(
            result = AgentToolResultSerializer.serialize(outcome),
            action = VoiceActionMapper.toAction(outcome, toolCall),
        )
    }
}

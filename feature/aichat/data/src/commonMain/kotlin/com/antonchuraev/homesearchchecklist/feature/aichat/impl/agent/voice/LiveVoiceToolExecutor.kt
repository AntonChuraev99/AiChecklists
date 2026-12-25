package com.antonchuraev.homesearchchecklist.feature.aichat.impl.agent.voice

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceToolExecutor
import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceToolResult
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.AgentToolCall
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * [VoiceToolExecutor] of the Gemini Live call: a function call of the Live model runs through
 * [VoiceToolCallRunner], the same map → dispatch → serialize path a cascade voice turn uses, so a tool
 * does exactly the same thing whichever engine holds the call.
 *
 * Never throws (the model waits for every answer, an exception would stall the dialog):
 *  - `argsJson` that is not a JSON object → `{"error":"invalid_arguments"}`, nothing dispatched;
 *  - unknown tool / missing required argument → `{"error":"unknown_tool","detail":name}`, nothing dispatched;
 *  - a mapper or dispatcher crash → `{"error":"tool_failed"}`.
 *
 * Every one of them is logged with [AppLogger.error]: the server declares only tools this client maps,
 * so each is a contract break worth a Crashlytics record. Once-per-[callId] is the engine's job; calls
 * are dispatched one at a time (as in a cascade round), so two calls of one model message never race
 * on the same list.
 */
internal class LiveVoiceToolExecutor(
    private val runner: VoiceToolCallRunner,
    private val logger: AppLogger,
) : VoiceToolExecutor {

    private val mutex = Mutex()

    override suspend fun execute(callId: String, name: String, argsJson: String): VoiceToolResult {
        val args = parseArgs(callId, name, argsJson) ?: return failure(ERROR_INVALID_ARGUMENTS)
        val outcome = try {
            mutex.withLock { runner.run(AgentToolCall(id = callId, name = name, args = args)) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, "live tool '$name' (${callId.take(8)}) crashed — ${e.message}", e)
            return failure(ERROR_TOOL_FAILED)
        }
        return when (outcome) {
            VoiceToolCallRunner.Outcome.Unmappable -> {
                logger.error(
                    TAG,
                    "live tool '$name' (${callId.take(8)}) is unknown or misses a required argument",
                    IllegalArgumentException("unmappable live tool call: $name"),
                )
                failure(ERROR_UNKNOWN_TOOL, detail = name)
            }
            is VoiceToolCallRunner.Outcome.Dispatched ->
                VoiceToolResult(responseJson = outcome.result.toString(), actions = listOfNotNull(outcome.action))
        }
    }

    private fun parseArgs(callId: String, name: String, argsJson: String): JsonObject? {
        // Gemini sends no args object for a call without parameters.
        if (argsJson.isBlank()) return JsonObject(emptyMap())
        return try {
            Json.parseToJsonElement(argsJson) as? JsonObject
                ?: throw IllegalArgumentException("args are not a JSON object")
        } catch (e: IllegalArgumentException) {
            // SerializationException is an IllegalArgumentException.
            logger.error(TAG, "live tool '$name' (${callId.take(8)}): unreadable args — ${e.message}", e)
            null
        }
    }

    private fun failure(error: String, detail: String? = null) = VoiceToolResult(
        responseJson = buildJsonObject {
            put("error", error)
            detail?.let { put("detail", it) }
        }.toString(),
    )

    internal companion object {
        private const val TAG = "LiveVoiceTool"
        const val ERROR_INVALID_ARGUMENTS = "invalid_arguments"
        const val ERROR_UNKNOWN_TOOL = "unknown_tool"
        const val ERROR_TOOL_FAILED = "tool_failed"
    }
}

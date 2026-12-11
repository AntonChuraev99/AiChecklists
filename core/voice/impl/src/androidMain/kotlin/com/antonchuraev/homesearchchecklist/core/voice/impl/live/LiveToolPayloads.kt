package com.antonchuraev.homesearchchecklist.core.voice.impl.live

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Tool call arguments and function responses between firebase-ai's JSON types and the strings of the contract. */
internal object LiveToolPayloads {

    /** The arguments of a `FunctionCallPart` as the JSON object string of `LiveEvent.ToolCall.argsJson`. */
    fun argsJson(args: Map<String, JsonElement>): String = JsonObject(args).toString()

    /**
     * [responseJson] of `sendToolResponse` as the `response` object of a `FunctionResponsePart`. The contract says it is a
     * JSON object; anything else still answers the call (an unanswered call stalls the model): a JSON value that is not
     * an object becomes `{"result": <value>}`, text that is not JSON becomes `{"result": "<text>"}`. [Wrapped.wrapped]
     * tells the caller to log the broken contract.
     */
    fun response(responseJson: String): Wrapped {
        val parsed = runCatching { Json.parseToJsonElement(responseJson) }.getOrNull()
        return when (parsed) {
            is JsonObject -> Wrapped(parsed, wrapped = false)
            null -> Wrapped(JsonObject(mapOf(RESULT to JsonPrimitive(responseJson))), wrapped = true)
            else -> Wrapped(JsonObject(mapOf(RESULT to parsed)), wrapped = true)
        }
    }

    data class Wrapped(val response: JsonObject, val wrapped: Boolean)

    private const val RESULT = "result"
}

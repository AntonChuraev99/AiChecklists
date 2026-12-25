package com.antonchuraev.homesearchchecklist.shared.facade

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

// `Result<…>` of the web contract, as JSON: `{ok:true}`, `{ok:true,value}`, `{ok:false,reason,…}` and
// `{ok:false,reason:'error',error:StoreError}`. Commands never reject their Promise for a user-level
// outcome; a rejected Promise is a bug (contract rule).

/** A requested entity is gone (deleted on another device, stale UI) → `StoreError.not_found`. */
internal class NotFoundException(message: String) : Exception(message)

internal fun okJson(): JsonObject = buildJsonObject { put("ok", true) }

internal fun okJson(value: JsonElement): JsonObject = buildJsonObject {
    put("ok", true)
    put("value", value)
}

internal fun failJson(reason: String, extra: JsonObjectBuilder.() -> Unit = {}): JsonObject = buildJsonObject {
    put("ok", false)
    put("reason", reason)
    extra()
}

internal fun limitJson(reason: String, limit: Int): JsonObject = failJson(reason) { put("limit", limit) }

/** `StoreError` for a thrown failure: `not_found` for [NotFoundException], else `unknown` with the message. */
internal fun storeErrorJson(error: Throwable): JsonObject = buildJsonObject {
    if (error is NotFoundException) {
        put("kind", "not_found")
    } else {
        put("kind", "unknown")
        put("detail", error.message ?: error::class.simpleName ?: "error")
    }
}

internal fun errorResultJson(error: Throwable): JsonObject = failJson("error") { put("error", storeErrorJson(error)) }

package com.antonchuraev.homesearchchecklist.shared.web

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.shared.ports.AnalyticsPort
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * [AnalyticsTracker] of the React web app on the TypeScript [AnalyticsPort] (Firebase JS Analytics,
 * GA4) — the former Compose/wasm web app's `WasmAnalyticsTracker`. The `*OutOfSession` variants keep the interface
 * defaults: a web page cannot be woken without a user present.
 *
 * A port that throws never breaks the caller's flow (analytics is fire-and-forget) but is logged.
 */
internal class PortAnalyticsTracker(
    private val port: AnalyticsPort,
    private val logger: AppLogger,
) : AnalyticsTracker {

    override fun setUserId(userId: String) = guard("setUserId") { port.setUserId(userId) }

    override fun setUserProperties(properties: Map<String, Any>) =
        guard("setUserProperties") { port.setUserProperties(analyticsJson(properties)) }

    override fun screenView(name: String) = guard("screenView") { port.screenView(name) }

    override fun event(name: String, params: Map<String, Any>) =
        guard("event $name") { port.logEvent(name, analyticsJson(params)) }

    private inline fun guard(op: String, block: () -> Unit) {
        runCatching(block).onFailure { e -> logger.error(TAG, "$op failed: ${e.message}", e) }
    }

    private companion object {
        const val TAG = "WebAnalytics"
    }
}

/**
 * Analytics params → a JSON object. Booleans and numbers stay typed; any other value goes as its
 * string form (one odd param never drops the event); NaN / Infinity, which JSON cannot hold, too.
 */
internal fun analyticsJson(values: Map<String, Any>): String =
    JsonObject(values.mapValues { (_, value) -> analyticsValue(value) }).toString()

private fun analyticsValue(value: Any): JsonElement = when (value) {
    is Boolean -> JsonPrimitive(value)
    is Long -> JsonPrimitive(value)
    is Number -> value.toDouble().let { d ->
        if (d.isNaN() || d.isInfinite()) JsonPrimitive(d.toString()) else JsonPrimitive(value)
    }
    else -> JsonPrimitive(value.toString())
}

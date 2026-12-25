package com.antonchuraev.homesearchchecklist.shared.web

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigProvider
import com.antonchuraev.homesearchchecklist.shared.ports.RemoteConfigPort
import kotlinx.coroutines.await

/**
 * [RemoteConfigProvider] of the React web app on the TypeScript [RemoteConfigPort] (Firebase JS
 * Remote Config).
 *
 * Unlike the former Compose/wasm web app, a failed fetch is reported: [fetchAndActivate] returns false and
 * [lastFetchError] carries the cause (Android's contract) — the former Compose/wasm web app's bridge answered `true` either
 * way. Values: a key Remote Config does not know (port returns null) or cannot parse falls back to
 * the caller's default.
 */
internal class PortRemoteConfigProvider(
    private val port: RemoteConfigPort,
    private val logger: AppLogger,
) : RemoteConfigProvider {

    private var lastError: Throwable? = null

    override suspend fun fetchAndActivate(): Boolean =
        runCatchingCancellable { port.fetchAndActivate().await() }
            .onSuccess { lastError = null }
            .onFailure { e ->
                lastError = e
                logger.error(TAG, "fetchAndActivate failed — Remote Config defaults in use: ${e.message}", e)
            }
            .isSuccess

    override fun lastFetchError(): Throwable? = lastError

    override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
        parseRemoteBoolean(read(key)) ?: defaultValue

    override fun getString(key: String, defaultValue: String): String =
        read(key)?.takeIf { it.isNotEmpty() } ?: defaultValue

    override fun getLong(key: String, defaultValue: Long): Long =
        read(key)?.trim()?.let { raw -> raw.toLongOrNull() ?: raw.toDoubleOrNull()?.toLong() } ?: defaultValue

    private fun read(key: String): String? =
        runCatching { port.getValue(key) }
            .onFailure { e -> logger.error(TAG, "getValue($key) failed — default used: ${e.message}", e) }
            .getOrNull()

    private companion object {
        const val TAG = "WebRemoteConfig"
    }
}

/**
 * Firebase's own boolean reading of a Remote Config string (`Value.asBoolean()` in the JS SDK:
 * "1", "true", "t", "yes", "y", "on" are true, any other non-empty string is false). Null / empty →
 * null, so the caller's default applies — the JS SDK would answer false there.
 */
internal fun parseRemoteBoolean(raw: String?): Boolean? {
    val value = raw?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
    return value in TRUTHY
}

private val TRUTHY = setOf("1", "true", "t", "yes", "y", "on")

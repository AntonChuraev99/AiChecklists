package com.antonchuraev.homesearchchecklist.core.datastore.api

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.browser.window
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.w3c.dom.Storage

/**
 * Kotlin/JS (React web app) `DataStore<Preferences>` on browser `localStorage` — the SAME storage
 * contract as the former Compose/wasm web app's `AppDatastore.wasmJs.kt`, so the React app reads that app's set of
 * preferences (ADR 2026-11-18 §6; anonymous users keep their device id and user id):
 * - one entry per DataStore name, key `gisti_<name>` with every char outside `[a-zA-Z0-9_-]`
 *   replaced by `_` (`user/datastore` → `gisti_user_datastore`);
 * - value: `{ "<pref key>": {"t": "B|S|I|L|F|D", "v": <value>}, ... }`.
 *
 * Loaded synchronously at construction (no flicker), written back whole on every change.
 *
 * Unlike the former Compose/wasm web app, failures are not swallowed: an unreadable blob or a blocked `localStorage`
 * (private mode, storage quota) goes to `console.error` with the key — this module has no
 * `AppLogger` instance to inject into a top-level factory.
 */
private class LocalStoragePreferencesDataStore(
    private val storageKey: String,
) : DataStore<Preferences> {

    private val mutex = Mutex()
    private val state = MutableStateFlow(loadFromStorage())

    override val data: Flow<Preferences> = state.asStateFlow()

    override suspend fun updateData(
        transform: suspend (Preferences) -> Preferences,
    ): Preferences = mutex.withLock {
        val current = state.value
        val next = transform(current)
        if (next !== current) {
            writeToStorage(next)
            state.value = next
        }
        next
    }

    private fun loadFromStorage(): Preferences {
        val storage = localStorageOrNull() ?: return emptyPreferences()
        val raw = runCatching { storage.getItem(storageKey) }
            .onFailure { e -> console.error("[AppDatastore] getItem($storageKey) failed", e) }
            .getOrNull()
            ?: return emptyPreferences()
        return decodePreferences(raw).getOrElse { e ->
            console.error("[AppDatastore] unreadable blob in $storageKey — starting empty", e)
            emptyPreferences()
        }
    }

    private fun writeToStorage(prefs: Preferences) {
        val storage = localStorageOrNull() ?: return
        runCatching { storage.setItem(storageKey, encodePreferences(prefs)) }
            .onFailure { e -> console.error("[AppDatastore] setItem($storageKey) failed — change kept in memory only", e) }
    }
}

actual fun createDataStore(name: String): DataStore<Preferences> =
    LocalStoragePreferencesDataStore(storageKey = localStorageKeyFor(name))

/** `gisti_<name>` with every char outside `[a-zA-Z0-9_-]` replaced — identical to the former Compose/wasm web app. */
internal fun localStorageKeyFor(name: String): String =
    "gisti_" + name.replace(Regex("[^a-zA-Z0-9_-]"), "_")

private fun localStorageOrNull(): Storage? =
    runCatching { window.localStorage }
        .onFailure { e -> console.error("[AppDatastore] localStorage is unavailable — preferences are not persisted", e) }
        .getOrNull()

private val json = Json { ignoreUnknownKeys = true }

/** Parses the wasm-compatible blob; entries of an unknown type are skipped. */
internal fun decodePreferences(raw: String): Result<Preferences> = runCatching {
    if (raw.isBlank() || raw == "{}") return@runCatching emptyPreferences()
    val obj: JsonObject = json.parseToJsonElement(raw).jsonObject
    val prefs = mutablePreferencesOf()
    for ((name, element) in obj) {
        val entry = element.jsonObject
        val type = entry["t"]?.jsonPrimitive?.content ?: continue
        val value = entry["v"]?.jsonPrimitive ?: continue
        decodePref(prefs, name, type, value)
    }
    prefs
}

/**
 * Writes the wasm-compatible blob; values of an unsupported type are left out.
 *
 * On Kotlin/JS Int, Float and Double are all a JS `number`, so a whole Float/Double would match
 * `is Int` first. Harmless today: [AppDatastore] stores only Boolean, String, Int and Long.
 */
internal fun encodePreferences(prefs: Preferences): String {
    val entries = LinkedHashMap<String, JsonElement>()
    for ((key, value) in prefs.asMap()) {
        val (type, primitive) = when (value) {
            is Boolean -> "B" to JsonPrimitive(value)
            is String -> "S" to JsonPrimitive(value)
            is Int -> "I" to JsonPrimitive(value)
            is Long -> "L" to JsonPrimitive(value)
            is Float -> "F" to JsonPrimitive(value)
            is Double -> "D" to JsonPrimitive(value)
            else -> continue
        }
        entries[key.name] = JsonObject(mapOf("t" to JsonPrimitive(type), "v" to primitive))
    }
    return JsonObject(entries).toString()
}

private fun decodePref(target: MutablePreferences, name: String, type: String, value: JsonPrimitive) {
    when (type) {
        "B" -> target[booleanPreferencesKey(name)] = value.boolean
        "S" -> target[stringPreferencesKey(name)] = value.content
        "I" -> target[intPreferencesKey(name)] = value.int
        "L" -> target[longPreferencesKey(name)] = value.content.toLong()
        "F" -> target[floatPreferencesKey(name)] = value.content.toFloat()
        "D" -> target[doublePreferencesKey(name)] = value.content.toDouble()
    }
}

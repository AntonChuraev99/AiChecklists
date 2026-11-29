package com.antonchuraev.homesearchchecklist.widget.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.antonchuraev.homesearchchecklist.widget.desk.PendingWidgetTickCodec
import com.antonchuraev.homesearchchecklist.widget.desk.PendingWidgetTickStorage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
/**
 * Manages widget configuration state using DataStore.
 * Stores the selected checklist ID for each widget instance (by appWidgetId), the launcher-tick
 * analytics queue and the pending desk pin.
 */
class WidgetStateManager(private val context: Context) : PendingWidgetTickStorage {

    private val Context.widgetDataStore: DataStore<Preferences> by preferencesDataStore(
        name = "widget_config"
    )

    /**
     * Get the selected checklist ID for a specific widget.
     */
    suspend fun getSelectedChecklistId(appWidgetId: Int): Long? {
        val key = longPreferencesKey(keyForWidget(appWidgetId))
        return context.widgetDataStore.data.first()[key]
    }

    /**
     * Observe the selected checklist ID for a specific widget.
     * Returns Flow that emits new value when selection changes.
     */
    fun observeSelectedChecklistId(appWidgetId: Int): Flow<Long?> {
        val key = longPreferencesKey(keyForWidget(appWidgetId))
        return context.widgetDataStore.data.map { prefs -> prefs[key] }
    }

    /**
     * Save the selected checklist ID for a specific widget.
     */
    suspend fun setSelectedChecklistId(appWidgetId: Int, checklistId: Long) {
        val key = longPreferencesKey(keyForWidget(appWidgetId))
        context.widgetDataStore.edit { prefs ->
            prefs[key] = checklistId
        }
    }

    /**
     * Clear the configuration for a specific widget (e.g., when widget is removed). Also clears the
     * adoption marker so a future widget that happens to reuse this appWidgetId is counted again.
     */
    suspend fun clearWidget(appWidgetId: Int) {
        val key = longPreferencesKey(keyForWidget(appWidgetId))
        val adoptedKey = booleanPreferencesKey(adoptedKeyForWidget(appWidgetId))
        context.widgetDataStore.edit { prefs ->
            prefs.remove(key)
            prefs.remove(adoptedKey)
        }
    }

    /**
     * Record [appWidgetId] as an adopted (analytics-counted) widget, returning true only the FIRST
     * time it is seen. Lets the config flow emit `widget_added` exactly once per widget instance so
     * re-configuring the same widget never double-counts adoption.
     */
    suspend fun markAdoptedIfNew(appWidgetId: Int): Boolean {
        val adoptedKey = booleanPreferencesKey(adoptedKeyForWidget(appWidgetId))
        // Check-and-set in ONE edit: DataStore serialises edits, so the pin callback and the widget's
        // first render racing on the same appWidgetId cannot both see "new" and both report.
        var isNew = false
        context.widgetDataStore.edit { prefs ->
            isNew = prefs[adoptedKey] != true
            prefs[adoptedKey] = true
        }
        return isNew
    }

    // ─── Launcher tick analytics queue (FEATURE_SPEC §10.2, see PendingWidgetTick) ───

    override suspend fun append(line: String) {
        context.widgetDataStore.edit { prefs ->
            prefs[PENDING_TICKS_KEY] = PendingWidgetTickCodec.appendCapped(prefs[PENDING_TICKS_KEY], line)
        }
    }

    override suspend fun drain(): List<String> {
        var drained = emptyList<String>()
        context.widgetDataStore.edit { prefs ->
            drained = PendingWidgetTickCodec.split(prefs[PENDING_TICKS_KEY])
            prefs.remove(PENDING_TICKS_KEY)
        }
        return drained
    }

    // ─── Pending desk pin (FEATURE_SPEC §10) ───
    //
    // The appWidgetId of a pinned widget is known only when the launcher answers. The recipe is parked
    // here before the request, so whichever arrives first — the success callback, the configure
    // activity (some launchers run it for pinned widgets) or the widget's first render — can adopt it.
    // ONE slot: a second export started before the first answers replaces it (the first one's callback
    // still carries its own recipe in its intent, so only the early-render adoption is lost for it).

    /** Parks [encodedSpec] for the request [token] as THE pending pin. */
    suspend fun setPendingPin(token: String, encodedSpec: String, nowMillis: Long) {
        context.widgetDataStore.edit { prefs ->
            prefs[PENDING_PIN_TOKEN_KEY] = token
            prefs[PENDING_PIN_SPEC_KEY] = encodedSpec
            prefs[PENDING_PIN_AT_KEY] = nowMillis
        }
    }

    /** Drops the slot if it still belongs to [token] (a newer request's slot is left alone). */
    suspend fun clearPendingPin(token: String) {
        context.widgetDataStore.edit { prefs ->
            if (prefs[PENDING_PIN_TOKEN_KEY] == token) prefs.clearPendingPin()
        }
    }

    /**
     * Takes the pending pin when [decidePendingPin] says so; consumes it so a second widget cannot take
     * the same recipe. A stale slot is dropped on the way.
     */
    suspend fun takePendingPin(
        nowMillis: Long,
        maxAgeMillis: Long,
        accept: (token: String, encodedSpec: String) -> Boolean,
    ): String? {
        var taken: String? = null
        context.widgetDataStore.edit { prefs ->
            val token = prefs[PENDING_PIN_TOKEN_KEY]
            val spec = prefs[PENDING_PIN_SPEC_KEY]
            val slot = if (token != null && spec != null) PendingPin(token, spec, prefs[PENDING_PIN_AT_KEY] ?: 0L) else null
            when (decidePendingPin(slot, nowMillis, maxAgeMillis, accept)) {
                PendingPinDecision.Take -> {
                    taken = spec
                    prefs.clearPendingPin()
                }
                PendingPinDecision.Drop -> prefs.clearPendingPin()
                PendingPinDecision.Keep -> Unit
            }
        }
        return taken
    }

    private fun MutablePreferences.clearPendingPin() {
        remove(PENDING_PIN_TOKEN_KEY)
        remove(PENDING_PIN_SPEC_KEY)
        remove(PENDING_PIN_AT_KEY)
    }

    private fun keyForWidget(appWidgetId: Int): String {
        return "widget_${appWidgetId}_checklist_id"
    }

    private fun adoptedKeyForWidget(appWidgetId: Int): String {
        return "widget_${appWidgetId}_adopted"
    }

    private companion object {
        val PENDING_TICKS_KEY = stringPreferencesKey("pending_widget_ticks")
        val PENDING_PIN_TOKEN_KEY = stringPreferencesKey("desk_pending_pin_token")
        val PENDING_PIN_SPEC_KEY = stringPreferencesKey("desk_pending_pin_spec")
        val PENDING_PIN_AT_KEY = longPreferencesKey("desk_pending_pin_at")
    }
}

/** The parked recipe of an in-flight desk pin request. */
data class PendingPin(val token: String, val encodedSpec: String, val createdAtMillis: Long)

enum class PendingPinDecision { Take, Keep, Drop }

/**
 * What a widget asking for the parked recipe does with the slot:
 * - nothing parked → Keep (no-op);
 * - older than [maxAgeMillis] (or from the future) → Drop: an abandoned request;
 * - [accept] refuses (another kind, or a request no longer in flight) → Keep, it is not ours;
 * - otherwise → Take.
 */
fun decidePendingPin(
    slot: PendingPin?,
    nowMillis: Long,
    maxAgeMillis: Long,
    accept: (token: String, encodedSpec: String) -> Boolean,
): PendingPinDecision = when {
    slot == null -> PendingPinDecision.Keep
    nowMillis - slot.createdAtMillis !in 0..maxAgeMillis -> PendingPinDecision.Drop
    !accept(slot.token, slot.encodedSpec) -> PendingPinDecision.Keep
    else -> PendingPinDecision.Take
}

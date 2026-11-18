package com.antonchuraev.homesearchchecklist.shared

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey

// ADR 2026-11-18 pass criterion 5: datastore-preferences-core resolves AND compiles for `js`.
// Not exported and unused — dead-code elimination drops it from the bundle; it exists only so the
// compiler has to link against the js variant.
internal val dataStoreSpikeKey: Preferences.Key<String> = stringPreferencesKey("spike")

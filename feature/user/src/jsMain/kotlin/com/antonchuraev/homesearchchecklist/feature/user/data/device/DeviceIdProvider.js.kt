package com.antonchuraev.homesearchchecklist.feature.user.data.device

/**
 * UUID v4 from the browser's `crypto.randomUUID()` (secure contexts: https and localhost — both web
 * origins of the app). The id itself is persisted by [DeviceIdProvider] under the same
 * `gisti_user_datastore` / `device_id` entry the former Compose/wasm web app used, so an anonymous user keeps it.
 */
internal actual fun uuidString(): String = js("globalThis.crypto.randomUUID()") as String

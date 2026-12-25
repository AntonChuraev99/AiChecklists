package com.antonchuraev.homesearchchecklist.aichat

import kotlinx.browser.window

/**
 * Kotlin/JS (React web app): the browser language (`navigator.language`, BCP-47 like "ru-RU"),
 * reduced to its two-letter primary tag for `ChatLocale.fromLanguageTag` — same as the former Compose/wasm web app.
 * Falls back to "en" when there is no `navigator` (a worker or test host without one).
 */
actual fun currentSystemLanguage(): String =
    runCatching { window.navigator.language }
        .onFailure { e -> console.warn("[ChatLocale] navigator.language unavailable, using en: ${e.message}") }
        .getOrDefault("en")
        .take(2)
        .lowercase()

package com.antonchuraev.homesearchchecklist.desingsystem.emoji

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.font.FontFamily

/**
 * Emoji FontFamily provided once at the App root via CompositionLocalProvider and read by
 * composables that render emoji Text. [FontFamily.Default] on Android and iOS (their system fonts
 * already cover emoji); the indirection is a leftover of the former Compose/wasm web app, whose
 * Skiko canvas had no system emoji fallback.
 */
val LocalEmojiFont = staticCompositionLocalOf<FontFamily> { FontFamily.Default }

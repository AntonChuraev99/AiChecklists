package com.antonchuraev.homesearchchecklist.desingsystem.emoji

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily

/**
 * Returns the emoji FontFamily to provide into [LocalEmojiFont]: [FontFamily.Default] on every
 * target — Android and iOS resolve emoji through the system font fallback, so no emoji font is
 * bundled. (The former Compose/wasm web app preloaded a colour emoji font here.)
 */
@Composable
fun rememberEmojiFont(): FontFamily = FontFamily.Default

package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.compose.ui.Modifier

/**
 * Keeps the system's edge gestures off this element: on Android a quick drag that starts near the screen
 * edge is taken for "Back" (the resize handle of a full-width tile, emulator QA 2026-12-21). Only the
 * element's own bounds are excluded, and only while it is on screen. No-op where there is no such gesture.
 */
internal expect fun Modifier.excludeFromSystemGestures(): Modifier

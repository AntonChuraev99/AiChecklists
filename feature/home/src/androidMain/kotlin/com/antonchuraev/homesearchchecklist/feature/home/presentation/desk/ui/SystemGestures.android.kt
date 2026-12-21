package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.ui.Modifier

internal actual fun Modifier.excludeFromSystemGestures(): Modifier = systemGestureExclusion()

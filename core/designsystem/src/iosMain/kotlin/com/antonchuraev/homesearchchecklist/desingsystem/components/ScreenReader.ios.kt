package com.antonchuraev.homesearchchecklist.desingsystem.components

import androidx.compose.runtime.Composable
import platform.UIKit.UIAccessibilityIsVoiceOverRunning

@Composable
actual fun isScreenReaderOn(): Boolean = UIAccessibilityIsVoiceOverRunning()

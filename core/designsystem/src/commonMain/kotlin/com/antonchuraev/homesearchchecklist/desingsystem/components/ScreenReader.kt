package com.antonchuraev.homesearchchecklist.desingsystem.components

import androidx.compose.runtime.Composable

/**
 * Whether the screen is being read aloud (TalkBack, VoiceOver). A screen then leaves the focus where the
 * reader put it and does not raise the keyboard by itself.
 */
@Composable
expect fun isScreenReaderOn(): Boolean

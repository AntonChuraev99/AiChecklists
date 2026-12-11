package com.antonchuraev.homesearchchecklist.core.voice.impl.live

import android.content.Context
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.voice.api.AudioRouteMonitor
import com.antonchuraev.homesearchchecklist.core.voice.api.LiveAudioChannel
import com.antonchuraev.homesearchchecklist.core.voice.api.LiveAudioChannelFactory

/**
 * Android: every [create] is a new [FirebaseLiveAudioChannel] (one connection per channel). Whether the server offers
 * Live for a session is decided by the server (`live` block of `voice_session` `start`), not here.
 */
internal class AndroidLiveAudioChannelFactory(
    private val context: Context,
    private val audioRoute: AudioRouteMonitor,
    private val logger: AppLogger,
) : LiveAudioChannelFactory {
    override val isSupported: Boolean = true

    override fun create(): LiveAudioChannel = FirebaseLiveAudioChannel(context, audioRoute, logger)
}

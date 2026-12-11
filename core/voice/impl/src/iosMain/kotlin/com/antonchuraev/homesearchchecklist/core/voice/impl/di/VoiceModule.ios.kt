package com.antonchuraev.homesearchchecklist.core.voice.impl.di

import com.antonchuraev.homesearchchecklist.core.voice.api.LiveAudioChannelFactory
import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceCapabilities
import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceNetworkMonitor
import com.antonchuraev.homesearchchecklist.core.voice.impl.UnavailableVoiceCapabilities
import com.antonchuraev.homesearchchecklist.core.voice.impl.UnsupportedLiveAudioChannelFactory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.koin.core.module.Module
import org.koin.dsl.module

/** iOS: no voice call yet, only the "unavailable" capabilities so the entry point can hide itself. */
internal actual fun platformVoiceModule(): Module = module {
    single<VoiceCapabilities> { UnavailableVoiceCapabilities }
    single<VoiceNetworkMonitor> { AlwaysOnlineVoiceNetworkMonitor }
    // No Gemini Live on iOS: the call (once there is one) stays on the cascade.
    single<LiveAudioChannelFactory> { UnsupportedLiveAudioChannelFactory }
}

/** No call on this platform, so nothing watches the network: always online. */
private object AlwaysOnlineVoiceNetworkMonitor : VoiceNetworkMonitor {
    override val isOnline: Flow<Boolean> = flowOf(true)
}

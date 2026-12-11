package com.antonchuraev.homesearchchecklist.core.voice.impl

import com.antonchuraev.homesearchchecklist.core.voice.api.LiveAudioChannel
import com.antonchuraev.homesearchchecklist.core.voice.api.LiveAudioChannelFactory

/**
 * The call engine's log. The app binds it over `AppLogger` (Crashlytics on Android): `core:common` is not a commonMain
 * dependency of this module, so the engine sees only this port. [error] with a throwable is what reaches Crashlytics.
 */
internal interface VoiceEngineLog {
    fun warning(tag: String, message: String)

    fun error(tag: String, message: String, throwable: Throwable? = null)

    /** Tests and platforms without a logger. */
    object None : VoiceEngineLog {
        override fun warning(tag: String, message: String) = Unit

        override fun error(tag: String, message: String, throwable: Throwable?) = Unit
    }
}

/**
 * No Gemini Live on this platform (iOS, web, or an Android build without it): the call never asks the server for Live
 * and stays on the cascade.
 */
object UnsupportedLiveAudioChannelFactory : LiveAudioChannelFactory {
    override val isSupported: Boolean get() = false

    override fun create(): LiveAudioChannel = error("Gemini Live is not supported on this platform")
}

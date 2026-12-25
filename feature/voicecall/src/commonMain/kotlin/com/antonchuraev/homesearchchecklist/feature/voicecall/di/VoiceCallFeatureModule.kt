package com.antonchuraev.homesearchchecklist.feature.voicecall.di

import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceCallEngine
import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceSessionGateway
import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceTurnGateway
import com.antonchuraev.homesearchchecklist.feature.voicecall.presentation.VoiceCallViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.koin.core.module.dsl.viewModel
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module
import kotlin.time.Instant

/**
 * Koin graph of the voice call overlay.
 *
 * Resolved elsewhere: `VoiceCallEngine.Factory` and `VoiceCapabilities` (`:core:voice:impl`
 * `voiceModule`, Android only — on web and iOS the entry is hidden and nothing resolves the factory),
 * `VoiceTurnGateway` and `VoiceSessionGateway` (`:feature:aichat:data` `aiChatDataModule`, both a
 * `factory`: one conversation and one session transport per call),
 * [VoiceCallLanguage] (composeApp: the app language), [VoiceCallSpeedStore] (composeApp, optional:
 * without it every call starts at the normal speed).
 */
val voiceCallFeatureModule = module {
    viewModel {
        val language = get<VoiceCallLanguage>()
        VoiceCallViewModel(
            // A fresh factory per call: Koin resolves a new turn gateway (new conversation) and session
            // transport each time; the factory then binds new recognizer / TTS / focus objects.
            newEngineFactory = {
                get<VoiceCallEngine.Factory> {
                    parametersOf(get<VoiceTurnGateway>(), get<VoiceSessionGateway>())
                }
            },
            capabilities = get(),
            analytics = get(),
            logger = get(),
            languageTag = { language.tag() },
            formatLocalTime = ::formatLocalClock,
            toolDispatcher = get(),
            speed = getOrNull<VoiceCallSpeedStore>(),
        )
    }
}

/** The app language (`en`, `ru`, `hi`) the call listens and answers in; bound by the app. */
fun interface VoiceCallLanguage {
    fun tag(): String
}

/** Where the speech speed is kept between calls; bound by the app. */
class VoiceCallSpeedStore(val slower: Flow<Boolean>, val save: suspend (Boolean) -> Unit)

/** `HH:mm` of [epochMs] in the device time zone (ASCII digits, as the timer). */
internal fun formatLocalClock(epochMs: Long): String {
    val time = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(TimeZone.currentSystemDefault())
    return time.hour.toString().padStart(2, '0') + ":" + time.minute.toString().padStart(2, '0')
}

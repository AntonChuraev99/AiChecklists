package com.antonchuraev.homesearchchecklist.feature.capture.di

import com.antonchuraev.homesearchchecklist.core.common.api.FirstInputStartup
import com.antonchuraev.homesearchchecklist.feature.aichat.api.locale.ChatLocaleProvider
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.AiChatRepository
import com.antonchuraev.homesearchchecklist.feature.capture.FirstInputOpener
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureDictationViewModel
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureTranscriber
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.SpokenWords
import kotlinx.coroutines.flow.first
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val captureFeatureModule = module {
    // The microphone of every task field, the first screen's too: the chat's transcription and locale.
    single<CaptureTranscriber> {
        val chatRepository = get<AiChatRepository>()
        val locale = get<ChatLocaleProvider>()
        CaptureTranscriber { path, mimeType -> chatRepository.transcribeAudio(path, mimeType, locale.current()) }
    }
    // One for the app: a project screen and its Inbox page hand the words to each other.
    single { SpokenWords() }
    viewModel { CaptureDictationViewModel(transcriber = get(), analytics = get(), logger = get(), spoken = get()) }
    single<FirstInputStartup> {
        val checklists = get<ChecklistRepository>()
        FirstInputOpener(
            handoff = get(),
            launches = get(),
            isInboxEmpty = { checklists.observeInbox().first()?.items.orEmpty().isEmpty() },
            logger = get(),
        )
    }
}

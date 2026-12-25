package com.antonchuraev.homesearchchecklist.feature.aichat.impl.di

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceSessionGateway
import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceToolExecutor
import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceTurnGateway
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.AgentRequestContextProvider
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.AgentTranscriptRepository
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.AiChatRepository
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.ChatAgentApiService
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.ChatClassifierApiService
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.ChatCompletionApiService
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.ChatHistoryRepository
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.TranscribeAudioApiService
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.agent.AgentChecklistsSummary
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.agent.voice.ChatAgentVoiceTurnGateway
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.agent.voice.LiveVoiceToolExecutor
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.agent.voice.VoiceToolCallRunner
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.data.AgentRequestContextProviderImpl
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.data.ChatAgentApiServiceImpl
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.data.ChatClassifierApiServiceImpl
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.data.ChatCompletionApiServiceImpl
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.data.TranscribeAudioApiServiceImpl
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.repository.AgentTranscriptRepositoryImpl
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.repository.AiChatRepositoryImpl
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.repository.ChatHistoryRepositoryImpl
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.AgentTranscriptDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChatHistoryDao
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.UserDataRepository
import com.antonchuraev.homesearchchecklist.feature.voicecall.data.VoiceSessionGatewayImpl
import org.koin.dsl.module

/**
 * Data bindings of the AI chat and of the voice call's transports (no ViewModels, no previews —
 * those live in `aiChatFeatureModule` of the Compose module). Aggregated by `:shared`.
 *
 * Resolved elsewhere: [com.antonchuraev.homesearchchecklist.feature.aichat.api.dispatcher.ToolCallDispatcher]
 * and the chat locale provider (`:shared`), [UserDataRepository] (userFeatureModule),
 * [ChecklistRepository] and the chat DAOs (checklistFeatureModule).
 */
// Layer 1 (LocalIntentRouterImpl) is intentionally NOT bound — decision 2026-07-15
// (docs/decisions/2026-07-15-remove-ai-chat-layer1.md). The parser and its 168 tests stay in the
// repo as a parked asset; re-routing it means reverting the disconnect commit, which restores
// this binding and the repository's `router` parameter together.
val aiChatDataModule = module {
    single<ChatAgentApiService> {
        ChatAgentApiServiceImpl(logger = get())
    }
    single<ChatClassifierApiService> {
        ChatClassifierApiServiceImpl(logger = get())
    }
    single<ChatCompletionApiService> {
        ChatCompletionApiServiceImpl(logger = get())
    }
    single<TranscribeAudioApiService> {
        TranscribeAudioApiServiceImpl(logger = get())
    }
    single<ChatHistoryRepository> {
        ChatHistoryRepositoryImpl(
            dao = get<ChatHistoryDao>(),
            logger = get(),
        )
    }
    single<AgentTranscriptRepository> {
        AgentTranscriptRepositoryImpl(
            dao = get<AgentTranscriptDao>(),
            logger = get(),
        )
    }
    single<AiChatRepository> {
        AiChatRepositoryImpl(
            classifierApi = get(),
            completionApi = get(),
            transcribeApi = get(),
            chatAgentApi = get(),
            userDataRepository = get(),
            aiChatPreferencesRepository = get(),
            logger = get(),
        )
    }
    // Voice call (feature/voicecall): one gateway PER CALL — it holds that call's conversation and the
    // replay cache of its turns, so it must never be a single. ToolCallDispatcher is bound in :shared.
    factory<VoiceTurnGateway> {
        val checklistRepository = get<ChecklistRepository>()
        val userDataRepository = get<UserDataRepository>()
        val logger = get<AppLogger>()
        ChatAgentVoiceTurnGateway(
            agentApi = get(),
            dispatcher = get(),
            userId = { userDataRepository.getUserData().userId },
            checklistsSummary = { AgentChecklistsSummary.load(checklistRepository, logger, "VoiceTurnGateway") },
            logger = logger,
        )
    }
    // Gemini Live voice call: the model's function calls run through the same map → dispatch → serialize
    // path as the cascade's turns (VoiceToolCallRunner). Stateless apart from its dispatch lock, so one
    // app-wide; :core:voice:impl resolves it with getOrNull<VoiceToolExecutor>().
    single<VoiceToolExecutor> {
        LiveVoiceToolExecutor(runner = VoiceToolCallRunner(dispatcher = get()), logger = get())
    }
    // The chat_agent context (locale, clock, lists) for voice_session start: the Live system instruction
    // is built from exactly what a chat turn sends.
    single<AgentRequestContextProvider> {
        val checklistRepository = get<ChecklistRepository>()
        val logger = get<AppLogger>()
        AgentRequestContextProviderImpl(
            checklistsSummary = { AgentChecklistsSummary.load(checklistRepository, logger, "VoiceSessionContext") },
        )
    }
    // Voice call session transport (voice_session): one per call too — the transport is stateless,
    // but it is cheap and keeps calls apart. Moved here from voiceCallFeatureModule (3.1b).
    factory<VoiceSessionGateway> {
        val userDataRepository = get<UserDataRepository>()
        VoiceSessionGatewayImpl(
            userId = { userDataRepository.getUserData().userId },
            logger = get<AppLogger>(),
            // Bound above; getOrNull keeps a graph without it on the cascade context-free.
            contextProvider = getOrNull<AgentRequestContextProvider>(),
        )
    }
}

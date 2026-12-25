package com.antonchuraev.homesearchchecklist.feature.aichat.impl.di

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.AiChatPreferencesRepository
import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceToolExecutor
import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceTurnGateway
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.AgentRequestContextProvider
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.AgentTranscriptRepository
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.AiChatRepository
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.ChatAgentApiService
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.ChatClassifierApiService
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.ChatCompletionApiService
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.ChatHistoryRepository
import com.antonchuraev.homesearchchecklist.feature.aichat.api.format.ChatDateFormatter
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
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.ChatTaskCapture
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.ChatViewModel
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.preview.ChatDateFormatterImpl
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.preview.ToolCallPreviewRenderer
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.preview.ToolCallPreviewRendererImpl
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.repository.AgentTranscriptRepositoryImpl
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.repository.AiChatRepositoryImpl
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.repository.ChatHistoryRepositoryImpl
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.AgentTranscriptDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChatHistoryDao
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.EnsureInboxUseCase
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.StoreEntitlementSource
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.UserDataRepository
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * Koin bindings for feature/aichat/impl.
 *
 * Note: [ToolCallDispatcher] and [ChatLocaleProvider] are NOT bound here.
 * Their implementations live in composeApp and are registered in the app-level Koin module,
 * because [ToolCallDispatcher] requires access to the full ChecklistRepository graph.
 *
 * [UserDataRepository] is bound in userFeatureModule and resolved via get() here.
 * [ChecklistRepository] is bound in checklistFeatureModule and resolved via get() here.
 * [ChatHistoryDao] is exposed from checklistFeatureModule (see below).
 *
 * Registration order in appModule:
 *   modules(checklistFeatureModule, userFeatureModule, aiChatFeatureModule,
 *           /* app-level module with ToolCallDispatcher + ChatLocaleProvider */)
 */
// Layer 1 (LocalIntentRouterImpl) is intentionally NOT bound — decision 2026-07-15
// (docs/decisions/2026-07-15-remove-ai-chat-layer1.md). The parser and its 168 tests stay in the
// repo as a parked asset; re-routing it means reverting the disconnect commit, which restores
// this binding and the repository's `router` parameter together.
val aiChatFeatureModule = module {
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
    // One date formatter for the whole chat: also resolved by ToolCallDispatcherImpl (composeApp)
    // so "reminder set for …" and its preview can never spell the same moment differently.
    single<ChatDateFormatter> {
        ChatDateFormatterImpl()
    }
    single<ToolCallPreviewRenderer> {
        ToolCallPreviewRendererImpl(
            dateFormatter = get(),
        )
    }
    // Voice call (feature/voicecall): one gateway PER CALL — it holds that call's conversation and the
    // replay cache of its turns, so it must never be a single. ToolCallDispatcher is composeApp's.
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
    viewModel {
        ChatViewModel(
            aiChatRepository = get(),
            toolCallDispatcher = get(),
            previewRenderer = get(),
            dateFormatter = get(),
            localeProvider = get(),
            chatHistoryRepository = get(),
            agentTranscriptRepository = get(),
            checklistRepository = get(),
            userDataRepository = get(),
            aiChatPreferencesRepository = get<AiChatPreferencesRepository>(),
            analytics = get(),
            aiModelExperimentTracker = get(),
            logger = get(),
            // userFeatureModule: server credits config (premium_daily_credits_cap) for the banner.
            creditsConfigProvider = get(),
            // paywallFeatureModule: RevenueCat half of `premium = revenueCat || firestore`.
            // getOrNull — a graph without the paywall module degrades to Firestore-only premium.
            storeEntitlementSource = getOrNull<StoreEntitlementSource>(),
            // checklistFeatureModule: the Inbox and the date parser of the capture dock.
            taskCapture = ChatTaskCapture(ensureInbox = get<EnsureInboxUseCase>()::invoke, dateParser = get()),
        )
    }
}

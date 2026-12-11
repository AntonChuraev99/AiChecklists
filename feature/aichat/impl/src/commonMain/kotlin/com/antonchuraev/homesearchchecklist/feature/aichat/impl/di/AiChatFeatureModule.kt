package com.antonchuraev.homesearchchecklist.feature.aichat.impl.di

import com.antonchuraev.homesearchchecklist.core.datastore.api.AiChatPreferencesRepository
import com.antonchuraev.homesearchchecklist.feature.aichat.api.format.ChatDateFormatter
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.ChatViewModel
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.preview.ChatDateFormatterImpl
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.preview.ToolCallPreviewRenderer
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.preview.ToolCallPreviewRendererImpl
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.StoreEntitlementSource
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * UI bindings of feature/aichat/impl. The data bindings (API services, repositories, the voice
 * gateways, the Gemini Live tool executor and the agent request context) live in [aiChatDataModule]
 * (`:feature:aichat:data`); it is included here so this module stays self-contained, and Koin loads
 * a module included from several places once.
 *
 * [ChatDateFormatter] and [ToolCallPreviewRenderer] stay here: both resolve `Res` strings. The
 * data-side `ToolCallDispatcherImpl` (`:shared`) depends only on the [ChatDateFormatter] interface
 * from `:feature:aichat:api`, which this module binds.
 */
val aiChatFeatureModule = module {
    includes(aiChatDataModule)

    // One date formatter for the whole chat: also resolved by ToolCallDispatcherImpl (:shared)
    // so "reminder set for …" and its preview can never spell the same moment differently.
    single<ChatDateFormatter> {
        ChatDateFormatterImpl()
    }
    single<ToolCallPreviewRenderer> {
        ToolCallPreviewRendererImpl(
            dateFormatter = get(),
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
            // paywallDataModule: RevenueCat half of `premium = revenueCat || firestore`.
            // getOrNull — a graph without the paywall module degrades to Firestore-only premium.
            storeEntitlementSource = getOrNull<StoreEntitlementSource>(),
        )
    }
}

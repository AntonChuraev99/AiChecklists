package com.antonchuraev.homesearchchecklist.feature.analyze.di

import com.antonchuraev.homesearchchecklist.feature.analyze.data.analyzer.FirebaseAiAnalyzerAdapter
import com.antonchuraev.homesearchchecklist.feature.analyze.data.remote.FirebaseAiService
import com.antonchuraev.homesearchchecklist.feature.analyze.data.remote.FirebaseAiServiceImpl
import com.antonchuraev.homesearchchecklist.feature.analyze.data.repository.AiActionCostProviderImpl
import com.antonchuraev.homesearchchecklist.feature.analyze.data.repository.AnalyzeRepositoryImpl
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.analyzer.AiAnalyzer
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.repository.AiActionCostProvider
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.repository.AnalyzeRepository
import kotlinx.coroutines.CoroutineScope
import org.koin.dsl.module

/**
 * Data bindings of the analyze feature (no ViewModels — those live in `analyzeFeatureModule` of the
 * Compose module). Aggregated into the app's data graph by `:shared`.
 */
val analyzeDataModule = module {
    // Firebase AI Service - all AI operations go through Firebase Functions
    single<FirebaseAiService> { FirebaseAiServiceImpl(logger = get()) }

    // Repository - uses Firebase AI Service for all AI operations
    single<AnalyzeRepository> {
        AnalyzeRepositoryImpl(
            firebaseAiService = get(),
            checklistRepository = get(),
            userDataRepository = get()
        )
    }

    // AiAnalyzer interface — adapter that exposes AnalyzeRepository under the
    // domain abstraction. Consumed by ToolCallDispatcherImpl for AI Chat
    // attachment flows (CreateChecklistFromAttachment).
    single<AiAnalyzer> { FirebaseAiAnalyzerAdapter(analyzeRepository = get()) }

    // Server-side cost of one Analyze run, projected from the shared credits config. App-scoped
    // (the coroutine scope is commonCoreModule's) so the screen reads the last good value at once.
    single<AiActionCostProvider> {
        AiActionCostProviderImpl(creditsConfigProvider = get(), appScope = get<CoroutineScope>())
    }
}

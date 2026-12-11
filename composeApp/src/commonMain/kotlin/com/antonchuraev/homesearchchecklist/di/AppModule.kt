package com.antonchuraev.homesearchchecklist.di

import com.antonchuraev.homesearchchecklist.AppViewModel
import com.antonchuraev.homesearchchecklist.csat.CsatViewModel
import com.antonchuraev.homesearchchecklist.csat.MilestoneReviewTrigger
import com.antonchuraev.homesearchchecklist.core.navigation.impl.di.navigationCoreModule
import com.antonchuraev.homesearchchecklist.feature.create.di.createFeatureModule
import com.antonchuraev.homesearchchecklist.feature.debug.di.debugFeatureModule
import com.antonchuraev.homesearchchecklist.feature.home.di.homeFeatureModule
import com.antonchuraev.homesearchchecklist.feature.onboarding.di.onboardingFeatureModule
import com.antonchuraev.homesearchchecklist.feature.splash.di.splashFeatureModule
import com.antonchuraev.homesearchchecklist.feature.analyze.di.analyzeFeatureModule
import com.antonchuraev.homesearchchecklist.feature.paywall.di.paywallFeatureModule
import com.antonchuraev.homesearchchecklist.feature.sharing.di.sharingFeatureModule
import com.antonchuraev.homesearchchecklist.feature.updatefeed.di.updateFeedFeatureModule
import com.antonchuraev.homesearchchecklist.settings.di.settingsModule
import com.antonchuraev.homesearchchecklist.core.voice.impl.di.voiceModule
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.di.aiChatFeatureModule
import com.antonchuraev.homesearchchecklist.feature.voicecall.di.VoiceCallLanguage
import com.antonchuraev.homesearchchecklist.feature.voicecall.di.voiceCallFeatureModule
import com.antonchuraev.homesearchchecklist.aichat.currentSystemLanguage
import com.antonchuraev.homesearchchecklist.telegram.telegramModule
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/**
 * The app's Koin graph: the data graph from `:shared` ([sharedDataModule]), the Compose feature
 * modules (ViewModels, previews, navigation-bound handlers) and the platform bindings.
 *
 * Order is load-bearing: [sharedDataModule] (which carries `commonCoreModule`) comes first and
 * [platformModule] last, so the platform AppLogger (Crashlytics on Android) keeps overriding the
 * common one. A feature module that includes its data module repeats a module already in
 * [sharedDataModule]; Koin loads each module once.
 */
val appModule = module {
    includes(
        sharedDataModule,
        navigationCoreModule,
        voiceModule,
        createFeatureModule,
        onboardingFeatureModule,
        debugFeatureModule,
        homeFeatureModule,
        splashFeatureModule,
        analyzeFeatureModule,
        paywallFeatureModule,  // Must be before splashFeatureModule (SplashViewModel depends on PaywallRepository)
        sharingFeatureModule,
        updateFeedFeatureModule,
        settingsModule,
        aiChatFeatureModule,
        voiceCallFeatureModule,
        // Telegram link + reminder channel (data bindings and TelegramViewModel together; it also
        // binds the checklist UI's ReminderDeliveryChannelController). Before platformModule, which
        // overrides its DeviceTimeZoneProvider on wasmJs.
        telegramModule,
        platformModule()
    )
    // Milestone review prompts (first item / AI answer / voice call) — observed by CsatViewModel.
    single { MilestoneReviewTrigger(get()) }
    viewModelOf(::AppViewModel)
    // The voice call listens and answers in the app language (the same source as the chat's locale).
    single<VoiceCallLanguage> { VoiceCallLanguage { currentSystemLanguage() } }
    // CsatViewModel as singleton — accessed from App.kt and DebugScreen
    single { CsatViewModel(get(), get(), get()) }
}

expect fun platformModule(): Module

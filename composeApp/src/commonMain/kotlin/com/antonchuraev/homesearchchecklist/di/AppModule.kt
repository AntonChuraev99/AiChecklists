package com.antonchuraev.homesearchchecklist.di

import com.antonchuraev.homesearchchecklist.AppViewModel
import com.antonchuraev.homesearchchecklist.csat.CsatViewModel
import com.antonchuraev.homesearchchecklist.csat.MilestoneReviewTrigger
import com.antonchuraev.homesearchchecklist.core.navigation.impl.di.navigationCoreModule
import com.antonchuraev.homesearchchecklist.feature.capture.di.captureFeatureModule
import com.antonchuraev.homesearchchecklist.feature.create.di.createFeatureModule
import com.antonchuraev.homesearchchecklist.feature.debug.di.debugFeatureModule
import com.antonchuraev.homesearchchecklist.feature.home.di.homeFeatureModule
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskWidgetPinner
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.UnsupportedDeskWidgetPinner
import com.antonchuraev.homesearchchecklist.feature.onboarding.di.onboardingFeatureModule
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.OnboardingWidget
import com.antonchuraev.homesearchchecklist.feature.splash.di.splashFeatureModule
import com.antonchuraev.homesearchchecklist.feature.analyze.di.analyzeFeatureModule
import com.antonchuraev.homesearchchecklist.feature.paywall.di.paywallFeatureModule
import com.antonchuraev.homesearchchecklist.feature.sharing.di.sharingFeatureModule
import com.antonchuraev.homesearchchecklist.feature.updatefeed.di.updateFeedFeatureModule
import com.antonchuraev.homesearchchecklist.navigation.PinnedOnboardingWidget
import com.antonchuraev.homesearchchecklist.settings.di.settingsModule
import com.antonchuraev.homesearchchecklist.core.voice.impl.di.voiceModule
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.di.aiChatFeatureModule
import com.antonchuraev.homesearchchecklist.feature.voicecall.di.VoiceCallLanguage
import com.antonchuraev.homesearchchecklist.feature.voicecall.di.VoiceCallSpeedStore
import com.antonchuraev.homesearchchecklist.navigation.VoiceSpeedSetting
import com.antonchuraev.homesearchchecklist.feature.voicecall.di.voiceCallFeatureModule
import com.antonchuraev.homesearchchecklist.aichat.currentSystemLanguage
import com.antonchuraev.homesearchchecklist.telegram.telegramModule
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module
import org.koin.dsl.bind
import com.antonchuraev.homesearchchecklist.core.common.api.HomeViewStartup
import com.antonchuraev.homesearchchecklist.core.common.api.DeskOnboardingLanding
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeOffer
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeViewHolder
import com.antonchuraev.homesearchchecklist.feature.home.presentation.hints.HomeHintJournal
import com.antonchuraev.homesearchchecklist.feature.home.presentation.hints.HomeLaunchSession
import com.antonchuraev.homesearchchecklist.feature.onboarding.isWidgetSupported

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
        captureFeatureModule,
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
        // could override its DeviceTimeZoneProvider per platform.
        telegramModule,
        platformModule()
    )
    // Home Deck: the list ⇄ Home choice of the v2 first tab (FEATURE_SPEC §6). Android only in this
    // branch (owner decision 13): isWidgetSupported() is the existing platform gate, false on web and
    // iOS, where the holder pins the Inbox and writes nothing. Splash resolves it via HomeViewStartup.
    single {
        HomeViewHolder(prefs = get(), analytics = get(), logger = get(), deskSupported = isWidgetSupported(), hints = get())
    } bind HomeViewStartup::class
    // Home hints: what was shown, closed and done, and the one offer per day. Same platform gate as the desk.
    single {
        HomeHintJournal(
            hints = get(),
            logger = get(),
            enabled = isWidgetSupported(),
            nowMs = { kotlin.time.Clock.System.now().toEpochMilliseconds() },
        )
    }
    // How the app was opened. Fed by App.kt (foreground, background) and MainActivity (intents, touches).
    single { HomeLaunchSession { kotlin.time.Clock.System.now().toEpochMilliseconds() } }
    // Onboarding Q2 → desk landing hand-off (in-process; both sides see only core/common).
    single { DeskOnboardingLanding() }
    // Desk → launcher pin port (FEATURE_SPEC §10). Default for platforms without launcher widgets;
    // Android overrides it in androidAppModule (loaded after appModule).
    single<DeskWidgetPinner> { UnsupportedDeskWidgetPinner }
    single<OnboardingWidget> { PinnedOnboardingWidget(get()) }
    // Milestone review prompts (first item / AI answer / voice call) — observed by CsatViewModel.
    single { MilestoneReviewTrigger(get()) }
    viewModelOf(::AppViewModel)
    // The voice call listens and answers in the app language (the same source as the chat's locale).
    single<VoiceCallLanguage> { VoiceCallLanguage { currentSystemLanguage() } }
    // The call's speech speed: the call reads it, the Overview row changes it.
    single { VoiceSpeedSetting(get()) }
    single { get<VoiceSpeedSetting>().let { VoiceCallSpeedStore(it.slower, it::setSlower) } }
    // CsatViewModel as singleton — accessed from App.kt and DebugScreen
    single {
        val hints = get<HomeHintJournal>()
        CsatViewModel(get(), get(), get(), claimRatingOffer = { hints.claim(HomeOffer.Rating) })
    }
}

expect fun platformModule(): Module

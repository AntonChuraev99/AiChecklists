package com.antonchuraev.homesearchchecklist.di

import com.antonchuraev.homesearchchecklist.AppViewModel
import com.antonchuraev.homesearchchecklist.csat.CsatManager
import com.antonchuraev.homesearchchecklist.csat.CsatViewModel
import com.antonchuraev.homesearchchecklist.csat.MilestoneReviewTrigger
import com.antonchuraev.homesearchchecklist.core.common.impl.di.commonCoreModule
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.core.datastore.api.DeskPrefsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.UserAppDatastoreProvider
import com.antonchuraev.homesearchchecklist.core.datastore.impl.di.datastoreModule
import com.antonchuraev.homesearchchecklist.core.navigation.impl.di.navigationCoreModule
import com.antonchuraev.homesearchchecklist.feature.checklist.di.checklistFeatureModule
import com.antonchuraev.homesearchchecklist.feature.create.di.createFeatureModule
import com.antonchuraev.homesearchchecklist.feature.debug.di.debugFeatureModule
import com.antonchuraev.homesearchchecklist.feature.home.di.homeFeatureModule
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskWidgetPinner
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.UnsupportedDeskWidgetPinner
import com.antonchuraev.homesearchchecklist.feature.onboarding.di.onboardingFeatureModule
import com.antonchuraev.homesearchchecklist.feature.splash.di.splashFeatureModule
import com.antonchuraev.homesearchchecklist.feature.user.di.userFeatureModule
import com.antonchuraev.homesearchchecklist.feature.analyze.di.analyzeFeatureModule
import com.antonchuraev.homesearchchecklist.feature.paywall.di.paywallFeatureModule
import com.antonchuraev.homesearchchecklist.feature.sharing.di.sharingFeatureModule
import com.antonchuraev.homesearchchecklist.feature.updatefeed.di.updateFeedFeatureModule
import com.antonchuraev.homesearchchecklist.settings.di.settingsModule
import com.antonchuraev.homesearchchecklist.core.remoteconfig.impl.di.remoteConfigModule
import com.antonchuraev.homesearchchecklist.core.voice.impl.di.voiceModule
import com.antonchuraev.homesearchchecklist.core.auth.impl.googleAuthModule
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.di.aiChatFeatureModule
import com.antonchuraev.homesearchchecklist.feature.voicecall.di.VoiceCallLanguage
import com.antonchuraev.homesearchchecklist.feature.voicecall.di.VoiceCallSpeedStore
import com.antonchuraev.homesearchchecklist.navigation.VoiceSpeedSetting
import com.antonchuraev.homesearchchecklist.feature.voicecall.di.voiceCallFeatureModule
import com.antonchuraev.homesearchchecklist.aichat.currentSystemLanguage
import com.antonchuraev.homesearchchecklist.deeplink.PendingGalleryDeepLink
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.DeskInitialSyncGate
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.InitialUploadGate
import com.antonchuraev.homesearchchecklist.sync.InitialUploadGateImpl
import com.antonchuraev.homesearchchecklist.sync.UserCreditsSync
import com.antonchuraev.homesearchchecklist.telegram.telegramModule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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

val appModule = module {
    includes(
        commonCoreModule,
        navigationCoreModule,
        remoteConfigModule,
        voiceModule,
        checklistFeatureModule,
        createFeatureModule,
        onboardingFeatureModule,
        debugFeatureModule,
        homeFeatureModule,
        splashFeatureModule,
        analyzeFeatureModule,
        paywallFeatureModule,  // Must be before splashFeatureModule (SplashViewModel depends on PaywallRepository)
        userFeatureModule,
        sharingFeatureModule,
        updateFeedFeatureModule,
        settingsModule,
        datastoreModule,
        aiChatFeatureModule,
        aiChatDispatcherModule,
        voiceCallFeatureModule,
        googleAuthModule,
        telegramModule,
        platformModule()
    )
    single<AppDatastore> { UserAppDatastoreProvider.instance }
    // Platform-agnostic hand-off for a gallery deep-link slug. Platform entry points
    // (wasmJs main.kt / Android MainActivity) push the parsed slug; App.kt observes + handles it.
    single { PendingGalleryDeepLink() }
    // Gate for the one-time initial upload step of the sync pipeline.
    // Interface lives in :feature:checklist; impl is here so the feature module
    // stays free of any DataStore dependency (same boundary as FirestoreSyncDataSource).
    single<InitialUploadGate> { InitialUploadGateImpl(get<AppDatastore>()) }
    // Desk twin of the gate above: the first-sign-in desk reconcile, per uid (FEATURE_SPEC §5.4).
    // The key lives in core/datastore (DeskPrefsRepository); this only adapts it to the feature's interface.
    single<DeskInitialSyncGate> {
        val prefs = get<DeskPrefsRepository>()
        object : DeskInitialSyncGate {
            override suspend fun isDone(uid: String): Boolean = prefs.isDeskInitialSyncDone(uid)
            override suspend fun markDone(uid: String) = prefs.markDeskInitialSyncDone(uid)
        }
    }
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
    single { CsatManager(get()) }
    // Desk → launcher pin port (FEATURE_SPEC §10). Default for platforms without launcher widgets;
    // Android overrides it in androidAppModule (loaded after appModule).
    single<DeskWidgetPinner> { UnsupportedDeskWidgetPinner }
    // Milestone review prompts (first item / AI answer / voice call) — observed by CsatViewModel.
    single { MilestoneReviewTrigger(get()) }
    // Real-time listener on users/{userId} so AI credits / premium stay live and
    // shared across web/Android (server deducts credits per AI call; without this
    // each device only saw its own cached balance). Started from App.kt.
    single {
        UserCreditsSync(
            appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
            userDataRepository = get(),
            firestoreSyncDataSource = get(),
            authRepository = get(),
            logger = get(),
        )
    }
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

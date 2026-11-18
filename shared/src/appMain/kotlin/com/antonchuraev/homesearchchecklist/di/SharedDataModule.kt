package com.antonchuraev.homesearchchecklist.di

import com.antonchuraev.homesearchchecklist.core.auth.impl.googleAuthModule
import com.antonchuraev.homesearchchecklist.core.common.impl.di.commonCoreModule
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.core.datastore.api.UserAppDatastoreProvider
import com.antonchuraev.homesearchchecklist.core.datastore.impl.di.datastoreModule
import com.antonchuraev.homesearchchecklist.core.remoteconfig.impl.di.remoteConfigModule
import com.antonchuraev.homesearchchecklist.csat.CsatManager
import com.antonchuraev.homesearchchecklist.deeplink.PendingGalleryDeepLink
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.di.aiChatDataModule
import com.antonchuraev.homesearchchecklist.feature.analyze.di.analyzeDataModule
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.InitialUploadGate
import com.antonchuraev.homesearchchecklist.feature.checklist.di.checklistFeatureModule
import com.antonchuraev.homesearchchecklist.feature.create.di.createDataModule
import com.antonchuraev.homesearchchecklist.feature.paywall.di.paywallDataModule
import com.antonchuraev.homesearchchecklist.feature.updatefeed.di.updateFeedDataModule
import com.antonchuraev.homesearchchecklist.feature.user.di.userFeatureModule
import com.antonchuraev.homesearchchecklist.sync.InitialUploadGateImpl
import com.antonchuraev.homesearchchecklist.sync.UserCreditsSync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.dsl.module

/**
 * THE data Koin graph of the app (ADR 2026-11-18, step 3.1b): every Compose-free, Navigation-free
 * binding — core data modules, each feature's data module, the chat dispatcher and the app-level
 * data singletons that used to sit in composeApp's `appModule`.
 *
 * Not in here, by design:
 * - ViewModels, previews, deep-link handlers that navigate — the Compose feature modules.
 * - Platform bindings — composeApp's `platformModule()` (FirestoreSyncDataSource, AnalyticsTracker,
 *   attachment ports, the Crashlytics AppLogger override) and `:core:voice:impl`.
 * - Ports a Compose module implements: `TemplatesJsonSource` (createFeatureModule) and
 *   `ChatDateFormatter` (aiChatFeatureModule).
 *
 * composeApp's `appModule` includes this module FIRST and `platformModule()` LAST, so the platform
 * AppLogger still overrides `commonCoreModule`'s, exactly as before the split.
 */
val sharedDataModule = module {
    includes(
        commonCoreModule,
        remoteConfigModule,
        datastoreModule,
        googleAuthModule,
        checklistFeatureModule,
        userFeatureModule,
        paywallDataModule,
        createDataModule,
        analyzeDataModule,
        updateFeedDataModule,
        aiChatDataModule,
        aiChatDispatcherModule,
    )
    single<AppDatastore> { UserAppDatastoreProvider.instance }
    // Platform-agnostic hand-off for a gallery deep-link slug. Platform entry points
    // (wasmJs main.kt / Android MainActivity) push the parsed slug; App.kt observes + handles it.
    single { PendingGalleryDeepLink() }
    // Gate for the one-time initial upload step of the sync pipeline.
    // Interface lives in :feature:checklist:data; impl is here so the feature module
    // stays free of any DataStore dependency (same boundary as FirestoreSyncDataSource).
    single<InitialUploadGate> { InitialUploadGateImpl(get<AppDatastore>()) }
    single { CsatManager(get()) }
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
}

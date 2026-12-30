package com.antonchuraev.homesearchchecklist.di

import com.antonchuraev.homesearchchecklist.core.common.api.LinkedListArrival
import com.antonchuraev.homesearchchecklist.core.common.impl.di.commonCoreModule
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.core.datastore.api.DeskPrefsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.UserAppDatastoreProvider
import com.antonchuraev.homesearchchecklist.core.datastore.impl.di.datastoreModule
import com.antonchuraev.homesearchchecklist.csat.CsatManager
import com.antonchuraev.homesearchchecklist.deeplink.GalleryLists
import com.antonchuraev.homesearchchecklist.deeplink.PendingGalleryDeepLink
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.di.aiChatDataModule
import com.antonchuraev.homesearchchecklist.feature.analyze.di.analyzeDataModule
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.DeskInitialSyncGate
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.InitialUploadGate
import com.antonchuraev.homesearchchecklist.feature.checklist.di.checklistFeatureModule
import com.antonchuraev.homesearchchecklist.feature.create.di.createDataModule
import com.antonchuraev.homesearchchecklist.feature.paywall.di.paywallDataModule
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.session.SessionCoordinator
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.session.SessionCoordinatorImpl
import com.antonchuraev.homesearchchecklist.feature.updatefeed.di.updateFeedDataModule
import com.antonchuraev.homesearchchecklist.feature.user.di.userFeatureModule
import com.antonchuraev.homesearchchecklist.sync.InitialUploadGateImpl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.dsl.bind
import org.koin.dsl.module

/**
 * The part of THE data Koin graph (ADR 2026-11-18, steps 3.1b / 3.3a) that every target compiles,
 * the React web app's `js` included: core data modules, each feature's data module, the chat
 * dispatcher and the app-level data singletons that used to sit in composeApp's `appModule`.
 *
 * Not in here, by design:
 * - The two providers each platform family implements differently: `RemoteConfigProvider` and
 *   `GoogleAuthRepository`. The Compose apps add `remoteConfigModule` + `googleAuthModule`
 *   ([sharedDataModule], appMain); the `js` graph implements both on TypeScript ports
 *   (`sharedJsDataModule`, jsMain).
 * - ViewModels, previews, deep-link handlers that navigate — the Compose feature modules.
 * - Platform bindings — composeApp's `platformModule()` (FirestoreSyncDataSource, AnalyticsTracker,
 *   attachment ports, the Crashlytics AppLogger override) and `:core:voice:impl`; on `js` the
 *   port module of `sharedJsDataModule`.
 * - Ports a presentation implements: `TemplatesJsonSource` (createFeatureModule) and the chat's
 *   `ChatDateFormatter` / `ChatCopy` / `ToolCallPreviewRenderer` (aiChatFeatureModule).
 */
val sharedCommonDataModule = module {
    includes(
        commonCoreModule,
        datastoreModule,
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
    // (Android MainActivity) pushes the parsed slug; App.kt observes + handles it.
    single { PendingGalleryDeepLink() } bind LinkedListArrival::class
    single { GalleryLists(get(), get(), get(), get(), get(), get()) }
    // Gate for the one-time initial upload step of the sync pipeline.
    // Interface lives in :feature:checklist:data; impl is here so the feature module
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
    single { CsatManager(get()) }
    // The account session (ADR 2026-11-18 step 3.2c): restore, Google sign-in → link, sign-out, the
    // local-edit push trigger and — started from App.kt — the live credits / premium listener on
    // users/{userId} (server deducts credits per AI call; without it each device only saw its own
    // cached balance). One instance per process: `start()` is latched on it.
    single<SessionCoordinator> {
        SessionCoordinatorImpl(
            userDataRepository = get(),
            paywallRepository = get(),
            googleAuthRepository = get(),
            syncRepository = get(),
            checklistRepository = get(),
            firestoreSyncDataSource = get(),
            analyticsTracker = get(),
            appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
            logger = get(),
        )
    }
}

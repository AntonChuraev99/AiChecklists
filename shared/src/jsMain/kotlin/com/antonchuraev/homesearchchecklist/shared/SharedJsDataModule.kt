package com.antonchuraev.homesearchchecklist.shared

import androidx.sqlite.driver.web.WebWorkerSQLiteDriver
import com.antonchuraev.homesearchchecklist.core.auth.api.GoogleAuthRepository
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentCloudStorage
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentCloudStoragePort
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentStorage
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentStoragePort
import com.antonchuraev.homesearchchecklist.core.datastore.api.UserAppDatastoreProvider
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigProvider
import com.antonchuraev.homesearchchecklist.csat.ObservableAnalyticsTracker
import com.antonchuraev.homesearchchecklist.di.sharedCommonDataModule
import com.antonchuraev.homesearchchecklist.feature.aichat.api.format.ChatDateFormatter
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.preview.ToolCallPreviewRenderer
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.session.ChatCopy
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.FirestoreSyncDataSource
import com.antonchuraev.homesearchchecklist.feature.checklist.di.ChecklistDatabaseDriverPort
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.create.data.repository.TemplatesJsonSource
import com.antonchuraev.homesearchchecklist.feature.user.data.device.DeviceIdProvider
import com.antonchuraev.homesearchchecklist.shared.ports.WebPorts
import com.antonchuraev.homesearchchecklist.shared.web.NoOpReminderScheduler
import com.antonchuraev.homesearchchecklist.shared.web.PortAnalyticsTracker
import com.antonchuraev.homesearchchecklist.shared.web.PortChatCopy
import com.antonchuraev.homesearchchecklist.shared.web.PortChatDateFormatter
import com.antonchuraev.homesearchchecklist.shared.web.PortFirestoreSyncDataSource
import com.antonchuraev.homesearchchecklist.shared.web.PortGoogleAuthRepository
import com.antonchuraev.homesearchchecklist.shared.web.PortRemoteConfigProvider
import com.antonchuraev.homesearchchecklist.shared.web.PortTemplatesJsonSource
import com.antonchuraev.homesearchchecklist.shared.web.PortToolCallPreviewRenderer
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * THE data Koin graph of the React web app (`js`): [sharedCommonDataModule] — the same graph Android
 * runs — plus [webPlatformModule], which binds the TypeScript [WebPorts] (ADR 2026-11-18 §4).
 *
 * The 3.3b facade starts Koin with exactly this module: `startKoin { modules(sharedJsDataModule(ports)) }`.
 */
fun sharedJsDataModule(ports: WebPorts): Module = module {
    includes(sharedCommonDataModule, webPlatformModule(ports))
}

/**
 * The web's platform bindings — the `js` counterpart of composeApp's `platformModule()` plus the two
 * SDK providers the Compose apps take from `core:*:impl`. Included after [sharedCommonDataModule], so
 * nothing here is shadowed by a common default.
 */
internal fun webPlatformModule(ports: WebPorts): Module = module {
    // Room: `getDatabaseBuilder` sets no driver on `js`; the Worker comes from TypeScript.
    single<ChecklistDatabaseDriverPort> { ChecklistDatabaseDriverPort { WebWorkerSQLiteDriver(ports.worker) } }

    // Firebase, through the TypeScript ports.
    single<GoogleAuthRepository> { PortGoogleAuthRepository(ports.auth, get()) }
    single<RemoteConfigProvider> { PortRemoteConfigProvider(ports.remoteConfig, get()) }
    single<FirestoreSyncDataSource> { PortFirestoreSyncDataSource(ports.firestore, get()) }
    // ObservableAnalyticsTracker: the CSAT trigger observes the event stream, as on every platform.
    single<AnalyticsTracker> { ObservableAnalyticsTracker(PortAnalyticsTracker(ports.analytics, get())) }

    // Device id: the same `gisti_user_datastore` / `device_id` entry as the former Compose/wasm web app.
    single { DeviceIdProvider(UserAppDatastoreProvider.instance) }

    // Reminders are delivered server-side on the web (step 3.2b).
    single<ChecklistReminderScheduler> { NoOpReminderScheduler }

    // Attachments are not supported on the web yet (PlatformCapabilities.attachmentsSupported = false
    // on js); the checklist data module still needs both ports to build its repository.
    single<AttachmentStoragePort> { AttachmentStorage() }
    single<AttachmentCloudStoragePort> { AttachmentCloudStorage() }

    // Presentation ports of create and the chat, resolved by the web i18n bundle.
    single<TemplatesJsonSource> { PortTemplatesJsonSource(ports.templates) }
    single<ChatDateFormatter> { PortChatDateFormatter(ports.strings, get()) }
    single<ChatCopy> { PortChatCopy(ports.strings, get()) }
    single<ToolCallPreviewRenderer> { PortToolCallPreviewRenderer(ports.strings, get(), get()) }
}

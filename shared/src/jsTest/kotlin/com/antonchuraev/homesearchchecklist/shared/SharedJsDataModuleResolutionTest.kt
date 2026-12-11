package com.antonchuraev.homesearchchecklist.shared

import com.antonchuraev.homesearchchecklist.core.auth.api.GoogleAuthRepository
import com.antonchuraev.homesearchchecklist.core.common.api.ActivationCoordinator
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigProvider
import com.antonchuraev.homesearchchecklist.csat.CsatManager
import com.antonchuraev.homesearchchecklist.deeplink.PendingGalleryDeepLink
import com.antonchuraev.homesearchchecklist.feature.aichat.api.dispatcher.ToolCallDispatcher
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.AiChatRepository
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.session.ChatSessionController
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.repository.AnalyzeRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.FirestoreSyncDataSource
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.InitialUploadGate
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder.ReminderCoordinator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.SyncRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.create.domain.repository.TemplatesRepository
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.gate.AttachmentLimitGate
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.gate.ChecklistLimitGate
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.gate.OneShotReminderLimitGate
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.repository.PaywallRepository
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.session.BootUseCase
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.session.SessionCoordinator
import com.antonchuraev.homesearchchecklist.feature.updatefeed.domain.repository.UpdateFeedRepository
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.UserDataRepository
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.koin.core.KoinApplication
import org.koin.core.parameter.parametersOf
import org.koin.dsl.koinApplication

/**
 * The `js` data graph resolves every top-level binding the 3.3b facade reads — a missing platform
 * binding (`NoDefinitionFoundException`) fails the build here instead of at the first web start.
 */
class SharedJsDataModuleResolutionTest {

    private var app: KoinApplication? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @AfterTest
    fun tearDown() {
        scope.cancel()
        app?.close()
    }

    @Test
    fun resolvesEveryBindingTheFacadeUses() {
        val koin = koinApplication { modules(sharedJsDataModule(fakeWebPorts())) }.also { app = it }.koin

        // Platform bindings of webPlatformModule.
        koin.get<AppLogger>()
        koin.get<GoogleAuthRepository>()
        koin.get<RemoteConfigProvider>()
        koin.get<FirestoreSyncDataSource>()
        koin.get<AnalyticsTracker>()
        koin.get<ChecklistReminderScheduler>()
        koin.get<AppDatastore>()

        // Session, boot and gates.
        koin.get<SessionCoordinator>()
        koin.get<BootUseCase>()
        koin.get<ChecklistLimitGate>()
        koin.get<AttachmentLimitGate>()
        koin.get<OneShotReminderLimitGate>()
        koin.get<PaywallRepository>()
        koin.get<UserDataRepository>()
        koin.get<InitialUploadGate>()
        koin.get<CsatManager>()
        koin.get<PendingGalleryDeepLink>()

        // Checklists, sync, reminders.
        koin.get<ChecklistRepository>()
        koin.get<SyncRepository>()
        koin.get<ReminderCoordinator>()

        // Create, analyze, updates feed.
        koin.get<TemplatesRepository>()
        koin.get<AnalyzeRepository>()
        koin.get<UpdateFeedRepository>()

        // Chat.
        koin.get<AiChatRepository>()
        koin.get<ToolCallDispatcher>()
        koin.get<ActivationCoordinator>()
        koin.get<ChatSessionController> { parametersOf(scope) }
    }

    @Test
    fun reminderSchedulerHidesSystemNotificationsOnTheWeb() {
        val koin = koinApplication { modules(sharedJsDataModule(fakeWebPorts())) }.also { app = it }.koin

        assertFalse(koin.get<ChecklistReminderScheduler>().supportsSystemNotifications)
    }
}

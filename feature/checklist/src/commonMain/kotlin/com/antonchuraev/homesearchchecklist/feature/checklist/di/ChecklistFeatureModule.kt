package com.antonchuraev.homesearchchecklist.feature.checklist.di

import com.antonchuraev.homesearchchecklist.core.auth.api.GoogleAuthRepository
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentCloudStoragePort
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentStoragePort
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.AgentTranscriptDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChatHistoryDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistFillDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistTransactionRunner
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.DeskDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.RoomChecklistTransactionRunner
import com.antonchuraev.homesearchchecklist.feature.checklist.data.repository.CompletedItemsRepositoryImpl
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.DeskInitialSyncGate
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.DeskSyncRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.FirestoreSyncDataSource
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.InitialUploadGate
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.RoomDeskBindingResolver
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.SyncRepositoryImpl
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.SmartDateParser
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.SmartDateParserImpl
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.CompletedItemsRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.SyncRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ItemReminderWriter
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.CarryOverUseCase
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.EnsureInboxUseCase
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.RecoverRecurringRemindersUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.dsl.module

val checklistFeatureModule = module {
    single<ChecklistRepository> {
        createChecklistRepository(
            attachmentStorage = get<AttachmentStoragePort>(),
            attachmentCloudStorage = get<AttachmentCloudStoragePort>(),
            logger = get<AppLogger>(),
        )
    }
    single { RecoverRecurringRemindersUseCase(get(), get(), getOrNull()) }
    // Stateless, like the use case below.
    factory { ItemReminderWriter(repository = get(), reminderScheduler = get(), analytics = get()) }
    factory { CarryOverUseCase(repository = get(), reminderWriter = get(), logger = get()) }
    // Stateless — a factory, not a single: the Inbox screen's ViewModel is the only caller and the
    // use case itself is idempotent, so there is nothing worth keeping alive between screens.
    factory { EnsureInboxUseCase(repository = get(), analytics = get(), logger = get()) }
    single<SmartDateParser> { SmartDateParserImpl(get()) }
    single<ChatHistoryDao> { getChecklistDatabase(get<AttachmentStoragePort>()).chatHistoryDao() }
    single<AgentTranscriptDao> { getChecklistDatabase(get<AttachmentStoragePort>()).agentTranscriptDao() }
    // DAOs exposed as first-class DI definitions so non-repository consumers can
    // resolve them directly. The Android home-screen widget's WidgetRepository
    // requires get<ChecklistDao>() / get<ChecklistFillDao>(); without these the
    // widget crashed at provideGlance with NoDefinitionFoundException → the system
    // rendered "Couldn't load widget". Same single source as the repositories above.
    single<ChecklistDao> { getChecklistDatabase(get<AttachmentStoragePort>()).checklistDao() }
    single<ChecklistFillDao> { getChecklistDatabase(get<AttachmentStoragePort>()).checklistFillDao() }
    single<SyncRepository> {
        val db = getChecklistDatabase(get<AttachmentStoragePort>())
        SyncRepositoryImpl(
            checklistDao = db.checklistDao(),
            fillDao = db.checklistFillDao(),
            firestoreDataSource = get<FirestoreSyncDataSource>(),
            authRepository = get<GoogleAuthRepository>(),
            initialUploadGate = get<InitialUploadGate>(),
            attachmentCloudStorage = get<AttachmentCloudStoragePort>(),
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
            logger = get<AppLogger>(),
        )
    }

    // ─── Home desk (FEATURE_SPEC §5) ───
    single<DeskDao> { getChecklistDatabase(get<AttachmentStoragePort>()).deskDao() }
    // The desk's edit ops (feature/home DeskRepository) write tiles + desk_state in one transaction.
    single<ChecklistTransactionRunner> { RoomChecklistTransactionRunner(getChecklistDatabase(get<AttachmentStoragePort>())) }
    single<CompletedItemsRepository> { CompletedItemsRepositoryImpl(deskDao = get(), logger = get()) }
    // Started on first resolution (its init subscribes to auth, like SyncRepositoryImpl); the desk's
    // repository resolves it. DeskInitialSyncGate is bound in :composeApp (DataStore-backed).
    single {
        val db = getChecklistDatabase(get<AttachmentStoragePort>())
        DeskSyncRepository(
            deskDao = db.deskDao(),
            bindingResolver = RoomDeskBindingResolver(db.checklistDao(), db.checklistFillDao(), get()),
            firestore = get<FirestoreSyncDataSource>(),
            authRepository = get<GoogleAuthRepository>(),
            initialSyncGate = get<DeskInitialSyncGate>(),
            transactionRunner = RoomChecklistTransactionRunner(db),
            checklistSyncState = get<SyncRepository>().syncState,
            analytics = get<AnalyticsTracker>(),
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
            logger = get<AppLogger>(),
        )
    }
}

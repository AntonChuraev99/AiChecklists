package com.antonchuraev.homesearchchecklist.feature.checklist.di

import com.antonchuraev.homesearchchecklist.core.auth.api.GoogleAuthRepository
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentCloudStoragePort
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentStoragePort
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.AgentTranscriptDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChatHistoryDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistDatabase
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
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder.ReminderCoordinator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.CompletedItemsRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.SyncRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ItemReminderWriter
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.CarryOverUseCase
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.EnsureInboxUseCase
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.RecoverRecurringRemindersUseCase
import com.antonchuraev.homesearchchecklist.feature.sharing.domain.formatter.ChecklistFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.dsl.module

val checklistFeatureModule = module {
    // THE one database of the process — every DAO, repository and sync definition below reads it.
    single<ChecklistDatabase> {
        // Resolved first on purpose: the database is built only once the attachment storage is
        // resolvable (same contract the database had before it became a Koin definition).
        get<AttachmentStoragePort>()
        createChecklistDatabase(
            logger = get<AppLogger>(),
            // Bound only on `js` (:shared); null everywhere else, which keeps the builder's driver.
            driverPort = getOrNull<ChecklistDatabaseDriverPort>(),
        )
    }
    single<ChecklistRepository> {
        createChecklistRepository(
            database = get<ChecklistDatabase>(),
            attachmentStorage = get<AttachmentStoragePort>(),
            attachmentCloudStorage = get<AttachmentCloudStoragePort>(),
            logger = get<AppLogger>(),
        )
    }
    single { RecoverRecurringRemindersUseCase(get(), get(), getOrNull()) }
    // Write-then-arm / disarm-then-write sequence of every reminder action. Explicit lambda, not
    // singleOf: the clock and time-zone parameters are defaulted and must stay defaulted.
    // Needs a ChecklistReminderScheduler binding — resolved lazily, so a platform without one
    // (web until 3.3) only fails if it actually asks for the coordinator.
    factory { ReminderCoordinator(repository = get(), scheduler = get()) }
    // The same writes with their analytics event. Stateless, like the use case below.
    factory { ItemReminderWriter(coordinator = get(), analytics = get()) }
    factory { CarryOverUseCase(repository = get(), reminderWriter = get(), logger = get()) }
    // Stateless — a factory, not a single: the Inbox screen's ViewModel is the only caller and the
    // use case itself is idempotent, so there is nothing worth keeping alive between screens.
    factory { EnsureInboxUseCase(repository = get(), analytics = get(), logger = get()) }
    single<SmartDateParser> { SmartDateParserImpl(get()) }
    // Plain-text export of a checklist (feature/sharing's ShareViewModel). Pure formatting over the
    // checklist models, so it lives with them; moved here from sharingFeatureModule (3.1b).
    single { ChecklistFormatter() }
    single<ChatHistoryDao> { get<ChecklistDatabase>().chatHistoryDao() }
    single<AgentTranscriptDao> { get<ChecklistDatabase>().agentTranscriptDao() }
    // DAOs exposed as first-class DI definitions so non-repository consumers can
    // resolve them directly. The Android home-screen widget's WidgetRepository
    // requires get<ChecklistDao>() / get<ChecklistFillDao>(); without these the
    // widget crashed at provideGlance with NoDefinitionFoundException → the system
    // rendered "Couldn't load widget". Same single source as the repositories above.
    single<ChecklistDao> { get<ChecklistDatabase>().checklistDao() }
    single<ChecklistFillDao> { get<ChecklistDatabase>().checklistFillDao() }
    single<SyncRepository> {
        val db = get<ChecklistDatabase>()
        SyncRepositoryImpl(
            checklistDao = db.checklistDao(),
            fillDao = db.checklistFillDao(),
            transactionRunner = RoomChecklistTransactionRunner(db),
            firestoreDataSource = get<FirestoreSyncDataSource>(),
            authRepository = get<GoogleAuthRepository>(),
            initialUploadGate = get<InitialUploadGate>(),
            attachmentCloudStorage = get<AttachmentCloudStoragePort>(),
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
            logger = get<AppLogger>(),
        )
    }

    // ─── Home desk (FEATURE_SPEC §5) ───
    single<DeskDao> { get<ChecklistDatabase>().deskDao() }
    // The desk's edit ops (feature/home DeskRepository) write tiles + desk_state in one transaction.
    single<ChecklistTransactionRunner> { RoomChecklistTransactionRunner(get<ChecklistDatabase>()) }
    single<CompletedItemsRepository> { CompletedItemsRepositoryImpl(deskDao = get(), logger = get()) }
    // Started on first resolution (its init subscribes to auth, like SyncRepositoryImpl); the desk's
    // repository resolves it. DeskInitialSyncGate is bound in :shared (DataStore-backed).
    single {
        val db = get<ChecklistDatabase>()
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

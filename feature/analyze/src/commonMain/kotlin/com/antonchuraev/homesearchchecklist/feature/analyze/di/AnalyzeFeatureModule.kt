package com.antonchuraev.homesearchchecklist.feature.analyze.di

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.default_checklist_name
import aichecklists.core.designsystem.generated.resources.default_fill_name
import com.antonchuraev.homesearchchecklist.core.common.api.AiModelExperimentTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyzeEntryArgs
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.feature.analyze.data.job.AnalysisJobManager
import com.antonchuraev.homesearchchecklist.feature.analyze.data.job.AnalysisJobProcessorImpl
import com.antonchuraev.homesearchchecklist.feature.analyze.data.job.AnalysisReadySignalImpl
import com.antonchuraev.homesearchchecklist.feature.analyze.data.job.DataStoreAnalysisJobStore
import com.antonchuraev.homesearchchecklist.feature.analyze.data.job.DataStoreAnalysisNotificationAskLatch
import com.antonchuraev.homesearchchecklist.feature.analyze.data.job.loadPickedPhoto
import com.antonchuraev.homesearchchecklist.feature.analyze.data.job.loadReviewPhoto
import com.antonchuraev.homesearchchecklist.feature.analyze.data.job.saveListAsIs
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.dates.ItemDateReader
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.dates.ItemDates
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.AnalysisJobHandoff
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.AnalysisNotificationAskLatch
import com.antonchuraev.homesearchchecklist.feature.analyze.data.util.FileReader
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.AnalysisJobProcessor
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.AnalysisJobScheduler
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.AnalysisJobStore
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.AnalysisReadySignal
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.AnalysisScreenAttachments
import com.antonchuraev.homesearchchecklist.feature.analyze.presentation.AnalyzeViewModel
import com.antonchuraev.homesearchchecklist.feature.analyze.presentation.preview.AnalyzeResultPreviewViewModel
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.premium.isPremiumUser
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetSubscriptionStatusUseCase
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.UserDataRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.getString
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * UI bindings of the analyze feature. The data bindings live in [analyzeDataModule]
 * (`:feature:analyze:data`); it is included here so this module stays self-contained, and Koin
 * loads a module included from several places once.
 *
 * The background analysis (job store, processor, scheduler, ready signal and their platform ports)
 * stays in this module for now: its notifications and default names resolve `Res` strings, and the
 * Android side is WorkManager + notifications. Moving it into `:feature:analyze:data` needs those
 * strings passed in as ports first.
 */
val analyzeFeatureModule = module {
    includes(analyzeDataModule)
    // Platform ports of the background analysis (launcher, payload store, downscaler, notifier,
    // foreground monitor) — WorkManager on Android, app-scope coroutine on web / iOS.
    includes(analyzePlatformModule)

    // ── Background analysis (FEATURE_SPEC analyze-reliability-background-2026-11-20) ──────────
    // All app-scoped singles: the analysis outlives the screen. The Android worker resolves
    // AnalysisJobProcessor + AnalysisJobStore from here; MainActivity resolves AnalysisReadySignal.
    // AiActionCostProvider (the cost the screen shows) is a data binding — analyzeDataModule.
    single<AnalysisJobStore> { DataStoreAnalysisJobStore(datastore = get<AppDatastore>(), logger = get()) }
    single { AnalysisScreenAttachments() }
    single { AnalysisJobHandoff() }
    single<AnalysisNotificationAskLatch> { DataStoreAnalysisNotificationAskLatch(datastore = get<AppDatastore>()) }
    // One instance: what it could not set waits in it for the app-level snackbar host.
    single {
        val subscription = get<GetSubscriptionStatusUseCase>()
        val userData = get<UserDataRepository>()
        ItemDates(
            reader = ItemDateReader(parser = get()),
            checklistRepository = get(),
            reminderCoordinator = get(),
            remoteConfigProvider = get(),
            isPremium = { isPremiumUser(subscription().first(), userData.getUserData().isPremium) },
            logger = get(),
        )
    }
    single<AnalysisJobProcessor> {
        AnalysisJobProcessorImpl(
            store = get(),
            payloadStore = get(),
            downscaler = get(),
            analyzeRepository = get(),
            findChecklist = get<ChecklistRepository>()::getChecklistById,
            analyticsTracker = get(),
            foregroundMonitor = get(),
            notifier = get(),
            logger = get(),
            defaultChecklistName = { getString(Res.string.default_checklist_name) },
            aiModelExperimentTracker = getOrNull<AiModelExperimentTracker>(),
            setItemDates = { checklistId -> get<ItemDates>().apply(checklistId) },
        )
    }
    single<AnalysisJobScheduler> {
        AnalysisJobManager(
            store = get(),
            payloadStore = get(),
            launcher = get(),
            analyticsTracker = get(),
            logger = get(),
            scope = get<CoroutineScope>(),
            readFileBytes = FileReader::readBytes,
            readFileText = FileReader::readText,
        )
    }
    single<AnalysisReadySignal> {
        AnalysisReadySignalImpl(
            scheduler = get(),
            foregroundMonitor = get(),
            attachments = get(),
            activationCoordinator = get(),
            analyticsTracker = get(),
            notifier = get(),
            logger = get(),
            scope = get<CoroutineScope>(),
            defaultFillName = { getString(Res.string.default_fill_name) },
            handoff = get(),
            saveUnreviewed = { list ->
                saveListAsIs(list, checklistRepository = get(), analyticsTracker = get(), logger = get())
            },
        )
    }

    // ViewModel with optional checklistId, fillDefault, initialText, autoAnalyze parameters, plus
    // the v2 entry-point pair (which material the door chose, and which door it was).
    //
    // Koin's destructured `parametersOf` is POSITIONAL and untyped at the call site — the two new
    // values go LAST so every existing 4-arg call keeps its meaning. Adding them anywhere else
    // would silently shift `initialText` into `autoAnalyze` at runtime, with no compiler warning.
    viewModel { (
        checklistId: Long?,
        fillDefault: Boolean,
        initialText: String?,
        autoAnalyze: Boolean,
        entryArgs: AnalyzeEntryArgs,
    ) ->
        AnalyzeViewModel(
            checklistId = checklistId,
            fillDefault = fillDefault,
            initialText = initialText,
            autoAnalyze = autoAnalyze,
            initialInputKind = entryArgs.inputKind,
            entrySource = entryArgs.source,
            analyzeRepository = get(),
            checklistRepository = get(),
            appNavigator = get(),
            userDataRepository = get(),
            getSubscriptionStatusUseCase = get(),
            analyticsTracker = get(),
            activationCoordinator = get(),
            aiModelExperimentTracker = get(),
            actionCostProvider = get(),
            jobScheduler = get(),
            attachments = get(),
            foregroundMonitor = get(),
            readyNotifier = get(),
            jobHandoff = get(),
            notificationAskLatch = get(),
            loadPhoto = { path -> loadPickedPhoto(path, FileReader::readBytes, downscaler = get(), logger = get()) },
            logger = get(),
        )
    }

    // AnalyzeResultPreviewViewModel
    viewModel {
        AnalyzeResultPreviewViewModel(
            appNavigator = get(),
            checklistRepository = get(),
            analyticsTracker = get(),
            activationCoordinator = get(),
            jobScheduler = get(),
            remoteConfigProvider = get(),
            itemDates = get(),
            logger = get(),
            loadPhoto = { jobId -> loadReviewPhoto(jobId, payloadStore = get(), downscaler = get(), logger = get()) },
        )
    }
}

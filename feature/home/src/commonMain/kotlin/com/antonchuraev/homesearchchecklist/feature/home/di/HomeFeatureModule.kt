package com.antonchuraev.homesearchchecklist.feature.home.di

import com.antonchuraev.homesearchchecklist.core.navigation.api.AddToChecklistPurpose
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavRoute
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavigator
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.DeskSyncRepository
import com.antonchuraev.homesearchchecklist.core.common.api.DeskOnboardingLanding
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.desk.StarterChecklistCreator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.desk.StarterTemplateCatalog
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskSyncEventRelay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskViewModel
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskViewModelDeps
import com.antonchuraev.homesearchchecklist.core.datastore.api.LanguageRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiDeps
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiWalletImpl
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiWidgetApi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiWidgetApiImpl
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.deskAiLanguage
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeViewHolder
import com.antonchuraev.homesearchchecklist.feature.home.presentation.exactalarm.ExactAlarmAsk
import com.antonchuraev.homesearchchecklist.feature.home.presentation.fullscreen.FullScreenAsk
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetUserLimitsUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import com.antonchuraev.homesearchchecklist.feature.home.presentation.MainScreenViewModel
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarViewModel
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.ChecklistDetailViewModel
import com.antonchuraev.homesearchchecklist.feature.home.presentation.fill.FillDetailViewModel
import com.antonchuraev.homesearchchecklist.feature.home.presentation.fills.FillsListViewModel
import com.antonchuraev.homesearchchecklist.feature.home.presentation.hints.HomeHintViewModel
import com.antonchuraev.homesearchchecklist.feature.home.presentation.hints.StoredHomeHintFacts
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxViewModel
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.DayTicks
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.asSource
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.CarryOverUseCase
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projects.ProjectsViewModel
import com.antonchuraev.homesearchchecklist.feature.home.presentation.picker.AddToChecklistPickerViewModel
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodayViewModel
import androidx.compose.runtime.snapshotFlow
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module
import org.koin.dsl.bind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.CaptureQuestionHolder
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.MorningPlanOffer
import com.antonchuraev.homesearchchecklist.core.common.api.TaskReminderQuestion
import com.antonchuraev.homesearchchecklist.core.datastore.api.HintsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeHintGroup
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeHintRecord
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.epochDayOf
import kotlinx.coroutines.flow.map
import kotlinx.datetime.TimeZone
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskItemSheetDeps
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.UserDataRepository

/** Which tab this is; null = no tab. A list opened over Home is not one: the person is on the way back. */
private fun AppNavRoute?.tab(): AppNavRoute? = when (this) {
    AppNavRoute.Inbox, AppNavRoute.Projects, AppNavRoute.Calendar, AppNavRoute.Today, AppNavRoute.Overview -> this
    else -> null
}

/** Not known yet counts too: the group is written on the first visit to Home. */
private fun HomeHintRecord.isFirstDay(): Boolean = group == null ||
    group == HomeHintGroup.New && groupDay == epochDayOf(kotlin.time.Clock.System.now().toEpochMilliseconds(), TimeZone.currentSystemDefault())

val homeFeatureModule = module {
    single<DeskAiWidgetApi> { DeskAiWidgetApiImpl(transport = get(), logger = get()) }
    single { DayTicks() }
    viewModelOf(::MainScreenViewModel)
    // Explicit, not viewModelOf: that one would ask Koin for the clock too.
    viewModel {
        TodayViewModel(
            get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(),
            get(), get(), get(), get(), get(), get(),
            fullScreenAsk = get(),
            dayTicks = get(),
        )
    }
    // v2 Inbox tab. Constructor-injected only (no runtime parameters), so viewModelOf resolves every
    // dependency (repository, use case, reminder scheduler, display prefs, navigator, analytics,
    // logger) from the aggregated appModule. Registered unconditionally: the entry is always present
    // in App.kt's
    // entryProvider (a route with no matching entry hard-crashes NavDisplay after a process death
    // that outlives an arm flip), and it simply never resolves in the control arm.
    // Explicit, not viewModelOf: the three trailing banner/activation collaborators are defaulted for
    // hand-built test VMs, and a nullable `datastore` must be passed, not left to constructor-DSL magic.
    viewModel {
        InboxViewModel(
            get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(),
            datastore = get(),
            notificationsBannerSession = get(),
            activationCoordinator = get(),
            telegramLink = get(),
            hintsRepository = get(),
            telegramPromoPrefs = get(),
            reminderCoordinator = get(),
            homeHints = get(),
            carryOver = get<CarryOverUseCase>().asSource(),
            captureQuestion = get(),
            exactAlarmAsk = get(),
            fullScreenAsk = get(),
            computeContext = Dispatchers.Default,
        )
    }
    // One per process: onboarding raises the question before Home exists, and the list, the desk and the capture dock
    // show the same one.
    single {
        val navigator = get<AppNavigator>()
        val limits = get<GetUserLimitsUseCase>()
        CaptureQuestionHolder(
            repository = get(),
            coordinator = get(),
            datastore = get(),
            supported = get<ChecklistReminderScheduler>().supportsSystemNotifications,
            limits = { limits().first() },
            session = get(),
            analytics = get(),
            logger = get(),
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
            // Home and My day both ask, each about its own capture: any change of tab ends the question. The first tab is
            // no change, the question of the onboarding is waiting for it.
            otherTab = snapshotFlow { (navigator.backStack.lastOrNull() as? AppNavRoute).tab() }
                .filterNotNull().distinctUntilChanged().drop(1).map { true },
            firstDay = get<HintsRepository>().homeHints.map { it.isFirstDay() },
            exactAlarm = { get<ExactAlarmAsk>().afterReminderSaved() },
            plan = MorningPlanOffer(
                summary = get(),
                repository = get(),
                datastore = get(),
                allowed = {
                    get<ChecklistReminderScheduler>().areNotificationsEnabled() &&
                        get<ExactAlarmAsk>().phase.value == ExactAlarmAsk.Phase.Idle
                },
            ),
        )
    } bind TaskReminderQuestion::class
    // One per process: a time is set on many screens, the person is asked once. App.kt creates it at start, while
    // "onboarding is not passed" still tells the first launch.
    single {
        val users = get<UserDataRepository>()
        ExactAlarmAsk(
            scheduler = get(),
            coordinator = get(),
            datastore = get(),
            logger = get(),
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
            firstLaunch = { !users.getUserData().isOnboardingPassed },
        )
    }
    // One per process: the full-screen switch is on the list, the Inbox, the Calendar and the desk. App.kt draws its sheet.
    single {
        FullScreenAsk(
            scheduler = get(),
            datastore = get(),
            logger = get(),
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
        )
    }
    // v2 Projects tab. Registered unconditionally for the same reason as InboxViewModel: the entry
    // is always present in App.kt's entryProvider, and it simply never resolves on the classic layout.
    viewModelOf(::ProjectsViewModel)
    // Home desk (FEATURE_SPEC §4–§8). The layout store reads the sync repository's pull-settled flag;
    // resolving DeskSyncRepository here also starts its auth listener (push / pull of the layout).
    // HomeViewHolder is bound in :composeApp, where the platform gate (isWidgetSupported) is visible.
    single {
        DeskRepository(
            deskDao = get(),
            transactionRunner = get(),
            pullSettled = get<DeskSyncRepository>().checklistPullSettled,
            logger = get(),
        )
    }
    // App-scoped: holds the sync event the desk must not miss while it is not composed (§5.4).
    single { DeskSyncEventRelay(sync = get(), scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)) }
    viewModel {
        val homeView = get<HomeViewHolder>()
        DeskViewModel(
            deskRepository = get(),
            checklistRepository = get(),
            completedItems = get(),
            deskPrefs = get(),
            homeView = homeView,
            reminderScheduler = get(),
            analytics = get(),
            logger = get(),
            templateCatalog = getOrNull<StarterTemplateCatalog>(),
            deps = DeskViewModelDeps(
                widgetPinner = get(),
                // The desk only renders where it is supported; the same gate decides launcher export.
                exportSupported = homeView.deskSupported,
                syncEvents = get(),
                widgetOfferGate = get(),
                exampleCreator = getOrNull<StarterChecklistCreator>(),
                canCreateChecklist = get<GetUserLimitsUseCase>().let { limits -> { limits().first().canCreateChecklist } },
                savedState = get(),
                landing = getOrNull<DeskOnboardingLanding>(),
                // The same ports the Inbox's item sheet gets, so the shared sheet is whole on the desk.
                itemSheet = DeskItemSheetDeps(
                    attachmentStorage = get(),
                    calendarEventLauncher = get(),
                    userLimits = get<GetUserLimitsUseCase>().invoke(),
                    exactAlarm = { get<ExactAlarmAsk>().afterReminderSaved() },
                    fullScreenAsk = get(),
                ),
                waitsForVisit = true,
                ai = get<LanguageRepository>().let { languages ->
                    DeskAiDeps(
                        api = get(),
                        drafts = get(),
                        wallet = DeskAiWalletImpl(users = get(), credits = get(), logger = get()),
                        language = { deskAiLanguage(languages) },
                        available = true,
                    )
                },
                hints = get(),
                captureQuestion = get(),
            ),
        )
    }
    // HomeHintJournal and HomeLaunchSession are bound in :composeApp, next to HomeViewHolder.
    viewModel {
        val navigator = get<AppNavigator>()
        HomeHintViewModel(
            journal = get(),
            session = get(),
            facts = StoredHomeHintFacts(lists = get(), desk = get(), pinner = get(), offer = get()),
            widgetOffer = get(),
            analytics = get(),
            logger = get(),
            nowMs = { kotlin.time.Clock.System.now().toEpochMilliseconds() },
            onHome = snapshotFlow { navigator.backStack.lastOrNull() is AppNavRoute.Inbox },
        )
    }
    viewModel { CalendarViewModel(get(), get(), get(), dayTicks = get()) }
    viewModel { (checklistId: Long, currentFolderId: String?) ->
        // Last get() = the app-wide CoroutineScope (core:common:impl) — confirmFolderDelete needs a
        // scope that outlives this entry, because it pops itself before the delete is persisted.
        ChecklistDetailViewModel(
            checklistId, currentFolderId, get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(),
            notificationsBannerSession = get(),
            activationCoordinator = get(),
            reminderCoordinator = get(),
            exactAlarmAsk = get(),
            fullScreenAsk = get(),
        )
    }
    // One per process: session flags of the notifications-off banner. App.kt drives its
    // foreground/background edges; the activation sheet suppresses the banner through it.
    single {
        com.antonchuraev.homesearchchecklist.feature.home.presentation.notifications.NotificationsBannerSession {
            kotlin.time.Clock.System.now().toEpochMilliseconds()
        }
    }
    viewModel { (fillId: Long) ->
        FillDetailViewModel(fillId, get(), get(), get(), get())
    }
    viewModel { (checklistId: Long) ->
        FillsListViewModel(checklistId, get(), get())
    }
    viewModel { (text: String, purpose: AddToChecklistPurpose) ->
        AddToChecklistPickerViewModel(
            initialText = text,
            purpose = purpose,
            checklistRepository = get(),
            appNavigator = get(),
            logger = get(),
        )
    }
}


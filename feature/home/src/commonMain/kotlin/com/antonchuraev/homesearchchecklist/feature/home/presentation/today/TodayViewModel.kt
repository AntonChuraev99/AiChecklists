package com.antonchuraev.homesearchchecklist.feature.home.presentation.today

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.attachment_premium_limit_reached_snackbar
import aichecklists.core.designsystem.generated.resources.inbox_checklist_name
import aichecklists.core.designsystem.generated.resources.inbox_reminder_time_in_past
import aichecklists.core.designsystem.generated.resources.inbox_task_add_failed
import aichecklists.core.designsystem.generated.resources.today_task_captured_action
import aichecklists.core.designsystem.generated.resources.today_task_captured_message
import androidx.lifecycle.viewModelScope
import com.antonchuraev.homesearchchecklist.core.common.api.AiEntryDestination
import com.antonchuraev.homesearchchecklist.core.common.api.AiEntrySource
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyzeInputKind
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AppViewModel
import com.antonchuraev.homesearchchecklist.core.common.api.Intent
import com.antonchuraev.homesearchchecklist.core.common.api.SideEffect
import com.antonchuraev.homesearchchecklist.core.common.api.currentTimeMillis
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavigator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.isReminderActive
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.weekdayForNewTask
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.SmartDateParser
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder.ReminderCoordinator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.countRemindersUnderFreeLimit
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.EnsureInboxUseCase
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiItemCreateAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.titleWithoutDate
import com.antonchuraev.homesearchchecklist.feature.home.presentation.exactalarm.ExactAlarmAsk
import com.antonchuraev.homesearchchecklist.feature.home.presentation.fullscreen.FullScreenAsk
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.CaptureQuestionHolder
import com.antonchuraev.homesearchchecklist.feature.home.presentation.withDefaultFills
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.UserLimits
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetUserLimitsUseCase
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.DraftDueController
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.DraftDueIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.DraftDueUiState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.ItemCreateReminderPreset
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.TaskDraft
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.dateInputMethod
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.dayScreenDraft
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.dueDateOffsetDays
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.observeDraftTextForSmartAdd
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.resolveDueOutcome
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.withImportantToggled
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.withPreset
import com.antonchuraev.homesearchchecklist.core.common.api.ActivationCoordinator
import com.antonchuraev.homesearchchecklist.core.common.api.ReminderTarget
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import aichecklists.core.designsystem.generated.resources.inbox_task_update_failed
import aichecklists.core.designsystem.generated.resources.my_day_marked_done
import aichecklists.core.designsystem.generated.resources.next_task_moved
import aichecklists.core.designsystem.generated.resources.undo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.CompletedItemsRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.computePresetReminderAt
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.defaultDayScreenPreset
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemCheckOutcome
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.DayTicks
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemCheckWriter
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.tickKey
import com.antonchuraev.homesearchchecklist.feature.home.presentation.nexttask.keepWithinToday
import com.antonchuraev.homesearchchecklist.feature.home.presentation.nexttask.oneHourLater
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.canAddReminder
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import aichecklists.core.designsystem.generated.resources.calendar_added_to
import aichecklists.core.designsystem.generated.resources.desk_msg_item_gone
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentStoragePort
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.calendar.CalendarEventLauncher
import com.antonchuraev.homesearchchecklist.core.common.api.NotificationPermissionSource
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.core.datastore.api.MorningSummaryRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ItemReminderWriter
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.CarryOverUseCase
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.captureTimeOn
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureTarget
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.DueOrigin
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.withCustomReminder
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.UnavailableAttachmentStorage
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.UnavailableCalendarLauncher
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemSheetAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemSheetController
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemSheetHostConfig
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemSheetProject
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemSheetRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemSheetUi
import kotlinx.coroutines.Job

private const val TAG = "TodayViewModel"

/**
 * Wire value of [AnalyticsParams.SOURCE] on `inbox_quick_added` for captures made from the Calendar
 * tab, alongside the Inbox pager's own "inbox" / "project".
 */
private const val SOURCE_CALENDAR = "calendar"

/**
 * Wire value of [AnalyticsParams.SOURCE] on `nav_create_fab_tapped` since the floating "+" was
 * replaced by the inline row under the pager.
 *
 * Deliberately the SAME literal `InboxViewModel` reports: both tabs lost the same FAB and gained the
 * same affordance, so one value keeps them summable. The two copies are a smell only if a third
 * surface appears — at that point the constant belongs in `core:common:api`, next to the event name.
 */
private const val SOURCE_INLINE_ROW = "inline_row"

/**
 * Paywall attribution for the locked banner behind the capture dock's Repeat control on this tab.
 *
 * Its own value rather than the Inbox tab's: the two docks are one component but two surfaces, and
 * the reason `paywall_opened` carries a source at all is to keep them separable in the funnel.
 */
private const val PAYWALL_SOURCE_DOCK_REPEAT = "calendar_capture_repeat_limit"

/** Paywall attribution for "Today" on an undated task when the free reminders are used up. */
private const val PAYWALL_SOURCE_UNDATED = "my_day_reminder_limit"

/** Paywall attribution for "Done for today" when the tasks to move need more free reminders. */
private const val PAYWALL_SOURCE_EVENING = "my_day_evening_reminder_limit"

/** Paywall attribution for "An hour later" on a task whose time has passed. */
private const val PAYWALL_SOURCE_LATER = "my_day_later_reminder_limit"

/** Paywall attribution for the locked repeat in the Calendar page's item sheet. */
private const val PAYWALL_SOURCE_SHEET = "calendar_item_reminder"

// Wire values of [AnalyticsParams.SOURCE] for the actions of the "My day" page.
private const val SOURCE_MY_DAY = "my_day"
private const val SOURCE_MY_DAY_CARD = "my_day_next_card"
private const val SOURCE_MY_DAY_UNDO = "my_day_undo"
private const val SOURCE_MY_DAY_LATER = "my_day_later"
private const val SOURCE_MY_DAY_UNDATED = "my_day_undated"

private const val MINUTE_MILLIS = 60_000L
private const val MY_DAY_STOP_MILLIS = 5_000L

/**
 * ViewModel for the Today screen.
 *
 * Observes all reminders (checklist-level + per-item) scheduled within today's
 * date window [startOfDayMs, endOfDayMs] and maps them to [TodayScreenState].
 *
 * Failure contract: [buildRemindersFlow] terminates the upstream on any repository
 * exception, so [catch] is mandatory — without it the exception cancels the
 * [defaultStateIn] sharing scope and the StateFlow is stuck on [TodayScreenState.Loading]
 * forever (infinite spinner, no log, no user-visible signal). The catch turns any
 * failure into a loud, logged, retryable [TodayScreenState.Error].
 *
 * Retry pattern: a [_retryTrigger] MutableStateFlow drives flatMapLatest on the inner
 * observe flow. Incrementing it cancels the current subscription and re-subscribes,
 * restarting from scratch without recreating the ViewModel.
 *
 * Sorting contract:
 *   1. Past-due reminders first (reminderAt before now), ascending by reminderAt.
 *   2. Future reminders for today (reminderAt from now on), ascending by reminderAt.
 *
 * The day, its date and "past due" follow the clock ([minutes]) while a screen is shown and catch up
 * when the user comes back to it: this ViewModel lives through the night, a morning notification opens it.
 */
class TodayViewModel(
    private val repository: ChecklistRepository,
    private val ensureInbox: EnsureInboxUseCase,
    private val appNavigator: AppNavigator,
    // Captures made here now carry a reminder by default (see [_draft]); persisting reminderAt
    // without arming the alarm would render a bell that never rings. Only feeds the collaborators
    // below — the ViewModel itself never talks to the platform scheduler.
    reminderScheduler: ChecklistReminderScheduler,
    private val analytics: AnalyticsTracker,
    private val logger: AppLogger,
    /**
     * Premium state, for the ONE gate the capture dock can reach: the recurring-reminder cap behind
     * the planner's Repeat control. Nothing else in the rail touches a paywall — a due date is free.
     *
     * Required, exactly like [InboxViewModel]'s: the two capture hosts run the SAME gate, and a
     * nullable-with-default here made an eighth parameter compile silently while Koin fed the gate a
     * null — i.e. a paying user shown the locked upgrade banner behind Repeat, forever, with nothing
     * to explain it. A missing binding must fail at graph construction, not at the user's finger.
     */
    private val getUserLimitsUseCase: GetUserLimitsUseCase,
    /**
     * Smart-Add. Required, not defaulted, for the reason above: this dock is the SAME dock the Inbox
     * tab mounts, and a host that silently resolved no parser would ship a capture field where
     * typing "tomorrow" quietly does nothing on one tab and works on the other.
     */
    private val smartDateParser: SmartDateParser,
    // First capture of a new user opens the once-per-install reminder sheet for that task. Defaulted
    // for hand-built test VMs; viewModelOf passes the app singleton.
    private val activationCoordinator: ActivationCoordinator = ActivationCoordinator.NoOp,
    // "N tasks done today" of the My day page. Null (hand-built test VMs) = a finished day reads as empty.
    private val completedItems: CompletedItemsRepository? = null,
    // The end of the day on "My day". Null (hand-built test VMs) = no evening card.
    private val carryOver: CarryOverUseCase? = null,
    morningSummary: MorningSummaryRepository? = null,
    datastore: AppDatastore? = null,
    // The shared item sheet over the Calendar page.
    attachmentStorage: AttachmentStoragePort? = null,
    calendarEventLauncher: CalendarEventLauncher? = null,
    // Shared write/arm sequence (feature:checklist:data). Defaulted from the two collaborators it is
    // built from so hand-built test VMs keep asserting on their fake scheduler.
    private val reminderCoordinator: ReminderCoordinator = ReminderCoordinator(repository, reminderScheduler),
    private val exactAlarmAsk: ExactAlarmAsk? = null,
    /** "When should I remind you?" about the task just captured: the question the Inbox and the desk show too. */
    val captureQuestion: CaptureQuestionHolder? = null,
    private val fullScreenAsk: FullScreenAsk? = null,
    // Shared with the week beside this page; the default is for hand-built test VMs.
    private val dayTicks: DayTicks = DayTicks(),
    /** "Now"; tests move it. */
    private val clock: () -> Long = { currentTimeMillis() },
) : AppViewModel<TodayScreenState, TodayIntent, TodaySideEffect>() {

    /**
     * The task being composed, seeded with THIS screen's default reminder chip.
     *
     * This screen draws the day's reminders, so a task captured here without one lands in the Inbox
     * and disappears from the very screen that produced it. The chip is pre-selected rather than the
     * time silently stamped: it is visible, and one tap removes it.
     */
    private val _draft = MutableStateFlow(dayScreenDraft())
    val draft: StateFlow<TaskDraft> = _draft

    /**
     * Latest premium snapshot, kept fresh so the repeat gate can be evaluated synchronously.
     *
     * Collected rather than read on demand for the same reason the Inbox tab keeps one: a suspend
     * read at gate time opens the sheet unlocked for a frame and then locks it under the user's
     * finger.
     */
    private val _userLimits = MutableStateFlow<UserLimits?>(null)

    /**
     * The capture dock's due rail — the SAME object the Inbox tab drives, so the two docks cannot
     * answer "when" differently.
     *
     * Declared after [_draft] because it captures it: Kotlin initialises properties in declaration
     * order, and a delegate built above would capture a null.
     */
    private val dueController = DraftDueController(
        scope = viewModelScope,
        logger = logger,
        tag = TAG,
        draft = _draft,
        limits = { _userLimits.value },
        countActiveReminders = { repository.countRemindersUnderFreeLimit() },
        onUpgradeClick = { appNavigator.navigateToPaywall(source = PAYWALL_SOURCE_DOCK_REPEAT) },
        // This screen has no snackbar of its own — every message it produces rides the capture side
        // effect, which is also what the dock's own confirmations use.
        onMessage = { resource ->
            viewModelScope.launch {
                emitSideEffect(
                    TodaySideEffect.ShowCaptureMessage(text = getString(resource), actionLabel = null)
                )
            }
        },
    )

    /** What the capture dock's due rail currently has open. Collected by `CalendarRoute`. */
    val due: StateFlow<DraftDueUiState> = dueController.state

    private val _sideEffect = MutableSharedFlow<TodaySideEffect>(extraBufferCapacity = 16)
    val sideEffect: Flow<TodaySideEffect> = _sideEffect.asSharedFlow()

    /**
     * Id of the checklist the last capture landed in, so the snackbar's "Open" can reach it.
     *
     * Held here rather than carried in the side effect because the side effect crosses a snackbar,
     * and the user may tap Open several seconds later — by which point a value captured in the UI
     * lambda would be from whichever capture happened to be the last one recomposed.
     */
    private var lastCapturedChecklistId: Long? = null

    /** Incrementing this cancels the current subscription and re-fetches via flatMapLatest. */
    private val _retryTrigger = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    override val screenState: StateFlow<TodayScreenState> = _retryTrigger
        .flatMapLatest { attempt ->
            // Emit Loading on retries only. screenState is a StateFlow, which conflates equal
            // values, and Error is a data object equal to itself: without a distinct value in
            // between, a retry that fails again re-emits Error == Error, nothing recomposes, and
            // the user sees a frozen screen after tapping Try Again. Gating on attempt > 0 keeps
            // the first subscription free of a spurious spinner — WhileSubscribed(5000) re-runs
            // this flow whenever the screen is re-entered, and that should show the cached state.
            buildRemindersFlow().onStart { if (attempt > 0) emit(TodayScreenState.Loading) }
        }
        .defaultStateIn(TodayScreenState.Loading)

    /**
     * The "My day" page of the v2 Calendar tab. Apart from [screenState], which the classic hosts read.
     * Both tick every minute while on screen and follow the local day across midnight.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val myDay: StateFlow<MyDayState> = _retryTrigger
        .flatMapLatest { buildMyDayFlow() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(MY_DAY_STOP_MILLIS), MyDayState.Loading)

    private val checkWriter = ItemCheckWriter(repository, reminderScheduler, analytics, logger)
    private val reminderWriter = ItemReminderWriter(reminderCoordinator, analytics)

    private val minutes: Flow<Long> = flow {
        while (true) {
            val now = clock()
            emit(now)
            delay(MINUTE_MILLIS - now % MINUTE_MILLIS)
        }
    }

    private val eveningController = EveningController(
        scope = viewModelScope,
        repository = repository,
        deps = EveningDeps(carryOver, completedItems, morningSummary, datastore),
        dropper = TaskDropper(repository, reminderScheduler, logger),
        logger = logger,
        minutes = minutes,
        now = clock,
        canAddReminder = { _userLimits.value.canAddReminder(it) },
        onReminderLimit = { appNavigator.navigateToPaywall(source = PAYWALL_SOURCE_EVENING) },
    )

    /** The end of the day: the card on "My day", "Move what's left" and "Good night". */
    val evening: StateFlow<EveningState> = eveningController.state

    private val tomorrowQuestion = TomorrowQuestion(viewModelScope, datastore, analytics, logger)

    /** The row on the card of a finished day. */
    val tomorrow: StateFlow<TomorrowRow?> =
        tomorrowQuestion.row(myDay, evening, busy = captureQuestion?.state?.map { it.busy } ?: flowOf(false))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(MY_DAY_STOP_MILLIS), null)

    // ─── Capture target and day ──────────────────────────────────────────────

    /** Lists a capture can go to, the Inbox first. Empty until the Inbox exists: the chip then names it anyway. */
    val captureTargets: StateFlow<List<CaptureTarget>> =
        combine(repository.observeInbox(), repository.projects) { inbox, projects ->
            (listOfNotNull(inbox) + projects).map { CaptureTarget(it.id, it.name, it.isInbox, it.colorIndex, it.emoji) }
        }.catch { e ->
            logger.error(TAG, "capture targets failed to load: ${e.message}", e)
            emit(emptyList())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(MY_DAY_STOP_MILLIS), emptyList())

    private val _captureTargetId = MutableStateFlow<Long?>(null)

    /** The project picked in the dock; null = the system Inbox. Kept while the dock is open. */
    val captureTargetId: StateFlow<Long?> = _captureTargetId

    /** The day of the Calendar page a capture is for; null = this screen's own default. */
    private var captureDay: LocalDate? = null

    // ─── Item sheet ──────────────────────────────────────────────────────────

    private val sheetTarget = MutableStateFlow<SheetTarget?>(null)
    private val sheetItem = MutableStateFlow<ChecklistFillItem?>(null)
    private var sheetJob: Job? = null

    private val sheet = ItemSheetController(
        scope = viewModelScope,
        repository = repository,
        reminderScheduler = reminderScheduler,
        analytics = analytics,
        logger = logger,
        attachmentStorage = attachmentStorage ?: UnavailableAttachmentStorage,
        calendarEventLauncher = calendarEventLauncher ?: UnavailableCalendarLauncher,
        config = ItemSheetHostConfig(
            tag = TAG,
            analyticsSource = SOURCE_CALENDAR,
            permissionSource = NotificationPermissionSource.ITEM_REMINDER,
            deletedEvent = null,
        ),
        userLimits = { _userLimits.value },
        rows = { itemId ->
            val target = sheetTarget.value
            sheetItem.value?.takeIf { target != null && it.id == itemId }?.let { ItemSheetRow(target!!.checklistId, target.fillId, it) }
        },
        onMessage = { text -> viewModelScope.launch { showMessage(text) } },
        onAttachmentLimit = { limit ->
            viewModelScope.launch {
                val text = getPluralString(Res.plurals.attachment_premium_limit_reached_snackbar, limit, limit)
                emitSideEffect(TodaySideEffect.ShowCaptureMessage(text, actionLabel = null))
            }
        },
        onOpenAttachment = { path, mimeType -> emitSideEffect(TodaySideEffect.OpenAttachment(path, mimeType)) },
        onUpgradeClick = { appNavigator.navigateToPaywall(source = PAYWALL_SOURCE_SHEET) },
        exactAlarm = { exactAlarmAsk?.afterReminderSaved() },
        fullScreenAsk = fullScreenAsk,
    )

    /** The task of the Calendar page the shared sheet is open over; null = shut, or the row is not read yet. */
    internal val itemSheet: StateFlow<ItemSheetUi?> =
        combine(sheetTarget, sheetItem, sheet.state, _userLimits) { target, item, state, limits ->
            if (target != null && item != null && state.taskId == item.id) state.toUi(item, limits) else null
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(MY_DAY_STOP_MILLIS), null)

    /** The list that task lives in; null until it is read. */
    @OptIn(ExperimentalCoroutinesApi::class)
    internal val itemSheetProject: StateFlow<ItemSheetProject?> = sheetTarget
        .map { it?.checklistId }
        .distinctUntilChanged()
        .flatMapLatest { id ->
            if (id == null) {
                flowOf(null)
            } else {
                repository.observeChecklistById(id)
                    .map { list -> list?.let { ItemSheetProject(it.id, it.name, it.isInbox, it.colorIndex, it.emoji) } }
                    .onStart { emit(null) }
                    .catch { e ->
                        logger.error(TAG, "the sheet's list $id failed to load: ${e.message}", e)
                        emit(null)
                    }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(MY_DAY_STOP_MILLIS), null)

    private data class SheetTarget(val checklistId: Long, val fillId: Long, val itemId: String)

    init {
        observePremium()
        captureQuestion?.let { holder -> viewModelScope.launch { holder.tabChanges.collect { tomorrowQuestion.onLeft() } } }
        // Declared after [_draft] and read by nothing above it — see the property's own note on
        // initialisation order. Both capture hosts call the SAME helper; see its KDoc.
        viewModelScope.observeDraftTextForSmartAdd(_draft, smartDateParser)
    }

    /**
     * Keeps [_userLimits] fresh for the one quota-gated control the capture dock offers.
     *
     * A read failure is LOGGED and leaves the flag at its last value rather than silently pinning the
     * user to "free": a wrongly locked Repeat sheet is an upsell shown to someone who already paid,
     * and with no line in the log there is nothing to explain it afterwards.
     */
    private fun observePremium() {
        viewModelScope.launch {
            getUserLimitsUseCase()
                .catch { e -> logger.error(TAG, "user limits stream failed: ${e.message}", e) }
                .collect { limits -> _userLimits.value = limits }
        }
    }

    override fun onIntent(intent: TodayIntent) {
        when (intent) {
            // The standard checklist page — the one Projects and the Calendar page open — for BOTH
            // reminder kinds. Item reminders live in the DEFAULT fill (observeRemindersInRange reads
            // only default fills), and ChecklistDetail is that fill, so nothing is lost; FillDetail
            // is the history view of a single session and read as a foreign screen here.
            is TodayIntent.OnReminderClick -> appNavigator.navigateToChecklistDetail(
                checklistId = intent.checklistId,
                focusItemId = intent.focusItemId,
            )
            TodayIntent.OnRefresh -> _retryTrigger.update { it + 1 }
            is TodayIntent.OnQuickAddTextChanged -> {
                if (intent.text.isNotBlank()) captureQuestion?.onTyping()
                _draft.value = _draft.value.copy(text = intent.text)
            }
            TodayIntent.OnQuickAddSubmit -> captureTask()

            // Analytics ONLY — raising the dock is the host's job (see CalendarRoute). Same EVENT
            // name the shell's "+" FAB used, because it counts "the user reached for the manual
            // create affordance"; renaming it when that affordance changed shape would split one
            // series into two that cannot be summed. Only SOURCE moves, "fab" → "inline_row".
            TodayIntent.OnAddTaskRowClick -> analytics.event(
                AnalyticsEvents.Nav.CREATE_FAB_TAPPED,
                mapOf(AnalyticsParams.SOURCE to SOURCE_INLINE_ROW),
            )

            is TodayIntent.OnCreateChipAction -> applyCreateChip(intent.action)
            is TodayIntent.OnDue -> dueController.onIntent(intent.due)

            // Report first, navigate second — the tap is the fact being measured, and it must be
            // true in the data even if the destination never opens.
            is TodayIntent.OnAiSourceTapped -> {
                analytics.event(
                    AnalyticsEvents.AiEntry.TAPPED,
                    mapOf(
                        AnalyticsParams.DESTINATION to AiEntryDestination.ANALYZE.wire,
                        AnalyticsParams.SOURCE to AiEntrySource.CAPTURE_DOCK_CALENDAR.wire,
                        AnalyticsParams.INPUT_TYPE to intent.kind.wire,
                    ),
                )
                appNavigator.navigateToAnalyzeWithInput(
                    intent.kind,
                    AiEntrySource.CAPTURE_DOCK_CALENDAR,
                )
            }
            is TodayIntent.OnTaskDone -> markDone(intent.task, if (intent.fromNextCard) SOURCE_MY_DAY_CARD else SOURCE_MY_DAY)
            is TodayIntent.OnUndoDone -> undoDone(intent.task)
            is TodayIntent.OnCalendarTick ->
                if (intent.done) markDone(intent.task, SOURCE_CALENDAR) else undoDone(intent.task, SOURCE_CALENDAR)
            is TodayIntent.OnOpenTask -> openSheet(SheetTarget(intent.checklistId, intent.fillId, intent.itemId))
            is TodayIntent.OnItemSheet -> sheet.onAction(intent.action)
            is TodayIntent.OnItemSheetTick -> tickFromSheet(intent.done)
            is TodayIntent.OnItemSheetAlarm -> sheet.setAlarmEnabled(intent.enabled)
            TodayIntent.OnItemSheetOpenList -> {
                val target = sheetTarget.value
                sheet.close()
                if (target == null) logger.warning(TAG, "open list: no sheet is open")
                else appNavigator.navigateToChecklistDetail(target.checklistId, focusItemId = target.itemId)
            }
            TodayIntent.OnTomorrowShown -> (myDay.value as? MyDayState.Content)?.let { tomorrowQuestion.onShown(it.nowMillis) }
            // The host raises the dock; the page has named the day. "Add more" answers no question.
            TodayIntent.OnTomorrowTap -> if (tomorrow.value == TomorrowRow.Ask) {
                onIntent(TodayIntent.OnTomorrowShown)
                tomorrowQuestion.onAnswered()
            }
            is TodayIntent.OnEvening -> eveningController.onIntent(intent.evening)
            is TodayIntent.OnCaptureDayChanged -> changeCaptureDay(intent.epochDay?.let(LocalDate::fromEpochDays))
            is TodayIntent.OnCaptureTargetSelected -> _captureTargetId.value = intent.checklistId
            TodayIntent.OnCaptureDockClosed -> _captureTargetId.value = null
            is TodayIntent.OnDraftHandedToChat -> if (_draft.value.text.trim() == intent.text) {
                _draft.value = freshDraft()
                dueController.reset()
            }
            is TodayIntent.OnTaskLater -> moveOneHourLater(intent.task)
            is TodayIntent.OnUndatedToday -> dateForToday(intent.task)
            TodayIntent.OnOpenCapturedChecklist -> {
                val id = lastCapturedChecklistId
                if (id == null) {
                    logger.warning(TAG, "open-captured skipped: no capture recorded")
                } else {
                    appNavigator.navigateToChecklistDetail(id)
                }
            }
        }
    }

    /**
     * Applies a capture-dock chip to the draft.
     *
     * Since the due rail shipped, the only chip the dock still routes through here is Important —
     * the date offers go through `DraftDueIntent`, and "Pick time" / "Repeat" are rows of the
     * planner panel, whose sheets this tab now hosts itself. The other branches are kept, with a
     * log, never a silent `else`, because [GistiItemCreateAction] is shared with the detail screen
     * and an action arriving here unhandled must not vanish quietly.
     */
    private fun applyCreateChip(action: GistiItemCreateAction) {
        when (action) {
            GistiItemCreateAction.REMIND_1H ->
                _draft.value = _draft.value.withPreset(ItemCreateReminderPreset.ONE_HOUR)
            GistiItemCreateAction.REMIND_TOMORROW_MORNING ->
                _draft.value = _draft.value.withPreset(ItemCreateReminderPreset.TOMORROW_MORNING)
            GistiItemCreateAction.REMIND_TONIGHT ->
                _draft.value = _draft.value.withPreset(ItemCreateReminderPreset.TONIGHT)
            GistiItemCreateAction.IMPORTANT ->
                _draft.value = _draft.value.withImportantToggled()
            GistiItemCreateAction.REMIND_PICK, GistiItemCreateAction.REPEAT ->
                logger.warning(TAG, "capture chip $action has no host on the Today tab")
        }
    }

    /**
     * Captures a task into the system Inbox from the Today screen.
     *
     * ## Why the Inbox, and why it now carries a reminder
     * This screen renders REMINDERS inside today's window, so a task without one cannot appear in it.
     * The capture therefore lands in the Inbox — the one list that is always there — and the draft
     * arrives with the day's reminder chip already selected, which is what puts the task back on the
     * screen that created it.
     *
     * The chip is the whole point of the distinction: an earlier version of this screen refused to
     * attach a reminder because scheduling a notification nobody asked for is a heavy side effect for
     * a quick capture. A pre-selected, visible, one-tap-removable chip is not that — the user sees the
     * alarm before it exists and can decline it. Nothing is scheduled behind their back either way.
     *
     * Mirrors `InboxViewModel.addTask`'s write shape (template item first so the fill row carries its
     * stable id from birth); it cannot call it directly because that one targets the pager's visible
     * page, which does not exist here.
     */
    private fun captureTask() {
        val draft = _draft.value
        val text = draft.text.trim()
        if (text.isEmpty()) {
            // Defensive: the Add affordance is disabled on blank input. Logged rather than a bare
            // return — an invisible drop reads as a freeze.
            logger.warning(TAG, "today quick-add skipped: blank text")
            return
        }

        // Resolved ONCE, here, and then both written and reported from the same value. Resolved at
        // SEND rather than at the tap, because a dock left open across 18:00 would otherwise file a
        // "Tonight" that has already passed.
        val timeZone = TimeZone.currentSystemDefault()
        val now = Clock.System.now()
        val dueOutcome = draft.resolveDueOutcome(now, timeZone)
        // Same contract as the Inbox tab: keep the capture, but never drop the date silently.
        if (dueOutcome.pickedTimeExpired) {
            logger.warning(TAG, "picked due time expired before send — task created without a date")
            viewModelScope.launch {
                emitSideEffect(
                    TodaySideEffect.ShowCaptureMessage(
                        text = getString(Res.string.inbox_reminder_time_in_past),
                        actionLabel = null,
                    ),
                )
            }
        }

        val title = if (dueOutcome.dueAtMillis == null) text else draft.titleWithoutDate(smartDateParser, now, timeZone)
        val pickedTarget = _captureTargetId.value
        viewModelScope.launch {
            runCatching {
                // The Inbox row may legitimately not exist yet: a user can reach the Calendar tab
                // before ever opening the Inbox tab, and EnsureInboxUseCase is invoked from there.
                val inboxId = pickedTarget
                    ?: ensureInbox(getString(Res.string.inbox_checklist_name))
                    ?: error("Inbox unavailable")
                val checklist = repository.getChecklistById(inboxId)
                    ?: error("Checklist $inboxId not found")
                val fill = repository.getDefaultFillByChecklistId(inboxId).first()
                    ?: error("No default fill for checklist $inboxId")

                val priority = if (draft.important) 1 else 0
                // Priority on BOTH halves of the pair — the template feeds the edit screen, the fill
                // feeds every list (rule `checklist-domain`).
                val weekday = checklist.weekdayForNewTask()
                val templateItem = ChecklistItem(text = title, weekday = weekday, priority = priority)
                val fillItem = ChecklistFillItem(
                    text = title,
                    checked = false,
                    note = null,
                    weekday = weekday,
                    priority = priority,
                    templateItemId = templateItem.id,
                ).let { item ->
                    val rule = dueOutcome.repeatRule
                    val minutes = dueOutcome.repeatTimeOfDayMinutes
                    val firstAt = dueOutcome.repeatFirstTriggerAt
                    if (rule != null && minutes != null && firstAt != null) {
                        item.withRepeatRule(rule, minutes, firstAt)
                    } else {
                        item
                    }
                }.let { item -> dueOutcome.reminderAt?.let(item::withReminderAt) ?: item }
                repository.updateFill(fill.copy(items = fill.items + fillItem))
                repository.updateChecklistTemplate(checklist.copy(items = checklist.items + templateItem))
                // Both kinds, because the dock's planner can now stage either. Persisting without
                // arming the alarm is a bell that never rings.
                reminderCoordinator.armItem(
                    checklistId = inboxId,
                    fillId = fill.id,
                    itemId = fillItem.id,
                    reminderAt = dueOutcome.reminderAt,
                    repeatAt = dueOutcome.repeatFirstTriggerAt,
                )
                // Same rule as the Inbox quick-add: without the question, a task with no time may open the sheet.
                val task = ReminderTarget.Item(inboxId, fill.id, fillItem.id, title)
                if (captureQuestion == null && dueOutcome.dueAtMillis == null) activationCoordinator.onUserTaskCreated(task)
                checklist to task
            }.onSuccess { (checklist, task) ->
                // Reset to a FRESH day draft, not an empty one: the next capture on this screen wants
                // the same default chip, recomputed against the clock as it stands now.
                _draft.value = freshDraft()
                // ...and the rail with it: the dock stays open for the next capture, so a planner
                // left expanded would sit over a fresh draft with the AI source row still hidden.
                dueController.reset()
                lastCapturedChecklistId = checklist.id
                captureQuestion?.onTaskSaved(task, dueOutcome.dueAtMillis, repeats = dueOutcome.repeatFirstTriggerAt != null)
                // Same event and param shape as `InboxViewModel.addTask`, with this tab's own SOURCE
                // value: the create-FAB funnel counts `inbox_quick_added`, so a capture made here and
                // not emitted is a capture the funnel never sees. A third wire value rather than
                // reusing "inbox" — the task does land in the Inbox, but WHERE the user captured it
                // is the thing the two v2 capture surfaces have to stay separable on.
                analytics.event(
                    AnalyticsEvents.Inbox.QUICK_ADDED,
                    buildMap {
                        put(AnalyticsParams.SOURCE, SOURCE_CALENDAR)
                        // Read off the value that was WRITTEN. Recomputing it here could disagree
                        // with the write across a minute boundary and report a date the task does
                        // not carry.
                        val dueAt = dueOutcome.dueAtMillis
                        put(AnalyticsParams.HAS_DUE_DATE, (dueAt != null).toString())
                        put(AnalyticsParams.DATE_INPUT_METHOD, draft.dateInputMethod(dueAt).wire)
                        // ABSENT rather than a sentinel when there is no date — see the param's KDoc.
                        dueAt?.let {
                            put(
                                AnalyticsParams.DUE_DATE_OFFSET_DAYS,
                                dueDateOffsetDays(it, now.toEpochMilliseconds(), timeZone).toString(),
                            )
                        }
                    },
                )
                // Its confirmation names the time and offers "Change": one message about one task.
                if (captureQuestion?.state?.value?.saved?.task == task) return@onSuccess
                emitSideEffect(
                    TodaySideEffect.ShowCaptureMessage(
                        text = if (checklist.isInbox || pickedTarget == null) {
                            getString(Res.string.today_task_captured_message)
                        } else {
                            getString(Res.string.calendar_added_to, checklist.name)
                        },
                        actionLabel = getString(Res.string.today_task_captured_action),
                    )
                )
            }.onFailure { e ->
                if (e is CancellationException) throw e
                logger.error(TAG, "today quick-add failed: ${e.message}", e)
                emitSideEffect(
                    TodaySideEffect.ShowCaptureMessage(
                        text = getString(Res.string.inbox_task_add_failed),
                        actionLabel = null,
                    )
                )
            }
        }
    }

    /**
     * Hands [effect] to the screen, WAITING for a collector instead of dropping it.
     *
     * `tryEmit` on a replay-0 [MutableSharedFlow] returns **true** and silently discards the value
     * whenever `subscriptionCount == 0` — no exception, no log, nothing to grep. That made it the
     * only link in the capture chain that can fail without leaving a trace, and the message it
     * carries is the ONLY feedback a capture has: the task goes to the Inbox and cannot appear on
     * this screen (it has no reminder), so a dropped message reads as "my tap did nothing".
     *
     * The single subscriber is a `LaunchedEffect` inside `CalendarRoute`. It is registered
     * asynchronously (a LaunchedEffect coroutine is dispatched, it does not run inline with
     * composition) and torn down whenever that route leaves composition — a tab switch, a pushed
     * detail screen, a window-size-class change in the v2 shell all do it. "Somebody is listening"
     * is therefore not a guarantee this ViewModel can make, and it must not silently assume it.
     * Same fix, same reason, as `InboxViewModel.emitMessage`.
     *
     * `internal` rather than private for the regression test — the drop is invisible from outside,
     * so the guarantee has to be asserted on this function directly.
     */
    internal suspend fun emitSideEffect(effect: TodaySideEffect) {
        _sideEffect.subscriptionCount.first { it > 0 }
        _sideEffect.emit(effect)
    }

    // ─── Flow assembly ────────────────────────────────────────────────────────

    /**
     * Builds today's reminders flow.
     *
     * Called once per [_retryTrigger] emission. [catch] translates repository
     * exceptions into a logged [TodayScreenState.Error] — never a silent stall.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun buildRemindersFlow(): Flow<TodayScreenState> {
        val day = minutes.map { computeTodayRange(it) }.distinctUntilChanged().flatMapLatest { range ->
            repository.observeRemindersInRange(range.first, range.second)
                .map<List<TodayReminderInfo>, List<TodayReminderInfo>?> { it }
                // Here, before combine hands the exception over to its own coroutine: Crashlytics gets the original.
                .catch { e ->
                    logRangeFailure(e)
                    emit(null)
                }
                .map { infos -> range to infos }
        }
        return combine(minutes, day) { now, (range, infos) ->
            when {
                infos == null -> TodayScreenState.Error
                now in range.first..range.second -> mapToState(infos, now)
                // At midnight the minute may come before the new day's rows: yesterday's are not today's overdue.
                else -> null
            }
        }
            .filterNotNull()
            .catch { e ->
                logRangeFailure(e)
                emit(TodayScreenState.Error)
            }
    }

    private fun logRangeFailure(e: Throwable) = logger.error(TAG, "today_range_fetch_failed", e)

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun buildMyDayFlow(): Flow<MyDayState> {
        val day = minutes.map { computeTodayRange(it) }.distinctUntilChanged().flatMapLatest(::observeDay)
        return combine(minutes, day) { now, content -> content.copy(nowMillis = now) as MyDayState }
            .catch { e ->
                logger.error(TAG, "my day stream failed: ${e.message}", e)
                emit(MyDayState.Failed)
            }
    }

    /**
     * One local day, with every task still open from the days before it ([CarryOverUseCase.observeOverdue]).
     * The morning notification counts only the last few of those days, so its number can be smaller than
     * what stands here. Tomorrow and the undated tasks are read only once nothing of it all is left.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeDay(range: Pair<Long, Long>): Flow<MyDayState.Content> {
        val stored = combine(
            carryOver?.observeOverdue(Instant.fromEpochMilliseconds(range.first)) ?: flowOf(emptyList()),
            repository.observeRemindersInRange(range.first, range.second),
        ) { overdue, ofToday -> (overdue + ofToday).map { it.toMyDayTask() } }.onEach { tasks ->
            storedOpen = tasks.mapTo(HashSet()) { it.tickKey }
            dayTicks.ticks.onStored()
        }
        val shown = dayTicks.readBy(stored, isStoredOnMyDay).onCompletion { storedOpen = null }
            .combine(dayTicks.changes) { tasks, _ -> tasks.withTicks() }
            .distinctUntilChanged()
        return shown.flatMapLatest { today ->
            if (today.isNotEmpty()) {
                flowOf(MyDayState.Content(nowMillis = range.first, today = today))
            } else {
                val (tomorrowStart, tomorrowEnd) = computeTodayRange(range.second + 1)
                combine(
                    observeDoneCount(range.first),
                    repository.observeRemindersInRange(tomorrowStart, tomorrowEnd),
                    observeUndated(),
                ) { done, tomorrow, undated ->
                    MyDayState.Content(
                        nowMillis = range.first,
                        today = emptyList(),
                        doneToday = done,
                        tomorrow = tomorrow.map { it.toMyDayTask() }.sortedBy { it.dueAt },
                        undated = undated,
                    )
                }
            }
        }
    }

    // ─── Ticks the database has not shown yet ────────────────────────────────

    /** The open tasks of My day as last read; null = the page is not being read. */
    private var storedOpen: Set<String>? = null

    /** The done ones, read only on an empty day. */
    private var storedDone: Set<String>? = null

    /** Rows a tick took off the page, for the undo. */
    private val tickedRows = HashMap<String, List<MyDayTask>>()
    private val autoDeleted = HashSet<String>()

    private val MyDayTask.tickKey: String get() = tickKey(fillId, itemId)

    private val isStoredOnMyDay: (String, Boolean) -> Boolean = { key, checked ->
        val open = storedOpen
        when {
            open == null -> true
            checked -> key !in open && (storedDone?.contains(key) != false || key in autoDeleted)
            else -> key in open || key !in tickedRows
        }
    }

    private fun List<MyDayTask>.withTicks(): List<MyDayTask> {
        val ticks = dayTicks.ticks
        if (ticks.keys.isEmpty()) return this
        val rows = groupBy { it.tickKey }
        val (ticked, unticked) = ticks.keys.partition { ticks.shownAs(it) == true }
        ticked.forEach { key -> rows[key]?.let { tickedRows[key] = it } }
        return filterNot { it.tickKey in ticked } + unticked.filterNot { it in rows }.flatMap { tickedRows[it].orEmpty() }
    }

    private fun observeDoneCount(sinceMillis: Long): Flow<Int> {
        val done = completedItems?.observeItemsCompletedSince(sinceMillis) ?: return flowOf(0)
        return done.map { items -> items.mapTo(HashSet()) { tickKey(it.fillId, it.item.id) } }
            .onEach {
                storedDone = it
                dayTicks.ticks.onStored()
            }
            .onCompletion { storedDone = null }
            .combine(dayTicks.changes) { stored, _ ->
                val ticks = dayTicks.ticks
                stored.count { ticks.shownAs(it) != false } +
                    ticks.keys.count { ticks.shownAs(it) == true && it !in stored && it !in autoDeleted }
            }
            .distinctUntilChanged()
    }

    private fun observeUndated(): Flow<List<UndatedTask>> =
        combine(repository.observeInbox(), repository.projects) { inbox, projects ->
            listOfNotNull(inbox) + projects
        }.withDefaultFills(repository).map { (lists, fills) -> undatedTasks(lists.map { it to fills[it.id] }) }

    // ─── Capture day ─────────────────────────────────────────────────────────

    /** The day under the open dock changed. The typed text stays, the date becomes that day's. */
    private fun changeCaptureDay(day: LocalDate?) {
        if (day == captureDay) return
        captureDay = day
        val draft = _draft.value
        _draft.value = freshDraft().copy(text = draft.text, important = draft.important, attachments = draft.attachments)
    }

    private fun freshDraft(): TaskDraft =
        captureDay?.let {
            TaskDraft().withCustomReminder(captureTimeOn(it, TimeZone.currentSystemDefault())).copy(dueOrigin = DueOrigin.SuggestedDay)
        } ?: dayScreenDraft()

    // ─── Item sheet ──────────────────────────────────────────────────────────

    /** The row is observed while the sheet is open: a change made elsewhere shows, a deletion closes it. */
    private fun openSheet(target: SheetTarget) {
        sheetJob?.cancel()
        sheetItem.value = null
        sheetTarget.value = target
        sheet.open(target.itemId)
        sheetJob = viewModelScope.launch {
            launch {
                sheet.state.first { it.taskId != target.itemId }
                this@launch.coroutineContext[Job]?.parent?.cancel()
            }
            repository.getFillsByChecklistId(target.checklistId)
                .map { fills -> fills.firstOrNull { it.id == target.fillId }?.items?.firstOrNull { it.id == target.itemId } }
                .catch { e ->
                    logger.error(TAG, "sheet row ${target.itemId} failed to load: ${e.message}", e)
                    sheet.close()
                    viewModelScope.launch { showMessage(Res.string.inbox_task_update_failed) }
                }
                .collect { item ->
                    if (item != null) {
                        sheetItem.value = item
                    } else if (!sheet.isRemoving(target.itemId)) {
                        logger.warning(TAG, "item ${target.itemId} is gone under the open sheet")
                        viewModelScope.launch { showMessage(Res.string.desk_msg_item_gone) }
                        sheet.close()
                    }
                }
        }
    }

    /** The page's own tick, with its message and undo. */
    private fun tickFromSheet(done: Boolean) {
        val target = sheetTarget.value
        val item = sheetItem.value
        if (target == null || item == null || item.id != target.itemId) {
            logger.warning(TAG, "sheet tick: no task is open")
            viewModelScope.launch { showMessage(Res.string.inbox_task_update_failed) }
            return
        }
        sheet.close()
        val task = MyDayTask(
            id = item.id,
            checklistId = target.checklistId,
            fillId = target.fillId,
            itemId = item.id,
            title = item.text,
            checklistName = "",
            isInbox = false,
            dueAt = item.reminderAt ?: item.repeatNextAt ?: 0L,
            isRecurring = item.repeatRule != null,
        )
        if (done) markDone(task, SOURCE_CALENDAR) else undoDone(task, SOURCE_CALENDAR)
    }

    // ─── My day actions ───────────────────────────────────────────────────────

    /** The Inbox's own tick write. The row leaves the page at once, so the message carries the way back. */
    private fun markDone(task: MyDayTask, source: String) = tick("mark done", task, done = true, source) { outcome ->
        when (outcome) {
            ItemCheckOutcome.Written -> emitSideEffect(
                TodaySideEffect.ShowUndoDone(
                    text = getString(Res.string.my_day_marked_done),
                    actionLabel = getString(Res.string.undo),
                    task = task,
                ),
            )
            // Deleted by the list's own setting: there is no row to bring back.
            ItemCheckOutcome.AutoDeleted -> showMessage(Res.string.my_day_marked_done)
            // The second half of a double tap; the first one has already answered.
            ItemCheckOutcome.Unchanged -> logger.debug(TAG, "mark done: item ${task.itemId} already done")
        }
    }

    private fun undoDone(task: MyDayTask, source: String = SOURCE_MY_DAY_UNDO) {
        // Only the undo brings a row back to My day; a task unticked on the calendar may be of any day.
        if (source != SOURCE_MY_DAY_UNDO) tickedRows.remove(task.tickKey)
        tick("undo done", task, done = false, source) {}
    }

    private fun tick(what: String, task: MyDayTask, done: Boolean, source: String, onWritten: suspend (ItemCheckOutcome) -> Unit) {
        val itemId = task.itemId ?: return onMyDayTask(what, null) {}
        val key = task.tickKey
        if (dayTicks.ticks.isWriting(key, done)) {
            logger.debug(TAG, "$what: item $itemId is being written")
            return
        }
        val now = clock()
        dayTicks.dueAt[key] = task.dueAt
        dayTicks.ticks.set(
            scope = viewModelScope,
            key = key,
            checked = done,
            atMillis = now,
            onFailure = { e ->
                logger.error(TAG, "$what failed: ${e.message}", e)
                showMessage(Res.string.inbox_task_update_failed)
            },
            onWritten = onWritten,
        ) {
            checkWriter.setChecked(
                checklistId = task.checklistId,
                fillId = task.fillId,
                itemId = itemId,
                checked = done,
                source = source,
                atMillis = now,
            ).also { if (it == ItemCheckOutcome.AutoDeleted) autoDeleted += key }
        }
    }

    private fun moveOneHourLater(task: MyDayTask) = onMyDayTask("move later", task.itemId) { itemId ->
        val (fill, item) = loadDefaultItem(task.checklistId, itemId)
        if (item.reminderAt != task.dueAt || item.repeatRule != null) {
            // A second tap on a card that has already moved must not move the task twice.
            logger.debug(TAG, "move later: item $itemId is no longer at ${task.dueAt}")
            return@onMyDayTask
        }
        val now = clock()
        // A reminder that still rings has its place; a passed one needs a new one.
        if (!item.isReminderActive(now) && !_userLimits.value.canAddReminder(repository.countRemindersUnderFreeLimit())) {
            appNavigator.navigateToPaywall(source = PAYWALL_SOURCE_LATER)
            return@onMyDayTask
        }
        val movedTo = oneHourLater(task.dueAt, now)
        reminderWriter.write(task.checklistId, fill, item, movedTo, source = SOURCE_MY_DAY_LATER)
        exactAlarmAsk?.afterReminderSaved()
        fullScreenAsk?.afterReminderSaved(item.reminderFullScreen)
        showMovedTo(movedTo)
    }

    /** Gives an undated task the reminder a capture made on this screen would get. */
    private fun dateForToday(task: UndatedTask) = onMyDayTask("date for today", task.itemId) { itemId ->
        if (!_userLimits.value.canAddReminder(repository.countRemindersUnderFreeLimit())) {
            appNavigator.navigateToPaywall(source = PAYWALL_SOURCE_UNDATED)
            return@onMyDayTask
        }
        val (fill, item) = loadDefaultItem(task.checklistId, itemId)
        // The button says "Today", so the time never slides into tomorrow.
        val at = keepWithinToday(computePresetReminderAt(defaultDayScreenPreset()), clock())
        reminderWriter.write(task.checklistId, fill, item, at, source = SOURCE_MY_DAY_UNDATED)
        exactAlarmAsk?.afterReminderSaved()
        fullScreenAsk?.afterReminderSaved(item.reminderFullScreen)
        showMovedTo(at)
    }

    /** Runs one page action; a failure is logged and told, never swallowed. */
    private fun onMyDayTask(what: String, itemId: String?, block: suspend (String) -> Unit) {
        viewModelScope.launch {
            try {
                block(itemId ?: error("a list-level reminder is not a task"))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG, "$what failed: ${e.message}", e)
                showMessage(Res.string.inbox_task_update_failed)
            }
        }
    }

    private suspend fun loadDefaultItem(checklistId: Long, itemId: String): Pair<ChecklistFill, ChecklistFillItem> {
        val fill = repository.getDefaultFillByChecklistId(checklistId).first()
            ?: error("No default fill for checklist $checklistId")
        return fill to (fill.items.firstOrNull { it.id == itemId } ?: error("Item $itemId not found"))
    }

    private suspend fun showMovedTo(at: Long) = emitSideEffect(
        TodaySideEffect.ShowCaptureMessage(getString(Res.string.next_task_moved, formatTime(at)), actionLabel = null),
    )

    private suspend fun showMessage(text: StringResource) =
        emitSideEffect(TodaySideEffect.ShowCaptureMessage(getString(text), actionLabel = null))

    // ─── Mapping ──────────────────────────────────────────────────────────────

    private fun mapToState(infos: List<TodayReminderInfo>, nowMs: Long): TodayScreenState {
        if (infos.isEmpty()) return TodayScreenState.Empty

        // Build display items, carrying reminderAt and priority for sorting alongside.
        // TodayReminderItem (defined by mobile-design) does not expose these fields,
        // so we use a Triple<TodayReminderItem, reminderAt, priority> and strip the
        // sort keys after ordering each bucket.
        // Sort contract (per spec):
        //   1. Within group: priority DESC (starred first).
        //   2. Then: reminderAt ASC (earliest first within the same priority tier).
        val pastDueTriples  = mutableListOf<Triple<TodayReminderItem, Long, Int>>()
        val todayFutureTriples = mutableListOf<Triple<TodayReminderItem, Long, Int>>()

        for (info in infos) {
            val item = info.toDisplayItem(nowMs)
            val triple = Triple(item, info.reminderAt, info.priority)
            if (item.isPastDue) pastDueTriples.add(triple) else todayFutureTriples.add(triple)
        }

        val comparator = compareByDescending<Triple<TodayReminderItem, Long, Int>> { it.third }
            .thenBy { it.second }

        pastDueTriples.sortWith(comparator)
        todayFutureTriples.sortWith(comparator)

        return TodayScreenState.Success(
            epochDay = Instant.fromEpochMilliseconds(nowMs).toLocalDateTime(TimeZone.currentSystemDefault()).date.toEpochDays(),
            pastDue = pastDueTriples.map { it.first },
            today = todayFutureTriples.map { it.first },
        )
    }

    private fun TodayReminderInfo.toDisplayItem(nowMs: Long): TodayReminderItem {
        return when (this) {
            is TodayReminderInfo.ChecklistLevel -> TodayReminderItem(
                id = "cl_${checklistId}_${reminderAt}",
                itemName = null,
                checklistName = checklistName,
                checklistId = checklistId,
                focusItemId = null,
                timeLabel = formatTime(reminderAt),
                isPastDue = reminderAt < nowMs,
                isRecurring = isRecurring,
                isInbox = isInbox,
            )
            is TodayReminderInfo.ItemLevel -> TodayReminderItem(
                id = "il_${fillId}_${itemId}_${reminderAt}",
                itemName = itemText,
                checklistName = checklistName,
                checklistId = checklistId,
                focusItemId = itemId,
                timeLabel = formatTime(reminderAt),
                isPastDue = reminderAt < nowMs,
                isRecurring = isRecurring,
                isInbox = isInbox,
            )
        }
    }

    // ─── Date/Time helpers ───────────────────────────────────────────────────

    companion object {

        /**
         * Computes [startOfDayMs, endOfDayMs] for the current local date.
         *
         * Uses kotlinx-datetime for KMP timezone awareness. Avoids java.util.Calendar
         * and java.time (not available in commonMain).
         */
        internal fun computeTodayRange(nowMs: Long): Pair<Long, Long> {
            val tz = TimeZone.currentSystemDefault()
            val now = Instant.fromEpochMilliseconds(nowMs).toLocalDateTime(tz)

            val startOfDay = LocalDateTime(
                year = now.year,
                month = now.month,
                day = now.day,
                hour = 0,
                minute = 0,
                second = 0,
                nanosecond = 0,
            )
            val endOfDay = LocalDateTime(
                year = now.year,
                month = now.month,
                day = now.day,
                hour = 23,
                minute = 59,
                second = 59,
                nanosecond = 999_999_999,
            )

            val startMs = startOfDay.toInstant(tz).toEpochMilliseconds()
            val endMs = endOfDay.toInstant(tz).toEpochMilliseconds()
            return startMs to endMs
        }

        /**
         * Formats epoch millis as "HH:mm" in local timezone (24-hour, KMP-safe).
         */
        internal fun formatTime(epochMs: Long): String {
            val tz = TimeZone.currentSystemDefault()
            val dt = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(tz)
            val h = dt.hour.toString().padStart(2, '0')
            val m = dt.minute.toString().padStart(2, '0')
            return "$h:$m"
        }
    }
}

// ─── Intent sealed interface ─────────────────────────────────────────────────

/**
 * Intents for TodayScreen actions.
 */
sealed interface TodayIntent : Intent {
    /**
     * User tapped a reminder row. Opens ChecklistDetail, focused on [focusItemId] for an item-level
     * reminder (null for a checklist-level one).
     */
    data class OnReminderClick(val checklistId: Long, val focusItemId: String?) : TodayIntent
    data class OnQuickAddTextChanged(val text: String) : TodayIntent

    /** A capture-dock chip was tapped (reminder preset or Important). */
    data class OnCreateChipAction(val action: GistiItemCreateAction) : TodayIntent

    /**
     * Anything the capture dock's due rail, its planner grid or the v1 reminder sheet behind them
     * reported.
     *
     * One case wrapping the shared vocabulary, exactly as `InboxIntent.OnDue` does: both tabs mount
     * the same dock, and the rules live once, in [DraftDueController].
     */
    data class OnDue(val due: DraftDueIntent) : TodayIntent

    /**
     * One of the AI source pills in the capture dock was tapped.
     *
     * Unlike the Inbox's twin intent this one carries no source: the Calendar tab hosts the row in
     * exactly one place, so naming it at the call site would be a value that can only ever be
     * `CAPTURE_DOCK_CALENDAR` and could silently be passed wrong.
     */
    data class OnAiSourceTapped(val kind: AnalyzeInputKind) : TodayIntent

    /** Captures the typed text into the system Inbox. See `TodayViewModel.captureTask`. */
    data object OnQuickAddSubmit : TodayIntent

    /**
     * The inline "add task" row under the Calendar tab's pager was tapped.
     *
     * ANALYTICS ONLY here — the dock's open flag is host state, so `CalendarRoute` sends this intent
     * AND calls the host back. The emit moved down from the v2 shell's "+" FAB handler, which is
     * being deleted with the FAB: an event that lives on a deleted button is an event that silently
     * stops, and this one belongs to a series that has to stay comparable across the change.
     */
    data object OnAddTaskRowClick : TodayIntent

    /** A task of "My day" was ticked, on its row or on the next-task card. */
    data class OnTaskDone(val task: MyDayTask, val fromNextCard: Boolean = false) : TodayIntent

    /** A task of the Calendar page was ticked or, when it was done, unticked. */
    data class OnCalendarTick(val task: MyDayTask, val done: Boolean) : TodayIntent

    /** A task of the Calendar page was tapped: the shared item sheet opens over the page. */
    data class OnOpenTask(val checklistId: Long, val fillId: Long, val itemId: String) : TodayIntent

    /** Anything done in that sheet. */
    data class OnItemSheet(val action: ItemSheetAction) : TodayIntent

    /** The round check of that sheet: the page's own tick, then the sheet closes. */
    data class OnItemSheetTick(val done: Boolean) : TodayIntent

    /** The "Remind me" switch of that sheet. */
    data class OnItemSheetAlarm(val enabled: Boolean) : TodayIntent

    /** The project row of that sheet. */
    data object OnItemSheetOpenList : TodayIntent

    /** "What about tomorrow?" has been seen. */
    data object OnTomorrowShown : TodayIntent

    /** The row on the card of a finished day was tapped. */
    data object OnTomorrowTap : TodayIntent

    /** Anything done at the end of the day. */
    data class OnEvening(val evening: EveningIntent) : TodayIntent

    /** The day captures are for while the dock is over the Calendar page; null = the screen's default. */
    data class OnCaptureDayChanged(val epochDay: Long?) : TodayIntent

    data class OnCaptureTargetSelected(val checklistId: Long) : TodayIntent
    data object OnCaptureDockClosed : TodayIntent

    /** The chat took the draft; it is cleared unless the user has typed on. */
    data class OnDraftHandedToChat(val text: String) : TodayIntent

    /** Snackbar action after [OnTaskDone]. */
    data class OnUndoDone(val task: MyDayTask) : TodayIntent

    /** "1 hour later" on the next-task card. One-shot reminders only. */
    data class OnTaskLater(val task: MyDayTask) : TodayIntent

    /** "Today" on an undated task of an empty day. */
    data class OnUndatedToday(val task: UndatedTask) : TodayIntent

    /** Snackbar action after a capture — opens the checklist the task landed in. */
    data object OnOpenCapturedChecklist : TodayIntent
    /**
     * Explicit refresh/retry request. Re-subscribes the reminders flow from scratch —
     * the recovery path out of [TodayScreenState.Error].
     */
    data object OnRefresh : TodayIntent
}

/**
 * [text] and [actionLabel] arrive already resolved from Compose Resources — a resource KEY here
 * would push string resolution into the collector and make it easy to leak a literal. Same contract
 * as `InboxSideEffect.ShowMessage`.
 *
 * [actionLabel] is null for failures: "Open" would point at a checklist nothing was written to.
 */
sealed interface TodaySideEffect : SideEffect {
    data class ShowCaptureMessage(val text: String, val actionLabel: String?) : TodaySideEffect

    data class OpenAttachment(val path: String, val mimeType: String?) : TodaySideEffect

    /** [task] travels with the message: with two quick ticks each snackbar undoes its own. */
    data class ShowUndoDone(val text: String, val actionLabel: String, val task: MyDayTask) : TodaySideEffect
}


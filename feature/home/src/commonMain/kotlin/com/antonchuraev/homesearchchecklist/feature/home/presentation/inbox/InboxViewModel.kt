package com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.attachment_premium_limit_reached_snackbar
import aichecklists.core.designsystem.generated.resources.chat_dispatch_completed_items_removed
import aichecklists.core.designsystem.generated.resources.notif_granted_snackbar
import aichecklists.core.designsystem.generated.resources.carry_over_failed
import aichecklists.core.designsystem.generated.resources.carry_over_moved_someday
import aichecklists.core.designsystem.generated.resources.carry_over_moved_today
import aichecklists.core.designsystem.generated.resources.carry_over_moved_tomorrow
import aichecklists.core.designsystem.generated.resources.project_look_failed
import aichecklists.core.designsystem.generated.resources.undo
import aichecklists.core.designsystem.generated.resources.inbox_open_failed
import aichecklists.core.designsystem.generated.resources.error_save_failed
import aichecklists.core.designsystem.generated.resources.inbox_task_update_failed
import aichecklists.core.designsystem.generated.resources.inbox_checklist_name
import aichecklists.core.designsystem.generated.resources.inbox_project_name_required
import aichecklists.core.designsystem.generated.resources.inbox_checklist_delete_failed
import aichecklists.core.designsystem.generated.resources.inbox_checklist_deleted_message
import aichecklists.core.designsystem.generated.resources.inbox_checklist_rename_failed
import aichecklists.core.designsystem.generated.resources.inbox_reminder_time_in_past
import aichecklists.core.designsystem.generated.resources.inbox_task_add_failed
import aichecklists.core.designsystem.generated.resources.inbox_task_move_failed
import aichecklists.core.designsystem.generated.resources.inbox_task_moved_message
import aichecklists.core.designsystem.generated.resources.main_error_description
import androidx.lifecycle.viewModelScope
import com.antonchuraev.homesearchchecklist.core.common.api.AiEntryDestination
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AppViewModel
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentStoragePort
import com.antonchuraev.homesearchchecklist.core.common.api.ChecklistSource
import com.antonchuraev.homesearchchecklist.core.common.api.CreatedListKind
import com.antonchuraev.homesearchchecklist.core.common.api.currentTimeMillis
import com.antonchuraev.homesearchchecklist.core.common.api.notificationPermissionRequested
import com.antonchuraev.homesearchchecklist.core.common.api.notificationPermissionResult
import com.antonchuraev.homesearchchecklist.core.datastore.api.InboxDisplayOptions
import com.antonchuraev.homesearchchecklist.core.datastore.api.InboxDisplayPrefsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.InboxSort
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavigator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.calendar.CalendarEventLauncher
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistViewMode
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.NEW_CHECKLIST_SEPARATE_COMPLETED
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.isDoneForGood
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.weekdayForNewTask
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.SmartDateParser
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder.ReminderCoordinator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.countRemindersUnderFreeLimit
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiItemCreateAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureRequest
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureSeed
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureSeedResult
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.DraftDueController
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.ItemCreateReminderPreset
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.TaskDraft
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.onRequest
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.cleared
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.reseed
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.dateInputMethod
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.dueDateOffsetDays
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.joinDictation
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.observeDraftTextForSmartAdd
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.resolveDueOutcome
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.titleWithoutDate
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.withChipsFromWire
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.withImportantToggled
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.withPreset
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.ChecklistDetailViewModel
import com.antonchuraev.homesearchchecklist.feature.home.presentation.exactalarm.ExactAlarmAsk
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemCheckWriter
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.CarryOverMove
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.CarryOverTarget
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.CarryOverUseCase
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.EnsureInboxUseCase
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projectmenu.RemovedTasks
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.gate.AttachmentLimitGate
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.UserLimits
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.canAddReminder
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.CaptureQuestionHolder
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetUserLimitsUseCase
import com.antonchuraev.homesearchchecklist.core.common.api.ActivationCoordinator
import com.antonchuraev.homesearchchecklist.core.common.api.NotificationPermissionSource
import com.antonchuraev.homesearchchecklist.core.common.api.ReminderTarget
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NotificationPermissionAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NotificationPermissionResult
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NotificationsBannerUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.notifications.NotificationsBannerController
import com.antonchuraev.homesearchchecklist.feature.home.presentation.notifications.NotificationsBannerSession
import com.antonchuraev.homesearchchecklist.core.common.api.TelegramLinkKnowledge
import com.antonchuraev.homesearchchecklist.core.common.api.TelegramReminderLink
import com.antonchuraev.homesearchchecklist.core.datastore.api.HintsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeOffer
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeOfferDay
import com.antonchuraev.homesearchchecklist.core.datastore.api.TelegramPromoCounters
import com.antonchuraev.homesearchchecklist.core.datastore.api.TelegramPromoPrefsRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.hints.HomeHintJournal
import com.antonchuraev.homesearchchecklist.feature.home.presentation.notifications.TG_PROMO_AUTO_REST_SEEN_DAYS
import com.antonchuraev.homesearchchecklist.feature.home.presentation.notifications.TelegramPromoDecision
import com.antonchuraev.homesearchchecklist.feature.home.presentation.notifications.TelegramPromoInput
import com.antonchuraev.homesearchchecklist.feature.home.presentation.notifications.decideTelegramPromo
import com.antonchuraev.homesearchchecklist.feature.home.presentation.notifications.promoAnalyticsState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.notifications.telegramPromoBookkeeping
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Instant
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemSheetAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemSheetController
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemSheetHostConfig
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemSheetRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.projectStartTapped
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projectmenu.ProjectMenuController
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projectmenu.ProjectMenuSettings
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projectmenu.ProjectMenuStep
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projectmenu.ProjectMenuWriter

private const val TAG = "InboxViewModel"

/**
 * Backs the v2 Inbox tab — the treatment arm's quick-capture home.
 *
 * Two responsibilities that do not exist anywhere else in the app:
 * 1. Guarantee the system Inbox row exists before anything tries to capture into it
 *    ([EnsureInboxUseCase]) — the screen must work on a first launch with no user action.
 * 2. Present the Inbox AND every project as one swipeable pager, so "capture now, sort later" and
 *    "add straight to a project" are the same gesture.
 *
 * Every write goes through the template+fill PAIR (see `.claude/rules/checklist-domain.md`): items
 * live inside `Checklist.items` (the template, read by the edit screen) and are mirrored into the
 * default `ChecklistFill` (read by the detail screen). Writing only one side is the recurring desync
 * bug in this repo — a move is therefore FOUR writes inside ONE coroutine, never two coroutines,
 * or one half syncs to Firestore and the other does not and the task duplicates across devices.
 */
class InboxViewModel(
    private val repository: ChecklistRepository,
    private val ensureInbox: EnsureInboxUseCase,
    // Checking a task must cancel that task's alarm here exactly as it does on the detail screen —
    // otherwise a reminder still fires for a task the user completed in the Inbox.
    private val reminderScheduler: ChecklistReminderScheduler,
    private val displayPrefs: InboxDisplayPrefsRepository,
    private val navigator: AppNavigator,
    private val analytics: AnalyticsTracker,
    // The item sheet shown here is the detail screen's own `ItemDetailsSheet`, so this screen needs
    // the same three collaborators that sheet's rows write through: the premium gate behind the
    // reminder / attachment quotas, the attachment file store, and the calendar export.
    private val getUserLimitsUseCase: GetUserLimitsUseCase,
    private val attachmentStorage: AttachmentStoragePort,
    private val calendarEventLauncher: CalendarEventLauncher,
    /**
     * Smart-Add, the same instance the checklist detail screen parses with. Required rather than
     * defaulted: the Calendar tab mounts the SAME dock, and a host that quietly resolved no parser
     * would ship a field where typing "tomorrow" works on one tab and does nothing on the other.
     */
    private val smartDateParser: SmartDateParser,
    private val logger: AppLogger,
    // Notifications-off banner + the once-per-install reminder opt-in. All three are defaulted so the
    // hand-built VMs in tests need no wiring; HomeFeatureModule's explicit viewModel{} passes the app singletons.
    private val datastore: AppDatastore? = null,
    private val notificationsBannerSession: NotificationsBannerSession =
        NotificationsBannerSession { Clock.System.now().toEpochMilliseconds() },
    private val activationCoordinator: ActivationCoordinator = ActivationCoordinator.NoOp,
    // Telegram promo banner (spec telegram-channel-banner §4.3). Null in hand-built test VMs = the
    // banner never shows; HomeFeatureModule passes the app singletons.
    private val telegramLink: TelegramReminderLink? = null,
    private val hintsRepository: HintsRepository? = null,
    private val telegramPromoPrefs: TelegramPromoPrefsRepository? = null,
    // Shared write/arm sequence (feature:checklist:data) — every alarm this screen sets or cancels
    // goes through it; [reminderScheduler] is left with the permission queries and the tick
    // ([ItemCheckWriter]). Defaulted from its two collaborators so hand-built test VMs keep asserting
    // on their fake scheduler.
    private val reminderCoordinator: ReminderCoordinator = ReminderCoordinator(repository, reminderScheduler),
    // One offer per day on Home, shared with the hints. Null in tests = every banner by its own rules only.
    private val homeHints: HomeHintJournal? = null,
    // "Stayed from yesterday". Null (tests), or no datastore = no card.
    private val carryOver: CarryOverSource? = null,
    /** "When should I remind you?" about the last task. Null (tests) = the activation sheet and the strip ask, as before. */
    val captureQuestion: CaptureQuestionHolder? = null,
    private val exactAlarmAsk: ExactAlarmAsk? = null,
) : AppViewModel<InboxScreenState, InboxIntent, InboxSideEffect>() {

    /**
     * null = no pager yet: either still loading OR the system Inbox row does not exist (see
     * [observePages]). A non-null value ALWAYS starts with the Inbox page, so it is never empty.
     */
    private val _pages = MutableStateFlow<List<InboxPage>?>(null)
    private val _selectedPage = MutableStateFlow(0)
    private val _draft = MutableStateFlow(TaskDraft())

    /**
     * Latest premium/limits snapshot. Its own flow rather than a field inside the item sheet so a write
     * path can read the CURRENT value synchronously (`_userLimits.value`) without going through the
     * combined screen state, which is what the detail screen learned to do after its first emission
     * kept racing the Loading → Content transition.
     */
    private val _userLimits = MutableStateFlow<UserLimits?>(null)

    /**
     * The item sheet — the shared holder the Home desk hosts too ([ItemSheetController]), so the two
     * surfaces run ONE implementation of reminder, note, rename, attachments, priority and delete.
     *
     * Rows are looked up by SEARCHING every page for the item id instead of trusting `selectedPage`: a
     * sync that adds or removes a project shifts the pager under the open sheet, and a write routed by
     * index would land on a different project's checklist. Inbox pages are always default fills.
     */
    private val sheet = ItemSheetController(
        scope = viewModelScope,
        repository = repository,
        reminderScheduler = reminderScheduler,
        reminderCoordinator = reminderCoordinator,
        analytics = analytics,
        logger = logger,
        attachmentStorage = attachmentStorage,
        calendarEventLauncher = calendarEventLauncher,
        config = ItemSheetHostConfig(
            tag = TAG,
            analyticsSource = SOURCE_INBOX_TAB,
            permissionSource = NotificationPermissionSource.INBOX,
            deletedEvent = AnalyticsEvents.Inbox.TASK_DELETED,
        ),
        userLimits = { _userLimits.value },
        rows = { itemId ->
            _pages.value?.firstNotNullOfOrNull { page ->
                page.tasks.firstOrNull { it.fillItemId == itemId }?.let { ItemSheetRow(page.checklistId, null, it.item) }
            }
        },
        onMessage = { emitMessage(it) },
        onAttachmentLimit = ::emitAttachmentLimit,
        onOpenAttachment = { path, mimeType -> _sideEffect.emit(InboxSideEffect.OpenAttachmentExternally(path, mimeType)) },
        onUpgradeClick = { navigator.navigateToPaywall(source = PAYWALL_SOURCE_ITEM_REMINDER) },
        onPermissionGranted = { notificationsBanner?.onGrantedElsewhere() },
        exactAlarm = { exactAlarmAsk?.afterReminderSaved() },
    )

    /**
     * The capture dock's due rail — the SAME rules the Calendar tab runs, not a second copy.
     *
     * Declared after [_draft] and [_userLimits] because it captures both: Kotlin initialises
     * properties in declaration order, and a delegate built above them would capture nulls.
     *
     * The gate it is given is the one this class already runs for a per-item reminder, down to the
     * hardcoded ceiling — a third disagreeing gate would let a free user arm from the dock a repeat
     * the detail screen refuses.
     */
    private val dueController = DraftDueController(
        scope = viewModelScope,
        logger = logger,
        tag = TAG,
        draft = _draft,
        limits = { _userLimits.value },
        countActiveReminders = { repository.countRemindersUnderFreeLimit() },
        onUpgradeClick = { navigator.navigateToPaywall(source = PAYWALL_SOURCE_DOCK_REPEAT) },
        onMessage = ::emitMessage,
    )

    /**
     * The small menu of the system Inbox and the dialogs of a project, held as ONE value: they are never
     * open at once. The project's settings sheet is [projectMenu].
     *
     * @property targetId the project a dialog is about, fixed when it opens.
     */
    private data class ListMenuState(
        val targetId: Long? = null,
        val menuOpen: Boolean = false,
        val renameDraft: String? = null,
        val deleteConfirmationOpen: Boolean = false,
        val look: ProjectLookUi? = null,
    )

    /** Where the open capture dock puts the task. */
    private data class CaptureState(
        val targetId: Long? = null,
        val pickerOpen: Boolean = false,
        /** See [InboxScreenState.Content.handedOver]; not the user's choice, so it outlives the closed dock. */
        val handedOver: InboxIntent.OnDraftHandedOver? = null,
    )

    private val _capture = MutableStateFlow(CaptureState())
    private val lookWrites = Mutex()

    private val _listMenu = MutableStateFlow(ListMenuState())
    private val _displayOptionsOpen = MutableStateFlow(false)

    /** The writes of the project's settings sheet, shared with the project's own screen. */
    private val menuWriter = ProjectMenuWriter(repository, reminderCoordinator, analytics, SOURCE_OVERFLOW)

    private val projectMenu = ProjectMenuController(
        scope = viewModelScope,
        repository = repository,
        writer = menuWriter,
        navigator = navigator,
        logger = logger,
        limits = { _userLimits.value },
        fillLimitPaywallSource = PAYWALL_SOURCE_FILL_LIMIT,
        onMessage = ::emitFormatted,
        onCompletedDeleted = ::emitCompletedDeleted,
    )

    /**
     * Non-null while the tab cannot be loaded at all — see [InboxScreenState.Error].
     *
     * Held apart from [_pages] rather than folded into it as a sealed result: every write path in
     * this class reads `_pages.value` as "the pager or nothing", and threading a failure through
     * that type would put an `is Failure ->` branch into two dozen call sites that have no business
     * knowing about it.
     */
    private val _loadError = MutableStateFlow<LoadError?>(null)

    /** [InboxScreenState.Error]'s payload, with the message already resolved. */
    private data class LoadError(val message: String, val canRetry: Boolean)

    /**
     * The clock the list renders against, advanced once a minute by [observeClock].
     *
     * A single ticking source for the whole tab. Without it a due chip is painted from whatever
     * `currentTimeMillis()` returned during the composition that happened to draw it, so a task
     * whose time passed while the screen was open keeps saying "Today 09:00" until something else
     * causes a recomposition — and, now that the list is grouped, keeps sitting under the wrong
     * heading too.
     */
    private val _now = MutableStateFlow(currentTimeMillis())

    /**
     * The pages subscription, kept so [InboxIntent.OnRetryLoad] can restart it.
     *
     * `pagesFlow` ends after its `catch` emits, so the collector below completes on failure. Without
     * a handle to relaunch it, "Try again" would clear the error and then wait forever on a stream
     * that is no longer running.
     */
    private var pagesJob: Job? = null
    private var bootstrapJob: Job? = null

    private val _sideEffect = MutableSharedFlow<InboxSideEffect>(extraBufferCapacity = 16)
    val sideEffect: Flow<InboxSideEffect> = _sideEffect.asSharedFlow()

    /**
     * Display options applied to the pager's pages, the open/closed state of the sheet that edits
     * them, and the plan-nudge snooze. Combined here so the sorted/filtered pages, the sheet and the
     * nudge share one source.
     */
    /**
     * Same controller as the checklist detail banner: shared session + persisted dismiss count, so a
     * dismiss on one surface counts for both. Null when no datastore is wired (tests) = never shown.
     */
    private val notificationsBanner: NotificationsBannerController? = datastore?.let { store ->
        NotificationsBannerController(
            scope = viewModelScope,
            screen = NotificationsBannerController.SCREEN_INBOX,
            reminderScheduler = reminderScheduler,
            datastore = store,
            session = notificationsBannerSession,
            activationCoordinator = activationCoordinator,
            analytics = analytics,
            onTurnedOn = { if (captureQuestion?.takesGrantMessage() != true) emitMessage(Res.string.notif_granted_snackbar) },
            // The Home tab builds this screen ahead of its first visit.
            countsBeforeStatusCheck = false,
            worthSaying = { _pages.value.orEmpty().hasTimedTask() },
            onShown = { homeHints?.mark(HomeOffer.NotificationsBanner) },
        ).also { it.start(reminderVariant = { false }) }
    }
    private val notificationsBannerFlow: StateFlow<NotificationsBannerUi?> =
        notificationsBanner?.banner ?: MutableStateFlow<NotificationsBannerUi?>(null)

    private val carryOverCard: CarryOverController? = if (carryOver == null || datastore == null) {
        null
    } else {
        CarryOverController(
            scope = viewModelScope,
            source = carryOver,
            datastore = datastore,
            clock = _now,
            logger = logger,
            canAddReminder = { _userLimits.value.canAddReminder(it) },
            onReminderLimit = { navigator.navigateToPaywall(source = PAYWALL_SOURCE_CARRY_OVER) },
            onMoved = ::emitMoved,
            onFailed = { emitMessage(Res.string.carry_over_failed) },
        )
    }

    private val displayState = combine(
        displayPrefs.observeDisplayOptions(),
        _displayOptionsOpen,
        displayPrefs.observePlanNudgeDismissedAt(),
    ) { options, sheetOpen, nudgeDismissedAt -> DisplayState(options, sheetOpen, nudgeDismissedAt) }

    private data class DisplayState(
        val options: InboxDisplayOptions,
        val sheetOpen: Boolean,
        val planNudgeDismissedAt: Long,
    )

    // ── Telegram promo banner (spec telegram-channel-banner §4.3 / §5.3 / §6) ────────────────────

    /** × hides at once, before the DataStore write lands (rule 5). Per VM = per app process here. */
    private val telegramPromoDismissedThisSession = MutableStateFlow(false)

    /**
     * The Inbox page's banner slot is composed AND the screen is RESUMED — reported by the UI
     * ([InboxIntent.OnTelegramPromoSlotOnScreen]). Seen days, `telegram_promo_shown` and the auto-rest
     * count only while this is true: the minute clock keeps re-evaluating in a back-stacked or
     * backgrounded VM, and those evaluations must not burn the cycle.
     */
    private val telegramPromoSlotOnScreen = MutableStateFlow(false)

    /** One evaluation of the rule plus what its writes and events need. */
    private data class TelegramPromoEval(
        val decision: TelegramPromoDecision,
        val link: TelegramLinkKnowledge,
        val counters: TelegramPromoCounters,
        val nowMs: Long,
        val today: Long,
        val slotOnScreen: Boolean,
    ) {
        val cycle: Int get() = counters.dismissCount + 1
    }

    /**
     * Null = not wired (tests) or not evaluable yet. Declared after [displayState] and
     * [notificationsBannerFlow], which it reads (properties initialise in declaration order).
     *
     * `isInboxPage` is the SELECTED page: the banner lives only in the Inbox page's list header, and
     * "shown" / seen-day must not count while the user is on a project page. `inboxHasTasks` reads
     * the Inbox page with the display options applied — the list the user sees, so a list whose only
     * tasks are hidden completed ones (empty state on screen) also hides the banner (rule 7).
     */
    private val telegramPromoEval: StateFlow<TelegramPromoEval?> =
        if (telegramLink == null || hintsRepository == null || telegramPromoPrefs == null) {
            MutableStateFlow(null)
        } else {
            combine(
                telegramLink.telegramLink,
                hintsRepository.telegramPromoRetired,
                telegramPromoPrefs.counters,
                combine(_pages, _selectedPage, displayState) { pages, selected, display ->
                    val inbox = pages?.firstOrNull()?.takeIf { it.isInbox }
                    Triple(inbox?.applyDisplayOptions(display.options), selected, inbox != null)
                },
                combine(
                    notificationsBannerFlow,
                    telegramPromoDismissedThisSession,
                    _now,
                    telegramPromoSlotOnScreen,
                    homeHints?.offers ?: flowOf(HomeOfferDay()),
                ) { banner, dismissed, now, onScreen, offers ->
                    PromoUiInputs(banner != null, dismissed, now, onScreen, offers)
                },
            ) { link, retired, counters, (inbox, selected, _), (notificationsVisible, dismissed, now, onScreen, offers) ->
                val today = epochDayAt(now)
                val decision = if (inbox == null) {
                    TelegramPromoDecision.Hide // Loading / no Inbox row: the banner has no slot
                } else {
                    decideTelegramPromo(
                        TelegramPromoInput(
                            link = link,
                            retired = retired,
                            dismissCount = counters.dismissCount,
                            lastDismissedAtMs = counters.lastDismissedAtMs,
                            nowMs = now,
                            isInboxPage = selected == 0,
                            inboxHasTasks = inbox.tasks.isNotEmpty(),
                            notificationsBannerVisible = notificationsVisible,
                            dismissedThisSession = dismissed,
                            cycleSeenDays = counters.cycleSeenDays,
                            seenToday = counters.lastSeenDay == today,
                            otherOfferToday = !offers.allows(HomeOffer.Telegram, today),
                        )
                    )
                }
                TelegramPromoEval(decision, link, counters, now, today, onScreen) as TelegramPromoEval?
            }
                .catch { e ->
                    // An optional promo must never take the Inbox down; hidden + logged.
                    logger.error(TAG, "telegram promo inputs failed: ${e.message}", e)
                    emit(null)
                }
                .stateIn(viewModelScope, SharingStarted.Eagerly, null)
        }

    private data class PromoUiInputs(
        val notificationsVisible: Boolean,
        val dismissed: Boolean,
        val nowMs: Long,
        val slotOnScreen: Boolean,
        val offers: HomeOfferDay,
    )

    private fun epochDayAt(nowMs: Long): Long =
        Instant.fromEpochMilliseconds(nowMs).toLocalDateTime(TimeZone.currentSystemDefault()).date
            .toEpochDays().toLong()

    /** Writes and events that follow an evaluation (shown once per session, seen days, auto-rest). */
    private suspend fun onTelegramPromoEvaluated(eval: TelegramPromoEval) {
        val prefs = telegramPromoPrefs ?: return
        val state = eval.link.promoAnalyticsState() ?: return
        val step = telegramPromoBookkeeping(eval.decision, eval.slotOnScreen, eval.counters.lastSeenDay, eval.today)
        if (step.reportShown && notificationsBannerSession.claimShownEvent(TELEGRAM_PROMO_SESSION_KEY)) {
            analytics.event(
                AnalyticsEvents.Telegram.PROMO_SHOWN,
                mapOf(
                    AnalyticsEvents.Telegram.PARAM_CYCLE to eval.cycle,
                    AnalyticsParams.SCREEN to NotificationsBannerController.SCREEN_INBOX,
                    AnalyticsEvents.Telegram.PARAM_STATE to state,
                ),
            )
        }
        step.countSeenDay?.let { day ->
            homeHints?.mark(HomeOffer.Telegram)
            prefs.update { it.afterSeenOn(day) }
        }
        if (step.closeCycle) {
            // Idempotent against a re-evaluation racing the write: close only the cycle evaluated.
            val after = prefs.update { stored ->
                if (stored.dismissCount == eval.counters.dismissCount &&
                    stored.cycleSeenDays >= TG_PROMO_AUTO_REST_SEEN_DAYS
                ) {
                    stored.afterCycleClosed(eval.nowMs)
                } else {
                    stored
                }
            }
            if (after.dismissCount != eval.counters.dismissCount) {
                analytics.event(
                    AnalyticsEvents.Telegram.PROMO_AUTO_RESTED,
                    mapOf(
                        AnalyticsEvents.Telegram.PARAM_CYCLE to eval.cycle,
                        AnalyticsEvents.Telegram.PARAM_STATE to state,
                    ),
                )
            }
        }
    }

    /** The UI reports whether the Inbox banner slot is on screen (composed + RESUMED). */
    private fun onTelegramPromoSlotOnScreen(onScreen: Boolean) {
        telegramPromoSlotOnScreen.value = onScreen
    }

    /** Card tap: no counter changes (spec §4.3) — linking retires the banner, coming back keeps it. */
    private fun openTelegramFromPromo() {
        val eval = telegramPromoEval.value
        val state = eval?.link?.promoAnalyticsState()
        if (eval != null && state != null) {
            analytics.event(
                AnalyticsEvents.Telegram.PROMO_TAPPED,
                mapOf(
                    AnalyticsEvents.Telegram.PARAM_CYCLE to eval.cycle,
                    AnalyticsEvents.Telegram.PARAM_STATE to state,
                ),
            )
        }
        navigator.navigateToTelegram(AnalyticsEvents.Telegram.SCREEN_SOURCE_HOME_BANNER)
    }

    /** ×: hide now, then persist one closed cycle and report the stored count. */
    private fun dismissTelegramPromo() {
        val eval = telegramPromoEval.value
        telegramPromoDismissedThisSession.value = true
        val prefs = telegramPromoPrefs ?: return
        viewModelScope.launch {
            val after = try {
                prefs.update { it.afterCycleClosed(currentTimeMillis()) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // The banner is already hidden for this session; it may return next session.
                logger.error(TAG, "telegram promo dismiss not persisted: ${e.message}", e)
                return@launch
            }
            val state = eval?.link?.promoAnalyticsState() ?: return@launch
            analytics.event(
                AnalyticsEvents.Telegram.PROMO_DISMISSED,
                mapOf(
                    AnalyticsEvents.Telegram.PARAM_CYCLE to eval.cycle,
                    AnalyticsEvents.Telegram.PARAM_STATE to state,
                    AnalyticsParams.DISMISS_COUNT to after.dismissCount,
                ),
            )
        }
    }

    /** Everything the list itself is built from, folded into one source of the outer combine. */
    private data class ListState(
        val pages: List<InboxPage>?,
        val display: DisplayState,
        val error: LoadError?,
        val nowMillis: Long,
    )

    private data class Notices(
        val menu: ListMenuState,
        val projectMenu: ProjectMenuStep?,
        val banner: NotificationsBannerUi?,
        val promo: TelegramPromoDecision?,
        val carryOver: CarryOverUi?,
    )

    override val screenState: StateFlow<InboxScreenState> = combine(
        // Pages arrive from the repository in TEMPLATE order; the display options are applied here,
        // at the edge, so every consumer downstream (the count in the toolbar, the task sheet, the
        // move targets) sees exactly what the list shows. Sorting inside the list composable instead
        // would make the toolbar count disagree with the visible rows whenever completed tasks are
        // hidden.
        //
        // Grouping is deliberately NOT applied here: sorting changes what the toolbar counts, while
        // grouping only changes where a row is drawn, and the section a row falls into depends on a
        // clock the screen holds steady while the user scrolls (see `rememberSettledNow`).
        combine(_pages, displayState, _loadError, _now) { pages, display, error, now ->
            ListState(pages?.map { it.applyDisplayOptions(display.options) }, display, error, now)
        },
        _selectedPage,
        // The staged task and the surfaces its due rail has open, paired for the same reason as the
        // sheet below: typed `combine` tops out at five sources, and these two are read together on
        // every frame the dock is up.
        combine(_draft, dueController.state, _capture) { draft, due, capture -> Triple(draft, due, capture) },
        // Paired so the whole state still fits typed `combine`'s five-source ceiling; the sheet and
        // the limits that gate two of its rows belong to one interaction, so pairing costs no clarity.
        combine(sheet.state, _userLimits) { sheetState, limits -> sheetState to limits },
        // Grouped with the two banners to stay within the five-source ceiling.
        combine(
            combine(_listMenu, projectMenu.step) { menu, step -> menu to step },
            notificationsBannerFlow,
            telegramPromoEval,
            carryOverCard?.ui ?: CarryOverController.None,
        ) { (menu, step), banner, promo, carried -> Notices(menu, step, banner, promo?.decision, carried) },
    ) { list, selected, (draft, due, capture), (itemSheet, userLimits), notices ->
        val (listMenu, projectMenuStep, notificationsBanner, telegramPromoDecision, carried) = notices
        val (pages, display, loadError, nowMillis) = list
        val displayOptions = display.options
        val displayOptionsOpen = display.sheetOpen
        if (loadError != null) {
            // BEFORE the null-pages check, not after: a failed load leaves `pages` null too, and
            // testing Loading first is exactly how the failure used to render as a spinner.
            InboxScreenState.Error(message = loadError.message, canRetry = loadError.canRetry)
        } else if (pages == null) {
            InboxScreenState.Loading
        } else {
            // The pager can shrink under us (a project deleted on another device), so the stored
            // index is clamped here rather than trusted — an out-of-range page would blank the tab
            // row and silently retarget quick-add at nothing.
            val safeSelected = selected.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
            val current = pages.getOrNull(safeSelected)
            val dialogPage = pages.firstOrNull { it.checklistId == listMenu.targetId }
            InboxScreenState.Content(
                pages = pages,
                selectedPage = safeSelected,
                draft = draft,
                due = due,
                sheetForTaskId = itemSheet.taskId,
                movePickerOpen = itemSheet.movePickerOpen,
                moveNewProjectName = itemSheet.newProjectName,
                moveTargets = pages.filter { !it.isInbox && it.checklistId != current?.checklistId },
                sheetTextEditing = itemSheet.textEditing,
                sheetTextDraft = itemSheet.textDraft,
                noteDraft = itemSheet.noteDraft,
                reminderSheet = itemSheet.reminder,
                customPicker = itemSheet.customPicker,
                notificationPermissionOpen = itemSheet.notificationPermissionOpen,
                attachmentViewerFor = itemSheet.attachmentViewerFor,
                triggerImagePicker = itemSheet.triggerImagePicker,
                triggerFilePicker = itemSheet.triggerFilePicker,
                pendingAttachmentTaskId = itemSheet.pendingAttachmentTaskId,
                isPremium = userLimits?.isPremium == true,
                maxAttachmentsPerItem = userLimits?.maxAttachmentsPerItem
                    ?: AttachmentLimitGate.FALLBACK_FREE_LIMIT,
                listMenuOpen = listMenu.menuOpen,
                projectMenu = projectMenuStep?.takeIf { step -> pages.any { it.checklistId == step.checklistId } },
                dialogTargetId = listMenu.targetId,
                // Shut on the Inbox, which cannot be renamed or deleted, and when a sync takes the project
                // from under the dialog.
                renameDraft = listMenu.renameDraft.takeIf { dialogPage?.isInbox == false },
                deleteConfirmationOpen = listMenu.deleteConfirmationOpen && dialogPage?.isInbox == false,
                displayOptions = displayOptions,
                displayOptionsOpen = displayOptionsOpen,
                nowMillis = nowMillis,
                // A snooze, not a permanent hide: the window reopens on its own, and because `now`
                // ticks every minute it reopens within a minute of expiring rather than on the next
                // cold start.
                notificationsBanner = notificationsBanner,
                telegramPromoVisible = telegramPromoDecision == TelegramPromoDecision.Show,
                telegramPromoTracksSlot = telegramPromoDecision == TelegramPromoDecision.Show ||
                    telegramPromoDecision == TelegramPromoDecision.AutoRest,
                captureTargetId = capture.targetId,
                capturePickerOpen = capture.pickerOpen,
                handedOver = capture.handedOver,
                projectLook = listMenu.look,
                carryOver = carried,
                planNudgeDismissed = display.planNudgeDismissedAt > 0L &&
                    nowMillis - display.planNudgeDismissedAt < PLAN_NUDGE_SNOOZE_MILLIS,
            )
        }
    }.defaultStateIn(InboxScreenState.Loading)

    init {
        // The question's own Android dialog has been answered, or was not needed: the banner reads what is true now.
        viewModelScope.launch {
            captureQuestion?.state?.map { it.saved == null }?.distinctUntilChanged()?.drop(1)?.collect { settled ->
                if (settled) notificationsBanner?.refresh()
            }
        }
        bootstrap()
        viewModelScope.launch { notificationsBanner?.refresh() }
        viewModelScope.launch {
            telegramPromoEval.collect { eval ->
                if (eval == null) return@collect
                try {
                    onTelegramPromoEvaluated(eval)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logger.error(TAG, "telegram promo bookkeeping failed: ${e.message}", e)
                }
            }
        }
        observeUserLimits()
        observeClock()
        // Below the properties it reads — [_draft] is initialised in declaration order, and a
        // subscription started above it would capture null. Both capture hosts call the SAME
        // helper rather than each rolling their own debounce; see its KDoc.
        viewModelScope.observeDraftTextForSmartAdd(_draft, smartDateParser)
    }

    /**
     * The two halves of the load: guarantee the system Inbox row, then subscribe to the pages.
     *
     * Extracted from `init` so [InboxIntent.OnRetryLoad] can run exactly the same thing. Kept as two
     * independent launches rather than a sequence, as it always was: the pages stream is useful the
     * moment the row exists, whoever created it, so it must not wait behind a write that may be
     * retrying.
     */
    private fun bootstrap() {
        bootstrapJob?.cancel()
        bootstrapJob = viewModelScope.launch {
            // getString is suspend and the DOMAIN layer must never touch Compose Resources, so the
            // Inbox title is resolved here and passed down. A literal in the use case would ship
            // one language to every user.
            if (ensureInbox(getString(Res.string.inbox_checklist_name)) == null) {
                // EnsureInboxUseCase already logged the cause; its contract explicitly hands the
                // user-facing message to the caller. The snackbar stays — it is what tells a user
                // who is already looking at the screen — and the Error state is what stays on
                // screen after the four seconds are up, instead of a spinner that never resolves.
                emitMessage(Res.string.inbox_open_failed)
                setLoadError(Res.string.inbox_open_failed)
            }
        }
        observePages()
    }

    /**
     * Advances [_now] once a minute, forever, while the ViewModel lives.
     *
     * A minute is the resolution the UI actually shows (reminders are minute-precision), so a finer
     * tick would repaint for changes nobody can see and a coarser one would leave a task sitting in
     * "Today" after its time had visibly passed.
     *
     * ⚠️ This emits a new [InboxScreenState.Content] every minute by design. It is the cheapest way
     * to keep one clock for the whole tab; the alternative — every row reading the clock itself —
     * is what lets a row and its own section heading disagree.
     */
    private fun observeClock() {
        viewModelScope.launch {
            while (true) {
                delay(CLOCK_TICK_MILLIS)
                _now.value = currentTimeMillis()
            }
        }
    }

    /** Puts the tab into [InboxScreenState.Error] with an already-resolved reason. */
    private suspend fun setLoadError(reason: StringResource, canRetry: Boolean = true) {
        _loadError.value = LoadError(message = getString(reason), canRetry = canRetry)
    }

    /**
     * Keeps [_userLimits] fresh for the two sheet rows that are quota-gated (reminder, attachments).
     *
     * `catch` rather than an unguarded collect: this flow reads Remote Config, the paywall SDK and the
     * checklist count, so it can fail on a cold start with no network. A crash there would take the
     * whole home tab down over an OPTIONAL gate, and a silent stop would leave every gate reading
     * "free forever" with no trace — so the failure is logged and the last known value kept.
     */
    private fun observeUserLimits() {
        viewModelScope.launch {
            getUserLimitsUseCase()
                .catch { e -> logger.error(TAG, "user limits stream failed: ${e.message}", e) }
                .collect { limits -> _userLimits.value = limits }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observePages() {
        // Explicit nullable element type so both flatMapLatest branches coerce to it: null = "no
        // Inbox row", a list = the pager's pages with the Inbox at index 0.
        val pagesFlow: Flow<List<InboxPage>?> = combine(
            repository.observeInbox(),
            repository.projects,
        ) { inbox, projects ->
            // NOT `listOfNotNull(inbox) + projects`: that promotes a real PROJECT into slot 0
            // whenever the Inbox row is absent — the frames before ensureInbox commits it, and
            // PERMANENTLY if the insert failed. Everything downstream trusts pages[0] to be the
            // Inbox (tab label, quick-add target, the source="inbox" analytics param, the
            // move-target filter), so a capture the user believes lands in the Inbox would silently
            // land in their first project. No Inbox row → no Content at all.
            inbox?.let { listOf(it) + projects }
        }.flatMapLatest { lists ->
            if (lists == null) {
                flowOf<List<InboxPage>?>(null)
            } else {
                // Same shape as MainScreenViewModel.checklistsWithProgress: one child flow per
                // checklist so a single fill edit re-emits only its own page. `lists` always holds
                // at least the Inbox, so combine() always has a source (an empty combine never
                // emits at all).
                combine(
                    lists.map { checklist ->
                        repository.getDefaultFillByChecklistId(checklist.id)
                            .map { fill -> checklist.toPage(fill) }
                    }
                ) { pages -> pages.toList() }
            }
        }

        pagesJob?.cancel()
        pagesJob = viewModelScope.launch {
            pagesFlow.catch { e ->
                logger.error(TAG, "inbox pages stream failed: ${e.message}", e)
                // null, not emptyList: an empty Content would claim "your inbox is empty" (a lie)
                // and break the pages[0]-is-the-Inbox invariant. The snackbar stays for the user
                // who is watching, and the Error state is what remains on screen afterwards —
                // before it existed this branch left the tab spinning for the rest of the session.
                emit(null)
                emitMessage(Res.string.main_error_description)
                setLoadError(Res.string.main_error_description)
            }.collect { pages ->
                val hadTimedTask = _pages.value.orEmpty().hasTimedTask()
                _pages.value = pages
                if (pages.orEmpty().hasTimedTask() != hadTimedTask) launch { notificationsBanner?.refresh() }
                // Any successful emission clears the error, whoever fixed it. Without this a failed
                // ensureInbox followed by the row arriving from a sync on another device would pin
                // the tab on Error over a problem that no longer exists.
                if (pages != null) {
                    _loadError.value = null
                    // A project deleted on another device takes its sheet and dialogs with it, for good:
                    // they must not come back if the project does.
                    val ids = pages.map { it.checklistId }.toSet()
                    projectMenu.onProjects(ids)
                    _listMenu.update { if (it.targetId == null || it.targetId in ids) it else ListMenuState() }
                }
            }
        }
    }

    override fun onIntent(intent: InboxIntent) {
        when (intent) {
            is InboxIntent.OnPageSelected -> _selectedPage.value = intent.index
            InboxIntent.OnTelegramPromoClick -> openTelegramFromPromo()
            InboxIntent.OnTelegramPromoDismiss -> dismissTelegramPromo()
            is InboxIntent.OnTelegramPromoSlotOnScreen -> onTelegramPromoSlotOnScreen(intent.onScreen)
            is InboxIntent.OnQuickAddTextChanged -> {
                _draft.value = _draft.value.copy(text = intent.text)
                if (intent.text.isNotBlank()) captureQuestion?.onTyping()
            }
            is InboxIntent.OnCreateChipAction -> applyCreateChip(intent.action)
            is InboxIntent.OnDue -> dueController.onIntent(intent.due)
            is InboxIntent.OnCaptureRequestChanged -> onCaptureRequestChanged(intent.request)
            InboxIntent.OnQuickAddSubmit -> addTask()

            // Analytics ONLY — raising the dock is the host's job (see InboxRoute).
            //
            // Same EVENT name as the "+" FAB and the inline row before it: it counts "the user reached
            // for the manual create affordance"; only the SOURCE says which one.
            InboxIntent.OnAddTaskRowClick -> analytics.event(
                AnalyticsEvents.Nav.CREATE_FAB_TAPPED,
                mapOf(AnalyticsParams.SOURCE to SOURCE_PINNED_BAR),
            )
            InboxIntent.OnCapturePickerOpen -> _capture.update { it.copy(pickerOpen = true) }
            InboxIntent.OnCapturePickerDismiss -> _capture.update { it.copy(pickerOpen = false) }
            is InboxIntent.OnCaptureTargetSelected -> _capture.update { CaptureState(targetId = intent.checklistId, handedOver = it.handedOver) }
            InboxIntent.OnCaptureDockClosed -> _capture.update { CaptureState(handedOver = it.handedOver) }
            InboxIntent.OnAskGistiClick -> Unit // the route's: the chat belongs to the host
            is InboxIntent.OnDraftHandedToChat -> onDraftHandedToChat(intent.text)
            is InboxIntent.OnDraftHandedOver -> onDraftHandedOver(intent)
            InboxIntent.OnHandedDraftShown -> _capture.update { it.copy(handedOver = null) }

            is InboxIntent.OnProjectLookClick -> openProjectLook(intent.checklistId)
            is InboxIntent.OnProjectColorSelected -> changeProjectLook { it.copy(colorIndex = intent.colorIndex) }
            is InboxIntent.OnProjectEmojiSelected -> changeProjectLook { it.copy(emoji = intent.emoji) }
            InboxIntent.OnProjectLookDismiss -> _listMenu.value = ListMenuState()

            InboxIntent.OnCarryOverMoveAll -> carryOverCard?.moveAllToToday()
            InboxIntent.OnCarryOverChoose -> carryOverCard?.openChooser()
            is InboxIntent.OnCarryOverToggle -> carryOverCard?.toggle(intent.itemId)
            is InboxIntent.OnCarryOverMoveChosen -> carryOverCard?.moveChosen(intent.target)
            InboxIntent.OnCarryOverChooserDismiss -> carryOverCard?.closeChooser()
            InboxIntent.OnCarryOverHide -> carryOverCard?.hideForToday()
            is InboxIntent.OnCarryOverUndo -> carryOverCard?.undo(intent.moves)
            is InboxIntent.OnUndoDeleteCompleted -> projectMenu.undoDeleteCompleted(intent.removed)

            is InboxIntent.OnExampleClick -> onExampleClick(intent.text)
            is InboxIntent.OnProjectStartTapped -> analytics.projectStartTapped(intent.kind, SOURCE_PROJECT_EMPTY)
            // Report BEFORE navigating, and unconditionally. The tap is the fact being measured:
            // if navigation later fails or the user backs straight out, "someone reached for
            // Analyze" still has to be true in the data — that is the whole reason the funnel
            // 31 → 0 was unreadable before this event existed.
            is InboxIntent.OnAiSourceTapped -> {
                analytics.event(
                    AnalyticsEvents.AiEntry.TAPPED,
                    mapOf(
                        AnalyticsParams.DESTINATION to AiEntryDestination.ANALYZE.wire,
                        AnalyticsParams.SOURCE to intent.source.wire,
                        AnalyticsParams.INPUT_TYPE to intent.kind.wire,
                    ),
                )
                navigator.navigateToAnalyzeWithInput(intent.kind, intent.source)
            }
            is InboxIntent.OnTaskCheckedChanged -> setTaskChecked(
                taskId = intent.taskId,
                checked = intent.checked,
                source = if (intent.fromNextCard) SOURCE_NEXT_CARD else SOURCE_INBOX_TAB,
            )
            // A fresh sheet state, not a copy: every sub-surface (note draft, reminder tab, custom
            // picker) belongs to the PREVIOUS task.
            is InboxIntent.OnTaskDetailsClick -> sheet.open(intent.taskId)
            InboxIntent.OnTaskSheetDismiss -> sheet.onAction(ItemSheetAction.Dismiss)
            InboxIntent.OnMovePickerOpen -> sheet.setMovePickerOpen(true)
            InboxIntent.OnMovePickerDismiss -> sheet.setMovePickerOpen(false)
            is InboxIntent.OnMoveToProject -> moveOpenTask(intent.targetChecklistId)
            InboxIntent.OnMoveNewProjectOpen -> sheet.setNewProjectName("")
            is InboxIntent.OnMoveNewProjectNameChanged -> sheet.setNewProjectName(intent.name)
            InboxIntent.OnMoveNewProjectConfirm -> createProjectAndMove()
            InboxIntent.OnMoveNewProjectDismiss -> sheet.setNewProjectName(null)
            InboxIntent.OnToggleImportant -> sheet.onAction(ItemSheetAction.TogglePriority)
            InboxIntent.OnDeleteTask -> sheet.onAction(ItemSheetAction.Delete)

            // ── Item sheet (shared holder — see [sheet]) ─────────────────────────────────
            InboxIntent.OnTaskTextEditStart -> sheet.onAction(ItemSheetAction.TextEditStart)
            is InboxIntent.OnTaskTextDraftChanged -> sheet.onAction(ItemSheetAction.TextDraftChanged(intent.text))
            InboxIntent.OnTaskTextEditConfirm -> sheet.onAction(ItemSheetAction.TextEditConfirm)
            InboxIntent.OnTaskNoteClick -> sheet.onAction(ItemSheetAction.NoteClick)
            is InboxIntent.OnTaskNoteDraftChanged -> sheet.onAction(ItemSheetAction.NoteDraftChanged(intent.text))
            InboxIntent.OnTaskNoteSave -> sheet.onAction(ItemSheetAction.NoteSave)
            InboxIntent.OnTaskNoteDismiss -> sheet.onAction(ItemSheetAction.NoteDismiss)
            InboxIntent.OnTaskReminderClick -> sheet.onAction(ItemSheetAction.ReminderClick)
            is InboxIntent.OnTaskAlarmChanged -> sheet.setAlarmEnabled(intent.enabled)
            is InboxIntent.OnReminderTabSelected -> sheet.onAction(ItemSheetAction.ReminderTabSelected(intent.tab))
            is InboxIntent.OnReminderPresetSelected ->
                sheet.onAction(ItemSheetAction.ReminderPresetSelected(intent.triggerAtMillis))
            InboxIntent.OnReminderRemove -> sheet.onAction(ItemSheetAction.ReminderRemove)
            InboxIntent.OnRepeatRemove -> sheet.onAction(ItemSheetAction.RepeatRemove)
            InboxIntent.OnReminderSheetDismiss -> sheet.onAction(ItemSheetAction.ReminderSheetDismiss)
            is InboxIntent.OnReminderFullScreenToggled ->
                sheet.onAction(ItemSheetAction.ReminderFullScreenToggled(intent.enabled))
            InboxIntent.OnReminderAddToCalendar -> sheet.onAction(ItemSheetAction.ReminderAddToCalendar)
            InboxIntent.OnReminderUpgradeClick -> sheet.onAction(ItemSheetAction.ReminderUpgradeClick)
            is InboxIntent.OnSmartPresetSelected -> sheet.onAction(ItemSheetAction.SmartPresetSelected(intent.config))
            is InboxIntent.OnRepeatIntervalChanged ->
                sheet.onAction(ItemSheetAction.RepeatIntervalChanged(intent.interval))
            is InboxIntent.OnWeekDayToggled -> sheet.onAction(ItemSheetAction.WeekDayToggled(intent.dayNumber))
            is InboxIntent.OnResetChecksToggled -> sheet.onAction(ItemSheetAction.ResetChecksToggled(intent.enabled))
            is InboxIntent.OnRepeatTimeChanged ->
                sheet.onAction(ItemSheetAction.RepeatTimeChanged(intent.hour, intent.minute))
            InboxIntent.OnEndConditionClick -> sheet.onAction(ItemSheetAction.EndConditionClick)
            is InboxIntent.OnEndConditionSelected -> sheet.onAction(ItemSheetAction.EndConditionSelected(intent.condition))
            InboxIntent.OnEndConditionDismiss -> sheet.onAction(ItemSheetAction.EndConditionDismiss)
            InboxIntent.OnRepeatSave -> sheet.onAction(ItemSheetAction.RepeatSave)
            InboxIntent.OnCustomDateRequested -> sheet.onAction(ItemSheetAction.CustomDateRequested)
            is InboxIntent.OnCustomDateSelected -> sheet.onAction(ItemSheetAction.CustomDateSelected(intent.dateMillis))
            is InboxIntent.OnCustomTimeChanged ->
                sheet.onAction(ItemSheetAction.CustomTimeChanged(intent.hour, intent.minute))
            is InboxIntent.OnCustomTimeSelected ->
                sheet.onAction(ItemSheetAction.CustomTimeSelected(intent.hour, intent.minute))
            InboxIntent.OnCustomPickerDismiss -> sheet.onAction(ItemSheetAction.CustomPickerDismiss)

            // ── Notifications-off banner ─────────────────────────────────────────────────
            is InboxIntent.OnNotificationsStatusCheck -> notificationsBanner?.onStatusCheck(intent.settingsRequired)
            is InboxIntent.OnNotificationsBannerCta -> notificationsBanner?.onCta(intent.action)
            is InboxIntent.OnNotificationsBannerPermissionResult -> notificationsBanner?.onPermissionResult(intent.result)
            InboxIntent.OnNotificationsBannerDismiss -> notificationsBanner?.onDismiss()

            // ── Item sheet: notification permission + attachments ────────────────────────
            InboxIntent.OnNotificationPermissionRequested ->
                sheet.onAction(ItemSheetAction.NotificationPermissionRequested)
            is InboxIntent.OnNotificationPermissionResult -> sheet.onAction(
                ItemSheetAction.NotificationPermissionResult(intent.granted, intent.permanentlyDenied, intent.settingsHandoff),
            )
            InboxIntent.OnNotificationPermissionSkip -> sheet.onAction(ItemSheetAction.NotificationPermissionSkip)
            InboxIntent.OnAddImageAttachment -> sheet.onAction(ItemSheetAction.AddImageAttachment)
            InboxIntent.OnAddFileAttachment -> sheet.onAction(ItemSheetAction.AddFileAttachment)
            InboxIntent.OnImagePickerLaunched -> sheet.onAction(ItemSheetAction.ImagePickerLaunched)
            InboxIntent.OnFilePickerLaunched -> sheet.onAction(ItemSheetAction.FilePickerLaunched)
            is InboxIntent.OnAttachmentPicked -> sheet.onAction(
                ItemSheetAction.AttachmentPicked(intent.taskId, intent.sourcePath, intent.fileName, intent.mimeType),
            )
            is InboxIntent.OnAttachmentClick -> sheet.onAction(ItemSheetAction.AttachmentClick(intent.attachmentId))
            InboxIntent.OnAttachmentViewerClose -> sheet.onAction(ItemSheetAction.AttachmentViewerClose)
            is InboxIntent.OnAttachmentDelete -> sheet.onAction(ItemSheetAction.AttachmentDelete(intent.attachmentId))
            is InboxIntent.OnAttachmentOpenExternally ->
                sheet.onAction(ItemSheetAction.AttachmentOpenExternally(intent.attachmentId))
            is InboxIntent.OnOpenProject -> {
                closeSheets()
                _listMenu.value = ListMenuState()
                navigator.navigateToChecklistDetail(intent.checklistId)
            }

            InboxIntent.OnDisplayOptionsClick -> _displayOptionsOpen.value = true
            InboxIntent.OnDisplayOptionsDismiss -> _displayOptionsOpen.value = false

            // Each write goes straight to DataStore and comes back through observeDisplayOptions —
            // the sheet has no local copy to fall out of sync with, and the list re-renders under the
            // open sheet so the change is visible while choosing.
            is InboxIntent.OnLayoutSelected -> persistDisplayOption("layout=${intent.layout}") {
                displayPrefs.setLayout(intent.layout)
            }

            is InboxIntent.OnSortSelected -> persistDisplayOption("sort=${intent.sort}") {
                displayPrefs.setSort(intent.sort)
            }

            is InboxIntent.OnShowCompletedChanged -> persistDisplayOption("showCompleted=${intent.show}") {
                displayPrefs.setShowCompleted(intent.show)
            }

            is InboxIntent.OnGroupByDateChanged -> persistDisplayOption("groupByDate=${intent.group}") {
                displayPrefs.setGroupByDate(intent.group)
            }

            // Stamped with the CURRENT clock rather than with `_now`: the snooze must run from the
            // swipe, and `_now` can be up to a minute stale, which would shorten the window.
            InboxIntent.OnPlanNudgeDismissed -> persistDisplayOption("planNudgeDismissed") {
                displayPrefs.setPlanNudgeDismissedAt(currentTimeMillis())
            }

            InboxIntent.OnRetryLoad -> retryLoad()

            InboxIntent.OnListMenuOpen -> {
                val page = currentPage()
                if (page == null || page.isInbox) {
                    _listMenu.value = ListMenuState(menuOpen = true)
                } else {
                    projectMenu.open(page.checklistId)
                    analytics.event(AnalyticsEvents.DetailUi.OVERFLOW_MENU_OPENED, mapOf(AnalyticsParams.SOURCE to SOURCE_OVERFLOW))
                }
            }
            InboxIntent.OnListMenuDismiss -> _listMenu.value = ListMenuState()
            is InboxIntent.OnProjectMenu -> projectMenu.onAction(intent.action)

            InboxIntent.OnOpenCurrentChecklist -> {
                val page = menuPage()
                if (page == null) {
                    // Cannot happen while the row is reachable, but a silent return would be a dead row.
                    logger.warning(TAG, "open-current skipped: no settled page")
                } else {
                    closeSheets()
                    projectMenu.close()
                    navigator.navigateToChecklistDetail(page.checklistId)
                }
            }

            // Seeded with the name: renaming is almost always an edit of the existing one.
            InboxIntent.OnRenameChecklistClick -> {
                val page = menuPage()
                projectMenu.close()
                _listMenu.value = ListMenuState(targetId = page?.checklistId, renameDraft = page?.title.orEmpty())
            }

            is InboxIntent.OnRenameDraftChanged -> _listMenu.update { it.copy(renameDraft = intent.text) }
            InboxIntent.OnConfirmRenameChecklist -> renameChecklist()
            InboxIntent.OnDismissRenameChecklist -> _listMenu.value = ListMenuState()

            InboxIntent.OnDeleteChecklistClick -> {
                val page = menuPage()
                projectMenu.close()
                _listMenu.value = ListMenuState(targetId = page?.checklistId, deleteConfirmationOpen = true)
            }

            InboxIntent.OnConfirmDeleteChecklist -> deleteChecklist()
            InboxIntent.OnDismissDeleteChecklist -> _listMenu.value = ListMenuState()
        }
    }

    /**
     * Projects one page through the display options: hide completed, then reorder.
     *
     * A projection only — nothing here writes back. [InboxSort.MANUAL] returns the list untouched
     * BECAUSE that is already the stored template order; re-sorting by anything else and persisting
     * it would rewrite the order the detail screen, the widget and MCP all read.
     *
     * `sortedBy`/`sortedByDescending` are stable in Kotlin, so ties inside NAME and PRIORITY keep
     * manual order rather than shuffling between emissions.
     */
    private fun InboxPage.applyDisplayOptions(options: InboxDisplayOptions): InboxPage {
        val visible = if (options.showCompleted) tasks else tasks.filterNot { it.checked }
        val ordered = when (options.sort) {
            InboxSort.MANUAL -> visible
            // Case-insensitive: an A/a split reads as a broken sort, not as a rule.
            InboxSort.NAME -> visible.sortedBy { it.text.lowercase() }
            InboxSort.PRIORITY -> visible.sortedByDescending { it.priority }
        }
        return copy(tasks = ordered)
    }

    /** The page the pager is settled on, clamped exactly as [screenState] clamps it. */
    private fun currentPage(): InboxPage? {
        val pages = _pages.value ?: return null
        return pages.getOrNull(_selectedPage.value.coerceIn(0, (pages.size - 1).coerceAtLeast(0)))
    }

    private fun pageOf(checklistId: Long): InboxPage? = _pages.value?.firstOrNull { it.checklistId == checklistId }

    /** The project the open settings sheet belongs to; without one, the page on screen. */
    private fun menuPage(): InboxPage? {
        val step = projectMenu.step.value ?: return currentPage()
        return pageOf(step.checklistId)
    }

    /** The project the open rename or delete dialog is about. */
    private fun dialogPage(): InboxPage? = _listMenu.value.targetId?.let(::pageOf)

    // ── Writes ───────────────────────────────────────────────────────────────────────────────

    /**
     * Persists one display option, wrapped exactly like every other write in this class.
     *
     * Not a bare `viewModelScope.launch { … }`: [InboxDisplayPrefsRepository] delegates straight to
     * DataStore's `edit {}`, which catches nothing, so an IOException (full disk, corrupted
     * preferences file, OPFS quota on web) escapes into the scope and — on Android — reaches the
     * platform's uncaught handler. Crashing the app on a settings tap is not an acceptable failure
     * mode for a display preference.
     *
     * The message is not optional either: the sheet renders the STORED value, so a write that failed
     * shows up as the radio button snapping back with no explanation.
     *
     * @param description what was being written, for the log line only — never user-facing.
     */
    private fun persistDisplayOption(description: String, write: suspend () -> Unit) {
        viewModelScope.launch {
            runCatching { write() }.onFailure { e ->
                if (e is CancellationException) throw e
                logger.error(TAG, "display option write failed ($description): ${e.message}", e)
                emitMessage(Res.string.error_save_failed)
            }
        }
    }

    /**
     * "Try again" on the error state.
     *
     * Clears the error AND resets the pages to null in the same breath, so the tab goes back to its
     * loading skeleton rather than sitting on the failed screen while the retry runs — a button that
     * changes nothing on screen reads as a button that did not work. [bootstrap] then relaunches
     * both halves of the load; both jobs are cancelled first, so a second tap cannot leave two
     * collectors racing to write `_pages`.
     */
    private fun retryLoad() {
        _loadError.value = null
        _pages.value = null
        bootstrap()
    }

    /** The Home desk's add flow this dock last applied, and the chip it seeded (to take back if untouched). */
    private var captureSeed = CaptureSeed()

    /**
     * The desk's "+ Add for today / tomorrow" borrows this dock (QA 2026-12-10: it opened with
     * "When?" unset, so the task landed undated and never reached the Today tile). Same answer as the
     * day tabs give — a pre-selected chip on the rail, one tap from removal. Idempotent per REQUEST
     * (day + flow id), not per day: a remount of the route does not overwrite a date the user changed,
     * yet a repeat "+ Add for today" seeds again even when this dock never saw the previous flow end
     * (gate review 2026-12-10 — the route leaves composition in the frame the flow ends).
     */
    private fun onCaptureRequestChanged(request: CaptureRequest?) {
        applyCaptureSeed(captureSeed.onRequest(request, _draft.value))
    }

    private fun applyCaptureSeed(result: CaptureSeedResult) {
        captureSeed = result.seed
        _draft.value = result.draft
    }

    /**
     * Applies a capture-dock chip to the draft.
     *
     * Since the due rail shipped, the only chip the dock still routes through here is Important —
     * the date offers go through `DraftDueIntent`, and "Pick time" / "Repeat" are rows of the
     * planner panel, whose sheets this screen now hosts itself. The other branches are kept, with a
     * log rather than a silent `else -> {}`, because [GistiItemCreateAction] is shared with the
     * detail screen and an action arriving here unhandled must not vanish quietly.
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
                logger.warning(TAG, "capture chip $action has no host on the Inbox tab")
        }
    }

    /**
     * Appends the trimmed quick-add text to the project the dock's chip names: the page on screen until
     * the user picks another one ([InboxScreenState.Content.capturePage]).
     */
    private fun addTask() {
        val content = screenState.value as? InboxScreenState.Content ?: return
        val draft = content.draft
        val text = draft.text.trim()
        val page = content.capturePage
        if (text.isEmpty() || page == null) {
            // Defensive only: the Add affordance is disabled while the text is blank, and the screen
            // hides the whole quick-add row while there are no pages, so neither half can normally be
            // reached. Still logged rather than a bare `return` — an invisible drop looks like a freeze.
            logger.warning(TAG, "quick-add skipped: blank=${text.isEmpty()} page=${page?.checklistId}")
            return
        }

        // Resolved ONCE, here, and then both written and reported from the same value. Re-running it
        // for the analytics would let the two answers disagree across a minute boundary — and it is
        // resolved at SEND rather than at the tap because a dock left open across 19:00 would
        // otherwise file a "Tonight" that has already passed.
        val timeZone = TimeZone.currentSystemDefault()
        val now = Clock.System.now()
        val dueOutcome = draft.resolveDueOutcome(now, timeZone)
        // The task is still created — the text is what the user came to capture, and refusing the
        // whole capture over a stale time would cost them the note. But the dropped date is said out
        // loud: a due date that quietly fails to appear is exactly what this rail exists to fix.
        if (dueOutcome.pickedTimeExpired) {
            logger.warning(TAG, "picked due time expired before send — task created without a date")
            emitMessage(Res.string.inbox_reminder_time_in_past)
        }
        val title = if (dueOutcome.dueAtMillis == null) text else draft.titleWithoutDate(smartDateParser, now, timeZone)

        viewModelScope.launch {
            runCatching {
                val checklist = repository.getChecklistById(page.checklistId)
                    ?: error("Checklist ${page.checklistId} not found")
                val fill = repository.getDefaultFillByChecklistId(page.checklistId).first()
                    ?: error("No default fill for checklist ${page.checklistId}")

                // Template item FIRST so the fill row can carry its stable id from birth — the link
                // is what keeps move/delete/edit from having to guess by text later.
                val weekday = checklist.weekdayForNewTask()
                val priority = if (draft.important) 1 else 0
                // Priority rides BOTH halves of the pair: the template feeds the edit screen and the
                // fill feeds every list, and a star on only one of them is the template↔fill desync
                // this domain keeps re-learning (rule `checklist-domain`).
                val templateItem = ChecklistItem(text = title, weekday = weekday, priority = priority)
                // The due fields go through withRepeatRule / withReminderAt, not the constructor:
                // ChecklistFillItem's full parameter list is a PRIVATE constructor (the public one
                // deliberately exposes only the birth fields), so they are applied as explicit
                // transitions — the same two the detail screen's create path applies.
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
                // Persisting the due fields is only half a reminder — without the alarm the row shows
                // a bell that never rings, which is worse than no chip at all. BOTH kinds, because
                // the dock can now stage either one.
                reminderCoordinator.armItem(
                    checklistId = page.checklistId,
                    fillId = fill.id,
                    itemId = fillItem.id,
                    reminderAt = dueOutcome.reminderAt,
                    repeatAt = dueOutcome.repeatFirstTriggerAt,
                )
                // Without the question card, a new user's first capture opens the once-per-install "remind me"
                // sheet for THIS task, unless the dock already gave it a time (the user answered that question).
                val task = ReminderTarget.Item(page.checklistId, fill.id, fillItem.id, title)
                if (captureQuestion == null && dueOutcome.dueAtMillis == null) activationCoordinator.onUserTaskCreated(task)
                task
            }.onSuccess { task ->
                _draft.value = _draft.value.cleared()
                // A desk "+ Add for today" flow stays one: the next capture in the same open dock is
                // for the same day, re-resolved against the clock now (as the Today tab does).
                applyCaptureSeed(captureSeed.reseed(_draft.value))
                // The dock stays open for the next capture, so the rail has to go back to "No date"
                // with it — a planner left expanded would sit over a fresh draft claiming a date it
                // does not have, and would keep the AI source row hidden while it did.
                dueController.reset()
                captureQuestion?.onTaskSaved(task, dueOutcome.dueAtMillis, repeats = dueOutcome.repeatFirstTriggerAt != null)
                analytics.event(
                    AnalyticsEvents.Inbox.QUICK_ADDED,
                    buildMap {
                        put(AnalyticsParams.SOURCE, if (page.isInbox) SOURCE_INBOX else SOURCE_PROJECT)
                        // Read off the value that was actually WRITTEN, not recomputed: a second
                        // resolution here could disagree with the first across a minute boundary and
                        // report a date the task does not carry.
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
            }.onFailure { e ->
                if (e is CancellationException) throw e
                logger.error(TAG, "quick-add failed for checklist ${page.checklistId}: ${e.message}", e)
                emitMessage(Res.string.inbox_task_add_failed)
            }
        }
    }

    /**
     * Mirrors `ChecklistDetailViewModel.updateItemChecked` action for action — deliberately, because
     * in the v2 arm the Inbox is the HOME tab and therefore the app's primary check surface: the
     * CHECKED / UNCHECKED (+ FILL_COMPLETED) events, the alarm cancel, and `autoDeleteCompleted`.
     *
     * The write itself is [ItemCheckWriter] — shared with the Home desk so the two v2 check surfaces
     * cannot drift (FEATURE_SPEC §11.2 "the same write as Inbox").
     */
    private fun setTaskChecked(taskId: String, checked: Boolean, source: String) {
        val page = _pages.value?.pageOf(taskId)
        if (page == null) {
            logger.warning(TAG, "check toggle: task $taskId is on no page")
            emitMessage(Res.string.inbox_task_update_failed)
            return
        }

        viewModelScope.launch {
            runCatching {
                checkWriter.setChecked(
                    checklistId = page.checklistId,
                    fillId = null,
                    itemId = taskId,
                    checked = checked,
                    source = source,
                )
            }.onFailure { e ->
                if (e is CancellationException) throw e
                logger.error(TAG, "check toggle failed for task $taskId: ${e.message}", e)
                // The checkbox springs back on its own (the flow re-emits the stored value), which
                // reads as "my tap did nothing" — the write failure needs to say so out loud.
                emitMessage(Res.string.inbox_task_update_failed)
            }
        }
    }

    /** The shared tick write (see [setTaskChecked]); built from this VM's own collaborators. */
    private val checkWriter = ItemCheckWriter(repository, reminderScheduler, analytics, logger)

    /** The example the draft holds now, so a second example replaces it and the user's own text stays. */
    private var draftExample: String? = null

    private fun onExampleClick(text: String) {
        analytics.event(
            AnalyticsEvents.Nav.CREATE_FAB_TAPPED,
            mapOf(AnalyticsParams.SOURCE to SOURCE_EMPTY_EXAMPLE),
        )
        val draft = _draft.value
        if (draft.text.isBlank() || draft.text == draftExample) {
            draftExample = text
            _draft.value = draft.copy(text = text)
        }
    }

    /** The task of the open sheet with its own page: the page on screen may be another one after a sync. */
    private fun openTaskToMove(): Pair<String, InboxPage>? {
        val taskId = sheet.state.value.taskId
        val page = taskId?.let { _pages.value?.pageOf(it) }
        if (taskId != null && page != null) return taskId to page
        logger.warning(TAG, "move skipped: taskId=$taskId page=${page?.checklistId}")
        emitMessage(Res.string.inbox_task_move_failed)
        return null
    }

    private fun moveOpenTask(targetChecklistId: Long) {
        val (taskId, page) = openTaskToMove() ?: return
        moveTask(taskId, page, targetChecklistId)
    }

    /** "Move to" with no project to move to: the named one is created and takes the task. */
    private fun createProjectAndMove() {
        val name = sheet.state.value.newProjectName?.trim() ?: return
        if (name.isEmpty()) {
            emitMessage(Res.string.inbox_project_name_required)
            return
        }
        if (creatingProject?.isActive == true) {
            logger.info(TAG, "project for a move is already being created")
            return
        }
        val (taskId, page) = openTaskToMove() ?: return
        creatingProject = viewModelScope.launch {
            try {
                if (!getUserLimitsUseCase().first().canCreateChecklist) {
                    // The name stays in its dialog: after the purchase, or a "no", it is one tap from here.
                    navigator.navigateToPaywall(source = PAYWALL_SOURCE_MOVE_NEW_PROJECT)
                    return@launch
                }
                val id = repository.addChecklist(
                    Checklist(name = name, items = emptyList(), separateCompleted = NEW_CHECKLIST_SEPARATE_COMPLETED),
                )
                analytics.event(
                    AnalyticsEvents.Checklist.CREATED,
                    mapOf(
                        AnalyticsParams.SOURCE to ChecklistSource.MANUAL.wire,
                        AnalyticsParams.ITEM_COUNT to 0,
                        AnalyticsParams.LIST_KIND to CreatedListKind.STANDARD.wire,
                    ),
                )
                // Should the move fail, the picker is back and has the new project in it.
                sheet.setNewProjectName(null)
                moveTask(taskId, page, id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG, "project for a move was not created: ${e.message}", e)
                emitMessage(Res.string.inbox_task_move_failed)
            }
        }
    }

    private var creatingProject: Job? = null

    /**
     * Triage: pull the task out of the source checklist and append it to [targetChecklistId].
     *
     * FOUR writes — source fill, source template, target fill, target template — deliberately in ONE
     * coroutine. Splitting them lets a sync push observe half the move and duplicate the task across
     * devices. The moved fill row is REUSED (only its template link and, for a Weekly target, its
     * weekday are repointed) so note, priority, attachments and checked state survive the move
     * instead of being silently dropped.
     *
     * The move ABORTS (no write at all, move-failed message) when the source template row cannot be
     * identified — see the elvis chain below for why an orphan there is worse than a failed move.
     * Unlike [deleteTask], which tolerates the same case: there the user has no other way to get rid
     * of the row, whereas a half-moved task silently ends up in two projects.
     */
    private fun moveTask(taskId: String, sourcePage: InboxPage, targetChecklistId: Long) {
        viewModelScope.launch {
            runCatching {
                val source = repository.getChecklistById(sourcePage.checklistId)
                    ?: error("Source checklist ${sourcePage.checklistId} not found")
                val target = repository.getChecklistById(targetChecklistId)
                    ?: error("Target checklist $targetChecklistId not found")
                val sourceFill = repository.getDefaultFillByChecklistId(sourcePage.checklistId).first()
                    ?: error("No default fill for checklist ${sourcePage.checklistId}")
                val targetFill = repository.getDefaultFillByChecklistId(targetChecklistId).first()
                    ?: error("No default fill for checklist $targetChecklistId")
                val moved = sourceFill.items.firstOrNull { it.id == taskId }
                    ?: error("Task $taskId not found in fill ${sourceFill.id}")

                if (moved.hasActiveReminder) {
                    // Known limitation, logged rather than hidden: the alarm was registered against
                    // the SOURCE fill id, so it still deep-links there until the user re-saves the
                    // reminder from the detail screen. Dropping the reminder instead would be worse.
                    logger.warning(
                        TAG,
                        "moved task $taskId keeps a reminder registered on source fill ${sourceFill.id}",
                    )
                }

                // A Weekly-view target groups its rows by ISO weekday, so a weekday-null row there is
                // rendered by NO day section (see [weekdayFor]). Preserve the day the task already
                // had — a Weekly→Weekly move keeps it — and only fall back to today when it has none.
                val targetWeekday = moved.weekday ?: target.weekdayForNewTask()

                val newTemplateItem = ChecklistItem(
                    text = moved.text,
                    weekday = targetWeekday,
                    priority = moved.priority,
                )
                val movedFillItem = moved
                    .withTemplateItemId(newTemplateItem.id)
                    .withWeekday(targetWeekday)
                val removedTemplateId = moved.templateItemId
                    // Do NOT fall back to deleting by text alone: that would take out a same-text
                    // sibling. Matching a non-folder row of the same text IS the legacy link.
                    ?: source.items.firstOrNull { !it.isFolder && it.text == moved.text }?.id
                    // Nothing matched → abort BEFORE any write. Leaving the orphan is NOT recoverable:
                    // `ChecklistRepositoryImpl.updateChecklist` (the edit-screen save) rebuilds the
                    // default fill FROM the template, so the next save of the source project would
                    // re-materialise the moved task there and it would exist in BOTH projects. Failing
                    // the move keeps both sides consistent and surfaces the move-failed message.
                    ?: error("No template row matches task $taskId in checklist ${source.id}")

                repository.updateFill(sourceFill.copy(items = sourceFill.items.filterNot { it.id == taskId }))
                repository.updateChecklistTemplate(
                    source.copy(items = source.items.filterNot { it.id == removedTemplateId })
                )
                repository.updateFill(targetFill.copy(items = targetFill.items + movedFillItem))
                repository.updateChecklistTemplate(target.copy(items = target.items + newTemplateItem))
            }.onSuccess {
                closeSheets()
                analytics.event(AnalyticsEvents.Inbox.TASK_MOVED)
                emitMessage(Res.string.inbox_task_moved_message)
            }.onFailure { e ->
                if (e is CancellationException) throw e
                logger.error(TAG, "move of task $taskId to $targetChecklistId failed: ${e.message}", e)
                closeSheets()
                emitMessage(Res.string.inbox_task_move_failed)
            }
        }
    }

    // ── Toolbar overflow: whole-checklist actions ────────────────────────────────────────────

    /**
     * Renames the project the dialog was opened for.
     *
     * Guarded against the system Inbox at three layers — the menu is not offered there
     * ([screenState] forces it shut), and [decideRename] re-checks — because the page under an open
     * dialog can change: a sync deleting the project the user is renaming shifts the pager, and
     * without the re-read the confirm would rename whatever slid into the slot.
     *
     * Each outcome of [decideRename] gets its OWN reaction. One branch covering both a blank draft
     * and a vanished target is what told the user "Enter a name" about a name they had entered.
     */
    private fun renameChecklist() {
        val page = dialogPage()
        when (val decision = decideRename(_listMenu.value.renameDraft, page)) {
            RenameDecision.BlankName -> {
                // Blank input is a user action like any other: closing the dialog with no word about
                // it reads as "the app ate my rename". The message names the reason.
                _listMenu.value = ListMenuState()
                emitMessage(Res.string.inbox_project_name_required)
            }

            RenameDecision.InvalidTarget -> {
                // Nothing else records this one: the write never starts, so there is no failed
                // repository call to log later, and the user is only told the rename did not happen.
                logger.warning(
                    TAG,
                    "rename skipped: page=${page?.checklistId} isInbox=${page?.isInbox}",
                )
                _listMenu.value = ListMenuState()
                emitMessage(Res.string.inbox_checklist_rename_failed)
            }

            // Nothing to write and nothing went wrong — just close the dialog.
            RenameDecision.Unchanged -> _listMenu.value = ListMenuState()

            is RenameDecision.Rename -> viewModelScope.launch {
                runCatching {
                    val checklist = repository.getChecklistById(decision.checklistId)
                        ?: error("Checklist ${decision.checklistId} not found")
                    // updateChecklist, not updateChecklistTemplate: the name lives on the checklist
                    // ROW, and the template writer only carries the item list — it would drop the
                    // rename.
                    repository.updateChecklist(checklist.copy(name = decision.name))
                }.onSuccess {
                    _listMenu.value = ListMenuState()
                    // No snackbar: the toolbar title is the confirmation, and it updates in the same
                    // frame. A message on top of a visible change is noise.
                }.onFailure { e ->
                    if (e is CancellationException) throw e
                    logger.error(
                        TAG,
                        "rename of checklist ${decision.checklistId} failed: ${e.message}",
                        e,
                    )
                    _listMenu.value = ListMenuState()
                    emitMessage(Res.string.inbox_checklist_rename_failed)
                }
            }
        }
    }

    /**
     * Deletes the project the dialog was opened for, alarms first.
     *
     * The two `cancel*` calls are not optional bookkeeping: alarms are held by the platform
     * scheduler keyed on the checklist id, so deleting the row without cancelling leaves a reminder
     * that still fires and deep-links into a checklist that no longer exists. Same order as
     * `ChecklistDetailViewModel.deleteChecklist`.
     *
     * No navigation afterwards — unlike the detail screen, the user is standing on a pager that
     * simply loses a page; [screenState] clamps the index and the anchor in the UI re-anchors.
     */
    private fun deleteChecklist() {
        val page = dialogPage()
        if (page == null || page.isInbox) {
            logger.warning(TAG, "checklist delete skipped: page=${page?.checklistId} isInbox=${page?.isInbox}")
            _listMenu.value = ListMenuState()
            // The user has already confirmed a destructive action in a dialog; closing it with
            // nothing deleted and nothing said reads as "it worked" until they notice the checklist
            // is still there.
            emitMessage(Res.string.inbox_checklist_delete_failed)
            return
        }

        viewModelScope.launch {
            runCatching {
                val checklist = repository.getChecklistById(page.checklistId)
                    ?: error("Checklist ${page.checklistId} not found")
                menuWriter.deleteProject(checklist, itemCount = page.tasks.size, source = SOURCE_OVERFLOW)
            }.onSuccess {
                _listMenu.value = ListMenuState()
                emitMessage(Res.string.inbox_checklist_deleted_message)
            }.onFailure { e ->
                if (e is CancellationException) throw e
                logger.error(TAG, "delete of checklist ${page.checklistId} failed: ${e.message}", e)
                _listMenu.value = ListMenuState()
                emitMessage(Res.string.inbox_checklist_delete_failed)
            }
        }
    }

    // ── Helpers ──────────────────────────────────────────────────────────────────────────────

    private fun closeSheets() {
        sheet.close()
    }

    /**
     * Goes after what the dock already holds, and brings its star and its date; a date the dock has already wins. The
     * host asks until the dock shows the text, so the same request again is a no-op: told by the request itself, for
     * "Buy milk" is inside "Buy milk and bread" too.
     */
    private fun onDraftHandedOver(request: InboxIntent.OnDraftHandedOver) {
        if (_capture.value.handedOver == request) return
        val now = Clock.System.now()
        val timeZone = TimeZone.currentSystemDefault()
        val plain = TaskDraft(text = request.text)
        val withChips = request.chips?.let { plain.withChipsFromWire(it, now, timeZone) }
        if (request.chips != null && withChips == null) logger.warning(TAG, "chips of the handed over task are unreadable, only its text is used")
        val handed = withChips ?: plain
        val current = _draft.value
        _draft.value = if (current.text.isBlank()) handed else current.joinedWith(handed, hasOwnDate = current.hasDate(now, timeZone))
        // After the draft: whoever sees the mark finds the text in the draft.
        _capture.update { it.copy(handedOver = request) }
    }

    /** Read from the text here and now: the staged date is a moment behind the typing. */
    private fun TaskDraft.hasDate(now: Instant, timeZone: TimeZone): Boolean {
        if (reminderPreset != null || repeat != null) return true
        if (dueDismissed) return false
        // A repeat in the words is not taken by the dock, so it is no date of its own.
        return smartDateParser.parse(text, now.toEpochMilliseconds(), timeZone)?.let { it.repeatRule == null } == true
    }

    private fun TaskDraft.joinedWith(handed: TaskDraft, hasOwnDate: Boolean): TaskDraft {
        val joined = copy(
            // A copy left on disk comes back once more: the very same task is not written twice.
            text = if (text.trim() == handed.text.trim()) text else joinDictation(text, handed.text),
            important = important || handed.important,
        )
        val bringsDate = handed.reminderPreset != null || handed.repeat != null || handed.dueDismissed
        if (hasOwnDate || !bringsDate) return joined
        return joined.copy(
            reminderPreset = handed.reminderPreset,
            reminderAt = handed.reminderAt,
            repeat = handed.repeat,
            dueDismissed = handed.dueDismissed,
        )
    }

    /** The chat took the draft. Text typed since then is the user's next thought and stays. */
    private fun onDraftHandedToChat(text: String) {
        if (_draft.value.text.trim() != text.trim()) return
        _draft.value = _draft.value.cleared()
        applyCaptureSeed(captureSeed.reseed(_draft.value))
        dueController.reset()
    }

    private fun openProjectLook(checklistId: Long?) {
        val page = if (checklistId == null) menuPage() else pageOf(checklistId)
        projectMenu.close()
        if (page == null || page.isInbox) {
            logger.warning(TAG, "project look skipped: page=${page?.checklistId} isInbox=${page?.isInbox}")
            return
        }
        _listMenu.value = ListMenuState(look = ProjectLookUi(page.checklistId, page.title, page.colorIndex, page.emoji))
    }

    /** Written at once, the sheet has no Save. A failed write puts the previous mark back. */
    private fun changeProjectLook(change: (ProjectLookUi) -> ProjectLookUi) {
        val before = _listMenu.value.look ?: return
        val after = change(before)
        _listMenu.update { it.copy(look = after) }
        viewModelScope.launch {
            try {
                // In order: two quick taps must not land the other way round.
                lookWrites.withLock { repository.updateChecklistAppearance(after.checklistId, after.colorIndex, after.emoji) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG, "project look of ${after.checklistId} not saved: ${e.message}", e)
                _listMenu.update { if (it.look == after) it.copy(look = before) else it }
                emitMessage(Res.string.project_look_failed)
            }
        }
    }

    private fun emitMoved(target: CarryOverTarget, moves: List<CarryOverMove>) {
        viewModelScope.launch {
            val text = getString(
                when (target) {
                    CarryOverTarget.Today -> Res.string.carry_over_moved_today
                    CarryOverTarget.Tomorrow -> Res.string.carry_over_moved_tomorrow
                    CarryOverTarget.Someday -> Res.string.carry_over_moved_someday
                },
            )
            val undo = getString(Res.string.undo)
            _sideEffect.subscriptionCount.first { it > 0 }
            _sideEffect.emit(InboxSideEffect.ShowMoved(text, undo, moves))
        }
    }

    private fun emitCompletedDeleted(removed: RemovedTasks, projectName: String) {
        viewModelScope.launch {
            val text = getString(Res.string.chat_dispatch_completed_items_removed, removed.count.toString(), projectName)
            val undo = getString(Res.string.undo)
            _sideEffect.subscriptionCount.first { it > 0 }
            _sideEffect.emit(InboxSideEffect.ShowMessage(text, undo, InboxIntent.OnUndoDeleteCompleted(removed)))
        }
    }

    /** Resolves [resource] off the UI thread and pushes it to the screen's snackbar host. */
    private fun emitMessage(resource: StringResource) = emitFormatted(resource, emptyList())

    private fun emitAttachmentLimit(freeLimit: Int) {
        viewModelScope.launch {
            val text = getPluralString(Res.plurals.attachment_premium_limit_reached_snackbar, freeLimit, freeLimit)
            _sideEffect.emit(InboxSideEffect.ShowMessage(text))
        }
    }

    private fun emitFormatted(resource: StringResource, args: List<Any>) {
        viewModelScope.launch {
            val text = getString(resource, *args.toTypedArray())
            // A MutableSharedFlow with no replay DROPS emissions while nobody collects, and one
            // message is produced from `init` — the ensureInbox failure — which can beat the screen's
            // collector to the channel. Waiting for the first subscriber makes that message
            // undroppable without replaying stale ones to every later collector.
            _sideEffect.subscriptionCount.first { it > 0 }
            _sideEffect.emit(InboxSideEffect.ShowMessage(text))
        }
    }

    /**
     * Projects one checklist + its default fill into a pager page.
     *
     * FOLDER template nodes are mirrored into the fill like any other row (see
     * `ChecklistRepositoryImpl.addChecklist`), so they are filtered out here — the Inbox is a flat
     * task list and a folder rendered as a checkable task would be nonsense.
     */
    private fun Checklist.toPage(fill: ChecklistFill?): InboxPage {
        val folderTemplateIds = items.filter { it.isFolder }.map { it.id }.toSet()
        return InboxPage(
            checklistId = id,
            title = name,
            isInbox = isInbox,
            tasks = fill?.items.orEmpty()
                .filterNot { item -> item.templateItemId?.let { it in folderTemplateIds } == true }
                .map(::InboxTask),
            colorIndex = colorIndex,
            emoji = emoji,
            menu = ProjectMenuSettings(
                separateCompleted = separateCompleted,
                autoDeleteCompleted = autoDeleteCompleted,
                foldersEnabled = foldersEnabled,
                weekly = viewMode == ChecklistViewMode.Weekly,
                completedCount = fill?.items.orEmpty().count { it.isDoneForGood() },
            ),
        )
    }

    private companion object {
        /** Wire values of [AnalyticsParams.SOURCE] on `inbox_quick_added`. */
        const val SOURCE_INBOX = "inbox"
        const val SOURCE_PROJECT = "project"

        /**
         * How often the tab's clock advances.
         *
         * One minute, because that is the resolution the UI shows: reminders are minute-precision,
         * so a shorter tick repaints for a change nobody can see, and a longer one leaves a task
         * sitting under "Today" after its time has visibly gone.
         */
        const val CLOCK_TICK_MILLIS = 60_000L

        /** How long a swipe hides the plan-your-day invitation. 24 hours. */
        const val PLAN_NUDGE_SNOOZE_MILLIS = 24L * 60L * 60L * 1000L

        /** [NotificationsBannerSession.claimShownEvent] key: `telegram_promo_shown` once per session. */
        const val TELEGRAM_PROMO_SESSION_KEY = "telegram_promo_inbox"

        /** Paywall attribution for the locked banner inside the item reminder sheet. */
        const val PAYWALL_SOURCE_MOVE_NEW_PROJECT = "inbox_move_checklist_limit"
        const val PAYWALL_SOURCE_ITEM_REMINDER = "inbox_item_reminder_limit"

        /**
         * Paywall attribution for the locked banner behind the capture dock's Repeat control.
         *
         * Its own value, not [PAYWALL_SOURCE_ITEM_REMINDER]: the two are different moments in the
         * product — one is a user editing a task that exists, the other one composing a task that
         * does not — and folding them into one string would make the dock's contribution to the
         * paywall funnel unreadable, which is exactly why `paywall_opened` carries a source at all.
         */
        const val PAYWALL_SOURCE_DOCK_REPEAT = "inbox_capture_repeat_limit"

        /** Paywall attribution for "Fill checklist" of a project page at the free limit of fills. */
        const val PAYWALL_SOURCE_FILL_LIMIT = "inbox_fill_limit"

        /** `source` of what was done from the project's settings sheet here. */
        const val SOURCE_OVERFLOW = "inbox_overflow"

        /** Paywall attribution for the "stayed from yesterday" card when its tasks need more free reminders. */
        const val PAYWALL_SOURCE_CARRY_OVER = "carry_over_reminder_limit"

        /**
         * Stamped on every emit this screen shares with the control arm (`item_checked`,
         * `item_unchecked`, `item_auto_deleted`, `fill_completed`).
         *
         * Two jobs, and both matter:
         *  * analytics keeps receiving the events, so checks performed here are comparable with the
         *    control arm's — omitting them would make the treatment arm look less engaged;
         *  * `CsatManager` skips them when SCORING, because this tab performs the same actions one
         *    screen earlier than control, and a faster-accumulating score would make the survey (and
         *    the Play in-app review behind it) fire at different rates in the two arms.
         *
         * Applied for EVERY page of the pager, project pages included: the cheapness comes from the
         * tab being the home screen, not from which checklist the row belongs to.
         */
        const val SOURCE_INBOX_TAB = "inbox_tab"

        /**
         * Wire value of [AnalyticsParams.SOURCE] on `nav_create_fab_tapped` since adding moved to the
         * bottom plate. Before: `"fab"`, then `"inline_row"`; old values are never reused.
         *
         * Duplicated as a literal in `TodayViewModel` (the Calendar tab lost the same FAB and reports
         * the same source); a shared constant would have to live in `core:common:api` next to the
         * event name, which is where it belongs if a third surface ever appears.
         */
        const val SOURCE_PINNED_BAR = "pinned_bar"

        /** `nav_create_fab_tapped` from an example row of the empty Inbox. */
        const val SOURCE_EMPTY_EXAMPLE = "empty_example"

        /** `item_checked` from the next-task card, beside [SOURCE_INBOX_TAB] for a row. */
        const val SOURCE_NEXT_CARD = "inbox_next_card"

        /** `ai_entry_tapped` from an empty project page. */
        const val SOURCE_PROJECT_EMPTY = "project_empty"
    }
}

/** The app's [CarryOverSource]; [source] is the reminder events' `source`. */
internal fun CarryOverUseCase.asSource(source: String = "carry_over"): CarryOverSource = object : CarryOverSource {
    override fun observe(now: Instant) = observeStayedFromYesterday(now)
    override suspend fun fits(
        tasks: List<TodayReminderInfo.ItemLevel>,
        target: CarryOverTarget,
        canAddReminder: suspend (activeCount: Int) -> Boolean,
    ) = fitsReminderLimit(tasks.associateWith { target }, canAddReminder = canAddReminder)
    override suspend fun move(tasks: List<TodayReminderInfo.ItemLevel>, target: CarryOverTarget) =
        move(tasks, target, source)
    override suspend fun undo(moves: List<CarryOverMove>) = undo(moves, source)
}

/**
 * What confirming the rename dialog should do. One value per outcome, because the three ways it can
 * fail need three different reactions and merging any two of them lies to the user — the shipped
 * version reported "Enter a name" when the name was fine and the TARGET had gone.
 *
 * Extracted from [InboxViewModel] rather than inlined so the distinction is pinned by a test: the
 * ViewModel itself cannot be built on a JVM host (its `init` resolves the Inbox title through
 * Compose Resources), so a guard left inside it is unreachable from `commonTest`.
 */
internal sealed interface RenameDecision {
    /** The user's own input is empty or whitespace — actionable, and their doing. */
    data object BlankName : RenameDecision

    /**
     * The input was fine and there is nothing to apply it to: no settled page, or the system Inbox
     * (which has no rename) slid into the slot while the dialog was open — a sync deleting the
     * project being renamed shifts the whole pager.
     */
    data object InvalidTarget : RenameDecision

    /** Same name as before. Not a failure: close the dialog and write nothing. */
    data object Unchanged : RenameDecision

    /** @param name already trimmed — the stored name must not carry the user's stray spaces. */
    data class Rename(val checklistId: Long, val name: String) : RenameDecision
}

internal fun decideRename(draft: String?, page: InboxPage?): RenameDecision {
    val trimmed = draft?.trim()
    // Blank first: with no name to apply, WHICH page is selected cannot matter, and "Enter a name"
    // is the one message the user can act on.
    if (trimmed.isNullOrEmpty()) return RenameDecision.BlankName
    if (page == null || page.isInbox) return RenameDecision.InvalidTarget
    if (trimmed == page.title) return RenameDecision.Unchanged
    return RenameDecision.Rename(checklistId = page.checklistId, name = trimmed)
}

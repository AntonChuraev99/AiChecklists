package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.inbox_checklist_name
import androidx.lifecycle.viewModelScope
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AppViewModel
import com.antonchuraev.homesearchchecklist.core.common.api.currentTimeMillis
import com.antonchuraev.homesearchchecklist.core.common.api.DeskLandingItem
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.DeskLayoutSnapshot
import com.antonchuraev.homesearchchecklist.feature.checklist.data.sync.DeskSyncEvent
import com.antonchuraev.homesearchchecklist.core.datastore.api.DeskPrefsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.HomeOffer
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.desk.StarterTemplate
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.desk.StarterTemplateCatalog
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.CompletedItemsRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder.ReminderCoordinator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.epochDayOf
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemCheckWriter
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.OptimisticTicks
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.tickKey
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import org.jetbrains.compose.resources.getString
import kotlin.coroutines.cancellation.CancellationException
import com.antonchuraev.homesearchchecklist.feature.home.presentation.hints.HomeHintId
import com.antonchuraev.homesearchchecklist.core.common.api.NotificationPermissionSource
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.ChecklistSource
import com.antonchuraev.homesearchchecklist.core.common.api.CreatedListKind
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.NEW_CHECKLIST_SEPARATE_COMPLETED
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.CompletedFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiDraftWidget
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiRecipe
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiRequestData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiStudioController
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiStudioHost
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiStudioState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.aiCompletedSince
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.deskAiStudioUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemSheetAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemSheetController
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemSheetHostConfig
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemSheetRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemSheetProject
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemSheetUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.CaptureQuestionHolder
import com.antonchuraev.homesearchchecklist.feature.home.presentation.withDefaultFills
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.UserLimits

/**
 * The Home desk (FEATURE_SPEC §4–§8). Reads the stored layout (Room, [DeskRepository]) and every live
 * list's data, derives the desk through the pure [buildDeskView], and turns edit intents into
 * single-transaction ops with a per-op Undo (§7).
 *
 * Navigation stays out of here: every "open" is a [DeskSideEffect] the Route maps to the navigator or
 * to the shell.
 */
/** A new desk keeps the two places for an own widget back until its fourth task (or first edit). */
internal const val NEW_DESK_AI_ENTRY_TASKS = 4

@OptIn(ExperimentalCoroutinesApi::class)
class DeskViewModel(
    private val deskRepository: DeskRepository,
    private val checklistRepository: ChecklistRepository,
    private val completedItems: CompletedItemsRepository,
    private val deskPrefs: DeskPrefsRepository,
    private val homeView: HomeViewHolder,
    private val reminderScheduler: ChecklistReminderScheduler,
    private val analytics: AnalyticsTracker,
    private val logger: AppLogger,
    private val templateCatalog: StarterTemplateCatalog? = null,
    private val clock: () -> Long = ::currentTimeMillis,
    private val timeZone: () -> TimeZone = { TimeZone.currentSystemDefault() },
    private val deps: DeskViewModelDeps = DeskViewModelDeps(),
    // Compose Resources' suspend getString is not resolvable in a plain JVM test; injectable for that.
    private val resolveInboxTitle: suspend () -> String = { getString(Res.string.inbox_checklist_name) },
) : AppViewModel<DeskScreenState, DeskIntent, DeskSideEffect>() {

    private val checkWriter = ItemCheckWriter(checklistRepository, reminderScheduler, analytics, logger, clock)
    private val reminderCoordinator = ReminderCoordinator(checklistRepository, reminderScheduler)

    val captureQuestion: CaptureQuestionHolder? get() = deps.captureQuestion

    /** Desk-local UI the ViewModel owns (edit mode, snackbar, ghost, list picker). */
    private data class Ui(
        val editMode: DeskEditMode? = null,
        val snackbar: DeskSnackbar? = null,
        val ghost: DeskGhost? = null,
        val listPicker: DeskListPicker? = null,
        val materializing: Set<Long> = emptySet(),
        /** The 150 ms skeleton delay elapsed while still loading. */
        val skeletonDue: Boolean = false,
        /** The first seed could not be written: Error + Retry instead of an endless Loading. */
        val seedFailed: Boolean = false,
        val revealTileId: Long? = null,
        val highlightItemId: String? = null,
        val pinOffer: Boolean = false,
        /** This device's desk was seeded as a new desk; null until read. */
        val newDesk: Boolean? = null,
    )

    /** What an op's Undo puts back: a desk op's raw rows, or the layout an account restore replaced. */
    private sealed interface UndoAction {
        data class Raw(val snapshot: DeskRawSnapshot) : UndoAction
        data class Account(val snapshot: DeskLayoutSnapshot) : UndoAction
        data class ItemAdded(val item: DeskLandingItem) : UndoAction
    }

    private data class Data(
        val layout: DeskLayout,
        val lists: List<DeskListData>,
        /** The stream of done items since [doneSince]. */
        val done: List<CompletedFillItem>,
        val doneSince: Long,
        val boundFills: Map<Long, ChecklistFill>,
        val firstTickDone: Boolean,
        /** Ticks as far back as the AI widgets on the desk and in the making count them; null = none counts any. */
        val aiDone: List<CompletedFillItem> = emptyList(),
        val aiDoneSince: Long? = null,
    )

    private val _ui = MutableStateFlow(Ui())
    private val _now = MutableStateFlow(clock())
    private val _density = MutableStateFlow(DeskDensity.Regular)
    private val _templates = MutableStateFlow<Map<String, StarterTemplate>>(emptyMap())
    private val _retry = MutableStateFlow(0)
    private var inboxTitle: String = ""

    private val _sideEffect = MutableSharedFlow<DeskSideEffect>(extraBufferCapacity = 16)
    val sideEffect: SharedFlow<DeskSideEffect> = _sideEffect.asSharedFlow()

    /** Last stored layout and last derived view — what ops start from (never a stale UI copy). */
    private var latestLayout: DeskLayout? = null
    private var latestView: DeskView? = null
    private var latestLists: List<DeskListData> = emptyList()

    private val opMutex = Mutex()
    private var opCounter = 0L
    private var undo: Pair<Long, UndoAction>? = null
    private var editOpCount = 0
    private var ghostJob: Job? = null
    private var tickerJob: Job? = null

    /** The desk is on screen: between Started and Stopped. */
    private val onScreen = MutableStateFlow(false)

    /** [onScreen], or always true for a ViewModel that is only created on a visit. */
    private val takesNews: Flow<Boolean> = if (deps.waitsForVisit) onScreen else flowOf(true)

    private var visitsInThisViewModel = 0

    private val tickChanges = MutableStateFlow(0)

    /** Ticks on the tiles and in the sheet that the database has not shown yet, keyed by [tickKey]. */
    private val ticks = OptimisticTicks(isStored = ::isTickStored, redraw = { tickChanges.value++ })

    // ─── Item sheet (FEATURE_SPEC §8 state S) ───────────────────────────────

    private val _userLimits = MutableStateFlow<UserLimits?>(null)

    /** The row the sheet is open over, and that row as last read from its OWN fill (null = loading). */
    private val _sheetTarget = MutableStateFlow<DeskItemSheetTarget?>(null)
    private val _sheetItem = MutableStateFlow<ChecklistFillItem?>(null)
    private var sheetJob: Job? = null

    /** "Change time" on the Next-reminder tile: open the reminder surface once the row is loaded. */
    private var sheetReminderPending = false

    /**
     * The SAME holder the Inbox runs ([ItemSheetController]) — reminder, note, rename, attachments,
     * priority and delete behave identically on both surfaces. The desk resolves the row from the
     * target's own fill (a bound tile can show a non-default fill; a "done today" row any fill).
     */
    private val sheet = ItemSheetController(
        scope = viewModelScope,
        repository = checklistRepository,
        reminderScheduler = reminderScheduler,
        analytics = analytics,
        logger = logger,
        attachmentStorage = deps.itemSheet.attachmentStorage ?: UnavailableAttachmentStorage,
        calendarEventLauncher = deps.itemSheet.calendarEventLauncher ?: UnavailableCalendarLauncher,
        config = ItemSheetHostConfig(
            tag = TAG,
            analyticsSource = ANALYTICS_SOURCE_DESK,
            permissionSource = NotificationPermissionSource.ITEM_REMINDER,
            deletedEvent = null,
        ),
        userLimits = { _userLimits.value },
        rows = { itemId ->
            val target = _sheetTarget.value
            val item = _sheetItem.value
            if (target != null && item != null && item.id == itemId) ItemSheetRow(target.checklistId, target.fillId, item) else null
        },
        onMessage = { emit(DeskSideEffect.ShowSheetMessage(it)) },
        onAttachmentLimit = { emit(DeskSideEffect.ShowAttachmentLimit(it)) },
        reminderCoordinator = reminderCoordinator,
        onOpenAttachment = { path, mimeType -> emit(DeskSideEffect.OpenAttachmentExternally(path, mimeType)) },
        onUpgradeClick = { emit(DeskSideEffect.OpenPaywall(PAYWALL_SOURCE_ITEM_REMINDER)) },
        exactAlarm = deps.itemSheet.exactAlarm,
        fullScreenAsk = deps.itemSheet.fullScreenAsk,
    )

    private val itemSheetUiFlow: Flow<Pair<DeskItemSheetTarget?, ItemSheetUi?>> =
        combine(_sheetTarget, _sheetItem, sheet.state, _userLimits, tickChanges) { target, item, state, limits, _ ->
            val ui = if (target != null && item != null && state.taskId == target.fillItemId) {
                state.toUi(ticks.over(tickKey(target.fillId, item.id), item), limits)
            } else {
                null
            }
            target to ui
        }

    // ─── AI widget (ai-widget FEATURE_SPEC §2) ──────────────────────────────

    /** The op that put the last AI widget on the desk: its Undo gives the draft back. */
    private var aiKeepOp: Long? = null

    /** null while making AI widgets is not available here. */
    private val ai: DeskAiStudioController? = deps.ai?.takeIf { it.available }?.let { aiDeps ->
        DeskAiStudioController(
            scope = viewModelScope,
            deps = aiDeps,
            host = AiHost(),
            analytics = analytics,
            logger = logger,
            clock = clock,
            savedState = deps.savedState,
        )
    }

    private val aiStateFlow: Flow<DeskAiStudioState?> = ai?.state ?: flowOf(null)

    /** The completions the AI widgets need, with the instant they start at; null = no widget counts any. */
    private fun aiCompletions(layouts: Flow<DeskLayout>): Flow<Pair<Long?, List<CompletedFillItem>>> {
        val recipes: Flow<List<DeskAiRecipe>> = combine(layouts, aiStateFlow) { layout, studio ->
            layout.placements.mapNotNull { it.recipe } + listOfNotNull(studio?.draft?.widget?.recipe)
        }.distinctUntilChanged()
        return combine(recipes, _now.map { startOfDay(it) }.distinctUntilChanged()) { all, day ->
            all.mapNotNull { aiCompletedSince(it, day, timeZone()) }.minOrNull()
        }.distinctUntilChanged().flatMapLatest { since ->
            if (since == null) flowOf(null to emptyList()) else completedItems.observeItemsCompletedSince(since).map { since to it }
        }
    }

    private val listsFlow: Flow<List<DeskListData>> = checklistRepository.checklists.withDefaultFills(checklistRepository)
        .map { (lists, fills) -> lists.map { DeskListData(it, fills[it.id]) } }

    /** `null` = the read failed (logged) → Error + Retry; a retry re-subscribes everything. */
    private val dataFlow: Flow<Data?> = _retry.flatMapLatest {
        val layoutFlow = deskRepository.observeLayout().onEach { latestLayout = it }
        val completedFlow = _now.map { startOfDay(it) }.distinctUntilChanged()
            .flatMapLatest { since -> completedItems.observeItemsCompletedSince(since).map { since to it } }
        val boundFillsFlow = layoutFlow
            .map { layout -> layout.placements.mapNotNull { (it.binding as? DeskTileBinding.Checklist)?.takeIf { b -> b.fillId != null }?.checklistId }.toSet() }
            .distinctUntilChanged()
            .flatMapLatest { ids ->
                if (ids.isEmpty()) {
                    flowOf(emptyMap())
                } else {
                    combine(ids.map { checklistRepository.getFillsByChecklistId(it) }) { arrays ->
                        arrays.flatMap { it }.associateBy { it.id }
                    }
                }
            }
        combine(layoutFlow, listsFlow, completedFlow, boundFillsFlow, deskPrefs.firstTickDone) { layout, lists, (since, completed), bound, firstTick ->
            latestLists = lists
            Data(
                layout = layout,
                lists = lists,
                done = completed,
                doneSince = since,
                boundFills = bound,
                firstTickDone = firstTick,
            )
        }.combine(aiCompletions(layoutFlow)) { data, (since, stream) ->
            if (since == null) data else data.copy(aiDone = stream, aiDoneSince = since)
        }.map<Data, Data?> { it }
            .catch { e ->
                logger.error(TAG, "desk data stream failed: ${e.message}", e)
                emit(null)
            }
    }

    /**
     * The last data the desk rendered. A return after the 5 s sharing window restarts the upstream;
     * starting it from LOADING again collapsed the desk to its header for a frame, which clamped the
     * restored scroll to 0 (QA 2026-12-10 frame 40). It starts from what was on screen instead.
     */
    private var lastData: Data? = null

    /**
     * The Home tab keeps the desk built beside the list, so it hears of every write there. While nobody sees it, the
     * new data waits: a tick writes twice, and neither must cost a frame of the list's own answer to the tap. Opening
     * the desk ends the wait. The first data is never held.
     */
    private fun Flow<Data?>.heldWhileHidden(): Flow<Data?> = if (!deps.waitsForVisit) this else transformLatest { data ->
        if (lastData != null && !onScreen.value) withTimeoutOrNull(HIDDEN_DATA_DELAY_MILLIS) { onScreen.first { it } }
        emit(data)
    }

    /** A tick is stored once every place the desk reads it from says so. */
    private fun isTickStored(key: String, checked: Boolean): Boolean {
        val data = lastData ?: return false
        val inSheet = _sheetItem.value?.takeIf { tickKey(_sheetTarget.value?.fillId, it.id) == key }
        if (inSheet != null && inSheet.checked != checked) return false
        val fill = (data.lists.mapNotNull { it.defaultFill } + data.boundFills.values).firstOrNull { fill -> fill.items.any { tickKey(fill.id, it.id) == key } }
        if (fill != null && fill.items.first { tickKey(fill.id, it.id) == key }.checked != checked) return false
        // Gone (deleted by its list) or in its default fill: no other source answers for it.
        if (fill?.isDefault == true || data.lists.any { key.startsWith(tickKey(it.defaultFill?.id, "")) }) return true
        return data.done.any { tickKey(it.fillId, it.item.id) == key } == checked
    }

    /** What the tiles are built from: the stored data with the [ticks] over it. */
    private class Drawn(
        val lists: List<DeskListData>,
        val boundFills: Map<Long, ChecklistFill>,
        val completed: List<DeskTask>,
        val aiCompleted: List<DeskTask>,
    )

    private var drawnFrom: Triple<Data, Int, String>? = null
    private var lastDrawn: Drawn? = null

    private fun drawn(data: Data): Drawn {
        val version = tickChanges.value
        lastDrawn?.takeIf { drawnFrom?.let { (from, at, title) -> from === data && at == version && title == inboxTitle } == true }?.let { return it }
        val lists = if (ticks.keys.isEmpty()) data.lists else data.lists.map { it.copy(defaultFill = it.defaultFill?.ticked()) }
        val bound = if (ticks.keys.isEmpty()) data.boundFills else data.boundFills.mapValues { it.value.ticked() }
        return Drawn(
            lists = lists,
            boundFills = bound,
            completed = completedTasks(lists, data.done.ticked(bound), data.doneSince, inboxTitle),
            aiCompleted = data.aiDoneSince?.let { completedTasks(lists, data.aiDone.ticked(bound), it, inboxTitle) }.orEmpty(),
        ).also {
            lastDrawn = it
            drawnFrom = Triple(data, version, inboxTitle)
        }
    }

    private fun ChecklistFill.ticked(): ChecklistFill = copy(items = items.map { ticks.over(tickKey(id, it.id), it) })

    /** [bound] are ticked already: a row done there joins the stream before the stream knows. */
    private fun List<CompletedFillItem>.ticked(bound: Map<Long, ChecklistFill>): List<CompletedFillItem> {
        if (ticks.keys.isEmpty()) return this
        val known = mapTo(HashSet()) { tickKey(it.fillId, it.item.id) }
        val joined = bound.values.flatMap { fill ->
            fill.items.filter { tickKey(fill.id, it.id).let { key -> ticks.shownAs(key) == true && key !in known } }
                .mapNotNull { item -> item.completedAt?.let { CompletedFillItem(fill.checklistId, fill.id, fill.isDefault, item, it) } }
        }
        return filterNot { ticks.shownAs(tickKey(it.fillId, it.item.id)) == false } + joined
    }

    private var viewInput: DeskViewInput? = null

    /** The view of [input], counted again only when the input changed: a sheet, a snackbar or a typed word is not part of it. */
    private fun viewOf(input: DeskViewInput): DeskView {
        latestView?.takeIf { input == viewInput }?.let { return it }
        return buildDeskView(input).also {
            latestView = it
            viewInput = input
        }
    }

    override val screenState: StateFlow<DeskScreenState> = combine(
        dataFlow.heldWhileHidden()
            .onEach {
                if (it != null) {
                    lastData = it
                    ticks.onStored()
                }
            }
            .onStart { emit(lastData ?: LOADING) }
            .combine(tickChanges) { data, _ -> data },
        _now,
        _density,
        combine(_ui, itemSheetUiFlow, aiStateFlow) { ui, sheetUi, studio -> Triple(ui, sheetUi, studio) },
        _templates,
    ) { data, now, density, (ui, sheetUi, studio), templates ->
        when {
            data == null || ui.seedFailed -> DeskScreenState.Error()
            data === LOADING || !data.layout.seeded -> DeskScreenState.Loading(showSkeleton = ui.skeletonDue)
            else -> {
                val drawn = drawn(data)
                val input = DeskViewInput(
                    placements = data.layout.placements,
                    briefEnabled = data.layout.briefEnabled,
                    pullSettled = data.layout.pullSettled,
                    density = density,
                    lists = drawn.lists,
                    completed = drawn.completed,
                    boundFills = drawn.boundFills,
                    templates = templates,
                    nowMillis = now,
                    timeZone = timeZone(),
                    firstTickDone = data.firstTickDone,
                    inboxTitle = inboxTitle,
                    ghost = ui.ghost,
                    materializing = ui.materializing,
                    editing = ui.editMode != null,
                    aiCompleted = drawn.aiCompleted,
                )
                val view = viewOf(input)
                val sheetList = sheetUi.first?.let { t -> data.lists.firstOrNull { it.checklist.id == t.checklistId }?.checklist }
                DeskScreenState.Content(
                    todayEpochDay = view.todayEpochDay,
                    headline = view.headline,
                    pack = view.pack,
                    tiles = view.tiles,
                    isEmpty = view.isEmpty,
                    briefEnabled = data.layout.briefEnabled,
                    editMode = ui.editMode,
                    itemSheet = sheetUi.first,
                    itemSheetUi = sheetUi.second,
                    itemSheetCanOpenList = sheetList?.isInbox == false,
                    itemSheetProject = sheetList?.let { ItemSheetProject(it.id, it.name, it.isInbox, it.colorIndex, it.emoji) },
                    snackbar = ui.snackbar,
                    listPicker = ui.listPicker,
                    pinOffer = ui.pinOffer && ui.editMode == null,
                    exportSupported = deps.exportSupported,
                    revealTileId = ui.revealTileId,
                    highlightItemId = ui.highlightItemId,
                    ghost = ui.ghost,
                    nowMillis = now,
                    aiWidgetAvailable = studio != null,
                    aiStudio = studio?.let { deskAiStudioUi(it, input) },
                    aiEntryHeld = ui.newDesk != false && !data.layout.editedSinceSeed &&
                        data.lists.sumOf { it.defaultFill?.leafItems(it.checklist)?.size ?: 0 } < NEW_DESK_AI_ENTRY_TASKS,
                )
            }
        }
    }.catch { e ->
        logger.error(TAG, "desk state failed: ${e.message}", e)
        emit(DeskScreenState.Error())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DeskScreenState.Loading())

    init {
        restoreEditMode()
        deps.itemSheet.userLimits?.let { limits ->
            viewModelScope.launch {
                limits.catch { e -> logger.error(TAG, "user limits unavailable — sheet uses Free defaults: ${e.message}", e) }
                    .collect { _userLimits.value = it }
            }
        }
        // Every way the holder closes itself (Dismiss, delete, Upgrade) ends the desk's watch too.
        viewModelScope.launch {
            sheet.state.map { it.taskId }.distinctUntilChanged().collect { taskId ->
                if (taskId == null && _sheetTarget.value != null) clearItemSheet()
            }
        }
        restoreItemSheet()
        viewModelScope.launch {
            inboxTitle = try {
                resolveInboxTitle()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.warning(TAG, "inbox title unresolved — the stored name is shown: ${e.message}")
                ""
            }
            seedIfNeeded()
            deps.landing?.let { landing ->
                takesNews.first { it }
                landing.take()?.let(::onLanded)
            }
        }
        deps.syncEvents?.let { relay ->
            viewModelScope.launch { relay.pending.heldUntilSeen(takesNews).collect { event -> onSyncEvent(relay, event) } }
        }
        viewModelScope.launch {
            // A fast Room read never flashes a skeleton; Content ignores the flag.
            delay(DESK_SKELETON_DELAY_MILLIS)
            _ui.update { it.copy(skeletonDue = true) }
        }
        viewModelScope.launch {
            deskRepository.observeLayout()
                .map { layout -> layout.placements.mapNotNull { (it.binding as? DeskTileBinding.Example)?.templateId }.toSet() }
                .distinctUntilChanged()
                .collect { ids -> loadTemplates(ids) }
        }
    }

    // ─── Intents ────────────────────────────────────────────────────────────

    override fun onIntent(intent: DeskIntent) {
        when (intent) {
            is DeskIntent.Started -> onStarted(intent.source)
            DeskIntent.Stopped -> onStopped()
            is DeskIntent.EnvironmentChanged -> _density.value = DeskDensity.of(intent.fontScale)
            DeskIntent.Retry, is DeskIntent.RetryTile -> {
                _retry.update { it + 1 }
                if (_ui.value.seedFailed) {
                    _ui.update { it.copy(seedFailed = false) }
                    viewModelScope.launch { seedIfNeeded() }
                }
            }

            is DeskIntent.ToggleItem -> toggle(intent.checklistId, intent.fillId, intent.fillItemId, intent.checked, intent.surface)
            is DeskIntent.MarkReminderDone ->
                toggle(intent.checklistId, intent.fillId, intent.fillItemId, checked = true, surface = DeskItemSurface.Reminder)
            is DeskIntent.OpenItem -> openItemSheet(intent.target, openReminder = false)
            DeskIntent.CloseItemSheet -> sheet.close()
            is DeskIntent.ItemSheet -> sheet.onAction(intent.action)
            is DeskIntent.ChangeReminderTime -> openItemSheet(intent.target, openReminder = true)
            DeskIntent.AddReminder -> emit(DeskSideEffect.OpenReminderPlanner)
            is DeskIntent.AddItemFor -> emit(DeskSideEffect.OpenAddItem(intent.day))
            is DeskIntent.OpenOverflow -> openOverflow(intent.day)

            is DeskIntent.OpenChecklist -> emit(DeskSideEffect.OpenChecklist(intent.checklistId, intent.fillId))
            DeskIntent.OpenItemSheetList -> openItemSheetList()
            is DeskIntent.ItemSheetAlarm -> sheet.setAlarmEnabled(intent.enabled)
            is DeskIntent.StartNewRound -> startNewRound(intent.checklistId)
            is DeskIntent.AddItemToChecklist -> addItemToChecklist(intent.checklistId, intent.fillId)
            is DeskIntent.OpenExample -> materialize(intent.tileId, ExampleTouch.Open)
            is DeskIntent.ToggleExampleItem ->
                materialize(intent.tileId, ExampleTouch.Tick(intent.templateItemId, intent.checked))
            is DeskIntent.AddItemToExample -> materialize(intent.tileId, ExampleTouch.AddItem)
            is DeskIntent.Capture -> {
                analytics.event(AnalyticsEvents.Desk.CAPTURE_TAPPED, mapOf(AnalyticsEvents.Desk.PARAM_KIND to intent.kind.wire()))
                emit(DeskSideEffect.OpenAnalyze(intent.kind))
            }
            is DeskIntent.OpenWeekDay -> emit(DeskSideEffect.OpenCalendar(intent.epochDay))
            is DeskIntent.OpenProject ->
                emit(intent.checklistId?.let { DeskSideEffect.OpenChecklist(it, null) } ?: DeskSideEffect.OpenProjects)
            DeskIntent.NewProject -> emit(DeskSideEffect.OpenNewProject)

            is DeskIntent.EnterEdit -> enterEdit(intent.entry, intent.tileId)
            DeskIntent.ExitEdit -> exitEdit()
            is DeskIntent.SelectTile -> {
                _ui.update { ui -> ui.copy(editMode = ui.editMode?.copy(selectedTileId = intent.tileId)) }
                saveEditMode()
            }
            is DeskIntent.AddTile -> addTile(intent)
            is DeskIntent.AddPreset -> {
                // The preset catalog lands with its strings in milestone B; the gallery shows none yet.
                logger.warning(TAG, "AddPreset(${intent.presetId}) before the preset catalog exists")
                emit(DeskSideEffect.ShowMessage(DeskMessage.SaveFailed))
            }
            is DeskIntent.RemoveTile -> removeTile(intent.tileId, intent.source)
            is DeskIntent.ResizeTile -> resizeTile(intent.tileId, intent.size, intent.source)
            is DeskIntent.MoveTile -> moveTile(intent.tileId, intent.toOrder, intent.source)
            is DeskIntent.Undo -> undo(intent.opId)
            is DeskIntent.SnackbarDismissed -> dismissSnackbar(intent.opId)

            is DeskIntent.OpenListPicker -> openListPicker(intent.target)
            is DeskIntent.PickList -> pickList(intent.checklistId)
            DeskIntent.DismissListPicker -> _ui.update { it.copy(listPicker = null) }

            is DeskIntent.SetBriefEnabled -> setBriefEnabled(intent.enabled)
            DeskIntent.OpenHomeSettings -> emit(DeskSideEffect.OpenHomeSettings)

            is DeskIntent.RequestExport -> requestExport(intent.tileId)
            is DeskIntent.ExportResult -> exportResult(intent.tileId, intent.outcome)
            DeskIntent.PinOfferShown -> trackPinOffer(AnalyticsEvents.Widget.PROMO_SHOWN)
            DeskIntent.PinOfferAccepted -> {
                trackPinOffer(AnalyticsEvents.Widget.PROMO_ACCEPTED)
                _ui.update { it.copy(pinOffer = false) }
                exportToday()
            }
            DeskIntent.ExportToday -> exportToday()
            DeskIntent.PinOfferDismissed -> {
                trackPinOffer(AnalyticsEvents.Widget.PROMO_DISMISSED)
                _ui.update { it.copy(pinOffer = false) }
            }
            // No screen sends it while Content.aiWidgetAvailable is false. The class only: an action carries the user's words.
            is DeskIntent.Ai ->
                ai?.onAction(intent.action) ?: logger.warning(TAG, "${intent.action::class.simpleName} before the AI widget is available")
        }
    }

    // ─── Lifecycle ──────────────────────────────────────────────────────────

    private fun onStarted(requested: DeskVisitSource) {
        if (onScreen.value) return
        onScreen.value = true
        val source = when {
            visitsInThisViewModel > 0 -> requested
            !processColdStartSeen -> DeskVisitSource.ColdStart.also { processColdStartSeen = true }
            else -> requested
        }
        visitsInThisViewModel++
        ai?.onDeskShown()
        _now.value = clock()
        tickerJob?.cancel()
        tickerJob = viewModelScope.launch {
            while (true) {
                val now = clock()
                delay(MINUTE_MILLIS - now % MINUTE_MILLIS)
                _now.value = clock()
            }
        }
        viewModelScope.launch {
            recomposeBriefIfDue(source)
            val layout = latestLayout ?: deskRepository.observeLayout().first()
            analytics.event(
                AnalyticsEvents.Desk.VIEWED,
                mapOf(
                    AnalyticsEvents.Desk.PARAM_SOURCE to source.wire(),
                    AnalyticsEvents.Desk.PARAM_TILE_COUNT to layout.placements.count { layout.briefEnabled || it.briefSlot == null },
                    AnalyticsEvents.Desk.PARAM_BRIEF_ENABLED to layout.briefEnabled,
                    AnalyticsEvents.Desk.PARAM_HERO_DAY to ((latestView?.tiles?.values?.firstNotNullOfOrNull {
                        ((it as? DeskTileContent.Ready)?.data as? DeskTileData.Today)?.heroDay
                    } ?: DeskHeroDay.Today).name.lowercase()),
                ),
            )
        }
    }

    private fun onStopped() {
        onScreen.value = false
        tickerJob?.cancel()
        tickerJob = null
        // Leaving: the ghost drops and the pack closes; the snackbar drops (its op stays applied).
        ghostJob?.cancel()
        _ui.update { it.copy(ghost = null, snackbar = null, revealTileId = null, highlightItemId = null) }
        undo = null
        ai?.onDeskHidden()
    }

    // ─── Seed + Morning brief ───────────────────────────────────────────────

    private suspend fun seedIfNeeded() {
        try {
            if (deskRepository.observeLayout().first().seeded) {
                val newDesk = deskPrefs.getAutoAddedTiles() != null
                _ui.update { it.copy(newDesk = newDesk) }
                return
            }
            val lists = listsFlow.first()
            val now = clock()
            val pending = pendingTasks(lists, inboxTitle)
            val ready = readyWaitingTiles(lists, pending, now, timeZone())
            val seed = seedLayout(listOf(DeskBriefPick(DeskTileKind.Today)), ready = ready)
            if (deskRepository.seedIfEmpty(seed)) {
                _ui.update { it.copy(newDesk = true) }
                deskPrefs.setAutoAddedTiles(ready.mapTo(LinkedHashSet()) { it.first.name })
                deskPrefs.setBriefDay(deskBriefDay(now, timeZone()))
                logger.info(TAG, "desk seeded with the default layout (${lists.size} lists)")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, "desk seed failed: ${e.message}", e)
            _ui.update { it.copy(seedFailed = true) }
        }
    }

    /** §4.3: on a cold start, or the first visit after 04:00 of a new day — never while visible. */
    private suspend fun recomposeBriefIfDue(source: DeskVisitSource) {
        try {
            val layout = deskRepository.observeLayout().first()
            if (!layout.seeded || !layout.briefEnabled || _ui.value.editMode != null) return
            val now = clock()
            val briefDay = deskBriefDay(now, timeZone())
            if (source != DeskVisitSource.ColdStart && deskPrefs.getBriefDay() == briefDay) return
            recomposeBrief(layout, now)
            deskPrefs.setBriefDay(briefDay)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The previous brief stays on screen; nothing the user did failed.
            logger.error(TAG, "brief recomposition failed: ${e.message}", e)
        }
    }

    /** Unreadable prefs count as "already done": the one-time pin offer is skipped, never repeated. */
    private suspend fun readFirstTickDone(): Boolean = try {
        deskPrefs.firstTickDone.first()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.warning(TAG, "firstTickDone unreadable — treated as done, the pin offer is skipped: ${e.message}")
        true
    }

    private suspend fun recomposeBrief(layout: DeskLayout, now: Long) {
        val lists = latestLists.ifEmpty { listsFlow.first() }
        val pending = pendingTasks(lists, inboxTitle)
        val newDesk = isNewDesk(layout.placements)
        val picks = if (newDesk) listOf(DeskBriefPick(DeskTileKind.Today)) else composeBrief(lists, pending, now)
        var next = applyBrief(layout.placements, picks)
        // A new desk the person has not arranged gets a tile the first time it has something of its own.
        val added = if (newDesk && !layout.editedSinceSeed) deskPrefs.getAutoAddedTiles() else null
        var given: Set<String>? = null
        if (added != null) {
            val ready = readyWaitingTiles(lists, pending, now, timeZone()).filterNot { it.first.name in added }
            ready.forEach { (kind, binding) ->
                if (next.none { it.kind == kind }) next = addTile(next, kind, kind.defaultSize, binding)
            }
            if (ready.isNotEmpty()) given = added + ready.map { it.first.name }
        }
        if (next.map { it.copy(order = 0) } != normalizeOrder(layout.placements).map { it.copy(order = 0) }) {
            opMutex.withLock { deskRepository.applyPlacements(next, userEdit = false) }
        }
        // After the write: a tile that did not land stays due.
        given?.let { deskPrefs.setAutoAddedTiles(it) }
    }

    // ─── Items ──────────────────────────────────────────────────────────────

    private fun toggle(checklistId: Long, fillId: Long, itemId: String, checked: Boolean, surface: DeskItemSurface) {
        val key = tickKey(fillId, itemId)
        // Double tap: the second tap of the same value is dropped while the first write is in flight, and
        // later it is a no-op in the writer.
        if (ticks.isWriting(key, checked)) return
        val now = clock()
        ticks.set(
            scope = viewModelScope,
            key = key,
            checked = checked,
            atMillis = now,
            onFailure = { e ->
                logger.error(TAG, "desk tick failed for $itemId in fill $fillId: ${e.message}", e)
                emit(DeskSideEffect.ShowMessage(DeskMessage.ItemUpdateFailed))
            },
            onWritten = { firstTick: Boolean ->
                if (checked) {
                    try {
                        deskPrefs.markFirstTickDone()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        logger.warning(TAG, "markFirstTickDone failed — the first-tick offer may repeat: ${e.message}")
                    }
                }
                if (firstTick && surface == DeskItemSurface.Today) offerPinAfterFirstTick()
            },
        ) {
            val firstTick = checked && !readFirstTickDone()
            checkWriter.setChecked(
                checklistId = checklistId,
                fillId = fillId,
                itemId = itemId,
                checked = checked,
                source = ANALYTICS_SOURCE_DESK,
                surface = surface.wire(),
                atMillis = now,
            )
            firstTick
        }
    }

    private fun openOverflow(day: DeskHeroDay) {
        val today = latestView?.tiles?.values?.firstNotNullOfOrNull { ((it as? DeskTileContent.Ready)?.data as? DeskTileData.Today) }
        analytics.event(
            AnalyticsEvents.Desk.OVERFLOW_OPENED,
            mapOf(
                AnalyticsEvents.Desk.PARAM_HERO_DAY to day.name.lowercase(),
                AnalyticsEvents.Desk.PARAM_COUNT to (today?.overflowCount ?: 0),
            ),
        )
        homeView.openTransientList()
        emit(DeskSideEffect.OpenInbox(if (day == DeskHeroDay.Today) DeskInboxTarget.Today else DeskInboxTarget.Upcoming))
    }

    /**
     * "Add an item" on a real list's tile: the list's own v1 screen takes the item (its add-task input),
     * same rule as [openItemSheetList] — the default fill opens the list's detail, any other fill its own
     * fill screen. A plain push over the desk: BACK pops straight to it, the transient Inbox is not involved.
     *
     * The system Inbox has no detail screen (same rule as the sheet's "Open list"): its add path is the
     * shell's capture dock, which writes into the Inbox — the same route as "+ Add for today", but
     * WITHOUT a day: the user asked to put an item in a list, not to schedule it, and a pre-selected
     * "Tonight" would arm an alarm they never asked for (QA 2026-12-10).
     */
    private fun addItemToChecklist(checklistId: Long, fillId: Long?) {
        val list = latestLists.firstOrNull { it.checklist.id == checklistId }
        if (list?.checklist?.isInbox == true) {
            emit(DeskSideEffect.OpenAddItem(day = null))
            return
        }
        val isDefaultFill = fillId == null || list?.defaultFill?.id == fillId
        emit(DeskSideEffect.OpenChecklist(checklistId, fillId.takeUnless { isDefaultFill }))
    }

    private fun startNewRound(checklistId: Long) {
        viewModelScope.launch {
            try {
                checklistRepository.resetDefaultFillChecks(checklistId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG, "new round failed for checklist $checklistId: ${e.message}", e)
                emit(DeskSideEffect.ShowMessage(DeskMessage.ItemUpdateFailed))
            }
        }
    }

    // ─── Virtual Examples (§9.1) ────────────────────────────────────────────

    /** The first touch on a virtual Example, applied once the real list exists. */
    private sealed interface ExampleTouch {
        val trigger: String

        data object Open : ExampleTouch { override val trigger = AnalyticsEvents.Desk.TRIGGER_OPEN }
        data class Tick(val templateItemId: String, val checked: Boolean) : ExampleTouch {
            override val trigger = AnalyticsEvents.Desk.TRIGGER_TICK
        }
        data object AddItem : ExampleTouch { override val trigger = AnalyticsEvents.Desk.TRIGGER_ADD_ITEM }

        /** "Add to home screen" on an Example: the launcher must get a real list, never "Choose a list". */
        data object Export : ExampleTouch { override val trigger = AnalyticsEvents.Desk.TRIGGER_EXPORT }
    }

    /**
     * Turns a virtual Example into a real list through the gallery's "Use" path, rebinds the tile, then
     * applies the touch. Free limit reached → nothing is created, the tile stays virtual, the limit /
     * Premium surface opens. A second touch while one is in flight is dropped (the tile shows
     * "Creating…" and its rows are inert).
     */
    private fun materialize(tileId: Long, touch: ExampleTouch) {
        val placement = latestLayout?.placements?.firstOrNull { it.id == tileId }
        val templateId = (placement?.binding as? DeskTileBinding.Example)?.templateId
        if (placement == null || templateId == null) {
            logger.warning(TAG, "example touch on tile $tileId that is not a virtual Example any more")
            emit(DeskSideEffect.ShowMessage(DeskMessage.ExampleCreateFailed))
            return
        }
        if (tileId in _ui.value.materializing) return
        val creator = deps.exampleCreator
        if (creator == null) {
            logger.error(TAG, "no StarterChecklistCreator bound — cannot materialise $templateId")
            emit(DeskSideEffect.ShowMessage(DeskMessage.ExampleCreateFailed))
            return
        }
        _ui.update { it.copy(materializing = it.materializing + tileId) }
        viewModelScope.launch {
            try {
                val canCreate = deps.canCreateChecklist?.invoke() ?: true
                if (!canCreate) {
                    trackExampleBlocked(templateId, touch, AnalyticsEvents.Desk.REASON_FREE_LIMIT)
                    emit(DeskSideEffect.OpenChecklistLimit)
                    return@launch
                }
                val checklistId = creator.createFromTemplate(templateId)
                    ?: error("template $templateId is not bundled")
                opMutex.withLock {
                    val current = deskRepository.observeLayout().first().placements
                    deskRepository.applyPlacements(
                        current.map { if (it.id == tileId) it.copy(binding = DeskTileBinding.Checklist(checklistId)) else it },
                    )
                }
                analytics.event(
                    AnalyticsEvents.Desk.EXAMPLE_MATERIALIZED,
                    mapOf(AnalyticsEvents.Desk.PARAM_TEMPLATE_ID to templateId, AnalyticsEvents.Desk.PARAM_TRIGGER to touch.trigger),
                )
                applyExampleTouch(tileId, checklistId, touch, placement)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG, "materialising example $templateId failed: ${e.message}", e)
                trackExampleBlocked(templateId, touch, AnalyticsEvents.Desk.REASON_ERROR)
                emit(DeskSideEffect.ShowMessage(DeskMessage.ExampleCreateFailed))
            } finally {
                _ui.update { it.copy(materializing = it.materializing - tileId) }
            }
        }
    }

    private suspend fun applyExampleTouch(tileId: Long, checklistId: Long, touch: ExampleTouch, placement: DeskPlacement) {
        when (touch) {
            ExampleTouch.Open, ExampleTouch.AddItem -> emit(DeskSideEffect.OpenChecklist(checklistId, null))
            is ExampleTouch.Tick -> {
                val fill = checklistRepository.getDefaultFillByChecklistId(checklistId).first()
                    ?: error("the new list $checklistId has no default fill")
                val index = touch.templateItemId.substringAfterLast('#').toIntOrNull()
                val item = index?.let { fill.items.getOrNull(it) }
                if (item == null) {
                    logger.warning(TAG, "example tick ${touch.templateItemId}: no matching row in the new list")
                    emit(DeskSideEffect.OpenChecklist(checklistId, null))
                } else {
                    toggle(checklistId, fill.id, item.id, touch.checked, DeskItemSurface.Checklist)
                }
            }
            ExampleTouch.Export -> pin(tileId, placement.copy(binding = DeskTileBinding.Checklist(checklistId)))
        }
    }

    private fun trackExampleBlocked(templateId: String, touch: ExampleTouch, reason: String) {
        analytics.event(
            AnalyticsEvents.Desk.EXAMPLE_BLOCKED,
            mapOf(
                AnalyticsEvents.Desk.PARAM_TEMPLATE_ID to templateId,
                AnalyticsEvents.Desk.PARAM_TRIGGER to touch.trigger,
                AnalyticsEvents.Desk.PARAM_REASON to reason,
            ),
        )
    }

    // ─── Export to the launcher (§10) + the one widget offer (§10.1) ─────────

    private fun requestExport(tileId: Long) {
        val placement = latestLayout?.placements?.firstOrNull { it.id == tileId }
        if (placement == null) {
            logger.warning(TAG, "export of tile $tileId that is not on the desk")
            emit(DeskSideEffect.ShowMessage(DeskMessage.ExportFailed))
            return
        }
        analytics.event(
            AnalyticsEvents.Desk.EXPORT_REQUESTED,
            mapOf(AnalyticsEvents.Desk.PARAM_KIND to placement.kind.name, AnalyticsEvents.Desk.PARAM_SIZE to placement.kind.defaultSize.name) +
                aiMeasure(placement.recipe),
        )
        if (!deps.widgetPinner.isPinSupported()) {
            exportResult(tileId, DeskExportOutcome.Unsupported)
            return
        }
        if (placement.binding is DeskTileBinding.Example) {
            materialize(tileId, ExampleTouch.Export)
        } else {
            pin(tileId, placement)
        }
    }

    /**
     * Suspends in the pinner until the launcher answers (up to ~3 min), then reports the outcome. The size
     * is the kind's own, not the tile's: a pin request carries none, the launcher uses the provider's.
     */
    private fun pin(tileId: Long, placement: DeskPlacement) {
        val spec = DeskExportSpec(kind = placement.kind, size = placement.kind.defaultSize, binding = placement.binding, sourceTileId = tileId, recipe = placement.recipe)
        viewModelScope.launch {
            val outcome = try {
                deps.widgetPinner.requestPin(spec)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG, "pin request for tile $tileId threw: ${e.message}", e)
                DeskExportOutcome.Failed
            }
            sendIntent(DeskIntent.ExportResult(tileId, outcome))
        }
    }

    private fun exportToday() {
        val today = latestView?.pack?.tiles?.firstOrNull { it.placement.kind == DeskTileKind.Today }?.placement
        if (today != null) {
            requestExport(today.id)
        } else {
            // The Today tile left the desk while the offer was up: nothing to pin, say how.
            logger.warning(TAG, "export of Today asked for with no Today tile on the desk")
            emit(DeskSideEffect.ShowExportManual)
        }
    }

    /** The hint about it has nothing left to say. */
    private fun hintDone(id: HomeHintId) {
        val hints = deps.hints ?: return
        viewModelScope.launch { hints.done(id) }
    }

    private fun exportResult(tileId: Long, outcome: DeskExportOutcome) {
        // A launcher that refuses will refuse again: only a dialog the user closed leaves the matter open.
        if (outcome != DeskExportOutcome.Cancelled) hintDone(HomeHintId.Phone)
        val placement = latestLayout?.placements?.firstOrNull { it.id == tileId }
        analytics.event(
            AnalyticsEvents.Desk.EXPORT_RESULT,
            mapOf(
                AnalyticsEvents.Desk.PARAM_KIND to (placement?.kind?.name ?: "unknown"),
                AnalyticsEvents.Desk.PARAM_SIZE to (placement?.kind?.defaultSize?.name ?: "unknown"),
                AnalyticsEvents.Desk.PARAM_OUTCOME to outcome.name.lowercase(),
            ) + aiMeasure(placement?.recipe),
        )
        when (outcome) {
            DeskExportOutcome.Pinned -> emit(DeskSideEffect.ShowMessage(DeskMessage.PinnedToHomeScreen))
            DeskExportOutcome.Cancelled -> Unit // the user closed the system dialog: no message, no error
            DeskExportOutcome.Unsupported -> emit(DeskSideEffect.ShowExportManual)
            DeskExportOutcome.Failed -> emit(DeskSideEffect.ShowMessage(DeskMessage.ExportFailed))
        }
    }

    /** The desk's trigger of the ONE widget offer per install: the first tick in Today (§10.1). */
    private suspend fun offerPinAfterFirstTick() {
        val gate = deps.widgetOfferGate ?: return
        if (!deps.exportSupported) return
        // The day is asked for only when there is an offer to make.
        if (gate.isShown() || deps.hints?.claim(HomeOffer.WidgetOffer) == false) return
        if (gate.tryClaim()) _ui.update { it.copy(pinOffer = true) }
    }

    private fun trackPinOffer(event: String) {
        analytics.event(event, mapOf(AnalyticsEvents.Widget.PARAM_VARIANT to AnalyticsEvents.Widget.VARIANT_DESK_FIRST_TICK))
    }

    // ─── Sync events (§5.4) + onboarding landing (§9) ────────────────────────

    private fun onSyncEvent(relay: DeskSyncEventRelay, event: DeskSyncEvent) {
        relay.consume(event)
        when (event) {
            is DeskSyncEvent.RestoredFromAccount -> {
                // The layout swaps under edit mode: leave it first (§8), then offer the local one back.
                if (_ui.value.editMode != null) exitEdit()
                val opId = ++opCounter
                undo = opId to UndoAction.Account(event.previous)
                _ui.update { it.copy(snackbar = DeskSnackbar(opId, DeskOpKind.RestoredFromAccount, subject = null), revealTileId = null) }
            }
            DeskSyncEvent.RemoteApplied -> {
                // The snapshot behind the current Undo no longer describes the screen: retire it.
                undo = null
                _ui.update { ui ->
                    val vanished = ui.editMode?.selectedTileId?.let { id -> latestLayout?.placements?.none { it.id == id } } == true
                    ui.copy(
                        snackbar = null,
                        revealTileId = null,
                        editMode = if (vanished) ui.editMode?.copy(selectedTileId = null) else ui.editMode,
                    )
                }
                if (onScreen.value) emit(DeskSideEffect.ShowMessage(DeskMessage.UpdatedFromAnotherDevice))
            }
        }
    }

    /** Onboarding Q2's own item: "Added · reminder …" with Undo, and the row tinted once (§9). */
    private fun onLanded(item: DeskLandingItem) {
        val opId = ++opCounter
        undo = opId to UndoAction.ItemAdded(item)
        _ui.update {
            it.copy(snackbar = DeskSnackbar(opId, DeskOpKind.ItemAdded, subject = item.text), highlightItemId = item.itemId)
        }
    }

    // ─── Edit mode + ops ────────────────────────────────────────────────────

    /**
     * @param tileId the tile whose menu opened Edit Home: the edit grid repacks without the brief, so
     *   the old scroll offset points somewhere else — the reveal brings that tile back into view (the
     *   Screen's revealTileId effect, the same one "Widget added" uses).
     */
    private fun enterEdit(entry: DeskEditEntry, tileId: Long? = null) {
        if (_ui.value.editMode != null) return
        editOpCount = 0
        // The edit grid packs without the brief: a ghost from the resting pack would sit in the wrong rows.
        ghostJob?.cancel()
        _ui.update { it.copy(editMode = DeskEditMode(entry), ghost = null, revealTileId = tileId ?: it.revealTileId) }
        saveEditMode()
        analytics.event(AnalyticsEvents.Desk.EDIT_ENTERED, mapOf(AnalyticsEvents.Desk.PARAM_ENTRY to entry.name.lowercase()))
    }

    private fun exitEdit() {
        if (_ui.value.editMode == null) return
        ghostJob?.cancel()
        // The reveal of an edit entry ends with it; the next entry from the same tile must reveal again.
        _ui.update { it.copy(editMode = null, ghost = null, revealTileId = null) }
        saveEditMode()
        analytics.event(AnalyticsEvents.Desk.EDIT_EXITED, mapOf(AnalyticsEvents.Desk.PARAM_OP_COUNT to editOpCount))
    }

    private fun addTile(intent: DeskIntent.AddTile) {
        if ((intent.kind == DeskTileKind.Checklist || intent.kind == DeskTileKind.Progress) && intent.binding == DeskTileBinding.None) {
            openListPicker(DeskListPickTarget.NewTile(intent.kind, intent.size))
            return
        }
        addTileBound(intent.kind, intent.size, intent.binding, intent.source)
    }

    private fun addTileBound(kind: DeskTileKind, size: DeskTileSize, binding: DeskTileBinding, source: DeskOpSource) {
        if (isHomeFull()) {
            emit(DeskSideEffect.ShowMessage(DeskMessage.HomeFull))
            return
        }
        val legal = kind.legalSize(size)
        runOp(DeskOpKind.Add, subject = listTitle(binding), transform = { addTile(it, kind, legal, binding) }) {
            analytics.event(
                AnalyticsEvents.Desk.TILE_ADDED,
                mapOf(
                    AnalyticsEvents.Desk.PARAM_KIND to kind.name,
                    AnalyticsEvents.Desk.PARAM_SIZE to legal.name,
                    AnalyticsEvents.Desk.PARAM_SOURCE to source.wire(),
                ),
            )
            hintDone(HomeHintId.Add)
        }
    }

    private fun isHomeFull(): Boolean {
        val visible = latestLayout?.let { l -> l.placements.count { l.briefEnabled || it.briefSlot == null } } ?: 0
        return visible >= DESK_MAX_TILES
    }

    private fun removeTile(tileId: Long, source: DeskOpSource) {
        val tile = latestLayout?.placements?.firstOrNull { it.id == tileId }
        if (tile == null) {
            logger.warning(TAG, "remove: tile $tileId is not on the desk any more")
            emit(DeskSideEffect.ShowMessage(DeskMessage.SaveFailed))
            return
        }
        if (tile.briefSlot != null) {
            // "Remove from Home" on a brief tile reads "Turn off morning brief" (§4.3).
            setBriefEnabled(false)
            return
        }
        runOp(DeskOpKind.Remove, subject = listTitle(tile.binding), transform = { removeTile(it, tileId) }) {
            analytics.event(
                AnalyticsEvents.Desk.TILE_REMOVED,
                mapOf(
                    AnalyticsEvents.Desk.PARAM_KIND to tile.kind.name,
                    AnalyticsEvents.Desk.PARAM_SIZE to tile.size.name,
                    AnalyticsEvents.Desk.PARAM_SOURCE to source.wire(),
                    AnalyticsEvents.Desk.PARAM_WAS_EXAMPLE to (tile.binding is DeskTileBinding.Example),
                ) + aiMeasure(tile.recipe),
            )
            _ui.update { ui ->
                ui.copy(editMode = ui.editMode?.let { if (it.selectedTileId == tileId) it.copy(selectedTileId = null) else it })
            }
        }
    }

    private fun resizeTile(tileId: Long, requested: DeskTileSize, source: DeskOpSource) {
        val tile = latestLayout?.placements?.firstOrNull { it.id == tileId }
        // A retired size (Next reminder Wide, from an older layout or a stale request) lands on its
        // successor instead of being dropped; a size the kind never had is still refused.
        val size = tile?.kind?.retiredSizeSuccessor(requested) ?: requested
        if (tile == null || size !in tile.resizeSizes || size == tile.size) {
            logger.warning(TAG, "resize ignored: tile=$tileId size=$size (current ${tile?.size})")
            if (tile == null || tile.resizeSizes.isEmpty()) emit(DeskSideEffect.ShowMessage(DeskMessage.SaveFailed))
            return
        }
        val oldRect = latestView?.pack?.tiles?.firstOrNull { it.placement.id == tileId }?.cells
        runOp(DeskOpKind.Resize, subject = listTitle(tile.binding), transform = { resizeTile(it, tileId, size) }) {
            analytics.event(
                AnalyticsEvents.Desk.TILE_RESIZED,
                mapOf(
                    AnalyticsEvents.Desk.PARAM_KIND to tile.kind.name,
                    AnalyticsEvents.Desk.PARAM_FROM_SIZE to tile.size.name,
                    AnalyticsEvents.Desk.PARAM_TO_SIZE to size.name,
                    AnalyticsEvents.Desk.PARAM_SOURCE to source.wire(),
                ) + aiMeasure(tile.recipe),
            )
            val freed = oldRect?.let { freedCells(it, size) }
            ghostJob?.cancel()
            if (freed != null) {
                _ui.update { it.copy(ghost = DeskGhost(tileId, freed)) }
                ghostJob = viewModelScope.launch {
                    delay(DESK_GHOST_HOLD_MILLIS)
                    _ui.update { it.copy(ghost = null) }
                }
            } else {
                _ui.update { it.copy(ghost = null) }
            }
        }
    }

    private fun moveTile(tileId: Long, toOrder: Int, source: DeskOpSource) {
        val tile = latestLayout?.placements?.firstOrNull { it.id == tileId }
        if (tile == null || tile.briefSlot != null) {
            logger.warning(TAG, "move ignored: tile=$tileId brief=${tile?.briefSlot}")
            if (tile == null) emit(DeskSideEffect.ShowMessage(DeskMessage.SaveFailed))
            return
        }
        val fromIndex = normalizeOrder(latestLayout!!.placements).indexOfFirst { it.id == tileId }
        runOp(DeskOpKind.Move, subject = listTitle(tile.binding), transform = { current ->
            moveTile(current, tileId, toOrder).takeIf { it != normalizeOrder(current) }
        }) { next ->
            analytics.event(
                AnalyticsEvents.Desk.TILE_MOVED,
                mapOf(
                    AnalyticsEvents.Desk.PARAM_KIND to tile.kind.name,
                    AnalyticsEvents.Desk.PARAM_FROM_INDEX to fromIndex,
                    AnalyticsEvents.Desk.PARAM_TO_INDEX to next.indexOfFirst { it.id == tileId },
                    AnalyticsEvents.Desk.PARAM_SOURCE to source.wire(),
                ) + aiMeasure(tile.recipe),
            )
        }
    }

    /**
     * One undoable op (§7): snapshot the raw rows, apply the new placements in one transaction, then
     * replace the snackbar with this op's. A failed write leaves Room — and so the screen — as it was,
     * and says so ([DeskMessage.SaveFailed]). [transform] returning null = nothing to change.
     */
    private fun runOp(
        kind: DeskOpKind,
        subject: String?,
        transform: (List<DeskPlacement>) -> List<DeskPlacement>?,
        afterPersist: (List<DeskPlacement>) -> Unit,
    ) {
        viewModelScope.launch { applyOp(kind, subject, transform) { next, _ -> afterPersist(next) } }
    }

    /** The body of [runOp], for a caller that has to know the end of it. False = nothing was written. */
    private suspend fun applyOp(
        kind: DeskOpKind,
        subject: String?,
        transform: (List<DeskPlacement>) -> List<DeskPlacement>?,
        afterPersist: (next: List<DeskPlacement>, opId: Long) -> Unit,
    ): Boolean = opMutex.withLock {
        val current = latestLayout?.placements ?: deskRepository.observeLayout().first().placements
        val next = transform(current) ?: return@withLock false
        try {
            val snapshot = deskRepository.snapshot()
            val newIds = deskRepository.applyPlacements(next)
            val opId = ++opCounter
            undo = opId to UndoAction.Raw(snapshot)
            editOpCount++
            // Only an op that created a tile has something to reveal; any other op clears it.
            val reveal = newIds.firstOrNull().takeIf { kind == DeskOpKind.Add || kind == DeskOpKind.AddPreset || kind == DeskOpKind.AiAdd }
            _ui.update { it.copy(snackbar = DeskSnackbar(opId = opId, kind = kind, subject = subject), revealTileId = reveal) }
            afterPersist(next, opId)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, "desk op $kind failed: ${e.message}", e)
            emit(DeskSideEffect.ShowMessage(DeskMessage.SaveFailed))
            false
        }
    }

    private fun undo(opId: Long) {
        val pending = undo
        if (pending == null || pending.first != opId) {
            logger.info(TAG, "undo of op $opId ignored — not the latest op")
            _ui.update { if (it.snackbar?.opId == opId) it.copy(snackbar = null) else it }
            return
        }
        val kind = _ui.value.snackbar?.kind
        undo = null
        _ui.update { it.copy(snackbar = null, ghost = null, revealTileId = null, highlightItemId = null) }
        viewModelScope.launch {
            opMutex.withLock {
                try {
                    when (val action = pending.second) {
                        is UndoAction.Raw -> {
                            deskRepository.restore(action.snapshot)
                            if (opId == aiKeepOp) ai?.onKeepUndone()
                        }
                        // Restores the hand-edited layout as a NEW edit, so it wins over the account's.
                        is UndoAction.Account -> deps.syncEvents?.restore(action.snapshot)
                            ?: error("no sync relay to restore the local layout")
                        is UndoAction.ItemAdded -> deleteLandedItem(action.item)
                    }
                    analytics.event(AnalyticsEvents.Desk.OP_UNDONE, mapOf(AnalyticsEvents.Desk.PARAM_OP to (kind?.name ?: "unknown")))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logger.error(TAG, "undo of op $opId failed: ${e.message}", e)
                    emit(DeskSideEffect.ShowMessage(DeskMessage.SaveFailed))
                }
            }
        }
    }

    private fun dismissSnackbar(opId: Long) {
        if (undo?.first == opId) undo = null
        _ui.update { if (it.snackbar?.opId == opId) it.copy(snackbar = null, revealTileId = null) else it }
    }

    /**
     * Undo of the onboarding item (§7 `ItemAdded`): the item leaves its fill AND its template row (the
     * pair rule), and its alarm is cancelled first so nothing rings for a task that no longer exists.
     */
    private suspend fun deleteLandedItem(item: DeskLandingItem) {
        reminderCoordinator.disarmItem(item.checklistId, item.fillId, item.itemId)
        val fill = checklistRepository.getFillById(item.fillId) ?: error("fill ${item.fillId} is gone")
        val target = fill.items.firstOrNull { it.id == item.itemId }
        checklistRepository.updateFill(fill.copy(items = fill.items.filterNot { it.id == item.itemId }))
        val templateId = target?.templateItemId
        val checklist = checklistRepository.getChecklistById(item.checklistId)
        if (checklist != null && templateId != null) {
            checklistRepository.updateChecklistTemplate(checklist.copy(items = checklist.items.filterNot { it.id == templateId }))
        }
    }

    // ─── List picker ────────────────────────────────────────────────────────

    private fun openListPicker(target: DeskListPickTarget) {
        val choices = latestLists
            .sortedBy { if (it.checklist.isInbox) 1 else 0 }
            .map { DeskListChoice(it.checklist.id, it.checklist.deskTitle(inboxTitle)) }
        _ui.update { it.copy(listPicker = DeskListPicker(target, choices)) }
    }

    private fun pickList(checklistId: Long) {
        val picker = _ui.value.listPicker ?: return
        _ui.update { it.copy(listPicker = null) }
        when (val target = picker.target) {
            is DeskListPickTarget.NewTile ->
                addTileBound(target.kind, target.size, DeskTileBinding.Checklist(checklistId), DeskOpSource.Gallery)
            is DeskListPickTarget.Rebind -> runOp(
                DeskOpKind.Add,
                subject = listTitle(DeskTileBinding.Checklist(checklistId)),
                transform = { current -> current.map { if (it.id == target.tileId) it.copy(binding = DeskTileBinding.Checklist(checklistId)) else it } },
            ) {}
        }
    }

    // ─── Settings ───────────────────────────────────────────────────────────

    private fun setBriefEnabled(enabled: Boolean) {
        viewModelScope.launch {
            opMutex.withLock {
                try {
                    deskRepository.setBriefEnabled(enabled)
                    analytics.event(AnalyticsEvents.Desk.BRIEF_TOGGLED, mapOf(AnalyticsEvents.Desk.PARAM_ENABLED to enabled))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logger.error(TAG, "brief toggle failed: ${e.message}", e)
                    emit(DeskSideEffect.ShowMessage(DeskMessage.SaveFailed))
                    return@launch
                }
            }
            if (enabled) {
                // Turning the brief on recomposes it from today's data (§4.3).
                try {
                    recomposeBrief(deskRepository.observeLayout().first(), clock())
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logger.error(TAG, "brief recomposition after enabling failed: ${e.message}", e)
                }
            }
        }
    }

    // ─── Process death (§8: "Ed + selection restored from SavedStateHandle") ──

    private fun saveEditMode() {
        val state = deps.savedState ?: return
        val edit = _ui.value.editMode
        state[KEY_EDIT_ENTRY] = edit?.entry?.name
        state[KEY_EDIT_SELECTED] = edit?.selectedTileId
    }

    private fun restoreEditMode() {
        val state = deps.savedState ?: return
        val entry = state.get<String>(KEY_EDIT_ENTRY)?.let { name -> DeskEditEntry.entries.firstOrNull { it.name == name } } ?: return
        _ui.update { it.copy(editMode = DeskEditMode(entry, selectedTileId = state.get<Long>(KEY_EDIT_SELECTED))) }
    }

    // ─── Item sheet ─────────────────────────────────────────────────────────

    /**
     * Opens the shared sheet over [target] and keeps its row live from the target's own fill: an edit
     * made under the sheet (or on another device) re-renders it, and a row deleted ELSEWHERE closes it
     * with [DeskMessage.ItemGone] — never a sheet over nothing. The sheet's own delete is excluded
     * ([ItemSheetController.isRemoving]): it answers once, with "deleted".
     */
    private fun openItemSheet(target: DeskItemSheetTarget, openReminder: Boolean) {
        sheetJob?.cancel()
        _sheetItem.value = null
        _sheetTarget.value = target
        sheetReminderPending = openReminder
        sheet.open(target.fillItemId)
        saveItemSheet(target)
        sheetJob = viewModelScope.launch {
            checklistRepository.getFillsByChecklistId(target.checklistId)
                .map { fills -> fills.firstOrNull { it.id == target.fillId }?.items?.firstOrNull { it.id == target.fillItemId } }
                .catch { e ->
                    logger.error(TAG, "item sheet row ${target.fillItemId} failed to load: ${e.message}", e)
                    this@DeskViewModel.emit(DeskSideEffect.ShowMessage(DeskMessage.ItemUpdateFailed))
                    sheet.close()
                }
                .collect { item ->
                    if (item == null) {
                        // The sheet's own delete answers itself ("deleted"); it may already have closed
                        // the sheet by the time this emission arrives.
                        if (sheet.isRemoving(target.fillItemId) || sheet.state.value.taskId != target.fillItemId) return@collect
                        logger.warning(TAG, "item ${target.fillItemId} is gone under the open sheet — closing it")
                        emit(DeskSideEffect.ShowMessage(DeskMessage.ItemGone))
                        sheet.close()
                    } else {
                        _sheetItem.value = item
                        ticks.onStored()
                        if (sheetReminderPending) {
                            sheetReminderPending = false
                            sheet.onAction(ItemSheetAction.ReminderClick)
                        }
                    }
                }
        }
    }

    /** The default fill opens the list's detail screen; any other fill opens that fill's own screen. */
    private fun openItemSheetList() {
        val target = _sheetTarget.value
        if (target == null) {
            logger.warning(TAG, "open list skipped: no item sheet open")
            emit(DeskSideEffect.ShowMessage(DeskMessage.ItemUpdateFailed))
            return
        }
        val isDefaultFill = latestLists.any { it.checklist.id == target.checklistId && it.defaultFill?.id == target.fillId }
        sheet.close()
        emit(DeskSideEffect.OpenChecklist(target.checklistId, target.fillId.takeUnless { isDefaultFill }))
    }

    private fun clearItemSheet() {
        sheetJob?.cancel()
        sheetJob = null
        sheetReminderPending = false
        _sheetTarget.value = null
        _sheetItem.value = null
        saveItemSheet(null)
    }

    private fun saveItemSheet(target: DeskItemSheetTarget?) {
        val state = deps.savedState ?: return
        state[KEY_SHEET_CHECKLIST] = target?.checklistId
        state[KEY_SHEET_FILL] = target?.fillId
        state[KEY_SHEET_ITEM] = target?.fillItemId
    }

    /** §8: the sheet target survives process death; sub-surfaces (drafts, pickers) do not. */
    private fun restoreItemSheet() {
        val state = deps.savedState ?: return
        val checklistId = state.get<Long>(KEY_SHEET_CHECKLIST) ?: return
        val fillId = state.get<Long>(KEY_SHEET_FILL) ?: return
        val itemId = state.get<String>(KEY_SHEET_ITEM) ?: return
        openItemSheet(DeskItemSheetTarget(checklistId, fillId, itemId), openReminder = false)
    }

    // ─── AI widget ──────────────────────────────────────────────────────────

    /** The desk as the studio works on it. */
    private inner class AiHost : DeskAiStudioHost {
        override suspend fun requestData() = DeskAiRequestData(
            lists = latestLists.ifEmpty { listsFlow.first() },
            inboxTitle = inboxTitle,
            nowMillis = clock(),
            timeZone = timeZone(),
        )

        override suspend fun placements(): List<DeskPlacement> =
            latestLayout?.placements ?: deskRepository.observeLayout().first().placements

        override fun placement(tileId: Long): DeskPlacement? = latestLayout?.placements?.firstOrNull { it.id == tileId }

        override fun isHomeFull(): Boolean = this@DeskViewModel.isHomeFull()

        override suspend fun canCreateList(): Boolean = deps.canCreateChecklist?.invoke() ?: true

        override suspend fun createList(name: String): Long {
            val id = checklistRepository.addChecklist(
                Checklist(name = name, items = emptyList(), separateCompleted = NEW_CHECKLIST_SEPARATE_COMPLETED),
            )
            analytics.event(
                AnalyticsEvents.Checklist.CREATED,
                mapOf(
                    AnalyticsParams.SOURCE to ChecklistSource.DESK_AI_WIDGET.wire,
                    AnalyticsParams.ITEM_COUNT to 0,
                    AnalyticsParams.LIST_KIND to CreatedListKind.STANDARD.wire,
                ),
            )
            return id
        }

        override suspend fun keep(widget: DeskAiDraftWidget, tileId: Long?): Boolean = applyOp(
            kind = if (tileId == null) DeskOpKind.AiAdd else DeskOpKind.AiChange,
            subject = widget.recipe.title,
            transform = { current ->
                if (current.any { it.id == tileId }) {
                    current.map { if (it.id == tileId) it.copy(recipe = widget.recipe, binding = widget.binding, size = widget.size) else it }
                } else {
                    addTile(current, DeskTileKind.AiWidget, widget.size, widget.binding, widget.recipe)
                }
            },
        ) { _, opId ->
            aiKeepOp = opId
            if (tileId != null) return@applyOp // `ai_widget_kept` with replaced = true tells about a change
            analytics.event(
                AnalyticsEvents.Desk.TILE_ADDED,
                mapOf(
                    AnalyticsEvents.Desk.PARAM_KIND to DeskTileKind.AiWidget.name,
                    AnalyticsEvents.Desk.PARAM_SIZE to widget.size.name,
                    AnalyticsEvents.Desk.PARAM_SOURCE to DeskOpSource.Ai.wire(),
                ) + aiMeasure(widget.recipe),
            )
            hintDone(HomeHintId.Add)
        }

        override fun show(message: DeskMessage) = emit(DeskSideEffect.ShowMessage(message))
        override fun openListLimit() = emit(DeskSideEffect.OpenChecklistLimit)
        override fun openPaywall() = emit(DeskSideEffect.OpenPaywall(PAYWALL_SOURCE_AI_WIDGET))
    }

    /** What an AI widget counts, next to its kind in the `desk_*` events; empty for the other kinds. */
    private fun aiMeasure(recipe: DeskAiRecipe?): Map<String, Any> =
        recipe?.let { mapOf(AnalyticsEvents.AiWidget.PARAM_MEASURE to it.measure.wire) }.orEmpty()

    // ─── Helpers ────────────────────────────────────────────────────────────

    private fun listTitle(binding: DeskTileBinding): String? = (binding as? DeskTileBinding.Checklist)?.let { b ->
        latestLists.firstOrNull { it.checklist.id == b.checklistId }?.checklist?.deskTitle(inboxTitle)
    }

    private suspend fun loadTemplates(ids: Set<String>) {
        val catalog = templateCatalog ?: return
        val loaded = ids.mapNotNull { id ->
            try {
                catalog.getStarterTemplate(id) ?: run {
                    logger.warning(TAG, "Example tile references template '$id' that is not bundled")
                    null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG, "template '$id' failed to load: ${e.message}", e)
                null
            }
        }
        _templates.value = loaded.associateBy { it.id }
    }

    private fun startOfDay(nowMillis: Long): Long {
        val tz = timeZone()
        return LocalDate.fromEpochDays(epochDayOf(nowMillis, tz)).atStartOfDayIn(tz).toEpochMilliseconds()
    }

    private fun emit(effect: DeskSideEffect) {
        if (!_sideEffect.tryEmit(effect)) logger.warning(TAG, "side effect dropped (buffer full): $effect")
    }

    private companion object {
        const val TAG = "Desk"
        const val MINUTE_MILLIS = 60_000L

        /** How long new data waits while the desk is built but not on screen. */
        const val HIDDEN_DATA_DELAY_MILLIS = 400L
        const val ANALYTICS_SOURCE_DESK = "desk"
        const val KEY_EDIT_ENTRY = "desk_edit_entry"
        const val KEY_EDIT_SELECTED = "desk_edit_selected"
        const val KEY_SHEET_CHECKLIST = "desk_sheet_checklist"
        const val KEY_SHEET_FILL = "desk_sheet_fill"
        const val KEY_SHEET_ITEM = "desk_sheet_item"

        /** Paywall attribution for the reminder sheet's "Upgrade" opened from the desk. */
        const val PAYWALL_SOURCE_ITEM_REMINDER = "desk_item_reminder_limit"

        /** ... and for "Upgrade" where an AI widget found no credits. */
        const val PAYWALL_SOURCE_AI_WIDGET = "desk_ai_widget"

        /** The first desk visit of the process is a cold start; later ones keep their own source. */
        var processColdStartSeen = false

        /** Placeholder before the first data emission (identity-compared, never rendered). */
        val LOADING = Data(
            layout = DeskLayout(placements = emptyList(), briefEnabled = true, seeded = false, pullSettled = false),
            lists = emptyList(),
            done = emptyList(),
            doneSince = 0L,
            boundFills = emptyMap(),
            firstTickDone = true,
        )
    }
}

internal fun DeskVisitSource.wire(): String = when (this) {
    DeskVisitSource.ColdStart -> "cold_start"
    DeskVisitSource.Resume -> "resume"
    DeskVisitSource.Tab -> "tab"
    DeskVisitSource.ViewToggle -> "view_toggle"
    DeskVisitSource.Onboarding -> "onboarding"
}

internal fun DeskOpSource.wire(): String = when (this) {
    DeskOpSource.Gallery -> "gallery"
    DeskOpSource.Preset -> "preset"
    DeskOpSource.Onboarding -> "onboarding"
    DeskOpSource.TileMenu -> "tile_menu"
    DeskOpSource.EditBar -> "edit_bar"
    DeskOpSource.Handle -> "handle"
    DeskOpSource.Drag -> "drag"
    DeskOpSource.Accessibility -> "accessibility"
    DeskOpSource.Ai -> "ai"
}

internal fun DeskItemSurface.wire(): String = when (this) {
    DeskItemSurface.Today -> AnalyticsEvents.Desk.SURFACE_DESK_TODAY
    DeskItemSurface.Checklist -> AnalyticsEvents.Desk.SURFACE_DESK_CHECKLIST
    DeskItemSurface.Reminder -> AnalyticsEvents.Desk.SURFACE_DESK_REMINDER
    DeskItemSurface.Week -> AnalyticsEvents.Desk.SURFACE_DESK_WEEK
    DeskItemSurface.Sheet -> "desk_item_sheet"
}

internal fun DeskCaptureKind.wire(): String = when (this) {
    DeskCaptureKind.Photo -> "photo"
    DeskCaptureKind.Pdf -> "pdf"
    DeskCaptureKind.Link -> "link"
}

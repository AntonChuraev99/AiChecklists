package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.inbox_checklist_name
import androidx.lifecycle.viewModelScope
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AppViewModel
import com.antonchuraev.homesearchchecklist.core.common.api.currentTimeMillis
import com.antonchuraev.homesearchchecklist.core.datastore.api.DeskPrefsRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.desk.StarterTemplate
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.desk.StarterTemplateCatalog
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.CompletedItemsRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.epochDayOf
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.ItemCheckWriter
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import org.jetbrains.compose.resources.getString
import kotlin.coroutines.cancellation.CancellationException

/**
 * The Home desk (FEATURE_SPEC §4–§8). Reads the stored layout (Room, [DeskRepository]) and every live
 * list's data, derives the desk through the pure [buildDeskView], and turns edit intents into
 * single-transaction ops with a per-op Undo (§7).
 *
 * Navigation stays out of here: every "open" is a [DeskSideEffect] the Route maps to the navigator or
 * to the shell.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DeskViewModel(
    private val deskRepository: DeskRepository,
    private val checklistRepository: ChecklistRepository,
    private val completedItems: CompletedItemsRepository,
    private val deskPrefs: DeskPrefsRepository,
    private val homeView: HomeViewHolder,
    reminderScheduler: ChecklistReminderScheduler,
    private val analytics: AnalyticsTracker,
    private val logger: AppLogger,
    private val templateCatalog: StarterTemplateCatalog? = null,
    private val clock: () -> Long = ::currentTimeMillis,
    private val timeZone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) : AppViewModel<DeskScreenState, DeskIntent, DeskSideEffect>() {

    private val checkWriter = ItemCheckWriter(checklistRepository, reminderScheduler, analytics, logger, clock)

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
    )

    private data class Data(
        val layout: DeskLayout,
        val lists: List<DeskListData>,
        val completed: List<DeskTask>,
        val boundFills: Map<Long, ChecklistFill>,
        val firstTickDone: Boolean,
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
    private var undo: Pair<Long, DeskRawSnapshot>? = null
    private var editOpCount = 0
    private var ghostJob: Job? = null
    private var tickerJob: Job? = null
    private var started = false
    private var visitsInThisViewModel = 0
    private val ticksInFlight = HashSet<String>()

    private val listsFlow: Flow<List<DeskListData>> = checklistRepository.checklists.flatMapLatest { lists ->
        if (lists.isEmpty()) {
            flowOf(emptyList())
        } else {
            combine(
                lists.map { checklist ->
                    checklistRepository.getDefaultFillByChecklistId(checklist.id).map { DeskListData(checklist, it) }
                },
            ) { it.toList() }
        }
    }

    /** `null` = the read failed (logged) → Error + Retry; a retry re-subscribes everything. */
    private val dataFlow: Flow<Data?> = _retry.flatMapLatest {
        val layoutFlow = deskRepository.observeLayout().onEach { latestLayout = it }
        val completedFlow = _now.map { startOfDay(it) }.distinctUntilChanged()
            .flatMapLatest { since -> completedItems.observeItemsCompletedSince(since) }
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
        combine(layoutFlow, listsFlow, completedFlow, boundFillsFlow, deskPrefs.firstTickDone) { layout, lists, completed, bound, firstTick ->
            latestLists = lists
            val titles = lists.associate { it.checklist.id to it.checklist.deskTitle(inboxTitle) }
            Data(
                layout = layout,
                lists = lists,
                completed = completed.mapNotNull { c ->
                    val title = titles[c.checklistId] ?: return@mapNotNull null
                    DeskTask(item = c.item, checklistId = c.checklistId, listTitle = title, fillId = c.fillId)
                },
                boundFills = bound,
                firstTickDone = firstTick,
            )
        }.map<Data, Data?> { it }
            .catch { e ->
                logger.error(TAG, "desk data stream failed: ${e.message}", e)
                emit(null)
            }
    }

    override val screenState: StateFlow<DeskScreenState> = combine(
        dataFlow.onStart { emit(LOADING) },
        _now,
        _density,
        _ui,
        _templates,
    ) { data, now, density, ui, templates ->
        when {
            data == null || ui.seedFailed -> DeskScreenState.Error()
            data === LOADING || !data.layout.seeded -> DeskScreenState.Loading(showSkeleton = ui.skeletonDue)
            else -> {
                val view = buildDeskView(
                    DeskViewInput(
                        placements = data.layout.placements,
                        briefEnabled = data.layout.briefEnabled,
                        pullSettled = data.layout.pullSettled,
                        density = density,
                        lists = data.lists,
                        completed = data.completed,
                        boundFills = data.boundFills,
                        templates = templates,
                        nowMillis = now,
                        timeZone = timeZone(),
                        firstTickDone = data.firstTickDone,
                        inboxTitle = inboxTitle,
                        ghost = ui.ghost,
                        materializing = ui.materializing,
                        editing = ui.editMode != null,
                    ),
                )
                latestView = view
                DeskScreenState.Content(
                    todayEpochDay = view.todayEpochDay,
                    headline = view.headline,
                    pack = view.pack,
                    tiles = view.tiles,
                    isEmpty = view.isEmpty,
                    briefEnabled = data.layout.briefEnabled,
                    editMode = ui.editMode,
                    snackbar = ui.snackbar,
                    listPicker = ui.listPicker,
                )
            }
        }
    }.catch { e ->
        logger.error(TAG, "desk state failed: ${e.message}", e)
        emit(DeskScreenState.Error())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DeskScreenState.Loading())

    init {
        viewModelScope.launch {
            inboxTitle = runCatching { getString(Res.string.inbox_checklist_name) }.getOrDefault("")
            seedIfNeeded()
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
            is DeskIntent.OpenItem -> emit(DeskSideEffect.FocusItemInList(intent.target))
            DeskIntent.CloseItemSheet -> Unit // the sheet is the milestone-B shared holder; nothing is open here
            is DeskIntent.ChangeReminderTime -> emit(DeskSideEffect.OpenReminderPlanner(intent.target))
            DeskIntent.AddReminder -> emit(DeskSideEffect.OpenReminderPlanner(null))
            is DeskIntent.AddItemFor -> emit(DeskSideEffect.OpenAddItem(intent.day))
            is DeskIntent.OpenOverflow -> openOverflow(intent.day)

            is DeskIntent.OpenChecklist -> emit(DeskSideEffect.OpenChecklist(intent.checklistId, intent.fillId))
            is DeskIntent.StartNewRound -> startNewRound(intent.checklistId)
            is DeskIntent.OpenExample, is DeskIntent.ToggleExampleItem, is DeskIntent.AddItemToExample -> exampleTouched(intent)
            is DeskIntent.Capture -> {
                analytics.event(AnalyticsEvents.Desk.CAPTURE_TAPPED, mapOf(AnalyticsEvents.Desk.PARAM_KIND to intent.kind.wire()))
                emit(DeskSideEffect.OpenAnalyze(intent.kind))
            }
            is DeskIntent.OpenWeekDay -> emit(DeskSideEffect.OpenCalendar(intent.epochDay))
            is DeskIntent.OpenProject ->
                emit(intent.checklistId?.let { DeskSideEffect.OpenChecklist(it, null) } ?: DeskSideEffect.OpenProjects)
            DeskIntent.NewProject -> emit(DeskSideEffect.OpenNewProject)

            is DeskIntent.EnterEdit -> enterEdit(intent.entry)
            DeskIntent.ExitEdit -> exitEdit()
            is DeskIntent.SelectTile -> _ui.update { ui -> ui.copy(editMode = ui.editMode?.copy(selectedTileId = intent.tileId)) }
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

            is DeskIntent.SetHomeView -> setHomeView(intent.view)
            is DeskIntent.SetBriefEnabled -> setBriefEnabled(intent.enabled)
            DeskIntent.OpenHomeSettings -> emit(DeskSideEffect.OpenHomeSettings)

            is DeskIntent.RequestExport -> emit(DeskSideEffect.ShowExportManual)
            is DeskIntent.ExportResult -> when (intent.outcome) {
                DeskExportOutcome.Pinned -> emit(DeskSideEffect.ShowMessage(DeskMessage.PinnedToHomeScreen))
                DeskExportOutcome.Cancelled -> Unit
                DeskExportOutcome.Unsupported -> emit(DeskSideEffect.ShowExportManual)
                DeskExportOutcome.Failed -> emit(DeskSideEffect.ShowMessage(DeskMessage.ExportFailed))
            }
            DeskIntent.PinOfferShown, DeskIntent.PinOfferAccepted, DeskIntent.PinOfferDismissed -> Unit // pinOffer stays false until milestone B
        }
    }

    // ─── Lifecycle ──────────────────────────────────────────────────────────

    private fun onStarted(requested: DeskVisitSource) {
        if (started) return
        started = true
        val source = when {
            visitsInThisViewModel > 0 -> requested
            !processColdStartSeen -> DeskVisitSource.ColdStart.also { processColdStartSeen = true }
            else -> requested
        }
        visitsInThisViewModel++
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
        started = false
        tickerJob?.cancel()
        tickerJob = null
        // Leaving: the ghost drops and the pack closes; the snackbar drops (its op stays applied).
        ghostJob?.cancel()
        _ui.update { it.copy(ghost = null, snackbar = null) }
        undo = null
    }

    // ─── Seed + Morning brief ───────────────────────────────────────────────

    private suspend fun seedIfNeeded() {
        try {
            if (deskRepository.observeLayout().first().seeded) return
            val lists = listsFlow.first()
            val now = clock()
            val pending = pendingTasks(lists, inboxTitle)
            if (deskRepository.seedIfEmpty(seedLayout(composeBrief(lists, pending, now)))) {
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

    private suspend fun recomposeBrief(layout: DeskLayout, now: Long) {
        val lists = latestLists.ifEmpty { listsFlow.first() }
        val picks = composeBrief(lists, pendingTasks(lists, inboxTitle), now)
        val next = applyBrief(layout.placements, picks)
        if (next.map { it.copy(order = 0) } != normalizeOrder(layout.placements).map { it.copy(order = 0) }) {
            opMutex.withLock { deskRepository.applyPlacements(next, userEdit = false) }
        }
    }

    // ─── Items ──────────────────────────────────────────────────────────────

    private fun toggle(checklistId: Long, fillId: Long, itemId: String, checked: Boolean, surface: DeskItemSurface) {
        val key = "$fillId/$itemId"
        // Double tap: the second tap of the same row waits for nothing — it is dropped while the first
        // write is in flight, and a repeat with the same value is a no-op in the writer.
        if (!ticksInFlight.add(key)) return
        viewModelScope.launch {
            try {
                checkWriter.setChecked(
                    checklistId = checklistId,
                    fillId = fillId,
                    itemId = itemId,
                    checked = checked,
                    source = ANALYTICS_SOURCE_DESK,
                    surface = surface.wire(),
                )
                if (checked) runCatching { deskPrefs.markFirstTickDone() }
                    .onFailure { logger.warning(TAG, "markFirstTickDone failed: ${it.message}") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG, "desk tick failed for $itemId in fill $fillId: ${e.message}", e)
                emit(DeskSideEffect.ShowMessage(DeskMessage.ItemUpdateFailed))
            } finally {
                ticksInFlight.remove(key)
            }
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

    private fun exampleTouched(intent: DeskIntent) {
        // Materialising a virtual Example through the gallery's create path is milestone B. Until
        // then the touch must still answer the user, never fall through silently.
        logger.warning(TAG, "example touch before materialisation is wired: $intent")
        emit(DeskSideEffect.ShowMessage(DeskMessage.ExampleCreateFailed))
    }

    // ─── Edit mode + ops ────────────────────────────────────────────────────

    private fun enterEdit(entry: DeskEditEntry) {
        if (_ui.value.editMode != null) return
        editOpCount = 0
        // The edit grid packs without the brief: a ghost from the resting pack would sit in the wrong rows.
        ghostJob?.cancel()
        _ui.update { it.copy(editMode = DeskEditMode(entry), ghost = null) }
        analytics.event(AnalyticsEvents.Desk.EDIT_ENTERED, mapOf(AnalyticsEvents.Desk.PARAM_ENTRY to entry.name.lowercase()))
    }

    private fun exitEdit() {
        if (_ui.value.editMode == null) return
        ghostJob?.cancel()
        _ui.update { it.copy(editMode = null, ghost = null) }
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
        val visible = latestLayout?.let { l -> l.placements.count { l.briefEnabled || it.briefSlot == null } } ?: 0
        if (visible >= DESK_MAX_TILES) {
            emit(DeskSideEffect.ShowMessage(DeskMessage.HomeFull))
            return
        }
        val legal = if (size in kind.sizes) size else kind.defaultSize
        runOp(DeskOpKind.Add, subject = listTitle(binding), transform = { addTile(it, kind, legal, binding) }) {
            analytics.event(
                AnalyticsEvents.Desk.TILE_ADDED,
                mapOf(
                    AnalyticsEvents.Desk.PARAM_KIND to kind.name,
                    AnalyticsEvents.Desk.PARAM_SIZE to legal.name,
                    AnalyticsEvents.Desk.PARAM_SOURCE to source.wire(),
                ),
            )
        }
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
                ),
            )
            _ui.update { ui ->
                ui.copy(editMode = ui.editMode?.let { if (it.selectedTileId == tileId) it.copy(selectedTileId = null) else it })
            }
        }
    }

    private fun resizeTile(tileId: Long, size: DeskTileSize, source: DeskOpSource) {
        val tile = latestLayout?.placements?.firstOrNull { it.id == tileId }
        if (tile == null || size !in tile.kind.sizes || size == tile.size) {
            logger.warning(TAG, "resize ignored: tile=$tileId size=$size (current ${tile?.size})")
            if (tile == null) emit(DeskSideEffect.ShowMessage(DeskMessage.SaveFailed))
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
                ),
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
                ),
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
        viewModelScope.launch {
            opMutex.withLock {
                val current = latestLayout?.placements ?: deskRepository.observeLayout().first().placements
                val next = transform(current) ?: return@withLock
                try {
                    val snapshot = deskRepository.snapshot()
                    deskRepository.applyPlacements(next)
                    val opId = ++opCounter
                    undo = opId to snapshot
                    editOpCount++
                    _ui.update { it.copy(snackbar = DeskSnackbar(opId = opId, kind = kind, subject = subject)) }
                    afterPersist(next)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logger.error(TAG, "desk op $kind failed: ${e.message}", e)
                    emit(DeskSideEffect.ShowMessage(DeskMessage.SaveFailed))
                }
            }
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
        _ui.update { it.copy(snackbar = null, ghost = null) }
        viewModelScope.launch {
            opMutex.withLock {
                try {
                    deskRepository.restore(pending.second)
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
        _ui.update { if (it.snackbar?.opId == opId) it.copy(snackbar = null) else it }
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

    private fun setHomeView(view: HomeView) {
        viewModelScope.launch {
            if (homeView.switchTo(view, HomeViewSwitchEntry.DeskHeader)) {
                emit(DeskSideEffect.SwitchHomeView(view))
            } else {
                emit(DeskSideEffect.ShowMessage(DeskMessage.SaveFailed))
            }
        }
    }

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
                runCatching { recomposeBrief(deskRepository.observeLayout().first(), clock()) }
                    .onFailure { logger.error(TAG, "brief recomposition after enabling failed: ${it.message}", it) }
            }
        }
    }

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
        const val ANALYTICS_SOURCE_DESK = "desk"

        /** The first desk visit of the process is a cold start; later ones keep their own source. */
        var processColdStartSeen = false

        /** Placeholder before the first data emission (identity-compared, never rendered). */
        val LOADING = Data(
            layout = DeskLayout(placements = emptyList(), briefEnabled = true, seeded = false, pullSettled = false),
            lists = emptyList(),
            completed = emptyList(),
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
}

internal fun DeskItemSurface.wire(): String = when (this) {
    DeskItemSurface.Today -> AnalyticsEvents.Desk.SURFACE_DESK_TODAY
    DeskItemSurface.Checklist -> AnalyticsEvents.Desk.SURFACE_DESK_CHECKLIST
    DeskItemSurface.Reminder -> AnalyticsEvents.Desk.SURFACE_DESK_REMINDER
}

internal fun DeskCaptureKind.wire(): String = when (this) {
    DeskCaptureKind.Photo -> "photo"
    DeskCaptureKind.Pdf -> "pdf"
    DeskCaptureKind.Link -> "link"
}

package com.antonchuraev.homesearchchecklist.feature.home.presentation.detail

import androidx.lifecycle.viewModelScope
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsScreens
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AppViewModel
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentStoragePort
import com.antonchuraev.homesearchchecklist.core.common.api.currentTimeMillis
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavigator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.calendar.CalendarEventLauncher
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.calendar.buildCalendarEvent
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Attachment
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistNodeType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistViewMode
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.isReminderActive
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatEndCondition
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.SmartDateParser
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ItemReminderWriter
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.applyItemCheck
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.cancelItemAlarms
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.tree.ChecklistTree
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.PendingRepeatConfig
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderTab
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.ItemCreateReminderPreset
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.PendingItemAttachment
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.computePresetReminderAt
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.buildRepeatSummary
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.combinePickerResults
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.resolvePresetName
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.ProjectLookUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.moveDate
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.switchAlarm
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projects.ProjectLookEditor
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.UserLimits
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.canAddReminder
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetUserLimitsUseCase
import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.*
import org.jetbrains.compose.resources.getString
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.antonchuraev.homesearchchecklist.core.common.api.ActivationCoordinator
import com.antonchuraev.homesearchchecklist.core.common.api.NotificationPermissionSource
import com.antonchuraev.homesearchchecklist.core.common.api.notificationPermissionRequested
import com.antonchuraev.homesearchchecklist.core.common.api.notificationPermissionResult
import com.antonchuraev.homesearchchecklist.feature.home.presentation.notifications.NotificationsBannerSession
import com.antonchuraev.homesearchchecklist.feature.home.presentation.notifications.NotificationsBannerController
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.*

class ChecklistDetailViewModel(
    private val checklistId: Long,
    // Folder drill-down level. null = checklist root. Set per back-stack entry (each folder open
    // pushes a fresh ChecklistDetail route + a fresh ViewModel keyed by checklist+folder).
    private val currentFolderId: String? = null,
    private val repository: ChecklistRepository,
    private val navigator: AppNavigator,
    private val getUserLimitsUseCase: GetUserLimitsUseCase,
    private val analyticsTracker: AnalyticsTracker,
    private val reminderScheduler: ChecklistReminderScheduler,
    private val datastore: AppDatastore,
    private val smartDateParser: SmartDateParser,
    private val attachmentStorage: AttachmentStoragePort,
    private val calendarEventLauncher: CalendarEventLauncher,
    private val logger: AppLogger,
    // App-wide scope, outlives this back-stack entry. Needed only where a write must survive the
    // ViewModel that started it — see [confirmFolderDelete], which pops its own entry (and so
    // cancels viewModelScope) before the delete is persisted.
    private val appScope: CoroutineScope,
    // Process-wide session flags of the notifications-off banner (Koin singleton; App.kt feeds it
    // the foreground/background edges). Defaulted so hand-built VMs in tests need no wiring.
    private val notificationsBannerSession: NotificationsBannerSession =
        NotificationsBannerSession { kotlin.time.Clock.System.now().toEpochMilliseconds() },
    // While the one-time reminder opt-in sheet is pending the banner stays hidden (and unreported):
    // it would sit under the modal sheet asking the same question.
    private val activationCoordinator: ActivationCoordinator = ActivationCoordinator.NoOp,
) : AppViewModel<ChecklistDetailState, ChecklistDetailIntent, Nothing>() {

    /** First content emission evaluates the banner once; later emissions only re-check the nudge. */
    private var notificationsBannerEvaluated = false

    /** Shared notifications-off banner behaviour (same class drives the v2 Inbox banner). */
    private val notificationsBanner = NotificationsBannerController(
        scope = viewModelScope,
        screen = NotificationsBannerController.SCREEN_CHECKLIST,
        reminderScheduler = reminderScheduler,
        datastore = datastore,
        session = notificationsBannerSession,
        activationCoordinator = activationCoordinator,
        analytics = analyticsTracker,
        onTurnedOn = { updateContentState { it.copy(snackbarMessage = SNACKBAR_NOTIFICATIONS_ON) } },
    )

    /**
     * The one-time reminder sheet is up (or about to be): the recurring nudge must not spend its
     * show-once pref on a card drawn under the modal scrim — it gets its turn on a later visit.
     */
    private fun activationSheetPending(): Boolean = activationCoordinator.reminderOptInTarget.value != null

    /** Source of the reminder-flow permission ask in flight, captured at request time. */
    private var reminderPermissionSource: String? = null

    private val _screenState = MutableStateFlow<ChecklistDetailState>(ChecklistDetailState.Loading)
    override val screenState: StateFlow<ChecklistDetailState> = _screenState.asStateFlow()

    // userLimits is held in its own flow because the Loading → Content transition
    // (driven by checklist load) races with the GetUserLimits flow's first emission.
    // updateContentState{} is a no-op while state is still Loading, so writing
    // userLimits straight into screenState would lose the first emission and leave
    // every subsequent paywall gate seeing isPremium=false. Keeping it independent
    // ensures awaitUserLimits() always sees the latest value regardless of when
    // Content state was created.
    private val _userLimits = MutableStateFlow<UserLimits?>(null)

    /**
     * Backing flow for the inline add-item text field. Owned by the ViewModel so we can
     * debounce without touching Compose state. The screen mirrors [ChecklistDetailState.Content.pendingItemInput]
     * for display and fires [ChecklistDetailIntent.OnItemInputChanged] on each keystroke.
     */
    private val _pendingItemInput = MutableStateFlow("")

    /** Guard against rapid double-tap on the add button. */
    private var isAddingItem = false

    private var loadDataJob: Job? = null

    /** True when user navigated to exact alarm settings; used to detect return. */
    private var wentToExactAlarmSettings = false

    /** True when user navigated to full-screen-intent settings; used to detect return. */
    private var wentToFsiSettings = false

    private var pendingUndoJob: Job? = null

    /**
     * Guards against a double back-pop when the folder level we are standing on disappears.
     * Set once — either by [confirmFolderDelete] when the user deletes the current folder
     * locally (it pops synchronously to avoid a ghost frame), or by [loadData] when the same
     * folder is removed/flattened from another device or a parent back-stack entry and the Room
     * flow re-emits without it. Without this both paths could fire navigator.onBack() twice.
     */
    private var poppedMissingLevel = false

    /**
     * Guards the recurring-list nudge evaluation. Set true the first time the checklist reaches the
     * candidate state (root level, >=2 items, no repeat). Once started, the persisted show-once flag
     * decides whether to actually surface it — a repeated Room emission never re-evaluates.
     */
    private var recurringNudgeCheckStarted = false

    /** The shared write of a task's date and its alarm. */
    private val reminderWriter = ItemReminderWriter(repository, reminderScheduler, analyticsTracker)

    private val lookEditor = ProjectLookEditor(viewModelScope, repository, logger) {
        updateContentState { it.copy(snackbarMessage = SNACKBAR_PROJECT_LOOK_FAILED) }
    }

    init {
        loadData()
        observeInputForParsing()
        viewModelScope.launch {
            lookEditor.look.collect { look -> updateContentState { it.copy(projectLook = look) } }
        }
    }

    /** The system Inbox has no look of its own, like everywhere else in the app. */
    private fun openProjectLook() {
        val checklist = (_screenState.value as? ChecklistDetailState.Content)?.checklist
        if (checklist == null || checklist.isInbox) {
            logger.warning(TAG, "project look skipped: checklist=${checklist?.id} isInbox=${checklist?.isInbox}")
            return
        }
        lookEditor.open(ProjectLookUi(checklist.id, checklist.name, checklist.colorIndex, checklist.emoji))
    }

    /**
     * Debounced Smart Add parser. Mirrors [_pendingItemInput] into
     * [ChecklistDetailState.Content.pendingItemInput] and runs the parser 200ms after the
     * last keystroke, storing the result in [ChecklistDetailState.Content.parsedToken].
     *
     * Using a dedicated flow + debounce avoids invoking the regex parser on every character
     * and prevents unnecessary Compose recompositions from transient intermediate states.
     */
    @OptIn(kotlinx.coroutines.FlowPreview::class)
    private fun observeInputForParsing() {
        viewModelScope.launch {
            _pendingItemInput
                .debounce(200)
                .collect { text ->
                    val token = if (text.isNotBlank()) {
                        val now = Clock.System.now().toEpochMilliseconds()
                        smartDateParser.parse(text, now, TimeZone.currentSystemDefault())
                    } else {
                        null
                    }
                    updateContentState { it.copy(parsedToken = token) }
                }
        }
    }

    private fun loadData() {
        loadDataJob = viewModelScope.launch {
            combine(
                repository.observeChecklistById(checklistId),
                repository.getDefaultFillByChecklistId(checklistId),
                repository.getAdditionalFillsByChecklistId(checklistId)
            ) { checklist, defaultFill, additionalFills ->
                Triple(checklist, defaultFill, additionalFills)
            }.collect { (checklist, defaultFill, additionalFills) ->
                if (checklist == null || defaultFill == null) {
                    _screenState.value = ChecklistDetailState.NotFound
                    return@collect
                }

                // If the folder level we're standing on was deleted or flattened elsewhere (sync
                // from another device, or a cascade delete from a parent back-stack entry), its
                // node is gone from the template. Pop out instead of rendering a "ghost level"
                // (an empty list titled with the whole checklist's name). Guarded so we never
                // double-pop with confirmFolderDelete's synchronous local pop.
                val fid = currentFolderId
                if (fid != null && !poppedMissingLevel) {
                    val folderStillExists = checklist.foldersEnabled &&
                        checklist.items.any { it.id == fid && it.type == ChecklistNodeType.FOLDER }
                    if (!folderStillExists) {
                        poppedMissingLevel = true
                        navigator.onBack()
                        return@collect
                    }
                }

                updateOrCreateContentState(checklist, defaultFill, additionalFills.size)
            }
        }

        viewModelScope.launch {
            getUserLimitsUseCase().collect { userLimits ->
                _userLimits.value = userLimits
                updateContentState { it.copy(userLimits = userLimits) }
            }
        }
    }

    private fun updateOrCreateContentState(
        checklist: Checklist,
        defaultFill: ChecklistFill?,
        additionalFillsCount: Int
    ) {
        val sortedFill = defaultFill?.withSortedItems()
        val folderState = buildFolderState(checklist, sortedFill)
        val currentState = _screenState.value
        _screenState.value = if (currentState is ChecklistDetailState.Content) {
            // Keep `checklist` in sync with Room — name/items/reminders edited from
            // EditChecklistScreen or other writers must propagate live. The toggle
            // flags (separateCompleted/autoDeleteCompleted) are intentionally NOT
            // re-derived here because each toggle handler already updates them
            // optimistically and persists asynchronously; overwriting them on every
            // Flow emission would flicker the switches during in-flight writes.
            currentState.copy(
                checklist = checklist,
                defaultFill = sortedFill,
                additionalFillsCount = additionalFillsCount,
                foldersEnabled = folderState.foldersEnabled,
                currentFolderId = folderState.currentFolderId,
                currentFolderTitle = folderState.currentFolderTitle,
                folders = folderState.folders,
                visibleFillItemIds = folderState.visibleFillItemIds,
                levelNodes = folderState.levelNodes,
            )
        } else {
            // Pull the latest userLimits from its independent flow — it may have
            // already emitted while state was still Loading.
            ChecklistDetailState.Content(
                checklist = checklist,
                defaultFill = sortedFill,
                additionalFillsCount = additionalFillsCount,
                userLimits = _userLimits.value,
                separateCompleted = checklist.separateCompleted,
                autoDeleteCompleted = checklist.autoDeleteCompleted,
                foldersEnabled = folderState.foldersEnabled,
                currentFolderId = folderState.currentFolderId,
                currentFolderTitle = folderState.currentFolderTitle,
                folders = folderState.folders,
                visibleFillItemIds = folderState.visibleFillItemIds,
                levelNodes = folderState.levelNodes,
            )
        }

        // Banner first, nudge after it in the SAME coroutine: the nudge's show-once pref must only be
        // spent when the card is actually drawn, and the banner wins the slot.
        if (!notificationsBannerEvaluated) {
            notificationsBannerEvaluated = true
            notificationsBanner.start(reminderVariant = {
                (_screenState.value as? ChecklistDetailState.Content)?.checklist
                    ?.let { it.reminderAt != null || it.repeatRule != null } == true
            })
            // Mirror the controller into UiState. Banner wins the slot: a nudge already on screen
            // yields (its pref is already spent — it simply is not drawn twice).
            viewModelScope.launch {
                notificationsBanner.banner.collect { banner ->
                    updateContentState {
                        it.copy(notificationsBanner = banner, showRecurringNudge = it.showRecurringNudge && banner == null)
                    }
                }
            }
            viewModelScope.launch {
                val bannerVisible = notificationsBanner.refresh()
                if (!bannerVisible && !activationSheetPending()) maybeShowRecurringNudge(checklist, sortedFill)
            }
        } else if (notificationsBanner.banner.value == null && !activationSheetPending()) {
            maybeShowRecurringNudge(checklist, sortedFill)
        }
    }

    /**
     * Snapshot of the folder-tree fields for the current drill-down level, derived purely
     * from the template [Checklist.items] (+ fill items, for folder progress).
     *
     * When [Checklist.foldersEnabled] is false the tree is collapsed to "flat list" semantics:
     * no folders, no filtering ([FolderStateSnapshot.visibleFillItemIds] == null → the screen
     * renders every fill item, exactly as before this feature).
     */
    private fun buildFolderState(
        checklist: Checklist,
        fill: ChecklistFill?,
    ): FolderStateSnapshot {
        if (!checklist.foldersEnabled) {
            return FolderStateSnapshot(
                foldersEnabled = false,
                currentFolderId = null,
                currentFolderTitle = null,
                folders = emptyList(),
                visibleFillItemIds = null,
                levelNodes = emptyList(),
            )
        }

        val items = checklist.items
        val fillItems = fill?.items.orEmpty()

        // Children of the current level in TEMPLATE order (folders + leaves intermixed). This single
        // ordered list backs both the folder rows and the mixed reorderable list (levelNodes), so a
        // folder keeps its real position relative to sibling items.
        val levelChildren = ChecklistTree.childrenOf(items, currentFolderId)

        // The fill-item id linked to each leaf template node (stable templateItemId link).
        val fillIdByTemplateId: Map<String, String> = buildMap {
            for (fillItem in fillItems) {
                val templateId = fillItem.templateItemId ?: continue
                // First linked row wins (defensive against duplicate links in corrupted data).
                // NB: Map.putIfAbsent is JVM-only — not available in Kotlin/Wasm common stdlib.
                if (!containsKey(templateId)) put(templateId, fillItem.id)
            }
        }

        // Fallback for UNLINKED fill rows (templateItemId == null — legacy rows, or rows added by a
        // path that didn't set the link, e.g. the AI-chat add). Keyed by text so a template leaf whose
        // fill row lost its link can still be matched and rendered at its TEMPLATE position, instead of
        // being dumped at the bottom by the legacy-rows pass below. First unlinked row per text wins.
        val unlinkedFillIdByText: Map<String, String> = buildMap {
            for (fillItem in fillItems) {
                if (fillItem.templateItemId != null) continue
                if (!containsKey(fillItem.text)) put(fillItem.text, fillItem.id)
            }
        }

        val folderModels = mutableListOf<FolderUiModel>()
        val levelNodes = mutableListOf<LevelNode>()
        val visibleIds = LinkedHashSet<String>()

        for (child in levelChildren) {
            if (child.type == ChecklistNodeType.FOLDER) {
                val progress = ChecklistTree.folderProgress(items, fillItems, child.id)
                // A folder owns a flat fill row (created in createFolder, linked by templateItemId);
                // its reminder fields live there exactly like a leaf's. Legacy folders without a row
                // simply read hasReminder = false until a reminder is set (the row is created lazily).
                val hasReminder = fillItems
                    .firstOrNull { it.templateItemId == child.id }
                    ?.isReminderActive(currentTimeMillis()) == true
                val model = FolderUiModel(
                    id = child.id,
                    name = child.text,
                    checked = progress.checked,
                    total = progress.total,
                    hasReminder = hasReminder,
                )
                folderModels += model
                levelNodes += LevelNode.Folder(model)
            } else {
                // Leaf — resolve its fill row by the stable templateItemId link first; fall back to a
                // text match against UNLINKED legacy rows so a leaf whose row lost its link still
                // renders at its TEMPLATE position (not dumped at the bottom by the legacy-rows pass).
                // This was the "new item lands in the middle" bug: linked new items render here while
                // unlinked old items got pushed PAST them by the fallback below.
                val fillId = fillIdByTemplateId[child.id] ?: unlinkedFillIdByText[child.text] ?: continue
                if (fillId in visibleIds) continue // guard: one unlinked row matched by two same-text leaves
                visibleIds += fillId
                levelNodes += LevelNode.Leaf(fillId)
            }
        }

        // Legacy fill rows WITHOUT a template link only surface at the root level so they never
        // silently disappear inside a folder. Append them after the linked children (they have no
        // template node to interleave with) so they stay visible and reorderable.
        if (currentFolderId == null) {
            for (fillItem in fillItems) {
                // Only TRULY orphaned rows — those NOT already matched to a template leaf by id or by
                // the text fallback above. Without the `!in visibleIds` guard a text-matched row would
                // be appended a second time (duplicate LazyColumn key).
                if (fillItem.templateItemId == null && fillItem.id !in visibleIds) {
                    visibleIds += fillItem.id
                    levelNodes += LevelNode.Leaf(fillItem.id)
                }
            }
        }

        // Current folder title from the template node (last element of its ancestor path = the node).
        val title = currentFolderId?.let { id ->
            ChecklistTree.ancestorPath(items, id).lastOrNull()?.text
        }

        return FolderStateSnapshot(
            foldersEnabled = true,
            currentFolderId = currentFolderId,
            currentFolderTitle = title,
            folders = folderModels,
            visibleFillItemIds = visibleIds,
            levelNodes = levelNodes,
        )
    }

    /** Internal carrier for the folder-tree fields derived in [buildFolderState]. */
    private data class FolderStateSnapshot(
        val foldersEnabled: Boolean,
        val currentFolderId: String?,
        val currentFolderTitle: String?,
        val folders: List<FolderUiModel>,
        val visibleFillItemIds: Set<String>?,
        val levelNodes: List<LevelNode>,
    )

    /**
     * Returns a copy of this fill with items sorted by priority DESC then by
     * their original list position ASC (index in the list = position proxy).
     *
     * Starred items (priority = 1) float to the top; within each priority group
     * the original insertion order is preserved. This sort is applied at the
     * state-mapping layer only — the persisted fill order is not changed, so
     * drag-to-reorder still works correctly (reorder writes orderedItemIds back
     * to persistence and the next Room emission re-sorts for display).
     */
    private fun ChecklistFill.withSortedItems(): ChecklistFill {
        val sorted = items
            .mapIndexed { index, item -> item to index }
            .sortedWith(compareByDescending<Pair<ChecklistFillItem, Int>> { it.first.priority }
                .thenBy { it.second })
            .map { it.first }
        return if (sorted == items) this else copy(items = sorted)
    }

    override fun onIntent(intent: ChecklistDetailIntent) {
        when (intent) {
            ChecklistDetailIntent.OnBackClick -> navigator.onBack()
            ChecklistDetailIntent.OnEditChecklistClick -> navigator.navigateToEditChecklist(checklistId)
            ChecklistDetailIntent.OnProjectLookClick -> openProjectLook()
            is ChecklistDetailIntent.OnProjectColorSelected -> lookEditor.setColor(intent.colorIndex)
            is ChecklistDetailIntent.OnProjectEmojiSelected -> lookEditor.setEmoji(intent.emoji)
            ChecklistDetailIntent.OnProjectLookDismiss -> lookEditor.dismiss()
            ChecklistDetailIntent.OnShareClick -> navigator.navigateToShareChecklist(checklistId)
            ChecklistDetailIntent.OnDeleteChecklistClick -> updateContentState { it.copy(showDeleteConfirmation = true) }
            ChecklistDetailIntent.OnConfirmDeleteChecklist -> deleteChecklist()
            ChecklistDetailIntent.OnDismissDeleteConfirmation -> updateContentState { it.copy(showDeleteConfirmation = false) }
            ChecklistDetailIntent.OnDeleteCorruptedChecklist -> deleteCorruptedChecklist()
            is ChecklistDetailIntent.OnItemCheckedChange -> updateItemChecked(intent.itemId, intent.checked)
            is ChecklistDetailIntent.OnAddNoteClick -> openNoteDialog(intent.itemId)
            is ChecklistDetailIntent.OnItemInputChanged -> handleItemInputChanged(intent.text)
            ChecklistDetailIntent.OnAddItemWithParse -> addItemWithParse()
            is ChecklistDetailIntent.OnOpenFolder -> navigator.navigateToFolder(checklistId, intent.folderId)
            ChecklistDetailIntent.OnCreateFolder -> createFolder()

            // ── Folder node actions (Phase 4) ──
            is ChecklistDetailIntent.OnFolderLongPress ->
                // Open the sheet in view mode (clear any stale inline-rename draft from a prior open).
                updateContentState {
                    it.copy(
                        folderActionsSheetFor = intent.folderId,
                        folderRenameForId = null,
                        folderRenameDraft = "",
                    )
                }
            ChecklistDetailIntent.OnDismissFolderActions ->
                // Closing the sheet also leaves inline-rename mode so the next open starts clean.
                updateContentState {
                    it.copy(
                        folderActionsSheetFor = null,
                        folderRenameForId = null,
                        folderRenameDraft = "",
                    )
                }

            is ChecklistDetailIntent.OnRenameFolder -> startFolderRename(intent.folderId)
            is ChecklistDetailIntent.OnFolderRenameDraftChange ->
                updateContentState { it.copy(folderRenameDraft = intent.text) }
            ChecklistDetailIntent.OnConfirmRenameFolder -> confirmFolderRename()
            ChecklistDetailIntent.OnDismissRenameFolder ->
                updateContentState { it.copy(folderRenameForId = null, folderRenameDraft = "") }

            is ChecklistDetailIntent.OnMoveNodeRequested -> openMoveSheet(intent.nodeId)
            is ChecklistDetailIntent.OnMoveNodeToFolder -> moveNodeToFolder(intent.nodeId, intent.targetFolderId)
            ChecklistDetailIntent.OnDismissMoveSheet ->
                updateContentState { it.copy(moveSheetForNodeId = null, moveTargets = emptyList()) }

            is ChecklistDetailIntent.OnFolderReminderClick -> handleFolderReminderClick(intent.folderId)
            is ChecklistDetailIntent.OnDeleteFolder -> requestFolderDelete(intent.folderId)
            ChecklistDetailIntent.OnConfirmDeleteFolder -> confirmFolderDelete()
            ChecklistDetailIntent.OnDismissDeleteFolder ->
                updateContentState { it.copy(pendingFolderDeleteId = null, pendingFolderDeleteCount = 0) }
            is ChecklistDetailIntent.OnNoteChanged -> updateContentState { it.copy(editingNote = intent.note) }
            ChecklistDetailIntent.OnSaveNote -> saveNote()
            ChecklistDetailIntent.OnDismissNoteDialog -> updateContentState { it.copy(noteDialogItemId = null, editingNote = "") }
            ChecklistDetailIntent.OnViewAllFillsClick -> navigator.navigateToFillsList(checklistId)
            ChecklistDetailIntent.OnAddFillClick -> handleAddFillClick()
            ChecklistDetailIntent.OnAddFillViaAiClick -> handleAddFillViaAiClick()
            ChecklistDetailIntent.OnFillTargetSheetDismiss -> updateContentState { it.copy(showFillTargetSheet = false) }
            ChecklistDetailIntent.OnFillMainChecklistSelected -> handleFillMainChecklistSelected()
            ChecklistDetailIntent.OnCreateNewFillSelected -> handleCreateNewFillSelected()
            ChecklistDetailIntent.OnDismissAddFillDialog -> updateContentState { it.copy(showAddFillDialog = false) }
            is ChecklistDetailIntent.OnNewFillNameChanged -> updateContentState { it.copy(newFillName = intent.name, fillNameError = null) }
            ChecklistDetailIntent.OnConfirmAddFill -> createNewFill()
            ChecklistDetailIntent.OnDismissFillLimitDialog -> updateContentState { it.copy(showFillLimitDialog = false) }
            ChecklistDetailIntent.OnUpgradeToPremiumClick -> {
                updateContentState { it.copy(showFillLimitDialog = false) }
                navigator.navigateToPaywall(source = "detail_fill_limit")
            }

            // Item reorder and delete
            is ChecklistDetailIntent.OnFinalizeReorder -> finalizeReorder(intent.orderedItemIds)
            is ChecklistDetailIntent.OnSwipeDeleteItem -> swipeDeleteItem(intent.itemId)
            ChecklistDetailIntent.OnUndoDeleteItem -> undoDeleteItem()

            // Overflow menu
            ChecklistDetailIntent.OnOverflowMenuClick -> {
                updateContentState { it.copy(showOverflowSheet = true) }
                analyticsTracker.event(AnalyticsEvents.DetailUi.OVERFLOW_MENU_OPENED)
            }
            ChecklistDetailIntent.OnDismissOverflowSheet -> updateContentState { it.copy(showOverflowSheet = false) }
            ChecklistDetailIntent.OnToggleSeparateCompleted -> toggleSeparateCompleted()
            ChecklistDetailIntent.OnToggleAutoDeleteCompleted -> toggleAutoDeleteCompleted()
            ChecklistDetailIntent.OnToggleFoldersEnabled -> toggleFoldersEnabled()
            ChecklistDetailIntent.OnConfirmDisableFolders -> confirmDisableFolders()
            ChecklistDetailIntent.OnDismissDisableFolders ->
                updateContentState { it.copy(showFlattenFoldersConfirm = false) }
            ChecklistDetailIntent.OnDeleteCompletedItems -> deleteCompletedItems()

            // Notification permission
            is ChecklistDetailIntent.OnNotificationPermissionResult -> handleNotificationPermissionResult(intent)
            ChecklistDetailIntent.OnNotificationPermissionRequested -> handleNotificationPermissionRequested()
            is ChecklistDetailIntent.OnNotificationsStatusCheck -> notificationsBanner.onStatusCheck(intent.settingsRequired)
            is ChecklistDetailIntent.OnNotificationsBannerCta -> notificationsBanner.onCta(intent.action)
            is ChecklistDetailIntent.OnNotificationsBannerPermissionResult -> notificationsBanner.onPermissionResult(intent.result)
            ChecklistDetailIntent.OnNotificationsBannerDismiss -> notificationsBanner.onDismiss()
            ChecklistDetailIntent.OnNotificationPermissionSkip -> handleNotificationPermissionSkip()
            ChecklistDetailIntent.OnDismissNotificationPermissionSheet -> handleNotificationPermissionSkip()

            // Reminders
            ChecklistDetailIntent.OnReminderClick -> handleReminderClick()
            is ChecklistDetailIntent.OnReminderPresetSelected -> {
                val now = Clock.System.now().toEpochMilliseconds()
                if (intent.triggerAtMillis <= now) return
                saveReminder(intent.triggerAtMillis)
                updateContentState { it.copy(showReminderSheet = false) }
            }
            // The scope that opened the picker (item or checklist) is captured BEFORE the item sheet is
            // cleared, so OnTimeSelected routes the save. null itemReminderSheetFor = the checklist.
            ChecklistDetailIntent.OnCustomDateRequested ->
                openCustomPicker((_screenState.value as? ChecklistDetailState.Content)?.itemReminderSheetFor)
            is ChecklistDetailIntent.OnDateSelected -> {
                val tz = TimeZone.currentSystemDefault()
                val nowLocal = Clock.System.now().toLocalDateTime(tz)
                val selectedDate = Instant.fromEpochMilliseconds(intent.dateMillis)
                    .toLocalDateTime(TimeZone.UTC).date
                val isToday = selectedDate == nowLocal.date
                val initialHour = if (isToday) (nowLocal.hour + 1).coerceAtMost(23) else 9
                updateContentState {
                    it.copy(
                        customPickerDateMillis = intent.dateMillis,
                        customPickerInitialHour = initialHour,
                        isCustomTimeInPast = false
                    )
                }
            }
            is ChecklistDetailIntent.OnCustomTimeChanged -> {
                val state = (_screenState.value as? ChecklistDetailState.Content) ?: return
                val dateMillis = state.customPickerDateMillis ?: return
                val tz = TimeZone.currentSystemDefault()
                val nowLocal = Clock.System.now().toLocalDateTime(tz)
                val selectedDate = Instant.fromEpochMilliseconds(dateMillis)
                    .toLocalDateTime(TimeZone.UTC).date
                val isToday = selectedDate == nowLocal.date
                val isInPast = isToday &&
                    LocalTime(intent.hour, intent.minute) <= nowLocal.time
                updateContentState { it.copy(isCustomTimeInPast = isInPast) }
            }
            is ChecklistDetailIntent.OnTimeSelected -> {
                val content = (_screenState.value as? ChecklistDetailState.Content) ?: return
                val dateMillis = content.customPickerDateMillis ?: return
                val triggerAt = combinePickerResults(dateMillis, intent.hour, intent.minute)
                val now = Clock.System.now().toEpochMilliseconds()
                if (triggerAt <= now) return
                // Item-create scope: stage the resolved time on the chip state (CUSTOM preset) instead
                // of persisting to any existing item/checklist — the item doesn't exist yet.
                if (content.customPickerForItemCreate) {
                    updateContentState {
                        it.copy(
                            itemCreateReminderAt = triggerAt,
                            itemCreateReminderPreset = ItemCreateReminderPreset.CUSTOM,
                            showCustomPicker = false,
                            customPickerDateMillis = null,
                            customPickerForItemCreate = false,
                        )
                    }
                    return
                }
                // Route to the scope that opened the picker: a per-item reminder when an
                // itemId was captured, otherwise the checklist-level reminder. Without this
                // branch a custom date+time chosen from the item sheet was saved on the whole
                // checklist (the shared picker carries no scope of its own).
                val itemId = content.customPickerItemId
                if (itemId != null && itemId == content.itemDetailsSheetFor) {
                    // Picked from the task sheet itself, which is still open behind the picker.
                    setItemDate(itemId, triggerAt)
                } else if (itemId != null) {
                    saveItemReminder(
                        itemId, triggerAt, repeatRule = null, repeatTimeOfDayMinutes = null,
                        fullScreen = content.itemReminderFullScreen
                    )
                } else {
                    saveReminder(triggerAt)
                }
                updateContentState {
                    it.copy(showCustomPicker = false, customPickerDateMillis = null, customPickerItemId = null)
                }
            }
            ChecklistDetailIntent.OnRemoveReminder -> {
                removeReminder()
                updateContentState { it.copy(showReminderSheet = false) }
            }
            ChecklistDetailIntent.OnDismissReminderUI -> {
                updateContentState {
                    it.copy(
                        showReminderSheet = false,
                        showCustomPicker = false,
                        customPickerDateMillis = null,
                        customPickerItemId = null,
                        customPickerForItemCreate = false,
                        pendingRepeatConfig = null,
                        showEndConditionPicker = false,
                        reminderSheetLocked = false,
                    )
                }
            }

            // Reminder sheet tab switching
            is ChecklistDetailIntent.OnReminderTabSelected -> handleReminderTabSelected(intent.tab)

            // Repeat schedule
            is ChecklistDetailIntent.OnRepeatTypeSelected -> handleRepeatTypeSelected(intent.type)
            is ChecklistDetailIntent.OnSmartPresetSelected -> updatePendingRepeatConfig { intent.config }
            is ChecklistDetailIntent.OnRepeatIntervalChanged -> updatePendingRepeatConfig { it.copy(interval = intent.interval.coerceIn(1, 99), isCustom = true) }
            is ChecklistDetailIntent.OnWeekDayToggled -> toggleWeekDay(intent.dayNumber)
            is ChecklistDetailIntent.OnResetChecksToggled -> updatePendingRepeatConfig { it.copy(resetChecks = intent.enabled) }
            ChecklistDetailIntent.OnRecurringNudgeAccepted -> acceptRecurringNudge()
            ChecklistDetailIntent.OnRecurringNudgeDismissed -> dismissRecurringNudge()
            is ChecklistDetailIntent.OnRepeatTimeChanged -> updatePendingRepeatConfig { it.copy(timeHour = intent.hour, timeMinute = intent.minute) }
            ChecklistDetailIntent.OnSaveRepeatSchedule -> saveRepeatSchedule()
            ChecklistDetailIntent.OnRemoveRepeatSchedule -> removeRepeatSchedule()

            // End condition
            ChecklistDetailIntent.OnEndConditionClick -> updateContentState { it.copy(showEndConditionPicker = true) }
            is ChecklistDetailIntent.OnEndConditionSelected -> {
                updatePendingRepeatConfig { it.copy(endCondition = intent.condition) }
                updateContentState { it.copy(showEndConditionPicker = false) }
            }
            ChecklistDetailIntent.OnDismissEndConditionPicker -> updateContentState { it.copy(showEndConditionPicker = false) }

            // Exact alarm permission
            ChecklistDetailIntent.OnExactAlarmOpenSettings -> handleExactAlarmOpenSettings()
            ChecklistDetailIntent.OnExactAlarmSkip -> handleExactAlarmSkip()
            is ChecklistDetailIntent.OnExactAlarmDontShowChanged -> {
                updateContentState { it.copy(exactAlarmDontShowAgain = intent.checked) }
            }
            ChecklistDetailIntent.OnDismissExactAlarmSheet -> handleExactAlarmSkip()

            // Full-screen-intent (alarm-style) permission
            is ChecklistDetailIntent.OnItemReminderFullScreenToggled ->
                handleItemReminderFullScreenToggled(intent.enabled)
            is ChecklistDetailIntent.OnChecklistReminderFullScreenToggled ->
                handleChecklistReminderFullScreenToggled(intent.enabled)
            ChecklistDetailIntent.OnFsiOpenSettings -> handleFsiOpenSettings()
            ChecklistDetailIntent.OnFsiSkip -> handleFsiSkip()
            is ChecklistDetailIntent.OnFsiDontShowChanged -> {
                updateContentState { it.copy(fsiDontShowAgain = intent.checked) }
            }
            ChecklistDetailIntent.OnDismissFsiSheet -> handleFsiSkip()

            // Analytics-only intents
            is ChecklistDetailIntent.OnCompletedSectionToggle -> {
                val eventName = if (intent.expanded) {
                    AnalyticsEvents.DetailUi.COMPLETED_SECTION_EXPANDED
                } else {
                    AnalyticsEvents.DetailUi.COMPLETED_SECTION_COLLAPSED
                }
                analyticsTracker.event(eventName, mapOf(AnalyticsParams.COMPLETED_COUNT to intent.completedCount.toString()))
            }
            ChecklistDetailIntent.OnQuickAddOpened -> {
                analyticsTracker.event(AnalyticsEvents.DetailUi.QUICK_ADD_OPENED)
            }
            is ChecklistDetailIntent.OnQuickAddCancelled -> {
                analyticsTracker.event(AnalyticsEvents.DetailUi.QUICK_ADD_CANCELLED, mapOf(AnalyticsParams.HAD_TEXT to intent.hadText.toString()))
            }

            // ── Item-create dock mode ──
            is ChecklistDetailIntent.OnDockItemCreateOpened -> openItemCreateMode(intent.targetWeekday)
            ChecklistDetailIntent.OnDockItemCreateClosed -> closeItemCreateMode()
            ChecklistDetailIntent.OnItemCreateDismissed -> dismissItemCreateMode()
            is ChecklistDetailIntent.OnItemCreatePresetSelected -> selectItemCreatePreset(intent.preset)
            ChecklistDetailIntent.OnItemCreateReminderPickRequested -> {
                val tz = TimeZone.currentSystemDefault()
                val todayDate = Clock.System.now().toLocalDateTime(tz).date
                val todayUtcMidnight = LocalDateTime(todayDate, LocalTime(0, 0))
                    .toInstant(TimeZone.UTC).toEpochMilliseconds()
                updateContentState {
                    it.copy(
                        customPickerForItemCreate = true,
                        customPickerItemId = null,
                        itemReminderSheetFor = null,
                        showReminderSheet = false,
                        // Close the repeat sheet if the pick was launched from its ONCE tab.
                        itemCreateRepeatSheetOpen = false,
                        itemCreateRepeatSheetLocked = false,
                        showCustomPicker = true,
                        customPickerDateMillis = null,
                        customPickerMinDateMillis = todayUtcMidnight,
                        customPickerInitialHour = 9,
                        isCustomTimeInPast = false,
                    )
                }
            }
            is ChecklistDetailIntent.OnItemCreateRepeatTabSelected -> updateContentState {
                if (intent.tab == ReminderTab.REPEAT && it.pendingRepeatConfig == null) {
                    it.copy(
                        activeReminderTab = intent.tab,
                        pendingRepeatConfig = it.itemCreateRepeat ?: PendingRepeatConfig(),
                    )
                } else {
                    it.copy(activeReminderTab = intent.tab)
                }
            }
            is ChecklistDetailIntent.OnItemCreateReminderSet -> updateContentState {
                it.copy(
                    itemCreateReminderAt = intent.at,
                    itemCreateReminderPreset = if (intent.at != null) ItemCreateReminderPreset.CUSTOM else null,
                    itemCreateRepeatSheetOpen = false,
                    itemCreateRepeatSheetLocked = false,
                    pendingRepeatConfig = null,
                    repeatRuleSummary = null,
                )
            }
            ChecklistDetailIntent.OnItemCreateImportantToggled ->
                updateContentState { it.copy(itemCreateImportant = !it.itemCreateImportant) }
            ChecklistDetailIntent.OnItemCreateRepeatRequested -> openItemCreateRepeatSheet()
            ChecklistDetailIntent.OnItemCreateRepeatSaved -> {
                val config = (_screenState.value as? ChecklistDetailState.Content)?.pendingRepeatConfig
                updateContentState {
                    it.copy(
                        itemCreateRepeat = config,
                        itemCreateRepeatSheetOpen = false,
                        itemCreateRepeatSheetLocked = false,
                        pendingRepeatConfig = null,
                        repeatRuleSummary = null,
                        showEndConditionPicker = false,
                    )
                }
            }
            ChecklistDetailIntent.OnItemCreateRepeatRemoved -> updateContentState {
                it.copy(
                    itemCreateRepeat = null,
                    itemCreateRepeatSheetOpen = false,
                    itemCreateRepeatSheetLocked = false,
                    pendingRepeatConfig = null,
                    repeatRuleSummary = null,
                )
            }
            ChecklistDetailIntent.OnDismissItemCreateRepeatSheet -> updateContentState {
                it.copy(
                    itemCreateRepeatSheetOpen = false,
                    itemCreateRepeatSheetLocked = false,
                    pendingRepeatConfig = null,
                    repeatRuleSummary = null,
                    showEndConditionPicker = false,
                )
            }

            ChecklistDetailIntent.OnReturnedFromSettings -> handleReturnedFromSettings()
            ChecklistDetailIntent.OnSnackbarDismissed -> {
                updateContentState { it.copy(snackbarMessage = null) }
            }

            // Weekly mode
            is ChecklistDetailIntent.OnAddItemToDay -> addItemToDay(intent.weekday, intent.text)
            is ChecklistDetailIntent.OnItemLongPressForMove -> {
                updateContentState { it.copy(moveToDayItemId = intent.itemId) }
            }
            is ChecklistDetailIntent.OnMoveItemToDay -> moveItemToDay(intent.itemId, intent.targetWeekday)
            ChecklistDetailIntent.OnDismissMoveToDaySheet -> {
                updateContentState { it.copy(moveToDayItemId = null) }
            }

            // Item details sheet
            is ChecklistDetailIntent.OnItemTapForDetails -> updateContentState { it.copy(itemDetailsSheetFor = intent.itemId) }
            ChecklistDetailIntent.OnDismissItemDetailsSheet -> updateContentState {
                it.copy(
                    itemDetailsSheetFor = null,
                    editingItemTextFor = null,
                    editingItemTextDraft = ""
                )
            }
            is ChecklistDetailIntent.OnDeleteItemFromSheet -> deleteItemFromSheet(intent.itemId)

            // Inline text edit inside ItemDetailsSheet
            is ChecklistDetailIntent.OnStartItemTextEdit -> startItemTextEdit(intent.itemId)
            is ChecklistDetailIntent.OnItemTextDraftChange -> updateItemTextDraft(intent.text)
            ChecklistDetailIntent.OnConfirmItemTextEdit -> confirmItemTextEdit()
            ChecklistDetailIntent.OnCancelItemTextEdit -> cancelItemTextEdit()

            // Reminder paywall upgrade from locked banner
            ChecklistDetailIntent.OnReminderUpgradeClick -> {
                updateContentState {
                    it.copy(
                        showReminderSheet = false,
                        reminderSheetLocked = false,
                        itemCreateRepeatSheetOpen = false,
                        itemCreateRepeatSheetLocked = false,
                    )
                }
                navigator.navigateToPaywall(source = "detail_reminder_limit")
            }
            ChecklistDetailIntent.OnItemReminderUpgradeClick -> {
                updateContentState { it.copy(itemReminderSheetFor = null, itemReminderSheetLocked = false) }
                navigator.navigateToPaywall(source = "detail_item_reminder_limit")
            }

            // Attachments
            is ChecklistDetailIntent.OnAddImageAttachment -> handleAddAttachment(intent.itemId, isImage = true)
            is ChecklistDetailIntent.OnAddFileAttachment -> handleAddAttachment(intent.itemId, isImage = false)
            is ChecklistDetailIntent.OnAttachmentPicked -> handleAttachmentPicked(intent)
            is ChecklistDetailIntent.OnAttachmentClick -> handleOpenViewer(intent.attachmentId)
            ChecklistDetailIntent.OnCloseAttachmentViewer -> updateContentState { it.copy(attachmentViewerState = null) }
            is ChecklistDetailIntent.OnDeleteAttachment -> handleDeleteAttachment(intent.itemId, intent.attachmentId)
            is ChecklistDetailIntent.OnOpenAttachmentExternally -> handleOpenExternally(intent.attachmentId)
            ChecklistDetailIntent.OnImagePickerLaunched -> updateContentState { it.copy(triggerImagePicker = false) }
            ChecklistDetailIntent.OnFilePickerLaunched -> updateContentState { it.copy(triggerFilePicker = false) }

            // Item-create attachments (staged before the item exists)
            ChecklistDetailIntent.OnItemCreateAttachClick -> handleItemCreateAttachClick()
            is ChecklistDetailIntent.OnItemCreateAttachmentPicked -> handleItemCreatePicked(intent)
            ChecklistDetailIntent.OnItemCreatePickerLaunched ->
                updateContentState { it.copy(triggerItemCreatePicker = false) }
            is ChecklistDetailIntent.OnRemoveItemCreatePendingAttachment -> updateContentState { s ->
                s.copy(
                    itemCreatePendingAttachments =
                        s.itemCreatePendingAttachments.filterNot { it.sourcePath == intent.sourcePath },
                )
            }
            ChecklistDetailIntent.OnOpenExternallyDispatched -> updateContentState {
                it.copy(pendingOpenExternallyPath = null, pendingOpenExternallyMimeType = null)
            }

            // Priority
            is ChecklistDetailIntent.OnToggleItemPriority -> toggleItemPriority(intent.itemId)

            // Per-item reminders
            is ChecklistDetailIntent.OnItemReminderClick -> handleItemReminderClick(intent.itemId)
            is ChecklistDetailIntent.OnSaveItemReminder -> saveItemReminder(
                intent.itemId, intent.reminderAt, intent.repeatRule, intent.repeatTimeOfDayMinutes,
                intent.fullScreen
            )
            is ChecklistDetailIntent.OnRemoveItemReminder -> removeItemReminder(intent.itemId)
            is ChecklistDetailIntent.OnItemDateSet -> setItemDate(intent.itemId, intent.atMillis)
            is ChecklistDetailIntent.OnItemDatePick -> openItemDatePicker(intent.itemId)
            is ChecklistDetailIntent.OnItemRepeatClick -> handleItemReminderClick(intent.itemId, ReminderTab.REPEAT)
            is ChecklistDetailIntent.OnItemAlarmChange -> setItemAlarm(intent.itemId, intent.enabled)
            ChecklistDetailIntent.OnDismissItemReminderSheet -> {
                updateContentState {
                    it.copy(
                        itemReminderSheetFor = null,
                        itemReminderSheetLocked = false,
                        pendingRepeatConfig = null,
                        repeatRuleSummary = null,
                        showEndConditionPicker = false
                    )
                }
            }
            is ChecklistDetailIntent.OnItemReminderTabSelected -> {
                updateContentState { it.copy(activeItemReminderTab = intent.tab) }
                if (intent.tab == ReminderTab.REPEAT) {
                    val itemId = (_screenState.value as? ChecklistDetailState.Content)?.itemReminderSheetFor
                    if (itemId != null) initItemRepeatTabIfNeeded(itemId)
                }
            }

            // Calendar export — handlers are SYNCHRONOUS (no viewModelScope.launch around the
            // launcher call) so the launch happens inside the click call stack (Web popup-safety).
            ChecklistDetailIntent.OnAddToCalendar -> handleAddToCalendar()
            is ChecklistDetailIntent.OnAddItemToCalendar -> handleAddItemToCalendar(intent.itemId)
        }
    }

    /**
     * Exports the checklist-level reminder/repeat to the device calendar (one-way).
     *
     * Synchronous on purpose: [CalendarEventLauncher.addEvent] must run inside the user-gesture
     * call stack (the Web actual uses `window.open`, which the browser blocks after a suspend).
     * All inputs are read from already-loaded [ChecklistDetailState.Content] — no repository/suspend
     * calls. The only suspending step is resolving the snackbar string, which happens AFTER the
     * launch via [showCalendarSnackbar] (a string-key marker resolved in the Composable).
     */
    private fun handleAddToCalendar() {
        val content = _screenState.value as? ChecklistDetailState.Content ?: return
        val checklist = content.checklist
        // Prefer the one-shot reminder; fall back to the next recurring fire time. May be null —
        // then the calendar opens with no pre-set time for the user to pick.
        val start = checklist.reminderAt ?: checklist.repeatNextAt
        val event = buildCalendarEvent(
            title = checklist.name,
            startMillis = start,
            rule = checklist.repeatRule,
        )
        val launched = calendarEventLauncher.addEvent(event)
        if (!launched) {
            showCalendarSnackbar(SNACKBAR_CALENDAR_APP_NOT_FOUND)
        } else {
            analyticsTracker.event(
                "add_to_calendar",
                mapOf(
                    "recurring" to (checklist.repeatRule != null).toString(),
                    "has_time" to (start != null).toString(),
                    "level" to "checklist",
                ),
            )
        }
    }

    /**
     * Exports a single item's reminder/repeat to the device calendar (one-way).
     * Same synchronous contract as [handleAddToCalendar]; the item is looked up in the already
     * loaded default fill by [itemId]. With no reminder set, the event is exported without a
     * pre-set time (the user picks it in the calendar app).
     */
    private fun handleAddItemToCalendar(itemId: String) {
        val content = _screenState.value as? ChecklistDetailState.Content ?: return
        val item = content.defaultFill?.items?.firstOrNull { it.id == itemId } ?: return
        val start = item.reminderAt ?: item.repeatNextAt
        val event = buildCalendarEvent(
            title = item.text,
            startMillis = start,
            rule = item.repeatRule,
        )
        val launched = calendarEventLauncher.addEvent(event)
        if (!launched) {
            showCalendarSnackbar(SNACKBAR_CALENDAR_APP_NOT_FOUND)
        } else {
            analyticsTracker.event(
                "add_to_calendar",
                mapOf(
                    "recurring" to (item.repeatRule != null).toString(),
                    "has_time" to (start != null).toString(),
                    "level" to "item",
                ),
            )
        }
    }

    /**
     * Posts a calendar-feedback snackbar. [messageKey] is a string-key marker (the codebase's
     * snackbar convention — resolved to a real string in the Composable's `when(message)` block),
     * so this never touches Compose Resources / suspend `getString` and stays callable from the
     * synchronous calendar handlers.
     */
    private fun showCalendarSnackbar(messageKey: String) {
        updateContentState { it.copy(snackbarMessage = messageKey) }
    }

    private fun openNoteDialog(itemId: String) {
        val state = _screenState.value
        if (state is ChecklistDetailState.Content && state.defaultFill != null) {
            val currentNote = state.defaultFill.items.firstOrNull { it.id == itemId }?.note.orEmpty()
            updateContentState { it.copy(itemDetailsSheetFor = null, noteDialogItemId = itemId, editingNote = currentNote) }
        }
    }

    private fun updateItemChecked(itemId: String, checked: Boolean) {
        val state = _screenState.value
        if (state !is ChecklistDetailState.Content || state.defaultFill == null) return

        // Auto-delete: when checking an item and autoDeleteCompleted is on, remove it
        if (checked && state.autoDeleteCompleted) {
            val itemToDelete = state.defaultFill.items.firstOrNull { it.id == itemId } ?: return
            val updatedFillItems = state.defaultFill.items.filter { it.id != itemId }
            val updatedFill = state.defaultFill.copy(items = updatedFillItems)

            // Drop the linked template item — match by the stable link, falling back to text for
            // legacy fill rows. Text fallback would also delete a same-text sibling; the link avoids that.
            val updatedChecklistItems = state.checklist.items.filterNot { templateItem ->
                if (itemToDelete.templateItemId != null) {
                    templateItem.id == itemToDelete.templateItemId
                } else {
                    templateItem.text == itemToDelete.text
                }
            }
            val updatedChecklist = state.checklist.copy(items = updatedChecklistItems)
            updateContentState { it.copy(checklist = updatedChecklist) }

            viewModelScope.launch {
                reminderScheduler.cancelItemAlarms(checklistId, state.defaultFill.id, itemToDelete)
                repository.updateFill(updatedFill)
                repository.updateChecklistTemplate(updatedChecklist)
                analyticsTracker.event(AnalyticsEvents.Item.AUTO_DELETED, mapOf(
                    AnalyticsParams.CHECKLIST_ID to checklistId.toString()
                ))
            }
            return
        }

        val updatedItems = state.defaultFill.items.map { item ->
            if (item.id == itemId) {
                // Alarms follow the tick; the reminder fields stay on the item (applyItemCheck).
                reminderScheduler.applyItemCheck(checklistId, state.defaultFill.id, item, checked, currentTimeMillis())
            } else {
                item
            }
        }

        val updatedFill = state.defaultFill.copy(items = updatedItems)

        val eventName = if (checked) AnalyticsEvents.Item.CHECKED else AnalyticsEvents.Item.UNCHECKED
        val totalItems = updatedItems.size
        val checkedCount = updatedItems.count { it.checked }
        analyticsTracker.event(eventName, mapOf(
            AnalyticsParams.CHECKLIST_ID to checklistId.toString(),
            AnalyticsParams.PROGRESS to if (totalItems > 0) "${checkedCount * 100 / totalItems}" else "0"
        ))

        if (checked && totalItems > 0 && checkedCount == totalItems) {
            analyticsTracker.event(AnalyticsEvents.Checklist.FILL_COMPLETED, mapOf(
                AnalyticsParams.CHECKLIST_ID to checklistId.toString(),
                AnalyticsParams.ITEM_COUNT to totalItems.toString()
            ))
        }

        viewModelScope.launch {
            repository.updateFill(updatedFill)
        }
    }

    private fun saveNote() {
        val state = _screenState.value
        if (state !is ChecklistDetailState.Content || state.defaultFill == null) return
        val itemId = state.noteDialogItemId ?: return

        val updatedItems = state.defaultFill.items.map { item ->
            if (item.id == itemId) {
                item.withNote(state.editingNote.takeIf { it.isNotBlank() })
            } else {
                item
            }
        }

        val updatedFill = state.defaultFill.copy(items = updatedItems)

        viewModelScope.launch {
            repository.updateFill(updatedFill)
            updateContentState { it.copy(noteDialogItemId = null, editingNote = "") }
        }
    }

    private fun toggleSeparateCompleted() {
        val current = (_screenState.value as? ChecklistDetailState.Content)?.separateCompleted ?: false
        val newValue = !current
        updateContentState {
            it.copy(
                separateCompleted = newValue,
                autoDeleteCompleted = if (newValue) false else it.autoDeleteCompleted,
            )
        }
        viewModelScope.launch {
            repository.setSeparateCompleted(checklistId, newValue)
            if (newValue) repository.setAutoDeleteCompleted(checklistId, false)
        }
        analyticsTracker.event(
            "separate_completed_toggled",
            mapOf("enabled" to newValue.toString())
        )
    }

    private fun toggleAutoDeleteCompleted() {
        val current = (_screenState.value as? ChecklistDetailState.Content)?.autoDeleteCompleted ?: false
        val newValue = !current
        updateContentState {
            it.copy(
                autoDeleteCompleted = newValue,
                separateCompleted = if (newValue) false else it.separateCompleted,
            )
        }
        viewModelScope.launch {
            repository.setAutoDeleteCompleted(checklistId, newValue)
            if (newValue) repository.setSeparateCompleted(checklistId, false)
        }
        analyticsTracker.event(
            "auto_delete_completed_toggled",
            mapOf("enabled" to newValue.toString())
        )
    }

    /**
     * Toggles the per-checklist folders feature.
     *
     * Folders and Weekly view are mutually exclusive (both are alternative groupings of the same
     * flat list), so enabling folders is a no-op while [Checklist.viewMode] == Weekly. The
     * Composable also disables the switch in that case; this guard is the belt-and-suspenders
     * backstop against a stale tap.
     *
     * - Enable (currently off, not Weekly): flips [Checklist.foldersEnabled] on. No structural change.
     * - Disable with folder nodes present: opens the flatten-confirm dialog
     *   ([confirmDisableFolders] does the actual flatten) — folders are destructive to remove.
     * - Disable with NO folder nodes: flips it straight off (nothing to flatten).
     */
    private fun toggleFoldersEnabled() {
        val state = _screenState.value as? ChecklistDetailState.Content ?: return
        val enabling = !state.foldersEnabled

        // Mutual exclusion: never enable folders on a Weekly checklist.
        if (enabling && state.checklist.viewMode == ChecklistViewMode.Weekly) {
            updateContentState { it.copy(showOverflowSheet = false) }
            return
        }

        if (enabling) {
            updateContentState { it.copy(foldersEnabled = true) }
            viewModelScope.launch {
                repository.setFoldersEnabled(checklistId, true)
            }
            analyticsTracker.event(AnalyticsEvents.Folder.ENABLED_TOGGLED, mapOf("enabled" to "true"))
            return
        }

        // Disabling: confirm first if there are folders to flatten.
        val hasFolders = state.checklist.items.any { it.type == ChecklistNodeType.FOLDER }
        if (hasFolders) {
            updateContentState { it.copy(showOverflowSheet = false, showFlattenFoldersConfirm = true) }
        } else {
            updateContentState { it.copy(foldersEnabled = false) }
            viewModelScope.launch {
                repository.setFoldersEnabled(checklistId, false)
            }
            analyticsTracker.event(AnalyticsEvents.Folder.ENABLED_TOGGLED, mapOf("enabled" to "false"))
        }
    }

    /**
     * Confirms disabling folders: FLATTENS the tree, then turns the feature off.
     *
     * Flatten keeps every checkable leaf at the top level and discards the folder containers:
     * - Template: drop all FOLDER nodes; re-parent every surviving (leaf) node to root (parentId=null).
     * - Fill: drop the placeholder fill rows linked to the removed folders (matched by the stable
     *   [ChecklistFillItem.templateItemId]); leaf fill rows are untouched (their checked/note/
     *   attachment state is kept).
     * - Alarms: cancel any folder reminder (Phase 5) living on a removed folder's fill row, using
     *   the same mechanism as the cascade delete ([ChecklistReminderScheduler.cancelItemReminder] +
     *   [cancelItemRepeat], keyed by the folder's FILL id). Leaf reminders are preserved — leaves
     *   survive the flatten.
     *
     * If the user is currently INSIDE a folder (this VM is scoped to a folder id) the level is gone
     * after flatten, so we pop back to the root view.
     *
     * Persists via the existing surface only: [ChecklistRepository.updateFill] +
     * [updateChecklistTemplate] for the structural change, then [setFoldersEnabled] for the flag.
     */
    private fun confirmDisableFolders() {
        val state = _screenState.value as? ChecklistDetailState.Content ?: return
        val fill = state.defaultFill

        val folderIds = state.checklist.items
            .filter { it.type == ChecklistNodeType.FOLDER }
            .map { it.id }
            .toSet()

        // Template: remove folders, flatten survivors to root.
        val flattenedItems = state.checklist.items
            .filterNot { it.id in folderIds }
            .map { if (it.parentId != null) it.withParentId(null) else it }
        val updatedChecklist = state.checklist.copy(items = flattenedItems, foldersEnabled = false)

        // Fill: cancel folder-reminder alarms, then drop the folders' placeholder rows.
        val fillItemsToCancel = fill?.items.orEmpty().filter { fillItem ->
            val templateId = fillItem.templateItemId
            templateId != null && templateId in folderIds && fillItem.hasActiveReminder
        }
        val updatedFill = fill?.let { f ->
            val keptItems = f.items.filterNot { fillItem ->
                val templateId = fillItem.templateItemId
                templateId != null && templateId in folderIds
            }
            f.copy(items = keptItems)
        }

        val viewingFolder = currentFolderId != null

        updateContentState {
            val snapshot = buildFolderState(updatedChecklist, updatedFill)
            it.copy(
                checklist = updatedChecklist,
                defaultFill = updatedFill ?: it.defaultFill,
                foldersEnabled = false,
                currentFolderId = snapshot.currentFolderId,
                currentFolderTitle = snapshot.currentFolderTitle,
                folders = snapshot.folders,
                visibleFillItemIds = snapshot.visibleFillItemIds,
                levelNodes = snapshot.levelNodes,
                showFlattenFoldersConfirm = false,
            )
        }

        viewModelScope.launch {
            // Cancel alarms for folders that carried a reminder (keyed by the folder's FILL id).
            if (fill != null) {
                for (folderRow in fillItemsToCancel) {
                    reminderScheduler.cancelItemReminder(checklistId, fill.id, folderRow.id)
                    reminderScheduler.cancelItemRepeat(checklistId, fill.id, folderRow.id)
                }
            }
            if (updatedFill != null) repository.updateFill(updatedFill)
            repository.updateChecklistTemplate(updatedChecklist)
            repository.setFoldersEnabled(checklistId, false)
            analyticsTracker.event(
                AnalyticsEvents.Folder.FLATTENED,
                mapOf(
                    AnalyticsParams.CHECKLIST_ID to checklistId.toString(),
                    "removed_folders" to folderIds.size.toString(),
                ),
            )
            if (viewingFolder) navigator.onBack()
        }
    }

    private fun deleteCompletedItems() {
        val state = _screenState.value as? ChecklistDetailState.Content ?: return
        val fill = state.defaultFill ?: return

        val completedItems = fill.items.filter { it.checked }
        if (completedItems.isEmpty()) return

        // Optimistic UI: drop the checked template rows so the list updates before the write lands.
        // Prefer the stable link; for legacy fill rows without a link, fall back to text. Splitting
        // the sets keeps the text fallback from also deleting a same-text sibling whose fill item
        // was NOT checked. The persistence itself (the identical dual-write) now lives in the repo.
        val completedLinkIds = completedItems.mapNotNull { it.templateItemId }.toSet()
        val completedLegacyTexts = completedItems.filter { it.templateItemId == null }.map { it.text }.toSet()
        val remainingFillCount = fill.items.count { !it.checked }

        val updatedChecklistItems = state.checklist.items.filterNot { templateItem ->
            templateItem.id in completedLinkIds || templateItem.text in completedLegacyTexts
        }
        val updatedChecklist = state.checklist.copy(items = updatedChecklistItems)

        updateContentState {
            it.copy(checklist = updatedChecklist, showOverflowSheet = false)
        }

        viewModelScope.launch {
            repository.deleteCompletedItems(checklistId)
            analyticsTracker.event(AnalyticsEvents.Item.COMPLETED_ITEMS_DELETED, mapOf(
                AnalyticsParams.CHECKLIST_ID to checklistId.toString(),
                "deleted_count" to completedItems.size.toString(),
                "remaining_count" to remainingFillCount.toString()
            ))
        }
    }

    private fun handleItemInputChanged(text: String) {
        // Mirror the raw text into state immediately (for the TextField to display) and
        // into the backing flow (which feeds the debounced parser).
        _pendingItemInput.value = text
        updateContentState { it.copy(pendingItemInput = text) }
    }

    // ─── Item-create dock mode ─────────────────────────────────────────────

    /**
     * Enter item-create mode (the "+" button). Clears the input + any stale chip selections.
     * [targetWeekday] (ISO 1..7) pins items to a Weekly day column; null in Standard view.
     */
    private fun openItemCreateMode(targetWeekday: Int?) {
        val current = screenState.value as? ChecklistDetailState.Content
        // A draft kept by [dismissItemCreateMode] for the SAME target column comes back as-is (the
        // Inbox capture dock's behaviour). After an explicit close or a send the fields are already
        // empty, so keeping them is a no-op; another Weekly day starts clean.
        if (current != null && !current.itemCreateMode && current.itemCreateTargetWeekday == targetWeekday) {
            updateContentState { it.copy(itemCreateMode = true) }
            analyticsTracker.event(AnalyticsEvents.DetailUi.QUICK_ADD_OPENED)
            return
        }
        _pendingItemInput.value = ""
        updateContentState {
            it.copy(
                itemCreateMode = true,
                itemCreateTargetWeekday = targetWeekday,
                pendingItemInput = "",
                parsedToken = null,
                itemCreateReminderAt = null,
                itemCreateReminderPreset = null,
                itemCreateImportant = false,
                itemCreateRepeat = null,
                itemCreateRepeatSheetOpen = false,
                itemCreateRepeatSheetLocked = false,
                customPickerForItemCreate = false,
                // A dismissed draft for ANOTHER column may still hold staged files — never carry them over.
                itemCreatePendingAttachments = emptyList(),
                triggerItemCreatePicker = false,
            )
        }
        analyticsTracker.event(AnalyticsEvents.DetailUi.QUICK_ADD_OPENED)
    }

    /**
     * v2 capture plate dismissed (BACK / scrim tap): close the mode and any transient sheet or picker
     * trigger, but KEEP the draft — text, parse, chips, staged attachments, target column — so
     * [openItemCreateMode] restores it. Only Send ([addItemWithParse]) discards it.
     */
    private fun dismissItemCreateMode() {
        updateContentState {
            it.copy(
                itemCreateMode = false,
                itemCreateRepeatSheetOpen = false,
                itemCreateRepeatSheetLocked = false,
                customPickerForItemCreate = false,
                triggerItemCreatePicker = false,
            )
        }
    }

    /** Exit item-create mode (dock collapsed/dismissed). Clears input + all chip/sheet state. */
    private fun closeItemCreateMode() {
        _pendingItemInput.value = ""
        updateContentState {
            it.copy(
                itemCreateMode = false,
                itemCreateTargetWeekday = null,
                pendingItemInput = "",
                parsedToken = null,
                itemCreateReminderAt = null,
                itemCreateReminderPreset = null,
                itemCreateImportant = false,
                itemCreateRepeat = null,
                itemCreateRepeatSheetOpen = false,
                itemCreateRepeatSheetLocked = false,
                customPickerForItemCreate = false,
                // Drop any files staged but never sent, so they don't leak into the next create session.
                itemCreatePendingAttachments = emptyList(),
                triggerItemCreatePicker = false,
            )
        }
    }

    /**
     * Toggle a reminder preset chip (single-select among the reminder chips). Tapping the active
     * preset again clears the reminder. CUSTOM is set elsewhere (the date/time picker result).
     */
    private fun selectItemCreatePreset(preset: ItemCreateReminderPreset) {
        val state = _screenState.value as? ChecklistDetailState.Content ?: return
        if (state.itemCreateReminderPreset == preset) {
            updateContentState { it.copy(itemCreateReminderAt = null, itemCreateReminderPreset = null) }
        } else {
            updateContentState {
                it.copy(
                    itemCreateReminderAt = computePresetReminderAt(preset),
                    itemCreateReminderPreset = preset,
                )
            }
        }
    }

    // computePresetReminderAt used to live here as a private member. It moved to
    // `presentation.create.TaskDraft` verbatim when the create dock became shared: the Inbox and
    // Today tabs resolve the same three presets, and a second copy of "tonight means 18:00, rolling
    // to tomorrow past 18:00" is precisely the mirrored-constant drift this project keeps paying for.

    /**
     * Open the repeat-config sheet for the item-create Repeat chip. Reuses the existing repeat
     * machinery (REPEAT tab + the `pendingRepeatConfig` intents). A free user at the
     * reminder limit (with no repeat staged yet) gets the locked-paywall banner instead of the config.
     */
    private fun openItemCreateRepeatSheet() {
        viewModelScope.launch {
            val limits = awaitUserLimits()
            val state = _screenState.value as? ChecklistDetailState.Content ?: return@launch
            val atLimit = state.itemCreateRepeat == null &&
                !limits.canAddReminder(repository.countActiveReminders())
            val seed = state.itemCreateRepeat ?: PendingRepeatConfig()
            updateContentState {
                it.copy(
                    itemCreateRepeatSheetOpen = true,
                    itemCreateRepeatSheetLocked = atLimit,
                    activeReminderTab = ReminderTab.REPEAT,
                    pendingRepeatConfig = if (atLimit) null else seed,
                    repeatRuleSummary = if (atLimit) null else buildRepeatSummary(seed),
                )
            }
        }
    }

    /**
     * Submits the current [ChecklistDetailState.Content.pendingItemInput].
     *
     * If [ChecklistDetailState.Content.parsedToken] is non-null:
     *   - Strips [ParsedDateToken.originalSubstring] from the input text
     *   - Creates a new [ChecklistFillItem] with the reminder fields from the token
     *   - If stripping leaves a blank text, the add is skipped (no empty items with reminders)
     *
     * If parsedToken is null — plain add (same as the former OnAddItem behaviour).
     *
     * Applies a double-fire guard to prevent duplicate items from rapid taps.
     */
    private fun addItemWithParse() {
        if (isAddingItem) return
        isAddingItem = true

        val state = _screenState.value as? ChecklistDetailState.Content ?: run {
            isAddingItem = false
            return
        }
        val fill = state.defaultFill ?: run { isAddingItem = false; return }
        val rawText = state.pendingItemInput
        val token = state.parsedToken

        val itemText: String
        val reminderAt: Long?
        val repeatRule: ReminderRepeatRule?
        val repeatTimeOfDayMinutes: Int?

        if (token != null) {
            // Strip the matched date/time substring and trim surrounding whitespace
            val stripped = (rawText.removeRange(token.startIndex, token.endIndex)).trim()
            val isStrandedPrep = stripped.lowercase() in STRANDED_TIME_PREPOSITIONS
            when {
                stripped.isBlank() -> {
                    // Only the trigger phrase was typed — show hint, do not clear input
                    updateContentState { it.copy(snackbarMessage = SNACKBAR_SMART_ADD_HINT_ADD_TEXT) }
                    isAddingItem = false
                    return
                }
                isStrandedPrep -> {
                    // A time preposition is left over ("в", "at") — user started typing a time but
                    // didn't finish. Show hint without clearing input so they can complete it.
                    updateContentState { it.copy(snackbarMessage = SNACKBAR_SMART_ADD_HINT_ADD_TIME) }
                    isAddingItem = false
                    return
                }
            }
            itemText = stripped
            reminderAt = token.reminderAt
            repeatRule = token.repeatRule
            repeatTimeOfDayMinutes = token.timeOfDayMinutes
        } else {
            val trimmed = rawText.trim()
            if (trimmed.isEmpty()) { isAddingItem = false; return }
            itemText = trimmed
            reminderAt = null
            repeatRule = null
            repeatTimeOfDayMinutes = null
        }

        // Item-create chip overrides (no-ops outside item-create mode — the inline add path leaves
        // these null/false). An explicitly selected reminder CHIP OVERRIDES the parsed-from-text
        // reminder; a configured Repeat and the Important toggle apply on top of the parsed result.
        val chipReminderAt = state.itemCreateReminderAt
        val chipRepeatConfig = state.itemCreateRepeat
        val chipImportant = state.itemCreateImportant

        val finalReminderAt: Long? = chipReminderAt ?: reminderAt
        val finalRepeatRule: ReminderRepeatRule?
        val finalRepeatTimeOfDayMinutes: Int?
        if (chipRepeatConfig != null) {
            finalRepeatRule = chipRepeatConfig.toRule()
            finalRepeatTimeOfDayMinutes = chipRepeatConfig.timeHour * 60 + chipRepeatConfig.timeMinute
        } else {
            finalRepeatRule = repeatRule
            finalRepeatTimeOfDayMinutes = repeatTimeOfDayMinutes
        }

        // Clear input state immediately (optimistic UX). In item-create mode also reset the per-item
        // chip selections but STAY in item-create mode (itemCreateMode left as-is) so the keyboard
        // stays up for rapid multi-add.
        _pendingItemInput.value = ""
        updateContentState {
            it.copy(
                pendingItemInput = "",
                parsedToken = null,
                itemCreateReminderAt = null,
                itemCreateReminderPreset = null,
                itemCreateImportant = false,
                itemCreateRepeat = null,
            )
        }

        // Create the template item first so the new fill item can be linked to it from birth.
        // parentId = currentFolderId so inline Smart-Add drops the item into the folder the user
        // is currently viewing (root when currentFolderId == null). weekday is set in Weekly view so
        // the new item lands in a day column (null in Standard view → unchanged).
        val targetWeekday = state.itemCreateTargetWeekday
        val newChecklistItem = ChecklistItem(
            text = itemText,
            weekday = targetWeekday,
            parentId = currentFolderId,
        )

        val baseFillItem = ChecklistFillItem(
            text = itemText,
            checked = false,
            note = null,
            weekday = targetWeekday,
            templateItemId = newChecklistItem.id,
        )
        val withRepeat = if (finalRepeatRule != null && finalRepeatTimeOfDayMinutes != null) {
            // Compute first trigger time (same logic as saveItemReminder)
            val tz = TimeZone.currentSystemDefault()
            val now = Clock.System.now()
            val today = now.toLocalDateTime(tz).date
            val timeHour = finalRepeatTimeOfDayMinutes / 60
            val timeMinute = finalRepeatTimeOfDayMinutes % 60
            val triggerTime = LocalTime(timeHour, timeMinute)
            val todayTrigger = LocalDateTime(today, triggerTime).toInstant(tz).toEpochMilliseconds()
            val firstTriggerAt = if (todayTrigger > now.toEpochMilliseconds()) {
                todayTrigger
            } else {
                val tomorrow = today.plus(1, DateTimeUnit.DAY)
                LocalDateTime(tomorrow, triggerTime).toInstant(tz).toEpochMilliseconds()
            }
            baseFillItem.withRepeatRule(finalRepeatRule, finalRepeatTimeOfDayMinutes, firstTriggerAt)
        } else {
            baseFillItem
        }
        val withReminder = withRepeat.withReminderAt(finalReminderAt)
        val newFillItem = if (chipImportant) withReminder.withPriority(1) else withReminder

        val updatedFill = fill.copy(items = fill.items + newFillItem)
        val updatedChecklist = state.checklist.copy(items = state.checklist.items + newChecklistItem)
        // Mirror updateOrCreateContentState so the optimistic snapshot is exactly what the next Room
        // emission will produce: sort the fill (priority float) and rebuild the folder tree from it.
        // Crucially push the updated fill into state too — otherwise visibleFillItemIds/levelNodes
        // reference the new leaf while defaultFill still lacks its backing row, so the screen's
        // fillItemById lookup misses it for one frame (the new row can't render) and the post-add
        // auto-scroll fires against a stale item count.
        val optimisticFill = updatedFill.withSortedItems()
        val optimisticSnapshot = buildFolderState(updatedChecklist, optimisticFill)
        updateContentState {
            it.copy(
                checklist = updatedChecklist,
                defaultFill = optimisticFill,
                visibleFillItemIds = optimisticSnapshot.visibleFillItemIds,
                levelNodes = optimisticSnapshot.levelNodes,
                // Bump the one-shot scroll signal so the screen scrolls to the new item.
                addedItemSignal = it.addedItemSignal + 1,
            )
        }

        viewModelScope.launch {
            repository.updateFill(updatedFill)
            repository.updateChecklistTemplate(updatedChecklist)

            // Schedule alarms for the new item if a reminder was parsed OR set via a chip.
            if (finalReminderAt != null) {
                reminderScheduler.scheduleItemReminder(checklistId, fill.id, newFillItem.id, finalReminderAt)
            }
            val nextAt = newFillItem.repeatNextAt
            if (finalRepeatRule != null && nextAt != null) {
                reminderScheduler.scheduleItemRepeat(checklistId, fill.id, newFillItem.id, nextAt)
            }

            val hasReminder = finalReminderAt != null || finalRepeatRule != null
            analyticsTracker.event(AnalyticsEvents.Item.ADDED_QUICK, mapOf(
                AnalyticsParams.CHECKLIST_ID to checklistId.toString(),
                AnalyticsParams.ITEM_COUNT to updatedFill.items.size.toString(),
                "has_smart_reminder" to hasReminder.toString()
            ))

            // Write any item-create attachments onto the freshly created item. `state` is the snapshot
            // captured at the top of addItemWithParse; each file goes through the proven
            // store→size→probe→addAttachment path and the repository Flow refreshes state so the
            // thumbnails appear on the new row. A file that fails to store or exceeds the size cap is
            // dropped — but we surface the SAME snackbar the single-attachment path (handleAttachmentPicked)
            // gives, so the drop is never silent (project rule: feedback on every user action).
            val pending = state.itemCreatePendingAttachments
            if (pending.isNotEmpty()) {
                var anyTooLarge = false
                var anyLoadError = false
                pending.forEach { p ->
                    when (materializeAttachment(
                        fillId = fill.id,
                        itemId = newFillItem.id,
                        sourcePath = p.sourcePath,
                        fileName = p.fileName,
                        mimeType = p.mimeType,
                    )) {
                        AttachResult.OK -> Unit
                        AttachResult.TOO_LARGE -> anyTooLarge = true
                        AttachResult.LOAD_ERROR -> anyLoadError = true
                    }
                }
                // Clear ONLY the files we just processed — item-create stays open for rapid multi-add
                // (the attach button is still live), so a file staged DURING this async materialize must
                // survive for the next item instead of being wiped by a blanket emptyList().
                val processedPaths = pending.map { it.sourcePath }.toSet()
                updateContentState {
                    it.copy(
                        itemCreatePendingAttachments =
                            it.itemCreatePendingAttachments.filterNot { a -> a.sourcePath in processedPaths },
                        snackbarMessage = when {
                            anyTooLarge -> SNACKBAR_ATTACHMENT_TOO_LARGE
                            anyLoadError -> SNACKBAR_ATTACHMENT_LOAD_ERROR
                            else -> it.snackbarMessage
                        },
                    )
                }
            }

            isAddingItem = false
        }
    }

    /**
     * Creates a new empty FOLDER node under the current level.
     *
     * Folders live ONLY on the template tree; we still add a linked fill row (a leaf-less
     * placeholder carrying [ChecklistFillItem.templateItemId]) so the fill knows about the node —
     * needed later for folder-scoped reminders/progress and so reconciliation never orphans it.
     * The fill row is never rendered as a checkable item (the screen filters folders out by type).
     *
     * Persistence mirrors the Smart-Add path: [ChecklistRepository.updateChecklistTemplate]
     * (template only — NOT updateChecklist, which would regenerate fill ids) + [updateFill].
     *
     * Id strategy: [ChecklistItem] owns its id (timestamp + random; the same generator the rest of
     * this VM relies on), so we create the node first, then reuse `newFolder.id` for the fill link.
     */
    private fun createFolder() {
        val state = _screenState.value as? ChecklistDetailState.Content ?: return
        val fill = state.defaultFill ?: return

        viewModelScope.launch {
            val folderName = getString(Res.string.folder_default_name)
            val newFolder = ChecklistItem(
                text = folderName,
                type = ChecklistNodeType.FOLDER,
                parentId = currentFolderId,
            )
            val folderFillRow = ChecklistFillItem(
                text = folderName,
                checked = false,
                note = null,
                templateItemId = newFolder.id,
            )

            val updatedChecklist = state.checklist.copy(items = state.checklist.items + newFolder)
            val updatedFill = fill.copy(items = fill.items + folderFillRow)

            // Optimistically reflect the new folder; buildFolderState re-derives the folder list
            // from the updated template + fill so the new row shows immediately.
            _screenState.update {
                if (it is ChecklistDetailState.Content) {
                    val snapshot = buildFolderState(updatedChecklist, updatedFill)
                    it.copy(
                        checklist = updatedChecklist,
                        defaultFill = updatedFill,
                        folders = snapshot.folders,
                        visibleFillItemIds = snapshot.visibleFillItemIds,
                        levelNodes = snapshot.levelNodes,
                    )
                } else {
                    it
                }
            }

            repository.updateFill(updatedFill)
            repository.updateChecklistTemplate(updatedChecklist)

            analyticsTracker.event(
                AnalyticsEvents.Folder.CREATED,
                mapOf(
                    AnalyticsParams.CHECKLIST_ID to checklistId.toString(),
                    "depth" to (if (currentFolderId == null) "root" else "nested"),
                )
            )
        }
    }

    // ── Folder node actions (Phase 4): rename / move / cascade-delete ─────────
    //
    // All three operate ONLY through the existing repository surface
    // (updateChecklistTemplate + updateFill) plus pure ChecklistTree helpers — no new
    // repository/DAO methods. Folders live on the template; fills stay flat and link back
    // via ChecklistFillItem.templateItemId.

    private fun startFolderRename(folderId: String) {
        val state = _screenState.value as? ChecklistDetailState.Content ?: return
        val folder = state.checklist.items.firstOrNull {
            it.id == folderId && it.type == ChecklistNodeType.FOLDER
        } ?: return
        // The rename happens INLINE inside the open folder actions sheet (mirrors how the leaf
        // ItemDetailsSheet edits its title), so the sheet must stay open. The headline swaps to a
        // TextField because folderRenameForId now matches folderActionsSheetFor.
        updateContentState {
            it.copy(
                folderRenameForId = folderId,
                folderRenameDraft = folder.text,
            )
        }
    }

    /**
     * Commits a folder rename: the folder name IS the template node's text, so we update the
     * FOLDER node ([ChecklistItem.withText]) and the linked fill row text (matched by the stable
     * [ChecklistFillItem.templateItemId]) so both stores stay consistent — mirroring how
     * [confirmItemTextEdit] keeps a leaf's fill/template text in sync.
     *
     * Blank or unchanged text just leaves inline-edit mode without a write (no empty folder names).
     * The actions sheet stays open in both cases — the new name shows in the headline, exactly like
     * the leaf details sheet after a text edit.
     */
    private fun confirmFolderRename() {
        val state = _screenState.value as? ChecklistDetailState.Content ?: return
        val folderId = state.folderRenameForId ?: return  // double-fire guard
        val fill = state.defaultFill ?: return
        val newName = state.folderRenameDraft.trim()

        val folder = state.checklist.items.firstOrNull {
            it.id == folderId && it.type == ChecklistNodeType.FOLDER
        }
        if (folder == null || newName.isBlank() || folder.text == newName) {
            updateContentState {
                it.copy(folderRenameForId = null, folderRenameDraft = "")
            }
            return
        }

        val updatedChecklistItems = state.checklist.items.map { item ->
            if (item.id == folderId) item.withText(newName) else item
        }
        val updatedChecklist = state.checklist.copy(items = updatedChecklistItems)

        // Keep the linked fill row's text aligned (folders carry a placeholder fill row created
        // alongside the node — see createFolder). Match by the stable link only; folders are never
        // text-keyed.
        val updatedFillItems = fill.items.map { fillItem ->
            if (fillItem.templateItemId == folderId) fillItem.withText(newName) else fillItem
        }
        val updatedFill = fill.copy(items = updatedFillItems)

        // Optimistic update; buildFolderState re-derives folder rows (names) from the new template.
        // The actions sheet stays open (folderActionsSheetFor untouched) so the renamed headline
        // shows in place — leaving edit mode only (folderRenameForId cleared).
        updateContentState {
            val snapshot = buildFolderState(updatedChecklist, updatedFill)
            it.copy(
                checklist = updatedChecklist,
                defaultFill = updatedFill,
                folders = snapshot.folders,
                // Refresh the mixed reorderable list too so the renamed folder card updates in
                // place (its LevelNode.Folder carries the name).
                levelNodes = snapshot.levelNodes,
                currentFolderTitle = snapshot.currentFolderTitle,
                folderRenameForId = null,
                folderRenameDraft = "",
            )
        }

        viewModelScope.launch {
            repository.updateFill(updatedFill)
            repository.updateChecklistTemplate(updatedChecklist)
            analyticsTracker.event(
                AnalyticsEvents.Folder.RENAMED,
                mapOf(AnalyticsParams.CHECKLIST_ID to checklistId.toString()),
            )
        }
    }

    /**
     * Opens the "Move to…" sheet for [nodeId] (folder OR leaf, identified by its template id),
     * building a flattened, depth-indented [MoveTargetUiModel] list of every folder in the
     * checklist plus a synthetic root row.
     *
     * Legality per target comes from [ChecklistTree.canMove] (disables the node itself and all its
     * descendants → no cycles); the node's current parent is flagged so its row reads "Current
     * location" and is non-actionable.
     */
    private fun openMoveSheet(nodeId: String) {
        val state = _screenState.value as? ChecklistDetailState.Content ?: return
        val items = state.checklist.items
        val node = items.firstOrNull { it.id == nodeId } ?: return
        val currentParentId = node.parentId

        val targets = buildMoveTargets(items, nodeId, currentParentId)
        updateContentState { it.copy(moveSheetForNodeId = nodeId, moveTargets = targets) }
    }

    /**
     * Pure builder for the move-destination list: a pre-order (depth-first) walk of the folder
     * subtree under each root folder, prefixed by a synthetic root ("Home") row. Extracted so it
     * can be unit-tested without UI.
     */
    private fun buildMoveTargets(
        items: List<ChecklistItem>,
        nodeId: String,
        currentParentId: String?,
    ): List<MoveTargetUiModel> {
        val result = ArrayList<MoveTargetUiModel>()

        // Synthetic root row (parentId == null).
        result.add(
            MoveTargetUiModel(
                id = null,
                name = "", // resolved to a string resource in the Composable (move_to_root)
                depth = 0,
                enabled = ChecklistTree.canMove(items, nodeId, null) && currentParentId != null,
                isCurrentParent = currentParentId == null,
            )
        )

        fun walk(parentId: String?, depth: Int) {
            ChecklistTree.childrenOf(items, parentId)
                .filter { it.type == ChecklistNodeType.FOLDER }
                .forEach { folder ->
                    val isCurrent = folder.id == currentParentId
                    result.add(
                        MoveTargetUiModel(
                            id = folder.id,
                            name = folder.text,
                            depth = depth,
                            // Legal target AND not where it already lives.
                            enabled = ChecklistTree.canMove(items, nodeId, folder.id) && !isCurrent,
                            isCurrentParent = isCurrent,
                        )
                    )
                    walk(folder.id, depth + 1)
                }
        }
        walk(null, 1)
        return result
    }

    /**
     * Re-parents [nodeId] under [targetFolderId] (null = checklist root) by rewriting the template
     * node's [ChecklistItem.parentId] ([ChecklistItem.withParentId]) — fills stay flat, so no fill
     * write is needed for a move. Guarded by [ChecklistTree.canMove] so a stale UI tap can never
     * create a cycle.
     *
     * Note: the moved node is identified by its TEMPLATE id. Both folders and leaves move the same
     * way (a leaf's parentId changes which folder level it renders under; its fill row is unchanged
     * and re-bucketed by buildFolderState via the stable template link).
     */
    private fun moveNodeToFolder(nodeId: String, targetFolderId: String?) {
        val state = _screenState.value as? ChecklistDetailState.Content ?: return
        val items = state.checklist.items
        val node = items.firstOrNull { it.id == nodeId } ?: return

        // Defensive: ignore illegal targets and no-op moves (already there).
        if (!ChecklistTree.canMove(items, nodeId, targetFolderId)) {
            updateContentState {
                it.copy(moveSheetForNodeId = null, moveTargets = emptyList(), folderActionsSheetFor = null)
            }
            return
        }
        if (node.parentId == targetFolderId) {
            updateContentState {
                it.copy(moveSheetForNodeId = null, moveTargets = emptyList(), folderActionsSheetFor = null)
            }
            return
        }

        val updatedChecklistItems = items.map { item ->
            if (item.id == nodeId) item.withParentId(targetFolderId) else item
        }
        val updatedChecklist = state.checklist.copy(items = updatedChecklistItems)
        val fill = state.defaultFill

        // Re-derive the current level's folders + visible leaves so a moved node leaves/enters the
        // current view immediately (e.g. moving a leaf out of the open folder removes it on the spot).
        updateContentState {
            val snapshot = buildFolderState(updatedChecklist, fill)
            it.copy(
                checklist = updatedChecklist,
                folders = snapshot.folders,
                visibleFillItemIds = snapshot.visibleFillItemIds,
                levelNodes = snapshot.levelNodes,
                moveSheetForNodeId = null,
                moveTargets = emptyList(),
                folderActionsSheetFor = null,
            )
        }

        viewModelScope.launch {
            repository.updateChecklistTemplate(updatedChecklist)
            analyticsTracker.event(
                "node_moved",
                mapOf(
                    AnalyticsParams.CHECKLIST_ID to checklistId.toString(),
                    "is_folder" to (node.type == ChecklistNodeType.FOLDER).toString(),
                    "to_root" to (targetFolderId == null).toString(),
                ),
            )
        }
    }

    /**
     * Opens the delete-folder confirm dialog, precomputing the cascade size (descendant nodes:
     * leaves + sub-folders) so the dialog can warn "This will delete N items inside". Closes the
     * actions sheet behind it.
     */
    private fun requestFolderDelete(folderId: String) {
        val state = _screenState.value as? ChecklistDetailState.Content ?: return
        val descendantCount = ChecklistTree.descendantIds(state.checklist.items, folderId).size
        updateContentState {
            it.copy(
                folderActionsSheetFor = null,
                pendingFolderDeleteId = folderId,
                pendingFolderDeleteCount = descendantCount,
            )
        }
    }

    /**
     * Cascading folder delete. Removes the folder node and ALL descendants (via
     * [ChecklistTree.cascadeDeleteIds]) from the template, and the linked fill rows (matched by the
     * stable [ChecklistFillItem.templateItemId]) from the fill.
     *
     * Before persisting, every deleted node that still has an active reminder gets its alarms
     * cancelled — both descendant LEAVES and the deleted FOLDER itself (a folder reminder lives on
     * its own fill row, Phase 5). Reuses the exact mechanism in [deleteItemFromSheet] /
     * [swipeDeleteItem]: [ChecklistReminderScheduler.cancelItemReminder] +
     * [ChecklistReminderScheduler.cancelItemRepeat], keyed by (checklistId, fillId, FILL-item id).
     * The fill id of each node is resolved through its templateItemId link.
     *
     * If the user is currently INSIDE the folder being deleted (or one of its descendants), we walk
     * back out first so they don't sit on a now-missing level (the back-stack entry was scoped to
     * that folder id).
     */
    private fun confirmFolderDelete() {
        val state = _screenState.value as? ChecklistDetailState.Content ?: return
        val folderId = state.pendingFolderDeleteId ?: return  // double-fire guard
        val fill = state.defaultFill ?: return

        val removeIds = ChecklistTree.cascadeDeleteIds(state.checklist.items, folderId)

        // Resolve the fill rows to cancel alarms for: every deleted node with an active reminder.
        // removeIds = the folder node ITSELF + all descendants (cascadeDeleteIds), so this set
        // includes the folder's own fill row when the folder has a reminder (Phase 5) as well as
        // any descendant leaf reminders — both keyed by the row's FILL id below. Rows without a
        // reminder are naturally skipped (hasActiveReminder == false).
        val fillItemsToCancel = fill.items.filter { fillItem ->
            val templateId = fillItem.templateItemId
            templateId != null && templateId in removeIds && fillItem.hasActiveReminder
        }

        val updatedChecklistItems = state.checklist.items.filterNot { it.id in removeIds }
        val updatedChecklist = state.checklist.copy(items = updatedChecklistItems)

        // Drop every fill row whose template link is in the cascade set. Legacy fill rows without a
        // link are never inside a folder (they only surface at root), so they are untouched.
        val updatedFillItems = fill.items.filterNot { fillItem ->
            val templateId = fillItem.templateItemId
            templateId != null && templateId in removeIds
        }
        val updatedFill = fill.copy(items = updatedFillItems)

        // If the level we're standing on is being removed (the current folder, or one of its
        // ancestors, is in the cascade set), leave it SYNCHRONOUSLY — before any state update — so
        // we never render a ghost/broken level (the "error screen" symptom). The parent level's
        // ViewModel re-derives from Room once the writes below land. Otherwise update in place.
        val viewingDeletedSubtree = currentFolderId != null && currentFolderId in removeIds
        if (viewingDeletedSubtree) {
            poppedMissingLevel = true
            updateContentState { it.copy(pendingFolderDeleteId = null, pendingFolderDeleteCount = 0) }
            navigator.onBack()
        } else {
            updateContentState {
                val snapshot = buildFolderState(updatedChecklist, updatedFill)
                it.copy(
                    checklist = updatedChecklist,
                    defaultFill = updatedFill,
                    folders = snapshot.folders,
                    visibleFillItemIds = snapshot.visibleFillItemIds,
                    levelNodes = snapshot.levelNodes,
                    pendingFolderDeleteId = null,
                    pendingFolderDeleteCount = 0,
                )
            }
        }

        // Persist on the app scope, NOT viewModelScope: the branch above may have just popped this
        // entry, and a ChecklistDetail ViewModel is keyed per checklist+folder — the pop clears it
        // and cancels viewModelScope at the first suspension point below. The delete would then
        // land partially (fill written, template not → the folder renders back, empty) or not at
        // all (folder reappears on relaunch), and descendant alarms would outlive their items.
        appScope.launch {
            // runCatching, because appScope is shared app-wide: an uncaught throw here would reach
            // the default handler (no CoroutineExceptionHandler installed) and crash the process,
            // taking sync and credits convergence down with it. NB the two writes are still not one
            // transaction — a throw between them leaves the delete half-landed. Tracked separately;
            // fixing it needs a repository-level transaction, not a reordering.
            runCatching {
                // Cancel alarms for every deleted leaf with an active reminder (same calls as the
                // single-item sheet delete), keyed by the leaf's FILL id.
                for (leaf in fillItemsToCancel) {
                    reminderScheduler.cancelItemReminder(checklistId, fill.id, leaf.id)
                    reminderScheduler.cancelItemRepeat(checklistId, fill.id, leaf.id)
                }
                repository.updateFill(updatedFill)
                repository.updateChecklistTemplate(updatedChecklist)
            }.onFailure { e ->
                logger.error(
                    "ChecklistDetail",
                    "confirmFolderDelete: persist failed for folder=$folderId " +
                        "checklist=$checklistId cascade=${removeIds.size}: ${e.message}",
                    e,
                )
                return@launch
            }
            analyticsTracker.event(
                AnalyticsEvents.Folder.DELETED,
                mapOf(
                    AnalyticsParams.CHECKLIST_ID to checklistId.toString(),
                    // Numeric, NOT a string: Amplitude cannot average or sum a string property,
                    // and "how much did this delete take with it" is the whole point of the field.
                    // Safe to change type — the event has never been ingested (taxonomy check
                    // 2026-07-26), so there is no historical string value to conflict with.
                    "cascade_count" to removeIds.size,
                ),
            )
        }
    }

    /**
     * Opens the reminder sheet for a FOLDER node, reusing the leaf per-item reminder flow.
     *
     * A folder carries a flat fill row (created in [createFolder], linked by
     * [ChecklistFillItem.templateItemId]); its reminder fields live there just like a leaf's. So we
     * resolve the folder's FILL-item id from [folderId] (its TEMPLATE id) and delegate straight to
     * [handleItemReminderClick] — no duplicate sheet/scheduler logic, and save/remove run through
     * the existing [saveItemReminder] / [removeItemReminder] keyed by that fill id.
     *
     * Legacy folders created before reminders existed may lack a fill row; we create it lazily
     * (mirroring [createFolder]) and persist before opening the sheet, so the reminder has somewhere
     * to live. If the folder template node itself is gone (stale UI tap), we surface a snackbar
     * rather than silently doing nothing.
     */
    private fun handleFolderReminderClick(folderId: String) {
        viewModelScope.launch {
            val state = _screenState.value as? ChecklistDetailState.Content ?: return@launch
            val fill = state.defaultFill ?: return@launch

            val folder = state.checklist.items.firstOrNull {
                it.id == folderId && it.type == ChecklistNodeType.FOLDER
            }
            if (folder == null) {
                updateContentState {
                    it.copy(
                        folderActionsSheetFor = null,
                        snackbarMessage = SNACKBAR_FOLDER_REMINDER_UNAVAILABLE,
                    )
                }
                return@launch
            }

            val existingRow = fill.items.firstOrNull { it.templateItemId == folderId }
            val folderFillItemId: String = if (existingRow != null) {
                existingRow.id
            } else {
                // Lazily back-fill the folder's fill row (legacy folders) so the reminder fields
                // have a home. Same shape as createFolder's placeholder row.
                val newRow = ChecklistFillItem(
                    text = folder.text,
                    checked = false,
                    note = null,
                    templateItemId = folderId,
                )
                val updatedFill = fill.copy(items = fill.items + newRow)
                updateContentState { it.copy(defaultFill = updatedFill) }
                repository.updateFill(updatedFill)
                newRow.id
            }

            // Close the actions sheet, then reuse the leaf reminder entry point. It re-reads
            // defaultFill (now containing the row) and opens the shared ReminderSheet for this id.
            updateContentState { it.copy(folderActionsSheetFor = null) }
            handleItemReminderClick(folderFillItemId)
        }
    }

    private fun addItemToDay(weekday: Int, text: String) {
        val state = _screenState.value as? ChecklistDetailState.Content ?: return
        val fill = state.defaultFill ?: return
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return

        // Create the template item first so the new fill item is linked to it from birth.
        val newChecklistItem = ChecklistItem(text = trimmed, weekday = weekday)
        val newFillItem = ChecklistFillItem(
            text = trimmed,
            checked = false,
            note = null,
            weekday = weekday,
            templateItemId = newChecklistItem.id,
        )
        val updatedFill = fill.copy(items = fill.items + newFillItem)
        val updatedChecklist = state.checklist.copy(items = state.checklist.items + newChecklistItem)
        updateContentState { it.copy(checklist = updatedChecklist) }

        viewModelScope.launch {
            repository.updateFill(updatedFill)
            repository.updateChecklistTemplate(updatedChecklist)
            analyticsTracker.event(AnalyticsEvents.Item.WEEKLY_ADDED, mapOf(
                AnalyticsParams.CHECKLIST_ID to checklistId.toString(),
                "weekday" to weekday.toString()
            ))
        }
    }

    private fun moveItemToDay(itemId: String, targetWeekday: Int) {
        val state = _screenState.value as? ChecklistDetailState.Content ?: return
        val fill = state.defaultFill ?: return

        val updatedFillItems = fill.items.map { item ->
            if (item.id == itemId) item.withWeekday(targetWeekday) else item
        }
        val updatedFill = fill.copy(items = updatedFillItems)

        val movedFillItem = fill.items.firstOrNull { it.id == itemId }
        val updatedChecklistItems = if (movedFillItem != null) {
            state.checklist.items.map { templateItem ->
                // Match by the stable link; for legacy fill rows fall back to text + current
                // weekday (the pre-link key, kept to disambiguate same-text items across days).
                val matches = if (movedFillItem.templateItemId != null) {
                    templateItem.id == movedFillItem.templateItemId
                } else {
                    templateItem.text == movedFillItem.text && templateItem.weekday == movedFillItem.weekday
                }
                if (matches) {
                    templateItem.withWeekday(targetWeekday)
                } else {
                    templateItem
                }
            }
        } else {
            state.checklist.items
        }
        val updatedChecklist = state.checklist.copy(items = updatedChecklistItems)

        updateContentState { it.copy(checklist = updatedChecklist, moveToDayItemId = null) }

        viewModelScope.launch {
            repository.updateFill(updatedFill)
            repository.updateChecklistTemplate(updatedChecklist)
            analyticsTracker.event(AnalyticsEvents.Item.WEEKLY_MOVED, mapOf(
                AnalyticsParams.CHECKLIST_ID to checklistId.toString(),
                "target_weekday" to targetWeekday.toString()
            ))
        }
    }

    private fun handleAddFillClick() {
        withFillLimitCheck {
            updateContentState { it.copy(showAddFillDialog = true, newFillName = "") }
        }
    }

    private fun handleAddFillViaAiClick() {
        updateContentState { it.copy(showFillTargetSheet = true) }
    }

    private fun handleFillMainChecklistSelected() {
        updateContentState { it.copy(showFillTargetSheet = false) }
        navigator.navigateToAnalyzeScreen(checklistId, fillDefault = true)
    }

    private fun handleCreateNewFillSelected() {
        updateContentState { it.copy(showFillTargetSheet = false) }
        withFillLimitCheck {
            navigator.navigateToAnalyzeScreen(checklistId, fillDefault = false)
        }
    }

    private inline fun withFillLimitCheck(onAllowed: () -> Unit) {
        val state = _screenState.value
        if (state !is ChecklistDetailState.Content) return

        val limits = state.userLimits
        val totalFills = state.additionalFillsCount + 1
        if (limits != null && !limits.canCreateFill(totalFills)) {
            updateContentState { it.copy(showFillLimitDialog = true) }
        } else {
            onAllowed()
        }
    }

    private fun createNewFill() {
        val state = _screenState.value
        if (state !is ChecklistDetailState.Content) return
        if (state.isCreatingFill) return

        val name = state.newFillName.trim()
        if (name.isEmpty()) {
            viewModelScope.launch {
                updateContentState { it.copy(fillNameError = getString(Res.string.fill_error_name_required)) }
            }
            return
        }

        updateContentState { it.copy(isCreatingFill = true, fillNameError = null) }

        viewModelScope.launch {
            val fillItems = state.checklist.items.map { item ->
                ChecklistFillItem(
                    text = item.text,
                    checked = false,
                    note = null,
                    templateItemId = item.id,
                )
            }

            val newFill = ChecklistFill(
                checklistId = checklistId,
                name = name,
                items = fillItems,
                createdAt = currentTimeMillis(),
                isDefault = false
            )

            val fillId = repository.addFill(newFill)
            updateContentState { it.copy(showAddFillDialog = false, isCreatingFill = false) }

            navigator.navigateToFillDetail(fillId)
        }
    }

    private fun deleteChecklist() {
        val state = _screenState.value
        if (state !is ChecklistDetailState.Content) return

        updateContentState { it.copy(showDeleteConfirmation = false) }
        loadDataJob?.cancel()

        viewModelScope.launch {
            reminderScheduler.cancelReminder(state.checklist.id)
            reminderScheduler.cancelRepeat(state.checklist.id)
            repository.deleteChecklist(state.checklist)
            analyticsTracker.event(AnalyticsEvents.Checklist.DELETED, mapOf(
                AnalyticsParams.CHECKLIST_ID to state.checklist.id.toString(),
                AnalyticsParams.ITEM_COUNT to (state.defaultFill?.items?.size ?: 0).toString(),
                AnalyticsParams.SOURCE to "overflow_menu"
            ))
            // The whole checklist is gone — pop ALL of its levels (root + any folder drill-down
            // entries) back to the main list. navigator.onBack() only popped one entry, leaving the
            // user on the deleted checklist's parent folder level when invoked from inside a folder.
            navigator.navigateToMainScreen(clearBackStack = true)
        }
    }

    /**
     * Deletes a checklist straight from the [ChecklistDetailState.NotFound] error screen.
     *
     * Unlike [deleteChecklist] this does NOT require a loaded [ChecklistDetailState.Content] —
     * a broken checklist (e.g. a restored row whose default fill never synced) never reaches
     * Content, so its delete action would otherwise be unreachable. We resolve the row by
     * [checklistId] and reuse the normal soft-delete path, so the deletion is marked
     * PENDING_DELETE and later propagates to Firestore as a tombstone; a raw DAO delete here
     * would let the checklist be resurrected on the next pull. If the template row itself is
     * already gone there is nothing to soft-delete — we still cancel alarms and navigate back.
     */
    private fun deleteCorruptedChecklist() {
        loadDataJob?.cancel()
        viewModelScope.launch {
            // Best-effort: a broken row may still have alarms scheduled against its id.
            reminderScheduler.cancelReminder(checklistId)
            reminderScheduler.cancelRepeat(checklistId)

            val checklist = repository.getChecklistById(checklistId)
            if (checklist != null) {
                repository.deleteChecklist(checklist)
            }
            analyticsTracker.event(AnalyticsEvents.Checklist.DELETED, mapOf(
                AnalyticsParams.CHECKLIST_ID to checklistId.toString(),
                AnalyticsParams.SOURCE to "not_found_screen",
                // false surfaces the rare "template row already gone" case (possible orphaned
                // fills) without adding an AppLogger dependency to this VM.
                "template_found" to (checklist != null).toString()
            ))
            // Same as deleteChecklist: clear the whole checklist's stack back to the main list.
            navigator.navigateToMainScreen(clearBackStack = true)
        }
    }

    /**
     * Awaits the first non-null `userLimits` emission from the dedicated [_userLimits]
     * flow. Use this in handlers that gate on premium — never
     * `state.userLimits?.isPremium ?: false`, which silently flips to "not premium"
     * during the Loading→Content transition and pushes the user into a paywall they
     * shouldn't see. Returns null only on a 2-second timeout (DataStore / RC stall).
     */
    private suspend fun awaitUserLimits(): UserLimits? {
        return _userLimits.value ?: withTimeoutOrNull(2_000L) {
            _userLimits.filterNotNull().first()
        }
    }

    private fun handleReminderClick() {
        viewModelScope.launch {
            val state = _screenState.value as? ChecklistDetailState.Content ?: return@launch
            val limits = awaitUserLimits()
            // A running repeat counts too: it must stay editable at the limit. A series that ran out does
            // not. A new one-off date from this sheet is gated in [saveReminder].
            val currentChecklistHasReminder = state.checklist.reminderAt != null ||
                (state.checklist.repeatRule != null && state.checklist.repeatNextAt != null)

            // Determine default tab: if repeat is active and no one-shot reminder, open on REPEAT tab
            val defaultTab = if (state.checklist.repeatNextAt != null && state.checklist.reminderAt == null) {
                ReminderTab.REPEAT
            } else {
                ReminderTab.ONCE
            }

            val isAtLimit = !currentChecklistHasReminder &&
                    !limits.canAddReminder(repository.countActiveReminders())

            if (isAtLimit) {
                // Show locked banner inside the sheet — skip notification permission check
                // since the user cannot create a reminder until they upgrade.
                updateContentState {
                    it.copy(
                        showReminderSheet = true,
                        activeReminderTab = defaultTab,
                        reminderSheetLocked = true,
                    )
                }
                return@launch
            }

            if (!reminderScheduler.hasNotificationPermission()) {
                updateContentState {
                    it.copy(showNotificationPermissionSheet = true, activeReminderTab = defaultTab, reminderSheetLocked = false)
                }
            } else {
                updateContentState {
                    it.copy(showReminderSheet = true, activeReminderTab = defaultTab, reminderSheetLocked = false)
                }
                if (defaultTab == ReminderTab.REPEAT) {
                    initRepeatTabIfNeeded()
                }
            }
        }
    }

    private fun handleReminderTabSelected(tab: ReminderTab) {
        if (tab == ReminderTab.REPEAT) {
            initRepeatTabIfNeeded()
        } else {
            updateContentState { it.copy(activeReminderTab = ReminderTab.ONCE) }
        }
    }

    private fun initRepeatTabIfNeeded() {
        viewModelScope.launch {
            val state = _screenState.value as? ChecklistDetailState.Content ?: return@launch

            // Already has pending config — just switch tab
            if (state.pendingRepeatConfig != null) {
                updateContentState { it.copy(activeReminderTab = ReminderTab.REPEAT) }
                return@launch
            }

            val existingRule = state.checklist.repeatRule

            if (existingRule != null) {
                // Editing an existing repeat rule — no limit check needed
                val existingTimeMinutes = state.checklist.repeatTimeOfDayMinutes ?: (9 * 60)
                val config = PendingRepeatConfig(
                    type = existingRule.type,
                    interval = existingRule.interval,
                    weekDays = existingRule.weekDays ?: emptySet(),
                    endCondition = existingRule.endCondition,
                    resetChecks = existingRule.resetChecks,
                    isCustom = existingRule.interval > 1 || !existingRule.weekDays.isNullOrEmpty(),
                    timeHour = existingTimeMinutes / 60,
                    timeMinute = existingTimeMinutes % 60
                )
                updateContentState {
                    it.copy(activeReminderTab = ReminderTab.REPEAT, pendingRepeatConfig = config)
                }
                return@launch
            }

            // New repeat schedule — check free user limit (RC-driven via UserLimits).
            val limits = awaitUserLimits()
            val activeCount = repository.countActiveRepeatSchedules()
            if (!limits.canAddReminder(activeCount)) {
                openPaywallAtReminderLimit()
            } else {
                updateContentState {
                    it.copy(activeReminderTab = ReminderTab.REPEAT, pendingRepeatConfig = PendingRepeatConfig())
                }
            }
        }
    }

    private fun openPaywallAtReminderLimit() {
        // Sourced like every other emitter of this event: three screens raise it, so an
        // unqualified one cannot say where the quota bit. Same value as the paywall below,
        // so the limit hit and the paywall it opens join on one string.
        analyticsTracker.event(
            AnalyticsEvents.Reminder.RECURRING_LIMIT_HIT,
            mapOf(AnalyticsParams.SOURCE to AnalyticsEvents.Reminder.LIMIT_SOURCE_CHECKLIST_DETAIL),
        )
        navigator.navigateToPaywall(source = AnalyticsEvents.Reminder.LIMIT_SOURCE_CHECKLIST_DETAIL)
    }

    /** A reminder of ONE task is being set, from its reminder sheet or from the task sheet's due tiles. */
    private fun isItemReminderFlow(): Boolean =
        (_screenState.value as? ChecklistDetailState.Content)
            ?.let { it.itemReminderSheetFor != null || it.itemDetailsSheetFor != null } == true

    private fun currentPermissionSource(): String =
        if (isItemReminderFlow()) {
            NotificationPermissionSource.ITEM_REMINDER
        } else {
            NotificationPermissionSource.CHECKLIST_REMINDER
        }

    private fun handleNotificationPermissionRequested() {
        val source = currentPermissionSource()
        reminderPermissionSource = source
        analyticsTracker.notificationPermissionRequested(source)
    }

    private fun handleNotificationPermissionResult(intent: ChecklistDetailIntent.OnNotificationPermissionResult) {
        if (!intent.settingsHandoff) {
            analyticsTracker.notificationPermissionResult(
                source = reminderPermissionSource ?: currentPermissionSource(),
                granted = intent.granted,
                permanentlyDenied = intent.permanentlyDenied,
            )
        }
        reminderPermissionSource = null
        if (intent.granted) notificationsBanner.onGrantedElsewhere()
        answerTaskSheetPermission(intent.granted)
        reopenReminderSheetAfterPermission()
    }

    private fun handleNotificationPermissionSkip() {
        answerTaskSheetPermission(granted = false)
        reopenReminderSheetAfterPermission()
    }

    /** A due tile has already saved its date when it asks: a "no" must say that nothing will ring. */
    private fun answerTaskSheetPermission(granted: Boolean) {
        val content = _screenState.value as? ChecklistDetailState.Content ?: return
        if (content.itemDetailsSheetFor == null) return
        if (granted) {
            viewModelScope.launch { maybeShowExactAlarmInstruction() }
        } else {
            logger.warning(TAG_REMINDER, "notification permission denied: the task's reminder will not be shown")
            updateContentState { it.copy(snackbarMessage = SNACKBAR_REMINDER_PERMISSION_DENIED) }
        }
    }

    /**
     * Re-opens the correct reminder sheet after the notification-permission sheet is
     * dismissed (granted or skipped). The permission sheet is shared by the
     * checklist-level flow ([handleReminderClick]) and the per-item flow
     * ([handleItemReminderClick]); only `itemReminderSheetFor` distinguishes them.
     *
     * For the item flow the per-item sheet is already open via `itemReminderSheetFor`,
     * so we must NOT also raise the checklist-level sheet — doing so would stack a second
     * sheet and let a reminder be saved on the whole checklist instead of the item.
     */
    private fun reopenReminderSheetAfterPermission() {
        val isItemFlow = isItemReminderFlow()
        updateContentState {
            it.copy(showNotificationPermissionSheet = false, showReminderSheet = !isItemFlow)
        }
        if (!isItemFlow &&
            (_screenState.value as? ChecklistDetailState.Content)?.activeReminderTab == ReminderTab.REPEAT
        ) {
            initRepeatTabIfNeeded()
        }
    }

    private fun saveReminder(triggerAtMillis: Long) {
        viewModelScope.launch {
            val state = _screenState.value as? ChecklistDetailState.Content ?: return@launch

            // Only a new date takes a place under the free limit; moving an existing one is free. The
            // sheet can be unlocked at the limit for a list that has only a repeat.
            if (state.checklist.reminderAt == null &&
                !awaitUserLimits().canAddReminder(repository.countActiveReminders())
            ) {
                openPaywallAtReminderLimit()
                return@launch
            }

            repository.setReminder(state.checklist.id, triggerAtMillis)
            reminderScheduler.scheduleReminder(state.checklist.id, triggerAtMillis)

            updateContentState {
                it.copy(checklist = it.checklist.copy(reminderAt = triggerAtMillis))
            }

            analyticsTracker.event(AnalyticsEvents.Reminder.SET, mapOf(
                AnalyticsParams.CHECKLIST_ID to state.checklist.id.toString()
            ))

            maybeShowExactAlarmInstruction()
        }
    }

    private fun removeReminder() {
        viewModelScope.launch {
            val state = _screenState.value as? ChecklistDetailState.Content ?: return@launch
            repository.setReminder(state.checklist.id, null)
            reminderScheduler.cancelReminder(state.checklist.id)
            updateContentState {
                it.copy(checklist = it.checklist.copy(reminderAt = null))
            }
            val repeatRule = state.checklist.repeatRule
            if (repeatRule != null) {
                analyticsTracker.event(AnalyticsEvents.Reminder.RECURRING_CANCELLED, mapOf(
                    AnalyticsParams.CHECKLIST_ID to state.checklist.id.toString(),
                    "total_occurrences" to state.checklist.repeatOccurrenceCount.toString()
                ))
            } else {
                analyticsTracker.event(AnalyticsEvents.Reminder.CANCELLED, mapOf(
                    AnalyticsParams.CHECKLIST_ID to state.checklist.id.toString()
                ))
            }
        }
    }

    private fun saveRepeatSchedule() {
        val state = _screenState.value as? ChecklistDetailState.Content ?: return
        val config = state.pendingRepeatConfig ?: return
        val rule = config.toRule()
        val timeMinutes = config.timeHour * 60 + config.timeMinute

        viewModelScope.launch {
            val tz = TimeZone.currentSystemDefault()
            val now = Clock.System.now()
            val today = now.toLocalDateTime(tz).date
            val triggerTime = LocalTime(config.timeHour, config.timeMinute)
            val todayTrigger = LocalDateTime(today, triggerTime).toInstant(tz).toEpochMilliseconds()

            val firstTriggerAt = if (todayTrigger > now.toEpochMilliseconds()) {
                todayTrigger
            } else {
                val tomorrow = today.plus(1, DateTimeUnit.DAY)
                LocalDateTime(tomorrow, triggerTime).toInstant(tz).toEpochMilliseconds()
            }

            repository.setRepeatSchedule(state.checklist.id, rule, timeMinutes, firstTriggerAt)
            reminderScheduler.scheduleRepeat(state.checklist.id, firstTriggerAt)

            updateContentState {
                it.copy(
                    checklist = it.checklist.copy(
                        repeatRule = rule,
                        repeatTimeOfDayMinutes = timeMinutes,
                        repeatNextAt = firstTriggerAt,
                        repeatOccurrenceCount = 0
                    ),
                    showReminderSheet = false,
                    pendingRepeatConfig = null,
                    repeatRuleSummary = buildRepeatSummary(config)
                )
            }

            analyticsTracker.event(AnalyticsEvents.Reminder.REPEAT_SCHEDULE_SET, buildMap {
                put("type", rule.type.name)
                put("interval", rule.interval.toString())
                put("time_of_day", "$timeMinutes")
                put("reset_checks", rule.resetChecks.toString())
                put("preset", resolvePresetName(config))
                put("is_edit", (state.checklist.repeatRule != null).toString())
                put("end_condition", rule.endCondition::class.simpleName.orEmpty())
                val days = rule.weekDays
                if (!days.isNullOrEmpty()) {
                    put("week_days", days.sorted().joinToString(","))
                }
            })
            maybeShowExactAlarmInstruction()
        }
    }

    private fun removeRepeatSchedule() {
        viewModelScope.launch {
            val state = _screenState.value as? ChecklistDetailState.Content ?: return@launch
            repository.clearRepeatSchedule(state.checklist.id)
            reminderScheduler.cancelRepeat(state.checklist.id)
            updateContentState {
                it.copy(
                    checklist = it.checklist.copy(
                        repeatRule = null,
                        repeatTimeOfDayMinutes = null,
                        repeatNextAt = null,
                        repeatOccurrenceCount = 0
                    ),
                    showReminderSheet = false,
                    pendingRepeatConfig = null,
                    repeatRuleSummary = null
                )
            }
            analyticsTracker.event(AnalyticsEvents.Reminder.REPEAT_SCHEDULE_CANCELLED, mapOf(
                AnalyticsParams.CHECKLIST_ID to state.checklist.id.toString(),
                "total_occurrences" to state.checklist.repeatOccurrenceCount.toString()
            ))
        }
    }

    // ── Retention: recurring-list nudge ─────────────────────────────────────────
    /**
     * Surfaces the one-time recurring-list nudge when this checklist is a plausible candidate for a
     * repeating routine: at the checklist root (not a folder level), with >= [RECURRING_NUDGE_MIN_ITEMS]
     * items, and no repeat schedule yet. Shown at most ONCE ever (persisted device flag) so we never
     * nag. Fires [AnalyticsEvents.Retention.RECURRING_NUDGE_SHOWN] (source=detail) on first display.
     */
    private fun maybeShowRecurringNudge(checklist: Checklist, fill: ChecklistFill?) {
        if (recurringNudgeCheckStarted) return
        if (currentFolderId != null) return                       // checklist-level nudge only at root
        if (checklist.repeatRule != null) return                  // already repeats — nothing to offer
        if ((fill?.items?.size ?: 0) < RECURRING_NUDGE_MIN_ITEMS) return  // skip trivial 0/1-item lists
        recurringNudgeCheckStarted = true
        viewModelScope.launch {
            // Show-once, ever — don't re-ask across sessions / process death.
            if (datastore.observeBoolean(PREF_RECURRING_NUDGE_SHOWN, false).first()) return@launch
            datastore.saveBoolean(PREF_RECURRING_NUDGE_SHOWN, true)
            analyticsTracker.event(
                AnalyticsEvents.Retention.RECURRING_NUDGE_SHOWN,
                mapOf(AnalyticsParams.SOURCE to RECURRING_NUDGE_SOURCE),
            )
            updateContentState { it.copy(showRecurringNudge = true) }
        }
    }

    /**
     * Accept the nudge: set a default weekly repeat via the existing [saveRepeatSchedule] path
     * (which fires [AnalyticsEvents.Reminder.REPEAT_SCHEDULE_SET]). Respects the free-user recurring
     * limit exactly like [initRepeatTabIfNeeded] — routes to the paywall when the user is capped
     * (feedback, never a silent no-op). Emits [AnalyticsEvents.Retention.RECURRING_NUDGE_ACCEPTED].
     */
    private fun acceptRecurringNudge() {
        updateContentState { it.copy(showRecurringNudge = false) }   // immediate feedback: hide banner
        viewModelScope.launch {
            analyticsTracker.event(
                AnalyticsEvents.Retention.RECURRING_NUDGE_ACCEPTED,
                mapOf(AnalyticsParams.SOURCE to RECURRING_NUDGE_SOURCE),
            )
            val limits = awaitUserLimits()
            val activeCount = repository.countActiveRepeatSchedules()
            if (!limits.canAddReminder(activeCount)) {
                // Its own value, not the detail sheet's: the nudge is a different act (we asked,
                // the user said yes, the ceiling refused) and folding it into the sheet's source
                // would hide the one path where the refusal follows OUR prompt.
                analyticsTracker.event(
                    AnalyticsEvents.Reminder.RECURRING_LIMIT_HIT,
                    mapOf(AnalyticsParams.SOURCE to AnalyticsEvents.Reminder.LIMIT_SOURCE_RECURRING_NUDGE),
                )
                navigator.navigateToPaywall(source = AnalyticsEvents.Reminder.LIMIT_SOURCE_RECURRING_NUDGE)
                return@launch
            }
            // Default weekly schedule at 09:00, applied via the shared save path.
            updateContentState {
                it.copy(
                    pendingRepeatConfig = PendingRepeatConfig(
                        type = RepeatType.WEEKLY,
                        interval = 1,
                        timeHour = 9,
                        timeMinute = 0,
                    ),
                )
            }
            saveRepeatSchedule()
            updateContentState { it.copy(snackbarMessage = SNACKBAR_RECURRING_NUDGE_SET) }
        }
    }

    /** Dismiss the nudge: hide the banner (visible feedback) and record the outcome. */
    private fun dismissRecurringNudge() {
        updateContentState { it.copy(showRecurringNudge = false) }
        viewModelScope.launch {
            analyticsTracker.event(
                AnalyticsEvents.Retention.RECURRING_NUDGE_DISMISSED,
                mapOf(AnalyticsParams.SOURCE to RECURRING_NUDGE_SOURCE),
            )
        }
    }

    private suspend fun maybeShowExactAlarmInstruction() {
        if (reminderScheduler.canScheduleExactAlarms()) return

        val suppressed = datastore.observeBoolean(PREF_EXACT_ALARM_DONT_SHOW, false).first()
        if (suppressed) return

        updateContentState { it.copy(showExactAlarmSheet = true, exactAlarmDontShowAgain = false) }
    }

    private fun handleExactAlarmOpenSettings() {
        viewModelScope.launch {
            val state = _screenState.value as? ChecklistDetailState.Content ?: return@launch
            if (state.exactAlarmDontShowAgain) {
                datastore.saveBoolean(PREF_EXACT_ALARM_DONT_SHOW, true)
            }
            wentToExactAlarmSettings = true
            updateContentState { it.copy(showExactAlarmSheet = false) }
            reminderScheduler.openExactAlarmSettings()
        }
    }

    private fun handleExactAlarmSkip() {
        viewModelScope.launch {
            val state = _screenState.value as? ChecklistDetailState.Content ?: return@launch
            if (state.exactAlarmDontShowAgain) {
                datastore.saveBoolean(PREF_EXACT_ALARM_DONT_SHOW, true)
            }
            updateContentState { it.copy(showExactAlarmSheet = false) }
        }
    }

    // ─── Full-screen-intent (alarm-style) permission — clone of the exact-alarm flow ───

    /**
     * Called when the user toggles the per-item "full-screen reminder" switch. Records the choice on
     * the sheet state (applied to the item on save). When turning it ON without the OS FSI permission
     * (API 34+), surfaces the instruction sheet — mirrors [maybeShowExactAlarmInstruction].
     */
    private fun handleItemReminderFullScreenToggled(enabled: Boolean) {
        viewModelScope.launch {
            updateContentState { it.copy(itemReminderFullScreen = enabled) }
            if (enabled) maybeShowFullScreenIntentInstruction()
        }
    }

    /**
     * Checklist-level FSI toggle. Unlike the per-item flag (applied to the item on save), the
     * checklist reminder has no separate "save" step for this flag, so it is persisted immediately
     * onto the checklist row (and reflected in state so the sheet's [state.checklist.reminderFullScreen]
     * binding updates). Surfaces the instruction sheet when turning ON without OS FSI permission.
     */
    private fun handleChecklistReminderFullScreenToggled(enabled: Boolean) {
        viewModelScope.launch {
            val state = _screenState.value as? ChecklistDetailState.Content ?: return@launch
            repository.setReminderFullScreen(state.checklist.id, enabled)
            updateContentState { it.copy(checklist = it.checklist.copy(reminderFullScreen = enabled)) }
            if (enabled) maybeShowFullScreenIntentInstruction()
        }
    }

    private suspend fun maybeShowFullScreenIntentInstruction() {
        if (reminderScheduler.canUseFullScreenIntent()) return

        val suppressed = datastore.observeBoolean(PREF_FSI_DONT_SHOW, false).first()
        if (suppressed) return

        updateContentState { it.copy(showFullScreenIntentSheet = true, fsiDontShowAgain = false) }
    }

    private fun handleFsiOpenSettings() {
        viewModelScope.launch {
            val state = _screenState.value as? ChecklistDetailState.Content ?: return@launch
            if (state.fsiDontShowAgain) {
                datastore.saveBoolean(PREF_FSI_DONT_SHOW, true)
            }
            wentToFsiSettings = true
            updateContentState { it.copy(showFullScreenIntentSheet = false) }
            reminderScheduler.openFullScreenIntentSettings()
        }
    }

    private fun handleFsiSkip() {
        viewModelScope.launch {
            val state = _screenState.value as? ChecklistDetailState.Content ?: return@launch
            if (state.fsiDontShowAgain) {
                datastore.saveBoolean(PREF_FSI_DONT_SHOW, true)
            }
            updateContentState { it.copy(showFullScreenIntentSheet = false) }
        }
    }

    fun handleReturnedFromSettings() {
        // FSI settings return: no alarm reschedule needed (FSI is a notification-posting flag, not an
        // alarm schedule) — just clear the navigation flag so it doesn't linger.
        if (wentToFsiSettings) {
            wentToFsiSettings = false
        }

        if (!wentToExactAlarmSettings) return
        wentToExactAlarmSettings = false

        viewModelScope.launch {
            if (reminderScheduler.canScheduleExactAlarms()) {
                reminderScheduler.rescheduleAllActiveReminders()
                reminderScheduler.rescheduleAllActiveRepeats()
                updateContentState { it.copy(snackbarMessage = SNACKBAR_EXACT_GRANTED) }
            } else {
                updateContentState { it.copy(snackbarMessage = SNACKBAR_EXACT_DENIED) }
            }
        }
    }

    // ─── Repeat rule helpers ───────────────────────────────────────────

    private fun handleRepeatTypeSelected(type: RepeatType) {
        updatePendingRepeatConfig {
            it.copy(
                type = type,
                isCustom = false,
                interval = 1,
                weekDays = emptySet()
            )
        }
    }

    private fun toggleWeekDay(dayNumber: Int) {
        updatePendingRepeatConfig { config ->
            val updated = if (dayNumber in config.weekDays) {
                config.weekDays - dayNumber
            } else {
                config.weekDays + dayNumber
            }
            config.copy(weekDays = updated, isCustom = true)
        }
    }

    private inline fun updatePendingRepeatConfig(update: (PendingRepeatConfig) -> PendingRepeatConfig) {
        updateContentState { state ->
            val current = state.pendingRepeatConfig ?: PendingRepeatConfig()
            state.copy(pendingRepeatConfig = update(current))
        }
    }

    // ─── Reorder / delete helpers ──────────────────────────────────────

    private fun finalizeReorder(orderedItemIds: List<String>) {
        val state = _screenState.value as? ChecklistDetailState.Content ?: return
        val fill = state.defaultFill ?: return

        // The reorder UI only ever carries the ids VISIBLE at the current level: folder mode filters
        // the list down to a single folder level, and separateCompleted hides checked items. We
        // therefore re-sequence ONLY those ids, each landing back into one of the slots the visible
        // nodes already occupied, and leave every other fill/template node exactly where it is —
        // nodes in sibling folders, off-level nodes, root items (when standing inside a folder), and
        // checked items. Rebuilding the whole fill/template from just the visible slice silently
        // dropped — and synced to every device — all off-level data (the critical data-loss bug).
        //
        // The list is MIXED: a leaf node is identified by its FILL-item id, a folder node by its
        // TEMPLATE id (folders live on the template). These id spaces never collide, so each ordered
        // id resolves to at most one fill row + at most one template node:
        //   • leaf  → fill row = fillItemsById[id];  template = via templateItemId link (text fallback)
        //   • folder→ template = templateById[id];   fill row  = its placeholder row (templateItemId link)
        val fillItemsById = fill.items.associateBy { it.id }
        val fillByTemplateId = fill.items
            .filter { it.templateItemId != null }
            .associateBy { it.templateItemId!! }
        val templateById = state.checklist.items.associateBy { it.id }
        val templateByText = state.checklist.items.associateBy { it.text }

        // Build the ordered fill rows + template nodes that take part in the reorder, in the visible
        // order, each resolved as above. distinctBy{id} guards against any accidental duplicate.
        val orderedFillRows = ArrayList<ChecklistFillItem>(orderedItemIds.size)
        val orderedTemplateNodes = ArrayList<ChecklistItem>(orderedItemIds.size)
        for (id in orderedItemIds) {
            val leafFill = fillItemsById[id]
            if (leafFill != null) {
                // Leaf node (id is a fill-item id).
                orderedFillRows += leafFill
                (leafFill.templateItemId?.let { templateById[it] } ?: templateByText[leafFill.text])
                    ?.let { orderedTemplateNodes += it }
            } else {
                // Folder node (id is a template id). Reposition the folder template node directly and
                // its placeholder fill row (if present — legacy folders may lack one).
                templateById[id]?.let { orderedTemplateNodes += it }
                fillByTemplateId[id]?.let { orderedFillRows += it }
            }
        }

        // Splice the fill rows back into the slots their members already occupied.
        val reorderedFillQueue = ArrayDeque(orderedFillRows.distinctBy { it.id })
        val reorderedFillIds = reorderedFillQueue.map { it.id }.toSet()
        val newFillItems = fill.items.map { item ->
            if (item.id in reorderedFillIds && reorderedFillQueue.isNotEmpty()) {
                reorderedFillQueue.removeFirst()
            } else {
                item
            }
        }
        val updatedFill = fill.copy(items = newFillItems)

        // Splice the template nodes the same way. Only nodes that took part in the reorder are
        // repositioned; all others — off-level nodes, folder subtrees, checked items — keep their
        // original slot, so no template structure (folders or nested items) is lost.
        val reorderedTemplateQueue = ArrayDeque(orderedTemplateNodes.distinctBy { it.id })
        val reorderedTemplateIds = reorderedTemplateQueue.map { it.id }.toSet()
        val newTemplateItems = state.checklist.items.map { templateItem ->
            if (templateItem.id in reorderedTemplateIds && reorderedTemplateQueue.isNotEmpty()) {
                reorderedTemplateQueue.removeFirst()
            } else {
                templateItem
            }
        }
        val updatedChecklist = state.checklist.copy(items = newTemplateItems)
        updateContentState { it.copy(checklist = updatedChecklist) }

        viewModelScope.launch {
            // Persist the reordered fill + template ATOMICALLY (one transaction, one shared
            // updatedAt). Using the dedicated reorderItems() — instead of updateFill() +
            // updateChecklistTemplate() — closes a sync race: those two separate writes (the
            // first of which dirtied the parent checklist with the OLD items before the second)
            // let a triggered push upload the stale half and stamp it newer, whose real-time
            // listener echo then clobbered this just-made local order on the next merge.
            repository.reorderItems(updatedFill, updatedChecklist)
        }
    }

    private fun swipeDeleteItem(itemId: String) {
        val state = _screenState.value as? ChecklistDetailState.Content ?: return
        val fill = state.defaultFill ?: return
        val itemIndex = fill.items.indexOfFirst { it.id == itemId }
        if (itemIndex == -1) return
        val item = fill.items[itemIndex]

        // Locate the template item by the stable link, falling back to text for legacy fill rows.
        val checklistIndex = state.checklist.items.indexOfFirst { templateItem ->
            if (item.templateItemId != null) {
                templateItem.id == item.templateItemId
            } else {
                templateItem.text == item.text
            }
        }

        val updatedFillItems = fill.items.filterIndexed { i, _ -> i != itemIndex }
        val updatedFill = fill.copy(items = updatedFillItems)
        val updatedChecklist = if (checklistIndex >= 0) {
            state.checklist.copy(items = state.checklist.items.filterIndexed { i, _ -> i != checklistIndex })
        } else state.checklist

        pendingUndoJob?.cancel()

        // Push the post-delete fill into state immediately (same invariant as addItemWithParse):
        // otherwise defaultFill / levelNodes / visibleFillItemIds keep referencing the removed row
        // until Room re-emits. A follow-up add in that window reads a stale defaultFill → wrong
        // indices, order corruption and intermittent LazyColumn placement-animation jumps.
        val optimisticFill = updatedFill.withSortedItems()
        val snapshot = buildFolderState(updatedChecklist, optimisticFill)
        updateContentState {
            it.copy(
                checklist = updatedChecklist,
                defaultFill = optimisticFill,
                visibleFillItemIds = snapshot.visibleFillItemIds,
                levelNodes = snapshot.levelNodes,
                pendingUndoItem = UndoableDeleteItem(
                    fillItem = item,
                    // Snapshot the template node itself: it carries parentId (which folder the
                    // item lives in), type, priority and weekday. getOrNull covers
                    // checklistIndex == -1 (legacy fill row with no linked node).
                    checklistItem = state.checklist.items.getOrNull(checklistIndex),
                    originalFillIndex = itemIndex,
                    originalChecklistIndex = checklistIndex,
                ),
            )
        }

        viewModelScope.launch {
            // Cancel any per-item alarms before persisting deletion
            if (item.hasActiveReminder) {
                reminderScheduler.cancelItemReminder(checklistId, fill.id, itemId)
                reminderScheduler.cancelItemRepeat(checklistId, fill.id, itemId)
            }
            repository.updateFill(updatedFill)
            repository.updateChecklistTemplate(updatedChecklist)
            analyticsTracker.event(AnalyticsEvents.Item.DELETED, mapOf(
                AnalyticsParams.CHECKLIST_ID to checklistId.toString(),
                "method" to "swipe",
                AnalyticsParams.ITEM_COUNT to updatedFillItems.size.toString()
            ))
        }

        pendingUndoJob = viewModelScope.launch {
            kotlinx.coroutines.delay(4000)
            updateContentState { it.copy(pendingUndoItem = null) }
        }
    }

    private fun undoDeleteItem() {
        val state = _screenState.value as? ChecklistDetailState.Content ?: return
        val undo = state.pendingUndoItem ?: return
        val fill = state.defaultFill ?: return

        pendingUndoJob?.cancel()

        // Re-insert the deleted template node exactly as it was, id included. Rebuilding it from
        // text alone would reset it to the constructor defaults — parentId = null (item jumps out
        // of its folder to the checklist root), type = ITEM, priority = 0, weekday = null.
        // Reusing the original id also keeps any descendant's parentId pointing at a live node.
        val restoredTemplateItem = undo.checklistItem
        val restoredFillItem = if (restoredTemplateItem != null) {
            // No-op when the row already links to this node; repairs a legacy unlinked row.
            undo.fillItem.withTemplateItemId(restoredTemplateItem.id)
        } else {
            undo.fillItem
        }

        val restoredFillItems = fill.items.toMutableList().apply {
            add(undo.originalFillIndex.coerceAtMost(size), restoredFillItem)
        }
        val restoredFill = fill.copy(items = restoredFillItems)

        val restoredChecklistItems = state.checklist.items.toMutableList().apply {
            if (restoredTemplateItem != null) {
                add(undo.originalChecklistIndex.coerceAtMost(size), restoredTemplateItem)
            }
        }
        val restoredChecklist = state.checklist.copy(items = restoredChecklistItems)

        // Surface the restored item immediately (mirror of the delete/add fixes): the re-linked
        // restoredFill is the optimistic base, so the restored row is present in
        // defaultFill / levelNodes / visibleFillItemIds before Room re-emits.
        val optimisticFill = restoredFill.withSortedItems()
        val snapshot = buildFolderState(restoredChecklist, optimisticFill)
        updateContentState {
            it.copy(
                checklist = restoredChecklist,
                defaultFill = optimisticFill,
                visibleFillItemIds = snapshot.visibleFillItemIds,
                levelNodes = snapshot.levelNodes,
                pendingUndoItem = null,
            )
        }

        viewModelScope.launch {
            repository.updateFill(restoredFill)
            repository.updateChecklistTemplate(restoredChecklist)
            analyticsTracker.event(AnalyticsEvents.Item.UNDO_DELETE, mapOf(
                AnalyticsParams.CHECKLIST_ID to checklistId.toString()
            ))
        }
    }

    // ─── Item details sheet delete ────────────────────────────────────────

    private fun deleteItemFromSheet(itemId: String) {
        val state = _screenState.value as? ChecklistDetailState.Content ?: return
        val fill = state.defaultFill ?: return
        val item = fill.items.firstOrNull { it.id == itemId } ?: return

        val updatedFillItems = fill.items.filter { it.id != itemId }
        val updatedFill = fill.copy(items = updatedFillItems)

        // Drop the linked template item — match by the stable link, falling back to text for
        // legacy fill rows. Text fallback would also remove a same-text sibling; the link avoids that.
        val updatedChecklistItems = state.checklist.items.filterNot { templateItem ->
            if (item.templateItemId != null) {
                templateItem.id == item.templateItemId
            } else {
                templateItem.text == item.text
            }
        }
        val updatedChecklist = state.checklist.copy(items = updatedChecklistItems)

        // Push the post-delete fill into state immediately (same invariant as addItemWithParse /
        // swipeDeleteItem): keep defaultFill / levelNodes / visibleFillItemIds free of the removed
        // row before Room re-emits, so a follow-up add does not read a stale fill.
        val optimisticFill = updatedFill.withSortedItems()
        val snapshot = buildFolderState(updatedChecklist, optimisticFill)
        updateContentState {
            it.copy(
                checklist = updatedChecklist,
                defaultFill = optimisticFill,
                visibleFillItemIds = snapshot.visibleFillItemIds,
                levelNodes = snapshot.levelNodes,
                itemDetailsSheetFor = null,
            )
        }

        viewModelScope.launch {
            if (item.hasActiveReminder) {
                reminderScheduler.cancelItemReminder(checklistId, fill.id, itemId)
                reminderScheduler.cancelItemRepeat(checklistId, fill.id, itemId)
            }
            repository.updateFill(updatedFill)
            repository.updateChecklistTemplate(updatedChecklist)
            analyticsTracker.event(AnalyticsEvents.Item.DELETED, mapOf(
                AnalyticsParams.CHECKLIST_ID to checklistId.toString(),
                "method" to "sheet",
                AnalyticsParams.ITEM_COUNT to updatedFillItems.size.toString()
            ))
        }
    }

    // ─── Per-item reminder handlers ───────────────────────────────────────

    /** @param initialTab null follows what the task has. */
    private fun handleItemReminderClick(itemId: String, initialTab: ReminderTab? = null) {
        viewModelScope.launch {
            val state = _screenState.value as? ChecklistDetailState.Content ?: return@launch
            val item = state.defaultFill?.items?.firstOrNull { it.id == itemId } ?: return@launch

            // Close item details sheet before opening reminder sheet (Approach A)
            updateContentState { it.copy(itemDetailsSheetFor = null) }

            if (lockedAtItemReminderLimit(item)) return@launch

            if (!reminderScheduler.hasNotificationPermission()) {
                // Reuse notification permission sheet; after granting, we reopen the item sheet
                // by storing the target itemId first so the user can retry
                updateContentState {
                    it.copy(
                        itemReminderSheetFor = itemId,
                        activeItemReminderTab = initialTab ?: ReminderTab.ONCE,
                        itemReminderSheetLocked = false,
                        showNotificationPermissionSheet = true,
                        itemReminderFullScreen = item.reminderFullScreen,
                    )
                }
                if (initialTab == ReminderTab.REPEAT) seedItemRepeat(itemId)
            } else {
                val defaultTab = initialTab ?: if (item.repeatRule != null && item.reminderAt == null) {
                    ReminderTab.REPEAT
                } else {
                    ReminderTab.ONCE
                }
                updateContentState {
                    it.copy(
                        itemReminderSheetFor = itemId,
                        activeItemReminderTab = defaultTab,
                        itemReminderSheetLocked = false,
                        itemReminderFullScreen = item.reminderFullScreen,
                    )
                }
                if (initialTab == ReminderTab.REPEAT) {
                    seedItemRepeat(itemId)
                } else if (defaultTab == ReminderTab.REPEAT) {
                    initItemRepeatTabIfNeeded(itemId)
                }
            }
        }
    }

    /**
     * The free reminder limit, one gate for every way to date a task here. True when [item] may not get a
     * new reminder: its reminder sheet is then up in the locked state, with the way to Premium. No
     * permission is asked then: there is nothing to ring until the upgrade.
     */
    private suspend fun lockedAtItemReminderLimit(item: ChecklistFillItem): Boolean {
        val isAtLimit = !item.isReminderActive(currentTimeMillis()) &&
            !awaitUserLimits().canAddReminder(repository.countActiveReminders())
        if (!isAtLimit) return false
        updateContentState {
            it.copy(
                itemDetailsSheetFor = null,
                itemReminderSheetFor = item.id,
                activeItemReminderTab = ReminderTab.ONCE,
                itemReminderSheetLocked = true,
                itemReminderFullScreen = item.reminderFullScreen,
            )
        }
        return true
    }

    /** The Repeat tab opened on purpose: a task without a series starts from the default one. */
    private fun seedItemRepeat(itemId: String) {
        initItemRepeatTabIfNeeded(itemId)
        updateContentState {
            if (it.pendingRepeatConfig != null) it else it.copy(pendingRepeatConfig = PendingRepeatConfig())
        }
    }

    // ─── Task sheet: date, picker, alarm ──────────────────────────────────

    /**
     * Runs [block] on the stored row of [itemId]; a failure is logged and told, never swallowed.
     * [what] names the caller in the log only.
     */
    private fun withItem(what: String, itemId: String, block: suspend (ChecklistFill, ChecklistFillItem) -> Unit) {
        viewModelScope.launch {
            try {
                val fill = (_screenState.value as? ChecklistDetailState.Content)?.defaultFill
                val item = fill?.items?.firstOrNull { it.id == itemId } ?: error("task $itemId is not in the list")
                block(fill, item)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG_REMINDER, "$what failed: ${e.message}", e)
                updateContentState { it.copy(snackbarMessage = SNACKBAR_ITEM_UPDATE_FAILED) }
            }
        }
    }

    /**
     * The limit first, then the write, then the permission: the date stays even when the answer is no.
     * The task sheet stays open, so the chosen tile is seen.
     */
    private fun setItemDate(itemId: String, at: Long) = withItem("set date", itemId) { fill, item ->
        if (at <= currentTimeMillis()) {
            // AlarmManager fires a past trigger at once.
            logger.warning(TAG_REMINDER, "tile date $at is already in the past")
            updateContentState { it.copy(snackbarMessage = SNACKBAR_REMINDER_IN_PAST) }
            return@withItem
        }
        if (lockedAtItemReminderLimit(item)) return@withItem
        reminderWriter.moveDate(checklistId, fill, item, at, AnalyticsScreens.CHECKLIST_DETAIL)
        if (item.alarmEnabled) askToRing()
    }

    private fun setItemAlarm(itemId: String, enabled: Boolean) = withItem("alarm switch", itemId) { fill, item ->
        val written = reminderWriter.switchAlarm(
            checklistId, fill, item, enabled, currentTimeMillis(), AnalyticsScreens.CHECKLIST_DETAIL,
        )
        check(written) { "task $itemId has no one-shot date" }
        if (enabled) askToRing()
    }

    private suspend fun askToRing() {
        if (reminderScheduler.hasNotificationPermission()) {
            maybeShowExactAlarmInstruction()
        } else {
            updateContentState { it.copy(showNotificationPermissionSheet = true) }
        }
    }

    private fun openItemDatePicker(itemId: String) = withItem("pick date", itemId) { _, item ->
        if (lockedAtItemReminderLimit(item)) return@withItem
        openCustomPicker(itemId)
    }

    private fun openCustomPicker(itemId: String?) {
        val todayDate = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
        updateContentState {
            it.copy(
                customPickerItemId = itemId,
                itemReminderSheetFor = null,
                showReminderSheet = false,
                showCustomPicker = true,
                customPickerDateMillis = null,
                // The Material date picker works in UTC: "today" is UTC midnight.
                customPickerMinDateMillis = LocalDateTime(todayDate, LocalTime(0, 0))
                    .toInstant(TimeZone.UTC).toEpochMilliseconds(),
                customPickerInitialHour = 9,
                isCustomTimeInPast = false,
            )
        }
    }

    private fun initItemRepeatTabIfNeeded(itemId: String) {
        val state = _screenState.value as? ChecklistDetailState.Content ?: return
        if (state.pendingRepeatConfig != null) return
        val item = state.defaultFill?.items?.firstOrNull { it.id == itemId } ?: return
        val existingRule = item.repeatRule ?: return
        val existingTimeMinutes = item.repeatTimeOfDayMinutes ?: (9 * 60)
        val config = PendingRepeatConfig(
            type = existingRule.type,
            interval = existingRule.interval,
            weekDays = existingRule.weekDays ?: emptySet(),
            endCondition = existingRule.endCondition,
            resetChecks = existingRule.resetChecks,
            isCustom = existingRule.interval > 1 || !existingRule.weekDays.isNullOrEmpty(),
            timeHour = existingTimeMinutes / 60,
            timeMinute = existingTimeMinutes % 60
        )
        updateContentState {
            it.copy(
                pendingRepeatConfig = config,
                repeatRuleSummary = buildRepeatSummary(config)
            )
        }
    }

    private fun saveItemReminder(
        itemId: String,
        reminderAt: Long?,
        repeatRule: ReminderRepeatRule?,
        repeatTimeOfDayMinutes: Int?,
        fullScreen: Boolean
    ) {
        withItem("save reminder", itemId) { fill, item ->
            reminderWriter.write(
                checklistId = checklistId,
                fill = fill,
                // A series always rings: it has no switch to turn a muted date back on.
                target = if (repeatRule != null) item.withAlarmEnabled(true) else item,
                reminderAt = reminderAt,
                source = AnalyticsScreens.CHECKLIST_DETAIL,
                repeatRule = repeatRule,
                repeatTimeOfDayMinutes = repeatTimeOfDayMinutes,
                fullScreen = fullScreen,
            )
            updateContentState {
                it.copy(
                    itemReminderSheetFor = null,
                    pendingRepeatConfig = null,
                    repeatRuleSummary = null
                )
            }
            maybeShowExactAlarmInstruction()
        }
    }

    private fun removeItemReminder(itemId: String) {
        viewModelScope.launch {
            val state = _screenState.value as? ChecklistDetailState.Content ?: return@launch
            val fill = state.defaultFill ?: return@launch

            // Defensive: cancel both regardless of which was active
            reminderScheduler.cancelItemReminder(checklistId, fill.id, itemId)
            reminderScheduler.cancelItemRepeat(checklistId, fill.id, itemId)

            val updatedItems = fill.items.map { item ->
                if (item.id == itemId) item.withReminderCleared() else item
            }
            val updatedFill = fill.copy(items = updatedItems)
            repository.updateFill(updatedFill)

            updateContentState {
                it.copy(
                    itemReminderSheetFor = null,
                    pendingRepeatConfig = null,
                    repeatRuleSummary = null
                )
            }

            analyticsTracker.event(AnalyticsEvents.Reminder.ITEM_REMOVED, mapOf(
                AnalyticsParams.CHECKLIST_ID to checklistId.toString()
            ))
        }
    }

    // ─── Priority handler ──────────────────────────────────────────────────

    /**
     * Toggles the priority of a fill item between 0 (normal) and 1 (starred).
     *
     * Delegates to [ChecklistRepository.togglePriority] which performs the dual
     * update (fill + template) atomically. On failure the error is logged and the
     * UI is left unchanged — no destructive state change on error (same pattern
     * as per-item reminders).
     *
     * The sheet is kept open so the user sees the icon update immediately via
     * the Flow-driven state refresh from Room.
     */
    private fun toggleItemPriority(itemId: String) {
        val state = _screenState.value as? ChecklistDetailState.Content ?: return
        val fill = state.defaultFill ?: return

        viewModelScope.launch {
            val result = repository.togglePriority(fill.id, itemId)
            result.onFailure { e ->
                analyticsTracker.event(
                    "item_priority_toggle_error",
                    mapOf("item_id" to itemId, "error" to (e.message ?: "unknown"))
                )
            }
        }
    }

    private fun startItemTextEdit(itemId: String) {
        val state = _screenState.value as? ChecklistDetailState.Content ?: return
        val item = state.defaultFill?.items?.firstOrNull { it.id == itemId } ?: return
        updateContentState {
            it.copy(
                editingItemTextFor = itemId,
                editingItemTextDraft = item.text
            )
        }
    }

    private fun updateItemTextDraft(text: String) {
        updateContentState { it.copy(editingItemTextDraft = text) }
    }

    private fun cancelItemTextEdit() {
        updateContentState { it.copy(editingItemTextFor = null, editingItemTextDraft = "") }
    }

    private fun confirmItemTextEdit() {
        val state = _screenState.value as? ChecklistDetailState.Content ?: return
        val itemId = state.editingItemTextFor ?: return  // double-fire guard
        val newText = state.editingItemTextDraft.trim()
        val fill = state.defaultFill ?: return

        // Blank text — cancel, not commit
        if (newText.isBlank()) {
            cancelItemTextEdit()
            return
        }

        val currentItem = fill.items.firstOrNull { it.id == itemId }
        if (currentItem == null || currentItem.text == newText) {
            // No-op — just close edit mode
            cancelItemTextEdit()
            return
        }

        val updatedFillItems = fill.items.map { item ->
            if (item.id == itemId) item.withText(newText) else item
        }
        val updatedFill = fill.copy(items = updatedFillItems)

        // Match the template item by the stable link first (text is changing here, so a
        // text-keyed match would fail or mis-target a same-text sibling), falling back to the
        // old text for legacy fill rows that predate the link.
        val oldText = currentItem.text
        val updatedTemplateItems = state.checklist.items.map { templateItem ->
            val matches = if (currentItem.templateItemId != null) {
                templateItem.id == currentItem.templateItemId
            } else {
                templateItem.text == oldText
            }
            if (matches) templateItem.withText(newText) else templateItem
        }
        val updatedChecklist = state.checklist.copy(items = updatedTemplateItems)

        // Optimistic state update
        updateContentState {
            it.copy(
                defaultFill = updatedFill,
                checklist = updatedChecklist,
                editingItemTextFor = null,
                editingItemTextDraft = ""
            )
        }

        // Persist
        viewModelScope.launch {
            repository.updateFill(updatedFill)
            repository.updateChecklistTemplate(updatedChecklist)
            analyticsTracker.event(
                "item_text_edited",
                mapOf("checklist_id" to checklistId.toString())
            )
        }
    }

    // ── Attachment handlers ──────────────────────────────────────────────────────

    private fun handleAddAttachment(itemId: String, isImage: Boolean) {
        logger.debug(TAG, "addAttachment: itemId=$itemId isImage=$isImage")
        val content = _screenState.value as? ChecklistDetailState.Content ?: run {
            logger.warning(TAG, "addAttachment: no Content state — bail")
            return
        }
        val item = content.defaultFill?.items?.firstOrNull { it.id == itemId } ?: run {
            logger.warning(TAG, "addAttachment: item $itemId not in defaultFill — bail")
            return
        }
        val limits = content.userLimits
        val blocked = if (limits != null) {
            !limits.canAddAttachment(item.attachments.size)
        } else {
            // userLimits not loaded yet — fall back to the static free-tier default.
            item.attachments.size >= FREE_ATTACHMENT_LIMIT_PER_ITEM
        }
        if (blocked) {
            logger.warning(
                TAG,
                "addAttachment: blocked by limit (size=${item.attachments.size}, " +
                    "limits=${limits?.maxAttachmentsPerItem}, premium=${limits?.isPremium})",
            )
            updateContentState { it.copy(snackbarMessage = SNACKBAR_ATTACHMENT_PREMIUM_LIMIT) }
            return
        }
        logger.debug(TAG, "addAttachment: launching picker for $itemId")
        updateContentState {
            it.copy(
                pendingAttachmentItemId = itemId,
                triggerImagePicker = isImage,
                triggerFilePicker = !isImage,
            )
        }
    }

    private fun handleAttachmentPicked(intent: ChecklistDetailIntent.OnAttachmentPicked) =
        viewModelScope.launch {
            logger.debug(
                TAG,
                "picked: itemId=${intent.itemId} source=${intent.sourcePath} " +
                    "name=${intent.fileName} mime=${intent.mimeType}",
            )
            val content = _screenState.value as? ChecklistDetailState.Content ?: run {
                logger.warning(TAG, "picked: no Content state — bail")
                return@launch
            }
            val fillId = content.defaultFill?.id ?: run {
                logger.warning(TAG, "picked: defaultFill is null — bail (itemId=${intent.itemId})")
                return@launch
            }

            val attachmentId = Attachment.generateId()
            val storedPath = attachmentStorage.storeAttachment(
                sourcePath = intent.sourcePath,
                fillId = fillId,
                itemId = intent.itemId,
                attachmentId = attachmentId,
                originalFileName = intent.fileName,
            )
            logger.debug(TAG, "picked: storeAttachment -> ${storedPath ?: "NULL"}")
            if (storedPath == null) {
                logger.warning(TAG, "picked: storeAttachment returned null — load error")
                updateContentState {
                    it.copy(
                        pendingAttachmentItemId = null,
                        snackbarMessage = SNACKBAR_ATTACHMENT_LOAD_ERROR,
                    )
                }
                return@launch
            }

            val sizeBytes = attachmentStorage.sizeOf(storedPath)
            logger.debug(TAG, "picked: size=$sizeBytes")
            if (sizeBytes > MAX_ATTACHMENT_SIZE_BYTES) {
                logger.warning(TAG, "picked: too large $sizeBytes > $MAX_ATTACHMENT_SIZE_BYTES")
                attachmentStorage.deleteAttachment(storedPath)
                updateContentState {
                    it.copy(
                        pendingAttachmentItemId = null,
                        snackbarMessage = SNACKBAR_ATTACHMENT_TOO_LARGE,
                    )
                }
                return@launch
            }

            val (w, h) = attachmentStorage.probeImage(storedPath, intent.mimeType)
            val attachment = Attachment(
                id = attachmentId,
                path = storedPath,
                fileName = intent.fileName,
                mimeType = intent.mimeType,
                sizeBytes = sizeBytes,
                createdAt = currentTimeMillis(),
                width = w,
                height = h,
            )
            repository.addAttachment(fillId, intent.itemId, attachment)
            // review-rules:allow-observed-event — `attachment_added` is NOT in CsatManager's
            // observed set, so it cannot shift CSAT survey eligibility. Verified 2026-07-26.
            analyticsTracker.event(
                AnalyticsEvents.Attachment.ADDED,
                mapOf<String, Any>(
                    AnalyticsParams.SOURCE to "item",
                    AnalyticsParams.MIME_TYPE to (intent.mimeType ?: "unknown"),
                    AnalyticsParams.SIZE_BYTES to sizeBytes,
                ),
            )
            logger.debug(
                TAG,
                "picked: addAttachment done fill=$fillId item=${intent.itemId} att=$attachmentId",
            )
            updateContentState { it.copy(pendingAttachmentItemId = null) }
            // Repository emits a Flow update; combine() in loadData() picks up the new fill state.
        }

    // ── Item-create attachments (staged before the item exists) ──────────────────

    /**
     * Attach button in the item-create dock. The quota is checked against the number of files ALREADY
     * staged for the new item (mirrors [handleAddAttachment], which checks an existing item's count).
     * Under the limit → set [ChecklistDetailState.Content.triggerItemCreatePicker] so the Composable
     * launches the picker; at the limit → the premium-upgrade snackbar (never a silent no-op).
     */
    private fun handleItemCreateAttachClick() {
        val content = _screenState.value as? ChecklistDetailState.Content ?: return
        val limits = content.userLimits
        val current = content.itemCreatePendingAttachments.size
        val blocked = if (limits != null) {
            !limits.canAddAttachment(current)
        } else {
            current >= FREE_ATTACHMENT_LIMIT_PER_ITEM
        }
        if (blocked) {
            logger.warning(TAG, "itemCreate attach: blocked by limit (staged=$current)")
            updateContentState { it.copy(snackbarMessage = SNACKBAR_ATTACHMENT_PREMIUM_LIMIT) }
            return
        }
        updateContentState { it.copy(triggerItemCreatePicker = true) }
    }

    /**
     * Stage a picked file for the not-yet-created item. The bytes are NOT stored here (there is no
     * item/fill target yet) — the source path is held and materialized onto the new item in
     * [addItemWithParse] after it is persisted.
     */
    private fun handleItemCreatePicked(intent: ChecklistDetailIntent.OnItemCreateAttachmentPicked) {
        updateContentState {
            it.copy(
                itemCreatePendingAttachments = it.itemCreatePendingAttachments + PendingItemAttachment(
                    sourcePath = intent.sourcePath,
                    fileName = intent.fileName,
                    mimeType = intent.mimeType,
                ),
            )
        }
    }

    /**
     * Stores a picked source file onto an existing item: copy into local storage → size guard →
     * probe image dims → write via [ChecklistRepository.addAttachment] (its Flow refresh surfaces the
     * thumbnail). Best-effort: returns false on any failure (logged), so a bad file never blocks the
     * others. Shared by the item-create Send path.
     */
    /** Outcome of [materializeAttachment] so the item-create caller can surface the right snackbar
     *  (matching the feedback the existing [handleAttachmentPicked] single-attachment path gives). */
    private enum class AttachResult { OK, LOAD_ERROR, TOO_LARGE }

    private suspend fun materializeAttachment(
        fillId: Long,
        itemId: String,
        sourcePath: String,
        fileName: String,
        mimeType: String?,
    ): AttachResult {
        val attachmentId = Attachment.generateId()
        val storedPath = attachmentStorage.storeAttachment(
            sourcePath = sourcePath,
            fillId = fillId,
            itemId = itemId,
            attachmentId = attachmentId,
            originalFileName = fileName,
        )
        if (storedPath == null) {
            logger.warning(TAG, "itemCreate: storeAttachment null for $fileName")
            return AttachResult.LOAD_ERROR
        }
        val sizeBytes = attachmentStorage.sizeOf(storedPath)
        if (sizeBytes > MAX_ATTACHMENT_SIZE_BYTES) {
            logger.warning(TAG, "itemCreate: too large $sizeBytes for $fileName — deleting")
            attachmentStorage.deleteAttachment(storedPath)
            return AttachResult.TOO_LARGE
        }
        val (w, h) = attachmentStorage.probeImage(storedPath, mimeType)
        repository.addAttachment(
            fillId, itemId,
            Attachment(
                id = attachmentId,
                path = storedPath,
                fileName = fileName,
                mimeType = mimeType,
                sizeBytes = sizeBytes,
                createdAt = currentTimeMillis(),
                width = w,
                height = h,
            ),
        )
        // review-rules:allow-observed-event — see the sibling emit above; same event name,
        // not observed by CsatManager. Verified 2026-07-26.
        analyticsTracker.event(
            AnalyticsEvents.Attachment.ADDED,
            mapOf<String, Any>(
                AnalyticsParams.SOURCE to "item_create",
                AnalyticsParams.MIME_TYPE to (mimeType ?: "unknown"),
                AnalyticsParams.SIZE_BYTES to sizeBytes,
            ),
        )
        return AttachResult.OK
    }

    private fun handleOpenViewer(attachmentId: String) {
        val content = _screenState.value as? ChecklistDetailState.Content ?: return
        val item = content.defaultFill?.items?.firstOrNull { fillItem ->
            fillItem.attachments.any { it.id == attachmentId }
        } ?: return
        updateContentState {
            it.copy(
                attachmentViewerState = AttachmentViewerState(
                    itemId = item.id,
                    initialAttachmentId = attachmentId,
                )
            )
        }
    }

    private fun handleDeleteAttachment(itemId: String, attachmentId: String) =
        viewModelScope.launch {
            val content = _screenState.value as? ChecklistDetailState.Content ?: return@launch
            val fillId = content.defaultFill?.id ?: return@launch
            // Check whether the viewer was showing this item's last attachment — close it
            // proactively so the UI doesn't flash an empty viewer while waiting for the
            // Flow update from the repository.
            val item = content.defaultFill.items.firstOrNull { it.id == itemId }
            val wasLastAttachment = item != null && item.attachments.size <= 1
            if (wasLastAttachment) {
                updateContentState { it.copy(attachmentViewerState = null) }
            }
            repository.removeAttachment(fillId, itemId, attachmentId)
            // Repository handles file deletion and DB persistence; Flow update follows.
            updateContentState { it.copy(snackbarMessage = SNACKBAR_ATTACHMENT_DELETED) }
        }

    private fun handleOpenExternally(attachmentId: String) {
        val attachment = (_screenState.value as? ChecklistDetailState.Content)
            ?.defaultFill?.items?.flatMap { it.attachments }
            ?.firstOrNull { it.id == attachmentId }
            ?: return
        updateContentState {
            it.copy(
                // Resolve to the path THIS platform can read (opfs://… on web for Android-synced
                // attachments; unchanged on Android/iOS) — the raw synced path is unreadable on web.
                pendingOpenExternallyPath = resolveAttachmentLocalPath(attachment.path, attachment.storagePath),
                pendingOpenExternallyMimeType = attachment.mimeType,
            )
        }
    }

    // ── Shared helpers ───────────────────────────────────────────────────────────

    private inline fun updateContentState(update: (ChecklistDetailState.Content) -> ChecklistDetailState.Content) {
        _screenState.update { state ->
            if (state is ChecklistDetailState.Content) update(state) else state
        }
    }

    companion object {
        /** Log tag for the attachment add + display path (diagnostic observability). */
        private const val TAG = "Attachments"
        private const val TAG_REMINDER = "ItemReminder"

        /** A write on one task failed; nothing changed. */
        const val SNACKBAR_ITEM_UPDATE_FAILED = "item_update_failed"
        /** The date is saved, but without the notification permission it will not ring. */
        const val SNACKBAR_REMINDER_PERMISSION_DENIED = "reminder_permission_denied"
        const val SNACKBAR_REMINDER_IN_PAST = "reminder_in_past"

        const val PREF_EXACT_ALARM_DONT_SHOW = "exact_alarm_dont_show"
        const val SNACKBAR_EXACT_GRANTED = "exact_alarm_granted"
        /** The chosen colour or emoji was not written; the header is back to the previous one. */
        const val SNACKBAR_PROJECT_LOOK_FAILED = "project_look_failed"
        const val SNACKBAR_NOTIFICATIONS_ON = "notifications_on"
        const val SNACKBAR_EXACT_DENIED = "exact_alarm_denied"
        /** Device-global suppress flag for the full-screen-intent instruction sheet ("don't show again"). */
        const val PREF_FSI_DONT_SHOW = "fsi_dont_show"
        /**
         * Smart Add hint: user typed only the trigger phrase (no item text), or all non-trigger
         * text was stripped to blank. Tell them to add actual task text.
         */
        const val SNACKBAR_SMART_ADD_HINT_ADD_TEXT = "smart_add_hint_add_text"
        /**
         * Smart Add hint: after stripping the trigger phrase, a lone time-preposition remains
         * (e.g. "в" / "at" — mirrors RuDateLexicon.timePrepositions + EnDateLexicon.timePrepositions).
         * The user likely started typing a time but did not finish.
         */
        const val SNACKBAR_SMART_ADD_HINT_ADD_TIME = "smart_add_hint_add_time"
        /**
         * Stranded time-preposition tokens that trigger the "finish the time" hint.
         * Mirrors RuDateLexicon.timePrepositions + EnDateLexicon.timePrepositions; kept here
         * because those objects are `internal` to feature:checklist.
         */
        val STRANDED_TIME_PREPOSITIONS = setOf("в", "во", "at")

        // ── Attachment limits and snackbar keys ──────────────────────────────
        /**
         * Fallback max attachments per item for free-tier users, used only when userLimits is
         * not yet loaded. Source of truth = RC max_attachments_per_item_free via UserLimits.
         */
        const val FREE_ATTACHMENT_LIMIT_PER_ITEM = 3

        /** Max file size accepted during store (10 MB). Oversized files are deleted immediately. */
        const val MAX_ATTACHMENT_SIZE_BYTES = 10L * 1024L * 1024L

        /** Free-tier limit reached: upgrade prompt. Resolved to a string in the Composable. */
        const val SNACKBAR_ATTACHMENT_PREMIUM_LIMIT = "attachment_premium_limit"

        /** File could not be copied to storage (content:// read error, disk full, etc.). */
        const val SNACKBAR_ATTACHMENT_LOAD_ERROR = "attachment_load_error"

        /** File exceeds MAX_ATTACHMENT_SIZE_BYTES. */
        const val SNACKBAR_ATTACHMENT_TOO_LARGE = "attachment_too_large"

        /** Attachment was successfully deleted (used as confirmation snackbar). */
        const val SNACKBAR_ATTACHMENT_DELETED = "attachment_deleted"

        /**
         * The folder a reminder was requested for no longer exists (stale UI tap after it was
         * deleted/moved elsewhere). Surfaced instead of silently doing nothing.
         */
        const val SNACKBAR_FOLDER_REMINDER_UNAVAILABLE = "folder_reminder_unavailable"

        /**
         * No app handled the calendar ACTION_INSERT (or the Web popup was blocked) — the launcher
         * returned false. Resolved to
         * [aichecklists.core.designsystem.generated.resources.Res.string.calendar_app_not_found].
         */
        const val SNACKBAR_CALENDAR_APP_NOT_FOUND = "calendar_app_not_found"

        // ── Retention: recurring-list nudge ──────────────────────────────────
        /** Device-global show-once flag for the recurring-list nudge (never nag). */
        const val PREF_RECURRING_NUDGE_SHOWN = "recurring_nudge_shown"
        /** Confirmation snackbar after the recurring nudge sets a weekly repeat. */
        const val SNACKBAR_RECURRING_NUDGE_SET = "recurring_nudge_set"
        /** [AnalyticsParams.SOURCE] value for the detail-screen recurring nudge. */
        private const val RECURRING_NUDGE_SOURCE = "detail"
        /** Skip the nudge on trivial lists — a 0/1-item list is not worth repeating. */
        private const val RECURRING_NUDGE_MIN_ITEMS = 2
    }
}

package com.antonchuraev.homesearchchecklist.feature.analyze.presentation.preview

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.viewModelScope
import com.antonchuraev.homesearchchecklist.core.common.api.ActivationCoordinator
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AppViewModel
import com.antonchuraev.homesearchchecklist.core.common.api.ChecklistSource
import com.antonchuraev.homesearchchecklist.core.common.api.currentTimeMillis
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavigator
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigDefaults
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigKeys
import com.antonchuraev.homesearchchecklist.core.common.api.currentTimeMillis
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigProvider
import com.antonchuraev.homesearchchecklist.feature.analyze.data.job.SilentAppLogger
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.dates.ItemDates
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.AnalysisJobScheduler
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.AnalyzeResultHolder
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.ReviewSource
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.ReviewSourceKind
import com.antonchuraev.homesearchchecklist.feature.analyze.presentation.AnalyzeEventParams
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.weekdayForNewTask
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistNodeType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.NEW_CHECKLIST_SEPARATE_COMPLETED
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AnalyzeResultPreviewViewModel(
    private val appNavigator: AppNavigator,
    private val checklistRepository: ChecklistRepository,
    private val analyticsTracker: AnalyticsTracker,
    private val activationCoordinator: ActivationCoordinator,
    /** Owner of the reviewed list until it is saved or dropped; null = nothing to acknowledge (tests). */
    private val jobScheduler: AnalysisJobScheduler? = null,
    private val remoteConfigProvider: RemoteConfigProvider? = null,
    /** Dates named by the items of a reviewed list; null = they stay in the text. */
    private val itemDates: ItemDates? = null,
    private val logger: AppLogger = SilentAppLogger,
    private val loadPhoto: suspend (jobId: String) -> ImageBitmap? = { null },
    /** Compose Resources lookup; injectable because resources do not load on a plain JVM host. */
    private val resolveString: suspend (StringResource) -> String = { getString(it) },
) : AppViewModel<AnalyzeResultPreviewScreenState, AnalyzeResultPreviewScreenIntent, Nothing>() {

    private val _screenState = MutableStateFlow(AnalyzeResultPreviewScreenState())
    override val screenState: StateFlow<AnalyzeResultPreviewScreenState> = _screenState.asStateFlow()

    private var targetChecklistId: Long? = null

    /** True when this preview came from the new-user activation hero (drives the activation funnel on confirm). */
    private var fromActivation: Boolean = false

    /** Loads the open items of the project being chosen; a newer choice cancels the older one. */
    private var selectProjectJob: Job? = null

    init {
        loadData()
    }

    override fun onIntent(intent: AnalyzeResultPreviewScreenIntent) {
        when (intent) {
            AnalyzeResultPreviewScreenIntent.OnBackClick -> onBackClick()
            is AnalyzeResultPreviewScreenIntent.OnChecklistNameChanged -> updateChecklistName(intent.name)
            is AnalyzeResultPreviewScreenIntent.OnRemoveItem -> removeItem(intent.index)
            is AnalyzeResultPreviewScreenIntent.OnNewItemTextChange -> updateNewItemText(intent.text)
            AnalyzeResultPreviewScreenIntent.OnAddItem -> addItem()
            AnalyzeResultPreviewScreenIntent.OnCreateChecklist -> createChecklist()
            AnalyzeResultPreviewScreenIntent.OnDismissError -> dismissError()
            is AnalyzeResultPreviewScreenIntent.OnUseFoldersChanged -> setUseFolders(intent.enabled)
            AnalyzeResultPreviewScreenIntent.OnToggleOverflowExpanded -> toggleOverflowExpanded()
            is AnalyzeResultPreviewScreenIntent.OnAddOverflowItem -> addOverflowItem(intent.index)
            AnalyzeResultPreviewScreenIntent.OnAddAllOverflowItems -> addAllOverflowItems()
            is AnalyzeResultPreviewScreenIntent.OnToggleItem -> toggleItem(intent.index)
            is AnalyzeResultPreviewScreenIntent.OnTakeDateOff ->
                _screenState.update { it.copy(datesTakenOff = it.datesTakenOff + intent.text) }
            AnalyzeResultPreviewScreenIntent.OnOpenProjectPicker -> _screenState.update { it.copy(isProjectPickerOpen = true) }
            AnalyzeResultPreviewScreenIntent.OnDismissProjectPicker -> _screenState.update { it.copy(isProjectPickerOpen = false) }
            is AnalyzeResultPreviewScreenIntent.OnProjectSelected -> selectProject(intent.checklistId)
            AnalyzeResultPreviewScreenIntent.OnDismissLeaveDialog -> _screenState.update { it.copy(isLeaveDialogOpen = false) }
            AnalyzeResultPreviewScreenIntent.OnSaveBeforeLeave -> {
                selectProjectJob?.cancel()
                _screenState.update { it.copy(isLeaveDialogOpen = false, targetProject = null, targetOpenKeys = emptySet()) }
                createChecklist()
            }
            AnalyzeResultPreviewScreenIntent.OnLeaveWithoutSaving -> leaveWithoutSaving()
        }
    }

    private fun onBackClick() {
        val state = _screenState.value
        when {
            // The write is running and navigates away by itself.
            state.isCreating -> Unit
            // Paid for and not saved anywhere yet: never dropped by a single Back.
            state.isReview -> _screenState.update { it.copy(isLeaveDialogOpen = true, isProjectPickerOpen = false) }
            else -> {
                AnalyzeResultHolder.clear()
                appNavigator.onBack()
            }
        }
    }

    private fun leaveWithoutSaving() {
        viewModelScope.launch {
            finishReview()
            AnalyzeResultHolder.clear()
            appNavigator.onBack()
        }
    }

    /** The list is saved or dropped on purpose: its job and the photo bytes are not needed any more. */
    private suspend fun finishReview() {
        val jobId = _screenState.value.reviewSource?.jobId ?: return
        jobScheduler?.acknowledge(jobId)
    }

    private fun observeProjects(source: ReviewSource, suggestedName: String) {
        viewModelScope.launch {
            var first = true
            checklistRepository.projects.collect { projects ->
                _screenState.update { state ->
                    // A project deleted on another device cannot stay the target.
                    val target = state.targetProject?.let { chosen -> projects.firstOrNull { it.id == chosen.id } }
                    state.copy(
                        projects = projects,
                        targetProject = target,
                        targetOpenKeys = if (target == null) emptySet() else state.targetOpenKeys,
                    )
                }
                if (first) {
                    first = false
                    if (source.isNameFromAi) projectNamed(suggestedName, projects)?.let { selectProject(it.id) }
                }
            }
        }
    }

    private fun selectProject(checklistId: Long?) {
        selectProjectJob?.cancel()
        _screenState.update { it.copy(isProjectPickerOpen = false) }
        val project = _screenState.value.projects.firstOrNull { it.id == checklistId }
        if (project == null) {
            _screenState.update { it.copy(targetProject = null, targetOpenKeys = emptySet()) }
            return
        }
        selectProjectJob = viewModelScope.launch {
            val fill = checklistRepository.getDefaultFillByChecklistId(project.id).first()
            // Both at once: the rows must not show "on" for a frame and then turn off.
            _screenState.update { it.copy(targetProject = project, targetOpenKeys = openItemKeys(project, fill)) }
        }
    }

    private fun toggleItem(index: Int) {
        _screenState.update { state ->
            val row = state.rows.getOrNull(index) ?: return@update state
            val choices = List(state.editableItems.size) { state.choices.getOrNull(it) }.toMutableList()
            choices[index] = !row.included
            state.copy(choices = choices)
        }
    }

    private fun loadData() {
        val data = AnalyzeResultHolder.get()
        if (data == null) {
            viewModelScope.launch {
                _screenState.update { it.copy(isLoading = false, error = getString(Res.string.error_no_data_available)) }
            }
            return
        }

        targetChecklistId = data.targetChecklistId
        fromActivation = data.fromActivation

        // "Did the AI return a structure?" — drives ONLY whether the "Use folders" toggle is
        // offered. Folders never apply in fill mode. Whether folders are actually USED defaults to
        // OFF (useFolders) — the user opts in. We always keep the structured items so toggling on
        // can render/create the tree without re-fetching.
        val aiReturnedFolders = data.hasFolders && !data.isFillMode

        // Flat editable text list. In folder mode the flat list is the checkable LEAVES only
        // (folders aren't checklist items); for a flat response it's every item. This is the list
        // shown/created on the folders-off path.
        // Local copy: no smart cast on a property declared in another module (:feature:analyze:data).
        val fillDefaultItems = data.fillDefaultItems
        val flatTexts: List<String> = when {
            data.isFillMode && fillDefaultItems != null -> fillDefaultItems.map { it.text }
            aiReturnedFolders -> data.items.filter { it.type == ChecklistNodeType.ITEM }.map { it.text }
            else -> data.items.map { it.text }
        }

        // Soft 10-item recommendation — flat NEW-checklist path only. We include the first
        // MAX_RECOMMENDED_ITEMS by default and hold the rest in an expandable section (nothing is
        // lost). Skip the split in fill mode: there the editable list is index-aligned with
        // fillDefaultItems, so dropping rows would desync checked/note state.
        // A reviewed list was read from the user's own note, so nothing of it is held back but what one
        // list cannot hold.
        val source = data.reviewSource
        val maxItems = maxChecklistItems()
        val cap = if (source != null) maxItems else MAX_RECOMMENDED_ITEMS
        val applySoftCap = !data.isFillMode && flatTexts.size > cap
        val included = if (applySoftCap) flatTexts.take(cap) else flatTexts
        val overflow = if (applySoftCap) flatTexts.drop(cap) else emptyList()

        _screenState.update {
            it.copy(
                isLoading = false,
                checklistName = data.suggestedName,
                editableItems = included,
                overflowItems = overflow,
                isOverflowExpanded = false,
                summary = data.summary,
                isFillMode = data.isFillMode,
                fillDefault = data.fillDefault,
                fillDefaultItems = data.fillDefaultItems ?: emptyList(),
                targetChecklistName = data.targetChecklistName,
                aiReturnedFolders = aiReturnedFolders,
                useFolders = false,
                structuredItems = data.items.toList(),
                reviewSource = source,
                maxItems = maxItems,
            )
        }
        if (source != null) {
            observeProjects(source, data.suggestedName)
            findDates(data.items.map { it.text } + flatTexts)
            if (source.kind == ReviewSourceKind.Photo) {
                viewModelScope.launch {
                    val photo = loadPhoto(source.jobId)
                    _screenState.update { it.copy(photo = photo) }
                }
            }
        }
    }

    private fun findDates(texts: List<String>) {
        val itemDates = itemDates ?: return
        viewModelScope.launch {
            val found = texts.distinct().mapNotNull { text -> itemDates.read(text)?.let { text to it } }.toMap()
            if (found.isEmpty()) return@launch
            val room = try {
                itemDates.room()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG, "how many reminders fit is unknown, dates stay in the text: ${e.message}", e)
                return@launch
            }
            // Both at once: a date over the limit must not show for a frame.
            _screenState.update { it.copy(foundDates = it.foundDates + found, reminderRoom = room) }
        }
    }

    private fun maxChecklistItems(): Int =
        (remoteConfigProvider?.getLong(RemoteConfigKeys.MAX_CHECKLIST_ITEMS, RemoteConfigDefaults.MAX_CHECKLIST_ITEMS)
            ?.takeIf { it > 0 } ?: RemoteConfigDefaults.MAX_CHECKLIST_ITEMS).toInt()

    private fun setUseFolders(enabled: Boolean) {
        // Only meaningful when the AI returned a structure; ignore otherwise.
        if (!_screenState.value.aiReturnedFolders) return
        _screenState.update { it.copy(useFolders = enabled) }
    }

    private fun toggleOverflowExpanded() {
        _screenState.update { it.copy(isOverflowExpanded = !it.isOverflowExpanded) }
    }

    private fun addOverflowItem(index: Int) {
        _screenState.update { state ->
            val overflow = state.overflowItems.toMutableList()
            if (index !in overflow.indices) return@update state
            val moved = overflow.removeAt(index)
            state.copy(
                editableItems = state.editableItems + moved,
                overflowItems = overflow,
                // Collapse the section once it empties so the UI doesn't show an empty expander.
                isOverflowExpanded = if (overflow.isEmpty()) false else state.isOverflowExpanded
            )
        }
    }

    private fun addAllOverflowItems() {
        _screenState.update { state ->
            if (state.overflowItems.isEmpty()) return@update state
            state.copy(
                editableItems = state.editableItems + state.overflowItems,
                overflowItems = emptyList(),
                isOverflowExpanded = false
            )
        }
    }

    private fun updateChecklistName(name: String) {
        _screenState.update { it.copy(checklistName = name) }
    }

    private fun removeItem(index: Int) {
        // In folder mode the preview is read-only: editing a flat index would desync the tree
        // (structuredItems). The user restructures after creation.
        if (_screenState.value.useFolders) return
        _screenState.update { state ->
            val newItems = state.editableItems.toMutableList().apply {
                if (index in indices) removeAt(index)
            }
            val newFillItems = state.fillDefaultItems.toMutableList().apply {
                if (index in indices) removeAt(index)
            }
            val newChoices = state.choices.filterIndexed { i, _ -> i != index }
            state.copy(editableItems = newItems, fillDefaultItems = newFillItems, choices = newChoices)
        }
    }

    private fun updateNewItemText(text: String) {
        _screenState.update { it.copy(newItemText = text) }
    }

    private fun addItem() {
        // Adding a flat row in folder mode would land it outside the tree; disabled for v1.
        if (_screenState.value.useFolders) return
        val text = _screenState.value.newItemText.trim()
        if (text.isNotEmpty()) {
            _screenState.update { state ->
                val newFillItem = ChecklistFillItem(text = text, checked = false, note = null)
                // New items appear at the TOP of the list
                state.copy(
                    editableItems = listOf(text) + state.editableItems,
                    fillDefaultItems = if (state.isFillMode) {
                        listOf(newFillItem) + state.fillDefaultItems
                    } else {
                        state.fillDefaultItems
                    },
                    // Typed by hand just now: on, even if the project already has it.
                    choices = listOf(true) + state.choices,
                    newItemText = ""
                )
            }
            if (_screenState.value.isReview) findDates(listOf(text))
        }
    }

    private fun createChecklist() {
        val state = _screenState.value
        // A second tap while the first write is running must not write twice.
        if (state.isCreating) return

        if (state.fillDefault) {
            applyToDefaultFill()
            return
        }
        if (state.targetProject != null) {
            addToProject(state.targetProject.id)
            return
        }

        viewModelScope.launch {
            if (state.isOverLimit) {
                _screenState.update { it.copy(error = resolveString(Res.string.analyze_review_no_room)) }
                return@launch
            }
            if (state.selectedCount == 0) {
                _screenState.update { it.copy(error = resolveString(Res.string.error_add_at_least_one_item)) }
                return@launch
            }

            if (state.checklistName.isBlank()) {
                _screenState.update { it.copy(error = resolveString(Res.string.analyze_error_empty_name)) }
                return@launch
            }

            _screenState.update { it.copy(isCreating = true) }

            try {
                if (state.isFillMode && targetChecklistId != null) {
                    // Create a fill for existing checklist using fillDefaultItems
                    // which keep checked states and notes in sync with editableItems
                    val fillItems = state.fillDefaultItems.ifEmpty {
                        state.editableItems.map { text ->
                            ChecklistFillItem(text = text, checked = false, note = null)
                        }
                    }

                    val newFill = ChecklistFill(
                        checklistId = targetChecklistId!!,
                        name = state.checklistName,
                        items = fillItems,
                        createdAt = currentTimeMillis()
                    )

                    val fillId = checklistRepository.addFill(newFill)
                    analyticsTracker.event(AnalyticsEvents.Checklist.FILL_CREATED, mapOf(
                        "source" to "ai",
                        "item_count" to state.editableItems.size
                    ))
                    _screenState.update { it.copy(isCreating = false) }
                    AnalyzeResultHolder.clear()
                    appNavigator.navigateToFillDetail(fillId, clearBackStack = true)
                } else {
                    // Create new checklist. Only when the user opted IN to folders (useFolders)
                    // do we use the structured items verbatim so parentId/type reach the template
                    // and set foldersEnabled; the default fill (created by addChecklist) then gets a
                    // linked row for every node — folders too — so folder reminders/progress
                    // resolve. By DEFAULT (folders off) we create a FLAT checklist from the
                    // included (soft-capped) editable text list — the folder structure is
                    // intentionally flattened away.
                    val checklist = if (state.useFolders) {
                        Checklist(
                            name = state.checklistName,
                            items = state.structuredItems,
                            foldersEnabled = true,
                            separateCompleted = NEW_CHECKLIST_SEPARATE_COMPLETED,
                        )
                    } else {
                        Checklist(
                            name = state.checklistName,
                            items = state.rows.filter { it.included }.map { ChecklistItem(text = it.text, checked = false) },
                            separateCompleted = NEW_CHECKLIST_SEPARATE_COMPLETED,
                        )
                    }

                    val checklistId = checklistRepository.addChecklist(checklist)
                    setShownDates(state, checklistId)
                    analyticsTracker.event(AnalyticsEvents.Checklist.CREATED, mapOf(
                        AnalyticsParams.SOURCE to ChecklistSource.AI.wire,
                        AnalyticsParams.ITEM_COUNT to checklist.items.size,
                        "has_folders" to state.useFolders
                    ))
                    // New-user activation funnel: when this create came from the hero, hand the
                    // new checklist to the coordinator (it owns the new-user / show-once gating)
                    // so FIRST_AI_CHECKLIST_CREATED + the reminder opt-in still fire — the chat
                    // dispatcher used to be the only create path that did this.
                    if (fromActivation) {
                        activationCoordinator.onAiChecklistCreated(checklistId)
                    } else {
                        // Not the hero, but still the user's own checklist — feeds the one-time
                        // reminder opt-in sheet (the coordinator gates it to a new user's first).
                        activationCoordinator.onUserChecklistCreated(checklistId)
                    }
                    finishReview()
                    _screenState.update { it.copy(isCreating = false) }
                    AnalyzeResultHolder.clear()
                    appNavigator.navigateToChecklistDetail(checklistId, clearBackStack = true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG, "saving the result failed: ${e.message}", e)
                _screenState.update {
                    it.copy(isCreating = false, error = e.message ?: resolveString(Res.string.error_create_checklist_failed))
                }
            }
        }
    }

    /**
     * Appends the kept items to an existing project: the default fill (the detail screen reads it) and
     * the template (the edit screen reads it), linked by id, then opens the project on the first one.
     */
    private fun addToProject(projectId: Long) {
        _screenState.update { it.copy(isCreating = true) }
        viewModelScope.launch {
            try {
                val state = _screenState.value
                val project = checklistRepository.getChecklistById(projectId)
                val texts = state.rows.filter { it.included }.map { it.text }
                val problem = when {
                    project == null -> Res.string.checklist_not_found
                    texts.isEmpty() -> Res.string.error_add_at_least_one_item
                    // The project may have grown since it was chosen.
                    texts.size > roomFor(project, state.maxItems) -> Res.string.analyze_review_no_room
                    else -> null
                }
                if (project == null || problem != null) {
                    val message = resolveString(problem ?: Res.string.checklist_not_found)
                    _screenState.update { it.copy(isCreating = false, targetProject = project, error = message) }
                    return@launch
                }

                val weekday = project.weekdayForNewTask()
                val templateItems = texts.map { ChecklistItem(text = it, weekday = weekday) }
                val fillItems = templateItems.map { item ->
                    ChecklistFillItem(text = item.text, checked = false, note = null, weekday = weekday, templateItemId = item.id)
                }
                checklistRepository.getDefaultFillByChecklistId(projectId).first()?.let { fill ->
                    checklistRepository.updateFill(fill.copy(items = fill.items + fillItems))
                }
                checklistRepository.updateChecklistTemplate(project.copy(items = project.items + templateItems))
                setShownDates(state, projectId, onlyItems = templateItems.mapTo(mutableSetOf()) { it.id })

                analyticsTracker.event(
                    AnalyzeEventParams.EVENT_ADDED_TO_PROJECT,
                    mapOf(
                        AnalyticsParams.ITEM_COUNT to texts.size,
                        "already_there" to state.rows.count { it.alreadyThere },
                        "input_type" to state.reviewSource?.kind?.name.orEmpty().lowercase(),
                    ),
                )
                finishReview()
                _screenState.update { it.copy(isCreating = false) }
                AnalyzeResultHolder.clear()
                appNavigator.navigateToChecklistDetail(
                    checklistId = projectId,
                    focusItemId = fillItems.first().id,
                    clearBackStack = true,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG, "adding to project $projectId failed: ${e.message}", e)
                val message = resolveString(Res.string.error_save_failed)
                _screenState.update { it.copy(isCreating = false, error = message) }
            }
        }
    }

    /** The dates the review showed, on the list just written. It has already said which ones do not fit. */
    private suspend fun setShownDates(state: AnalyzeResultPreviewScreenState, checklistId: Long, onlyItems: Set<String>? = null) {
        if (state.foundDates.isEmpty()) return
        itemDates?.apply(checklistId, onlyItems, keepAsText = state.datesTakenOff, announce = false)
    }

    private fun applyToDefaultFill() {
        viewModelScope.launch {
            _screenState.update { it.copy(isCreating = true) }
            try {
                val checklistId = targetChecklistId ?: run {
                    _screenState.update { it.copy(isCreating = false, error = getString(Res.string.checklist_not_found)) }
                    return@launch
                }

                val defaultFill = checklistRepository
                    .getDefaultFillByChecklistId(checklistId)
                    .first()

                if (defaultFill == null) {
                    _screenState.update { it.copy(isCreating = false, error = getString(Res.string.error_fill_not_found)) }
                    return@launch
                }

                val fillDefaultItems = _screenState.value.fillDefaultItems
                val updatedItems = defaultFill.items.mapIndexed { index, existingItem ->
                    val aiResult = fillDefaultItems.getOrNull(index)
                    if (aiResult != null) {
                        existingItem
                            // AI pre-check, not a tick the user made now: no completion time, so it
                            // never reads as "done today" on the Home desk (FEATURE_SPEC §11.1). A repeating
                            // task has one: without it the task would never come back.
                            .withChecked(aiResult.checked, atMillis = currentTimeMillis().takeIf { existingItem.repeatRule != null })
                            .let { item ->
                                aiResult.note?.let { note -> item.withNote(note) } ?: item
                            }
                    } else {
                        existingItem
                    }
                }

                val updatedFill = defaultFill.copy(items = updatedItems)
                checklistRepository.updateFill(updatedFill)

                analyticsTracker.event(AnalyticsEvents.Checklist.DEFAULT_FILL_UPDATED)

                AnalyzeResultHolder.clear()
                appNavigator.navigateToChecklistDetail(checklistId)
            } catch (e: Exception) {
                _screenState.update { it.copy(isCreating = false, error = e.message) }
            }
        }
    }

    private fun dismissError() {
        _screenState.update { it.copy(error = null) }
    }

    private companion object {
        const val TAG = "Analyze"
    }
}

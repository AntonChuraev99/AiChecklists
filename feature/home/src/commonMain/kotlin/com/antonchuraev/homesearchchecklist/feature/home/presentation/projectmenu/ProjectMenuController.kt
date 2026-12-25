package com.antonchuraev.homesearchchecklist.feature.home.presentation.projectmenu

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.chat_dispatch_no_completed_items
import aichecklists.core.designsystem.generated.resources.error_save_failed
import aichecklists.core.designsystem.generated.resources.folder_default_name
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavigator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.UserLimits
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString

private const val TAG = "ProjectMenu"

/** What the settings sheet of a project page shows; read from the stored project. */
data class ProjectMenuSettings(
    val separateCompleted: Boolean = false,
    val autoDeleteCompleted: Boolean = false,
    val foldersEnabled: Boolean = false,
    val weekly: Boolean = false,
    /** Counted before "hide completed" is applied to the page. */
    val completedCount: Int = 0,
)

/** What is open over a project page. Each step carries the project ⋮ was tapped on, wherever the pager is now. */
sealed interface ProjectMenuStep {
    val checklistId: Long

    data class Menu(override val checklistId: Long) : ProjectMenuStep
    data class FillOptions(override val checklistId: Long) : ProjectMenuStep
    data class FillTarget(override val checklistId: Long) : ProjectMenuStep
    data class NewFill(
        override val checklistId: Long,
        val name: String = "",
        val nameMissing: Boolean = false,
        val creating: Boolean = false,
    ) : ProjectMenuStep
    data class FillLimit(override val checklistId: Long, val maxFills: Int) : ProjectMenuStep
    data class ConfirmFlatten(override val checklistId: Long) : ProjectMenuStep
}

sealed interface ProjectMenuAction {
    data object Dismiss : ProjectMenuAction
    data object Edit : ProjectMenuAction
    data object Share : ProjectMenuAction
    data object Remind : ProjectMenuAction

    data object Fill : ProjectMenuAction
    data object FillManually : ProjectMenuAction
    data class NewFillName(val name: String) : ProjectMenuAction
    data object CreateFill : ProjectMenuAction
    data object FillViaAi : ProjectMenuAction
    data object FillMainViaAi : ProjectMenuAction
    data object FillNewViaAi : ProjectMenuAction
    data object UpgradeFills : ProjectMenuAction

    data object ToggleFolders : ProjectMenuAction
    data object FlattenFolders : ProjectMenuAction
    data object CreateFolder : ProjectMenuAction
    data object DeleteCompleted : ProjectMenuAction
    data object ToggleAutoDelete : ProjectMenuAction
    data object ToggleSeparate : ProjectMenuAction
}

/**
 * The project's settings sheet on a page of the Inbox tab: the same actions, limits and transitions as
 * on the project's own screen, through the shared [ProjectMenuWriter]. The page is a flat list, so what
 * it cannot show is answered another way: a new folder opens the project, removed tasks get a message.
 */
internal class ProjectMenuController(
    private val scope: CoroutineScope,
    private val repository: ChecklistRepository,
    private val writer: ProjectMenuWriter,
    private val navigator: AppNavigator,
    private val logger: AppLogger,
    private val limits: () -> UserLimits?,
    private val fillLimitPaywallSource: String,
    private val onMessage: (StringResource, List<Any>) -> Unit,
    private val onCompletedDeleted: (RemovedTasks, projectName: String) -> Unit,
) {
    private val _step = MutableStateFlow<ProjectMenuStep?>(null)
    val step: StateFlow<ProjectMenuStep?> = _step.asStateFlow()

    /** Two quick taps on a switch: the second reads what the first has stored. */
    private val writes = Mutex()

    fun open(checklistId: Long) {
        _step.value = ProjectMenuStep.Menu(checklistId)
    }

    fun close() {
        _step.value = null
    }

    /** A project deleted elsewhere takes its sheet with it. */
    fun onProjects(ids: Set<Long>) = _step.update { step -> step?.takeIf { it.checklistId in ids } }

    fun onAction(action: ProjectMenuAction) {
        val step = _step.value
        if (step == null) {
            // The second tap of a double tap: the first one has closed the sheet and is at work.
            logger.info(TAG, "$action ignored: nothing is open")
            return
        }
        val id = step.checklistId
        when (action) {
            ProjectMenuAction.Dismiss -> close()
            ProjectMenuAction.Edit -> closeThen { navigator.navigateToEditChecklist(id) }
            ProjectMenuAction.Share -> closeThen { navigator.navigateToShareChecklist(id) }
            // The reminder of a whole project, its limits and permissions live on the project's screen.
            ProjectMenuAction.Remind -> closeThen { navigator.navigateToChecklistReminder(id) }

            ProjectMenuAction.Fill -> _step.value = ProjectMenuStep.FillOptions(id)
            ProjectMenuAction.FillManually -> withinFillLimit(id) { _step.value = ProjectMenuStep.NewFill(id) }
            is ProjectMenuAction.NewFillName -> updateNewFill { it.copy(name = action.name, nameMissing = false) }
            ProjectMenuAction.CreateFill -> createFill()
            ProjectMenuAction.FillViaAi -> _step.value = ProjectMenuStep.FillTarget(id)
            ProjectMenuAction.FillMainViaAi -> closeThen { navigator.navigateToAnalyzeScreen(id, fillDefault = true) }
            ProjectMenuAction.FillNewViaAi ->
                withinFillLimit(id) { navigator.navigateToAnalyzeScreen(id, fillDefault = false) }
            ProjectMenuAction.UpgradeFills -> closeThen { navigator.navigateToPaywall(source = fillLimitPaywallSource) }

            ProjectMenuAction.ToggleFolders -> change(id) { toggleFolders(it) }
            ProjectMenuAction.FlattenFolders -> closeThen { flattenFolders(id) }
            ProjectMenuAction.CreateFolder -> closeThen { createFolder(id) }
            ProjectMenuAction.DeleteCompleted -> closeThen { deleteCompleted(id) }
            ProjectMenuAction.ToggleAutoDelete ->
                change(id) { writer.setAutoDeleteCompleted(id, !it.autoDeleteCompleted) }
            ProjectMenuAction.ToggleSeparate ->
                change(id) { writer.setSeparateCompleted(id, !it.separateCompleted) }
        }
    }

    private suspend fun toggleFolders(project: Checklist) {
        when (project.foldersTap()) {
            FoldersTap.Enable -> writer.setFoldersEnabled(project.id, true)
            FoldersTap.Disable -> writer.setFoldersEnabled(project.id, false)
            FoldersTap.ConfirmFlatten -> _step.value = ProjectMenuStep.ConfirmFlatten(project.id)
            // The row is disabled and says why; only a tap racing a sync gets here.
            FoldersTap.BlockedByWeekly -> logger.warning(TAG, "folders of ${project.id} not enabled: weekly view")
        }
    }

    /** The page looks the same without folders, so the sheet comes back with its switch off. */
    private fun flattenFolders(id: Long) = change(id) { project ->
        writer.flattenFolders(project.flattened(defaultFill(id)))
        _step.compareAndSet(null, ProjectMenuStep.Menu(id))
    }

    private fun createFolder(id: Long) = change(id) { project ->
        val fill = defaultFill(id) ?: error("no default fill")
        val (template, filled) = project.withNewFolder(fill, getString(Res.string.folder_default_name), parentId = null)
        writer.saveNewFolder(template, filled, nested = false)
        navigator.navigateToChecklistDetail(id)
    }

    private fun deleteCompleted(id: Long) = change(id) { project ->
        val removed = writer.deleteCompleted(id)
        if (removed != null) {
            onCompletedDeleted(removed, project.name)
        } else {
            onMessage(Res.string.chat_dispatch_no_completed_items, listOf(project.name))
        }
    }

    fun undoDeleteCompleted(removed: RemovedTasks) = change(removed.checklistId) { writer.restoreCompleted(removed) }

    private fun createFill() {
        val draft = _step.value as? ProjectMenuStep.NewFill ?: return logger.warning(TAG, "new fill: the dialog is closed")
        if (draft.creating) return // the dialog shows its progress
        val name = draft.name.trim()
        if (name.isEmpty()) return updateNewFill { it.copy(nameMissing = true) }
        updateNewFill { it.copy(creating = true) }
        change(draft.checklistId) { project ->
            val fillId = writer.createFill(project, name)
            close()
            navigator.navigateToFillDetail(fillId)
        }
    }

    private fun withinFillLimit(id: Long, onAllowed: () -> Unit) = closeThen {
        change(id) {
            val limits = limits()
            if (limits.allowsOneMoreFill(repository.getAdditionalFillsByChecklistId(id).first().size)) {
                onAllowed()
            } else {
                _step.value = ProjectMenuStep.FillLimit(id, checkNotNull(limits).maxFillsPerChecklist)
            }
        }
    }

    private suspend fun defaultFill(id: Long) = repository.getDefaultFillByChecklistId(id).first()

    private fun updateNewFill(edit: (ProjectMenuStep.NewFill) -> ProjectMenuStep) =
        _step.update { if (it is ProjectMenuStep.NewFill) edit(it) else it }

    private inline fun closeThen(action: () -> Unit) {
        close()
        action()
    }

    /** Runs [block] on the project as stored now; a failure is logged and told. */
    private fun change(id: Long, block: suspend (Checklist) -> Unit) {
        scope.launch {
            try {
                writes.withLock { block(repository.getChecklistById(id) ?: error("not found")) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG, "change of project $id failed: ${e.message}", e)
                updateNewFill { it.copy(creating = false) }
                onMessage(Res.string.error_save_failed, emptyList())
            }
        }
    }
}

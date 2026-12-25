package com.antonchuraev.homesearchchecklist.feature.home.presentation.projects

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.ProjectLookUi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val TAG = "ProjectLook"

/**
 * The open "Colour and emoji" sheet of one project. Each choice shows at once and is written at once
 * (the sheet has no Save); a failed write puts the previous look back and calls [onFailed].
 */
internal class ProjectLookEditor(
    private val scope: CoroutineScope,
    private val repository: ChecklistRepository,
    private val logger: AppLogger,
    private val onFailed: () -> Unit,
) {
    private val _look = MutableStateFlow<ProjectLookUi?>(null)

    /** null = the sheet is closed. */
    val look: StateFlow<ProjectLookUi?> = _look.asStateFlow()

    private val writes = Mutex()

    fun open(look: ProjectLookUi) {
        _look.value = look
    }

    fun dismiss() {
        _look.value = null
    }

    fun setColor(colorIndex: Int?) = change { it.copy(colorIndex = colorIndex) }

    fun setEmoji(emoji: String?) = change { it.copy(emoji = emoji) }

    private fun change(edit: (ProjectLookUi) -> ProjectLookUi) {
        val before = _look.value ?: return // no sheet, no choice to make
        val after = edit(before)
        _look.value = after
        scope.launch {
            try {
                // In order: two quick taps must not land the other way round.
                writes.withLock { repository.updateChecklistAppearance(after.checklistId, after.colorIndex, after.emoji) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG, "look of project ${after.checklistId} not saved: ${e.message}", e)
                _look.update { if (it == after) before else it }
                onFailed()
            }
        }
    }
}

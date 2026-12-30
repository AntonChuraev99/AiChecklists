package com.antonchuraev.homesearchchecklist.aichat

import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.AiAnalyzeError
import com.antonchuraev.homesearchchecklist.core.common.api.ActivationCoordinator
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentStoragePort
import com.antonchuraev.homesearchchecklist.core.common.api.ChecklistSource
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigDefaults
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigKeys
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigProvider
import com.antonchuraev.homesearchchecklist.feature.aichat.api.dispatcher.ToolCallDispatcher
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.AttachmentSource
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatAttachment
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.DispatchOutcome
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ReadChecklistItem
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ToolCall
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.UndoHandle
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.mimeTypeToAttachmentSource
import com.antonchuraev.homesearchchecklist.feature.aichat.api.format.ChatDateFormatter
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.analyzer.AiAnalyzer
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.AnalyzeInputData
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.AnalyzeResult
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Attachment
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.displayName
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.isReminderActive
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.matchingName
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.weekdayForNewTask
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.NEW_CHECKLIST_SEPARATE_COMPLETED
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder.ReminderCoordinator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.cancelItemAlarms
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.applyItemCheck
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.EnsureInboxUseCase
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.gate.AttachmentLimitGate
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.gate.ChecklistLimitGate
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.gate.ReminderLimitGate
import com.antonchuraev.homesearchchecklist.feature.user.domain.model.UserData
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.UserDataRepository
import kotlinx.coroutines.flow.first
import kotlinx.datetime.TimeZone

/**
 * App-level implementation of [ToolCallDispatcher].
 *
 * Lives in composeApp to access the full dependency graph:
 * [ChecklistRepository] for all data mutations,
 * [UserDataRepository] for premium gate on [ToolCall.CreateChecklist].
 *
 * Checklist resolution strategy ([resolveChecklistAndFill]):
 *   1. [ToolCall.checklistId] != null → exact id match. Set only when the client already knows
 *      which row it means (a tapped which-list chip / the remembered default / the open list),
 *      so it wins outright and never degrades to (2). A gone id → [DispatchOutcome.NotFound],
 *      NOT a name retry: a same-named neighbour taking the write is the bug ids exist to prevent.
 *   2. id == null, hint != null → name match ([matchingName]: the exact name first, otherwise a
 *      substring, case-insensitive). This is the server path: Layer 2/3 name lists, they cannot
 *      know local ids.
 *      - 0 matches → [DispatchOutcome.NotFound]
 *      - 1 match → proceed
 *      - >1 matches → [DispatchOutcome.AmbiguousMatch] with up to [MAX_AMBIGUOUS_CANDIDATES] names.
 *        The chat turns these into which-list chips, and each chip comes back carrying an id (1).
 *   3. id == null, hint == null → a NEW item goes to the system Inbox, created on first use. A
 *      call about an EXISTING item looks in the Inbox and then in the first list, so calls of one
 *      turn that name no list keep working together ([resolveItemTarget]).
 *
 * Premium gate:
 *   [ToolCall.CreateChecklist] and [ToolCall.CreateChecklistFromAttachment] check
 *   [UserData.isPremium] + current checklist count against the free ceiling served by
 *   Remote Config ([RemoteConfigKeys.MAX_CHECKLISTS_FREE]), read on every call through the
 *   single [freeChecklistCeilingReached] helper — never a compiled-in number. The rule lives in
 *   [ChecklistLimitGate] and [AttachmentLimitGate] (feature:paywall:data), which read the same
 *   keys through the same functions as GetUserLimitsUseCase, so the chat and every screen stay on
 *   one console value. Premium here is still [UserData.isPremium] (Firestore side only), as before.
 *   [ToolCall.SetItemReminder] has the same kind of gate: [freeReminderCeilingReached].
 */
class ToolCallDispatcherImpl(
    private val checklistRepository: ChecklistRepository,
    private val userDataRepository: UserDataRepository,
    private val aiAnalyzer: AiAnalyzer,
    private val attachmentStorage: AttachmentStoragePort,
    private val logger: AppLogger,
    private val activationCoordinator: ActivationCoordinator,
    private val remoteConfigProvider: RemoteConfigProvider,
    private val dateFormatter: ChatDateFormatter,
    private val analyticsTracker: AnalyticsTracker,
    private val reminderScheduler: ChecklistReminderScheduler,
    private val reminderPermissionRequests: ReminderPermissionRequests,
    /** Localized "pick a time in the future"; passed in so that this class needs no Compose Resources. */
    private val reminderInPastText: suspend () -> String,
    // Shared free-tier gates (feature:paywall:data) and the write-then-arm sequence
    // (feature:checklist:data) — the same rules every screen applies. Koin injects them; defaulted
    // from the dependencies they are built on for hand-built tests.
    private val checklistLimitGate: ChecklistLimitGate =
        ChecklistLimitGate(remoteConfigProvider, checklistRepository),
    private val attachmentLimitGate: AttachmentLimitGate = AttachmentLimitGate(remoteConfigProvider),
    private val reminderLimitGate: ReminderLimitGate =
        ReminderLimitGate(remoteConfigProvider, checklistRepository),
    private val reminderCoordinator: ReminderCoordinator =
        ReminderCoordinator(checklistRepository, reminderScheduler),
    /** Localized Inbox name; passed in for the same reason as [reminderInPastText]. */
    private val inboxName: suspend () -> String = {
        checklistRepository.observeInbox().first()?.name.orEmpty()
    },
    private val ensureInbox: EnsureInboxUseCase =
        EnsureInboxUseCase(checklistRepository, analyticsTracker, logger),
) : ToolCallDispatcher {

    // NOTE: an ID may reach the system Inbox; a NAME may not. Every NAME lookup enumerates
    // `checklistRepository.projects`,
    // which excludes the Inbox — the model must never be able to *name* its way into it, and the
    // free-tier count must keep counting the same population as GetUserLimitsUseCase (otherwise
    // the v2 arm hits the paywall one checklist early through the chat while the Home screen still
    // shows a free slot). An id can only come from the CLIENT — a which-list chip the user tapped,
    // the remembered default, the screen the dock is open over, or the Inbox this class picks for a
    // call that names no list — so `resolutionPool(id)` widens
    // to `.checklists` exactly there. The one other reader is the move of a whole DAY of reminders,
    // which names no list and has to match what Today shows. Rename and the free-tier count stay on
    // `projects` unconditionally.
    // In the control arm no row is flagged, so `projects` == `checklists` and the distinction is
    // inert.

    companion object {
        private const val TAG = "ToolCallDispatcher"
        private const val MAX_FIND_RESULTS = 10
        /**
         * Max candidate names returned on an ambiguous match — mirrors the UI choice-chip cap
         * (ChatViewModel.MAX_CHOICE_OPTIONS). The adaptive FlowRow wraps, so 6 stays readable.
         */
        private const val MAX_AMBIGUOUS_CANDIDATES = 6
    }

    override suspend fun dispatch(toolCall: ToolCall): DispatchOutcome = runCatching {
        when (toolCall) {
            is ToolCall.AddItem -> handleAddItem(toolCall)
            is ToolCall.DeleteItem -> handleDeleteItem(toolCall)
            is ToolCall.CompleteItem -> handleCompleteItem(toolCall)
            is ToolCall.CreateChecklist -> handleCreateChecklist(toolCall)
            is ToolCall.SetItemReminder -> handleSetItemReminder(toolCall)
            is ToolCall.MoveAllReminders -> handleMoveAllReminders(toolCall)
            is ToolCall.FindItemsQuery -> handleFind(toolCall)
            is ToolCall.CreateChecklistFromAttachment -> handleCreateChecklistFromAttachment(toolCall)
            is ToolCall.AttachToItem -> handleAttachToItem(toolCall)
            is ToolCall.AddItems -> handleAddItems(toolCall)
            is ToolCall.ReadChecklist -> handleReadChecklist(toolCall)
            is ToolCall.RenameChecklist -> handleRenameChecklist(toolCall)
            is ToolCall.ClearCompleted -> handleClearCompleted(toolCall)
            is ToolCall.MoveItem -> handleMoveItem(toolCall)
        }
    }.getOrElse { e ->
        logger.error(TAG, "dispatch failed for ${toolCall::class.simpleName}", e)
        DispatchOutcome.NotFound("chat_dispatch_operation_failed", listOf(e.message ?: "unknown error"))
    }

    override suspend fun namesUnknownList(toolCall: ToolCall): Boolean {
        val (id, hint) = when (toolCall) {
            is ToolCall.AddItem -> toolCall.checklistId to toolCall.checklistHint
            is ToolCall.AddItems -> toolCall.checklistId to toolCall.checklistHint
            is ToolCall.CompleteItem -> toolCall.checklistId to toolCall.checklistHint
            is ToolCall.DeleteItem -> toolCall.checklistId to toolCall.checklistHint
            is ToolCall.SetItemReminder -> toolCall.checklistId to toolCall.checklistHint
            // Files cannot travel to the agent, and the other calls carry no list from Layer 2.
            else -> return false
        }
        if (id != null || hint == null) return false
        return checklistRepository.projects.first().matchingName(hint).isEmpty()
    }

    // ─── Undo / Move (D1 reversible path) ─────────────────────────────────────

    override suspend fun undo(handle: UndoHandle): DispatchOutcome = runCatching {
        when (handle) {
            is UndoHandle.AddedItem -> undoAddedItem(handle)
            is UndoHandle.CompletedItem -> undoCompletedItem(handle)
        }
    }.getOrElse { e ->
        logger.error(TAG, "undo failed for ${handle::class.simpleName}", e)
        DispatchOutcome.NotFound("chat_dispatch_operation_failed", listOf(e.message ?: "unknown error"))
    }

    /**
     * Removes the fill row AND its template row — the add wrote both, so a half-undo would leave
     * an orphan template item that reappears on the next fill reset. Rows are located by id only:
     * a text match would hit a same-named row the user already had.
     */
    private suspend fun undoAddedItem(handle: UndoHandle.AddedItem): DispatchOutcome {
        val fill = checklistRepository.getFillById(handle.fillId)
            ?: return DispatchOutcome.NotFound("chat_undo_item_gone")
        if (fill.items.none { it.id == handle.fillItemId }) {
            // The user deleted the row by hand between the add and the Undo tap. Visible reply,
            // never a silent skip.
            return DispatchOutcome.NotFound("chat_undo_item_gone")
        }
        // An undone task must not ring later.
        fill.items.firstOrNull { it.id == handle.fillItemId }
            ?.let { reminderScheduler.cancelItemAlarms(handle.checklistId, fill.id, it) }
        // BY ID — never `!it.text.contains(handle.itemText)`. A text filter would also delete the
        // user's OWN same-named rows that existed before the chat touched the list: an undo that
        // destroys data it never created. The id guard above does NOT protect against that — it
        // passes, and the text filter then takes the extra rows with it.
        checklistRepository.updateFill(
            fill.copy(items = fill.items.filter { it.id != handle.fillItemId })
        )

        val checklist = checklistRepository.getChecklistById(handle.checklistId)
        if (checklist == null) {
            logger.warning(
                TAG,
                "undoAddedItem: checklist id=${handle.checklistId} is gone — fill row removed, template not reconciled",
            )
        } else {
            val remaining = checklist.items.filter { it.id != handle.templateItemId }
            if (remaining.size != checklist.items.size) {
                checklistRepository.updateChecklistTemplate(checklist.copy(items = remaining))
            }
        }

        return DispatchOutcome.Success(
            "chat_result_undone_add",
            listOf(handle.itemText),
            linkedChecklistId = handle.checklistId,
        )
    }

    /** Flips the row back to unchecked. No template write — the template carries no checked state. */
    private suspend fun undoCompletedItem(handle: UndoHandle.CompletedItem): DispatchOutcome {
        val fill = checklistRepository.getFillById(handle.fillId)
            ?: return DispatchOutcome.NotFound("chat_undo_item_gone")
        val item = fill.items.firstOrNull { it.id == handle.fillItemId }
            ?: return DispatchOutcome.NotFound("chat_undo_item_gone")
        val updated = reminderScheduler.applyItemCheck(
            checklistId = handle.checklistId,
            fillId = fill.id,
            item = item,
            checked = false,
            nowMillis = kotlin.time.Clock.System.now().toEpochMilliseconds(),
        )
        checklistRepository.updateFill(fill.copy(items = fill.items.map { if (it.id == item.id) updated else it }))
        return DispatchOutcome.Success(
            "chat_result_undone_complete",
            listOf(handle.itemText),
            linkedChecklistId = handle.checklistId,
        )
    }

    override suspend fun moveAddedItem(
        handle: UndoHandle.AddedItem,
        targetChecklistName: String,
    ): DispatchOutcome = runCatching {
        // ADD FIRST, then remove. If the remove half fails the user sees a duplicate they can
        // delete; the reverse order would silently drop the item on a failed add.
        val added = handleAddItem(
            ToolCall.AddItem(checklistHint = targetChecklistName, itemText = handle.itemText)
        )
        // Resolution failure (unknown / ambiguous list) → surface as-is, remove NOTHING.
        val addedSuccess = added as? DispatchOutcome.Success ?: return@runCatching added
        val newHandle = addedSuccess.undo as? UndoHandle.AddedItem

        val removed = undo(handle)
        if (removed !is DispatchOutcome.Success) {
            // Move already happened — report success, but this duplicate must be traceable.
            logger.error(
                TAG,
                "moveAddedItem: added '${handle.itemText}' to '$targetChecklistName' but could not " +
                    "remove the original from '${handle.checklistName}' — the item now exists twice",
            )
        }

        DispatchOutcome.Success(
            "chat_result_moved_to",
            listOf(handle.itemText, newHandle?.checklistName ?: targetChecklistName),
            linkedChecklistId = addedSuccess.linkedChecklistId,
            // Fresh handle → the item can be moved onwards (including back) from the new list.
            undo = newHandle,
        )
    }.getOrElse { e ->
        logger.error(TAG, "moveAddedItem failed", e)
        DispatchOutcome.NotFound("chat_dispatch_operation_failed", listOf(e.message ?: "unknown error"))
    }

    // ─── AddItem ──────────────────────────────────────────────────────────────

    private suspend fun handleAddItem(toolCall: ToolCall.AddItem): DispatchOutcome {
        val (checklist, fill) = resolveNewItemTarget(toolCall.checklistId, toolCall.checklistHint)
            ?: return resolveChecklistFailure(toolCall.checklistId, toolCall.checklistHint)
        val listName = shownName(checklist)

        // Create the template item first so the fill row can carry the stable templateItemId link.
        // Every other add path links them; without the link the row renders as an UNLINKED legacy row
        // and folder-mode dumps it at the bottom regardless of its template position — that mismatch
        // is what makes later-added items look like they "land in the middle".
        val weekday = checklist.weekdayForNewTask()
        val newTemplateItem = ChecklistItem(text = toolCall.itemText, checked = false, weekday = weekday)
        val newFillItem = ChecklistFillItem(
            text = toolCall.itemText,
            checked = false,
            weekday = weekday,
            templateItemId = newTemplateItem.id,
        )
        val updatedFill = fill.copy(items = fill.items + newFillItem)
        checklistRepository.updateFill(updatedFill)

        // Add item to template (dual-update as per CLAUDE.md)
        val updatedChecklist = checklist.copy(items = checklist.items + newTemplateItem)
        checklistRepository.updateChecklistTemplate(updatedChecklist)

        // Reversible → hand back the ids so the chat can offer "Undo" instead of asking first.
        val undo = UndoHandle.AddedItem(
            checklistId = checklist.id,
            checklistName = listName,
            fillId = fill.id,
            fillItemId = newFillItem.id,
            templateItemId = newTemplateItem.id,
            itemText = toolCall.itemText,
        )

        // Always names the list: the user who named none has to see where the item went.
        return DispatchOutcome.Success(
            "chat_dispatch_added_to",
            listOf(toolCall.itemText, listName),
            linkedChecklistId = checklist.id,
            undo = undo,
        )
    }

    // ─── DeleteItem ───────────────────────────────────────────────────────────

    private suspend fun handleDeleteItem(toolCall: ToolCall.DeleteItem): DispatchOutcome {
        val (checklist, fill) = resolveItemTarget(toolCall.checklistId, toolCall.checklistHint, toolCall.itemText)
            ?: return resolveChecklistFailure(toolCall.checklistId, toolCall.checklistHint)

        val matchingFillItem = fill.items.firstOrNull { it.text.contains(toolCall.itemText, ignoreCase = true) }
            ?: return DispatchOutcome.NotFound("chat_dispatch_item_not_found", listOf(toolCall.itemText, checklist.name))

        val updatedFill = fill.copy(items = fill.items.filter { it.id != matchingFillItem.id })
        checklistRepository.updateFill(updatedFill)

        // Mirror deletion in template
        val matchingTemplateItem = checklist.items.firstOrNull { it.text.contains(toolCall.itemText, ignoreCase = true) }
        if (matchingTemplateItem != null) {
            val updatedChecklist = checklist.copy(items = checklist.items.filter { it.id != matchingTemplateItem.id })
            checklistRepository.updateChecklistTemplate(updatedChecklist)
        }

        return DispatchOutcome.Success("chat_dispatch_deleted", listOf(matchingFillItem.text, checklist.name), linkedChecklistId = checklist.id)
    }

    // ─── CompleteItem ─────────────────────────────────────────────────────────

    private suspend fun handleCompleteItem(toolCall: ToolCall.CompleteItem): DispatchOutcome {
        val (checklist, fill) = resolveItemTarget(toolCall.checklistId, toolCall.checklistHint, toolCall.itemText)
            ?: return resolveChecklistFailure(toolCall.checklistId, toolCall.checklistHint)

        val matchingItem = fill.items.firstOrNull { it.text.contains(toolCall.itemText, ignoreCase = true) }
            ?: return DispatchOutcome.NotFound("chat_dispatch_item_not_found", listOf(toolCall.itemText, checklist.name))

        if (matchingItem.checked) {
            // Nothing changed → nothing to undo (an "Undo" chip here would uncheck an item the
            // user checked themselves earlier).
            return DispatchOutcome.Success("chat_dispatch_already_done", listOf(matchingItem.text), linkedChecklistId = checklist.id)
        }

        val checkedItem = reminderScheduler.applyItemCheck(
            checklistId = checklist.id,
            fillId = fill.id,
            item = matchingItem,
            checked = true,
            nowMillis = kotlin.time.Clock.System.now().toEpochMilliseconds(),
        )
        val updatedFill = fill.copy(items = fill.items.map { if (it.id == matchingItem.id) checkedItem else it })
        checklistRepository.updateFill(updatedFill)

        return DispatchOutcome.Success(
            "chat_dispatch_completed",
            listOf(matchingItem.text, checklist.name),
            linkedChecklistId = checklist.id,
            undo = UndoHandle.CompletedItem(
                checklistId = checklist.id,
                fillId = fill.id,
                fillItemId = matchingItem.id,
                itemText = matchingItem.text,
            ),
        )
    }

    // ─── CreateChecklist ──────────────────────────────────────────────────────

    /**
     * True when a FREE user already owns as many checklists as the free tier allows.
     *
     * The ceiling is read from Remote Config on every call — [RemoteConfigKeys.MAX_CHECKLISTS_FREE],
     * falling back to [RemoteConfigDefaults.MAX_CHECKLISTS_FREE] — so the console moves the chat's
     * limit together with every other surface. It must never become a compiled-in number again:
     * the client shipped a hard-coded 4 against a served 5, so the chat refused the very checklist
     * the Home screen offered a free slot for. The refusal is invisible in the purchase funnel —
     * this path returns `requires_premium` to the agent and surfaces a snackbar, it never opens the
     * paywall — so the only symptom was a user told to buy what they already had room for.
     *
     * This is ONE function for both create paths on purpose. The block used to be copy-pasted into
     * [handleCreateChecklist] and [handleCreateChecklistFromAttachment], and the copy is how the two
     * drifted apart — fixing one site would have left the other refusing.
     *
     * The rule itself (projects count, system Inbox excluded, against the RC ceiling) lives in
     * [ChecklistLimitGate], shared with the web app; this helper only supplies the premium flag.
     * Premium users have no ceiling and short-circuit before the count is read.
     */
    private suspend fun freeChecklistCeilingReached(): Boolean =
        checklistLimitGate.isFreeCeilingReached(isPremium = userDataRepository.getUserData().isPremium)

    private suspend fun handleCreateChecklist(toolCall: ToolCall.CreateChecklist): DispatchOutcome {
        // Premium gate: check if free user is at the RC-served checklist ceiling
        if (freeChecklistCeilingReached()) return DispatchOutcome.RequiresPremium

        val items = toolCall.initialItems.map { ChecklistItem(text = it, checked = false) }
        val newChecklist = Checklist(
            id = 0L,
            name = toolCall.name,
            items = items,
            separateCompleted = NEW_CHECKLIST_SEPARATE_COMPLETED,
        )
        val newChecklistId = checklistRepository.addChecklist(newChecklist)
        onChecklistCreated(newChecklistId, ChecklistSource.CHAT, items.size)

        return when (toolCall.initialItems.size) {
            0 -> DispatchOutcome.Success("chat_dispatch_created_empty", listOf(toolCall.name), linkedChecklistId = newChecklistId)
            1 -> DispatchOutcome.Success("chat_dispatch_created_with_one", listOf(toolCall.name), linkedChecklistId = newChecklistId)
            else -> DispatchOutcome.Success("chat_dispatch_created_with_many", listOf(toolCall.name, toolCall.initialItems.size.toString()), linkedChecklistId = newChecklistId)
        }
    }

    // ─── SetItemReminder ──────────────────────────────────────────────────────

    /**
     * True when a FREE user already has as many active reminders as the free tier allows, so [item]
     * may not get a new one. The ceiling is [RemoteConfigKeys.MAX_RECURRING_REMINDERS_FREE], read on
     * every call for the reason given on [freeChecklistCeilingReached].
     *
     * An item whose reminder can still ring is already counted: a new time for it takes no extra place.
     */
    private suspend fun freeReminderCeilingReached(item: ChecklistFillItem, nowMillis: Long): Boolean =
        reminderLimitGate.isAtLimit(
            isPremium = userDataRepository.getUserData().isPremium,
            targetAlreadyHasReminder = item.isReminderActive(nowMillis),
        )

    private suspend fun handleSetItemReminder(toolCall: ToolCall.SetItemReminder): DispatchOutcome {
        val (checklist, fill) = resolveItemTarget(toolCall.checklistId, toolCall.checklistHint, toolCall.itemText)
            ?: return resolveChecklistFailure(toolCall.checklistId, toolCall.checklistHint)

        // An open item first: a done one with the same name never rings.
        val matches = fill.items.filter { it.text.contains(toolCall.itemText, ignoreCase = true) }
        // A named row that is gone is "not found": a task with a similar text must not get its date.
        val rowId = toolCall.fillItemId
        val matchingItem = (
            if (rowId != null) {
                fill.items.firstOrNull { it.id == rowId }
            } else {
                matches.firstOrNull { !it.checked } ?: matches.firstOrNull()
            }
            )
            ?: return DispatchOutcome.NotFound("chat_dispatch_item_not_found", listOf(toolCall.itemText, checklist.name))

        // An alarm for a moment that has passed rings at once, so refuse, as every reminder editor does.
        val now = kotlin.time.Clock.System.now().toEpochMilliseconds()
        if (toolCall.at <= now) {
            return DispatchOutcome.NotFound("chat_dispatch_operation_failed", listOf(reminderInPastText()))
        }

        if (matchingItem.checked) {
            // A done item never rings. The answer says that nothing changed, so its own repeat stays too.
            return DispatchOutcome.Success(
                "chat_dispatch_already_done",
                listOf(matchingItem.text),
                linkedChecklistId = checklist.id,
            )
        }

        if (freeReminderCeilingReached(matchingItem, now)) return DispatchOutcome.RequiresPremium

        // As in the item sheet: a one-time reminder replaces what the item had, repeat included, and
        // clearing turns the item's alarm back on, because the user has just asked to be reminded.
        reminderCoordinator.setItemReminder(
            checklistId = checklist.id,
            fill = fill,
            item = matchingItem,
            reminderAt = toolCall.at,
            repeatRule = null,
            repeatTimeOfDayMinutes = null,
            fullScreen = matchingItem.reminderFullScreen,
        )
        askForNotificationsIfOff()

        return DispatchOutcome.Success(
            "chat_dispatch_reminder_set",
            listOf(matchingItem.text, dateFormatter.formatDateTime(toolCall.at)),
            linkedChecklistId = checklist.id,
        )
    }

    /** A reminder was armed that the system will not show: let the app ask, if it is on screen. */
    private fun askForNotificationsIfOff() {
        if (!reminderScheduler.areNotificationsEnabled()) reminderPermissionRequests.request()
    }

    // ─── MoveAllReminders ─────────────────────────────────────────────────────

    /**
     * Moves every one-time reminder of the day, of lists and of undone tasks, together with its alarm.
     * Covers the Inbox too: Today shows its tasks, and no list is named here. A repeat stays, it has a
     * schedule rather than a date. The time of day stays too ([shiftReminderToDay]).
     * No free-limit check on purpose: a move creates no new reminders.
     */
    private suspend fun handleMoveAllReminders(toolCall: ToolCall.MoveAllReminders): DispatchOutcome {
        val day = toolCall.fromDayStartMs..toolCall.fromDayEndMs
        val timeZone = TimeZone.currentSystemDefault()
        fun moved(at: Long) = shiftReminderToDay(at, toolCall.fromDayStartMs, toolCall.toDayStartMs, timeZone)
        val now = kotlin.time.Clock.System.now().toEpochMilliseconds()
        var movedCount = 0
        var armedAny = false

        for (checklist in checklistRepository.checklists.first()) {
            checklist.reminderAt?.takeIf { it in day }?.let { reminderAt ->
                val movedTo = moved(reminderAt)
                checklistRepository.setReminder(checklist.id, movedTo)
                reminderScheduler.cancelReminder(checklist.id)
                if (movedTo > now) {
                    reminderScheduler.scheduleReminder(checklist.id, movedTo)
                    armedAny = true
                }
                movedCount++
            }

            val fill = checklistRepository.getDefaultFillOneShot(checklist.id) ?: continue
            val movedItems = fill.items
                .filter { item -> !item.checked && item.reminderAt?.let { it in day } == true }
                .associate { item -> item.id to item.withReminderAt(item.reminderAt?.let(::moved)) }
            if (movedItems.isEmpty()) continue
            checklistRepository.updateFill(fill.copy(items = fill.items.map { movedItems[it.id] ?: it }))
            for (item in movedItems.values) {
                // The one-shot only: a repeat on the same item keeps its own alarm.
                reminderScheduler.cancelItemReminder(checklist.id, fill.id, item.id)
                val movedTo = item.reminderAt ?: continue
                if (item.alarmEnabled && movedTo > now) {
                    reminderScheduler.scheduleItemReminder(checklist.id, fill.id, item.id, movedTo)
                    armedAny = true
                }
            }
            movedCount += movedItems.size
        }
        if (armedAny) askForNotificationsIfOff()

        val targetDay = dateFormatter.formatDay(toolCall.toDayStartMs)
        return when (movedCount) {
            0 -> DispatchOutcome.NotFound(
                "chat_dispatch_no_reminders_on_day",
                listOf(dateFormatter.formatDay(toolCall.fromDayStartMs)),
            )
            1 -> DispatchOutcome.Success("chat_dispatch_moved_one", listOf(targetDay))
            else -> DispatchOutcome.Success("chat_dispatch_moved_many", listOf(movedCount.toString(), targetDay))
        }
    }

    // ─── FindItemsQuery ───────────────────────────────────────────────────────

    private suspend fun handleFind(toolCall: ToolCall.FindItemsQuery): DispatchOutcome {
        if (toolCall.query.isBlank()) {
            return DispatchOutcome.NotFound("chat_dispatch_find_blank", emptyList())
        }

        val allChecklists = checklistRepository.projects.first()
        val results = mutableListOf<Pair<String, String>>() // (checklistName, itemText)

        for (checklist in allChecklists) {
            for (item in checklist.items) {
                if (item.text.contains(toolCall.query, ignoreCase = true)) {
                    results.add(checklist.name to item.text)
                    if (results.size >= MAX_FIND_RESULTS) break
                }
            }
            if (results.size >= MAX_FIND_RESULTS) break
        }

        return if (results.isEmpty()) {
            DispatchOutcome.NotFound("chat_dispatch_find_no_match", listOf(toolCall.query))
        } else {
            val summary = results.take(5).joinToString("; ") { (list, item) -> "«$item» in $list" }
            val suffix = if (results.size > 5) " (+${results.size - 5} more)" else ""
            DispatchOutcome.Success("chat_dispatch_find_success", listOf(results.size.toString(), "$summary$suffix"))
        }
    }

    // ─── CreateChecklistFromAttachment ───────────────────────────────────────

    /**
     * Routes attachment(s) through the [AiAnalyzer] service (same path as "Create via AI")
     * and creates a new checklist from the extracted items.
     *
     * Premium gate: same as [handleCreateChecklist] — both share [freeChecklistCeilingReached],
     * which reads the free ceiling from Remote Config. The gate deliberately runs BEFORE
     * [AiAnalyzer.analyze]: a refused create must not spend an AI call (and the credits with it).
     * Credits gate: server-side. The Cloud Function (analyze_and_fill_checklist /
     * generate_checklist) atomically deducts credits inside a Firestore transaction
     * and returns the updated balance in the response.
     */
    private suspend fun handleCreateChecklistFromAttachment(
        toolCall: ToolCall.CreateChecklistFromAttachment,
    ): DispatchOutcome {
        // Premium gate — before any AI call, so a refusal never burns credits
        if (freeChecklistCeilingReached()) return DispatchOutcome.RequiresPremium

        if (toolCall.attachments.isEmpty()) {
            return DispatchOutcome.NotFound("chat_attach_no_files", emptyList())
        }

        // Use the first attachment to drive the analysis (multi-attachment support is
        // straightforward but Gemini API takes one primary input per call; Phase 3
        // can fan-out and merge results if needed).
        val primary = toolCall.attachments.first()
        val inputData = chatAttachmentToAnalyzeInput(primary)
            ?: return DispatchOutcome.NotFound("chat_attach_unsupported_type", listOf(primary.mimeType))

        logger.debug(TAG, "CreateChecklistFromAttachment: analyzing ${primary.fileName} via AiAnalyzer service")
        val result = aiAnalyzer.analyze(inputData, targetChecklist = null)

        return result.fold(
            onSuccess = { analyzeResult ->
                if (analyzeResult.suggestedItems.isEmpty()) {
                    return DispatchOutcome.NotFound("chat_attach_analyze_empty", listOf(primary.fileName))
                }
                val items = analyzeResult.suggestedItems.map {
                    ChecklistItem(text = it.text, checked = false)
                }
                // Derive checklist name from the file name (strip extension)
                val checklistName = primary.fileName
                    .substringBeforeLast('.')
                    .trim()
                    .ifBlank { primary.fileName }

                val newChecklist = Checklist(
                    id = 0L,
                    name = checklistName,
                    items = items,
                    separateCompleted = NEW_CHECKLIST_SEPARATE_COMPLETED,
                )
                val newId = checklistRepository.addChecklist(newChecklist)
                onChecklistCreated(newId, ChecklistSource.ATTACHMENT, items.size)
                logger.info(TAG, "CreateChecklistFromAttachment: created checklist '$checklistName' id=$newId items=${items.size}")
                DispatchOutcome.Success(
                    "chat_dispatch_created_from_attachment",
                    listOf(checklistName, items.size.toString()),
                    linkedChecklistId = newId,
                )
            },
            onFailure = { e ->
                if (e is AiAnalyzeError.NothingFound) {
                    // The repository reports "nothing to turn into a checklist" as a typed failure
                    // (server 422, or an old server's empty success): same answer as the empty branch.
                    logger.warning(TAG, "CreateChecklistFromAttachment: nothing found in ${primary.fileName}")
                    return DispatchOutcome.NotFound("chat_attach_analyze_empty", listOf(primary.fileName))
                }
                logger.error(TAG, "CreateChecklistFromAttachment: analyze failed — ${e.message}", e)
                DispatchOutcome.NotFound("chat_attach_analyze_failed", listOf(primary.fileName))
            },
        )
    }

    // ─── AttachToItem ─────────────────────────────────────────────────────────

    /**
     * Stores attachment files via [AttachmentStoragePort] and appends them to the
     * matching [ChecklistFillItem.attachments] list.
     *
     * Free tier: the Remote Config quota `max_attachments_per_item_free` via [AttachmentLimitGate] —
     * the same rule as the item sheets (it was a hardcoded 3 until 2026-12-11). Premium: unlimited.
     *
     * File-first cleanup order (item-attachments solution principle): if DB write fails
     * after files are stored, the stored files become orphans — acceptable (next cleanup
     * cycle handles them). The reverse (DB written, file never stored) silently breaks
     * the attachment path in the UI — worse UX.
     */
    private suspend fun handleAttachToItem(toolCall: ToolCall.AttachToItem): DispatchOutcome {
        if (toolCall.attachments.isEmpty()) {
            return DispatchOutcome.NotFound("chat_attach_no_files", emptyList())
        }

        val (checklist, fill) = resolveItemTarget(toolCall.checklistId, toolCall.checklistHint, toolCall.itemText)
            ?: return resolveChecklistFailure(toolCall.checklistId, toolCall.checklistHint)

        // Item disambiguation — must produce exactly 1 match (AmbiguousMatch if >1)
        val matches = fill.items.filter {
            it.text.contains(toolCall.itemText, ignoreCase = true)
        }
        val matchingItem = when {
            matches.isEmpty() -> return DispatchOutcome.NotFound(
                "chat_dispatch_item_not_found",
                listOf(toolCall.itemText, checklist.name),
            )
            matches.size > 1 -> return DispatchOutcome.AmbiguousMatch(
                matches.take(MAX_AMBIGUOUS_CANDIDATES).map { it.text },
            )
            else -> matches.first()
        }

        // Free-tier attachment quota check
        val userData = userDataRepository.getUserData()
        val existingCount = matchingItem.attachments.size
        if (!attachmentLimitGate.canAdd(isPremium = userData.isPremium, currentCount = existingCount)) {
            return DispatchOutcome.RequiresPremium
        }

        // Store files (file-first order)
        val storedAttachments = mutableListOf<Attachment>()
        for (chatAttachment in toolCall.attachments) {
            val stored = runCatching {
                attachmentStorage.storeAttachment(
                    sourcePath = chatAttachment.sourcePath,
                    fillId = fill.id,
                    itemId = matchingItem.id,
                    attachmentId = generateAttachmentId(),
                    originalFileName = chatAttachment.fileName,
                )
            }.getOrNull()

            if (stored == null) {
                logger.warning(TAG, "AttachToItem: failed to store ${chatAttachment.fileName}, skipping")
                continue
            }

            val (w, h) = runCatching {
                attachmentStorage.probeImage(stored, chatAttachment.mimeType)
            }.getOrDefault(Pair(null, null))

            storedAttachments.add(
                Attachment(
                    id = Attachment.generateId(),
                    path = stored,
                    fileName = chatAttachment.fileName,
                    mimeType = chatAttachment.mimeType,
                    sizeBytes = chatAttachment.sizeBytes,
                    createdAt = kotlin.time.Clock.System.now().toEpochMilliseconds(),
                    width = w,
                    height = h,
                )
            )
        }

        if (storedAttachments.isEmpty()) {
            return DispatchOutcome.NotFound("chat_attach_store_failed", listOf(toolCall.attachments.first().fileName))
        }

        // Append to fill item (immutable update via withAttachments helper)
        val updatedItem = matchingItem.withAttachments(
            matchingItem.attachments + storedAttachments
        )
        val updatedFill = fill.copy(
            items = fill.items.map { if (it.id == matchingItem.id) updatedItem else it }
        )
        checklistRepository.updateFill(updatedFill)

        logger.info(TAG, "AttachToItem: attached ${storedAttachments.size} file(s) to '${matchingItem.text}' in '${checklist.name}'")

        return if (storedAttachments.size == 1) {
            DispatchOutcome.Success(
                "chat_dispatch_attached_one",
                listOf(storedAttachments.first().fileName, matchingItem.text, checklist.name),
                linkedChecklistId = checklist.id,
            )
        } else {
            DispatchOutcome.Success(
                "chat_dispatch_attached_many",
                listOf(storedAttachments.size.toString(), matchingItem.text, checklist.name),
                linkedChecklistId = checklist.id,
            )
        }
    }

    // ─── AddItems ─────────────────────────────────────────────────────────────

    private suspend fun handleAddItems(toolCall: ToolCall.AddItems): DispatchOutcome {
        if (toolCall.itemTexts.isEmpty()) {
            return DispatchOutcome.NotFound("chat_dispatch_add_empty", emptyList())
        }

        val (checklist, fill) = resolveNewItemTarget(toolCall.checklistId, toolCall.checklistHint)
            ?: return resolveChecklistFailure(toolCall.checklistId, toolCall.checklistHint)

        // Pair each template item with its fill row via templateItemId (see handleAddItem note) so the
        // rows are never unlinked legacy rows that folder-mode would dump at the bottom.
        val weekday = checklist.weekdayForNewTask()
        val newTemplateItems = toolCall.itemTexts.map { ChecklistItem(text = it, checked = false, weekday = weekday) }
        val newFillItems = newTemplateItems.map {
            ChecklistFillItem(text = it.text, checked = false, weekday = weekday, templateItemId = it.id)
        }
        val updatedFill = fill.copy(items = fill.items + newFillItems)
        checklistRepository.updateFill(updatedFill)

        val updatedChecklist = checklist.copy(items = checklist.items + newTemplateItems)
        checklistRepository.updateChecklistTemplate(updatedChecklist)

        return DispatchOutcome.Success(
            "chat_dispatch_added_many_to",
            listOf(toolCall.itemTexts.size.toString(), shownName(checklist)),
            linkedChecklistId = checklist.id,
        )
    }

    // ─── ReadChecklist ────────────────────────────────────────────────────────

    private suspend fun handleReadChecklist(toolCall: ToolCall.ReadChecklist): DispatchOutcome {
        // The model only ever sends a NAME (it knows no local row ids). [checklistId] is the
        // client's screen context, filled in by applyContextChecklist when the model named no
        // other list — that is what lets "what is in my inbox?" read a row `projects` hides.
        val (checklist, fill) = resolveChecklistAndFill(id = toolCall.checklistId, hint = toolCall.name)
            ?: return resolveChecklistFailure(id = toolCall.checklistId, hint = toolCall.name)

        val items = fill.items.map { item ->
            ReadChecklistItem(text = item.text, checked = item.checked)
        }
        return DispatchOutcome.ChecklistContent(
            checklistName = checklist.name,
            items = items,
            checklistId = checklist.id,
        )
    }

    // ─── RenameChecklist ──────────────────────────────────────────────────────

    private suspend fun handleRenameChecklist(toolCall: ToolCall.RenameChecklist): DispatchOutcome {
        val allChecklists = checklistRepository.projects.first()
        val matches = allChecklists.matchingName(toolCall.checklistHint)
        val checklist = when {
            matches.isEmpty() -> return DispatchOutcome.NotFound(
                "chat_dispatch_no_checklist_match",
                listOf(toolCall.checklistHint),
            )
            matches.size == 1 -> matches.first()
            else -> return DispatchOutcome.AmbiguousMatch(matches.take(MAX_AMBIGUOUS_CANDIDATES).map { it.name })
        }

        val oldName = checklist.name
        checklistRepository.updateChecklistTemplate(checklist.copy(name = toolCall.newName))

        return DispatchOutcome.Success(
            "chat_dispatch_renamed",
            listOf(oldName, toolCall.newName),
            linkedChecklistId = checklist.id,
        )
    }

    // ─── ClearCompleted ───────────────────────────────────────────────────────

    /**
     * Bulk-clears the checked items of one checklist. Resolves the target with the same id-first,
     * name-fallback strategy the item tools use (see [resolveChecklistAndFill]); only the target is
     * resolved here — the repository re-loads and does the fill+template dual-write authoritatively.
     *
     * Ambiguity routes to the which-list picker, never a prose question:
     * - hint matches >1 list → [DispatchOutcome.AmbiguousMatch].
     * - no target and ≥2 lists exist → also [DispatchOutcome.AmbiguousMatch]. Unlike add/delete
     *   (which default to the sole/active list), a bulk clear is destructive enough that it never
     *   guesses across several lists.
     *
     * Zero checked items is a friendly Success ("nothing to remove"), not an error — the user asked
     * for a valid operation that happened to have no effect.
     */
    private suspend fun handleClearCompleted(toolCall: ToolCall.ClearCompleted): DispatchOutcome {
        // Same pool rule as [resolveChecklistAndFill]: an id (screen context / tapped chip) may
        // reach the system Inbox, a NAME may not. Without this, "clear the done ones" on the Inbox
        // tab would fail on a screen whose own overflow menu offers exactly that action.
        val allChecklists = resolutionPool(toolCall.checklistId)
        if (allChecklists.isEmpty()) {
            return DispatchOutcome.NotFound("chat_dispatch_no_checklists", emptyList())
        }

        val hint = toolCall.checklistHint
        val checklist = when {
            // Exact target (a tapped which-list chip) — resolve by id or fail; never degrade to name.
            toolCall.checklistId != null ->
                allChecklists.firstOrNull { it.id == toolCall.checklistId }
                    ?: return resolveChecklistFailure(toolCall.checklistId, hint)

            // Server-built call → fuzzy name match; 0 → not found, 1 → proceed, >1 → picker.
            hint != null -> {
                val matches = allChecklists.matchingName(hint)
                when {
                    matches.isEmpty() ->
                        return DispatchOutcome.NotFound("chat_dispatch_no_checklist_match", listOf(hint))
                    matches.size > 1 ->
                        return DispatchOutcome.AmbiguousMatch(matches.take(MAX_AMBIGUOUS_CANDIDATES).map { it.name })
                    else -> matches.first()
                }
            }

            // No target: 1 list → clear it; ≥2 → ask which, never guess for a bulk delete.
            else -> allChecklists.singleOrNull()
                ?: return DispatchOutcome.AmbiguousMatch(allChecklists.take(MAX_AMBIGUOUS_CANDIDATES).map { it.name })
        }

        val removed = checklistRepository.deleteCompletedItems(checklist.id)
        return if (removed == 0) {
            DispatchOutcome.Success(
                "chat_dispatch_no_completed_items",
                listOf(checklist.name),
                linkedChecklistId = checklist.id,
            )
        } else {
            DispatchOutcome.Success(
                "chat_dispatch_completed_items_removed",
                listOf(removed.toString(), checklist.name),
                linkedChecklistId = checklist.id,
            )
        }
    }

    // ─── MoveItem ─────────────────────────────────────────────────────────────

    /**
     * Moves ONE item between lists, keeping its text and done state — the tool behind
     * "sort my inbox into projects".
     *
     * Resolution is asymmetric by design:
     * - the SOURCE goes through [resolveChecklistAndFill], so the client's screen-context id may
     *   reach the system Inbox (that is the whole point of the tool);
     * - the DESTINATION is name-only, so it resolves against `projects` and a move can never land
     *   IN the Inbox — filing INTO quick-capture is not a thing the user ever asks for.
     *
     * Write order is destination-first: if the source removal fails the user sees a duplicate they
     * can delete, whereas the reverse order would silently lose the item (same rule as
     * [moveAddedItem]).
     *
     * CHECK order is the opposite of write order: the item must be found before any outcome is
     * returned, including the "already in that list" one.
     */
    private suspend fun handleMoveItem(toolCall: ToolCall.MoveItem): DispatchOutcome {
        val (source, sourceFill) =
            resolveItemTarget(toolCall.fromChecklistId, toolCall.fromChecklistHint, toolCall.itemText)
            ?: return resolveChecklistFailure(toolCall.fromChecklistId, toolCall.fromChecklistHint)

        val (target, targetFill) = resolveChecklistAndFill(id = null, hint = toolCall.toChecklistHint)
            ?: return resolveChecklistFailure(id = null, hint = toolCall.toChecklistHint)

        // EXISTENCE FIRST, same-list second. The reverse order reported "it is already in
        // Errands" for an item that exists in no list at all — a success the model relays to the
        // user as a fact about their data.
        val item = sourceFill.items.firstOrNull { it.text.contains(toolCall.itemText, ignoreCase = true) }
            ?: return DispatchOutcome.NotFound(
                "chat_dispatch_item_not_found",
                listOf(toolCall.itemText, source.name),
            )

        if (target.id == source.id) {
            return DispatchOutcome.Success(
                "chat_dispatch_move_same_list",
                listOf(item.text, target.name),
                linkedChecklistId = target.id,
            )
        }

        // A per-item alarm is keyed (checklistId, fillId, itemId) and this move does not re-arm it, so
        // a moved reminder would fire against a fill row that no longer exists — and attachments are
        // stored per fill item too. Refuse LOUDLY with the item named instead of moving and dropping
        // them silently. A reminder that can no longer ring is just a date and moves along below.
        val now = kotlin.time.Clock.System.now().toEpochMilliseconds()
        if (item.isReminderActive(now) || item.attachments.isNotEmpty()) {
            return DispatchOutcome.NotFound("chat_dispatch_move_blocked", listOf(item.text))
        }

        // Template + fill in lockstep with a fresh templateItemId link — an unlinked fill row is
        // what makes later items "land in the middle" in folder mode (see handleAddItem).
        val weekday = item.weekday ?: target.weekdayForNewTask()
        val newTemplateItem = ChecklistItem(text = item.text, checked = item.checked, weekday = weekday)
        val newFillItem = ChecklistFillItem(
            text = item.text,
            checked = item.checked,
            note = item.note,
            weekday = weekday,
            priority = item.priority,
            templateItemId = newTemplateItem.id,
            // A move is not a new tick: a checked item keeps the time it was completed.
            completedAt = item.completedAt,
        ).withReminderFrom(item)
        checklistRepository.updateFill(targetFill.copy(items = targetFill.items + newFillItem))
        checklistRepository.updateChecklistTemplate(target.copy(items = target.items + newTemplateItem))

        // Remove from the source only after the destination write succeeded.
        checklistRepository.updateFill(sourceFill.copy(items = sourceFill.items.filter { it.id != item.id }))
        // Prefer the stable template link; fall back to text for legacy unlinked rows.
        val sourceTemplateItem = source.items.firstOrNull { it.id == item.templateItemId }
            ?: source.items.firstOrNull { it.text.contains(toolCall.itemText, ignoreCase = true) }
        if (sourceTemplateItem != null) {
            checklistRepository.updateChecklistTemplate(
                source.copy(items = source.items.filter { it.id != sourceTemplateItem.id })
            )
        } else {
            logger.warning(
                TAG,
                "handleMoveItem: no template row matched '${item.text}' in '${source.name}' — " +
                    "the fill row moved but the template keeps a stale entry",
            )
        }

        return DispatchOutcome.Success(
            "chat_dispatch_moved_item",
            listOf(item.text, target.name),
            linkedChecklistId = target.id,
        )
    }

    // ─── Attachment helpers ───────────────────────────────────────────────────

    /**
     * Converts a [ChatAttachment] to the appropriate [AnalyzeInputData] variant.
     * Returns null for unknown / unsupported MIME types.
     */
    private fun chatAttachmentToAnalyzeInput(attachment: ChatAttachment): AnalyzeInputData? =
        when (mimeTypeToAttachmentSource(attachment.mimeType)) {
            AttachmentSource.Image -> AnalyzeInputData.Photo(
                filePath = attachment.sourcePath,
                mimeType = attachment.mimeType,
            )
            AttachmentSource.Pdf -> AnalyzeInputData.PdfDocument(
                filePath = attachment.sourcePath,
                fileName = attachment.fileName,
            )
            AttachmentSource.Text -> AnalyzeInputData.TextFile(
                filePath = attachment.sourcePath,
            )
            AttachmentSource.Audio -> AnalyzeInputData.Audio(
                filePath = attachment.sourcePath,
                mimeType = attachment.mimeType,
            )
            null -> null
        }

    private fun generateAttachmentId(): String =
        "chat_attach_${kotlin.time.Clock.System.now().toEpochMilliseconds()}_${(0..99999).random()}"

    // ─── Activation funnel ────────────────────────────────────────────────────

    /**
     * The single post-create hook for every checklist this dispatcher persists.
     *
     * Analytics + the activation funnel are folded into ONE call on purpose: they used to be two
     * independent concerns and only [notifyActivation] was ever wired here, so both chat creation
     * paths — including the flagship `create_checklist` tool call — were completely absent from
     * `checklist_created`. Binding them together means a future create path cannot pick up the
     * activation funnel while silently skipping the create funnel.
     *
     * Fire-and-report: an analytics failure must never turn a successful create into an error, so
     * the tracker call is guarded and only logged (the checklist IS created either way).
     */
    private suspend fun onChecklistCreated(checklistId: Long, source: ChecklistSource, itemCount: Int) {
        runCatching {
            analyticsTracker.event(
                AnalyticsEvents.Checklist.CREATED,
                mapOf(
                    AnalyticsParams.SOURCE to source.wire,
                    AnalyticsParams.CHECKLIST_ID to checklistId,
                    AnalyticsParams.ITEM_COUNT to itemCount,
                ),
            )
        }.onFailure { e ->
            logger.warning(TAG, "checklist_created (source=${source.wire}) not reported: ${e.message}")
        }
        notifyActivation(checklistId)
    }

    private suspend fun notifyActivation(checklistId: Long) {
        activationCoordinator.onAiChecklistCreated(checklistId)
    }

    // ─── Resolution helpers ───────────────────────────────────────────────────

    /**
     * The rows a target may resolve against.
     *
     * NAME and default resolution stay on `projects`: the model must never be able to *name* its
     * way into the system Inbox (see the class note above — pickers, the free-tier count, MCP and
     * the widget all agree the Inbox is not a project).
     *
     * An ID is a different promise. It can only come from the CLIENT — a which-list chip the user
     * tapped, the remembered default, or the screen the dock is open over — and on the v2 Inbox /
     * day tabs that screen IS the Inbox. Refusing it there would make "add milk" on the Inbox
     * screen land in some other list, which is the exact bug the id path exists to prevent.
     *
     * [resolveChecklistAndFill] and [resolveChecklistFailure] MUST agree on this pool: their KDoc
     * already binds them to the same arguments, and a pool mismatch would make a resolvable id
     * report "no checklists".
     */
    private suspend fun resolutionPool(id: Long?): List<Checklist> =
        if (id != null) checklistRepository.checklists.first() else checklistRepository.projects.first()

    /**
     * Resolves a tool call's target to a (Checklist, ChecklistFill) pair.
     * Returns null on failure — call [resolveChecklistFailure] with the SAME arguments to
     * turn that null into the [DispatchOutcome] explaining it.
     *
     * Precedence is [id] → [hint] → default, and the first step is not a preference but a
     * guarantee: when [id] is set the caller has already decided WHICH list it means (the
     * user tapped its chip, or it is their remembered default, or it is the list open behind
     * the dock), so no amount of name similarity may override it.
     *
     * **A missed [id] never retries by name.** If the row is gone — deleted between building
     * the chip and tapping it — this returns null and the caller reports it. Retrying by name
     * would silently hand the write to a same-named neighbour, which is the entire failure ids
     * exist to prevent (same reasoning as [UndoHandle], which is id-only for the identical
     * reason on the rollback side).
     */
    private suspend fun resolveChecklistAndFill(id: Long?, hint: String?): Pair<Checklist, ChecklistFill>? {
        val allChecklists = resolutionPool(id)
        if (allChecklists.isEmpty()) return null

        val checklist = when {
            // Exact target — resolve by id or fail; NEVER degrade to the name path below.
            id != null -> allChecklists.firstOrNull { it.id == id }
            // Server-built call (Layer 2/3 knows names, not row ids) → name match.
            // 0 → not found, >1 → ambiguous. resolveChecklistFailure tells them apart.
            hint != null -> allChecklists.matchingName(hint).singleOrNull()
            // No target at all → the active/default list.
            else -> allChecklists.firstOrNull()
        } ?: return null

        val fill = checklistRepository.getDefaultFillOneShot(checklist.id) ?: return null
        return checklist to fill
    }

    /** Where new items go: the named list, or the system Inbox when the call names none. */
    private suspend fun resolveNewItemTarget(id: Long?, hint: String?): Pair<Checklist, ChecklistFill>? {
        if (id != null || hint != null) return resolveChecklistAndFill(id, hint)
        // The use case has logged the cause; the dispatch turns this into a visible failure reply.
        val inboxId = checklistRepository.observeInbox().first()?.id
            ?: checkNotNull(ensureInbox(inboxName())) { "Inbox unavailable" }
        return resolveChecklistAndFill(inboxId, null)
    }

    /**
     * Where an existing item is looked for. With no list named: the Inbox (new items with no list
     * land there), else the first list; the Inbox is not created for a lookup.
     */
    private suspend fun resolveItemTarget(
        id: Long?,
        hint: String?,
        itemText: String,
    ): Pair<Checklist, ChecklistFill>? {
        if (id != null || hint != null) return resolveChecklistAndFill(id, hint)
        val inbox = checklistRepository.observeInbox().first()?.let { resolveChecklistAndFill(it.id, null) }
        val firstList = resolveChecklistAndFill(null, null)
        return listOfNotNull(inbox, firstList)
            .firstOrNull { (_, fill) -> fill.items.any { it.text.contains(itemText, ignoreCase = true) } }
            ?: firstList
            ?: inbox
    }

    private suspend fun shownName(checklist: Checklist): String =
        if (checklist.isInbox) checklist.displayName(inboxName()) else checklist.name

    /**
     * Returns the appropriate [DispatchOutcome] when [resolveChecklistAndFill] returns null.
     * Must be called with the same [id] / [hint] the resolve was attempted with.
     */
    private suspend fun resolveChecklistFailure(id: Long?, hint: String?): DispatchOutcome {
        val allChecklists = resolutionPool(id)

        if (id != null) {
            val byId = allChecklists.firstOrNull { it.id == id }
            // The id resolved, so the only way to get here is a failed fill load.
            if (byId != null) {
                return DispatchOutcome.NotFound("chat_dispatch_fill_load_failed", listOf(byId.name))
            }
            // The list is gone. Report it by the name we captured with the id — deliberately NOT
            // an AmbiguousMatch over same-named survivors: re-asking "which Shopping?" after the
            // user already answered that question is how the picker loops.
            return if (hint != null) {
                DispatchOutcome.NotFound("chat_dispatch_no_checklist_match", listOf(hint))
            } else {
                DispatchOutcome.NotFound("chat_dispatch_no_checklists", emptyList())
            }
        }

        if (hint == null) {
            return DispatchOutcome.NotFound("chat_dispatch_no_checklists", emptyList())
        }

        val matches = allChecklists.matchingName(hint)
        return when {
            matches.isEmpty() -> DispatchOutcome.NotFound("chat_dispatch_no_checklist_match", listOf(hint))
            matches.size > 1 -> DispatchOutcome.AmbiguousMatch(matches.take(MAX_AMBIGUOUS_CANDIDATES).map { it.name })
            else -> DispatchOutcome.NotFound("chat_dispatch_fill_load_failed", listOf(matches.first().name))
        }
    }

}

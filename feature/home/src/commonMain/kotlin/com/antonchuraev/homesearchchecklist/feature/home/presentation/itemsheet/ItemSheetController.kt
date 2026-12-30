package com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.attachment_deleted_snackbar
import aichecklists.core.designsystem.generated.resources.attachment_load_error
import aichecklists.core.designsystem.generated.resources.attachment_size_too_large_snackbar
import aichecklists.core.designsystem.generated.resources.calendar_app_not_found
import aichecklists.core.designsystem.generated.resources.inbox_reminder_permission_denied
import aichecklists.core.designsystem.generated.resources.inbox_reminder_time_in_past
import aichecklists.core.designsystem.generated.resources.inbox_task_delete_failed
import aichecklists.core.designsystem.generated.resources.inbox_task_deleted_message
import aichecklists.core.designsystem.generated.resources.inbox_task_update_failed
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentStoragePort
import com.antonchuraev.homesearchchecklist.core.common.api.currentTimeMillis
import com.antonchuraev.homesearchchecklist.core.common.api.notificationPermissionRequested
import com.antonchuraev.homesearchchecklist.core.common.api.notificationPermissionResult
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.calendar.CalendarEventLauncher
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.calendar.buildCalendarEvent
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Attachment
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.isReminderActive
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder.ReminderCoordinator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.countRemindersUnderFreeLimit
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ItemReminderWriter
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.PendingRepeatConfig
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderTab
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.repeatSeedOf
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.ChecklistDetailViewModel
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.resolveAttachmentLocalPath
import com.antonchuraev.homesearchchecklist.feature.home.presentation.exactalarm.ExactAlarmAsk
import com.antonchuraev.homesearchchecklist.feature.home.presentation.fullscreen.FullScreenAsk
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxCustomPickerUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxItemReminderUi
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.gate.AttachmentLimitGate
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.UserLimits
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.canAddReminder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.StringResource
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * The stored row an item sheet points at, as its host currently holds it.
 *
 * @property fillId the fill the item lives in; `null` = the checklist's DEFAULT fill (the Inbox pager
 *   only ever shows default fills). The desk passes the real id: a bound tile can show another fill.
 */
internal data class ItemSheetRow(
    val checklistId: Long,
    val fillId: Long?,
    val item: ChecklistFillItem,
)

/**
 * Per-host wiring of the shared sheet: log tag, analytics and paywall attribution.
 *
 * @property analyticsSource `source` on `item_reminder_set` / `_removed`, `item_text_edited`,
 *   `add_to_calendar` and `attachment_added`.
 * @property permissionSource `source` on `notification_permission_requested` / `_result`.
 * @property deletedEvent fired after a successful delete; `null` = the host has no delete event.
 */
internal class ItemSheetHostConfig(
    val tag: String,
    val analyticsSource: String,
    val permissionSource: String,
    val deletedEvent: String?,
)

/**
 * Everything about the open item sheet and the surfaces it raises, held as ONE value.
 *
 * The v1 sheet opens five more surfaces (reminder, note, custom picker, permission sheet, attachment
 * viewer) and every one of them is meaningless while no sheet is open. Sibling flows would make
 * "reminder tab selected with no sheet" representable and reachable through any missed transition.
 */
internal data class ItemSheetState(
    val taskId: String? = null,
    val movePickerOpen: Boolean = false,
    /** The name being typed for a project the task will move into; null = nobody is creating one. */
    val newProjectName: String? = null,
    val textEditing: Boolean = false,
    val textDraft: String = "",
    val noteDraft: String? = null,
    val reminder: InboxItemReminderUi? = null,
    val customPicker: InboxCustomPickerUi? = null,
    val notificationPermissionOpen: Boolean = false,
    val attachmentViewerFor: String? = null,
    val pendingAttachmentTaskId: String? = null,
    val triggerImagePicker: Boolean = false,
    val triggerFilePicker: Boolean = false,
    val pausedSeries: ChecklistFillItem? = null,
) {
    /** The host-facing projection; [item] and [limits] come from the host's own data. */
    fun toUi(item: ChecklistFillItem?, limits: UserLimits?): ItemSheetUi = ItemSheetUi(
        item = item,
        textEditing = textEditing,
        textDraft = textDraft,
        noteDraft = noteDraft,
        reminder = reminder,
        customPicker = customPicker,
        notificationPermissionOpen = notificationPermissionOpen,
        attachmentViewerFor = attachmentViewerFor,
        triggerImagePicker = triggerImagePicker,
        triggerFilePicker = triggerFilePicker,
        pendingAttachmentTaskId = pendingAttachmentTaskId,
        movePickerOpen = movePickerOpen,
        canAddAttachment = item == null || AttachmentLimitGate.allows(limits, item.attachments.size),
        pausedSeries = pausedSeries,
    )
}

/**
 * The shared holder behind the v1 [ItemDetailsSheet] — one implementation for every host (the v2
 * Inbox, the Home desk), so a fix to a reminder, a note or an attachment lands everywhere at once.
 *
 * Lives in its owner's `viewModelScope` ([scope]); it is not a ViewModel. The host supplies how a row
 * is found ([rows], synchronous: the calendar export must run inside the tap on the web) and where
 * messages, the external viewer and the paywall go.
 *
 * Writes follow the checklist domain rules: reminder, note and attachment fields are FILL-only; the
 * rename and the delete touch BOTH the fill and the template (rule `checklist-domain`).
 */
internal class ItemSheetController(
    private val scope: CoroutineScope,
    private val repository: ChecklistRepository,
    private val reminderScheduler: ChecklistReminderScheduler,
    private val analytics: AnalyticsTracker,
    private val logger: AppLogger,
    private val attachmentStorage: AttachmentStoragePort,
    private val calendarEventLauncher: CalendarEventLauncher,
    private val config: ItemSheetHostConfig,
    private val userLimits: () -> UserLimits?,
    private val rows: (itemId: String) -> ItemSheetRow?,
    private val onMessage: (StringResource) -> Unit,
    /** The free attachment quota is used up; [freeLimit] is the served number the message states. */
    private val onAttachmentLimit: (freeLimit: Int) -> Unit,
    private val onOpenAttachment: suspend (path: String, mimeType: String?) -> Unit,
    private val onUpgradeClick: () -> Unit,
    private val onPermissionGranted: () -> Unit = {},
    // Every reminder write + alarm goes through it; [reminderScheduler] is left with the permission query.
    private val reminderCoordinator: ReminderCoordinator = ReminderCoordinator(repository, reminderScheduler),
    /** After a time that will ring is stored: [ExactAlarmAsk.afterReminderSaved]. */
    private val exactAlarm: suspend () -> Unit = {},
    /** The permission behind the full-screen switch. Null (tests) = never asked. */
    private val fullScreenAsk: FullScreenAsk? = null,
) {
    private val tag get() = config.tag

    private val _state = MutableStateFlow(ItemSheetState())
    val state: StateFlow<ItemSheetState> = _state.asStateFlow()

    /**
     * Ids this sheet is deleting right now. A host that watches its rows for "deleted elsewhere" reads
     * it, so the sheet's own delete is answered once ("deleted"), not twice ("deleted" + "gone").
     */
    private val removing = HashSet<String>()

    fun isRemoving(itemId: String): Boolean = itemId in removing

    /** A fresh state, not a copy: every sub-surface belongs to the PREVIOUS item. */
    fun open(itemId: String) {
        _state.value = ItemSheetState(taskId = itemId)
    }

    fun close() {
        _state.value = ItemSheetState()
    }

    fun setMovePickerOpen(open: Boolean) {
        _state.update { it.copy(movePickerOpen = open, newProjectName = null) }
    }

    /** Asked for from the open picker, which waits under it. */
    fun setNewProjectName(name: String?) {
        _state.update { it.copy(newProjectName = name) }
    }

    fun onAction(action: ItemSheetAction) {
        when (action) {
            ItemSheetAction.Dismiss -> close()
            ItemSheetAction.TextEditStart -> startTextEdit()
            is ItemSheetAction.TextDraftChanged -> _state.update { it.copy(textDraft = action.text) }
            ItemSheetAction.TextEditConfirm -> confirmTextEdit()
            ItemSheetAction.NoteClick -> openNoteDialog()
            is ItemSheetAction.NoteDraftChanged -> _state.update { it.copy(noteDraft = action.text) }
            ItemSheetAction.NoteSave -> saveNote()
            ItemSheetAction.NoteDismiss -> _state.update { it.copy(noteDraft = null) }
            ItemSheetAction.TogglePriority -> togglePriority()
            ItemSheetAction.Delete -> delete()

            ItemSheetAction.ReminderClick -> openReminderSheet()
            // The sheet's own Repeat row sends a tab with no reminder sheet up: it opens on that tab.
            is ItemSheetAction.ReminderTabSelected ->
                if (_state.value.reminder == null) openReminderSheet(action.tab) else selectReminderTab(action.tab)
            is ItemSheetAction.ReminderPresetSelected -> {
                // A preset resolved before the sheet opened can be in the past by the time it is
                // tapped, and AlarmManager fires a past trigger immediately.
                if (action.triggerAtMillis <= Clock.System.now().toEpochMilliseconds()) {
                    logger.warning(tag, "reminder preset ${action.triggerAtMillis} is in the past — ignored")
                    onMessage(Res.string.inbox_reminder_time_in_past)
                } else {
                    saveDate(action.triggerAtMillis)
                }
            }
            ItemSheetAction.ReminderRemove, ItemSheetAction.RepeatRemove -> removeItemReminder()
            ItemSheetAction.ReminderSheetDismiss -> _state.update { it.copy(reminder = null) }
            is ItemSheetAction.ReminderFullScreenToggled -> setFullScreen(action.enabled)
            ItemSheetAction.ReminderAddToCalendar -> addToCalendar()
            ItemSheetAction.ReminderUpgradeClick -> {
                close()
                onUpgradeClick()
            }
            is ItemSheetAction.SmartPresetSelected -> updateRepeatConfig { action.config }
            is ItemSheetAction.RepeatIntervalChanged -> updateRepeatConfig {
                it.copy(interval = action.interval.coerceIn(1, 99), isCustom = true)
            }
            is ItemSheetAction.WeekDayToggled -> updateRepeatConfig { config ->
                val days = config.weekDays.toMutableSet()
                if (!days.add(action.dayNumber)) days.remove(action.dayNumber)
                config.copy(weekDays = days, isCustom = true)
            }
            is ItemSheetAction.ResetChecksToggled -> updateRepeatConfig { it.copy(resetChecks = action.enabled) }
            is ItemSheetAction.RepeatTimeChanged -> updateRepeatConfig {
                it.copy(timeHour = action.hour, timeMinute = action.minute)
            }
            ItemSheetAction.EndConditionClick -> _state.update {
                it.copy(reminder = it.reminder?.copy(showEndConditionPicker = true))
            }
            is ItemSheetAction.EndConditionSelected -> {
                updateRepeatConfig { it.copy(endCondition = action.condition) }
                _state.update { it.copy(reminder = it.reminder?.copy(showEndConditionPicker = false)) }
            }
            ItemSheetAction.EndConditionDismiss -> _state.update {
                it.copy(reminder = it.reminder?.copy(showEndConditionPicker = false))
            }
            ItemSheetAction.RepeatSave -> saveRepeatSchedule()

            ItemSheetAction.CustomDateRequested ->
                if (_state.value.reminder == null) openPickerFromItemSheet() else openCustomPicker()
            is ItemSheetAction.CustomDateSelected -> selectCustomDate(action.dateMillis)
            is ItemSheetAction.CustomTimeChanged -> updateCustomTimeInPast(action.hour, action.minute)
            is ItemSheetAction.CustomTimeSelected -> commitCustomDateTime(action.hour, action.minute)
            ItemSheetAction.CustomPickerDismiss -> _state.update { it.copy(customPicker = null) }

            ItemSheetAction.NotificationPermissionRequested ->
                analytics.notificationPermissionRequested(config.permissionSource)
            is ItemSheetAction.NotificationPermissionResult -> {
                if (!action.settingsHandoff) {
                    analytics.notificationPermissionResult(
                        source = config.permissionSource,
                        granted = action.granted,
                        permanentlyDenied = action.permanentlyDenied,
                    )
                }
                if (action.granted) onPermissionGranted()
                _state.update { it.copy(notificationPermissionOpen = false) }
                // Over an open reminder sheet nothing is stored yet: its Save asks.
                if (action.granted && _state.value.reminder == null) reminderSaved(openRow()?.item?.reminderFullScreen == true)
                if (!action.granted) {
                    // Without the permission every alarm is posted and dropped: say the bell will not ring.
                    logger.warning(tag, "notification permission denied — item reminders will not be shown")
                    onMessage(Res.string.inbox_reminder_permission_denied)
                }
            }
            ItemSheetAction.NotificationPermissionSkip -> {
                _state.update { it.copy(notificationPermissionOpen = false) }
                onMessage(Res.string.inbox_reminder_permission_denied)
            }

            ItemSheetAction.AddImageAttachment -> requestAttachment(isImage = true)
            ItemSheetAction.AddFileAttachment -> requestAttachment(isImage = false)
            ItemSheetAction.ImagePickerLaunched -> _state.update { it.copy(triggerImagePicker = false) }
            ItemSheetAction.FilePickerLaunched -> _state.update { it.copy(triggerFilePicker = false) }
            is ItemSheetAction.AttachmentPicked -> storePickedAttachment(action)
            is ItemSheetAction.AttachmentClick -> _state.update { it.copy(attachmentViewerFor = action.attachmentId) }
            ItemSheetAction.AttachmentViewerClose -> _state.update { it.copy(attachmentViewerFor = null) }
            is ItemSheetAction.AttachmentDelete -> deleteAttachment(action.attachmentId)
            is ItemSheetAction.AttachmentOpenExternally -> openAttachmentExternally(action.attachmentId)
        }
    }

    // ── Row resolution ───────────────────────────────────────────────────────────────────────

    /** The stored row behind the open sheet, resolved down to the fill item. */
    private data class Target(
        val checklistId: Long,
        val checklist: Checklist,
        val fill: ChecklistFill,
        val item: ChecklistFillItem,
    )

    /** The open sheet's row as the host currently holds it — no repository round trip. */
    private fun openRow(): ItemSheetRow? = _state.value.taskId?.let(rows)

    private suspend fun loadFill(row: ItemSheetRow): ChecklistFill =
        if (row.fillId != null) {
            repository.getFillById(row.fillId) ?: error("Fill ${row.fillId} not found")
        } else {
            repository.getDefaultFillByChecklistId(row.checklistId).first()
                ?: error("No default fill for checklist ${row.checklistId}")
        }

    /**
     * Runs [block] against the stored row behind the open sheet, inside ONE coroutine. Every failure
     * reports: no sheet / no row are logged, and anything the user would read as "my tap did nothing"
     * also emits the update-failed message. [action] names the caller in the log line only. [block] has its
     * turn in [FillWrites], so it must not wait for the user.
     */
    private fun withOpenItem(action: String, block: suspend (Target) -> Unit) {
        val taskId = _state.value.taskId
        if (taskId == null) {
            logger.warning(tag, "$action skipped: no item sheet open")
            return
        }
        val row = rows(taskId)
        if (row == null) {
            logger.warning(tag, "$action skipped: task $taskId is on no page")
            onMessage(Res.string.inbox_task_update_failed)
            return
        }

        scope.launch {
            runCatching {
                FillWrites.inTurn {
                    val checklist = repository.getChecklistById(row.checklistId)
                        ?: error("Checklist ${row.checklistId} not found")
                    val fill = loadFill(row)
                    val item = fill.items.firstOrNull { it.id == taskId }
                        ?: error("Task $taskId not found in fill ${fill.id}")
                    block(Target(row.checklistId, checklist, fill, item))
                }
            }.onFailure { e ->
                if (e is CancellationException) throw e
                logger.error(tag, "$action failed for task $taskId: ${e.message}", e)
                onMessage(Res.string.inbox_task_update_failed)
            }
        }
    }

    // ── Delete / priority ────────────────────────────────────────────────────────────────────

    /**
     * Deletes the item from BOTH the fill and the template when the fill is the DEFAULT one (a
     * fill-only delete there resurrects it on the next edit-screen save); an extra fill's delete is
     * fill-only. Its alarms are cancelled first, so nothing rings for a deleted item.
     */
    private fun delete() {
        val taskId = _state.value.taskId
        val row = taskId?.let(rows)
        if (taskId == null || row == null) {
            logger.warning(tag, "delete skipped: taskId=$taskId row=${row?.checklistId}")
            onMessage(Res.string.inbox_task_delete_failed)
            return
        }
        removing += taskId
        scope.launch {
            runCatching {
                FillWrites.inTurn {
                    val checklist = repository.getChecklistById(row.checklistId)
                        ?: error("Checklist ${row.checklistId} not found")
                    val fill = loadFill(row)
                    val target = fill.items.firstOrNull { it.id == taskId }
                        ?: error("Task $taskId not found in fill ${fill.id}")

                    reminderCoordinator.disarmItemIfActive(row.checklistId, fill.id, target)
                    repository.updateFill(fill.copy(items = fill.items.filterNot { it.id == taskId }))
                    // Only the DEFAULT fill mirrors the template. An extra fill is a session of its own
                    // (FillDetailViewModel writes fill-only): removing its row from the template would
                    // drop the item from every future fill.
                    if (fill.isDefault) {
                        val removedTemplateId = target.templateItemId
                            ?: checklist.items.firstOrNull { !it.isFolder && it.text == target.text }?.id
                        repository.updateChecklistTemplate(
                            checklist.copy(items = checklist.items.filterNot { it.id == removedTemplateId })
                        )
                    }
                }
            }.onSuccess {
                close()
                config.deletedEvent?.let { analytics.event(it) }
                onMessage(Res.string.inbox_task_deleted_message)
            }.onFailure { e ->
                if (e is CancellationException) throw e
                logger.error(tag, "delete of task $taskId failed: ${e.message}", e)
                close()
                onMessage(Res.string.inbox_task_delete_failed)
            }
            removing -= taskId
        }
    }

    /**
     * Default fill: [ChecklistRepository.togglePriority], which dual-writes fill+template. Extra fill:
     * fill-only (a thrown write reaches [withOpenItem]'s update-failed message). The sheet
     * stays OPEN so the star flips under the user's finger, as on the detail screen.
     */
    private fun togglePriority() {
        withOpenItem("importance toggle") { target ->
            if (!target.fill.isDefault) {
                // repository.togglePriority also marks the TEMPLATE whatever the fill; an extra fill is
                // a session of its own, so its star is fill-only (as FillDetailViewModel writes).
                val priority = if (target.item.priority == 0) 1 else 0
                repository.updateFill(
                    target.fill.copy(
                        items = target.fill.items.map { if (it.id == target.item.id) it.withPriority(priority) else it },
                    )
                )
                return@withOpenItem
            }
            // togglePriority returns a Result instead of throwing; its failure must still be said.
            repository.togglePriority(target.fill.id, target.item.id).onFailure { e ->
                logger.error(tag, "importance toggle failed for task ${target.item.id}: ${e.message}", e)
                onMessage(Res.string.inbox_task_update_failed)
            }
        }
    }

    // ── Inline rename ────────────────────────────────────────────────────────────────────────

    private fun startTextEdit() {
        val row = openRow()
        if (row == null) {
            logger.warning(tag, "text edit skipped: no row behind the open sheet")
            return
        }
        _state.update { it.copy(textEditing = true, textDraft = row.item.text) }
    }

    /**
     * Commits the rename to BOTH halves of the pair (default fill; an extra fill is fill-only). Fires twice by design (Save AND blur), so the
     * `textEditing` check is a double-fire guard, not a user-facing skip.
     */
    private fun confirmTextEdit() {
        val sheet = _state.value
        if (!sheet.textEditing) {
            logger.debug(tag, "rename confirm ignored: edit mode already closed (Save + blur both fired)")
            return
        }
        val newText = sheet.textDraft.trim()
        val current = openRow()
        // Blank or unchanged: the headline snapping back to the stored text is the feedback.
        if (newText.isEmpty() || current == null || current.item.text == newText) {
            _state.update { it.copy(textEditing = false, textDraft = "") }
            return
        }

        _state.update { it.copy(textEditing = false, textDraft = "") }
        withOpenItem("rename task") { target ->
            val oldText = target.item.text
            repository.updateFill(
                target.fill.copy(
                    items = target.fill.items.map { item ->
                        if (item.id == target.item.id) item.withText(newText) else item
                    },
                )
            )
            // Template only for the DEFAULT fill (its mirror); an extra fill's rename is fill-only.
            if (target.fill.isDefault) {
                // The stable link first — the TEXT is what changes; the old text is the legacy fallback.
                val templateItems = target.checklist.items.map { templateItem ->
                    val matches = target.item.templateItemId?.let { templateItem.id == it }
                        ?: (templateItem.text == oldText && !templateItem.isFolder)
                    if (matches) templateItem.withText(newText) else templateItem
                }
                repository.updateChecklistTemplate(target.checklist.copy(items = templateItems))
            }
            // Literal: `item_text_edited` has no constant; the detail screen emits the same literal.
            analytics.event(
                "item_text_edited",
                mapOf(
                    AnalyticsParams.CHECKLIST_ID to target.checklistId.toString(),
                    AnalyticsParams.SOURCE to config.analyticsSource,
                ),
            )
        }
    }

    // ── Note ─────────────────────────────────────────────────────────────────────────────────

    private fun openNoteDialog() {
        val row = openRow()
        if (row == null) {
            logger.warning(tag, "note skipped: no row behind the open sheet")
            return
        }
        _state.update { it.copy(noteDraft = row.item.note.orEmpty()) }
    }

    /** Notes are FILL-only data (the template carries no note). */
    private fun saveNote() {
        val draft = _state.value.noteDraft
        if (draft == null) {
            logger.warning(tag, "note save skipped: dialog is not open")
            return
        }
        _state.update { it.copy(noteDraft = null) }
        withOpenItem("save note") { target ->
            repository.updateFill(
                target.fill.copy(
                    items = target.fill.items.map { item ->
                        if (item.id == target.item.id) item.withNote(draft.takeIf { it.isNotBlank() }) else item
                    },
                )
            )
        }
    }

    // ── Reminder / repeat ────────────────────────────────────────────────────────────────────

    /**
     * Opens the shared reminder sheet, running the same two gates the detail screen runs: the free
     * reminder limit and the notification permission. [initialTab] null follows what the task has.
     */
    private fun openReminderSheet(initialTab: ReminderTab? = null) {
        val row = openRow()
        if (row == null) {
            logger.warning(tag, "reminder skipped: no row behind the open sheet")
            return
        }
        scope.launch {
            val item = row.item
            if (lockedAtReminderLimit(item)) return@launch

            val tab = initialTab
                ?: if (item.repeatRule != null && item.reminderAt == null) ReminderTab.REPEAT else ReminderTab.ONCE
            _state.update {
                it.copy(
                    reminder = InboxItemReminderUi(
                        tab = tab,
                        fullScreen = item.reminderFullScreen,
                        pendingRepeatConfig = repeatSeedOf(item).takeIf { tab == ReminderTab.REPEAT || item.repeatRule != null },
                    ),
                    // Android 13+: an alarm scheduled without the permission is posted and dropped.
                    notificationPermissionOpen = !reminderScheduler.hasNotificationPermission(),
                )
            }
        }
    }

    /**
     * The free reminder limit, one gate for every way to set a date from the item sheet. True when
     * [item] may not get one: the reminder sheet is then up in its locked state, with the way to Premium.
     */
    private suspend fun lockedAtReminderLimit(item: ChecklistFillItem): Boolean {
        val limits = userLimits()
        val limit = runCatching {
            limits?.maxRecurringReminders?.takeUnless {
                item.isReminderActive(Clock.System.now().toEpochMilliseconds()) ||
                    limits.canAddReminder(repository.countRemindersUnderFreeLimit())
            }
        }.getOrElse { e ->
            if (e is CancellationException) throw e
            // Open UNLOCKED rather than lock a paying behaviour behind a read error.
            logger.error(tag, "reminder gate: reminder count failed: ${e.message}", e)
            null
        } ?: return false
        _state.update {
            it.copy(reminder = InboxItemReminderUi(lockedAtLimit = limit, fullScreen = item.reminderFullScreen))
        }
        return true
    }

    private fun selectReminderTab(tab: ReminderTab) {
        val item = openRow()?.item
        _state.update { sheet ->
            val reminder = sheet.reminder ?: return@update sheet
            sheet.copy(
                reminder = reminder.copy(
                    tab = tab,
                    // Seed the repeat editor from the stored rule once; an edited config is kept.
                    pendingRepeatConfig = if (tab == ReminderTab.REPEAT) {
                        reminder.pendingRepeatConfig ?: repeatSeedOf(item)
                    } else {
                        reminder.pendingRepeatConfig
                    },
                ),
            )
        }
    }

    private inline fun updateRepeatConfig(update: (PendingRepeatConfig) -> PendingRepeatConfig) {
        val item = openRow()?.item
        _state.update { sheet ->
            val reminder = sheet.reminder ?: return@update sheet
            sheet.copy(
                reminder = reminder.copy(
                    pendingRepeatConfig = update(reminder.pendingRepeatConfig ?: repeatSeedOf(item)),
                ),
            )
        }
    }

    private fun saveRepeatSchedule() {
        val config = _state.value.reminder?.pendingRepeatConfig
        if (config == null) {
            logger.warning(tag, "repeat save skipped: no pending config")
            onMessage(Res.string.inbox_task_update_failed)
            return
        }
        saveItemReminder(
            reminderAt = null,
            repeatRule = config.toRule(),
            repeatTimeOfDayMinutes = config.timeHour * 60 + config.timeMinute,
            repeatStartAt = config.startAt,
        )
    }

    /** The shared write of a date and its alarm. */
    private val reminderWriter = ItemReminderWriter(reminderCoordinator, analytics)

    /**
     * A one-shot date. From the reminder sheet its gates have already run; a due tile of the item sheet
     * has no such sheet behind it, so the limit is checked here and the permission is asked after the
     * write: the date stays even when the answer is no.
     */
    private fun saveDate(at: Long) {
        if (_state.value.reminder != null) {
            saveItemReminder(at, repeatRule = null, repeatTimeOfDayMinutes = null)
            return
        }
        withOpenItem("set date") { target ->
            if (lockedAtReminderLimit(target.item)) return@withOpenItem
            reminderWriter.moveDate(target.checklistId, target.fill, target.item, at, config.analyticsSource)
            if (target.item.alarmEnabled) askWhatIsMissing(target.item)
        }
    }

    /**
     * The "Remind me" switch. A one-shot date stays and only its alarm goes. A series is taken off as by
     * "Remove repeat", because nothing would move a silent one to its next occurrence; the open sheet
     * remembers it, and the switch puts it back.
     */
    fun setAlarmEnabled(enabled: Boolean) {
        withOpenItem("alarm switch") { target ->
            val paused = _state.value.pausedSeries?.takeIf { it.id == target.item.id && !target.item.hasActiveReminder }
            if (!enabled && target.item.repeatRule != null) {
                dropReminder(target)
                _state.update { if (it.taskId == target.item.id) it.copy(pausedSeries = target.item) else it }
                return@withOpenItem
            }
            if (enabled && paused != null) {
                if (lockedAtReminderLimit(target.item)) return@withOpenItem
                reminderWriter.putSeriesBack(target.checklistId, target.fill, target.item, paused, config.analyticsSource)
                _state.update { it.copy(pausedSeries = null) }
                askWhatIsMissing(paused)
                return@withOpenItem
            }
            val written = reminderWriter.switchAlarm(
                checklistId = target.checklistId,
                fill = target.fill,
                item = target.item,
                enabled = enabled,
                nowMillis = Clock.System.now().toEpochMilliseconds(),
                source = config.analyticsSource,
            )
            if (!written) {
                logger.warning(tag, "alarm switch: task ${target.item.id} has no one-shot date")
                onMessage(Res.string.inbox_task_update_failed)
                return@withOpenItem
            }
            if (enabled) askWhatIsMissing(target.item)
        }
    }

    /** After the write. Notifications first: without them there is nothing to be late. */
    private fun askWhatIsMissing(item: ChecklistFillItem) {
        if (!reminderScheduler.hasNotificationPermission()) {
            _state.update { it.copy(notificationPermissionOpen = true) }
        } else {
            reminderSaved(item.reminderFullScreen)
        }
    }

    /** One after the other: [exactAlarm] returns when its sheet is gone. */
    private fun reminderSaved(fullScreen: Boolean) {
        scope.launch {
            exactAlarm()
            fullScreenAsk?.afterReminderSaved(fullScreen)
        }
    }

    /**
     * The "Full screen" switch. A reminder that is already set has no Save after it, so the choice is stored at once;
     * without a date there is nothing to store it on yet, and [saveItemReminder] takes it from the open sheet.
     */
    private fun setFullScreen(enabled: Boolean) {
        fun show(on: Boolean) = _state.update { it.copy(reminder = it.reminder?.copy(fullScreen = on)) }
        show(enabled)
        withOpenItem("full screen switch") { target ->
            if (target.item.reminderAt != null || target.item.repeatRule != null) {
                try {
                    repository.updateFill(
                        target.fill.copy(
                            items = target.fill.items.map { if (it.id == target.item.id) it.withReminderFullScreen(enabled) else it },
                        ),
                    )
                } catch (e: Exception) {
                    show(!enabled)
                    throw e
                }
            }
            if (enabled) fullScreenAsk?.afterSwitchedOn()
        }
    }

    /** Writes through the shared [ItemReminderWriter], then closes the reminder sheet. */
    private fun saveItemReminder(
        reminderAt: Long?,
        repeatRule: ReminderRepeatRule?,
        repeatTimeOfDayMinutes: Int?,
        repeatStartAt: Long? = null,
    ) {
        val fullScreen = _state.value.reminder?.fullScreen == true
        withOpenItem("save reminder") { target ->
            reminderWriter.write(
                checklistId = target.checklistId,
                fill = target.fill,
                // A series always rings: it has no switch to turn a muted date back on.
                target = if (repeatRule != null) target.item.withAlarmEnabled(true) else target.item,
                reminderAt = reminderAt,
                source = config.analyticsSource,
                repeatRule = repeatRule,
                repeatTimeOfDayMinutes = repeatTimeOfDayMinutes,
                fullScreen = fullScreen,
                repeatStartAt = repeatStartAt,
            )
            _state.update { it.copy(reminder = null, customPicker = null) }
            reminderSaved(fullScreen)
        }
    }

    private fun removeItemReminder() {
        withOpenItem("remove reminder") { target ->
            dropReminder(target)
            _state.update { it.copy(reminder = null, customPicker = null) }
        }
    }

    private suspend fun dropReminder(target: Target) {
        // Cancels both kinds, regardless of which was active: a row can hold a one-shot and a repeat.
        reminderCoordinator.removeItemReminder(target.checklistId, target.fill, target.item.id)
        analytics.event(
            AnalyticsEvents.Reminder.ITEM_REMOVED,
            mapOf(
                AnalyticsParams.CHECKLIST_ID to target.checklistId.toString(),
                AnalyticsParams.SOURCE to config.analyticsSource,
            ),
        )
    }

    /**
     * Exports the open item's reminder to the device calendar. SYNCHRONOUS on purpose: on web the
     * launcher is `window.open`, which the browser blocks outside the click's own call stack.
     */
    private fun addToCalendar() {
        val item = openRow()?.item
        if (item == null) {
            logger.warning(tag, "calendar export skipped: no row behind the open sheet")
            onMessage(Res.string.inbox_task_update_failed)
            return
        }
        val launched = calendarEventLauncher.addEvent(
            buildCalendarEvent(
                title = item.text,
                startMillis = item.reminderAt ?: item.repeatNextAt,
                rule = item.repeatRule,
            )
        )
        if (!launched) {
            logger.warning(tag, "calendar export: no handler for the insert-event intent")
            onMessage(Res.string.calendar_app_not_found)
        } else {
            analytics.event(
                "add_to_calendar",
                mapOf(
                    "recurring" to (item.repeatRule != null).toString(),
                    "has_time" to ((item.reminderAt ?: item.repeatNextAt) != null).toString(),
                    "level" to "item",
                    AnalyticsParams.SOURCE to config.analyticsSource,
                ),
            )
        }
    }

    // ── Custom date + time picker ────────────────────────────────────────────────────────────

    /** "Pick a date" on the item sheet itself: the limit first, as when the reminder sheet opens. */
    private fun openPickerFromItemSheet() {
        val row = openRow()
        if (row == null) {
            logger.warning(tag, "date picker skipped: no row behind the open sheet")
            onMessage(Res.string.inbox_task_update_failed)
            return
        }
        scope.launch {
            if (!lockedAtReminderLimit(row.item)) openCustomPicker()
        }
    }

    private fun openCustomPicker() {
        val tz = TimeZone.currentSystemDefault()
        val today = Clock.System.now().toLocalDateTime(tz).date
        // The Material date picker works in UTC millis: "today" is UTC midnight.
        val todayUtcMidnight = LocalDateTime(today, LocalTime(0, 0))
            .toInstant(TimeZone.UTC).toEpochMilliseconds()
        // [reminder] is KEPT while the picker is up, so the full-screen toggle survives and dismissing
        // the picker returns to the reminder sheet.
        _state.update { it.copy(customPicker = InboxCustomPickerUi(minDateMillis = todayUtcMidnight)) }
    }

    private fun selectCustomDate(dateMillis: Long) {
        val tz = TimeZone.currentSystemDefault()
        val nowLocal = Clock.System.now().toLocalDateTime(tz)
        val selectedDate = Instant.fromEpochMilliseconds(dateMillis).toLocalDateTime(TimeZone.UTC).date
        // Today pre-selects the next full hour; any other day starts at 09:00.
        val initialHour = if (selectedDate == nowLocal.date) (nowLocal.hour + 1).coerceAtMost(23) else 9
        _state.update {
            it.copy(
                customPicker = it.customPicker?.copy(
                    dateMillis = dateMillis,
                    initialHour = initialHour,
                    timeInPast = false,
                ),
            )
        }
    }

    private fun updateCustomTimeInPast(hour: Int, minute: Int) {
        val dateMillis = _state.value.customPicker?.dateMillis
        if (dateMillis == null) {
            logger.warning(tag, "custom time changed with no date chosen — in-past hint skipped")
            return
        }
        val tz = TimeZone.currentSystemDefault()
        val nowLocal = Clock.System.now().toLocalDateTime(tz)
        val selectedDate = Instant.fromEpochMilliseconds(dateMillis).toLocalDateTime(TimeZone.UTC).date
        val inPast = selectedDate == nowLocal.date && LocalTime(hour, minute) <= nowLocal.time
        _state.update { it.copy(customPicker = it.customPicker?.copy(timeInPast = inPast)) }
    }

    private fun commitCustomDateTime(hour: Int, minute: Int) {
        val dateMillis = _state.value.customPicker?.dateMillis
        if (dateMillis == null) {
            logger.warning(tag, "custom reminder skipped: no date chosen")
            onMessage(Res.string.inbox_task_update_failed)
            return
        }
        val date = Instant.fromEpochMilliseconds(dateMillis).toLocalDateTime(TimeZone.UTC).date
        val triggerAt = LocalDateTime(date, LocalTime(hour, minute))
            .toInstant(TimeZone.currentSystemDefault())
            .toEpochMilliseconds()
        if (triggerAt <= Clock.System.now().toEpochMilliseconds()) {
            logger.warning(tag, "custom reminder $triggerAt is in the past — not scheduled")
            onMessage(Res.string.inbox_reminder_time_in_past)
            return
        }
        _state.update { it.copy(customPicker = null) }
        saveDate(triggerAt)
    }

    // ── Attachments ──────────────────────────────────────────────────────────────────────────

    /** Quota check, then hand off to the platform picker through a one-shot trigger flag. */
    private fun requestAttachment(isImage: Boolean) {
        val row = openRow()
        if (row == null) {
            logger.warning(tag, "attach skipped: no row behind the open sheet")
            return
        }
        val limits = userLimits()
        if (!AttachmentLimitGate.allows(limits, row.item.attachments.size)) {
            logger.warning(
                tag,
                "attach blocked by quota (have=${row.item.attachments.size}, " +
                    "max=${limits?.maxAttachmentsPerItem}, premium=${limits?.isPremium})",
            )
            onAttachmentLimit(limits?.maxAttachmentsPerItem ?: AttachmentLimitGate.FALLBACK_FREE_LIMIT)
            return
        }
        _state.update {
            it.copy(
                pendingAttachmentTaskId = row.item.id,
                triggerImagePicker = isImage,
                triggerFilePicker = !isImage,
            )
        }
    }

    /**
     * Copies the picked file into app storage and attaches it to the row it was picked FOR
     * (`action.taskId`, not the open sheet — the sheet may be gone by the time the picker returns).
     */
    private fun storePickedAttachment(action: ItemSheetAction.AttachmentPicked) {
        val row = rows(action.taskId)
        if (row == null) {
            logger.warning(tag, "attachment dropped: task ${action.taskId} is on no page")
            onMessage(Res.string.attachment_load_error)
            return
        }

        // Cleared HERE: every early exit below would skip a trailing clear, and a stale pending id
        // makes the NEXT picker result land on the previous row.
        _state.update { it.copy(pendingAttachmentTaskId = null) }

        scope.launch {
            runCatching {
                val fill = loadFill(row)
                val attachmentId = Attachment.generateId()
                val storedPath = attachmentStorage.storeAttachment(
                    sourcePath = action.sourcePath,
                    fillId = fill.id,
                    itemId = action.taskId,
                    attachmentId = attachmentId,
                    originalFileName = action.fileName,
                )
                if (storedPath == null) {
                    logger.warning(tag, "attachment ${action.fileName}: storeAttachment returned null")
                    onMessage(Res.string.attachment_load_error)
                    return@launch
                }

                val sizeBytes = attachmentStorage.sizeOf(storedPath)
                if (sizeBytes > ChecklistDetailViewModel.MAX_ATTACHMENT_SIZE_BYTES) {
                    // Delete the copy: it would consume the quota of a file the user is told was rejected.
                    attachmentStorage.deleteAttachment(storedPath)
                    logger.warning(tag, "attachment ${action.fileName}: $sizeBytes bytes over the limit")
                    onMessage(Res.string.attachment_size_too_large_snackbar)
                    return@launch
                }

                val (width, height) = attachmentStorage.probeImage(storedPath, action.mimeType)
                val attachment = Attachment(
                    id = attachmentId,
                    path = storedPath,
                    fileName = action.fileName,
                    mimeType = action.mimeType,
                    sizeBytes = sizeBytes,
                    createdAt = currentTimeMillis(),
                    width = width,
                    height = height,
                )
                FillWrites.inTurn { repository.addAttachment(fill.id, action.taskId, attachment) }
                // review-rules:allow-observed-event — `attachment_added` is NOT in CsatManager's
                // observed set, so it cannot shift CSAT survey eligibility.
                analytics.event(
                    AnalyticsEvents.Attachment.ADDED,
                    mapOf<String, Any>(
                        AnalyticsParams.SOURCE to config.analyticsSource,
                        AnalyticsParams.MIME_TYPE to (action.mimeType ?: "unknown"),
                        AnalyticsParams.SIZE_BYTES to sizeBytes,
                    ),
                )
            }.onFailure { e ->
                if (e is CancellationException) throw e
                logger.error(tag, "attachment ${action.fileName} failed: ${e.message}", e)
                onMessage(Res.string.attachment_load_error)
            }
        }
    }

    private fun deleteAttachment(attachmentId: String) {
        withOpenItem("delete attachment") { target ->
            // Close the viewer BEFORE the write when this was the last file, so it cannot flash empty.
            if (target.item.attachments.size <= 1) {
                _state.update { it.copy(attachmentViewerFor = null) }
            }
            repository.removeAttachment(target.fill.id, target.item.id, attachmentId)
            onMessage(Res.string.attachment_deleted_snackbar)
        }
    }

    /** Hands a stored attachment to the platform viewer, resolved to the path THIS platform reads. */
    private fun openAttachmentExternally(attachmentId: String) {
        val attachment = openRow()?.item?.attachments?.firstOrNull { it.id == attachmentId }
        if (attachment == null) {
            logger.warning(tag, "open-externally skipped: attachment $attachmentId not on the open row")
            onMessage(Res.string.attachment_load_error)
            return
        }
        scope.launch {
            onOpenAttachment(resolveAttachmentLocalPath(attachment.path, attachment.storagePath), attachment.mimeType)
        }
    }
}

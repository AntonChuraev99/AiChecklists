package com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Attachment
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistRepeatInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ItemReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface ChecklistRepository {
    // Checklists (templates)
    val checklists: Flow<List<Checklist>>

    /**
     * [checklists] minus the auto-created system Inbox — the user-visible "projects".
     *
     * This, not [checklists], is what every picker and every free-tier / analytics counter must read:
     * the Inbox is the v2 shell's quick-capture zone, and letting it surface there would both confuse
     * the user and consume one of the 5 free checklist slots — a monetisation difference between the
     * two shells rather than a cosmetic bug.
     *
     * The one deliberate exception is the v1 (Classic layout) home LIST, which reads [checklists]:
     * that shell has no Inbox surface of its own, so filtering there would strand every captured task
     * behind a settings toggle. See `MainScreenViewModel.checklistsWithProgress`.
     *
     * For a user who has never opened the v2 shell no row is flagged, so this is identical to
     * [checklists].
     *
     * Has a default body (like [deleteCompletedItems] / [setReminderFullScreen]) purely so the many
     * inline test fakes of this interface keep compiling; the real
     * [com.antonchuraev.homesearchchecklist.feature.checklist.data.repository.ChecklistRepositoryImpl]
     * overrides it with a dedicated SQL query instead of an in-memory filter.
     */
    val projects: Flow<List<Checklist>> get() = checklists.map { list -> list.filterNot { it.isInbox } }

    /**
     * Reactive system Inbox row, or null before [ensureInbox] has run (and always null in the
     * control arm). Default body for the same test-fake reason as [projects].
     */
    fun observeInbox(): Flow<Checklist?> = checklists.map { list -> list.firstOrNull { it.isInbox } }

    /**
     * Returns the id of the system Inbox, creating it with [name] if it does not exist yet.
     * Idempotent — safe to call on every Inbox screen entry.
     *
     * [name] is resolved by the **presentation** layer via Compose Resources
     * (`getString(Res.string.inbox_checklist_name)`) and passed in: the domain layer must never
     * touch Compose Resources, and a hardcoded literal here would ship one language to every user.
     *
     * Default body returns 0L so inline test fakes keep compiling; the real implementation creates
     * the row plus its empty default fill.
     */
    suspend fun ensureInbox(name: String): Long = 0L

    /**
     * The inverse of [ensureInbox]: clears the `isInbox` flag on the system Inbox row, if one
     * exists, so it becomes an ordinary project again. Returns true when a row was actually
     * de-flagged, false when there was nothing to do.
     *
     * ## ⚠️ Currently UNCALLED — kept as a repair tool, not as a code path
     * A flagged row is invisible to [projects], and through it to every picker, to the widget's DAO
     * query, to the free-tier count and to MCP. Two screens can still read it: the v2 Inbox tab, and
     * the v1 home list — which reads the unfiltered [checklists] flow precisely so that a flagged row
     * carrying tasks is never stranded when the user turns "Classic layout" on
     * (`MainScreenViewModel.checklistsWithProgress`).
     *
     * This used to run automatically on every launch that resolved to v1
     * (`ReconcileInboxForControlArmUseCase`, deleted 2026-08-03 together with its call site in
     * `SplashViewModel`). That was right while the shell was a permanent Remote Config assignment.
     * It is WRONG now that v1/v2 is a user setting the user can flip back: clearing the flag on
     * every visit to v1 orphans the Inbox, and the next switch to v2 auto-creates a second one, so
     * the captured tasks end up in an ordinary checklist nobody opens. Keeping the flag and listing
     * the row instead is what makes the switch reversible.
     *
     * Preserves the row's name, items, fills and cloudId — nothing is deleted, the row is only
     * demoted — and marks it dirty so the cleared flag propagates to the user's other devices.
     *
     * Never call it from a screen: for a user on v2 this dissolves their Inbox into the Projects
     * list. If a repair path is ever needed again, it must be one-shot and explicitly triggered,
     * not launch-scoped.
     *
     * Default body returns false so inline test fakes keep compiling.
     */
    suspend fun clearInboxFlag(): Boolean = false

    suspend fun addChecklist(checklist: Checklist): Long
    suspend fun updateChecklist(checklist: Checklist)
    suspend fun updateChecklistTemplate(checklist: Checklist)
    suspend fun deleteChecklist(checklist: Checklist)
    suspend fun getChecklistById(id: Long): Checklist?

    /**
     * Reactive view of a single checklist. Emits a fresh value every time the row changes
     * (e.g. name edited from the Edit screen, reminder set, repeat schedule updated).
     *
     * Use this in screens that must reflect template changes live; for one-shot snapshots
     * call [getChecklistById] instead.
     */
    fun observeChecklistById(id: Long): Flow<Checklist?>
    suspend fun reorderChecklists(orderedIds: List<Long>)

    /**
     * Removes every checked item from the checklist's default fill AND the mirrored template rows,
     * returning the number of items removed (0 when nothing was checked).
     *
     * Dual-write (fill + template) so the detail screen and the edit screen stay in sync — the
     * same pattern [ChecklistRepositoryImpl.togglePriority] and the AI-chat dispatcher use. Template
     * rows are matched by the stable `templateItemId` link, falling back to text only for legacy
     * fill rows without a link (so a same-text sibling whose fill row was NOT checked is preserved).
     *
     * A done repeating task that comes back stays (`ChecklistFillItem.isDoneForGood`).
     *
     * Backs both the detail-screen "delete completed items" overflow action and the chat
     * `clear_completed_items` tool. Default no-op returning 0 so the many inline test fakes need not
     * override it; the real [com.antonchuraev.homesearchchecklist.feature.checklist.data.repository.ChecklistRepositoryImpl]
     * overrides it.
     */
    suspend fun deleteCompletedItems(checklistId: Long): Int = 0

    // Display preferences
    suspend fun setSeparateCompleted(checklistId: Long, value: Boolean)
    suspend fun setAutoDeleteCompleted(checklistId: Long, value: Boolean)

    /**
     * Enables or disables the per-checklist folders feature.
     *
     * Unlike [setSeparateCompleted]/[setAutoDeleteCompleted] (which only flip a column and
     * rely on a later unrelated edit to push), this also marks the checklist dirty via
     * [ChecklistDao.touchForSync] so the setting propagates to other devices promptly.
     */
    suspend fun setFoldersEnabled(checklistId: Long, value: Boolean)

    /**
     * Sets the project's colour and emoji in ONE write, marked for sync; items and fills are not
     * touched. BOTH values are replaced: null means "not chosen", so pass the current value of the one
     * that does not change. Removing a choice reaches the user's other devices.
     *
     * This is the only way to change them: [updateChecklist] and [updateChecklistTemplate] keep what is
     * stored, so a screen that saves an older copy of the list cannot undo a fresh choice.
     *
     * @param colorIndex index in the project palette, not negative (else [IllegalArgumentException]).
     * @param emoji trimmed and cut to one sign, see `normalizeProjectEmoji`; blank = not chosen.
     *
     * Default no-op so the many inline test fakes need not override it.
     */
    suspend fun updateChecklistAppearance(checklistId: Long, colorIndex: Int?, emoji: String?) {}

    // One-shot reminders (independent of repeat)
    suspend fun setReminder(checklistId: Long, reminderAt: Long?)

    /**
     * Persist the checklist-level "full-screen (alarm-style) reminder" opt-in flag.
     * Default no-op so the many inline test fakes need not override it; the real
     * [com.antonchuraev.homesearchchecklist.feature.checklist.data.repository.ChecklistRepositoryImpl] overrides it.
     */
    suspend fun setReminderFullScreen(checklistId: Long, fullScreen: Boolean) {}
    /**
     * Counts active one-shot reminders across both checklist-level and per-item scopes.
     *
     * Per-item recurring schedules are also included (each item whose reminder can still ring counts
     * as 1). Checklist-level repeat schedules are not, see [countActiveRepeatSchedules]: a free-tier
     * gate must use [countRemindersUnderFreeLimit], which adds them.
     *
     * Active = checklist [reminderAt] in the future (one-shot)
     *        + items passing `isReminderActive` (not done; one-shot ahead OR a repeat with a next date).
     *
     * Note: item-level counting is done in-memory by scanning all fills, default and additional
     * (items are serialized JSON, not queryable SQL columns).
     */
    suspend fun countActiveReminders(): Int
    suspend fun getActiveReminders(): List<ChecklistReminderInfo>
    suspend fun getDefaultFillOneShot(checklistId: Long): ChecklistFill?

    // Per-item reminder persistence
    // Items are stored as JSON inside the fill row — no dedicated column.
    // All mutations go through [updateFill]; these helpers are convenience wrappers.

    /**
     * Item reminders whose alarm must exist after a reboot: undone items of all fills with a
     * reminder and the alarm on, without deleted fills and lists. Past times are the caller's to skip (BootCompletedReceiver).
     */
    suspend fun getAllItemRemindersForRescheduling(): List<ItemReminderInfo>

    // Independent repeat schedule
    //
    // USER edits (setReminder, setReminderFullScreen, setRepeatSchedule, clearRepeatSchedule) mark
    // the checklist dirty so they reach the cloud. DEVICE bookkeeping run from an alarm or recovery
    // (advanceRepeatSchedule, clearFiredReminder, clearFinishedRepeatSchedule) must NOT: a
    // PENDING_UPLOAD row skips the remote snapshot on merge and is then pushed over the cloud copy,
    // so a background write on a stale row would wipe a newer edit made on web / in the bot / via MCP.
    // The server computes occurrences itself and does not need this bookkeeping.
    suspend fun setRepeatSchedule(checklistId: Long, rule: ReminderRepeatRule, timeOfDayMinutes: Int, firstTriggerAt: Long)
    suspend fun advanceRepeatSchedule(checklistId: Long, nextAt: Long?, newCount: Int)
    suspend fun clearRepeatSchedule(checklistId: Long)

    /**
     * Background clear of a one-shot checklist reminder that has just FIRED (alarm receiver). A date
     * that is ahead by the time of the write is another one, brought by a sync meanwhile, and stays.
     * The real implementation (`ChecklistRepositoryImpl`) writes it LOCAL ONLY — see the block
     * comment above. User-initiated clears use `setReminder(id, null)`.
     *
     * The default body exists ONLY so the many test doubles keep compiling; it delegates to the
     * syncing [setReminder] and is NOT local-only. Production code always gets the override.
     */
    suspend fun clearFiredReminder(checklistId: Long) = setReminder(checklistId, null)

    /**
     * Background clear of a repeat schedule whose end condition was reached (alarm receiver, boot
     * recovery). The real implementation writes it LOCAL ONLY. User-initiated removal uses
     * [clearRepeatSchedule].
     *
     * The default body exists ONLY for test doubles; it delegates to the syncing
     * [clearRepeatSchedule] and is NOT local-only. Production code always gets the override.
     */
    suspend fun clearFinishedRepeatSchedule(checklistId: Long) = clearRepeatSchedule(checklistId)

    /** Starts a new round of the default fill: all undone; a done item loses the date of the last round, not its repeat. */
    suspend fun resetDefaultFillChecks(checklistId: Long)
    suspend fun countActiveRepeatSchedules(): Int
    suspend fun getActiveRepeatSchedules(): List<ChecklistRepeatInfo>
    suspend fun getPastDueRepeatSchedules(nowMillis: Long): List<ChecklistRepeatInfo>

    // Analytics
    suspend fun getTotalAdditionalFillCount(): Int

    // Weekly mode
    suspend fun getWeeklyChecklistCount(): Int
    val weeklyChecklistCount: Flow<Int>

    /**
     * Observes all reminders (checklist-level + per-item) that fall within [fromMs]..[toMs].
     *
     * Checklist-level: [Checklist.reminderAt] or [Checklist.repeatNextAt] in range.
     * Per-item: [ChecklistFillItem.reminderAt] or [ChecklistFillItem.repeatNextAt] in range;
     * a checked item is left out, except for the later days on which its repeat will have opened it
     * again (`ChecklistFillItem.nextRoundAt`): "nothing tomorrow" would be wrong.
     *
     * Emits a new list whenever the underlying checklists **or fills** change — including while a
     * screen stays subscribed. The Today and Calendar tabs capture tasks into a list they are already
     * showing, so an implementation that reads either table once per subscription silently freezes
     * both (regression test: `observeRemindersInRange_itemReminderCapturedWhileSubscribed…`).
     *
     * Scans ALL checklists, [projects] and the system Inbox alike: a reminder must surface wherever
     * the task lives, and the detail deep-link resolves for the Inbox too. See the block comment
     * above the implementation in `ChecklistRepositoryImpl` for the full rationale — this is a
     * deliberate choice, not a missed filter.
     */
    fun observeRemindersInRange(fromMs: Long, toMs: Long): Flow<List<TodayReminderInfo>>

    /**
     * [observeRemindersInRange] plus the tasks that are already done (`isDone = true`), for a calendar
     * that keeps them on their day.
     *
     * A done one-shot is on its own date. A done REPEATING task is done on the day it was ticked, and
     * its later occurrences are undone: it comes back on them.
     *
     * The default body exists only for test doubles and has no done tasks.
     */
    fun observeRemindersInRangeWithDone(fromMs: Long, toMs: Long): Flow<List<TodayReminderInfo>> =
        observeRemindersInRange(fromMs, toMs)

    /**
     * One-shot version of [observeRemindersInRange] for use in suspend contexts.
     */
    suspend fun getRemindersInRange(fromMs: Long, toMs: Long): List<TodayReminderInfo>

    // Priority
    /**
     * Toggles the priority of a single fill item between 0 (normal) and 1 (starred).
     *
     * Performs a dual update: both the fill (for the detail screen) and the checklist template
     * (for the edit screen) are updated atomically to keep them in sync.
     *
     * Returns [Result.failure] if the fill or item is not found.
     */
    suspend fun togglePriority(fillId: Long, itemId: String): Result<Unit>

    // Attachments
    // Items are stored as JSON inside the fill row — no dedicated SQL column.
    // Both helpers follow the dual-update pattern: fill updated via updateFill();
    // attachments do NOT propagate to the checklist template (per-fill data only).

    /**
     * Appends [attachment] to [itemId] inside fill [fillId].
     * Internally loads the fill, calls [ChecklistFillItem.withAttachmentAdded], then [updateFill].
     */
    suspend fun addAttachment(fillId: Long, itemId: String, attachment: Attachment)

    /**
     * Removes the attachment identified by [attachmentId] from [itemId] inside fill [fillId].
     * Internally loads the fill, calls [ChecklistFillItem.withAttachmentRemoved], then [updateFill].
     * No-op if [attachmentId] is not found.
     */
    suspend fun removeAttachment(fillId: Long, itemId: String, attachmentId: String)

    // Fills (instances)
    fun getFillsByChecklistId(checklistId: Long): Flow<List<ChecklistFill>>
    fun getDefaultFillByChecklistId(checklistId: Long): Flow<ChecklistFill?>
    fun getAdditionalFillsByChecklistId(checklistId: Long): Flow<List<ChecklistFill>>
    suspend fun getFillById(id: Long): ChecklistFill?
    suspend fun getFillCountByChecklistId(checklistId: Long): Int
    suspend fun addFill(fill: ChecklistFill): Long
    suspend fun updateFill(fill: ChecklistFill)

    /**
     * ALARM-driven fill bookkeeping (advance or end the item repeat, clear a folder's fired
     * one-shot) written LOCAL ONLY: no PENDING_UPLOAD, no `updatedAt` bump, no parent touch.
     *
     * Why: the sync merge SKIPS the remote snapshot for a PENDING_UPLOAD row and then pushes the
     * local copy over the cloud. A background write that dirtied a stale fill would revert a newer
     * cloud edit — e.g. «✅ Done» tapped on a Telegram reminder, or items added on web / in the bot
     * / via MCP. User edits keep using [updateFill].
     *
     * Consequence, accepted: a later pull may bring the cloud value of the reminder fields back
     * (say, an already-fired `reminderAt`). Harmless — the phone treats past times as fired and
     * does not re-notify them.
     *
     * The default body exists ONLY for test doubles; it delegates to the syncing [updateFill] and
     * is NOT local-only. `ChecklistRepositoryImpl` overrides it.
     */
    suspend fun updateFillLocalOnlyFromAlarm(fill: ChecklistFill) = updateFill(fill)

    /**
     * [updateFillLocalOnlyFromAlarm] for one item, read and written as one step: [change] gets the item
     * as it is stored now, and a tick or an edit made anywhere in the fill meanwhile is not lost.
     * Nothing is written when [change] returns the same item.
     *
     * @return the item after [change], or null when it, or its fill, is gone.
     *
     * The default body exists ONLY for test doubles and is not one step.
     */
    suspend fun updateItemLocalOnlyFromAlarm(fillId: Long, itemId: String, change: (ChecklistFillItem) -> ChecklistFillItem): ChecklistFillItem? {
        val fill = getFillById(fillId) ?: return null
        val item = fill.items.find { it.id == itemId } ?: return null
        val changed = change(item)
        if (changed != item) updateFillLocalOnlyFromAlarm(fill.copy(items = fill.items.map { if (it.id == itemId) changed else it }))
        return changed
    }

    /**
     * Opens the done repeating tasks whose next day has come (`ChecklistFillItem.reopenedIfDue`), in all fills of the
     * live lists. LOCAL ONLY like [updateFillLocalOnlyFromAlarm]: every device comes to the same result from the same
     * row, so there is nothing to send, and nothing of another device to overwrite. Safe to call at any time.
     *
     * @return whether a task was opened.
     *
     * The default body exists ONLY for test doubles and opens nothing.
     */
    suspend fun reopenDoneRepeats(nowMillis: Long): Boolean = false

    suspend fun deleteFill(fill: ChecklistFill)

    /**
     * Persists a drag-to-reorder atomically: the reordered [fill] and its [checklist] template
     * are written in ONE database transaction with a single shared `updatedAt`.
     *
     * This is the dedicated path for reorder (instead of [updateFill] + [updateChecklistTemplate])
     * to close a sync race: those two calls do separate writes — and [updateFill] additionally
     * dirties the parent checklist with the OLD items before the template write — so a sync push
     * triggered by the parent-table emission could read the stale half, upload it, and stamp it
     * with a fresh `updatedAt`; the real-time listener echo then merged that stale snapshot back
     * over the just-made local order (old order resurrected after leaving the screen).
     *
     * Contract:
     * - Both rows are marked PENDING_UPLOAD with the SAME, monotonic `updatedAt` (>= any value a
     *   concurrent push could have stamped), so the parent's timestamp never goes backwards.
     * - The transaction makes the parent (`checklists`) table emit exactly once, AFTER commit,
     *   already carrying the new order — a push can never observe an intermediate stale state.
     *
     * No fill-id regeneration happens (unlike [updateChecklist]); the caller passes already
     * reconciled fill + template, matching the [updateChecklistTemplate] contract.
     */
    suspend fun reorderItems(fill: ChecklistFill, checklist: Checklist)
}

/**
 * How many places of the free reminder limit are taken: one-off dates of lists, repeats of lists, and
 * tasks whose reminder can still ring. A list with both a date and a repeat takes two. Every free-tier
 * gate compares THIS number with the limit; either half alone lets a user hold twice as many.
 */
suspend fun ChecklistRepository.countRemindersUnderFreeLimit(): Int =
    countActiveReminders() + countActiveRepeatSchedules()

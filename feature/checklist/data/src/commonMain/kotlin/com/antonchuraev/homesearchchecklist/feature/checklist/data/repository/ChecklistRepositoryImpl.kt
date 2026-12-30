package com.antonchuraev.homesearchchecklist.feature.checklist.data.repository

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AppResult
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentCloudStoragePort
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentStoragePort
import com.antonchuraev.homesearchchecklist.core.common.api.currentTimeMillis
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.SyncStatus
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistFillDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistFillEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistItemConverters
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistRow
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistTransactionRunner
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ReminderConverters
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.colorIndexOrNull
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.emojiOrNull
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.toChecklistSafe
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.toDomain
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.toEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Attachment
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistRepeatInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ItemReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.afterRoundReset
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.expandInRange
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.isDoneForGood
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.isReminderActive
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.nextRoundAt
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.reopenedIfDue
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.repeatDueAt
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.tickedOccurrenceAt
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.normalizeProjectEmoji
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ChecklistRepositoryImpl(
    private val checklistDao: ChecklistDao,
    private val fillDao: ChecklistFillDao,
    private val attachmentStorage: AttachmentStoragePort,
    private val attachmentCloudStorage: AttachmentCloudStoragePort,
    private val transactionRunner: ChecklistTransactionRunner,
    private val logger: AppLogger,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ChecklistRepository {

    /** For what the caller must not wait for: without a network Storage retries for minutes. */
    private val cloudCleanupScope = CoroutineScope(SupervisorJob() + dispatcher)

    // Converters instantiated once; reused by the crash-tolerant checklists mapping below.
    private val itemConverters = ChecklistItemConverters()

    // Checklists (templates)
    // Reads raw, nullable ChecklistRows and recovers each corrupt row (NULL name/items, or invalid
    // items JSON) to safe defaults instead of throwing. A single bad row in the accumulated OPFS DB
    // used to kill this flow and every collector (all four Home boot flows) → infinite spinner on
    // the prod web origin. See ChecklistRow.toChecklistSafe.
    //
    // The sync push listens to this stream, so only an identical table is left out: every edit that has to
    // be uploaded moves `updatedAt`, and `touchForSync` after a fill edit still comes through.
    override val checklists: Flow<List<Checklist>> = checklistDao.observeChecklistRows()
        .distinctUntilChanged()
        .map { rows -> rows.map { it.toChecklistSafe(itemConverters, reminderConverters, logger) } }
        .mappedOffTheCollector()

    /**
     * Overrides the interface's in-memory `filterNot { it.isInbox }` with a SQL-level filter so the
     * Inbox row never even reaches the mapper. Same crash-tolerant ChecklistRow path as [checklists].
     *
     * Silent when only the sync fields have moved: each emission makes the screens subscribe to the fills
     * of every list again, and a tick anywhere (then its upload) used to cost them that. So `updatedAt`
     * and `syncStatus` of what a long-lived collector holds may be old; [checklists] has them fresh.
     */
    override val projects: Flow<List<Checklist>> = checklistDao.observeProjectRows()
        .distinctUntilChanged { old, new -> old.size == new.size && old.indices.all { old[it].showsTheSameAs(new[it]) } }
        .map { rows -> rows.map { it.toChecklistSafe(itemConverters, reminderConverters, logger) } }
        .mappedOffTheCollector()

    /**
     * The same query as [checklists], but only the Inbox row is decoded. Silent when only its sync fields
     * have moved, see [projects].
     */
    override fun observeInbox(): Flow<Checklist?> = checklistDao.observeChecklistRows()
        .map { rows -> rows.firstOrNull { it.isInbox } }
        .distinctUntilChanged { old, new -> if (old == null || new == null) old == new else old.showsTheSameAs(new) }
        .map { it?.toChecklistSafe(itemConverters, reminderConverters, logger) }
        .mappedOffTheCollector()

    private fun ChecklistRow.showsTheSameAs(other: ChecklistRow): Boolean =
        this == other.copy(updatedAt = updatedAt, syncStatus = syncStatus)

    /**
     * Room decodes its rows off the main thread, but operators after its flow run where the flow is
     * collected, and the screens collect on main. Conflated, as Room's own flow is: without it [flowOn]
     * would keep up to 64 outdated lists for a slow collector, and the sync would push once for each.
     */
    private fun <T> Flow<T>.mappedOffTheCollector(): Flow<T> = flowOn(dispatcher).conflate()

    /**
     * Writes [fill] as edited now and marks its parent, together: observers never see one without the other.
     * Call it inside a transaction.
     *
     * The sync push is triggered by writes to the CHECKLISTS table (SessionCoordinator observes
     * `repository.checklists`). A fill-only edit (checkbox, note, cover, name) never touches that table, so
     * without the touch the push would fire late, on the next unrelated change. It also advances the
     * document's updatedAt for cross-device LWW: fills are embedded in the parent's cloud document.
     */
    private suspend fun writeFillForSync(fill: ChecklistFillEntity, now: Long = currentTimeMillis()): Long {
        val id = fillDao.insert(fill.copy(updatedAt = now, syncStatus = SyncStatus.PENDING_UPLOAD.value))
        checklistDao.touchForSync(fill.checklistId, now)
        return id
    }

    /** [write]s columns of the list's row and marks it for sync, in one transaction. */
    private suspend fun editForSync(checklistId: Long, write: suspend () -> Unit) = transactionRunner.withTransaction {
        write()
        checklistDao.touchForSync(checklistId, currentTimeMillis())
    }

    /**
     * Creates the system Inbox on first use and returns its id; a no-op returning the existing id
     * afterwards.
     *
     * Deliberately does NOT route through [addChecklist]: that helper calls
     * [ChecklistDao.incrementAllPositions] (which would shove every project down by one on the very
     * first Inbox access) and mirrors template items into the default fill (the Inbox starts empty,
     * so there is nothing to mirror). The row is inserted with `position = -1` so it sorts before
     * everything if it is ever read by an unfiltered query — its position is otherwise irrelevant
     * because every ordering read excludes it.
     *
     * The empty default fill is created here too, matching the shape [addChecklist] builds: quick-add
     * writes go to the fill + template PAIR, and a missing default fill would make the first capture
     * silently fail.
     */
    override suspend fun ensureInbox(name: String): Long {
        checklistDao.getInbox()?.let { return it.id }

        val now = currentTimeMillis()
        var inboxId = 0L
        transactionRunner.withTransaction {
            inboxId = checklistDao.insert(
                ChecklistEntity(
                    name = name,
                    items = emptyList(),
                    position = -1,
                    isInbox = true,
                    cloudId = generateCloudId(),
                    updatedAt = now,
                    syncStatus = SyncStatus.PENDING_UPLOAD.value,
                )
            )
            fillDao.insert(
                ChecklistFill(
                    checklistId = inboxId,
                    name = "",
                    items = emptyList(),
                    createdAt = now,
                    isDefault = true,
                    cloudId = generateCloudId(),
                    updatedAt = now,
                    syncStatus = SyncStatus.PENDING_UPLOAD.value,
                ).toEntity()
            )
        }
        logger.info(TAG, "ensureInbox: created system inbox id=$inboxId")
        return inboxId
    }

    /**
     * Demotes the system Inbox back to an ordinary project — the CONTROL-arm rollback path. See the
     * interface KDoc for why the app must be able to do this at all.
     *
     * Uses the plain `update` path rather than a dedicated `UPDATE ... SET isInbox = 0` query so the
     * DAO surface the CONTROL arm compiles against is not touched at all.
     *
     * PENDING_UPLOAD + a fresh `updatedAt` are load-bearing for the LOCAL device: the pull merge SKIPs
     * rows with local pending edits, so a listener echo carrying the old `isInbox = true` cannot
     * re-flag the row before our push lands.
     *
     * The demotion is **local-effective only.** Pushing `isInbox = false` does NOT clear the flag on
     * other devices: `mergeRemoteChecklist` applies `remote.isInbox || local.isInbox` (write-once), so
     * a remote `false` can never turn a local `true` off. That merge rule is deliberate — it stops an
     * older build's document from demoting a live v2 Inbox — and the consequence is a residual
     * mixed-arm case: on one account running v2 on the phone and control on a tablet, the v2 device
     * re-flags the row on its next push and this rollback de-flags it again on the control device's
     * next launch. Each pass marks the row PENDING_UPLOAD, so it is a slow per-launch sync ping-pong
     * with the row appearing and disappearing from the control device's Projects list. Known residual,
     * NOT self-healing; it ends when both installs land on the same arm.
     *
     * `position` is set explicitly rather than left at [ensureInbox]'s -1: [addChecklist] runs
     * `incrementAllPositions()`, which bumps the Inbox row too, so after a couple of new checklists
     * its position has drifted into the middle of the list — the recovered tasks would surface exactly
     * where the user is least likely to notice them. -1 puts it back on top for the next
     * [reindexPositions] to compact to 0.
     */
    override suspend fun clearInboxFlag(): Boolean {
        val inbox = checklistDao.getInbox() ?: return false
        val now = currentTimeMillis()
        checklistDao.update(
            inbox.copy(
                isInbox = false,
                position = -1,
                updatedAt = now,
                syncStatus = SyncStatus.PENDING_UPLOAD.value,
            )
        )
        logger.info(
            TAG,
            "clearInboxFlag: de-flagged system inbox id=${inbox.id} — it is an ordinary project now",
        )
        return true
    }

    override suspend fun addChecklist(checklist: Checklist): Long {
        val now = currentTimeMillis()
        val entity = checklist.toEntity().copy(
            position = 0,
            cloudId = checklist.cloudId ?: generateCloudId(),
            updatedAt = now,
            syncStatus = SyncStatus.PENDING_UPLOAD.value,
        )
        val defaultFill = ChecklistFill(
            checklistId = 0L, // the row's id, once it has one
            name = "",
            items = checklist.items.map { item ->
                ChecklistFillItem(
                    text = item.text,
                    checked = false,
                    note = null,
                    templateItemId = item.id,
                )
            },
            createdAt = now,
            isDefault = true,
            cloudId = generateCloudId(),
            updatedAt = now,
            syncStatus = SyncStatus.PENDING_UPLOAD.value,
        )
        var checklistId = 0L
        transactionRunner.withTransaction {
            checklistDao.incrementAllPositions()
            checklistId = checklistDao.insert(entity)
            fillDao.insert(defaultFill.copy(checklistId = checklistId).toEntity())
        }

        return checklistId
    }

    override suspend fun updateChecklist(checklist: Checklist) = transactionRunner.withTransaction {
        writeChecklistRow(checklist, currentTimeMillis())

        // Sync default fill items with updated checklist items.
        // Reconcile by the stable templateItemId link, falling back to text for legacy fill
        // rows written before the link existed. Crucially we now PRESERVE the matched fill
        // item (id/checked/note/reminders/attachments) instead of rebuilding it from scratch —
        // the old text-keyed rebuild regenerated every fill item id and dropped per-item
        // reminders + attachments on any template edit.
        val defaultFillEntity = fillDao.getDefaultFillByChecklistId(checklist.id)
        if (defaultFillEntity != null) {
            // Backfill-compatible: match by the stable templateItemId, fall back to text for
            // legacy fill rows written before the link existed.
            val byLink = defaultFillEntity.items.associateBy { it.templateItemId }
            val byText = defaultFillEntity.items.associateBy { it.text }
            val updatedItems = checklist.items.map { templateItem ->
                val existing = byLink[templateItem.id] ?: byText[templateItem.text]
                if (existing != null) {
                    // Preserve the matched fill item's id/checked/note/reminders/attachments;
                    // (re)attach the link and mirror the (possibly edited) template text.
                    existing.withTemplateItemId(templateItem.id).withText(templateItem.text)
                } else {
                    ChecklistFillItem(
                        text = templateItem.text,
                        checked = false,
                        note = null,
                        templateItemId = templateItem.id,
                    )
                }
            }
            fillDao.insert(defaultFillEntity.copy(items = updatedItems))
        }
    }

    override suspend fun updateChecklistTemplate(checklist: Checklist) {
        transactionRunner.withTransaction { writeChecklistRow(checklist, currentTimeMillis()) }
    }

    /**
     * Writes the list's row as edited, with the STORED colour and emoji: the caller's copy may be older
     * than the last choice, and a domain null cannot say "taken off" (see `ProjectAppearanceColumns.kt`).
     * Call it inside a transaction.
     */
    private suspend fun writeChecklistRow(checklist: Checklist, now: Long) {
        val edited = checklist.toEntity()
        val stored = checklistDao.getById(checklist.id)
        checklistDao.update(
            edited.copy(
                updatedAt = now,
                syncStatus = SyncStatus.PENDING_UPLOAD.value,
                colorIndex = if (stored != null) stored.colorIndex else edited.colorIndex,
                emoji = if (stored != null) stored.emoji else edited.emoji,
            ),
        )
    }

    override suspend fun deleteChecklist(checklist: Checklist) {
        val fillsForChecklist = fillDao.getAllFillsByChecklistId(checklist.id)
        for (fill in fillsForChecklist) {
            // Delete cloud objects before the local files: a cloud orphan silently consumes the
            // user's Storage quota forever, whereas a stray local file is reclaimed on the next
            // delete. fill.items is List<ChecklistFillItem>, same shape on entity and domain.
            deleteCloudObjects(fill.items.flatMap { it.attachments })
            attachmentStorage.deleteAttachmentsForFill(fill.id)
        }

        transactionRunner.withTransaction {
            checklistDao.softDelete(checklist.id, currentTimeMillis())
            reindexPositions()
        }
    }

    override suspend fun getChecklistById(id: Long): Checklist? {
        return checklistDao.getById(id)?.toDomain()
    }

    override fun observeChecklistById(id: Long): Flow<Checklist?> {
        return checklistDao.observeChecklistById(id).distinctUntilChanged()
            .map { it?.toDomain() }
            .mappedOffTheCollector()
    }

    // Display preferences
    override suspend fun setSeparateCompleted(checklistId: Long, value: Boolean) {
        checklistDao.setSeparateCompleted(checklistId, value)
    }

    override suspend fun setAutoDeleteCompleted(checklistId: Long, value: Boolean) {
        checklistDao.setAutoDeleteCompleted(checklistId, value)
    }

    override suspend fun setFoldersEnabled(checklistId: Long, value: Boolean) {
        // Mark the parent dirty so this per-checklist setting propagates cross-device.
        // The column update above does not touch syncStatus/updatedAt, so without this the
        // change would only push on the next unrelated checklist edit (the existing gap for
        // setSeparateCompleted/setAutoDeleteCompleted). touchForSync also bumps updatedAt for
        // other devices' Last-Write-Wins merge and skips rows already PENDING_DELETE.
        editForSync(checklistId) { checklistDao.setFoldersEnabled(checklistId, value) }
    }

    override suspend fun updateChecklistAppearance(checklistId: Long, colorIndex: Int?, emoji: String?) {
        require(colorIndex == null || colorIndex >= 0) { "colorIndex must not be negative: $colorIndex" }
        val updated = checklistDao.updateAppearance(checklistId, colorIndex, normalizeProjectEmoji(emoji), currentTimeMillis())
        if (updated == 0) logger.warning(TAG, "updateChecklistAppearance: checklist $checklistId is gone, nothing written")
    }

    // One-shot reminders
    //
    // Every checklist-level reminder column below is a synced field (the server-side Telegram
    // reminder trigger reads it from Firestore), and none of the column UPDATEs touches
    // syncStatus/updatedAt — so each one goes through editForSync, exactly like setFoldersEnabled.
    override suspend fun setReminder(checklistId: Long, reminderAt: Long?) {
        editForSync(checklistId) { checklistDao.updateReminder(checklistId, reminderAt) }
    }

    // Alarm bookkeeping: local only, no touchForSync (see ChecklistRepository's schedule comment —
    // a dirty stale row would be pushed over a newer cloud edit).
    override suspend fun clearFiredReminder(checklistId: Long) {
        transactionRunner.withTransaction {
            val reminderAt = checklistDao.getById(checklistId)?.reminderAt
            // The alarm may come a second early, but not a minute: a later date is not the one that rang.
            if (reminderAt != null && reminderAt <= currentTimeMillis() + 60_000L) checklistDao.updateReminder(checklistId, null)
        }
    }

    override suspend fun setReminderFullScreen(checklistId: Long, fullScreen: Boolean) {
        editForSync(checklistId) { checklistDao.updateReminderFullScreen(checklistId, fullScreen) }
    }

    override suspend fun countActiveReminders(): Int {
        val now = currentTimeMillis()
        // Checklist-level one-shot reminders still in the future (original behavior preserved)
        val checklistOneShot = checklistDao.countActiveReminders(now)
        // Per-item reminders: scan all fills in-memory, the additional ones too.
        // Items are serialized JSON — not SQL-queryable columns.
        // Counts each item whose reminder can still ring (one-shot ahead OR recurring, not done):
        // a fired date and a done task keep their fields but must not eat the free limit.
        // Note: checklist-level repeat schedules are NOT included here — countRemindersUnderFreeLimit()
        // adds them.
        val itemReminderCount = fillsWithReminders().sumOf { entity ->
            entity.items.count { item -> item.isReminderActive(now) }
        }
        return checklistOneShot + itemReminderCount
    }

    /** A deleted list keeps its fills until a sync removes it; its reminders are gone for the user. */
    private suspend fun fillsWithReminders(): List<ChecklistFillEntity> {
        val deletedListIds = checklistDao.getDeletedIds().toSet()
        return fillDao.getAllLiveFills().filter { it.checklistId !in deletedListIds }
    }

    override suspend fun getActiveReminders(): List<ChecklistReminderInfo> {
        return checklistDao.getActiveReminders(currentTimeMillis())
    }

    override suspend fun getDefaultFillOneShot(checklistId: Long): ChecklistFill? {
        return fillDao.getDefaultFillByChecklistId(checklistId)?.toDomain()
    }

    // Independent repeat schedule

    private val reminderConverters = ReminderConverters()

    override suspend fun setRepeatSchedule(
        checklistId: Long,
        rule: ReminderRepeatRule,
        timeOfDayMinutes: Int,
        firstTriggerAt: Long
    ) {
        val ruleJson = reminderConverters.repeatRuleToString(rule)
        editForSync(checklistId) { checklistDao.setRepeatSchedule(checklistId, ruleJson, timeOfDayMinutes, firstTriggerAt) }
    }

    override suspend fun advanceRepeatSchedule(
        checklistId: Long,
        nextAt: Long?,
        newCount: Int
    ) {
        // Alarm/recovery bookkeeping: local only, NO touchForSync. Marking a possibly stale row
        // PENDING_UPLOAD makes the merge skip the remote snapshot and push this copy over it,
        // wiping newer edits from web / the bot / MCP. The server computes occurrences itself.
        checklistDao.advanceRepeatSchedule(checklistId, nextAt, newCount)
    }

    override suspend fun clearRepeatSchedule(checklistId: Long) {
        editForSync(checklistId) { checklistDao.clearRepeatSchedule(checklistId) }
    }

    // End condition reached in the background: local only, same reason as advanceRepeatSchedule.
    override suspend fun clearFinishedRepeatSchedule(checklistId: Long) {
        checklistDao.clearRepeatSchedule(checklistId)
    }

    override suspend fun resetDefaultFillChecks(checklistId: Long) = transactionRunner.withTransaction {
        val defaultFillEntity = fillDao.getDefaultFillByChecklistId(checklistId)
        if (defaultFillEntity != null) {
            // Reset the checked state and the past date of the done items (afterRoundReset);
            // preserve id, note, weekday, priority, attachments, the template link, repeats, and
            // the reminders of undone items. Re-creating items from text alone would wipe them all.
            val now = currentTimeMillis()
            val resetItems = defaultFillEntity.items.map { it.afterRoundReset(now) }
            writeFillForSync(defaultFillEntity.copy(items = resetItems), now)
        }
    }

    override suspend fun countActiveRepeatSchedules(): Int {
        return checklistDao.countActiveRepeatSchedules()
    }

    override suspend fun getActiveRepeatSchedules(): List<ChecklistRepeatInfo> {
        return checklistDao.getActiveRepeatSchedules(currentTimeMillis())
    }

    override suspend fun getPastDueRepeatSchedules(nowMillis: Long): List<ChecklistRepeatInfo> {
        return checklistDao.getPastDueRepeatSchedules(nowMillis)
    }

    // Analytics
    override suspend fun getTotalAdditionalFillCount(): Int {
        return fillDao.getTotalAdditionalFillCount()
    }

    override suspend fun getAllItemRemindersForRescheduling(): List<ItemReminderInfo> {
        return fillsWithReminders().flatMap { entity ->
            entity.items
                // A done item keeps its reminder fields but has no alarm; neither has a muted one.
                // A done repeating one has the alarm of the day it comes back on.
                .filter { item -> item.hasActiveReminder && item.alarmEnabled && (!item.checked || item.nextRoundAt() != null) }
                .map { item ->
                    ItemReminderInfo(
                        checklistId = entity.checklistId,
                        fillId = entity.id,
                        itemId = item.id,
                        reminderAt = item.reminderAt.takeUnless { item.checked },
                        repeatRule = item.repeatRule,
                        repeatNextAt = item.repeatDueAt(),
                        repeatOccurrenceCount = item.repeatOccurrenceCount
                    )
                }
        }
    }

    // Priority

    override suspend fun togglePriority(fillId: Long, itemId: String): Result<Unit> {
        // 1. Load fill
        val fillEntity = fillDao.getById(fillId)
            ?: return Result.failure(IllegalStateException("Fill $fillId not found"))

        // 2. Find and toggle the item in the fill
        val itemIndex = fillEntity.items.indexOfFirst { it.id == itemId }
        if (itemIndex == -1) {
            return Result.failure(IllegalStateException("Item $itemId not found in fill $fillId"))
        }

        return runCatching {
            val item = fillEntity.items[itemIndex]
            val newPriority = if (item.priority == 0) 1 else 0
            val updatedFillItems = fillEntity.items.toMutableList().also {
                it[itemIndex] = item.withPriority(newPriority)
            }

            // 3. Persist updated fill — mark dirty so the priority change syncs to the cloud.
            val now = currentTimeMillis()
            transactionRunner.withTransaction {
                fillDao.insert(fillEntity.copy(
                    items = updatedFillItems,
                    updatedAt = now,
                    syncStatus = SyncStatus.PENDING_UPLOAD.value,
                ))

                // 4. Dual update: sync priority to the matching template item.
                // Match by the stable templateItemId link, falling back to text for legacy fill
                // rows that predate the link. Text fallback can mis-target when two items share the
                // same text, but the link makes the common case exact.
                val checklistEntity = checklistDao.getById(fillEntity.checklistId)
                if (checklistEntity != null) {
                    val updatedTemplateItems = checklistEntity.items.map { templateItem ->
                        val matches = if (item.templateItemId != null) {
                            templateItem.id == item.templateItemId
                        } else {
                            templateItem.text == item.text
                        }
                        if (matches) {
                            templateItem.withPriority(newPriority)
                        } else {
                            templateItem
                        }
                    }
                    checklistDao.update(checklistEntity.copy(
                        items = updatedTemplateItems,
                        updatedAt = now,
                        syncStatus = SyncStatus.PENDING_UPLOAD.value,
                    ))
                }
            }
        }
    }

    override suspend fun deleteCompletedItems(checklistId: Long): Int {
        val fill = getDefaultFillOneShot(checklistId) ?: return 0
        // A repeating task that comes back is done for its day only.
        val completedItems = fill.items.filter { it.isDoneForGood() }
        if (completedItems.isEmpty()) return 0

        // Identify the template rows to drop. Prefer the stable link; fall back to text only for
        // legacy fill rows without a link. Splitting the sets keeps the text fallback from also
        // deleting a same-text sibling whose fill row was NOT checked.
        val completedLinkIds = completedItems.mapNotNull { it.templateItemId }.toSet()
        val completedLegacyTexts = completedItems.filter { it.templateItemId == null }.map { it.text }.toSet()

        // Dual-write, same as the AI-chat dispatcher and ChecklistDetailViewModel:
        // fill (detail screen) and template (edit screen), both marked dirty for sync.
        transactionRunner.withTransaction {
            writeFillForSync(fill.copy(items = fill.items.filterNot { it.isDoneForGood() }).toEntity())

            val checklist = getChecklistById(checklistId)
            if (checklist != null) {
                val remainingTemplateItems = checklist.items.filterNot { templateItem ->
                    templateItem.id in completedLinkIds || templateItem.text in completedLegacyTexts
                }
                writeChecklistRow(checklist.copy(items = remainingTemplateItems), currentTimeMillis())
            }
        }

        return completedItems.size
    }

    // Attachments

    override suspend fun addAttachment(fillId: Long, itemId: String, attachment: Attachment) {
        val fillEntity = fillDao.getById(fillId) ?: return
        val updatedItems = fillEntity.items.map { item ->
            if (item.id == itemId) item.withAttachmentAdded(attachment) else item
        }
        transactionRunner.withTransaction { writeFillForSync(fillEntity.copy(items = updatedItems)) }
    }

    override suspend fun removeAttachment(fillId: Long, itemId: String, attachmentId: String) {
        val fillEntity = fillDao.getById(fillId) ?: return

        // Find the attachment path before removing it from the domain model,
        // so we can clean up the file. File delete happens first — DB orphan (if persist
        // fails) is safer than file orphan (silently consumes user storage forever).
        val targetItem = fillEntity.items.firstOrNull { it.id == itemId }
        val targetAttachment = targetItem?.attachments?.firstOrNull { it.id == attachmentId }
        // Cloud object first (orphan there leaks Storage quota), then the local cache. Not waited for: the
        // caller holds the queue that every other write of a fill waits in.
        val storagePath = targetAttachment?.storagePath
        if (storagePath != null) {
            cloudCleanupScope.launch(start = CoroutineStart.UNDISPATCHED) { deleteCloudObject(storagePath) }
        }
        val attachmentPath = targetAttachment?.path
        if (attachmentPath != null) {
            attachmentStorage.deleteAttachment(attachmentPath)
        }

        val updatedItems = fillEntity.items.map { item ->
            if (item.id == itemId) item.withAttachmentRemoved(attachmentId) else item
        }
        transactionRunner.withTransaction { writeFillForSync(fillEntity.copy(items = updatedItems)) }
    }

    /**
     * Best-effort cloud cleanup for a set of attachments: delete the Storage object behind every
     * attachment that has already been uploaded ([Attachment.storagePath] != null). Idempotent at
     * the port (a missing object is Success), so re-deletes are safe.
     *
     * A failed cloud delete is logged but never propagated — local deletion and the DB write must
     * still proceed (the user expects the item gone locally even if the network is down). The
     * accepted v1 trade-off: an offline delete can strand the object in the cloud, because we do
     * not yet keep a pending-cloud-delete queue.
     */
    private suspend fun deleteCloudObjects(attachments: List<Attachment>) {
        attachments.forEach { attachment ->
            attachment.storagePath?.let { deleteCloudObject(it) }
        }
    }

    /** Single-object variant of [deleteCloudObjects]; logs on [AppResult.Error], never throws. */
    private suspend fun deleteCloudObject(storagePath: String) {
        when (val result = attachmentCloudStorage.delete(storagePath)) {
            is AppResult.Error -> logger.error(
                TAG,
                "Failed to delete cloud attachment object: $storagePath",
                result.exception,
            )
            else -> Unit
        }
    }

    // Weekly mode
    override suspend fun getWeeklyChecklistCount(): Int {
        return checklistDao.getWeeklyChecklistCount()
    }

    override val weeklyChecklistCount: Flow<Int> = checklistDao.observeWeeklyChecklistCount()

    // Fills (instances)
    //
    // A write to any fill runs the query of every observed list again, hence distinctUntilChanged: the
    // fills it has not changed stay silent.
    override fun getFillsByChecklistId(checklistId: Long): Flow<List<ChecklistFill>> {
        return fillDao.observeFillsByChecklistId(checklistId).distinctUntilChanged()
            .map { list -> list.map { it.toDomain() } }
            .mappedOffTheCollector()
    }

    override fun getDefaultFillByChecklistId(checklistId: Long): Flow<ChecklistFill?> {
        return fillDao.observeDefaultFillByChecklistId(checklistId).distinctUntilChanged()
            .map { it?.toDomain() }
            .mappedOffTheCollector()
    }

    override fun getAdditionalFillsByChecklistId(checklistId: Long): Flow<List<ChecklistFill>> {
        return fillDao.observeAdditionalFillsByChecklistId(checklistId).distinctUntilChanged()
            .map { list -> list.map { it.toDomain() } }
            .mappedOffTheCollector()
    }

    override suspend fun getFillById(id: Long): ChecklistFill? {
        return fillDao.getById(id)?.toDomain()
    }

    override suspend fun getFillCountByChecklistId(checklistId: Long): Int {
        return fillDao.getCountByChecklistId(checklistId)
    }

    override suspend fun addFill(fill: ChecklistFill): Long {
        val entity = fill.toEntity().copy(cloudId = fill.cloudId ?: generateCloudId())
        var id = 0L
        transactionRunner.withTransaction { id = writeFillForSync(entity) }
        return id
    }

    override suspend fun updateFill(fill: ChecklistFill) {
        transactionRunner.withTransaction { writeFillForSync(fill.toEntity()) }
    }

    override suspend fun updateFillLocalOnlyFromAlarm(fill: ChecklistFill) {
        // Keep the row's STORED sync metadata (not the caller's copy, which may be older): no
        // PENDING_UPLOAD, no updatedAt bump, no parent touch — see the interface KDoc.
        val stored = fillDao.getById(fill.id)
        if (stored == null) {
            logger.warning(TAG, "updateFillLocalOnlyFromAlarm: fill ${fill.id} is gone, alarm bookkeeping skipped")
            return
        }
        fillDao.insert(
            fill.toEntity().copy(
                updatedAt = stored.updatedAt,
                syncStatus = stored.syncStatus,
                isDeleted = stored.isDeleted,
            ),
        )
    }

    override suspend fun updateItemLocalOnlyFromAlarm(
        fillId: Long,
        itemId: String,
        change: (ChecklistFillItem) -> ChecklistFillItem,
    ): ChecklistFillItem? {
        var result: ChecklistFillItem? = null
        transactionRunner.withTransaction {
            val stored = fillDao.getById(fillId)?.takeUnless { it.isDeleted }
            val item = stored?.items?.find { it.id == itemId }
            if (stored != null && item != null) {
                val changed = change(item)
                // The sync metadata stays as stored — see updateFillLocalOnlyFromAlarm.
                if (changed != item) fillDao.insert(stored.copy(items = stored.items.map { if (it.id == itemId) changed else it }))
                result = changed
            }
        }
        return result
    }

    override suspend fun reopenDoneRepeats(nowMillis: Long): Boolean {
        fun ChecklistFillEntity.reopened() = items.map { it.reopenedIfDue(nowMillis) }
        // Asked after every change of the tables, and almost always there is nothing to write.
        if (fillsWithReminders().none { it.reopened() != it.items }) return false
        var reopened = false
        transactionRunner.withTransaction {
            for (stored in fillsWithReminders()) {
                val items = stored.reopened()
                if (items == stored.items) continue
                // The sync metadata stays as stored, see updateFillLocalOnlyFromAlarm.
                fillDao.insert(stored.copy(items = items))
                reopened = true
            }
        }
        return reopened
    }

    override suspend fun deleteFill(fill: ChecklistFill) {
        // Clean up attachments before removing the DB row.
        // Cloud objects first (orphan there leaks the user's Storage quota), then the local files.
        // A DB orphan is recoverable on the next delete; a file/cloud orphan is not.
        deleteCloudObjects(fill.items.flatMap { it.attachments })
        attachmentStorage.deleteAttachmentsForFill(fill.id)
        // Fills live inside the parent checklist's Firestore document. A hard local delete
        // leaves no PENDING_UPLOAD tombstone for the sync push to act on, so the parent
        // must be re-uploaded (now missing this fill) for other devices' per-fill
        // reconciliation to drop it too. Bump the parent so pushPendingChanges picks it up.
        editForSync(fill.checklistId) { fillDao.deleteById(fill.id) }
    }

    override suspend fun reorderItems(fill: ChecklistFill, checklist: Checklist) {
        // ONE shared timestamp for both rows: keeps the parent's updatedAt monotonic and equal to
        // the fill's, so neither half looks "older" to a later merge.
        val now = currentTimeMillis()

        // Atomic: both writes commit together, so Room's InvalidationTracker fires the `checklists`
        // observer (which drives the sync push in MainScreenViewModel) only ONCE, post-commit, with
        // the new order already in place. Critically we do NOT call updateFill() here: that path
        // also touchForSync()es the parent with the OLD items and commits before the template write,
        // opening the exact window where a push could upload the stale snapshot and have its echo
        // clobber the local reorder. Both rows inside one transaction remove that window entirely.
        transactionRunner.withTransaction {
            fillDao.insert(
                fill.toEntity().copy(
                    updatedAt = now,
                    syncStatus = SyncStatus.PENDING_UPLOAD.value,
                )
            )
            writeChecklistRow(checklist, now)
        }
    }

    override suspend fun reorderChecklists(orderedIds: List<Long>) {
        transactionRunner.withTransaction {
            orderedIds.forEachIndexed { index, id -> checklistDao.updatePosition(id, index) }
        }
    }

    /**
     * Compacts `position` to 0..n-1 over the PROJECTS only. The system Inbox is skipped on purpose:
     * it is excluded from every ordering read, so letting its position drift is harmless, while
     * including it here would leave a permanent gap in the Projects sequence.
     * A no-op difference in the control arm, where no Inbox row exists.
     */
    private suspend fun reindexPositions() {
        val all = checklistDao.getAllProjectsOrderedByPosition()
        all.forEachIndexed { index, entity ->
            if (entity.position != index) {
                checklistDao.updatePosition(entity.id, index)
            }
        }
    }

    // ─── Today reminders ───
    //
    // Both scans read the UNFILTERED [ChecklistDao.observeChecklists] on purpose — Inbox reminders
    // DO belong on Today and Calendar. Rationale, so nobody "fixes" this into observeProjectRows():
    //
    //  * A reminder is a promise the user made to themselves. Filtering by where the task happens to
    //    live would silently drop it from Today and Calendar — the two surfaces whose entire job is
    //    "everything due now" — and a dropped reminder is a far worse defect than an Inbox row
    //    appearing in a list. An Inbox task can carry a reminder legitimately: it may have been set
    //    before triage, or synced in from another device's quick capture.
    //  * The deep-link resolves. Tapping the row opens the checklist detail screen, which reads
    //    [observeChecklistById] — deliberately unfiltered — so the Inbox opens like any checklist
    //    even though Projects does not list it. In the v2 arm the Inbox is a first-class tab anyway.
    //  * Zero difference for the CONTROL arm: no row there is ever flagged, so these queries return
    //    exactly the same data as before the experiment. Switching to a filtered query would change
    //    the SQL that control runs — the thing the Inbox queries were kept additive to avoid.
    //
    // The one visible artefact is the parent name reading "Inbox" on such a row, which is accurate —
    // as long as the screen prints it via `checklistDisplayName`, keyed on `TodayReminderInfo.isInbox`
    // (the stored `checklistName` is frozen in the language that created the row).

    override fun observeRemindersInRange(fromMs: Long, toMs: Long): Flow<List<TodayReminderInfo>> =
        observeReminders(fromMs, toMs, includeDone = false)

    override fun observeRemindersInRangeWithDone(fromMs: Long, toMs: Long): Flow<List<TodayReminderInfo>> =
        observeReminders(fromMs, toMs, includeDone = true)

    private fun observeReminders(fromMs: Long, toMs: Long, includeDone: Boolean): Flow<List<TodayReminderInfo>> {
        // We cannot express per-item reminders as a SQL predicate — fill items are stored as one JSON
        // blob per row, not as columns — so both tables are scanned in memory on every tick.
        //
        // BOTH sources must be OBSERVABLE queries. This used to read the fills through
        // `flow { emit(fillDao.getAllDefaultFills()) }`, which looks like "the fills, as a flow" and is
        // not: that flow completes after one emission, and `combine` then keeps serving that first
        // snapshot for the whole subscription. Per-item reminders live ONLY inside fill rows, so a task
        // captured from the Today/Calendar dock could never enter the list — the checklists half kept
        // ticking (updateFill touches the parent for sync), the transform kept re-running against the
        // frozen fills, and the screen recomputed the same empty list. It only "fixed itself" after
        // leaving the tab for >5 s, i.e. once WhileSubscribed(5000) dropped the subscription and the
        // one-shot ran again. Covered by ChecklistRepositoryImplTest
        // `observeRemindersInRange_itemReminderCapturedWhileSubscribed_reEmitsWithTheNewTask`.
        return combine(
            checklistDao.observeChecklists(),
            fillDao.observeAllDefaultFills(),
        ) { checklistEntities, fillEntities ->
            buildRemindersInRange(checklistEntities, fillEntities, fromMs, toMs, includeDone)
        }
            // Two observable sources mean a single capture may tick this twice (the fill and the parent
            // that updateFill touches for sync), and most writes to either table change
            // nothing inside the window at all. TodayReminderInfo is a data class, so an equal list is
            // by definition nothing new to draw — dropping it keeps both tabs off the recomposition
            // treadmill without ever hiding a real change.
            .distinctUntilChanged()
            .mappedOffTheCollector()
    }

    override suspend fun getRemindersInRange(fromMs: Long, toMs: Long): List<TodayReminderInfo> {
        val checklistEntities = checklistDao.observeChecklists().first()
        val fillEntities = fillDao.getAllDefaultFills()
        return withContext(dispatcher) {
            buildRemindersInRange(checklistEntities, fillEntities, fromMs, toMs, includeDone = false)
        }
    }

    /**
     * Scans checklists and default fills to collect all reminders in [fromMs]..[toMs].
     *
     * Checklist-level: [ChecklistEntity.reminderAt] (one-shot) or [ChecklistEntity.repeatNextAt] (recurring).
     * Item-level: [ChecklistFillItem.reminderAt] (one-shot) or [ChecklistFillItem.repeatNextAt] (recurring).
     *
     * A fill entity is keyed by checklistId — we resolve the checklist name via the entities list
     * rather than a separate DB query.
     */
    companion object {
        private const val TAG = "ChecklistRepository"

        @OptIn(ExperimentalUuidApi::class)
        fun generateCloudId(): String = Uuid.random().toString()
    }

    private fun buildRemindersInRange(
        checklistEntities: List<ChecklistEntity>,
        fillEntities: List<ChecklistFillEntity>,
        fromMs: Long,
        toMs: Long,
        includeDone: Boolean,
    ): List<TodayReminderInfo> {
        val result = mutableListOf<TodayReminderInfo>()
        val nowMillis = currentTimeMillis()

        // Build the parent lookup once. The Inbox flag rides along so the screens can print the
        // localized Inbox name — the stored one is frozen in the language that created the row.
        val parentById = checklistEntities.associateBy { it.id }

        // ── Checklist-level reminders ──
        for (entity in checklistEntities) {
            // Recurring — expand all occurrences in [fromMs..toMs] using the rule,
            // not just the single scheduled next-fire stored in repeatNextAt.
            val rule = entity.repeatRule
            val repeatNextAt = entity.repeatNextAt
            val occurrences = if (rule != null && repeatNextAt != null) {
                rule.expandInRange(
                    startTriggerMillis = repeatNextAt,
                    startOccurrenceCount = entity.repeatOccurrenceCount,
                    fromMs = fromMs,
                    toMs = toMs,
                    nowMillis = nowMillis,
                )
            } else {
                emptyList()
            }
            // One-shot reminder — skipped when a recurring occurrence lands on the same instant.
            // Consumers key rows by (checklistId, reminderAt) (Today LazyColumn `cl_<id>_<at>`), so
            // emitting both crashed with "Key was already used" (Crashlytics 159e2535, v1.23.0).
            // The recurring entry wins: it carries the recurring indicator, and the alarm fires
            // once either way. A one-shot at a unique instant is still emitted.
            val reminderAt = entity.reminderAt
            if (reminderAt != null && reminderAt in fromMs..toMs && reminderAt !in occurrences) {
                result += TodayReminderInfo.ChecklistLevel(
                    checklistId = entity.id,
                    checklistName = entity.name,
                    reminderAt = reminderAt,
                    isRecurring = false,
                    isInbox = entity.isInbox,
                    colorIndex = colorIndexOrNull(entity.colorIndex),
                    emoji = emojiOrNull(entity.emoji),
                    repeatRule = rule,
                    repeatTimeOfDayMinutes = entity.repeatTimeOfDayMinutes,
                )
            }
            occurrences.forEach { occurrenceMs ->
                result += TodayReminderInfo.ChecklistLevel(
                    checklistId = entity.id,
                    checklistName = entity.name,
                    reminderAt = occurrenceMs,
                    isRecurring = true,
                    isInbox = entity.isInbox,
                    colorIndex = colorIndexOrNull(entity.colorIndex),
                    emoji = emojiOrNull(entity.emoji),
                    repeatRule = rule,
                    repeatTimeOfDayMinutes = entity.repeatTimeOfDayMinutes,
                )
            }
        }

        // ── Per-item reminders (from default fills) ──
        for (fillEntity in fillEntities) {
            val parent = parentById[fillEntity.checklistId] ?: continue
            val checklistName = parent.name
            val colorIndex = colorIndexOrNull(parent.colorIndex)
            val emoji = emojiOrNull(parent.emoji)
            val folderIds = parent.items.filter { it.isFolder }.map { it.id }.toSet()
            for (item in fillEntity.items) {
                val itemRule = item.repeatRule
                // The occurrence a done repeating task was ticked at. It keeps its reminder fields, but nothing of
                // that day is still due.
                val tickedAt = if (includeDone) item.tickedOccurrenceAt()?.takeIf { it in fromMs..toMs } else null
                // Recurring — same expansion pattern as checklist-level. A done one goes on from its next round.
                val itemRepeatNextAt = item.repeatDueAt()
                val dueOccurrences = if (itemRule != null && itemRepeatNextAt != null) {
                    itemRule.expandInRange(
                        startTriggerMillis = itemRepeatNextAt,
                        startOccurrenceCount = item.repeatOccurrenceCount + if (itemRepeatNextAt == item.repeatNextAt) 0 else 1,
                        fromMs = if (item.checked) maxOf(fromMs, itemRepeatNextAt) else fromMs,
                        toMs = toMs,
                        nowMillis = nowMillis,
                    )
                } else {
                    emptyList()
                }
                val itemOccurrences = listOfNotNull(tickedAt) + dueOccurrences
                // One-shot — same dedupe as checklist-level: the Today key is
                // `il_<fillId>_<itemId>_<at>`, so a one-shot on a recurring instant is dropped.
                val reminderAt = item.reminderAt.takeIf { includeDone || !item.checked }
                if (reminderAt != null && reminderAt in fromMs..toMs && reminderAt !in itemOccurrences) {
                    result += TodayReminderInfo.ItemLevel(
                        checklistId = fillEntity.checklistId,
                        checklistName = checklistName,
                        fillId = fillEntity.id,
                        itemId = item.id,
                        itemText = item.text,
                        reminderAt = reminderAt,
                        isRecurring = false,
                        priority = item.priority,
                        isInbox = parent.isInbox,
                        colorIndex = colorIndex,
                        emoji = emoji,
                        repeatRule = itemRule,
                        repeatTimeOfDayMinutes = item.repeatTimeOfDayMinutes,
                        isDone = item.checked,
                        isFolder = item.templateItemId in folderIds,
                        alarmEnabled = item.alarmEnabled,
                    )
                }
                itemOccurrences.forEach { occurrenceMs ->
                    result += TodayReminderInfo.ItemLevel(
                        checklistId = fillEntity.checklistId,
                        checklistName = checklistName,
                        fillId = fillEntity.id,
                        itemId = item.id,
                        itemText = item.text,
                        reminderAt = occurrenceMs,
                        isRecurring = true,
                        priority = item.priority,
                        isInbox = parent.isInbox,
                        colorIndex = colorIndex,
                        emoji = emoji,
                        repeatRule = itemRule,
                        repeatTimeOfDayMinutes = item.repeatTimeOfDayMinutes,
                        isDone = occurrenceMs == tickedAt,
                        isFolder = item.templateItemId in folderIds,
                        alarmEnabled = item.alarmEnabled,
                    )
                }
            }
        }

        return result
    }
}

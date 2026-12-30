package com.antonchuraev.homesearchchecklist.feature.checklist.data.repository

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AppResult
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentCloudStoragePort
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentStoragePort
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistFillDao
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistFillEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistRow
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistTransactionRunner
import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.toDomain
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Attachment
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistRepeatInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatEndCondition
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.SyncStatus
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Behaviour tests for [ChecklistRepositoryImpl] fill <-> template reconciliation (folders Phase 0).
 *
 * Phase 0 introduced a stable [ChecklistFillItem.templateItemId] link and changed
 * [ChecklistRepositoryImpl.updateChecklist] to reconcile the default fill by that link
 * (text as a legacy fallback) instead of rebuilding every fill item from the template text.
 * The old text-keyed rebuild regenerated every fill item id on each template edit, dropping
 * per-item checked/note/reminders/attachments and collapsing duplicate-text items.
 *
 * These are green coverage tests: they must PASS on the fixed code and FAIL if the
 * reconciliation regresses to id-regeneration or text-only matching.
 */
class ChecklistRepositoryImplTest {

    // ─── Tests: updateChecklist preserves fill state by the stable link ──────

    @Test
    fun updateChecklist_templateItemTextEdited_preservesFillIdCheckedNoteReminderAttachmentByLink() = runTest {
        // A template with one item, edited from "Buy milk" -> "Buy oat milk".
        val templateItem = ChecklistItem(text = "Buy milk")
        val checklist = Checklist(id = 1L, name = "Groceries", items = listOf(templateItem))
        checklistDao.checklists.add(checklist.toEntityRow())

        // The default fill carries rich per-item state linked to the template item.
        val attachment = sampleAttachment("att_1")
        val fillItem = ChecklistFillItem(
            text = "Buy milk",
            checked = true,
            note = "2% only",
            templateItemId = templateItem.id,
        )
            .withReminderAt(1_700_000_000_000L)
            .withAttachmentAdded(attachment)
        val originalFillItemId = fillItem.id
        fillDao.fills.add(defaultFillRow(id = 10L, checklistId = 1L, items = listOf(fillItem)))

        // Edit the template item text and save through updateChecklist.
        val editedChecklist = checklist.copy(items = listOf(templateItem.withText("Buy oat milk")))
        newRepo().updateChecklist(editedChecklist)

        val savedFill = fillDao.fills.single { it.id == 10L }
        val savedItem = savedFill.items.single()

        // id must NOT be regenerated (the core Phase 0 bug) — it is the LazyColumn key and
        // the anchor for the fill's checked/note/reminder/attachment state.
        assertEquals(originalFillItemId, savedItem.id, "fill item id must survive a template text edit")
        // Per-item state must be carried over intact.
        assertTrue(savedItem.checked, "checked state must be preserved")
        assertEquals("2% only", savedItem.note, "note must be preserved")
        assertEquals(1_700_000_000_000L, savedItem.reminderAt, "per-item reminder must be preserved")
        assertEquals(listOf(attachment), savedItem.attachments, "per-item attachment must be preserved")
        // The link is (re)attached and the edited template text is mirrored onto the fill.
        assertEquals(templateItem.id, savedItem.templateItemId, "template link must be preserved")
        assertEquals("Buy oat milk", savedItem.text, "edited template text must be mirrored onto the fill")
    }

    @Test
    fun updateChecklist_duplicateTextItems_preservesPerItemStateByLink() = runTest {
        // Two template items with IDENTICAL text but distinct ids — the case that broke
        // under text-only reconciliation (both collapse to a single byText entry).
        val firstItem = ChecklistItem(text = "Milk")
        val secondItem = ChecklistItem(text = "Milk")
        val checklist = Checklist(id = 1L, name = "Groceries", items = listOf(firstItem, secondItem))
        checklistDao.checklists.add(checklist.toEntityRow())

        // Each fill item links to a distinct template item and holds DIFFERENT state.
        val firstFill = ChecklistFillItem(
            text = "Milk",
            checked = true,
            note = "from the corner shop",
            templateItemId = firstItem.id,
        )
        val secondFill = ChecklistFillItem(
            text = "Milk",
            checked = false,
            note = "oat",
            templateItemId = secondItem.id,
        )
        val firstFillId = firstFill.id
        val secondFillId = secondFill.id
        fillDao.fills.add(defaultFillRow(id = 10L, checklistId = 1L, items = listOf(firstFill, secondFill)))

        // Save with the duplicate-text items unchanged (e.g. a checklist rename Edit-save).
        newRepo().updateChecklist(checklist.copy(name = "Weekly Groceries"))

        val savedItems = fillDao.fills.single { it.id == 10L }.items
        assertEquals(2, savedItems.size, "duplicate-text items must not collapse or be lost")

        val byLinkFirst = savedItems.single { it.templateItemId == firstItem.id }
        val byLinkSecond = savedItems.single { it.templateItemId == secondItem.id }

        // Each fill item must keep ITS OWN state, matched by link — not bleed into the other.
        assertEquals(firstFillId, byLinkFirst.id, "first item id must be stable")
        assertTrue(byLinkFirst.checked, "first item keeps its own checked=true")
        assertEquals("from the corner shop", byLinkFirst.note, "first item keeps its own note")

        assertEquals(secondFillId, byLinkSecond.id, "second item id must be stable")
        assertTrue(!byLinkSecond.checked, "second item keeps its own checked=false")
        assertEquals("oat", byLinkSecond.note, "second item keeps its own note")
    }

    // ─── Tests: resetDefaultFillChecks starts a new round ───────────────────

    @Test
    fun resetDefaultFillChecks_checkedItemWithReminderAndAttachment_clearsCheckedAndReminderOnly() = runTest {
        val templateItem = ChecklistItem(text = "Pack passport")
        val checklist = Checklist(id = 1L, name = "Trip", items = listOf(templateItem))
        checklistDao.checklists.add(checklist.toEntityRow())

        val attachment = sampleAttachment("att_2")
        val fillItem = ChecklistFillItem(
            text = "Pack passport",
            checked = true,
            note = "expires soon",
            templateItemId = templateItem.id,
        )
            .withReminderAt(1_700_000_000_000L)
            .withAttachmentAdded(attachment)
        val originalFillItemId = fillItem.id
        fillDao.fills.add(defaultFillRow(id = 10L, checklistId = 1L, items = listOf(fillItem)))

        newRepo().resetDefaultFillChecks(checklistId = 1L)

        val savedItem = fillDao.fills.single { it.id == 10L }.items.single()
        // The checked state and the done item's old reminder are reset.
        assertTrue(!savedItem.checked, "checked must be cleared by reset")
        // Everything else survives — the regression the Phase 0 change guards against.
        assertEquals(originalFillItemId, savedItem.id, "fill item id must survive reset")
        assertEquals("expires soon", savedItem.note, "note must survive reset")
        assertEquals(null, savedItem.reminderAt, "last round's date must not come back as overdue")
        assertEquals(listOf(attachment), savedItem.attachments, "per-item attachment must survive reset")
        assertEquals(templateItem.id, savedItem.templateItemId, "template link must survive reset")
    }

    @Test
    fun resetDefaultFillChecks_uncheckedItem_keepsItsReminder() = runTest {
        checklistDao.checklists.add(Checklist(id = 1L, name = "Trip", items = emptyList()).toEntityRow())
        val item = ChecklistFillItem(text = "Book hotel", checked = false).withReminderAt(TONIGHT)
        fillDao.fills.add(defaultFillRow(id = 10L, checklistId = 1L, items = listOf(item)))

        newRepo().resetDefaultFillChecks(checklistId = 1L)

        assertEquals(item, fillDao.fills.single().items.single())
    }

    // ─── Tests: a fired date and a done task keep their reminder fields ──────

    private val daily = ReminderRepeatRule(type = RepeatType.DAILY)

    /** Far enough ahead to stay in the future for the repository's wall clock. */
    private val farAhead = 4_000_000_000_000L

    @Test
    fun countActiveReminders_countsOnlyWhatCanStillRing() = runTest {
        val items = listOf(
            ChecklistFillItem(text = "ahead", checked = false).withReminderAt(farAhead),
            ChecklistFillItem(text = "repeats", checked = false).withRepeatRule(daily, 540, farAhead),
            ChecklistFillItem(text = "already rang", checked = false).withReminderAt(1_700_000_000_000L),
            ChecklistFillItem(text = "done", checked = true).withReminderAt(farAhead),
            ChecklistFillItem(text = "done repeat", checked = true).withRepeatRule(daily, 540, farAhead),
        )
        fillDao.fills.add(defaultFillRow(id = 10L, checklistId = 1L, items = items))

        assertEquals(2, newRepo().countActiveReminders())
    }

    @Test
    fun itemRemindersForRescheduling_skipDoneAndMutedItems() = runTest {
        val open = ChecklistFillItem(text = "open", checked = false).withReminderAt(farAhead)
        val items = listOf(
            open,
            ChecklistFillItem(text = "done", checked = true).withReminderAt(farAhead),
            ChecklistFillItem(text = "muted", checked = false).withReminderAt(farAhead).withAlarmEnabled(false),
        )
        fillDao.fills.add(defaultFillRow(id = 10L, checklistId = 1L, items = items))

        assertEquals(listOf(open.id), newRepo().getAllItemRemindersForRescheduling().map { it.itemId })
    }

    @Test
    fun remindersInRange_leaveOutDoneItems() = runTest {
        checklistDao.checklists.add(Checklist(id = 1L, name = "Trip", items = emptyList()).toEntityRow())
        val open = ChecklistFillItem(text = "open", checked = false).withReminderAt(TONIGHT)
        val items = listOf(
            open,
            ChecklistFillItem(text = "done", checked = true).withReminderAt(TONIGHT),
            ChecklistFillItem(text = "done repeat", checked = true).withRepeatRule(daily, 540, TONIGHT),
        )
        fillDao.fills.add(defaultFillRow(id = 10L, checklistId = 1L, items = items))

        val shown = newRepo().getRemindersInRange(DAY_START, DAY_END).filterIsInstance<TodayReminderInfo.ItemLevel>()
        assertEquals(listOf(open.id), shown.map { it.itemId })
    }

    // ─── Tests: removeAttachment cleans up the cloud object ──────────────────

    @Test
    fun removeAttachment_attachmentHasStoragePath_deletesCloudObject() = runTest {
        val checklist = Checklist(id = 1L, name = "Trip", items = emptyList())
        checklistDao.checklists.add(checklist.toEntityRow())

        // One item carrying an attachment that has already been uploaded (storagePath != null).
        val storagePath = "users/uid-1/attachments/10/item-1/att_3.jpg"
        val attachment = sampleAttachment("att_3", storagePath = storagePath)
        val fillItem = ChecklistFillItem(text = "Pack", checked = false)
            .withAttachmentAdded(attachment)
        fillDao.fills.add(defaultFillRow(id = 10L, checklistId = 1L, items = listOf(fillItem)))

        newRepo().removeAttachment(fillId = 10L, itemId = fillItem.id, attachmentId = attachment.id)

        // The cloud object behind the removed attachment must be deleted exactly once.
        assertEquals(
            listOf(storagePath),
            attachmentCloudStorage.deletedPaths,
            "removeAttachment must delete the uploaded attachment's cloud object",
        )
        // And the attachment is gone from the persisted fill.
        val savedItem = fillDao.fills.single { it.id == 10L }.items.single { it.id == fillItem.id }
        assertTrue(savedItem.attachments.isEmpty(), "attachment must be removed from the fill")
    }

    @Test
    fun removeAttachment_attachmentWithoutStoragePath_skipsCloudDelete() = runTest {
        val checklist = Checklist(id = 1L, name = "Trip", items = emptyList())
        checklistDao.checklists.add(checklist.toEntityRow())

        // Attachment never uploaded (storagePath == null): nothing to delete in the cloud.
        val attachment = sampleAttachment("att_4", storagePath = null)
        val fillItem = ChecklistFillItem(text = "Pack", checked = false)
            .withAttachmentAdded(attachment)
        fillDao.fills.add(defaultFillRow(id = 10L, checklistId = 1L, items = listOf(fillItem)))

        newRepo().removeAttachment(fillId = 10L, itemId = fillItem.id, attachmentId = attachment.id)

        assertTrue(
            attachmentCloudStorage.deletedPaths.isEmpty(),
            "a never-uploaded attachment (null storagePath) must not trigger a cloud delete",
        )
    }

    /** The caller holds the queue every write of a fill waits in, and Storage retries for minutes without a network. */
    @Test
    fun removeAttachment_doesNotWaitForTheCloud() = runTest {
        checklistDao.checklists.add(Checklist(id = 1L, name = "Trip", items = emptyList()).toEntityRow())
        val attachment = sampleAttachment("att_5", storagePath = "users/uid-1/attachments/10/item-1/att_5.jpg")
        val fillItem = ChecklistFillItem(text = "Pack", checked = false).withAttachmentAdded(attachment)
        fillDao.fills.add(defaultFillRow(id = 10L, checklistId = 1L, items = listOf(fillItem)))
        val network = CompletableDeferred<Unit>()
        attachmentCloudStorage.network = network

        val returned = withTimeoutOrNull(1_000) {
            newRepo().removeAttachment(fillId = 10L, itemId = fillItem.id, attachmentId = attachment.id)
        }
        network.complete(Unit)

        assertNotNull(returned, "a slow cloud must not hold the write")
        assertTrue(fillDao.fills.single { it.id == 10L }.items.single().attachments.isEmpty())
        assertEquals(listOf(attachment.storagePath), attachmentCloudStorage.deletedPaths)
    }

    // ─── Tests: reorderItems persists atomically + monotonically ─────────────

    @Test
    fun reorderItems_marksBothRowsPendingUploadWithOneSharedTimestamp() = runTest {
        // A reorder swaps [A, B] -> [B, A] on both the template and the fill.
        val a = ChecklistItem(text = "A")
        val b = ChecklistItem(text = "B")
        val checklist = Checklist(id = 1L, name = "List", items = listOf(a, b))
        // Pre-existing SYNCED rows with an OLD updatedAt (so we can assert the bump is forward).
        checklistDao.checklists.add(checklist.toEntityRow().copy(updatedAt = 100L))
        val fillA = ChecklistFillItem(text = "A", checked = false, templateItemId = a.id)
        val fillB = ChecklistFillItem(text = "B", checked = false, templateItemId = b.id)
        fillDao.fills.add(
            defaultFillRow(id = 10L, checklistId = 1L, items = listOf(fillA, fillB)).copy(updatedAt = 100L),
        )

        val reorderedChecklist = checklist.copy(items = listOf(b, a))
        val reorderedFill = ChecklistFill(
            id = 10L,
            checklistId = 1L,
            name = "",
            items = listOf(fillB, fillA),
            isDefault = true,
        )

        newRepo().reorderItems(reorderedFill, reorderedChecklist)

        val savedChecklist = checklistDao.checklists.single { it.id == 1L }
        val savedFill = fillDao.fills.single { it.id == 10L }

        // New order persisted on both.
        assertEquals(listOf("B", "A"), savedChecklist.items.map { it.text }, "template order persisted")
        assertEquals(listOf("B", "A"), savedFill.items.map { it.text }, "fill order persisted")

        // Both dirtied for sync.
        assertEquals(SyncStatus.PENDING_UPLOAD.value, savedChecklist.syncStatus, "template marked PENDING_UPLOAD")
        assertEquals(SyncStatus.PENDING_UPLOAD.value, savedFill.syncStatus, "fill marked PENDING_UPLOAD")

        // ONE shared timestamp, and it is monotonic (strictly newer than the prior 100L) — so the
        // parent's updatedAt can never look "older" than the fill's to a later push/merge.
        assertEquals(
            savedChecklist.updatedAt,
            savedFill.updatedAt,
            "the reorder must stamp the SAME updatedAt on the fill and the template",
        )
        assertTrue(
            savedChecklist.updatedAt >= 100L,
            "the reordered checklist updatedAt must be monotonic (never move backwards)",
        )
    }

    // ─── Tests: deleteCompletedItems removes only checked rows (dual-write) ────

    @Test
    fun deleteCompletedItems_removesCheckedFromFillAndTemplate_keepsUnchecked_returnsCount() = runTest {
        val milk = ChecklistItem(text = "Milk")
        val bread = ChecklistItem(text = "Bread")
        val eggs = ChecklistItem(text = "Eggs")
        val checklist = Checklist(id = 1L, name = "Groceries", items = listOf(milk, bread, eggs))
        checklistDao.checklists.add(checklist.toEntityRow())
        fillDao.fills.add(
            defaultFillRow(
                id = 10L,
                checklistId = 1L,
                items = listOf(
                    ChecklistFillItem(text = "Milk", checked = true, templateItemId = milk.id),
                    ChecklistFillItem(text = "Bread", checked = true, templateItemId = bread.id),
                    ChecklistFillItem(text = "Eggs", checked = false, templateItemId = eggs.id),
                ),
            ),
        )

        val removed = newRepo().deleteCompletedItems(1L)

        assertEquals(2, removed, "both checked rows are removed")
        val savedFill = fillDao.fills.single { it.id == 10L }
        assertEquals(listOf("Eggs"), savedFill.items.map { it.text }, "fill keeps only the unchecked row")
        assertEquals(SyncStatus.PENDING_UPLOAD.value, savedFill.syncStatus, "the fill is marked dirty")
        val savedTemplate = checklistDao.checklists.single { it.id == 1L }
        assertEquals(
            listOf("Eggs"),
            savedTemplate.items.map { it.text },
            "the template mirrors the removal by the stable link",
        )
        assertEquals(SyncStatus.PENDING_UPLOAD.value, savedTemplate.syncStatus, "the template is marked dirty")
    }

    @Test
    fun deleteCompletedItems_noCheckedRows_isNoOpReturningZero() = runTest {
        val milk = ChecklistItem(text = "Milk")
        checklistDao.checklists.add(Checklist(id = 1L, name = "Groceries", items = listOf(milk)).toEntityRow())
        fillDao.fills.add(
            defaultFillRow(
                id = 10L,
                checklistId = 1L,
                items = listOf(ChecklistFillItem(text = "Milk", checked = false, templateItemId = milk.id)),
            ),
        )

        val removed = newRepo().deleteCompletedItems(1L)

        assertEquals(0, removed, "nothing checked → nothing removed")
        val savedFill = fillDao.fills.single { it.id == 10L }
        assertEquals(SyncStatus.SYNCED.value, savedFill.syncStatus, "no checked rows → no write, the fill stays clean")
    }

    /** Done for its day only, so not completed: deleting it would take its next days away too. */
    @Test
    fun deleteCompletedItems_keepsARepeatThatComesBack_andRemovesOneThatDoesNot() = runTest {
        val tickedAt = 1_800_000_000_000L // 2027-01-15
        val rows = listOf(
            ChecklistFillItem(text = "Tablets", checked = false).withRepeatRule(daily, 540, tickedAt),
            ChecklistFillItem(text = "Last injection", checked = false)
                .withRepeatRule(daily.copy(endCondition = RepeatEndCondition.AfterCount(1)), 540, tickedAt),
            ChecklistFillItem(text = "Milk", checked = false),
        ).map { it.withChecked(true, tickedAt) }
        checklistDao.checklists.add(Checklist(id = 1L, name = "Health", items = rows.map { ChecklistItem(text = it.text) }).toEntityRow())
        fillDao.fills.add(defaultFillRow(id = 10L, checklistId = 1L, items = rows))

        assertEquals(2, newRepo().deleteCompletedItems(1L))
        assertEquals(listOf(rows.first()), fillDao.fills.single().items)
        assertEquals(listOf("Tablets"), checklistDao.checklists.single().items.map { it.text })

        assertEquals(0, newRepo().deleteCompletedItems(1L), "nothing else to delete")
        assertEquals(listOf(rows.first()), fillDao.fills.single().items)
    }

    // ─── Tests: clearInboxFlag demotes the Inbox without losing anything ──────

    /**
     * The CONTROL-arm rollback. A flagged row is invisible to `projects`, to every picker, to the
     * widget query and to MCP, and only the v2 Inbox tab can read it — so a control user must be able
     * to get it back as an ordinary project, with its name and tasks intact.
     */
    @Test
    fun clearInboxFlag_flaggedRowExists_demotesItToAProjectPreservingContent() = runTest {
        val task = ChecklistItem(text = "Call the dentist")
        val inboxRow = Checklist(id = 7L, name = "Inbox", items = listOf(task))
            .toEntityRow()
            .copy(isInbox = true, position = -1)
        checklistDao.checklists.add(inboxRow)

        val cleared = newRepo().clearInboxFlag()

        assertTrue(cleared, "a flagged row present → the call reports that it repaired something")
        val saved = checklistDao.checklists.single { it.id == 7L }
        assertEquals(false, saved.isInbox, "the flag must be cleared so the row reappears in projects")
        // Nothing may be lost: this is a demotion, not a delete.
        assertEquals("Inbox", saved.name, "the row keeps its name")
        assertEquals(listOf(task), saved.items, "the captured tasks must survive untouched")
        assertEquals(inboxRow.cloudId, saved.cloudId, "same cloud document — this is not a new row")
        // Dirty + newer, so the pull merge SKIPs this row until our push lands and the cleared flag
        // then propagates to the user's other devices.
        assertEquals(SyncStatus.PENDING_UPLOAD.value, saved.syncStatus)
        assertTrue(saved.updatedAt > inboxRow.updatedAt, "updatedAt must move forward for sync LWW")
    }

    /** Idempotent: after the first pass (or in the control arm, which never creates one) it is a no-op. */
    @Test
    fun clearInboxFlag_noFlaggedRow_isNoOpReturningFalse() = runTest {
        checklistDao.checklists.add(Checklist(id = 1L, name = "Groceries", items = emptyList()).toEntityRow())

        assertEquals(false, newRepo().clearInboxFlag(), "nothing flagged → nothing repaired")
        val untouched = checklistDao.checklists.single { it.id == 1L }
        assertEquals(SyncStatus.SYNCED.value, untouched.syncStatus, "an ordinary project must not be dirtied")
    }

    // ─── Tests: observeRemindersInRange keeps emitting while a screen watches ─

    /**
     * The Today/Calendar capture defect. Both tabs subscribe to this flow and stay on screen while
     * the user types, so a task captured there must reach the list without the screen being
     * recreated. The implementation used to combine the live checklists query with a ONE-SHOT
     * `flow { emit(fillDao.getAllDefaultFills()) }`: that flow completes after its single emission,
     * `combine` then replays the cached (stale) fills forever, and per-item reminders live ONLY in
     * fill rows — so the captured task was invisible until the 5 s `WhileSubscribed` window expired
     * and the screen re-subscribed. Failing here means the freeze is back.
     */
    @Test
    fun observeRemindersInRange_itemReminderCapturedWhileSubscribed_reEmitsWithTheNewTask() = runTest {
        checklistDao.checklists.add(Checklist(id = 1L, name = "Inbox", items = emptyList()).toEntityRow())
        fillDao.fills.add(defaultFillRow(id = 10L, checklistId = 1L, items = emptyList()))
        val repo = newRepo()

        val emissions = mutableListOf<List<TodayReminderInfo>>()
        // UnconfinedTestDispatcher, not the default one: the collector has to be ATTACHED before the
        // capture below, exactly as a screen already showing the list is. On the standard dispatcher
        // this collect never starts and every emission list comes back empty, which reads like the
        // bug under test and is not.
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repo.observeRemindersInRange(DAY_START, DAY_END).collect(emissions::add)
        }
        advanceUntilIdle()
        assertEquals(listOf(emptyList<TodayReminderInfo>()), emissions, "nothing scheduled yet")

        // Exactly what TodayViewModel.captureTask writes: fill item carrying the reminder, then the
        // template half of the pair.
        val templateItem = ChecklistItem(text = "Call the dentist")
        val capturedItem = ChecklistFillItem(
            text = "Call the dentist",
            checked = false,
            templateItemId = templateItem.id,
        ).withReminderAt(TONIGHT)
        val fill = fillDao.fills.single { it.id == 10L }.toDomain()
        repo.updateFill(fill.copy(items = fill.items + capturedItem))
        repo.updateChecklistTemplate(
            Checklist(id = 1L, name = "Inbox", items = listOf(templateItem)),
        )
        advanceUntilIdle()

        val latest = emissions.last()
        val captured = latest.filterIsInstance<TodayReminderInfo.ItemLevel>()
            .singleOrNull { it.itemId == capturedItem.id }
        assertNotNull(captured, "the captured task must reach the open screen; got $latest")
        assertEquals("Call the dentist", captured.itemText)
        assertEquals(TONIGHT, captured.reminderAt)
        assertEquals(10L, captured.fillId, "fillId drives the row's deep link into the fill detail")
        assertEquals("Inbox", captured.checklistName)
    }

    /**
     * Guards the other half of the [combine]: a checklist-level reminder edited while the screen is
     * open must keep arriving too. This half was never broken — the assertion is here so a future
     * "just swap the sources" refactor cannot fix the fills side by dropping the checklists side.
     */
    @Test
    fun observeRemindersInRange_checklistLevelReminderSetWhileSubscribed_reEmitsWithIt() = runTest {
        checklistDao.checklists.add(Checklist(id = 1L, name = "Groceries", items = emptyList()).toEntityRow())
        val repo = newRepo()

        val emissions = mutableListOf<List<TodayReminderInfo>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repo.observeRemindersInRange(DAY_START, DAY_END).collect(emissions::add)
        }
        advanceUntilIdle()

        repo.updateChecklistTemplate(
            Checklist(id = 1L, name = "Groceries", items = emptyList(), reminderAt = TONIGHT),
        )
        advanceUntilIdle()

        val reminder = emissions.last().filterIsInstance<TodayReminderInfo.ChecklistLevel>().singleOrNull()
        assertNotNull(reminder, "a checklist-level reminder must reach the open screen; got ${emissions.last()}")
        assertEquals(1L, reminder.checklistId)
        assertEquals(TONIGHT, reminder.reminderAt)
    }

    /** The window still filters: a reminder set for tomorrow must not leak into today's list. */
    @Test
    fun observeRemindersInRange_reminderOutsideTheWindow_isNotEmitted() = runTest {
        checklistDao.checklists.add(Checklist(id = 1L, name = "Inbox", items = emptyList()).toEntityRow())
        val outOfRange = ChecklistFillItem(text = "Next week", checked = false)
            .withReminderAt(DAY_END + 1L)
        fillDao.fills.add(defaultFillRow(id = 10L, checklistId = 1L, items = listOf(outOfRange)))

        val emitted = newRepo().observeRemindersInRange(DAY_START, DAY_END).first()

        assertEquals(emptyList(), emitted, "a reminder past the window end must stay out of the list")
    }

    /**
     * Today/Calendar print the parent checklist's name under each reminder. For the system Inbox the
     * stored name is frozen in the language that created the row, so the screen needs the flag to
     * swap in the localized name — without it an English UI shows "Входящие" there.
     */
    @Test
    fun observeRemindersInRange_inboxParent_isFlaggedOnBothReminderKinds() = runTest {
        checklistDao.checklists.add(
            Checklist(id = 1L, name = "Входящие", items = emptyList()).toEntityRow()
                .copy(isInbox = true, reminderAt = TONIGHT),
        )
        checklistDao.checklists.add(
            Checklist(id = 2L, name = "Groceries", items = emptyList()).toEntityRow()
                .copy(reminderAt = TONIGHT),
        )
        val due = ChecklistFillItem(text = "Call the dentist", checked = false).withReminderAt(TONIGHT)
        fillDao.fills.add(defaultFillRow(id = 10L, checklistId = 1L, items = listOf(due)))
        fillDao.fills.add(defaultFillRow(id = 20L, checklistId = 2L, items = listOf(due)))

        val emitted = newRepo().observeRemindersInRange(DAY_START, DAY_END).first()

        val inboxRows = emitted.filter { it.checklistId == 1L }
        val projectRows = emitted.filter { it.checklistId == 2L }
        assertEquals(2, inboxRows.size, "checklist-level + item-level for the Inbox; got $emitted")
        assertEquals(2, projectRows.size, "checklist-level + item-level for the project; got $emitted")
        assertTrue(inboxRows.all { it.isInbox }, "every Inbox reminder must carry the flag; got $inboxRows")
        assertTrue(projectRows.none { it.isInbox }, "a project must never be flagged; got $projectRows")
    }

    // ─── Tests: one row per (reminder, instant) — the Today LazyColumn key ───

    /**
     * Prod FATAL `Key "cl_<id>_<reminderAt>" was already used` (Today screen, v1.23.0). The screen
     * keys each checklist-level row by `cl_${checklistId}_${reminderAt}`, so two entries for the same
     * checklist at the same instant crash the LazyColumn. A checklist carrying BOTH a one-shot
     * [ChecklistEntity.reminderAt] and a repeat rule whose current occurrence is that same instant
     * must surface ONE row there, not one from each branch of the scan.
     */
    @Test
    fun observeRemindersInRange_checklistOneShotAndRecurringAtSameInstant_emitsOneEntry() = runTest {
        checklistDao.checklists.add(
            Checklist(id = 1L, name = "Groceries", items = emptyList()).toEntityRow().copy(
                reminderAt = TONIGHT,
                repeatRule = ReminderRepeatRule(type = RepeatType.DAILY),
                repeatTimeOfDayMinutes = 18 * 60,
                repeatNextAt = TONIGHT,
            ),
        )

        val emitted = newRepo().observeRemindersInRange(DAY_START, DAY_END).first()

        val atTonight = emitted.filterIsInstance<TodayReminderInfo.ChecklistLevel>()
            .filter { it.checklistId == 1L && it.reminderAt == TONIGHT }
        assertEquals(
            1,
            atTonight.size,
            "one checklist-level row per (checklistId, reminderAt) — the Today LazyColumn key; got $emitted",
        )
    }

    /**
     * Item-level twin of the test above: the Today key is `il_${fillId}_${itemId}_${reminderAt}`, and
     * a default-fill item with BOTH a one-shot [ChecklistFillItem.reminderAt] and a repeat rule firing
     * at that same instant must surface ONE row there.
     */
    @Test
    fun observeRemindersInRange_itemOneShotAndRecurringAtSameInstant_emitsOneEntry() = runTest {
        checklistDao.checklists.add(Checklist(id = 1L, name = "Inbox", items = emptyList()).toEntityRow())
        val item = ChecklistFillItem(text = "Water the plants", checked = false)
            .withReminderAt(TONIGHT)
            .withRepeatRule(
                rule = ReminderRepeatRule(type = RepeatType.DAILY),
                timeOfDayMinutes = 18 * 60,
                nextAt = TONIGHT,
            )
        fillDao.fills.add(defaultFillRow(id = 10L, checklistId = 1L, items = listOf(item)))

        val emitted = newRepo().observeRemindersInRange(DAY_START, DAY_END).first()

        val atTonight = emitted.filterIsInstance<TodayReminderInfo.ItemLevel>()
            .filter { it.fillId == 10L && it.itemId == item.id && it.reminderAt == TONIGHT }
        assertEquals(
            1,
            atTonight.size,
            "one item-level row per (fillId, itemId, reminderAt) — the Today LazyColumn key; got $emitted",
        )
    }

    /** "Every day from the 1st" must not be on the days before it. */
    @Test
    fun observeRemindersInRange_showsNothingBetweenNowAndTheFirstRingOfARepeat() = runTest {
        val day = 86_400_000L
        val now = kotlin.time.Clock.System.now().toEpochMilliseconds()
        val rule = ReminderRepeatRule(type = RepeatType.DAILY)
        checklistDao.checklists.add(
            Checklist(id = 1L, name = "Home", items = emptyList()).toEntityRow()
                .copy(repeatRule = rule, repeatTimeOfDayMinutes = 540, repeatNextAt = now + 10 * day),
        )
        val daily = ChecklistFillItem(text = "Water", checked = false).withRepeatRule(rule, 540, now + 10 * day)
        fillDao.fills.add(defaultFillRow(id = 10L, checklistId = 1L, items = listOf(daily)))

        val rows = newRepo().observeRemindersInRange(now + 60_000L, now + 11 * day + day / 2).first()

        // Halves of a day: a change of the clocks moves the second ring by an hour.
        assertEquals(listOf(10L, 10L, 11L, 11L), rows.map { (it.reminderAt - now + day / 2) / day }.sorted())
    }

    /** A daily list and a daily task, both due next at [next] after [rang] rings; the days they stand on, counted from now. */
    private suspend fun daysOfADailyRepeat(next: Long, rang: Int): List<Long> {
        val day = 86_400_000L
        val now = kotlin.time.Clock.System.now().toEpochMilliseconds()
        val rule = ReminderRepeatRule(type = RepeatType.DAILY)
        checklistDao.checklists.add(
            Checklist(id = 1L, name = "Home", items = emptyList()).toEntityRow()
                .copy(repeatRule = rule, repeatTimeOfDayMinutes = 540, repeatNextAt = now + next, repeatOccurrenceCount = rang),
        )
        val task = ChecklistFillItem(text = "Water", checked = false)
            .withRepeatRule(rule, 540, now + next)
            .withRepeatAdvanced(now + next, rang)
        fillDao.fills.add(defaultFillRow(id = 10L, checklistId = 1L, items = listOf(task)))

        val rows = newRepo().observeRemindersInRange(now - 12 * day, now + next + day / 2).first()
        val days = rows.groupBy({ it is TodayReminderInfo.ItemLevel }, { (it.reminderAt - now - next + 100 * day + day / 2) / day - 100 })
        assertEquals(days[false], days[true], "a list and a task go by one rule")
        return days.getValue(true)
    }

    /** "Every day from the 1st of January" was overdue in the Calendar on the 20th and 24th of December. */
    @Test
    fun observeRemindersInRange_aRepeatThatNeverRang_hasNoPast() = runTest {
        assertEquals(listOf(0L), daysOfADailyRepeat(next = 10 * 86_400_000L, rang = 0))
    }

    @Test
    fun observeRemindersInRange_aRepeatThatRang_keepsThoseDaysAndNoneBeforeItsStart() = runTest {
        assertEquals(listOf(-3L, -2L, -1L, 0L), daysOfADailyRepeat(next = 3_600_000L, rang = 3))
    }

    @Test
    fun observeRemindersInRange_aFirstOccurrenceThatIsLate_stays() = runTest {
        assertEquals(listOf(0L), daysOfADailyRepeat(next = -3_600_000L, rang = 0))
    }

    // ─── Tests: project colour, emoji, repeat rule and done tasks on the reminder entries ──

    @Test
    fun observeRemindersInRange_carriesTheProjectLookAndTheRepeatRule_onBothKinds() = runTest {
        val rule = ReminderRepeatRule(type = RepeatType.DAILY)
        checklistDao.checklists.add(
            Checklist(id = 1L, name = "Trip", items = emptyList()).toEntityRow()
                .copy(colorIndex = 3, emoji = "🧳", repeatRule = rule, repeatTimeOfDayMinutes = 540, repeatNextAt = TONIGHT),
        )
        checklistDao.checklists.add(
            Checklist(id = 2L, name = "Home", items = emptyList()).toEntityRow()
                .copy(colorIndex = -1, emoji = "", reminderAt = TONIGHT),
        )
        val daily = ChecklistFillItem(text = "Water", checked = false).withRepeatRule(rule, 600, TONIGHT)
        fillDao.fills.add(defaultFillRow(id = 10L, checklistId = 1L, items = listOf(daily)))

        val byList = newRepo().observeRemindersInRange(DAY_START, DAY_END).first().groupBy { it.checklistId }

        val trip = byList.getValue(1L)
        assertEquals(setOf(3 to "🧳"), trip.map { it.colorIndex to it.emoji }.toSet())
        assertEquals(setOf<Pair<ReminderRepeatRule?, Int?>>(rule to 540, rule to 600), trip.map { it.repeatRule to it.repeatTimeOfDayMinutes }.toSet())
        val home = byList.getValue(2L).single()
        assertEquals(null to null, home.colorIndex to home.emoji, "taken off reads as not chosen")
        assertEquals(null, home.repeatRule)
    }

    @Test
    fun observeRemindersInRangeWithDone_addsDoneTasks_aRepeatingOneOnlyOnTheDayItWasTicked() = runTest {
        checklistDao.checklists.add(Checklist(id = 1L, name = "Home", items = emptyList()).toEntityRow())
        val open = ChecklistFillItem(text = "Open", checked = false).withReminderAt(TONIGHT)
        val done = ChecklistFillItem(text = "Done", checked = true).withReminderAt(TONIGHT)
        val doneDaily = ChecklistFillItem(text = "Daily", checked = true)
            .withRepeatRule(ReminderRepeatRule(type = RepeatType.DAILY), 18 * 60, TONIGHT)
        fillDao.fills.add(defaultFillRow(id = 10L, checklistId = 1L, items = listOf(open, done, doneDaily)))
        val weekEnd = DAY_END + 6 * 86_400_000L

        fun List<TodayReminderInfo>.rows() = filterIsInstance<TodayReminderInfo.ItemLevel>().map { it.itemText to it.isDone }

        assertEquals(listOf("Open" to false), newRepo().observeRemindersInRange(DAY_START, weekEnd).first().rows())
        assertEquals(
            listOf("Open" to false, "Done" to true, "Daily" to true),
            newRepo().observeRemindersInRangeWithDone(DAY_START, weekEnd).first().rows(),
        )
    }

    // ─── Tests: updateChecklistAppearance ────────────────────────────────────

    @Test
    fun updateChecklistAppearance_normalizesTheEmoji_andRejectsANegativeColor() = runTest {
        checklistDao.checklists.add(Checklist(id = 1L, name = "Trip", items = emptyList()).toEntityRow())
        val repo = newRepo()

        repo.updateChecklistAppearance(1L, colorIndex = 0, emoji = " 🧳🏠 ")
        repo.updateChecklistAppearance(1L, colorIndex = null, emoji = "  ")
        assertFailsWith<IllegalArgumentException> { repo.updateChecklistAppearance(1L, colorIndex = -1, emoji = null) }

        assertEquals(
            listOf<Triple<Long, Int?, String?>>(Triple(1L, 0, "🧳"), Triple(1L, null, null)),
            checklistDao.appearanceWrites,
        )
    }

    /** A screen saves the copy it opened with; a choice made since, or a removal, must survive it. */
    @Test
    fun savingAnOlderCopyOfTheList_keepsTheStoredColorAndEmoji() = runTest {
        val older = Checklist(id = 1L, name = "Trip", items = emptyList(), colorIndex = 1, emoji = "🏠")
        val fill = ChecklistFill(id = 10L, checklistId = 1L, name = "", items = emptyList(), isDefault = true)
        val saves: List<suspend ChecklistRepositoryImpl.() -> Unit> = listOf(
            { updateChecklist(older) },
            { updateChecklistTemplate(older) },
            { reorderItems(fill, older) },
        )
        for (save in saves) {
            for (stored in listOf(3 to "🧳", -1 to "", null to null)) {
                checklistDao.checklists.clear()
                checklistDao.checklists.add(older.toEntityRow().copy(colorIndex = stored.first, emoji = stored.second))
                newRepo().save()
                assertEquals(stored, checklistDao.checklists.single().let { it.colorIndex to it.emoji })
            }
        }
    }

    // ─── Checklist-level reminder edits must reach the cloud ─────────────────

    /**
     * The checklist-level reminder columns (`reminderAt`, `reminderFullScreen`, the repeat schedule)
     * are synced fields, and the Telegram reminder trigger reads them from Firestore. Each column
     * UPDATE leaves `syncStatus`/`updatedAt` alone, so without a `touchForSync` the edit stays on the
     * device until some unrelated edit of the same checklist happens to push the row.
     */
    @Test
    fun checklistLevelReminderEdits_markTheRowForSync() = runTest {
        val edits: List<Pair<String, suspend ChecklistRepositoryImpl.() -> Unit>> = listOf(
            "setReminder" to { setReminder(1L, 1_800_000_000_000L) },
            "setReminderFullScreen" to { setReminderFullScreen(1L, true) },
            "setRepeatSchedule" to {
                setRepeatSchedule(1L, ReminderRepeatRule(type = RepeatType.DAILY), 9 * 60, 1_800_000_000_000L)
            },
            "clearRepeatSchedule" to { clearRepeatSchedule(1L) },
        )
        for ((name, edit) in edits) {
            checklistDao.checklists.clear()
            checklistDao.checklists.add(Checklist(id = 1L, name = "Groceries", items = emptyList()).toEntityRow())

            newRepo().edit()

            val row = checklistDao.checklists.single()
            assertEquals(SyncStatus.PENDING_UPLOAD.value, row.syncStatus, "$name must mark the row dirty")
            assertTrue(row.updatedAt > 100L, "$name must bump updatedAt for the cross-device merge")
        }
    }

    /**
     * Alarm / recovery bookkeeping must stay LOCAL. A PENDING_UPLOAD row skips the remote snapshot
     * on merge and is pushed over the cloud copy, so dirtying a stale row from a background alarm
     * would wipe a newer edit made on web, in the Telegram bot or via MCP.
     */
    @Test
    fun backgroundReminderBookkeeping_doesNotMarkTheRowForSync() = runTest {
        val writes: List<Pair<String, suspend ChecklistRepositoryImpl.() -> Unit>> = listOf(
            "advanceRepeatSchedule" to { advanceRepeatSchedule(1L, 1_800_086_400_000L, 1) },
            "clearFiredReminder" to { clearFiredReminder(1L) },
            "clearFinishedRepeatSchedule" to { clearFinishedRepeatSchedule(1L) },
        )
        for ((name, write) in writes) {
            checklistDao.checklists.clear()
            checklistDao.checklists.add(Checklist(id = 1L, name = "Groceries", items = emptyList()).toEntityRow())

            newRepo().write()

            val row = checklistDao.checklists.single()
            assertEquals(SyncStatus.SYNCED.value, row.syncStatus, "$name must not mark the row dirty")
            assertEquals(100L, row.updatedAt, "$name must not bump updatedAt")
        }
    }

    /**
     * Item twin of the test above: an item reminder fired and the alarm clears it. If this dirtied
     * the fill / parent, the merge would skip the cloud copy and revert a «✅ Done» tapped on the
     * Telegram reminder meanwhile.
     */
    @Test
    fun updateFillLocalOnlyFromAlarm_writesItemsButDoesNotMarkFillOrParentForSync() = runTest {
        checklistDao.checklists.add(Checklist(id = 1L, name = "Groceries", items = emptyList()).toEntityRow())
        val item = ChecklistFillItem(text = "Milk", checked = false).withReminderAt(TONIGHT)
        fillDao.fills.add(defaultFillRow(id = 10L, checklistId = 1L, items = listOf(item)))
        // The caller's copy carries different sync metadata than the stored row: the stored wins.
        val fired = fillDao.fills.single().toDomain().let {
            it.copy(items = listOf(item.withReminderAt(null)), updatedAt = 999L, syncStatus = SyncStatus.PENDING_UPLOAD.value)
        }

        newRepo().updateFillLocalOnlyFromAlarm(fired)

        val fill = fillDao.fills.single()
        assertEquals(null, fill.items.single().reminderAt, "the bookkeeping itself is written")
        assertEquals(SyncStatus.SYNCED.value, fill.syncStatus, "fill must not be marked dirty")
        assertEquals(100L, fill.updatedAt, "fill updatedAt must not move")
        val parent = checklistDao.checklists.single()
        assertEquals(SyncStatus.SYNCED.value, parent.syncStatus, "parent must not be touched")
        assertEquals(100L, parent.updatedAt)
    }

    /** The caller has read the fill before; whatever was written since stays. */
    @Test
    fun updateItemLocalOnlyFromAlarm_changesThatItemOnly_andDoesNotMarkAnythingForSync() = runTest {
        checklistDao.checklists.add(Checklist(id = 1L, name = "Groceries", items = emptyList()).toEntityRow())
        val milk = ChecklistFillItem(text = "Milk", checked = false).withReminderAt(TONIGHT)
        val bread = ChecklistFillItem(text = "Bread", checked = false).withChecked(true, TONIGHT)
        fillDao.fills.add(defaultFillRow(id = 10L, checklistId = 1L, items = listOf(milk, bread)))
        val before = fillDao.fills.single()

        val changed = newRepo().updateItemLocalOnlyFromAlarm(10L, milk.id) { it.withReminderAt(null) }

        assertEquals(milk.withReminderAt(null), changed)
        assertEquals(before.copy(items = listOf(milk.withReminderAt(null), bread)), fillDao.fills.single())
        assertEquals(SyncStatus.SYNCED.value, checklistDao.checklists.single().syncStatus)
        assertEquals(null, newRepo().updateItemLocalOnlyFromAlarm(10L, "gone") { it })
        assertEquals(null, newRepo().updateItemLocalOnlyFromAlarm(99L, milk.id) { it })
    }

    // ─── System under test factory + fakes ───────────────────────────────────

    private val checklistDao = FakeChecklistDao()
    private val fillDao = FakeFillDao()
    private val attachmentStorage = NoopAttachmentStorage
    private val attachmentCloudStorage = RecordingAttachmentCloudStorage()
    private val logger = NoopLogger

    // Pass-through transaction runner: a real Room transaction would just commit both writes
    // together, so for unit purposes invoking the block directly is faithful (the atomicity that
    // matters for the sync race — a single post-commit emission — is a Room-runtime property and
    // is covered by the on-device reorder verification, not the in-memory fakes).
    private val transactionRunner = ChecklistTransactionRunner { block -> block() }

    private fun newRepo() = ChecklistRepositoryImpl(
        checklistDao = checklistDao,
        fillDao = fillDao,
        attachmentStorage = attachmentStorage,
        attachmentCloudStorage = attachmentCloudStorage,
        transactionRunner = transactionRunner,
        logger = logger,
        // The mapping off the collector's thread is on real threads by default, which runTest's clock cannot wait for.
        dispatcher = Dispatchers.Unconfined,
    )

    private fun sampleAttachment(id: String, storagePath: String? = null) = Attachment(
        id = id,
        path = "/data/attachments/$id.jpg",
        fileName = "photo.jpg",
        mimeType = "image/jpeg",
        sizeBytes = 1_000L,
        createdAt = 0L,
        storagePath = storagePath,
    )

    private fun Checklist.toEntityRow() = ChecklistEntity(
        id = id,
        name = name,
        items = items,
        cloudId = "cloud-$id",
        userId = "uid-1",
        updatedAt = 100L,
        syncStatus = SyncStatus.SYNCED.value,
        isDeleted = false,
    )

    private fun defaultFillRow(
        id: Long,
        checklistId: Long,
        items: List<ChecklistFillItem>,
    ) = ChecklistFillEntity(
        id = id,
        checklistId = checklistId,
        name = "",
        coverImagePath = null,
        items = items,
        createdAt = 0L,
        isDefault = true,
        cloudId = "fill-cloud-$id",
        userId = "uid-1",
        updatedAt = 100L,
        syncStatus = SyncStatus.SYNCED.value,
        isDeleted = false,
    )

    /**
     * In-memory [ChecklistDao]. Only the members used by [ChecklistRepositoryImpl] reconciliation
     * carry behaviour; the rest are no-op/empty stubs (this DAO has 30+ members).
     */
    private class FakeChecklistDao : ChecklistDao {
        val checklists = mutableListOf<ChecklistEntity>()
        val appearanceWrites = mutableListOf<Triple<Long, Int?, String?>>()

        /**
         * Stand-in for Room's InvalidationTracker: every write to the table bumps the counter and the
         * observable queries below re-map the current list. Without it the fake is strictly weaker
         * than Room — an observable query that never re-emits would let a frozen list look correct.
         */
        private val writes = MutableStateFlow(0)

        override suspend fun getById(id: Long): ChecklistEntity? =
            checklists.firstOrNull { it.id == id }

        override suspend fun update(checklist: ChecklistEntity) {
            val mapped = checklists.map { if (it.id == checklist.id) checklist else it }
            checklists.clear()
            checklists.addAll(mapped)
            writes.update { it + 1 }
        }

        override suspend fun touchForSync(id: Long, updatedAt: Long) {
            val mapped = checklists.map {
                if (it.id == id && it.syncStatus != SyncStatus.PENDING_DELETE.value) {
                    it.copy(syncStatus = SyncStatus.PENDING_UPLOAD.value, updatedAt = updatedAt)
                } else {
                    it
                }
            }
            checklists.clear()
            checklists.addAll(mapped)
            writes.update { it + 1 }
        }

        override fun observeChecklists(): Flow<List<ChecklistEntity>> =
            writes.map { checklists.filter { entity -> !entity.isDeleted } }

        override suspend fun getInbox(): ChecklistEntity? =
            checklists.firstOrNull { it.isInbox && !it.isDeleted }

        // ── Unused stubs ──
        override fun observeChecklistRows(): Flow<List<ChecklistRow>> = flowOf(emptyList())
        override fun observeProjectRows(): Flow<List<ChecklistRow>> = flowOf(emptyList())
        override fun observeProjects(): Flow<List<ChecklistEntity>> = flowOf(emptyList())
        // Mirrors the getAllOrderedByPosition() stub below — reindexPositions() is not under test here.
        override suspend fun getAllProjectsOrderedByPosition(): List<ChecklistEntity> = emptyList()
        override fun observeChecklistById(id: Long): Flow<ChecklistEntity?> = flowOf(null)
        override suspend fun insert(checklist: ChecklistEntity): Long = checklist.id
        override suspend fun updateSyncStatus(id: Long, status: Int) {}
        override suspend fun softDelete(id: Long, updatedAt: Long) {}
        override suspend fun deleteById(id: Long) {}
        override suspend fun setSeparateCompleted(id: Long, value: Boolean) {}
        override suspend fun setAutoDeleteCompleted(id: Long, value: Boolean) {}
        override suspend fun setFoldersEnabled(id: Long, value: Boolean) {}
        // The SQL itself runs in ChecklistAppearanceDaoTest (host SQLite).
        override suspend fun updateAppearance(id: Long, colorIndex: Int?, emoji: String?, updatedAt: Long): Int {
            appearanceWrites += Triple(id, colorIndex, emoji)
            return checklists.count { it.id == id }
        }
        override suspend fun updatePosition(id: Long, position: Int) {}
        override suspend fun incrementAllPositions() {}
        override suspend fun getAllOrderedByPosition(): List<ChecklistEntity> = emptyList()
        override suspend fun getAllActive(): List<ChecklistEntity> = checklists.filter { !it.isDeleted }
        override suspend fun updateReminder(id: Long, reminderAt: Long?) {}
        override suspend fun updateReminderFullScreen(id: Long, fullScreen: Boolean) {}
        override suspend fun getDeletedIds(): List<Long> = checklists.filter { it.isDeleted }.map { it.id }
        override suspend fun countActiveReminders(nowMillis: Long): Int = 0
        override suspend fun getActiveReminders(nowMillis: Long): List<ChecklistReminderInfo> = emptyList()
        override suspend fun setRepeatSchedule(id: Long, repeatRuleJson: String?, timeMinutes: Int?, nextAt: Long?) {}
        override suspend fun advanceRepeatSchedule(id: Long, nextAt: Long?, newCount: Int) {}
        override suspend fun clearRepeatSchedule(id: Long) {}
        override suspend fun countActiveRepeatSchedules(): Int = 0
        override suspend fun getActiveRepeatSchedules(nowMillis: Long): List<ChecklistRepeatInfo> = emptyList()
        override suspend fun getPastDueRepeatSchedules(nowMillis: Long): List<ChecklistRepeatInfo> = emptyList()
        override suspend fun getPendingSync(): List<ChecklistEntity> = emptyList()
        override suspend fun getByCloudId(cloudId: String): ChecklistEntity? = null
        override suspend fun getSyncedCloudIds(): List<String> = emptyList()
        override suspend fun assignUserIdToAll(userId: String) {}
        override suspend fun assignCloudId(id: Long, cloudId: String) {}
        override suspend fun markSynced(id: Long, status: Int, updatedAt: Long) {}
        override suspend fun getWeeklyChecklistCount(): Int = 0
        override fun observeWeeklyChecklistCount(): Flow<Int> = flowOf(0)
    }

    /** In-memory [ChecklistFillDao] — same approach as [FakeChecklistDao]. */
    private class FakeFillDao : ChecklistFillDao {
        val fills = mutableListOf<ChecklistFillEntity>()

        /** See [FakeChecklistDao.writes] — same InvalidationTracker stand-in for `checklist_fills`. */
        private val writes = MutableStateFlow(0)

        override suspend fun getDefaultFillByChecklistId(checklistId: Long): ChecklistFillEntity? =
            fills.firstOrNull { it.checklistId == checklistId && it.isDefault && !it.isDeleted }

        override suspend fun getById(id: Long): ChecklistFillEntity? = fills.firstOrNull { it.id == id }

        override suspend fun insert(fill: ChecklistFillEntity): Long {
            fills.removeAll { it.id == fill.id }
            fills.add(fill)
            writes.update { it + 1 }
            return fill.id
        }

        override fun observeAllDefaultFills(): Flow<List<ChecklistFillEntity>> =
            writes.map { fills.filter { fill -> fill.isDefault } }

        // ── Unused stubs ──
        override fun observeFillsByChecklistId(checklistId: Long): Flow<List<ChecklistFillEntity>> = flowOf(emptyList())
        override fun observeDefaultFillByChecklistId(checklistId: Long): Flow<ChecklistFillEntity?> = flowOf(null)
        override fun observeAdditionalFillsByChecklistId(checklistId: Long): Flow<List<ChecklistFillEntity>> = flowOf(emptyList())
        override suspend fun getCountByChecklistId(checklistId: Long): Int = 0
        override suspend fun getTotalAdditionalFillCount(): Int = 0
        override suspend fun getAllDefaultFills(): List<ChecklistFillEntity> = fills.filter { it.isDefault }
        override suspend fun getAllLiveFills(): List<ChecklistFillEntity> = fills.filter { !it.isDeleted }
        override suspend fun getAllFillsByChecklistId(checklistId: Long): List<ChecklistFillEntity> =
            fills.filter { it.checklistId == checklistId }
        override suspend fun deleteById(id: Long) {
            fills.removeAll { it.id == id }
            writes.update { it + 1 }
        }
        override suspend fun deleteByChecklistId(checklistId: Long) {
            fills.removeAll { it.checklistId == checklistId }
            writes.update { it + 1 }
        }
        override suspend fun getPendingSync(): List<ChecklistFillEntity> = emptyList()
        override suspend fun getByCloudId(cloudId: String): ChecklistFillEntity? = null
        override suspend fun getSyncedFillCloudIds(checklistId: Long): List<String> = emptyList()
        override suspend fun updateSyncStatus(id: Long, status: Int) {}
        override suspend fun markSynced(id: Long, status: Int, updatedAt: Long) {}
        override suspend fun assignUserIdToAll(userId: String) {}
        override suspend fun assignCloudId(id: Long, cloudId: String) {}
        override suspend fun getActiveFillsByChecklistId(checklistId: Long): List<ChecklistFillEntity> =
            fills.filter { it.checklistId == checklistId && !it.isDeleted }
    }

    /** Reconciliation never stores/deletes files, so a no-op storage suffices. */
    private object NoopAttachmentStorage : AttachmentStoragePort {
        override suspend fun storeAttachment(
            sourcePath: String,
            fillId: Long,
            itemId: String,
            attachmentId: String,
            originalFileName: String,
        ): String? = null

        override suspend fun deleteAttachment(path: String) {}
        override suspend fun deleteAttachmentsFor(fillId: Long, itemId: String) {}
        override suspend fun deleteAttachmentsForFill(fillId: Long) {}
        override suspend fun probeImage(path: String, mimeType: String?): Pair<Int?, Int?> = null to null
        override suspend fun sizeOf(path: String): Long = 0L
    }

    /** Records the storagePaths passed to delete() so tests can assert cloud cleanup fired. */
    private class RecordingAttachmentCloudStorage : AttachmentCloudStoragePort {
        val deletedPaths = mutableListOf<String>()
        var network: CompletableDeferred<Unit>? = null

        override suspend fun upload(localPath: String, storagePath: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun download(storagePath: String, localPath: String): AppResult<Unit> = AppResult.Success(Unit)
        override suspend fun delete(storagePath: String): AppResult<Unit> {
            deletedPaths.add(storagePath)
            network?.await()
            return AppResult.Success(Unit)
        }
    }

    /** Swallows logs — error paths are best-effort and not asserted here. */
    private object NoopLogger : AppLogger {
        override fun debug(tag: String, message: String) {}
        override fun info(tag: String, message: String) {}
        override fun warning(tag: String, message: String) {}
        override fun error(tag: String, message: String, throwable: Throwable?) {}
    }

    /**
     * A fixed 24 h window standing in for "today": the repository only compares reminder timestamps
     * against the two bounds it is handed, so no real clock has to be pinned. [TONIGHT] stands for
     * the default chip the v2 capture dock seeds (18:00) — inside the window by construction.
     */
    private companion object {
        const val DAY_START = 1_700_000_000_000L
        const val DAY_END = DAY_START + 86_399_999L
        const val TONIGHT = DAY_START + 18L * 60L * 60L * 1000L
    }
}

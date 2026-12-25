package com.antonchuraev.homesearchchecklist.feature.paywall.domain.gate

import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigDefaults
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigKeys
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.UserLimits
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The one-shot free-tier gates shared by Android screens, the AI chat and (through `:shared`) the
 * web app. Every RC-backed rule is pinned with TWO different served ceilings: a test that only uses
 * the shipped default cannot tell a Remote Config read from a hardcoded number.
 *
 * Run: ./gradlew :feature:paywall:data:testAndroidHostTest --tests "*OneShotLimitGatesTest*"
 */
class OneShotLimitGatesTest {

    // ── ChecklistLimitGate ───────────────────────────────────────────────────

    private fun checklistGate(served: Long, owned: Int, withInbox: Boolean = false) = ChecklistLimitGate(
        ServedRemoteConfig(mapOf(RemoteConfigKeys.MAX_CHECKLISTS_FREE to served)),
        CountingChecklistRepository(checklists = checklists(owned, withInbox)),
    )

    @Test
    fun checklist_freeUnderServedCeiling_isOpen() = runTest {
        assertFalse(checklistGate(served = 5, owned = 4).isFreeCeilingReached(isPremium = false))
        assertFalse(checklistGate(served = 7, owned = 6).isFreeCeilingReached(isPremium = false))
    }

    @Test
    fun checklist_freeAtServedCeiling_isReached() = runTest {
        assertTrue(checklistGate(served = 5, owned = 5).isFreeCeilingReached(isPremium = false))
        assertTrue(checklistGate(served = 7, owned = 7).isFreeCeilingReached(isPremium = false))
    }

    /** Five lists: closed under a served 5, still open under a served 7 — the ceiling MOVES with RC. */
    @Test
    fun checklist_sameCount_followsTheServedValue() = runTest {
        assertTrue(checklistGate(served = 5, owned = 5).isFreeCeilingReached(isPremium = false))
        assertFalse(checklistGate(served = 7, owned = 5).isFreeCeilingReached(isPremium = false))
    }

    @Test
    fun checklist_premium_isNeverReached_andDoesNotReadTheCeiling() = runTest {
        val rc = ServedRemoteConfig(emptyMap())
        val gate = ChecklistLimitGate(rc, CountingChecklistRepository(checklists = checklists(50)))
        assertFalse(gate.isFreeCeilingReached(isPremium = true))
        assertTrue(rc.reads.isEmpty(), "premium short-circuits before Remote Config is read")
    }

    /** The system Inbox is not a project: it must not take one of the free slots. */
    @Test
    fun checklist_systemInbox_isNotCounted() = runTest {
        assertFalse(checklistGate(served = 5, owned = 4, withInbox = true).isFreeCeilingReached(isPremium = false))
    }

    // ── AttachmentLimitGate ──────────────────────────────────────────────────

    private fun attachmentGate(served: Long) = AttachmentLimitGate(
        ServedRemoteConfig(mapOf(RemoteConfigKeys.MAX_ATTACHMENTS_PER_ITEM_FREE to served)),
    )

    @Test
    fun attachment_freeUnderServedQuota_canAdd() {
        assertTrue(attachmentGate(served = 5).canAdd(isPremium = false, currentCount = 4))
        assertTrue(attachmentGate(served = 7).canAdd(isPremium = false, currentCount = 6))
    }

    @Test
    fun attachment_freeAtServedQuota_cannotAdd() {
        assertFalse(attachmentGate(served = 5).canAdd(isPremium = false, currentCount = 5))
        assertFalse(attachmentGate(served = 7).canAdd(isPremium = false, currentCount = 7))
    }

    /** The AI chat used to hardcode 3: with 3 attachments a served 5 must still let a 4th in. */
    @Test
    fun attachment_quotaFollowsTheServedValue_notACompiledInThree() {
        assertTrue(attachmentGate(served = 5).canAdd(isPremium = false, currentCount = 3))
        assertFalse(attachmentGate(served = 2).canAdd(isPremium = false, currentCount = 2))
    }

    @Test
    fun attachment_premium_canAlwaysAdd() {
        assertTrue(attachmentGate(served = 5).canAdd(isPremium = true, currentCount = 500))
    }

    @Test
    fun attachment_allows_usesTheSnapshotWhenPresent() {
        val free5 = UserLimits(5, 5, 0, isPremium = false, maxAttachmentsPerItem = 5)
        val free7 = UserLimits(5, 5, 0, isPremium = false, maxAttachmentsPerItem = 7)
        assertTrue(AttachmentLimitGate.allows(free5, 4))
        assertFalse(AttachmentLimitGate.allows(free5, 5))
        assertTrue(AttachmentLimitGate.allows(free7, 6))
        assertFalse(AttachmentLimitGate.allows(free7, 7))
        assertTrue(AttachmentLimitGate.allows(UserLimits(5, 5, 0, isPremium = true), 1_000))
    }

    /** Before the first UserLimits emission: free-tier, at the key's own in-code default. */
    @Test
    fun attachment_allows_withoutSnapshot_fallsBackToTheKeyDefault() {
        val fallback = RemoteConfigDefaults.MAX_ATTACHMENTS_PER_ITEM_FREE.toInt()
        assertEquals(fallback, AttachmentLimitGate.FALLBACK_FREE_LIMIT)
        assertTrue(AttachmentLimitGate.allows(null, fallback - 1))
        assertFalse(AttachmentLimitGate.allows(null, fallback))
    }

    // ── FillLimitGate ────────────────────────────────────────────────────────

    private fun fillGate(served: Long) = FillLimitGate(
        ServedRemoteConfig(mapOf(RemoteConfigKeys.MAX_FILLS_FREE to served)),
    )

    @Test
    fun fill_freeUnderServedCeiling_canCreate() {
        assertTrue(fillGate(served = 5).canCreate(isPremium = false, currentCount = 4))
        assertTrue(fillGate(served = 7).canCreate(isPremium = false, currentCount = 6))
    }

    @Test
    fun fill_freeAtServedCeiling_cannotCreate() {
        assertFalse(fillGate(served = 5).canCreate(isPremium = false, currentCount = 5))
        assertFalse(fillGate(served = 7).canCreate(isPremium = false, currentCount = 7))
    }

    /** Five fills: closed under a served 5, still open under a served 7 — the ceiling MOVES with RC. */
    @Test
    fun fill_sameCount_followsTheServedValue() {
        assertFalse(fillGate(served = 5).canCreate(isPremium = false, currentCount = 5))
        assertTrue(fillGate(served = 7).canCreate(isPremium = false, currentCount = 5))
        assertEquals(5, fillGate(served = 5).freeLimit())
        assertEquals(7, fillGate(served = 7).freeLimit())
    }

    @Test
    fun fill_premium_canAlwaysCreate_andDoesNotReadTheCeiling() {
        val rc = ServedRemoteConfig(emptyMap())
        assertTrue(FillLimitGate(rc).canCreate(isPremium = true, currentCount = 500))
        assertTrue(rc.reads.isEmpty(), "premium short-circuits before Remote Config is read")
    }

    // ── ReminderLimitGate ────────────────────────────────────────────────────

    private fun reminderGate(served: Long, active: Int) = ReminderLimitGate(
        ServedRemoteConfig(mapOf(RemoteConfigKeys.MAX_RECURRING_REMINDERS_FREE to served)),
        CountingChecklistRepository(activeReminders = active),
    )

    private suspend fun ReminderLimitGate.locksNewReminder() =
        isAtLimit(isPremium = false, targetAlreadyHasReminder = false)

    @Test
    fun reminder_freeUnderServedCeiling_isOpen() = runTest {
        assertFalse(reminderGate(served = 5, active = 0).locksNewReminder())
        assertFalse(reminderGate(served = 5, active = 4).locksNewReminder())
        assertFalse(reminderGate(served = 7, active = 6).locksNewReminder())
    }

    @Test
    fun reminder_freeAtOrOverServedCeiling_isLocked() = runTest {
        assertTrue(reminderGate(served = 5, active = 5).locksNewReminder())
        assertTrue(reminderGate(served = 5, active = 8).locksNewReminder())
        assertTrue(reminderGate(served = 7, active = 7).locksNewReminder())
    }

    /** Five reminders: locked under a served 5, still open under a served 7. */
    @Test
    fun reminder_sameCount_followsTheServedValue() = runTest {
        assertTrue(reminderGate(served = 5, active = 5).locksNewReminder())
        assertFalse(reminderGate(served = 7, active = 5).locksNewReminder())
        assertEquals(5, reminderGate(served = 5, active = 0).freeLimit())
        assertEquals(7, reminderGate(served = 7, active = 0).freeLimit())
    }

    /** Repeats of whole lists take places under the same ceiling: tasks + list repeats is one count. */
    @Test
    fun reminder_listRepeats_shareTheCeiling() = runTest {
        fun gate(served: Long, tasks: Int, repeats: Int) = ReminderLimitGate(
            ServedRemoteConfig(mapOf(RemoteConfigKeys.MAX_RECURRING_REMINDERS_FREE to served)),
            CountingChecklistRepository(activeReminders = tasks, activeRepeatSchedules = repeats),
        )
        assertTrue(gate(served = 5, tasks = 3, repeats = 2).locksNewReminder())
        assertFalse(gate(served = 7, tasks = 3, repeats = 2).locksNewReminder())
        assertTrue(gate(served = 5, tasks = 0, repeats = 5).locksNewReminder())
        assertFalse(gate(served = 5, tasks = 2, repeats = 2).locksNewReminder())
    }

    @Test
    fun reminder_premium_isNeverLocked_andReadsNeitherCountNorCeiling() = runTest {
        val rc = ServedRemoteConfig(emptyMap())
        val repo = CountingChecklistRepository(activeReminders = 10)
        assertFalse(ReminderLimitGate(rc, repo).isAtLimit(isPremium = true, targetAlreadyHasReminder = false))
        assertEquals(0, repo.activeReminderReads, "premium short-circuits before the count is read")
        assertTrue(rc.reads.isEmpty(), "premium short-circuits before Remote Config is read")
    }

    /** Editing an existing reminder does not add one: never locked, count not read. */
    @Test
    fun reminder_targetAlreadyHasOne_isNeverLocked_andDoesNotCount() = runTest {
        val repo = CountingChecklistRepository(activeReminders = 10)
        val gate = ReminderLimitGate(ServedRemoteConfig(emptyMap()), repo)
        assertFalse(gate.isAtLimit(isPremium = false, targetAlreadyHasReminder = true))
        assertEquals(0, repo.activeReminderReads)
    }

    /** The screens' entry point: the same rule over a [UserLimits] snapshot. */
    @Test
    fun reminder_snapshot_followsItsCeiling() = runTest {
        for (limit in listOf(5, 7)) {
            val free = UserLimits(5, 5, 0, isPremium = false, maxRecurringReminders = limit)
            assertFalse(ReminderLimitGate.isAtLimit(free, targetAlreadyHasReminder = false) { limit - 1 }, "limit=$limit under")
            assertTrue(ReminderLimitGate.isAtLimit(free, targetAlreadyHasReminder = false) { limit }, "limit=$limit at")
            assertFalse(ReminderLimitGate.isAtLimit(free, targetAlreadyHasReminder = true) { limit }, "limit=$limit editing")
        }
        assertFalse(ReminderLimitGate.isAtLimit(UserLimits(5, 5, 0, isPremium = true), targetAlreadyHasReminder = false) { 100 })
        assertFalse(ReminderLimitGate.isAtLimit(null, targetAlreadyHasReminder = false) { 100 }, "not loaded yet")
    }

    // ── The shared comparison ────────────────────────────────────────────────

    @Test
    fun isWithinFreeLimit_boundaries() {
        assertTrue(isWithinFreeLimit(isPremium = false, currentCount = 4, freeLimit = 5))
        assertFalse(isWithinFreeLimit(isPremium = false, currentCount = 5, freeLimit = 5))
        assertFalse(isWithinFreeLimit(isPremium = false, currentCount = 0, freeLimit = 0))
        assertTrue(isWithinFreeLimit(isPremium = true, currentCount = 5, freeLimit = 5))
    }
}

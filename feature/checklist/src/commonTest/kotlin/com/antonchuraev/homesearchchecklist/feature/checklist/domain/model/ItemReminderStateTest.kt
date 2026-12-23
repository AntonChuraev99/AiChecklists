package com.antonchuraev.homesearchchecklist.feature.checklist.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The date of a task is its data; the alarm is a separate thing (owner decision 2026-12-22,
 * `docs/archive/fired-reminder-drops-task-from-today-2026-12-22.md`).
 *
 * Run:
 *   ./gradlew :feature:checklist:testAndroidHostTest --tests "com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ItemReminderStateTest"
 */
class ItemReminderStateTest {

    private val item = ChecklistFillItem(text = "pay rent", checked = false)
    private val once = ReminderRepeatRule(type = RepeatType.DAILY, endCondition = RepeatEndCondition.AfterCount(1))
    private val daily = ReminderRepeatRule(type = RepeatType.DAILY)

    // ── The alarm rang ───────────────────────────────────────────────────────

    @Test
    fun firedOneShot_keepsTheDate() {
        assertEquals(NOW, item.withReminderAt(NOW).afterOneShotFired(isFolder = false).reminderAt)
    }

    @Test
    fun firedOneShotOfAFolder_isCleared() {
        assertNull(item.withReminderAt(NOW).afterOneShotFired(isFolder = true).reminderAt)
    }

    @Test
    fun oneShotAlarm_isSilentForADoneItemAndForARemovedReminder() {
        assertTrue(item.withReminderAt(NOW).shouldNotifyOneShot())
        assertFalse(item.withReminderAt(NOW).withChecked(true, NOW).shouldNotifyOneShot())
        assertFalse(item.shouldNotifyOneShot())
    }

    @Test
    fun lastOccurrenceOfARepeat_closesTheRepeatAndKeepsItsDate() {
        val ended = item.withRepeatRule(once, 540, NOW).withAlarmEnabled(false).withReminderFullScreen(true)
            .afterRepeatPassed(NOW + 5, isFolder = false)

        assertEquals(item.withReminderAt(NOW).withAlarmEnabled(false).withReminderFullScreen(true), ended)
    }

    @Test
    fun lastOccurrenceOfARepeat_keepsAnOwnOneShotThatIsStillAhead() {
        val ended = item.withRepeatRule(once, 540, NOW).withReminderAt(NOW + DAY).afterRepeatPassed(NOW + 5, isFolder = false)
        assertEquals(NOW + DAY, ended.reminderAt)
    }

    @Test
    fun lastOccurrenceOfAFoldersRepeat_leavesNoDate() {
        assertEquals(item, item.withRepeatRule(once, 540, NOW).afterRepeatPassed(NOW + 5, isFolder = true))
    }

    @Test
    fun repeatThatContinues_movesToTheNextOccurrence() {
        val next = item.withRepeatRule(daily, 540, NOW).afterRepeatPassed(NOW + 5, isFolder = false)
        assertTrue(next.repeatNextAt!! > NOW + 5)
        assertEquals(1, next.repeatOccurrenceCount)
        assertNull(next.reminderAt)
    }

    // ── What counts as active (the free limit) ───────────────────────────────

    @Test
    fun active_onlyWhileItCanStillRing() {
        assertTrue(item.withReminderAt(NOW + 1).isReminderActive(NOW))
        assertTrue(item.withRepeatRule(daily, 540, NOW).isReminderActive(NOW + 1), "a repeat goes on")
        assertFalse(item.withReminderAt(NOW).isReminderActive(NOW), "already rang")
        assertFalse(item.withReminderAt(NOW + 1).withChecked(true, NOW).isReminderActive(NOW), "done")
        assertFalse(item.withRepeatRule(daily, 540, NOW).withChecked(true, NOW).isReminderActive(NOW), "done")
        assertFalse(item.isReminderActive(NOW))
    }

    // ── A new round ──────────────────────────────────────────────────────────

    @Test
    fun roundReset_clearsTheReminderOfDoneItemsOnly() {
        val dated = item.withReminderAt(NOW)
        assertEquals(item, dated.withChecked(true, NOW).afterRoundReset(NOW + DAY))
        assertEquals(dated, dated.afterRoundReset(NOW + DAY))
    }

    @Test
    fun roundReset_keepsWhatIsStillAheadOfADoneItem() {
        val repeating = item.withRepeatRule(daily, 540, NOW + DAY)
        assertEquals(repeating, repeating.withChecked(true, NOW).afterRoundReset(NOW))
        val dated = item.withReminderAt(NOW + DAY)
        assertEquals(dated, dated.withChecked(true, NOW).afterRoundReset(NOW))
    }

    @Test
    fun roundReset_movesAPassedRepeatOnAndDropsItsOldDate() {
        val reset = item.withRepeatRule(daily, 540, NOW).withReminderAt(NOW).withChecked(true, NOW).afterRoundReset(NOW + 5)
        assertEquals(daily, reset.repeatRule)
        assertTrue(reset.repeatNextAt!! > NOW + 5)
        assertNull(reset.reminderAt)
    }

    @Test
    fun roundReset_leavesNothingOfARepeatThatIsOver() {
        assertEquals(item, item.withRepeatRule(once, 540, NOW).withChecked(true, NOW).afterRoundReset(NOW + 5))
    }

    private companion object {
        const val NOW = 1_700_000_000_000L
        const val DAY = 86_400_000L
    }
}

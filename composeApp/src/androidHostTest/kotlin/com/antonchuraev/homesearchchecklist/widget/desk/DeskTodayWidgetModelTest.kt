package com.antonchuraev.homesearchchecklist.widget.desk

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHeroDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import com.antonchuraev.homesearchchecklist.widget.data.PendingPin
import com.antonchuraev.homesearchchecklist.widget.data.PendingPinDecision
import com.antonchuraev.homesearchchecklist.widget.data.decidePendingPin
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Today launcher widget (review P1/P2): a one-line widget never says "All clear" while items are open,
 * and the evening switch to Tomorrow reaches the launcher. Plus the pending-pin adoption rule (P3).
 */
class DeskTodayWidgetModelTest {

    private val zone = TimeZone.UTC
    private val day = 20_000L * 86_400_000L                // a UTC midnight
    private fun at(hour: Int) = day + hour * 3_600_000L

    private fun task(text: String, dueHourFromMidnight: Int, checked: Boolean = false): DeskTask {
        val item = ChecklistFillItem(text = text, checked = false).withReminderAt(at(dueHourFromMidnight))
        return DeskTask(item = if (checked) item.withChecked(true, at(1)) else item, checklistId = 1L, listTitle = "L")
    }

    @Test
    fun oneLineWidgetWithOpenItemsIsNeverAllClear() {
        val tasks = listOf(task("a", 11), task("b", 12), task("c", 9, checked = true))
        val model = deskTodayWidgetModel(tasks, at(10), zone, rowCapacity = deskRowCapacity(40f))
        assertEquals(0, deskRowCapacity(40f), "the 40dp buckets fit no 48dp row")
        assertNull(model.empty)
        assertEquals(2, model.pendingCount)
        assertEquals("a", model.next?.item?.text)
        assertEquals(emptyList(), model.rows)
        assertEquals(1, model.done)
        assertEquals(3, model.total)
    }

    @Test
    fun allClearOnlyWhenNothingIsPending_freeDayWhenNothingWasDue() {
        val done = deskTodayWidgetModel(listOf(task("a", 9, checked = true)), at(10), zone, rowCapacity = 0)
        assertEquals(DeskTodayEmpty.AllClear, done.empty)
        val free = deskTodayWidgetModel(emptyList(), at(10), zone, rowCapacity = 2)
        assertEquals(DeskTodayEmpty.FreeDay, free.empty)
    }

    @Test
    fun aDayIsClosedWhenSomethingWasDoneAndNothingIsLeft() {
        fun closed(vararg tasks: DeskTask, hour: Int = 15) = deskTodayWidgetModel(tasks.toList(), at(hour), zone, rowCapacity = 5).let { it.closed to it.doneToday }
        val done = task("a", 9, checked = true)
        assertEquals(true to 1, closed(done))
        assertEquals(false to 1, closed(done, task("b", 18)), "one is left")
        assertEquals(false to 1, closed(done, task("late", -5)), "one is overdue")
        assertEquals(false to 0, closed(), "nothing was done")
        assertEquals(true to 1, closed(done, task("tomorrow", 33)), "tomorrow is another day")
        assertEquals(false to 1, closed(done, task("tomorrow", 33), hour = 21), "in the evening it is tomorrow's turn")
        // Done today without a date, as the Home tile counts it.
        val undated = DeskTask(ChecklistFillItem(text = "u", checked = false).withChecked(true, at(8)), checklistId = 1L, listTitle = "L")
        assertEquals(true to 1, closed(undated))
        assertEquals(DeskTodayEmpty.AllClear, deskTodayWidgetModel(listOf(undated), at(15), zone, rowCapacity = 5).empty)
    }

    /** The launcher widget shares Home's rule: a task without a date stands on Today, after the dated ones. */
    @Test
    fun aTaskWithoutADateStandsOnToday_andTheWordSaysWhoseTasksTheNumberCounts() {
        val undated = DeskTask(ChecklistFillItem(text = "u", checked = false), checklistId = 1L, listTitle = "L")
        fun model(vararg tasks: DeskTask) = deskTodayWidgetModel(tasks.toList(), at(10), zone, rowCapacity = 5)

        val only = model(undated)
        assertEquals(listOf("u"), only.rows.map { it.item.text })
        assertNull(only.empty)
        assertEquals(DeskTodayWord.NoDate, only.word)
        val mixed = model(undated, task("a", 11))
        assertEquals(listOf("a", "u"), mixed.rows.map { it.item.text })
        assertNull(mixed.word)
        assertEquals(DeskTodayWord.Today, model(task("a", 11)).word)
        assertEquals(DeskTodayWord.Tomorrow, deskTodayWidgetModel(listOf(task("t", 33)), at(21), zone, rowCapacity = 5).word)
    }

    @Test
    fun rowsLeaveRoomForTheOverflowLine() {
        val tasks = (11..15).map { task("t$it", it) }
        val model = deskTodayWidgetModel(tasks, at(10), zone, rowCapacity = 3)
        assertEquals(listOf("t11", "t12"), model.rows.map { it.item.text })
        assertEquals(3, model.overflowCount)
        assertEquals(true, model.showOverflowRow)
        val one = deskTodayWidgetModel(tasks, at(10), zone, rowCapacity = 1)
        assertEquals(1, one.rows.size, "a single row is kept rather than traded for the overflow line")
        assertEquals(false, one.showOverflowRow)
    }

    @Test
    fun eveningWithTodayClearSwitchesToTomorrow() {
        val tasks = listOf(task("done today", 9, checked = true), task("tomorrow", 24 + 9))
        val model = deskTodayWidgetModel(tasks, at(21), zone, rowCapacity = 2)
        assertEquals(DeskHeroDay.Tomorrow, model.heroDay)
        assertEquals(listOf("tomorrow"), model.rows.map { it.item.text })
        assertNull(model.empty)
        assertEquals(1, model.done, "counts stay TODAY's")
        assertEquals(1, model.total)
    }

    @Test
    fun pendingPinIsTakenOnlyWhenFreshAndAccepted() {
        val slot = PendingPin(token = "t", encodedSpec = "s", createdAtMillis = 1_000L)
        assertEquals(PendingPinDecision.Keep, decidePendingPin(null, 2_000L, 10_000L) { _, _ -> true })
        assertEquals(PendingPinDecision.Take, decidePendingPin(slot, 2_000L, 10_000L) { _, _ -> true })
        assertEquals(PendingPinDecision.Keep, decidePendingPin(slot, 2_000L, 10_000L) { _, _ -> false }, "not ours → left alone")
        assertEquals(PendingPinDecision.Drop, decidePendingPin(slot, 20_000L, 10_000L) { _, _ -> true }, "stale → dropped")
        assertEquals(PendingPinDecision.Drop, decidePendingPin(slot, 500L, 10_000L) { _, _ -> true }, "from the future → dropped")
    }
}

package com.antonchuraev.homesearchchecklist.widget.desk

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals

/** The launcher shows the reminder the Home tile shows. */
class DeskNextReminderTest {

    private val hour = 3_600_000L
    private val now = 20_808L * 24 * hour + 7 * hour

    private fun task(text: String, at: Long, checked: Boolean = false) =
        DeskTask(ChecklistFillItem(text = text, checked = checked).withReminderAt(at), checklistId = 1L, listTitle = "Trip")

    private fun next(vararg tasks: DeskTask) = deskNextReminder(tasks.toList(), now, TimeZone.UTC)?.let { it.task.item.text to it.missed }

    @Test
    fun aReminderMissedTodayLeads() {
        assertEquals("Call the airline" to true, next(task("Print tickets", now + 13 * hour), task("Call the airline", now - hour / 2)))
    }

    @Test
    fun aTickedOneAndYesterdayDoNot() {
        assertEquals(
            "Print tickets" to false,
            next(task("Print tickets", now + 13 * hour), task("Done", now - hour, checked = true), task("Pay the hotel", now - 20 * hour)),
        )
    }
}

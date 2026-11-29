package com.antonchuraev.homesearchchecklist.feature.checklist.data.repository

import com.antonchuraev.homesearchchecklist.feature.checklist.data.db.ChecklistFillEntity
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals

/** The completed-stream filter of FEATURE_SPEC §4.1 (`filterItemsCompletedSince`). */
class CompletedItemsFilterTest {

    private val tz = TimeZone.of("Europe/Berlin")

    /** Start of the local day 2026-11-29 in Berlin — the `since` the desk passes. */
    private val startOfDay = LocalDateTime(2026, 11, 29, 0, 0).toInstant(tz).toEpochMilliseconds()
    private val now = LocalDateTime(2026, 11, 29, 14, 0).toInstant(tz).toEpochMilliseconds()

    private fun done(text: String, at: Long?) =
        ChecklistFillItem(text = text, checked = false).withChecked(true, at)

    private fun fill(id: Long, checklistId: Long, isDefault: Boolean, vararg items: ChecklistFillItem) =
        ChecklistFillEntity(
            id = id, checklistId = checklistId, name = "", coverImagePath = null,
            items = items.toList(), createdAt = 0L, isDefault = isDefault,
        )

    @Test
    fun dayBoundary_lastMillisecondOfYesterdayOut_firstOfTodayIn() {
        val result = filterItemsCompletedSince(
            listOf(fill(1, 10, true, done("yesterday", startOfDay - 1), done("midnight", startOfDay))),
            sinceMillis = startOfDay,
        )
        assertEquals(listOf("midnight"), result.map { it.item.text })
    }

    @Test
    fun nonDefaultFill_counts_andCarriesItsIds() {
        val result = filterItemsCompletedSince(
            listOf(
                fill(1, 10, isDefault = true, done("default tick", now)),
                fill(2, 10, isDefault = false, done("Saturday round tick", now - 60_000)),
            ),
            sinceMillis = startOfDay,
        )
        assertEquals(listOf("default tick", "Saturday round tick"), result.map { it.item.text })
        val extra = result[1]
        assertEquals(2L, extra.fillId)
        assertEquals(10L, extra.checklistId)
        assertEquals(false, extra.isDefaultFill)
        assertEquals(now - 60_000, extra.completedAt)
    }

    @Test
    fun legacyNullUncheckedAndUnticked_areOut() {
        val unticked = done("unticked", now).withChecked(false, now)
        val result = filterItemsCompletedSince(
            listOf(fill(1, 10, true, done("legacy", null), unticked, ChecklistFillItem("never", checked = false))),
            sinceMillis = startOfDay,
        )
        assertEquals(emptyList(), result)
    }

    @Test
    fun futureCompletedAt_isKept_forTheReaderToClamp() {
        // Another device's clock ran ahead (FEATURE_SPEC §11.4) — read as now, never dropped.
        val result = filterItemsCompletedSince(listOf(fill(1, 10, true, done("ahead", now + 3_600_000))), startOfDay)
        assertEquals(listOf(now + 3_600_000), result.map { it.completedAt })
    }
}

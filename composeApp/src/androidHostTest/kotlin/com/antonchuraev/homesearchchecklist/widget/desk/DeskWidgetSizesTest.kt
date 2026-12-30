package com.antonchuraev.homesearchchecklist.widget.desk

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHeroDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import com.antonchuraev.homesearchchecklist.widget.data.ChecklistWidgetData
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

/** The size ladder of the desk widgets and what each step may hold: whole rows, whole words, nothing lost. */
class DeskWidgetSizesTest {

    @Test
    fun everyRealCellGetsItsOwnComposition() {
        fun step(w: Int, h: Int) = DESK_WIDGET_SIZES
            .filter { it.width.value <= w && it.height.value <= h }
            .maxBy { it.width.value * it.height.value }
            .let { deskWidgetWidth(it.width.value) to deskWidgetHeight(it.height.value) }

        assertEquals(DeskWidgetWidth.Wide to DeskWidgetHeight.Tall, step(270, 180), "4×2")
        assertEquals(DeskWidgetWidth.Mid to DeskWidgetHeight.Tall, step(198, 180), "3×2")
        assertEquals(DeskWidgetWidth.Narrow to DeskWidgetHeight.Tall, step(126, 180), "2×2")
        assertEquals(DeskWidgetWidth.Narrow to DeskWidgetHeight.Tallest, step(126, 378), "2×4")
        assertEquals(DeskWidgetWidth.Wide to DeskWidgetHeight.Low, step(270, 81), "4×1")
        assertEquals(DeskWidgetWidth.Wide to DeskWidgetHeight.Line, step(250, 40), "the lowest a widget may be")
        assertTrue(DESK_WIDGET_SIZES.size <= 16, "RemoteViews(Map) refuses more than 16 sizes")
    }

    @Test
    fun aPanelHoldsWholeRowsOnly() {
        assertEquals(DeskRowPlan(rows = 2, more = false, spare = 0), deskRowPlan(149f, count = 2, rowDp = 50f, moreDp = 25f).copy(spare = 0))
        assertEquals(1, deskRowPlan(149f, count = 1, rowDp = 50f, moreDp = 25f).spare, "one more row of 50 would fit, not two")
        assertEquals(DeskRowPlan(0, more = false, spare = 0), deskRowPlan(49f, count = 3, rowDp = 50f, moreDp = 25f))
    }

    @Test
    fun theMoreLineTakesTheThirdRowButNeverOneOfTheFirstTwo() {
        assertEquals(DeskRowPlan(2, more = true, spare = 0), deskRowPlan(150f, count = 9, rowDp = 50f, moreDp = 25f))
        assertEquals(DeskRowPlan(2, more = false, spare = 0), deskRowPlan(100f, count = 9, rowDp = 50f, moreDp = 25f))
        assertEquals(DeskRowPlan(2, more = true, spare = 0), deskRowPlan(126f, count = 9, rowDp = 50f, moreDp = 25f), "room for both")
    }

    @Test
    fun aPhraseShrinksToItsWidthAndStopsAtItsFloor() {
        val measure = { text: String, sp: Float -> text.length * sp * 0.5f }
        assertEquals(26f, deskFitSp("4 left", 100f, 26f, 10f, 1f, measure))
        assertEquals(20f, deskFitSp("1234567890", 100f, 26f, 10f, 1f, measure))
        assertEquals(10f, deskFitSp("1234567890".repeat(4), 100f, 26f, 10f, 1f, measure))
        assertEquals(16f, deskFitSp("1234567890", 100f, 26f, 10f, 1.25f, measure), "the font setting widens the text")
    }

    @Test
    fun overdueRowsAreTallerAndStillWhole() {
        fun plan(space: Float, count: Int, late: Int) = deskLateRowPlan(space, count, late, rowDp = 36f, lateDp = 47f, moreDp = 25f)
        assertEquals(DeskRowPlan(2, more = false, spare = 0), plan(83f, count = 5, late = 1), "47 + 36")
        assertEquals(DeskRowPlan(1, more = true, spare = 0), plan(83f, count = 5, late = 2), "two late ones do not fit")
        assertEquals(DeskRowPlan(2, more = false, spare = 0), plan(94f, count = 2, late = 2))
        assertEquals(DeskRowPlan(3, more = true, spare = 0), plan(150f, count = 9, late = 1), "47 + 2 × 36 + 25")
        assertEquals(deskRowPlan(149f, 9, 36f, 25f), plan(149f, count = 9, late = 0))
    }

    @Test
    fun tomorrowStartsAtMidnightWhenTheClocksChange() {
        val berlin = TimeZone.of("Europe/Berlin")
        // 2026-10-25 has 25 hours: a day later than 00:30 is still the 25th.
        val justPastMidnight = Instant.parse("2026-10-24T22:30:00Z").toEpochMilliseconds()
        assertEquals(Instant.parse("2026-10-25T23:00:00Z").toEpochMilliseconds(), nextDayStartMillis(justPastMidnight, berlin))
    }

    private val zone = TimeZone.UTC
    private val day = 20_000L * 86_400_000L
    private fun task(text: String, hour: Int) =
        DeskTask(ChecklistFillItem(text = text, checked = false).withReminderAt(day + hour * 3_600_000L), checklistId = 1L, listTitle = "L")

    @Test
    fun overdueLeadsTheRowsOldestFirstAndTheSumsAgree() {
        val now = day + 10 * 3_600_000L
        val tasks = listOf(task("b", 12), task("late", -20), task("a", 11), task("later still", -44))
        val model = deskTodayWidgetModel(tasks, now, zone, rowCapacity = Int.MAX_VALUE)
        assertEquals(listOf("later still", "late", "a", "b"), model.rows.map { it.item.text })
        assertEquals(4, model.pendingCount)
        assertEquals(2, model.overdueCount)
        assertEquals(2, model.overdueRowCount)
        assertEquals(4, model.dayMarks.size, "the late ones have their dots on the arc too")

        val short = deskTodayWidgetModel(tasks, now, zone, rowCapacity = 2)
        assertEquals(1, short.overdueRowCount)
        assertEquals(short.pendingCount, short.rows.size + short.overflowCount)
    }

    @Test
    fun whileSomethingIsOverdueTheEveningStaysToday() {
        val model = deskTodayWidgetModel(listOf(task("late", -20), task("tomorrow", 24 + 9)), day + 21 * 3_600_000L, zone, rowCapacity = Int.MAX_VALUE)
        assertEquals(DeskHeroDay.Today, model.heroDay)
        assertEquals(listOf("late"), model.rows.map { it.item.text })
        assertEquals(null, model.empty, "never All clear with something overdue")
    }

    @Test
    fun aListStartsWithWhatIsOverdue() {
        val items = listOf(
            ChecklistFillItem(text = "done", checked = true),
            ChecklistFillItem(text = "first", checked = false),
            task("late", -20).item,
        )
        val open = DeskOpenItems(ChecklistWidgetData(checklistId = 1L, name = "L", fillId = 2L, items = items), day + 3_600_000L, zone)
        assertEquals(listOf("late", "first"), open.tasks.map { it.item.text })
        assertEquals(1, open.overdue)
    }

    @Test
    fun thePictureInTheAppIsAsTallAsItsRows() {
        for (scale in listOf(1f, 1.3f, 2f)) {
            val rowDp = if (scale == 1f) deskTwoLineRowDp(scale, ROW_TITLE_LARGE_SP, ROW_META_LARGE_SP) else deskTwoLineRowDp(scale)
            val height = deskTodayPictureDp(1, scale, maxDp = 180f)
            assertEquals(DeskRowPlan(1, more = false, spare = 0), deskRowPlan(height - 16f - TODAY_HEAD_DP, 1, rowDp, 20f), "scale $scale")
            assertEquals(DeskWidgetHeight.Short, deskWidgetHeight(height))
        }
        assertEquals(180f, deskTodayPictureDp(0, 1f, maxDp = 180f))
        assertEquals(180f, deskTodayPictureDp(9, 1f, maxDp = 180f))
    }
}

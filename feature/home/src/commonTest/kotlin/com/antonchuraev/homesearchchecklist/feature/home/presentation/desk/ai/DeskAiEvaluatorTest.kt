package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistNodeType
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskListData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileBinding
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What an AI widget counts (ai-widget FEATURE_SPEC §3.2, §5.1). Today is Wednesday, 23 December 2026. */
class DeskAiEvaluatorTest {

    /** One tick in each period that the next smaller one does not hold, and one with no time. */
    private val ticks = list(
        1, "Books",
        ticked("today", "2026-12-23T00:00"),
        ticked("today too", "2026-12-23T09:00"),
        ticked("monday", "2026-12-21T00:00"),
        ticked("sunday before", "2026-12-20T23:59"),
        ticked("last month", "2026-11-30T23:59"),
        ticked("last year", "2025-12-31T23:59"),
        ticked("before ticks had a time", null),
        open("not done"),
    )

    @Test
    fun done_countsTheTicksOfThePeriod() {
        fun done(period: DeskAiPeriod) = ready(recipe(DeskAiMeasure.Done, period), ticks).number
        assertEquals(2, done(DeskAiPeriod.Today))
        assertEquals(3, done(DeskAiPeriod.Week), "from Monday 00:00")
        assertEquals(4, done(DeskAiPeriod.Month))
        assertEquals(5, done(DeskAiPeriod.Year))
        assertEquals(7, done(DeskAiPeriod.Any), "without a period old ticks without a time count too")
    }

    @Test
    fun activeDays_countsDays_notTicks() {
        fun days(period: DeskAiPeriod) = ready(recipe(DeskAiMeasure.ActiveDays, period), ticks).number
        assertEquals(1, days(DeskAiPeriod.Today))
        assertEquals(2, days(DeskAiPeriod.Week))
        assertEquals(3, days(DeskAiPeriod.Month))
        assertEquals(4, days(DeskAiPeriod.Year))
    }

    @Test
    fun left_withAPeriod_isWhatIsDueByItsEnd() {
        val tasks = list(
            1, "Home",
            open("overdue", "2026-12-01T09:00"),
            open("today", "2026-12-23T23:59"),
            open("sunday", "2026-12-27T23:59"),
            open("next monday", "2026-12-28T00:00"),
            open("next month", "2027-01-01T00:00"),
            open("some day"),
            ticked("done", "2026-12-23T08:00", due = "2026-12-23T08:00"),
        )
        fun left(period: DeskAiPeriod) = ready(recipe(DeskAiMeasure.Left, period), tasks)
        assertEquals(2, left(DeskAiPeriod.Today).number)
        assertEquals(3, left(DeskAiPeriod.Week).number)
        assertEquals(4, left(DeskAiPeriod.Month).number)
        assertEquals(4, left(DeskAiPeriod.Year).number)
        assertEquals(6 to 7, left(DeskAiPeriod.Any).let { it.number to it.total })
        assertNull(left(DeskAiPeriod.Week).total, "a share of a period would mean nothing")
    }

    @Test
    fun progress_isOfOneList_andEndsWhenAllIsTicked() {
        val one = recipe(DeskAiMeasure.Progress, source = DeskAiSource.List)
        val half = ready(one, list(1, "Renovation", ticked("a", "2026-12-01T10:00"), open("b")), binding = 1)
        assertEquals(listOf(1, 2), listOf(half.number, half.total))
        assertEquals(0.5f, half.drawing.share)
        assertFalse(half.isComplete)
        assertEquals("Renovation" to 1L, half.sourceTitle to half.checklistId)

        assertTrue(ready(one, list(1, "Renovation", ticked("a", "2026-12-01T10:00")), binding = 1).isComplete)

        val empty = ready(one, list(1, "Renovation"), binding = 1)
        assertTrue(empty.sourceIsEmpty)
        assertFalse(empty.isComplete, "an empty list is not a finished one")
    }

    @Test
    fun aGoalThatIsExceeded_keepsTheRealNumber() {
        val content = ready(recipe(DeskAiMeasure.Done, DeskAiPeriod.Week, goal = 2), ticks)
        assertEquals(3, content.number)
        assertEquals(DeskAiDrawing(done = 3, ahead = 0, share = 1f), content.drawing)
        assertTrue(content.isComplete)
        assertEquals(1, ready(recipe(DeskAiMeasure.Done, DeskAiPeriod.Week, goal = 4), ticks).drawing.ahead)
    }

    @Test
    fun countdown_countsWholeDays_alsoPastTheDay() {
        fun days(day: String) = ready(recipe(DeskAiMeasure.Countdown, target = DeskAiTarget.Day(day)), ticks).number
        assertEquals(listOf(9, 0, -2), listOf(days("2027-01-01"), days(TODAY), days("2026-12-21")))
    }

    @Test
    fun countdownToATask_followsItsDate_findsItInAnyList_andSaysWhenItIsTickedOrGone() {
        val trip = open("Trip", "2026-12-30T08:00")
        val lists = listOf(list(1, "Packing", open("socks")), list(2, "Travel", trip))
        fun count(items: List<DeskListData>, itemId: String) = evaluate(
            recipe(DeskAiMeasure.Countdown, target = DeskAiTarget.Item(itemId), source = DeskAiSource.List), items, binding = 1,
        )
        assertEquals(7, assertIs<DeskAiContent.Ready>(count(lists, trip.id)).number)

        val done = assertIs<DeskAiContent.Ready>(count(listOf(lists[0], list(2, "Travel", trip.withChecked(true, NOW))), trip.id))
        assertEquals(7 to true, done.number to done.isComplete)

        assertEquals(DeskAiContent.TargetGone, count(lists, "deleted"))
        assertEquals(DeskAiContent.TargetGone, count(lists, lists[0].defaultFill!!.items.single().id), "it has no date")
    }

    @Test
    fun countdownToTheNextTask_skipsOverdueAndTicked() {
        val next = recipe(DeskAiMeasure.Countdown, target = DeskAiTarget.NextDue)
        val tasks = list(
            1, "A",
            open("overdue", "2026-12-20T09:00"),
            ticked("done", "2026-12-22T09:00", due = "2026-12-24T09:00"),
            open("later", "2026-12-29T09:00"),
            open("next", "2026-12-25T09:00"),
        )
        assertEquals(2, ready(next, tasks).number)
        assertEquals(DeskAiContent.TargetGone, evaluate(next, listOf(list(1, "A", open("no date")))))
    }

    @Test
    fun theDayIsLocal() {
        // 23:30 UTC on Tuesday is already Wednesday in Tokyo, and still Tuesday in New York.
        val tasks = list(1, "A", ticked("late", "2026-12-22T23:30"))
        val today = recipe(DeskAiMeasure.Done, DeskAiPeriod.Today)
        assertEquals(0, ready(today, tasks).number)
        assertEquals(1, ready(today, tasks, zone = TimeZone.of("Asia/Tokyo")).number)
        assertEquals(0, ready(today, tasks, zone = TimeZone.of("America/New_York")).number)
        assertEquals(1, ready(today, tasks, zone = TimeZone.of("America/New_York"), now = millis("2026-12-23T04:59")).number, "New York's Tuesday goes on")
    }

    @Test
    fun midnightAndMonday_startANewPeriod() {
        val tasks = list(1, "A", ticked("sunday", "2026-12-27T23:59"))
        fun at(now: String, period: DeskAiPeriod) = ready(recipe(DeskAiMeasure.Done, period), tasks, now = millis(now)).number
        assertEquals(listOf(1, 0), listOf(at("2026-12-27T23:59", DeskAiPeriod.Today), at("2026-12-28T00:00", DeskAiPeriod.Today)))
        assertEquals(listOf(1, 0), listOf(at("2026-12-27T23:59", DeskAiPeriod.Week), at("2026-12-28T00:00", DeskAiPeriod.Week)))
    }

    @Test
    fun aFoldersOwnRow_isNotAnItem() {
        val folder = ChecklistItem(text = "Dairy", type = ChecklistNodeType.FOLDER)
        val mirror = ChecklistFillItem(text = "Dairy", checked = true, templateItemId = folder.id, completedAt = NOW)
        val tasks = list(1, "Shop", mirror, ticked("milk", "2026-12-23T09:00"), open("eggs"), nodes = listOf(folder))
        assertEquals(1, ready(recipe(DeskAiMeasure.Done, DeskAiPeriod.Today), tasks).number)
        assertEquals(1, ready(recipe(DeskAiMeasure.Done), tasks).number)
        assertEquals(1 to 2, ready(recipe(DeskAiMeasure.Left), tasks).let { it.number to it.total })
    }

    @Test
    fun aTickFromAClockThatWasAhead_isTodays() {
        assertEquals(1, ready(recipe(DeskAiMeasure.Done, DeskAiPeriod.Today), list(1, "A", ticked("future", "2026-12-25T10:00"))).number)
    }

    @Test
    fun oneList_countsOnlyItsOwnTicks_andADeletedListIsGone() {
        val lists = listOf(ticks, list(2, "Gym", ticked("run", "2026-12-23T08:00")))
        val gym = recipe(DeskAiMeasure.Done, DeskAiPeriod.Today, source = DeskAiSource.List)
        assertEquals(1, assertIs<DeskAiContent.Ready>(evaluate(gym, lists, binding = 2)).number)
        assertIs<DeskAiContent.SourceGone>(evaluate(gym, lists, binding = 99))
    }

    @Test
    fun aProposedList_isTheZeroState() {
        val source = deskAiSource(recipe(DeskAiMeasure.Done, source = DeskAiSource.List), DeskTileBinding.None, listOf(ticks), emptyMap(), "Inbox", newListName = "Books to read")
        val content = DefaultDeskAiEvaluator.evaluate(
            recipe(DeskAiMeasure.Done, source = DeskAiSource.List),
            DeskAiInput(source, emptyList(), NOW, TimeZone.UTC, "Inbox"),
        )
        val zero = assertIs<DeskAiContent.Ready>(content)
        assertEquals(listOf(0, true, "Books to read", null), listOf(zero.number, zero.sourceIsEmpty, zero.sourceTitle, zero.checklistId))
    }

    @Test
    fun theWeekSheet_runsMondayToSunday() {
        val content = ready(recipe(DeskAiMeasure.Done, DeskAiPeriod.Week, sheet = DeskAiSheet.Week), ticks)
        val week = assertIs<DeskAiSheetData.Week>(content.sheet).days
        assertEquals(LocalDate.parse("2026-12-21").toEpochDays(), week.first().epochDay)
        assertEquals(listOf(true, false, true, false, false, false, false), week.map { it.isDone })
        assertEquals(listOf(2), week.indices.filter { week[it].isToday })
        assertEquals(4, week.count { it.isAhead })
        val month = assertIs<DeskAiSheetData.Month>(ready(recipe(DeskAiMeasure.ActiveDays, DeskAiPeriod.Week, sheet = DeskAiSheet.Month), ticks).sheet)
        assertEquals(31, month.days.size)
    }

    /** Loading less than the recipe counts would show a smaller number with no error. */
    @Test
    fun completionsAreLoadedFromTheStartOfThePeriod_orOfTheSheet() {
        fun since(period: DeskAiPeriod, sheet: DeskAiSheet = DeskAiSheet.Rows) = aiCompletedSince(recipe(DeskAiMeasure.ActiveDays, period, sheet = sheet), NOW, TimeZone.UTC)
        assertEquals(millis("2026-12-23T00:00"), since(DeskAiPeriod.Today))
        assertEquals(millis("2026-12-21T00:00"), since(DeskAiPeriod.Week))
        assertEquals(millis("2026-12-01T00:00"), since(DeskAiPeriod.Month))
        assertEquals(millis("2026-01-01T00:00"), since(DeskAiPeriod.Year))
        assertEquals(millis("2026-12-01T00:00"), since(DeskAiPeriod.Week, DeskAiSheet.Month), "the sheet reaches further back")
        assertNull(aiCompletedSince(recipe(DeskAiMeasure.Left, DeskAiPeriod.Week), NOW, TimeZone.UTC))
    }

    private fun ready(recipe: DeskAiRecipe, list: DeskListData, binding: Long? = null, zone: TimeZone = TimeZone.UTC, now: Long = NOW): DeskAiContent.Ready =
        assertIs(evaluate(recipe, listOf(list), binding, zone, now))

    private fun evaluate(recipe: DeskAiRecipe, lists: List<DeskListData>, binding: Long? = null, zone: TimeZone = TimeZone.UTC, now: Long = NOW): DeskAiContent =
        DefaultDeskAiEvaluator.evaluate(
            recipe,
            DeskAiInput(
                source = deskAiSource(recipe, binding?.let { DeskTileBinding.Checklist(it) } ?: DeskTileBinding.None, lists, emptyMap(), "Inbox"),
                completed = lists.completions(), nowMillis = now, timeZone = zone, inboxTitle = "Inbox", lists = lists,
            ),
        )
}

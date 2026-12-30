package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistNodeType
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The pure desk derivation (FEATURE_SPEC §4.2 next reminder, §4.3 brief, §7 edit ops, §9 seed) and
 * the whole-desk build. §13 `DeskNextReminderTest` + `DeskBriefLadderTest` + the op half of
 * `DeskUndoTest` live here (the restore half is `DeskRepositoryTest`).
 *
 * Run:
 *   ./gradlew :feature:home:testAndroidHostTest --tests "com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDerivationTest"
 */
class DeskDerivationTest {

    // ── Next reminder (§4.2) ─────────────────────────────────────────────────

    @Test
    fun reminderDueToday_standsOnBothTiles_andCountsAsTodaysTask() {
        val view = build(
            items = listOf(item("dentist", at(10, 30)), item("a", at(12, 0)), item("b", at(13, 0)), item("c", at(14, 0))),
            placements = listOf(tile(1, DeskTileKind.Today, DeskTileSize.Large), tile(2, DeskTileKind.NextReminder, DeskTileSize.Square)),
            now = at(10, 0),
        )

        val today = view.today()
        assertEquals(listOf("dentist", "a"), today.rows.map { it.task.item.text })
        assertEquals(2, today.overflowCount, "b and c")
        assertEquals("dentist", view.reminder()?.task?.item?.text)
    }

    /**
     * Emulator frame 03: the only task today was also the next reminder → the tile took it, Today
     * showed no row, "1 more today" and a hint with no circle. Today must keep its only task, and the
     * reminder tile shows it too.
     */
    @Test
    fun onlyTodayTaskIsTheNextReminder_standsOnBothTiles() {
        val view = build(
            items = listOf(item("desk a", at(16, 30))),
            placements = listOf(tile(1, DeskTileKind.Today, DeskTileSize.Large, brief = 0), tile(2, DeskTileKind.NextReminder, DeskTileSize.Square, brief = 1)),
            now = at(15, 35),
            firstTickDone = false,
        )

        val today = view.today()
        assertEquals(listOf("desk a"), today.rows.map { it.task.item.text })
        assertEquals(0, today.overflowCount)
        assertTrue(today.showFirstRunHint, "a tickable row is there")
        assertEquals(1, today.leftCount)
        assertEquals("desk a", view.reminder()?.task?.item?.text)
        assertEquals(listOf(1L, 2L), view.pack.tiles.map { it.placement.id }, "the reminder tile stays")
    }

    @Test
    fun onlyTodayTaskIsAReminder_andALaterReminderExists_tileStillShowsTheNextOne() {
        val view = build(
            items = listOf(item("desk a", at(16, 30)), item("tomorrow call", tomorrowAt(9, 0))),
            placements = listOf(tile(1, DeskTileKind.Today, DeskTileSize.Large), tile(2, DeskTileKind.NextReminder, DeskTileSize.Square)),
            now = at(15, 35),
        )

        assertEquals(listOf("desk a"), view.today().rows.map { it.task.item.text })
        assertEquals("desk a", view.reminder()?.task?.item?.text)
    }

    /** A reminder shown on its tile while Today's rows are full is still one of Today's "more". */
    @Test
    fun reminderInTodaysOverflow_shownOnItsTile_isCountedAsMore() {
        val view = build(
            items = listOf(item("a", at(8, 0) + 3 * DAY), item("o1", at(9, 0) - DAY), item("o2", at(9, 0) - 2 * DAY), item("later", at(16, 0))),
            placements = listOf(tile(1, DeskTileKind.Today, DeskTileSize.Large), tile(2, DeskTileKind.NextReminder, DeskTileSize.Square)),
            now = at(10, 0),
        )

        val today = view.today()
        assertEquals(listOf("o2", "o1"), today.rows.map { it.task.item.text })
        assertEquals("later", view.reminder()?.task?.item?.text)
        assertEquals(1, today.overflowCount, "\"later\" is on the reminder tile and is still left today")
    }

    /** Emulator 2026-12-21: "4 left" over three rows, the fourth task was only on the reminder tile and looked lost. */
    @Test
    fun rowsPlusMoreIsTheNumberLeft_withATaskOnBothTiles() {
        val today = (0 until 4).map { item("t$it", at(11 + it, 0)) }
        val tomorrow = (0 until 4).map { item("m$it", tomorrowAt(9 + it, 0)) }
        val overdue = listOf(item("o1", at(9, 0) - DAY), item("o2", at(9, 0) - 2 * DAY))
        val days = mapOf(
            "today" to (today + tomorrow to at(10, 0)),
            "today with overdue" to (overdue + today to at(10, 0)),
            "one task" to (today.take(1) to at(10, 0)),
            "tomorrow" to (tomorrow to at(21, 0)),
        )
        for ((name, day) in days) for (size in DeskTileKind.Today.sizes) {
            val (items, now) = day
            val view = build(
                items = items,
                placements = listOf(tile(1, DeskTileKind.Today, size), tile(2, DeskTileKind.NextReminder, DeskTileSize.Square)),
                now = now,
            )

            val hero = view.today()
            val shared = view.reminder()?.task?.key
            assertTrue(hero.candidateRows.any { it.task.key == shared }, "$name, $size: the reminder's task is Today's too")
            assertEquals(hero.leftCount, hero.rows.size + hero.overflowCount, "$name, $size: rows + more")
            assertEquals(hero.leftCount, hero.candidateRows.size, "$name, $size: the list the tile draws from")
        }
    }

    /** Ticking the day down one by one: nothing on the desk moves, the tile redraws inside its own cells. */
    @Test
    fun tickingTheDayDown_theReminderTileStays_andTheDeskDoesNotMove() {
        val placements = listOf(
            tile(1, DeskTileKind.Today, DeskTileSize.Large, brief = 0),
            tile(2, DeskTileKind.NextReminder, DeskTileSize.Square, brief = 1),
            tile(3, DeskTileKind.Progress, DeskTileSize.Small, brief = 2),
            tile(10, DeskTileKind.QuickCapture, DeskTileSize.Wide, order = 3),
        )
        val items = (0 until 4).map { item("t$it", at(11 + it, 0)) }

        val desks = (0..4).map { build(items = items.drop(it), placements = placements, now = at(10, 0)).pack.tiles.map { t -> t.placement.id to t.cells } }

        desks.forEach { desk -> assertEquals(listOf(1L, 2L, 3L, 10L), desk.map { it.first }.sorted()) }
        desks.forEachIndexed { done, desk -> assertEquals(desks[0], desk, "$done ticked") }
    }

    @Test
    fun firstRunHint_onlyWithATickableRow() {
        val view = build(items = emptyList(), placements = listOf(tile(1, DeskTileKind.Today, DeskTileSize.Large)), now = at(10, 0), firstTickDone = false)

        assertEquals(false, view.today().showFirstRunHint, "no circle to tick → no hint")
    }

    // ── The brief's Today keeps its stored size (it draws itself stacked) ───

    private val briefDesk = listOf(
        tile(1, DeskTileKind.Today, DeskTileSize.Large, brief = 0),
        tile(3, DeskTileKind.Progress, DeskTileSize.Small, brief = 1),
        tile(10, DeskTileKind.QuickCapture, DeskTileSize.Wide, order = 3),
        tile(11, DeskTileKind.Projects, DeskTileSize.Small, order = 4),
    )

    /** 0 to 4 rows, with and without the first-run hint: one size, so one layout of everything else. */
    @Test
    fun briefToday_keepsItsStoredSize_whateverItHolds() {
        for (count in 0..4) for (ticked in listOf(true, false)) {
            val items = (0 until count).map { item("t$it", at(12 + it, 0)) }

            val view = build(items = items, placements = briefDesk, now = at(10, 0), firstTickDone = ticked)

            val today = view.pack.tiles.first { it.placement.id == 1L }
            assertEquals(DeskTileSize.Large, today.renderSize, "$count rows, ticked=$ticked")
            assertEquals(DeskCellRect(0, 0, 4, 2), today.cells, "$count rows, ticked=$ticked")
            assertEquals(emptyList(), view.pack.holes, "$count rows, ticked=$ticked")
        }
    }

    @Test
    fun briefToday_oneRowPlusRecentlyDone_keepsTheStruckRow() {
        val done = DeskTask(item("done", null).withChecked(true, at(9, 50)), checklistId = 1, listTitle = INBOX, fillId = INBOX_FILL_ID)

        val view = build(items = listOf(item("a", at(12, 0))), placements = briefDesk, now = at(10, 0), completed = listOf(done))

        assertEquals(listOf("a"), view.today().rows.map { it.task.item.text })
        assertEquals("done", view.today().recentlyDone?.item?.text)
    }

    /**
     * Emulator QA 2026-12-10 (frames desk-qa2 a1/a2): a tick on a Checklist tile further down made that
     * item "recently done" and moved every tile under Today. A tick elsewhere must not reflow the desk.
     */
    @Test
    fun briefToday_oneRow_tickInAnotherList_keepsTheDeskLayout() {
        val items = listOf(item("QA dated", at(15, 0)))
        val ticked = DeskTask(item("milk", null).withChecked(true, at(9, 59)), checklistId = 2, listTitle = "Groceries", fillId = 20)

        val before = build(items = items, placements = briefDesk, now = at(10, 0))
        val after = build(items = items, placements = briefDesk, now = at(10, 0), completed = listOf(ticked))

        assertEquals(before.pack.tiles.map { it.placement.id to it.cells }, after.pack.tiles.map { it.placement.id to it.cells })
    }

    // ── Edit mode packs the user's tiles on their own (emulator frame 04a) ───

    /**
     * In edit mode the brief collapses into one locked row, so the user's tiles must be packed as if
     * the brief were not there: a Small that filled the hole beside the brief would otherwise sit
     * in the RIGHT column with an empty cell on its left.
     */
    @Test
    fun editMode_userTilesPackedWithoutTheBrief() {
        val placements = listOf(
            tile(1, DeskTileKind.Today, DeskTileSize.Large, brief = 0),
            tile(2, DeskTileKind.NextReminder, DeskTileSize.Square, brief = 1),
            tile(3, DeskTileKind.Progress, DeskTileSize.Small, brief = 2),
            tile(10, DeskTileKind.Projects, DeskTileSize.Small, order = 3),
            tile(11, DeskTileKind.QuickCapture, DeskTileSize.Wide, order = 4),
        )

        val normal = build(placements = placements, now = at(10, 0))
        val editing = build(placements = placements, now = at(10, 0), editing = true)

        assertEquals(DeskCellRect(2, 3, 2, 1), normal.pack.cellsOf(10), "at rest Projects fills the hole beside the brief")
        val briefBottom = editing.pack.tiles.filter { it.placement.briefSlot != null }.maxOf { it.cells.row + it.cells.rows }
        assertEquals(DeskCellRect(0, briefBottom, 2, 1), editing.pack.cellsOf(10), "left column, first row under the brief")
        assertEquals(DeskCellRect(0, briefBottom + 1, 4, 1), editing.pack.cellsOf(11))
    }

    /**
     * Owner's device, Edit Home while dragging: the brief collapses into one locked row, so the free
     * cells beside the brief's Square no longer exist — yet they were offered as "Drop a small widget
     * here" slots, drawn over the brief row. Drop slots are the user grid's holes only.
     */
    @Test
    fun editMode_dropSlotsAreOnlyTheUserGridsHoles() {
        val placements = listOf(
            tile(1, DeskTileKind.Today, DeskTileSize.Large, brief = 0),
            tile(3, DeskTileKind.Progress, DeskTileSize.Small, brief = 1),
            tile(2, DeskTileKind.NextReminder, DeskTileSize.Square, brief = 2),
            tile(10, DeskTileKind.QuickCapture, DeskTileSize.Wide, order = 3),
            tile(11, DeskTileKind.Projects, DeskTileSize.Small, order = 4),
        )

        val editing = build(placements = placements, now = at(10, 0), editing = true)

        val briefBottom = editing.pack.tiles.filter { it.placement.briefSlot != null }.maxOf { it.cells.row + it.cells.rows }
        assertEquals(
            emptyList(),
            editing.pack.holes.filter { it.cells.row < briefBottom },
            "no drop slot in the collapsed brief's rows",
        )
        assertEquals(
            listOf(DeskHole(DeskCellRect(2, briefBottom + 1, 2, 1))),
            editing.pack.holes,
            "the hole beside the user's Small stays",
        )
    }

    /**
     * Emulator QA 2026-12-21, font scale 1.3: Projects, stored Square, paired with the brief's Square and took
     * half a row on the desk, but Edit Home paired the user's Squares alone and drew it full width.
     */
    @Test
    fun editMode_squarePairedWithTheBriefsSquare_keepsItsDeskSize() {
        val placements = listOf(
            tile(1, DeskTileKind.Today, DeskTileSize.Large, brief = 0),
            tile(2, DeskTileKind.NextReminder, DeskTileSize.Square, brief = 1),
            tile(10, DeskTileKind.Projects, DeskTileSize.Square, order = 3),
            tile(11, DeskTileKind.QuickCapture, DeskTileSize.Wide, order = 4),
        )

        val desk = build(placements = placements, now = at(10, 0), density = DeskDensity.Large)
        val editing = build(placements = placements, now = at(10, 0), density = DeskDensity.Large, editing = true)

        assertEquals(DeskTileSize.Square, desk.pack.renderSizes()[10L], "on the desk")
        assertEquals(desk.pack.renderSizes(), editing.pack.renderSizes(), "Edit Home draws every tile at its desk size")
        assertEquals(placements, editing.pack.tiles.map { it.placement }, "the stored placements stay")
        val briefBottom = editing.pack.tiles.filter { it.placement.briefSlot != null }.maxOf { it.cells.row + it.cells.rows }
        assertEquals(DeskCellRect(0, briefBottom, 2, 2), editing.pack.cellsOf(10), "still packed under the brief")
    }

    /** The reminder shares its only task with the Tomorrow hero: it is still on the desk, and still the pair of the user's Square. */
    @Test
    fun editMode_reminderSharingTheHerosTaskIsAPairForTheUsersSquare() {
        val placements = listOf(
            tile(1, DeskTileKind.Today, DeskTileSize.Wide, brief = 0),
            tile(2, DeskTileKind.NextReminder, DeskTileSize.Square, brief = 1),
            tile(10, DeskTileKind.Projects, DeskTileSize.Square, order = 3),
        )
        val items = listOf(item("own", tomorrowAt(9, 0)))

        val desk = build(items = items, placements = placements, now = at(21, 0), density = DeskDensity.Large)
        val editing = build(items = items, placements = placements, now = at(21, 0), density = DeskDensity.Large, editing = true)

        assertEquals(mapOf(1L to DeskTileSize.Wide, 2L to DeskTileSize.Square, 10L to DeskTileSize.Square), desk.pack.renderSizes())
        assertEquals(desk.pack.renderSizes(), editing.pack.renderSizes())
    }

    @Test
    fun withoutAReminderTile_theTodayRowsKeepTheReminderItem() {
        val view = build(
            items = listOf(item("dentist", at(10, 30)), item("a", at(12, 0))),
            placements = listOf(tile(1, DeskTileKind.Today, DeskTileSize.Large)),
            now = at(10, 0),
        )

        assertEquals(listOf("dentist", "a"), view.today().rows.map { it.task.item.text })
    }

    @Test
    fun reminderTomorrow_alreadyAHeroRow_standsOnBothTiles() {
        val view = build(
            items = listOf(item("t1", tomorrowAt(9, 0)), item("t2", tomorrowAt(10, 0)), item("t3", tomorrowAt(11, 0))),
            placements = listOf(tile(1, DeskTileKind.Today, DeskTileSize.Large), tile(2, DeskTileKind.NextReminder, DeskTileSize.Square)),
            now = at(21, 0),
        )

        assertEquals(DeskHeroDay.Tomorrow, view.today().heroDay)
        assertEquals(listOf("t1", "t2"), view.today().rows.map { it.task.item.text })
        assertEquals("t1", view.reminder()?.task?.item?.text)
        assertEquals(1, view.today().overflowCount)
    }

    /** Today Square draws ONE row: the second task is not on it, so "1 more" must count it. */
    @Test
    fun todaySquare_secondTomorrowTask_isCountedAsMore_notLost() {
        val view = build(
            items = listOf(item("a", tomorrowAt(9, 0)), item("b", tomorrowAt(11, 0))),
            placements = listOf(tile(1, DeskTileKind.Today, DeskTileSize.Square), tile(2, DeskTileKind.NextReminder, DeskTileSize.Square)),
            now = at(20, 30),
        )

        assertEquals(listOf(1L, 2L), view.pack.tiles.map { it.placement.id }, "the reminder tile stays")
        assertEquals("a", view.reminder()?.task?.item?.text)
        assertEquals(listOf("a", "b"), view.today().candidateRows.map { it.task.item.text })
        assertEquals(1, view.today().overflowCount)
    }

    /** desk-new: the only reminder is the hero's own row → both tiles show it. */
    @Test
    fun reminderTomorrow_onlyOne_andAHeroRow_standsOnBothTiles() {
        val view = build(
            items = listOf(item("own", tomorrowAt(9, 0))),
            placements = listOf(tile(1, DeskTileKind.Today, DeskTileSize.Large), tile(2, DeskTileKind.NextReminder, DeskTileSize.Square)),
            now = at(21, 0),
        )

        assertEquals(listOf(1L, 2L), view.pack.tiles.map { it.placement.id })
        assertEquals("own", view.reminder()?.task?.item?.text)
        assertEquals(listOf("own"), view.today().rows.map { it.task.item.text })
    }

    @Test
    fun missedToday_leadsTheTile_asMissed() {
        val view = build(
            items = listOf(item("missed", at(8, 0)), item("later", at(15, 0))),
            placements = listOf(tile(2, DeskTileKind.NextReminder, DeskTileSize.Square)),
            now = at(10, 0),
        )

        val r = view.reminder()
        assertEquals("missed", r?.task?.item?.text)
        assertEquals(true, r?.missed)
        assertEquals(true, r?.dueToday)
    }

    @Test
    fun nothingDated_tileShowsItsEmptyState_notCollapsed() {
        val view = build(items = listOf(item("undated", null)), placements = listOf(tile(2, DeskTileKind.NextReminder, DeskTileSize.Square)), now = at(10, 0))

        assertEquals(listOf(2L), view.pack.tiles.map { it.placement.id })
        assertNull(view.reminder())
    }

    // ── Morning brief (§4.3) ─────────────────────────────────────────────────

    @Test
    fun brief_reminderWithin24h_thenFillInProgress() {
        val inProgress = list(5, "Groceries", listOf(item("milk", null).withChecked(true, at(9, 0)), item("eggs", null)))
        val pending = pendingTasks(listOf(inbox(listOf(item("call", at(15, 0)))), inProgress), INBOX)

        val picks = composeBrief(listOf(inbox(emptyList()), inProgress), pending, at(10, 0))

        assertEquals(
            listOf(
                DeskBriefPick(DeskTileKind.Today),
                DeskBriefPick(DeskTileKind.NextReminder),
                DeskBriefPick(DeskTileKind.Progress, DeskTileBinding.Checklist(5)),
            ),
            picks,
        )
    }

    @Test
    fun brief_noHits_fallsBackToTheReminderEmptyStateOnce() {
        val picks = composeBrief(emptyList(), emptyList(), at(10, 0))

        assertEquals(listOf(DeskBriefPick(DeskTileKind.Today), DeskBriefPick(DeskTileKind.NextReminder)), picks)
    }

    @Test
    fun brief_reminderFurtherThan24h_isNotRungOne_butTheEmptyStateRungStillAddsTheTileOnce() {
        val pending = pendingTasks(listOf(inbox(listOf(item("far", at(10, 0) + 3 * DAY)))), INBOX)

        val picks = composeBrief(emptyList(), pending, at(10, 0))

        assertEquals(1, picks.count { it.kind == DeskTileKind.NextReminder }, "no duplicates")
    }

    @Test
    fun briefDay_startsAt0400() {
        assertEquals(deskBriefDay(at(0, 0) - 1, ZONE), deskBriefDay(at(3, 59), ZONE), "01:00–03:59 is still yesterday's brief")
        assertEquals(deskBriefDay(at(3, 59), ZONE) + 1, deskBriefDay(at(4, 0), ZONE))
    }

    @Test
    fun applyBrief_rewritesSlotsInPlace_keepsIdAndSizeWhenKindUnchanged() {
        val current = listOf(
            tile(1, DeskTileKind.Today, DeskTileSize.Wide, brief = 0),
            tile(2, DeskTileKind.NextReminder, DeskTileSize.Small, brief = 1),
            tile(3, DeskTileKind.Progress, DeskTileSize.Small, brief = 2),
            tile(9, DeskTileKind.QuickCapture, DeskTileSize.Wide, order = 3),
        )

        val next = applyBrief(current, listOf(DeskBriefPick(DeskTileKind.Today), DeskBriefPick(DeskTileKind.NextReminder)))

        assertEquals(listOf(1L, 2L, 9L), next.map { it.id }, "slot 2 is gone; user tiles untouched")
        assertEquals(DeskTileSize.Wide, next[0].size, "Today keeps its chosen size")
        assertEquals(DeskTileSize.Small, next[1].size)
    }

    // ── A task without a date (SPEC first-minutes §9, the second day) ────────

    /** The newcomer's case: one task, no date; the next day the desk must still hold it. */
    @Test
    fun undatedTask_standsOnToday() {
        val view = build(
            items = listOf(item("see a doctor", null)),
            placements = listOf(tile(1, DeskTileKind.Today, DeskTileSize.Large, brief = 0)),
            now = at(10, 0),
        )

        assertEquals(listOf("see a doctor"), view.today().candidateRows.map { it.task.item.text })
        assertEquals(1, view.today().leftCount)
    }

    /** Overdue, today's and undated in that order, three rows; an undated task never counts as done-of-total. */
    @Test
    fun todayHolds_overdueThenTodayThenUndated() {
        val view = build(
            items = listOf(item("no date 1", null), item("today", at(12, 0)), item("late", at(9, 0) - DAY), item("no date 2", null)),
            placements = listOf(tile(1, DeskTileKind.Today, DeskTileSize.Large, brief = 0)),
            now = at(10, 0),
        )

        val today = view.today()
        assertEquals(listOf("late", "today", "no date 1", "no date 2"), today.candidateRows.map { it.task.item.text })
        assertEquals(listOf("late", "today"), today.rows.map { it.task.item.text })
        assertEquals(4, today.leftCount)
        assertEquals(2, today.undatedCount)
        assertEquals(0 to 1, today.done to today.total, "the day's progress stays about dated tasks")
    }

    @Test
    fun tomorrowsTaskShows_onlyWhenThereIsNothingElse() {
        val placements = listOf(tile(1, DeskTileKind.Today, DeskTileSize.Large, brief = 0))
        val only = build(items = listOf(item("t", tomorrowAt(9, 0))), placements = placements, now = at(10, 0))
        val withUndated = build(items = listOf(item("t", tomorrowAt(9, 0)), item("u", null)), placements = placements, now = at(21, 0))

        assertEquals("t", only.today().tomorrowNext?.item?.text)
        assertEquals(listOf("u"), withUndated.today().candidateRows.map { it.task.item.text }, "an undated task keeps the day open")
        assertEquals(DeskHeroDay.Today, withUndated.today().heroDay)
    }

    // ── A new desk says nothing twice (SPEC §9) ──────────────────────────────

    private fun ready(items: List<ChecklistFillItem>, projects: List<DeskListData> = emptyList()): List<DeskTileKind> {
        val lists = listOf(inbox(items)) + projects
        return readyWaitingTiles(lists, pendingTasks(lists, INBOX), at(10, 0), ZONE).map { it.first }
    }

    @Test
    fun waitingTiles_needSomethingOfTheirOwn() {
        assertEquals(emptyList(), ready(listOf(item("a", null))), "one task without a date")
        assertEquals(emptyList(), ready(listOf(item("a", at(12, 0)), item("b", at(18, 0)))), "one day only")
        assertEquals(
            listOf(DeskTileKind.NextReminder, DeskTileKind.WeekAhead),
            ready(listOf(item("a", at(12, 0)), item("b", tomorrowAt(9, 0)))),
        )
    }

    @Test
    fun seed_newDesk_isTodayAndQuickCapture() {
        val seed = seedLayout(listOf(DeskBriefPick(DeskTileKind.Today)))

        assertEquals(listOf(DeskTileKind.Today, DeskTileKind.QuickCapture), seed.map { it.kind })
        assertEquals(listOf(DeskTileSize.Large, DeskTileSize.Wide), seed.map { it.size })
        assertEquals(listOf(0, null), seed.map { it.briefSlot })
        assertTrue(isNewDesk(seed))
    }

    @Test
    fun seed_readyTiles_takeTheirPlacesAroundQuickCapture() {
        val kinds = listOf(DeskTileKind.NextReminder, DeskTileKind.Projects, DeskTileKind.WeekAhead)

        val seed = seedLayout(listOf(DeskBriefPick(DeskTileKind.Today)), ready = kinds.map { it to DeskTileBinding.None })

        assertEquals(
            listOf(DeskTileKind.Today, DeskTileKind.NextReminder, DeskTileKind.QuickCapture, DeskTileKind.Projects, DeskTileKind.WeekAhead),
            seed.map { it.kind },
        )
        assertEquals(listOf(DeskTileSize.Large, DeskTileSize.Square, DeskTileSize.Wide, DeskTileSize.Small, DeskTileSize.Wide), seed.map { it.size })
        assertEquals(listOf(0, null, null, null, null), seed.map { it.briefSlot })
    }

    @Test
    fun aDeskWithTheOldBrief_isNotANewDesk() {
        assertEquals(false, isNewDesk(listOf(tile(1, DeskTileKind.Today, DeskTileSize.Large, brief = 0), tile(2, DeskTileKind.NextReminder, DeskTileSize.Square, brief = 1))))
    }

    // ── Edit ops (§7) ────────────────────────────────────────────────────────

    private val desk = listOf(
        tile(1, DeskTileKind.Today, DeskTileSize.Large, brief = 0),
        tile(10, DeskTileKind.Projects, DeskTileSize.Small, order = 1),
        tile(11, DeskTileKind.WeekAhead, DeskTileSize.Wide, order = 2),
        tile(12, DeskTileKind.QuickCapture, DeskTileSize.Wide, order = 3),
    )

    @Test
    fun move_putsTheTileAtTheTargetsPosition_briefStaysFirst() {
        val moved = moveTile(desk, tileId = 12, toOrder = 1)

        assertEquals(listOf(1L, 12L, 10L, 11L), moved.map { it.id })
        assertEquals(listOf(0, 1, 2, 3), moved.map { it.order })
    }

    @Test
    fun move_aBriefTile_changesNothing() {
        assertEquals(normalizeOrder(desk), moveTile(desk, tileId = 1, toOrder = 3))
    }

    @Test
    fun remove_dropsTheTile_andRenumbers() {
        val next = removeTile(desk, 10)

        assertEquals(listOf(1L, 11L, 12L), next.map { it.id })
        assertEquals(listOf(0, 1, 2), next.map { it.order })
    }

    @Test
    fun resize_toAnIllegalSize_isIgnored() {
        assertEquals(desk, resizeTile(desk, 10, DeskTileSize.Wide), "Projects has no Wide")
        assertEquals(DeskTileSize.Square, resizeTile(desk, 10, DeskTileSize.Square).first { it.id == 10L }.size)
    }

    @Test
    fun add_appendsAtTheEnd_withIdZero_coercingAnIllegalSize() {
        val next = addTile(desk, DeskTileKind.Progress, DeskTileSize.Large, DeskTileBinding.Checklist(7))

        val added = next.last()
        assertEquals(0L, added.id)
        assertEquals(DeskTileSize.Small, added.size, "Progress has no Large → its default")
        assertEquals(DeskTileBinding.Checklist(7), added.binding)
    }

    @Test
    fun freedCells_shrinkHoldsTheFreedStrip_growFreesNothing() {
        assertEquals(DeskCellRect(0, 1, 4, 1), freedCells(DeskCellRect(0, 0, 4, 2), DeskTileSize.Wide))
        assertEquals(DeskCellRect(2, 0, 2, 2), freedCells(DeskCellRect(0, 0, 4, 2), DeskTileSize.Square))
        assertNull(freedCells(DeskCellRect(0, 0, 2, 1), DeskTileSize.Square))
    }

    // ── Whole desk: list tiles and partial states (§8) ───────────────────────

    @Test
    fun checklistTile_boundToDefaultFill_showsLeafRows_andItsFillId() {
        val folder = ChecklistItem(text = "Dairy", type = ChecklistNodeType.FOLDER)
        val groceries = Checklist(id = 5, name = "Groceries", items = listOf(folder))
        val fill = ChecklistFill(
            id = 50,
            checklistId = 5,
            name = "default",
            isDefault = true,
            items = listOf(
                ChecklistFillItem(text = "Dairy", checked = false, templateItemId = folder.id),
                item("milk", null),
                item("eggs", null).withChecked(true, at(9, 0)),
            ),
        )
        val view = build(
            lists = listOf(DeskListData(groceries, fill)),
            placements = listOf(tile(3, DeskTileKind.Checklist, DeskTileSize.Square, binding = DeskTileBinding.Checklist(5))),
            now = at(10, 0),
        )

        val data = assertIs<DeskTileData.Checklist>(assertIs<DeskTileContent.Ready>(view.tiles[3]).data)
        assertEquals(50L, data.fillId)
        assertEquals(1, data.done)
        assertEquals(2, data.total, "the folder mirror row is not a task")
        assertEquals(listOf("milk"), data.uncheckedRows.map { it.text })
        assertNull(data.fillName, "the default fill shows no fill name")
    }

    // ── R6 tile data: overdue / next item / week counts / project totals ─────

    private fun listTile(items: List<ChecklistFillItem>, kind: DeskTileKind): DeskTileData {
        val view = build(
            lists = listOf(list(5, "Groceries", items)),
            placements = listOf(tile(3, kind, DeskTileSize.Square, binding = DeskTileBinding.Checklist(5))),
            now = at(10, 0),
        )
        return assertIs<DeskTileContent.Ready>(view.tiles[3]).data
    }

    @Test
    fun checklistTile_overdueItemsLeadAndAreCounted_otherOrderKept() {
        val data = assertIs<DeskTileData.Checklist>(
            listTile(
                listOf(item("plain", null), item("today", at(15, 0)), item("old", at(9, 0) - DAY), item("older", at(9, 0) - 2 * DAY), item("last", null).withChecked(true, at(8, 0))),
                DeskTileKind.Checklist,
            ),
        )

        assertEquals(listOf("old", "older", "plain", "today"), data.uncheckedRows.map { it.text })
        assertEquals(2, data.overdueCount, "earlier-day only; an earlier hour today is not overdue")
    }

    @Test
    fun checklistTile_noOverdue_orderUntouched_overdueCountZero() {
        val data = assertIs<DeskTileData.Checklist>(listTile(listOf(item("b", null), item("a", at(15, 0))), DeskTileKind.Checklist))

        assertEquals(listOf("b", "a"), data.uncheckedRows.map { it.text })
        assertEquals(0, data.overdueCount)
    }

    @Test
    fun checklistTile_allChecked_isDoneWithNoRows() {
        val data = assertIs<DeskTileData.Checklist>(
            listTile(listOf(item("a", null).withChecked(true, at(8, 0)), item("b", null).withChecked(true, at(9, 0))), DeskTileKind.Checklist),
        )

        assertEquals(2, data.done)
        assertEquals(2, data.total)
        assertEquals(emptyList(), data.uncheckedRows)
        assertEquals(0, data.overdueCount)
    }

    @Test
    fun checklistTile_doneRows_latestFirst_unstampedAfterInListOrder_capped_foldersExcluded() {
        val folder = ChecklistItem(text = "Dairy", type = ChecklistNodeType.FOLDER)
        val stamped = (1..7).map { item("s$it", null).withChecked(true, at(1, 0) + it * 60_000L) }
        val fill = ChecklistFill(
            id = 50, checklistId = 5, name = "default", isDefault = true,
            items = listOf(
                ChecklistFillItem(text = "Dairy", checked = true, templateItemId = folder.id),
                ChecklistFillItem(text = "legacy", checked = true),
                item("open", null),
            ) + stamped,
        )
        val view = build(
            lists = listOf(DeskListData(Checklist(id = 5, name = "G", items = listOf(folder)), fill)),
            placements = listOf(tile(3, DeskTileKind.Checklist, DeskTileSize.Square, binding = DeskTileBinding.Checklist(5))),
            now = at(10, 0),
        )

        val data = assertIs<DeskTileData.Checklist>(assertIs<DeskTileContent.Ready>(view.tiles[3]).data)
        assertEquals(listOf("s7", "s6", "s5", "s4", "s3", "s2"), data.doneRows.map { it.text }, "capped at 6, folder out")
        assertEquals(8, data.done, "7 stamped + legacy; the folder mirror is not counted")

        val few = assertIs<DeskTileData.Checklist>(
            listTile(listOf(ChecklistFillItem(text = "legacy", checked = true), item("a", null).withChecked(true, at(8, 0)), item("o", null)), DeskTileKind.Checklist),
        )
        assertEquals(listOf("a", "legacy"), few.doneRows.map { it.text })
        assertEquals(emptyList(), assertIs<DeskTileData.Checklist>(listTile(listOf(item("o", null)), DeskTileKind.Checklist)).doneRows)
    }

    @Test
    fun progressTile_nextItemIsTheFirstUncheckedRow_overdueFirst_nullWhenNothingLeft() {
        val withNext = assertIs<DeskTileData.Progress>(
            listTile(listOf(item("milk", null), item("oil", at(9, 0) - DAY), item("eggs", null).withChecked(true, at(8, 0))), DeskTileKind.Progress),
        )
        assertEquals("oil", withNext.nextItemTitle)

        val none = assertIs<DeskTileData.Progress>(listTile(listOf(item("eggs", null).withChecked(true, at(8, 0))), DeskTileKind.Progress))
        assertNull(none.nextItemTitle)
        assertNull(assertIs<DeskTileData.Progress>(listTile(emptyList(), DeskTileKind.Progress)).nextItemTitle)
    }

    @Test
    fun progressTile_nextItemCarriesTheRowAndItsFill() {
        val milk = item("milk", null)
        val oil = item("oil", at(9, 0) - DAY)
        val data = assertIs<DeskTileData.Progress>(listTile(listOf(milk, oil), DeskTileKind.Progress))

        assertEquals(oil.id, data.nextItem?.id, "overdue first, same as uncheckedRows")
        assertEquals("oil", data.nextItemTitle)
        assertEquals(50L, data.fillId, "list 5's default fill")
        assertNull(assertIs<DeskTileData.Progress>(listTile(emptyList(), DeskTileKind.Progress)).nextItem)
    }

    @Test
    fun weekAhead_fullCountPerDay_dotsStayCapped_nextBeyondWeekIsTheEarliestLaterDay() {
        val sevenDays = at(9, 0) + 7 * DAY
        val tile = weekAheadTile(
            pending = listOf(
                task("a", at(14, 0)), task("b", at(15, 0)), task("c", at(16, 0)), task("d", at(17, 0)), task("e", at(18, 0)),
                task("far2", sevenDays + 3 * DAY), task("far1", sevenDays),
                task("overdue", at(9, 0) - DAY),
            ),
            nowMillis = at(10, 0),
            timeZone = ZONE,
        )

        assertEquals(3, tile.days[0].dots)
        assertEquals(5, tile.days[0].count)
        assertEquals(0, tile.days[1].count)
        assertEquals(sevenDays / DAY, tile.nextBeyondWeekEpochDay, "day 7 is the first day outside the window; overdue is ignored")
    }

    @Test
    fun weekAhead_emptyOrOnlyInsideTheWindow_hasNoNextBeyondWeek() {
        assertNull(weekAheadTile(emptyList(), at(10, 0), ZONE).nextBeyondWeekEpochDay)
        val inside = weekAheadTile(listOf(task("x", at(9, 0) + 6 * DAY)), at(10, 0), ZONE)
        assertNull(inside.nextBeyondWeekEpochDay)
        assertEquals(1, inside.days[6].count)
    }

    @Test
    fun projectsTile_openTotalAndCompletedCountCoverAllProjects_notJustTop() {
        val projects = (1L..8L).map { id -> list(id + 10, "P$id", List(id.toInt()) { item("i$it", null) }) }
        val finished = list(30, "Done", listOf(item("x", null).withChecked(true, at(8, 0))))
        val emptyProject = list(31, "Empty", emptyList())
        val view = build(
            lists = projects + finished + emptyProject,
            placements = listOf(tile(4, DeskTileKind.Projects, DeskTileSize.Large)),
            now = at(10, 0),
        )

        val data = assertIs<DeskTileData.Projects>(assertIs<DeskTileContent.Ready>(view.tiles[4]).data)
        assertEquals(10, data.projectCount)
        assertEquals(6, data.top.size)
        assertEquals(36, data.openTotal, "1+2+..+8, not the six shown")
        assertEquals(1, data.completedCount, "an empty project is not 'completed'")
    }

    @Test
    fun projectsTile_noProjects_isZeroes() {
        val view = build(placements = listOf(tile(4, DeskTileKind.Projects, DeskTileSize.Large)), now = at(10, 0))

        val data = assertIs<DeskTileData.Projects>(assertIs<DeskTileContent.Ready>(view.tiles[4]).data)
        assertEquals(0, data.openTotal)
        assertEquals(0, data.completedCount)
    }

    @Test
    fun todayTile_carriesDayMarksAndLeftCount_reminderItemIncluded() {
        val view = build(
            items = listOf(item("dentist", at(10, 30)), item("a", at(12, 0)), item("old", at(9, 0) - DAY)),
            placements = listOf(tile(1, DeskTileKind.Today, DeskTileSize.Large), tile(2, DeskTileKind.NextReminder, DeskTileSize.Square)),
            now = at(10, 0),
        )

        val today = view.today()
        assertEquals(3, today.leftCount)
        assertEquals(listOf(DeskMarkState.Overdue, DeskMarkState.Open, DeskMarkState.Open), today.dayMarks.map { it.state })
        assertEquals((view.headline as DeskHeadline.ItemsLeft).count, today.leftCount)
    }

    @Test
    fun boundListDeleted_isSourceGone_neverRemoved() {
        val view = build(
            placements = listOf(tile(3, DeskTileKind.Progress, DeskTileSize.Small, binding = DeskTileBinding.Checklist(404))),
            now = at(10, 0),
        )

        assertIs<DeskTileContent.SourceGone>(view.tiles[3])
        assertEquals(listOf(3L), view.pack.tiles.map { it.placement.id })
    }

    @Test
    fun pendingSyncedBinding_isLoading_thenSourceGoneOnceThePullSettled() {
        val placements = listOf(tile(3, DeskTileKind.Checklist, DeskTileSize.Square, binding = DeskTileBinding.PendingChecklist("cloud-1")))

        assertEquals(DeskTileContent.Loading, build(placements = placements, now = at(10, 0)).tiles[3])
        assertIs<DeskTileContent.SourceGone>(build(placements = placements, now = at(10, 0), pullSettled = true).tiles[3])
    }

    @Test
    fun briefOff_hidesTheBriefTiles_andAnEmptyDeskIsEmpty() {
        val view = build(placements = listOf(tile(1, DeskTileKind.Today, DeskTileSize.Large, brief = 0)), now = at(10, 0), briefEnabled = false)

        assertTrue(view.isEmpty)
    }

    @Test
    fun weekAhead_dotsPerDay_cappedAtThree() {
        val items = (0 until 5).map { item("t$it", tomorrowAt(9 + it, 0)) } + item("today", at(15, 0))

        val days = weekAhead(pendingTasks(listOf(inbox(items)), INBOX), at(10, 0), ZONE)

        assertEquals(7, days.size)
        assertEquals(listOf(1, 3, 0, 0, 0, 0, 0), days.map { it.dots })
        assertTrue(days[0].isToday)
    }

    // ── Week ahead agenda (owner decision 2026-12-10) ────────────────────────

    private fun week(items: List<ChecklistFillItem>, now: Long = at(10, 0)) =
        weekAheadTile(pendingTasks(listOf(inbox(items)), INBOX), now, ZONE)

    @Test
    fun weekAgenda_ordersByDayThenTime_acrossDays() {
        val data = week(
            listOf(
                item("d3 late", at(18, 0) + 3 * DAY),
                item("tomorrow 9", tomorrowAt(9, 0)),
                item("today 15", at(15, 0)),
                item("d3 early", at(7, 0) + 3 * DAY),
                item("today 11", at(11, 0)),
            ),
        )

        assertEquals(listOf("today 11", "today 15", "tomorrow 9", "d3 early", "d3 late"), data.agenda.map { it.task.item.text })
        val today = data.days[0].epochDay
        assertEquals(listOf(today, today, today + 1, today + 3, today + 3), data.agenda.map { it.epochDay })
        data.agenda.forEach { assertEquals(it.task.dueAtMillis, it.dueAtMillis) }
    }

    /** A passed time earlier today is still today's (same as its dot); an earlier DAY is Today's overdue. */
    @Test
    fun weekAgenda_keepsPassedTimeToday_dropsEarlierDays_andUndated() {
        val data = week(listOf(item("this morning", at(8, 0)), item("yesterday", at(9, 0) - DAY), item("someday", null)))

        assertEquals(listOf("this morning"), data.agenda.map { it.task.item.text })
        assertEquals(0, data.agendaOverflowCount)
    }

    @Test
    fun weekAgenda_excludesDoneItems() {
        val data = week(listOf(item("open", tomorrowAt(9, 0)), item("done", tomorrowAt(10, 0)).withChecked(true, at(9, 0))))

        assertEquals(listOf("open"), data.agenda.map { it.task.item.text })
        assertEquals(1, data.days[1].dots)
    }

    @Test
    fun weekAgenda_windowIsDayZeroToDaySix_daySevenIsOut() {
        val data = week(listOf(item("d0", at(23, 0)), item("d6", at(23, 59) + 6 * DAY), item("d7", at(0, 0) + 7 * DAY)))

        assertEquals(listOf("d0", "d6"), data.agenda.map { it.task.item.text })
        assertEquals(0, data.agendaOverflowCount, "day 7 is not \"more this week\"")
        assertEquals(listOf(1, 0, 0, 0, 0, 0, 1), data.days.map { it.dots })
    }

    @Test
    fun weekAgenda_cappedAtSix_restIsOverflow() {
        val data = week((0 until 9).map { item("t$it", at(8, 0) + (it % 7) * DAY + it * 60_000L) })

        assertEquals(WEEK_AGENDA_CAP, data.agenda.size)
        assertEquals(3, data.agendaOverflowCount)
        assertEquals(listOf("t0", "t7", "t1", "t8", "t2", "t3"), data.agenda.map { it.task.item.text })
    }

    /** Dots and rows come from one list: a day's dots == its agenda rows (below the dot cap). */
    @Test
    fun weekAgenda_perDayCountsMatchTheDots() {
        val data = week(
            listOf(item("a", at(15, 0)), item("b", tomorrowAt(9, 0)), item("c", tomorrowAt(10, 0)), item("d", at(9, 0) + 4 * DAY)),
        )

        val rowsPerDay = data.agenda.groupingBy { it.epochDay }.eachCount()
        assertEquals(data.days.map { it.dots }, data.days.map { rowsPerDay[it.epochDay] ?: 0 })
        assertEquals(listOf(1, 2, 0, 0, 1, 0, 0), data.days.map { it.dots })
    }

    /** The week is its own view: an item on the Next-reminder tile / a Today row still shows here. */
    @Test
    fun weekTile_onTheDesk_isNotDedupedAgainstTodayOrNextReminder() {
        val view = build(
            items = listOf(item("dentist", at(10, 30)), item("a", at(12, 0))),
            placements = listOf(
                tile(1, DeskTileKind.Today, DeskTileSize.Large),
                tile(2, DeskTileKind.NextReminder, DeskTileSize.Square),
                tile(3, DeskTileKind.WeekAhead, DeskTileSize.Large),
            ),
            now = at(10, 0),
        )

        val data = assertIs<DeskTileData.WeekAhead>(assertIs<DeskTileContent.Ready>(view.tiles[3]).data)
        assertEquals(listOf("dentist", "a"), data.agenda.map { it.task.item.text })
        assertEquals("dentist", view.reminder()?.task?.item?.text)
    }

    @Test
    fun projects_excludeTheInbox_countOpenLeafItems() {
        val view = build(
            lists = listOf(inbox(listOf(item("x", null))), list(5, "Trip", listOf(item("a", null), item("b", null).withChecked(true, at(9, 0))))),
            placements = listOf(tile(4, DeskTileKind.Projects, DeskTileSize.Small)),
            now = at(10, 0),
        )

        val data = assertIs<DeskTileData.Projects>(assertIs<DeskTileContent.Ready>(view.tiles[4]).data)
        assertEquals(1, data.projectCount)
        assertEquals(listOf(DeskProjectSummary(5, "Trip", 1, total = 2)), data.top)
    }

    // ── R5 contract: ladder fillers, dot lists, project progress (2026-12-11) ──

    @Test
    fun todayDoneToday_everyItemDoneToday_mostRecentFirst_recentlyDoneIsItsHead() {
        val early = DeskTask(item("early", null).withChecked(true, at(7, 0)), checklistId = 1, listTitle = INBOX, fillId = INBOX_FILL_ID)
        val recent = DeskTask(item("recent", null).withChecked(true, at(9, 40)), checklistId = 5, listTitle = "Trip", fillId = 50)

        val view = build(
            items = listOf(item("a", at(12, 0))),
            placements = listOf(tile(1, DeskTileKind.Today, DeskTileSize.Large)),
            now = at(10, 0),
            completed = listOf(early, recent),
        )

        val today = view.today()
        assertEquals(listOf("recent", "early"), today.doneToday.map { it.item.text })
        assertEquals(today.doneToday.first(), today.recentlyDone, "the 1-hour row is the ladder's first done row, not a second copy")
        assertEquals(2, today.done, "the ladder and the counter read the same stream")
    }

    @Test
    fun todayDoneToday_cappedAtTheContractCap() {
        val completed = (0 until DESK_DONE_TODAY_CAP + 3).map {
            DeskTask(item("d$it", null).withChecked(true, at(8, it)), checklistId = 1, listTitle = INBOX, fillId = INBOX_FILL_ID)
        }

        val view = build(placements = listOf(tile(1, DeskTileKind.Today, DeskTileSize.Large)), now = at(10, 0), completed = completed)

        assertEquals(DESK_DONE_TODAY_CAP, view.today().doneToday.size)
        assertEquals("d${DESK_DONE_TODAY_CAP + 2}", view.today().doneToday.first().item.text)
    }

    @Test
    fun todayTomorrowNext_isTomorrowsFirstPending_withoutAReminderTile() {
        val view = build(
            items = listOf(item("a", at(12, 0)), item("t late", tomorrowAt(11, 0)), item("t early", tomorrowAt(9, 0))),
            placements = listOf(tile(1, DeskTileKind.Today, DeskTileSize.Large)),
            now = at(10, 0),
        )

        assertEquals("t early", view.today().tomorrowNext?.item?.text)
    }

    /** The row is a hint for free room: the Next-reminder tile shows tomorrow's first item, so it takes the next one. */
    @Test
    fun todayTomorrowNext_skipsTheItemTheReminderTileShows() {
        val view = build(
            items = listOf(item("a", at(12, 0) - DAY), item("t1", tomorrowAt(9, 0)), item("t2", tomorrowAt(11, 0))),
            placements = listOf(tile(1, DeskTileKind.Today, DeskTileSize.Large), tile(2, DeskTileKind.NextReminder, DeskTileSize.Square)),
            now = at(10, 0),
        )

        assertEquals("t1", view.reminder()?.task?.item?.text)
        assertEquals("t2", view.today().tomorrowNext?.item?.text)
    }

    @Test
    fun todayTomorrowNext_onlyItemShownByReminder_isNull() {
        val view = build(
            items = listOf(item("a", at(12, 0) - DAY), item("t1", tomorrowAt(9, 0))),
            placements = listOf(tile(1, DeskTileKind.Today, DeskTileSize.Large), tile(2, DeskTileKind.NextReminder, DeskTileSize.Square)),
            now = at(10, 0),
        )

        assertEquals("t1", view.reminder()?.task?.item?.text)
        assertNull(view.today().tomorrowNext, "t1 is on the reminder tile, the row is a hint for free room")
    }

    /** Evening rule (§1.4): the hero IS tomorrow, its items are the rows — no extra Tomorrow row. */
    @Test
    fun todayTomorrowNext_isNull_onATomorrowHero() {
        val view = build(
            items = listOf(item("t1", tomorrowAt(9, 0)), item("t2", tomorrowAt(11, 0))),
            placements = listOf(tile(1, DeskTileKind.Today, DeskTileSize.Large)),
            now = at(21, 0),
        )

        assertEquals(DeskHeroDay.Tomorrow, view.today().heroDay)
        assertNull(view.today().tomorrowNext)
    }

    @Test
    fun weekDots_carryTheirListIds_inDueOrder_cappedAtThree() {
        val trip = list(5, "Trip", listOf(item("trip 8", tomorrowAt(8, 0)), item("trip 12", tomorrowAt(12, 0))))
        val inboxList = inbox(listOf(item("in 9", tomorrowAt(9, 0)), item("in 13", tomorrowAt(13, 0)), item("in today", at(15, 0))))

        val data = weekAheadTile(pendingTasks(listOf(inboxList, trip), INBOX), at(10, 0), ZONE)

        assertEquals(listOf(1L), data.days[0].dotListIds)
        assertEquals(listOf(5L, 1L, 5L), data.days[1].dotListIds, "8:00 Trip, 9:00 Inbox, 12:00 Trip; 13:00 is past the cap")
        data.days.forEach { assertEquals(it.dots, it.dotListIds.size) }
        assertEquals(emptyList(), data.days[2].dotListIds)
    }

    /**
     * Gate Sp1: a project with NO default fill yet (freshly synced) counts every template leaf as open —
     * the Projects screen's `toProjectRow` rule — not 0, so it ranks by those open items (most open first).
     */
    @Test
    fun projects_withoutDefaultFill_countTemplateLeavesAsOpen_andRankByThem() {
        val folder = ChecklistItem(text = "Docs", type = ChecklistNodeType.FOLDER)
        val tripTemplate = listOf(folder) + (1..5).map { ChecklistItem(text = "leaf $it") }
        val trip = DeskListData(Checklist(id = 5, name = "Trip", items = tripTemplate, updatedAt = 1), defaultFill = null)
        val home = list(6, "Home", listOf(item("h1", null), item("h2", null), item("h3", null)), updatedAt = 9)

        val view = build(lists = listOf(inbox(emptyList()), home, trip), placements = listOf(tile(4, DeskTileKind.Projects, DeskTileSize.Large)), now = at(10, 0))

        val top = assertIs<DeskTileData.Projects>(assertIs<DeskTileContent.Ready>(view.tiles[4]).data).top
        assertEquals(listOf("Trip", "Home"), top.map { it.name }, "5 open beats 3 open, though Home was touched later")
        val tripSummary = top.first()
        assertEquals(5, tripSummary.openCount, "no fill = nothing ticked; the folder row is not a task")
        assertEquals(5, tripSummary.total)
        assertEquals(0, tripSummary.done)
    }

    @Test
    fun projects_carryDoneAndTotal_byTheProjectsScreenRule() {
        val folder = ChecklistItem(text = "Folder", type = ChecklistNodeType.FOLDER)
        val tripChecklist = Checklist(id = 5, name = "Trip", items = listOf(folder))
        val trip = DeskListData(
            tripChecklist,
            ChecklistFill(
                id = 50, checklistId = 5, name = "default", isDefault = true,
                items = listOf(
                    ChecklistFillItem(text = "Folder", checked = false, templateItemId = folder.id),
                    item("a", null).withChecked(true, at(9, 0)),
                    item("b", null).withChecked(true, at(9, 5)),
                    item("c", null),
                ),
            ),
        )

        val view = build(lists = listOf(inbox(emptyList()), trip), placements = listOf(tile(4, DeskTileKind.Projects, DeskTileSize.Large)), now = at(10, 0))

        val top = assertIs<DeskTileData.Projects>(assertIs<DeskTileContent.Ready>(view.tiles[4]).data).top.single()
        assertEquals(3, top.total, "the folder mirror row is not a task")
        assertEquals(2, top.done)
        assertEquals(1, top.openCount)
    }

    /**
     * QA 2026-12-10 frame 60: two empty projects were listed first and the one with 5 open items hid
     * behind "2 more projects". Most open first, then the most recently touched, empty ones last.
     */
    @Test
    fun projects_mostOpenFirst_thenMostRecent_emptyLast() {
        val open = { n: Int -> (0 until n).map { item("o$it", null) } }
        val view = build(
            lists = listOf(
                inbox(emptyList()),
                list(2, "Empty old", emptyList(), updatedAt = 1),
                list(3, "Empty new", emptyList(), updatedAt = 9),
                list(4, "Five", open(5), updatedAt = 1),
                list(5, "Two old", open(2), updatedAt = 1),
                list(6, "Two new", open(2), updatedAt = 5),
            ),
            placements = listOf(tile(4, DeskTileKind.Projects, DeskTileSize.Small)),
            now = at(10, 0),
        )

        val data = assertIs<DeskTileData.Projects>(assertIs<DeskTileContent.Ready>(view.tiles[4]).data)
        assertEquals(listOf("Five", "Two new", "Two old", "Empty new", "Empty old"), data.top.map { it.name })
    }

    @Test
    fun todayRows_carryTheirFillId_soATickReachesTheRightFill() {
        val view = build(items = listOf(item("a", at(12, 0))), placements = listOf(tile(1, DeskTileKind.Today, DeskTileSize.Large)), now = at(10, 0))

        assertEquals(INBOX_FILL_ID, view.today().rows.single().task.fillId)
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    private fun build(
        items: List<ChecklistFillItem> = emptyList(),
        lists: List<DeskListData> = listOf(inbox(items)),
        placements: List<DeskPlacement>,
        now: Long,
        pullSettled: Boolean = false,
        briefEnabled: Boolean = true,
        completed: List<DeskTask> = emptyList(),
        firstTickDone: Boolean = true,
        editing: Boolean = false,
        density: DeskDensity = DeskDensity.Regular,
    ) = buildDeskView(
        DeskViewInput(
            placements = placements,
            briefEnabled = briefEnabled,
            pullSettled = pullSettled,
            density = density,
            lists = lists,
            completed = completed,
            boundFills = emptyMap(),
            templates = emptyMap(),
            nowMillis = now,
            timeZone = ZONE,
            firstTickDone = firstTickDone,
            inboxTitle = INBOX,
            editing = editing,
        ),
    )

    private fun DeskPackResult.renderSizes() = tiles.associate { it.placement.id to it.renderSize }

    private fun DeskPackResult.cellsOf(id: Long) = tiles.first { it.placement.id == id }.cells

    private fun DeskView.today(): DeskTileData.Today =
        tiles.values.firstNotNullOf { (it as? DeskTileContent.Ready)?.data as? DeskTileData.Today }

    private fun DeskView.reminder(): DeskReminder? =
        tiles.values.firstNotNullOf { (it as? DeskTileContent.Ready)?.data as? DeskTileData.NextReminder }.reminder

    private fun item(text: String, dueAt: Long?): ChecklistFillItem {
        val base = ChecklistFillItem(text = text, checked = false)
        return if (dueAt != null) base.withReminderAt(dueAt) else base
    }

    private fun task(text: String, dueAt: Long?) = DeskTask(item(text, dueAt), checklistId = 1L, listTitle = "L", fillId = 1L)

    private fun inbox(items: List<ChecklistFillItem>) = DeskListData(
        Checklist(id = 1, name = "Inbox (stored)", items = emptyList(), isInbox = true),
        ChecklistFill(id = INBOX_FILL_ID, checklistId = 1, name = "default", isDefault = true, items = items),
    )

    private fun list(id: Long, name: String, items: List<ChecklistFillItem>, updatedAt: Long = 1) = DeskListData(
        Checklist(id = id, name = name, items = emptyList(), updatedAt = updatedAt),
        ChecklistFill(id = id * 10, checklistId = id, name = "default", isDefault = true, items = items, updatedAt = updatedAt),
    )

    private fun tile(
        id: Long,
        kind: DeskTileKind,
        size: DeskTileSize,
        order: Int = 0,
        brief: Int? = null,
        binding: DeskTileBinding = DeskTileBinding.None,
    ) = DeskPlacement(id = id, kind = kind, size = size, order = brief ?: order, binding = binding, briefSlot = brief)

    private companion object {
        val ZONE = TimeZone.of("UTC")
        const val DAY = 24L * 60L * 60L * 1000L
        const val INBOX = "Inbox"
        const val INBOX_FILL_ID = 100L

        fun at(hour: Int, minute: Int): Long =
            LocalDateTime(2026, 8, 13, hour, minute).toInstant(ZONE).toEpochMilliseconds()

        fun tomorrowAt(hour: Int, minute: Int): Long =
            LocalDateTime(2026, 8, 14, hour, minute).toInstant(ZONE).toEpochMilliseconds()
    }
}

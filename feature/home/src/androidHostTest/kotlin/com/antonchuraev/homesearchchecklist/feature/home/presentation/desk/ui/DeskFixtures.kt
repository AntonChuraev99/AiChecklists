package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskCellRect
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDayMark
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskEditEntry
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskEditMode
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHeadline
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHeroDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHole
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskOpKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskMarkState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPackResult
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPackedTile
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPlacement
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskProjectSummary
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskReminder
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskSnackbar
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTagOutcome
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileBinding
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileTag
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTodayRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskWeekAgendaRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskWeekDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.briefTodayFitsWide
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.withStoredPlacement
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.plus
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

/**
 * Fake desk states for the screenshot matrix — the persona data of DESIGN_SPEC (Priya, Thu Nov 27,
 * 10:05; Maya, new user) plus the §12 edge data. All times are UTC; the test renders with UTC.
 */
internal object DeskFixtures {

    val Tz: TimeZone = TimeZone.UTC
    private val Day = LocalDate(2025, 11, 27) // a Thursday, as in the frames
    val TodayEpochDay: Long = Day.toEpochDays().toLong()

    fun at(day: Int, hour: Int, minute: Int = 0): Long =
        LocalDateTime(2025, 11, day, hour, minute).toInstant(Tz).toEpochMilliseconds()

    val NowMorning = at(27, 10, 5)
    val NowEvening = at(27, 20, 12)

    private fun item(text: String, dueAt: Long? = null, priority: Int = 0, note: String? = null, checked: Boolean = false) =
        ChecklistFillItem(text = text, checked = checked, note = note, priority = priority)
            .let { if (dueAt != null) it.withReminderAt(dueAt) else it }

    private fun task(text: String, list: String, dueAt: Long? = null, priority: Int = 0, note: String? = null) =
        DeskTask(item(text, dueAt, priority, note), checklistId = list.hashCode().toLong(), listTitle = list)

    // ─── Packing (test-only first-fit, the §1.3 rules) ───────────────────────

    fun pack(placements: List<DeskPlacement>, density: DeskDensity): DeskPackResult {
        val rendered = placements.map { p ->
            p to if (density != DeskDensity.Regular && p.size == DeskTileSize.Small) DeskTileSize.Wide else p.size
        }.toMutableList()
        if (density != DeskDensity.Regular) {
            val squares = rendered.withIndex().filter { it.value.second == DeskTileSize.Square }
            if (squares.size % 2 == 1) {
                val last = squares.last()
                rendered[last.index] = last.value.first to DeskTileSize.Large
            }
        }
        val grid = mutableListOf<BooleanArray>()
        fun free(c: Int, r: Int, w: Int, h: Int): Boolean {
            for (rr in r until r + h) for (cc in c until c + w) {
                if (rr < grid.size && grid[rr][cc]) return false
            }
            return true
        }
        val tiles = rendered.map { (p, size) ->
            var row = 0
            var col: Int
            while (true) {
                col = (0..4 - size.cols).firstOrNull { free(it, row, size.cols, size.rows) } ?: -1
                if (col >= 0) break
                row++
            }
            while (grid.size < row + size.rows) grid.add(BooleanArray(4))
            for (rr in row until row + size.rows) for (cc in col until col + size.cols) grid[rr][cc] = true
            DeskPackedTile(p, size, DeskCellRect(col, row, size.cols, size.rows))
        }
        val holes = buildList {
            grid.forEachIndexed { r, cells ->
                if (r < grid.size - 1) {
                    if (!cells[0] && !cells[1]) add(DeskHole(DeskCellRect(0, r, 2, 1)))
                    if (!cells[2] && !cells[3]) add(DeskHole(DeskCellRect(2, r, 2, 1)))
                }
            }
        }
        return DeskPackResult(tiles, holes, grid.size)
    }

    // ─── Priya — desk-active ────────────────────────────────────────────────

    val TodayId = 1L
    val ReminderId = 2L
    val GroceriesId = 3L
    val ProjectsId = 4L
    val CaptureId = 5L
    val WeekId = 6L

    val activePlacements = listOf(
        DeskPlacement(TodayId, DeskTileKind.Today, DeskTileSize.Large, 0, briefSlot = 0),
        DeskPlacement(ReminderId, DeskTileKind.NextReminder, DeskTileSize.Square, 1, briefSlot = 1),
        DeskPlacement(GroceriesId, DeskTileKind.Progress, DeskTileSize.Small, 2, DeskTileBinding.Checklist(30L, 31L), briefSlot = 2),
        DeskPlacement(ProjectsId, DeskTileKind.Projects, DeskTileSize.Small, 3),
        DeskPlacement(CaptureId, DeskTileKind.QuickCapture, DeskTileSize.Wide, 4),
        DeskPlacement(WeekId, DeskTileKind.WeekAhead, DeskTileSize.Wide, 5),
    )

    private val todayCandidates = listOf(
        DeskTodayRow(task("Submit lab report", "Biology", at(27, 14), priority = 1), overdue = false),
        DeskTodayRow(task("Pick up dry cleaning", "Errands", at(27, 18)), overdue = false),
        DeskTodayRow(task("Read chapter 4", "Biology", at(27, 20)), overdue = false),
    )

    val todayActive = DeskTileData.Today(
        heroDay = DeskHeroDay.Today,
        done = 3,
        total = 7,
        rows = todayCandidates.take(2),
        overflowCount = 1,
        recentlyDone = null,
        showFirstRunHint = false,
        // The day's fourth task is on the reminder tile.
        candidateRows = todayCandidates,
        dayMarks = marks(done = listOf(7 to 40, 8 to 30, 9 to 20), open = listOf(10 to 30, 14 to 0, 18 to 0, 20 to 0)),
        leftCount = 4,
    )

    /** [todayActive] with one row more than a Large holds at 1x: the panel's foot says "1 more". */
    val todayFull = todayActive.copy(
        total = 8,
        overflowCount = 2,
        candidateRows = todayCandidates + DeskTodayRow(task("Water the plants", "Home", at(27, 21)), overdue = false),
        leftCount = 5,
    )

    /** The day arc's dots, as the ViewModel derives them from the same day's tasks. */
    private fun marks(done: List<Pair<Int, Int>> = emptyList(), open: List<Pair<Int, Int>> = emptyList(), late: List<Pair<Int, Int>> = emptyList(), day: Int = 27) =
        done.map { DeskDayMark(at(day, it.first, it.second), DeskMarkState.Done) } +
            late.map { DeskDayMark(at(day, it.first, it.second), DeskMarkState.Overdue) } +
            open.map { DeskDayMark(at(day, it.first, it.second), DeskMarkState.Open) }

    val dentist = DeskReminder(
        task = task("Call the dentist", "Health", at(27, 10, 30), note = "Ask about the crown"),
        dueAtMillis = at(27, 10, 30),
        repeatRule = ReminderRepeatRule(RepeatType.MONTHLY),
        dueToday = true,
        missed = false,
    )

    val weekDays = (0..6).map { i -> DeskWeekDay(TodayEpochDay + i, isToday = i == 0, dots = listOf(3, 2, 1, 0, 2, 1, 0)[i]) }

    private class WeekSpec(val offset: Int, val hour: Int, val minute: Int, val text: String, val list: String)

    /** The week's dated items, in due order; per day 3 · 2 · 1 · 0 · 2 · 1 · 0 — the dots of [weekDays]. */
    private val weekPool = listOf(
        WeekSpec(0, 15, 0, "Send the invoice", "Work"),
        WeekSpec(0, 18, 0, "Pick up dry cleaning", "Errands"),
        WeekSpec(0, 20, 30, "Read chapter 4", "Biology"),
        WeekSpec(1, 7, 0, "Gym · Push", "Gym"),
        WeekSpec(1, 17, 30, "Dentist check-up", "Health"),
        WeekSpec(2, 9, 0, "Pay the electricity bill before the due date", "Home"),
        WeekSpec(4, 12, 0, "Call mom about the party", "Family"),
        WeekSpec(4, 19, 0, "Book the train tickets", "Travel"),
        WeekSpec(5, 8, 0, "Water the plants", "Home"),
    )

    /**
     * Week ahead as `weekAheadTile` derives it from the [weekPool] items at [indices]: dots per day from
     * the same items, at most 6 agenda rows (WEEK_AGENDA_CAP), the rest counted in the overflow.
     */
    fun weekAhead(indices: List<Int>): DeskTileData.WeekAhead {
        val specs = indices.sorted().map { weekPool[it] }
        val rows = specs.map { s ->
            val due = LocalDateTime(Day.plus(s.offset, DateTimeUnit.DAY), LocalTime(s.hour, s.minute)).toInstant(Tz).toEpochMilliseconds()
            DeskWeekAgendaRow(task(s.text, s.list, due).copy(fillId = 500L), TodayEpochDay + s.offset, due)
        }
        // Each dot's list, as weekAheadTile derives it (the same items, due order, at most 3 a day).
        val days = (0..6).map { i ->
            val all = rows.filter { it.epochDay == TodayEpochDay + i }.map { it.task.checklistId }
            val listIds = all.take(3)
            DeskWeekDay(TodayEpochDay + i, isToday = i == 0, dots = listIds.size, dotListIds = listIds, count = all.size)
        }
        val agenda = rows.take(6)
        return DeskTileData.WeekAhead(days, agenda, agendaOverflowCount = rows.size - agenda.size)
    }

    /** [weekAhead] with 0, 2 (two different days) or 8 items — the Task A fixtures. */
    fun weekAheadOf(count: Int): DeskTileData.WeekAhead = when (count) {
        0 -> weekAhead(emptyList())
        2 -> weekAhead(listOf(3, 6))
        else -> weekAhead((0 until count).toList())
    }

    /** An exam preset's own words: what its card shows on its tiles. */
    val examSamples: Map<DeskTileKind, DeskTileData> = mapOf(
        DeskTileKind.Checklist to DeskTileData.Checklist(6L, "Biology exam", null, 4, 9, listOf("Past papers", "Flashcards", "Cell diagrams").map { item(it) }, isExample = false, fillId = 1L),
        DeskTileKind.Progress to DeskTileData.Progress(10L, "Chapters", null, 7, 12, item("Genetics"), fillId = 1L),
        DeskTileKind.WeekAhead to weekAhead(listOf(2, 4, 6, 7)),
    )

    fun activeTiles(): Map<Long, DeskTileContent> = mapOf(
        TodayId to DeskTileContent.Ready(todayActive),
        ReminderId to DeskTileContent.Ready(DeskTileData.NextReminder(dentist)),
        GroceriesId to DeskTileContent.Ready(DeskTileData.Progress(30L, "Groceries", "Shopping Saturday", 6, 9)),
        ProjectsId to DeskTileContent.Ready(
            DeskTileData.Projects(
                3,
                listOf(DeskProjectSummary(40L, "Apartment move", 7, total = 12), DeskProjectSummary(41L, "Garden", 2, total = 8), DeskProjectSummary(42L, "Wedding", 11, total = 14)),
            ),
        ),
        CaptureId to DeskTileContent.Ready(DeskTileData.QuickCapture),
        // All nine pool items: the dots of [weekDays], six agenda rows + 3 beyond the cap.
        WeekId to DeskTileContent.Ready(weekAhead(weekPool.indices.toList())),
    )

    fun active(density: DeskDensity = DeskDensity.Regular) = DeskScreenState.Content(
        todayEpochDay = TodayEpochDay,
        headline = DeskHeadline.ItemsLeft(4),
        pack = pack(activePlacements, density),
        tiles = activeTiles(),
        isEmpty = false,
        briefEnabled = true,
        exportSupported = true,
    )

    // ─── Maya — desk-new ────────────────────────────────────────────────────

    val OwnItem = task("Return library books", "Inbox", at(28, 9))
    private const val GroceriesExampleId = 11L
    private const val ExamExampleId = 12L

    fun newUser(density: DeskDensity = DeskDensity.Regular) = DeskScreenState.Content(
        todayEpochDay = TodayEpochDay,
        headline = DeskHeadline.Tomorrow(1),
        pack = pack(
            listOf(
                DeskPlacement(TodayId, DeskTileKind.Today, DeskTileSize.Large, 0, briefSlot = 0),
                DeskPlacement(GroceriesExampleId, DeskTileKind.Checklist, DeskTileSize.Square, 1, DeskTileBinding.Example("groceries")),
                DeskPlacement(ExamExampleId, DeskTileKind.Checklist, DeskTileSize.Square, 2, DeskTileBinding.Example("exam_prep")),
                DeskPlacement(CaptureId, DeskTileKind.QuickCapture, DeskTileSize.Wide, 3),
            ),
            density,
        ),
        tiles = mapOf(
            TodayId to DeskTileContent.Ready(
                DeskTileData.Today(DeskHeroDay.Tomorrow, 0, 0, listOf(DeskTodayRow(OwnItem, false)), 0, null, showFirstRunHint = true, dayMarks = marks(open = listOf(9 to 0), day = 28), leftCount = 1),
            ),
            GroceriesExampleId to DeskTileContent.Ready(
                DeskTileData.Checklist(null, "Groceries", null, 0, 8, listOf("Oat milk", "Eggs", "Bread").map { item(it) }, isExample = true),
            ),
            ExamExampleId to DeskTileContent.Ready(
                DeskTileData.Checklist(null, "Exam prep", null, 0, 6, listOf("Past papers", "Flashcards", "Study plan").map { item(it) }, isExample = true),
            ),
            CaptureId to DeskTileContent.Ready(DeskTileData.QuickCapture),
        ),
        isEmpty = false,
        briefEnabled = true,
        snackbar = DeskSnackbar(opId = 1, kind = DeskOpKind.ItemAdded, subject = "reminder tomorrow 09:00"),
    )

    // ─── States ─────────────────────────────────────────────────────────────

    /** Partial content: tile-level Loading / Error / SourceGone next to ready tiles (§8 "C partial"). */
    fun partial(): DeskScreenState.Content {
        val base = active()
        return base.copy(
            pack = pack(
                activePlacements + DeskPlacement(20L, DeskTileKind.Checklist, DeskTileSize.Square, 6, DeskTileBinding.Checklist(99L)),
                DeskDensity.Regular,
            ),
            tiles = base.tiles + mapOf(
                ReminderId to DeskTileContent.Error,
                GroceriesId to DeskTileContent.Loading,
                20L to DeskTileContent.SourceGone("Apartment move — paperwork"),
            ) - ProjectsId,
        )
    }

    fun empty() = DeskScreenState.Content(
        todayEpochDay = TodayEpochDay,
        headline = DeskHeadline.NothingPlanned,
        pack = DeskPackResult(emptyList(), emptyList(), 0),
        tiles = emptyMap(),
        isEmpty = true,
        briefEnabled = false,
    )

    fun allDone() = active().let { s ->
        s.copy(
            headline = DeskHeadline.AllDone,
            tiles = s.tiles + mapOf(
                TodayId to DeskTileContent.Ready(DeskTileData.Today(DeskHeroDay.Today, 7, 7, emptyList(), 0, null, false, dayMarks = marks(done = listOf(7 to 40, 8 to 30, 9 to 20, 11 to 0, 14 to 0, 16 to 30, 18 to 0)))),
                ReminderId to DeskTileContent.Ready(DeskTileData.NextReminder(null)),
                GroceriesId to DeskTileContent.Ready(DeskTileData.Progress(30L, "Groceries", "Shopping Saturday", 9, 9)),
                ProjectsId to DeskTileContent.Ready(DeskTileData.Projects(0, emptyList())),
            ),
        )
    }

    fun nothingPlanned() = active().let { s ->
        s.copy(
            headline = DeskHeadline.NothingPlanned,
            tiles = s.tiles + (TodayId to DeskTileContent.Ready(DeskTileData.Today(DeskHeroDay.Today, 0, 0, emptyList(), 0, null, false))),
        )
    }

    /** Overdue first in `error` (owner decision 3) + the recently-done struck row. */
    fun overdue() = active().let { s ->
        s.copy(
            headline = DeskHeadline.ItemsLeft(4),
            tiles = s.tiles + mapOf(
                TodayId to DeskTileContent.Ready(
                    DeskTileData.Today(
                        DeskHeroDay.Today, 1, 3,
                        listOf(
                            DeskTodayRow(task("Renew passport", "Documents", at(26, 9)), overdue = true),
                            DeskTodayRow(task("Pay rent", "Home", at(24, 9)), overdue = true),
                        ),
                        overflowCount = 2,
                        recentlyDone = null,
                        showFirstRunHint = false,
                        dayMarks = marks(done = listOf(8 to 0), late = listOf(9 to 0, 9 to 30), open = listOf(14 to 0, 18 to 0)),
                        leftCount = 4,
                        overdueCount = 2,
                    ),
                ),
                ReminderId to DeskTileContent.Ready(
                    DeskTileData.NextReminder(
                        DeskReminder(task("Take vitamins", "Health", at(27, 9), note = "With breakfast"), at(27, 9), ReminderRepeatRule(RepeatType.DAILY), dueToday = true, missed = true),
                    ),
                ),
            ),
        )
    }

    /** Evening: today clear, Tomorrow hero, Next reminder not due today → "Change time" (§3.2). */
    fun evening() = active().let { s ->
        s.copy(
            headline = DeskHeadline.Tomorrow(2),
            tiles = s.tiles + mapOf(
                TodayId to DeskTileContent.Ready(
                    DeskTileData.Today(
                        DeskHeroDay.Tomorrow, 7, 7,
                        listOf(DeskTodayRow(task("Gym · Push", "Gym", at(28, 7)), false)),
                        overflowCount = 1,
                        recentlyDone = task("Water the plants", "Home", null),
                        showFirstRunHint = false,
                        dayMarks = marks(open = listOf(7 to 0, 11 to 0), day = 28),
                        leftCount = 2,
                    ),
                ),
                ReminderId to DeskTileContent.Ready(
                    DeskTileData.NextReminder(DeskReminder(task("Call mum", "Inbox", at(28, 12)), at(28, 12), null, dueToday = false, missed = false)),
                ),
            ),
        )
    }

    /** §12 edge data: the longest task and list name, "128 of 130 done" / "126 more today", 3-line reminder, 12 projects. */
    fun edge(density: DeskDensity = DeskDensity.Regular) = active(density).let { s ->
        s.copy(
            headline = DeskHeadline.ItemsLeft(128),
            tiles = s.tiles + mapOf(
                TodayId to DeskTileContent.Ready(
                    DeskTileData.Today(
                        DeskHeroDay.Today, 128, 130,
                        listOf(
                            DeskTodayRow(task("Pick up dry cleaning before the store closes at six", "Apartment move — paperwork", at(27, 17, 45), priority = 1), false),
                            DeskTodayRow(task("Submit lab report", "Biology", at(27, 14)), false),
                        ),
                        overflowCount = 126,
                        recentlyDone = null,
                        showFirstRunHint = false,
                    ),
                ),
                ReminderId to DeskTileContent.Ready(
                    DeskTileData.NextReminder(
                        dentist.copy(
                            task = task(
                                "Call the dentist about the crown and ask whether the insurance covers the second visit too",
                                "Health",
                                at(27, 10, 30),
                                note = "Bring the referral letter from the clinic and the old X-rays",
                            ),
                        ),
                    ),
                ),
                ProjectsId to DeskTileContent.Ready(
                    DeskTileData.Projects(12, listOf(DeskProjectSummary(40L, "Apartment move — paperwork", 128))),
                ),
                GroceriesId to DeskTileContent.Ready(DeskTileData.Progress(30L, "Apartment move — paperwork", "Shopping Saturday after the market", 126, 130)),
            ),
        )
    }

    fun editing(selected: Long?, voice: Boolean) = active().copy(
        pack = pack(activePlacements.filter { it.briefSlot == null }, DeskDensity.Regular).let { userPack ->
            // Brief tiles stay in the pack (the locked row lists them); user tiles are packed without them.
            DeskPackResult(
                tiles = pack(activePlacements, DeskDensity.Regular).tiles.filter { it.placement.briefSlot != null } + userPack.tiles,
                holes = userPack.holes,
                rowCount = userPack.rowCount,
            )
        },
        editMode = DeskEditMode(DeskEditEntry.Overflow, selectedTileId = selected),
        voiceEditAvailable = voice,
    )

    /** Voice / resize feedback: two tags drawn as overlay children of the grid (they overhang the tiles). */
    fun tagged() = active().copy(
        tileTags = listOf(DeskTileTag(ProjectsId, 1, DeskTagOutcome.New), DeskTileTag(WeekId, 3, DeskTagOutcome.Smaller)),
    )

    fun materializing() = newUser().let { s ->
        val data = (s.tiles.getValue(GroceriesExampleId) as DeskTileContent.Ready).data as DeskTileData.Checklist
        s.copy(tiles = s.tiles + (GroceriesExampleId to DeskTileContent.Ready(data.copy(materializing = true))), snackbar = null)
    }

    /** Every kind at its other legal sizes (§3) — the tile × size catalog. */
    fun catalog(density: DeskDensity = DeskDensity.Regular): DeskScreenState.Content {
        val base = activeTiles()
        val defs = listOf(
            // Wide holds one row (todayRowCapacity Wide = 1): the rest is overflow.
            Triple(101L, DeskTileKind.Today, DeskTileSize.Wide) to DeskTileContent.Ready(
                todayActive.copy(rows = todayActive.rows.take(1), overflowCount = 3),
            ),
            Triple(102L, DeskTileKind.Today, DeskTileSize.Square) to base.getValue(TodayId),
            Triple(103L, DeskTileKind.NextReminder, DeskTileSize.Small) to base.getValue(ReminderId),
            Triple(104L, DeskTileKind.Progress, DeskTileSize.Square) to base.getValue(GroceriesId),
            Triple(105L, DeskTileKind.NextReminder, DeskTileSize.Wide) to base.getValue(ReminderId),
            Triple(106L, DeskTileKind.Checklist, DeskTileSize.Large) to DeskTileContent.Ready(
                DeskTileData.Checklist(50L, "Packing list", "Weekend trip", 2, 9, listOf("Passport", "Charger", "Sunscreen", "Swimsuit").map { item(it) }, isExample = false),
            ),
            Triple(107L, DeskTileKind.Projects, DeskTileSize.Square) to base.getValue(ProjectsId),
            Triple(108L, DeskTileKind.QuickCapture, DeskTileSize.Square) to base.getValue(CaptureId),
            Triple(109L, DeskTileKind.WeekAhead, DeskTileSize.Large) to base.getValue(WeekId),
            Triple(110L, DeskTileKind.Projects, DeskTileSize.Large) to base.getValue(ProjectsId),
            Triple(111L, DeskTileKind.Checklist, DeskTileSize.Square) to DeskTileContent.Ready(
                DeskTileData.Checklist(51L, "Groceries", "Shopping Saturday", 9, 9, emptyList(), isExample = false),
            ),
            Triple(112L, DeskTileKind.NextReminder, DeskTileSize.Square) to DeskTileContent.Ready(DeskTileData.NextReminder(null)),
            // The complete ring still carries its number (R4 "every ring carries a number").
            Triple(113L, DeskTileKind.Progress, DeskTileSize.Square) to DeskTileContent.Ready(
                DeskTileData.Progress(30L, "Groceries", "Shopping Saturday", 9, 9),
            ),
        )
        return active(density).copy(
            headline = DeskHeadline.ItemsLeft(4),
            pack = pack(defs.mapIndexed { i, (d, _) -> DeskPlacement(d.first, d.second, d.third, i) }, density),
            tiles = defs.associate { (d, c) -> d.first to c },
        )
    }

    // ─── Live emulator data (step 4 milestone A device check) ──────────────────

    private const val LiveProgressId = 60L
    const val LiveGroceryId = 61L
    private val liveProjectNames = listOf(
        "Daily Routine" to 6, "Project Tasks" to 4, "Apartment move" to 7, "Garden" to 2, "Wedding" to 11, "Exam prep" to 5,
    )
    private val groceryItems = listOf("Milk", "Eggs", "Whole wheat bread", "Bananas", "Chicken breast", "Spinach")

    private fun livePlacements(withGrocery: Boolean) = buildList {
        add(DeskPlacement(TodayId, DeskTileKind.Today, DeskTileSize.Large, 0, briefSlot = 0))
        add(DeskPlacement(ReminderId, DeskTileKind.NextReminder, DeskTileSize.Square, 1, briefSlot = 1))
        add(DeskPlacement(LiveProgressId, DeskTileKind.Progress, DeskTileSize.Small, 2, DeskTileBinding.Checklist(70L), briefSlot = 2))
        add(DeskPlacement(CaptureId, DeskTileKind.QuickCapture, DeskTileSize.Wide, 3))
        add(DeskPlacement(ProjectsId, DeskTileKind.Projects, DeskTileSize.Large, 4))
        add(DeskPlacement(WeekId, DeskTileKind.WeekAhead, DeskTileSize.Wide, 5))
        if (withGrocery) add(DeskPlacement(LiveGroceryId, DeskTileKind.Checklist, DeskTileSize.Large, 6, DeskTileBinding.Checklist(80L)))
    }

    /**
     * What the emulator showed: the Today hero whose only item is owned by the reminder ("1 more today"
     * + first-run hint), Projects Large over 13 projects, Week Wide, and Checklist Large with 6 rows.
     */
    fun live(density: DeskDensity = DeskDensity.Regular, withGrocery: Boolean = true, freeDay: Boolean = false): DeskScreenState.Content {
        val deskA = task("desk a", "Inbox", at(27, 16, 30))
        val today = if (freeDay) {
            DeskTileData.Today(DeskHeroDay.Today, 0, 0, emptyList(), 0, null, showFirstRunHint = false)
        } else {
            // Three items due today besides the reminder's own (which is never a Today row): the fixed
            // capacity is 2 rows + "1 more today"; candidateRows lets a tile that has room show all three.
            val candidates = listOf(
                DeskTodayRow(task("Buy flowers", "Errands", at(27, 12)), overdue = false),
                DeskTodayRow(task("Send the invoice", "Work", at(27, 15)), overdue = false),
                DeskTodayRow(task("Water the plants", "Home"), overdue = false),
            )
            DeskTileData.Today(
                DeskHeroDay.Today, 0, 4, candidates.take(2), overflowCount = 1, recentlyDone = null,
                showFirstRunHint = false, candidateRows = candidates,
            )
        }
        val tiles = buildMap {
            put(TodayId, DeskTileContent.Ready(today))
            put(ReminderId, DeskTileContent.Ready(DeskTileData.NextReminder(DeskReminder(deskA, at(27, 16, 30), null, dueToday = true, missed = false))))
            put(LiveProgressId, DeskTileContent.Ready(DeskTileData.Progress(70L, "Your first checklist", null, 1, 3)))
            put(CaptureId, DeskTileContent.Ready(DeskTileData.QuickCapture))
            put(
                ProjectsId,
                DeskTileContent.Ready(
                    DeskTileData.Projects(13, liveProjectNames.mapIndexed { i, (name, open) -> DeskProjectSummary(90L + i, name, open) }),
                ),
            )
            put(WeekId, DeskTileContent.Ready(DeskTileData.WeekAhead(weekDays.mapIndexed { i, d -> d.copy(dots = if (i == 0) 1 else 0) })))
            if (withGrocery) {
                put(
                    LiveGroceryId,
                    DeskTileContent.Ready(
                        DeskTileData.Checklist(80L, "Grocery List", null, 0, 6, groceryItems.map { item(it) }, isExample = false, fillId = 81L),
                    ),
                )
            }
        }
        return DeskScreenState.Content(
            todayEpochDay = TodayEpochDay,
            headline = DeskHeadline.ItemsLeft(1),
            pack = pack(livePlacements(withGrocery), density),
            tiles = tiles,
            isEmpty = false,
            briefEnabled = true,
        )
    }

    const val LiveSecondChecklistId = 62L

    /** [live] with a second Checklist tile — two tiles of one kind must stay distinguishable. */
    fun liveTwoChecklists(): DeskScreenState.Content {
        val base = live()
        val second = DeskPlacement(LiveSecondChecklistId, DeskTileKind.Checklist, DeskTileSize.Square, 7, DeskTileBinding.Checklist(82L))
        return base.copy(
            pack = pack(livePlacements(withGrocery = true) + second, DeskDensity.Regular),
            tiles = base.tiles + (
                LiveSecondChecklistId to DeskTileContent.Ready(
                    DeskTileData.Checklist(82L, "Packing", null, 0, 2, listOf("Passport", "Charger").map { item(it) }, isExample = false, fillId = 83L),
                )
            ),
        )
    }

    /** The same desk a moment after "Add widget → Checklist": the new tile and its Undo snackbar. */
    fun liveAdded(density: DeskDensity = DeskDensity.Regular) =
        live(density).copy(snackbar = DeskSnackbar(opId = 9, kind = DeskOpKind.Add, subject = "Grocery List"), revealTileId = LiveGroceryId)

    // ─── The owner's Pixel 9 (375dp, density 460, fontScale 1.3) after the R4 restyle ─────────────

    private const val DeviceProgressId = 70L
    const val DeviceChecklistId = 71L
    const val DeviceEmptyListId = 72L
    const val DeviceOneItemListId = 73L

    private fun devicePlacements(added: Boolean) = buildList {
        add(DeskPlacement(TodayId, DeskTileKind.Today, DeskTileSize.Large, 0, briefSlot = 0))
        add(DeskPlacement(DeviceProgressId, DeskTileKind.Progress, DeskTileSize.Small, 1, DeskTileBinding.Checklist(75L), briefSlot = 1))
        add(DeskPlacement(ReminderId, DeskTileKind.NextReminder, DeskTileSize.Square, 2, briefSlot = 2))
        add(DeskPlacement(CaptureId, DeskTileKind.QuickCapture, DeskTileSize.Wide, 3))
        add(DeskPlacement(ProjectsId, DeskTileKind.Projects, DeskTileSize.Small, 4))
        add(DeskPlacement(WeekId, DeskTileKind.WeekAhead, DeskTileSize.Wide, 5))
        if (added) {
            // "Add widget → Checklist": the "ai" list as a Wide tile, a fresh list with no items, one with 1 item.
            add(DeskPlacement(DeviceChecklistId, DeskTileKind.Checklist, DeskTileSize.Wide, 6, DeskTileBinding.Checklist(75L)))
            add(DeskPlacement(DeviceEmptyListId, DeskTileKind.Checklist, DeskTileSize.Square, 7, DeskTileBinding.Checklist(76L)))
            add(DeskPlacement(DeviceOneItemListId, DeskTileKind.Checklist, DeskTileSize.Square, 8, DeskTileBinding.Checklist(77L)))
        }
    }

    /**
     * What the owner's device showed: Today with one row + "Add for today", the "ai" list (1/3) as the
     * brief's Progress tile, an empty Next reminder Square, Quick capture, Projects over 4 projects, Week.
     * [added] appends the tiles of the "adding new checklists" flow.
     */
    fun device(density: DeskDensity, added: Boolean = false): DeskScreenState.Content {
        val ai = listOf(item("Draft the outline", checked = true), item("Collect the sources"), item("Write the summary"))
        val tiles = buildMap {
            put(
                TodayId,
                DeskTileContent.Ready(
                    DeskTileData.Today(
                        DeskHeroDay.Today, 0, 1, listOf(DeskTodayRow(task("Collect the sources", "ai", at(27, 15)), false)),
                        overflowCount = 0, recentlyDone = null, showFirstRunHint = false,
                        candidateRows = listOf(DeskTodayRow(task("Collect the sources", "ai", at(27, 15)), false)),
                    ),
                ),
            )
            put(DeviceProgressId, DeskTileContent.Ready(DeskTileData.Progress(75L, "ai", null, 1, 3)))
            put(ReminderId, DeskTileContent.Ready(DeskTileData.NextReminder(null)))
            put(CaptureId, DeskTileContent.Ready(DeskTileData.QuickCapture))
            put(
                ProjectsId,
                DeskTileContent.Ready(
                    DeskTileData.Projects(4, listOf("ai" to 2, "Daily Routine" to 6, "Project Tasks" to 4, "Garden" to 2).mapIndexed { i, (n, o) -> DeskProjectSummary(75L + i, n, o) }),
                ),
            )
            put(WeekId, DeskTileContent.Ready(DeskTileData.WeekAhead(weekDays.mapIndexed { i, d -> d.copy(dots = if (i == 0) 1 else 0) })))
            if (added) {
                put(DeviceChecklistId, DeskTileContent.Ready(DeskTileData.Checklist(75L, "ai", null, 1, 3, ai.filterNot { it.checked }, isExample = false, fillId = 85L)))
                put(DeviceEmptyListId, DeskTileContent.Ready(DeskTileData.Checklist(76L, "New checklist", null, 0, 0, emptyList(), isExample = false, fillId = 86L)))
                put(DeviceOneItemListId, DeskTileContent.Ready(DeskTileData.Checklist(77L, "Weekend", null, 0, 1, listOf(item("Book the tickets")), isExample = false, fillId = 87L)))
            }
        }
        // As `buildDeskView` sizes it: the brief's Today with one row renders Wide, stored Large.
        val placements = devicePlacements(added)
        val storedToday = placements.first { it.id == TodayId }
        val todayData = (tiles.getValue(TodayId) as DeskTileContent.Ready).data as DeskTileData.Today
        val fitWide = briefTodayFitsWide(todayData)
        val packed = com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.FirstFitDeskPacker.pack(
            com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPackInput(
                placements.map { if (fitWide && it.id == TodayId) it.copy(size = DeskTileSize.Wide) else it },
                density,
            ),
        )
        return DeskScreenState.Content(
            todayEpochDay = TodayEpochDay,
            headline = DeskHeadline.ItemsLeft(1),
            pack = if (fitWide) packed.withStoredPlacement(storedToday) else packed,
            tiles = tiles,
            isEmpty = false,
            briefEnabled = true,
        )
    }

    /**
     * [device] in Edit Home, packed the way `DeskDerivation.packDesk` did before the fix: the brief on
     * its own, the user's tiles under the brief's rows — and the holes of BOTH packs, so the brief's
     * free cells reach the grid as drop slots. Kept that way on purpose: the UI must not draw a hole
     * that lies in the collapsed brief's rows whatever the producer sends (`DeskDerivationTest` pins
     * the producer side).
     */
    fun deviceEditing(density: DeskDensity): DeskScreenState.Content {
        val base = device(density)
        val packer = com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.FirstFitDeskPacker
        val placements = devicePlacements(added = false)
        val brief = packer.pack(com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPackInput(placements.filter { it.briefSlot != null }, density))
        val users = packer.pack(com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPackInput(placements.filter { it.briefSlot == null }, density))
        val offset = brief.rowCount
        fun DeskCellRect.down() = copy(row = row + offset)
        return base.copy(
            pack = DeskPackResult(
                tiles = brief.tiles + users.tiles.map { it.copy(cells = it.cells.down()) },
                holes = brief.holes + users.holes.map { DeskHole(it.cells.down()) },
                rowCount = offset + users.rowCount,
            ),
            editMode = DeskEditMode(DeskEditEntry.LongPressDrag),
        )
    }

    fun pinOffer() = active().copy(pinOffer = true)

    fun moved() = active().copy(snackbar = DeskSnackbar(opId = 7, kind = DeskOpKind.Remove, subject = "Projects"))
}

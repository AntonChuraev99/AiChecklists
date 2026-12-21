package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskCellRect
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDayMark
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHeroDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskMarkState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPackedTile
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPlacement
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskProjectSummary
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskReminder
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTodayRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskWeekAgendaRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskWeekDay
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * R6 colour tiles on the data of the approved boards (Mon Dec 21, 14:05), to lay beside them: every kind ×
 * size, the state sheet, and the long Russian names. Tiles have their true desk geometry.
 *
 * Not a golden test: forced [RoborazziTaskType.Record] into `build/ux-report/desk-r6/`.
 *
 *   ./gradlew :feature:home:testAndroidHostTest --tests "*DeskColourTilesShotsTest*"
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskColourTilesShotsTest(private val frame: Frame) {

    data class Frame(val board: String, val w: Int, val fontScale: Float, val lang: String = "en", val dark: Boolean = false) {
        override fun toString(): String =
            "%s_%d_fs%d_%s%s".format(board, w, (fontScale * 10).toInt(), lang, if (dark) "_dark" else "")
    }

    private class Entry(val kind: DeskTileKind, val size: DeskTileSize, val content: DeskTileContent) {
        constructor(kind: DeskTileKind, size: DeskTileSize, data: DeskTileData) : this(kind, size, DeskTileContent.Ready(data))
    }

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @Test
    fun capture() {
        val rows = boards(frame.board, frame.lang == "ru")
        val density = DeskDensity.of(frame.fontScale)
        val unit = deskRowUnit(density).value
        val height = lines(rows, density).sumOf { row -> row.maxOf { render(it.size, density).rows }.let { (unit * it + 8f * (it - 1) + 8f).toDouble() } }.toInt() + 24
        RuntimeEnvironment.setQualifiers("w${frame.w}dp-h${height}dp-port-xhdpi")
        RuntimeEnvironment.setFontScale(frame.fontScale)
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag(frame.lang))
        try {
            ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    activity.setContent {
                        AppTheme(darkTheme = frame.dark) {
                            CompositionLocalProvider(LocalReducedMotion provides true) { Board(rows, density) }
                        }
                    }
                }
                composeRule.waitForIdle()
                composeRule.waitForIdle()
                composeRule.onRoot().captureRoboImage(
                    filePath = "build/ux-report/desk-r6/$frame.png",
                    roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
                )
            }
        } finally {
            Locale.setDefault(previous)
        }
    }

    private fun render(size: DeskTileSize, density: DeskDensity) =
        if (density != DeskDensity.Regular && size == DeskTileSize.Small) DeskTileSize.Wide else size

    /** Past Regular a Small is Wide: it takes a line of its own, as on the desk. */
    private fun lines(rows: List<List<Entry>>, density: DeskDensity) =
        rows.flatMap { row -> if (row.sumOf { render(it.size, density).cols } > 4) row.map(::listOf) else listOf(row) }

    @Composable
    private fun Board(rows: List<List<Entry>>, density: DeskDensity) {
        val env = DeskTileEnv(
            nowMillis = at(0, 14, 5),
            timeZone = Tz,
            density = density,
            onIntent = {},
            actions = DeskItemActions.Preview,
            skeletonDelayMillis = 0L,
        )
        val unit = deskRowUnit(density)
        val col = (frame.w.dp - DeskPagePadding * 2 - DeskGutter * 3) / 4
        var id = 900L
        Column(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(horizontal = DeskPagePadding, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(DeskGutter),
        ) {
            lines(rows, density).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(DeskGutter)) {
                    line.forEach { e ->
                        val size = render(e.size, density)
                        DeskTile(
                            packed = DeskPackedTile(DeskPlacement(id = id++, kind = e.kind, size = e.size, order = 0), size, DeskCellRect(0, 0, size.cols, size.rows)),
                            content = e.content,
                            env = env,
                            modifier = Modifier.requiredSize(col * size.cols + DeskGutter * (size.cols - 1), unit * size.rows + DeskGutter * (size.rows - 1)),
                        )
                    }
                }
            }
        }
    }

    // ─── Data ───────────────────────────────────────────────────────────────

    private fun at(day: Int, hour: Int, minute: Int = 0): Long =
        LocalDateTime(LocalDate.fromEpochDays(Today + day), LocalTime(hour, minute)).toInstant(Tz).toEpochMilliseconds()

    private fun item(text: String, dueAt: Long? = null) = ChecklistFillItem(text = text, checked = false).let { if (dueAt != null) it.withReminderAt(dueAt) else it }
    private fun done(text: String) = item(text).withChecked(true, at(0, 9))
    private fun task(text: String, list: String, dueAt: Long? = null) = DeskTask(item(text, dueAt), checklistId = 12L, listTitle = list, fillId = 1L)
    private fun row(text: String, list: String, dueAt: Long?, overdue: Boolean = false) = DeskTodayRow(task(text, list, dueAt), overdue)

    private fun marks(done: List<Pair<Int, Int>>, open: List<Pair<Int, Int>>, late: List<Pair<Int, Int>> = emptyList()) =
        done.map { DeskDayMark(at(0, it.first, it.second), DeskMarkState.Done) } +
            late.map { DeskDayMark(at(0, it.first, it.second), DeskMarkState.Overdue) } +
            open.map { DeskDayMark(at(0, it.first, it.second), DeskMarkState.Open) }

    private fun today(
        rows: List<DeskTodayRow>,
        done: Int,
        total: Int,
        marks: List<DeskDayMark>,
        overdue: Int = 0,
        hero: DeskHeroDay = DeskHeroDay.Today,
    ) = DeskTileData.Today(
        heroDay = hero, done = done, total = total, rows = rows.take(3), overflowCount = (rows.size - 3).coerceAtLeast(0),
        recentlyDone = null, showFirstRunHint = false, overdueCount = overdue, candidateRows = rows, dayMarks = marks, leftCount = rows.size,
    )

    private val doneMarks = listOf(8 to 30, 10 to 0, 12 to 0)
    private val openMarks = listOf(14 to 30, 16 to 40, 18 to 20, 20 to 0)
    private val four = today(
        listOf(
            row("Call the dentist", "Health", at(0, 14, 30)),
            row("Submit lab report", "Biology", at(0, 16, 40)),
            row("Pick up dry cleaning", "Errands", at(0, 18, 20)),
            row("Water the plants", "Home", at(0, 20)),
        ),
        3, 7, marks(doneMarks, openMarks),
    )
    private val planToday = today(emptyList(), 0, 0, emptyList())
    private val allClear = today(emptyList(), 7, 7, marks(doneMarks + openMarks, emptyList()))
    private val overdue = today(
        listOf(row("Pay rent", "Home", at(-1, 9), true), row("Renew passport", "Documents", at(-2, 9), true), row("Submit lab report", "Biology", at(0, 18))),
        1, 2, marks(listOf(8 to 0), listOf(18 to 0), listOf(10 to 30, 13 to 30)), overdue = 2,
    )
    private val tomorrow = today(
        listOf(row("Gym · Push", "Gym", at(1, 7)), row("Book the lab", "Thesis", at(1, 11))),
        7, 7, listOf(DeskDayMark(at(1, 7), DeskMarkState.Open), DeskDayMark(at(1, 11), DeskMarkState.Open)), hero = DeskHeroDay.Tomorrow,
    )

    private fun reminder(text: String, due: Long, missed: Boolean = false) =
        DeskTileData.NextReminder(DeskReminder(task(text, "Health", due), due, null, dueToday = due < at(1, 0), missed = missed))

    private fun list(id: Long, name: String, done: Int, open: List<String>, total: Int = done + open.size, fill: String? = null, late: Int = 0, doneRows: List<String> = emptyList()) =
        DeskTileData.Checklist(
            checklistId = id, title = name, fillName = fill, done = done, total = total,
            uncheckedRows = open.mapIndexed { i, s -> item(s, if (i < late) at(-1, 9) else null) },
            isExample = false, fillId = 5L, overdueCount = late, doneRows = doneRows.map(::done),
        )

    private fun progress(id: Long, name: String, done: Int, total: Int, next: String?) = DeskTileData.Progress(id, name, null, done, total, next?.let { item(it, null) }, fillId = 5L)

    private fun week(counts: List<Int>, beyond: Long? = null): DeskTileData.WeekAhead {
        val agenda = counts.flatMapIndexed { d, n -> List(n) { i -> DeskWeekAgendaRow(task(if (d == 1) "Send the invoice" else "Task ${d + 1}.${i + 1}", "Work", at(d, 15 + i % 6)), Today + d, at(d, 15 + i % 6)) } }
        return DeskTileData.WeekAhead(
            days = counts.mapIndexed { i, n -> DeskWeekDay(Today + i, i == 0, minOf(n, 3), count = n) },
            agenda = agenda.take(6), agendaOverflowCount = (agenda.size - 6).coerceAtLeast(0), nextBeyondWeekEpochDay = beyond,
        )
    }

    private val projects = DeskTileData.Projects(
        3, listOf(DeskProjectSummary(12L, "Garden", 2, total = 8), DeskProjectSummary(13L, "Apartment move", 7, total = 12), DeskProjectSummary(16L, "Wedding", 11, total = 14)),
    )
    private val nineCounts = listOf(4, 2, 1, 0, 1, 1, 0)
    private val packing = listOf("Charger", "Sunscreen", "Passport", "Towel", "Hat", "Book", "Socks")

    private fun boards(name: String, ru: Boolean): List<List<Entry>> {
        val today = DeskTileKind.Today
        val rem = DeskTileKind.NextReminder
        val check = DeskTileKind.Checklist
        val prog = DeskTileKind.Progress
        val week = DeskTileKind.WeekAhead
        val proj = DeskTileKind.Projects
        val cap = DeskTileKind.QuickCapture
        val lg = DeskTileSize.Large
        val sq = DeskTileSize.Square
        val wd = DeskTileSize.Wide
        val sm = DeskTileSize.Small
        return when (name) {
            "today" -> listOf(
                listOf(Entry(today, lg, four)), listOf(Entry(today, wd, four)),
                listOf(Entry(today, sq, four), Entry(today, sq, overdue)), listOf(Entry(today, sq, planToday), Entry(today, sq, allClear)),
            )
            "todayStates" -> listOf(
                listOf(Entry(today, lg, planToday)), listOf(Entry(today, lg, allClear)), listOf(Entry(today, lg, overdue)), listOf(Entry(today, lg, tomorrow)),
                listOf(Entry(today, wd, planToday)), listOf(Entry(today, wd, overdue)), listOf(Entry(today, sq, tomorrow)),
            )
            "tiles" -> listOf(
                listOf(Entry(rem, sq, reminder("Call the dentist", at(0, 14, 30))), Entry(rem, sq, reminder("Return the library books", at(4, 9)))),
                listOf(Entry(rem, sm, reminder("Call the dentist", at(0, 14, 30))), Entry(prog, sm, progress(6L, "Groceries", 6, 9, "Olive oil"))),
                listOf(Entry(check, lg, list(9L, "Weekend trip", 2, packing))),
                listOf(Entry(check, sq, list(6L, "Groceries", 6, listOf("Olive oil", "Eggs", "Bread"))), Entry(check, sq, list(10L, "Packing", 2, packing))),
                listOf(Entry(prog, sq, progress(6L, "Groceries", 6, 9, "Olive oil")), Entry(proj, sq, projects)),
                listOf(Entry(prog, sm, progress(7L, "Apartment check", 126, 130, null)), Entry(proj, sm, projects)),
            )
            "tiles2" -> listOf(
                listOf(Entry(week, lg, week(nineCounts))), listOf(Entry(week, wd, week(nineCounts))),
                listOf(Entry(cap, wd, DeskTileData.QuickCapture)), listOf(Entry(cap, sq, DeskTileData.QuickCapture), Entry(prog, sm, progress(10L, "Party prep", 6, 9, null))),
                listOf(Entry(proj, lg, projects)), listOf(Entry(rem, wd, reminder("Call the dentist", at(0, 14, 30)))),
            )
            "states" -> listOf(
                listOf(Entry(rem, sq, DeskTileData.NextReminder(null)), Entry(rem, sq, reminder("Return the library books", at(1, 9)))),
                listOf(Entry(rem, sq, reminder("Call the dentist", at(0, 13, 40), missed = true)), Entry(check, sq, list(6L, "Groceries", 0, emptyList()))),
                listOf(
                    Entry(check, sq, list(6L, "Groceries", 9, emptyList(), doneRows = listOf("Milk", "Bread", "Eggs", "Tea", "Rice", "Salt"))),
                    Entry(check, sq, list(6L, "Groceries", 6, listOf("Birthday cake", "Eggs", "Bread"), late = 1)),
                ),
                listOf(Entry(prog, sq, progress(6L, "Groceries", 0, 9, "Milk")), Entry(prog, sq, progress(6L, "Groceries", 9, 9, null))),
                listOf(
                    Entry(proj, sq, DeskTileData.Projects(0, emptyList())),
                    Entry(proj, sq, DeskTileData.Projects(2, listOf(DeskProjectSummary(12L, "Garden", 0, total = 8), DeskProjectSummary(16L, "Wedding", 0, total = 14)), completedCount = 2)),
                ),
            )
            "states2" -> listOf(
                listOf(Entry(today, sq, DeskTileContent.Loading), Entry(today, sq, DeskTileContent.Error)),
                listOf(Entry(check, sq, DeskTileContent.SourceGone("Weekend trip")), Entry(proj, sm, DeskTileContent.Error)),
                listOf(Entry(week, wd, week(List(7) { 0 }))), listOf(Entry(week, wd, week(List(7) { 0 }, Today + 8))),
                listOf(Entry(week, wd, week(listOf(4, 4, 3, 1, 1, 1, 0)))), listOf(Entry(week, wd, week(listOf(12, 5, 3, 1, 1, 1, 0)))),
                listOf(Entry(week, lg, week(List(7) { 0 }))), listOf(Entry(week, lg, week(listOf(12, 5, 3, 1, 1, 1, 0)))),
            )
            "states3" -> listOf(
                listOf(Entry(check, lg, list(6L, "Groceries", 9, emptyList(), doneRows = listOf("Milk", "Bread", "Eggs", "Tea", "Rice", "Salt")))),
                listOf(Entry(check, lg, list(6L, "Groceries", 0, emptyList()))),
                listOf(Entry(proj, lg, DeskTileData.Projects(0, emptyList()))),
                listOf(Entry(proj, lg, DeskTileData.Projects(9, (0 until 6).map { DeskProjectSummary(40L + it, "Project ${it + 1}", it + 1, total = it + 4) }, openTotal = 41))),
                listOf(Entry(check, sq, list(6L, "Groceries", 8, listOf("Bread"))), Entry(check, sq, DeskTileData.Checklist(null, "Exam prep", null, 0, 6, listOf("Past papers", "Flashcards", "Study plan").map { item(it) }, isExample = true))),
                listOf(Entry(rem, sm, DeskTileData.NextReminder(null)), Entry(rem, sm, reminder("Call the dentist", at(0, 13, 40), missed = true))),
                listOf(Entry(proj, sm, DeskTileData.Projects(0, emptyList())), Entry(prog, sm, progress(6L, "Groceries", 9, 9, null))),
            )
            // The main phrase of a narrow tile, at two and three digits: whole, the folders give way.
            "phrase" -> {
                fun open(n: Int, count: Int) = projects.copy(projectCount = count, openTotal = n)
                listOf(
                    listOf(Entry(proj, sm, open(30, 5)), Entry(proj, sm, open(120, 12))),
                    listOf(Entry(proj, sm, open(2, 3)), Entry(prog, sm, progress(7L, "Apartment check", 126, 130, null))),
                    listOf(Entry(proj, sq, open(120, 12)), Entry(proj, sq, DeskTileData.Projects(0, emptyList()))),
                    listOf(Entry(today, sq, overdue), Entry(today, sq, overdue.copy(overdueCount = 128))),
                )
            }
            // Neither tile has an overdue state: a passed hour and yesterday's date look like any other row.
            "neverLate" -> listOf(
                listOf(Entry(week, lg, week(nineCounts).let { w -> w.copy(agenda = listOf(DeskWeekAgendaRow(task("Morning run", "Health", at(0, 9)), Today, at(0, 9))) + w.agenda.drop(1)) })),
                listOf(Entry(prog, sq, DeskTileData.Progress(6L, "Groceries", null, 6, 9, item("Olive oil", at(-1, 9)), fillId = 5L)), Entry(prog, sq, progress(6L, "Groceries", 6, 9, "Olive oil"))),
            )
            "long" -> {
                val t = if (ru) {
                    listOf("Забрать вещи из химчистки до закрытия магазина", "Сдать лабораторную работу по биологии", "Позвонить стоматологу насчёт страховки")
                } else {
                    listOf("Pick up dry cleaning before the store closes at six", "Submit the biology lab report", "Call the dentist about the insurance")
                }
                val l = if (ru) "Переезд — документы" else "Apartment move — paperwork"
                val data = today(t.mapIndexed { i, s -> row(s, l, at(0, 15 + i, 45)) }, 1, 4, marks(listOf(9 to 0), listOf(15 to 45, 16 to 45, 17 to 45)))
                val late = today(t.map { row(it, l, at(-1, 9), true) }, 0, 3, marks(emptyList(), emptyList(), listOf(9 to 0, 11 to 0, 12 to 0)), overdue = 3)
                val longProjects = DeskTileData.Projects(12, listOf(DeskProjectSummary(12L, l, 128, total = 200), DeskProjectSummary(13L, if (ru) "Сад" else "Garden", 2, total = 9)), openTotal = 1240)
                listOf(
                    listOf(Entry(today, lg, data)),
                    listOf(Entry(today, sq, data), Entry(today, sq, late)),
                    listOf(Entry(rem, sq, reminder(t[2], at(0, 14, 30))), Entry(cap, sq, DeskTileData.QuickCapture)),
                    listOf(Entry(check, sq, list(6L, l, 120, t, total = 130)), Entry(proj, sq, longProjects)),
                    listOf(Entry(prog, sq, progress(6L, l, 3, 11, t[0])), Entry(rem, sq, reminder(t[2], at(0, 13, 40), missed = true))),
                    listOf(Entry(prog, sm, progress(7L, l, 126, 130, t[0])), Entry(rem, sm, reminder(t[2], at(3, 9)))),
                    listOf(Entry(week, wd, week(nineCounts))), listOf(Entry(week, wd, week(List(7) { 0 }))), listOf(Entry(cap, wd, DeskTileData.QuickCapture)),
                )
            }
            else -> error(name)
        }
    }

    companion object {
        private val Tz = TimeZone.UTC
        private val Today = LocalDate(2026, 12, 21).toEpochDays()
        private val Boards = listOf("today", "todayStates", "tiles", "tiles2", "states", "states2", "states3", "long")

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun frames(): List<Frame> =
            Boards.flatMap { b -> listOf(Frame(b, 412, 1.0f), Frame(b, 360, 1.3f), Frame(b, 360, 2.0f), Frame(b, 360, 1.0f, lang = "ru")) } +
                listOf(Frame("long", 360, 1.3f, "ru"), Frame("long", 412, 2.0f, "ru"), Frame("today", 412, 1.0f, dark = true), Frame("tiles", 412, 1.0f, dark = true), Frame("long", 360, 1.0f), Frame("tiles2", 360, 1.0f, "hi"), Frame("neverLate", 412, 1.0f)) +
                listOf("ru", "hi").flatMap { lang ->
                    listOf(1.0f, 1.15f, 1.3f).map { Frame("phrase", 360, it, lang) } + listOf("tiles", "states", "states3").map { Frame(it, 360, 1.3f, lang) }
                } + Frame("phrase", 360, 1.0f)
    }
}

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
import androidx.compose.material3.Text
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
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskCellRect
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHeroDay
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
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * R5 tile boards (DESIGN_SPEC § R5, `R5-tiles-proposal-2026-12-11.md`): every kind at its sizes and its
 * empty / all-done / overdue / long-RU / many states, each tile at its true desk geometry for the width
 * and font scale of the frame. A stored Small is drawn at the size the desk renders it (Wide past 1.15×).
 *
 * Not a golden test: forced [RoborazziTaskType.Record] into `build/ux-report/desk-r5/`.
 *
 *   ./gradlew :feature:home:testAndroidHostTest --tests "*DeskR5TileShotsTest*"
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskR5TileShotsTest(private val frame: Frame) {

    data class Frame(val board: String, val w: Int, val fontScale: Float, val lang: String = "en", val h: Int = 1300) {
        val fileName: String get() = "r5_%s_%d_fs%d_%s".format(board, w, (fontScale * 10).toInt(), lang)
        override fun toString(): String = fileName
    }

    private class Entry(val label: String, val kind: DeskTileKind, val size: DeskTileSize, val data: DeskTileData)

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @Test
    fun capture() {
        RuntimeEnvironment.setQualifiers("w${frame.w}dp-h${frame.h}dp-port-hdpi")
        RuntimeEnvironment.setFontScale(frame.fontScale)
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag(frame.lang))
        try {
            ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    activity.setContent {
                        AppTheme(darkTheme = false) {
                            CompositionLocalProvider(LocalReducedMotion provides true) { Board(frame) }
                        }
                    }
                }
                composeRule.waitForIdle()
                composeRule.waitForIdle()
                composeRule.onRoot().captureRoboImage(
                    filePath = "$REPORT_DIR/${frame.fileName}.png",
                    roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
                )
            }
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Composable
    private fun Board(frame: Frame) {
        val density = DeskDensity.of(frame.fontScale)
        val env = DeskTileEnv(
            nowMillis = DeskFixtures.NowMorning,
            timeZone = DeskFixtures.Tz,
            density = density,
            onIntent = {},
            actions = DeskItemActions.Preview,
            skeletonDelayMillis = 0L,
        )
        val unit = deskRowUnit(density)
        val col = (frame.w.dp - DeskPagePadding * 2 - DeskGutter * 3) / 4
        val entries = boards(frame.board)
        // Two-column tiles go two abreast, as on the desk.
        val lines = mutableListOf<List<Entry>>()
        var pending: Entry? = null
        entries.forEach { e ->
            val cols = render(e.size, density).cols
            if (cols == 2) {
                if (pending != null) {
                    lines += listOf(pending!!, e)
                    pending = null
                } else {
                    pending = e
                }
            } else {
                pending?.let { lines += listOf(it) }
                pending = null
                lines += listOf(e)
            }
        }
        pending?.let { lines += listOf(it) }
        Column(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(horizontal = DeskPagePadding, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            var id = 900L
            lines.forEach { line ->
                Text(line.joinToString("  |  ") { "${it.label} ${it.size}→${render(it.size, density)}" }, style = MaterialTheme.typography.labelSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(DeskGutter)) {
                    line.forEach { e ->
                        val size = render(e.size, density)
                        val w = col * size.cols + DeskGutter * (size.cols - 1)
                        val h = unit * size.rows + DeskGutter * (size.rows - 1)
                        DeskTile(
                            packed = DeskPackedTile(
                                placement = DeskPlacement(id = id++, kind = e.kind, size = e.size, order = 0),
                                renderSize = size,
                                cells = DeskCellRect(0, 0, size.cols, size.rows),
                            ),
                            content = DeskTileContent.Ready(e.data),
                            env = env,
                            modifier = Modifier.requiredSize(w, h),
                        )
                    }
                }
            }
        }
    }

    private fun render(size: DeskTileSize, density: DeskDensity) =
        if (density != DeskDensity.Regular && size == DeskTileSize.Small) DeskTileSize.Wide else size

    // ─── Data ───────────────────────────────────────────────────────────────

    private fun item(text: String, dueAt: Long? = null, priority: Int = 0, note: String? = null, checked: Boolean = false) =
        ChecklistFillItem(text = text, checked = checked, note = note, priority = priority).let { if (dueAt != null) it.withReminderAt(dueAt) else it }

    private fun task(text: String, list: String, dueAt: Long? = null, priority: Int = 0, note: String? = null) =
        DeskTask(item(text, dueAt, priority, note), checklistId = list.hashCode().toLong(), listTitle = list, fillId = 1L)

    private fun today(rows: List<DeskTodayRow>, shown: Int, done: Int, total: Int, overdue: Int = 0, hero: DeskHeroDay = DeskHeroDay.Today) =
        DeskTileData.Today(
            heroDay = hero, done = done, total = total,
            rows = rows.take(shown), overflowCount = (rows.size - shown).coerceAtLeast(0),
            recentlyDone = null, showFirstRunHint = false, overdueCount = overdue, candidateRows = rows,
        )

    private fun at(day: Int, hour: Int, minute: Int = 0) = DeskFixtures.at(day, hour, minute)
    private val f = DeskFixtures

    private val fourToday = listOf(
        DeskTodayRow(task("Submit lab report", "Biology", at(27, 14, 0), priority = 1), false),
        DeskTodayRow(task("Pick up dry cleaning", "Errands", at(27, 18, 0)), false),
        DeskTodayRow(task("Read chapter 4", "Biology", at(27, 20, 30)), false),
        DeskTodayRow(task("Water the plants", "Home", null), false),
    )
    private val oneToday = listOf(DeskTodayRow(task("Collect the sources", "Thesis", at(27, 15, 0)), false))
    private val manyToday = (1..12).map { DeskTodayRow(task("Task number $it of the day", if (it % 2 == 0) "Work" else "Home", at(27, 11 + it % 9)), false) }
    private val ruToday = listOf(
        DeskTodayRow(task("Забрать вещи из химчистки до закрытия магазина", "Переезд — документы", at(27, 17, 45), priority = 1), false),
        DeskTodayRow(task("Сдать лабораторную работу по биологии", "Биология", at(27, 14)), false),
        DeskTodayRow(task("Позвонить маме насчёт праздника", "Семья", at(27, 19)), false),
    )
    private val overdueToday = listOf(
        DeskTodayRow(task("Renew passport", "Documents", at(26, 9)), true),
        DeskTodayRow(task("Pay rent", "Home", at(24, 9)), true),
        DeskTodayRow(task("Submit lab report", "Biology", at(27, 14)), false),
    )

    private val dentist = DeskReminder(task("Call the dentist", "Health", at(27, 10, 30), note = "Ask about the crown"), at(27, 10, 30), ReminderRepeatRule(RepeatType.MONTHLY), true, false)
    private val ruReminder = DeskReminder(
        task("Позвонить стоматологу и спросить, покрывает ли страховка второй визит", "Здоровье", at(27, 10, 30), note = "Взять направление из клиники"),
        at(27, 10, 30), ReminderRepeatRule(RepeatType.MONTHLY), true, false,
    )

    private fun packing(n: Int, done: Int, title: String = "Packing list", names: List<String> = listOf("Passport", "Charger", "Sunscreen", "Swimsuit", "Towel", "Hat", "Book", "Snacks", "Tickets", "Socks", "Camera", "Map")) =
        DeskTileData.Checklist(50L, title, "Weekend trip", done, done + n, names.take(n).map { item(it) }, isExample = false, fillId = 5L)

    private val projects = DeskTileData.Projects(
        3,
        listOf(DeskProjectSummary(40L, "Apartment move", 7, total = 12), DeskProjectSummary(41L, "Garden", 2, total = 8), DeskProjectSummary(42L, "Wedding", 11, total = 14)),
    )

    private fun done(text: String, list: String, hour: Int) =
        DeskTask(item(text).withChecked(true, at(27, hour)),checklistId = list.hashCode().toLong(), listTitle = list, fillId = 1L)

    /** R5 ladder fillers as the derivation fills them: done today (most recent first) + tomorrow's first. */
    private val doneTwo = listOf(done("Book the lab", "Thesis", 9), done("Reply to Anna", "Work", 8))
    private val tomorrowFirst = task("Gym · Push", "Gym", at(28, 7))

    private fun boards(name: String): List<Entry> = when (name) {
        "today" -> listOf(
            Entry("4 tasks", DeskTileKind.Today, DeskTileSize.Large, today(fourToday, 2, 3, 7)),
            // The full ladder under one open task: two done today (struck), one "Tomorrow" row, the add row.
            Entry("1 task", DeskTileKind.Today, DeskTileSize.Large, today(oneToday, 1, 2, 3).copy(doneToday = doneTwo, tomorrowNext = tomorrowFirst)),
            // The ladder's second rung: a task ticked off today fills the room under the last open one.
            Entry("1 task + done", DeskTileKind.Today, DeskTileSize.Large, today(oneToday, 1, 1, 2).copy(doneToday = doneTwo.take(1))),
            Entry("4 tasks", DeskTileKind.Today, DeskTileSize.Wide, today(fourToday, 1, 3, 7)),
            Entry("4 tasks", DeskTileKind.Today, DeskTileSize.Square, today(fourToday, 2, 3, 7)),
            Entry("1 task", DeskTileKind.Today, DeskTileSize.Square, today(oneToday, 1, 2, 3).copy(doneToday = doneTwo, tomorrowNext = tomorrowFirst)),
        )
        "todayStates" -> listOf(
            Entry("free day", DeskTileKind.Today, DeskTileSize.Large, today(emptyList(), 0, 0, 0).copy(tomorrowNext = tomorrowFirst)),
            Entry("all done", DeskTileKind.Today, DeskTileSize.Large, today(emptyList(), 0, 7, 7).copy(doneToday = doneTwo, tomorrowNext = tomorrowFirst)),
            Entry("overdue", DeskTileKind.Today, DeskTileSize.Large, today(overdueToday, 2, 1, 3, overdue = 2)),
            Entry("all done", DeskTileKind.Today, DeskTileSize.Square, today(emptyList(), 0, 7, 7)),
            Entry("free day", DeskTileKind.Today, DeskTileSize.Square, today(emptyList(), 0, 0, 0)),
            Entry("all done", DeskTileKind.Today, DeskTileSize.Wide, today(emptyList(), 0, 7, 7)),
        )
        "reminder" -> listOf(
            Entry("due", DeskTileKind.NextReminder, DeskTileSize.Square, DeskTileData.NextReminder(dentist)),
            Entry("empty", DeskTileKind.NextReminder, DeskTileSize.Square, DeskTileData.NextReminder(null)),
            Entry("due", DeskTileKind.NextReminder, DeskTileSize.Wide, DeskTileData.NextReminder(dentist)),
            Entry("empty", DeskTileKind.NextReminder, DeskTileSize.Wide, DeskTileData.NextReminder(null)),
            Entry("due", DeskTileKind.NextReminder, DeskTileSize.Small, DeskTileData.NextReminder(dentist)),
            Entry("empty", DeskTileKind.NextReminder, DeskTileSize.Small, DeskTileData.NextReminder(null)),
            Entry("missed", DeskTileKind.NextReminder, DeskTileSize.Square, DeskTileData.NextReminder(dentist.copy(missed = true))),
        )
        "checklist" -> listOf(
            Entry("7 left", DeskTileKind.Checklist, DeskTileSize.Square, packing(7, 2)),
            Entry("all done", DeskTileKind.Checklist, DeskTileSize.Square, packing(0, 9)),
            Entry("7 left", DeskTileKind.Checklist, DeskTileSize.Large, packing(7, 2)),
            Entry("1 left", DeskTileKind.Checklist, DeskTileSize.Square, packing(1, 8)),
            Entry("no items", DeskTileKind.Checklist, DeskTileSize.Square, packing(0, 0)),
            Entry("all done", DeskTileKind.Checklist, DeskTileSize.Large, packing(0, 9)),
        )
        "progress" -> listOf(
            Entry("6/9", DeskTileKind.Progress, DeskTileSize.Small, DeskTileData.Progress(30L, "Groceries", "Shopping Saturday", 6, 9)),
            Entry("long", DeskTileKind.Progress, DeskTileSize.Small, DeskTileData.Progress(31L, "Apartment move — paperwork", "Shopping Saturday after the market", 126, 130)),
            Entry("6/9", DeskTileKind.Progress, DeskTileSize.Square, DeskTileData.Progress(30L, "Groceries", "Shopping Saturday", 6, 9)),
            Entry("9/9", DeskTileKind.Progress, DeskTileSize.Square, DeskTileData.Progress(30L, "Groceries", "Shopping Saturday", 9, 9)),
        )
        "projects" -> listOf(
            Entry("3", DeskTileKind.Projects, DeskTileSize.Small, projects),
            Entry("empty", DeskTileKind.Projects, DeskTileSize.Small, DeskTileData.Projects(0, emptyList())),
            Entry("3", DeskTileKind.Projects, DeskTileSize.Square, projects),
            Entry("empty", DeskTileKind.Projects, DeskTileSize.Square, DeskTileData.Projects(0, emptyList())),
            Entry("3", DeskTileKind.Projects, DeskTileSize.Large, projects),
        )
        "week" -> listOf(
            Entry("9 items", DeskTileKind.WeekAhead, DeskTileSize.Wide, f.weekAheadOf(9)),
            Entry("9 items", DeskTileKind.WeekAhead, DeskTileSize.Large, f.weekAheadOf(9)),
            Entry("2 items", DeskTileKind.WeekAhead, DeskTileSize.Large, f.weekAheadOf(2)),
            Entry("empty", DeskTileKind.WeekAhead, DeskTileSize.Large, f.weekAheadOf(0)),
        )
        "capture" -> listOf(
            Entry("", DeskTileKind.QuickCapture, DeskTileSize.Wide, DeskTileData.QuickCapture),
            Entry("", DeskTileKind.QuickCapture, DeskTileSize.Square, DeskTileData.QuickCapture),
            Entry("", DeskTileKind.Projects, DeskTileSize.Square, projects),
        )
        "ruLong" -> listOf(
            Entry("ru", DeskTileKind.Today, DeskTileSize.Large, today(ruToday, 2, 1, 4)),
            Entry("ru", DeskTileKind.Today, DeskTileSize.Square, today(ruToday, 2, 1, 4)),
            Entry("ru", DeskTileKind.NextReminder, DeskTileSize.Square, DeskTileData.NextReminder(ruReminder)),
            Entry("ru", DeskTileKind.Checklist, DeskTileSize.Square, packing(5, 1, "Список вещей в поездку", listOf("Загранпаспорт", "Зарядка для телефона", "Солнцезащитный крем", "Купальник", "Полотенце"))),
            Entry("ru", DeskTileKind.Projects, DeskTileSize.Square, DeskTileData.Projects(2, listOf(DeskProjectSummary(40L, "Переезд — документы", 128), DeskProjectSummary(41L, "Сад", 2)))),
            Entry("ru", DeskTileKind.NextReminder, DeskTileSize.Wide, DeskTileData.NextReminder(ruReminder)),
        )
        "many" -> listOf(
            Entry("12", DeskTileKind.Today, DeskTileSize.Large, today(manyToday, 2, 0, 12)),
            Entry("12", DeskTileKind.Checklist, DeskTileSize.Large, packing(12, 0)),
            Entry("12", DeskTileKind.Today, DeskTileSize.Square, today(manyToday, 2, 0, 12)),
            Entry("12", DeskTileKind.Checklist, DeskTileSize.Square, packing(12, 0)),
            Entry("9", DeskTileKind.Projects, DeskTileSize.Large, DeskTileData.Projects(9, (0 until 6).map { DeskProjectSummary(40L + it, "Project ${it + 1}", it + 1, total = it + 4) })),
        )
        else -> error(name)
    }

    companion object {
        private const val REPORT_DIR = "build/ux-report/desk-r5"

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun frames(): List<Frame> {
            val boards = listOf("today", "todayStates", "reminder", "checklist", "progress", "projects", "week", "capture", "many")
            val configs = listOf(412 to 1.0f, 375 to 1.3f, 360 to 1.5f, 360 to 2.0f)
            val main = configs.flatMap { (w, fs) -> boards.map { Frame(it, w, fs) } }
            val extra = listOf(
                Frame("ruLong", 360, 1.0f, lang = "ru"),
                Frame("ruLong", 375, 1.3f, lang = "ru"),
                Frame("ruLong", 360, 2.0f, lang = "ru"),
                Frame("today", 412, 1.3f), Frame("today", 375, 1.0f), Frame("today", 412, 2.0f), Frame("today", 412, 1.5f),
                Frame("todayStates", 360, 1.0f), Frame("checklist", 360, 1.0f), Frame("projects", 375, 1.0f),
            )
            return main + extra
        }
    }
}

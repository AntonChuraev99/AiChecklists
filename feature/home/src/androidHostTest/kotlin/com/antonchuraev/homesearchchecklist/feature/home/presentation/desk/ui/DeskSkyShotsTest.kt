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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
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
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPackedTile
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPlacement
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskReminder
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTodayRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.deskTodaySummary
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.deskDayBuckets
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.doneTodayRows
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import kotlin.math.abs

/**
 * The live details of 2026-12-22 on tiles derived from the same tasks by the real [deskTodaySummary]: the Today sky by
 * the hour, the day as it closes, the last hour of a reminder. Not golden tests: `build/ux-report/desk-sky/`.
 *
 *   ./gradlew :feature:home:testAndroidHostTest --tests "*DeskSkyShotsTest*"
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskSkyShotsTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private class Tile(val kind: DeskTileKind, val size: DeskTileSize, val now: Long, val data: DeskTileData)

    // ─── The boards ─────────────────────────────────────────────────────────

    @Test
    fun skies() = languagesAndScales { lang, scale ->
        moments(lang).chunked(2).forEachIndexed { i, pair ->
            shoot("sky${i + 1}", lang, scale, pair.map { (now, data) ->
                listOf(
                    listOf(Tile(DeskTileKind.Today, DeskTileSize.Large, now, data)),
                    listOf(Tile(DeskTileKind.Today, DeskTileSize.Wide, now, data)),
                    listOf(Tile(DeskTileKind.Today, DeskTileSize.Square, now, data)),
                )
            }.flatten())
        }
    }

    @Test
    fun lastHour() = languagesAndScales { lang, scale ->
        val due = at(22, 18, 17)
        fun reminder(left: Long, rule: Boolean = false, missed: Boolean = false) = { size: DeskTileSize ->
            val text = if (lang == "ru") "Позвонить стоматологу" else "Call the dentist"
            val data = DeskReminder(task(text, due), due, if (rule) ReminderRepeatRule(RepeatType.MONTHLY) else null, dueToday = true, missed = missed)
            Tile(DeskTileKind.NextReminder, size, due - left, DeskTileData.NextReminder(data))
        }
        val widest = reminder(3_599_000)
        val sq = DeskTileSize.Square
        shoot("reminder", lang, scale, listOf(
            listOf(widest(sq), reminder(41_000)(sq)),
            listOf(reminder(1_499_000, rule = true)(sq), reminder(3_660_000)(sq)),
            listOf(widest(DeskTileSize.Large)), listOf(reminder(41_000, rule = true)(DeskTileSize.Large)),
            listOf(widest(DeskTileSize.Wide)),
        ), reduced = false)
        shoot("reminderReduced", lang, scale, listOf(listOf(widest(sq), reminder(1_499_000)(sq))))
    }

    /** The clock through the day: the present on the hands, the reminder on the rim. */
    @Test
    fun clock() = languagesAndScales { lang, scale ->
        val due = at(22, 18, 30)
        fun state(now: Long, due: Long?, today: Boolean = true, missed: Boolean = false) = { size: DeskTileSize ->
            val text = if (lang == "ru") "Позвонить стоматологу" else "Call the dentist"
            val data = due?.let { DeskReminder(task(text, it), it, null, dueToday = today, missed = missed) }
            Tile(DeskTileKind.NextReminder, size, now, DeskTileData.NextReminder(data))
        }
        val states = listOf(
            state(at(22, 9), due), state(at(22, 12), due),
            state(due - 3_599_000, due), state(due - 41_000, due),
            state(at(22, 14, 5), at(22, 9), missed = true), state(at(22, 15, 20), at(23, 9), today = false),
            state(at(22, 14, 5), null),
        )
        shoot("clockSquare", lang, scale, states.map { it(DeskTileSize.Square) }.chunked(2), reduced = false)
        shoot("clockLarge", lang, scale, states.drop(2).map { listOf(it(DeskTileSize.Large)) }, reduced = false)
        shoot("clockWide", lang, scale, states.map { listOf(it(DeskTileSize.Wide)) }, reduced = false)
        shoot("clockSmall", lang, scale, states.map { it(DeskTileSize.Small) }.chunked(2), reduced = false)
    }

    // ─── Motion ─────────────────────────────────────────────────────────────

    /** The last tick at 15:30, frame by frame, then the undo; at 21:00 the night waits for the end of it. */
    @Test
    fun closing_frameByFrame() {
        val sizes = listOf(DeskTileSize.Large, DeskTileSize.Square)
        listOf(15 to 30, 21 to 0).forEach { (hour, minute) ->
            val now = at(22, hour, minute)
            val tasks = tasks("en").filter { it.item.text != "Pack for the trip" }
            val before = today(now, tasks)
            val closed = today(now, tasks.map { if (it.item.text == "Call the dentist") it.ticked(now) else it })
            val data = mutableStateOf(before)
            launch(368, 440, 1f, "en", reduced = false, content = {
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(8.dp), Arrangement.spacedBy(8.dp)) {
                    sizes.forEach { One(Tile(DeskTileKind.Today, it, now, data.value), DeskDensity.Regular, 80f) }
                }
            }) {
                composeRule.mainClock.autoAdvance = false
                data.value = closed
                var t = 0L
                composeRule.mainClock.advanceTimeByFrame()
                listOf(16L, 160L, 380L, 660L, 1100L, 1300L, 1700L).forEach { until ->
                    composeRule.mainClock.advanceTimeBy(until - t)
                    t = until
                    save("closing_%02d_%04d".format(hour, until))
                }
                data.value = before
                composeRule.mainClock.advanceTimeBy(100)
                save("closing_%02d_undo100".format(hour))
                composeRule.mainClock.advanceTimeBy(900)
                save("closing_%02d_undone".format(hour))
                composeRule.mainClock.autoAdvance = true
            }
        }
    }

    /** Whatever the old phrase was, what stands by it moves with the new one and is at rest when the animation ends. */
    @Test
    fun closing_nothingJumpsWhenThePhraseChanges() {
        val problems = mutableListOf<String>()
        val now = at(22, 15, 30)
        val sizes = listOf(DeskTileSize.Large, DeskTileSize.Square, DeskTileSize.Wide)
        for (lang in listOf("en", "ru")) for (scale in listOf(1f, 1.3f)) for (late in listOf(false, true)) {
            val all = tasks(lang).filter { it.dueAtMillis == null || it.dueAtMillis!! > at(23, 0) }
            val last = task(if (lang == "ru") "Позвонить стоматологу" else "Call the dentist", if (late) at(21, 12) else at(22, 18, 17))
            val data = mutableStateOf(today(now, all + last))
            val name = "phrase_${lang}_fs${(scale * 10).toInt()}_${if (late) "late" else "left"}"
            launch(368, 640, scale, lang, reduced = false, content = {
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(8.dp), Arrangement.spacedBy(8.dp)) {
                    sizes.forEach { One(Tile(DeskTileKind.Today, it, now, data.value), DeskDensity.of(scale), 80f) }
                }
            }) {
                composeRule.mainClock.autoAdvance = false
                // The stacked tile (the first of the three) has no "N of M done": its sheet is the anchor.
                // A sheet that changed height on the tick would move the row ticked.
                fun top() = composeRule.onAllNodesWithText(last.item.text, useUnmergedTree = true)
                    .fetchSemanticsNodes().first().positionInRoot.y
                val tops = mutableListOf(top())
                data.value = today(now, all + last.ticked(now))
                for (frame in 1..75) {
                    composeRule.mainClock.advanceTimeByFrame()
                    tops += top()
                    if (frame in listOf(2, 24, 28, 32, 36, 60, 70)) save("${name}_%02d".format(frame))
                }
                tops.zipWithNext().forEachIndexed { i, (a, b) -> if (abs(a - b) > 3f) problems += "$name: ${b - a}px at frame $i" }
                composeRule.mainClock.autoAdvance = true
            }
        }
        assertEquals("", problems.joinToString("\n"))
    }

    /** The seconds run by the wall clock while the desk's own clock stands within the minute. */
    @Test
    fun countdown_ticksEachSecond() {
        val due = at(22, 18, 17)
        var wall = due - 62_000
        val data = DeskTileData.NextReminder(DeskReminder(task("Call the dentist", due), due, null, dueToday = true, missed = false))
        launch(368, 260, 1f, "en", reduced = false, content = {
            val env = DeskTileEnv(mutableStateOf(due - 120_000), Zone, DeskDensity.Regular, {}, DeskItemActions.Preview, 0L, wallClock = { wall })
            DeskReminderTile(data.reminder, DeskTileSize.Square, env, Modifier.requiredSize(172.dp, 208.dp))
        }) {
            composeRule.mainClock.autoAdvance = false
            fun shown(text: String) = composeRule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().size
            // The seconds are not in the semantics on purpose: a reader hears the fixed time.
            composeRule.mainClock.advanceTimeBy(100)
            assertEquals(1, shown("Due at 18:17"))
            save("tick_a")
            wall += 3_000
            composeRule.mainClock.advanceTimeBy(1_100)
            assertEquals(1, shown("Due at 18:17"))
            save("tick_b")
            composeRule.mainClock.autoAdvance = true
        }
    }

    // ─── Data ───────────────────────────────────────────────────────────────

    private fun at(day: Int, hour: Int, minute: Int = 0) = LocalDateTime(2026, 12, day, hour, minute).toInstant(Zone).toEpochMilliseconds()
    private fun task(text: String, due: Long?, list: String = "Health") =
        DeskTask(ChecklistFillItem(text = text, checked = false).let { if (due != null) it.withReminderAt(due) else it }, 12L, list, 1L)
    private fun DeskTask.ticked(at: Long) = copy(item = item.withChecked(true, at))

    private fun tasks(lang: String): List<DeskTask> {
        val ru = lang == "ru"
        return listOf(
            task(if (ru) "Позвонить стоматологу" else "Call the dentist", at(22, 18, 17)),
            task(if (ru) "Собрать вещи в поездку" else "Pack for the trip", at(22, 21, 0), "Travel"),
            task("Milk", null).ticked(at(22, 8, 30)),
            task("Mail", null).ticked(at(22, 10)),
            task("Report", null).ticked(at(22, 12, 12)),
            task(if (ru) "Забрать посылку" else "Pick up the parcel", at(23, 13), "Errands"),
            task(if (ru) "Стрижка" else "Haircut", at(23, 9), "Errands"),
            task(if (ru) "Полить цветы" else "Water the plants", at(23, 19), "Home"),
        )
    }

    private fun today(now: Long, tasks: List<DeskTask>): DeskTileData.Today {
        val b = deskDayBuckets(tasks, now, Zone)
        val s = deskTodaySummary(b.today, b.tomorrow, now, Zone, Int.MAX_VALUE, b.overdue, b.completedToday)
        val rows = s.rows.mapIndexed { i, t -> DeskTodayRow(t, i < s.overdueRowCount) }
        return DeskTileData.Today(
            s.heroDay, s.done, s.total, rows, 0, s.recentlyDone, false, s.overdueCount, rows, doneTodayRows(b.completedToday, now),
            dayMarks = s.dayMarks, leftCount = s.leftCount, tomorrowMarks = s.tomorrowMarks,
        )
    }

    private fun moments(lang: String): List<Pair<Long, DeskTileData.Today>> {
        val all = tasks(lang)
        val pills = task(if (lang == "ru") "Принять таблетки" else "Take the pills", at(22, 23, 45))
        val closed = all.map { t -> if (t.dueAtMillis != null && t.dueAtMillis!! < at(23, 0)) t.ticked(at(22, 15, 24)) else t }
        val seven = (0 until 7).map { task((if (lang == "ru") "Дело " else "Thing ") + (it + 1), at(23, 9 + it), "Home") }
        fun closedBy(at: Long) = closed.map { if ((it.item.completedAt ?: 0L) > at) it.ticked(at) else it }
        return listOf(
            at(22, 14) to all,
            at(22, 15, 30) to closedBy(at(22, 15, 24)),
            at(22, 18, 5) to all,
            at(22, 21) to closed,
            at(22, 22, 35) to closed + pills,
            at(23, 1) to emptyList(),
            at(23, 4) to seven,
            at(23, 5) to seven.take(2) + task("Overdue", at(22, 9)) + task(if (lang == "ru") "Таблетки" else "Pills", at(23, 6)),
        ).map { (now, tasks) -> now to today(now, tasks) }
    }

    // ─── The frame ──────────────────────────────────────────────────────────

    private fun languagesAndScales(run: (String, Float) -> Unit) = listOf("en", "ru", "hi").forEach { lang -> listOf(1f, 1.3f).forEach { run(lang, it) } }

    private fun shoot(name: String, lang: String, scale: Float, lines: List<List<Tile>>, reduced: Boolean = true) {
        val density = DeskDensity.of(scale)
        val unit = deskRowUnit(density).value
        val height = lines.sumOf { (unit * it[0].size.rows + 8f * it[0].size.rows).toDouble() }.toInt() + 24
        launch(392, height, scale, lang, reduced = reduced, content = {
            Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
                lines.forEach { line -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { line.forEach { One(it, density, 84f) } } }
            }
        }) { save("${name}_${lang}_fs${(scale * 10).toInt()}") }
    }

    @Composable
    private fun One(tile: Tile, density: DeskDensity, col: Float) {
        val size = tile.size
        DeskTile(
            packed = DeskPackedTile(DeskPlacement(id = 1L, kind = tile.kind, size = size, order = 0), size, DeskCellRect(0, 0, size.cols, size.rows)),
            content = DeskTileContent.Ready(tile.data),
            env = DeskTileEnv(tile.now, Zone, density, {}, DeskItemActions.Preview, 0L),
            modifier = Modifier.requiredSize((col * size.cols + 8f * (size.cols - 1)).dp, (deskRowUnit(density).value * size.rows + 8f * (size.rows - 1)).dp),
        )
    }

    private fun launch(w: Int, h: Int, scale: Float, lang: String, reduced: Boolean, content: @Composable () -> Unit, check: () -> Unit) {
        RuntimeEnvironment.setQualifiers("w${w}dp-h${h}dp-port-xhdpi")
        RuntimeEnvironment.setFontScale(scale)
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag(lang))
        try {
            ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
                scenario.onActivity { it.setContent { AppTheme(darkTheme = false) { CompositionLocalProvider(LocalReducedMotion provides reduced) { content() } } } }
                composeRule.waitForIdle()
                composeRule.waitForIdle()
                check()
            }
        } finally {
            Locale.setDefault(previous)
        }
    }

    private fun save(name: String) = composeRule.onRoot().captureRoboImage(
        filePath = "build/ux-report/desk-sky/$name.png",
        roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
    )

    private companion object {
        val Zone = TimeZone.UTC
    }
}

package com.antonchuraev.homesearchchecklist.widget.desk

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.test.core.app.ApplicationProvider
import com.antonchuraev.aichecklists.R
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.widget.data.ChecklistWidgetData
import com.antonchuraev.homesearchchecklist.widget.data.WidgetProjectSummary
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlarmManager
import java.io.File
import java.util.Locale
import java.util.TimeZone
import kotlin.test.assertEquals

/**
 * The desk launcher widgets as a launcher inflates them: Glance → RemoteViews → views, on the sizes a phone
 * really gives (the composition of the largest step that fits, stretched to the cell). Asserts what must never
 * be on a home screen: a text cut in height, a text outside the tile, bitmaps too heavy for the system.
 * Set `DESK_WIDGET_SHOTS` to a directory to get the pictures too.
 */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskWidgetRenderTest(private val case: Case, private val lang: String, private val fontScale: Float) {

    enum class Case(val kind: DeskTileKind, val target: DeskWidgetTarget?, val data: DeskWidgetData?, val now: Long = NOW) {
        Today(DeskTileKind.Today, DeskWidgetTarget.Global, DeskWidgetData.Tasks(tasks)),
        TodayOverdue(DeskTileKind.Today, DeskWidgetTarget.Global, DeskWidgetData.Tasks(tasks + late)),
        TodayOnlyOverdue(DeskTileKind.Today, DeskWidgetTarget.Global, DeskWidgetData.Tasks(late)),
        TodayClear(DeskTileKind.Today, DeskWidgetTarget.Global, DeskWidgetData.Tasks(tasks.map { it.copy(item = it.item.withChecked(true, NOW)) })),
        TodayFree(DeskTileKind.Today, DeskWidgetTarget.Global, DeskWidgetData.Tasks(emptyList())),
        Reminder(DeskTileKind.NextReminder, DeskWidgetTarget.Global, DeskWidgetData.Tasks(tasks)),
        ReminderLater(DeskTileKind.NextReminder, DeskWidgetTarget.Global, DeskWidgetData.Tasks(listOf(task("Return the library books", 4 * 24 + 9, "Errands")))),
        ReminderMissed(DeskTileKind.NextReminder, DeskWidgetTarget.Global, DeskWidgetData.Tasks(listOf(task("Call the dentist", 9, "Health")))),
        ReminderNone(DeskTileKind.NextReminder, DeskWidgetTarget.Global, DeskWidgetData.Tasks(emptyList())),
        Week(DeskTileKind.WeekAhead, DeskWidgetTarget.Global, DeskWidgetData.Tasks(tasks + week)),
        WeekFull(DeskTileKind.WeekAhead, DeskWidgetTarget.Global, DeskWidgetData.Tasks(tasks + week + tasks + tasks)),
        WeekQuiet(DeskTileKind.WeekAhead, DeskWidgetTarget.Global, DeskWidgetData.Tasks(listOf(task("Trip", 24 * 9 + 9, "Trip")))),
        WeekFree(DeskTileKind.WeekAhead, DeskWidgetTarget.Global, DeskWidgetData.Tasks(emptyList())),
        Projects(DeskTileKind.Projects, DeskWidgetTarget.Global, DeskWidgetData.Projects(projects)),
        ProjectsNone(DeskTileKind.Projects, DeskWidgetTarget.Global, DeskWidgetData.Projects(emptyList())),
        ProjectsDone(DeskTileKind.Projects, DeskWidgetTarget.Global, DeskWidgetData.Projects(projects.map { it.copy(openCount = 0) })),
        Capture(DeskTileKind.QuickCapture, DeskWidgetTarget.Global, DeskWidgetData.Static),
        Checklist(DeskTileKind.Checklist, DeskWidgetTarget.List(6L, null), DeskWidgetData.OneList(list(5, 9))),
        ChecklistOverdue(DeskTileKind.Checklist, DeskWidgetTarget.List(6L, null), DeskWidgetData.OneList(list(5, 9).let { it.copy(items = it.items + late.first().item) })),
        ChecklistDone(DeskTileKind.Checklist, DeskWidgetTarget.List(6L, null), DeskWidgetData.OneList(list(9, 9))),
        ChecklistBlank(DeskTileKind.Checklist, DeskWidgetTarget.List(6L, null), DeskWidgetData.OneList(list(0, 0))),
        Progress(DeskTileKind.Progress, DeskWidgetTarget.List(4L, null), DeskWidgetData.OneList(list(6, 10, 4L, "Packing"))),
        ProgressLong(DeskTileKind.Progress, DeskWidgetTarget.List(4L, null), DeskWidgetData.OneList(list(26, 40, 4L, "Apartment check"))),
        ProgressDone(DeskTileKind.Progress, DeskWidgetTarget.List(4L, null), DeskWidgetData.OneList(list(10, 10, 4L, "Packing"))),
        // Names as people write them.
        TodayLong(DeskTileKind.Today, DeskWidgetTarget.Global, DeskWidgetData.Tasks(listOf(16, 18, 20).map { task(LONG_TASK, it, LONG_LIST) } + late.take(1))),
        ReminderLong(DeskTileKind.NextReminder, DeskWidgetTarget.Global, DeskWidgetData.Tasks(listOf(task(LONG_TASK, 18, LONG_LIST)))),
        ReminderLongMissed(DeskTileKind.NextReminder, DeskWidgetTarget.Global, DeskWidgetData.Tasks(listOf(task(LONG_TASK, 6, LONG_LIST, 17)))),
        ChecklistLong(DeskTileKind.Checklist, DeskWidgetTarget.List(6L, null), DeskWidgetData.OneList(list(2, 7, name = LONG_LIST).let { it.copy(items = it.items + task(LONG_TASK, -20, LONG_LIST).item) })),
        TodayUndated(DeskTileKind.Today, DeskWidgetTarget.Global, DeskWidgetData.Tasks(listOf("Buy batteries", "Milk").map { DeskTask(ChecklistFillItem(text = it, checked = false), checklistId = 1L, listTitle = "Inbox") })),
        Loading(DeskTileKind.Today, null, null),
        Removed(DeskTileKind.Checklist, DeskWidgetTarget.Removed("gone"), DeskWidgetData.Static),
        Choose(DeskTileKind.Checklist, DeskWidgetTarget.NeedsChoice, DeskWidgetData.Static),

        // The sky by the hour, and the day that is over early.
        TodayClosed(DeskTileKind.Today, DeskWidgetTarget.Global, DeskWidgetData.Tasks(doneAt(15, 20)), at(15, 30)),
        TodayEvening(DeskTileKind.Today, DeskWidgetTarget.Global, DeskWidgetData.Tasks(tasks.map { if (it.dueAtMillis!! < at(18, 0)) it.copy(item = it.item.withChecked(true, at(17, 10))) else it }), at(18, 5)),
        TodayTomorrow(DeskTileKind.Today, DeskWidgetTarget.Global, DeskWidgetData.Tasks(doneAt(17, 0) + morrow), at(20, 5)),
        TodayClosedLate(DeskTileKind.Today, DeskWidgetTarget.Global, DeskWidgetData.Tasks(doneAt(17, 0)), at(21, 0)),
        TodayNight(DeskTileKind.Today, DeskWidgetTarget.Global, DeskWidgetData.Tasks(tasks.take(3).map { it.copy(item = it.item.withChecked(true, at(17, 0))) } + task("Take out the trash", 23, "Home", 30) + morrow), at(22, 35)),
        TodayNightLate(DeskTileKind.Today, DeskWidgetTarget.Global, DeskWidgetData.Tasks(tasks + late + morrow), at(23, 10)),
        TodaySmallHours(DeskTileKind.Today, DeskWidgetTarget.Global, DeskWidgetData.Tasks(emptyList()), at(1, 0)),
        TodaySevenStars(DeskTileKind.Today, DeskWidgetTarget.Global, DeskWidgetData.Tasks(morrow.map { task(it.item.text, ((it.dueAtMillis!! - DAY_START) / HOUR).toInt() - 24, it.listTitle) } + (1..4).map { task("Pack box $it", 11 + it, "Move") }), at(4, 0)),
        ReminderHour(DeskTileKind.NextReminder, DeskWidgetTarget.Global, DeskWidgetData.Tasks(listOf(task("Call the dentist", 14, "Health", 30))), at(14, 30) - HOUR + 1_000L),
        ReminderLast(DeskTileKind.NextReminder, DeskWidgetTarget.Global, DeskWidgetData.Tasks(listOf(task("Call the dentist", 14, "Health", 30))), at(14, 30) - 41_000L),
        ReminderLongHour(DeskTileKind.NextReminder, DeskWidgetTarget.Global, DeskWidgetData.Tasks(listOf(task(LONG_TASK, 18, LONG_LIST))), at(17, 20)),
    }

    @Test
    fun wholeOnEverySize() = runBlocking {
        val context = context()
        val problems = mutableListOf<String>()
        // Composed for the step alone (before Android 12, and until the launcher has told the size), then for the cell.
        CELLS.flatMap { listOf(Triple(it.first, it.second, false), Triple(it.first, it.second, true)) }.forEach { (w, h, exact) ->
            val step = DESK_WIDGET_SIZES.filter { it.width.value <= w && it.height.value <= h }.maxBy { it.width.value * it.height.value }
            val view = inflate(context, step, w, h, exact)
            System.getenv("DESK_WIDGET_SHOTS")?.let { save(view, File(it, "${case.name}_${lang}_${fontScale}_${w}x$h${if (exact) "e" else ""}.png")) }
            val problemsBefore = problems.size
            problems += view.problems(view).map { "${w}x$h (step $step): $it" }
            val whole = view.texts()
            MUST_SHOW[case]?.filterKeys { it == w to h }?.values?.forEach { texts ->
                (texts.map { if (it == DONE_TODAY) context.getString(R.string.desk_widget_done_today, 4) else it } - whole.toSet()).forEach { problems += "${w}x$h (step $step): '$it' is missing or cut" }
            }
            val spoken = view.descriptions()
            if (case == Case.ChecklistOverdue && h >= 110 && context.getString(R.string.desk_widget_yesterday) !in whole) {
                problems += "${w}x$h (step $step): no row says what is overdue"
            }
            if (case.kind == DeskTileKind.NextReminder && case in DUE_TODAY && h >= 110 && spoken.none { "Call the dentist" in it }) {
                problems += "${w}x$h (step $step): the reminder cannot be ticked"
            }
            if (case == Case.ReminderMissed && h >= 110 && context.getString(R.string.desk_widget_missed) !in whole) {
                problems += "${w}x$h (step $step): nothing says it was missed"
            }
            if (case == Case.ProjectsDone && h == 81 && context.resources.getQuantityString(R.plurals.desk_widget_projects_finished, 3, 3) !in whole) {
                problems += "${w}x$h (step $step): the finished projects are cut"
            }
            if (case in WITH_A_THING && h in 81..84 && view.drawings() == 0) {
                problems += "${w}x$h (step $step): words alone, nothing drawn"
            }
            if (case == Case.Capture && w == 330 && context.getString(R.string.desk_widget_new_checklist_from) !in whole) {
                problems += "${w}x$h (step $step): the title is missing or cut"
            }
            if (case == Case.Week && h >= 180 && spoken.none { it.count { c -> c == ':' } == 7 }) {
                problems += "${w}x$h (step $step): the week's days are not spoken"
            }
            // "4 left" of what? Three columns have room for the word.
            if (case == Case.Checklist && fontScale == 1f && w == 198 && h >= 180 && context.resources.getQuantityString(R.plurals.desk_widget_phrase_left_tasks, 4, 4) !in whole) {
                problems += "${w}x$h (step $step): the count says no word"
            }
            // At the default font setting, three columns always say in words that something is overdue.
            if (case == Case.TodayOverdue && fontScale == 1f && w >= 198 && context.getString(R.string.desk_widget_overdue, 2) !in view.texts()) {
                problems += "${w}x$h (step $step): the overdue count is missing"
            }
            if (exact) (problemsBefore until problems.size).forEach { problems[it] = "for its size " + problems[it] }
        }
        assertEquals(emptyList(), problems.toList())
    }

    private fun context(): Context {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        Locale.setDefault(Locale.forLanguageTag(lang))
        RuntimeEnvironment.setQualifiers("$lang-w411dp-h891dp-xhdpi")
        RuntimeEnvironment.setFontScale(fontScale)
        liveAt(case.now)
        return ApplicationProvider.getApplicationContext()
    }

    private suspend fun inflate(context: Context, step: DpSize, w: Int, h: Int, exact: Boolean): View {
        val cells = if (exact) listOf(DpSize(w.dp, h.dp)) else emptyList()
        val views = GlanceRemoteViews().compose(context, step) { DeskWidgetContent(case.kind, case.target, case.data, case.now, cells) }.remoteViews
        val density = context.resources.displayMetrics.density
        val parent = FrameLayout(context)
        parent.addView(views.apply(context, parent), ViewGroup.LayoutParams(-1, -1))
        val pw = (w * density).toInt()
        val ph = (h * density).toInt()
        parent.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY))
        parent.layout(0, 0, pw, ph)
        return parent
    }

    /** Texts cut in height, texts reaching past the tile [root], and buttons and pictures cut by what they stand in. */
    private fun View.problems(root: View, x: Int = 0, y: Int = 0, within: Rect = Rect(0, 0, root.width, root.height)): List<String> {
        if (visibility != View.VISIBLE) return emptyList()
        val out = mutableListOf<String>()
        if (this is TextView && text.isNotEmpty()) {
            val need = layout?.let { it.getLineBottom(it.lineCount - 1) } ?: 0
            // Font padding is blank, so losing a little of it cuts no letter.
            val slack = (textSize * 0.18f).toInt()
            if (height == 0 || width == 0) out += "'$text' is not shown"
            if (need > height + slack) out += "'$text' needs ${need}px of height, has $height"
            if (x < 0 || y < 0 || x + width > root.width || y + height > root.height + slack) out += "'$text' leaves the tile"
        }
        if ((hasOnClickListeners() || (this is ImageView && drawable != null)) && !Rect(within).apply { inset(-1, -1) }.contains(x, y, x + width, y + height)) {
            out += "a ${width}x$height px ${contentDescription ?: javaClass.simpleName} at $x,$y is cut by $within"
        }
        if (this is ViewGroup) {
            // A view group shows nothing of its children on its padding.
            val inside = Rect(within).apply { intersect(x + paddingLeft, y + paddingTop, x + width - paddingRight, y + height - paddingBottom) }
            for (i in 0 until childCount) getChildAt(i).let { out += it.problems(root, x + it.left, y + it.top, inside) }
        }
        return out
    }

    /** The texts that stand whole, without an ellipsis. */
    private fun View.texts(): List<String> = when (this) {
        is ViewGroup -> (0 until childCount).flatMap { getChildAt(it).texts() }
        is TextView -> listOfNotNull(text.toString().takeIf { layout?.let { l -> (0 until l.lineCount).all { l.getEllipsisCount(it) == 0 } } == true })
        else -> emptyList()
    }

    private fun View.descriptions(): List<String> =
        listOfNotNull(contentDescription?.toString()) + ((this as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { g.getChildAt(it).descriptions() } }.orEmpty())

    private fun View.drawings(): Int = when (this) {
        is ViewGroup -> (0 until childCount).sumOf { getChildAt(it).drawings() }
        is ImageView -> if (drawable != null && width > 0 && height > 0) 1 else 0
        else -> 0
    }

    private fun save(view: View, file: File) {
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        file.parentFile?.mkdirs()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    companion object {
        private const val HOUR = 3_600_000L
        /** In the language of the run. */
        private const val DONE_TODAY = "done today"
        private const val LONG_TASK = "Позвонить в авиакомпанию насчёт багажа"
        private const val LONG_LIST = "Новогодняя поездка в Санкт-Петербург"

        /** 2026-12-21, a Monday, 14:05 UTC: the canvas's own moment. */
        const val NOW = 20_808L * 24 * HOUR + 14 * HOUR + 5 * 60_000L
        private const val DAY_START = 20_808L * 24 * HOUR

        /** Cells of a 4-column phone, then the smallest a widget may be resized to and an odd stretch. */
        private val CELLS = listOf(
            126 to 81, 126 to 180, 126 to 279, 126 to 378, 198 to 81, 198 to 180, 198 to 279, 270 to 81, 270 to 180, 270 to 279, 270 to 378,
            110 to 40, 110 to 110, 250 to 40, 250 to 110, 340 to 230,
            // Pixel Launcher's own four columns by one line.
            157 to 84, 330 to 84,
            // Pixel 9, all of its launcher's cells.
            164 to 86, 164 to 180, 164 to 274, 253 to 180, 341 to 86, 341 to 180, 341 to 274, 341 to 368,
        )

        private val WITH_A_THING by lazy {
            setOf(Case.Reminder, Case.ReminderMissed, Case.ReminderLater, Case.Projects, Case.ProjectsDone, Case.Progress, Case.ProgressLong, Case.ProgressDone, Case.Capture)
        }
        private val DUE_TODAY by lazy { setOf(Case.Reminder, Case.ReminderMissed) }

        /** What a cell must show whole, in both languages and at both font settings. */
        private val MUST_SHOW: Map<Case, Map<Pair<Int, Int>, List<String>>> by lazy { mapOf(
            Case.Checklist to listOf(126 to 180, 198 to 180, 270 to 180).associateWith { listOf("Milk", "Eggs") } + ((270 to 81) to listOf("Milk")),
            Case.ChecklistDone to listOf(126 to 180, 198 to 180, 270 to 180).associateWith { listOf("Done 0", "Done 1") },
            Case.TodayOnlyOverdue to mapOf((270 to 180) to listOf("Renew passport", "Pay the electricity bill")),
            Case.TodayOverdue to mapOf((270 to 180) to listOf("Renew passport", "Pay the electricity bill")),
            Case.TodayClosed to listOf(126 to 81, 164 to 86, 164 to 180, 164 to 274, 341 to 86, 341 to 180).associateWith { listOf(DONE_TODAY) },
            Case.ReminderMissed to listOf(198 to 81, 270 to 81).associateWith { listOf("Call the dentist") },
        ) }

        private fun task(text: String, hour: Int, list: String, minute: Int = 0) = DeskTask(
            item = ChecklistFillItem(text = text, checked = false).withReminderAt(DAY_START + hour * HOUR + minute * 60_000L),
            checklistId = text.hashCode().toLong(),
            listTitle = list,
        )

        private fun at(hour: Int, minute: Int) = DAY_START + hour * HOUR + minute * 60_000L

        private val tasks = listOf(
            task("Call the dentist", 14, "Health", 30), task("Submit lab report", 16, "Biology", 40),
            task("Pick up dry cleaning", 18, "Errands", 20), task("Water the plants", 20, "Home"),
        )
        private fun doneAt(hour: Int, minute: Int) = tasks.mapIndexed { i, it -> it.copy(item = it.item.withChecked(true, at(hour, minute) - i * 2 * HOUR)) }
        private val morrow = listOf(task("Send the invoice", 24 + 15, "Work"), task("Gym", 24 + 19, "Health"), task("Buy bread", 24 + 9, "Home"))
        private val late = listOf(task("Pay the electricity bill", -20, "Home"), task("Renew passport", -44, "Trip"))
        private val week = listOf(
            task("Send the invoice", 24 + 15, "Work"), task("Gym", 24 + 19, "Health"), task("Dinner with Ann", 48 + 19, "Home"),
            task("Return the books", 96 + 9, "Errands"), task("Market", 120 + 10, "Groceries"),
        )
        private val projects = listOf(
            WidgetProjectSummary(1, "Garden", 2, 8), WidgetProjectSummary(2, "Apartment move", 7, 12), WidgetProjectSummary(3, "Wedding", 11, 14),
        )
        private val names = listOf("Milk", "Eggs", "Bread", "Rice", "Olive oil and vinegar", "Sunscreen", "Charger", "Passport", "Tea")

        private fun list(done: Int, total: Int, id: Long = 6L, name: String = "Groceries") = ChecklistWidgetData(
            checklistId = id,
            name = name,
            fillId = 9L,
            items = List(total) { i -> ChecklistFillItem(text = if (i < done) "Done $i" else names[(i - done) % names.size], checked = i < done) },
        )

        /** The countdown runs by the real clock, and only with exact alarms allowed. */
        fun liveAt(now: Long) {
            DeskWidgetMoment.clock = { now }
            ShadowAlarmManager.setCanScheduleExactAlarms(true)
        }

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} {1} x{2}")
        fun cases(): List<Array<Any>> =
            Case.entries.flatMap { c -> listOf("en", "ru").flatMap { l -> listOf(1f, 1.3f).map { f -> arrayOf<Any>(c, l, f) } } }
    }
}

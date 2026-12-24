package com.antonchuraev.homesearchchecklist.widget.desk

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.test.core.app.ApplicationProvider
import com.antonchuraev.aichecklists.R
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.CompletedFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskListData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileBinding
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiAccent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiMeasure
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiObject
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiPeriod
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiRecipe
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiSheet
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiSource
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiTarget
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Locale
import java.util.TimeZone
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The own widget as a launcher inflates it, on the cells of real phones: no text cut in height or smaller than an icon
 * caption, the app's own words whole, nothing outside the tile, 48 dp for a tick. `DESK_WIDGET_SHOTS` = a directory
 * for the pictures.
 */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskWidgetAiRenderTest(private val lang: String, private val fontScale: Float) {

    private class Sample(val name: String, val data: DeskWidgetData?, val target: DeskWidgetTarget = DeskWidgetTarget.Global)

    private val samples = listOf(
        ai("Trip", DeskAiMeasure.Countdown, DeskAiAccent.Blue, "Lisbon trip", target = DeskAiTarget.Day("2027-01-01")),
        ai("TripFar", DeskAiMeasure.Countdown, DeskAiAccent.Blue, "Wedding", target = DeskAiTarget.Day("2029-09-28")),
        ai("TripToday", DeskAiMeasure.Countdown, DeskAiAccent.Blue, "Lisbon trip", target = DeskAiTarget.Day("2026-12-21")),
        ai("TripPast", DeskAiMeasure.Countdown, DeskAiAccent.Blue, "Lisbon trip", target = DeskAiTarget.Day("2026-12-10")),
        ai("TripNoDate", DeskAiMeasure.Countdown, DeskAiAccent.Blue, "Lisbon trip", target = DeskAiTarget.Item("gone")),
        ai("Books", DeskAiMeasure.Done, DeskAiAccent.Amber, "Books this year", DeskAiObject.Shelf),
        ai("BooksGoal", DeskAiMeasure.Done, DeskAiAccent.Amber, "Books this year", DeskAiObject.Shelf, goal = 50),
        ai("BooksNone", DeskAiMeasure.Done, DeskAiAccent.Amber, "Books this year", DeskAiObject.Shelf, done = 0),
        ai("Workouts", DeskAiMeasure.Done, DeskAiAccent.Green, "Workouts", DeskAiObject.Barbell, DeskAiPeriod.Week, DeskAiSheet.Week, goal = 4),
        ai("WorkoutsMonth", DeskAiMeasure.ActiveDays, DeskAiAccent.Lilac, "Active days", DeskAiObject.Plant, DeskAiPeriod.Month, DeskAiSheet.Month),
        ai("Groceries", DeskAiMeasure.Left, DeskAiAccent.Peach, "Groceries", DeskAiObject.Basket),
        ai("GroceriesDone", DeskAiMeasure.Left, DeskAiAccent.Peach, "Groceries", DeskAiObject.Basket, open = 0),
        ai("Renovation", DeskAiMeasure.Progress, DeskAiAccent.Graphite, "Renovation", DeskAiObject.Roller),
        ai("Jar", DeskAiMeasure.Done, DeskAiAccent.Pink, "Подготовка к новогодней поездке", DeskAiObject.Jar, done = 118),
        ai("Empty", DeskAiMeasure.Progress, DeskAiAccent.Graphite, "Renovation", DeskAiObject.Roller, done = 0, open = 0),
        Sample("Removed", DeskWidgetData.Static, DeskWidgetTarget.Removed("gone")),
        Sample("Update", DeskWidgetData.Static),
    )

    @Test
    fun wholeAndReadableOnEveryCell() = runBlocking {
        val context = context()
        val floorPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, ICON_CAPTION_SP, context.resources.displayMetrics)
        val density = context.resources.displayMetrics.density
        val problems = mutableListOf<String>()
        samples.forEach { sample ->
            CELLS.flatMap { listOf(it to false, it to true) }.forEach { (cell, exact) ->
                val (w, h) = cell
                val view = compose(context, sample, w, h, exact).inflate(context, w, h)
                System.getenv("DESK_WIDGET_SHOTS")?.let { view.save(File(it, "ai_${sample.name}_${lang}_${fontScale}_${w}x$h${if (exact) "e" else ""}.png")) }
                val at = "${sample.name} ${w}x$h${if (exact) ", for its size" else ""}"
                problems += view.problems(view).map { "$at: $it" }
                view.labels().forEach { label ->
                    val text = label.text.toString()
                    if (label.textSize < floorPx - 0.5f) problems += "$at: '$text' is ${"%.1f".format(Locale.ROOT, label.textSize / floorPx * ICON_CAPTION_SP)}sp"
                    val cut = label.layout.let { l -> (0 until l.lineCount).any { l.getEllipsisCount(it) > 0 } || l.getLineEnd(l.lineCount - 1) < text.length }
                    if (cut && sample.userWords().none { it in text }) problems += "$at: '$text' is cut"
                    if (label.breaksAWord()) problems += "$at: '$text' breaks a word"
                }
                view.all().filter { it.contentDescription?.toString() in ticks(context) }.forEach { ring ->
                    val zone = generateSequence(ring) { it.parent as? View }.firstOrNull { it.hasOnClickListeners() } ?: ring
                    if (zone.height / density < 47.5f) problems += "$at: a tick of ${zone.height / density}dp"
                }
                if (sample.name in DRAWN && h in 81..189 && (w >= 180 || h >= 170) && view.all().none { it is ImageView && it.drawable != null && it.width > 0 && it.height > 0 }) {
                    problems += "$at: nothing drawn"
                }
            }
        }
        assertEquals("", problems.distinct().joinToString("\n"))
    }

    /** The sheet stands where the desk's Large has it, and a list too long for it says how many more there are. */
    @Test
    fun theSheetHoldsRows() = runBlocking {
        val context = context()
        val groceries = samples.first { it.name == "Groceries" }
        val said = compose(context, groceries, 341, 180, exact = true).inflate(context, 341, 180).labels().map { it.text.toString() }
        val rows = NAMES.count { it in said }
        assertTrue(rows >= 2, "$said")
        assertTrue(context.getString(R.string.desk_widget_more, OPEN - rows) in said, "$said")
        val square = compose(context, groceries, 164, 180, exact = true).inflate(context, 164, 180).labels().map { it.text.toString() }
        assertTrue(NAMES.none { it in square }, "$square")
    }

    /** The tile's colours are constants. */
    @Test
    fun theSameByDayAndByNight() = runBlocking {
        samples.forEach { sample ->
            val (day, night) = listOf("notnight", "night").map { mode ->
                val context = context(mode)
                compose(context, sample, 341, 180, exact = true).inflate(context, 341, 180).picture()
            }
            assertTrue(day.sameAs(night), sample.name)
        }
    }

    /** All steps go to the launcher in one update of at most a screen and a half of bitmaps. */
    @Test
    fun lightEnoughForTheSystem() = runBlocking {
        val context = context()
        val cap = context.resources.displayMetrics.let { it.widthPixels.toLong() * it.heightPixels * 4 * 3 / 2 }
        samples.forEach { sample ->
            val bytes = DESK_WIDGET_SIZES.sumOf { step ->
                val w = step.width.value.toInt()
                val h = step.height.value.toInt()
                compose(context, sample, w, h, exact = false).inflate(context, w, h).all().filterIsInstance<ImageView>()
                    .mapNotNull { (it.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap?.allocationByteCount?.toLong() }.sum()
            }
            assertTrue(bytes < cap / 2, "${sample.name}: $bytes of $cap")
        }
    }

    // ─── Fixture ─────────────────────────────────────────────────────────────

    private fun Sample.userWords(): List<String> = (data as? DeskWidgetData.Ai)?.let { ai ->
        ai.lists.flatMap { list -> list.defaultFill?.items.orEmpty().map { it.text } } + ai.recipe.title
    }.orEmpty()

    private fun ticks(context: Context) = NAMES.map { context.getString(R.string.desk_widget_mark_done, it) }

    private fun context(mode: String = "notnight"): Context {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        Locale.setDefault(Locale.forLanguageTag(lang))
        RuntimeEnvironment.setQualifiers("$lang-w411dp-h891dp-$mode-xhdpi")
        RuntimeEnvironment.setFontScale(fontScale)
        DeskWidgetRenderTest.liveAt(NOW)
        return ApplicationProvider.getApplicationContext()
    }

    private suspend fun compose(context: Context, sample: Sample, w: Int, h: Int, exact: Boolean): RemoteViews {
        val step = DESK_WIDGET_SIZES.filter { it.width.value <= w && it.height.value <= h }.maxBy { it.width.value * it.height.value }
        val cells = if (exact) listOf(DpSize(w.dp, h.dp)) else emptyList()
        return GlanceRemoteViews().compose(context, step) { DeskWidgetContent(DeskTileKind.AiWidget, sample.target, sample.data, NOW, cells) }.remoteViews
    }

    private fun RemoteViews.inflate(context: Context, w: Int, h: Int): View {
        val parent = FrameLayout(context)
        parent.addView(apply(context, parent), ViewGroup.LayoutParams(-1, -1))
        val density = context.resources.displayMetrics.density
        val exactly = { dp: Int -> View.MeasureSpec.makeMeasureSpec((dp * density).toInt(), View.MeasureSpec.EXACTLY) }
        parent.measure(exactly(w), exactly(h))
        parent.layout(0, 0, parent.measuredWidth, parent.measuredHeight)
        return parent
    }

    private fun View.all(): List<View> = listOf(this) + if (this is ViewGroup) (0 until childCount).flatMap { getChildAt(it).all() } else emptyList()

    private fun View.labels(): List<TextView> = all().filterIsInstance<TextView>().filter { it.text.isNotEmpty() && it.visibility == View.VISIBLE }

    private fun TextView.breaksAWord(): Boolean = (0 until layout.lineCount - 1).any { line ->
        val end = layout.getLineEnd(line)
        end in 1 until text.length && text[end - 1].isLetterOrDigit() && text[end].isLetterOrDigit()
    }

    /** As in [DeskWidgetRenderTest]: texts cut in height or leaving the tile, buttons and pictures cut by what they stand in. */
    private fun View.problems(root: View, x: Int = 0, y: Int = 0, within: Rect = Rect(0, 0, root.width, root.height)): List<String> {
        if (visibility != View.VISIBLE) return emptyList()
        val out = mutableListOf<String>()
        if (this is TextView && text.isNotEmpty()) {
            val need = layout?.let { it.getLineBottom(it.lineCount - 1) } ?: 0
            val slack = (textSize * 0.18f).toInt()
            if (height == 0 || width == 0) out += "'$text' is not shown"
            if (need > height + slack) out += "'$text' needs ${need}px of height, has $height"
            if (x < 0 || y < 0 || x + width > root.width || y + height > root.height + slack) out += "'$text' leaves the tile"
        }
        if ((hasOnClickListeners() || (this is ImageView && drawable != null)) && !Rect(within).apply { inset(-1, -1) }.contains(x, y, x + width, y + height)) {
            out += "a ${width}x$height px ${contentDescription ?: javaClass.simpleName} at $x,$y is cut by $within"
        }
        if (this is ViewGroup) {
            val inside = Rect(within).apply { intersect(x + paddingLeft, y + paddingTop, x + width - paddingRight, y + height - paddingBottom) }
            for (i in 0 until childCount) getChildAt(i).let { out += it.problems(root, x + it.left, y + it.top, inside) }
        }
        return out
    }

    private fun View.picture(): Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { draw(Canvas(it)) }

    private fun View.save(file: File) {
        file.parentFile?.mkdirs()
        file.outputStream().use { picture().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun ai(
        name: String,
        measure: DeskAiMeasure,
        accent: DeskAiAccent,
        title: String,
        tileObject: DeskAiObject = measure.defaultObject,
        period: DeskAiPeriod = DeskAiPeriod.Any,
        sheet: DeskAiSheet = DeskAiSheet.Rows,
        goal: Int? = null,
        target: DeskAiTarget? = null,
        done: Int = 14,
        open: Int = OPEN,
    ): Sample {
        val recipe = DeskAiRecipe("w_$name", title, measure, accent, tileObject, DeskAiSource.List, period, goal, target, sheet)
        val ticked = List(done) { i -> ChecklistFillItem(text = "Done $i", checked = false).withChecked(true, NOW - i * 9 * HOUR) }
        val left = List(open) { i ->
            val item = ChecklistFillItem(text = NAMES[i % NAMES.size], checked = false)
            // One is late, one is due today, the others have no date.
            when (i) { 0 -> item.withReminderAt(NOW - 3 * DAY_MILLIS); 1 -> item.withReminderAt(NOW + 2 * HOUR); else -> item }
        }
        val list = DeskListData(
            Checklist(id = 1L, name = title, items = emptyList()),
            ChecklistFill(id = 10L, checklistId = 1L, name = title, isDefault = true, items = ticked + left),
        )
        val completed = ticked.map { CompletedFillItem(1L, 10L, true, it, it.completedAt ?: NOW) }
        val binding = DeskTileBinding.Checklist(1L)
        return Sample(name, DeskWidgetData.Ai(recipe, binding, listOf(list), completed = completed), DeskWidgetTarget.Ai(recipe, binding))
    }

    companion object {
        private const val ICON_CAPTION_SP = 11f
        private const val HOUR = 3_600_000L
        private const val NOW = DeskWidgetRenderTest.NOW
        private const val OPEN = 9
        private val NAMES = listOf("Milk", "Eggs", "Bread", "Rice", "Olive oil and vinegar", "Sunscreen", "Charger", "Passport", "Tea")
        private val DRAWN = setOf("Trip", "TripFar", "TripToday", "TripPast", "Books", "BooksGoal", "Workouts", "WorkoutsMonth", "Groceries", "Renovation", "Jar")

        private val CELLS = listOf(
            126 to 81, 126 to 180, 126 to 279, 126 to 378, 198 to 81, 198 to 180, 198 to 279, 270 to 81, 270 to 180, 270 to 279, 270 to 378,
            110 to 40, 110 to 110, 250 to 40, 250 to 110, 340 to 230, 157 to 84, 330 to 84,
            164 to 86, 164 to 180, 164 to 274, 253 to 180, 341 to 86, 341 to 180, 341 to 274, 341 to 368,
            128 to 89, 270 to 89, 350 to 89, 128 to 189, 270 to 189,
        )

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} x{1}")
        fun cases(): List<Array<Any>> = listOf("en", "ru", "hi").flatMap { l -> listOf(1f, 1.3f).map { f -> arrayOf<Any>(l, f) } }
    }
}

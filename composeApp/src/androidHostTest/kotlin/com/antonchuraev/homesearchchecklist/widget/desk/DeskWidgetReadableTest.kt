package com.antonchuraev.homesearchchecklist.widget.desk

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.test.core.app.ApplicationProvider
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.widget.data.WidgetProjectSummary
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
 * Every word on a launcher widget can be read at arm's length: no letters smaller than a launcher's own icon
 * captions, at any font setting and in every language, and none of the app's own words cut.
 */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskWidgetReadableTest(private val lang: String, private val fontScale: Float) {

    private class Sample(val name: String, val kind: DeskTileKind, val target: DeskWidgetTarget?, val data: DeskWidgetData?, val now: Long = DeskWidgetRenderTest.NOW)

    private val samples = DeskWidgetRenderTest.Case.entries.map { Sample(it.name, it.kind, it.target, it.data, it.now) } + listOf(
        projects("Projects30", 5, open = 30),
        projects("Projects345", 24, open = 345),
        projects("ProjectsDone12", 12, open = 0),
        projects("ProjectsDone120", 120, open = 0),
    )

    @Test
    fun noLettersSmallerThanAnIconCaption() = runBlocking {
        val context = context()
        val floorPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, ICON_CAPTION_SP, context.resources.displayMetrics)
        val problems = mutableListOf<String>()
        samples.forEach { sample ->
            CELLS.flatMap { listOf(it to false, it to true) }.forEach { (cell, exact) ->
                val (w, h) = cell
                val view = if (exact) composeFor(context, sample, w, h).inflate(context, w, h) else inflate(context, sample, w, h)
                System.getenv("DESK_WIDGET_SHOTS")?.let { view.save(File(it, "r_${sample.name}_${lang}_${fontScale}_${w}x$h${if (exact) "e" else ""}.png")) }
                val own = sample.userWords()
                view.labels().forEach { label ->
                    val text = label.text.toString()
                    val at = "${sample.name} ${w}x$h${if (exact) ", for its size" else ""}: '$text'"
                    if (label.textSize < floorPx - 0.5f) problems += "$at is ${"%.1f".format(Locale.ROOT, label.textSize / floorPx * ICON_CAPTION_SP)}sp"
                    val cut = label.layout.let { l -> (0 until l.lineCount).any { l.getEllipsisCount(it) > 0 } || l.getLineEnd(l.lineCount - 1) < text.length }
                    if (cut && own.none { it in text }) problems += "$at is cut"
                    if (label.breaksAWord()) problems += "$at breaks a word"
                }
            }
        }
        assertEquals("", problems.joinToString("\n"))
    }

    /** Two columns by one line: the number is what the widget is for, its word stands under it, both whole. */
    @Test
    fun theProjectsNumberIsTheLargestThing() = runBlocking {
        val context = context()
        val px = { sp: Float -> TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, context.resources.displayMetrics) }
        val problems = mutableListOf<String>()
        // "3 projects finished" is one phrase, see DeskWidgetRenderTest; its letters are checked above.
        samples.filter { it.kind == DeskTileKind.Projects && it.name != "ProjectsNone" && "Done" !in it.name }.forEach { sample ->
            val labels = inflate(context, sample, 126, 81).labels()
            val number = labels.firstOrNull { it.text.toString().toIntOrNull() != null }
            val word = labels.firstOrNull { it != number }
            val dp = { view: TextView? -> (view?.textSize ?: 0f) / context.resources.displayMetrics.density }
            if (number == null || word == null) {
                problems += "${sample.name}: no number of its own in ${labels.map { it.text }}, letters ${labels.map { dp(it) }}dp"
            } else if (dp(number) < NUMBER_MIN_DP || word.textSize < px(ICON_CAPTION_SP) - 0.5f) {
                problems += "${sample.name}: '${number.text}' is ${dp(number)}dp, '${word.text}' is ${dp(word)}dp"
            }
        }
        assertEquals("", problems.joinToString("\n"))
    }

    /** Two columns by two lines: what to do is worth more than the dial, and the tick keeps its 48dp. */
    @Test
    fun aReminderKeepsBothLinesOfItsName() = runBlocking {
        val context = context()
        val problems = mutableListOf<String>()
        samples.filter { it.name in listOf("Reminder", "ReminderLater", "ReminderMissed") }.forEach { sample ->
            val view = inflate(context, sample, 126, 180)
            val names = sample.userWords()
            val title = view.labels().first { it.text.toString() in names }
            if (title.layout.lineCount < 2 && title.layout.getEllipsisCount(0) > 0) problems += "${sample.name}: '${title.text}' is cut in its first line"
            if (sample.name != "ReminderLater") {
                val density = context.resources.displayMetrics.density
                val tick = view.all().filter { it.hasOnClickListeners() && it.width < view.width / 2 }.maxOfOrNull { minOf(it.width, it.height) / density } ?: 0f
                if (tick < 48f) problems += "${sample.name}: the tick is ${tick}dp"
                if (title.layout.getEllipsisCount(title.layout.lineCount - 1) > 0) problems += "${sample.name}: '${title.text}' is cut"
            }
        }
        assertEquals("", problems.joinToString("\n"))
    }

    /** "+9" over a full day says how many more there are; a lone "+" says nothing. */
    @Test
    fun aPlusHasItsNumber() = runBlocking {
        val context = context()
        val week = samples.first { it.name == "WeekFull" }
        val problems = mutableListOf<String>()
        CELLS.forEach { (w, h) ->
            val said = inflate(context, week, w, h).labels().map { it.text.toString() }.filter { it.startsWith("+") }
            if ("+" in said) problems += "${w}x$h: a lone '+'"
            if (w to h in listOf(126 to 180, 270 to 81, 270 to 180) && said != listOf("+9")) problems += "${w}x$h: $said instead of '+9'"
        }
        assertEquals("", problems.joinToString("\n"))
    }

    /** A word too wide for its line ends in dots; Android 11 left to itself cuts it in two. */
    @Test
    @Config(sdk = [30, 34])
    fun aLongWordIsNotCutInTwo() = runBlocking {
        val context = context()
        val problems = samples.filter { it.kind == DeskTileKind.Today }.flatMap { sample ->
            listOf(126 to 180, 128 to 189).flatMap { (w, h) ->
                inflate(context, sample, w, h).labels().filter { it.breaksAWord() }.map { "${sample.name} ${w}x$h: '${it.text}'" }
            }
        }
        assertEquals("", problems.joinToString("\n"))
    }

    /** Every count a week can have, on the cells of a real phone (460 dpi). */
    @Test
    fun theWeeksCountIsNeverCut() = runBlocking {
        val context = context("460dpi")
        val one = (DeskWidgetRenderTest.Case.Week.data as DeskWidgetData.Tasks).tasks.first()
        val problems = mutableListOf<String>()
        (1..99).forEach { n ->
            val week = Sample("Week$n", DeskTileKind.WeekAhead, DeskWidgetTarget.Global, DeskWidgetData.Tasks(List(n) { one }))
            PHONE_CELLS.groupBy { (w, h) -> step(w, h) }.forEach { (step, cells) ->
                val views = compose(context, week, step)
                cells.forEach { (w, h) -> problems += views.inflate(context, w, h).cutWords(week).map { "$n ${w}x$h: $it" } }
            }
        }
        assertEquals("", problems.joinToString("\n"))
    }

    /**
     * The user changes the font size in the phone's settings: the launcher draws the placed widget anew at once,
     * from the views composed for the old size; the app composes it again only with its next update.
     */
    @Test
    fun aPlacedWidgetStandsAChangeOfTheFontSize() = runBlocking {
        val problems = mutableListOf<String>()
        val other = if (fontScale == 1f) 1.3f else 1f
        samples.forEach { sample ->
            PHONE_CELLS.forEach { (w, h) ->
                val views = compose(context("460dpi"), sample, step(w, h))
                RuntimeEnvironment.setFontScale(other)
                val view = views.inflate(ApplicationProvider.getApplicationContext(), w, h)
                System.getenv("DESK_WIDGET_SHOTS")?.let { view.save(File(it, "c_${sample.name}_${lang}_${fontScale}_${w}x$h.png")) }
                problems += view.cutWords(sample).map { "${sample.name} ${w}x$h: $it" }
            }
        }
        assertEquals("", problems.joinToString("\n"))
    }

    /** A name stands inside its snapshot, sheet or link with a blank at both ends. */
    @Test
    fun theThingsNamesKeepOffTheirEdges() = runBlocking {
        val problems = mutableListOf<String>()
        val capture = samples.first { it.name == "Capture" }
        listOf(1f, 1.3f).forEach { shownAt ->
            (PHONE_CELLS + CELLS).flatMap { listOf(it to false, it to true) }.forEach { (cell, exact) ->
                val (w, h) = cell
                val views = if (exact) composeFor(context("460dpi"), capture, w, h) else compose(context("460dpi"), capture, step(w, h))
                RuntimeEnvironment.setFontScale(shownAt)
                val view = views.inflate(ApplicationProvider.getApplicationContext(), w, h)
                val density = view.resources.displayMetrics.density
                view.labels().filter { it.text.toString() in THINGS }.forEach { label ->
                    val thing = generateSequence(label as View) { it.parent as? View }.first { it.hasOnClickListeners() }
                    val blank = (thing.width - label.layout.getLineWidth(0)) / 2 / density
                    if (blank < 1.5f) problems += "${w}x$h shown at $shownAt: '${label.text}' has ${blank}dp beside it"
                }
            }
        }
        assertEquals("", problems.joinToString("\n"))
    }

    /** The app's own words that end in dots or lose a line. */
    private fun View.cutWords(sample: Sample): List<String> {
        val own = sample.userWords()
        return labels().filter { label ->
            val l = label.layout
            val cut = (0 until l.lineCount).any { l.getEllipsisCount(it) > 0 } || l.getLineEnd(l.lineCount - 1) < label.text.length
            cut && own.none { it in label.text }
        }.map { "'${it.text}' is cut" }
    }

    private fun View.all(): List<View> = listOf(this) + if (this is ViewGroup) (0 until childCount).flatMap { getChildAt(it).all() } else emptyList()

    private fun projects(name: String, count: Int, open: Int) = Sample(
        name, DeskTileKind.Projects, DeskWidgetTarget.Global,
        DeskWidgetData.Projects(List(count) { i -> WidgetProjectSummary(i + 1L, "Garden", if (i == 0) open else 0, open + 8) }),
    )

    private fun Sample.userWords(): List<String> = when (data) {
        is DeskWidgetData.Tasks -> data.tasks.flatMap { listOf(it.item.text, it.listTitle) }
        is DeskWidgetData.OneList -> data.list.items.map { it.text } + data.list.name
        is DeskWidgetData.Projects -> data.projects.map { it.name }
        else -> emptyList()
    }

    private fun context(density: String = "xhdpi"): Context {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        Locale.setDefault(Locale.forLanguageTag(lang))
        RuntimeEnvironment.setQualifiers("$lang-w411dp-h891dp-$density")
        RuntimeEnvironment.setFontScale(fontScale)
        return ApplicationProvider.getApplicationContext()
    }

    private suspend fun inflate(context: Context, sample: Sample, w: Int, h: Int): View = compose(context, sample, step(w, h)).inflate(context, w, h)

    private fun step(w: Int, h: Int): DpSize = DESK_WIDGET_SIZES.filter { it.width.value <= w && it.height.value <= h }.maxBy { it.width.value * it.height.value }

    private suspend fun compose(context: Context, sample: Sample, step: DpSize): RemoteViews =
        GlanceRemoteViews().also { DeskWidgetRenderTest.liveAt(sample.now) }.compose(context, step) { DeskWidgetContent(sample.kind, sample.target, sample.data, sample.now) }.remoteViews

    /** Composed for the very cell, as from Android 12. */
    private suspend fun composeFor(context: Context, sample: Sample, w: Int, h: Int): RemoteViews =
        GlanceRemoteViews().also { DeskWidgetRenderTest.liveAt(sample.now) }.compose(context, step(w, h)) { DeskWidgetContent(sample.kind, sample.target, sample.data, sample.now, listOf(DpSize(w.dp, h.dp))) }.remoteViews

    private fun RemoteViews.inflate(context: Context, w: Int, h: Int): View {
        val parent = FrameLayout(context)
        parent.addView(apply(context, parent), ViewGroup.LayoutParams(-1, -1))
        val density = context.resources.displayMetrics.density
        val exact = { dp: Int -> View.MeasureSpec.makeMeasureSpec((dp * density).toInt(), View.MeasureSpec.EXACTLY) }
        parent.measure(exact(w), exact(h))
        parent.layout(0, 0, parent.measuredWidth, parent.measuredHeight)
        assertTrue(parent.width > 0)
        return parent
    }

    private fun View.labels(): List<TextView> = when (this) {
        is ViewGroup -> (0 until childCount).flatMap { getChildAt(it).labels() }
        is TextView -> listOf(this).filter { it.text.isNotEmpty() && it.visibility == View.VISIBLE }
        else -> emptyList()
    }

    private fun TextView.breaksAWord(): Boolean = (0 until layout.lineCount - 1).any { line ->
        val end = layout.getLineEnd(line)
        end in 1 until text.length && text[end - 1].isLetterOrDigit() && text[end].isLetterOrDigit()
    }

    private fun View.save(file: File) {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        draw(Canvas(bitmap))
        file.parentFile?.mkdirs()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    companion object {
        /** The launcher prints its icon captions at about this size and grows them with the font setting. */
        private const val ICON_CAPTION_SP = 11f

        /** A number to be seen first, whatever the font setting. */
        private const val NUMBER_MIN_DP = 26f

        /** Pixel Launcher with five columns, and with four (the widest). */
        private val PHONE_CELLS = listOf(128 to 89, 270 to 89, 350 to 89, 128 to 189, 270 to 189)

        private val THINGS = setOf("Photo", "PDF", "Link", "Фото", "Ссылка", "फ़ोटो", "लिंक")

        private val CELLS = PHONE_CELLS + listOf(
            126 to 81, 126 to 180, 270 to 81, 270 to 180,
            126 to 279, 198 to 81, 198 to 180, 270 to 279, 110 to 40, 110 to 110, 250 to 40, 250 to 110, 157 to 84, 330 to 84,
            164 to 86, 164 to 180, 164 to 274, 341 to 86, 341 to 180, 341 to 274,
        )

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} x{1}")
        fun cases(): List<Array<Any>> = listOf("en", "ru", "hi").flatMap { l -> listOf(1f, 1.3f).map { f -> arrayOf<Any>(l, f) } }
    }
}

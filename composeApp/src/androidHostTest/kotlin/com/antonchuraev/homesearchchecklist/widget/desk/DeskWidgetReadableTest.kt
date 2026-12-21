package com.antonchuraev.homesearchchecklist.widget.desk

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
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

    private class Sample(val name: String, val kind: DeskTileKind, val target: DeskWidgetTarget?, val data: DeskWidgetData?)

    private val samples = DeskWidgetRenderTest.Case.entries.map { Sample(it.name, it.kind, it.target, it.data) } + listOf(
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
            CELLS.forEach { (w, h) ->
                val view = inflate(context, sample, w, h)
                System.getenv("DESK_WIDGET_SHOTS")?.let { view.save(File(it, "r_${sample.name}_${lang}_${fontScale}_${w}x$h.png")) }
                val own = sample.userWords()
                view.labels().forEach { label ->
                    val text = label.text.toString()
                    val at = "${sample.name} ${w}x$h: '$text'"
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

    private fun context(): Context {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        Locale.setDefault(Locale.forLanguageTag(lang))
        RuntimeEnvironment.setQualifiers("$lang-w411dp-h891dp-xhdpi")
        RuntimeEnvironment.setFontScale(fontScale)
        return ApplicationProvider.getApplicationContext()
    }

    private suspend fun inflate(context: Context, sample: Sample, w: Int, h: Int): View {
        val step: DpSize = DESK_WIDGET_SIZES.filter { it.width.value <= w && it.height.value <= h }.maxBy { it.width.value * it.height.value }
        val views = GlanceRemoteViews().compose(context, step) { DeskWidgetContent(sample.kind, sample.target, sample.data, DeskWidgetRenderTest.NOW) }.remoteViews
        val parent = FrameLayout(context)
        parent.addView(views.apply(context, parent), ViewGroup.LayoutParams(-1, -1))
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

        private val CELLS = listOf(
            126 to 81, 126 to 180, 270 to 81, 270 to 180,
            126 to 279, 198 to 81, 198 to 180, 270 to 279, 110 to 40, 110 to 110, 250 to 40, 250 to 110, 157 to 84, 330 to 84,
        )

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} x{1}")
        fun cases(): List<Array<Any>> = listOf("en", "ru", "hi").flatMap { l -> listOf(1f, 1.3f).map { f -> arrayOf<Any>(l, f) } }
    }
}

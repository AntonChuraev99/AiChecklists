package com.antonchuraev.homesearchchecklist.widget.desk

import android.content.Context
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.util.SizeF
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
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A widget is composed for the cell the launcher shows it in, not for the step of the ladder below it. */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ru-w411dp-h923dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskWidgetCellTest {

    private fun size(w: Number, h: Number) = DpSize(w.toFloat().dp, h.toFloat().dp)

    @Test
    fun theStepOfACellIsComposedForTheCell_theOthersAsTheyAre() {
        val step = size(124, 170)
        assertEquals(step, deskStepOf(size(164, 180)))
        assertEquals(size(164, 180), deskDrawnSize(step, listOf(size(164, 180))))
        assertEquals(size(250, 170), deskDrawnSize(size(250, 170), listOf(size(164, 180))), "a step no cell shows")
        assertEquals(step, deskDrawnSize(step, emptyList()), "the launcher has not told")
        assertEquals(size(150, 175), deskDrawnSize(step, listOf(size(164, 175), size(150, 200))), "upright and on its side: what fits both")
        assertEquals(size(250, 170), deskStepOf(size(249.3, 169.6)), "Android forgives a dp of rounding")
        assertEquals(size(250, 170), deskDrawnSize(size(250, 170), listOf(size(249.3, 169.6))), "never smaller than the step")
    }

    @Test
    fun theLaunchersSizesAreRead() {
        val options = Bundle().apply { putParcelableArrayList("appWidgetSizes", arrayListOf(SizeF(164f, 180f), SizeF(300f, 90f))) }
        assertEquals(listOf(size(164, 180), size(300, 90)), deskWidgetCells(options))
        assertEquals(emptyList(), deskWidgetCells(Bundle()))
        assertEquals(emptyList(), deskWidgetCells(null as Bundle?))
    }

    /** With larger letters in the phone's settings the phrase is not smaller, while there is room for it. */
    @Test
    fun aLargerFontDoesNotMakeThePhraseSmaller() = runBlocking {
        val problems = mutableListOf<String>()
        listOf(DeskWidgetRenderTest.Case.Today, DeskWidgetRenderTest.Case.Week, DeskWidgetRenderTest.Case.Projects, DeskWidgetRenderTest.Case.Checklist, DeskWidgetRenderTest.Case.Progress).forEach { case ->
            listOf(341 to 86, 341 to 180, 341 to 274, 164 to 180, 164 to 274).forEach { (w, h) ->
                val (usual, large) = listOf(1f, 1.3f).map { scale -> views(case, w, h, scale).filterIsInstance<TextView>().maxOf { it.textSize } / DENSITY }
                if (large < usual - 0.6f) problems += "$case ${w}x$h: ${usual}dp, with large letters ${large}dp"
            }
        }
        assertEquals("", problems.joinToString("\n"))
    }

    /** That something is overdue is said beside the count at every font setting, at least with a number. */
    @Test
    fun whatIsOverdueIsSaidAtEveryFontSetting() = runBlocking {
        val problems = mutableListOf<String>()
        listOf(1f, 1.15f, 1.3f).forEach { scale ->
            listOf(126 to 81, 126 to 180, 164 to 86, 164 to 180, 164 to 274, 341 to 86, 341 to 180, 341 to 274).forEach { (w, h) ->
                val texts = views(DeskWidgetRenderTest.Case.ChecklistLong, w, h, scale).filterIsInstance<TextView>().map { it.text.toString() }
                if ("1" !in texts && "1 просрочено" !in texts) problems += "${w}x$h at $scale: $texts"
            }
        }
        assertEquals("", problems.joinToString("\n"))
    }

    /** The sun of the snapshot is round and so is the link: no picture is stretched, in a cell or in a step below it. */
    @Test
    fun noThingOfQuickCaptureIsStretched() = runBlocking {
        val problems = mutableListOf<String>()
        listOf(1f, 1.3f).forEach { scale ->
            listOf(164 to 180, 253 to 180, 341 to 86, 341 to 180, 341 to 274, 341 to 368).forEach { (w, h) ->
                listOf(true, false).forEach { exact ->
                    views(DeskWidgetRenderTest.Case.Capture, w, h, scale, exact).filterIsInstance<ImageView>().forEach { image ->
                        val bitmap = (image.drawable as? BitmapDrawable)?.bitmap ?: return@forEach
                        val stretch = image.width.toFloat() / bitmap.width / (image.height.toFloat() / bitmap.height)
                        if (abs(stretch - 1f) > 0.04f) problems += "${w}x$h at $scale, exact $exact: a picture is stretched by $stretch"
                    }
                }
            }
            val link = views(DeskWidgetRenderTest.Case.Capture, 341, 86, scale).filterIsInstance<TextView>().first { it.text.toString() == "Ссылка" }
            val round = generateSequence(link as View) { it.parent as? View }.first { it.hasOnClickListeners() }
            if (abs(round.width - round.height) > 2) problems += "at $scale the link is ${round.width}x${round.height}"
        }
        assertEquals("", problems.joinToString("\n"))
    }

    /** The system's cap on an update's bitmaps, with the two largest cells of a phone composed as they are. */
    @Test
    fun anUpdateWithRealCellsIsNotTooHeavy() = runBlocking {
        val cells = listOf(size(341, 680), size(680, 280))
        val cap = 6L * 1080 * 2424
        DeskWidgetRenderTest.Case.entries.forEach { case ->
            val bytes = DESK_WIDGET_SIZES.sumOf { step -> (RemoteViews::class.java.getMethod("estimateMemoryUsage").invoke(compose(case, step, cells, 1f)) as Number).toLong() }
            assertTrue(bytes < cap / 2, "$case: ${bytes / 1024} KB of bitmaps, the cap is ${cap / 1024} KB")
        }
    }

    private suspend fun compose(case: DeskWidgetRenderTest.Case, step: DpSize, cells: List<DpSize>, fontScale: Float): RemoteViews {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        Locale.setDefault(Locale.forLanguageTag("ru"))
        RuntimeEnvironment.setFontScale(fontScale)
        return GlanceRemoteViews().compose(ApplicationProvider.getApplicationContext(), step) {
            DeskWidgetContent(case.kind, case.target, case.data, DeskWidgetRenderTest.NOW, cells)
        }.remoteViews
    }

    private suspend fun views(case: DeskWidgetRenderTest.Case, w: Int, h: Int, fontScale: Float, exact: Boolean = true): List<View> {
        val views = compose(case, requireNotNull(deskStepOf(size(w, h))), if (exact) listOf(size(w, h)) else emptyList(), fontScale)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val parent = FrameLayout(context)
        parent.addView(views.apply(context, parent), ViewGroup.LayoutParams(-1, -1))
        val px = { dp: Int -> (dp * DENSITY).roundToInt() }
        parent.measure(View.MeasureSpec.makeMeasureSpec(px(w), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(px(h), View.MeasureSpec.EXACTLY))
        parent.layout(0, 0, px(w), px(h))
        return parent.all()
    }

    private fun View.all(): List<View> = listOf(this) + if (this is ViewGroup) (0 until childCount).flatMap { getChildAt(it).all() } else emptyList()

    private companion object {
        const val DENSITY = 2.625f
    }
}

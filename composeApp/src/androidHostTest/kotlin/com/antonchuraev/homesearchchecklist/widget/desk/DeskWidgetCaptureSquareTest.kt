package com.antonchuraev.homesearchchecklist.widget.desk

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.test.core.app.ApplicationProvider
import com.antonchuraev.aichecklists.R
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import kotlin.test.assertEquals

/** Quick capture on two launcher rows: its snapshot has a photo's proportions, not a strip's (owner, 2026-12-23). */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskWidgetCaptureSquareTest(private val lang: String, private val fontScale: Float) {

    @Test
    fun theSnapshotIsAPhotoAndTheOtherTwoAreEasyToTap() = runBlocking {
        Locale.setDefault(Locale.forLanguageTag(lang))
        RuntimeEnvironment.setQualifiers("$lang-w411dp-h891dp-xhdpi")
        RuntimeEnvironment.setFontScale(fontScale)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val problems = mutableListOf<String>()
        listOf(126 to 180, 128 to 189, 164 to 180, 198 to 180).forEach { (w, h) ->
            val view = inflate(context, w, h)
            val density = context.resources.displayMetrics.density
            fun thing(name: Int): Pair<Float, Float> {
                val label = view.labels().first { it.text.toString() == context.getString(name) }
                val target = generateSequence(label as View) { it.parent as? View }.first { it.hasOnClickListeners() }
                return target.width / density to target.height / density
            }
            val (photoW, photoH) = thing(R.string.desk_widget_photo)
            // Paper: 6dp at the sides and on top, a line for the name at the foot.
            val ratio = (photoW - 12f) / (photoH - 8f - 13.5f * fontScale * 1.33f)
            if (ratio !in 0.65f..1.95f) problems += "${w}x$h: the snapshot is ${photoW}x$photoH dp, its picture ${ratio}:1"
            listOf(R.string.desk_widget_pdf, R.string.desk_widget_link).map { thing(it) }.forEach { (tw, th) ->
                if (tw < 39.5f || th < 46f) problems += "${w}x$h: a target of ${tw}x$th dp"
            }
        }
        assertEquals("", problems.joinToString("\n"))
    }

    private suspend fun inflate(context: Context, w: Int, h: Int): View {
        val cell = DpSize(w.dp, h.dp)
        val case = DeskWidgetRenderTest.Case.Capture
        val views = GlanceRemoteViews().compose(context, checkNotNull(deskStepOf(cell))) {
            DeskWidgetContent(case.kind, case.target, case.data, case.now, listOf(cell))
        }.remoteViews
        val density = context.resources.displayMetrics.density
        val parent = FrameLayout(context)
        parent.addView(views.apply(context, parent), ViewGroup.LayoutParams(-1, -1))
        val exact = { dp: Int -> View.MeasureSpec.makeMeasureSpec((dp * density).toInt(), View.MeasureSpec.EXACTLY) }
        parent.measure(exact(w), exact(h))
        parent.layout(0, 0, parent.measuredWidth, parent.measuredHeight)
        return parent
    }

    private fun View.labels(): List<TextView> = when (this) {
        is ViewGroup -> (0 until childCount).flatMap { getChildAt(it).labels() }
        is TextView -> listOf(this)
        else -> emptyList()
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} x{1}")
        fun cases(): List<Array<Any>> = listOf("en", "ru", "hi").flatMap { l -> listOf(1f, 1.3f).map { f -> arrayOf<Any>(l, f) } }
    }
}

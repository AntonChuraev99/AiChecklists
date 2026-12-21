package com.antonchuraev.homesearchchecklist.widget.desk

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import java.util.TimeZone
import kotlin.test.assertEquals

/**
 * A launcher can apply every desk widget on Android 11 as well as on a new one. A `View` method called through
 * `RemoteViews` must be marked as remotable by that very version of Android, and `TextView.setGravity`, for one,
 * is only since 12; one unmarked call, and the launcher shows "Can't load widget" instead of the whole widget.
 */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [30, 34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskWidgetApplyTest(private val fontScale: Float) {

    @Test
    fun aLauncherAppliesEveryWidget() = runBlocking {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        Locale.setDefault(Locale.ENGLISH)
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-xhdpi")
        RuntimeEnvironment.setFontScale(fontScale)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val problems = mutableListOf<String>()
        DeskWidgetRenderTest.Case.entries.forEach { case ->
            DESK_WIDGET_SIZES.forEach { size ->
                val views = GlanceRemoteViews().compose(context, size) { DeskWidgetContent(case.kind, case.target, case.data, DeskWidgetRenderTest.NOW) }.remoteViews
                runCatching { views.apply(context, FrameLayout(context)) }
                    .onSuccess { if (it.shown() == 0) problems += "$case $size: nothing is shown" }
                    .onFailure { problems += "$case $size: ${generateSequence(it) { e -> e.cause }.last()}" }
            }
        }
        assertEquals("", problems.joinToString("\n"))
    }

    /** Texts and pictures; the smallest Quick capture is pictures alone. */
    private fun View.shown(): Int = when (this) {
        is ViewGroup -> (0 until childCount).sumOf { getChildAt(it).shown() }
        is TextView -> if (text.isNotEmpty()) 1 else 0
        is ImageView -> if (drawable != null) 1 else 0
        else -> 0
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "x{0}")
        fun cases(): List<Array<Any>> = listOf(arrayOf<Any>(1f), arrayOf<Any>(1.3f))
    }
}

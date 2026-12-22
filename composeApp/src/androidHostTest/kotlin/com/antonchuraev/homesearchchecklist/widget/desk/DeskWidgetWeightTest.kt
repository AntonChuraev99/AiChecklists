package com.antonchuraev.homesearchchecklist.widget.desk

import android.content.Context
import android.os.Parcel
import android.widget.RemoteViews
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.test.core.app.ApplicationProvider
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertTrue

/**
 * What one update of a desk widget weighs with every size in it. The system throws the update away when its
 * bitmaps exceed 6 bytes per screen pixel, and the binder does at about 1 MB of everything else.
 */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskWidgetWeightTest {

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h914dp-420dpi")
    fun fitsAFullHdPhone() = check(cap = 6L * 1080 * 2400)

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
    fun fitsASmallCheapPhone() = check(cap = 6L * 720 * 1600)

    private fun check(cap: Long) = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        heaviest.forEach { case ->
            var bitmaps = 0L
            var parcel = 0L
            DESK_WIDGET_SIZES.forEach { size ->
                val views = GlanceRemoteViews().compose(context, size) { DeskWidgetContent(case.kind, case.target, case.data, case.now) }.remoteViews
                val bytes = views.bitmapBytes()
                bitmaps += bytes
                parcel += (views.parcelBytes() - bytes).coerceAtLeast(0)
            }
            println("WEIGHT ${case.name} density=${context.resources.displayMetrics.density} bitmaps=${bitmaps / 1024}KB of ${cap / 1024}KB, views=${parcel / 1024}KB")
            assertTrue(bitmaps < cap / 2, "${case.name}: ${bitmaps / 1024} KB of bitmaps, the system's cap is ${cap / 1024} KB")
            assertTrue(parcel < 500 * 1024, "${case.name}: ${parcel / 1024} KB of views in one binder call")
        }
    }

    private val heaviest = listOf(
        DeskWidgetRenderTest.Case.Today, DeskWidgetRenderTest.Case.TodayClear, DeskWidgetRenderTest.Case.TodaySevenStars, DeskWidgetRenderTest.Case.Reminder,
        DeskWidgetRenderTest.Case.Week, DeskWidgetRenderTest.Case.WeekFree, DeskWidgetRenderTest.Case.Projects, DeskWidgetRenderTest.Case.Capture,
        DeskWidgetRenderTest.Case.Checklist, DeskWidgetRenderTest.Case.Progress, DeskWidgetRenderTest.Case.ProgressDone,
    ).also { cases -> require(cases.map { it.kind }.toSet() == DeskTileKind.entries.toSet()) { "every kind is weighed" } }

    /** The number AppWidgetServiceImpl compares with its cap; hidden API. */
    private fun RemoteViews.bitmapBytes(): Long =
        (RemoteViews::class.java.getMethod("estimateMemoryUsage").invoke(this) as Number).toLong()

    private fun RemoteViews.parcelBytes(): Long {
        val parcel = Parcel.obtain()
        writeToParcel(parcel, 0)
        return parcel.dataSize().toLong().also { parcel.recycle() }
    }
}

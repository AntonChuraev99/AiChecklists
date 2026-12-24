package com.antonchuraev.homesearchchecklist.widget.desk

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.os.Bundle
import android.os.Parcel
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.RemoteViews
import android.widget.TextView
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.runComposition
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowViewGroup
import java.io.File
import java.util.Locale
import java.util.TimeZone
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.suspendCoroutineUninterceptedOrReturn
import kotlin.test.assertEquals

/**
 * A resized widget looks like one placed at that size. A launcher does not start over when a widget changes: its
 * [AppWidgetHostView] applies the new `RemoteViews` to the views it already has wherever it takes them for the same.
 */
@OptIn(ExperimentalGlanceApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30, 34], shadows = [DeskWidgetResizeTest.RealHostView::class])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskWidgetResizeTest {

    /** Android's own code: Robolectric's shadow of the class has an `updateAppWidget` of its own. */
    @Implements(AppWidgetHostView::class)
    class RealHostView : ShadowViewGroup()

    private class Widget(private val case: DeskWidgetRenderTest.Case) : GlanceAppWidget() {
        override val sizeMode = SizeMode.Responsive(DESK_WIDGET_SIZES)
        override suspend fun provideGlance(context: Context, id: GlanceId) =
            provideContent { DeskWidgetContent(case.kind, case.target, case.data, case.now) }
    }

    @Test
    fun aResizedWidgetLooksLikeANewOne() = runBlocking {
        val context = context()
        val problems = mutableListOf<String>()
        DeskWidgetRenderTest.Case.entries.forEach { case ->
            // One widget goes round all the cells and back, as a user drags its edges.
            val host = host(context)
            var from = CELLS.first()
            var sent = case.sent(from)
            host.show(sent, from)
            (CELLS.drop(1) + CELLS.first() + CELLS.drop(1).reversed() + CELLS.first()).forEach { to ->
                // The launcher's own part first; since Android 12 it already has the views of every size.
                host.place(to)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) problems += host.unlike(new(sent, to), "$case $from -> $to")
                // Then the app's. Composed only now: Glance tells a layout from the last one it sent, not from all.
                sent = case.sent(to)
                host.show(sent, to)
                problems += host.unlike(new(sent, to), "$case $from -> $to, updated")
                from = to
            }
        }
        assertEquals("", problems.joinToString("\n"))
    }

    /** An update of the app changes what the widget says, not where it stands. */
    @Test
    fun anUpdatedWidgetLooksLikeANewOne() = runBlocking {
        val context = context()
        val problems = mutableListOf<String>()
        DeskWidgetRenderTest.Case.entries.groupBy { it.kind }.values.forEach { cases ->
            listOf(128 to 89, 180 to 210).forEach { cell ->
                val host = host(context)
                host.show(cases.first().sent(cell), cell)
                (cases + cases.reversed()).zipWithNext().forEach { (from, to) ->
                    val sent = to.sent(cell)
                    host.show(sent, cell)
                    problems += host.unlike(new(sent, cell), "$cell $from -> $to")
                }
            }
        }
        assertEquals("", problems.joinToString("\n"))
    }

    private fun context(): Context {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        Locale.setDefault(Locale.ENGLISH)
        RuntimeEnvironment.setQualifiers("en-w411dp-h891dp-xhdpi")
        RuntimeEnvironment.setFontScale(1.3f)
        return ApplicationProvider.getApplicationContext()
    }

    /** What the app sends for a widget of [cell]. Glance notes down the layouts it has just sent only after sending. */
    private suspend fun DeskWidgetRenderTest.Case.sent(cell: Pair<Int, Int>): RemoteViews =
        Widget(this).runComposition(ApplicationProvider.getApplicationContext(), WIDGET, options(cell)).map { it.also { noted() } }.first()

    /**
     * Returns once the session has noted down what it has sent: it takes this event only after that. A pause instead was
     * too short on a busy machine. The session is Glance's own and hidden; `runComposition` offers nothing to wait for.
     */
    private suspend fun noted() {
        val sessions = Class.forName("androidx.glance.appwidget.UnmanagedSessionReceiver").getDeclaredField("Companion").apply { isAccessible = true }.get(null)
        val session = requireNotNull(sessions.javaClass.getMethod("getSession", Int::class.java).apply { isAccessible = true }.invoke(sessions, WIDGET_ID)) { "no session" }
        val waitForReady = session.javaClass.getMethod("waitForReady", Continuation::class.java).apply { isAccessible = true }
        (suspendCoroutineUninterceptedOrReturn<Any?> { waitForReady.invoke(session, it) } as Job).join()
    }

    /** A widget placed at [cell] right with [views]. */
    private fun new(views: RemoteViews, cell: Pair<Int, Int>): Bitmap =
        host(ApplicationProvider.getApplicationContext()).also { it.show(views, cell) }.picture()

    /** What is wrong here, if this does not look like [expected]. */
    private fun View.unlike(expected: Bitmap, where: String): List<String> {
        if (texts().isEmpty() && drawings() == 0) return listOf("$where: nothing is shown")
        val shown = picture()
        if (shown.sameAs(expected)) return emptyList()
        System.getenv("DESK_WIDGET_SHOTS")?.let { dir ->
            File(dir, "z_${Build.VERSION.SDK_INT}_${where.filter { it.isLetterOrDigit() || it in " ,-" }}.png").outputStream().use { shown.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return listOf("$where: ${texts()}")
    }

    private fun options(cell: Pair<Int, Int>) = Bundle().apply {
        val (w, h) = cell
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, w)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, w)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, h)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, h)
    }

    private fun host(context: Context) = AppWidgetHostView(context).apply {
        val info = AppWidgetProviderInfo().apply { provider = ComponentName(context.packageName, DeskTodayWidgetReceiver::class.java.name) }
        // Filled in by the system, and hidden: the view reads its label and its app from here.
        AppWidgetProviderInfo::class.java.getField("providerInfo").set(info, ActivityInfo().apply { applicationInfo = context.applicationInfo; packageName = context.packageName; name = info.provider.className })
        setAppWidget(1, info)
        setPadding(0, 0, 0, 0)
    }

    private fun AppWidgetHostView.show(views: RemoteViews, cell: Pair<Int, Int>) {
        if (width == 0) place(cell)
        updateAppWidget(views.sent())
        place(cell)
    }

    /** As it comes to the launcher; views nested too deep do not. */
    private fun RemoteViews.sent(): RemoteViews {
        val parcel = Parcel.obtain()
        writeToParcel(parcel, 0)
        parcel.setDataPosition(0)
        return RemoteViews.CREATOR.createFromParcel(parcel).also { parcel.recycle() }
    }

    private fun View.place(cell: Pair<Int, Int>) {
        val density = resources.displayMetrics.density
        val (w, h) = (cell.first * density).toInt() to (cell.second * density).toInt()
        repeat(2) {
            forceLayout()
            measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            layout(0, 0, w, h)
        }
    }

    private fun View.picture(): Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { draw(Canvas(it)) }

    private fun View.texts(): List<String> = when (this) {
        is ViewGroup -> (0 until childCount).flatMap { getChildAt(it).texts() }
        is TextView -> listOf("$text ${width}x$height")
        else -> emptyList()
    }

    private fun View.drawings(): Int = when (this) {
        is ViewGroup -> (0 until childCount).sumOf { getChildAt(it).drawings() }
        is ImageView -> if (drawable != null) 1 else 0
        else -> 0
    }

    companion object {
        private const val WIDGET_ID = -7

        /** One id for all updates: by it Glance remembers which layouts the widget has already had. */
        private val WIDGET = Class.forName("androidx.glance.appwidget.AppWidgetId").getConstructor(Int::class.java).newInstance(WIDGET_ID) as GlanceId

        /** Two and four columns, one and two lines. */
        private val CELLS = listOf(128 to 89, 270 to 89, 270 to 189, 180 to 210)
    }
}

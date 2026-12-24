package com.antonchuraev.homesearchchecklist.widget.desk

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.test.core.app.ApplicationProvider
import com.antonchuraev.aichecklists.R
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.test.assertEquals

/** The static layouts a launcher inflates by itself: the picker previews and the first frame. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskWidgetPreviewTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun staticGroundsAreTheTilesOwn() {
        val expected = mapOf(
            R.color.desk_tile_today to AppTilePalette.Blue,
            R.color.desk_tile_next_reminder to AppTilePalette.Peach,
            R.color.desk_tile_week_ahead to AppTilePalette.Lilac,
            R.color.desk_tile_projects to AppTilePalette.Amber,
            R.color.desk_tile_quick_capture to AppTilePalette.Graphite,
            R.color.desk_tile_checklist to AppTilePalette.Green,
            R.color.desk_tile_progress to AppTilePalette.Pink,
        )
        expected.forEach { (res, colors) ->
            val argb = colors.ground.let { c -> android.graphics.Color.argb(c.alpha, c.red, c.green, c.blue) }
            assertEquals(argb, context.getColor(res), context.resources.getResourceEntryName(res))
        }
    }

    /** RemoteViews refuses a view class it does not know, and then the picker shows nothing. */
    @Test
    fun launcherCanInflateThem() {
        listOf(
            Triple(R.layout.desk_widget_preview_today, 270, 180), Triple(R.layout.desk_widget_preview_next_reminder, 126, 180),
            Triple(R.layout.desk_widget_preview_checklist, 126, 180), Triple(R.layout.desk_widget_preview_progress, 126, 81),
            Triple(R.layout.desk_widget_preview_projects, 126, 81), Triple(R.layout.desk_widget_preview_week_ahead, 270, 81),
            Triple(R.layout.desk_widget_preview_quick_capture, 270, 81), Triple(R.layout.desk_widget_loading_today, 270, 180),
            Triple(R.layout.desk_widget_loading_next_reminder, 126, 180), Triple(R.layout.desk_widget_loading_week_ahead, 270, 81),
            Triple(R.layout.desk_widget_loading_projects, 126, 81), Triple(R.layout.desk_widget_loading_quick_capture, 270, 81),
            Triple(R.layout.desk_widget_loading_list, 126, 180),
        ).forEach { (layout, w, h) ->
            val parent = FrameLayout(context)
            parent.addView(RemoteViews(context.packageName, layout).apply(context, parent), FrameLayout.LayoutParams(-1, -1))
            val exact = { dp: Int -> View.MeasureSpec.makeMeasureSpec(dp * 2, View.MeasureSpec.EXACTLY) }
            parent.measure(exact(w), exact(h))
            parent.layout(0, 0, w * 2, h * 2)
            System.getenv("DESK_WIDGET_SHOTS")?.let { dir ->
                val bitmap = Bitmap.createBitmap(w * 2, h * 2, Bitmap.Config.ARGB_8888)
                parent.draw(Canvas(bitmap))
                File(dir, "static_${context.resources.getResourceEntryName(layout)}.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }
}

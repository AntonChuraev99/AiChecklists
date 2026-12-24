package com.antonchuraev.homesearchchecklist.widget.desk

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTileColors
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskWeekDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.drawDeskBricks
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.drawDeskFolder
import kotlin.math.min
import kotlin.math.roundToInt

// The drawn things of the launcher widgets as bitmaps: the same DrawScope functions the Home tiles use
// (DeskObjectDrawing.kt), at the size they are shown. Every size of DESK_WIDGET_SIZES carries its own, and
// they all travel in one RemoteViews, so the larger the picture, the fewer pixels a dp of it gets
// (DeskWidgetWeightTest). The shapes are plain and large there; every text on them is native and sharp.

private const val LARGE_AREA_DP = 8_000f
private const val LARGE_SCALE = 2f
private const val HUGE_AREA_DP = 24_000f
private const val HUGE_SCALE = 1.5f

/** Pixels per dp for a [widthDp] × [heightDp] picture on a screen of [density]. */
fun deskBitmapScale(widthDp: Float, heightDp: Float, density: Float): Float =
    when {
        widthDp * heightDp > HUGE_AREA_DP -> min(density, HUGE_SCALE)
        widthDp * heightDp > LARGE_AREA_DP -> min(density, LARGE_SCALE)
        else -> density
    }

/** Draws [block] into a new bitmap of [widthDp] × [heightDp]. */
fun deskBitmap(context: Context, widthDp: Float, heightDp: Float, block: DrawScope.() -> Unit): Bitmap {
    val scale = deskBitmapScale(widthDp, heightDp, context.resources.displayMetrics.density)
    val image = ImageBitmap((widthDp * scale).roundToInt().coerceAtLeast(1), (heightDp * scale).roundToInt().coerceAtLeast(1))
    val size = Size(image.width.toFloat(), image.height.toFloat())
    CanvasDrawScope().draw(Density(scale), LayoutDirection.Ltr, Canvas(image), size, block)
    return image.asAndroidBitmap()
}

/** Seven columns of bricks side by side, one per day of [days]. */
fun DrawScope.drawWeekBricks(colors: AppTileColors, days: List<DeskWeekDay>) {
    val column = size.width / days.size
    val brick = (column / density * 0.78f).dp
    days.forEachIndexed { i, day ->
        translate(left = column * i) {
            inset(0f, 0f, size.width - column, 0f) { drawDeskBricks(colors, day.count, day.isToday, brick) }
        }
    }
}

/** Folders one over another, a step apart, on a panel with rounded lower corners. */
fun DrawScope.drawFolderRows(colors: AppTileColors, fractions: List<Float>) {
    val step = size.height / fractions.size
    val r = CornerRadius(16.dp.toPx())
    val panel = Path().apply {
        addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius.Zero, CornerRadius.Zero, r, r))
    }
    clipPath(panel) {
        fractions.forEachIndexed { i, fraction ->
            translate(top = step * i) {
                inset(0f, 0f, 0f, size.height - step) { drawDeskFolder(colors, fraction, tab = i) }
            }
        }
    }
}

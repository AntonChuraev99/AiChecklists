package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTileColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.DeskAiShape
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.deskAiCalendarText
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.deskAiShapes
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.drawDeskAiShape
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.drawMonth
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.drawWeek
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.drawnFor

// The desk's own drawing of an AI widget's object, for surfaces outside this module: the phone widget draws it into
// a bitmap. Such a box may be lower and narrower than any desk tile, so there the whole drawing gets smaller. And a
// bitmap cuts what reaches past its edges, where a tile on the desk has its padding for it.

/** The smallest box the objects are drawn for, in dp. */
private const val MIN_W = 124f
private const val MIN_H = 90f

private fun shrink(w: Float, h: Float): Float = minOf(1f, w / MIN_W, h / MIN_H)

/** How shapes made for a box go into it whole: `[scale]` times their place, then [dx], [dy]; in dp. */
private class Fit(val scale: Float, val dx: Float, val dy: Float)

private fun fit(shapes: List<DeskAiShape>, w: Float, h: Float): Fit {
    val left = minOf(0f, shapes.minOfOrNull { it.x } ?: 0f)
    val top = minOf(0f, shapes.minOfOrNull { it.y } ?: 0f)
    val right = maxOf(w, shapes.maxOfOrNull { it.x + it.w } ?: w)
    val bottom = maxOf(h, shapes.maxOfOrNull { it.y + it.h } ?: h)
    val scale = minOf(w / (right - left), h / (bottom - top))
    return Fit(scale, (w - (right + left) * scale) / 2, h - bottom * scale)
}

/** The object of [recipe] with the numbers of [content], whole inside this scope. */
fun DrawScope.drawDeskAiObject(recipe: DeskAiRecipe, content: DeskAiContent.Ready, colors: AppTileColors) {
    val w = size.width / density
    val h = size.height / density
    val k = shrink(w, h)
    if (k <= 0f) return
    val drawn = recipe.tileObject.drawnFor(recipe.measure, content.drawing, hasTotal = content.total != null || content.goal != null)
    val shapes = deskAiShapes(drawn, content.drawing, colors, w / k, h / k)
    val fit = fit(shapes, w / k, h / k)
    val unit = k * density
    withTransform({
        translate(fit.dx * unit, fit.dy * unit)
        scale(fit.scale * k, fit.scale * k, pivot = Offset.Zero)
    }) { shapes.forEach { drawDeskAiShape(it) } }
}

/** The marks of a week or a month as on the desk's sheet; a smaller box gets all of it smaller. Rows draw nothing. */
fun DrawScope.drawDeskAiDays(sheet: DeskAiSheetData, colors: AppTileColors) {
    val low = if (sheet is DeskAiSheetData.Month) size.height / density / MONTH_MIN_H else 1f
    val k = minOf(1f, size.width / density / DAYS_MIN_W, low)
    if (k <= 0f) return
    // The box as it is before the scale: wider and higher than the scope.
    val right = size.width - size.width / k
    val bottom = size.height - size.height / k
    withTransform({
        scale(k, k, pivot = Offset.Zero)
        inset(0f, 0f, right, bottom)
    }) {
        when (sheet) {
            is DeskAiSheetData.Week -> drawWeek(sheet.days, colors)
            is DeskAiSheetData.Month -> drawMonth(sheet.days, colors)
            is DeskAiSheetData.Rows -> Unit
        }
    }
}

/** The smallest sheet the marks are drawn for, in dp. */
private const val DAYS_MIN_W = 138f
private const val MONTH_MIN_H = 62f

/**
 * Where a countdown's words stand on its calendar, in dp of the box.
 *
 * @property monthCenterY / [dayCenterY] the middle of the line, both around [centerX].
 * @property width what a word may take.
 */
class DeskAiCalendarWords(
    val centerX: Float,
    val monthCenterY: Float,
    val monthSize: Float,
    val dayCenterY: Float,
    val daySize: Float,
    val width: Float,
)

/** For a box of [w] × [h] dp that [drawDeskAiObject] fills with a calendar. */
fun deskAiCalendarWords(w: Float, h: Float): DeskAiCalendarWords {
    val k = shrink(w, h).coerceAtLeast(0.01f)
    val text = deskAiCalendarText(w / k, h / k)
    // The colours do not matter for the place.
    val fit = fit(deskAiShapes(DeskAiObject.Calendar, DeskAiDrawing(done = 0), AppTilePalette.Blue, w / k, h / k), w / k, h / k)
    val scale = fit.scale * k
    return DeskAiCalendarWords(
        centerX = (text.centerX * fit.scale + fit.dx) * k,
        monthCenterY = ((text.monthY - MONTH_SIZE * 0.36f) * fit.scale + fit.dy) * k,
        monthSize = minOf(MONTH_SIZE, text.monthY * 0.5f) * scale,
        dayCenterY = (text.dayY * fit.scale + fit.dy) * k,
        daySize = text.daySize * scale,
        width = text.width * scale,
    )
}

private const val MONTH_SIZE = 14f

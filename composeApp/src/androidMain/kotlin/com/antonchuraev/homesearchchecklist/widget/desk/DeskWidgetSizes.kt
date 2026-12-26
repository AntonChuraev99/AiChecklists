package com.antonchuraev.homesearchchecklist.widget.desk

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import kotlin.math.ceil
import kotlin.math.pow

// The size ladder of the desk launcher widgets (R6): which composition a size gets and how much fits in it.
// Pure functions of dp and the font scale, so the ladder is tested without a launcher.

/**
 * How tall a widget is, in what it can hold.
 *
 * @property minDp the smallest height of the step; a taller widget stretches its composition up to the next one.
 */
enum class DeskWidgetHeight(val minDp: Float) {
    /** One line. */
    Line(0f),

    /** One launcher row (~80dp): a phrase, a caption and an object beside them. */
    Low(72f),

    /** Two short rows (small phones, landscape). */
    Short(110f),

    /** Two launcher rows (~180dp): the size the tiles are designed for. */
    Tall(170f),

    /** Three rows (~280dp). */
    Taller(250f),

    /** Four rows (~380dp). */
    Tallest(360f),
}

/** How wide a widget is: two, three or four launcher columns. */
enum class DeskWidgetWidth(val minDp: Float) { Narrow(0f), Mid(180f), Wide(250f) }

fun deskWidgetHeight(heightDp: Float): DeskWidgetHeight = DeskWidgetHeight.entries.last { heightDp >= it.minDp }

fun deskWidgetWidth(widthDp: Float): DeskWidgetWidth = DeskWidgetWidth.entries.last { widthDp >= it.minDp }

/** From here two columns by one line hold the words and a drawn thing or a button beside them. */
const val DESK_PAIR_MIN_DP = 124f

/**
 * No letters on a widget are smaller than a launcher's icon captions, whatever the font setting: a word that does
 * not fit at this size takes a second line, gives way to a shorter one or goes; the pictures give way before it.
 */
const val MIN_READABLE_SP = 11f

/**
 * The sizes a desk widget is composed at; the launcher shows the largest one that fits. `RemoteViews` takes
 * 16 at most. Three columns by one line or by four rows fall back to a neighbour, which stretches well.
 */
val DESK_WIDGET_SIZES: Set<DpSize> = buildSet {
    listOf(40, 72, 110).forEach { add(DpSize(110.dp, it.dp)) }
    // Two columns as phones really give them (126 to 157dp): room for the words and a thing beside them.
    listOf(72, 170, 250, 360).forEach { add(DpSize(DESK_PAIR_MIN_DP.dp, it.dp)) }
    listOf(72, 170, 250).forEach { add(DpSize(180.dp, it.dp)) }
    listOf(40, 72, 110, 170, 250, 360).forEach { add(DpSize(250.dp, it.dp)) }
}

/** The step the launcher shows in [cell], by Android's own rule: the nearest one that fits, a dp of rounding forgiven. */
fun deskStepOf(cell: DpSize): DpSize? {
    val (w, h) = cell.width.value to cell.height.value
    return DESK_WIDGET_SIZES
        .filter { it.width.value < ceil(w) + 1 && it.height.value < ceil(h) + 1 }
        .minByOrNull { (w - it.width.value).pow(2) + (h - it.height.value).pow(2) }
}

/**
 * The size [step] is composed for. A cell is up to 100dp larger than its step (a Pixel's 2×2 is 164×180 and shows the
 * step of 124×170): composed for the step alone, names are cut and pictures stretched beside empty places. So the step
 * that one of [cells] shows is composed for that cell, the smallest of them if there are more; the others wait for a
 * resize as they are.
 */
fun deskDrawnSize(step: DpSize, cells: List<DpSize>): DpSize {
    val shown = cells.filter { deskStepOf(it) == step }.ifEmpty { return step }
    return DpSize(maxOf(step.width, shown.minOf { it.width }), maxOf(step.height, shown.minOf { it.height }))
}

/**
 * The size the picture in the system's "Add to home screen" dialog is composed at: the step a phone's launcher
 * will show once [kind] is placed. The dialog draws the picture in the provider's target cells and the launcher
 * places the widget there, whatever size was chosen in the app, so the picture follows the cells, not the choice.
 * Those cells are the kind's default size (`DeskPinPreviewTest` holds it to the provider XML).
 */
fun deskPinPreviewSize(kind: DeskTileKind): DpSize {
    val width = if (kind.defaultSize.cols > 2) 270.dp else 126.dp
    val height = if (kind.defaultSize.rows > 1) 180.dp else 81.dp
    return DESK_WIDGET_SIZES.filter { it.width <= width && it.height <= height }.maxBy { it.width.value * it.height.value }
}

/** "4 left today" and the day's arc over the Today widget's rows. */
const val TODAY_HEAD_DP = 44f

/**
 * How tall the app draws the Today widget with [rows] things on it: no taller than they need, up to [maxDp]. A widget
 * with nothing to tick shows its arc in full height. For three columns and wider.
 */
fun deskTodayPictureDp(rows: Int, fontScale: Float, maxDp: Float): Float {
    if (rows == 0) return maxDp
    val row = if (fontScale <= 1.05f) deskTwoLineRowDp(fontScale, ROW_TITLE_LARGE_SP, ROW_META_LARGE_SP) else deskTwoLineRowDp(fontScale)
    // Under the head, inside the tile's 8dp sides; a dp of rounding keeps the last row whole.
    return (16f + TODAY_HEAD_DP + rows * row + 1f).coerceIn(DeskWidgetHeight.Short.minDp, maxDp)
}

/**
 * Whole rows in a panel.
 *
 * @property rows rows to draw.
 * @property more whether an "N more" line stands under them.
 * @property spare how many more rows of the same height the panel has room for.
 */
data class DeskRowPlan(val rows: Int, val more: Boolean, val spare: Int)

/**
 * How many of [count] rows of at least [rowDp] fit [spaceDp]: whole rows only. The "N more" line ([moreDp])
 * may push out the third row or a later one, never one of the first two: the phrase above already counts
 * everything.
 */
fun deskRowPlan(spaceDp: Float, count: Int, rowDp: Float, moreDp: Float): DeskRowPlan {
    val fit = (spaceDp / rowDp).toInt().coerceIn(0, DESK_MAX_ROWS)
    if (count <= fit) return DeskRowPlan(count, more = false, spare = fit - count)
    val beside = ((spaceDp - moreDp) / rowDp).toInt().coerceIn(0, DESK_MAX_ROWS)
    return if (beside > 0 && (beside == fit || fit >= 3)) DeskRowPlan(beside, more = true, spare = 0) else DeskRowPlan(fit, more = false, spare = 0)
}

/**
 * [deskRowPlan] for a list that starts with [late] taller rows of [lateDp]: as many whole rows, late ones first,
 * as fit [spaceDp].
 */
fun deskLateRowPlan(spaceDp: Float, count: Int, late: Int, rowDp: Float, lateDp: Float, moreDp: Float): DeskRowPlan {
    for (k in minOf(late, DESK_MAX_ROWS) downTo 1) {
        val plan = deskRowPlan(spaceDp - k * (lateDp - rowDp), count, rowDp, moreDp)
        // With fewer than all late rows on it, the next row would be a late one, and it has not fitted.
        if (plan.rows >= k) return if (k == late || plan.rows == k) plan else DeskRowPlan(k, more = spaceDp - k * lateDp >= moreDp, spare = 0)
    }
    return deskRowPlan(spaceDp, count, rowDp, moreDp)
}

/** Height of one line of text in a widget, font padding included. */
fun deskLineDp(sp: Float, fontScale: Float): Float = sp * fontScale * LINE_RATIO

/** A row with a title and, under it, a caption. Never under 48dp, the smallest thing to tap. */
fun deskTwoLineRowDp(fontScale: Float, titleSp: Float = ROW_TITLE_SP, metaSp: Float = ROW_META_SP): Float =
    maxOf(DESK_ROW_HEIGHT_DP, deskLineDp(titleSp, fontScale) + deskLineDp(metaSp, fontScale) + 6f)

/** A list's row: a title alone. */
fun deskOneLineRowDp(fontScale: Float): Float = maxOf(PAD_ROW_DP, deskLineDp(ROW_TITLE_SP, fontScale) + 10f)

/**
 * The largest size of [text] between [minSp] and [maxSp] that fits [widthDp] in one line. [measure] gives a
 * text's width at a size in dp, font scale 1.
 */
fun deskFitSp(text: String, widthDp: Float, maxSp: Float, minSp: Float, fontScale: Float, measure: (String, Float) -> Float): Float {
    val full = measure(text, maxSp) * fontScale
    if (full <= widthDp) return maxSp
    return (maxSp * widthDp / full).coerceAtLeast(minSp)
}

const val ROW_TITLE_SP = 14.5f
const val ROW_META_SP = 12.5f

/** The mockup's own row, for the default font setting; a larger setting starts from the smaller pair and grows. */
const val ROW_TITLE_LARGE_SP = 18f
const val ROW_META_LARGE_SP = 15.5f

/** A list's row when an overdue one with its date stands over it: a line of text and a ring, no blank. */
const val PAD_TIGHT_ROW_DP = 36f

/** A list pad's row: two of them stand under the name and the count on a 2×2 widget. */
private const val PAD_ROW_DP = 41f

private const val LINE_RATIO = 1.33f

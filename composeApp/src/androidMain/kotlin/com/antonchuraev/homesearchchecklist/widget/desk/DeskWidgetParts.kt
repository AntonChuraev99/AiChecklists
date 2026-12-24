package com.antonchuraev.homesearchchecklist.widget.desk

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import android.icu.text.SimpleDateFormat
import android.os.Build
import android.text.format.DateFormat
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.RowScope
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.layout.wrapContentSize
import androidx.glance.text.FontWeight
import androidx.glance.text.TextAlign
import androidx.glance.unit.ColorProvider
import com.antonchuraev.aichecklists.R
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTileColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.widget.ToggleItemActivity
import com.antonchuraev.homesearchchecklist.widget.actions.OpenChecklistAction
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import java.util.Date
import java.util.Locale
import kotlin.random.Random
import kotlin.time.Instant

// The pieces every desk launcher widget is built of (R6 colour tiles): a coloured field, a big phrase, a
// paper panel with rows, a check ring, a round cream button, a drawn thing. Colours are the tile's own
// constants (AppTilePalette), the same in light and dark and with any wallpaper.

/**
 * What the current size allows: the widget's step on the ladder and the user's font scale.
 *
 * @param dpOf sp to dp; from Android 14 a large font setting does not grow every size alike.
 */
internal class DeskWidgetFrame(
    val widthDp: Float,
    val heightDp: Float,
    val fontScale: Float,
    private val dpOf: (Float) -> Float = { it * fontScale },
) {
    val height: DeskWidgetHeight = deskWidgetHeight(heightDp)
    val width: DeskWidgetWidth = deskWidgetWidth(widthDp)

    /**
     * The phrase grows with the font setting up to 1.15; it is big enough already. Counted in dp: Android 14 grows
     * large letters less than small ones, and an sp divided by the whole setting stood smaller than at the default one.
     */
    private fun capped(maxSp: Float): Float =
        generateSequence(maxSp) { it - 0.25f }.first { it <= MIN_READABLE_SP || dpOf(it) <= maxSp * fontScale.coerceAtMost(PHRASE_FONT_SCALE_MAX) + 0.01f }.coerceAtLeast(MIN_READABLE_SP)

    /** What [sp] comes to at the font setting. */
    fun dp(sp: Float): Float = dpOf(sp)

    /** How much [sp] grows with the font setting. */
    private fun growth(sp: Float): Float = dpOf(sp) / sp

    /** The width of [text] in bold at [sp], in dp. */
    fun width(text: String, sp: Float): Float = boldTextWidth(text, sp) * growth(sp)

    /** The largest size of [text] in one line of [widthDp], down to [MIN_READABLE_SP], at which it may still be too wide: see [fitSp]. */
    fun phraseSp(text: String, widthDp: Float, maxSp: Float): Float =
        capped(maxSp).let { max -> generateSequence(deskFitSp(text, widthDp, max, MIN_READABLE_SP, growth(max), ::boldTextWidth)) { it - 0.25f } }
            .firstOrNull { it <= MIN_READABLE_SP || fits(text, it, widthDp) }?.coerceAtLeast(MIN_READABLE_SP) ?: MIN_READABLE_SP

    /** [phraseSp], or `null` when no readable size stands whole. */
    fun fitSp(text: String, widthDp: Float, maxSp: Float): Float? = phraseSp(text, widthDp, maxSp).takeIf { fits(text, it, widthDp + 1f) }

    /** How wide a [Phrase] stands in [widthDp]. */
    fun phraseRoom(text: String, widthDp: Float, maxSp: Float): Float = fitSp(text, widthDp, maxSp)?.let { width(text, it) } ?: widthDp

    /** The narrowest column that holds [text] in two lines of [sp]. */
    fun twoLineWidth(text: String, sp: Float): Float {
        val words = text.split(' ')
        return (1..words.size).minOf { cut ->
            listOf(words.take(cut), words.drop(cut)).maxOf { width(it.joinToString(" "), sp) }
        }
    }

    /** What an [AlertChip] says in [roomDp], its own ends included: [text], or its number alone; `null` = there is no room for it. */
    fun chip(text: String, roomDp: Float, maxSp: Float = 12f): DeskChip? {
        val inner = roomDp - 2 * CHIP_SIDE_DP
        val number = text.filter { it.isDigit() }
        return fitSp(text, inner, maxSp)?.let { DeskChip(text, it) }
            ?: number.takeIf { it.isNotEmpty() }?.let { fitSp(it, inner, maxSp) }?.let { DeskChip(number, it, spoken = text) }
    }

    /** The size at which [text] is [dp] tall whatever the font setting, or as large as [widthDp] lets it be. */
    fun tallSp(text: String, widthDp: Float, dp: Float): Float =
        generateSequence(dp) { it - 0.25f }.first { it <= MIN_READABLE_SP || (dpOf(it) <= dp && fits(text, it, widthDp)) }

    /** For a text of several lines: its longest word stays in one piece. */
    fun wordsSp(text: String, widthDp: Float, maxSp: Float): Float = text.split(' ').minOf { phraseSp(it, widthDp, maxSp) }

    fun fits(text: String, sp: Float, widthDp: Float): Boolean = width(text, sp) <= widthDp

    fun line(sp: Float): Float = if (sp <= 0f) 0f else deskLineDp(sp, growth(sp))

    /** The line a [Phrase] of at most [maxSp] takes: it does not grow with the font setting all the way. */
    fun phraseLine(maxSp: Float): Float = line(capped(maxSp))

    /** How wide a [Phrase] of at most [maxSp] stands when nothing presses it. */
    fun phraseWidth(text: String, maxSp: Float): Float = width(text, phraseSp(text, Float.MAX_VALUE, maxSp))

    /** Whether [text] stands whole in [lines] lines of [widthDp]. */
    fun wraps(text: String, sp: Float, widthDp: Float, lines: Int): Boolean {
        var used = 1
        var line = ""
        text.split(' ').forEach { word ->
            if (!fits(word, sp, widthDp)) return false
            val longer = if (line.isEmpty()) word else "$line $word"
            if (fits(longer, sp, widthDp)) line = longer else { used++; line = word }
        }
        return used <= lines
    }

    /** The lines of [text] up to [lines] of them that Android fills without cutting a word in two: a word wider than its line ends in dots there. */
    fun wholeLines(text: String, sp: Float, widthDp: Float, lines: Int): Int {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            textSize = dpOf(sp) * MEASURE_SCALE
        }
        val fits = { said: String -> paint.measureText(said) / MEASURE_SCALE <= widthDp }
        var used = 1
        var line = ""
        text.split(' ').forEach { word ->
            val longer = if (line.isEmpty()) word else "$line $word"
            if (fits(longer)) line = longer else { if (line.isNotEmpty()) used++; line = word }
            if (!fits(word)) return used.coerceAtMost(lines)
        }
        return lines
    }

    /** The size at which a row's [date] stands whole on two columns; `null` = the usual one does. */
    fun rowDateSp(date: String, large: Boolean): Float? {
        val room = widthDp - if (widthDp < DESK_PAIR_MIN_DP) ROW_ASIDE_TIGHT_DP else ROW_ASIDE_DP
        return if (fits(date, if (large) ROW_META_LARGE_SP else ROW_META_SP, room)) null else phraseSp(date, room, ROW_META_SP)
    }

    /** The size at which [text] stands whole in [lines] lines of [widthDp], its words in one piece. */
    fun wrapSp(text: String, widthDp: Float, maxSp: Float, lines: Int): Float {
        return generateSequence(capped(maxSp)) { it - 0.5f }.takeWhile { it >= MIN_READABLE_SP }.firstOrNull { wraps(text, it, widthDp, lines) } ?: MIN_READABLE_SP
    }

    /** [large] is the mockup's size at the default font setting; from a larger setting [base] grows, never to less than that. */
    fun sp(base: Float, large: Float): Float =
        if (fontScale <= 1.05f) large else generateSequence(base) { it + 0.25f }.first { it >= large || dpOf(it) >= large }
}

private const val PHRASE_FONT_SCALE_MAX = 1.15f

/** What stands beside a row's text on two columns: the panel's margins, the ring and the end padding. */
private const val ROW_ASIDE_DP = 57f
private const val ROW_ASIDE_TIGHT_DP = 44f

private const val CHIP_SIDE_DP = 6f

/** What an [AlertChip] says; [spoken] when that is less than TalkBack should. */
internal class DeskChip(val text: String, val sp: Float, val spoken: String? = null)

/** Width of [text] in bold at [sp] and font scale 1, in dp, with a hair of room for the launcher's own rounding. */
internal fun boldTextWidth(text: String, sp: Float): Float {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
        textSize = sp * MEASURE_SCALE
    }
    return paint.measureText(text) / MEASURE_SCALE * 1.02f + 1f
}

private const val MEASURE_SCALE = 4f

/** The sizes the launcher shows the widget at; empty when they are not known. */
internal val LocalDeskCells = compositionLocalOf { emptyList<DpSize>() }

/** The size to compose for: the launcher's own where it is known, else the step's. */
@Composable
private fun deskSize(): DpSize = deskDrawnSize(LocalSize.current, LocalDeskCells.current)

@Composable
internal fun rememberFrame(): DeskWidgetFrame {
    val size = deskSize()
    val context = LocalContext.current
    val fontScale = context.resources.configuration.fontScale
    return remember(size, fontScale) { DeskWidgetFrame(size.width.value, size.height.value, fontScale) { spToDp(context, it) } }
}

internal fun Color.glance(): ColorProvider = ColorProvider(this)

/** A tinted shape behind the content: rounded on every API level, unlike `cornerRadius()`. */
internal fun GlanceModifier.shape(@DrawableRes shape: Int, color: Color): GlanceModifier =
    background(ImageProvider(shape), ContentScale.FillBounds, ColorFilter.tint(color.glance()))

/**
 * [content] in views of its own: a launcher never puts it into the views of another size or of an earlier update.
 *
 * It would: on a resize or an update it applies the new `RemoteViews` to the views it has wherever the layouts match,
 * and Glance gives all sizes of one update the same root layout. But Glance sets a padding, a width, a height or a
 * background only where there is a modifier for it, so a reused view keeps the ones it had. Rows that got the padding
 * of a panel had no height left, and Today lost them when it was made smaller. Views under an id the launcher
 * has not seen are inflated anew. Before Android 12 there are no such ids, and embedded views are always new.
 */
@Composable
internal fun Anew(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val views = RemoteViews(context.packageName, R.layout.desk_widget_root)
    var container = R.id.desk_widget_root
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        // Below every resource id. Random, as the launcher may still show what an earlier process sent.
        container = Random.nextInt(1, 0x00FFFFFF)
        // One level down: Glance copies [views], and a copy of `RemoteViews` loses an id of its own.
        views.removeAllViews(R.id.desk_widget_root)
        views.addStableView(R.id.desk_widget_root, RemoteViews(context.packageName, R.layout.desk_widget_root, container), 0)
    }
    AndroidRemoteViews(views, container, GlanceModifier.fillMaxSize(), content)
}

/** The tile's field; a tap on it is [onClick]. */
@Composable
internal fun Field(
    colors: AppTileColors,
    onClick: Action,
    horizontal: Dp,
    top: Dp,
    bottom: Dp = top,
    centered: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .shape(R.drawable.desk_tile_shape, colors.ground)
            .padding(start = horizontal, end = horizontal, top = top, bottom = bottom)
            .clickable(onClick),
        verticalAlignment = if (centered) Alignment.CenterVertically else Alignment.Top,
        content = content,
    )
}

/**
 * One text, [sp] large at the font setting the widget is composed with. The launcher gets that size in dp, unlike
 * from Glance's `Text`: when the user changes the font size, it draws the placed widget anew at once, while the app
 * composes it again only with its next update, and letters that grew in a layout measured for smaller ones were cut.
 *
 * @param spoken what TalkBack says instead of [text].
 */
@Composable
internal fun Label(
    text: String,
    sp: Float,
    color: Color,
    modifier: GlanceModifier = GlanceModifier,
    weight: FontWeight = FontWeight.Medium,
    maxLines: Int = 1,
    align: TextAlign = TextAlign.Start,
    struck: Boolean = false,
    spoken: String? = null,
) {
    val context = LocalContext.current
    val views = remember(context, text, sp, color, weight, maxLines, align, struck, spoken) {
        val centered = align == TextAlign.Center
        val layout = when (weight) {
            FontWeight.Bold -> if (centered) R.layout.desk_widget_label_bold_center else R.layout.desk_widget_label_bold
            FontWeight.Medium -> if (centered) R.layout.desk_widget_label_medium_center else R.layout.desk_widget_label_medium
            else -> if (centered) R.layout.desk_widget_label_normal_center else R.layout.desk_widget_label_normal
        }
        val id = R.id.desk_widget_label
        RemoteViews(context.packageName, layout).apply {
            setTextViewText(id, text)
            setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, spToDp(context, sp))
            setTextColor(id, color.toArgb())
            setInt(id, "setMaxLines", maxLines)
            if (struck) setInt(id, "setPaintFlags", Paint.STRIKE_THRU_TEXT_FLAG or Paint.ANTI_ALIAS_FLAG)
            if (spoken != null) setContentDescription(id, spoken)
        }
    }
    // Without a size of its own an embedded view fills what it stands in.
    AndroidRemoteViews(views, GlanceModifier.wrapContentSize().then(modifier))
}

internal fun spToDp(context: Context, sp: Float): Float =
    context.resources.displayMetrics.let { TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, it) / it.density }

/**
 * The big phrase, as large as [widthDp] lets it be. Too long to be read in one line, it takes two, which are
 * about as tall together as the one line of [maxSp] would be.
 */
@Composable
internal fun Phrase(frame: DeskWidgetFrame, text: String, widthDp: Float, maxSp: Float, modifier: GlanceModifier = GlanceModifier) {
    val sp = frame.fitSp(text, widthDp, maxSp)
    if (sp != null || ' ' !in text) {
        Label(text, sp ?: MIN_READABLE_SP, AppTilePalette.Ink, modifier, FontWeight.Bold)
    } else {
        Label(text, frame.wrapSp(text, widthDp, maxSp / 2, lines = 2), AppTilePalette.Ink, modifier, FontWeight.Bold, maxLines = 2)
    }
}

/** "Missed", "2 overdue": the one alarm colour. A chip that is not such a word itself has it [spoken]. */
@Composable
internal fun AlertChip(text: String, sp: Float = 12f, maxLines: Int = 1, spoken: String? = null) {
    Box(
        modifier = GlanceModifier.shape(R.drawable.desk_round_shape, AppTilePalette.AlertGround).padding(horizontal = CHIP_SIDE_DP.dp, vertical = 1.dp),
    ) {
        // Two lines go in the middle: at the start the lower one would touch the round end.
        val align = if (maxLines > 1) TextAlign.Center else TextAlign.Start
        Label(text, sp, AppTilePalette.Alert, weight = FontWeight.Bold, maxLines = maxLines, align = align, spoken = spoken)
    }
}

@Composable
internal fun AlertChip(chip: DeskChip) = AlertChip(chip.text, chip.sp, spoken = chip.spoken)

/** The phrase with an [AlertChip] beside it. It gets smaller for the chip, at least for its number: that something is overdue is news. */
@Composable
internal fun PhraseAndChip(frame: DeskWidgetFrame, phrase: String, chip: String?, widthDp: Float, maxSp: Float, modifier: GlanceModifier = GlanceModifier) {
    val (sp, beside) = generateSequence(maxSp) { it - 1f }.takeWhile { chip != null && it >= maxSp * 0.7f }
        .firstNotNullOfOrNull { size -> frame.chip(chip.orEmpty(), widthDp - frame.phraseRoom(phrase, widthDp, size) - 6f)?.let { size to it } }
        ?: (maxSp to null)
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Phrase(frame, phrase, widthDp, sp)
        if (beside != null) {
            Spacer(GlanceModifier.width(6.dp))
            AlertChip(beside)
        }
    }
}

/** A drawn thing. Its meaning is in the texts beside it, so TalkBack skips it, unless it has something of its own to say: [description]. */
@Composable
internal fun Drawn(
    widthDp: Float,
    heightDp: Float,
    key: Any?,
    modifier: GlanceModifier = GlanceModifier,
    contentScale: ContentScale = ContentScale.Fit,
    description: String? = null,
    block: DrawScope.() -> Unit,
) {
    val context = LocalContext.current
    val bitmap: Bitmap = remember(widthDp, heightDp, key) { deskBitmap(context, widthDp, heightDp, block) }
    Image(ImageProvider(bitmap), contentDescription = description, modifier = modifier, contentScale = contentScale)
}

/**
 * One line of a panel: what it says, what its ring ticks and where the rest of it leads.
 *
 * @property check null = the item is done: it stands struck with a tick, and the whole row is [open].
 * @property late overdue: the ring and the date under the title are red.
 * @property tick the ring is a live checkbox ([LiveCheck]) that sends this.
 * @property metaSp smaller than usual when the date would not stand whole, see [DeskWidgetFrame.rowDateSp].
 */
internal class DeskWidgetRow(
    val title: String,
    val meta: String?,
    val check: Action?,
    val open: Action,
    val large: Boolean = false,
    val late: Boolean = false,
    metaSp: Float? = null,
    val tick: PendingIntent? = null,
) {
    val titleSp: Float = if (large) ROW_TITLE_LARGE_SP else ROW_TITLE_SP
    val metaSp: Float = metaSp ?: if (large) ROW_META_LARGE_SP else ROW_META_SP
}

/**
 * A row with a check ring. The ring's zone and the text are two targets; the ring names its own item.
 *
 * @param titleLines 2 on a narrow row that is tall enough for it.
 */
@Composable
internal fun TaskRow(
    row: DeskWidgetRow,
    ring: Color,
    title: Color,
    meta: Color,
    startDp: Float,
    modifier: GlanceModifier,
    titleLines: Int = 1,
    disc: Color = ring,
    mark: Color = AppTilePalette.Paper,
) {
    val context = LocalContext.current
    // Squeezed under two columns: the blanks go before the letters.
    val frame = rememberFrame()
    val tight = frame.widthDp < DESK_PAIR_MIN_DP
    val lines = if (titleLines > 1) frame.wholeLines(row.title, row.titleSp, frame.widthDp - if (tight) ROW_ASIDE_TIGHT_DP else ROW_ASIDE_DP, titleLines) else 1
    val start = if (tight) 4f else startDp
    val zone = GlanceModifier.fillMaxHeight().width((start + 22f + if (tight) 4f else 8f).dp)
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && row.tick != null) {
            LiveCheck(row.title, ring, disc, mark, start, row.tick, zone)
        } else Box(
            modifier = zone.padding(start = start.dp).clickable(row.check ?: row.open),
            contentAlignment = Alignment.CenterStart,
        ) {
            Image(
                provider = ImageProvider(if (row.check == null) R.drawable.ic_desk_check else R.drawable.ic_desk_ring),
                contentDescription = if (row.check == null) null else context.getString(R.string.desk_widget_mark_done, row.title),
                modifier = GlanceModifier.size(22.dp),
                colorFilter = ColorFilter.tint(ring.glance()),
            )
        }
        Column(
            modifier = GlanceModifier.defaultWeight().fillMaxHeight().padding(end = if (tight) 2.dp else 8.dp).clickable(row.open),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Label(row.title, row.titleSp, title, maxLines = lines, struck = row.check == null)
            row.meta?.let { Label(it, row.metaSp, meta) }
        }
    }
}

/**
 * Rows on paper, a hairline between them. They share the height they get; [DeskRowPlan.spare] rows of it stay
 * blank. Overdue rows are [lateDp] tall when it is given ([deskLateRowPlan]).
 */
@Composable
internal fun ColumnScope.PaperRows(
    colors: AppTileColors,
    rows: List<DeskWidgetRow>,
    plan: DeskRowPlan,
    moreText: String,
    startDp: Float,
    titleLines: Int = 1,
    lateDp: Float? = null,
    lateTitleLines: Int = titleLines,
) {
    val shown = rows.take(plan.rows)
    // Rows of one kind share the panel; where the kinds meet, the late ones keep their height.
    val uneven = plan.spare > 0 || shown.any { !it.late }
    shown.forEachIndexed { i, row ->
        val height = lateDp?.takeIf { row.late && uneven }
        Column(modifier = GlanceModifier.fillMaxWidth().let { if (height == null) it.defaultWeight() else it.height(height.dp) }) {
            if (i > 0) PaperLine()
            PaperRow(colors, row, startDp, GlanceModifier.defaultWeight(), if (row.late) lateTitleLines else titleLines)
        }
    }
    if (plan.more) {
        PaperLine()
        Label(moreText, 12.5f, colors.onPaperSoft, GlanceModifier.fillMaxWidth().padding(start = (startDp + 30f).dp, top = 2.dp, bottom = 4.dp))
    }
    if (plan.spare > 0) {
        PaperLine()
        // One weighted blank per row that could be here, so the rows above keep their own height.
        repeat(plan.spare.coerceAtMost(MAX_BLANKS)) { Spacer(GlanceModifier.fillMaxWidth().defaultWeight()) }
    }
}

@Composable
private fun PaperRow(colors: AppTileColors, row: DeskWidgetRow, startDp: Float, modifier: GlanceModifier, titleLines: Int) {
    val done = row.check == null
    TaskRow(
        row = row,
        ring = if (done) colors.tick else if (row.late) AppTilePalette.Alert else colors.onPaperSoft,
        title = if (done) colors.onPaperSoft else colors.onPaper,
        meta = if (row.late) AppTilePalette.Alert else colors.onPaperSoft,
        startDp = startDp,
        modifier = modifier,
        titleLines = titleLines,
        disc = colors.tick,
    )
}

/** Paper with nothing written on it: [lines] ruled lines. */
@Composable
internal fun ColumnScope.BlankLines(lines: Int) = repeat(lines.coerceIn(1, 5)) { i ->
    if (i > 0) PaperLine()
    Spacer(GlanceModifier.fillMaxWidth().defaultWeight())
}

/** A Glance column holds ten children at most. */
private const val MAX_BLANKS = 2

@Composable
private fun PaperLine() = Spacer(GlanceModifier.fillMaxWidth().height(1.dp).background(AppTilePalette.PaperLine))

/**
 * The row in the tile's recess, straight on the field; an overdue one stands on paper, where red can be read.
 * [sun] = this is the nearest thing, as on the arc.
 */
@Composable
internal fun BoxRow(colors: AppTileColors, row: DeskWidgetRow, heightDp: Float, sun: Boolean = false, titleLines: Int = 1) {
    if (row.late) {
        PaperRow(colors, row, BOX_ROW_START_DP, GlanceModifier.height(heightDp.dp).shape(R.drawable.desk_panel_shape, AppTilePalette.Paper), titleLines)
        return
    }
    TaskRow(
        row = row,
        ring = if (sun) AppTilePalette.Sun else if (row.check == null) colors.mark else colors.soft,
        title = if (row.check == null) colors.soft else AppTilePalette.Ink,
        meta = colors.soft,
        startDp = BOX_ROW_START_DP,
        modifier = GlanceModifier.height(heightDp.dp).shape(R.drawable.desk_panel_shape, colors.box),
        titleLines = titleLines,
        disc = if (sun) AppTilePalette.Sun else colors.mark,
        mark = colors.onPaper,
    )
}

private const val BOX_ROW_START_DP = 7f

/** The round cream button with a tick. */
@Composable
internal fun DoneButton(colors: AppTileColors, itemTitle: String, onClick: Action, size: Dp) {
    Box(
        modifier = GlanceModifier.size(size).shape(R.drawable.desk_round_shape, AppTilePalette.Paper).clickable(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            provider = ImageProvider(R.drawable.ic_desk_check),
            contentDescription = LocalContext.current.getString(R.string.desk_widget_mark_done, itemTitle),
            modifier = GlanceModifier.size(24.dp),
            colorFilter = ColorFilter.tint(colors.onPaper.glance()),
        )
    }
}

/** A cream pill with a word: the one action of a message. [short] stands where [text] would need more lines than there are. */
@Composable
internal fun Pill(frame: DeskWidgetFrame, colors: AppTileColors, text: String, short: String) {
    if (frame.fitSp(text, frame.widthDp - 44f, 13.5f) == null && (frame.widthDp < DESK_PAIR_MIN_DP || frame.height == DeskWidgetHeight.Line) && text != short) {
        Pill(frame, colors, short, short)
        return
    }
    Box(
        modifier = GlanceModifier.shape(R.drawable.desk_round_shape, AppTilePalette.Paper).padding(horizontal = 11.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        val room = frame.widthDp - 44f
        val sp = frame.fitSp(text, room, 13.5f)
        Label(text, sp ?: frame.wrapSp(text, room, 13.5f, lines = 2), colors.onPaper, maxLines = if (sp == null) 2 else 1, align = TextAlign.Center)
    }
}

/** A one-line widget: the phrase, what is behind it ([middleShort] when that is too long), and its time when there is room. */
@Composable
internal fun OneLine(
    colors: AppTileColors,
    open: Action,
    frame: DeskWidgetFrame,
    phrase: String,
    middle: String?,
    end: String?,
    middleShort: String? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    // On two columns the phrase stands alone: a name cut after five letters says nothing.
    val wide = frame.width != DeskWidgetWidth.Narrow
    Field(colors, open, horizontal = 12.dp, top = 2.dp, centered = true) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val alone = end == null && trailing == null
            val room = if (wide && !(alone && middle.isNullOrEmpty())) (frame.widthDp - 24f) * 0.6f else frame.widthDp - 24f
            Phrase(frame, phrase, room, 18f)
            if (wide) {
                val rest = frame.widthDp - 34f - frame.phraseRoom(phrase, room, 18f)
                // Our own words stand whole or not at all; a user's name may end in dots.
                val said = if (middleShort == null) middle.orEmpty() else listOfNotNull(middle, middleShort).firstOrNull { frame.fitSp(it, rest, 13.5f) != null }.orEmpty()
                Label(said, if (alone) frame.phraseSp(said, rest, 13.5f) else 13.5f, colors.soft, GlanceModifier.defaultWeight().padding(start = 8.dp))
                if (end != null) Label(end, 13f, AppTilePalette.Ink, GlanceModifier.padding(start = 8.dp))
                trailing?.invoke(this)
            }
        }
    }
}

// ─── Time ────────────────────────────────────────────────────────────────────

internal const val DAY_MILLIS = 86_400_000L

/** Local midnight of the day [millis] is in. */
internal fun dayStartMillis(millis: Long, zone: TimeZone): Long =
    Instant.fromEpochMilliseconds(millis).toLocalDateTime(zone).date.atStartOfDayIn(zone).toEpochMilliseconds()

/** Local midnight of the day after the one [millis] is in; that day may be 23 or 25 hours long. */
internal fun nextDayStartMillis(millis: Long, zone: TimeZone): Long =
    Instant.fromEpochMilliseconds(millis).toLocalDateTime(zone).date.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone).toEpochMilliseconds()

/** What to add to `epochDay * DAY_MILLIS` to be at about noon of that local day. */
internal fun noonOffset(now: Long, zone: TimeZone): Long = dayStartMillis(now, zone) - dayOf(now, zone) * DAY_MILLIS + DAY_MILLIS / 2

// ─── Actions & formatting ────────────────────────────────────────────────────

/** @param fillId the named fill the widget shows, to open in place of the list. */
internal fun openChecklist(checklistId: Long, fillId: Long? = null): Action = actionRunCallback<OpenChecklistAction>(
    if (fillId == null) {
        actionParametersOf(OpenChecklistAction.CHECKLIST_ID_KEY to checklistId)
    } else {
        actionParametersOf(OpenChecklistAction.CHECKLIST_ID_KEY to checklistId, OpenChecklistAction.FILL_ID_KEY to fillId)
    },
)

internal fun openDestination(context: Context, destination: DeskWidgetIntents.Destination): Action =
    actionStartActivity(DeskWidgetIntents.open(context, destination))

/**
 * A tick through [ToggleItemActivity] (the launcher's only safe tick path), addressed by the item's id
 * only — a stale row must hit nothing rather than the item that now sits at its index.
 * [fillId] `null` = the list's default fill.
 */
internal fun toggleAction(context: Context, task: DeskTask, surface: DeskTileKind, fillId: Long? = null): Action =
    actionStartActivity(
        Intent(context, ToggleItemActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
            putExtra(ToggleItemActivity.EXTRA_CHECKLIST_ID, task.checklistId)
            putExtra(ToggleItemActivity.EXTRA_FILL_ID, fillId ?: -1L)
            putExtra(ToggleItemActivity.EXTRA_ITEM_ID, task.item.id)
            putExtra(ToggleItemActivity.EXTRA_SURFACE_KIND, surface.name)
        },
    )

/** "9:00 AM" with a plain space, so that it may break before "AM"; locale data puts a no-break one there. */
internal fun breakable(time: String): String = time.replace('\u202F', ' ').replace('\u00A0', ' ')

internal fun timeLabel(context: Context, millis: Long): String = DateFormat.getTimeFormat(context).format(Date(millis))

/** "Fri, Dec 25" in the widget's language. */
internal fun dayLabel(context: Context, millis: Long): String = formatDate(context, "EEEdMMM", millis)

/** "Dec 25". */
internal fun shortDateLabel(context: Context, millis: Long): String = formatDate(context, "dMMM", millis)

/** When an overdue item was due: "Yesterday", or "Nov 25". */
internal fun overdueLabel(context: Context, dueAtMillis: Long, now: Long, zone: TimeZone): String =
    if (dayOf(dueAtMillis, zone) == dayOf(now, zone) - 1) context.getString(R.string.desk_widget_yesterday) else shortDateLabel(context, dueAtMillis)

/** "Fri". */
internal fun weekdayLabel(context: Context, millis: Long): String = formatDate(context, "EEE", millis)

private fun formatDate(context: Context, skeleton: String, millis: Long): String {
    val locale: Locale = context.resources.configuration.locales[0]
    return SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale).format(Date(millis))
}

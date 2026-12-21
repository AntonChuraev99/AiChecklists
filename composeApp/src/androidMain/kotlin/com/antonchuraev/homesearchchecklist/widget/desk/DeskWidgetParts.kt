package com.antonchuraev.homesearchchecklist.widget.desk

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import android.icu.text.SimpleDateFormat
import android.text.format.DateFormat
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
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
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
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
import kotlin.time.Instant

// The pieces every desk launcher widget is built of (R6 colour tiles): a coloured field, a big phrase, a
// paper panel with rows, a check ring, a round cream button, a drawn thing. Colours are the tile's own
// constants (AppTilePalette), the same in light and dark and with any wallpaper.

/** What the current size allows: the widget's step on the ladder and the user's font scale. */
internal class DeskWidgetFrame(val widthDp: Float, val heightDp: Float, val fontScale: Float) {
    val height: DeskWidgetHeight = deskWidgetHeight(heightDp)
    val width: DeskWidgetWidth = deskWidgetWidth(widthDp)

    /**
     * The phrase grows with the font setting up to 1.15; it is big enough already. [minSp] is the floor at font
     * scale 1: a text that would be cut is worth more whole than large.
     */
    fun phraseSp(text: String, widthDp: Float, maxSp: Float, minSp: Float = 9.5f): Float {
        val max = maxSp / (fontScale / PHRASE_FONT_SCALE_MAX).coerceAtLeast(1f)
        return deskFitSp(text, widthDp, max, minSp / fontScale, fontScale, ::boldTextWidth)
    }

    /** For a text of several lines: its longest word stays in one piece. */
    fun wordsSp(text: String, widthDp: Float, maxSp: Float): Float = text.split(' ').minOf { phraseSp(it, widthDp, maxSp) }

    fun fits(text: String, sp: Float, widthDp: Float): Boolean = boldTextWidth(text, sp) * fontScale <= widthDp

    fun line(sp: Float): Float = deskLineDp(sp, fontScale)

    /** The line a [Phrase] of at most [maxSp] takes: it does not grow with the font setting all the way. */
    fun phraseLine(maxSp: Float): Float = line(maxSp / (fontScale / PHRASE_FONT_SCALE_MAX).coerceAtLeast(1f))

    /** How wide a [Phrase] of at most [maxSp] stands when nothing presses it. */
    fun phraseWidth(text: String, maxSp: Float): Float = boldTextWidth(text, phraseSp(text, Float.MAX_VALUE, maxSp)) * fontScale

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

    /** The size at which an overdue row's [date] stands whole on two columns; `null` = the usual one does. */
    fun lateDateSp(date: String, large: Boolean): Float? {
        val room = widthDp - LATE_DATE_ASIDE_DP
        return if (fits(date, if (large) ROW_META_LARGE_SP else ROW_META_SP, room)) null else phraseSp(date, room, ROW_META_SP, minSp = 8f)
    }

    /** The size at which [text] stands whole in [lines] lines of [widthDp], its words in one piece. */
    fun wrapSp(text: String, widthDp: Float, maxSp: Float, lines: Int): Float {
        val max = maxSp / (fontScale / PHRASE_FONT_SCALE_MAX).coerceAtLeast(1f)
        val min = 8f / fontScale
        return generateSequence(max) { it - 0.5f }.takeWhile { it >= min }.firstOrNull { wraps(text, it, widthDp, lines) } ?: min
    }

    /** [large] is the mockup's size at the default font setting; from a larger setting [base] grows to about the same. */
    fun sp(base: Float, large: Float): Float = if (fontScale <= 1.05f) large else base
}

private const val PHRASE_FONT_SCALE_MAX = 1.15f

/** What stands beside a row's text on two columns: the panel's margins, the ring and the end padding. */
private const val LATE_DATE_ASIDE_DP = 60f

/** Width of [text] in bold at [sp] and font scale 1, in dp, with a hair of room for the launcher's own rounding. */
internal fun boldTextWidth(text: String, sp: Float): Float {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.DEFAULT_BOLD
        textSize = sp * MEASURE_SCALE
    }
    return paint.measureText(text) / MEASURE_SCALE * 1.02f + 1f
}

private const val MEASURE_SCALE = 4f

@Composable
internal fun rememberFrame(): DeskWidgetFrame {
    val size = LocalSize.current
    val fontScale = LocalContext.current.resources.configuration.fontScale
    return remember(size, fontScale) { DeskWidgetFrame(size.width.value, size.height.value, fontScale) }
}

internal fun Color.glance(): ColorProvider = ColorProvider(this)

/** A tinted shape behind the content: rounded on every API level, unlike `cornerRadius()`. */
internal fun GlanceModifier.shape(@DrawableRes shape: Int, color: Color): GlanceModifier =
    background(ImageProvider(shape), ContentScale.FillBounds, ColorFilter.tint(color.glance()))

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
) {
    Text(
        text = text,
        modifier = modifier,
        maxLines = maxLines,
        style = TextStyle(
            color = color.glance(), fontSize = sp.sp, fontWeight = weight, textAlign = align,
            textDecoration = if (struck) TextDecoration.LineThrough else null,
        ),
    )
}

/** The big phrase, as large as [widthDp] lets it be. */
@Composable
internal fun Phrase(frame: DeskWidgetFrame, text: String, widthDp: Float, maxSp: Float, modifier: GlanceModifier = GlanceModifier) {
    Label(text, frame.phraseSp(text, widthDp, maxSp), AppTilePalette.Ink, modifier, FontWeight.Bold)
}

/** "Missed", "2 overdue": the one alarm colour. A chip that is not such a word itself has it [spoken]. */
@Composable
internal fun AlertChip(text: String, sp: Float = 12f, maxLines: Int = 1, spoken: String? = null) {
    Box(
        modifier = GlanceModifier.shape(R.drawable.desk_round_shape, AppTilePalette.AlertGround).padding(horizontal = 8.dp, vertical = 1.dp),
    ) {
        val said = if (spoken == null) GlanceModifier else GlanceModifier.semantics { contentDescription = spoken }
        Label(text, sp, AppTilePalette.Alert, said, FontWeight.Bold, maxLines)
    }
}

/** The phrase with an [AlertChip] beside it where there is room for one. */
@Composable
internal fun PhraseAndChip(frame: DeskWidgetFrame, phrase: String, chip: String?, widthDp: Float, maxSp: Float, modifier: GlanceModifier = GlanceModifier) {
    val sp = frame.phraseSp(phrase, widthDp, maxSp)
    val rest = widthDp - boldTextWidth(phrase, sp) * frame.fontScale - 22f
    val chipSp = chip?.let { frame.phraseSp(it, rest, 11.5f, minSp = 7.5f) }
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Label(phrase, sp, AppTilePalette.Ink, weight = FontWeight.Bold)
        if (chip != null && chipSp != null && frame.fits(chip, chipSp, rest + 0.5f)) {
            Spacer(GlanceModifier.width(6.dp))
            AlertChip(chip, chipSp)
        }
    }
}

/** A drawn thing. Its meaning is in the texts beside it, so TalkBack skips it. */
@Composable
internal fun Drawn(
    widthDp: Float,
    heightDp: Float,
    key: Any?,
    modifier: GlanceModifier = GlanceModifier,
    contentScale: ContentScale = ContentScale.Fit,
    block: DrawScope.() -> Unit,
) {
    val context = LocalContext.current
    val bitmap: Bitmap = remember(widthDp, heightDp, key) { deskBitmap(context, widthDp, heightDp, block) }
    Image(ImageProvider(bitmap), contentDescription = null, modifier = modifier, contentScale = contentScale)
}

/**
 * One line of a panel: what it says, what its ring ticks and where the rest of it leads.
 *
 * @property check null = the item is done: it stands struck with a tick, and the whole row is [open].
 * @property late overdue: the ring and the date under the title are red.
 * @property metaSp smaller than usual when the date would not stand whole, see [DeskWidgetFrame.lateDateSp].
 */
internal class DeskWidgetRow(
    val title: String,
    val meta: String?,
    val check: Action?,
    val open: Action,
    val large: Boolean = false,
    val late: Boolean = false,
    metaSp: Float? = null,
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
internal fun TaskRow(row: DeskWidgetRow, ring: Color, title: Color, meta: Color, startDp: Float, modifier: GlanceModifier, titleLines: Int = 1) {
    val context = LocalContext.current
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = GlanceModifier.fillMaxHeight().width((startDp + 22f + 8f).dp).padding(start = startDp.dp).clickable(row.check ?: row.open),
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
            modifier = GlanceModifier.defaultWeight().fillMaxHeight().padding(end = 8.dp).clickable(row.open),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Label(row.title, row.titleSp, title, maxLines = titleLines, struck = row.check == null)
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
        PaperRow(colors, row, 9f, GlanceModifier.height(heightDp.dp).shape(R.drawable.desk_panel_shape, AppTilePalette.Paper), titleLines)
        return
    }
    TaskRow(
        row = row,
        ring = if (sun) AppTilePalette.Sun else if (row.check == null) colors.mark else colors.soft,
        title = if (row.check == null) colors.soft else AppTilePalette.Ink,
        meta = colors.soft,
        startDp = 9f,
        modifier = GlanceModifier.height(heightDp.dp).shape(R.drawable.desk_panel_shape, colors.box),
        titleLines = titleLines,
    )
}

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

/** A cream pill with a word: the one action of a message. */
@Composable
internal fun Pill(frame: DeskWidgetFrame, colors: AppTileColors, text: String) {
    Box(
        modifier = GlanceModifier.shape(R.drawable.desk_round_shape, AppTilePalette.Paper).padding(horizontal = 11.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) { Label(text, frame.phraseSp(text, frame.widthDp - 44f, 13.5f, minSp = 8f), colors.onPaper) }
}

/** A one-line widget: the phrase, what is behind it, and its time when there is room. */
@Composable
internal fun OneLine(
    colors: AppTileColors,
    open: Action,
    frame: DeskWidgetFrame,
    phrase: String,
    middle: String?,
    end: String?,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    // On two columns the phrase stands alone: a name cut after five letters says nothing.
    val wide = frame.width != DeskWidgetWidth.Narrow
    Field(colors, open, horizontal = 12.dp, top = 2.dp, centered = true) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val room = if (wide) (frame.widthDp - 24f) * 0.6f else frame.widthDp - 24f
            Phrase(frame, phrase, room, 18f)
            if (wide) {
                val rest = frame.widthDp - 34f - boldTextWidth(phrase, frame.phraseSp(phrase, room, 18f)) * frame.fontScale
                val alone = end == null && trailing == null
                Label(middle.orEmpty(), if (alone) frame.phraseSp(middle.orEmpty(), rest, 13.5f) else 13.5f, colors.soft, GlanceModifier.defaultWeight().padding(start = 8.dp))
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

internal fun openChecklist(checklistId: Long): Action =
    actionRunCallback<OpenChecklistAction>(actionParametersOf(OpenChecklistAction.CHECKLIST_ID_KEY to checklistId))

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

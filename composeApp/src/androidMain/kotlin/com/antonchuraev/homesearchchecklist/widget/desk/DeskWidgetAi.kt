package com.antonchuraev.homesearchchecklist.widget.desk

import android.content.Context
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.icu.text.SimpleDateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.TextAlign
import com.antonchuraev.aichecklists.R
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTileColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileBinding
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiAccent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiRecipe
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiSheetData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.deskAiCalendarWords
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.drawDeskAiDays
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.drawDeskAiObject
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.isDeskOverdue
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

// "Your own widget" (DESIGN_SPEC ai-widget-2026-12-23 §13, §17): the label, the big answer and an object that counts;
// wide or tall, also a sheet of paper. Colours and drawings are the desk tile's.

/** [sp] of the label and of the phrase at one height of the widget. */
private class AiSizes(val title: Float, val phrase: Float)

@Composable
internal fun AiTile(data: DeskWidgetData.Ai, now: Long) {
    val zone = TimeZone.currentSystemDefault()
    when (val content = data.content(now, zone)) {
        is DeskAiContent.SourceGone -> DeskMessageContent(DeskMessage.Removed, DeskTileKind.AiWidget)
        DeskAiContent.Unsupported -> DeskMessageContent(DeskMessage.Update, DeskTileKind.AiWidget)
        DeskAiContent.TargetGone -> NoDateTile(data)
        is DeskAiContent.Ready -> CountingTile(data, content, now, zone)
    }
}

private val DeskAiAccent.colors: AppTileColors
    get() = when (this) {
        DeskAiAccent.Blue -> AppTilePalette.Blue
        DeskAiAccent.Green -> AppTilePalette.Green
        DeskAiAccent.Peach -> AppTilePalette.Peach
        DeskAiAccent.Lilac -> AppTilePalette.Lilac
        DeskAiAccent.Pink -> AppTilePalette.Pink
        DeskAiAccent.Amber -> AppTilePalette.Amber
        DeskAiAccent.Graphite -> AppTilePalette.Graphite
    }

/** The named fill the recipe counts, to be opened in place of its list; `null` for a default one. */
private val DeskWidgetData.Ai.namedFill: Long?
    get() = (binding as? DeskTileBinding.Checklist)?.fillId?.takeIf { boundFills[it]?.isDefault == false }

/** The list behind the number. For all lists it is the Inbox; the app itself when there is none. */
private fun DeskWidgetData.Ai.open(checklistId: Long?): Action {
    if (checklistId != null) return openChecklist(checklistId, namedFill)
    val inbox = lists.firstOrNull { it.checklist.isInbox } ?: return openApp()
    return openChecklist(inbox.checklist.id)
}

/** The first of [words] that stands whole at a size that still is a big answer; the last one gets as small as it must. */
private fun DeskWidgetFrame.said(words: List<String>, widthDp: Float, maxSp: Float): String =
    words.firstOrNull { word -> fitSp(word, widthDp, maxSp)?.let { it >= maxSp * SAID_MIN } == true } ?: words.last()

/** [Phrase] with a shorter wording at hand; TalkBack always says the full one. */
@Composable
private fun AiPhrase(frame: DeskWidgetFrame, words: List<String>, widthDp: Float, maxSp: Float, modifier: GlanceModifier = GlanceModifier) {
    val said = frame.said(words, widthDp, maxSp)
    if (said == words.first()) {
        Phrase(frame, said, widthDp, maxSp, modifier)
    } else {
        Label(said, frame.phraseSp(said, widthDp, maxSp), AppTilePalette.Ink, modifier, FontWeight.Bold, spoken = words.first())
    }
}

// ─── The countdown without a day ─────────────────────────────────────────────

@Composable
private fun NoDateTile(data: DeskWidgetData.Ai) {
    val context = LocalContext.current
    val frame = rememberFrame()
    val recipe = data.recipe
    val colors = recipe.accent.colors
    val open = data.open((data.binding as? DeskTileBinding.Checklist)?.checklistId)
    val words = context.getString(R.string.desk_widget_ai_no_date)
    if (frame.height == DeskWidgetHeight.Line) {
        OneLine(colors, open, frame, words, recipe.title, null)
        return
    }
    val room = frame.widthDp - 26f
    Field(colors, open, horizontal = 13.dp, top = 6.dp, centered = true) {
        Label(recipe.title, 13f, colors.soft, GlanceModifier.fillMaxWidth())
        Phrase(frame, words, room, 23f, GlanceModifier.fillMaxWidth())
    }
}

/** What [OneLine] gives its phrase. */
private fun DeskWidgetFrame.lineRoom(): Float = (widthDp - 24f) * if (width == DeskWidgetWidth.Narrow) 1f else 0.6f

// ─── The number and its object ───────────────────────────────────────────────

@Composable
private fun CountingTile(data: DeskWidgetData.Ai, content: DeskAiContent.Ready, now: Long, zone: TimeZone) {
    val context = LocalContext.current
    val frame = rememberFrame()
    val recipe = data.recipe
    val colors = recipe.accent.colors
    val open = data.open(content.checklistId)
    val date = content.targetEpochDay?.let { it * DAY_MILLIS + noonOffset(now, zone) }
    val words = aiPhrase(context, recipe, content, date?.let { shortDateLabel(context, it) })

    when {
        frame.height == DeskWidgetHeight.Line ->
            OneLine(colors, open, frame, frame.said(words, frame.lineRoom(), LINE_SP), recipe.title, null)

        frame.height == DeskWidgetHeight.Low -> Field(colors, open, horizontal = 13.dp, top = 5.dp, centered = true) {
            if (frame.width == DeskWidgetWidth.Narrow) {
                Label(recipe.title, 13f, colors.soft, GlanceModifier.fillMaxWidth())
                AiPhrase(frame, words, frame.widthDp - 26f, 23f)
            } else {
                val aside = minOf(LINE_OBJECT_DP, (frame.widthDp - 34f) / 2)
                Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Label(recipe.title, 13f, colors.soft)
                        AiPhrase(frame, words, frame.widthDp - 34f - aside, 23f)
                    }
                    Spacer(GlanceModifier.width(8.dp))
                    AiObject(recipe, content, colors, date, aside, frame.heightDp - 14f, GlanceModifier.width(aside.dp).height((frame.heightDp - 14f).dp))
                }
            }
        }

        frame.width == DeskWidgetWidth.Wide -> Field(colors, open, horizontal = SHEET_INSET_DP.dp, top = SHEET_INSET_DP.dp) {
            // The tile's own Square, and the sheet in the other half.
            val paper = (frame.widthDp - 3 * SHEET_INSET_DP) / 2
            val square = frame.widthDp - 3 * SHEET_INSET_DP - paper
            val height = frame.heightDp - 2 * SHEET_INSET_DP
            Row(modifier = GlanceModifier.fillMaxSize()) {
                Column(modifier = GlanceModifier.width(square.dp).fillMaxHeight().padding(start = 3.dp)) {
                    val sizes = frame.aiSizes()
                    Label(recipe.title, sizes.title, colors.soft)
                    AiPhrase(frame, words, square - 4f, sizes.phrase)
                    val left = height - frame.line(sizes.title) - frame.phraseLine(sizes.phrase) - 6f
                    if (left >= OBJECT_MIN_DP) {
                        AiObject(recipe, content, colors, date, square - 4f, left.coerceAtMost(OBJECT_MAX_DP), GlanceModifier.fillMaxWidth().defaultWeight().padding(top = 6.dp))
                    }
                }
                Spacer(GlanceModifier.width(SHEET_INSET_DP.dp))
                AiPaper(data, content, colors, now, zone, paper, height, titleLines = 1, modifier = GlanceModifier.defaultWeight().fillMaxHeight())
            }
        }

        else -> {
            // From three rows on there is a sheet under the object as well.
            val withPaper = frame.height > DeskWidgetHeight.Tall
            Field(colors, open, horizontal = 6.dp, top = 9.dp, bottom = 6.dp) {
                val sizes = frame.aiSizes()
                val head = GlanceModifier.padding(horizontal = 7.dp)
                val inner = frame.widthDp - 26f
                Label(recipe.title, sizes.title, colors.soft, head)
                AiPhrase(frame, words, inner, sizes.phrase, head)
                val left = frame.heightDp - 15f - frame.line(sizes.title) - frame.phraseLine(sizes.phrase) - 6f
                when {
                    withPaper -> {
                        val objectDp = (left * 0.42f).coerceIn(OBJECT_MIN_DP, OBJECT_MAX_DP)
                        AiObject(recipe, content, colors, date, inner, objectDp, head.fillMaxWidth().height((objectDp + 6f).dp).padding(top = 6.dp))
                        Spacer(GlanceModifier.height(6.dp))
                        AiPaper(data, content, colors, now, zone, frame.widthDp - 12f, left - objectDp - 6f, titleLines = 2, modifier = GlanceModifier.fillMaxWidth().defaultWeight())
                    }
                    left >= OBJECT_MIN_DP ->
                        AiObject(recipe, content, colors, date, inner, left.coerceAtMost(OBJECT_MAX_DP), head.fillMaxWidth().defaultWeight().padding(top = 6.dp, bottom = 4.dp))
                }
            }
        }
    }
}

private fun DeskWidgetFrame.aiSizes(): AiSizes = when {
    height == DeskWidgetHeight.Short -> AiSizes(13f, 21f)
    height == DeskWidgetHeight.Tall -> AiSizes(13.5f, 26f)
    else -> AiSizes(sp(13.5f, 16.5f), sp(26f, 30f))
}

/** The drawn object. The phrase says what it shows, so TalkBack skips it. */
@Composable
private fun AiObject(
    recipe: DeskAiRecipe,
    content: DeskAiContent.Ready,
    colors: AppTileColors,
    date: Long?,
    widthDp: Float,
    heightDp: Float,
    modifier: GlanceModifier,
) {
    val context = LocalContext.current
    val month = date?.let { monthLabel(context, it) }
    val day = content.targetEpochDay?.let { LocalDate.fromEpochDays(it).day.toString() }
    // Wider than this it only gets heavier: the widest object is a shelf, and its books stand at the start.
    val w = widthDp.coerceIn(1f, OBJECT_WIDE_DP)
    Drawn(w, heightDp, listOf(recipe.tileObject, recipe.measure, content.drawing, content.total, content.goal, colors, month, day), modifier) {
        drawDeskAiObject(recipe, content, colors)
        if (month != null && day != null) drawCalendarWords(month, day, colors)
    }
}

/** The month and the day on the calendar, in the size of the drawing whatever the font setting: they are a picture. */
private fun DrawScope.drawCalendarWords(month: String, day: String, colors: AppTileColors) {
    val words = deskAiCalendarWords(size.width / density, size.height / density)
    val canvas = drawContext.canvas.nativeCanvas
    fun draw(text: String, sizeDp: Float, centerY: Float) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.DEFAULT_BOLD
            textAlign = Paint.Align.CENTER
            color = colors.onPaper.toArgb()
            textSize = sizeDp * density
        }
        val room = words.width * density
        val wide = paint.measureText(text)
        if (wide > room) paint.textSize *= room / wide
        val box = Rect().also { paint.getTextBounds(text, 0, text.length, it) }
        canvas.drawText(text, words.centerX * density, centerY * density - box.exactCenterY(), paint)
    }
    draw(month, words.monthSize, words.monthCenterY)
    draw(day, words.daySize, words.dayCenterY)
}

/** "Dec", as it stands alone. */
private fun monthLabel(context: Context, millis: Long): String {
    val locale: Locale = context.resources.configuration.locales[0]
    return SimpleDateFormat("LLL", locale).format(Date(millis)).trimEnd('.')
}

// ─── The sheet ───────────────────────────────────────────────────────────────

/** @param titleLines 1 where the sheet is narrower than the widget: [TaskRow] measures its lines by the whole of it. */
@Composable
private fun AiPaper(
    data: DeskWidgetData.Ai,
    content: DeskAiContent.Ready,
    colors: AppTileColors,
    now: Long,
    zone: TimeZone,
    widthDp: Float,
    heightDp: Float,
    titleLines: Int,
    modifier: GlanceModifier,
) {
    val context = LocalContext.current
    val frame = rememberFrame()
    val today = dayOf(now, zone)
    val row = { task: DeskTask ->
        val date = task.dueAtMillis?.takeIf { task.item.isDeskOverdue(today, zone) }?.let { overdueLabel(context, it, now, zone) }
        DeskWidgetRow(
            title = task.item.text,
            meta = date,
            check = toggleAction(context, task, DeskTileKind.AiWidget, task.fillId),
            open = openChecklist(task.checklistId, data.namedFill),
            late = date != null,
            metaSp = date?.let { frame.phraseSp(it, widthDp - ROW_ASIDE_DP, ROW_META_SP) },
            tick = liveTick(context, task, DeskTileKind.AiWidget, task.fillId),
        )
    }
    Column(modifier = modifier.shape(R.drawable.desk_panel_shape, AppTilePalette.Paper).padding(top = PAPER_TOP_DP.dp)) {
        val space = heightDp - PAPER_TOP_DP
        when (val sheet = content.sheet) {
            is DeskAiSheetData.Rows ->
                if (sheet.rows.isEmpty()) {
                    val note = if (content.sourceIsEmpty) R.string.desk_widget_ai_none_yet else R.string.desk_widget_all_clear
                    Box(modifier = GlanceModifier.fillMaxSize().padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                        Label(context.getString(note), frame.phraseSp(context.getString(note), widthDp - 18f, 14f), colors.onPaperSoft, GlanceModifier.fillMaxWidth(), align = TextAlign.Center)
                    }
                } else {
                    // No more than the widget can show: a list may have hundreds.
                    val rows = sheet.rows.take(DESK_MAX_ROWS).map(row)
                    val late = sheet.rows.count { it.item.isDeskOverdue(today, zone) }
                    val rowDp = maxOf(DESK_ROW_HEIGHT_DP, deskOneLineRowDp(frame.fontScale))
                    val lateDp = maxOf(DESK_ROW_HEIGHT_DP, frame.line(ROW_TITLE_SP) + frame.line(ROW_META_SP) + 4f)
                    val moreDp = frame.line(12.5f) + 7f
                    val plan = deskLateRowPlan(space, sheet.openCount, late, rowDp, lateDp, moreDp)
                    val each = (space - if (plan.more) moreDp else 0f) / (plan.rows + plan.spare).coerceAtLeast(1)
                    val lines = if (each >= frame.line(ROW_TITLE_SP) * 2) titleLines else 1
                    PaperRows(
                        colors, rows, plan, context.getString(R.string.desk_widget_more, sheet.openCount - plan.rows), ROW_START_DP,
                        titleLines = lines, lateDp = lateDp.takeIf { late > 0 }, lateTitleLines = 1,
                    )
                }

            is DeskAiSheetData.Week -> DaysPaper(sheet, sheet.days, WEEK_COLUMNS, sheet.today?.let(row), colors, widthDp, space, titleLines)
            is DeskAiSheetData.Month -> DaysPaper(sheet, sheet.days, MONTH_COLUMNS, sheet.today?.let(row), colors, widthDp, space, titleLines)
        }
    }
}

/** The marks of the days, and one thing of today under them where both have room. */
@Composable
private fun ColumnScope.DaysPaper(
    sheet: DeskAiSheetData,
    days: List<DeskAiDay>,
    columns: Int,
    today: DeskWidgetRow?,
    colors: AppTileColors,
    widthDp: Float,
    heightDp: Float,
    titleLines: Int,
) {
    val frame = rememberFrame()
    val rows = ceil(days.size / columns.toFloat()).toInt().coerceAtLeast(1)
    // Lower than this the marks are specks: the row gives way.
    val leastDp = if (rows == 1) WEEK_MIN_DP else rows * MONTH_DOT_MIN_DP
    val shown = today?.takeIf { heightDp - DESK_ROW_HEIGHT_DP - DAYS_PAD_DP >= leastDp }
    val w = widthDp - 2 * DAYS_SIDE_DP
    val h = heightDp - DAYS_PAD_DP - if (shown != null) DESK_ROW_HEIGHT_DP else 0f
    Box(
        modifier = GlanceModifier.fillMaxWidth().defaultWeight().padding(horizontal = DAYS_SIDE_DP.dp, vertical = (DAYS_PAD_DP / 2).dp),
        contentAlignment = Alignment.Center,
    ) {
        if (w > 0f && h > 0f) {
            Drawn(w, h.coerceAtMost(DAYS_MAX_DP), listOf(days, colors), GlanceModifier.fillMaxSize()) {
                drawDeskAiDays(sheet, colors)
            }
        }
    }
    if (shown != null) {
        Spacer(GlanceModifier.fillMaxWidth().height(1.dp).background(AppTilePalette.PaperLine))
        TaskRow(
            row = shown,
            ring = colors.onPaperSoft,
            title = colors.onPaper,
            meta = colors.onPaperSoft,
            startDp = ROW_START_DP,
            modifier = GlanceModifier.height(DESK_ROW_HEIGHT_DP.dp),
            titleLines = if (frame.line(shown.titleSp) * 2 <= DESK_ROW_HEIGHT_DP) titleLines else 1,
            disc = colors.tick,
        )
    }
}

/** Shares of the largest size a wording may shrink to before a shorter one takes its place. */
private const val SAID_MIN = 0.6f

/** [OneLine]'s own size of the phrase. */
private const val LINE_SP = 18f

private const val LINE_OBJECT_DP = 118f
private const val OBJECT_MIN_DP = 34f
private const val OBJECT_MAX_DP = 130f
private const val OBJECT_WIDE_DP = 200f

private const val SHEET_INSET_DP = 10f
private const val PAPER_TOP_DP = 2f
private const val ROW_START_DP = 7f

/** The ring, the blanks and the end padding of a row on the sheet. */
private const val ROW_ASIDE_DP = 47f

private const val WEEK_COLUMNS = 7
private const val MONTH_COLUMNS = 8
private const val WEEK_MIN_DP = 20f
private const val MONTH_DOT_MIN_DP = 8f
private const val DAYS_SIDE_DP = 10f
private const val DAYS_PAD_DP = 12f
private const val DAYS_MAX_DP = 90f

package com.antonchuraev.homesearchchecklist.widget.desk

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import com.antonchuraev.aichecklists.R
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTileColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.doneLeafRows
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.isDeskOverdue
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskAbacusMax
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.drawDeskAbacus
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.drawDeskBar
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.drawDeskPad
import com.antonchuraev.homesearchchecklist.widget.data.ChecklistWidgetData
import kotlinx.datetime.TimeZone
import kotlin.math.ceil

// The two kinds that show one list, in that list's own colour: Checklist and Progress.

/**
 * What is open in [list]: the overdue items first, then the list's own order, as on the Home tile.
 *
 * @property overdue how many of the leading [tasks] are overdue.
 */
internal class DeskOpenItems(list: ChecklistWidgetData, nowMillis: Long, timeZone: TimeZone) {
    val tasks: List<DeskTask>
    val overdue: Int

    init {
        val today = dayOf(nowMillis, timeZone)
        val (late, rest) = list.items.filterNot { it.checked }.partition { it.isDeskOverdue(today, timeZone) }
        overdue = late.size
        tasks = (late + rest).map { DeskTask(item = it, checklistId = list.checklistId, listTitle = list.name) }
    }
}

// ─── Checklist ───────────────────────────────────────────────────────────────

@Composable
internal fun ChecklistTile(list: ChecklistWidgetData, now: Long) {
    val context = LocalContext.current
    val frame = rememberFrame()
    val colors = AppTilePalette.ofList(list.checklistId)
    val open = openChecklist(list.checklistId, list.fillId.takeIf { list.fillName != null })
    val zone = TimeZone.currentSystemDefault()
    val items = DeskOpenItems(list, now, zone)
    val name = list.fillName ?: list.name
    val chip = context.getString(R.string.desk_widget_overdue, items.overdue).takeIf { items.overdue > 0 }
    val phrase = when {
        list.items.isEmpty() -> context.getString(R.string.widget_no_items)
        items.tasks.isEmpty() -> context.getString(R.string.desk_widget_all_done, list.totalCount)
        frame.height == DeskWidgetHeight.Line -> tasksLeft(context, frame, items.tasks.size)
        else -> tasksLeft(context, frame, items.tasks.size, beside = frame.besidePhraseDp(chip))
    }
    val doneOf = context.getString(R.string.desk_widget_done_of, list.checkedCount, list.totalCount).takeIf { items.tasks.isNotEmpty() }
    val large = frame.fontScale <= 1.05f && frame.height >= DeskWidgetHeight.Tall
    // A finished list shows what is done, struck, latest first. From here it is not un-ticked.
    val rows = items.tasks.mapIndexed { i, it ->
        val late = i < items.overdue
        val date = it.dueAtMillis?.takeIf { late }?.let { due -> overdueLabel(context, due, now, zone) }
        DeskWidgetRow(it.item.text, date, toggleAction(context, it, DeskTileKind.Checklist, list.fillId), open, large, late, date?.let { d -> frame.rowDateSp(d, large) }, liveTick(context, it, DeskTileKind.Checklist, list.fillId))
    }
        .ifEmpty { doneLeafRows(list.items).map { DeskWidgetRow(it.text, null, check = null, open = open, large = large) } }
    val count = if (items.tasks.isEmpty()) list.checkedCount else rows.size

    when {
        frame.height == DeskWidgetHeight.Line -> OneLine(colors, open, frame, phrase, name, null)

        frame.height == DeskWidgetHeight.Low -> Field(colors, open, horizontal = 13.dp, top = 5.dp, centered = true) {
            val inner = frame.widthDp - 26f
            val wordsDp = maxOf(frame.phraseWidth(phrase, 23f), frame.width(name, 13f))
            // The next item beside the words, when it stands there whole.
            val next = rows.firstOrNull()?.takeIf { chip == null && frame.wraps(it.title, ROW_TITLE_SP, inner - wordsDp - 57f, lines = 2) }
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = if (next == null) GlanceModifier.defaultWeight() else GlanceModifier.width(wordsDp.dp)) {
                    Label(name, 13f, colors.soft)
                    PhraseAndChip(frame, phrase, chip, if (next == null) inner else wordsDp + 1f, 23f)
                }
                if (next != null) {
                    Spacer(GlanceModifier.width(10.dp))
                    Box(modifier = GlanceModifier.defaultWeight()) { BoxRow(colors, next, 52f, titleLines = 2) }
                }
            }
        }

        frame.height == DeskWidgetHeight.Short -> Field(colors, open, horizontal = 6.dp, top = 6.dp) {
            val head = GlanceModifier.padding(horizontal = 7.dp)
            // The name goes first when the letters are large: the phrase and the row are what the widget is for.
            if (frame.line(13f) + frame.line(21f) + DESK_ROW_HEIGHT_DP + 12f <= frame.heightDp + 2f) Label(name, 13f, colors.soft, head)
            PhraseAndChip(frame, phrase, chip, frame.widthDp - 26f, 21f, head)
            Spacer(GlanceModifier.defaultWeight())
            if (rows.isNotEmpty()) BoxRow(colors, rows.first(), DESK_ROW_HEIGHT_DP, titleLines = if (rows.first().late) 1 else 2)
        }

        frame.width == DeskWidgetWidth.Wide -> Field(colors, open, horizontal = 8.dp, top = 8.dp) {
            // The words get the width their longest one needs; an overdue count that still does not fit is a number.
            val asideDp = listOf(92f, 104f, 116f, 128f, 140f).filter { it in minOf(frame.widthDp * 0.34f, 140f)..maxOf(116f, frame.widthDp * 0.42f) }.let { sizes ->
                val wordsFit = { aside: Float -> phrase.split(' ').all { frame.fits(it, MIN_READABLE_SP, aside - 13f) } }
                val nameFits = { aside: Float -> name.split(' ').all { frame.fits(it, MIN_READABLE_SP, aside - 13f) } }
                val chipFits = { aside: Float -> chip == null || frame.fits(chip, MIN_READABLE_SP, aside - 25f) }
                val nameStarts = { aside: Float -> frame.fits(name.substringBefore(' '), MIN_READABLE_SP, aside - 13f) }
                sizes.firstOrNull { wordsFit(it) && chipFits(it) && nameFits(it) }
                    ?: sizes.lastOrNull { wordsFit(it) && chipFits(it) }
                    ?: sizes.firstOrNull { wordsFit(it) && nameStarts(it) }
                    ?: sizes.firstOrNull(wordsFit)
                    ?: sizes.last()
            }
            Row(modifier = GlanceModifier.fillMaxSize()) {
                Column(modifier = GlanceModifier.width(asideDp.dp).fillMaxHeight().padding(start = 7.dp, top = 3.dp, end = 6.dp)) {
                    // Beside the pad there is height to spare: the name is written out, its longest word in one piece.
                    val wordsDp = asideDp - 13f
                    val nameSp = frame.wordsSp(name, wordsDp, frame.nameSp()).coerceAtLeast(MIN_READABLE_SP)
                    val room = frame.heightDp - 24f - frame.phraseLine(frame.countSp()) - frame.line(12.5f) * 2
                    val nameLines = (room / frame.line(nameSp)).toInt().coerceIn(1, 4).let { frame.wholeLines(name, nameSp, wordsDp, it) }
                    ChecklistWords(frame, colors, name, phrase, doneOf, chip, wordsDp, nameSp = nameSp, nameLines = nameLines)
                }
                Pad(frame, colors, rows, count, frame.widthDp - 16f - asideDp, frame.heightDp - 16f, GlanceModifier.defaultWeight().fillMaxHeight(), startDp = 11f)
            }
        }

        else -> Field(colors, open, horizontal = 6.dp, top = 9.dp, bottom = 6.dp) {
            val taller = frame.height > DeskWidgetHeight.Tall
            val note = doneOf.takeIf { taller }
            val late = chip.takeIf { taller }
            // With large letters the words get smaller until two items stand under them whole.
            val twoRows = when (items.overdue) {
                0 -> 2 * deskOneLineRowDp(frame.fontScale)
                1 -> frame.lateRowDp(rows.first()) + if (rows.size > 1) PAD_TIGHT_ROW_DP else 0f
                else -> 2 * frame.lateRowDp(rows.first())
            }
            val room = frame.heightDp - 17f - PAD_TOP_DP - twoRows
            val (nameSp, countSp) = listOf(frame.nameSp() to frame.countSp(), 12.5f to 23.5f, 11.5f to 21f, MIN_READABLE_SP to 19f, 0f to 22f).let { sizes ->
                sizes.firstOrNull { (n, c) -> frame.line(n) + frame.phraseLine(c) <= room } ?: sizes.last()
            }
            Column(modifier = GlanceModifier.fillMaxWidth().padding(horizontal = 7.dp)) {
                ChecklistWords(frame, colors, name, phrase, note, late, frame.widthDp - 26f, beside = chip.takeIf { !taller }, nameSp, countSp)
            }
            val head = frame.line(nameSp) + frame.phraseLine(countSp) + if (note != null || late != null) frame.line(frame.noteSp()) else 0f
            Pad(
                frame, colors, rows, count, frame.widthDp - 12f, frame.heightDp - 17f - head,
                GlanceModifier.fillMaxWidth().defaultWeight().padding(top = 2.dp), startDp = 7f, titleLines = 2,
            )
        }
    }
}

/** What stands next to the count on the Checklist tile: the pad (the words get a third of the tile), the overdue [chip] or the next item. */
private fun DeskWidgetFrame.besidePhraseDp(chip: String?): Float = when {
    width == DeskWidgetWidth.Wide && height > DeskWidgetHeight.Short -> widthDp - 28f - (minOf(widthDp * 0.34f, 140f) - 13f)
    chip != null -> if (roomy()) 0f else width(chip, 12f) + 18f
    height == DeskWidgetHeight.Low && width != DeskWidgetWidth.Narrow -> NEXT_ITEM_DP
    else -> 0f
}

/** The ring and a title of a few letters. */
private const val NEXT_ITEM_DP = 130f

// Two launcher rows hold the name, the count and two items; from three on there is room for the mockup's letters.
private fun DeskWidgetFrame.roomy() = height > DeskWidgetHeight.Tall
private fun DeskWidgetFrame.nameSp() = if (roomy()) sp(13.5f, 17f) else 13.5f
private fun DeskWidgetFrame.countSp() = if (roomy()) sp(26f, 30f) else 26f
private fun DeskWidgetFrame.noteSp() = if (roomy()) sp(12.5f, 15f) else 12.5f

@Composable
private fun ChecklistWords(
    frame: DeskWidgetFrame,
    colors: AppTileColors,
    name: String,
    phrase: String,
    note: String?,
    chip: String?,
    widthDp: Float,
    beside: String? = null,
    nameSp: Float = frame.nameSp(),
    countSp: Float = frame.countSp(),
    nameLines: Int = 1,
) {
    if (nameSp > 0f) Label(name, nameSp, colors.soft, maxLines = nameLines)
    PhraseAndChip(frame, phrase, beside, widthDp, countSp)
    when {
        chip != null -> frame.chip(chip, widthDp)?.let { AlertChip(it) }
        note != null -> Label(note, if (frame.width == DeskWidgetWidth.Wide) 12.5f else frame.phraseSp(note, widthDp, frame.noteSp()), colors.soft, maxLines = 2)
    }
}

/** An overdue row of the pad: its title and its date. */
private fun DeskWidgetFrame.lateRowDp(row: DeskWidgetRow, titleLines: Int = 1): Float =
    line(row.titleSp) * titleLines + line(row.metaSp) + LATE_ROW_BLANK_DP

/** A ring-bound pad with whole rows on it, [count] of them in the list; ruled lines when there are none. Its rings are drawn; the paper and the rows are native. */
@Composable
private fun Pad(
    frame: DeskWidgetFrame,
    colors: AppTileColors,
    rows: List<DeskWidgetRow>,
    count: Int,
    widthDp: Float,
    heightDp: Float,
    modifier: GlanceModifier,
    startDp: Float,
    titleLines: Int = 1,
) {
    val context = LocalContext.current
    Box(modifier = modifier, contentAlignment = Alignment.TopCenter) {
        Column(modifier = GlanceModifier.fillMaxSize().padding(top = 6.dp)) {
            Column(modifier = GlanceModifier.fillMaxSize().shape(R.drawable.desk_panel_shape, AppTilePalette.Paper).padding(top = 12.dp)) {
                val rowDp = deskOneLineRowDp(frame.fontScale)
                val space = heightDp - PAD_TOP_DP
                if (rows.isEmpty()) {
                    BlankLines((space / rowDp).toInt())
                } else {
                    val moreDp = frame.line(12.5f) + 7f
                    val late = rows.count { it.late }
                    val plain = if (late > 0) PAD_TIGHT_ROW_DP else rowDp
                    // A late title takes its second line only where that costs no row.
                    val (lateLines, plan) = (titleLines downTo 1)
                        .map { it to deskLateRowPlan(space, count, late, plain, frame.lateRowDp(rows.first(), it), moreDp) }
                        .let { plans -> plans.firstOrNull { it.second.rows >= plans.last().second.rows } ?: plans.last() }
                    val lateDp = frame.lateRowDp(rows.first(), lateLines).takeIf { late > 0 }
                    val lateShown = minOf(late, plan.rows)
                    val each = (space - (if (plan.more) moreDp else 0f) - lateShown * (lateDp ?: 0f)) / (plan.rows - lateShown + plan.spare).coerceAtLeast(1)
                    val lines = if (each >= rows.first().titleSp * frame.fontScale * TWO_LINES) titleLines else 1
                    PaperRows(colors, rows, plan, context.getString(R.string.desk_widget_more, count - plan.rows), startDp, lines, lateDp, lateLines)
                }
            }
        }
        Drawn(widthDp, RINGS_DP, colors, GlanceModifier.fillMaxWidth().height(RINGS_DP.dp)) { drawDeskPad(colors) }
    }
}

private const val PAD_TOP_DP = 18f

/** Between the date of an overdue row and the line under it: a "р" must not touch it. */
private const val LATE_ROW_BLANK_DP = 4f

/** Letters of two lines, without the blank above and below them, in ems. */
private const val TWO_LINES = 2.2f

/** A rod lower than this has dashes on it, not beads. */
private const val BEAD_MIN_DP = 14f

/** The rings end 14dp down and their holes at 16.5dp. */
private const val RINGS_DP = 17f

// ─── Progress ────────────────────────────────────────────────────────────────

@Composable
internal fun ProgressTile(list: ChecklistWidgetData, now: Long) {
    val context = LocalContext.current
    val frame = rememberFrame()
    val colors = AppTilePalette.ofList(list.checklistId)
    val open = openChecklist(list.checklistId, list.fillId.takeIf { list.fillName != null })
    val total = list.totalCount
    val done = list.checkedCount
    val name = list.fillName ?: list.name
    val phrase = when {
        total == 0 -> context.getString(R.string.widget_no_items)
        done == total -> context.getString(R.string.desk_widget_all_done, total)
        else -> context.getString(R.string.desk_widget_of, done, total)
    }
    val next = DeskOpenItems(list, now, TimeZone.currentSystemDefault()).tasks.firstOrNull()

    when {
        frame.height == DeskWidgetHeight.Line -> OneLine(colors, open, frame, phrase, name, null)

        frame.height == DeskWidgetHeight.Low -> Field(colors, open, horizontal = 13.dp, top = 5.dp, centered = true) {
            if (frame.width == DeskWidgetWidth.Narrow) {
                // The beads always stand here; the words get smaller for them, then the name goes.
                val room = frame.heightDp - 12f - BEAD_MIN_DP
                val (nameSp, countSp) = listOf(12.5f to 19f, 11.5f to 17f, MIN_READABLE_SP to 15f).firstOrNull { (n, c) -> frame.line(n) + frame.phraseLine(c) <= room } ?: (0f to 19f)
                if (nameSp > 0f) Label(name, nameSp, colors.soft)
                Phrase(frame, phrase, frame.widthDp - 26f, countSp)
                Spacer(GlanceModifier.height(2.dp))
                val beadsDp = room + BEAD_MIN_DP - frame.line(nameSp) - frame.phraseLine(countSp)
                Beads(colors, done, total, frame.widthDp - 26f, beadsDp.coerceAtMost(26f), DeskAbacusMax, GlanceModifier.fillMaxWidth())
            } else {
                val w = (frame.widthDp - 34f) / 2
                Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Label(name, 13f, colors.soft)
                        Phrase(frame, phrase, w, 23f)
                    }
                    Spacer(GlanceModifier.width(8.dp))
                    Beads(colors, done, total, w, 48f, perRow = 6, modifier = GlanceModifier.width(w.dp))
                }
            }
        }

        else -> Field(colors, open, horizontal = 6.dp, top = 10.dp, bottom = 6.dp) {
            val short = frame.height == DeskWidgetHeight.Short
            val narrow = frame.width == DeskWidgetWidth.Narrow
            val inner = frame.widthDp - 28f
            val head = GlanceModifier.padding(horizontal = 8.dp)
            val nameSp = if (short) 14f else frame.sp(14f, 16.5f)
            val countSp = if (short) 22f else frame.sp(26f, 30f)
            Label(name, nameSp, colors.soft, head)
            Phrase(frame, phrase, inner, countSp, head)
            // A 2×2 widget is the count and its beads; a larger one has room for what comes next.
            val nextTask = next.takeIf { frame.height > DeskWidgetHeight.Tall || (frame.height == DeskWidgetHeight.Tall && !narrow) }
            val nextDp = if (nextTask != null) deskTwoLineRowDp(frame.fontScale) else 0f
            val room = frame.heightDp - 30f - frame.line(nameSp) - frame.line(countSp) - nextDp
            val perRow = if (narrow) 5 else 6
            val rods = ceil(total / perRow.toFloat()).toInt().coerceAtLeast(1)
            Spacer(GlanceModifier.defaultWeight())
            Beads(colors, done, total, inner, room.coerceAtMost(rods * 52f + 6f).coerceAtLeast(18f), perRow, head.fillMaxWidth())
            if (nextTask != null) {
                Spacer(GlanceModifier.defaultWeight())
                BoxRow(
                    colors,
                    DeskWidgetRow(nextTask.item.text, context.getString(R.string.desk_widget_next), toggleAction(context, nextTask, DeskTileKind.Progress, list.fillId), open),
                    nextDp,
                )
            } else {
                Spacer(GlanceModifier.height(if (short) 4.dp else 8.dp))
            }
        }
    }
}

/** A bead per item, or a bar when there are too many of them or too little height for beads. */
@Composable
private fun Beads(colors: AppTileColors, done: Int, total: Int, widthDp: Float, heightDp: Float, perRow: Int, modifier: GlanceModifier) {
    if (total == 0) return
    if (total > DeskAbacusMax || heightDp < ceil(total / perRow.toFloat()) * BEAD_MIN_DP) {
        Drawn(widthDp, 14f, listOf(colors, done, total), modifier.height(14.dp), ContentScale.FillBounds) { drawDeskBar(colors, done.toFloat() / total) }
    } else {
        Drawn(widthDp, heightDp, listOf(colors, done, total, perRow), modifier.height(heightDp.dp), ContentScale.FillBounds) {
            drawDeskAbacus(colors, done.toFloat(), total, perRow)
        }
    }
}

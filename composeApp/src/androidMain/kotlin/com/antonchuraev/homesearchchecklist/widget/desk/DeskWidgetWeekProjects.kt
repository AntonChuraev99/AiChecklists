package com.antonchuraev.homesearchchecklist.widget.desk

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.action.clickable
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
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.TextAlign
import com.antonchuraev.aichecklists.R
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTileColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskBricksMax
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.deskBricksDrawn
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.drawDeskFolderStack
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.weekAheadTile
import com.antonchuraev.homesearchchecklist.widget.data.WidgetProjectSummary
import kotlinx.datetime.TimeZone

// ─── Week ahead ──────────────────────────────────────────────────────────────

/** The whole tile opens Calendar (per-day targets would be under 48dp). */
@Composable
internal fun WeekAheadTile(tasks: List<DeskTask>, now: Long) {
    val context = LocalContext.current
    val frame = rememberFrame()
    val zone = TimeZone.currentSystemDefault()
    val colors = AppTilePalette.Lilac
    val week = weekAheadTile(tasks, now, zone)
    val count = week.days.sumOf { it.count }
    val beyond = week.nextBeyondWeekEpochDay
    val phrase = when {
        count > 0 -> context.resources.getQuantityString(R.plurals.desk_widget_things, count, count)
        beyond != null -> context.getString(R.string.desk_widget_quiet_week)
        else -> context.getString(R.string.desk_widget_free_week)
    }
    // From the longest wording to the shortest.
    val captions = when {
        count > 0 -> listOf(context.getString(R.string.desk_widget_this_week))
        beyond != null -> (beyond * DAY_MILLIS + noonOffset(now, zone)).let { at -> listOf(dayLabel(context, at), shortDateLabel(context, at)) }
            .map { context.getString(R.string.desk_widget_next_value, it) }
        else -> emptyList()
    }
    // "Next: Dec 30" is news and may take two lines; "this week" stands whole in one or goes.
    val caption = { widthDp: Float -> frame.caption(captions, widthDp, lines = if (count > 0) 1 else 2) }
    val open = openDestination(context, DeskWidgetIntents.Destination.Calendar)
    val narrow = frame.width == DeskWidgetWidth.Narrow

    when {
        frame.height == DeskWidgetHeight.Line -> OneLine(colors, open, frame, phrase, captions.firstOrNull(), null, middleShort = captions.lastOrNull())

        frame.height <= DeskWidgetHeight.Short -> Field(colors, open, horizontal = if (narrow) 9.dp else 12.dp, top = 7.dp, centered = true) {
            if (frame.width == DeskWidgetWidth.Wide) {
                Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    val both = frame.widthDp - 32f
                    val said = captions.lastOrNull()?.let { boldTextWidth(it, MIN_READABLE_SP) * frame.fontScale } ?: 0f
                    val chart = when {
                        said <= both - WEEK_CHART_DP && frame.wraps(phrase, MIN_READABLE_SP, both - WEEK_CHART_DP, lines = 1) -> WEEK_CHART_DP
                        // Nothing stands on the days: their first letters are enough.
                        count == 0 -> WEEK_CHART_EMPTY_DP
                        // The days give the caption what their short names can spare.
                        else -> (both - said).takeIf { it >= weekdayWidth(context, frame, week, now) * week.days.size } ?: WEEK_CHART_DP
                    }
                    val words = both - chart
                    Column(modifier = GlanceModifier.width(words.dp)) { WeekWords(frame, colors, phrase, caption(words), words, 22f) }
                    Spacer(GlanceModifier.width(8.dp))
                    WeekBricks(frame, colors, week, now, chart, frame.heightDp - 14f, GlanceModifier.defaultWeight().fillMaxHeight())
                }
            } else {
                val words = frame.widthDp - if (narrow) 18f else 24f
                WeekWords(frame, colors, phrase, caption(words), words, 21f)
                val room = frame.heightDp - 18f - frame.line(21f) - frame.line(12.5f)
                if (frame.height == DeskWidgetHeight.Short && room >= 24f) {
                    WeekBricks(frame, colors, week, now, frame.widthDp - 24f, room, GlanceModifier.fillMaxWidth().defaultWeight().padding(top = 4.dp), names = false)
                }
            }
        }

        else -> Field(colors, open, horizontal = 8.dp, top = 11.dp, bottom = 8.dp) {
            val inner = frame.widthDp - 28f
            // "Next: Wed, Dec 30" is news and gets its own line; "this week" goes beside the count or nowhere.
            val inline = !narrow && count > 0
            val under = caption(inner)
            Column(modifier = GlanceModifier.fillMaxWidth().padding(horizontal = 6.dp)) { WeekWords(frame, colors, phrase, under, inner, frame.sp(26f, 30f), inline = inline) }
            val head = frame.line(frame.sp(26f, 30f)) + if (!inline && under != null) frame.line(under.sp) * under.lines else 0f
            val rowDp = deskTwoLineRowDp(frame.fontScale) + if (narrow) frame.line(ROW_TITLE_SP) * 0.75f else 0f
            // The chart keeps 46dp and its days; what is left holds the nearest things.
            val plan = deskRowPlan(frame.heightDp - 27f - head - 46f - frame.line(DAY_SP), week.agenda.size, rowDp, Float.MAX_VALUE)
            val boxDp = plan.rows * rowDp
            WeekBricks(
                frame, colors, week, now, inner, frame.heightDp - 27f - head - boxDp,
                GlanceModifier.fillMaxWidth().defaultWeight().padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            )
            if (plan.rows > 0) {
                Column(modifier = GlanceModifier.fillMaxWidth().height(boxDp.dp).shape(R.drawable.desk_panel_shape, colors.box)) {
                    week.agenda.take(plan.rows).forEach { row ->
                        val time = timeLabel(context, row.dueAtMillis)
                        val weekday = weekdayLabel(context, row.dueAtMillis)
                        val at = if (!narrow) "$weekday · $time" else if (dayOf(row.dueAtMillis, zone) == dayOf(now, zone)) time else weekday
                        TaskRow(
                            DeskWidgetRow(row.task.item.text, at, toggleAction(context, row.task, DeskTileKind.WeekAhead), openChecklist(row.task.checklistId)),
                            colors.soft, AppTilePalette.Ink, colors.soft, if (narrow) 9f else 11f, GlanceModifier.defaultWeight(), titleLines = if (narrow) 2 else 1,
                        )
                    }
                }
            }
        }
    }
}

private const val WEEK_CHART_DP = 146f
private const val WEEK_CHART_EMPTY_DP = 100f

private class WeekCaption(val text: String, val sp: Float, val lines: Int)

/** The first of [wordings] that stands whole in one line of [widthDp], else the last of them in [lines], else none. */
private fun DeskWidgetFrame.caption(wordings: List<String>, widthDp: Float, lines: Int): WeekCaption? =
    wordings.firstNotNullOfOrNull { text -> fitSp(text, widthDp, 12.5f)?.let { WeekCaption(text, it, 1) } }
        ?: wordings.lastOrNull()?.takeIf { lines > 1 && wraps(it, MIN_READABLE_SP, widthDp, lines) }?.let { WeekCaption(it, MIN_READABLE_SP, lines) }

/** How wide a day's short name stands under the chart. */
private fun weekdayWidth(context: Context, frame: DeskWidgetFrame, week: DeskTileData.WeekAhead, now: Long): Float {
    val noon = noonOffset(now, TimeZone.currentSystemDefault())
    return week.days.maxOf { boldTextWidth(weekdayLabel(context, it.epochDay * DAY_MILLIS + noon), DAY_SP) } * frame.fontScale
}

@Composable
private fun WeekWords(
    frame: DeskWidgetFrame,
    colors: AppTileColors,
    phrase: String,
    caption: WeekCaption?,
    widthDp: Float,
    sp: Float,
    inline: Boolean = false,
) {
    val size = frame.phraseSp(phrase, widthDp, sp)
    val rest = widthDp - boldTextWidth(phrase, size) * frame.fontScale - 6f
    if (inline) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label(phrase, size, AppTilePalette.Ink, weight = FontWeight.Bold)
            if (caption != null && frame.fits(caption.text, 13f, rest)) Label(caption.text, 13f, colors.soft, GlanceModifier.padding(start = 6.dp, top = 5.dp))
        }
    } else {
        // With no caption the phrase may take its line.
        if (caption == null && ' ' in phrase && !frame.fits(phrase, minOf(sp, 21f), widthDp - 2f)) {
            Label(phrase, frame.wrapSp(phrase, widthDp - 2f, minOf(sp, 21f), lines = 2), AppTilePalette.Ink, maxLines = 2, weight = FontWeight.Bold)
        } else {
            Phrase(frame, phrase, widthDp, if (caption != null && caption.lines > 1) 15f else sp)
        }
        if (caption != null) Label(caption.text, caption.sp, colors.soft, maxLines = caption.lines)
    }
}

private const val DAY_SP = 11.5f
private const val EMPTY_DAYS_DP = 12f

private fun hiddenThings(count: Int): Int = count - deskBricksDrawn(count)

/**
 * The days whose "+9" is written over their bricks: whole, or not at all. A number wider than its column needs lower
 * bricks beside it, and of two that would touch the larger one stands.
 */
private fun numberedDays(frame: DeskWidgetFrame, counts: List<Int>, columnDp: Float): List<Int> {
    val chosen = mutableListOf<Int>()
    counts.indices.filter { hiddenThings(counts[it]) > 0 }.sortedByDescending { counts[it] }.forEach { i ->
        val beside = listOf(i - 1, i + 1)
        val fits = { roomDp: Float -> frame.fits("+${hiddenThings(counts[i])}", MIN_READABLE_SP, roomDp) }
        val room = fits(columnDp) || (beside.none { it in chosen } && (fits(columnDp + BRICK_GAP_DP) || beside.all { (counts.getOrNull(it) ?: 0) < DeskBricksMax }))
        if (room) chosen += i
    }
    return chosen
}

/** The blank between two columns of bricks. */
private const val BRICK_GAP_DP = 3f

/** Seven days: a brick per thing, the day's name under it, today in cream. TalkBack hears every day's count. */
@Composable
private fun WeekBricks(
    frame: DeskWidgetFrame,
    colors: AppTileColors,
    week: DeskTileData.WeekAhead,
    now: Long,
    widthDp: Float,
    heightDp: Float,
    modifier: GlanceModifier,
    names: Boolean = true,
) {
    val context = LocalContext.current
    val noon = noonOffset(now, TimeZone.currentSystemDefault())
    val labels = week.days.map { weekdayLabel(context, it.epochDay * DAY_MILLIS + noon) }
    // The day's short name where seven of them fit; its first letter where they do not.
    val column = widthDp / week.days.size
    val letters = labels.any { !frame.fits(it, DAY_SP, column) }
    val bricksDp = (heightDp - if (names) frame.line(DAY_SP) else 0f).coerceAtLeast(24f)
    val spoken = week.days.mapIndexed { i, day ->
        "${labels[i]}: ${context.resources.getQuantityString(R.plurals.desk_widget_things, day.count, day.count)}"
    }.joinToString()
    Column(modifier = modifier.semantics { contentDescription = spoken }) {
        val empty = week.days.all { it.count == 0 }
        Box(modifier = GlanceModifier.fillMaxWidth().defaultWeight(), contentAlignment = if (empty) Alignment.BottomStart else Alignment.TopStart) {
            if (empty) {
                // Only the days' ground lines: no picture of the emptiness above them.
                Drawn(widthDp, EMPTY_DAYS_DP, week.days, GlanceModifier.fillMaxWidth().height(EMPTY_DAYS_DP.dp), ContentScale.FillBounds) { drawWeekBricks(colors, week.days) }
            } else {
                // "+9" stands in the top quarter; where its letters are taller than that, the bricks are lower.
                val slot = if (week.days.any { it.count > DeskBricksMax }) frame.line(MIN_READABLE_SP) * 0.85f else 0f
                val drawnDp = minOf(bricksDp, (bricksDp - slot) * 4 / 3)
                Column(modifier = GlanceModifier.fillMaxSize()) {
                    if (drawnDp < bricksDp) Spacer(GlanceModifier.height((bricksDp - drawnDp).dp))
                    Drawn(widthDp, drawnDp, week.days, GlanceModifier.fillMaxWidth().defaultWeight(), ContentScale.FillBounds) { drawWeekBricks(colors, week.days) }
                }
            }
            // The top slot of a full column. A row of its own for each: a number wider than its column takes what it
            // needs, and the equal blanks around it keep it over its day at any width.
            numberedDays(frame, week.days.map { it.count }, column).forEach { i ->
                val day = week.days[i]
                val more = "+${hiddenThings(day.count)}"
                Row(modifier = GlanceModifier.fillMaxWidth()) {
                    repeat(i) { Spacer(GlanceModifier.defaultWeight()) }
                    Label(
                        text = more,
                        sp = MIN_READABLE_SP,
                        color = if (day.isToday) AppTilePalette.Ink else colors.soft,
                        modifier = if (frame.fits(more, MIN_READABLE_SP, column)) GlanceModifier.defaultWeight() else GlanceModifier,
                        weight = FontWeight.Bold,
                        align = TextAlign.Center,
                    )
                    repeat(week.days.lastIndex - i) { Spacer(GlanceModifier.defaultWeight()) }
                }
            }
        }
        if (names) {
            Row(modifier = GlanceModifier.fillMaxWidth()) {
                week.days.forEachIndexed { i, day ->
                    Label(
                        text = if (letters) labels[i].take(1).uppercase() else labels[i],
                        sp = DAY_SP,
                        color = if (day.isToday) AppTilePalette.Ink else colors.soft,
                        modifier = GlanceModifier.defaultWeight(),
                        weight = if (day.isToday) FontWeight.Bold else FontWeight.Normal,
                        align = TextAlign.Center,
                    )
                }
            }
        }
    }
}

// ─── Projects ────────────────────────────────────────────────────────────────

@Composable
internal fun ProjectsTile(projects: List<WidgetProjectSummary>) {
    val context = LocalContext.current
    val frame = rememberFrame()
    val colors = AppTilePalette.Amber
    val open = projects.sumOf { it.openCount }
    // As on Home: a project with nothing in it is not a finished one.
    val allDone = projects.isNotEmpty() && projects.all { it.totalCount > 0 && it.openCount == 0 }
    val phrase = when {
        projects.isEmpty() -> context.getString(R.string.desk_widget_no_projects)
        allDone -> context.getString(R.string.desk_widget_projects_all_done)
        else -> context.getString(R.string.desk_widget_phrase_open, open)
    }
    val counted = if (allDone) R.plurals.desk_widget_projects_finished else R.plurals.desk_widget_projects_count
    val count = if (projects.isEmpty()) "" else context.resources.getQuantityString(counted, projects.size, projects.size)
    val fractions = projects.map { if (it.totalCount == 0) 0f else 1f - it.openCount.toFloat() / it.totalCount }
    val low = frame.height == DeskWidgetHeight.Low
    val narrow = frame.width == DeskWidgetWidth.Narrow
    val beside = low || (frame.height == DeskWidgetHeight.Short && !narrow)
    // The number and its word on two lines, the folders beside them; the second phrase gives way.
    val pair = low && projects.isNotEmpty() &&
        if (narrow) frame.widthDp >= DESK_PAIR_MIN_DP else frame.fitSp(count, frame.widthDp - 24f - 66f, 13f) == null

    when {
        frame.height == DeskWidgetHeight.Line -> OneLine(
            colors, openApp(), frame, phrase, count, null,
            middleShort = context.resources.getQuantityString(R.plurals.desk_widget_projects_count, projects.size, projects.size),
        )

        pair -> ProjectsPair(frame, colors, phrase, count.takeIf { allDone }, fractions.take(3))

        low || projects.isEmpty() -> Field(colors, openApp(), horizontal = 12.dp, top = if (low) 5.dp else 12.dp, centered = beside) {
            // With no project yet the folders are empty ones: the shape says what will be here.
            val folders = fractions.take(3).ifEmpty { listOf(0f, 0f, 0f) }
            val stack: @Composable () -> Unit = {
                Drawn(58f, 60f, folders, GlanceModifier.width(58.dp).height(60.dp)) { drawDeskFolderStack(colors, folders) }
            }
            val words: @Composable (Float) -> Unit = { width ->
                if (projects.isEmpty()) {
                    Label(phrase, frame.wordsSp(phrase, width, if (low) 15f else 19f), AppTilePalette.Ink, maxLines = if (low) 2 else 3, weight = FontWeight.Bold)
                } else {
                    Phrase(frame, phrase, width, 24f)
                    frame.fitSp(count, width, 13f)?.let { Label(count, if (frame.fits(count, 13f, width)) 13f else it, colors.soft) }
                }
            }
            if (beside && !narrow) {
                Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = GlanceModifier.defaultWeight()) { words(frame.widthDp - 24f - 66f) }
                    stack()
                }
            } else {
                words(frame.widthDp - 24f)
                if (frame.height > DeskWidgetHeight.Short) {
                    Spacer(GlanceModifier.defaultWeight())
                    stack()
                }
            }
        }

        else -> Field(colors, openApp(), horizontal = 8.dp, top = 9.dp, bottom = 8.dp) {
            val inner = frame.widthDp - 16f
            val side = if (frame.fitSp(phrase, inner - 12f, 26f) != null) 6f else 1f
            val sp = frame.phraseSp(phrase, inner - 2 * side, if (frame.height >= DeskWidgetHeight.Tall) frame.sp(26f, 30f) else 26f)
            val rest = inner - 18f - boldTextWidth(phrase, sp) * frame.fontScale
            Row(modifier = GlanceModifier.fillMaxWidth().padding(start = side.dp, end = side.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Label(phrase, sp, AppTilePalette.Ink, weight = FontWeight.Bold)
                if (frame.fits(count, 13f, rest)) Label(count, 13f, colors.soft, GlanceModifier.padding(start = 6.dp, top = 5.dp))
            }
            Folders(frame, colors, projects, fractions, inner, frame.heightDp - 21f - frame.line(sp))
        }
    }
}

/**
 * One line of the launcher: the number large, its word under it, the folders beside them. The words take the
 * width they need; the folders get smaller and then stand partly past the tile's end.
 *
 * @param finished "3 projects finished", said instead of the number.
 */
@Composable
private fun ProjectsPair(frame: DeskWidgetFrame, colors: AppTileColors, phrase: String, finished: String?, folders: List<Float>) {
    val inner = frame.widthDp - PAIR_START_DP
    val number = phrase.filter { it.isDigit() }
    val word = phrase.filterNot { it.isDigit() }.trim()
    // What the words may take while the smallest whole stack still stands beside them.
    val most = inner - PAIR_GAP_DP - STACK_MIN_DP - PAIR_START_DP
    val wordSp = frame.phraseSp(word, most, frame.sp(12.5f, 14f))
    // The number takes all the height the word leaves, whatever the font setting.
    val numberSp = frame.tallSp(number, most, minOf(NUMBER_MAX_DP, (frame.heightDp - 10f - frame.line(wordSp)) / deskLineDp(1f, 1f)))
    val least = finished?.let { text ->
        listOf(15f, 14f, 13f, 12f).map { frame.twoLineWidth(text, it) }.firstOrNull { it <= most } ?: frame.twoLineWidth(text, MIN_READABLE_SP)
    } ?: maxOf(boldTextWidth(word, wordSp), boldTextWidth(number, numberSp)).times(frame.fontScale)
    val wordsDp = if (finished == null) least else maxOf(least, inner - PAIR_GAP_DP - STACK_DP - PAIR_START_DP)
    val rest = inner - wordsDp - PAIR_GAP_DP
    val whole = (rest - PAIR_START_DP).coerceAtMost(STACK_DP).takeIf { it >= STACK_MIN_DP }
    val stackDp = whole ?: STACK_CUT_DP
    val shownDp = whole ?: rest
    Field(colors, openApp(), horizontal = 0.dp, top = 5.dp, centered = true) {
        Row(modifier = GlanceModifier.fillMaxWidth().padding(start = PAIR_START_DP.dp, end = if (whole == null) 0.dp else PAIR_START_DP.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                if (finished == null) {
                    Label(number, numberSp, AppTilePalette.Ink, weight = FontWeight.Bold)
                    Label(word, wordSp, AppTilePalette.Ink, weight = FontWeight.Bold)
                } else {
                    Label(finished, frame.wrapSp(finished, wordsDp, 15f, lines = 2), AppTilePalette.Ink, weight = FontWeight.Bold, maxLines = 2)
                }
            }
            if (shownDp >= STACK_SHOWN_MIN_DP) {
                val high = stackDp * 60f / 58f
                // The usual stack, scaled: drawn this small it would lose its third folder.
                Drawn(shownDp, high, folders, GlanceModifier.width(shownDp.dp).height(high.dp)) {
                    scale(stackDp / 58f, pivot = Offset.Zero) {
                        inset(0f, 0f, size.width - 58.dp.toPx(), size.height - 60.dp.toPx()) { drawDeskFolderStack(colors, folders) }
                    }
                }
            }
        }
    }
}

private const val PAIR_START_DP = 10f
private const val PAIR_GAP_DP = 5f
private const val NUMBER_MAX_DP = 30f
private const val STACK_DP = 46f
private const val STACK_MIN_DP = 28f

/** The stack that runs past the tile's end, and the least of it worth showing. */
private const val STACK_CUT_DP = 40f
private const val STACK_SHOWN_MIN_DP = 14f

/** A folder per project, whole ones only: its darker part is the share done, a tap opens the list. */
@Composable
private fun androidx.glance.layout.ColumnScope.Folders(
    frame: DeskWidgetFrame,
    colors: AppTileColors,
    projects: List<WidgetProjectSummary>,
    fractions: List<Float>,
    widthDp: Float,
    spaceDp: Float,
) {
    val context = LocalContext.current
    val narrow = frame.width == DeskWidgetWidth.Narrow
    val rows = deskRowPlan(spaceDp, projects.size, maxOf(FOLDER_STEP_DP, frame.line(14f) + 16f), Float.MAX_VALUE).rows
    if (rows == 0) return
    // Few projects in a tall widget: the folders stay folders, not cabinets.
    val step = (spaceDp / rows).coerceAtMost(FOLDER_STEP_MAX_DP)
    val fills = rows * FOLDER_STEP_MAX_DP >= spaceDp
    if (!fills) Spacer(GlanceModifier.defaultWeight())
    Box(modifier = GlanceModifier.fillMaxWidth().let { if (fills) it.defaultWeight() else it.height((step * rows).dp) }) {
        Drawn(widthDp, step * rows, listOf(fractions.take(rows), step), GlanceModifier.fillMaxSize(), ContentScale.FillBounds) {
            drawFolderRows(colors, fractions.take(rows))
        }
        Column(modifier = GlanceModifier.fillMaxSize()) {
            projects.take(rows).forEach { project ->
                val openText = context.getString(R.string.desk_widget_phrase_open, project.openCount)
                Row(
                    modifier = GlanceModifier.fillMaxWidth().defaultWeight().padding(start = 12.dp, end = 12.dp, top = 9.dp).clickable(openChecklist(project.checklistId)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Label(project.name, if (narrow) 14f else frame.sp(14f, 17f), colors.onPaper, GlanceModifier.defaultWeight())
                    Label(
                        text = if (narrow) project.openCount.toString() else openText,
                        sp = if (narrow) 13f else frame.sp(13f, 15.5f),
                        color = colors.onPaper,
                        modifier = GlanceModifier.padding(start = 6.dp).semantics { contentDescription = openText },
                        weight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

private const val FOLDER_STEP_DP = 42f
private const val FOLDER_STEP_MAX_DP = 104f

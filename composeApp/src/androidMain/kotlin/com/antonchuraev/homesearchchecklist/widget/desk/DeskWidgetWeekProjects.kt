package com.antonchuraev.homesearchchecklist.widget.desk

import androidx.compose.runtime.Composable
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
    val caption = when {
        count > 0 -> context.getString(R.string.desk_widget_this_week)
        beyond != null -> context.getString(R.string.desk_widget_next_value, dayLabel(context, beyond * DAY_MILLIS + noonOffset(now, zone)))
        else -> null
    }
    val open = openDestination(context, DeskWidgetIntents.Destination.Calendar)
    val narrow = frame.width == DeskWidgetWidth.Narrow

    when {
        frame.height == DeskWidgetHeight.Line -> OneLine(colors, open, frame, phrase, caption, null)

        frame.height <= DeskWidgetHeight.Short -> Field(colors, open, horizontal = 12.dp, top = 7.dp, centered = true) {
            if (frame.width == DeskWidgetWidth.Wide) {
                Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    val chart = 146f
                    val words = frame.widthDp - 32f - chart
                    Column(modifier = GlanceModifier.width(words.dp)) { WeekWords(frame, colors, phrase, caption, words, 22f) }
                    Spacer(GlanceModifier.width(8.dp))
                    WeekBricks(frame, colors, week, now, chart, frame.heightDp - 14f, GlanceModifier.defaultWeight().fillMaxHeight())
                }
            } else {
                WeekWords(frame, colors, phrase, caption, frame.widthDp - 24f, 21f, lines = if (frame.height == DeskWidgetHeight.Low) 1 else 2)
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
            Column(modifier = GlanceModifier.fillMaxWidth().padding(horizontal = 6.dp)) { WeekWords(frame, colors, phrase, caption, inner, frame.sp(26f, 30f), inline = inline) }
            val head = frame.line(frame.sp(26f, 30f)) + if (!inline && caption != null) frame.line(12.5f) else 0f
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

@Composable
private fun WeekWords(
    frame: DeskWidgetFrame,
    colors: AppTileColors,
    phrase: String,
    caption: String?,
    widthDp: Float,
    sp: Float,
    inline: Boolean = false,
    lines: Int = 2,
) {
    val size = frame.phraseSp(phrase, widthDp, sp)
    val rest = widthDp - boldTextWidth(phrase, size) * frame.fontScale - 6f
    if (inline) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label(phrase, size, AppTilePalette.Ink, weight = FontWeight.Bold)
            if (caption != null && frame.fits(caption, 13f, rest)) Label(caption, 13f, colors.soft, GlanceModifier.padding(start = 6.dp, top = 5.dp))
        }
    } else {
        // With no caption the phrase may take its line.
        if (caption == null && lines > 1) {
            Label(phrase, frame.wordsSp(phrase, widthDp - 2f, minOf(sp, 21f)), AppTilePalette.Ink, maxLines = 2, weight = FontWeight.Bold)
        } else {
            Label(phrase, size, AppTilePalette.Ink, weight = FontWeight.Bold)
        }
        if (caption != null) Label(caption, frame.phraseSp(caption, widthDp, 12.5f, minSp = 10.5f), colors.soft, maxLines = lines)
    }
}

private const val DAY_SP = 11.5f
private const val EMPTY_DAYS_DP = 12f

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
                Drawn(widthDp, bricksDp, week.days, GlanceModifier.fillMaxSize(), ContentScale.FillBounds) { drawWeekBricks(colors, week.days) }
            }
            if (week.days.any { it.count > DeskBricksMax }) {
                // The top slot of a full column, never a silent cut.
                Row(modifier = GlanceModifier.fillMaxWidth()) {
                    week.days.forEach { day ->
                        val hidden = day.count - deskBricksDrawn(day.count)
                        Label(
                            text = if (hidden > 0) "+$hidden" else "",
                            sp = frame.phraseSp("+$hidden", column, 11f / frame.fontScale, minSp = 6f),
                            color = if (day.isToday) AppTilePalette.Ink else colors.soft,
                            modifier = GlanceModifier.defaultWeight(),
                            weight = FontWeight.Bold,
                            align = TextAlign.Center,
                        )
                    }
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

    when {
        frame.height == DeskWidgetHeight.Line -> OneLine(colors, openApp(), frame, phrase, count, null)

        // Two columns: the number and its word on two lines, the folders beside them; the second phrase gives way.
        low && narrow && frame.widthDp >= DESK_PAIR_MIN_DP && projects.isNotEmpty() -> Field(colors, openApp(), horizontal = 12.dp, top = 5.dp, centered = true) {
            val folders = fractions.take(3)
            val stackDp = 46f
            val wordsDp = frame.widthDp - 24f - stackDp - 4f
            val text = if (allDone) count else phrase
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Label(text, frame.wrapSp(text, wordsDp, 19f, lines = 2), AppTilePalette.Ink, GlanceModifier.defaultWeight().padding(end = 4.dp), FontWeight.Bold, maxLines = 2)
                // The usual stack, scaled: drawn this small it would lose its third folder.
                Drawn(58f, 60f, folders, GlanceModifier.width(stackDp.dp).height((stackDp * 60f / 58f).dp)) { drawDeskFolderStack(colors, folders) }
            }
        }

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
                    Label(count, if (frame.fits(count, 13f, width)) 13f else frame.phraseSp(count, width, 13f, minSp = 8f), colors.soft)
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
            val sp = frame.phraseSp(phrase, inner - 12f, if (frame.height >= DeskWidgetHeight.Tall) frame.sp(26f, 30f) else 26f)
            val rest = inner - 18f - boldTextWidth(phrase, sp) * frame.fontScale
            Row(modifier = GlanceModifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Label(phrase, sp, AppTilePalette.Ink, weight = FontWeight.Bold)
                if (frame.fits(count, 13f, rest)) Label(count, 13f, colors.soft, GlanceModifier.padding(start = 6.dp, top = 5.dp))
            }
            Folders(frame, colors, projects, fractions, inner, frame.heightDp - 21f - frame.line(sp))
        }
    }
}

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

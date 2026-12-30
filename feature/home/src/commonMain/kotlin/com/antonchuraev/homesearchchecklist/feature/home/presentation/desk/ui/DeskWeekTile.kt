package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDeskShapes
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHeroDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskWeekAgendaRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskWeekDay
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val Colors = AppTilePalette.Lilac

/** Seven days as columns of bricks, one brick per thing; Large adds the nearest one as a row. */
@Composable
internal fun DeskWeekTile(data: DeskTileData.WeekAhead, size: DeskTileSize, env: DeskTileEnv, modifier: Modifier) {
    val count = data.days.sumOf { it.count }
    val later = data.nextBeyondWeekEpochDay
    val free = count == 0 && later == null
    val phrase = when {
        free -> stringResource(Res.string.desk_week_free)
        count == 0 -> stringResource(Res.string.desk_week_quiet)
        size.rows == 2 -> pluralStringResource(Res.plurals.desk_week_count, count, count)
        else -> pluralStringResource(Res.plurals.desk_things, count, count)
    }
    val laterDate = later?.takeIf { count == 0 }?.let { LocalDate.fromEpochDays(it.toInt()) }
    val today = env.rememberToday()
    val laterText = laterDate?.let { deskShortDate(it, today) }
    val next = laterText?.let { stringResource(Res.string.desk_next_value, it) }
    val saysYear = laterDate != null && yearToShow(laterDate, LocalDate.fromEpochDays(today.toInt())) != null
    val openWeek = Modifier.clickable(enabled = !LocalDeskTileEditing.current) { env.onIntent(DeskIntent.OpenWeekDay(null)) }
    DeskTileField(Colors, modifier) {
        CappedFontScale(if (size.rows == 1) DeskLowScale else DeskTallScale) {
            if (size.rows == 1) {
                val editing = LocalDeskTileEditing.current
                BoxWithConstraints(Modifier.fillMaxSize().then(openWeek)) {
                    val side = (maxWidth * 0.345f).coerceAtMost(132.dp)
                    Row(Modifier.fillMaxSize().padding(start = 16.dp, end = if (editing) 44.dp else 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(if (free) Modifier.weight(1f) else Modifier.width(side)) {
                            DeskQuietHeader(DeskTileIcons.Week, stringResource(Res.string.desk_tile_week), colors = Colors, underMenu = false)
                            if (free) DeskWordPhrase(phrase, 25f, maxLines = 2, Modifier.padding(top = 2.dp)) else DeskPhrase(phrase, 25f, Modifier.padding(top = 2.dp))
                            if (saysYear && next != null && laterText != null) {
                                // "Next:" goes before the year is cut off the date.
                                DeskFirstFitText(listOf(next, laterText), deskText(13.5.sp), Colors.soft)
                            } else if (!free) {
                                DeskShrinkText(next ?: stringResource(Res.string.desk_week_this), 13.5.sp, Colors.soft)
                            }
                        }
                        Spacer(Modifier.width(if (free) 8.dp else 4.dp))
                        if (free) {
                            if (!editing) PlanADay(env, Modifier, fill = false)
                        } else {
                            WeekBricks(data.days, 22.dp, env, Modifier.weight(1f).padding(vertical = 9.dp).fillMaxHeight())
                        }
                    }
                }
                return@CappedFontScale
            }
            Column(Modifier.fillMaxSize().then(openWeek).padding(bottom = 9.dp)) {
                FitColumn(Modifier.weight(1f).padding(start = 16.dp, end = 16.dp, top = 14.dp)) {
                    val days = data.days
                    DeskQuietHeader(
                        DeskTileIcons.Week,
                        stringResource(Res.string.desk_tile_week),
                        Modifier.fitPriority(FitPriority.Header),
                        Colors,
                        trailing = if (days.isEmpty()) {
                            null
                        } else {
                            {
                                Text(
                                    deskDateRange(LocalDate.fromEpochDays(days.first().epochDay.toInt()), LocalDate.fromEpochDays(days.last().epochDay.toInt())),
                                    style = deskText(13.5.sp),
                                    color = Colors.soft,
                                    maxLines = 1,
                                )
                            }
                        },
                    )
                    DeskPhrase(phrase, 28f, Modifier.fitPriority(FitPriority.Header).padding(top = 1.dp))
                    if (next != null) DeskCaption(next, Colors, Modifier.fitPriority(FitPriority.Extra))
                    Box(Modifier.fitFill(minHeight = 60.dp).wideBy(3.dp), contentAlignment = Alignment.Center) {
                        WeekBricks(days, 38.dp, env, Modifier.fillMaxWidth().heightIn(max = 96.dp).fillMaxHeight().padding(vertical = 4.dp))
                    }
                }
                val first = data.agenda.firstOrNull()
                if (first != null) WeekNearest(first, env) else PlanADay(env, Modifier.padding(horizontal = 11.dp), fill = true)
            }
        }
    }
}

@Composable
private fun PlanADay(env: DeskTileEnv, modifier: Modifier, fill: Boolean) =
    DeskPill(stringResource(Res.string.desk_week_plan_day), DeskTileIcons.Plus, Colors, { env.onIntent(DeskIntent.AddItemFor(DeskHeroDay.Today)) }, modifier.testTag("desk_week_add"), fill = fill)

/** The week's nearest task. Never drawn overdue, even when its hour has passed: that is Today's to say. */
@Composable
private fun WeekNearest(row: DeskWeekAgendaRow, env: DeskTileEnv) {
    val day = LocalDate.fromEpochDays(row.epochDay.toInt())
    val time = deskTimeOfDay(row.dueAtMillis, env.timeZone)
    Box(Modifier.padding(horizontal = 9.dp).clip(AppDeskShapes.Inset).background(Colors.box)) {
        DeskTaskRow(
            title = row.task.item.text,
            colors = Colors,
            checked = row.task.item.checked,
            onToggle = { env.actions.onWeekTaskToggle(row.task, !row.task.item.checked) },
            onOpen = { env.actions.onTaskOpen(row.task) },
            end = listOf(stringResource(Res.string.desk_row_meta, stringResource(weekdayAbbrRes(day.dayOfWeek.isoDayNumber)), time), time),
            important = row.task.item.priority > 0,
            onField = true,
            horizontalPadding = 11.dp,
            toggleTag = "desk_week_row_${row.task.item.id}_check",
            highlighted = env.highlightItemId == row.task.item.id,
        )
    }
}

/**
 * The seven columns. Each opens its day where it is wide enough for a finger; narrower ones leave the tap
 * to the tile (the whole week) and offer the days as accessibility actions.
 */
@Composable
private fun WeekBricks(days: List<DeskWeekDay>, brick: Dp, env: DeskTileEnv, modifier: Modifier) {
    if (days.isEmpty()) return
    val editing = LocalDeskTileEditing.current
    val names = days.map { day ->
        val date = LocalDate.fromEpochDays(day.epochDay.toInt())
        val weekday = stringResource(weekdayAbbrRes(date.dayOfWeek.isoDayNumber))
        Triple(weekday, stringResource(Res.string.desk_week_open_day_a11y, weekday, date.day), pluralStringResource(Res.plurals.desk_week_items_a11y, day.count, day.count))
    }
    BoxWithConstraints(modifier) {
        val perDay = maxWidth / days.size >= 48.dp && !editing
        // Seven names side by side: in a narrow column they are smaller, and do not follow the font scale.
        val nameSize = if (maxWidth / days.size < 28.dp) deskCappedSp(11f, 1f) else deskCappedSp(12.5f)
        val open = { day: DeskWeekDay -> env.onIntent(DeskIntent.OpenWeekDay(day.epochDay)) }
        val summary = names.joinToString { "${it.first}: ${it.third}" }
        Row(
            Modifier.fillMaxSize().then(
                if (perDay) {
                    Modifier
                } else {
                    Modifier.clearAndSetSemantics {
                        contentDescription = summary
                        if (!editing) {
                            customActions = days.mapIndexed { i, day ->
                                CustomAccessibilityAction(names[i].second) {
                                    open(day)
                                    true
                                }
                            }
                        }
                    }
                },
            ),
        ) {
            days.forEachIndexed { i, day ->
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .then(
                            if (perDay) {
                                Modifier.clip(AppDeskShapes.Chip).clickable { open(day) }.clearAndSetSemantics {
                                    contentDescription = "${names[i].second}, ${names[i].third}"
                                    onClick {
                                        open(day)
                                        true
                                    }
                                }
                            } else {
                                Modifier
                            },
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    DeskBrickColumn(Colors, day.count, day.isToday, brick, Modifier.weight(1f).fillMaxWidth())
                    Text(
                        names[i].first,
                        style = deskText(nameSize, if (day.isToday) FontWeight.Bold else FontWeight.Medium),
                        color = if (day.isToday) AppTilePalette.Ink else Colors.soft,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
            }
        }
    }
}

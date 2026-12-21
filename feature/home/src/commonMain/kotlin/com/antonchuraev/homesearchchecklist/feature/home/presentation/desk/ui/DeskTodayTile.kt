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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDeskShapes
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHeroDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTodayRow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.atStartOfDayIn
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val Colors = AppTilePalette.Blue

/** What the Today tile says and which rows it has, for every size. */
private class TodayUi(
    val data: DeskTileData.Today,
    val phrase: String,
    /** "3 of 7 done"; null when there is nothing to count. */
    val note: String?,
    /** The arc's resting hour, null while the sun shows the time. */
    val restAt: Float?,
    val pending: List<DeskTodayRow>,
    /** Rows the source left out of [pending]; never the task the reminder tile already shows (FEATURE_SPEC §4.2). */
    val beyond: Int,
    val counting: Boolean,
) {
    val tomorrow = data.heroDay == DeskHeroDay.Tomorrow
    val first = pending.firstOrNull()
}

@Composable
private fun rememberTodayUi(data: DeskTileData.Today): TodayUi {
    val tomorrow = data.heroDay == DeskHeroDay.Tomorrow
    val fromCandidates = data.candidateRows.isNotEmpty()
    val pending = if (fromCandidates) data.candidateRows else data.rows
    val beyond = if (fromCandidates) 0 else data.overflowCount
    val overdue = maxOf(data.overdueCount, data.rows.count { it.overdue })
    // Counts the reminder's own task too: it is left today, though its row is on the reminder tile.
    val left = maxOf(data.leftCount, pending.size + beyond)
    val phrase = when {
        tomorrow -> pluralStringResource(Res.plurals.desk_things, left, left)
        overdue > 0 -> pluralStringResource(Res.plurals.desk_today_overdue, overdue, overdue)
        left > 0 -> stringResource(Res.string.desk_left, left)
        data.done > 0 -> stringResource(Res.string.desk_state_all_clear)
        else -> stringResource(Res.string.desk_today_plan)
    }
    val note = if (!tomorrow && data.total > 0) stringResource(Res.string.desk_today_done_of, data.done, data.total) else null
    val restAt = when {
        tomorrow || left == 0 && data.done == 0 -> DeskSun.Rising
        left == 0 -> DeskSun.Setting
        else -> null
    }
    return remember(data, phrase, note) { TodayUi(data, phrase, note, restAt, pending, beyond, counting = left > 0 && (tomorrow || overdue == 0)) }
}

/**
 * Today: the day's arc and what is left. Square adds the nearest task, Large the list on paper, Wide
 * keeps both in one row's height. The arc side opens the day's list.
 */
@Composable
internal fun DeskTodayTile(data: DeskTileData.Today, size: DeskTileSize, env: DeskTileEnv, modifier: Modifier) {
    val ui = rememberTodayUi(data)
    DeskTileField(Colors, modifier) {
        when (size) {
            DeskTileSize.Large -> CappedFontScale(DeskTallScale) { TodayLarge(ui, env) }
            DeskTileSize.Square -> CappedFontScale(DeskTallScale) { TodaySquare(ui, env) }
            DeskTileSize.Wide, DeskTileSize.Small -> CappedFontScale(DeskLowScale) { TodayWide(ui, env) }
        }
    }
}

@Composable
private fun TodaySquare(ui: TodayUi, env: DeskTileEnv) {
    Column(Modifier.fillMaxSize().padding(bottom = 9.dp)) {
        FitColumn(Modifier.weight(1f).openDay(ui, env).padding(start = 16.dp, end = 16.dp, top = 14.dp)) {
            TodayHead(ui, Modifier.fitPriority(FitPriority.Header))
            DeskPhrase(ui.phrase, 28f, Modifier.fitPriority(FitPriority.Header).padding(top = 1.dp), min = SquarePhraseMin, maxLines = 2)
            // One task is all this size draws; with more of them the hint is not what the room is for.
            if (ui.data.showFirstRunHint && ui.pending.size + ui.beyond == 1) {
                DeskCaption(stringResource(Res.string.desk_today_first_hint), Colors, Modifier.fitPriority(FitPriority.Hint), size = 13f, maxLines = 2)
            }
            TodayArc(ui, env, Modifier.fitFill(minHeight = 44.dp, priority = FitPriority.Row), height = 62.dp)
        }
        val first = ui.first
        if (first != null) {
            TodayNearest(ui, first, env, titleMaxLines = 2, minHeight = 52.dp)
        } else {
            TodayAddPill(ui, env, Modifier.padding(horizontal = 11.dp))
        }
    }
}

@Composable
private fun TodayLarge(ui: TodayUi, env: DeskTileEnv) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // The column keeps its 132dp on a phone of 390dp and wider; under it the list takes less of the loss.
        val side = (maxWidth * 0.36f).coerceAtMost(132.dp)
        Row(Modifier.fillMaxSize().padding(end = 10.dp)) {
            FitColumn(Modifier.width(side + 16.dp + 7.dp).fillMaxHeight().openDay(ui, env).padding(start = 16.dp, end = 7.dp, top = 14.dp, bottom = 11.dp)) {
                TodayHead(ui, Modifier.fitPriority(FitPriority.Header))
                DeskPhrase(ui.phrase, 30f, Modifier.fitPriority(FitPriority.Header).padding(top = 2.dp))
                if (ui.note != null) DeskCaption(ui.note, Colors, Modifier.fitPriority(FitPriority.Extra), maxLines = 2)
                TodayArc(ui, env, Modifier.fitFill(minHeight = 60.dp, priority = FitPriority.Row), height = 82.dp, labels = true)
            }
            Spacer(Modifier.width(7.dp))
            TodayPanel(ui, env, Modifier.weight(1f).fillMaxHeight().padding(vertical = 10.dp))
        }
    }
}

/** The day's list on paper: its rows, then what is done, then tomorrow, then the add on the foot. */
@Composable
private fun TodayPanel(ui: TodayUi, env: DeskTileEnv, modifier: Modifier) {
    val pending = ui.pending
    // Under a Tomorrow hero today's struck rows do not belong, and tomorrow's tasks are the rows.
    val done = if (ui.tomorrow) emptyList() else ui.data.doneToday.ifEmpty { listOfNotNull(ui.data.recentlyDone) }
    val next = ui.data.tomorrowNext?.takeIf { !ui.tomorrow }
    val hint = if (ui.data.showFirstRunHint && pending.isNotEmpty()) 1 else 0
    val extras = hint + done.size + if (next != null) 1 else 0
    CompositionLocalProvider(LocalContentColor provides Colors.onPaper) {
        DeskFitRows(
            count = pending.size + extras,
            hiddenBeyond = ui.beyond,
            optionalTail = extras,
            // The hint stands under the open rows, but goes before a struck one does.
            yieldsFirst = if (hint > 0) pending.size else -1,
            modifier = modifier.clip(AppDeskShapes.Inset).background(AppTilePalette.Paper),
            overflow = {},
            rule = PanelRow,
            footer = { hidden -> TodayFooter(ui, hidden, env) },
            compactRow = { i -> TodayRow(pending[i], env, titleMaxLines = 1, Modifier.fillMaxHeight().paperRule(i > 0)) },
        ) { i ->
            val line = Modifier.fillMaxHeight().paperRule(i > 0)
            val extra = i - pending.size
            when {
                extra < 0 -> TodayRow(pending[i], env, titleMaxLines = 2, line)
                extra < hint -> Box(line.heightIn(min = 40.dp), contentAlignment = Alignment.CenterStart) {
                    Text(
                        stringResource(Res.string.desk_today_first_hint),
                        style = deskText(13.sp),
                        color = Colors.onPaperSoft,
                        modifier = Modifier.padding(start = 44.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                    )
                }
                extra - hint < done.size -> DeskTodayTaskRow(done[extra - hint], env, line, done = true)
                next != null -> DeskTodayTaskRow(next, env, line, sub = listOf(stringResource(Res.string.desk_row_tomorrow)))
            }
        }
    }
}

@Composable
private fun TodayRow(row: DeskTodayRow, env: DeskTileEnv, titleMaxLines: Int, modifier: Modifier) =
    DeskTodayTaskRow(row.task, env, modifier, overdue = row.overdue, titleMaxLines = titleMaxLines)

/** "+ Add for today" and "1 more", side by side on the panel's foot. */
@Composable
private fun TodayFooter(ui: TodayUi, hidden: Int, env: DeskTileEnv) {
    Row(Modifier.fillMaxWidth().fillMaxHeight().heightIn(min = 44.dp).paperRule(), verticalAlignment = Alignment.CenterVertically) {
        val label = addLabel(ui)
        CompositionLocalProvider(LocalContentColor provides Colors.tick) {
            Row(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("desk_today_add")
                    .clickable(enabled = !LocalDeskTileEditing.current, role = Role.Button) { env.onIntent(DeskIntent.AddItemFor(ui.data.heroDay)) }
                    .padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(DeskTileIcons.Plus, null, tint = Colors.tick, modifier = Modifier.size(22.dp))
                DeskFirstFitText(listOf(label, stringResource(Res.string.desk_action_add), ""), deskText(14.sp, FontWeight.SemiBold), Colors.tick, Modifier.weight(1f))
            }
            if (hidden > 0) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .widthIn(min = 48.dp)
                        .clickable(enabled = !LocalDeskTileEditing.current, role = Role.Button) { env.onIntent(DeskIntent.OpenOverflow(ui.data.heroDay)) }
                        .padding(start = 6.dp, end = 12.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Text(stringResource(Res.string.desk_today_more_compact, hidden), style = deskText(13.5.sp), color = Colors.tick, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun TodayWide(ui: TodayUi, env: DeskTileEnv) {
    val editing = LocalDeskTileEditing.current
    val first = ui.first
    Column(Modifier.fillMaxSize().padding(top = 7.dp, bottom = 8.dp)) {
        Row(
            Modifier.weight(1f).fillMaxWidth().openDay(ui, env).padding(start = 16.dp, end = if (editing) 48.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DeskPhrase(ui.phrase, 25f, Modifier.alignByBaseline())
            if (ui.counting) {
                val word = if (ui.tomorrow) Res.string.desk_tomorrow_word else Res.string.desk_today_word
                Text(stringResource(word), style = deskText(15.sp), color = Colors.soft, maxLines = 1, modifier = Modifier.padding(start = 9.dp).alignByBaseline())
            }
            Box(Modifier.weight(1f).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterEnd) {
                TodayArc(ui, env, Modifier.widthIn(max = 190.dp).fillMaxSize(), height = 42.dp, small = true)
            }
            // One row has no foot for the add: it is a round button beside the arc.
            if (first != null && !editing) {
                DeskRoundButton(
                    DeskTileIcons.Plus,
                    addLabel(ui),
                    Colors,
                    { env.onIntent(DeskIntent.AddItemFor(ui.data.heroDay)) },
                    Modifier.testTag("desk_today_add"),
                    disc = 36.dp,
                )
            }
        }
        if (first != null) {
            TodayNearest(ui, first, env, titleMaxLines = 1, minHeight = 41.dp, oneLine = true)
        } else {
            TodayAddPill(ui, env, Modifier.padding(horizontal = 9.dp))
        }
    }
}

/** The nearest task under the arc: a recess in the field, or paper when it is overdue. */
@Composable
private fun TodayNearest(ui: TodayUi, row: DeskTodayRow, env: DeskTileEnv, titleMaxLines: Int, minHeight: Dp, oneLine: Boolean = false) {
    // The same task the arc marks with the sun's colour: not a row whose hour has passed.
    val nearestAt = env.derived { now -> deskNearestOpenMark(ui.data.dayMarks, now)?.atMillis }
    Box(
        Modifier
            .padding(horizontal = 8.dp)
            .clip(AppDeskShapes.Inset)
            .background(if (row.overdue) AppTilePalette.Paper else Colors.box),
    ) {
        DeskTodayTaskRow(
            row.task,
            env,
            overdue = row.overdue,
            onField = !row.overdue,
            nearest = nearestAt != null && row.task.dueAtMillis == nearestAt,
            titleMaxLines = titleMaxLines,
            minHeight = minHeight,
            metaAtEnd = oneLine,
            horizontalPadding = 10.dp,
        )
    }
}

@Composable
private fun TodayHead(ui: TodayUi, modifier: Modifier) =
    DeskQuietHeader(DeskTileIcons.Today, stringResource(if (ui.tomorrow) Res.string.desk_tile_tomorrow else Res.string.desk_tile_today), modifier, Colors)

@Composable
private fun addLabel(ui: TodayUi): String = stringResource(
    when {
        ui.tomorrow -> Res.string.desk_tomorrow_add
        ui.pending.isEmpty() && ui.data.done == 0 && ui.data.leftCount == 0 -> Res.string.desk_week_add
        else -> Res.string.desk_today_add
    },
)

@Composable
private fun TodayAddPill(ui: TodayUi, env: DeskTileEnv, modifier: Modifier) =
    DeskPill(addLabel(ui), DeskTileIcons.Plus, Colors, { env.onIntent(DeskIntent.AddItemFor(ui.data.heroDay)) }, modifier.testTag("desk_today_add"), shortLabel = stringResource(Res.string.desk_action_add))

/** The arc side of the tile opens the day's list: every task it counts is one tap away. */
@Composable
private fun Modifier.openDay(ui: TodayUi, env: DeskTileEnv): Modifier = this
    .testTag("desk_today_header")
    .clickable(enabled = !LocalDeskTileEditing.current, role = Role.Button) { env.onIntent(DeskIntent.OpenOverflow(ui.data.heroDay)) }

/** The arc, at most [height] tall, in the middle of the room it is given. */
@Composable
private fun TodayArc(ui: TodayUi, env: DeskTileEnv, modifier: Modifier, height: Dp, labels: Boolean = false, small: Boolean = false) {
    val today = env.rememberToday()
    val dayStart = remember(today, ui.tomorrow, env.timeZone) {
        LocalDate.fromEpochDays((today + if (ui.tomorrow) 1 else 0).toInt()).atStartOfDayIn(env.timeZone).toEpochMilliseconds()
    }
    // With its hours the arc stands on the tile's foot; alone it floats over the row under it.
    Box(modifier, contentAlignment = if (labels) Alignment.BottomCenter else Alignment.Center) {
        Column(Modifier.heightIn(max = height)) {
            DeskDayArc(Colors, ui.data.dayMarks, env.now, dayStart, Modifier.weight(1f).fillMaxWidth(), restAt = ui.restAt, small = small)
            if (labels) {
                Row(Modifier.fillMaxWidth().padding(top = 1.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(DayFrom, style = deskText(deskCappedSp(12f)), color = Colors.soft)
                    Text(DayTo, style = deskText(deskCappedSp(12f)), color = Colors.soft)
                }
            }
        }
    }
}

private const val DayFrom = "07:00"
private const val DayTo = "22:00"

/** A row of the Today panel, and the least height its ruled lines stand apart. */
private val PanelRow = 47.dp

/**
 * A task of the Today tile, and of the Week's nearest row, which passes its own [sub] and tick.
 */
@Composable
internal fun DeskTodayTaskRow(
    task: DeskTask,
    env: DeskTileEnv,
    modifier: Modifier = Modifier,
    overdue: Boolean = false,
    done: Boolean = false,
    onField: Boolean = false,
    titleMaxLines: Int = 1,
    minHeight: Dp = PanelRow,
    metaAtEnd: Boolean = false,
    sub: List<String>? = null,
    colors: com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTileColors = Colors,
    tagPrefix: String = "desk_today_row",
    onToggle: (DeskTask, Boolean) -> Unit = env.actions.onTaskToggle,
    horizontalPadding: Dp = 12.dp,
    nearest: Boolean = false,
) {
    val item = task.item
    val due = task.dueAtMillis
    val time = when {
        due == null -> null
        overdue -> deskOverdueMeta(due, env.rememberToday(), env.timeZone)
        else -> deskTimeOfDay(due, env.timeZone)
    }
    // The time leads and never yields; the list's name goes whole when both do not fit.
    val meta = sub ?: when {
        done -> emptyList()
        time == null -> listOf(task.listTitle)
        metaAtEnd -> listOf(stringResource(Res.string.desk_row_meta, task.listTitle, time), time)
        else -> listOf(stringResource(Res.string.desk_row_meta, time, task.listTitle), time)
    }
    val checked = done || item.checked
    DeskTaskRow(
        title = item.text,
        colors = colors,
        checked = checked,
        onToggle = { onToggle(task, !checked) },
        onOpen = { env.actions.onTaskOpen(task) },
        modifier = modifier,
        sub = if (metaAtEnd) emptyList() else meta,
        end = if (metaAtEnd) meta else emptyList(),
        late = overdue,
        important = item.priority > 0,
        onField = onField,
        minHeight = minHeight,
        titleMaxLines = titleMaxLines,
        toggleTag = "${tagPrefix}_${item.id}_check",
        highlighted = env.highlightItemId == item.id,
        horizontalPadding = horizontalPadding,
        nearest = nearest,
    )
}

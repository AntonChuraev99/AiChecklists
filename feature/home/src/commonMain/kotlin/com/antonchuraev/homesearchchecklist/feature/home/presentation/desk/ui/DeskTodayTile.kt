package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.updateTransition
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDeskShapes
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTileColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDayMark
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHeroDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskMarkState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTodayRow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.atStartOfDayIn
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The paper's own colours, the same at every step of the sky; the field's are [TodayUi.sky]'s. */
private val Colors = AppTilePalette.Blue

/** What the Today tile says and which rows it has, for every size. */
private class TodayUi(
    val data: DeskTileData.Today,
    val phrase: String,
    /** "3 of 7 done"; null when there is nothing to count. */
    val note: String?,
    val pending: List<DeskTodayRow>,
    /** Rows the source left out of [pending]; never the task the reminder tile already shows (FEATURE_SPEC §4.2). */
    val beyond: Int,
    val counting: Boolean,
    val sky: SkyScene,
    /** The day has just been closed; null on any other day. */
    val closing: DayClosing?,
    val oldPhrase: String?,
) {
    val tomorrow = data.heroDay == DeskHeroDay.Tomorrow
    val first = pending.firstOrNull()
    val colors get() = sky.colors
}

/** Tasks left on the day shown; the reminder's own one too, though its row is on the reminder tile. */
private fun DeskTileData.Today.left(): Int {
    val rows = if (candidateRows.isNotEmpty()) candidateRows.size else rows.size + overflowCount
    return maxOf(leftCount, rows)
}

private fun DeskTileData.Today.overdue(): Int = maxOf(overdueCount, rows.count { it.overdue })

/** Today is done: something was ticked and nothing is left. */
internal fun DeskTileData.Today.isClosed(): Boolean = heroDay == DeskHeroDay.Today && done > 0 && left() == 0 && overdue() == 0

@Composable
private fun todayPhrase(data: DeskTileData.Today): String {
    val left = data.left()
    val overdue = data.overdue()
    return when {
        data.heroDay == DeskHeroDay.Tomorrow -> pluralStringResource(Res.plurals.desk_things, left, left)
        overdue > 0 -> pluralStringResource(Res.plurals.desk_today_overdue, overdue, overdue)
        left > 0 -> stringResource(Res.string.desk_left, left)
        data.done > 0 -> stringResource(Res.string.desk_state_all_clear)
        else -> stringResource(Res.string.desk_today_plan)
    }
}

@Composable
private fun rememberTodayUi(data: DeskTileData.Today, sky: SkyScene, closing: DayClosing?): TodayUi {
    val tomorrow = data.heroDay == DeskHeroDay.Tomorrow
    val fromCandidates = data.candidateRows.isNotEmpty()
    val phrase = todayPhrase(data)
    val oldPhrase = if (closing?.playing == true) todayPhrase(closing.before) else null
    val note = if (!tomorrow && data.total > 0) stringResource(Res.string.desk_today_done_of, data.done, data.total) else null
    return remember(data, phrase, note, sky, closing, oldPhrase) {
        TodayUi(
            data = data,
            phrase = phrase,
            note = note,
            pending = if (fromCandidates) data.candidateRows else data.rows,
            beyond = if (fromCandidates) 0 else data.overflowCount,
            counting = data.left() > 0 && (tomorrow || data.overdue() == 0),
            sky = sky,
            closing = closing,
            oldPhrase = oldPhrase,
        )
    }
}

/** The field's colours on their way from one step of the sky to the next. [night] 0 = the sun's sky, 1 = the moon's. */
@Immutable
private data class SkyScene(val colors: AppTileColors, val sun: Color, val night: Float)

@Composable
private fun animatedSky(step: DeskSky): SkyScene {
    val sky = updateTransition(step, label = "sky")
    val fade = fadeOf<Float>(AppMotion.EffectsSlowMillis)
    val tint = fadeOf<Color>(AppMotion.EffectsSlowMillis)
    val night by sky.animateFloat({ fade }, label = "night") { if (it == DeskSky.Night) 1f else 0f }
    val ground by sky.animateColor({ tint }, label = "ground") { it.colors.ground }
    val box by sky.animateColor({ tint }, label = "box") { it.colors.box }
    val dim by sky.animateColor({ tint }, label = "dim") { it.colors.dim }
    val mark by sky.animateColor({ tint }, label = "mark") { it.colors.mark }
    val soft by sky.animateColor({ tint }, label = "soft") { it.colors.soft }
    val sun by sky.animateColor({ tint }, label = "sun") { it.sun }
    return SkyScene(step.colors.copy(ground = ground, box = box, dim = dim, mark = mark, soft = soft), sun, night)
}

/** Follows the tile's data and starts a [DayClosing] when a tick empties today. */
internal class DayWatch {
    private var last: DeskTileData.Today? = null
    private var closing: DayClosing? = null

    fun next(data: DeskTileData.Today, mayPlay: Boolean): DayClosing? {
        val before = last
        last = data
        val over = data.isClosed() || data.heroDay == DeskHeroDay.Tomorrow
        val running = closing?.takeIf { it.playing }
        if (running != null) {
            if (!over) running.stop()
            return running
        }
        val ticked = before != null && before.heroDay == DeskHeroDay.Today && before.left() > 0 && data.done > before.done
        if (over) closing = if (before != null && ticked && mayPlay) DayClosing(before) else null
        return closing
    }
}

/** The closed today, while [next] already shows tomorrow: the night waits until the day has been drawn to its end. */
internal fun DayClosing.closedDay(next: DeskTileData.Today, nowMillis: Long): DeskTileData.Today = before.copy(
    done = next.done,
    total = next.done,
    rows = emptyList(),
    overflowCount = 0,
    recentlyDone = next.recentlyDone,
    showFirstRunHint = false,
    overdueCount = 0,
    candidateRows = emptyList(),
    doneToday = next.doneToday,
    tomorrowNext = null,
    dayMarks = before.dayMarks.map { if (it.state == DeskMarkState.Done) it else DeskDayMark(nowMillis, DeskMarkState.Done) },
    leftCount = 0,
)

/**
 * Today: the day's arc and what is left. Square adds the nearest task, Large the list on paper, Wide
 * keeps both in one row's height. The arc side opens the day's list. The field follows the hour ([DeskSky]).
 */
@Composable
internal fun DeskTodayTile(data: DeskTileData.Today, size: DeskTileSize, env: DeskTileEnv, modifier: Modifier) {
    val hour = env.rememberHour()
    val today = env.rememberToday()
    var closedDay by rememberSaveable { mutableStateOf(-1L) }
    val watch = remember { DayWatch() }
    // At night the arc holds the moon, there is no line to run.
    val mayPlay = !LocalReducedMotion.current && closedDay != today && deskSkyStep(hour) != DeskSky.Night
    val closing = remember(data) { watch.next(data, mayPlay) }
    val playing = closing?.playing == true
    if (closing != null && playing) {
        LaunchedEffect(closing) {
            closedDay = today
            closing.play()
        }
    }
    val shown = remember(data, playing) {
        if (closing != null && playing && data.heroDay == DeskHeroDay.Tomorrow) closing.closedDay(data, Snapshot.withoutReadObservation { env.now() }) else data
    }
    val ui = rememberTodayUi(shown, animatedSky(deskSkyStep(hour, shown.heroDay)), closing)
    DeskTileField(ui.colors, modifier) {
        when (size) {
            DeskTileSize.Large -> CappedFontScale(DeskTallScale) { TodayLarge(ui, env) }
            DeskTileSize.Square -> CappedFontScale(DeskTallScale) { TodaySquare(ui, env) }
            DeskTileSize.Wide, DeskTileSize.Small -> CappedFontScale(DeskLowScale) { TodayWide(ui, env) }
        }
    }
}

/**
 * The tile's phrase; while the day closes, the old one goes and the new one comes in its place. The two may differ in
 * size: the room goes from the one's to the other's with the fade, so what stands under or beside it moves along.
 */
@Composable
private fun TodayPhrase(ui: TodayUi, size: Float, modifier: Modifier = Modifier, min: Float = size * 0.55f, maxLines: Int = 1) {
    val closing = ui.closing
    if (closing == null || ui.oldPhrase == null) {
        DeskPhrase(ui.phrase, size, modifier, min = min, maxLines = maxLines)
        return
    }
    Layout(
        content = {
            DeskPhrase(ui.oldPhrase, size, Modifier.clearAndSetSemantics {}.graphicsLayer { alpha = closing.oldPhrase() }, min = min, maxLines = maxLines)
            DeskPhrase(ui.phrase, size, Modifier.graphicsLayer { alpha = closing.newPhrase() }, min = min, maxLines = maxLines)
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val (old, new) = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val part = closing.newPhrase()
        // Never narrower than the new phrase: it would come in over what is beside it.
        val width = maxOf(new.width, lerp(old.width, new.width, part))
        val baseline = lerp(old[FirstBaseline], new[FirstBaseline], part)
        layout(constraints.constrainWidth(width), constraints.constrainHeight(lerp(old.height, new.height, part)), mapOf(FirstBaseline to baseline)) {
            old.placeRelative(0, 0)
            new.placeRelative(0, 0)
        }
    }
}

@Composable
private fun TodaySquare(ui: TodayUi, env: DeskTileEnv) {
    Column(Modifier.fillMaxSize().padding(bottom = 9.dp)) {
        FitColumn(Modifier.weight(1f).openDay(ui, env).padding(start = 16.dp, end = 16.dp, top = 14.dp)) {
            TodayHead(ui, Modifier.fitPriority(FitPriority.Header))
            TodayPhrase(ui, 28f, Modifier.fitPriority(FitPriority.Header).padding(top = 1.dp), min = SquarePhraseMin, maxLines = 2)
            // One task is all this size draws; with more of them the hint is not what the room is for.
            if (ui.data.showFirstRunHint && ui.pending.size + ui.beyond == 1) {
                DeskCaption(stringResource(Res.string.desk_today_first_hint), ui.colors, Modifier.fitPriority(FitPriority.Hint), size = 13f, maxLines = 2)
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
                TodayPhrase(ui, 30f, Modifier.fitPriority(FitPriority.Header).padding(top = 2.dp))
                if (ui.note != null) DeskCaption(ui.note, ui.colors, Modifier.fitPriority(FitPriority.Extra), maxLines = 2)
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
            TodayPhrase(ui, 25f, Modifier.alignByBaseline())
            if (ui.counting) {
                val word = if (ui.tomorrow) Res.string.desk_tomorrow_word else Res.string.desk_today_word
                Text(stringResource(word), style = deskText(15.sp), color = ui.colors.soft, maxLines = 1, modifier = Modifier.padding(start = 9.dp).alignByBaseline())
            }
            Box(Modifier.weight(1f).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterEnd) {
                TodayArc(ui, env, Modifier.widthIn(max = 190.dp).fillMaxSize(), height = 42.dp, small = true)
            }
            // One row has no foot for the add: it is a round button beside the arc.
            if (first != null && !editing) {
                DeskRoundButton(
                    DeskTileIcons.Plus,
                    addLabel(ui),
                    ui.colors,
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
            .background(if (row.overdue) AppTilePalette.Paper else ui.colors.box),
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
            colors = ui.colors,
            horizontalPadding = 10.dp,
        )
    }
}

@Composable
private fun TodayHead(ui: TodayUi, modifier: Modifier) =
    DeskQuietHeader(DeskTileIcons.Today, stringResource(if (ui.tomorrow) Res.string.desk_tile_tomorrow else Res.string.desk_tile_today), modifier, ui.colors)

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
    DeskPill(addLabel(ui), DeskTileIcons.Plus, ui.colors, { env.onIntent(DeskIntent.AddItemFor(ui.data.heroDay)) }, modifier.testTag("desk_today_add"), shortLabel = stringResource(Res.string.desk_action_add))

/** The arc side of the tile opens the day's list: every task it counts is one tap away. */
@Composable
private fun Modifier.openDay(ui: TodayUi, env: DeskTileEnv): Modifier = this
    .testTag("desk_today_header")
    .clickable(enabled = !LocalDeskTileEditing.current, role = Role.Button) { env.onIntent(DeskIntent.OpenOverflow(ui.data.heroDay)) }

/** The arc, at most [height] tall, in the middle of the room it is given: the sun's by day, the moon's at night. */
@Composable
private fun TodayArc(ui: TodayUi, env: DeskTileEnv, modifier: Modifier, height: Dp, labels: Boolean = false, small: Boolean = false) {
    val today = env.rememberToday()
    val dayStart = remember(today, env.timeZone) { LocalDate.fromEpochDays(today.toInt()).atStartOfDayIn(env.timeZone).toEpochMilliseconds() }
    val night = ui.sky.night
    // One scene goes, then the other comes: each keeps what it showed, the sun and the moon never meet.
    var dayData by remember { mutableStateOf(ui.data) }
    var nightData by remember { mutableStateOf(ui.data) }
    val step = deskSkyStep(env.rememberHour(), ui.data.heroDay)
    if (step == DeskSky.Night) nightData = ui.data else dayData = ui.data
    // The stars are tomorrow's things: said aloud while the phrase is still about today.
    val ahead = ui.data.tomorrowMarks.size.takeIf { it > 0 && !ui.tomorrow && ui.data.left() > 0 }
        ?.let { pluralStringResource(Res.plurals.desk_headline_tomorrow, it, it) }
    // With its hours the arc stands on the tile's foot; alone it floats over the row under it.
    Box(modifier, contentAlignment = if (labels) Alignment.BottomCenter else Alignment.Center) {
        Column(Modifier.heightIn(max = height).then(if (ahead != null) Modifier.semantics { contentDescription = ahead } else Modifier)) {
            // An overdue ring stands on the horizon and reaches under it: it keeps clear of what is below.
            val under = if (ui.data.dayMarks.any { it.state == DeskMarkState.Overdue }) 5.dp else 0.dp
            Box(Modifier.weight(1f).fillMaxWidth().padding(bottom = under)) {
                if (night < 0.5f) {
                    DeskDayArc(
                        ui.colors, dayData.dayMarks, env.now, dayStart, Modifier.fillMaxSize().alpha(1f - 2f * night), small, ui.sky.sun,
                        closed = dayData.isClosed(),
                        closing = ui.closing,
                    )
                } else {
                    val d = nightData
                    DeskNightArc(
                        ui.colors, { deskNight(d.heroDay, d.dayMarks, d.tomorrowMarks, it, env.timeZone) }, env.now, env.timeZone,
                        Modifier.fillMaxSize().alpha(2f * night - 1f), small,
                    )
                }
            }
            if (labels) {
                Row(Modifier.fillMaxWidth().padding(top = 1.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (night < 0.5f) DayFrom else DayTo, style = deskText(deskCappedSp(12f)), color = ui.colors.soft)
                    Text(if (night < 0.5f) DayTo else DayFrom, style = deskText(deskCappedSp(12f)), color = ui.colors.soft)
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
    colors: AppTileColors = Colors,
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

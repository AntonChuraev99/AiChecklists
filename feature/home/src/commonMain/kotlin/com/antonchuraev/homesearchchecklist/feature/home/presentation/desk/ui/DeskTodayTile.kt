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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.unit.Constraints
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDensity
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.RowContainer
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.TaskRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.TaskWhen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.taskWhen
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
    /** Rows the source left out of [pending]. */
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

/** Tasks left on the day shown. */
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
    val note = when {
        // Nothing here has a date: "0 of 0 done today" would be about other tasks.
        !tomorrow && data.undatedCount > 0 && data.undatedCount == data.left() -> stringResource(Res.string.desk_today_no_date_word)
        !tomorrow && data.total > 0 -> stringResource(Res.string.desk_today_done_of, data.done, data.total)
        else -> null
    }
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
    undatedCount = 0,
    dayMarks = before.dayMarks.map { if (it.state == DeskMarkState.Done) it else DeskDayMark(nowMillis, DeskMarkState.Done) },
    leftCount = 0,
)

/**
 * Today: the day's arc and what is left. Square adds the nearest task, Large the list on paper (under
 * the sky with three tasks or fewer, beside it with more), Wide keeps both in one row's height. The arc side opens the day's list. The field follows the hour ([DeskSky]).
 */
@Composable
internal fun DeskTodayTile(data: DeskTileData.Today, size: DeskTileSize, env: DeskTileEnv, modifier: Modifier) {
    val hour = env.rememberHour()
    val today = env.rememberToday()
    var closedDay by rememberSaveable { mutableStateOf(-1L) }
    val watch = remember { DayWatch() }
    // At night the arc holds the moon, there is no line to run.
    // Closed from the list while the desk is hidden: there is no one to play it to.
    val mayPlay = isTileShown() && !LocalReducedMotion.current && closedDay != today && deskSkyStep(hour) != DeskSky.Night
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
            DeskTileSize.Large -> CappedFontScale(DeskTallScale) {
                if (ui.data.left() <= STACKED_MAX_TASKS) TodayStacked(ui, env) else TodayLarge(ui, env)
            }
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

/** The word beside the number: whose tasks they are. None when they are a mix, or when the phrase says it. */
@Composable
private fun todayWord(ui: TodayUi): String? {
    val left = ui.data.left()
    val word = when {
        ui.tomorrow -> Res.string.desk_tomorrow_word
        left == 0 || ui.data.overdue() > 0 -> return null
        ui.data.undatedCount == 0 -> Res.string.desk_today_word
        ui.data.undatedCount == left -> Res.string.desk_today_no_date_word
        else -> return null
    }
    return stringResource(word)
}

/** "no date" in a row's time column, only where the other rows have dates. */
@Composable
private fun mixedNoDate(ui: TodayUi): String? =
    if (!ui.tomorrow && ui.data.undatedCount in 1 until ui.data.left()) stringResource(Res.string.desk_today_no_date_word) else null

/**
 * Three tasks or fewer (SPEC first-minutes §9): the sky on top and a full-width sheet of paper under it,
 * its rows the list's own [TaskRow]. The paper takes what its rows need and the sky the rest.
 */
@Composable
private fun TodayStacked(ui: TodayUi, env: DeskTileEnv) {
    val editing = LocalDeskTileEditing.current
    val word = todayWord(ui)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Too narrow for the number, its word and an arc: the arc goes.
        val showArc = maxWidth >= StackedArcMinWidth
        val paperMax = maxHeight - StackedSkyMin
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.weight(1f).fillMaxWidth().openDay(ui, env).padding(start = 16.dp, end = if (editing) 48.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // A row of their own: baseline children are placed from the top of their row, and this one
                // stands in the middle of the sky.
                Row {
                    TodayPhrase(ui, 28f, Modifier.alignByBaseline())
                    if (word != null) {
                        Text(word, style = deskText(15.sp), color = ui.colors.soft, maxLines = 1, modifier = Modifier.padding(start = 9.dp).alignByBaseline())
                    }
                }
                Box(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 10.dp, vertical = 4.dp), contentAlignment = Alignment.CenterEnd) {
                    if (showArc) TodayArc(ui, env, Modifier.widthIn(max = 150.dp).fillMaxSize(), height = 64.dp, small = true)
                }
                // On an empty day the sheet's one row is the add.
                if (!sheetIsTheAdd(ui) && !editing) {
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
            // The paper's ink is the tile's in both themes, and the row reads its colours from the theme.
            AppTheme(darkTheme = false) {
                MaterialTheme(
                    colorScheme = MaterialTheme.colorScheme.copy(
                        onSurface = Colors.onPaper,
                        onSurfaceVariant = Colors.onPaperSoft,
                        primary = Colors.tick,
                        outline = Colors.onPaperSoft,
                    ),
                ) {
                    TodaySheet(
                        ui,
                        env,
                        Modifier
                            .padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
                            .fillMaxWidth()
                            .heightIn(max = paperMax)
                            .clip(AppDeskShapes.Inset)
                            .background(AppTilePalette.Paper),
                    )
                }
            }
        }
    }
}

private enum class SheetPart { Open, Hint, Extra, Add }

/**
 * Nothing to draw on the sheet: no open row, none done today and no first one of tomorrow. Ticking the
 * last task leaves its struck row in its place, so the sheet keeps its height and the sky does not jump.
 */
private fun sheetIsTheAdd(ui: TodayUi): Boolean =
    ui.pending.isEmpty() && (ui.tomorrow || (ui.data.doneToday.isEmpty() && ui.data.recentlyDone == null && ui.data.tomorrowNext == null))

/**
 * The open rows, then today's struck ones and tomorrow's first while the three places are not taken.
 * What the height cannot hold goes in that order from the foot: the hint, the extras, then open rows
 * behind "N more".
 */
@Composable
private fun TodaySheet(ui: TodayUi, env: DeskTileEnv, modifier: Modifier) {
    val pending = ui.pending
    val done = if (ui.tomorrow) {
        emptyList()
    } else {
        ui.data.doneToday.ifEmpty { listOfNotNull(ui.data.recentlyDone) }.take((STACKED_MAX_TASKS - pending.size).coerceAtLeast(0))
    }
    val next = ui.data.tomorrowNext?.takeIf { !ui.tomorrow && pending.isEmpty() && done.size < STACKED_MAX_TASKS }
    val hint = ui.data.showFirstRunHint && pending.size == 1
    val noDate = mixedNoDate(ui)
    // Three rows leave no room for a second line in each.
    val listNames = ui.data.showListNames && pending.size + done.size <= 2
    val tomorrowWord = stringResource(Res.string.desk_row_tomorrow)
    val addRow = sheetIsTheAdd(ui)

    val parts = buildList<Pair<SheetPart, @Composable (Modifier) -> Unit>> {
        pending.forEach { row ->
            add(SheetPart.Open to { m -> SheetRow(row.task, env, m, listName = row.task.listTitle.takeIf { listNames }, noDate = noDate) })
        }
        if (hint) {
            add(
                SheetPart.Hint to { _ ->
                    Text(
                        stringResource(Res.string.desk_today_first_hint),
                        style = deskText(13.sp),
                        color = Colors.onPaperSoft,
                        modifier = Modifier.fillMaxWidth().padding(start = SheetTextStart, end = 12.dp, bottom = 10.dp),
                    )
                },
            )
        }
        done.forEach { task -> add(SheetPart.Extra to { m -> SheetRow(task, env, m, done = true) }) }
        if (next != null) add(SheetPart.Extra to { m -> SheetRow(next, env, m, listName = tomorrowWord) })
        if (addRow) {
            add(
                SheetPart.Add to { m ->
                    DeskPaperAction(
                        DeskTileIcons.Plus,
                        stringResource(if (ui.tomorrow) Res.string.desk_tomorrow_add else Res.string.desk_today_add),
                        Colors,
                        { env.onIntent(DeskIntent.AddItemFor(ui.data.heroDay)) },
                        m.testTag("desk_today_add").padding(horizontal = 4.dp),
                        shortLabel = stringResource(Res.string.desk_action_add),
                    )
                },
            )
        }
    }

    SubcomposeLayout(modifier) { constraints ->
        val loose = Constraints(minWidth = constraints.maxWidth, maxWidth = constraints.maxWidth)
        val placeables = parts.mapIndexed { i, (part, content) ->
            val line = Modifier.paperRule(i > 0 && part != SheetPart.Hint)
            part to subcompose(i) { Box { content(line) } }.map { it.measure(loose) }
        }
        val shown = placeables.toMutableList()
        var hidden = ui.beyond
        var more = emptyList<Placeable>()
        fun height() = shown.sumOf { (_, list) -> list.sumOf { it.height } } + more.sumOf { it.height }
        fun measureMore() {
            more = subcompose("more$hidden") { SheetMore(hidden, ui, env) }.map { it.measure(loose) }
        }
        if (hidden > 0) measureMore()
        // A pixel of rounding per row must not cost the third one.
        val max = if (constraints.hasBoundedHeight) constraints.maxHeight + SheetSlack.roundToPx() else Int.MAX_VALUE
        while (height() > max) {
            val drop = shown.indexOfLast { it.first == SheetPart.Hint }.takeIf { it >= 0 }
                ?: shown.indexOfLast { it.first == SheetPart.Extra }.takeIf { it >= 0 }
                ?: shown.indexOfLast { it.first == SheetPart.Open }.takeIf { it > 0 }
                ?: break
            if (shown.removeAt(drop).first == SheetPart.Open) {
                hidden++
                measureMore()
            }
        }
        layout(constraints.maxWidth, height().coerceAtMost(constraints.maxHeight)) {
            var y = 0
            (shown.flatMap { it.second } + more).forEach {
                it.placeRelative(0, y)
                y += it.height
            }
        }
    }
}

@Composable
private fun SheetMore(hidden: Int, ui: TodayUi, env: DeskTileEnv) {
    Box(
        Modifier
            .fillMaxWidth()
            .paperRule()
            .heightIn(min = 40.dp)
            .clickable(enabled = !LocalDeskTileEditing.current, role = Role.Button) { env.onIntent(DeskIntent.OpenOverflow(ui.data.heroDay)) }
            .padding(start = SheetTextStart, end = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(stringResource(Res.string.desk_today_more_compact, hidden), style = deskText(13.5.sp), color = Colors.tick, maxLines = 1)
    }
}

/** A task on the stacked tile: the list's row, on the tile's paper. */
@Composable
private fun SheetRow(
    task: DeskTask,
    env: DeskTileEnv,
    modifier: Modifier,
    done: Boolean = false,
    listName: String? = null,
    noDate: String? = null,
) {
    val minute = env.derived { now -> now - now % MillisPerMinute }
    val item = if (done && !task.item.checked) task.item.withChecked(true, task.item.completedAt ?: minute) else task.item
    // A struck row keeps the words of its date, so it keeps the height it had before the tick and the
    // sheet does not shrink under the finger.
    val dated = if (done) {
        item.withChecked(false, minute).taskWhen(minute, lateWord = false, compact = true)?.let { TaskWhen(it.time, it.note, clock = it.clock) }
    } else {
        item.taskWhen(minute, lateWord = false, compact = true)
    }
    val timed = dated ?: noDate?.takeIf { !done && task.dueAtMillis == null }?.let { TaskWhen(it, note = null) }
    val label = if (listName == null || done) {
        timed
    } else {
        (timed ?: TaskWhen("", note = null)).let { it.copy(note = listOfNotNull(it.note, listName).joinToString(" · ")) }
    }
    val glow = rememberHighlight(env.highlightItemId == item.id)
    val toggleName = if (item.checked) item.text else stringResource(Res.string.desk_reminder_done_a11y, item.text)
    TaskRow(
        item = item,
        compact = true,
        onCheckedChange = { env.actions.onTaskToggle(task, it) },
        onDetailsClick = { env.actions.onTaskOpen(task) },
        modifier = modifier.drawBehind { if (glow.value > 0f) drawRect(Colors.mark, alpha = glow.value * 0.45f) },
        nowMillis = minute,
        container = RowContainer.Grouped,
        whenLabel = label,
        toggleModifier = Modifier.testTag("desk_today_row_${item.id}_check").semantics { contentDescription = toggleName },
        interactive = !LocalDeskTileEditing.current,
    )
}

/** Where a row's title starts: the row's inset, its checkbox and the gap after it. */
private val SheetTextStart: Dp
    get() = AppDensity.GroupRowPaddingHorizontal + AppDensity.RoundCheckboxBox + AppDensity.GroupRowGap

/** Most tasks the stacked arrangement holds; with more the list stands beside the sky. */
private const val STACKED_MAX_TASKS = 3
private const val MillisPerMinute = 60_000L
private val StackedSkyMin = 46.dp
private val StackedArcMinWidth = 300.dp
private val SheetSlack = 2.dp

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
    val noDate = mixedNoDate(ui)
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
            compactRow = { i -> TodayRow(pending[i], env, titleMaxLines = 1, Modifier.fillMaxHeight().paperRule(i > 0), noDate) },
        ) { i ->
            val line = Modifier.fillMaxHeight().paperRule(i > 0)
            val extra = i - pending.size
            when {
                extra < 0 -> TodayRow(pending[i], env, titleMaxLines = 2, line, noDate)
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
private fun TodayRow(row: DeskTodayRow, env: DeskTileEnv, titleMaxLines: Int, modifier: Modifier, noDate: String?) =
    DeskTodayTaskRow(row.task, env, modifier, overdue = row.overdue, titleMaxLines = titleMaxLines, noDateWord = noDate)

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
            val word = todayWord(ui).takeIf { ui.counting }
            if (word != null) {
                Text(word, style = deskText(15.sp), color = ui.colors.soft, maxLines = 1, modifier = Modifier.padding(start = 9.dp).alignByBaseline())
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
    // The same words as ever; the stacked sheet's own row always says which day it adds to.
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
    noDateWord: String? = null,
) {
    val item = task.item
    val due = task.dueAtMillis
    val time = when {
        due == null -> noDateWord.takeIf { !done }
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

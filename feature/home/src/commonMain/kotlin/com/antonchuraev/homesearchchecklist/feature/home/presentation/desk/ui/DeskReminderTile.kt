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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDeskShapes
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskReminder
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource

private val Colors = AppTilePalette.Peach

/** The next reminder: its time, a clock with the time marked on it, and Done (or Change, when not today). */
@Composable
internal fun DeskReminderTile(reminder: DeskReminder?, size: DeskTileSize, env: DeskTileEnv, modifier: Modifier) {
    DeskTileField(Colors, modifier) {
        CappedFontScale(if (size.rows == 1) DeskLowScale else DeskTallScale) {
            when {
                reminder == null && size.rows == 1 -> EmptyLow(size, env)
                reminder == null -> EmptyTall(env)
                size.rows == 1 -> ReminderLow(reminder, size, env)
                else -> ReminderTall(reminder, size, env)
            }
        }
    }
}

/** Where the reminder stands on the clock's rim. */
@Composable
private fun rememberMark(reminder: DeskReminder, env: DeskTileEnv): DeskClockMark = remember(reminder.dueAtMillis, reminder.missed, env.timeZone) {
    val t = Instant.fromEpochMilliseconds(reminder.dueAtMillis).toLocalDateTime(env.timeZone)
    DeskClockMark(t.hour, t.minute, reminder.missed)
}

/** With [countdown], the running time left in the last hour. "in 25 min · Monthly" or "Fri, Dec 25", then the short form; a missed one says so on a chip. */
@Composable
private fun When(reminder: DeskReminder, env: DeskTileEnv, modifier: Modifier = Modifier, countdown: Boolean = false) {
    if (reminder.missed) {
        DeskShrinkText(
            stringResource(Res.string.desk_reminder_missed),
            12.5.sp,
            AppTilePalette.Alert,
            weight = FontWeight.SemiBold,
            modifier = modifier.clip(AppDeskShapes.Chip).background(AppTilePalette.AlertGround).padding(horizontal = 8.dp, vertical = 2.dp),
        )
        return
    }
    if (countdown && !LocalReducedMotion.current && env.derived { reminder.dueAtMillis - it in 1..HourMillis }) {
        Countdown(reminder, env, modifier)
        return
    }
    // The minute is read here, so its tick recomposes this line alone.
    val text = deskReminderWhen(reminder.dueAtMillis, env.now(), env.timeZone)
    val rule = reminder.repeatRule?.shortLabel()
    val dueDay = epochDayOfMillis(reminder.dueAtMillis, env.timeZone)
    val today = env.rememberToday()
    val date = if (dueDay > today + 1) deskHeaderDate(dueDay, today) else text
    val full = if (rule != null) stringResource(Res.string.desk_row_meta, date, rule) else null
    // A date of another year that does not fit keeps its year and gives up the day, never the other way round.
    val brief = if (dueDay > today + 1) deskMonthYear(LocalDate.fromEpochDays(dueDay.toInt()), today) else null
    DeskFirstFitText(listOfNotNull(full, date, text, brief).distinct(), deskText(13.5.sp), Colors.soft, modifier)
}

/**
 * "in 24:59", each second while the tile is on screen. Sized once, by the widest value it can have, so it never jumps:
 * the repeat rule goes first, then the line gets smaller. A screen reader hears the time it is due, not the seconds.
 */
@Composable
private fun Countdown(reminder: DeskReminder, env: DeskTileEnv, modifier: Modifier) {
    val due = reminder.dueAtMillis
    val clock = env.wallClock
    var now by remember(due, clock) { mutableStateOf(clock?.invoke() ?: 0L) }
    var onScreen by remember { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    if (clock != null && onScreen) {
        LaunchedEffect(due, clock, lifecycle) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                do {
                    now = clock()
                    // Wake as the next whole second is left.
                    delay((due - now).mod(SecondMillis).let { if (it == 0L) SecondMillis else it })
                } while (now < due)
            }
        }
    }
    val left = (due - if (clock != null) now else env.now()).coerceIn(0L, HourMillis - SecondMillis)
    val seconds = (left + SecondMillis - 1) / SecondMillis
    val rule = reminder.repeatRule?.shortLabel()
    val bold = SpanStyle(color = AppTilePalette.Paper, fontWeight = FontWeight.Bold)

    @Composable
    fun line(time: String, withRule: Boolean): AnnotatedString {
        val count = stringResource(Res.string.desk_reminder_in_time, time)
        if (!withRule || rule == null) return AnnotatedString(count, bold)
        val whole = stringResource(Res.string.desk_row_meta, count, rule)
        return buildAnnotatedString {
            append(whole)
            val at = whole.indexOf(count)
            if (at >= 0) addStyle(bold, at, at + count.length)
        }
    }
    val time = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
    val style = deskText(13.5.sp).copy(color = Colors.soft)
    val spoken = stringResource(Res.string.desk_reminder_due_at, deskTimeOfDay(due, env.timeZone))
    Layout(
        content = {
            listOf(true, false).forEach { withRule ->
                BasicText(line(WidestCountdown, withRule), style = style, maxLines = 1, softWrap = false)
                BasicText(line(time, withRule), style = style, maxLines = 1, softWrap = false)
            }
        },
        modifier = modifier
            .onGloballyPositioned { onScreen = !it.boundsInRoot().isEmpty }
            .clearAndSetSemantics { text = AnnotatedString(spoken) },
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(Constraints()) }
        val short = placeables[0].width > constraints.maxWidth
        val widest = placeables[if (short) 2 else 0]
        val shown = placeables[if (short) 3 else 1]
        val scale = (constraints.maxWidth.toFloat() / widest.width.coerceAtLeast(1)).coerceAtMost(1f)
        layout(
            widest.width.coerceIn(constraints.minWidth, constraints.maxWidth),
            shown.height.coerceIn(constraints.minHeight, constraints.maxHeight),
        ) {
            shown.placeRelativeWithLayer(0, 0) {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(if (layoutDirection == LayoutDirection.Rtl) 1f else 0f, 0.5f)
            }
        }
    }
}

/** Tabular digits: no other time left is wider. */
private const val WidestCountdown = "59:59"
private const val SecondMillis = 1_000L

@Composable
private fun Modifier.openReminder(reminder: DeskReminder, env: DeskTileEnv) =
    clickable(enabled = !LocalDeskTileEditing.current) { env.actions.onTaskOpen(reminder.task) }

@Composable
private fun ReminderHead(modifier: Modifier = Modifier) = BoxWithConstraints(modifier) {
    // The short name where two columns cannot hold the long one in one line.
    val narrow = maxWidth < 150.dp * LocalDensity.current.fontScale
    DeskQuietHeader(DeskTileIcons.Bell, stringResource(if (narrow) Res.string.desk_reminder_short else Res.string.desk_tile_next_reminder), colors = Colors)
}

@Composable
private fun ReminderTall(reminder: DeskReminder, size: DeskTileSize, env: DeskTileEnv) {
    val time = deskTimeOfDay(reminder.dueAtMillis, env.timeZone)
    val mark = rememberMark(reminder, env)
    val note = reminder.task.item.note?.takeIf { it.isNotBlank() }
    BoxWithConstraints(Modifier.fillMaxSize().openReminder(reminder, env)) {
        val wide = size == DeskTileSize.Large
        // Beside a 58dp dial the caption has no room once the text grows: it goes under both.
        val tight = !wide && (maxWidth < 170.dp || LocalDensity.current.fontScale > 1.15f)
        FitColumn(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp)) {
            ReminderHead(Modifier.fitPriority(FitPriority.Header))
            Row(Modifier.fitPriority(FitPriority.Header).fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    DeskPhrase(time, if (wide) 40f else 31f)
                    if (!tight) When(reminder, env, countdown = true)
                }
                Spacer(Modifier.width(8.dp))
                DeskClock(Colors, mark, env.now, env.timeZone, if (wide) 78.dp else if (tight) 50.dp else 58.dp)
            }
            if (tight) Box(Modifier.fitPriority(FitPriority.Overflow).padding(top = 1.dp)) { When(reminder, env, countdown = true) }
            Box(Modifier.fitFill(minHeight = 20.dp * LocalDensity.current.fontScale, priority = FitPriority.Overflow), contentAlignment = Alignment.CenterStart) {
                DeskWordSafeText(reminder.task.item.text, deskText(15.5.sp, FontWeight.SemiBold, lineHeight = 1.22f), maxLines = 2, color = AppTilePalette.Ink)
            }
            if (note != null) DeskCaption(note, Colors, Modifier.fitPriority(FitPriority.Hint).padding(bottom = 4.dp), size = 13f)
            Box(Modifier.fitPriority(FitPriority.Footer).wideBy(5.dp)) { ReminderPill(reminder, env) }
        }
    }
}

@Composable
private fun ReminderPill(reminder: DeskReminder, env: DeskTileEnv) {
    if (reminder.dueToday) {
        DeskPill(
            stringResource(Res.string.desk_reminder_done),
            DeskTileIcons.Check,
            Colors,
            { env.actions.onReminderDone(reminder) },
            Modifier.testTag("desk_next_reminder_done"),
            description = stringResource(Res.string.desk_reminder_done_a11y, reminder.task.item.text),
        )
    } else {
        DeskPill(stringResource(Res.string.desk_reminder_change), DeskTileIcons.Bell, Colors, { env.actions.onReminderChangeTime(reminder) }, Modifier.testTag("desk_reminder_change"))
    }
}

@Composable
private fun ReminderLow(reminder: DeskReminder, size: DeskTileSize, env: DeskTileEnv) {
    val wide = size != DeskTileSize.Small
    val editing = LocalDeskTileEditing.current
    Row(
        Modifier.fillMaxSize().openReminder(reminder, env).padding(start = 15.dp, end = if (editing) 44.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (wide) 14.dp else 3.dp),
    ) {
        if (wide) DeskClock(Colors, rememberMark(reminder, env), env.now, env.timeZone, 64.dp)
        FitColumn(Modifier.weight(1f), wrapHeight = true) {
            DeskCaption(reminder.task.item.text, Colors, Modifier.fitPriority(FitPriority.Row), size = 14f)
            DeskPhrase(deskTimeOfDay(reminder.dueAtMillis, env.timeZone), 30f, Modifier.fitPriority(FitPriority.Header))
            Box(Modifier.fitPriority(FitPriority.Overflow)) { When(reminder, env) }
        }
        if (!wide) {
            if (!editing) DeskClock(Colors, rememberMark(reminder, env), env.now, env.timeZone, 54.dp)
        } else if (reminder.dueToday) {
            DeskRoundButton(
                DeskTileIcons.Check,
                stringResource(Res.string.desk_reminder_done_a11y, reminder.task.item.text),
                Colors,
                { env.actions.onReminderDone(reminder) },
                Modifier.testTag("desk_next_reminder_done"),
            )
        } else {
            DeskRoundButton(DeskTileIcons.Bell, stringResource(Res.string.desk_reminder_change), Colors, { env.actions.onReminderChangeTime(reminder) }, Modifier.testTag("desk_reminder_change"))
        }
    }
}

@Composable
private fun EmptyTall(env: DeskTileEnv) {
    val onAdd = { env.onIntent(DeskIntent.AddReminder) }
    FitColumn(
        Modifier.fillMaxSize().clickable(enabled = !LocalDeskTileEditing.current, onClick = onAdd).padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp),
    ) {
        ReminderHead(Modifier.fitPriority(FitPriority.Header))
        BoxWithConstraints(Modifier.fitFill(minHeight = 78.dp).padding(top = 4.dp, bottom = 10.dp).wideBy(3.dp), contentAlignment = Alignment.BottomStart) {
            val text = stringResource(Res.string.desk_reminder_set_time)
            // The dial gives way to the longest word before the words get smaller.
            val word = with(LocalDensity.current) {
                rememberTextMeasurer().measure(text.split(' ').maxBy { it.length }, deskText(deskCappedSp(25f), FontWeight.Bold)).size.width.toDp()
            }
            val dial = (maxWidth - word - 8.dp).coerceIn(54.dp, 72.dp)
            Row(Modifier.padding(start = 3.dp), verticalAlignment = Alignment.Bottom) {
                DeskWordPhrase(text, 25f, maxLines = 2, Modifier.weight(1f), lineHeight = 1.14f)
                Spacer(Modifier.width(4.dp))
                DeskClock(Colors, null, env.now, env.timeZone, dial)
            }
        }
        DeskPill(
            stringResource(Res.string.desk_action_add),
            DeskTileIcons.Plus,
            Colors,
            onAdd,
            Modifier.fitPriority(FitPriority.Footer).wideBy(5.dp).testTag("desk_reminder_add"),
            description = stringResource(Res.string.desk_reminder_add),
        )
    }
}

@Composable
private fun EmptyLow(size: DeskTileSize, env: DeskTileEnv) {
    val onAdd = { env.onIntent(DeskIntent.AddReminder) }
    val editing = LocalDeskTileEditing.current
    Row(
        Modifier.fillMaxSize().clickable(enabled = !editing, onClick = onAdd).padding(start = 15.dp, end = if (editing) 44.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Column(Modifier.weight(1f)) {
            DeskShrinkText(stringResource(Res.string.desk_reminder_short), 14.sp, Colors.soft)
            DeskWordPhrase(stringResource(Res.string.desk_reminder_set_time), 22f, maxLines = 2, lineHeight = 1.14f)
        }
        if (!editing) {
            DeskClock(Colors, null, env.now, env.timeZone, 54.dp)
            if (size != DeskTileSize.Small) {
                DeskRoundButton(DeskTileIcons.Plus, stringResource(Res.string.desk_reminder_add), Colors, onAdd, Modifier.testTag("desk_reminder_add"))
            }
        }
    }
}

private const val HourMillis = 3_600_000L

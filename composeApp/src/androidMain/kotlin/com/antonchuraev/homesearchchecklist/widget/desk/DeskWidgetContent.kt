package com.antonchuraev.homesearchchecklist.widget.desk

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.TextAlign
import com.antonchuraev.aichecklists.R
import com.antonchuraev.homesearchchecklist.MainActivity
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTileColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTilePalette
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHeroDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskSky
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.colors
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.deskIsSouthern
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.deskMoonPhase
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.deskNearestOpenMark
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.deskNight
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.deskSkyStep
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.drawDeskDayArc
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.drawDeskNightArc
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.sun
import com.antonchuraev.homesearchchecklist.notification.ExactItemAlarms
import com.antonchuraev.homesearchchecklist.widget.actions.ReconfigureAction
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

// The desk launcher widgets in R6 "colour tiles" (docs/designs/home-desk-2026-11-27). The field, the paper,
// the texts, the rings and the buttons are native views: TalkBack reads them and they take taps. Only the
// drawn things (the arc, the dial, the pad's rings, the abacus, the bricks, the folders, the snapshot and
// the sheet) are bitmaps, drawn by the Home tiles' own functions.
//
// Rows are plain Columns capped by the size, never a LazyColumn, whose click trampoline crashes on some
// OEMs (see ToggleItemActivity). Every tile is clickable as a whole; rows, rings and buttons sit on top.
//
// Times are absolute: between two updates "in 25 min" would lie. Today and Next reminder are drawn again every 15
// minutes, all with a date after midnight (DeskWidgetAlarm), the others every 30; the sun on the day's arc may lag by those 15, 2% of its path,
// and so may the turn of the day to evening and night (DeskSky).
// The hands of the clock run by themselves (DeskWidgetClock.kt), and so does the last hour's countdown (DeskWidgetCountdown.kt).
//
// Here: the kinds fed by every list's tasks except the week, and the messages. The week and the projects are
// in DeskWidgetWeekProjects.kt, one list's kinds in DeskWidgetLists.kt, Quick capture in DeskWidgetCapture.kt.

/** The message-only states. */
enum class DeskMessage {
    Loading, Removed, ChooseList,

    /** The widget's recipe is newer than this version of the app. */
    Update,
}

/**
 * @param cells the sizes the launcher shows this widget at, see [deskDrawnSize].
 * @param exactAlarms the reminders that may be counted down. Watched by the caller: a flow collected in here would keep
 *   `GlanceRemoteViews.compose` (the pin preview) from ever ending.
 */
@Composable
fun DeskWidgetContent(
    kind: DeskTileKind,
    target: DeskWidgetTarget?,
    data: DeskWidgetData?,
    nowMillis: Long,
    cells: List<DpSize> = emptyList(),
    exactAlarms: Map<ExactItemAlarms.Slot, Long> = ExactItemAlarms.current.value,
) = Anew {
    CompositionLocalProvider(LocalDeskCells provides cells) { DeskWidgetTile(kind, target, data, nowMillis, exactAlarms) }
}

@Composable
private fun DeskWidgetTile(
    kind: DeskTileKind,
    target: DeskWidgetTarget?,
    data: DeskWidgetData?,
    nowMillis: Long,
    exactAlarms: Map<ExactItemAlarms.Slot, Long>,
) {
    when {
        target is DeskWidgetTarget.Removed -> DeskMessageContent(DeskMessage.Removed, kind)
        target == DeskWidgetTarget.NeedsChoice -> DeskMessageContent(DeskMessage.ChooseList, kind)
        target == null || data == null -> DeskMessageContent(DeskMessage.Loading, kind)
        data is DeskWidgetData.OneList && data.list.notFound -> DeskMessageContent(DeskMessage.Removed, kind)
        else -> {
            val tasks = (data as? DeskWidgetData.Tasks)?.tasks.orEmpty()
            val list = (data as? DeskWidgetData.OneList)?.list
            when (kind) {
                DeskTileKind.Today -> TodayTile(tasks, nowMillis)
                DeskTileKind.NextReminder -> NextReminderTile(tasks, nowMillis, exactAlarms)
                DeskTileKind.WeekAhead -> WeekAheadTile(tasks, nowMillis)
                DeskTileKind.Projects -> ProjectsTile((data as? DeskWidgetData.Projects)?.projects.orEmpty())
                DeskTileKind.QuickCapture -> QuickCaptureTile()
                DeskTileKind.Checklist ->
                    if (list != null) ChecklistTile(list, nowMillis) else DeskMessageContent(DeskMessage.Loading, kind)
                DeskTileKind.Progress ->
                    if (list != null) ProgressTile(list, nowMillis) else DeskMessageContent(DeskMessage.Loading, kind)
                DeskTileKind.AiWidget ->
                    if (data is DeskWidgetData.Ai) AiTile(data, nowMillis) else DeskMessageContent(DeskMessage.Update, kind)
            }
        }
    }
}

/** The field of a kind; a list's own tiles take the list's colour instead. */
private fun colorsOf(kind: DeskTileKind): AppTileColors = when (kind) {
    DeskTileKind.Today -> AppTilePalette.Blue
    DeskTileKind.NextReminder -> AppTilePalette.Peach
    DeskTileKind.WeekAhead -> AppTilePalette.Lilac
    DeskTileKind.Projects -> AppTilePalette.Amber
    DeskTileKind.QuickCapture, DeskTileKind.Checklist, DeskTileKind.Progress, DeskTileKind.AiWidget -> AppTilePalette.Graphite
}

internal fun openApp(): Action = actionStartActivity<MainActivity>()

// ─── Today ───────────────────────────────────────────────────────────────────

@Composable
private fun TodayTile(tasks: List<DeskTask>, now: Long) {
    val context = LocalContext.current
    val frame = rememberFrame()
    val zone = TimeZone.currentSystemDefault()
    // Every row the day has; how many of them stand here is the size's business (deskRowPlan).
    val model = deskTodayWidgetModel(tasks, now, zone, rowCapacity = Int.MAX_VALUE)
    val tomorrow = model.heroDay == DeskHeroDay.Tomorrow
    val moment = Instant.fromEpochMilliseconds(now).toLocalDateTime(zone)
    val sky = deskSkyStep(moment.hour, model.heroDay)
    val colors = sky.colors
    val overdueText = context.getString(R.string.desk_widget_overdue, model.overdueCount)
    // Everything open is overdue: the phrase itself says so.
    val onlyOverdue = model.overdueCount > 0 && model.pendingCount == model.overdueCount
    val phrase = when {
        tomorrow -> context.resources.getQuantityString(R.plurals.desk_widget_things, model.pendingCount, model.pendingCount)
        onlyOverdue -> overdueText
        model.pendingCount > 0 -> tasksLeft(context, frame, model.pendingCount)
        model.empty == DeskTodayEmpty.AllClear -> context.getString(R.string.desk_widget_all_clear)
        else -> context.getString(R.string.desk_widget_free_day)
    }
    // Whose tasks the number counts; a mix of dated and undated ones has no word.
    val day = when (model.word) {
        DeskTodayWord.Tomorrow -> context.getString(R.string.desk_widget_word_tomorrow)
        DeskTodayWord.Today -> context.getString(R.string.desk_widget_word_today)
        DeskTodayWord.NoDate -> context.getString(R.string.desk_widget_word_no_date)
        null -> null
    }.takeIf { !onlyOverdue }
    val chip = overdueText.takeIf { model.overdueCount > 0 && !onlyOverdue }
    val dayStart = dayStartMillis(now, zone)
    val doneToday = if (model.closed) context.getString(R.string.desk_widget_done_today, model.doneToday) else null
    // The stars are tomorrow's things: said aloud while the phrase is still about today.
    val ahead = model.tomorrowMarks.size.takeIf { it > 0 && !tomorrow && model.pendingCount > 0 }
        ?.let { context.resources.getQuantityString(R.plurals.desk_widget_things_tomorrow, it, it) }
    val nearest = deskNearestOpenMark(model.dayMarks, now)?.atMillis
    val narrow = frame.width == DeskWidgetWidth.Narrow
    val large = !narrow && frame.fontScale <= 1.05f
    val rows = model.rows.mapIndexed { i, task ->
        val late = i < model.overdueRowCount
        val time = task.dueAtMillis?.let {
            if (late) overdueLabel(context, it, now, zone) else timeLabel(context, it)
        }
        val meta = if (narrow) time ?: task.listTitle else listOfNotNull(time, task.listTitle).joinToString(" · ")
        DeskWidgetRow(task.item.text, meta, toggleAction(context, task, DeskTileKind.Today), openChecklist(task.checklistId), large, late, time?.takeIf { narrow }?.let { frame.rowDateSp(it, large) }, liveTick(context, task, DeskTileKind.Today, fillId = null))
    }
    val nextTime = model.next?.dueAtMillis?.takeIf { model.overdueRowCount == 0 }?.let { timeLabel(context, it) }
    // Only tasks without a date are left: "Today" would show none of them.
    val destination = if (model.word == DeskTodayWord.NoDate) DeskWidgetIntents.Destination.Inbox else DeskWidgetIntents.Destination.Today
    val open = openDestination(context, destination)
    val arc: @Composable (Float, Float, GlanceModifier) -> Unit = { w, h, modifier ->
        Drawn(w, h, listOf(sky, model.dayMarks, model.tomorrowMarks, model.closed, zone, now), modifier, description = ahead) {
            // An overdue ring sits on the horizon and reaches under it.
            inset(0f, 0f, 0f, 5.dp.toPx()) {
                if (sky == DeskSky.Night) {
                    val night = deskNight(model.heroDay, model.dayMarks, model.tomorrowMarks, now, zone)
                    drawDeskNightArc(colors, night, now, deskMoonPhase(moment.date), deskIsSouthern(zone), small = h < 56f)
                } else {
                    drawDeskDayArc(colors, model.dayMarks, dayStart, now, small = h < 56f, sun = sky.sun, closed = model.closed)
                }
            }
        }
    }

    when {
        frame.height == DeskWidgetHeight.Line ->
            OneLine(colors, open, frame, phrase, model.next?.item?.text ?: doneToday ?: day, chip ?: nextTime, middleShort = day.takeIf { doneToday != null })

        frame.height == DeskWidgetHeight.Low || (rows.isEmpty() && frame.height == DeskWidgetHeight.Short && !narrow) -> Field(colors, open, horizontal = 14.dp, top = 6.dp, centered = true) {
            val wide = frame.width == DeskWidgetWidth.Wide
            val textWidth = frame.widthDp - 28f - if (wide) 112f else 0f
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Phrase(frame, phrase, textWidth, 23f)
                    when {
                        chip != null -> frame.chip(chip, textWidth)?.let { AlertChip(it) }
                        else -> {
                            val doneSp = doneToday?.let { frame.fitSp(it, textWidth, 13.5f) }
                            val title = model.next?.item?.text ?: doneToday?.takeIf { doneSp != null } ?: day.orEmpty()
                            val timed = nextTime?.takeIf { !narrow }?.let { "$it · $title" }?.takeIf { frame.fits(it, 13.5f, textWidth) }
                            Label(timed ?: title, doneSp ?: 13.5f, colors.soft)
                        }
                    }
                }
                if (wide) arc(104f, 46f, GlanceModifier.padding(start = 8.dp).width(112.dp).height(46.dp))
            }
        }

        rows.isEmpty() -> Field(colors, open, horizontal = 14.dp, top = 12.dp, bottom = 14.dp) {
            // Nothing to tick: the phrase, the day and the arc in full.
            val inner = frame.widthDp - 28f
            val phraseDp = if (frame.fitSp(phrase, inner, 28f) != null) frame.line(28f) else frame.line(frame.wrapSp(phrase, inner, 14f, lines = 2)) * 2
            val space = frame.heightDp - 28f - phraseDp
            // "today" gives way to the arc, which says it too.
            val withDay = space - frame.line(13f) >= ARC_MIN_DP
            val room = (if (withDay) space - frame.line(13f) else space).coerceIn(ARC_MIN_DP, 150f)
            Phrase(frame, phrase, inner, 28f)
            if (withDay) {
                val done = doneToday?.let { text -> frame.fitSp(text, inner, 13f)?.let { text to it } }
                Label(done?.first ?: day.orEmpty(), done?.second ?: 13f, colors.soft)
            }
            // The horizon stands at the tile's foot however far the tile is stretched.
            Spacer(GlanceModifier.defaultWeight())
            arc(inner, room, GlanceModifier.fillMaxWidth().height(room.dp))
        }

        narrow && frame.height <= DeskWidgetHeight.Tall -> Field(colors, open, horizontal = 6.dp, top = 9.dp, bottom = 6.dp) {
            // Two columns: the nearest thing stands on the field, its ring the sun's colour as on the arc.
            val inner = frame.widthDp - 12f
            val tall = frame.height == DeskWidgetHeight.Tall
            // The title takes a second line where there is one: half a name is no name.
            val rowHeight = deskTwoLineRowDp(frame.fontScale) + if (tall) frame.line(ROW_TITLE_SP) * 0.75f + 4f else 0f
            val head = GlanceModifier.padding(horizontal = 7.dp)
            Phrase(frame, phrase, inner - 14f, if (tall) 26f else 22f, head)
            val chipDp = if (chip != null) frame.line(12f) + 2f else 0f
            val left = frame.heightDp - 15f - rowHeight - frame.line(24f) - chipDp
            // "2 things" alone would be taken for today's: tomorrow is said, and the night has what is left.
            val dayDp = if (tomorrow && day != null) frame.line(12.5f) else 0f
            val withArc = tall && left - dayDp >= 34f
            when {
                chip != null -> if (left >= -3f) frame.chip(chip, inner - 14f)?.let { Box(modifier = head) { AlertChip(it) } }
                day != null && (!withArc || tomorrow) && left >= frame.line(12.5f) -> Label(day, 12.5f, colors.soft, head)
            }
            if (withArc) {
                Box(modifier = GlanceModifier.fillMaxWidth().defaultWeight().padding(top = 2.dp, bottom = 5.dp), contentAlignment = Alignment.BottomCenter) {
                    arc(inner - 10f, (left - dayDp - 7f).coerceIn(27f, 60f), GlanceModifier.fillMaxSize())
                }
            } else {
                Spacer(GlanceModifier.defaultWeight())
            }
            // The row gives a little of its blank for a gap under the chip.
            val gapDp = if (chip != null && !tall) (3f - left).coerceIn(0f, 5f) else 0f
            BoxRow(
                colors, rows.first(), rowHeight - gapDp,
                sun = nearest != null && model.rows.first().dueAtMillis == nearest,
                titleLines = if (tall) 2 else 1,
            )
        }

        else -> Field(colors, open, horizontal = 8.dp, top = 8.dp) {
            val dayDp = if (tomorrow && day != null) frame.line(12.5f) else 0f
            val arcDp = if (chip != null) frame.line(12f) + 10f else 48f + dayDp
            val headDp = if (narrow) frame.line(26f) + arcDp else TODAY_HEAD_DP
            if (narrow) {
                val head = GlanceModifier.padding(horizontal = 6.dp)
                Phrase(frame, phrase, frame.widthDp - 28f, 26f, head)
                if (chip != null) {
                    Box(modifier = head.height(arcDp.dp)) { frame.chip(chip, frame.widthDp - 28f)?.let { AlertChip(it) } }
                } else {
                    if (tomorrow && day != null) Label(day, 12.5f, colors.soft, head)
                    arc(frame.widthDp - 24f, 42f, GlanceModifier.fillMaxWidth().height(48.dp).padding(bottom = 6.dp))
                }
            } else {
                // Things without a date have no place on the arc: it gives way to the words that say so.
                TodayHeader(frame, colors, phrase, day, chip, arc, dayMatters = tomorrow || model.word == DeskTodayWord.NoDate)
            }
            // On two columns a title needs its second line.
            val rowDp = (if (large) deskTwoLineRowDp(frame.fontScale, ROW_TITLE_LARGE_SP, ROW_META_LARGE_SP) else deskTwoLineRowDp(frame.fontScale)) + if (narrow) frame.line(ROW_TITLE_SP) * 0.75f else 0f
            val plan = deskRowPlan(frame.heightDp - 16f - headDp, rows.size, rowDp, frame.line(12.5f) + 7f)
                // With large letters the row is a hair over the panel's height, and still whole.
                .let { if (it.rows == 0) DeskRowPlan(1, more = false, spare = 0) else it }
            Column(modifier = GlanceModifier.fillMaxWidth().defaultWeight().shape(R.drawable.desk_panel_shape, AppTilePalette.Paper)) {
                PaperRows(colors, rows, plan, context.getString(R.string.desk_widget_more, rows.size - plan.rows), startDp = if (narrow) 7f else 12f, titleLines = if (narrow) 2 else 1)
            }
        }
    }
}

/** "2 tasks left" where it stands whole in large letters next to what takes [beside] dp, else the short "2 left". */
internal fun tasksLeft(context: Context, frame: DeskWidgetFrame, count: Int, beside: Float = frame.besideTodayDp()): String {
    val long = context.resources.getQuantityString(R.plurals.desk_widget_phrase_left_tasks, count, count)
    return long.takeIf { frame.fits(it, TASKS_LEFT_SP, frame.widthDp - 28f - beside) }
        ?: context.getString(R.string.desk_widget_phrase_left, count)
}

/** The arc of the Today tile, or the rest of its only line. */
private fun DeskWidgetFrame.besideTodayDp(): Float = when {
    height == DeskWidgetHeight.Line -> if (width == DeskWidgetWidth.Wide) 200f else widthDp
    width == DeskWidgetWidth.Wide -> 120f
    width == DeskWidgetWidth.Narrow -> 0f
    else -> 80f
}

private const val TASKS_LEFT_SP = 22f

/** Two lines of one text in lines: the font padding between them is not there. */
private const val TWO_LINES = 1.88f

/** Between the name and the round button under it. */
private const val BUTTON_GAP_DP = 4f

/** Lower than this the sun has nowhere to rise to. */
private const val ARC_MIN_DP = 28f

/** "4 left today" and the day's arc in one line, 44dp tall. [dayMatters] = the arc gives way to [day]: "2 things" alone would be taken for today's. */
@Composable
private fun TodayHeader(
    frame: DeskWidgetFrame,
    colors: AppTileColors,
    phrase: String,
    day: String?,
    chip: String?,
    arc: @Composable (Float, Float, GlanceModifier) -> Unit,
    dayMatters: Boolean = false,
) {
    val inner = frame.widthDp - 28f
    fun besidePhrase(room: Float, maxSp: Float) = room - frame.width(phrase, frame.phraseSp(phrase, room, maxSp)) - 18f
    val daySp = frame.sp(12.5f, 15.5f)
    fun dayFits(room: Float, maxSp: Float) = !dayMatters || day == null || frame.fits(day, MIN_READABLE_SP, besidePhrase(room, maxSp) + 12f)
    // The phrase gives up its large letters before "2 overdue" goes missing, or the arc beside "tomorrow".
    val phraseMax = listOf(frame.sp(26f, 30f), 26f, 22f).let { sizes ->
        when (chip) {
            null -> sizes.firstOrNull { dayFits(inner - 80f, it) } ?: sizes.first()
            else -> sizes.firstOrNull { frame.fits(chip, MIN_READABLE_SP, besidePhrase(inner - 8f, it)) } ?: sizes.last()
        }
    }
    // No room for both in letters one can read: what is overdue is said, as on Home, and the rows show the rest.
    if (chip != null && !frame.fits(chip, MIN_READABLE_SP, besidePhrase(inner - 8f, phraseMax))) {
        TodayHeader(frame, colors, chip, day = null, chip = null, arc)
        return
    }
    // The words must be read, not guessed from a red ring: the arc gives way to them, down to nothing.
    val arcWidth = listOf(112f, 72f, 0f).first { arcWidth ->
        val room = inner - arcWidth - 8f
        when {
            arcWidth == 112f && frame.width != DeskWidgetWidth.Wide -> false
            arcWidth == 0f -> true
            chip == null && !dayFits(room, phraseMax) -> false
            chip == null -> frame.phraseSp(phrase, room, phraseMax) >= 0.8f * frame.phraseSp(phrase, inner - 8f, phraseMax)
            else -> frame.fits(chip, 11.5f, besidePhrase(room, phraseMax))
        }
    }
    val textWidth = inner - arcWidth - 8f
    val sp = frame.phraseSp(phrase, textWidth, phraseMax)
    val rest = textWidth - frame.width(phrase, sp) - 6f
    Row(modifier = GlanceModifier.fillMaxWidth().height(TODAY_HEAD_DP.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(modifier = GlanceModifier.defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
            Label(phrase, sp, AppTilePalette.Ink, weight = FontWeight.Bold)
            // A word that does not fit whole stands in the smaller letters or is dropped, not cut.
            val beside = chip?.let { frame.chip(it, rest) }
            val said = day?.takeIf { chip == null }?.let { if (dayMatters) frame.fitSp(it, rest, daySp) else listOf(daySp, 12.5f).firstOrNull { sp -> frame.fits(it, sp, rest) } }
            when {
                beside != null -> {
                    Spacer(GlanceModifier.width(6.dp))
                    AlertChip(beside)
                }
                said != null -> Label(day, said, colors.soft, GlanceModifier.padding(start = 5.dp, top = 5.dp))
            }
        }
        if (arcWidth > 0f) arc(arcWidth, 42f, GlanceModifier.width(arcWidth.dp).height(42.dp))
    }
}

// ─── Next reminder ───────────────────────────────────────────────────────────

@Composable
private fun NextReminderTile(tasks: List<DeskTask>, now: Long, exactAlarms: Map<ExactItemAlarms.Slot, Long>) {
    val context = LocalContext.current
    val frame = rememberFrame()
    val zone = TimeZone.currentSystemDefault()
    val colors = AppTilePalette.Peach
    val next = deskNextReminder(tasks, now, zone)
    val mark = next?.let {
        val at = Instant.fromEpochMilliseconds(it.dueAtMillis).toLocalDateTime(zone)
        DeskClockMark(at.hour, at.minute, it.missed)
    }
    val clock: @Composable (Float) -> Unit = { size -> ReminderClock(colors, mark, size) }

    if (next == null) {
        NoReminder(frame, colors, clock)
        return
    }

    val label = context.getString(R.string.desk_widget_reminder_short)
    val today = dayOf(now, zone)
    val dueDay = dayOf(next.dueAtMillis, zone)
    val dueToday = dueDay == today
    val time = timeLabel(context, next.dueAtMillis)
    val title = next.task.item.text
    val day = when (dueDay) {
        today -> context.getString(R.string.desk_widget_word_today)
        today + 1 -> context.getString(R.string.desk_widget_word_tomorrow)
        else -> dayLabel(context, next.dueAtMillis)
    }
    val missed = context.getString(R.string.desk_widget_missed)
    val open = openChecklist(next.task.checklistId)
    val done = toggleAction(context, next.task, DeskTileKind.NextReminder)
    val counting = exactAlarms.deskCountsDown(next.task.item.id, next.dueAtMillis, now)
    fun countdownSp(width: Float, maxSp: Float): Float? = if (counting) frame.countdownSp(context, width, maxSp) else null
    val whenLine: @Composable (Float, Float) -> Unit = { sp, width ->
        val countSp = countdownSp(width, sp)
        when {
            next.missed -> AlertChip(missed, frame.phraseSp(missed, width - 12f, sp - 1f))
            countSp != null -> Countdown(next.dueAtMillis, now, countSp)
            else -> Label(day, frame.phraseSp(day, width, sp), colors.soft)
        }
    }
    // Low sizes have no line for it, and a time without its day would lie.
    val notToday = if (next.missed) missed else day.takeIf { !dueToday }
    val narrow = frame.width == DeskWidgetWidth.Narrow

    when {
        frame.height == DeskWidgetHeight.Line -> OneLine(
            colors, open, frame,
            phrase = if (narrow) listOfNotNull(notToday, time).joinToString(" ") else time,
            middle = listOfNotNull(day.takeIf { !dueToday }, title).joinToString(" · "),
            end = null,
        ) {
            // The name first: "Missed" stands here only beside a whole one.
            val room = frame.widthDp - 86f - frame.phraseWidth(time, 18f) - frame.phraseWidth(title, 13.5f)
            if (next.missed && frame.fits(missed, MIN_READABLE_SP, room - 12f)) AlertChip(missed, MIN_READABLE_SP)
            if (dueToday) {
                Spacer(GlanceModifier.width(8.dp))
                DoneButton(colors, title, done, 34.dp)
            }
        }

        // Two columns: the name over the time, and beside the time the button, or the dial on another day.
        frame.height == DeskWidgetHeight.Low && narrow && frame.widthDp >= DESK_PAIR_MIN_DP -> Field(colors, open, horizontal = 9.dp, top = 2.dp, centered = true) {
            val broken = breakable(time)
            val date = if (dueDay == today + 1) day else shortDateLabel(context, next.dueAtMillis)
            // The dial gives way to the time and its day.
            val dialDp = listOf(46f, 40f, 34f).firstOrNull { d -> listOf(time, date).all { frame.fits(it, MIN_READABLE_SP, frame.widthDp - 24f - d) } } ?: 28f
            val beside = frame.widthDp - 24f - if (dueToday) 48f else dialDp
            val titleSp = listOf(13f, 12f).firstOrNull { frame.line(it) <= frame.heightDp - 52f - BUTTON_GAP_DP } ?: 11f
            Label(title, titleSp, colors.soft, GlanceModifier.fillMaxWidth())
            // The end of a long name stands right over the button.
            val gapDp = (frame.heightDp - 52f - frame.line(titleSp)).coerceIn(0f, BUTTON_GAP_DP)
            Row(modifier = GlanceModifier.fillMaxWidth().padding(top = gapDp.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = GlanceModifier.defaultWeight().padding(end = 6.dp)) {
                    when {
                        // No room for the word: the time stands in its colour, as an overdue date does.
                        next.missed -> AlertChip(broken, frame.wrapSp(broken, beside - 12f, 13f, lines = 2), maxLines = 2, spoken = "$missed, $time")
                        dueToday -> Label(broken, frame.wrapSp(broken, beside, if (' ' in broken) 15f else 20f, lines = 2), AppTilePalette.Ink, weight = FontWeight.Bold, maxLines = 2)
                        else -> {
                            Phrase(frame, time, beside, 17f)
                            Label(date, frame.phraseSp(date, beside, 12f), colors.soft)
                        }
                    }
                }
                if (dueToday) DoneButton(colors, title, done, 48.dp) else clock(dialDp)
            }
        }

        frame.height == DeskWidgetHeight.Low -> Field(colors, open, horizontal = 14.dp, top = 3.dp, centered = true) {
            val inner = frame.widthDp - 28f - if (!narrow && dueToday) 56f else 0f
            // Beside the time: "Missed", or the day when it is not today. A time without its day would lie.
            fun besideSp(width: Float): Float? {
                val word = notToday ?: return null
                return frame.fitSp(word, width - frame.phraseWidth(time, 23f) - if (next.missed) 19f else 7f, 12f)
            }
            // The name and the word are worth more than the dial.
            val withDial = !narrow && frame.fits(title, 13f, inner - 56f) && (notToday == null || besideSp(inner - 56f) != null)
            val textWidth = inner - if (withDial) 56f else 0f
            val beside = besideSp(textWidth)
            // Two columns have no room beside the time: the word goes under it, in smaller lines.
            val under = notToday != null && beside == null && frame.line(MIN_READABLE_SP) * 2 + frame.phraseLine(15.5f) + 2f <= frame.heightDp - 4f
            val word: @Composable (String, Float) -> Unit = { text, sp -> if (next.missed) AlertChip(text, sp) else Label(text, sp, colors.soft) }
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Label(title, if (under) MIN_READABLE_SP else 13f, colors.soft)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Phrase(frame, time, textWidth, if (under) 15.5f else 23f)
                        if (notToday != null && beside != null) {
                            Spacer(GlanceModifier.width(6.dp))
                            word(notToday, beside)
                        }
                    }
                    if (notToday != null && under) word(notToday, MIN_READABLE_SP)
                }
                if (withDial) clock(48f)
                if (!narrow && dueToday) {
                    Spacer(GlanceModifier.width(8.dp))
                    DoneButton(colors, title, done, 48.dp)
                }
            }
        }

        frame.height == DeskWidgetHeight.Short && narrow && dueToday -> Field(colors, open, horizontal = 8.dp, top = 6.dp) {
            // The name, the time and the button; what stands beside the button has to fit there whole.
            val inner = frame.widthDp - 16f
            val (titleSp, timeSp) = listOf(13f to 22f, 12f to 19.5f, MIN_READABLE_SP to 19.5f).firstOrNull { (t, p) -> frame.line(t) + frame.phraseLine(p) <= frame.heightDp - 60f } ?: (11.5f to 17f)
            Label(title, titleSp, AppTilePalette.Ink)
            // "Missed" takes the line of the time, which then stands beside the button.
            if (next.missed) AlertChip(missed, frame.phraseSp(missed, inner - 12f, 12f)) else Phrase(frame, time, inner, timeSp)
            Spacer(GlanceModifier.defaultWeight())
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val beside = inner - 52f
                if (next.missed) {
                    val broken = breakable(time)
                    Label(broken, frame.wordsSp(broken, beside, 16f), AppTilePalette.Ink, GlanceModifier.width(beside.dp), FontWeight.Bold, maxLines = 2)
                } else {
                    val countSp = countdownSp(beside, 12f)
                    if (countSp != null) Countdown(next.dueAtMillis, now, countSp) else frame.fitSp(day, beside, 12f)?.let { Label(day, it, colors.soft) }
                }
                Spacer(GlanceModifier.defaultWeight())
                DoneButton(colors, title, done, 48.dp)
            }
        }

        frame.height == DeskWidgetHeight.Short -> Field(colors, open, horizontal = 14.dp, top = 8.dp, centered = true) {
            Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    val textWidth = frame.widthDp - 28f - if (narrow) 0f else 116f
                    Phrase(frame, time, textWidth, 27f)
                    whenLine(13f, textWidth)
                    Label(title, 14f, AppTilePalette.Ink, maxLines = if (frame.fontScale > 1.1f) 1 else 2)
                }
                if (!narrow) {
                    clock(52f)
                    if (dueToday) {
                        Spacer(GlanceModifier.width(10.dp))
                        DoneButton(colors, title, done, 48.dp)
                    }
                }
            }
        }

        narrow -> Field(colors, open, horizontal = 14.dp, top = 10.dp, bottom = 12.dp) {
            val inner = frame.widthDp - 28f
            val titleSp = listOf(14f, 13f, 12f).firstOrNull { frame.wraps(title, it, inner, lines = 2) } ?: 14f
            val titleSizes = listOf(titleSp, 13f, 12f, MIN_READABLE_SP).filter { it <= titleSp }.distinct()
            // The tile's own margins, the gap over the name and the ends of "Missed" are 27dp.
            fun DeskWidgetFrame.used(timeMax: Float, nameSp: Float, foot: Float) =
                27f + line(phraseSp(time, inner, timeMax)) + line(13f) + line(nameSp) * TWO_LINES + foot
            // The name keeps its two lines: the dial gives way to them, and beside the button, which never does, the
            // time and then the name's own size. What does not fit even so would cut the button, so a line goes.
            val feet = if (dueToday) listOf(48f) else listOf(44f, 36f, 30f)
            fun DeskWidgetFrame.sizes(times: List<Float>): Triple<Float, Float, Float> {
                val sizes = times.flatMap { t -> feet.map { Triple(t, titleSp, it) } } + titleSizes.map { Triple(times.last(), it, feet.last()) }
                return sizes.firstOrNull { (t, n, f) -> used(t, n, f) <= heightDp } ?: sizes.last()
            }
            val times = listOf(29f, 26f, 23f, 20f)
            // With a larger font setting the time is never smaller than with the default one: the name gives way first.
            val plainDp = DeskWidgetFrame(frame.widthDp, frame.heightDp, fontScale = 1f).run { phraseSp(time, inner, sizes(times).first) }
            val (timeMax, nameSp, foot) = frame.sizes(times.filter { frame.dp(frame.phraseSp(time, inner, it)) >= plainDp }.ifEmpty { times.take(1) })
            val spare = frame.heightDp - frame.used(timeMax, nameSp, foot)
            val labelled = spare >= frame.line(13f)
            val more = ((spare - if (labelled) frame.line(13f) else 0f) / frame.line(nameSp)).toInt().coerceAtMost(2)
            if (labelled) Label(label, frame.phraseSp(label, inner, 13f), colors.soft)
            Phrase(frame, time, inner, timeMax)
            whenLine(13f, inner)
            Label(title, nameSp, AppTilePalette.Ink, GlanceModifier.padding(top = 3.dp), maxLines = if (spare >= 0f) frame.wholeLines(title, nameSp, inner, 2 + more) else 1)
            Spacer(GlanceModifier.defaultWeight())
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                clock(minOf(foot - 2f, 42f))
                Spacer(GlanceModifier.defaultWeight())
                if (dueToday) DoneButton(colors, title, done, 48.dp)
            }
        }

        else -> Field(colors, open, horizontal = 15.dp, top = 12.dp, bottom = 14.dp) {
            val tall = frame.height > DeskWidgetHeight.Tall
            // "Missed" and the label stand whole; the dial gives way.
            val dialSize = listOf(72f, 56f, 44f).filter { tall || it < 72f }.let { sizes ->
                sizes.firstOrNull { d -> frame.fits(missed, MIN_READABLE_SP, frame.widthDp - 50f - d) && frame.fits(label, MIN_READABLE_SP, frame.widthDp - 38f - d) } ?: sizes.last()
            }
            Row(modifier = GlanceModifier.fillMaxSize()) {
                Column(modifier = GlanceModifier.defaultWeight().fillMaxHeight()) {
                    val textWidth = frame.widthDp - 38f - dialSize
                    Label(label, frame.phraseSp(label, textWidth, frame.sp(14f, 16f)), colors.soft)
                    Phrase(frame, time, textWidth, if (tall) 38f else frame.sp(31f, 35f))
                    whenLine(frame.sp(13.5f, 15.5f), textWidth)
                    val rule = next.task.item.repeatRule
                    if (rule != null && tall) Label(context.getString(repeatLabel(rule)), 13f, colors.soft)
                    Spacer(GlanceModifier.defaultWeight())
                    Label(title, if (tall) frame.sp(17f, 19f) else frame.sp(14f, 17f), AppTilePalette.Ink, maxLines = if (tall) 3 else 2, weight = FontWeight.Bold)
                    val note = next.task.item.note?.takeIf { it.isNotBlank() }
                    if (note != null && tall) Label(note, 13f, colors.soft, maxLines = 2)
                }
                Column(modifier = GlanceModifier.fillMaxHeight().padding(start = 8.dp), horizontalAlignment = Alignment.End) {
                    clock(dialSize)
                    Spacer(GlanceModifier.defaultWeight())
                    if (dueToday) DoneButton(colors, title, done, 48.dp)
                }
            }
        }
    }
}

@Composable
private fun NoReminder(frame: DeskWidgetFrame, colors: AppTileColors, clock: @Composable (Float) -> Unit) {
    val context = LocalContext.current
    val label = context.getString(R.string.desk_widget_reminder_short)
    val nothing = context.getString(R.string.desk_widget_nothing_coming)
    // Whole words in letters one can read, or fewer of them.
    fun said(widthDp: Float, lines: Int) = if (frame.wraps(nothing, MIN_READABLE_SP, widthDp, lines)) nothing else context.getString(R.string.desk_widget_nothing_short)
    when (frame.height) {
        DeskWidgetHeight.Line -> OneLine(colors, openApp(), frame, said(frame.widthDp - 24f, if (frame.width == DeskWidgetWidth.Narrow) 2 else 1), null, null)
        DeskWidgetHeight.Low, DeskWidgetHeight.Short -> Field(colors, openApp(), horizontal = 14.dp, top = 6.dp, centered = true) {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val textWidth = frame.widthDp - 28f - if (frame.width != DeskWidgetWidth.Narrow) 56f else 0f
                Column(modifier = GlanceModifier.defaultWeight().padding(end = if (frame.width != DeskWidgetWidth.Narrow) 8.dp else 0.dp)) {
                    frame.fitSp(label, textWidth, 13f)?.let { Label(label, it, colors.soft) }
                    val lines = if (frame.height == DeskWidgetHeight.Low) 2 else 3
                    val text = said(textWidth - 2f, lines)
                    Label(text, frame.wrapSp(text, textWidth - 2f, 14f, lines), AppTilePalette.Ink, maxLines = lines, weight = FontWeight.Bold)
                }
                if (frame.width != DeskWidgetWidth.Narrow) clock(48f)
            }
        }
        else -> Field(colors, openApp(), horizontal = 14.dp, top = 12.dp, bottom = 14.dp) {
            Label(label, frame.phraseSp(label, frame.widthDp - 28f, 14f), colors.soft)
            val text = said(frame.widthDp - 30f, 3)
            Label(text, frame.wrapSp(text, frame.widthDp - 30f, 17f, 3), AppTilePalette.Ink, maxLines = 3, weight = FontWeight.Bold)
            Spacer(GlanceModifier.defaultWeight())
            clock(52f)
        }
    }
}

/** "↻ Daily" … — the rule's cadence (an interval > 1 or a weekday set shows as its base cadence). */
private fun repeatLabel(rule: ReminderRepeatRule): Int = when (rule.type) {
    RepeatType.DAILY -> R.string.desk_widget_repeat_daily
    RepeatType.WEEKLY -> R.string.desk_widget_repeat_weekly
    RepeatType.MONTHLY -> R.string.desk_widget_repeat_monthly
    RepeatType.YEARLY -> R.string.desk_widget_repeat_yearly
}

// ─── Messages ────────────────────────────────────────────────────────────────

/** Loading and Update open the app; Removed / Choose a list open the list picker (ReconfigureAction). */
@Composable
fun DeskMessageContent(message: DeskMessage, kind: DeskTileKind) {
    val context = LocalContext.current
    val frame = rememberFrame()
    val colors = if (message == DeskMessage.Loading) colorsOf(kind) else AppTilePalette.Graphite
    val action = if (message == DeskMessage.Loading || message == DeskMessage.Update) openApp() else actionRunCallback<ReconfigureAction>()
    val (title, button) = when (message) {
        DeskMessage.Loading -> context.getString(R.string.widget_loading) to null
        DeskMessage.Removed -> context.getString(R.string.desk_widget_removed) to context.getString(R.string.desk_widget_choose_another)
        DeskMessage.ChooseList -> null to context.getString(R.string.desk_widget_choose_list)
        DeskMessage.Update -> null to context.getString(R.string.desk_widget_ai_update)
    }
    val short = context.getString(if (message == DeskMessage.Update) R.string.desk_widget_ai_update_short else R.string.desk_widget_choose)
    // Where the message and the button do not stand whole one over the other, there is room for the button.
    val line = frame.height == DeskWidgetHeight.Line ||
        (frame.height == DeskWidgetHeight.Low && title != null && button != null &&
            (frame.fitSp(title, frame.widthDp - 22f, 13f) == null || frame.fitSp(button, frame.widthDp - 44f, 13.5f) == null))
    Field(colors, action, horizontal = 10.dp, top = if (line) 2.dp else 6.dp, centered = true) {
        // One line has room for one thing: what to do about it.
        if (title != null && !(line && button != null)) {
            Label(
                text = title,
                sp = if (frame.height <= DeskWidgetHeight.Low) frame.phraseSp(title, frame.widthDp - 22f, 13f) else frame.wordsSp(title, frame.widthDp - 24f, 15f),
                color = if (button == null) colors.soft else AppTilePalette.Ink,
                modifier = GlanceModifier.fillMaxWidth(),
                weight = FontWeight.Bold,
                maxLines = if (frame.height <= DeskWidgetHeight.Low) 1 else 2,
                align = TextAlign.Center,
            )
        }
        if (button != null) {
            val gap = if (title == null || line) 0.dp else if (frame.height == DeskWidgetHeight.Low) 4.dp else 8.dp
            Box(modifier = GlanceModifier.fillMaxWidth().padding(top = gap), contentAlignment = Alignment.Center) { Pill(frame, colors, button, short) }
        }
    }
}

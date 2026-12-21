package com.antonchuraev.homesearchchecklist.widget.desk

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.drawscope.inset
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
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskDial
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskSun
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.deskNearestOpenMark
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.drawDeskDayArc
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.drawDeskDial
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
// Times are absolute. The system refreshes a widget every 30 minutes, so "in 25 min" and a hand that says
// "now" would lie; the sun on the day's arc may lag by those 30 minutes, 3% of its path, and that is all.
//
// Here: the kinds fed by every list's tasks except the week, and the messages. The week and the projects are
// in DeskWidgetWeekProjects.kt, one list's kinds in DeskWidgetLists.kt, Quick capture in DeskWidgetCapture.kt.

/** The message-only states. */
enum class DeskMessage { Loading, Removed, ChooseList }

@Composable
fun DeskWidgetContent(
    kind: DeskTileKind,
    target: DeskWidgetTarget?,
    data: DeskWidgetData?,
    nowMillis: Long = System.currentTimeMillis(),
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
                DeskTileKind.NextReminder -> NextReminderTile(tasks, nowMillis)
                DeskTileKind.WeekAhead -> WeekAheadTile(tasks, nowMillis)
                DeskTileKind.Projects -> ProjectsTile((data as? DeskWidgetData.Projects)?.projects.orEmpty())
                DeskTileKind.QuickCapture -> QuickCaptureTile()
                DeskTileKind.Checklist ->
                    if (list != null) ChecklistTile(list, nowMillis) else DeskMessageContent(DeskMessage.Loading, kind)
                DeskTileKind.Progress ->
                    if (list != null) ProgressTile(list, nowMillis) else DeskMessageContent(DeskMessage.Loading, kind)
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
    DeskTileKind.QuickCapture, DeskTileKind.Checklist, DeskTileKind.Progress -> AppTilePalette.Graphite
}

internal fun openApp(): Action = actionStartActivity<MainActivity>()

// ─── Today ───────────────────────────────────────────────────────────────────

@Composable
private fun TodayTile(tasks: List<DeskTask>, now: Long) {
    val context = LocalContext.current
    val frame = rememberFrame()
    val zone = TimeZone.currentSystemDefault()
    val colors = AppTilePalette.Blue
    // Every row the day has; how many of them stand here is the size's business (deskRowPlan).
    val model = deskTodayWidgetModel(tasks, now, zone, rowCapacity = Int.MAX_VALUE)
    val tomorrow = model.heroDay == DeskHeroDay.Tomorrow
    val overdueText = context.getString(R.string.desk_widget_overdue, model.overdueCount)
    // Everything open is overdue: the phrase itself says so.
    val onlyOverdue = model.overdueCount > 0 && model.pendingCount == model.overdueCount
    val phrase = when {
        tomorrow -> context.resources.getQuantityString(R.plurals.desk_widget_things, model.pendingCount, model.pendingCount)
        onlyOverdue -> overdueText
        model.pendingCount > 0 -> context.getString(R.string.desk_widget_phrase_left, model.pendingCount)
        model.empty == DeskTodayEmpty.AllClear -> context.getString(R.string.desk_widget_all_clear)
        else -> context.getString(R.string.desk_widget_free_day)
    }
    val day = context.getString(if (tomorrow) R.string.desk_widget_word_tomorrow else R.string.desk_widget_word_today).takeIf { !onlyOverdue }
    val chip = overdueText.takeIf { model.overdueCount > 0 && !onlyOverdue }
    val dayStart = if (tomorrow) nextDayStartMillis(now, zone) else dayStartMillis(now, zone)
    val restAt = when {
        tomorrow -> DeskSun.Rising
        model.pendingCount > 0 -> null
        model.empty == DeskTodayEmpty.AllClear -> DeskSun.Setting
        else -> DeskSun.Rising
    }
    val nearest = deskNearestOpenMark(model.dayMarks, now)?.atMillis
    val narrow = frame.width == DeskWidgetWidth.Narrow
    val large = !narrow && frame.fontScale <= 1.05f
    val rows = model.rows.mapIndexed { i, task ->
        val late = i < model.overdueRowCount
        val time = task.dueAtMillis?.let {
            if (late) overdueLabel(context, it, now, zone) else timeLabel(context, it)
        }
        val meta = if (narrow) time ?: task.listTitle else listOfNotNull(time, task.listTitle).joinToString(" · ")
        DeskWidgetRow(task.item.text, meta, toggleAction(context, task, DeskTileKind.Today), openChecklist(task.checklistId), large, late, meta.takeIf { late && narrow }?.let { frame.lateDateSp(it, large) })
    }
    val nextTime = model.next?.dueAtMillis?.takeIf { model.overdueRowCount == 0 }?.let { timeLabel(context, it) }
    val open = openDestination(context, DeskWidgetIntents.Destination.Today)
    val arc: @Composable (Float, Float, GlanceModifier) -> Unit = { w, h, modifier ->
        Drawn(w, h, listOf(model.dayMarks, dayStart, restAt, now), modifier) {
            // An overdue ring sits on the horizon and reaches under it.
            inset(0f, 0f, 0f, 5.dp.toPx()) { drawDeskDayArc(colors, model.dayMarks, dayStart, now, restAt, small = h < 56f) }
        }
    }

    when {
        frame.height == DeskWidgetHeight.Line ->
            OneLine(colors, open, frame, phrase, model.next?.item?.text ?: day, chip ?: nextTime)

        frame.height == DeskWidgetHeight.Low || (rows.isEmpty() && frame.height == DeskWidgetHeight.Short && !narrow) -> Field(colors, open, horizontal = 14.dp, top = 6.dp, centered = true) {
            val wide = frame.width == DeskWidgetWidth.Wide
            val textWidth = frame.widthDp - 28f - if (wide) 112f else 0f
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Phrase(frame, phrase, textWidth, 23f)
                    when {
                        chip != null -> AlertChip(chip, frame.phraseSp(chip, textWidth - 16f, 12f, minSp = 8f))
                        else -> {
                            val title = model.next?.item?.text ?: day.orEmpty()
                            val timed = nextTime?.takeIf { !narrow }?.let { "$it · $title" }?.takeIf { frame.fits(it, 13.5f, textWidth) }
                            Label(timed ?: title, 13.5f, colors.soft)
                        }
                    }
                }
                if (wide) arc(104f, 46f, GlanceModifier.padding(start = 8.dp).width(112.dp).height(46.dp))
            }
        }

        rows.isEmpty() -> Field(colors, open, horizontal = 14.dp, top = 12.dp, bottom = 14.dp) {
            // Nothing to tick: the phrase, the day and the arc in full.
            val inner = frame.widthDp - 28f
            Phrase(frame, phrase, inner, 28f)
            Label(day.orEmpty(), 13f, colors.soft)
            val room = (frame.heightDp - 32f - frame.line(28f) - frame.line(13f)).coerceIn(28f, 150f)
            // The horizon stands at the tile's foot however far the tile is stretched.
            Spacer(GlanceModifier.defaultWeight())
            arc(inner, room, GlanceModifier.fillMaxWidth().height(room.dp))
        }

        narrow && frame.height <= DeskWidgetHeight.Tall -> Field(colors, open, horizontal = 6.dp, top = 9.dp, bottom = 6.dp) {
            // Two columns: the nearest thing stands on the field, its ring the sun's colour as on the arc.
            val inner = frame.widthDp - 12f
            val tall = frame.height == DeskWidgetHeight.Tall
            // The title takes a second line where there is one: half a name is no name.
            val rowHeight = deskTwoLineRowDp(frame.fontScale) + if (tall) frame.line(ROW_TITLE_SP) * 0.75f else 0f
            val head = GlanceModifier.padding(horizontal = 7.dp)
            Phrase(frame, phrase, inner - 14f, if (tall) 26f else 22f, head)
            val chipDp = if (chip != null) frame.line(12f) + 2f else 0f
            val left = frame.heightDp - 15f - rowHeight - frame.line(24f) - chipDp
            val withArc = tall && !tomorrow && left >= 34f
            when {
                chip != null -> if (left >= -3f) Box(modifier = head) { AlertChip(chip, frame.phraseSp(chip, inner - 30f, 12f, minSp = 8f)) }
                day != null && !withArc && left >= frame.line(12.5f) -> Label(day, 12.5f, colors.soft, head)
            }
            if (withArc) {
                Box(modifier = GlanceModifier.fillMaxWidth().defaultWeight().padding(top = 2.dp, bottom = 5.dp), contentAlignment = Alignment.BottomCenter) {
                    arc(inner - 10f, (left - 7f).coerceIn(27f, 60f), GlanceModifier.fillMaxSize())
                }
            } else {
                Spacer(GlanceModifier.defaultWeight())
            }
            BoxRow(
                colors, rows.first(), rowHeight,
                sun = nearest != null && model.rows.first().dueAtMillis == nearest,
                titleLines = if (tall) 2 else 1,
            )
        }

        else -> Field(colors, open, horizontal = 8.dp, top = 8.dp) {
            val arcDp = if (chip != null) frame.line(12f) + 10f else 48f
            val headDp = if (narrow) frame.line(26f) + arcDp else 44f
            if (narrow) {
                val head = GlanceModifier.padding(horizontal = 6.dp)
                Phrase(frame, phrase, frame.widthDp - 28f, 26f, head)
                if (chip != null) {
                    Box(modifier = head.height(arcDp.dp)) { AlertChip(chip, frame.phraseSp(chip, frame.widthDp - 44f, 12f, minSp = 8f)) }
                } else {
                    arc(frame.widthDp - 24f, 42f, GlanceModifier.fillMaxWidth().height(48.dp).padding(bottom = 6.dp))
                }
            } else {
                TodayHeader(frame, colors, phrase, day, chip, arc)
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

/** "4 left today" and the day's arc in one line, 44dp tall. */
@Composable
private fun TodayHeader(
    frame: DeskWidgetFrame,
    colors: AppTileColors,
    phrase: String,
    day: String?,
    chip: String?,
    arc: @Composable (Float, Float, GlanceModifier) -> Unit,
) {
    val inner = frame.widthDp - 28f
    fun besidePhrase(room: Float, maxSp: Float) = room - boldTextWidth(phrase, frame.phraseSp(phrase, room, maxSp)) * frame.fontScale - 22f
    // The phrase gives up its large letters before "2 overdue" goes missing.
    val phraseMax = listOf(frame.sp(26f, 30f), 26f, 22f).let { sizes ->
        sizes.firstOrNull { chip == null || frame.fits(chip, 9.5f, besidePhrase(inner - 8f, it)) } ?: sizes.last()
    }
    // No room for both in letters one can read: what is overdue is said, as on Home, and the rows show the rest.
    if (chip != null && !frame.fits(chip, 9.5f, besidePhrase(inner - 8f, phraseMax))) {
        TodayHeader(frame, colors, chip, day = null, chip = null, arc)
        return
    }
    // The words must be read, not guessed from a red ring: the arc gives way to them, down to nothing.
    val arcWidth = listOf(112f, 72f, 0f).first { arcWidth ->
        val room = inner - arcWidth - 8f
        when {
            arcWidth == 112f && frame.width != DeskWidgetWidth.Wide -> false
            arcWidth == 0f -> true
            chip == null -> frame.phraseSp(phrase, room, phraseMax) >= 0.8f * frame.phraseSp(phrase, inner - 8f, phraseMax)
            else -> frame.fits(chip, 11.5f, besidePhrase(room, phraseMax))
        }
    }
    val textWidth = inner - arcWidth - 8f
    val sp = frame.phraseSp(phrase, textWidth, phraseMax)
    val rest = textWidth - boldTextWidth(phrase, sp) * frame.fontScale - 6f
    Row(modifier = GlanceModifier.fillMaxWidth().height(44.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(modifier = GlanceModifier.defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
            Label(phrase, sp, AppTilePalette.Ink, weight = FontWeight.Bold)
            // A word that does not fit whole is dropped, not cut.
            val chipSp = chip?.let { frame.phraseSp(it, rest - 16f, 11.5f, minSp = 7f) }
            when {
                chip != null && chipSp != null && frame.fits(chip, chipSp, rest - 15f) -> {
                    Spacer(GlanceModifier.width(6.dp))
                    AlertChip(chip, chipSp)
                }
                day != null && chip == null && frame.fits(day, frame.sp(12.5f, 15.5f), rest) -> Label(day, frame.sp(12.5f, 15.5f), colors.soft, GlanceModifier.padding(start = 5.dp, top = 5.dp))
            }
        }
        if (arcWidth > 0f) arc(arcWidth, 42f, GlanceModifier.width(arcWidth.dp).height(42.dp))
    }
}

// ─── Next reminder ───────────────────────────────────────────────────────────

@Composable
private fun NextReminderTile(tasks: List<DeskTask>, now: Long) {
    val context = LocalContext.current
    val frame = rememberFrame()
    val zone = TimeZone.currentSystemDefault()
    val colors = AppTilePalette.Peach
    val next = deskNextReminder(tasks, now, zone)
    // The hands stand at the reminder's own time: the launcher redraws every half hour, too rarely for a hand
    // that says "now" or a sector that says how long is left.
    val dial = next?.let {
        val at = Instant.fromEpochMilliseconds(it.dueAtMillis).toLocalDateTime(zone)
        DeskDial.At(at.hour, at.minute)
    } ?: DeskDial.Empty
    val clock: @Composable (Float) -> Unit = { size -> Drawn(size, size, dial, GlanceModifier.size(size.dp)) { drawDeskDial(colors, dial, now) } }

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
    val whenLine: @Composable (Float, Float) -> Unit = { sp, width ->
        if (next.missed) AlertChip(missed, frame.phraseSp(missed, width - 16f, sp - 1f)) else Label(day, frame.phraseSp(day, width, sp), colors.soft)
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
            if (next.missed && frame.fits(missed, 10f, room - 16f)) AlertChip(missed, 10f)
            if (dueToday) {
                Spacer(GlanceModifier.width(8.dp))
                DoneButton(colors, title, done, 34.dp)
            }
        }

        // Two columns: the name over the time, and beside the time the button, or the dial on another day.
        frame.height == DeskWidgetHeight.Low && narrow && frame.widthDp >= DESK_PAIR_MIN_DP -> Field(colors, open, horizontal = 13.dp, top = 2.dp, centered = true) {
            val beside = frame.widthDp - 26f - 54f
            val titleSp = listOf(13f, 12f).firstOrNull { frame.line(it) <= frame.heightDp - 52f } ?: 11f
            Label(title, titleSp, colors.soft, GlanceModifier.fillMaxWidth())
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = GlanceModifier.defaultWeight().padding(end = 6.dp)) {
                    val broken = breakable(time)
                    when {
                        // No room for the word: the time stands in its colour, as an overdue date does.
                        next.missed -> AlertChip(broken, frame.wrapSp(broken, beside - 16f, 13f, lines = 2), maxLines = 2, spoken = "$missed, $time")
                        dueToday -> Label(broken, frame.wrapSp(broken, beside, if (' ' in broken) 15f else 20f, lines = 2), AppTilePalette.Ink, weight = FontWeight.Bold, maxLines = 2)
                        else -> {
                            val date = if (dueDay == today + 1) day else shortDateLabel(context, next.dueAtMillis)
                            Phrase(frame, time, beside, 17f)
                            Label(date, frame.phraseSp(date, beside, 12f, minSp = 8f), colors.soft)
                        }
                    }
                }
                if (dueToday) DoneButton(colors, title, done, 48.dp) else clock(46f)
            }
        }

        frame.height == DeskWidgetHeight.Low -> Field(colors, open, horizontal = 14.dp, top = 3.dp, centered = true) {
            val inner = frame.widthDp - 28f - if (!narrow && dueToday) 56f else 0f
            // Beside the time: "Missed", or the day when it is not today. A time without its day would lie.
            fun besideSp(width: Float): Float? {
                val word = notToday ?: return null
                val room = width - frame.phraseWidth(time, 23f) - if (next.missed) 23f else 7f
                return frame.phraseSp(word, room, 12f, minSp = 8f).takeIf { frame.fits(word, it, room + 0.5f) }
            }
            // The name and the word are worth more than the dial.
            val withDial = !narrow && frame.fits(title, 13f, inner - 56f) && (notToday == null || (besideSp(inner - 56f) ?: 0f) >= 9.5f)
            val textWidth = inner - if (withDial) 56f else 0f
            val beside = besideSp(textWidth)
            // Two columns have no room beside the time: the word goes under it, in smaller lines.
            val under = notToday != null && beside == null && frame.line(11.5f) + frame.phraseLine(17f) + frame.line(9.5f) + 2f <= frame.heightDp - 6f
            val word: @Composable (String, Float) -> Unit = { text, sp -> if (next.missed) AlertChip(text, sp) else Label(text, sp, colors.soft) }
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Label(title, if (under) 11.5f else 13f, colors.soft)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Phrase(frame, time, textWidth, if (under) 17f else 23f)
                        if (notToday != null && beside != null) {
                            Spacer(GlanceModifier.width(6.dp))
                            word(notToday, beside)
                        }
                    }
                    if (notToday != null && under) word(notToday, frame.phraseSp(notToday, textWidth - 16f, 9.5f, minSp = 8f))
                }
                if (withDial) clock(48f)
                if (!narrow && dueToday) {
                    Spacer(GlanceModifier.width(8.dp))
                    DoneButton(colors, title, done, 48.dp)
                }
            }
        }

        frame.height == DeskWidgetHeight.Short && narrow && dueToday -> Field(colors, open, horizontal = 12.dp, top = 6.dp) {
            // The name, the time and the button; what stands beside the button has to fit there whole.
            val inner = frame.widthDp - 24f
            val (titleSp, timeSp) = listOf(13f to 22f, 12f to 19f).firstOrNull { (t, p) -> frame.line(t) + frame.phraseLine(p) <= frame.heightDp - 60f } ?: (11.5f to 17f)
            Label(title, titleSp, AppTilePalette.Ink)
            // "Missed" takes the line of the time, which then stands beside the button.
            if (next.missed) AlertChip(missed, frame.phraseSp(missed, inner - 16f, 12f, minSp = 8f)) else Phrase(frame, time, inner, timeSp)
            Spacer(GlanceModifier.defaultWeight())
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val beside = inner - 52f
                if (next.missed) {
                    val broken = breakable(time)
                    Label(broken, frame.wordsSp(broken, beside, 16f), AppTilePalette.Ink, GlanceModifier.width(beside.dp), FontWeight.Bold, maxLines = 2)
                } else if (frame.fits(day, 9f / frame.fontScale, beside)) {
                    Label(day, frame.phraseSp(day, beside, 12f, minSp = 9f), colors.soft)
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
            // Counted with every line's font padding, which the last line can lose without losing a letter.
            val used = 11f + frame.line(frame.phraseSp(time, frame.widthDp - 28f, 29f)) + frame.line(13f) + frame.line(14f) * 2 + 44f
            val tall = frame.height > DeskWidgetHeight.Tall
            if (used + frame.line(13f) <= frame.heightDp) Label(label, 13f, colors.soft)
            Phrase(frame, time, frame.widthDp - 28f, 29f)
            whenLine(13f, frame.widthDp - 28f)
            Label(title, 14f, AppTilePalette.Ink, GlanceModifier.padding(top = 3.dp), maxLines = if (tall) 4 else if (used <= frame.heightDp) 2 else 1)
            Spacer(GlanceModifier.defaultWeight())
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                clock(42f)
                Spacer(GlanceModifier.defaultWeight())
                if (dueToday) DoneButton(colors, title, done, 44.dp)
            }
        }

        else -> Field(colors, open, horizontal = 15.dp, top = 12.dp, bottom = 14.dp) {
            val tall = frame.height > DeskWidgetHeight.Tall
            val dialSize = if (tall) 72f else 56f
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
    when (frame.height) {
        DeskWidgetHeight.Line -> OneLine(colors, openApp(), frame, nothing, null, null)
        DeskWidgetHeight.Low, DeskWidgetHeight.Short -> Field(colors, openApp(), horizontal = 14.dp, top = 6.dp, centered = true) {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val textWidth = frame.widthDp - 28f - if (frame.width != DeskWidgetWidth.Narrow) 56f else 0f
                Column(modifier = GlanceModifier.defaultWeight().padding(end = if (frame.width != DeskWidgetWidth.Narrow) 8.dp else 0.dp)) {
                    Label(label, frame.phraseSp(label, textWidth, 13f), colors.soft)
                    Label(nothing, frame.wordsSp(nothing, textWidth - 2f, 14f), AppTilePalette.Ink, maxLines = if (frame.height == DeskWidgetHeight.Low) 2 else 3, weight = FontWeight.Bold)
                }
                if (frame.width != DeskWidgetWidth.Narrow) clock(48f)
            }
        }
        else -> Field(colors, openApp(), horizontal = 14.dp, top = 12.dp, bottom = 14.dp) {
            Label(label, frame.phraseSp(label, frame.widthDp - 28f, 14f), colors.soft)
            Label(nothing, frame.wordsSp(nothing, frame.widthDp - 30f, 17f), AppTilePalette.Ink, maxLines = 3, weight = FontWeight.Bold)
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

/** Loading opens the app; Removed / Choose a list open the list picker (ReconfigureAction). */
@Composable
fun DeskMessageContent(message: DeskMessage, kind: DeskTileKind) {
    val context = LocalContext.current
    val frame = rememberFrame()
    val colors = if (message == DeskMessage.Loading) colorsOf(kind) else AppTilePalette.Graphite
    val action = if (message == DeskMessage.Loading) openApp() else actionRunCallback<ReconfigureAction>()
    val (title, button) = when (message) {
        DeskMessage.Loading -> context.getString(R.string.widget_loading) to null
        DeskMessage.Removed -> context.getString(R.string.desk_widget_removed) to context.getString(R.string.desk_widget_choose_another)
        DeskMessage.ChooseList -> null to context.getString(R.string.desk_widget_choose_list)
    }
    val line = frame.height == DeskWidgetHeight.Line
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
            Box(modifier = GlanceModifier.fillMaxWidth().padding(top = gap), contentAlignment = Alignment.Center) { Pill(frame, colors, button) }
        }
    }
}

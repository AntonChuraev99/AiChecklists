package com.antonchuraev.homesearchchecklist.widget.desk

import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.components.OutlineButton
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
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
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.antonchuraev.aichecklists.R
import com.antonchuraev.homesearchchecklist.MainActivity
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHeroDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.widget.ToggleItemActivity
import com.antonchuraev.homesearchchecklist.widget.actions.OpenChecklistAction
import com.antonchuraev.homesearchchecklist.widget.actions.ReconfigureAction
import com.antonchuraev.homesearchchecklist.widget.data.ChecklistWidgetData
import com.antonchuraev.homesearchchecklist.widget.data.WidgetProjectSummary
import kotlinx.datetime.TimeZone
import java.util.Calendar
import java.util.Date

// Glance layouts of the desk launcher widgets (DESIGN_SPEC §3 anatomy, §5.4 launcher rules): quiet
// header (title + one status), body, rows 48dp, no hairlines, system radius, rings → bars. Lists are
// plain Columns capped by LocalSize — never a LazyColumn, whose click trampoline crashes on some OEMs
// (see ToggleItemActivity).
//
// Every tile is clickable as a whole (its main destination); rows, checkboxes and the Done pill sit on
// top with their own actions. Below DESK_COMPACT_BELOW_DP tall a tile is ONE line, never 48dp rows.

private val ROW_HEIGHT = DESK_ROW_HEIGHT_DP.dp
private val HEADER_HEIGHT = DESK_HEADER_HEIGHT_DP.dp
private val PAD_H = 16.dp
private val PAD_V = DESK_PAD_V_DP.dp
private val PAD_V_COMPACT = 4.dp

/** The message-only states. */
enum class DeskMessage { Loading, Removed, ChooseList }

@Composable
fun DeskWidgetContent(
    kind: DeskTileKind,
    target: DeskWidgetTarget?,
    data: DeskWidgetData?,
    trackColor: ColorProvider,
) {
    when {
        target is DeskWidgetTarget.Removed -> DeskMessageContent(DeskMessage.Removed)
        target == DeskWidgetTarget.NeedsChoice -> DeskMessageContent(DeskMessage.ChooseList)
        target == null || data == null -> DeskMessageContent(DeskMessage.Loading)
        data is DeskWidgetData.OneList && data.list.notFound -> DeskMessageContent(DeskMessage.Removed)
        else -> when (kind) {
            DeskTileKind.Today -> TodayTile((data as? DeskWidgetData.Tasks)?.tasks.orEmpty(), trackColor)
            DeskTileKind.NextReminder -> NextReminderTile((data as? DeskWidgetData.Tasks)?.tasks.orEmpty())
            DeskTileKind.WeekAhead -> WeekAheadTile((data as? DeskWidgetData.Tasks)?.tasks.orEmpty())
            DeskTileKind.Projects -> ProjectsTile((data as? DeskWidgetData.Projects)?.projects.orEmpty())
            DeskTileKind.QuickCapture -> QuickCaptureTile()
            DeskTileKind.Checklist -> (data as? DeskWidgetData.OneList)?.let { ChecklistTile(it.list) }
                ?: DeskMessageContent(DeskMessage.Loading)
            DeskTileKind.Progress -> (data as? DeskWidgetData.OneList)?.let { ProgressTile(it.list, trackColor) }
                ?: DeskMessageContent(DeskMessage.Loading)
        }
    }
}

@Composable
private fun isCompact(): Boolean = LocalSize.current.height < DESK_COMPACT_BELOW_DP.dp

@Composable
private fun TileFrame(onClick: Action, content: @Composable ColumnScope.() -> Unit) {
    val compact = isCompact()
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(16.dp)
            .background(GlanceTheme.colors.widgetBackground)
            .padding(horizontal = PAD_H, vertical = if (compact) PAD_V_COMPACT else PAD_V)
            .clickable(onClick),
        verticalAlignment = if (compact) Alignment.CenterVertically else Alignment.Top,
    ) { content() }
}

// ─── Kinds ───────────────────────────────────────────────────────────────────

@Composable
private fun TodayTile(tasks: List<DeskTask>, trackColor: ColorProvider) {
    val context = LocalContext.current
    val model = deskTodayWidgetModel(
        tasks = tasks,
        nowMillis = System.currentTimeMillis(),
        timeZone = TimeZone.currentSystemDefault(),
        rowCapacity = deskRowCapacity(LocalSize.current.height.value),
    )
    val tomorrow = model.heroDay == DeskHeroDay.Tomorrow
    val title = context.getString(if (tomorrow) R.string.desk_widget_tomorrow else R.string.desk_widget_title_today)
    val emptyText = model.empty?.let {
        context.getString(if (it == DeskTodayEmpty.AllClear) R.string.desk_widget_all_clear else R.string.desk_widget_free_day)
    }
    val leftText = context.getString(R.string.desk_widget_left, model.pendingCount)
    TileFrame(onClick = openDestination(context, DeskWidgetIntents.Destination.Today)) {
        if (isCompact()) {
            // One line: title · next item (or the empty state) · "N left". Never "All clear" while
            // anything is open — empty is set only when nothing is pending.
            CompactLine(
                title = title,
                middle = model.next?.item?.text ?: emptyText,
                end = if (model.pendingCount > 0) leftText else null,
            )
            return@TileFrame
        }
        Header(
            title = title,
            status = if (tomorrow) {
                context.getString(R.string.desk_widget_today_clear)
            } else {
                context.getString(R.string.desk_widget_done_of, model.done, model.total)
            },
        )
        if (LocalSize.current.width >= 250.dp && model.total > 0) {
            Bar(progress = model.done.toFloat() / model.total, trackColor = trackColor)
        }
        when {
            emptyText != null -> QuietLine(emptyText)
            model.rows.isEmpty() -> {
                // Taller than one line but too short for a 48dp row: name the next item and the count.
                model.next?.let { QuietLine(it.item.text, color = GlanceTheme.colors.onSurface) }
                QuietLine(leftText)
            }
            else -> {
                model.rows.forEach { task ->
                    TaskRow(task = task, surfaceKind = DeskTileKind.Today.name, meta = task.dueAtMillis?.let { timeLabel(context, it) })
                }
                if (model.showOverflowRow) {
                    val overflow = if (tomorrow) R.string.desk_widget_more_tomorrow else R.string.desk_widget_more_today
                    QuietLine(context.getString(overflow, model.overflowCount))
                }
            }
        }
    }
}

/**
 * DESIGN_SPEC §5.4: "10:30 AM" big → "↻ Monthly" → title → note → outlined "✓ Done" pill (due today
 * only), as far as the size allows. One line when compact: time · title (· Done when wide).
 */
@Composable
private fun NextReminderTile(tasks: List<DeskTask>) {
    val context = LocalContext.current
    val now = System.currentTimeMillis()
    val zone = TimeZone.currentSystemDefault()
    val next = deskNextReminder(tasks, now, zone)
    if (next == null) {
        TileFrame(onClick = actionStartActivity<MainActivity>()) {
            if (isCompact()) {
                CompactLine(context.getString(R.string.desk_widget_title_next_reminder), context.getString(R.string.desk_widget_nothing_coming), null)
            } else {
                Header(title = context.getString(R.string.desk_widget_title_next_reminder), status = null)
                QuietLine(context.getString(R.string.desk_widget_nothing_coming))
            }
        }
        return
    }
    val today = dayOf(now, zone)
    val dueDay = dayOf(next.dueAtMillis, zone)
    val dueToday = dueDay == today
    val time = timeLabel(context, next.dueAtMillis)
    val dayLabel = when {
        next.missed -> context.getString(R.string.desk_widget_missed)
        dueToday -> null
        dueDay == today + 1 -> context.getString(R.string.desk_widget_tomorrow)
        else -> DateFormat.getMediumDateFormat(context).format(Date(next.dueAtMillis))
    }
    val dayColor = if (next.missed) GlanceTheme.colors.error else GlanceTheme.colors.onSurfaceVariant
    val done = toggleAction(context, next.task, DeskTileKind.NextReminder.name)
    TileFrame(onClick = openChecklist(next.task.checklistId)) {
        if (isCompact()) {
            Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = time,
                    style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, color = if (next.missed) GlanceTheme.colors.error else GlanceTheme.colors.onSurface),
                )
                Spacer(GlanceModifier.width(8.dp))
                Text(
                    text = next.task.item.text,
                    maxLines = 1,
                    style = TextStyle(fontSize = 14.sp, color = GlanceTheme.colors.onSurface),
                    modifier = GlanceModifier.defaultWeight(),
                )
                if (dueToday && LocalSize.current.width >= 250.dp) {
                    Text(
                        text = context.getString(R.string.desk_widget_done),
                        style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = GlanceTheme.colors.primary),
                        modifier = GlanceModifier.padding(start = 8.dp).clickable(done),
                    )
                }
            }
            return@TileFrame
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth()) {
            Text(
                text = time,
                style = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Medium, color = GlanceTheme.colors.onSurface),
            )
            if (dayLabel != null) {
                Spacer(GlanceModifier.width(8.dp))
                Text(text = dayLabel, maxLines = 1, style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = dayColor))
            }
        }
        next.task.item.repeatRule?.let { rule ->
            Text(
                text = context.getString(repeatLabel(rule)),
                maxLines = 1,
                style = TextStyle(fontSize = 13.sp, color = GlanceTheme.colors.onSurfaceVariant),
            )
        }
        Text(
            text = next.task.item.text,
            maxLines = 2,
            style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium, color = GlanceTheme.colors.onSurface),
        )
        next.task.item.note?.takeIf { it.isNotBlank() }?.let { note ->
            Text(text = note, maxLines = 1, style = TextStyle(fontSize = 12.sp, color = GlanceTheme.colors.onSurfaceVariant))
        }
        if (dueToday) {
            Spacer(GlanceModifier.defaultWeight())
            OutlineButton(
                text = context.getString(R.string.desk_widget_done),
                contentColor = GlanceTheme.colors.primary,
                onClick = done,
                maxLines = 1,
            )
        }
    }
}

/** The whole tile opens Calendar (DESIGN_SPEC §3.5 — per-day targets need ≥ 48dp a day). */
@Composable
private fun WeekAheadTile(tasks: List<DeskTask>) {
    val context = LocalContext.current
    val counts = deskWeekCounts(tasks, System.currentTimeMillis(), TimeZone.currentSystemDefault())
    val compact = isCompact()
    TileFrame(onClick = openDestination(context, DeskWidgetIntents.Destination.Calendar)) {
        if (!compact) Header(title = context.getString(R.string.desk_widget_title_week_ahead), status = null)
        Row(
            modifier = GlanceModifier.fillMaxWidth().let { if (compact) it.fillMaxHeight() else it.defaultWeight() },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            counts.forEachIndexed { offset, count ->
                val day = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, offset) }
                Column(modifier = GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (!compact) {
                        Text(
                            text = DateFormat.format("EEEEE", day).toString(),
                            style = TextStyle(fontSize = 11.sp, color = GlanceTheme.colors.onSurfaceVariant, textAlign = TextAlign.Center),
                        )
                    }
                    val disc = if (compact) 22.dp else 28.dp
                    Box(
                        modifier = GlanceModifier
                            .size(disc)
                            .cornerRadius(disc / 2)
                            .background(if (offset == 0) GlanceTheme.colors.primary else GlanceTheme.colors.widgetBackground),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = day.get(Calendar.DAY_OF_MONTH).toString(),
                            style = TextStyle(
                                fontSize = if (compact) 12.sp else 13.sp,
                                color = if (offset == 0) GlanceTheme.colors.onPrimary else GlanceTheme.colors.onSurface,
                                textAlign = TextAlign.Center,
                            ),
                        )
                    }
                    Text(
                        text = "•".repeat(count.coerceAtMost(3)),
                        style = TextStyle(fontSize = if (compact) 8.sp else 11.sp, color = GlanceTheme.colors.primary, textAlign = TextAlign.Center),
                    )
                }
            }
        }
    }
}

@Composable
private fun ProjectsTile(projects: List<WidgetProjectSummary>) {
    val context = LocalContext.current
    val title = context.getString(R.string.desk_widget_title_projects)
    TileFrame(onClick = actionStartActivity<MainActivity>()) {
        if (isCompact()) {
            val top = projects.firstOrNull()
            CompactLine(
                title = title,
                middle = top?.name ?: context.getString(R.string.desk_widget_no_projects),
                end = top?.let { context.getString(R.string.desk_widget_open_count, it.openCount) },
            )
            return@TileFrame
        }
        Header(title = title, status = projects.size.takeIf { it > 0 }?.toString())
        if (projects.isEmpty()) {
            QuietLine(context.getString(R.string.desk_widget_no_projects))
            return@TileFrame
        }
        val capacity = deskRowCapacity(LocalSize.current.height.value)
        if (capacity == 0) {
            QuietLine(projects.first().name, color = GlanceTheme.colors.onSurface)
            return@TileFrame
        }
        projects.take(capacity).forEach { project ->
            Row(
                modifier = GlanceModifier.fillMaxWidth().height(ROW_HEIGHT).clickable(openChecklist(project.checklistId)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = project.name,
                    maxLines = 1,
                    style = TextStyle(fontSize = 14.sp, color = GlanceTheme.colors.onSurface),
                    modifier = GlanceModifier.defaultWeight(),
                )
                Text(
                    text = context.getString(R.string.desk_widget_open_count, project.openCount),
                    style = TextStyle(fontSize = 12.sp, color = GlanceTheme.colors.onSurfaceVariant),
                )
            }
        }
    }
}

/** Quick capture shows as an "Open in Gisti" tile for now (DESIGN_SPEC §5.4 projection note). */
@Composable
private fun QuickCaptureTile() {
    val context = LocalContext.current
    TileFrame(onClick = actionStartActivity<MainActivity>()) {
        if (isCompact()) {
            CompactLine(
                title = context.getString(R.string.desk_widget_new_checklist_from),
                middle = null,
                end = context.getString(R.string.desk_widget_open_in_gisti),
                endColor = GlanceTheme.colors.primary,
            )
            return@TileFrame
        }
        Header(title = context.getString(R.string.desk_widget_new_checklist_from), status = null)
        Box(
            modifier = GlanceModifier
                .fillMaxWidth()
                .defaultWeight()
                .cornerRadius(12.dp)
                .background(GlanceTheme.colors.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = context.getString(R.string.desk_widget_open_in_gisti),
                style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = GlanceTheme.colors.onSecondaryContainer),
            )
        }
    }
}

@Composable
private fun ChecklistTile(list: ChecklistWidgetData) {
    val context = LocalContext.current
    val pending = list.items.filterNot { it.checked }
    val doneText = if (list.items.isEmpty()) {
        context.getString(R.string.widget_no_items)
    } else {
        context.getString(R.string.desk_widget_all_done, list.items.size)
    }
    TileFrame(onClick = openChecklist(list.checklistId)) {
        val capacity = deskRowCapacity(LocalSize.current.height.value)
        if (isCompact()) {
            CompactLine(title = list.name, middle = pending.firstOrNull()?.text ?: doneText, end = list.progressText)
            return@TileFrame
        }
        Header(title = list.name, status = list.progressText)
        when {
            pending.isEmpty() -> QuietLine(doneText)
            capacity == 0 -> QuietLine(pending.first().text, color = GlanceTheme.colors.onSurface)
            else -> pending.take(capacity).forEach { item ->
                TaskRow(
                    task = DeskTask(item = item, checklistId = list.checklistId, listTitle = list.name),
                    surfaceKind = DeskTileKind.Checklist.name,
                    meta = null,
                    fillId = list.fillId,
                )
            }
        }
    }
}

@Composable
private fun ProgressTile(list: ChecklistWidgetData, trackColor: ColorProvider) {
    val progress = if (list.totalCount == 0) 0f else list.checkedCount.toFloat() / list.totalCount
    TileFrame(onClick = openChecklist(list.checklistId)) {
        if (isCompact()) {
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = list.name,
                    maxLines = 1,
                    style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = GlanceTheme.colors.onSurfaceVariant),
                    modifier = GlanceModifier.defaultWeight(),
                )
                Text(text = list.progressText, style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = GlanceTheme.colors.onSurface))
            }
            Spacer(GlanceModifier.height(4.dp))
            Bar(progress = progress, trackColor = trackColor)
            return@TileFrame
        }
        Header(title = list.name, status = list.progressText)
        list.fillName?.let { QuietLine(it) }
        Spacer(GlanceModifier.defaultWeight())
        Bar(progress = progress, trackColor = trackColor)
    }
}

// ─── Messages ────────────────────────────────────────────────────────────────

/** Loading opens the app; Removed / Choose a list open the list picker (ReconfigureAction). */
@Composable
fun DeskMessageContent(message: DeskMessage) {
    val context = LocalContext.current
    val action = if (message == DeskMessage.Loading) actionStartActivity<MainActivity>() else actionRunCallback<ReconfigureAction>()
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .cornerRadius(16.dp)
            .background(GlanceTheme.colors.widgetBackground)
            .padding(horizontal = PAD_H, vertical = PAD_V_COMPACT)
            .clickable(action),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val (title, cta) = when (message) {
            DeskMessage.Loading -> context.getString(R.string.widget_loading) to null
            DeskMessage.Removed ->
                context.getString(R.string.desk_widget_removed) to context.getString(R.string.desk_widget_choose_another)
            DeskMessage.ChooseList -> context.getString(R.string.desk_widget_choose_list) to null
        }
        Text(
            text = title,
            maxLines = 2,
            style = TextStyle(fontSize = 14.sp, color = GlanceTheme.colors.onSurface, textAlign = TextAlign.Center),
        )
        if (cta != null) {
            Text(
                text = cta,
                maxLines = 1,
                style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = GlanceTheme.colors.primary),
            )
        }
    }
}

// ─── Pieces ──────────────────────────────────────────────────────────────────

@Composable
private fun Header(title: String, status: String?, statusColor: ColorProvider? = null) {
    Row(modifier = GlanceModifier.fillMaxWidth().height(HEADER_HEIGHT), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = title,
            maxLines = 1,
            style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = GlanceTheme.colors.onSurfaceVariant),
            modifier = GlanceModifier.defaultWeight(),
        )
        if (status != null) {
            Text(
                text = status,
                maxLines = 1,
                style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = statusColor ?: GlanceTheme.colors.onSurface),
            )
        }
    }
}

/** A one-line tile: quiet title · body text · status. */
@Composable
private fun CompactLine(title: String, middle: String?, end: String?, endColor: ColorProvider? = null) {
    Row(modifier = GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = title,
            maxLines = 1,
            style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = GlanceTheme.colors.onSurfaceVariant),
        )
        Spacer(GlanceModifier.width(8.dp))
        Text(
            text = middle.orEmpty(),
            maxLines = 1,
            style = TextStyle(fontSize = 14.sp, color = GlanceTheme.colors.onSurface),
            modifier = GlanceModifier.defaultWeight(),
        )
        if (end != null) {
            Spacer(GlanceModifier.width(8.dp))
            Text(
                text = end,
                maxLines = 1,
                style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = endColor ?: GlanceTheme.colors.onSurface),
            )
        }
    }
}

@Composable
private fun TaskRow(task: DeskTask, surfaceKind: String, meta: String?, fillId: Long? = null) {
    val context = LocalContext.current
    Row(
        modifier = GlanceModifier.fillMaxWidth().height(ROW_HEIGHT).clickable(openChecklist(task.checklistId)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Left: the checkbox is the only tick target; the rest of the row opens the list.
        Box(
            modifier = GlanceModifier
                .fillMaxHeight()
                .width(40.dp)
                .clickable(toggleAction(context, task, surfaceKind, fillId)),
            contentAlignment = Alignment.CenterStart,
        ) {
            Image(
                provider = ImageProvider(if (task.item.checked) R.drawable.ic_checkbox_checked else R.drawable.ic_checkbox_unchecked),
                contentDescription = context.getString(if (task.item.checked) R.string.widget_checked else R.string.widget_unchecked),
                modifier = GlanceModifier.size(24.dp),
                colorFilter = ColorFilter.tint(if (task.item.checked) GlanceTheme.colors.primary else GlanceTheme.colors.outline),
            )
        }
        Text(
            text = task.item.text,
            maxLines = 1,
            style = TextStyle(fontSize = 14.sp, color = GlanceTheme.colors.onSurface),
            modifier = GlanceModifier.defaultWeight(),
        )
        if (meta != null) {
            Text(text = meta, style = TextStyle(fontSize = 12.sp, color = GlanceTheme.colors.onSurfaceVariant))
        }
    }
}

@Composable
private fun QuietLine(text: String, color: ColorProvider? = null) {
    Text(
        text = text,
        maxLines = 2,
        style = TextStyle(fontSize = 13.sp, color = color ?: GlanceTheme.colors.onSurfaceVariant),
        modifier = GlanceModifier.fillMaxWidth().padding(vertical = 4.dp),
    )
}

@Composable
private fun Bar(progress: Float, trackColor: ColorProvider) {
    LinearProgressIndicator(
        progress = progress.coerceIn(0f, 1f),
        modifier = GlanceModifier.fillMaxWidth().height(4.dp),
        color = GlanceTheme.colors.primary,
        backgroundColor = trackColor,
    )
}

// ─── Actions & formatting ────────────────────────────────────────────────────

private fun openChecklist(checklistId: Long): Action =
    actionRunCallback<OpenChecklistAction>(actionParametersOf(OpenChecklistAction.CHECKLIST_ID_KEY to checklistId))

private fun openDestination(context: Context, destination: DeskWidgetIntents.Destination): Action =
    actionStartActivity(DeskWidgetIntents.open(context, destination))

/**
 * A tick through [ToggleItemActivity] (the launcher's only safe tick path), addressed by the item's id
 * only — a stale row must hit nothing rather than the item that now sits at its index.
 * [fillId] `null` = the list's default fill.
 */
private fun toggleAction(context: Context, task: DeskTask, surfaceKind: String, fillId: Long? = null): Action =
    actionStartActivity(
        Intent(context, ToggleItemActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
            putExtra(ToggleItemActivity.EXTRA_CHECKLIST_ID, task.checklistId)
            putExtra(ToggleItemActivity.EXTRA_FILL_ID, fillId ?: -1L)
            putExtra(ToggleItemActivity.EXTRA_ITEM_ID, task.item.id)
            putExtra(ToggleItemActivity.EXTRA_SURFACE_KIND, surfaceKind)
        },
    )

private fun timeLabel(context: Context, millis: Long): String = DateFormat.getTimeFormat(context).format(Date(millis))

/** "↻ Daily" … — the rule's cadence (an interval > 1 or a weekday set shows as its base cadence). */
private fun repeatLabel(rule: ReminderRepeatRule): Int = when (rule.type) {
    RepeatType.DAILY -> R.string.desk_widget_repeat_daily
    RepeatType.WEEKLY -> R.string.desk_widget_repeat_weekly
    RepeatType.MONTHLY -> R.string.desk_widget_repeat_monthly
    RepeatType.YEARLY -> R.string.desk_widget_repeat_yearly
}

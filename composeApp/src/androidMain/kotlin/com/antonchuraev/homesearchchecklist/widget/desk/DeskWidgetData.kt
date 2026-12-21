package com.antonchuraev.homesearchchecklist.widget.desk

import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDayMark
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHeroDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTodaySummary
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.deskDayBuckets
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.deskTodaySummary
import com.antonchuraev.homesearchchecklist.widget.data.ChecklistWidgetData
import com.antonchuraev.homesearchchecklist.widget.data.WidgetProjectSummary
import com.antonchuraev.homesearchchecklist.widget.data.WidgetRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** What a desk launcher widget draws, already loaded. One shape per data source, not per kind. */
sealed interface DeskWidgetData {
    /** Every list's tasks — Today, Next reminder, Week ahead. */
    data class Tasks(val tasks: List<DeskTask>) : DeskWidgetData

    /** The Projects widget. */
    data class Projects(val projects: List<WidgetProjectSummary>) : DeskWidgetData

    /** One list — Checklist, Progress. [list] `notFound` = the list was deleted after the widget resolved. */
    data class OneList(val list: ChecklistWidgetData) : DeskWidgetData

    /** Quick capture and the message states: nothing to load. */
    data object Static : DeskWidgetData
}

/** The data stream for [target]; `null` target (not resolved yet) emits nothing useful. */
fun WidgetRepository.observeDeskWidgetData(kind: DeskTileKind, target: DeskWidgetTarget?): Flow<DeskWidgetData?> =
    when (target) {
        null -> flowOf(null)
        DeskWidgetTarget.NeedsChoice, is DeskWidgetTarget.Removed -> flowOf(DeskWidgetData.Static)
        is DeskWidgetTarget.List -> observeChecklistWithFill(target.checklistId, target.fillId).map { DeskWidgetData.OneList(it) }
        DeskWidgetTarget.Global -> when (kind) {
            DeskTileKind.Today, DeskTileKind.NextReminder, DeskTileKind.WeekAhead ->
                observeDeskTasks().map { DeskWidgetData.Tasks(it) }
            DeskTileKind.Projects -> observeProjectSummaries().map { DeskWidgetData.Projects(it) }
            DeskTileKind.QuickCapture, DeskTileKind.Checklist, DeskTileKind.Progress -> flowOf(DeskWidgetData.Static)
        }
    }

/** What the Today launcher widget draws when nothing is pending on its day. */
enum class DeskTodayEmpty {
    /** Something was due today and all of it is done. */
    AllClear,

    /** Nothing was due today. */
    FreeDay,
}

/**
 * The Today launcher widget, decided in one place (DESIGN_SPEC §3.1 + §1.4 evening rule) from the desk's
 * own [deskDayBuckets] / [deskTodaySummary], so the launcher and the desk agree on what "today" and
 * "evening" mean.
 *
 * @property heroDay Today, or Tomorrow once the evening rule fired — then the title is "Tomorrow", the
 *   status "Today is clear" and the overflow "%d more tomorrow".
 * @property done / [total] TODAY's counts, also while the hero shows tomorrow.
 * @property pendingCount every pending item of [heroDay], shown or not.
 * @property next the first pending item of [heroDay] — what a widget too short for a 48dp row names.
 * @property rows the 48dp rows that fit; empty when the widget is one line tall.
 * @property overflowCount pending items not in [rows].
 * @property showOverflowRow whether a "%d more …" row fits under [rows].
 * @property empty non-null only when [pendingCount] is 0 — "All clear" is never shown while items are open.
 * @property overdueCount undone items of earlier days ([DeskTodaySummary.overdueCount]). They are named, not
 *   listed: [rows] are the hero day's own items. Above 0 the widget never says "All clear" or "Free day".
 * @property dayMarks the day arc's dots, the Home tile's own ([DeskTodaySummary.dayMarks]).
 */
data class DeskTodayWidgetModel(
    val heroDay: DeskHeroDay,
    val done: Int,
    val total: Int,
    val pendingCount: Int,
    val next: DeskTask?,
    val rows: List<DeskTask>,
    val overflowCount: Int,
    val showOverflowRow: Boolean,
    val empty: DeskTodayEmpty?,
    val overdueCount: Int = 0,
    val dayMarks: List<DeskDayMark> = emptyList(),
)

/**
 * @param rowCapacity how many 48dp rows fit under the header; 0 = a one-line widget (the 40dp-tall
 *   buckets). When not every pending item fits, one row is given up for the overflow line, unless that
 *   would leave no row at all.
 */
fun deskTodayWidgetModel(
    tasks: List<DeskTask>,
    nowMillis: Long,
    timeZone: TimeZone,
    rowCapacity: Int,
): DeskTodayWidgetModel {
    val buckets = deskDayBuckets(tasks, nowMillis, timeZone)
    val all = deskTodaySummary(buckets.today, buckets.tomorrow, nowMillis, timeZone, visibleRows = Int.MAX_VALUE)
    // The arc and the overdue count come from the full summary, as on Home. It never turns to Tomorrow
    // while something is overdue; the rows above still may, and then the arc is tomorrow's too.
    val whole = deskTodaySummary(
        buckets.today, buckets.tomorrow, nowMillis, timeZone,
        visibleRows = 0, overdue = buckets.overdue, completedToday = buckets.completedToday,
    )
    val pending = all.rows
    val capacity = rowCapacity.coerceAtLeast(0)
    val shown = when {
        pending.size <= capacity -> pending
        capacity >= 2 -> pending.take(capacity - 1)
        else -> pending.take(capacity)
    }
    val overflow = pending.size - shown.size
    return DeskTodayWidgetModel(
        heroDay = all.heroDay,
        done = all.done,
        total = all.total,
        pendingCount = pending.size,
        next = pending.firstOrNull(),
        rows = shown,
        overflowCount = overflow,
        showOverflowRow = overflow > 0 && capacity >= 2,
        empty = when {
            pending.isNotEmpty() -> null
            all.total > 0 -> DeskTodayEmpty.AllClear
            else -> DeskTodayEmpty.FreeDay
        },
        overdueCount = whole.overdueCount,
        dayMarks = if (all.heroDay == whole.heroDay) whole.dayMarks else all.dayMarks,
    )
}

/** The reminder the Next reminder widget shows, and whether it is already missed. */
data class DeskNextReminder(val task: DeskTask, val dueAtMillis: Long, val missed: Boolean)

/**
 * The launcher's Next reminder: the earliest pending task due from now on; failing that, the latest
 * pending task that was due earlier TODAY ("Missed", in `error`). Older misses are the Inbox's
 * Overdue, not a "next" anything. Ties keep input order.
 *
 * Unlike the desk tile there is no Today de-dup here (FEATURE_SPEC §4.2): on the launcher the two are
 * separate widgets the user placed side by side on purpose.
 */
fun deskNextReminder(tasks: List<DeskTask>, nowMillis: Long, timeZone: TimeZone): DeskNextReminder? {
    val dated = tasks.filterNot { it.item.checked }.mapNotNull { task -> task.dueAtMillis?.let { task to it } }
    dated.filter { it.second >= nowMillis }.minByOrNull { it.second }?.let { (task, due) ->
        return DeskNextReminder(task, due, missed = false)
    }
    val today = dayOf(nowMillis, timeZone)
    return dated.filter { it.second < nowMillis && dayOf(it.second, timeZone) == today }
        .maxByOrNull { it.second }
        ?.let { (task, due) -> DeskNextReminder(task, due, missed = true) }
}

/** 48dp list rows that fit under a 36dp header and 12dp vertical padding at [heightDp]; 0 = one-line widget. */
fun deskRowCapacity(heightDp: Float): Int =
    ((heightDp - DESK_HEADER_HEIGHT_DP - 2 * DESK_PAD_V_DP) / DESK_ROW_HEIGHT_DP).toInt().coerceIn(0, DESK_MAX_ROWS)

const val DESK_ROW_HEIGHT_DP = 48f
const val DESK_HEADER_HEIGHT_DP = 36f
const val DESK_PAD_V_DP = 12f
const val DESK_MAX_ROWS = 6

internal fun dayOf(millis: Long, timeZone: TimeZone): Long =
    Instant.fromEpochMilliseconds(millis).toLocalDateTime(timeZone).date.toEpochDays()

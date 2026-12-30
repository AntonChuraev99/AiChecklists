package com.antonchuraev.homesearchchecklist.widget.desk

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.CompletedFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDayMark
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHeroDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskListData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskReminder
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileBinding
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTodaySummary
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiRecipe
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.deskDayBuckets
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.deskTodaySummary
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.nextReminderCandidates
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

    /**
     * An AI widget: what its [recipe] is counted over when it is drawn.
     *
     * @property lists every list; a countdown may name a task of any of them.
     * @property boundFills the named fill of [binding], by its id.
     * @property completed the ticks since the start of the recipe's period, in every fill.
     */
    data class Ai(
        val recipe: DeskAiRecipe,
        val binding: DeskTileBinding,
        val lists: List<DeskListData>,
        val boundFills: Map<Long, ChecklistFill> = emptyMap(),
        val completed: List<CompletedFillItem> = emptyList(),
    ) : DeskWidgetData

    /** Quick capture and the message states: nothing to load. */
    data object Static : DeskWidgetData
}

/** The data stream for [target]; `null` target (not resolved yet) emits nothing useful. */
fun WidgetRepository.observeDeskWidgetData(kind: DeskTileKind, target: DeskWidgetTarget?): Flow<DeskWidgetData?> =
    when (target) {
        null -> flowOf(null)
        DeskWidgetTarget.NeedsChoice, is DeskWidgetTarget.Removed -> flowOf(DeskWidgetData.Static)
        is DeskWidgetTarget.List -> observeChecklistWithFill(target.checklistId, target.fillId).map { DeskWidgetData.OneList(it) }
        is DeskWidgetTarget.Ai -> observeAiData(target.recipe, target.binding)
        DeskWidgetTarget.Global -> when (kind) {
            DeskTileKind.Today, DeskTileKind.NextReminder, DeskTileKind.WeekAhead ->
                observeDeskTasks().map { DeskWidgetData.Tasks(it) }
            DeskTileKind.Projects -> observeProjectSummaries().map { DeskWidgetData.Projects(it) }
            DeskTileKind.QuickCapture, DeskTileKind.Checklist, DeskTileKind.Progress, DeskTileKind.AiWidget -> flowOf(DeskWidgetData.Static)
        }
    }

/** What the Today launcher widget says when nothing is pending on its day. */
enum class DeskTodayEmpty {
    /** Something was due today, or done today, and nothing is left. */
    AllClear,

    /** Nothing was due today, nothing was done. */
    FreeDay,
}

/**
 * The Today launcher widget, decided in one place (DESIGN_SPEC §3.1 + §1.4 evening rule) from the desk's
 * own [deskDayBuckets] / [deskTodaySummary], so the launcher and the desk agree on what "today" and
 * "evening" mean.
 *
 * @property heroDay Today, or Tomorrow once the evening rule fired — then the phrase is
 *   "2 things" with "tomorrow" beside it.
 * @property done / [total] TODAY's counts, also while the hero shows tomorrow.
 * @property pendingCount everything still open: overdue items and [heroDay]'s own, shown or not. The phrase
 *   "6 left"; when all of it is overdue the phrase is "2 overdue".
 * @property next the first of them — what a widget too short for a row names.
 * @property rows the first [pendingCount] items, as many as `rowCapacity` lets in. The widget asks for all of
 *   them and fits them to its size itself ([deskRowPlan]).
 * @property overflowCount pending items not in [rows].
 * @property showOverflowRow whether an "N more" row fits under [rows].
 * @property empty non-null only when [pendingCount] is 0 — "All clear" is never shown while items are open.
 * @property overdueCount undone items of earlier days ([DeskTodaySummary.overdueCount]). They lead [rows],
 *   oldest first, as on Home, and while there are any the hero day is Today.
 * @property overdueRowCount how many of the leading [rows] are overdue.
 * @property dayMarks the day arc's dots, the Home tile's own ([DeskTodaySummary.dayMarks]).
 * @property tomorrowMarks tomorrow's open things whichever day is shown: the night's stars.
 * @property doneToday what was ticked today, whenever it was due: the arc's done dots, "5 done today".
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
    val overdueRowCount: Int = 0,
    val dayMarks: List<DeskDayMark> = emptyList(),
    val tomorrowMarks: List<DeskDayMark> = emptyList(),
    val doneToday: Int = 0,
    val undatedCount: Int = 0,
) {
    /** The word beside the number: today's / tomorrow's tasks, tasks without a date, or a mix (no word). */
    val word: DeskTodayWord?
        get() = when {
            heroDay == DeskHeroDay.Tomorrow -> DeskTodayWord.Tomorrow
            undatedCount == 0 -> DeskTodayWord.Today
            undatedCount == pendingCount -> DeskTodayWord.NoDate
            else -> null
        }

    /** Today is over early: something was ticked and nothing is left. The Home tile's own rule. */
    val closed: Boolean get() = empty != null && heroDay == DeskHeroDay.Today && doneToday > 0
}

/** What stands beside the Today number, when anything does. */
enum class DeskTodayWord { Today, Tomorrow, NoDate }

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
    // The widget's own done / total: the items due today, ticked or not.
    val due = deskTodaySummary(buckets.today, buckets.tomorrow, nowMillis, timeZone, visibleRows = 0)
    val whole = deskTodaySummary(
        buckets.today, buckets.tomorrow, nowMillis, timeZone,
        visibleRows = Int.MAX_VALUE, overdue = buckets.overdue, completedToday = buckets.completedToday,
        undated = buckets.undated,
    )
    val pending = whole.rows
    val capacity = rowCapacity.coerceAtLeast(0)
    val shown = when {
        pending.size <= capacity -> pending
        capacity >= 2 -> pending.take(capacity - 1)
        else -> pending.take(capacity)
    }
    val overflow = pending.size - shown.size
    return DeskTodayWidgetModel(
        heroDay = whole.heroDay,
        done = due.done,
        total = due.total,
        pendingCount = pending.size,
        next = pending.firstOrNull(),
        rows = shown,
        overflowCount = overflow,
        showOverflowRow = overflow > 0 && capacity >= 2,
        empty = when {
            pending.isNotEmpty() -> null
            due.total > 0 || whole.done > 0 -> DeskTodayEmpty.AllClear
            else -> DeskTodayEmpty.FreeDay
        },
        overdueCount = whole.overdueCount,
        overdueRowCount = minOf(whole.overdueRowCount, shown.size),
        dayMarks = whole.dayMarks,
        tomorrowMarks = whole.tomorrowMarks,
        doneToday = whole.done,
        undatedCount = whole.undatedCount,
    )
}

/**
 * The launcher's Next reminder, by the Home tile's own rule ([nextReminderCandidates]): one missed today leads.
 * Its task stands in the Today widget too (FEATURE_SPEC §4.2).
 */
fun deskNextReminder(tasks: List<DeskTask>, nowMillis: Long, timeZone: TimeZone): DeskReminder? =
    nextReminderCandidates(tasks.filterNot { it.item.checked }, nowMillis, timeZone).firstOrNull()

/** 48dp list rows that fit under a 36dp header and 12dp vertical padding at [heightDp]; 0 = one-line widget. */
fun deskRowCapacity(heightDp: Float): Int =
    ((heightDp - DESK_HEADER_HEIGHT_DP - 2 * DESK_PAD_V_DP) / DESK_ROW_HEIGHT_DP).toInt().coerceIn(0, DESK_MAX_ROWS)

const val DESK_ROW_HEIGHT_DP = 48f
const val DESK_HEADER_HEIGHT_DP = 36f
const val DESK_PAD_V_DP = 12f
const val DESK_MAX_ROWS = 6

internal fun dayOf(millis: Long, timeZone: TimeZone): Long =
    Instant.fromEpochMilliseconds(millis).toLocalDateTime(timeZone).date.toEpochDays()

package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import androidx.compose.runtime.Immutable
import com.antonchuraev.homesearchchecklist.core.common.api.DESK_EVENING_START_HOUR
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.dueAtMillis
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.epochDayOf
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * One task as the Home desk sees it: the domain item plus the list (and fill) it lives in — the row
 * shows the list name, and a tick or a tap must reach the right fill.
 *
 * @property fillId the fill the item lives in. The desk always sets it (a Today tick is a write to
 *   that fill); it is nullable only so the launcher widget's own builders, which never write through
 *   it, keep compiling.
 */
@Immutable
data class DeskTask(
    val item: ChecklistFillItem,
    val checklistId: Long,
    val listTitle: String,
    val fillId: Long? = null,
) {
    /** When the task is due — the Inbox's own rule, see [dueAtMillis]. `null` = untimed. */
    val dueAtMillis: Long? get() = item.dueAtMillis()
}

/** The desk header's state headline (DESIGN_SPEC §1.4). The UI picks the string; this picks the case. */
sealed interface DeskHeadline {
    /** "%d things left today" / "1 thing left today" — overdue + today's pending. [count] ≥ 1. */
    data class ItemsLeft(val count: Int) : DeskHeadline

    /** Something was done today and nothing is left: "All done today". */
    data object AllDone : DeskHeadline

    /** Evening with today clear: "1 thing tomorrow" / "%d things tomorrow". [count] ≥ 1. */
    data class Tomorrow(val count: Int) : DeskHeadline

    /** Nothing left, nothing done (and the evening rule did not fire): "Nothing planned". */
    data object NothingPlanned : DeskHeadline
}

/** Which day the Today hero tile is showing. */
enum class DeskHeroDay { Today, Tomorrow }

/**
 * Everything the desk header and the Today hero need, derived in one place (FEATURE_SPEC §4.1).
 *
 * @property done / [total] TODAY's "3 of 7 done" — also while the hero shows tomorrow.
 *   `total = done + today's pending`; undone overdue and undated items are in neither.
 * @property rows the hero's rows in display order: undone overdue first (oldest first), then the hero
 *   day's pending items by due time, then (Today hero) the tasks without a date — at most `visibleRows`.
 * @property undatedCount how many of [leftCount] have no date: what the word beside the number says.
 * @property overflowCount every row candidate not among [rows]: `rows.size + overflowCount == leftCount`,
 *   the task on the Next-reminder tile included (FEATURE_SPEC §4.2).
 * @property overdueCount every undone overdue item, shown or not ("N overdue" in the tile header).
 * @property overdueRowCount how many of the leading [rows] are overdue.
 * @property dayMarks the day arc: EVERY task of the hero day, sorted by [DeskDayMark.atMillis]
 *   (untimed last), at most [DESK_DAY_MARKS_CAP]. Today hero: Done (`completedAt` today) + Open (today's
 *   pending) + Overdue (undone, earlier
 *   day). Tomorrow hero: tomorrow's pending as Open only (no done, overdue is 0 there).
 * @property leftCount "4 left": overdue + today's + undated pending on a Today hero (= `ItemsLeft.count`);
 *   tomorrow's pending on a Tomorrow hero (= `Tomorrow.count`); 0 for AllDone / NothingPlanned.
 * @property recentlyDone the one item completed within the last hour, when a row is free for it.
 * @property tomorrowMarks EVERY open task of tomorrow, sorted like [dayMarks], whichever day the hero
 *   shows: the night sky's stars, and "N things tomorrow" while today is still open.
 */
@Immutable
data class DeskTodaySummary(
    val headline: DeskHeadline,
    val heroDay: DeskHeroDay,
    val done: Int,
    val total: Int,
    val rows: List<DeskTask>,
    val overflowCount: Int,
    val overdueCount: Int = 0,
    val overdueRowCount: Int = 0,
    val recentlyDone: DeskTask? = null,
    val dayMarks: List<DeskDayMark> = emptyList(),
    val leftCount: Int = headline.leftCount,
    val tomorrowMarks: List<DeskDayMark> = emptyList(),
    val undatedCount: Int = 0,
)

/** State of one [DeskDayMark] on the Today tile's day arc. */
enum class DeskMarkState { Open, Done, Overdue }

/**
 * One dot on the Today tile's day arc. [atMillis] = when it sits on the arc: the due instant for
 * Open / Overdue, the clamped `completedAt` for Done; `null` = an untimed Open item (no place on the arc).
 */
@Immutable
data class DeskDayMark(val atMillis: Long?, val state: DeskMarkState)

/** Most marks the arc carries; past it the earliest Done ones are dropped first (`leftCount` stays exact). */
const val DESK_DAY_MARKS_CAP: Int = 24

/**
 * The "N left" number of the Today tile, from the headline so the header and the tile share one source:
 * [DeskHeadline.ItemsLeft] / [DeskHeadline.Tomorrow] carry it; AllDone / NothingPlanned = 0.
 */
val DeskHeadline.leftCount: Int
    get() = when (this) {
        is DeskHeadline.ItemsLeft -> count
        is DeskHeadline.Tomorrow -> count
        DeskHeadline.AllDone, DeskHeadline.NothingPlanned -> 0
    }

/**
 * Tasks filed by [deskDayBuckets].
 *
 * @property today / [tomorrow] items due on that local day, checked or not (a legacy checked item
 *   may still carry its date; [deskTodaySummary] counts only the pending ones as rows).
 * @property overdue PENDING items due on an earlier local day (owner decision 3).
 * @property completedToday checked items whose `completedAt` (clamped to now) falls on today.
 */
@Immutable
data class DeskDayBuckets(
    val today: List<DeskTask>,
    val tomorrow: List<DeskTask>,
    val overdue: List<DeskTask> = emptyList(),
    val completedToday: List<DeskTask> = emptyList(),
    val undated: List<DeskTask> = emptyList(),
)

/** How long a completed item stays as the struck "recently done" row (owner decision 1). */
const val DESK_RECENTLY_DONE_MILLIS: Long = 60L * 60L * 1000L

/**
 * Files tasks by the SAME due rule the Inbox's "Today" group uses: the item's due instant
 * ([dueAtMillis] — next occurrence for a repeat, else the one-shot reminder) falls on that local day.
 *
 * Unlike the Inbox, an item due earlier TODAY that has already passed still counts as today: the
 * desk's question is "what is on today", and a 09:00 task not yet ticked at 11:00 is the most "today"
 * thing there is. A PENDING item due on an earlier day is overdue; a checked one is not (its tick is
 * counted by its `completedAt`, if it has one). Undated items are in no day bucket: the pending ones
 * are [DeskDayBuckets.undated], so a task written down without a date stays on the desk.
 */
fun deskDayBuckets(
    tasks: List<DeskTask>,
    nowMillis: Long,
    timeZone: TimeZone,
): DeskDayBuckets {
    val today = epochDayOf(nowMillis, timeZone)
    val byDay = tasks.groupBy { task -> task.dueAtMillis?.let { epochDayOf(it, timeZone) } }
    val overdue = tasks.filter { it.item.isDeskOverdue(today, timeZone) }
    return DeskDayBuckets(
        today = byDay[today].orEmpty(),
        tomorrow = byDay[today + 1].orEmpty(),
        overdue = overdue,
        completedToday = completedOnDay(tasks, nowMillis, timeZone),
        undated = byDay[null].orEmpty().filterNot { it.item.checked },
    )
}

/**
 * Checked items whose `completedAt` falls on today's local day. A `completedAt` later than now
 * (another device's clock ran ahead) is read as now; a checked item without one (legacy, AI-prefilled)
 * is "done long ago" and not here.
 */
fun completedOnDay(tasks: List<DeskTask>, nowMillis: Long, timeZone: TimeZone): List<DeskTask> {
    val today = epochDayOf(nowMillis, timeZone)
    return tasks.filter { task ->
        val at = task.item.completedAt
        task.item.checked && at != null && epochDayOf(minOf(at, nowMillis), timeZone) == today
    }
}

/**
 * The desk's headline, counts and Today-hero rows (FEATURE_SPEC §4.1, owner decisions 2, 3, 5).
 *
 * Headline, first match wins:
 * 1. undone overdue + today's pending + undated > 0 → [DeskHeadline.ItemsLeft], hero = Today;
 * 2. local hour ≥ [DESK_EVENING_START_HOUR] (20) and tomorrow has pending items →
 *    [DeskHeadline.Tomorrow], hero = Tomorrow. Overdue blocks this — it counts as "left today";
 * 3. something was done today → [DeskHeadline.AllDone];
 * 4. otherwise → [DeskHeadline.NothingPlanned].
 *
 * **20:00 is evening** (`hour >= 20`): at 20:00:00 the clock already reads 8 PM, so the boundary
 * needs no seconds; 19:59:59 is still day. The evening switch needs a NON-ZERO tomorrow — "0 things
 * tomorrow" is not a headline — so with nothing tomorrow it falls through to 3/4.
 *
 * @param today / [tomorrow] normally `deskDayBuckets(...).today` / `.tomorrow`; checked entries are
 *   never rows.
 * @param overdue undone overdue items (`deskDayBuckets(...).overdue`); they lead the rows, oldest first.
 * @param completedToday the items done today in ANY list and fill (`completedAt` today). `null` = the
 *   caller has no completed stream (the launcher widget): done is then the checked items of [today].
 * @param visibleRows rows the hero has room for, EXCLUDING the overflow row. Negative = 0.
 * @param undated pending tasks without a date (`deskDayBuckets(...).undated`); they follow today's.
 */
fun deskTodaySummary(
    today: List<DeskTask>,
    tomorrow: List<DeskTask>,
    nowMillis: Long,
    timeZone: TimeZone,
    visibleRows: Int,
    overdue: List<DeskTask> = emptyList(),
    completedToday: List<DeskTask>? = null,
    undated: List<DeskTask> = emptyList(),
): DeskTodaySummary {
    val pendingUndated = undated.filterNot { it.item.checked }
    val pendingToday = today.filterNot { it.item.checked }
    val pendingTomorrow = tomorrow.filterNot { it.item.checked }
    val pendingOverdue = overdue.filterNot { it.item.checked }
    val done = completedToday?.size ?: (today.size - pendingToday.size)
    val evening = Instant.fromEpochMilliseconds(nowMillis)
        .toLocalDateTime(timeZone).hour >= DESK_EVENING_START_HOUR
    val leftToday = pendingOverdue.size + pendingToday.size + pendingUndated.size

    val (headline, heroDay) = when {
        leftToday > 0 -> DeskHeadline.ItemsLeft(leftToday) to DeskHeroDay.Today
        evening && pendingTomorrow.isNotEmpty() ->
            DeskHeadline.Tomorrow(pendingTomorrow.size) to DeskHeroDay.Tomorrow
        done > 0 -> DeskHeadline.AllDone to DeskHeroDay.Today
        else -> DeskHeadline.NothingPlanned to DeskHeroDay.Today
    }

    // sortedWith is stable, so equal keys (and all untimed items) keep the caller's order.
    val byDue = compareBy<DeskTask, Long?>(nullsLast()) { it.dueAtMillis }
    val overdueSorted = if (heroDay == DeskHeroDay.Today) pendingOverdue.sortedWith(byDue) else emptyList()
    val dayPending = (if (heroDay == DeskHeroDay.Today) pendingToday else pendingTomorrow).sortedWith(byDue)
    val undatedShown = if (heroDay == DeskHeroDay.Today) pendingUndated else emptyList()
    val candidates = overdueSorted + dayPending + undatedShown
    val capacity = visibleRows.coerceAtLeast(0)
    val shown = candidates.take(capacity)
    val overdueKeys = overdueSorted.mapTo(HashSet()) { it.key }

    val recentlyDone = completedToday
        ?.filter { nowMillis - minOf(it.item.completedAt ?: 0L, nowMillis) < DESK_RECENTLY_DONE_MILLIS }
        ?.maxByOrNull { it.item.completedAt ?: 0L }
        ?.takeIf { shown.size < capacity }

    return DeskTodaySummary(
        headline = headline,
        heroDay = heroDay,
        done = done,
        total = done + pendingToday.size,
        rows = shown,
        overflowCount = candidates.size - shown.size,
        overdueCount = pendingOverdue.size,
        overdueRowCount = shown.count { it.key in overdueKeys },
        recentlyDone = recentlyDone,
        dayMarks = dayMarks(heroDay, pendingOverdue, pendingToday, pendingTomorrow, completedToday ?: today.filter { it.item.checked }, nowMillis),
        tomorrowMarks = pendingTomorrow.map { DeskDayMark(it.dueAtMillis, DeskMarkState.Open) }.sortedWith(compareBy(nullsLast()) { it.atMillis }),
        undatedCount = undatedShown.size,
    )
}

private fun dayMarks(
    heroDay: DeskHeroDay,
    overdue: List<DeskTask>,
    today: List<DeskTask>,
    tomorrow: List<DeskTask>,
    done: List<DeskTask>,
    nowMillis: Long,
): List<DeskDayMark> {
    val marks = if (heroDay == DeskHeroDay.Tomorrow) {
        tomorrow.map { DeskDayMark(it.dueAtMillis, DeskMarkState.Open) }
    } else {
        // Same clamp as completedOnDay: a stamp ahead of now reads as now. A checked item with no stamp
        // (the widget's dated-checked fallback) sits at its due instant.
        done.map { DeskDayMark(it.item.completedAt?.let { at -> minOf(at, nowMillis) } ?: it.dueAtMillis, DeskMarkState.Done) } +
            today.map { DeskDayMark(it.dueAtMillis, DeskMarkState.Open) } +
            overdue.map { DeskDayMark(it.dueAtMillis, DeskMarkState.Overdue) }
    }
    val byTime = compareBy<DeskDayMark, Long?>(nullsLast()) { it.atMillis }
    // Short of room, done marks go first, the earliest of them leading, then overdue ones: today keeps its rings.
    val (doneMarks, left) = marks.partition { it.state == DeskMarkState.Done }
    val keptLeft = left.sortedWith(compareBy<DeskDayMark> { it.state == DeskMarkState.Overdue }.then(byTime)).take(DESK_DAY_MARKS_CAP)
    val keptDone = doneMarks.sortedWith(compareBy(nullsFirst()) { it.atMillis }).takeLast(DESK_DAY_MARKS_CAP - keptLeft.size)
    return (keptDone + keptLeft).sortedWith(byTime)
}

/**
 * THE "overdue" rule of the desk: undone and due on an earlier local day than [todayEpochDay]. Today's
 * bucket, the Checklist tile's `overdueCount` and its row order all go through here.
 */
fun ChecklistFillItem.isDeskOverdue(todayEpochDay: Long, timeZone: TimeZone): Boolean {
    val due = dueAtMillis() ?: return false
    return !checked && epochDayOf(due, timeZone) < todayEpochDay
}

/** Most "done today" rows the Today data carries; the tile shows what fits (R5 ladder step 2). */
const val DESK_DONE_TODAY_CAP: Int = 6

/**
 * R5 ladder step 2 — the struck "done today" rows under the pending ones: [completedToday] (the same
 * stream [deskTodaySummary] counts `done` from), most recently completed first, at most
 * [DESK_DONE_TODAY_CAP]. A `completedAt` ahead of now reads as now (the [completedOnDay] rule).
 *
 * Superset of [DeskTodaySummary.recentlyDone]: when that is set it is this list's first item, so a
 * renderer that draws this list never needs the other (and never draws the same item twice).
 */
fun doneTodayRows(completedToday: List<DeskTask>, nowMillis: Long): List<DeskTask> =
    completedToday
        .sortedByDescending { minOf(it.item.completedAt ?: 0L, nowMillis) }
        .take(DESK_DONE_TODAY_CAP)

/**
 * R5 ladder step 3 — the one "Tomorrow" row under a TODAY hero: tomorrow's earliest pending item
 * (due order, the hero rows' sort), skipping [shownElsewhere] — the item the Next-reminder tile shows,
 * the row is a hint for free room, not the day's list. `null` on a Tomorrow hero: tomorrow's items ARE its rows.
 */
fun tomorrowNextTask(heroDay: DeskHeroDay, tomorrow: List<DeskTask>, shownElsewhere: DeskTaskKey?): DeskTask? {
    if (heroDay != DeskHeroDay.Today) return null
    return tomorrow
        .filterNot { it.item.checked }
        .sortedWith(compareBy(nullsLast()) { it.dueAtMillis })
        .firstOrNull { it.key != shownElsewhere }
}

/** Identity of a task across lists: item ids are unique inside one fill, not across the app. */
@Immutable
data class DeskTaskKey(val checklistId: Long, val itemId: String)

val DeskTask.key: DeskTaskKey get() = DeskTaskKey(checklistId, item.id)

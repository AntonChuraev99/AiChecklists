package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import androidx.compose.runtime.Immutable
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.dueAtMillis
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.epochDayOf
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * One task as the Home desk's Today tile sees it: the domain item plus the list it lives in (the row
 * shows the list name, and a tap must reach the right checklist).
 */
@Immutable
data class DeskTask(
    val item: ChecklistFillItem,
    val checklistId: Long,
    val listTitle: String,
) {
    /** When the task is due — the Inbox's own rule, see [dueAtMillis]. `null` = untimed. */
    val dueAtMillis: Long? get() = item.dueAtMillis()
}

/** The desk header's state headline (DESIGN_SPEC §1.4). The UI picks the string; this picks the case. */
sealed interface DeskHeadline {
    /** "%d things left today" / "1 thing left today". [count] ≥ 1. */
    data class ItemsLeft(val count: Int) : DeskHeadline

    /** Something was due today and all of it is done: "All done today". */
    data object AllDone : DeskHeadline

    /** Evening with today clear: "1 thing tomorrow" / "%d things tomorrow". [count] ≥ 1. */
    data class Tomorrow(val count: Int) : DeskHeadline

    /** Nothing was due today (and the evening rule did not fire): "Nothing planned". */
    data object NothingPlanned : DeskHeadline
}

/** Which day the Today hero tile is showing. */
enum class DeskHeroDay { Today, Tomorrow }

/**
 * Everything the desk header and the Today hero need, derived in one place.
 *
 * @property done / [total] today's "3 of 7 done" — always TODAY's numbers, also while the hero shows
 *   tomorrow ("7 of 7 done" under "Today is clear" is still true and still what the empty state says).
 * @property rows the pending rows the hero draws for [heroDay], in display order, at most the
 *   `visibleRows` the caller asked for. Done items are never rows — they live in the count.
 * @property overflowCount pending items of [heroDay] that did not fit: "%d more today". 0 = no
 *   overflow row.
 */
@Immutable
data class DeskTodaySummary(
    val headline: DeskHeadline,
    val heroDay: DeskHeroDay,
    val done: Int,
    val total: Int,
    val rows: List<DeskTask>,
    val overflowCount: Int,
)

/** Today's and tomorrow's tasks, filed by [deskDayBuckets]. */
@Immutable
data class DeskDayBuckets(
    val today: List<DeskTask>,
    val tomorrow: List<DeskTask>,
)

/** Local hour at which the evening rule starts (18:00 inclusive — see [deskTodaySummary]). */
const val DESK_EVENING_START_HOUR: Int = 18

/**
 * Files tasks under today / tomorrow by the SAME rule the Inbox's "Today" group uses: the item's due
 * instant ([dueAtMillis] — next occurrence for a repeat, else the one-shot reminder) falls on that
 * local calendar day.
 *
 * Unlike the Inbox, an item due earlier TODAY that has already passed still counts as today: the
 * Inbox moves it to "Overdue", but the desk's question is "what is on today", and a 09:00 task not
 * yet ticked at 11:00 is the most "today" thing there is. Items due on an earlier day are in neither
 * bucket. Undated items are in neither bucket.
 */
fun deskDayBuckets(
    tasks: List<DeskTask>,
    nowMillis: Long,
    timeZone: TimeZone,
): DeskDayBuckets {
    val today = epochDayOf(nowMillis, timeZone)
    val byDay = tasks.groupBy { task -> task.dueAtMillis?.let { epochDayOf(it, timeZone) } }
    return DeskDayBuckets(
        today = byDay[today].orEmpty(),
        tomorrow = byDay[today + 1].orEmpty(),
    )
}

/**
 * The desk's headline, counts and Today-hero rows (DESIGN_SPEC §1.4 headline rule, §3.1 Today tile).
 *
 * Headline, first match wins:
 * 1. any undone item due today → [DeskHeadline.ItemsLeft];
 * 2. evening (local time ≥ 18:00) and tomorrow has undone items → [DeskHeadline.Tomorrow], and the
 *    hero switches to [DeskHeroDay.Tomorrow];
 * 3. something was due today (all done) → [DeskHeadline.AllDone];
 * 4. otherwise → [DeskHeadline.NothingPlanned].
 *
 * **18:00 is evening.** "After 6 PM" read as a clock face: at 18:00:00 the clock already says 6 PM,
 * and `hour >= 18` is the only boundary that needs no seconds. 17:59:59 is still day.
 *
 * The evening switch needs a NON-ZERO tomorrow: "0 things tomorrow" is not a headline the spec has,
 * and a hero that flips to an empty Tomorrow would hide the "All clear / 7 of 7 done" state the user
 * just earned. With nothing tomorrow the rule falls through to 3/4 and the hero stays on Today.
 *
 * Row order: pending only; timed by due instant ascending, untimed last; ties keep input order.
 *
 * @param today today's tasks, normally `deskDayBuckets(...).today`. May also carry untimed items a
 *   caller files under today by another rule; they sort last.
 * @param tomorrow tomorrow's tasks, normally `deskDayBuckets(...).tomorrow`.
 * @param visibleRows how many item rows the hero has room for, EXCLUDING the overflow row. Depends on
 *   tile size and fontScale, so the UI passes it. Negative is treated as 0.
 */
fun deskTodaySummary(
    today: List<DeskTask>,
    tomorrow: List<DeskTask>,
    nowMillis: Long,
    timeZone: TimeZone,
    visibleRows: Int,
): DeskTodaySummary {
    val pendingToday = today.filterNot { it.item.checked }
    val doneToday = today.size - pendingToday.size
    val pendingTomorrow = tomorrow.filterNot { it.item.checked }
    val evening = Instant.fromEpochMilliseconds(nowMillis)
        .toLocalDateTime(timeZone).hour >= DESK_EVENING_START_HOUR

    val (headline, heroDay) = when {
        pendingToday.isNotEmpty() -> DeskHeadline.ItemsLeft(pendingToday.size) to DeskHeroDay.Today
        evening && pendingTomorrow.isNotEmpty() ->
            DeskHeadline.Tomorrow(pendingTomorrow.size) to DeskHeroDay.Tomorrow
        today.isNotEmpty() -> DeskHeadline.AllDone to DeskHeroDay.Today
        else -> DeskHeadline.NothingPlanned to DeskHeroDay.Today
    }

    val pending = if (heroDay == DeskHeroDay.Today) pendingToday else pendingTomorrow
    // sortedWith is stable, so equal keys (and all untimed items) keep the caller's order.
    val ordered = pending.sortedWith(compareBy(nullsLast()) { it.dueAtMillis })
    val shown = ordered.take(visibleRows.coerceAtLeast(0))

    return DeskTodaySummary(
        headline = headline,
        heroDay = heroDay,
        done = doneToday,
        total = today.size,
        rows = shown,
        overflowCount = ordered.size - shown.size,
    )
}

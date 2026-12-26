package com.antonchuraev.homesearchchecklist.feature.home.presentation.nexttask

import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.dueAtMillis
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.epochDayOf
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** How long a missed task stays the "next" one. After that it is an ordinary overdue row. */
internal val NextTaskGraceMillis: Long = 1.hours.inWholeMilliseconds

private val MinuteMillis: Long = 1.minutes.inWholeMilliseconds
private const val MINUTES_PER_HOUR = 60

/**
 * The nearest open task with a time today, counting from one hour ago; null = no card.
 *
 * One rule for the Inbox card and the "My day" card. Only today's LOCAL day counts: just after
 * midnight a task missed at 23:30 belongs to yesterday and is not brought back by the grace hour.
 *
 * @param dueAt the instant a candidate is due, or null when it cannot be the next task (done, undated,
 *   a list-level reminder, a repeat whose next occurrence is not known).
 */
internal fun <T> pickNextTask(
    candidates: List<T>,
    nowMillis: Long,
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
    dueAt: (T) -> Long?,
): T? {
    val today = epochDayOf(nowMillis, timeZone)
    return candidates
        .mapNotNull { candidate -> dueAt(candidate)?.let { candidate to it } }
        .filter { (_, at) -> at >= nowMillis - NextTaskGraceMillis && epochDayOf(at, timeZone) == today }
        // Stable: of two tasks due at the same minute the first in the list's own order wins.
        .minByOrNull { (_, at) -> at }
        ?.first
}

/** A page's tasks split into the card and everything the sections still draw. */
internal data class NextTaskSplit(val next: InboxTask?, val rest: List<InboxTask>)

/** Takes the next task OUT of [tasks], so it is drawn once: on the card, not in a section as well. */
internal fun splitNextTask(
    tasks: List<InboxTask>,
    nowMillis: Long,
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
): NextTaskSplit {
    val next = pickNextTask(tasks, nowMillis, timeZone) { task ->
        if (task.checked) null else task.item.dueAtMillis()
    } ?: return NextTaskSplit(next = null, rest = tasks)
    return NextTaskSplit(next = next, rest = tasks.filterNot { it.fillItemId == next.fillItemId })
}

/**
 * The time "1 hour later" moves a one-shot reminder to: an hour after its own time, or an hour from now
 * when it is already late, so it never lands in the past. It may cross midnight; the task then belongs
 * to tomorrow.
 */
internal fun oneHourLater(reminderAt: Long, nowMillis: Long): Long =
    maxOf(reminderAt, nowMillis) + 1.hours.inWholeMilliseconds

/**
 * [reminderAt] kept inside today: a preset that crosses midnight (an hour from now, after 23:00) becomes
 * 23:59. In the day's last minute nothing of today is left, so the preset stays as it is.
 */
internal fun keepWithinToday(
    reminderAt: Long,
    nowMillis: Long,
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
): Long {
    val today = Instant.fromEpochMilliseconds(nowMillis).toLocalDateTime(timeZone).date
    val tomorrowStart = today.plus(1, DateTimeUnit.DAY).atStartOfDayIn(timeZone).toEpochMilliseconds()
    val lastMinute = tomorrowStart - MinuteMillis
    return if (reminderAt >= tomorrowStart && lastMinute > nowMillis) lastMinute else reminderAt
}

/** How a task's time reads against the clock. */
internal sealed interface RelativeDue {
    data object Now : RelativeDue
    data class InMinutes(val minutes: Int) : RelativeDue
    data class InHours(val hours: Int) : RelativeDue
    data class MinutesAgo(val minutes: Int) : RelativeDue
}

/**
 * Minutes are rounded UP while ahead ("in 1 min", never "in 0") and DOWN once passed; from an hour on, the
 * hours are the nearest whole number ([nearestHours]).
 */
internal fun relativeDue(dueAt: Long, nowMillis: Long): RelativeDue {
    val delta = dueAt - nowMillis
    if (delta < 0) {
        val ago = (-delta / MinuteMillis).toInt()
        return if (ago == 0) RelativeDue.Now else RelativeDue.MinutesAgo(ago)
    }
    val minutes = ((delta + MinuteMillis - 1) / MinuteMillis).toInt()
    return when {
        minutes == 0 -> RelativeDue.Now
        minutes < MINUTES_PER_HOUR -> RelativeDue.InMinutes(minutes)
        else -> RelativeDue.InHours(nearestHours(minutes))
    }
}

/** An hour or more ahead as whole hours: 1:29 is one, 1:30 is two. */
internal fun nearestHours(minutes: Int): Int = (minutes + MINUTES_PER_HOUR / 2) / MINUTES_PER_HOUR

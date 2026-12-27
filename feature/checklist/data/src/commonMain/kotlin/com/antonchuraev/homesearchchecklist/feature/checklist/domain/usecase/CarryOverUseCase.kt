package com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.countRemindersUnderFreeLimit
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ItemReminderChange
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ItemReminderWriter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * How many local days back a task still counts as "stayed from yesterday". Three, so what was left on
 * Friday evening is offered on Monday morning. Older tasks are ordinary overdue ones.
 */
const val STAYED_WINDOW_DAYS: Int = 3

/** Where the tasks left from a day go. */
enum class CarryOverTarget {
    /** Today at the task's own time, or soon when that has passed (see [carryOverDate]). */
    Today,

    /** The task's own time on the day after today. */
    Tomorrow,

    /** No date. The task stays in its list. */
    Someday,
}

/** One moved task: enough to put it back. [previous] is the task as it was, [movedTo] its new date. */
data class CarryOverMove(
    val checklistId: Long,
    val fillId: Long,
    val previous: ChecklistFillItem,
    val movedTo: Long?,
)

/**
 * @param moved what was written, for the message and for [CarryOverUseCase.undo].
 * @param skipped tasks that changed since the list was read (done, moved, deleted) and were left alone.
 * @param failed tasks whose write failed; already logged, the user has to be told.
 */
data class CarryOverResult(
    val moved: List<CarryOverMove>,
    val skipped: Int,
    val failed: Int,
)

/**
 * The rest of a day: what stayed from yesterday (the morning card) and what is left today (the evening
 * wrap-up), and the moves of one task or many. All dates are written by [ItemReminderWriter].
 *
 * Which tasks take part, in every list here:
 * - only OPEN ones: a done task keeps its date but has nothing to carry over; deleted tasks and tasks of
 *   a deleted list are gone;
 * - only ONE-SHOT dates. A repeating task comes back by its rule, and moving one occurrence would move
 *   or end the whole series, also when it carries a one-shot date of its own;
 * - only TASKS: a reminder of the list itself is not a task and cannot be ticked or dropped, and a
 *   folder row can never be done.
 */
class CarryOverUseCase(
    private val repository: ChecklistRepository,
    private val reminderWriter: ItemReminderWriter,
    private val logger: AppLogger,
) {
    /**
     * Tasks due before today's local day, at most [STAYED_WINDOW_DAYS] days back, earliest first.
     * The window is fixed at [now]: collect again when the local day changes.
     */
    fun observeStayedFromYesterday(
        now: Instant,
        zone: TimeZone = TimeZone.currentSystemDefault(),
    ): Flow<List<TodayReminderInfo.ItemLevel>> {
        val today = now.toLocalDateTime(zone).date
        return observeMovable(today.minus(STAYED_WINDOW_DAYS, DateTimeUnit.DAY), today, zone)
    }

    /**
     * Every task due before today's local day, however old, earliest first. Same note about [now].
     * Wider than [observeStayedFromYesterday]: that one is what the morning offers to move, this one
     * is what is still owed.
     */
    fun observeOverdue(
        now: Instant,
        zone: TimeZone = TimeZone.currentSystemDefault(),
    ): Flow<List<TodayReminderInfo.ItemLevel>> =
        observeMovable(from = null, until = now.toLocalDateTime(zone).date, zone = zone)

    /** Tasks with a time today, passed or still ahead, earliest first. Same note about [now]. */
    fun observeLeftToday(
        now: Instant,
        zone: TimeZone = TimeZone.currentSystemDefault(),
    ): Flow<List<TodayReminderInfo.ItemLevel>> {
        val today = now.toLocalDateTime(zone).date
        return observeMovable(today, today.plus(1, DateTimeUnit.DAY), zone)
    }

    /** @param from the first day taken; null = no lower bound. */
    private fun observeMovable(from: LocalDate?, until: LocalDate, zone: TimeZone): Flow<List<TodayReminderInfo.ItemLevel>> =
        repository.observeRemindersInRange(
            fromMs = from?.atStartOfDayIn(zone)?.toEpochMilliseconds() ?: 0L,
            toMs = until.atStartOfDayIn(zone).toEpochMilliseconds() - 1,
        ).map { infos ->
            infos.filterIsInstance<TodayReminderInfo.ItemLevel>()
                .filter { !it.isDone && !it.isRecurring && it.repeatRule == null && !it.isFolder }
                .sortedBy { it.reminderAt }
        }

    /**
     * Whether [plan] fits under the free reminder limit. All or nothing: ask before the first write.
     *
     * Only a task whose date has passed takes a new place: it does not count now and will count with
     * its new date. A plan that takes no new place always fits, also over the limit. When the count
     * cannot be read, the user is let through.
     *
     * @param plan the new place of each task; null = the task is deleted.
     * @param canAddReminder the gate for one more reminder on top of the given count.
     */
    suspend fun fitsReminderLimit(
        plan: Map<TodayReminderInfo.ItemLevel, CarryOverTarget?>,
        now: Instant = Clock.System.now(),
        canAddReminder: suspend (activeCount: Int) -> Boolean,
    ): Boolean {
        val needed = newReminderPlaces(plan, now)
        if (needed <= 0) return true
        return try {
            canAddReminder(repository.countRemindersUnderFreeLimit() + needed - 1)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, "reminder limit unknown, moving anyway: ${e.message}", e)
            true
        }
    }

    /**
     * Moves [tasks] to [target]: one write per list, alarms included. A task that is no longer as it was
     * read (a second tap, a tick on another screen) is skipped. A task whose alarm is off keeps it off.
     *
     * @param source `AnalyticsParams.SOURCE` of the reminder events.
     */
    suspend fun move(
        tasks: List<TodayReminderInfo.ItemLevel>,
        target: CarryOverTarget,
        source: String,
        now: Instant = Clock.System.now(),
        zone: TimeZone = TimeZone.currentSystemDefault(),
    ): CarryOverResult {
        val moved = mutableListOf<CarryOverMove>()
        val failed = tasks.groupBy { it.fillId }.entries.sumOf { (fillId, ofFill) ->
            writeFill("move to $target", fillId, ofFill.size) { fill ->
                val dueById = ofFill.associate { it.itemId to it.reminderAt }
                val changes = fill.items
                    .filter { it.id in dueById && it.isOpenAt(dueById[it.id]) }
                    .map { item ->
                        val date = carryOverDate(target, dueById.getValue(item.id), now, zone)
                        ItemReminderChange(
                            target = item,
                            reminderAt = date,
                            fullScreen = item.reminderFullScreen && date != null,
                            // With no date there is no alarm to keep off (see withReminderCleared).
                            alarmEnabled = item.alarmEnabled || date == null,
                        )
                    }
                reminderWriter.writeAll(fill.checklistId, fill, changes, source)
                changes.mapTo(moved) { CarryOverMove(fill.checklistId, fillId, it.target, it.reminderAt) }
            }
        }
        return CarryOverResult(moved = moved, skipped = tasks.size - moved.size - failed, failed = failed)
    }

    /**
     * Puts the tasks of [moves] back on their previous dates. Only the reminder is restored: a tick, a
     * note or another date set since then stays. A date already past comes back without an alarm.
     *
     * @return how many tasks were put back; fewer than [moves] means some changed meanwhile or failed.
     */
    suspend fun undo(moves: List<CarryOverMove>, source: String, now: Instant = Clock.System.now()): Int {
        var restored = 0
        moves.groupBy { it.fillId }.forEach { (fillId, ofFill) ->
            writeFill("undo", fillId, ofFill.size) { fill ->
                val byId = ofFill.associateBy { it.previous.id }
                val changes = fill.items.mapNotNull { item ->
                    val move = byId[item.id]?.takeIf { item.isOpenAt(it.movedTo) } ?: return@mapNotNull null
                    val previous = move.previous
                    ItemReminderChange(
                        target = item,
                        reminderAt = previous.reminderAt,
                        fullScreen = previous.reminderFullScreen,
                        alarmEnabled = previous.alarmEnabled,
                        ring = previous.alarmEnabled && (previous.reminderAt ?: 0L) > now.toEpochMilliseconds(),
                    )
                }
                reminderWriter.writeAll(fill.checklistId, fill, changes, source)
                restored += changes.size
            }
        }
        return restored
    }

    private fun ChecklistFillItem.isOpenAt(date: Long?): Boolean = !checked && repeatRule == null && reminderAt == date

    /** Reads the fill fresh and runs [write]; one list that fails does not stop the others. Returns the failed count. */
    private suspend fun writeFill(what: String, fillId: Long, taskCount: Int, write: suspend (ChecklistFill) -> Unit): Int =
        runCatching {
            val fill = repository.getFillById(fillId)?.takeUnless { it.isDeleted }
            if (fill == null) logger.warning(TAG, "$what: fill $fillId is gone") else write(fill)
            0
        }.getOrElse { e ->
            if (e is CancellationException) throw e
            logger.error(TAG, "$what failed for fill $fillId: ${e.message}", e)
            taskCount
        }

    private companion object {
        const val TAG = "CarryOver"
    }
}

private val SoonAfter = 1.hours
private val SoonStep = 15.minutes

/**
 * The new date of a task due at [dueAt], null for [CarryOverTarget.Someday].
 *
 * The local time of day is kept, not the 24 hours: 09:00 stays 09:00 over a clock change, and a time
 * the clock jumps over moves forward by the jump.
 *
 * [CarryOverTarget.Today] with the time already passed: an hour from now, rounded up to a quarter, but
 * not later than 23:59. In the day's last minute nothing of today is left, so it lands after midnight
 * rather than in the past.
 */
internal fun carryOverDate(target: CarryOverTarget, dueAt: Long, now: Instant, zone: TimeZone): Long? {
    val time = Instant.fromEpochMilliseconds(dueAt).toLocalDateTime(zone).time
    val today = now.toLocalDateTime(zone).date
    val tomorrow = today.plus(1, DateTimeUnit.DAY)
    return when (target) {
        CarryOverTarget.Someday -> null
        CarryOverTarget.Tomorrow -> LocalDateTime(tomorrow, time).toInstant(zone).toEpochMilliseconds()
        CarryOverTarget.Today -> {
            val sameTime = LocalDateTime(today, time).toInstant(zone)
            if (sameTime > now) sameTime.toEpochMilliseconds() else soonToday(now, tomorrow.atStartOfDayIn(zone))
        }
    }
}

private fun soonToday(now: Instant, tomorrowStart: Instant): Long {
    val step = SoonStep.inWholeMilliseconds
    val soon = ((now + SoonAfter).toEpochMilliseconds() + step - 1) / step * step
    val lastMinute = tomorrowStart - 1.minutes
    return if (soon > lastMinute.toEpochMilliseconds() && lastMinute > now) lastMinute.toEpochMilliseconds() else soon
}

/**
 * How many more free places [plan] takes: passed dates that get a new one, less running reminders that
 * lose theirs. All tasks here are open and one-shot, so "running" is a date still ahead.
 */
internal fun newReminderPlaces(plan: Map<TodayReminderInfo.ItemLevel, CarryOverTarget?>, now: Instant): Int =
    plan.entries.sumOf { (task, target) ->
        val counted = task.reminderAt > now.toEpochMilliseconds()
        val willCount = target == CarryOverTarget.Today || target == CarryOverTarget.Tomorrow
        (if (willCount) 1 else 0) - (if (counted) 1 else 0)
    }

package com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.firstRepeatTriggerAt
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder.EVENING_HOUR
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

// What the reminder sheet offers and shows, without Compose. No ambient clock and no ambient zone.

internal const val MAX_REPEAT_INTERVAL = 99

private const val MINUTE_MILLIS = 60_000L
private const val HOUR_MILLIS = 60 * MINUTE_MILLIS
private const val MORNING_HOUR = 9
private val WorkingWeek = setOf(1, 2, 3, 4, 5)

// ─── Once ─────────────────────────────────────────────────────────

internal enum class OnceOption { InOneHour, Tonight, TomorrowMorning, TomorrowEvening }

/** @property at when it rings: the row shows it and a tap saves exactly it. */
internal data class OnceChoice(val option: OnceOption, val at: Long)

/** The one-tap times. "Tonight" is gone once the evening has begun. */
internal fun onceChoices(nowMillis: Long, timeZone: TimeZone): List<OnceChoice> {
    val today = localDate(nowMillis, timeZone)
    val tomorrow = today.plus(1, DateTimeUnit.DAY)
    fun at(date: LocalDate, hour: Int) =
        LocalDateTime(date, LocalTime(hour, 0)).toInstant(timeZone).toEpochMilliseconds()
    return buildList {
        add(OnceChoice(OnceOption.InOneHour, nowMillis + HOUR_MILLIS))
        at(today, EVENING_HOUR).takeIf { it > nowMillis }?.let { add(OnceChoice(OnceOption.Tonight, it)) }
        add(OnceChoice(OnceOption.TomorrowMorning, at(tomorrow, MORNING_HOUR)))
        add(OnceChoice(OnceOption.TomorrowEvening, at(tomorrow, EVENING_HOUR)))
    }
}

/**
 * The row the stored [reminderAt] belongs to; null = none of them, the date is the user's own. At 18:00
 * "In 1 hour" and "Tonight" are the same minute: the row with a fixed hour wins, it stays true later.
 */
internal fun List<OnceChoice>.chosenFor(reminderAt: Long?): OnceOption? {
    if (reminderAt == null) return null
    val same = filter { it.at / MINUTE_MILLIS == reminderAt / MINUTE_MILLIS }
    return (same.firstOrNull { it.option != OnceOption.InOneHour } ?: same.firstOrNull())?.option
}

// ─── Repeat ───────────────────────────────────────────────────────

internal enum class RepeatChoice { Daily, Weekdays, Weekly, Monthly, Other }

/**
 * The row a schedule belongs to. Looks at the schedule alone, not at [PendingRepeatConfig.isCustom]:
 * hosts seed a saved "Weekdays" with that flag set.
 */
internal fun PendingRepeatConfig.choice(): RepeatChoice = when {
    interval != 1 -> RepeatChoice.Other
    type == RepeatType.DAILY -> RepeatChoice.Daily
    type == RepeatType.WEEKLY && weekDays == WorkingWeek -> RepeatChoice.Weekdays
    type == RepeatType.WEEKLY && weekDays.isEmpty() -> RepeatChoice.Weekly
    type == RepeatType.MONTHLY -> RepeatChoice.Monthly
    else -> RepeatChoice.Other
}

/** [choice] picked by the user. The time, the end and the reset stay as they were set. */
internal fun PendingRepeatConfig.withChoice(choice: RepeatChoice, todayIsoDay: Int): PendingRepeatConfig {
    fun preset(type: RepeatType, days: Set<Int> = emptySet()) =
        copy(type = type, interval = 1, weekDays = days, isCustom = false)
    return when (choice) {
        RepeatChoice.Daily -> preset(RepeatType.DAILY)
        RepeatChoice.Weekdays -> preset(RepeatType.WEEKLY, WorkingWeek)
        RepeatChoice.Weekly -> preset(RepeatType.WEEKLY)
        RepeatChoice.Monthly -> preset(RepeatType.MONTHLY)
        RepeatChoice.Other -> withUnit(unit = type, todayIsoDay = todayIsoDay)
    }
}

/** Another unit inside "Other". Weeks open with [todayIsoDay] chosen, so Save does not go dead by itself. */
internal fun PendingRepeatConfig.withUnit(unit: RepeatType, todayIsoDay: Int): PendingRepeatConfig = copy(
    type = unit,
    isCustom = true,
    weekDays = if (unit == RepeatType.WEEKLY && weekDays.isEmpty()) setOf(todayIsoDay) else weekDays,
)

/**
 * False only for "Other" in weeks with no day chosen. A saved "Every 2 weeks" from before has no days
 * either: it stays savable, or its time could not be changed.
 */
internal fun PendingRepeatConfig.canSave(choice: RepeatChoice, saved: ReminderRepeatRule?): Boolean {
    if (choice != RepeatChoice.Other || type != RepeatType.WEEKLY || weekDays.isNotEmpty()) return true
    return saved?.type == RepeatType.WEEKLY && saved.weekDays.isNullOrEmpty() && saved.interval == interval
}

/** When the schedule rings first: the function that sets the alarm, asked before the save. */
internal fun PendingRepeatConfig.firstTriggerAt(nowMillis: Long, timeZone: TimeZone): Long = firstRepeatTriggerAt(
    rule = toRule(),
    timeOfDayMinutes = timeHour * 60 + timeMinute,
    now = Instant.fromEpochMilliseconds(nowMillis),
    timeZone = timeZone,
    startAt = startAt?.let(Instant::fromEpochMilliseconds),
)

/** The day "Other" in weeks opens with: that of the task's own date, else today. */
internal fun PendingRepeatConfig.weekSeedDay(nowMillis: Long, timeZone: TimeZone): Int =
    isoDay(start?.takeIf { it.onlyWhile == null }?.at ?: nowMillis, timeZone)

internal fun isoDay(nowMillis: Long, timeZone: TimeZone): Int = localDate(nowMillis, timeZone).dayOfWeek.isoDayNumber

// ─── "Ends on date" ───────────────────────────────────────────────

/** The last moment of the day chosen in the date picker (UTC midnight): that day still rings. */
internal fun endOfPickedDay(pickerUtcMillis: Long, timeZone: TimeZone): Long =
    localDate(pickerUtcMillis, TimeZone.UTC).plus(1, DateTimeUnit.DAY).atStartOfDayIn(timeZone).toEpochMilliseconds() - 1

/** The local day of [atMillis] the way the date picker wants it: UTC midnight. */
internal fun pickerDay(atMillis: Long, timeZone: TimeZone): Long =
    localDate(atMillis, timeZone).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()

internal fun localDate(atMillis: Long, timeZone: TimeZone): LocalDate =
    Instant.fromEpochMilliseconds(atMillis).toLocalDateTime(timeZone).date

/** "09:05": the app shows a bare 24-hour time everywhere. */
internal fun clockTime(hour: Int, minute: Int): String =
    "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"

internal fun clockTime(atMillis: Long, timeZone: TimeZone): String =
    Instant.fromEpochMilliseconds(atMillis).toLocalDateTime(timeZone).let { clockTime(it.hour, it.minute) }

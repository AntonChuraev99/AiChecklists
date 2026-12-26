package com.antonchuraev.homesearchchecklist.feature.home.presentation.question

import androidx.compose.runtime.Immutable
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder.EVENING_HOUR
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** How a time is named on its tile. */
enum class ReminderChoiceDay { Today, Tomorrow, InOneHour }

/** One time the question offers. */
@Immutable
data class ReminderChoice(val day: ReminderChoiceDay, val at: Long)

/** The two times to offer at [now]: always ahead of it, and never "today" late in the evening. */
internal fun reminderChoices(now: Instant, zone: TimeZone): Pair<ReminderChoice, ReminderChoice> {
    val local = now.toLocalDateTime(zone)
    val today = local.date
    val tomorrow = today.plus(1, DateTimeUnit.DAY)
    fun choice(day: ReminderChoiceDay, date: LocalDate, hour: Int) =
        ReminderChoice(day, date.atTime(LocalTime(hour, 0)).toInstant(zone).toEpochMilliseconds())
    val tomorrowMorning = choice(ReminderChoiceDay.Tomorrow, tomorrow, MORNING_HOUR)
    return when {
        local.hour < NIGHT_END_HOUR ->
            choice(ReminderChoiceDay.Today, today, MORNING_HOUR) to choice(ReminderChoiceDay.Today, today, EVENING_HOUR)
        local.time < EveningIsNear -> choice(ReminderChoiceDay.Today, today, EVENING_HOUR) to tomorrowMorning
        local.time < TodayIsOver -> ReminderChoice(ReminderChoiceDay.InOneHour, (now + 1.hours).toEpochMilliseconds()) to tomorrowMorning
        else -> tomorrowMorning to choice(ReminderChoiceDay.Tomorrow, tomorrow, EVENING_HOUR)
    }
}

private const val MORNING_HOUR = 9
private const val NIGHT_END_HOUR = 5

/** Half an hour before the evening "today" is already too close to be worth a tile. */
private val EveningIsNear = LocalTime(EVENING_HOUR - 1, 30)
private val TodayIsOver = LocalTime(21, 30)

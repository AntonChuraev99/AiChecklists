package com.antonchuraev.homesearchchecklist.feature.analyze.domain.dates

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.SmartDateParser
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.model.ChipDisplay
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.titleWithoutDate
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

/** The date an item names: what the item is called without it and when it is due. */
data class FoundItemDate(val title: String, val dueAt: Long)

/**
 * Reads the date out of the text of ONE item the AI made ("Dentist, Tuesday 3 pm").
 *
 * Nobody typed this text into a date field, so only a certain date counts: the shared rule
 * ([titleWithoutDate]) must agree that the words are a date and nothing else, or a word right before
 * the day must call it a deadline ("before Friday", "до пятницы"). "Call Mum about Sunday" and "Prepare
 * the Friday meeting" stay as they are. So do a repeat ("every day" is a rule the person sets, not
 * something a note implies) and a time without a day: a plan with "9:00 breakfast, 13:00 lunch" is not
 * necessarily about today.
 */
class ItemDateReader(
    private val parser: SmartDateParser,
    private val now: () -> Instant = { Clock.System.now() },
    private val timeZone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {

    fun read(text: String): FoundItemDate? {
        val whole = text.trim().replace(Spaces, " ")
        if (whole.isEmpty()) return null
        val at = now()
        val zone = timeZone()
        dayOfMonth(whole, at, zone)?.let { return it }

        val token = parser.parse(whole, at.toEpochMilliseconds(), zone) ?: return null
        val dueAt = token.reminderAt?.takeIf { it > at.toEpochMilliseconds() } ?: return null
        if (token.repeatRule != null || token.display is ChipDisplay.AbsoluteTime) return null

        val title = titleWithoutDate(whole, token, parser, at, zone)
        return when {
            title != whole -> FoundItemDate(title, dueAt)
            whole.isDeadline(token.startIndex, token.endIndex) -> FoundItemDate(whole, dueAt)
            else -> null
        }
    }

    /** "Pay the rent by the 15th", "оплатить до 15-го": the parser reads no day without a month. */
    private fun dayOfMonth(text: String, at: Instant, zone: TimeZone): FoundItemDate? {
        val match = DayOfMonth.find(text) ?: return null
        val day = (match.groupValues[2] + match.groupValues[3]).toIntOrNull()?.takeIf { it in 1..31 } ?: return null
        val dueAt = nextDayOfMonth(day, at, zone) ?: return null
        val title = text.take(match.range.first).trimEnd(' ', ',', ';', ':', '-', '–', '—')
        if (title.none(Char::isLetterOrDigit)) return null
        // "before the 15th" says more than the date does, so those words stay.
        return FoundItemDate(if (match.groupValues[1].lowercase() in DeadlineWords) text else title, dueAt)
    }

    private fun nextDayOfMonth(day: Int, at: Instant, zone: TimeZone): Long? {
        val today = at.toLocalDateTime(zone).date
        val firstOfMonth = LocalDate(today.year, today.month.number, 1)
        // A 31st is at most two months away.
        return (0..2).firstNotNullOfOrNull { ahead ->
            val first = firstOfMonth.plus(ahead, DateTimeUnit.MONTH)
            val last = first.plus(1, DateTimeUnit.MONTH).minus(1, DateTimeUnit.DAY)
            if (day > last.day) return@firstNotNullOfOrNull null
            LocalDate(first.year, first.month.number, day).atTime(DefaultTime).toInstant(zone)
                .takeIf { it > at }
                ?.toEpochMilliseconds()
        }
    }

    /** The day closes the text and the word before it says "not later than". */
    private fun String.isDeadline(start: Int, end: Int): Boolean =
        substring(end).none(Char::isLetterOrDigit) &&
            substring(0, start).trimEnd().substringAfterLast(' ').lowercase() in DeadlineWords

    private companion object {
        val Spaces = Regex("\\s+")

        /** The same time the parser gives a day without one. */
        val DefaultTime = LocalTime(9, 0)
        val DeadlineWords = setOf("before", "до")

        val DayOfMonth = Regex(
            "(?<![\\p{L}\\d])(by|before|on|due|до|к|на)(?: the)? " +
                "(?:(\\d{1,2})(?:st|nd|rd|th)|(\\d{1,2})(?:-?го|-?му| числ[ау]|-?го числа|-?му числу))[.!]?$",
            RegexOption.IGNORE_CASE,
        )
    }
}

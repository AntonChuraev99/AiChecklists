package com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.lexicon.EnDateLexicon
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.lexicon.RuDateLexicon
import kotlinx.datetime.LocalDate

/**
 * Days named with their month: "1 января", "Jan 1st". One vocabulary for the field a person types into
 * ([SmartDateParserImpl]) and for the texts the AI writes (`ItemDateReader` in feature:analyze).
 */
private val Months = listOf(
    setOf("january", "jan", "января", "янв"),
    setOf("february", "feb", "февраля", "фев", "февр"),
    setOf("march", "mar", "марта", "мар"),
    setOf("april", "apr", "апреля", "апр"),
    setOf("may", "мая"),
    setOf("june", "jun", "июня", "июн"),
    setOf("july", "jul", "июля", "июл"),
    setOf("august", "aug", "августа", "авг"),
    setOf("september", "sep", "sept", "сентября", "сен", "сент"),
    setOf("october", "oct", "октября", "окт"),
    setOf("november", "nov", "ноября", "ноя", "нояб"),
    setOf("december", "dec", "декабря", "дек"),
)

private fun alternatives(words: Iterable<String>) = words.sortedByDescending(String::length).joinToString("|")

/** Regex alternatives for every month name, longest first. */
val AnyMonth: String = alternatives(Months.flatten())

private val EnglishMonth = alternatives(Months.flatten().filter { it.first() in 'a'..'z' })

/** 1..12, or null when [word] names no month. */
fun monthOf(word: String): Int? =
    word.lowercase().let { said -> Months.indexOfFirst { names -> said in names } }.takeIf { it >= 0 }?.plus(1)

/** Right after a word like these the date is the last day for the task, not a part of its name. */
val DeadlineWords: Set<String> = setOf("before", "до")

/** Between two dates or two numbers: a range. */
val DateDashes: CharArray = charArrayOf('-', '–', '—')

/** Between two numbers: "10 and 15 January" is two days. */
val DateJoins: Set<String> = setOf("and", "и", "or", "или")

/**
 * A day with its month as it stands in the text.
 *
 * @property range all its words, with the weekday beside it ("Friday, January 1") and the year.
 * @property year null when the text names none.
 */
internal data class MonthDate(val range: IntRange, val day: Int, val month: Int, val year: Int?, val isRu: Boolean) {

    /** The coming one, today included; null for "31 февраля" and for a year that is behind. */
    fun dateFrom(today: LocalDate): LocalDate? {
        // Eight years hold a 29th of February even around 2100.
        val years = year?.let { it..it } ?: today.year..today.year + 8
        return years.firstNotNullOfOrNull { LocalDate.orNull(it, month, day)?.takeIf { date -> date >= today } }
    }
}

/**
 * The days with a month in [text], as one could be a due. Left out: a range ("5 – 10 января"), a list of days
 * ("10 и 15 января") and a day the task itself is about ("Отчёт за 15 января", "Photos from Jan 15").
 */
internal fun monthDates(text: String): List<MonthDate> = DayWithMonth.findAll(text).mapNotNull { match ->
    val (dayFirst, monthLast, monthFirst, dayLast, year) = match.destructured
    val day = (dayFirst + dayLast).toIntOrNull()?.takeIf { it in 1..31 } ?: return@mapNotNull null
    val month = monthOf(monthLast + monthFirst) ?: return@mapNotNull null
    if (RangeGoesOn.containsMatchIn(text.substring(match.range.last + 1))) return@mapNotNull null

    val beforeDate = text.substring(0, match.range.first)
    val start = WeekdayBefore.find(beforeDate)?.range?.first ?: match.range.first
    val end = match.range.last + (WeekdayAfter.find(text.substring(match.range.last + 1))?.value?.length ?: 0)
    val before = text.substring(0, start).trimEnd()
    val word = before.substringAfterLast(' ').lowercase()
    if (keepsDateInTask(word) && word !in DeadlineWords) return@mapNotNull null
    if (RangeBefore.containsMatchIn(before) || NumberInListBefore.containsMatchIn(before)) return@mapNotNull null
    MonthDate(start..end, day, month, year.toIntOrNull(), isRu = (monthLast + monthFirst).first() !in LatinLetters)
}.toList()

private val LatinLetters = ('a'..'z') + ('A'..'Z')

/**
 * "1 января", "1-го янв.", "the 1st of January", "Jan 1, 2028". Not "at 10 January 1": ten is the hour there. Not
 * "2 may be enough".
 */
private val DayWithMonth = Regex(
    "(?<![\\p{L}\\d:.])(?<!(?:^| )at )(?:the )?(?:" +
        "(\\d{1,2})(?:st|nd|rd|th|-?го)?(?: of)? (?!may (?!at )\\p{L})($AnyMonth)(?!\\p{L})\\.?" +
        "|($EnglishMonth)\\.? (\\d{1,2})(?:st|nd|rd|th)?)" +
        "(?![\\p{L}\\d:])(?:,? (\\d{4})(?![\\p{L}\\d:])(?: ?(?:года|г)(?!\\p{L})\\.?)?)?",
    RegexOption.IGNORE_CASE,
)

private val Weekday = alternatives(RuDateLexicon.weekdays.keys + EnDateLexicon.weekdays.keys)
private val WeekdayBefore = Regex("(?<![\\p{L}\\d])(?:$Weekday),? $", RegexOption.IGNORE_CASE)
private val WeekdayAfter = Regex("^,? (?:$Weekday)(?![\\p{L}\\d])", RegexOption.IGNORE_CASE)

/** A dash and one more day: "Jan 5 - 10", "5 января – 10 января". "1 января – 10:00" is a day and its hour. */
private val RangeGoesOn = Regex("^ ?[-–—] ?(?:\\d{1,2}(?![\\d:])|(?:$AnyMonth)(?!\\p{L}))", RegexOption.IGNORE_CASE)
private val RangeBefore = Regex("(?:(?<![\\d:])\\d{1,2}(?:st|nd|rd|th|-?го)?|(?<!\\p{L})(?:$AnyMonth)\\.?) ?[-–—]$", RegexOption.IGNORE_CASE)

/** "10, 15 января", "10 и 15 января", but not "в 10, 1 января". */
private val NumberInListBefore = Regex(
    "(?<![\\d:])(?<!(?:^| )(?:в|во|at) )\\d{1,2}(?:st|nd|rd|th|-?го)?(?:,| (?:${DateJoins.joinToString("|")}))$",
    RegexOption.IGNORE_CASE,
)

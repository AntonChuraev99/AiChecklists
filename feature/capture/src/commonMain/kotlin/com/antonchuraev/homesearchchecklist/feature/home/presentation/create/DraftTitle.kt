package com.antonchuraev.homesearchchecklist.feature.home.presentation.create

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.SmartDateParser
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.model.ChipDisplay
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * What the task is called: [TaskDraft.text] without the words its date was read from, as in the field of a
 * project. The date is on the row, so "Call Mum tomorrow at 9" would say it twice, and tomorrow it would lie.
 *
 * The text stays whole when the date came from a chip or was dismissed, when nothing else is left of it, and
 * whenever a word may mean something besides the date. A date said twice is a small flaw, a lost word is not.
 */
fun TaskDraft.titleWithoutDate(
    parser: SmartDateParser,
    now: Instant = Clock.System.now(),
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
): String {
    val whole = text.trim()
    val staged = parsedToken ?: return whole
    if (reminderPreset != null || repeat != null || dueDismissed) return whole

    // The parser counts places in the text with single spaces.
    val line = whole.replace(Spaces, " ")
    fun parse(phrase: String) = parser.parse(phrase, now.toEpochMilliseconds(), timeZone)
    val token = parse(line) ?: return whole
    val time = token.timeOfDayMinutes
    // Typed on since the date was read: the task gets the older one.
    if (token.originalSubstring != staged.originalSubstring || time != staged.timeOfDayMinutes) return whole

    if (token.display is ChipDisplay.AbsoluteTime) {
        val phrase = clockTimes(line).firstOrNull { token.startIndex in it && parse(line.substring(it))?.timeOfDayMinutes == time }
        return phrase?.let { line.without(listOf(it)) } ?: whole
    }

    val day = line.dayPhrase(token.startIndex, token.endIndex) ?: return whole
    val dayWord = token.originalSubstring
    val timePhrase = when {
        time == null || parse(dayWord)?.timeOfDayMinutes == time -> null
        else -> clockTimes(line).firstOrNull { range ->
            parse("$dayWord ${line.substring(range)}")?.timeOfDayMinutes == time && line.isTimeAt(range, day)
        } ?: line.partOfDayAfter(day)?.takeIf { parse("$dayWord ${line.substring(it)}")?.timeOfDayMinutes == time }
    }
    return line.without(listOfNotNull(day, timePhrase)) ?: whole
}

/** The day word with the preposition before it; null when the words around it change what it means. */
private fun String.dayPhrase(start: Int, end: Int): IntRange? {
    if (end < length && this[end] !in WordEnds) return null
    if (substring(start, end).lowercase() in PlainWords) return null
    val before = Regex("(\\S+) $").find(substring(0, start)) ?: return start until end
    return when (before.groupValues[1].lowercase()) {
        in KeepsDate -> null
        in DayPrepositions -> before.range.first until end
        else -> start until end
    }
}

private fun clockTimes(line: String): List<IntRange> = ClockTime.findAll(line)
    .filter { match -> line.substring(0, match.range.first).trimEnd().substringAfterLast(' ').lowercase() !in KeepsDate }
    .map { it.range }
    .toList()

/** "at 9" before another word can be "at 9 shops": it is the time only next to the day. */
private fun String.isTimeAt(range: IntRange, day: IntRange): Boolean {
    val said = substring(range)
    val certain = ':' in said || Certain.containsMatchIn(said)
    val closes = substring(range.last + 1).trimStart().firstOrNull()?.isLetterOrDigit() != true
    return certain || closes || range.first == day.last + 2 || day.first == range.last + 2
}

/** "tomorrow morning", "завтра в обед". "Завтра обед с Ирой" is about the lunch. */
private fun String.partOfDayAfter(day: IntRange): IntRange? =
    PartOfDay.find(substring(day.last + 1))?.let { match -> day.last + 2..day.last + 1 + match.range.last }

/** Null when nothing is left to call the task by. */
private fun String.without(ranges: List<IntRange>): String? {
    val rest = foldIndexed(StringBuilder()) { index, kept, char ->
        kept.append(if (ranges.any { index in it }) ' ' else char)
    }
    return rest.toString()
        .replace(Spaces, " ")
        .replace(Regex(" (?=[,.;:!?])"), "")
        .replace(Regex("([,;:])(?=[,.;:!?])"), "")
        .trim(' ', ',', ';', ':', '-', '–', '—')
        .takeIf { left -> left.any(Char::isLetterOrDigit) }
        ?.let { left -> if (first().isUpperCase()) left.replaceFirstChar(Char::uppercaseChar) else left }
}

private val Spaces = Regex("\\s+")
private const val WordEnds = " ,.;:!?)"

/** "9:30", "в 9", "at 9 pm", "9 утра", "в 9 часов". Not "в 9 часов вечера": the parser reads that one as nine in the morning. */
private val ClockTime = Regex(
    "(?<![\\p{L}\\d])(?:(?:в|во|к|at|by) \\d{1,2}(?::\\d{2})?|\\d{1,2}:\\d{2}|\\d{1,2}(?= ?(?:am|pm|утра|вечера|morning|evening)(?!\\p{L})))" +
        "(?: ?(?:am|pm)| (?:утра|вечера|ночи|morning|evening)| (?:часов|часа|час)(?! (?:утра|дня|вечера|ночи)))?" +
        "(?![\\p{L}\\d:–-])(?! (?:дня|часов|часа|час|minutes?|минут[ыу]?))",
    RegexOption.IGNORE_CASE,
)
private val Certain = Regex("(?:am|pm|утра|вечера|ночи|morning|evening|часов|часа|час)$", RegexOption.IGNORE_CASE)
private val PartOfDay = Regex(
    "^ (?:утром|вечером|ночью|дн[её]м|в обед|morning|afternoon|evening|night|at noon|at lunch|in the (?:morning|afternoon|evening))(?!\\p{L})",
    RegexOption.IGNORE_CASE,
)
private val DayPrepositions = setOf("в", "во", "на", "к", "ко", "on", "for", "by", "this")

/** After these the date belongs to the task itself: "Report before Friday". */
private val KeepsDate = setOf("до", "с", "со", "от", "после", "кроме", "until", "till", "before", "after", "from", "since", "next", "last")

/** Short names of days that are words too: "Buy sun cream". */
private val PlainWords = setOf("sun", "sat", "wed")

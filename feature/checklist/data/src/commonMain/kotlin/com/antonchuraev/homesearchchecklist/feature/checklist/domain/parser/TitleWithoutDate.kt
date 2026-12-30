package com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.model.ChipDisplay
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.model.DayKey
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.model.ParsedDateToken
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * What a task typed with a date is called: [text] without the words of [staged], or whole. One rule for every field
 * that recognises dates.
 *
 * The text stays whole when nothing else is left of it, and whenever a word may mean something besides the date: in
 * "Prepare Friday meeting" it is the meeting that is on Friday. A date said twice is a small flaw, a lost word is not.
 */
fun titleWithoutDate(
    text: String,
    staged: ParsedDateToken,
    parser: SmartDateParser,
    now: Instant = Clock.System.now(),
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
): String {
    val whole = text.trim()
    // The parser counts places in the text with single spaces.
    val line = whole.replace(Spaces, " ")
    fun parse(phrase: String) = parser.parse(phrase, now.toEpochMilliseconds(), timeZone)
    val token = parse(line) ?: return whole
    val time = token.timeOfDayMinutes
    // Typed on since the date was read: the task gets the older one.
    if (token.originalSubstring != staged.originalSubstring || time != staged.timeOfDayMinutes) return whole

    if (token.display is ChipDisplay.AbsoluteTime) {
        val phrase = clockTimes(line).firstOrNull { token.startIndex in it && parse(line.substring(it))?.timeOfDayMinutes == time }
            // "At 5 pm call Mum", but not "9:30 train to Rome".
            ?.takeIf { line.closesAt(it.last) || line.goesOnAfter(it.last) || (it.first == 0 && line.first().isLetter()) }
            ?: return whole
        return line.without(listOf(phrase))?.takeIf { clockTimes(it).isEmpty() } ?: whole
    }

    val day = line.dayPhrase(token.startIndex, token.endIndex) ?: return whole
    val dayWord = token.originalSubstring
    // Once a part of today has begun no hour is taken from its word, yet the word is still part of the date.
    val today = (token.display as? ChipDisplay.RelativeDay)?.dayKey == DayKey.TODAY
    val timePhrase = when {
        if (time == null) !today else parse(dayWord)?.timeOfDayMinutes == time -> null
        else -> clockTimes(line).firstOrNull { range ->
            parse("$dayWord ${line.substring(range)}")?.timeOfDayMinutes == time && line.isTimeAt(range, day)
        } ?: line.partsOfDay(day).firstOrNull { parse("$dayWord ${line.substring(it)}")?.timeOfDayMinutes == time }
    }
    // "tomorrow at 9" is one phrase, in either order: what counts is the word after all of it.
    val start = timePhrase?.takeIf { it.last == day.first - 2 }?.first ?: day.first
    val end = timePhrase?.takeIf { it.first == day.last + 2 }?.last ?: day.last
    if (!line.closesAt(end) && !(start == 0 && line.opensWith(day, token.display))) return whole

    val rest = line.without(listOfNotNull(day, timePhrase)) ?: return whole
    // "On Friday and Saturday": the row gets one of the two, the other must not be left alone.
    val secondDay = parse(rest)?.takeIf { it.display !is ChipDisplay.AbsoluteTime && it.originalSubstring in rest }
    val secondTime = timePhrase != null && clockTimes(rest).isNotEmpty()
    return if (secondDay != null || secondTime) whole else rest
}

/** Nothing hangs on the words up to [last]: the text ends there or a punctuation mark follows. */
private fun String.closesAt(last: Int): Boolean {
    val next = substring(last + 1).trimStart().firstOrNull() ?: return true
    return !next.isLetterOrDigit() && next !in OpensMore
}

/** "...at 9:30 and buy a cake": another part of the task, not what the time belongs to. */
private fun String.goesOnAfter(last: Int): Boolean = GoesOn.containsMatchIn(substring(last + 1))

/**
 * A date the task opens with can be followed by the task itself: "Tomorrow call Mum", "1 января ёлка", "В пятницу сдать отчёт".
 * A bare day of the week or a repeat can not: "Friday concert", "Weekly report".
 */
private fun String.opensWith(day: IntRange, display: ChipDisplay): Boolean =
    display is ChipDisplay.RelativeDay || display is ChipDisplay.RelativeOffset || display is ChipDisplay.DayAndMonth ||
        substring(day).substringBefore(' ').lowercase() in OpeningPrepositions

/** The day word with the preposition before it; null when the words around it change what it means. */
private fun String.dayPhrase(start: Int, end: Int): IntRange? {
    if (end < length && this[end] !in WordEnds) return null
    if (substring(start, end).lowercase() in PlainWords) return null
    // More than one word can lead to the day: "by this Friday".
    var from = start
    while (true) {
        val before = Regex("(\\S+) $").find(substring(0, from)) ?: break
        val word = before.groupValues[1].lowercase()
        if (word in KeepsDate) return null
        if (word !in DayPrepositions) break
        from = before.range.first
    }
    return from until end
}

private fun clockTimes(line: String): List<IntRange> = ClockTime.findAll(line)
    .filter { match -> line.substring(0, match.range.first).trimEnd().substringAfterLast(' ').lowercase() !in KeepsDate }
    .map { it.range }
    .toList()

/** Before another word "at 9" can be "at 9 shops" and "9:30" the name of a train: it is the time only next to the day. */
private fun String.isTimeAt(range: IntRange, day: IntRange): Boolean {
    val said = substring(range)
    val certain = ':' in said || Certain.containsMatchIn(said)
    return range.isNextTo(day) || closesAt(range.last) || (certain && goesOnAfter(range.last))
}

private fun IntRange.isNextTo(day: IntRange): Boolean = first == day.last + 2 || day.first == last + 2

/**
 * "tomorrow morning", "завтра в обед", "вечером сегодня". "Завтра обед с Ирой" is about the lunch. Away from the day
 * "вечером" or "in the evening" is read as a clock time is; a bare "evening" there is a thing: "plan the evening".
 */
private fun String.partsOfDay(day: IntRange): List<IntRange> = PartOfDay.findAll(this)
    .filter { match ->
        val range = match.range
        val before = substring(0, range.first).trimEnd().substringAfterLast(' ').lowercase()
        val bare = match.value.lowercase() in BarePartsOfDay
        when {
            range.first <= day.last && day.first <= range.last -> false
            before in KeepsDate || (bare && before in Possessives) -> false
            range.isNextTo(day) -> true
            else -> !bare && (closesAt(range.last) || goesOnAfter(range.last))
        }
    }
    .map { it.range }
    .toList()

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
        ?.let { left -> if (first().isUpperCase() || first().isDigit()) left.replaceFirstChar(Char::uppercaseChar) else left }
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
    "(?<!\\p{L})(?:утром|вечером|ночью|дн[её]м|в обед|at noon|at lunch|in the (?:morning|afternoon|evening)|" +
        "morning|afternoon|evening|night)(?!\\p{L})",
    RegexOption.IGNORE_CASE,
)
private val BarePartsOfDay = setOf("morning", "afternoon", "evening", "night")
private val Possessives = setOf("a", "an", "my", "our", "your", "his", "her", "their")
private val DayPrepositions = setOf("в", "во", "на", "к", "ко", "on", "for", "by", "this")
private val OpeningPrepositions = setOf("в", "во", "on")

/** After these the date belongs to the task itself: "Report before Friday", "Отчёт за пятницу", "Black Friday". */
private val KeepsDate = setOf(
    "до", "с", "со", "от", "после", "кроме", "за", "о", "об", "про", "по", "между",
    "следующий", "следующую", "следующее", "следующая", "прошлый", "прошлую", "прошлое", "прошлая", "этот", "эту", "это", "эта",
    "чёрная", "чёрную", "черная", "черную",
    "until", "till", "before", "after", "from", "since", "next", "last", "to", "of", "about", "during", "between", "the", "other",
    "black", "good",
)

/** Whether a date right after [word] belongs to the task itself and says nothing about when it is due. */
fun keepsDateInTask(word: String): Boolean = word.lowercase() in KeepsDate

/** Names of days that are words too: "Buy sun cream", "Окружающая среда". */
private val PlainWords = setOf("sun", "sat", "wed", "среда")

/** After a date these add to it or open a name: "Friday & Saturday", "Friday «Jazz» tickets". */
private const val OpensMore = "&+/\"'«“‘()#@"
private val GoesOn = Regex("^ (?:и|and) ", RegexOption.IGNORE_CASE)

package com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation

import androidx.compose.runtime.Immutable
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.SmartDateParser
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.model.ChipDisplay
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.titleWithoutDate
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

/**
 * The draft read as a task: the card above the composer offers to add it without the AI.
 *
 * @property input the field's text this was built from; the card is stale once the field differs.
 * @property text the task, without the words of [date] unless they may be part of its name.
 */
@Immutable
data class ChatTaskSuggestion(
    val input: String,
    val text: String,
    val date: ChatTaskDate? = null,
)

/**
 * A date found in the draft: the words [start]..<[end] ([phrase]) mean [at].
 *
 * @property keepWords the words also belong to the task ("Plan my evening"), so they stay in its text.
 * @property titleOf the task's name in a text that still has these words. A function, because the person types on.
 */
@Immutable
data class ChatTaskDate(
    val phrase: String,
    val start: Int,
    val end: Int,
    val at: Long,
    val keepWords: Boolean = false,
    val titleOf: (String) -> String,
) {
    internal fun isStillIn(input: String): Boolean =
        end <= input.length && input.regionMatches(start, phrase, 0, phrase.length)
}

/** What the chat needs to add a task by itself. */
class ChatTaskCapture(
    /** Id of the Inbox, created under the given name if there is none; null when that failed. */
    val ensureInbox: suspend (name: String) -> Long?,
    private val dateParser: SmartDateParser,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    /**
     * The date in [input]. A repeat is not offered here (it needs its own editor), and a moment already
     * past is not either: a reminder for it cannot be set.
     */
    internal fun dateIn(input: String): ChatTaskDate? {
        val nowMillis = now()
        val timeZone = TimeZone.currentSystemDefault()
        val token = dateParser.parse(input, nowMillis, timeZone) ?: return null
        val at = token.reminderAt?.takeIf { token.repeatRule == null && it > nowMillis } ?: return null
        val end = phraseEnd(input, token.startIndex, token.endIndex, at, nowMillis)
        val phrase = input.substring(token.startIndex, end)
        val onlyPartOfDay = token.display is ChipDisplay.AbsoluteTime && phrase.none { it.isDigit() }
        return ChatTaskDate(phrase, token.startIndex, end, at, keepWords = onlyPartOfDay) { text ->
            titleWithoutDate(text, token, dateParser, Instant.fromEpochMilliseconds(nowMillis), timeZone)
        }
    }

    /**
     * The parser reads the time ("tomorrow at 10:00") but points only at the day word. Grows the phrase
     * word by word until it means the same moment by itself, then takes a closing "am" / "morning".
     */
    private fun phraseEnd(input: String, start: Int, end: Int, at: Long, nowMillis: Long): Int {
        fun parse(text: String) = dateParser.parse(text, nowMillis, TimeZone.currentSystemDefault())
        val ends = Word.findAll(input, end).map { it.range.last + 1 }.toList()
        val full = (listOf(end) + ends).firstOrNull { parse(input.substring(start, it))?.reminderAt == at } ?: return end
        val next = ends.firstOrNull { it > full } ?: return full
        val word = input.substring(full, next)
        if (!word.first().isWhitespace()) return full
        val last = input.substring(start, full).substringAfterLast(' ')
        val belongs = listOf(word.trim(), last + word).any { parse(it)?.endIndex == it.length }
        return if (belongs) next else full
    }
}

/**
 * Whether a draft may be a task. Language-independent on purpose, no word lists: one line, up to
 * [TASK_MAX_LENGTH] characters, no question mark. A miss costs one quiet card, sending stays the main way.
 */
internal fun isTaskLike(input: String): Boolean {
    val text = input.trim()
    return text.length in 2..TASK_MAX_LENGTH && text.none { it == '?' || it == '？' || it == '؟' || it == '\n' }
}

/** Builds the card; a draft that is nothing but a date keeps its words as the task. */
internal fun chatTaskSuggestion(input: String, date: ChatTaskDate?): ChatTaskSuggestion {
    val whole = input.trim()
    if (date == null || !date.isStillIn(input)) return ChatTaskSuggestion(input, whole)
    if (date.keepWords) return ChatTaskSuggestion(input, whole, date)
    return ChatTaskSuggestion(input, date.titleOf(input), date)
}

/** A word with the space before it, without the punctuation after it. */
private val Word = Regex("\\s*[^\\s,.;!]+")

private const val TASK_MAX_LENGTH = 80

package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai

import kotlinx.datetime.LocalDate

// Text and date rules of the recipe contract. The exact order of the steps is written in the `notes` of
// firebase-functions/contracts/desk_ai_recipe_v1.cases.json; the server has the same functions.

private const val SPACE = ' '

/** One line: no controls or invisible characters, single spaces, trimmed. [stripLinks] is for titles only. */
internal fun cleanDeskAiText(text: String, stripLinks: Boolean = false): String {
    val line = StringBuilder(text.length)
    var i = 0
    while (i < text.length) {
        val c = text[i]
        when {
            c.isHighSurrogate() && i + 1 < text.length && text[i + 1].isLowSurrogate() -> {
                line.append(c).append(text[i + 1])
                i++
            }
            c.isSurrogate() || c.isInvisible() -> Unit
            c.isControlOrLineBreak() || c.isUnicodeSpace() -> line.append(SPACE)
            else -> line.append(c)
        }
        i++
    }
    val collapsed = SPACES.replace(line, " ")
    val result = if (stripLinks) SPACES.replace(LINK.replace(collapsed, ""), " ") else collapsed
    return result.trim(SPACE)
}

/** At most [limit] code points: cut at the last space that fits, inside a word when there is none. */
internal fun cutDeskAiText(text: String, limit: Int): String {
    var end = 0
    var points = 0
    while (end < text.length && points < limit) {
        end += if (text[end].isHighSurrogate() && end + 1 < text.length && text[end + 1].isLowSurrogate()) 2 else 1
        points++
    }
    if (end >= text.length) return text
    val head = text.substring(0, end)
    if (text[end] == SPACE) return head.trimEnd(SPACE)
    val space = head.lastIndexOf(SPACE)
    return if (space > 0) head.substring(0, space).trimEnd(SPACE) else head
}

/** A real day written exactly `yyyy-MM-dd` in ASCII digits, else null. */
internal fun parseDeskAiDay(value: String): LocalDate? {
    val (year, month, day) = DAY.matchEntire(value)?.destructured ?: return null
    // The server's calendar starts at year 1.
    if (year == "0000") return null
    return try {
        LocalDate(year.toInt(), month.toInt(), day.toInt())
    } catch (_: IllegalArgumentException) {
        null
    }
}

/** Later than the same month and day [DESK_AI_TARGET_MAX_YEARS] years after [today]. Equal-width dates sort as text. */
internal fun isDeskAiDayTooFar(day: LocalDate, today: LocalDate): Boolean {
    val lastDay = (today.year + DESK_AI_TARGET_MAX_YEARS).toString().padStart(4, '0') + today.toString().drop(4)
    return day.toString() > lastDay
}

private val SPACES = Regex(" +")
private val LINK = Regex("[A-Za-z][A-Za-z0-9+.-]*://[^ ]*|[Ww]{3}\\.[^ ]+")
private val DAY = Regex("([0-9]{4})-([0-9]{2})-([0-9]{2})")

private fun Char.isControlOrLineBreak(): Boolean = when (code) {
    in 0x0000..0x001F, in 0x007F..0x009F, 0x2028, 0x2029 -> true
    else -> false
}

/** Zero-width space, BOM, direction marks and overrides. U+200C and U+200D stay: Hindi and emoji need them. */
private fun Char.isInvisible(): Boolean = when (code) {
    0x200B, 0x200E, 0x200F, in 0x202A..0x202E, in 0x2066..0x2069, 0xFEFF -> true
    else -> false
}

private fun Char.isUnicodeSpace(): Boolean = when (code) {
    0x0020, 0x00A0, 0x1680, in 0x2000..0x200A, 0x202F, 0x205F, 0x3000 -> true
    else -> false
}

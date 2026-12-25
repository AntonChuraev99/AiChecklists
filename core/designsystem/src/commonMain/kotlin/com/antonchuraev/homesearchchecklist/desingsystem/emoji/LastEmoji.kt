package com.antonchuraev.homesearchchecklist.desingsystem.emoji

/**
 * The last emoji of [text] as one whole grapheme (skin tone, variation selector, keycap, flag and ZWJ
 * sequences stay together), or null when the text has none.
 */
fun lastEmoji(text: String): String? {
    var last: String? = null
    var i = 0
    while (i < text.length) {
        val end = emojiEnd(text, i)
        if (end == null) {
            i += charCount(codePointAt(text, i))
        } else {
            last = text.substring(i, end)
            i = end
        }
    }
    return last
}

/** End of the emoji grapheme that starts at [start], or null when none starts there. */
private fun emojiEnd(text: String, start: Int): Int? {
    val cp = codePointAt(text, start)
    var i = start + charCount(cp)
    fun peek(): Int = if (i < text.length) codePointAt(text, i) else -1

    // A flag is a pair of regional indicators; a lone one is not an emoji.
    if (cp in RegionalIndicators) return if (peek() in RegionalIndicators) i + charCount(peek()) else null

    val emoji = isEmojiBaseCodePoint(cp) ||
        cp == 0x203C || cp == 0x2049 || cp == 0x3030 || cp in 0x2934..0x2935 ||
        // Anything non-ASCII that asks for emoji presentation.
        (cp > 0x7F && peek() == 0xFE0F) ||
        // Keycap: digit, # or *, optional selector, the enclosing keycap.
        ((cp == '#'.code || cp == '*'.code || cp in '0'.code..'9'.code) &&
            (peek() == 0x20E3 || (peek() == 0xFE0F && text.getOrNull(i + 1)?.code == 0x20E3)))
    if (!emoji) return null

    while (true) {
        val next = peek()
        when {
            next == 0xFE0F || next == 0x20E3 || next in 0x1F3FB..0x1F3FF || next in 0xE0020..0xE007F ->
                i += charCount(next)
            next == 0x200D && i + 1 < text.length -> i += 1 + charCount(codePointAt(text, i + 1))
            else -> return i
        }
    }
}

private val RegionalIndicators = 0x1F1E6..0x1F1FF

private fun codePointAt(text: String, index: Int): Int {
    val high = text[index]
    val low = text.getOrNull(index + 1)
    return if (high.isHighSurrogate() && low != null && low.isLowSurrogate()) {
        ((high.code - 0xD800) shl 10) + (low.code - 0xDC00) + 0x10000
    } else {
        high.code
    }
}

private fun charCount(codePoint: Int): Int = if (codePoint > 0xFFFF) 2 else 1

private fun isEmojiBaseCodePoint(cp: Int): Boolean =
    cp in 0x1F000..0x1FFFF ||
        cp in 0x2600..0x27BF ||
        cp in 0x2300..0x23FF ||
        cp in 0x2B00..0x2BFF ||
        cp == 0x303D ||
        cp in 0x3297..0x3299 ||
        cp == 0x00A9 ||
        cp == 0x00AE ||
        cp == 0x2122 ||
        cp == 0x2139 ||
        cp in 0x2194..0x2199 ||
        cp in 0x21A9..0x21AA ||
        cp == 0x231A ||
        cp == 0x231B ||
        cp == 0x24C2 ||
        cp in 0x25AA..0x25AB ||
        cp == 0x25B6 ||
        cp == 0x25C0 ||
        cp in 0x25FB..0x25FE

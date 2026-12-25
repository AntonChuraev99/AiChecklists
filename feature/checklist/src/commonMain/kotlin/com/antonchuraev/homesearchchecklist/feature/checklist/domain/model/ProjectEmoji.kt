package com.antonchuraev.homesearchchecklist.feature.checklist.domain.model

private const val ZERO_WIDTH_JOINER = 0x200D
private const val COMBINING_KEYCAP = 0x20E3
private const val SUPPLEMENTARY_START = 0x10000
private const val HIGH_SURROGATE_START = 0xD800
private const val LOW_SURROGATE_START = 0xDC00
private const val SURROGATE_BITS = 10

private val VARIATION_SELECTORS = 0xFE00..0xFE0F
private val SKIN_TONES = 0x1F3FB..0x1F3FF
private val TAG_CHARACTERS = 0xE0020..0xE007F
private val REGIONAL_INDICATORS = 0x1F1E6..0x1F1FF

/**
 * What is stored for the emoji the user picked: the first user-perceived character of [raw] without
 * the spaces around it, or null when nothing is left.
 *
 * A family, a flag, a keycap or a skin tone is several code points drawn as one sign, so cutting by
 * `Char` or by code point would break it. Kotlin has no common grapheme iterator; this covers the
 * sequences an emoji keyboard can produce, not the whole of UAX #29.
 */
fun normalizeProjectEmoji(raw: String?): String? {
    val text = raw?.trim().orEmpty()
    return if (text.isEmpty()) null else text.substring(0, firstGraphemeEnd(text))
}

private fun firstGraphemeEnd(text: String): Int {
    val first = codePointAt(text, 0)
    var end = charCount(first)
    if (first in REGIONAL_INDICATORS && end < text.length) {
        val second = codePointAt(text, end)
        if (second in REGIONAL_INDICATORS) end += charCount(second)
    }
    while (end < text.length) {
        val next = codePointAt(text, end)
        end += when {
            extendsGrapheme(next) -> charCount(next)
            // A joiner glues the next sign on; one with nothing after it is dropped.
            next == ZERO_WIDTH_JOINER && end + 1 < text.length -> 1 + charCount(codePointAt(text, end + 1))
            else -> return end
        }
    }
    return end
}

private fun extendsGrapheme(codePoint: Int): Boolean =
    codePoint in VARIATION_SELECTORS ||
        codePoint == COMBINING_KEYCAP ||
        codePoint in SKIN_TONES ||
        codePoint in TAG_CHARACTERS ||
        (codePoint < SUPPLEMENTARY_START && codePoint.toChar().category in COMBINING_MARKS)

private val COMBINING_MARKS = setOf(
    CharCategory.NON_SPACING_MARK,
    CharCategory.COMBINING_SPACING_MARK,
    CharCategory.ENCLOSING_MARK,
)

private fun charCount(codePoint: Int): Int = if (codePoint >= SUPPLEMENTARY_START) 2 else 1

private fun codePointAt(text: String, index: Int): Int {
    val high = text[index]
    val low = text.getOrNull(index + 1)
    if (!high.isHighSurrogate() || low == null || !low.isLowSurrogate()) return high.code
    return SUPPLEMENTARY_START +
        ((high.code - HIGH_SURROGATE_START) shl SURROGATE_BITS) +
        (low.code - LOW_SURROGATE_START)
}

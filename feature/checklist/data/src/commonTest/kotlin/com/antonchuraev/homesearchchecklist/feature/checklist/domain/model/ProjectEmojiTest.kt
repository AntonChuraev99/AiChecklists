package com.antonchuraev.homesearchchecklist.feature.checklist.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals

class ProjectEmojiTest {

    @Test
    fun blankIsNotChosen_andSpacesAroundAreDropped() {
        assertEquals(null, normalizeProjectEmoji(null))
        assertEquals(null, normalizeProjectEmoji("  \n"))
        assertEquals("🧳", normalizeProjectEmoji(" 🧳 "))
    }

    @Test
    fun oneSignIsKeptWhole_andEverythingAfterItIsCut() {
        val signs = mapOf(
            "surrogate pair" to "🧳",
            "variation selector" to "\u2764\uFE0F",
            "skin tone" to "\uD83D\uDC4D\uD83C\uDFFD",
            "family joined with ZWJ" to "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67\u200D\uD83D\uDC66",
            "ZWJ with selectors" to "\uD83C\uDFF3\uFE0F\u200D\uD83C\uDF08",
            "country flag" to "\uD83C\uDDEE\uD83C\uDDF3",
            "tag flag (Scotland)" to
                "\uD83C\uDFF4\uDB40\uDC67\uDB40\uDC62\uDB40\uDC73\uDB40\uDC63\uDB40\uDC74\uDB40\uDC7F",
            "keycap" to "1\uFE0F\u20E3",
            "letter" to "a",
        )
        for ((name, sign) in signs) {
            assertEquals(sign, normalizeProjectEmoji(sign), name)
            assertEquals(sign, normalizeProjectEmoji("$sign🏠"), "$name, then a second emoji")
        }
        assertEquals("\uD83C\uDDEE\uD83C\uDDF3", normalizeProjectEmoji("\uD83C\uDDEE\uD83C\uDDF3\uD83C\uDDF7\uD83C\uDDFA"), "two flags in a row")
        assertEquals("🧳", normalizeProjectEmoji("🧳\u200D"), "a joiner with nothing to join")
    }
}

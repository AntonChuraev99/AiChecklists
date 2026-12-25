package com.antonchuraev.homesearchchecklist.feature.home.presentation.components

import kotlin.test.Test
import kotlin.test.assertEquals

/** Where a task's name is cut when it does not fit ([cutAtWord]). */
class CutAtWordTest {

    /** Room for [room] characters, "…" and [tail] included. */
    private fun cut(text: String, room: Int, tail: String = "") = cutAtWord(text, room) { it.length + tail.length <= room }

    @Test
    fun endsWithAWholeWord() {
        assertEquals("Купить подарок…", cut("Купить подарок маме на день рождения", 19))
        assertEquals("Buy the…", cut("Buy the gift for mum", 10))
        // Exactly at the end of a word: that word stays.
        assertEquals("Buy a gift…", cut("Buy a gift for mum", 11))
    }

    @Test
    fun noShortWordIsLeftHanging() {
        assertEquals("Забрать посылку…", cut("Забрать посылку из почтового отделения", 22))
        assertEquals("Buy…", cut("Buy a gift for mum", 9))
        assertEquals("Buy 10…", cut("Buy 10 candles for the cake", 10))
    }

    @Test
    fun leavesRoomForTheTail() {
        assertEquals("Купить подарок…", cut("Купить подарок маме", 22, tail = ", 20:00"))
        assertEquals("Купить…", cut("Купить подарок маме", 21, tail = ", 20:00"))
    }

    @Test
    fun noCommaBeforeTheDots() {
        assertEquals("Milk, eggs…", cut("Milk, eggs, bread and butter", 14))
    }

    @Test
    fun aLongLinkIsCutInside() {
        assertEquals("https://exam…", cut("https://example.com/a-long-path", 13))
        assertEquals("See https://ex…", cut("See https://example.com/a-long-path", 15))
    }

    @Test
    fun hindiKeepsItsVowelSigns() {
        assertEquals("माँ को…", cut("माँ को कॉल करना", 9))
    }
}

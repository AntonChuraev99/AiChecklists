package com.antonchuraev.homesearchchecklist.feature.home.presentation.detail

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DetailListLayoutTest {

    @Test
    fun card_withoutCompletedRows_isOnlyTheOpenRows() {
        assertEquals(3, DetailCard(openRows = 3, completedRows = 0, completedExpanded = true).size)
        assertEquals(0, DetailCard(openRows = 0, completedRows = 0, completedExpanded = false).size)
    }

    @Test
    fun card_collapsed_endsWithTheToggle() {
        val card = DetailCard(openRows = 3, completedRows = 2, completedExpanded = false)
        assertEquals(4, card.size)
        assertEquals(card.size - 1, card.toggleIndex)
    }

    @Test
    fun card_expanded_putsCompletedRowsUnderTheToggle() {
        val card = DetailCard(openRows = 3, completedRows = 2, completedExpanded = true)
        assertEquals(6, card.size)
        assertEquals(3, card.toggleIndex)
        assertEquals(listOf(4, 5), listOf(card.completedIndex(0), card.completedIndex(1)))
    }

    @Test
    fun card_everythingDone_startsWithTheToggle() {
        val card = DetailCard(openRows = 0, completedRows = 2, completedExpanded = true)
        assertEquals(0, card.toggleIndex)
        assertEquals(3, card.size)
    }

    @Test
    fun itemIndex_countsTheItemsAboveTheRowsAndTheToggle() {
        val open = listOf("a", "b")
        val done = listOf("c", "d")
        assertEquals(2, detailItemIndex("b", open, done, leadingItems = 1))
        assertEquals(3, detailItemIndex("b", open, done, leadingItems = 2))
        assertEquals(5, detailItemIndex("d", open, done, leadingItems = 1))
        assertEquals(2, detailItemIndex("c", emptyList(), done, leadingItems = 1))
    }

    @Test
    fun itemIndex_ofAnUnknownItem_isNull() {
        assertNull(detailItemIndex("x", listOf("a"), listOf("b"), leadingItems = 1))
    }
}

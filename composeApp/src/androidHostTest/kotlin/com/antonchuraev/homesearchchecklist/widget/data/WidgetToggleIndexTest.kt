package com.antonchuraev.homesearchchecklist.widget.data

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Which item a launcher tick hits. A desk widget row addresses its item by id; when that id is gone
 * (deleted or moved on another device) the tick must hit NOTHING — falling back to the row's index
 * would tick whichever item now sits there.
 */
class WidgetToggleIndexTest {

    private val b = ChecklistFillItem(text = "B", checked = false)
    private val c = ChecklistFillItem(text = "C", checked = false)
    private val items = listOf(b, c)

    @Test
    fun unresolvedItemIdHitsNothing_evenWithAValidIndex() {
        // The row was drawn for item "A" at index 0; A was deleted, so B now sits at index 0.
        assertNull(resolveToggleIndex(items, itemId = "item-A-gone", itemIndex = 0))
    }

    @Test
    fun resolvedItemIdWinsOverAStaleIndex() {
        assertEquals(1, resolveToggleIndex(items, itemId = c.id, itemIndex = 0))
    }

    @Test
    fun withoutAnItemIdTheIndexIsUsed_classicWidget() {
        assertEquals(0, resolveToggleIndex(items, itemId = null, itemIndex = 0))
        assertNull(resolveToggleIndex(items, itemId = null, itemIndex = 2))
        assertNull(resolveToggleIndex(items, itemId = null, itemIndex = -1))
    }
}

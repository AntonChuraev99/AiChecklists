package com.antonchuraev.homesearchchecklist.feature.analyze.presentation.preview

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistNodeType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class ReviewRulesTest {

    private fun project(id: Long, name: String, vararg items: ChecklistItem) =
        Checklist(id = id, name = name, items = items.toList())

    @Test
    fun matchKey_ignoresCaseSpacesAndPunctuation() {
        assertEquals(matchKey("Oat milk"), matchKey("  oat-milk! "))
        assertEquals(matchKey("Молоко, 2 шт."), matchKey("молоко 2 шт"))
    }

    @Test
    fun matchKey_keepsWhatChangesTheMeaning() {
        assertNotEquals(matchKey("Flour 1.5 kg"), matchKey("Flour 15 kg"))
        // Differ only in a vowel sign: "day" and "poor".
        assertNotEquals(matchKey("दिन"), matchKey("दीन"))
        assertNotEquals(matchKey("???"), matchKey("!!!"))
    }

    @Test
    fun projectNamed_onlyAnExactUnambiguousName() {
        val groceries = project(1, "Groceries")
        val trip = project(2, "Trip to Rome")
        assertEquals(groceries, projectNamed("groceries ", listOf(groceries, trip)))
        assertNull(projectNamed("Trip", listOf(groceries, trip)))
        assertNull(projectNamed("Groceries", listOf(groceries, project(3, "GROCERIES"))))
        assertNull(projectNamed("  ", listOf(groceries)))
    }

    @Test
    fun openItemKeys_doneItemsAndFoldersDoNotCount() {
        val folder = ChecklistItem(text = "Dairy", type = ChecklistNodeType.FOLDER)
        val milk = ChecklistItem(text = "Oat milk")
        val bread = ChecklistItem(text = "Bread")
        val fill = ChecklistFill(
            checklistId = 1,
            name = "",
            items = listOf(
                ChecklistFillItem(text = "Dairy", checked = false, templateItemId = folder.id),
                ChecklistFillItem(text = "Oat milk", checked = false, templateItemId = milk.id),
                ChecklistFillItem(text = "Bread", checked = true, templateItemId = bread.id),
            ),
        )
        assertEquals(setOf(matchKey("Oat milk")), openItemKeys(project(1, "Groceries", folder, milk, bread), fill))
    }

    @Test
    fun reviewRows_duplicatesAreOffUntilTheUserSaysOtherwise() {
        val keys = setOf(matchKey("oat milk"))
        val texts = listOf("Oat milk", "Eggs", "Bread")
        assertEquals(listOf(false, true, true), reviewRows(texts, emptyList(), keys).map { it.included })
        assertEquals(listOf(true, false, false), reviewRows(texts, emptyList(), keys).map { it.alreadyThere })
        assertEquals(listOf(true, true, false), reviewRows(texts, listOf(true, null, false), keys).map { it.included })
    }

    @Test
    fun roomFor_countsItemsNotFoldersAndNeverGoesBelowZero() {
        val folder = ChecklistItem(text = "Dairy", type = ChecklistNodeType.FOLDER)
        val groceries = project(1, "Groceries", folder, ChecklistItem(text = "a"), ChecklistItem(text = "b"))
        assertEquals(1, roomFor(groceries, 3))
        assertEquals(0, roomFor(groceries, 1))
        assertEquals(100, roomFor(null, 100))
    }
}

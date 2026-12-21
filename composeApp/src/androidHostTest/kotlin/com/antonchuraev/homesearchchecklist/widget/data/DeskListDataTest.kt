package com.antonchuraev.homesearchchecklist.widget.data

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistNodeType
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.widget.desk.DeskOpenItems
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals

/** A folder is a place, not a thing to do: the launcher counts a list as the app's own tile does. */
class DeskListDataTest {

    private val folder = ChecklistItem(text = "Kitchen", type = ChecklistNodeType.FOLDER)
    private val things = List(9) { ChecklistItem(text = "Thing $it", parentId = folder.id) }
    private val checklist = Checklist(id = 6L, name = "Move", items = listOf(folder) + things)

    private fun fill(done: Int) = ChecklistFill(
        id = 9L,
        checklistId = 6L,
        name = "Default",
        isDefault = true,
        items = checklist.items.mapIndexed { i, item -> ChecklistFillItem(text = item.text, checked = i in 1..done, templateItemId = item.id) },
    )

    private fun ChecklistWidgetData.next() = DeskOpenItems(this, nowMillis = 0L, TimeZone.UTC).tasks.firstOrNull()?.item?.text

    @Test
    fun aFolderIsNeitherCountedNorOfferedNext() {
        val data = deskListData(checklist, fill(done = 6))
        assertEquals("6/9", data.progressText)
        assertEquals("Thing 6", data.next())
    }

    @Test
    fun theListPickerPromisesWhatTheWidgetShows() {
        assertEquals(9, pickerItemCount(checklist, DeskTileKind.Checklist))
        assertEquals(10, pickerItemCount(checklist, null), "the classic widget lists the folder too")
    }

    @Test
    fun aListWithAFolderCanBeFinished() {
        val data = deskListData(checklist, fill(done = 9))
        assertEquals("9/9", data.progressText)
        assertEquals(null, data.next())
    }

    @Test
    fun theTemplateStandsInForAMissingFillWithoutItsFolders() {
        val data = deskListData(checklist, null)
        assertEquals("0/9", data.progressText)
        assertEquals("Thing 0", data.next())
        assertEquals(null, data.fillId)
    }
}

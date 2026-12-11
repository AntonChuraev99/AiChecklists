package com.antonchuraev.homesearchchecklist.feature.aichat.impl.preview

import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatAttachment
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChoiceKind
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.RowEmphasis
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.RowKind
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ToolCall
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The typed preview is the Compose-free WHAT of a pending action — the web reads it 1:1 into
 * `ChoiceObjectRowDto`. These pin the header tile ([ChoiceKind]) and the rows per tool call, so the
 * Android chat (which renders the same preview) and the web cannot drift apart.
 *
 * [ChoiceKind.Batch] and [ChoiceKind.PickList] are not a property of a single tool call — the session
 * sets them on the agent plan and the which-list picker; they are pinned in ChatSessionControllerTest.
 */
class ToolCallPreviewTest {

    private fun row(kind: RowKind, emphasis: RowEmphasis, value: PreviewValue) = PreviewRow(kind, emphasis, value)
    private fun text(s: String) = PreviewValue.Text(s)

    @Test
    fun addItem_kindAddItems_itemPrimary_destinationDetail() {
        val preview = ToolCall.AddItem(checklistHint = "Shopping", itemText = "milk").toPreview()
        assertEquals(ChoiceKind.AddItems, preview.kind)
        assertEquals(
            listOf(
                row(RowKind.Item, RowEmphasis.Primary, text("milk")),
                row(RowKind.Destination, RowEmphasis.Detail, text("Shopping")),
            ),
            preview.rows,
        )
    }

    @Test
    fun addItem_withoutHint_hasNoDestinationRow() {
        val preview = ToolCall.AddItem(checklistHint = null, itemText = "milk").toPreview()
        assertEquals(listOf(row(RowKind.Item, RowEmphasis.Primary, text("milk"))), preview.rows)
        val blank = ToolCall.AddItem(checklistHint = "  ", itemText = "milk").toPreview()
        assertTrue(blank.rows.none { it.kind == RowKind.Destination }, "a blank hint is absence, not an empty row")
    }

    @Test
    fun addItems_kindAddItems_oneItemRowPerText() {
        val preview = ToolCall.AddItems(checklistHint = "Trip", itemTexts = listOf("tent", "map")).toPreview()
        assertEquals(ChoiceKind.AddItems, preview.kind)
        assertEquals(
            listOf(
                row(RowKind.Item, RowEmphasis.Primary, text("tent")),
                row(RowKind.Item, RowEmphasis.Primary, text("map")),
                row(RowKind.Destination, RowEmphasis.Detail, text("Trip")),
            ),
            preview.rows,
        )
    }

    @Test
    fun createChecklist_kindCreateChecklist_namePrimary_itemsAsDetailPreview() {
        val preview = ToolCall.CreateChecklist(name = "Packing", initialItems = listOf("socks", "charger")).toPreview()
        assertEquals(ChoiceKind.CreateChecklist, preview.kind)
        assertEquals(
            listOf(
                row(RowKind.Name, RowEmphasis.Primary, text("Packing")),
                row(RowKind.Preview, RowEmphasis.Detail, text("socks")),
                row(RowKind.Preview, RowEmphasis.Detail, text("charger")),
            ),
            preview.rows,
        )
    }

    @Test
    fun createFromAttachment_kindCreateChecklist_severalFilesAreACount() {
        val files = listOf(attachment("a.pdf"), attachment("b.jpg"))
        val preview = ToolCall.CreateChecklistFromAttachment(files).toPreview()
        assertEquals(ChoiceKind.CreateChecklist, preview.kind)
        assertEquals(listOf(row(RowKind.File, RowEmphasis.Primary, PreviewValue.Files(2, null))), preview.rows)
    }

    @Test
    fun setItemReminder_kindReminder_timeIsAccentEpoch() {
        val at = 1_800_000_000_000L
        val preview = ToolCall.SetItemReminder(checklistHint = "Work", itemText = "call", at = at).toPreview()
        assertEquals(ChoiceKind.Reminder, preview.kind)
        assertEquals(
            listOf(
                row(RowKind.Item, RowEmphasis.Primary, text("call")),
                row(RowKind.Destination, RowEmphasis.Detail, text("Work")),
                row(RowKind.Time, RowEmphasis.Accent, PreviewValue.DateTime(at)),
            ),
            preview.rows,
        )
    }

    @Test
    fun moveAllReminders_kindReminder_dayRangeFromStartToTarget() {
        val preview = ToolCall.MoveAllReminders(fromDayStartMs = 100L, fromDayEndMs = 199L, toDayStartMs = 300L).toPreview()
        assertEquals(ChoiceKind.Reminder, preview.kind)
        assertEquals(
            listOf(row(RowKind.DateRange, RowEmphasis.Primary, PreviewValue.DayRange(100L, 300L))),
            preview.rows,
        )
    }

    @Test
    fun deleteItem_kindDelete_objectIsDanger_destinationNeutral() {
        val preview = ToolCall.DeleteItem(checklistHint = "Shopping", itemText = "milk").toPreview()
        assertEquals(ChoiceKind.Delete, preview.kind)
        assertEquals(
            listOf(
                row(RowKind.Item, RowEmphasis.Danger, text("milk")),
                row(RowKind.Destination, RowEmphasis.Detail, text("Shopping")),
            ),
            preview.rows,
        )
    }

    @Test
    fun clearCompleted_kindDelete_noRows() {
        val preview = ToolCall.ClearCompleted(checklistHint = "Shopping").toPreview()
        assertEquals(ChoiceKind.Delete, preview.kind)
        assertTrue(preview.rows.isEmpty())
    }

    @Test
    fun moveItem_kindMove_destinationIsAccent() {
        val preview = ToolCall.MoveItem(itemText = "milk", toChecklistHint = "Groceries").toPreview()
        assertEquals(ChoiceKind.Move, preview.kind)
        assertEquals(
            listOf(
                row(RowKind.Item, RowEmphasis.Primary, text("milk")),
                row(RowKind.Destination, RowEmphasis.Accent, text("Groceries")),
            ),
            preview.rows,
        )
    }

    @Test
    fun attachToItem_noTile_singleFileNamed_itemDetail() {
        val preview = ToolCall.AttachToItem(
            checklistHint = "Docs",
            itemText = "passport",
            attachments = listOf(attachment("scan.png")),
        ).toPreview()
        assertNull(preview.kind)
        assertEquals(
            listOf(
                row(RowKind.File, RowEmphasis.Primary, PreviewValue.Files(1, "scan.png")),
                row(RowKind.Item, RowEmphasis.Detail, text("passport")),
                row(RowKind.Destination, RowEmphasis.Detail, text("Docs")),
            ),
            preview.rows,
        )
    }

    @Test
    fun completeItem_noTile_itemAndDestination() {
        val preview = ToolCall.CompleteItem(checklistHint = "Shopping", itemText = "milk").toPreview()
        assertNull(preview.kind)
        assertEquals(2, preview.rows.size)
    }

    @Test
    fun readOnlyAndRename_noTileNoRows() {
        listOf(
            ToolCall.FindItemsQuery("milk"),
            ToolCall.ReadChecklist("Shopping"),
            ToolCall.RenameChecklist(checklistHint = "Shopping", newName = "Groceries"),
        ).forEach { call ->
            val preview = call.toPreview()
            assertNull(preview.kind, "$call has no tile")
            assertTrue(preview.rows.isEmpty(), "$call has no rows")
        }
    }

    private fun attachment(name: String) = ChatAttachment(sourcePath = "/tmp/$name", mimeType = "application/octet-stream", fileName = name)
}

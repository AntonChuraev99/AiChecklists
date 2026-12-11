package com.antonchuraev.homesearchchecklist.feature.aichat.impl.preview

import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatAttachment
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChoiceKind
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.RowEmphasis
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.RowKind
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ToolCall
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.choiceKind

/**
 * The typed WHAT of a pending tool-call action — the D2 object rows as data, before any word or
 * date is localized.
 *
 * Built by [toPreview] on the execution path (Compose-free, every platform). Rendering to text is
 * the presentation's job: Android formats it in the chat session through its formatter and copy
 * ports, the React web app maps it 1:1 onto `ChoiceObjectRowDto` (`value` / `at` / `until` / `count`).
 *
 * @property kind The header type tile of the choice block; null where the design has none.
 * @property rows One row per entity the call carries — an entity it does not carry has NO row.
 */
data class ToolCallPreview(
    val kind: ChoiceKind?,
    val rows: List<PreviewRow>,
)

/** One typed object row. */
data class PreviewRow(
    val kind: RowKind,
    val emphasis: RowEmphasis,
    val value: PreviewValue,
)

/** The value of a [PreviewRow] as data: text is user data, dates are epoch ms, counts are numbers. */
sealed interface PreviewValue {
    /** User data shown verbatim (item, list or checklist name). */
    data class Text(val text: String) : PreviewValue

    /** Attached files: one file is named, several are a localized "N files". */
    data class Files(val count: Int, val singleName: String?) : PreviewValue

    /** A reminder moment. */
    data class DateTime(val epochMs: Long) : PreviewValue

    /** A day-to-day move ("Mon 20 – Tue 21"). */
    data class DayRange(val fromEpochMs: Long, val toEpochMs: Long) : PreviewValue
}

/**
 * The typed preview of this tool call. Mirrors the D2 object-row rules one-for-one:
 *  - the object of a delete is [RowEmphasis.Danger]; its destination stays neutral;
 *  - a reminder time is [RowEmphasis.Accent], never Detail (a silent 3 a.m. alarm is the surprise
 *    the block exists to prevent);
 *  - MoveAllReminders carries no count, so no count row is guessed;
 *  - ClearCompleted / read-only / rename produce no rows (the which-list prompt carries the question).
 */
fun ToolCall.toPreview(): ToolCallPreview = ToolCallPreview(kind = choiceKind(), rows = previewRows())

private fun ToolCall.previewRows(): List<PreviewRow> = when (this) {
    is ToolCall.AddItem -> buildList {
        add(itemRow(itemText))
        addDestination(checklistHint)
    }

    is ToolCall.AddItems -> buildList {
        itemTexts.forEach { add(itemRow(it)) }
        addDestination(checklistHint)
    }

    is ToolCall.DeleteItem -> buildList {
        add(itemRow(itemText, RowEmphasis.Danger))
        addDestination(checklistHint)
    }

    is ToolCall.CompleteItem -> buildList {
        add(itemRow(itemText))
        addDestination(checklistHint)
    }

    is ToolCall.SetItemReminder -> buildList {
        add(itemRow(itemText))
        addDestination(checklistHint)
        add(PreviewRow(RowKind.Time, RowEmphasis.Accent, PreviewValue.DateTime(at)))
    }

    is ToolCall.CreateChecklist -> buildList {
        add(PreviewRow(RowKind.Name, RowEmphasis.Primary, PreviewValue.Text(name)))
        initialItems.forEach { add(PreviewRow(RowKind.Preview, RowEmphasis.Detail, PreviewValue.Text(it))) }
    }

    is ToolCall.MoveAllReminders -> listOf(
        PreviewRow(RowKind.DateRange, RowEmphasis.Primary, PreviewValue.DayRange(fromDayStartMs, toDayStartMs)),
    )

    is ToolCall.AttachToItem -> buildList {
        add(fileRow(attachments))
        add(itemRow(itemText, RowEmphasis.Detail))
        addDestination(checklistHint)
    }

    is ToolCall.CreateChecklistFromAttachment -> listOf(fileRow(attachments))

    // The destination of a move is the decision being approved → Accent, not Detail.
    is ToolCall.MoveItem -> listOf(
        itemRow(itemText),
        PreviewRow(RowKind.Destination, RowEmphasis.Accent, PreviewValue.Text(toChecklistHint)),
    )

    is ToolCall.ClearCompleted,
    is ToolCall.FindItemsQuery,
    is ToolCall.ReadChecklist,
    is ToolCall.RenameChecklist -> emptyList()
}

private fun itemRow(text: String, emphasis: RowEmphasis = RowEmphasis.Primary) =
    PreviewRow(RowKind.Item, emphasis, PreviewValue.Text(text))

/** The destination row, or nothing when the command named no list (absence, not ""). */
private fun MutableList<PreviewRow>.addDestination(hint: String?) {
    if (hint.isNullOrBlank()) return
    add(PreviewRow(RowKind.Destination, RowEmphasis.Detail, PreviewValue.Text(hint)))
}

private fun fileRow(attachments: List<ChatAttachment>): PreviewRow {
    val single = attachments.singleOrNull()?.fileName
    return PreviewRow(RowKind.File, RowEmphasis.Primary, PreviewValue.Files(attachments.size, single))
}

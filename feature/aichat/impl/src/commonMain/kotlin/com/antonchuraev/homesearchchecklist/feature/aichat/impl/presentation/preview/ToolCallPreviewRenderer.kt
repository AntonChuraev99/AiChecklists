package com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.preview

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.chat_plan_add
import aichecklists.core.designsystem.generated.resources.chat_plan_add_to
import aichecklists.core.designsystem.generated.resources.chat_plan_attach
import aichecklists.core.designsystem.generated.resources.chat_plan_attach_in
import aichecklists.core.designsystem.generated.resources.chat_plan_clear
import aichecklists.core.designsystem.generated.resources.chat_plan_clear_in
import aichecklists.core.designsystem.generated.resources.chat_plan_complete
import aichecklists.core.designsystem.generated.resources.chat_plan_complete_in
import aichecklists.core.designsystem.generated.resources.chat_plan_create
import aichecklists.core.designsystem.generated.resources.chat_plan_create_from_file
import aichecklists.core.designsystem.generated.resources.chat_plan_create_with
import aichecklists.core.designsystem.generated.resources.chat_plan_delete
import aichecklists.core.designsystem.generated.resources.chat_plan_delete_from
import aichecklists.core.designsystem.generated.resources.chat_plan_move
import aichecklists.core.designsystem.generated.resources.chat_plan_move_reminders
import aichecklists.core.designsystem.generated.resources.chat_plan_quoted
import aichecklists.core.designsystem.generated.resources.chat_plan_remind
import aichecklists.core.designsystem.generated.resources.chat_plan_remind_in
import aichecklists.core.designsystem.generated.resources.chat_plan_rename
import aichecklists.core.designsystem.generated.resources.chat_preview_files_count
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ToolCall
import com.antonchuraev.homesearchchecklist.feature.aichat.api.format.ChatDateFormatter
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString

/**
 * The Android (Compose Resources) implementation of the [ToolCallPreviewRenderer] port declared in
 * `:feature:aichat:data`: one line of the assistant's plan, a sentence that starts with its verb
 * ("Add “Milk” to “Groceries”"). Everything here is user-facing and comes from Compose Resources.
 */
internal class ToolCallPreviewRendererImpl(
    private val dateFormatter: ChatDateFormatter,
) : ToolCallPreviewRenderer {

    override suspend fun render(toolCall: ToolCall): String = when (toolCall) {
        is ToolCall.AddItem -> line(Res.string.chat_plan_add, Res.string.chat_plan_add_to, quoted(toolCall.itemText), toolCall.checklistHint)

        is ToolCall.AddItems ->
            line(Res.string.chat_plan_add, Res.string.chat_plan_add_to, quoted(toolCall.itemTexts), toolCall.checklistHint)

        is ToolCall.DeleteItem ->
            line(Res.string.chat_plan_delete, Res.string.chat_plan_delete_from, quoted(toolCall.itemText), toolCall.checklistHint)

        is ToolCall.CompleteItem ->
            line(Res.string.chat_plan_complete, Res.string.chat_plan_complete_in, quoted(toolCall.itemText), toolCall.checklistHint)

        is ToolCall.CreateChecklist ->
            if (toolCall.initialItems.isEmpty()) {
                previewString(Res.string.chat_plan_create, quoted(toolCall.name))
            } else {
                previewString(Res.string.chat_plan_create_with, quoted(toolCall.name), toolCall.initialItems.joinToString(", "))
            }

        // The date starts a line of its own: it is a phrase by itself ("Monday, July 20 at 09:00").
        is ToolCall.SetItemReminder ->
            line(Res.string.chat_plan_remind, Res.string.chat_plan_remind_in, quoted(toolCall.itemText), toolCall.checklistHint) +
                "\n" + dateFormatter.formatDateTime(toolCall.at)

        is ToolCall.MoveAllReminders -> previewString(
            Res.string.chat_plan_move_reminders,
            dateFormatter.formatDay(toolCall.fromDayStartMs),
            dateFormatter.formatDay(toolCall.toDayStartMs),
        )

        // FindItemsQuery renders inline (no preview card), this is a safety fallback
        is ToolCall.FindItemsQuery -> ""

        is ToolCall.CreateChecklistFromAttachment -> previewString(
            Res.string.chat_plan_create_from_file,
            fileLabel(toolCall.attachments.size, toolCall.attachments.firstOrNull()?.fileName),
        )

        is ToolCall.AttachToItem -> {
            val file = fileLabel(toolCall.attachments.size, toolCall.attachments.firstOrNull()?.fileName)
            val item = quoted(toolCall.itemText)
            val hint = toolCall.checklistHint
            if (hint == null) {
                previewString(Res.string.chat_plan_attach, file, item)
            } else {
                previewString(Res.string.chat_plan_attach_in, file, item, quoted(hint))
            }
        }

        // ReadChecklist is agent-only read operation — never shown as a preview card
        is ToolCall.ReadChecklist -> ""

        is ToolCall.RenameChecklist ->
            previewString(Res.string.chat_plan_rename, quoted(toolCall.checklistHint), quoted(toolCall.newName))

        // The DESTINATION is what the user is approving; the source is the screen they are on.
        is ToolCall.MoveItem ->
            previewString(Res.string.chat_plan_move, quoted(toolCall.itemText), quoted(toolCall.toChecklistHint))

        is ToolCall.ClearCompleted -> {
            val hint = toolCall.checklistHint
            if (hint == null) previewString(Res.string.chat_plan_clear) else previewString(Res.string.chat_plan_clear_in, quoted(hint))
        }
    }

    /** [plain] without a list, [inList] when the call names one. */
    private suspend fun line(plain: StringResource, inList: StringResource, what: String, hint: String?): String =
        if (hint == null) previewString(plain, what) else previewString(inList, what, quoted(hint))

    private suspend fun quoted(text: String): String = previewString(Res.string.chat_plan_quoted, text)

    private suspend fun quoted(texts: List<String>): String = texts.map { quoted(it) }.joinToString(", ")

    /** One file → its name; several → a localized "N files". */
    private suspend fun fileLabel(count: Int, firstFileName: String?): String =
        if (count == 1 && firstFileName != null) {
            firstFileName
        } else {
            previewString(Res.string.chat_preview_files_count, count.toString())
        }

    /**
     * Resolves a preview string, degrading to the bare arguments if the resource cannot be
     * resolved — never throwing.
     *
     * This line is the OBJECT of a confirmation question: if it blows up, the exception unwinds
     * into handleSend's catch-all and the user gets a generic error instead of their action —
     * i.e. exactly the class of bug D1 exists to kill (a question the user cannot answer). Losing
     * the punctuation ("• Milk Shopping") is a bad day; losing the turn is a broken feature.
     *
     * It also keeps the renderer usable from the plain unit-test host, where Compose Resources
     * throw "Resources.getSystem not mocked" — same environment caveat that [choiceString] in
     * ChatViewModel documents. Locale-correct output is asserted on the Android host test, where
     * resources actually resolve.
     */
    private suspend fun previewString(res: StringResource, vararg args: String): String =
        runCatching { getString(res, *args) }.getOrElse { args.joinToString(" ") }
}

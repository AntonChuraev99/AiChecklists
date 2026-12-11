package com.antonchuraev.homesearchchecklist.shared.web

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ToolCall
import com.antonchuraev.homesearchchecklist.feature.aichat.api.format.ChatDateFormatter
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.preview.ToolCallPreviewRenderer
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.session.ChatCopy
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.session.ChatCopyKey
import com.antonchuraev.homesearchchecklist.shared.ports.StringsPort

// The chat's presentation ports on the web, all on the TypeScript [StringsPort] (the web i18n
// bundle generated from the same strings.xml, ADR §8). The keys are the `composeResources` string
// names, so Android (`ResChatCopy`, `ToolCallPreviewRendererImpl`, `ChatDateFormatterImpl`) and the
// web resolve the same entries. None of them throws: a port failure is logged and degrades to a
// stable non-blank token, the contract `ChatCopy` documents.

/** [ChatCopy] on [StringsPort]: `ChatCopyKey.resName` + positional args. */
internal class PortChatCopy(
    private val strings: StringsPort,
    private val logger: AppLogger,
) : ChatCopy {

    override suspend fun text(key: ChatCopyKey, vararg args: Any): String =
        strings.textOrFallback(key.resName, args.map { it.toString() }, logger)

    override suspend fun itemsCount(count: Int): String =
        runCatching { strings.plural(ITEMS_COUNT_PLURAL, count) }.getOrElse { e ->
            logger.error(TAG, "plural($ITEMS_COUNT_PLURAL, $count) failed: ${e.message}", e)
            count.toString()
        }

    private companion object {
        /** `Res.plurals.items_count` — the plural `ResChatCopy.itemsCount` reads. */
        const val ITEMS_COUNT_PLURAL = "items_count"
    }
}

/** [ChatDateFormatter] on [StringsPort] (the browser's `Intl` in the UI language). */
internal class PortChatDateFormatter(
    private val strings: StringsPort,
    private val logger: AppLogger,
) : ChatDateFormatter {

    override suspend fun formatDateTime(epochMs: Long): String =
        format("formatDateTime", epochMs) { strings.formatDateTime(it) }

    override suspend fun formatDay(epochMs: Long): String =
        format("formatDay", epochMs) { strings.formatDay(it) }

    private inline fun format(op: String, epochMs: Long, block: (Double) -> String): String =
        runCatching { block(epochMs.toDouble()) }.getOrElse { e ->
            logger.error(TAG, "$op($epochMs) failed: ${e.message}", e)
            FALLBACK
        }
}

/**
 * [ToolCallPreviewRenderer] on [StringsPort]: the agent-batch object line, the same text the Android
 * `ToolCallPreviewRendererImpl` (`:feature:aichat:impl`) builds from the same string entries. The
 * web renders the typed `ToolCallPreview` rows; this line is what the shared controller stores next
 * to them.
 */
internal class PortToolCallPreviewRenderer(
    private val strings: StringsPort,
    private val dateFormatter: ChatDateFormatter,
    private val logger: AppLogger,
) : ToolCallPreviewRenderer {

    override suspend fun render(toolCall: ToolCall): String = when (toolCall) {
        is ToolCall.AddItem -> buildString {
            append(bullet(toolCall.itemText))
            toolCall.checklistHint?.let { append(" $ARROW $it") }
        }
        is ToolCall.DeleteItem -> bullet(toolCall.itemText) + inListSuffix(toolCall.checklistHint)
        is ToolCall.CompleteItem -> bullet(toolCall.itemText) + inListSuffix(toolCall.checklistHint)
        is ToolCall.CreateChecklist -> buildString {
            append(toolCall.name)
            if (toolCall.initialItems.isNotEmpty()) {
                append("\n")
                append(toolCall.initialItems.joinToString("\n") { bullet(it) })
            }
        }
        is ToolCall.SetItemReminder -> buildString {
            append(bullet(toolCall.itemText))
            append(inListSuffix(toolCall.checklistHint))
            append(" $ARROW ${dateFormatter.formatDateTime(toolCall.at)}")
        }
        is ToolCall.MoveAllReminders ->
            "${dateFormatter.formatDay(toolCall.fromDayStartMs)} $ARROW ${dateFormatter.formatDay(toolCall.toDayStartMs)}"
        is ToolCall.FindItemsQuery -> ""
        is ToolCall.CreateChecklistFromAttachment ->
            text(
                "chat_preview_create_from_file",
                fileLabel(toolCall.attachments.size, toolCall.attachments.firstOrNull()?.fileName),
            )
        is ToolCall.AttachToItem ->
            text(
                "chat_preview_attach_to",
                fileLabel(toolCall.attachments.size, toolCall.attachments.firstOrNull()?.fileName),
                toolCall.itemText,
            ) + inListSuffix(toolCall.checklistHint)
        is ToolCall.AddItems -> buildString {
            append(toolCall.itemTexts.joinToString("\n") { bullet(it) })
            toolCall.checklistHint?.let { append("\n$ARROW $it") }
        }
        is ToolCall.ReadChecklist -> ""
        is ToolCall.RenameChecklist -> "${toolCall.checklistHint} $ARROW ${toolCall.newName}"
        is ToolCall.MoveItem -> bullet(toolCall.itemText) + " $ARROW ${toolCall.toChecklistHint}"
        is ToolCall.ClearCompleted -> text("chat_preview_clear_completed") + inListSuffix(toolCall.checklistHint)
    }

    private fun bullet(text: String): String = "$BULLET $text"

    private fun inListSuffix(hint: String?): String =
        if (hint == null) "" else " " + text("chat_preview_in_list", hint)

    private fun fileLabel(count: Int, firstFileName: String?): String =
        if (count == 1 && firstFileName != null) firstFileName else text("chat_preview_files_count", count.toString())

    private fun text(resName: String, vararg args: String): String =
        strings.textOrFallback(resName, args.toList(), logger)

    private companion object {
        const val BULLET = "•"

        /** En dash, as on Android (the arrow glyph is not used there either). */
        const val ARROW = "–"
    }
}

private const val TAG = "WebChatText"
private const val FALLBACK = "…"

/** [StringsPort.text] that never throws: a failure is logged and degrades to [FALLBACK]. */
private fun StringsPort.textOrFallback(resName: String, args: List<String>, logger: AppLogger): String =
    runCatching { text(resName, args.toTypedArray()) }.getOrElse { e ->
        logger.error(TAG, "text($resName) failed: ${e.message}", e)
        FALLBACK
    }

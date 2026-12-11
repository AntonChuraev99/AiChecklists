package com.antonchuraev.homesearchchecklist.shared.facade

import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatMessage
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatRole
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChoiceObjectRow
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChoiceOption
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.OutOfCreditsBannerState
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.PendingChoice
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.preview.PreviewRow
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.preview.PreviewValue
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.session.ChatSessionState
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Rating the web user gave an assistant message (the controller keeps analytics only). */
internal enum class ChatRating(val wire: String) { Up("up"), Down("down") }

/**
 * [ChatSessionState] → `ChatThreadDto` of the web contract.
 *
 * The pending choice belongs to the latest assistant turn (Android draws it under that bubble), so
 * it is attached to the last ASSISTANT message; with no assistant message yet it is dropped and
 * logged by the caller — it cannot happen in practice (a choice always comes with its turn).
 */
internal fun chatThreadJson(state: ChatSessionState, ratings: Map<String, ChatRating>): JsonObject = buildJsonObject {
    val choiceHolder = state.pendingChoice?.let { state.messages.indexOfLast { m -> m.role == ChatRole.Assistant } } ?: -1
    put(
        "messages",
        buildJsonArray {
            state.messages.forEachIndexed { index, message ->
                add(chatMessageJson(message, if (index == choiceHolder) state.pendingChoice else null, ratings[message.id]))
            }
        },
    )
    put("isProcessing", state.isProcessing)
    put("executingOptionId", state.pendingChoice?.executingId)
    put("outOfCredits", state.outOfCredits?.let(::outOfCreditsJson) ?: JsonNull)
}

internal fun chatMessageJson(message: ChatMessage, choice: PendingChoice?, rating: ChatRating?): JsonObject = buildJsonObject {
    put("id", message.id)
    put("role", if (message.role == ChatRole.User) "USER" else "ASSISTANT")
    put("content", message.content)
    put("timestamp", message.timestamp)
    put("costCredits", message.costCredits)
    put("linkedChecklistId", message.linkedChecklistId)
    put(
        "attachments",
        buildJsonArray {
            message.attachments.forEach { attachment ->
                add(
                    buildJsonObject {
                        put("id", attachment.sourcePath)
                        put("fileName", attachment.fileName)
                        put("mimeType", attachment.mimeType)
                        put("previewUrl", JsonNull)
                    },
                )
            }
        },
    )
    put("choice", choice?.let(::chatChoiceJson) ?: JsonNull)
    put("retryText", message.retryText)
    // The "Become Pro" in-bubble CTA is not produced by the shared controller: a 402 is answered by
    // the out-of-credits banner (owner decision 2026-11-26), never by a bubble.
    put("paywallCtaCredits", JsonNull)
    put("feedback", rating?.wire)
}

internal fun chatChoiceJson(pending: PendingChoice): JsonObject = buildJsonObject {
    val choice = pending.choice
    put("prompt", choice.prompt)
    put("kind", choice.kind?.name)
    put("objectRows", JsonArray(choice.objectRows.map(::objectRowJson)))
    put("options", JsonArray(choice.options.map(::optionJson)))
    put("escape", choice.escape?.let(::optionJson) ?: JsonNull)
    pending.executingLabel?.let { put("executingLabel", it) }
    pending.editText?.let { put("editText", it) }
    put("showMemoryToggle", pending.showMemoryToggle)
    put("rememberChoice", pending.rememberChoice)
    pending.batchItems?.let { items ->
        put(
            "batchItems",
            buildJsonArray {
                items.forEach { item ->
                    add(
                        buildJsonObject {
                            put("text", item.text)
                            put("isDestructive", item.isDestructive)
                            put("preview", JsonArray(item.preview?.rows.orEmpty().map(::previewRowJson)))
                        },
                    )
                }
            },
        )
    }
}

private fun optionJson(option: ChoiceOption): JsonObject = buildJsonObject {
    put("id", option.id)
    put("label", option.label)
    put("meta", option.meta)
    put("role", option.role.name)
    put("seedId", option.seedId)
}

private fun objectRowJson(row: ChoiceObjectRow): JsonObject = buildJsonObject {
    put("kind", row.kind.name)
    put("emphasis", row.emphasis.name)
    put("value", row.value)
    row.atEpochMs?.let { put("at", it) }
    row.untilEpochMs?.let { put("until", it) }
    row.count?.let { put("count", it) }
}

internal fun previewRowJson(row: PreviewRow): JsonObject = buildJsonObject {
    put("kind", row.kind.name)
    put("emphasis", row.emphasis.name)
    when (val value = row.value) {
        is PreviewValue.Text -> put("value", value.text)
        is PreviewValue.Files -> {
            put("value", value.singleName ?: "")
            put("count", value.count)
        }
        is PreviewValue.DateTime -> {
            put("value", "")
            put("at", value.epochMs)
        }
        is PreviewValue.DayRange -> {
            put("value", "")
            put("at", value.fromEpochMs)
            put("until", value.toEpochMs)
        }
    }
}

internal fun outOfCreditsJson(state: OutOfCreditsBannerState): JsonObject = buildJsonObject {
    when (state) {
        OutOfCreditsBannerState.Guest -> put("kind", "Guest")
        is OutOfCreditsBannerState.Free -> {
            put("kind", "Free")
            put("cap", state.premiumDailyCredits)
            put("lowBalance", state.lowBalance)
        }
        is OutOfCreditsBannerState.Premium -> {
            put("kind", "Premium")
            put("lowBalance", state.lowBalance)
        }
    }
}

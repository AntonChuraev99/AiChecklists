package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.feature.user.data.remote.DeskWidgetHttpReply
import com.antonchuraev.homesearchchecklist.feature.user.data.remote.DeskWidgetTransport
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Pauses between repeats of one request whose fate is unknown. Two repeats, then the user decides. */
internal val DESK_AI_RESEND_DELAYS: List<Long> = listOf(1_000L, 3_000L)

/**
 * [DeskAiWidgetApi] over HTTP. An answer that leaves the request's fate open ([DeskAiReply.Unknown]) is asked for
 * again with the same body, so the same `request_id`: the server never charges an id twice (FEATURE_SPEC §6.3).
 */
class DeskAiWidgetApiImpl(
    private val transport: DeskWidgetTransport,
    private val logger: AppLogger,
) : DeskAiWidgetApi {

    override suspend fun send(job: DeskAiJob): DeskAiReply {
        var reply = sendOnce(job)
        for (pause in DESK_AI_RESEND_DELAYS) {
            if (reply !is DeskAiReply.Unknown) return reply
            delay(pause)
            reply = sendOnce(job)
        }
        return reply
    }

    override suspend fun discard(userId: String, requestId: String): DeskAiDiscardReply {
        val body = JsonObject(
            mapOf(
                "action" to JsonPrimitive("discard"),
                "user_id" to JsonPrimitive(userId),
                "request_id" to JsonPrimitive(requestId),
            ),
        ).toString()
        return when (val http = transport.post(body)) {
            DeskWidgetHttpReply.NoAnswer -> DeskAiDiscardReply.NotDelivered
            is DeskWidgetHttpReply.Answer -> parseDeskAiDiscardReply(http.status, http.body).also { reply ->
                when (reply) {
                    DeskAiDiscardReply.NotDelivered -> logger.error(TAG, "discard: HTTP ${http.status}, kept for later")
                    DeskAiDiscardReply.Refused -> logger.error(TAG, "discard: HTTP ${http.status}, given up")
                    is DeskAiDiscardReply.AlreadyDone, is DeskAiDiscardReply.Done -> Unit
                }
            }
        }
    }

    private suspend fun sendOnce(job: DeskAiJob): DeskAiReply = when (val http = transport.post(job.body)) {
        // The transport has logged it.
        DeskWidgetHttpReply.NoAnswer -> DeskAiReply.Unknown(offline = true)
        is DeskWidgetHttpReply.Answer -> parseDeskAiReply(http.status, http.body).also { reply ->
            when (reply) {
                is DeskAiReply.Unknown -> logger.error(TAG, "${job.kind.wire}: HTTP ${http.status}, the result is unknown")
                is DeskAiReply.Refused -> logger.error(TAG, "${job.kind.wire}: HTTP ${http.status}, refused: ${reply.code}")
                is DeskAiReply.ModelFailed -> logger.error(TAG, "${job.kind.wire}: ${reply.code}")
                DeskAiReply.Disabled -> logger.warning(TAG, "${job.kind.wire}: building is switched off")
                is DeskAiReply.Answered, is DeskAiReply.InProgress, is DeskAiReply.Busy, is DeskAiReply.NoCredits,
                DeskAiReply.NoUser, DeskAiReply.Discarded,
                -> Unit
            }
        }
    }

    private companion object {
        const val TAG = "DeskWidgetApi"
    }
}

/** The table of FEATURE_SPEC §6.1. Pure, so every row of it is tested without a network. */
internal fun parseDeskAiReply(status: Int, body: String): DeskAiReply {
    val json = parseObject(body)
    val receipt = json.receipt()
    val code = json["error_code"].stringOrNull() ?: json["error"].stringOrNull()
    return when (status) {
        200 -> if (json["outcome"].stringOrNull() != null) DeskAiReply.Answered(json, receipt) else DeskAiReply.Unknown(offline = false)
        400 -> DeskAiReply.Refused(code ?: "http_400")
        402 -> if (json["reason"].stringOrNull() == "no_user") DeskAiReply.NoUser else DeskAiReply.NoCredits(receipt)
        409 -> {
            val wait = (json["retry_after_ms"].longOrNull() ?: DEFAULT_RETRY_MILLIS).coerceIn(MIN_RETRY_MILLIS, MAX_RETRY_MILLIS)
            if (code == "busy") DeskAiReply.Busy(wait) else DeskAiReply.InProgress(wait)
        }
        410 -> DeskAiReply.Discarded
        // Only the server's own codes: a gateway in front of it answers 502 and 503 too, and says nothing about credits.
        502 -> if (code == "model_failed" || code == "invalid_output") DeskAiReply.ModelFailed(code, receipt) else DeskAiReply.Unknown(offline = false)
        503 -> if (code == "disabled") DeskAiReply.Disabled else DeskAiReply.Unknown(offline = false)
        else -> DeskAiReply.Unknown(offline = false)
    }
}

internal fun parseDeskAiDiscardReply(status: Int, body: String): DeskAiDiscardReply {
    val json = parseObject(body)
    return when {
        status == 200 && json["already_done"].booleanOrNull() == true && json["outcome"].stringOrNull() != null ->
            DeskAiDiscardReply.AlreadyDone(json, json.receipt())
        status == 200 && json["success"].booleanOrNull() == true ->
            DeskAiDiscardReply.Done(refunded = json["refunded"].booleanOrNull() == true, receipt = json.receipt())
        // The same call can only be refused again, so it must not sit in the queue for good.
        status == 400 -> DeskAiDiscardReply.Refused
        else -> DeskAiDiscardReply.NotDelivered
    }
}

private fun JsonObject.receipt() = DeskAiReceipt(
    creditsCharged = this["credits_charged"].intOrNull(),
    refunded = this["refunded"].booleanOrNull(),
    balance = this["ai_credits"].intOrNull(),
    modelId = this["model_id"].stringOrNull(),
    attempts = this["attempts"].intOrNull(),
)

private fun parseObject(body: String): JsonObject = try {
    Json.parseToJsonElement(body) as? JsonObject
} catch (_: IllegalArgumentException) {
    null // an unreadable body leaves only the status, which decides on its own
} ?: JsonObject(emptyMap())

private fun JsonElement?.booleanOrNull(): Boolean? =
    (this as? JsonPrimitive)?.takeIf { !it.isString }?.content?.let { if (it == "true") true else if (it == "false") false else null }

private const val DEFAULT_RETRY_MILLIS = 3_000L
private const val MIN_RETRY_MILLIS = 500L
private const val MAX_RETRY_MILLIS = 15_000L

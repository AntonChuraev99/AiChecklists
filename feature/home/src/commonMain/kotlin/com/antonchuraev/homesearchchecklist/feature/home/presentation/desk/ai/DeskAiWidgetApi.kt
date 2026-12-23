package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai

import kotlinx.serialization.json.JsonObject

// The port to the `desk_widget` function (FEATURE_SPEC §6). The server owns the money: the client repeats what
// an answer says about credits and never works it out.

enum class DeskAiJobKind(override val wire: String) : DeskAiWire {
    Build("build"),
    Edit("edit"),
}

/**
 * One tap on Create or Change. It is saved before it is sent, and a resend uses the same [requestId] and the same
 * [body] byte for byte; a different body needs a new id.
 */
data class DeskAiJob(val requestId: String, val kind: DeskAiJobKind, val userId: String, val body: String)

/**
 * @property creditsCharged what this request holds now; null = the server does not know.
 * @property refunded the credits came back; null = the answer did not say.
 * @property balance the wallet after the answer, when it was read.
 */
data class DeskAiReceipt(
    val creditsCharged: Int? = null,
    val refunded: Boolean? = null,
    val balance: Int? = null,
    val modelId: String? = null,
    val attempts: Int? = null,
)

sealed interface DeskAiReply {

    /** 200. [answer] still has to pass [DeskAiAnswerValidator]. */
    data class Answered(val answer: JsonObject, val receipt: DeskAiReceipt) : DeskAiReply

    /** 409 `in_progress`: ask again with the same id. */
    data class InProgress(val retryAfterMillis: Long) : DeskAiReply

    /** 409 `busy`: another request of this wallet is running. Nothing charged; try the same id later. */
    data class Busy(val retryAfterMillis: Long) : DeskAiReply

    /** 402 `insufficient_credits`. */
    data class NoCredits(val receipt: DeskAiReceipt) : DeskAiReply

    /** 402 `no_user`: register the device user and send the same id once more. */
    data object NoUser : DeskAiReply

    /** 410: this id was discarded; a new attempt needs a new id. */
    data object Discarded : DeskAiReply

    /** 502, already final for this id; a new attempt needs a new id. */
    data class ModelFailed(val code: String, val receipt: DeskAiReceipt) : DeskAiReply

    /** 503: building is switched off. Never charged. */
    data object Disabled : DeskAiReply

    /** 400, a defect of the client. Never charged. */
    data class Refused(val code: String) : DeskAiReply

    /**
     * 500 `internal`, any other unexpected status, a timeout or a broken connection: the server may have charged
     * and finished. Repeat the SAME id, and say nothing about credits.
     */
    data class Unknown(val offline: Boolean) : DeskAiReply
}

sealed interface DeskAiDiscardReply {
    data class Done(val refunded: Boolean, val receipt: DeskAiReceipt) : DeskAiDiscardReply

    /** The request had been finished before the cancel came: it is paid, and this is its answer. */
    data class AlreadyDone(val answer: JsonObject, val receipt: DeskAiReceipt) : DeskAiDiscardReply

    /** 400, a defect of the client: sending it again cannot help. */
    data object Refused : DeskAiDiscardReply

    /** Not delivered: keep it queued. */
    data object NotDelivered : DeskAiDiscardReply
}

/** Implementations never throw except for `CancellationException`, and log every failure through `AppLogger`. */
interface DeskAiWidgetApi {
    /** Repeats the same body by itself a few times before it answers [DeskAiReply.Unknown]. */
    suspend fun send(job: DeskAiJob): DeskAiReply

    /** [userId] is the wallet that paid for [requestId], which may not be the one signed in now. */
    suspend fun discard(userId: String, requestId: String): DeskAiDiscardReply
}

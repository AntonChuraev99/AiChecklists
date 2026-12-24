package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai

import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileBinding
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** @property problem what could not be read, for the log. Field names only, never the user's words. */
data class DeskAiDecodedState(val state: DeskAiSavedState, val problem: String?)

/**
 * The JSON of the saved draft and of the queued cancels (FEATURE_SPEC §4.2). The value never leaves the device, so
 * an unreadable part is dropped, not kept for a newer build; the queue is read apart from the draft, because it
 * holds credits that are still to come back.
 */
object DeskAiDraftCodec {

    /** null = there is nothing to keep. */
    fun encode(state: DeskAiSavedState): String? {
        if (state.draft == null && state.discards.isEmpty()) return null
        return obj(
            "draft" to state.draft?.let { encodeDraft(it) },
            "discards" to JsonArray(
                state.discards.map { obj("user" to text(it.userId), "request" to text(it.requestId), "keys" to it.keys?.let(::encodeKeys)) },
            ),
        ).toString()
    }

    fun decode(text: String): DeskAiDecodedState {
        val root = try {
            Json.parseToJsonElement(text) as? JsonObject
        } catch (_: IllegalArgumentException) {
            null // reported through DeskAiDecodedState.problem
        } ?: return DeskAiDecodedState(DeskAiSavedState(), "not a JSON object")
        val storedDraft = root["draft"] as? JsonObject
        val draft = storedDraft?.let { decodeDraft(it) }
        val storedDiscards = (root["discards"] as? JsonArray).orEmpty()
        val discards = storedDiscards.mapNotNull { decodeDiscard(it) }
        val problem = listOfNotNull(
            "draft".takeIf { storedDraft != null && draft == null },
            "discards".takeIf { discards.size != storedDiscards.size },
        )
        return DeskAiDecodedState(DeskAiSavedState(draft, discards), problem.takeIf { it.isNotEmpty() }?.joinToString())
    }

    private fun encodeDraft(draft: DeskAiDraft): JsonObject = obj(
        "prompt" to text(draft.prompt),
        "user" to text(draft.userId),
        "job" to draft.job?.let {
            obj("request" to text(it.requestId), "kind" to text(it.kind.wire), "user" to text(it.userId), "body" to text(it.body))
        },
        "keys" to draft.keys?.let(::encodeKeys),
        "started" to JsonPrimitive(draft.jobStartedAt),
        "reported" to JsonPrimitive(draft.reported),
        "widget" to draft.widget?.let(::encodeWidget),
        "previous" to draft.previous?.let(::encodeWidget),
        "problem" to draft.problem?.let(::encodeProblem),
        "tile" to draft.editingTileId?.let { JsonPrimitive(it) },
        "edits" to JsonPrimitive(draft.edits),
        "restyled" to JsonPrimitive(draft.restyled),
    )

    private fun decodeDraft(from: JsonObject): DeskAiDraft? {
        // A job that cannot be read must not turn into "no job": the request may have been paid for.
        val job = (from["job"] as? JsonObject)?.let { decodeJob(it) ?: return null }
        val widget = (from["widget"] as? JsonObject)?.let { decodeWidget(it) ?: return null }
        return DeskAiDraft(
            prompt = from["prompt"].stringOrNull().orEmpty(),
            userId = from["user"].stringOrNull() ?: return null,
            job = job,
            keys = (from["keys"] as? JsonObject)?.let { decodeKeys(it) },
            jobStartedAt = from["started"].longOrNull() ?: 0L,
            reported = (from["reported"] as? JsonPrimitive)?.content == "true",
            widget = widget,
            previous = (from["previous"] as? JsonObject)?.let { decodeWidget(it) },
            problem = (from["problem"] as? JsonObject)?.let { decodeProblem(it) },
            editingTileId = from["tile"].longOrNull(),
            edits = from["edits"].intOrNull() ?: 0,
            restyled = (from["restyled"] as? JsonPrimitive)?.content == "true",
        )
    }

    private fun decodeJob(from: JsonObject): DeskAiJob? = DeskAiJob(
        requestId = from["request"].stringOrNull() ?: return null,
        kind = DeskAiJobKind.entries.byWire(from["kind"].stringOrNull()) ?: return null,
        userId = from["user"].stringOrNull() ?: return null,
        body = from["body"].stringOrNull() ?: return null,
    )

    private fun decodeDiscard(from: JsonElement): DeskAiQueuedDiscard? {
        val entry = from as? JsonObject ?: return null
        return DeskAiQueuedDiscard(
            userId = entry["user"].stringOrNull() ?: return null,
            requestId = entry["request"].stringOrNull() ?: return null,
            keys = (entry["keys"] as? JsonObject)?.let { decodeKeys(it) },
        )
    }

    private fun encodeKeys(keys: DeskAiAnswerKeys): JsonObject = obj(
        "today" to text(keys.today),
        "lists" to JsonObject(keys.lists.mapValues { JsonPrimitive(it.value) }),
        "items" to JsonObject(keys.items.mapValues { JsonPrimitive(it.value) }),
    )

    private fun decodeKeys(from: JsonObject): DeskAiAnswerKeys? = DeskAiAnswerKeys(
        today = from["today"].stringOrNull() ?: return null,
        lists = buildMap { (from["lists"] as? JsonObject)?.forEach { (alias, id) -> id.longOrNull()?.let { put(alias, it) } } },
        items = buildMap { (from["items"] as? JsonObject)?.forEach { (alias, id) -> id.stringOrNull()?.let { put(alias, it) } } },
    )

    private fun encodeWidget(widget: DeskAiDraftWidget): JsonObject {
        val list = widget.binding as? DeskTileBinding.Checklist
        return obj(
            DeskAiRecipeCodec.KEY to DeskAiRecipeCodec.encode(widget.recipe),
            "list" to list?.let { JsonPrimitive(it.checklistId) },
            "fill" to list?.fillId?.let { JsonPrimitive(it) },
            "size" to text(widget.size.name),
            "newList" to widget.newListName?.let { text(it) },
            "needsDate" to JsonPrimitive(widget.needsDate),
        )
    }

    private fun decodeWidget(from: JsonObject): DeskAiDraftWidget? {
        val list = from["list"].longOrNull()
        return DeskAiDraftWidget(
            recipe = DeskAiRecipeCodec.read(from.toString()).recipe ?: return null,
            binding = if (list == null) DeskTileBinding.None else DeskTileBinding.Checklist(list, from["fill"].longOrNull()),
            size = DeskTileSize.entries.firstOrNull { it.name == from["size"].stringOrNull() } ?: return null,
            newListName = from["newList"].stringOrNull(),
            needsDate = (from["needsDate"] as? JsonPrimitive)?.content == "true",
        )
    }

    private fun encodeProblem(problem: DeskAiDraftProblem): JsonObject = when (problem) {
        is DeskAiDraftProblem.Cannot ->
            obj("type" to text(CANNOT), "reason" to text(problem.reason.wire), "credits" to problem.creditsReturned?.let { JsonPrimitive(it) })
        is DeskAiDraftProblem.Failed ->
            obj("type" to text(FAILED), "reason" to text(problem.cause.name), "credits" to problem.creditsReturned?.let { JsonPrimitive(it) })
    }

    private fun decodeProblem(from: JsonObject): DeskAiDraftProblem? {
        val reason = from["reason"].stringOrNull()
        val credits = from["credits"].intOrNull()
        return when (from["type"].stringOrNull()) {
            CANNOT -> DeskAiCannotReason.entries.byWire(reason)?.let { DeskAiDraftProblem.Cannot(it, credits) }
            FAILED -> DeskAiFailure.entries.firstOrNull { it.name == reason }?.let { DeskAiDraftProblem.Failed(it, credits) }
            else -> null
        }
    }

    private fun text(value: String) = JsonPrimitive(value)

    /** Absent values are left out. */
    private fun obj(vararg entries: Pair<String, JsonElement?>): JsonObject =
        JsonObject(buildMap { entries.forEach { (key, value) -> if (value != null) put(key, value) } })

    private const val CANNOT = "cannot"
    private const val FAILED = "failed"
}

internal fun JsonElement?.longOrNull(): Long? = if (isInteger()) (this as JsonPrimitive).content.toLongOrNull() else null

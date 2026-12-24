package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents.AiWidget
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker

/** @property widget what came, for the codes of its look; its title and list never go into an event. */
internal data class ResultEnd(val outcome: String, val reason: String? = null, val widget: DeskAiDraftWidget? = null)

/** The events of FEATURE_SPEC §7.4. Codes, counts and buckets only. */
internal class DeskAiEvents(private val analytics: AnalyticsTracker) {

    fun opened(entry: DeskAiEntry, resumed: Boolean) =
        analytics.event(AiWidget.OPENED, mapOf(AiWidget.PARAM_ENTRY to entry.wire(), AiWidget.PARAM_RESUMED to resumed))

    fun requested(kind: DeskAiJobKind, prompt: String, listCount: Int) = analytics.event(
        AiWidget.REQUESTED,
        mapOf(
            AiWidget.PARAM_ACTION to kind.wire,
            AiWidget.PARAM_LENGTH_BUCKET to bucket(prompt.length, listOf(20, 60, 150, DESK_AI_PROMPT_MAX)),
            AiWidget.PARAM_LIST_COUNT_BUCKET to bucket(listCount, listOf(3, 10, DESK_AI_LISTS_MAX)),
        ),
    )

    fun result(kind: DeskAiJobKind, end: ResultEnd, receipt: DeskAiReceipt?, latencyMillis: Long, resumed: Boolean) = analytics.event(
        AiWidget.RESULT,
        buildMap {
            put(AiWidget.PARAM_ACTION, kind.wire)
            put(AiWidget.PARAM_OUTCOME, end.outcome)
            end.reason?.let { put(AiWidget.PARAM_REASON, it) }
            end.widget?.let { widget ->
                put(AiWidget.PARAM_MEASURE, widget.recipe.measure.wire)
                put(AiWidget.PARAM_OBJECT, widget.recipe.tileObject.wire)
                put(AiWidget.PARAM_ACCENT, widget.recipe.accent.wire)
                put(AiWidget.PARAM_SOURCE, widget.recipe.source.wire)
                put(AiWidget.PARAM_NEW_LIST, widget.newListName != null)
            }
            receipt?.modelId?.let { put(AiWidget.PARAM_MODEL_ID, it) }
            receipt?.attempts?.let { put(AiWidget.PARAM_ATTEMPTS, it) }
            receipt?.creditsCharged?.let { put(AiWidget.PARAM_CREDITS_CHARGED, it) }
            put(AiWidget.PARAM_LATENCY_MS, latencyMillis.coerceAtLeast(0))
            put(AiWidget.PARAM_RESUMED, resumed)
        },
    )

    fun kept(widget: DeskAiDraftWidget, draft: DeskAiDraft, listCreated: Boolean, replaced: Boolean) = analytics.event(
        AiWidget.KEPT,
        mapOf(
            AiWidget.PARAM_MEASURE to widget.recipe.measure.wire,
            AiWidget.PARAM_OBJECT to widget.recipe.tileObject.wire,
            AiWidget.PARAM_SIZE to widget.size.name,
            AiWidget.PARAM_EDITS to draft.edits,
            AiWidget.PARAM_RESTYLED to draft.restyled,
            AiWidget.PARAM_LIST_CREATED to listCreated,
            AiWidget.PARAM_REPLACED to replaced,
        ),
    )

    /** @param refunded `true`, `false`, or `pending` when the server has not been reached. */
    fun discarded(phase: String, edits: Int, refunded: String) = analytics.event(
        AiWidget.DISCARDED,
        mapOf(AiWidget.PARAM_PHASE to phase, AiWidget.PARAM_EDITS to edits, AiWidget.PARAM_REFUNDED to refunded),
    )

    /** `0`, `1-20`, `21-60`, `301+`. */
    private fun bucket(value: Int, edges: List<Int>): String {
        if (value <= 0) return "0"
        var from = 1
        for (edge in edges) {
            if (value <= edge) return "$from-$edge"
            from = edge + 1
        }
        return "$from+"
    }
}

private fun DeskAiEntry.wire(): String = when (this) {
    DeskAiEntry.AskRow -> "ask_row"
    DeskAiEntry.Desk -> "desk"
    DeskAiEntry.EmptyDesk -> "empty"
    DeskAiEntry.Gallery -> "gallery"
    DeskAiEntry.TileMenu -> "tile_menu"
}

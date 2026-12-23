package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai

import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileBinding
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize

// What survives leaving the desk and the death of the process (FEATURE_SPEC §4.2). Per device, never synced.
// `core/datastore` stores it as one opaque string (`DeskAiDraftStore`); the JSON form is `DeskAiDraftCodec`.

/** A widget the user has not kept: the recipe with real ids in place of aliases. */
data class DeskAiDraftWidget(
    val recipe: DeskAiRecipe,
    val binding: DeskTileBinding,
    val size: DeskTileSize,
    val newListName: String? = null,
    val needsDate: Boolean = false,
)

/**
 * How the last request ended when it brought no widget. An empty wallet is not here: it leaves only the words, and
 * those live with the text field.
 */
sealed interface DeskAiDraftProblem {
    /** @property creditsReturned the price that came back; null = the server did not say so, or the price is unknown. */
    data class Cannot(val reason: DeskAiCannotReason, val creditsReturned: Int?) : DeskAiDraftProblem
    data class Failed(val cause: DeskAiFailure, val creditsReturned: Int?) : DeskAiDraftProblem
}

/**
 * What an answer in aliases needs to become a widget again.
 *
 * @property today the day written in the request, `yyyy-MM-dd`: an answer is judged against it, also after midnight.
 */
data class DeskAiAnswerKeys(
    val today: String,
    val lists: Map<String, Long> = emptyMap(),
    val items: Map<String, String> = emptyMap(),
)

/**
 * @property prompt the user's words, to fill the field again after a failure.
 * @property userId the wallet that pays; a different signed-in wallet drops the draft and cancels [job].
 * @property job the request in flight or waiting for a resend; null when nothing is. With
 *   [DeskAiFailure.Offline] it stays, because the server may have received it.
 * @property keys belongs to [job].
 * @property jobStartedAt when [job] was saved, for the latency of its result.
 * @property widget the version on screen, null before the first answer.
 * @property previous the version before an edit that still needs a date.
 * @property problem how the last request ended. With [widget] it means one thing only: an edit whose answer never
 *   came, so [job] waits for a repeat while the old version stays on screen.
 * @property editingTileId the kept tile that Keep replaces.
 * @property reported `ai_widget_result` of [job] was sent; a repeat of the same id does not send another.
 * @property edits finished edits in words; [restyled] a free change of colour, object or size.
 */
data class DeskAiDraft(
    val prompt: String,
    val userId: String,
    val job: DeskAiJob? = null,
    val keys: DeskAiAnswerKeys? = null,
    val jobStartedAt: Long = 0L,
    val reported: Boolean = false,
    val widget: DeskAiDraftWidget? = null,
    val previous: DeskAiDraftWidget? = null,
    val problem: DeskAiDraftProblem? = null,
    val editingTileId: Long? = null,
    val edits: Int = 0,
    val restyled: Boolean = false,
)

/**
 * A cancelled build whose `discard` has not reached the server; it outlives the draft.
 *
 * @property keys for an answer that was ready before the cancel. null = the answer is of no use any more: the
 *   wallet changed.
 */
data class DeskAiQueuedDiscard(val userId: String, val requestId: String, val keys: DeskAiAnswerKeys? = null)

data class DeskAiSavedState(val draft: DeskAiDraft? = null, val discards: List<DeskAiQueuedDiscard> = emptyList())

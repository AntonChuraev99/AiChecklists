package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai

import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileBinding
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize

// What survives leaving the desk and the death of the process (FEATURE_SPEC §4.2). Per device, never synced.
// `core/datastore` stores it as one opaque string (`DeskAiDraftStore`); the JSON form belongs to the feature.

/** A widget the user has not kept: the recipe with real ids in place of aliases. */
data class DeskAiDraftWidget(
    val recipe: DeskAiRecipe,
    val binding: DeskTileBinding,
    val size: DeskTileSize,
    val newListName: String? = null,
    val needsDate: Boolean = false,
)

/**
 * @property prompt the user's words, to fill the field again after a failure.
 * @property userId the wallet that pays; a different signed-in wallet drops the draft and discards [buildRequestId].
 * @property job the request in flight or waiting for a resend; null when nothing is.
 * @property listAliases, [itemAliases] alias → real id of [job], because the answer speaks in aliases.
 * @property buildRequestId the build that Discard gives back.
 * @property widget the version on screen, null before the first answer.
 * @property editingTileId the kept tile that Keep replaces.
 */
data class DeskAiDraft(
    val prompt: String,
    val userId: String,
    val job: DeskAiJob? = null,
    val listAliases: Map<String, Long> = emptyMap(),
    val itemAliases: Map<String, String> = emptyMap(),
    val buildRequestId: String? = null,
    val widget: DeskAiDraftWidget? = null,
    val editingTileId: Long? = null,
    val edits: Int = 0,
)

/** A discard that has not reached the server; it outlives the draft. */
data class DeskAiQueuedDiscard(val userId: String, val requestId: String)

data class DeskAiSavedState(val draft: DeskAiDraft? = null, val discards: List<DeskAiQueuedDiscard> = emptyList())

package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai

import androidx.compose.runtime.Immutable
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskListChoice
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize

// Making and changing an AI widget: the state and the actions between the screen and the controller
// (FEATURE_SPEC §2, §7.3). Text the user types into a field is a phase's `text`; focus, scroll, an open colour
// panel and the date picker are UI-local.

/**
 * @property open the sheet or the draft is in front of the user. False with a phase other than
 *   [DeskAiPhase.Closed] means the work goes on behind the desk and the entry shows it.
 * @property editingTileId the kept tile being changed; null = a new widget.
 * @property buildCost, [editCost], [balance] served numbers. null = not loaded: show the text without a number.
 * @property listChoices non-null while the user picks a list; includes the Inbox last.
 * @property notice one snackbar about the widget being made; the screen answers with
 *   [DeskAiAction.NoticeDismissed] once it is gone.
 */
@Immutable
data class DeskAiStudioUi(
    val phase: DeskAiPhase = DeskAiPhase.Closed,
    val open: Boolean = false,
    val editingTileId: Long? = null,
    val buildCost: Int? = null,
    val editCost: Int? = null,
    val balance: Int? = null,
    val listChoices: List<DeskListChoice>? = null,
    val notice: DeskAiNotice? = null,
)

/** @property id a new one each time, so the same line shows again. */
@Immutable
data class DeskAiNotice(val id: Long, val kind: DeskAiNoticeKind)

@Immutable
sealed interface DeskAiNoticeKind {
    /** A ready draft was put away. The only one with a button: Undo sends [DeskAiAction.RestoreDraft]. */
    data object Dropped : DeskAiNoticeKind

    /** A build was cancelled. [creditsReturned] null = the server did not say so, so neither does the line. */
    data class Cancelled(val creditsReturned: Int?) : DeskAiNoticeKind

    // The change in words did not happen; the version before it is on screen.
    data object EditEmpty : DeskAiNoticeKind
    data object EditNoCredits : DeskAiNoticeKind
    data class EditCannot(val reason: DeskAiCannotReason) : DeskAiNoticeKind

    /** After [DeskAiFailure.Offline] the same words, or [DeskAiAction.Retry], ask for the same change again. */
    data class EditFailed(val cause: DeskAiFailure) : DeskAiNoticeKind
}

@Immutable
sealed interface DeskAiPhase {

    data object Closed : DeskAiPhase

    @Immutable
    data class Input(
        val text: String = "",
        val problem: DeskAiInputProblem? = null,
        val examples: List<DeskAiExample> = DeskAiExample.entries,
    ) : DeskAiPhase

    /** @property isSlow the wait is long enough to say that the user may leave. */
    data class Building(val isSlow: Boolean = false) : DeskAiPhase

    /** The recipe is ready except for the day. Picking it is local and free. */
    data class NeedsDate(val title: String, val listTitle: String?) : DeskAiPhase

    data class Draft(val draft: DeskAiDraftUi) : DeskAiPhase

    /** A change in words is on its way; [previous] stays on screen. */
    data class Editing(val previous: DeskAiDraftUi) : DeskAiPhase

    /** @property creditsReturned from the server's answer; null = it did not say, so neither does the screen. */
    data class Cannot(val reason: DeskAiCannotReason, val creditsReturned: Int?) : DeskAiPhase

    data class Failed(val cause: DeskAiFailure, val creditsReturned: Int?) : DeskAiPhase

    /** The server answered 402. The button still tries: the balance on the device may be old. */
    data class NoCredits(val text: String) : DeskAiPhase
}

/**
 * The tile before Keep, with real data.
 *
 * @property newListName Keep creates this list first; null when the widget reads an existing one or all lists.
 * @property canKeep false while the list is gone, or while Keep is already running.
 */
@Immutable
data class DeskAiDraftUi(
    val tile: DeskTileData.Ai,
    val size: DeskTileSize,
    val listTitle: String?,
    val newListName: String?,
    val canKeep: Boolean = true,
)

/** [TooLong]: the text was cut to the limit. [Offline]: nothing was sent, so Create simply tries again. */
enum class DeskAiInputProblem { Empty, TooLong, Offline }

enum class DeskAiFailure {
    /** No connection, or it broke while waiting. The server may have finished, so nothing is said about credits. */
    Offline,

    /** The model or the server failed, or its answer broke the contract. */
    Server,

    /** Building is switched off for now. */
    Disabled,
}

/** The example chips. Days exercised in a month is not here until ticks of a repeating item are kept. */
enum class DeskAiExample { Trip, Books, Workouts, Groceries, Renovation }

/** Where the user came from: `ai_widget_opened.entry`. [AskRow] is the row above "Ask Gisti", [Desk] the place after the tiles. */
enum class DeskAiEntry { AskRow, Desk, EmptyDesk, Gallery, TileMenu }

sealed interface DeskAiAction {
    /** With [tileId] it starts a change of that kept tile. A saved draft always comes first. */
    data class Open(val entry: DeskAiEntry, val tileId: Long? = null) : DeskAiAction

    /** Back or swipe down. The work and the draft stay; a failure that was seen does not. */
    data object Close : DeskAiAction

    data class PromptChanged(val text: String) : DeskAiAction
    data class PickExample(val example: DeskAiExample, val text: String) : DeskAiAction
    data object Create : DeskAiAction
    data class Edit(val text: String) : DeskAiAction

    data object OpenLists : DeskAiAction
    data class PickList(val checklistId: Long) : DeskAiAction
    data object CloseLists : DeskAiAction

    /** @property epochDay a local day, today or later. */
    data class PickDate(val epochDay: Long) : DeskAiAction

    /** Free and local; null = not changed. */
    data class Restyle(
        val size: DeskTileSize? = null,
        val accent: DeskAiAccent? = null,
        val tileObject: DeskAiObject? = null,
    ) : DeskAiAction

    data object Keep : DeskAiAction

    /** Also "Cancel" while building or editing. */
    data object Discard : DeskAiAction

    /** Undo of [DeskAiNoticeKind.Dropped]. */
    data object RestoreDraft : DeskAiAction
    data class NoticeDismissed(val id: Long) : DeskAiAction

    data object Retry : DeskAiAction

    /** From Cannot or Failed back to the words. */
    data object EditRequest : DeskAiAction
    data object Upgrade : DeskAiAction
}

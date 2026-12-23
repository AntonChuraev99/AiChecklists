package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai

import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskListChoice
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskViewInput
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.deskTitle

/** The words before a build. [noCredits]: the server refused them with an empty wallet. */
internal data class DeskAiTyping(val text: String = "", val problem: DeskAiInputProblem? = null, val noCredits: Boolean = false)

/**
 * Everything the controller knows. The phase on screen is derived from it ([deskAiPhase]), so there is no second
 * place that could disagree.
 *
 * @property draft wins over [typing] when both are there.
 * @property starting a request was asked for and is not saved yet. Set in the same call as the tap, so a second tap
 *   finds it.
 * @property dropped a discarded draft that Undo can still bring back; it stays in the store until then.
 */
internal data class DeskAiStudioState(
    val open: Boolean = false,
    val typing: DeskAiTyping? = null,
    val draft: DeskAiDraft? = null,
    val starting: DeskAiJobKind? = null,
    val isSlow: Boolean = false,
    val keeping: Boolean = false,
    val picking: Boolean = false,
    val dropped: DeskAiDraft? = null,
    val discards: List<DeskAiQueuedDiscard> = emptyList(),
    val notice: DeskAiNotice? = null,
    val prices: DeskAiPrices = DeskAiPrices(),
    val balance: Int? = null,
) {
    /** A request is being made or waits for its answer; nothing else may start. */
    val isBusy: Boolean get() = starting != null || draft?.isWaiting == true

    /** What is written to the store. */
    val saved: DeskAiSavedState get() = DeskAiSavedState(draft ?: dropped, discards)
}

/** An answer is awaited. A request whose fate is unknown is not: it waits for the user's Retry. */
internal val DeskAiDraft.isWaiting: Boolean get() = job != null && problem == null

/** [input] has the same data the desk is drawn from, so the draft and the kept tile cannot show different numbers. */
internal fun deskAiStudioUi(state: DeskAiStudioState, input: DeskViewInput): DeskAiStudioUi = DeskAiStudioUi(
    phase = deskAiPhase(state, input),
    open = state.open,
    editingTileId = state.draft?.editingTileId,
    buildCost = state.prices.build,
    editCost = state.prices.edit,
    balance = state.balance,
    listChoices = if (!state.picking) {
        null
    } else {
        input.lists.sortedBy { if (it.checklist.isInbox) 1 else 0 }
            .map { DeskListChoice(it.checklist.id, it.checklist.deskTitle(input.inboxTitle)) }
    },
    notice = state.notice,
)

private fun deskAiPhase(state: DeskAiStudioState, input: DeskViewInput): DeskAiPhase {
    val draft = state.draft
    val widget = draft?.widget
    val problem = draft?.problem
    return when {
        widget != null && (draft.isWaiting || state.starting != null) -> DeskAiPhase.Editing(draftUi(widget, state, input))
        widget != null && widget.needsDate -> DeskAiPhase.NeedsDate(widget.recipe.title, listTitle(widget, input))
        widget != null -> DeskAiPhase.Draft(draftUi(widget, state, input))
        problem is DeskAiDraftProblem.Cannot -> DeskAiPhase.Cannot(problem.reason, problem.creditsReturned)
        problem is DeskAiDraftProblem.Failed && state.starting == null -> DeskAiPhase.Failed(problem.cause, problem.creditsReturned)
        draft != null || state.starting != null -> DeskAiPhase.Building(state.isSlow)
        state.typing == null -> DeskAiPhase.Closed
        state.typing.noCredits -> DeskAiPhase.NoCredits(state.typing.text)
        else -> DeskAiPhase.Input(state.typing.text, state.typing.problem)
    }
}

private fun draftUi(widget: DeskAiDraftWidget, state: DeskAiStudioState, input: DeskViewInput): DeskAiDraftUi {
    val source = deskAiSource(widget.recipe, widget.binding, input.lists, input.boundFills, input.inboxTitle, widget.newListName)
    val content = DefaultDeskAiEvaluator.evaluate(
        widget.recipe,
        DeskAiInput(
            source = source,
            completed = input.aiCompleted,
            nowMillis = input.nowMillis,
            timeZone = input.timeZone,
            inboxTitle = input.inboxTitle,
            lists = input.lists,
        ),
    )
    return DeskAiDraftUi(
        tile = DeskTileData.Ai(widget.recipe, content),
        size = widget.size,
        listTitle = listTitle(widget, input),
        newListName = widget.newListName,
        canKeep = content !is DeskAiContent.SourceGone && !state.keeping,
    )
}

private fun listTitle(widget: DeskAiDraftWidget, input: DeskViewInput): String? =
    when (val source = deskAiSource(widget.recipe, widget.binding, input.lists, input.boundFills, input.inboxTitle, widget.newListName)) {
        is DeskAiSourceData.OneList -> source.list.checklist.deskTitle(input.inboxTitle)
        is DeskAiSourceData.NewList -> source.name
        is DeskAiSourceData.Gone -> source.lastKnownTitle
        is DeskAiSourceData.AllLists -> null
    }

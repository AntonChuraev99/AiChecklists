package com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation

import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatChoice
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChoiceAction
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ToolCall
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.preview.ToolCallPreview

/**
 * A [ChatChoice] plus the transient interaction state the choice block needs. Owned by the chat
 * session controller (`ChatSessionState.pendingChoice`); lives in `:feature:aichat:data` so the
 * Compose-free controller can build it, under its historical package so callers did not move.
 *
 * @param choice      The localized prompt + choice chips (and optional escape chip).
 * @param executingId Non-null while a chip is being executed — the matching chip shows a
 *                    spinner and the whole block becomes non-interactive (one tap only).
 * @param executingLabel Localized loading label for the executing chip ("Creating…" / "Deleting…").
 *                    Null until a chip is tapped; the chip falls back to a generic "Working…".
 * @param editText    Non-null when the inline edit field is open (replaces the chips). Null = chips.
 * @param batchItems  Non-null for the agent-batch choice: the numbered list of proposed actions
 *                    rendered inside the prompt bubble (destructive lines error-tinted).
 * @param showMemoryToggle True only on the which-list picker for an ADD: the one case where the
 *                    user's pick is a reusable routing default.
 * @param rememberChoice Current state of the memory checkbox. Starts false and is NEVER
 *                    pre-checked: a sticky preference the user did not knowingly opt into is a
 *                    dark pattern, and the reply after the tap must disclose it.
 */
data class PendingChoice(
    val choice: ChatChoice,
    val executingId: String? = null,
    val executingLabel: String? = null,
    val editText: String? = null,
    val batchItems: List<AgentPlanItem>? = null,
    val showMemoryToggle: Boolean = false,
    val rememberChoice: Boolean = false,
) {
    /**
     * True for the D1 post-action offer (Undo / move-to-list) shown AFTER a reversible action was
     * applied. It is an offer, not a question: the action already happened and nothing is waiting
     * on the user — so the UI must NOT hide the input row for it (a post-action block has no
     * escape chip; hiding the input trapped the chat).
     */
    val isPostAction: Boolean
        get() = choice.options.any {
            it.action is ChoiceAction.Undo ||
                it.action is ChoiceAction.MoveToList ||
                it.action is ChoiceAction.MoveTo
        }

    /**
     * True when this block asks a QUESTION carrying typed object rows (D2): the dock anchors to the
     * TOP so the object stays visible ("cancel WHAT?").
     */
    val hasObjectRows: Boolean get() = choice.objectRows.isNotEmpty()

    /** True when the pending action creates a checklist — the edit field then names a list. */
    val isCreatingChecklist: Boolean
        get() = choice.options.any {
            (it.action as? ChoiceAction.Execute)?.toolCall is ToolCall.CreateChecklist
        }
}

/**
 * One line in the agent-batch choice prompt.
 *
 * @param text          Human-readable description of the action (from the
 *                      [com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.preview.ToolCallPreviewRenderer] port).
 * @param isDestructive When true (e.g. delete_item), the line is tinted red so the user can spot
 *                      irreversible operations at a glance.
 * @param preview       The typed form of the same action, for surfaces that render it themselves.
 *                      Null when the agent's call could not be mapped to a [ToolCall].
 */
data class AgentPlanItem(
    val text: String,
    val isDestructive: Boolean = false,
    val preview: ToolCallPreview? = null,
)

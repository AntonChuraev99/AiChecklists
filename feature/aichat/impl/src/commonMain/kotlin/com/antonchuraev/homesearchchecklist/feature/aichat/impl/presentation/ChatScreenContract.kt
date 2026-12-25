package com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation

import com.antonchuraev.homesearchchecklist.core.common.api.Intent
import com.antonchuraev.homesearchchecklist.core.common.api.SideEffect
import com.antonchuraev.homesearchchecklist.core.common.api.State
import com.antonchuraev.homesearchchecklist.core.filepicker.api.recorder.AudioRecorderErrorCodes
import com.antonchuraev.homesearchchecklist.desingsystem.components.credits.OutOfCreditsBannerState
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.AttachmentSource
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatAttachment
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatChoice
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChoiceAction
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatMessage
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatSurface
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.RoutingLayer
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ToolCall

// ---------------------------------------------------------------------------
// State
// ---------------------------------------------------------------------------

/**
 * Immutable UI state for [ChatScreen].
 *
 * @param messages     Ordered chat history (ascending by timestamp).
 * @param inputText    Current text in the input field.
 * @param pendingChoice  Non-null when an [AiChoiceResponse] (prompt + choice chips) should be
 *                       shown as the last item — replaces the old write-intent preview card AND
 *                       the agent plan card with one Claude-style choice block.
 * @param creditBalance  User's remaining AI credits. Live value from [UserDataRepository.getUserDataFlow],
 *                       updated optimistically from server API responses on Layer 2/3 success.
 *                       Hidden in UI when ≤ 0 (loading state or genuinely empty).
 * @param showPricingSheet  Whether the pricing help bottom sheet is visible.
 * @param showSettingsSheet Whether the chat settings bottom sheet is visible.
 * @param deepThinkingEnabled When true, all queries bypass Layer 1+2 and go straight to Layer 3
 *                            (completeFreeForm, 3 credits each). Persisted in DataStore.
 * @param isProcessing  True while the router is classifying / dispatching (disables Send).
 * @param feedbackTarget    Non-null when the feedback sheet is open for this assistant message.
 * @param feedbackText      Current text typed in the feedback input field.
 * @param isSubmittingFeedback True while the feedback is being submitted (disables Submit button).
 * @param pendingAttachments List of files the user has picked but not yet sent.
 *                           Shown as a chip strip above the input row. Cleared on send/cancel.
 * @param attachmentPickerType Non-null while an attachment picker flow is in progress.
 *                             Used as a trigger-flag (trigger-flag pattern, item-attachments solution):
 *                             UI reads this value in LaunchedEffect, launches the appropriate
 *                             platform picker, then sends OnAttachmentPickerTriggered to reset.
 * @param isRecording       True while the user is holding the mic button (voice recording).
 *                          Phase 1 only bookkeeps this value — recording infra lives in Phase 3.
 * @param voiceRecordingError Non-null when the last recording attempt failed.
 * @param isTranscribing    True while a voice recording is being sent to the transcription
 *                          Cloud Function. Input field and action buttons are disabled during
 *                          this state; a progress indicator replaces the mic/send button.
 */
data class ChatScreenState(
    val messages: List<ChatMessage> = emptyList(),
    val inputText: String = "",
    val pendingChoice: PendingChoice? = null,
    val creditBalance: Int = 0,
    val isPremium: Boolean = false,
    val showPricingSheet: Boolean = false,
    val showSettingsSheet: Boolean = false,
    val showFeaturesSheet: Boolean = false,
    val deepThinkingEnabled: Boolean = false,
    val isProcessing: Boolean = false,
    val feedbackTarget: ChatMessage? = null,
    val feedbackText: String = "",
    val isSubmittingFeedback: Boolean = false,
    // ── Attachment state (Phase 1: domain/VM only; UI picker lives in Phase 3) ──
    val pendingAttachments: List<ChatAttachment> = emptyList(),
    val attachmentPickerType: AttachmentSource? = null,
    val isRecording: Boolean = false,
    val voiceRecordingError: String? = null,
    val isTranscribing: Boolean = false,
    /**
     * Checklist ID that was active when the sheet was opened from [ChecklistDetailScreen].
     * Used to bias Layer-1/Layer-2/Layer-3 requests to this checklist by default.
     * Null when the sheet is opened from [MainScreen] with no focus context.
     */
    val contextChecklistId: Long? = null,
    /**
     * WHICH SCREEN the dock was opened over. Together with [contextChecklistId] this is the whole
     * of "where is the user": an open checklist wins, otherwise the v2 shell tab decides.
     *
     * [ChatSurface.Unknown] in the control arm and on any non-tab route ⇒ every screen-aware
     * behaviour degrades to the pre-experiment path, and nothing extra reaches the wire.
     */
    val contextSurface: ChatSurface = ChatSurface.Unknown,
    /**
     * Name of the checklist the user chose as their chat default ("Remember my choice"), or null
     * when the chat still asks every time. Resolved from the persisted id against the live
     * checklists, so a deleted list resolves back to null and the chat resumes asking.
     * Drives the chat-settings reset row — a remembered default MUST be visible and clearable.
     */
    val defaultChecklistName: String? = null,
    /**
     * The BCP-47 primary subtag ("en", "es", "hi", …) of the language the user EXPLICITLY pinned
     * for AI replies, or null for "Auto" (the default — the server matches the message language).
     * Loaded from DataStore on VM init and forwarded to Layer-3 as `response_language` only when
     * non-null. The endonym shown in settings is resolved from [ChatLanguageOption.ALL] by code.
     */
    val responseLanguage: String? = null,
    /** Whether the response-language picker bottom sheet is visible (opened from chat settings). */
    val showResponseLanguageSheet: Boolean = false,
    /**
     * The out-of-credits banner pinned above the input on both chat surfaces, or null when the
     * wallet is not known to be empty. Derived by the ViewModel (balance + 402 latch + credits
     * config) — see [OutOfCreditsBannerState] for the rule. Hidden by the dock in item-create mode.
     */
    val outOfCredits: OutOfCreditsBannerState? = null,
    /** Numbers for the start screen, refreshed on every open; null → neutral headline. */
    val start: ChatStartSummary? = null,
    /** What the draft would be as a task; read [visibleTaskSuggestion], not this. */
    val taskSuggestion: ChatTaskSuggestion? = null,
) : State {
    /**
     * The draft card above the composer. Hidden whenever it is not about the text in the field right now:
     * after a send or a prefill, with files attached, while recording or answering, under a question.
     */
    val visibleTaskSuggestion: ChatTaskSuggestion?
        get() = taskSuggestion?.takeIf {
            it.input == inputText && !isProcessing && !isRecording && !isTranscribing &&
                pendingAttachments.isEmpty() && (pendingChoice == null || pendingChoice.isPostAction)
        }

    /** True when the Send button should be active (text entered OR attachments pending). */
    val canSend: Boolean get() = inputText.isNotBlank() || pendingAttachments.isNotEmpty()
}

/**
 * Presentation wrapper around a [ChatChoice] with the transient interaction state that the
 * [AiChoiceResponse] composable needs. The domain [ChatChoice] is built by the ViewModel
 * (strings already resolved); this adds the per-render UI state.
 *
 * @param choice      The localized prompt + choice chips (and optional escape chip).
 * @param executingId Non-null while a chip is being executed — the matching chip shows a
 *                    spinner and the whole block becomes non-interactive (one tap only).
 * @param executingLabel Localized loading label for the executing chip ("Creating…" / "Deleting…"),
 *                    resolved by the ViewModel where the action type is known. Null until a chip
 *                    is tapped; the chip falls back to a generic "Working…" if absent.
 * @param editText    Non-null when the inline edit field is open (replaces the chips with an
 *                    [OutlinedTextField]; the primary chip relabels to "confirm"). Null = chips.
 * @param batchItems  Non-null for the agent-batch choice: the numbered list of proposed actions
 *                    rendered inside the prompt bubble (destructive lines error-tinted). Null for
 *                    single-action / ambiguous-match choices.
 * @param showMemoryToggle True only on the which-list picker for an ADD: the one case where the
 *                    user's pick is a reusable routing default. Never on delete / reminder /
 *                    attach / create (destructive or one-off), and never on the D1 post-action
 *                    move — that is a correction of a mistake, not a preference to learn from.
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
     * on the user.
     *
     * Why the UI needs this: a *question* hides the input row on purpose — its chips (including the
     * escape chip, which dismisses and brings the input back) are the only sane interaction. A
     * post-action block has NO escape chip, so reusing that rule trapped the chat — the offer stayed
     * up, the input stayed hidden, and the only way out was Back, which collapsed the whole dock.
     */
    val isPostAction: Boolean
        get() = choice.options.any {
            it.action is ChoiceAction.Undo ||
                it.action is ChoiceAction.MoveToList ||
                it.action is ChoiceAction.MoveTo
        }

    /**
     * True when this block asks a QUESTION carrying typed object rows (D2). The dock uses it to
     * pick its scroll anchor and its height cap: a question must show its object, so the frame
     * anchors to the TOP — auto-scrolling to the bottom would leave bare chips ("cancel WHAT?").
     */
    val hasObjectRows: Boolean get() = choice.objectRows.isNotEmpty()

    /**
     * True when the pending action creates a checklist — the inline edit field is then naming a
     * list, not fixing an item, and takes the "List name" label.
     */
    val isCreatingChecklist: Boolean
        get() = choice.options.any {
            (it.action as? ChoiceAction.Execute)?.toolCall is ToolCall.CreateChecklist
        }
}

/**
 * One line in the agent-batch choice prompt.
 *
 * @param text         Human-readable description of the action (from [ToolCallPreviewRenderer]).
 * @param isDestructive When true (e.g. delete_item), the line is tinted red / prefixed with a
 *                      warning icon so the user can spot irreversible operations at a glance.
 */
data class AgentPlanItem(val text: String, val isDestructive: Boolean = false)

// ---------------------------------------------------------------------------
// Intent
// ---------------------------------------------------------------------------

sealed interface ChatScreenIntent : Intent {
    /** Stop waiting for the answer in flight. The user's message and what is already done stay. */
    data object OnStopAnswer : ChatScreenIntent

    /** "Add" on the draft card: the text goes to the Inbox, without the AI and without credits. */
    data object OnAddDraftAsTask : ChatScreenIntent

    /** The cross on the draft card's date: the words stay in the text, the task has no date. */
    data object OnDismissDraftDate : ChatScreenIntent

    /** "Save as a task" under a failed answer; the text is that message's `retryText`. */
    data class OnSaveAsTask(val messageId: String) : ChatScreenIntent

    /** User typed in the input field. */
    data class OnInputChange(val text: String) : ChatScreenIntent

    /**
     * Programmatically seed the input field with [text] (caret moved to the end by the UI).
     * Emitted by App.kt when a home-screen quick-action chip pre-fills the dock input
     * (e.g. LINK → "Create a list from: ", REMIND → "Remind me to "). Does NOT send —
     * the user reviews / completes the phrase, then taps Send. Differs from [OnInputChange]
     * only in intent/audit clarity (both set [ChatScreenState.inputText]); a distinct intent
     * keeps quick-action prefill traceable and avoids overloading the user-typing path.
     */
    data class OnPrefillInput(
        val text: String,
        /**
         * True for a seed that is a reasoning request (start-screen rows "Fit everything into today",
         * "Find what can wait"): sent UNCHANGED it goes straight to the agent, like
         * [OnPrefillAndSend.forceAgent] — the classifier mis-tags such requests as a search
         * ("Nothing matches"). Once the user edits the text it is an ordinary message.
         */
        val forceAgent: Boolean = false,
    ) : ChatScreenIntent

    /**
     * Seed the input with [text] and immediately dispatch it (prefill + Send in one step).
     * Used by the PLAN_DAY quick-action ("What should I do today?") so the answer appears in
     * the dock without the user retyping. Setting state then sending is safe because state
     * updates are synchronous and [handleSend] reads the freshly-set [ChatScreenState.inputText].
     *
     * @param forceAgent When true, the message bypasses Layer 1/2 classification and goes
     *                   straight to the reasoning agent ([runAgentTurn], Layer 3). Used by the
     *                   checklist-detail reasoning chips (What's missing? / Summary / Add items):
     *                   their intent is already known to be a free-form question about the open
     *                   checklist, so classifying them is not just wasteful but actively harmful —
     *                   Layer 1/2 mis-route them to FindItems ("Nothing matches") or Unknown.
     *                   Default false preserves the existing PLAN_DAY behaviour (normal classify).
     */
    data class OnPrefillAndSend(
        val text: String,
        val forceAgent: Boolean = false,
    ) : ChatScreenIntent

    /** User tapped Send (or IME action) with non-blank input. */
    data object OnSendClick : ChatScreenIntent

    /** User tapped the "?" pricing help icon in the top bar. */
    data object OnHelpClick : ChatScreenIntent

    /** User dismissed the pricing help bottom sheet. */
    data object OnHelpDismiss : ChatScreenIntent

    /** User tapped the "?" features help icon in the input row leading position. */
    data object OnFeaturesHelpClick : ChatScreenIntent

    /** User dismissed the features help bottom sheet. */
    data object OnFeaturesHelpDismiss : ChatScreenIntent

    /**
     * User tapped a choice chip in the [AiChoiceResponse] block. [optionId] is the id of the
     * tapped [ChoiceOption] (either one of [ChatChoice.options] or [ChatChoice.escape]). The
     * ViewModel resolves it to a [ChoiceAction] and executes immediately (Execute / ExecuteAll /
     * FreeForm / Edit / Dismiss).
     */
    data class OnChoiceSelected(val optionId: String) : ChatScreenIntent

    /**
     * User dismissed the pending choice (escape chip, or back gesture). Clears the choice and
     * emits a visible response — silent dismiss is FORBIDDEN (CLAUDE.md). For an agent-batch
     * choice this also resolves the suspended agent decision with `false` (declined).
     */
    data object OnChoiceDismissed : ChatScreenIntent

    /**
     * User flipped "Remember my choice" on the which-list picker. Only bookkeeps the checkbox —
     * nothing is persisted until a candidate chip is actually tapped, because the preference is
     * "add to THAT list from now on" and there is no "that list" until one is chosen.
     */
    data class OnChoiceMemoryToggle(val enabled: Boolean) : ChatScreenIntent

    /**
     * User tapped "Ask me every time" in chat settings — clears the remembered default list.
     * The escape hatch for [OnChoiceMemoryToggle]; without it the preference is a one-way trap.
     */
    data object OnResetDefaultChecklist : ChatScreenIntent

    /** User edited the text inside the inline edit field of the pending choice. */
    data class OnChoiceEditChange(val text: String) : ChatScreenIntent

    /**
     * User confirmed the inline edit (tapped the relabelled primary chip). Applies the edited
     * text to the choice's Execute tool call and dispatches it. A blank edit shows a hint
     * snackbar instead of silently dropping (CLAUDE.md silent-skip guard).
     */
    data object OnChoiceEditConfirmed : ChatScreenIntent

    /**
     * ChatRoute round-trip for localised assistant messages: ViewModel emits
     * [ChatScreenSideEffect.ShowAssistantMessage] with a string-resource key,
     * ChatRoute resolves it via stringResource() in Composable scope, then
     * sends it back here so the message lands in the chat history.
     * [linkedChecklistId] is preserved through the round-trip so the bubble
     * can show an "Open checklist" button for successful write-intent outcomes.
     * [askAiForText] is preserved so the bubble can show an "Ask AI" button
     * for Unknown-intent responses that should offer Layer 3 escalation.
     * [routedLayer] is preserved so the appended assistant message carries the tier that
     * produced it — thumb_up / thumb_down analytics read `ChatMessage.routedLayer`, and a null
     * here is exactly the "unknown" that masked 86% of chat feedback before this round-trip.
     */
    data class AppendAssistantMessage(
        val text: String,
        val linkedChecklistId: Long? = null,
        val askAiForText: String? = null,
        val retryText: String? = null,
        val routedLayer: RoutingLayer? = null,
    ) : ChatScreenIntent

    /** User tapped the back / navigation icon. */
    data object OnBackClick : ChatScreenIntent

    /** User tapped the settings gear icon in the top bar. */
    data object OnSettingsClick : ChatScreenIntent

    /** User dismissed the chat settings bottom sheet. */
    data object OnSettingsDismiss : ChatScreenIntent

    /** User toggled the "Deep Thinking" switch in the settings sheet. */
    data class OnDeepThinkingToggle(val enabled: Boolean) : ChatScreenIntent

    /** User tapped the "Response language" row in chat settings — opens the language picker sheet. */
    data object OnResponseLanguageClick : ChatScreenIntent

    /**
     * User picked a reply language in the picker. [code] is a BCP-47 primary subtag, or null to
     * reset to "Auto" (server decides). Persisted to DataStore; the init {} collector mirrors it
     * back into state, and it is forwarded to Layer-3 as `response_language` only when non-null.
     */
    data class OnResponseLanguageSelected(val code: String?) : ChatScreenIntent

    /** User dismissed the response-language picker sheet without changing the selection. */
    data object OnResponseLanguagePickerDismiss : ChatScreenIntent

    data object OnClearChat : ChatScreenIntent

    /** User tapped the feedback icon on an assistant bubble — opens the feedback sheet. */
    data class OnFeedbackOpen(val message: ChatMessage) : ChatScreenIntent

    /** User tapped thumb-up on an assistant bubble — fire-and-forget analytics, no UI. */
    data class OnThumbUpClick(val message: ChatMessage) : ChatScreenIntent

    /** User is typing in the feedback text field. */
    data class OnFeedbackTextChange(val text: String) : ChatScreenIntent

    /** User tapped Submit in the feedback sheet. */
    data object OnFeedbackSubmit : ChatScreenIntent

    /** User dismissed the feedback sheet (drag, scrim tap, or Cancel button). */
    data object OnFeedbackDismiss : ChatScreenIntent

    /** User tapped the "Open checklist" deeplink button on an assistant bubble. */
    data class OnOpenChecklist(val checklistId: Long) : ChatScreenIntent

    /**
     * User tapped the "Ask AI" button on an Unknown-intent assistant bubble.
     * Escalates [text] (the original user input) to Layer 3 via [completeFreeForm].
     * This is an explicit opt-in to spend 3 credits — we never auto-burn on Unknown.
     */
    data class OnAskAiFallback(val text: String) : ChatScreenIntent

    /**
     * User tapped "Get Pro" on the out-of-credits banner ([OutOfCreditsBannerState.Free]).
     * Emits [ChatScreenSideEffect.NavigateToPaywall] with [ChatScreenSideEffect.NavigateToPaywall.SOURCE_INSUFFICIENT_CREDITS]
     * — the conversion moment the Layer 1 disconnect was accepted to buy
     * (docs/decisions/2026-07-15-remove-ai-chat-layer1.md) — plus `ai_chat_out_of_credits_cta_tapped`.
     */
    data object OnPaywallCtaClick : ChatScreenIntent

    /**
     * User tapped "Sign in" on the out-of-credits banner ([OutOfCreditsBannerState.Guest], web only).
     * Emits [ChatScreenSideEffect.RequestGoogleSignIn]; the host runs its existing sign-in flow (its
     * failure snackbar included). The banner disappears by itself once the linked balance arrives.
     */
    data object OnOutOfCreditsSignInClick : ChatScreenIntent

    /**
     * User tapped "Retry" on a recoverable error reply (offline / service / timeout — F1).
     * Re-sends [text] (the original user message that failed) through the normal send pipeline,
     * so it is classified / dispatched exactly like a fresh send. A new user bubble is appended —
     * an honest "I sent it again", not a silent in-place retry.
     */
    data class OnRetryClick(val text: String) : ChatScreenIntent

    // ── Attachment intents (Phase 1: VM domain logic; picker UI lives in Phase 3) ──

    /**
     * User tapped an attachment-type button (Image / PDF / Text / Audio).
     * ViewModel sets [ChatScreenState.attachmentPickerType] as a trigger-flag
     * (trigger-flag pattern from item-attachments solution): the UI's LaunchedEffect
     * watches this field, launches the platform picker, then sends [OnAttachmentPickerTriggered]
     * to reset the flag.
     */
    data class OnPickAttachment(val source: AttachmentSource) : ChatScreenIntent

    /**
     * Sent by the UI after it has consumed [ChatScreenState.attachmentPickerType] to launch
     * the platform picker. Resets the trigger-flag so a second LaunchedEffect doesn't re-fire.
     */
    data object OnAttachmentPickerTriggered : ChatScreenIntent

    /**
     * The platform picker returned a selected file. ViewModel appends it to
     * [ChatScreenState.pendingAttachments] (up to the per-message quota).
     */
    data class OnAttachmentPicked(val attachment: ChatAttachment) : ChatScreenIntent

    /** User tapped the × chip on a pending attachment. Removes it from the list. */
    data class OnRemoveAttachment(val sourcePath: String) : ChatScreenIntent

    /**
     * User pressed-and-held the mic button (voice recording start).
     * ViewModel flips [ChatScreenState.isRecording] to true and logs the funnel start.
     * It emits NO side effect: the gesture host is the only caller of the recorder's `start()`
     * (which also owns the permission request), so a ViewModel-driven start would be a second one.
     */
    data object OnVoiceRecordingStarted : ChatScreenIntent

    /**
     * The finger left the mic while the recorder's start was still pending (a permission prompt is
     * on screen). Clears [ChatScreenState.isRecording] only, so the recording UI stops at once
     * instead of ticking until the prompt is answered. NOT a terminal outcome: no analytics, no
     * snackbar — the press's single [OnVoiceRecordingStopped] still arrives when the start settles.
     */
    data object OnVoicePressReleasedBeforeStart : ChatScreenIntent

    /**
     * The recorder delivered its terminal callback for the current press.
     * ViewModel flips [ChatScreenState.isRecording] to false and, when [recordingPath]
     * is non-null, sends the file to the transcription Cloud Function
     * ([AiChatRepository.transcribeAudio]) and appends the resulting text to the
     * input field so the user can review and edit before sending.
     *
     * A null [recordingPath] means no audio was produced; [cancelReason] says why and picks both
     * the snackbar and the analytics `reason`. A null [cancelReason] with a null path is read as
     * [VoiceCancelReason.USER_CANCELLED]. Never a silent skip — every reason shows a snackbar.
     */
    data class OnVoiceRecordingStopped(
        val recordingPath: String?,
        val mimeType: String = "audio/m4a",
        val cancelReason: VoiceCancelReason? = null,
    ) : ChatScreenIntent

    /**
     * Seed the chat session with WHERE it was opened — both halves at once.
     *
     * Called by App.kt when the dock opens (or when the screen behind it changes). The ViewModel
     * stores [checklistId] as the "active context" so Layer-1/Layer-2/Layer-3 requests default to
     * that checklist, and [surface] as the screen the dock is anchored to, which is what makes the
     * Inbox and the day addressable at all (neither is in `ChecklistRepository.projects`).
     *
     * Deliberately ONE intent, not two. Two intents writing overlapping context is how a fresh
     * checklist id ends up paired with a stale surface; here the pair is always written together
     * or not at all.
     *
     * Pass `checklistId = null` to clear the checklist context (dock opened from a tab screen with
     * no list in focus); [surface] then decides on its own.
     */
    /**
     * The screen that was behind the chat is gone (dock closed, or the full-screen route opened).
     *
     * Clears ONLY [ChatScreenState.contextSurface], deliberately leaving `contextChecklistId` alone.
     * The surface is what makes the Inbox and the day addressable, so a stale one silently retargets
     * writes into the system Inbox from a screen that shows no inbox — that must be reset. The
     * checklist id must NOT be: before screen-awareness existed, the id survived a dock close, and
     * the control arm's dispatch destinations are the frozen baseline of a live A/B. Clearing both
     * here would move where a hintless write lands in the arm this work is supposed to leave
     * untouched — which is exactly the regression the surface reset was introduced to prevent, only
     * pointed at the other arm.
     */
    data object OnScreenSurfaceCleared : ChatScreenIntent

    data class OnSetScreenContext(
        val checklistId: Long?,
        val surface: ChatSurface = ChatSurface.Unknown,
    ) : ChatScreenIntent

    /**
     * The chat surface became visible — fire once per open (analytics funnel entry).
     *
     * Emitted from the composition root of each entry point: [ChatRoute] (full-screen,
     * `source="screen"`) and the inline dock in `App.kt` (`source="dock"`). NOT fired from
     * the ViewModel's `init`: the ViewModel is an App-scoped singleton, so `init` runs once
     * per process and would under-count opens. The handler emits
     * [AnalyticsEvents.Chat.OPENED] + `screenView(CHAT)`.
     *
     * @param source Where the chat was opened from ("screen", "dock", or a future deeplink tag).
     */
    data class OnChatOpened(val source: String) : ChatScreenIntent

    /**
     * The chat left the screen — the pair of [OnChatOpened], sent by the host on the open → closed
     * transition (never on backgrounding or Activity recreation). Fires
     * [AnalyticsEvents.Chat.CLOSED]; the milestone review prompt for the first AI answer waits on it.
     *
     * @param source Same values as [OnChatOpened.source] ("screen", "dock").
     */
    data class OnChatClosed(val source: String) : ChatScreenIntent
}

// ---------------------------------------------------------------------------
// Voice recording outcome
// ---------------------------------------------------------------------------

/**
 * Why a mic press ended without audio. [analyticsValue] is the `reason` parameter of
 * `ai_chat_voice_cancelled`, so a broken recorder is no longer counted as a user cancel.
 */
enum class VoiceCancelReason(val analyticsValue: String) {
    /** Slide-up cancel, or a release the recorder reported as a plain null result. */
    USER_CANCELLED("user_cancelled"),
    TOO_SHORT("too_short"),
    PERMISSION_DENIED("permission_denied"),
    PERMISSION_DENIED_PERMANENTLY("permission_denied_permanently"),
    /** The permission dialog ate the press; nothing was recorded and nothing was cancelled. */
    PERMISSION_JUST_GRANTED("permission_just_granted"),
    RECORDER_ERROR("recorder_error"),
}

/**
 * Maps an `onError` string of `rememberAudioRecorderLauncher` to a [VoiceCancelReason].
 * Anything that is not a known [AudioRecorderErrorCodes] constant is a recorder failure message.
 */
fun voiceCancelReasonFor(errorCode: String): VoiceCancelReason = when (errorCode) {
    AudioRecorderErrorCodes.PERMISSION_DENIED -> VoiceCancelReason.PERMISSION_DENIED
    AudioRecorderErrorCodes.PERMISSION_DENIED_PERMANENTLY -> VoiceCancelReason.PERMISSION_DENIED_PERMANENTLY
    AudioRecorderErrorCodes.PERMISSION_GRANTED_PRESS_AGAIN -> VoiceCancelReason.PERMISSION_JUST_GRANTED
    AudioRecorderErrorCodes.RECORDING_TOO_SHORT -> VoiceCancelReason.TOO_SHORT
    else -> VoiceCancelReason.RECORDER_ERROR
}

// ---------------------------------------------------------------------------
// SideEffect
// ---------------------------------------------------------------------------

sealed interface ChatScreenSideEffect : SideEffect {
    /** Show a snackbar with a localised message. [messageKey] maps to a string resource key. */
    data class ShowSnackbar(val messageKey: String) : ChatScreenSideEffect

    /**
     * Ask ChatRoute to resolve a localised assistant message and append it to the chat.
     * Avoids hardcoded EN strings in ViewModel — Composable scope owns string-resource lookup.
     * Optional [args] support `%1$s` / `%2$s` etc. placeholder substitution.
     * [linkedChecklistId] is forwarded to [ChatMessage] so the bubble can show an "Open
     * checklist" deeplink button for successful write-intent dispatch outcomes.
     * [askAiForText] is forwarded when the assistant message is an Unknown-intent response;
     * the bubble shows an "Ask AI" TextButton that escalates to Layer 3 explicitly.
     * A turn refused for lack of credits never comes through here: its answer is
     * [ChatScreenState.outOfCredits] + [OutOfCreditsRefused], not a bubble.
     */
    data class ShowAssistantMessage(
        val messageKey: String,
        val args: List<String> = emptyList(),
        val linkedChecklistId: Long? = null,
        val askAiForText: String? = null,
        /**
         * The user text to re-send when the user taps "Retry" on this reply (F1 recoverable errors:
         * offline / service / timeout). Non-null makes the bubble show a "Retry" chip that dispatches
         * [OnRetryClick]. Only set on the connectivity-error emit sites in [ChatViewModel].
         */
        val retryText: String? = null,
        /**
         * The routing tier that produced this reply, forwarded through the ChatRoute round-trip onto
         * [ChatMessage.routedLayer] so thumb_up / thumb_down analytics can report `routed_layer`
         * instead of "unknown". Null only where the layer is genuinely indeterminate (an unexpected
         * transport failure that never reached a tier). See [AppendAssistantMessage.routedLayer].
         */
        val routedLayer: RoutingLayer? = null,
    ) : ChatScreenSideEffect

    /** Navigate back (handled by the host NavController). */
    data object NavigateBack : ChatScreenSideEffect

    /**
     * The server refused a send for lack of credits (HTTP 402 on a chat turn or on voice
     * transcription). [ChatScreenState.outOfCredits] already holds the banner; this one-shot is the
     * visible response to THIS tap: the host nudges (pulses) the banner and announces
     * `chat_out_of_credits_not_sent` ("Not sent.") through its live region. Fired on every refusal,
     * including when the banner was already up — a repeated tap must not look ignored.
     */
    data object OutOfCreditsRefused : ChatScreenSideEffect

    /**
     * The web guest tapped "Sign in" on the out-of-credits banner. The host runs its existing Google
     * sign-in (`handleSignIn` in App.kt, which shows its own failure snackbar).
     */
    data object RequestGoogleSignIn : ChatScreenSideEffect

    /** Navigate to [ChecklistDetail] for the given checklist (triggered by "Open checklist" button). */
    data class NavigateToChecklist(val checklistId: Long) : ChatScreenSideEffect

    // ── Attachment side-effects (Phase 1 contract; UI wiring lives in Phase 3) ──

    /**
     * Ask the UI to open a platform file picker for the given [source] type.
     * Emitted as an alternative to the trigger-flag approach when the caller
     * prefers SideEffect-driven picker opening (e.g. in test harnesses).
     * Phase 3 implementation choice: either this SideEffect OR trigger-flag; only one path needed.
     */
    data class OpenFilePicker(val source: AttachmentSource) : ChatScreenSideEffect

    /**
     * Navigate to the paywall, tagging WHY for the `paywall_shown` funnel.
     *
     * [source] is carried by the effect rather than hardcoded per host because the two chat
     * surfaces (the App.kt dock and the full-screen ChatRoute) reach the paywall from two
     * different places, and a host-side literal silently merged them: a user who *hit the credit
     * limit* and a user who *tapped the credits chip* both reported "chat_credits_chip". The
     * Layer 1 disconnect (docs/decisions/2026-07-15-remove-ai-chat-layer1.md) is priced on
     * exactly that distinction — "paywall_shown with source=chat, expect a rise in users hitting
     * the limit" is its post-release monitoring signal, so merging the two answers the ADR's
     * question with the wrong number.
     *
     * Emitters: [ChatScreenIntent.OnPaywallCtaClick] ([SOURCE_INSUFFICIENT_CREDITS]) and the
     * credits chip in the top bar ([SOURCE_CREDITS_CHIP], invoked host-side). A new emitter must
     * bring its own source constant — do not reuse one of these.
     *
     * (The pre-2026-07-16 KDoc credited a `RequiresPremium` dispatch outcome; nothing ever
     * emitted it from there, so this effect was dead code until the out-of-credits CTA.)
     */
    data class NavigateToPaywall(val source: String) : ChatScreenSideEffect {
        companion object {
            /** The user ran out of AI credits and tapped "Get Pro" on the out-of-credits banner. */
            const val SOURCE_INSUFFICIENT_CREDITS = "chat_insufficient_credits"

            /** The user tapped the credit-balance chip in the chat top bar, unprompted. */
            const val SOURCE_CREDITS_CHIP = "chat_credits_chip"
        }
    }
}

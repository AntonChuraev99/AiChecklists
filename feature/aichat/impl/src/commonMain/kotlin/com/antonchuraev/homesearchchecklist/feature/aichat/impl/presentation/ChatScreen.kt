package com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.chat_about_list
import aichecklists.core.designsystem.generated.resources.chat_composer_hint
import aichecklists.core.designsystem.generated.resources.chat_tasks_always_free
import aichecklists.core.designsystem.generated.resources.main_prompt_link_prefill
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.ChatComposerCard
import com.antonchuraev.homesearchchecklist.desingsystem.containers.adaptiveContentWidth
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.ChatSurfaceTone
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalChatSurfaceTone
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.AttachmentSource
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatChoice
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatMessage
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatRole
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChoiceAction
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChoiceOption
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChoiceRole
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.RoutingLayer
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ToolCall
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components.AiChatFeaturesHelpSheet
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components.AiChatPricingHelpSheet
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components.ChatAttachmentChipStrip
import com.antonchuraev.homesearchchecklist.desingsystem.components.credits.OutOfCreditsBanner
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components.ctaIntent
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components.ChatAttachmentSourceSheet
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components.ChatFeedbackSheet
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components.ChatResponseLanguageSheet
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components.ChatSettingsSheet
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components.ChatHeader
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components.ChatHeaderNavigation
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components.ChatTaskCard
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components.ChatThinkingRow
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components.ChatMessageBubble
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components.AiChoiceResponse
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components.AttachedChoiceActions
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource

/**
 * AI Chat screen — stateless composable.
 *
 * Receives [state] from the ViewModel (or a mock for previews) and emits
 * user actions via [onIntent]. The ViewModel is wired by android-expert in Phase B.
 *
 * [ChatHeader] over [ChatContent] on the page background (design refresh 2026-12-24 §3).
 *
 * When [state.showPricingSheet] is true, [AiChatPricingHelpSheet] is overlaid.
 *
 * Auto-scroll behaviour: whenever [state.messages] grows, the list scrolls to the
 * last item so the newest message is always visible (standard chat convention).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    state: ChatScreenState,
    onIntent: (ChatScreenIntent) -> Unit,
    drawerState: DrawerState? = null,
    onNavigateToPaywall: (() -> Unit)? = null,
    onAttachmentSourcePicked: ((AttachmentSource) -> Unit)? = null,
    onVoiceRecordingStarted: (() -> Unit)? = null,
    onVoiceRecordingStopped: (() -> Unit)? = null,
    onVoiceRecordingCancelled: (() -> Unit)? = null,
    outOfCreditsNudge: Int = 0,
    modifier: Modifier = Modifier,
    voiceLevel: (() -> Float)? = null,
    onNewList: (() -> Unit)? = null,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    // Attachment source sheet — local UI state, not in ViewModel
    var showAttachmentSourceSheet by remember { mutableStateOf(false) }

    // Drag-cancel state for recording overlay label
    var isDragCancel by remember { mutableStateOf(false) }

    val recordingDurationMs = rememberRecordingDurationMs(state.isRecording)

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
        containerColor = MaterialTheme.colorScheme.surface,
        // The bottom inset is owned by [ChatContent] (composer), the top one by [ChatHeader]. The
        // snackbar host pads the nav bar itself, since the scaffold does not reserve it.
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets
            .only(WindowInsetsSides.Horizontal),
        snackbarHost = {
            SnackbarHost(snackbarHostState, modifier = Modifier.navigationBarsPadding())
        },
        topBar = {
            ChatHeader(
                navigation = if (drawerState != null) ChatHeaderNavigation.Menu else ChatHeaderNavigation.Back,
                onNavigationClick = {
                    if (drawerState != null) {
                        scope.launch { drawerState.open() }
                    } else {
                        onIntent(ChatScreenIntent.OnBackClick)
                    }
                },
                creditBalance = state.creditBalance,
                onCreditsClick = { onIntent(ChatScreenIntent.OnHelpClick) },
                onSettingsClick = { onIntent(ChatScreenIntent.OnSettingsClick) },
            )
        },
    ) { scaffoldPadding ->
        ChatContent(
            state = state,
            onIntent = onIntent,
            listState = listState,
            recordingDurationMs = recordingDurationMs,
            isDragCancel = isDragCancel,
            onDragCancelChanged = { isDragCancel = it },
            onAttachmentSourceSheet = { showAttachmentSourceSheet = true },
            onPhotoClick = {
                onIntent(ChatScreenIntent.OnPickAttachment(AttachmentSource.Image))
                onAttachmentSourcePicked?.invoke(AttachmentSource.Image)
            },
            onVoiceRecordingStarted = onVoiceRecordingStarted,
            onVoiceRecordingStopped = onVoiceRecordingStopped,
            onVoiceRecordingCancelled = onVoiceRecordingCancelled,
            outOfCreditsNudge = outOfCreditsNudge,
            voiceLevel = voiceLevel,
            modifier = Modifier
                .fillMaxSize()
                .padding(scaffoldPadding),
        )
    }

    // Attachment source sheet — presented above scaffold when user taps the clip icon
    if (showAttachmentSourceSheet) {
        val linkPrefill = stringResource(Res.string.main_prompt_link_prefill)
        ChatAttachmentSourceSheet(
            onSourceSelected = { source ->
                showAttachmentSourceSheet = false
                onIntent(ChatScreenIntent.OnPickAttachment(source))
                onAttachmentSourcePicked?.invoke(source)
            },
            onDismiss = { showAttachmentSourceSheet = false },
            onLink = { onIntent(ChatScreenIntent.OnPrefillInput(linkPrefill, false)) },
            onNewList = onNewList,
        )
    }

    ChatInfoSheets(state = state, onIntent = onIntent, onNavigateToPaywall = onNavigateToPaywall)

    // Feedback sheet overlay — opens when user taps the RateReview icon on an assistant bubble
    state.feedbackTarget?.let { target ->
        val previousUserQuestion = remember(state.messages, target.id) {
            val idx = state.messages.indexOfFirst { it.id == target.id }
            state.messages.take(idx.coerceAtLeast(0)).lastOrNull { it.role == ChatRole.User }?.content
        }
        ChatFeedbackSheet(
            target = target,
            previousUserQuestion = previousUserQuestion,
            feedbackText = state.feedbackText,
            isSubmitting = state.isSubmittingFeedback,
            onTextChange = { onIntent(ChatScreenIntent.OnFeedbackTextChange(it)) },
            onSubmit = { onIntent(ChatScreenIntent.OnFeedbackSubmit) },
            onDismiss = { onIntent(ChatScreenIntent.OnFeedbackDismiss) },
        )
    }
}

/**
 * The sheets behind the chat's header: pricing (credits), settings, features help and the reply
 * language. Hosted by [ChatScreen] and by the app-level chat page, so both offer the same settings.
 */
@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun ChatInfoSheets(
    state: ChatScreenState,
    onIntent: (ChatScreenIntent) -> Unit,
    onNavigateToPaywall: (() -> Unit)?,
) {
    // Pricing sheet overlay — conditionally shown above the scaffold
    if (state.showPricingSheet) {
        AiChatPricingHelpSheet(
            onDismiss = { onIntent(ChatScreenIntent.OnHelpDismiss) },
            // The old header credits chip's paywall route, now one hop further (chip → sheet → Get
            // more). Same host callback ⇒ same paywall source tag, the funnel series continues.
            onGetMoreClick = onNavigateToPaywall?.let { navigate ->
                {
                    onIntent(ChatScreenIntent.OnHelpDismiss)
                    navigate()
                }
            },
        )
    }

    // Features sheet overlay — opens from the Settings sheet's "How to use AI Chat" row
    if (state.showFeaturesSheet) {
        AiChatFeaturesHelpSheet(
            onDismiss = { onIntent(ChatScreenIntent.OnFeaturesHelpDismiss) },
        )
    }

    // Settings sheet overlay — opens from the gear icon in the top bar
    if (state.showSettingsSheet) {
        ChatSettingsSheet(
            creditBalance = state.creditBalance,
            isPremium = state.isPremium,
            deepThinkingEnabled = state.deepThinkingEnabled,
            onDeepThinkingToggle = { onIntent(ChatScreenIntent.OnDeepThinkingToggle(it)) },
            onGetMoreClick = {
                onIntent(ChatScreenIntent.OnSettingsDismiss)
                onNavigateToPaywall?.invoke()
            },
            onClearChat = { onIntent(ChatScreenIntent.OnClearChat) },
            onDismiss = { onIntent(ChatScreenIntent.OnSettingsDismiss) },
            responseLanguageCode = state.responseLanguage,
            onResponseLanguageClick = { onIntent(ChatScreenIntent.OnResponseLanguageClick) },
            defaultChecklistName = state.defaultChecklistName,
            onResetDefaultChecklist = { onIntent(ChatScreenIntent.OnResetDefaultChecklist) },
            onFeaturesHelpClick = {
                onIntent(ChatScreenIntent.OnSettingsDismiss)
                onIntent(ChatScreenIntent.OnFeaturesHelpClick)
            },
        )
    }

    // Response-language picker — a sibling above the settings sheet (drill-in). Selecting a
    // language persists it and closes only this sheet; the settings row updates reactively.
    if (state.showResponseLanguageSheet) {
        ChatResponseLanguageSheet(
            currentCode = state.responseLanguage,
            onSelect = { code -> onIntent(ChatScreenIntent.OnResponseLanguageSelected(code)) },
            onDismiss = { onIntent(ChatScreenIntent.OnResponseLanguagePickerDismiss) },
        )
    }
}

/** Milliseconds since the recording started, ticking once a second; 0 while not recording. */
@Composable
private fun rememberRecordingDurationMs(isRecording: Boolean): Long {
    var durationMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(isRecording) {
        durationMs = 0L
        while (isRecording) {
            delay(1_000L)
            durationMs += 1_000L
        }
    }
    return durationMs
}

/** The "Today" pill is drawn only when the newest message is from today. */
@Composable
private fun rememberShowTodayDivider(messages: List<ChatMessage>): Boolean = remember(messages) {
    val last = messages.lastOrNull() ?: return@remember false
    val tz = TimeZone.currentSystemDefault()
    val startOfToday = kotlin.time.Clock.System.now()
        .toLocalDateTime(tz).date
        .atStartOfDayIn(tz)
        .toEpochMilliseconds()
    last.timestamp >= startOfToday
}

/**
 * The chat page under its header: conversation (or [ChatStart]), draft card, out-of-credits
 * card and the two-line composer (it shows the recording itself), all on the page background.
 *
 * Shared by [ChatScreen] and by the app-level chat page, so the two cannot drift. It owns the bottom
 * insets: `imePadding` on the root and the navigation bar under the composer (consumed, so the two are
 * never added together). The mic measures cancel-vs-commit in WINDOW coordinates, so the page may move
 * under the finger while the keyboard leaves.
 *
 * @param startActions What the start rows do; null → the chat's own defaults (see [ChatStartActions]).
 * @param onAttachmentSourceSheet Opens the attachment source sheet the host draws.
 * @param onPhotoClick Opens the image picker directly.
 * @param voiceLevel Loudness of the recording, 0..1; null → the composer shows only the time.
 * @param aboutListName Name of the list this chat is bound to; null → no line (nothing in particular).
 */
@Composable
fun ChatContent(
    state: ChatScreenState,
    onIntent: (ChatScreenIntent) -> Unit,
    listState: androidx.compose.foundation.lazy.LazyListState,
    recordingDurationMs: Long,
    isDragCancel: Boolean,
    onDragCancelChanged: (Boolean) -> Unit,
    onAttachmentSourceSheet: () -> Unit,
    onPhotoClick: () -> Unit,
    onVoiceRecordingStarted: (() -> Unit)?,
    onVoiceRecordingStopped: (() -> Unit)?,
    onVoiceRecordingCancelled: (() -> Unit)?,
    modifier: Modifier = Modifier,
    outOfCreditsNudge: Int = 0,
    onCallClick: (() -> Unit)? = null,
    inputFocusRequester: FocusRequester? = null,
    startActions: ChatStartActions? = null,
    aboutListName: String? = null,
    voiceLevel: (() -> Float)? = null,
) {
    val startVoice = {
        onIntent(ChatScreenIntent.OnVoiceRecordingStarted)
        onVoiceRecordingStarted?.invoke()
        Unit
    }
    val start = startActions ?: ChatStartActions(onPhoto = onPhotoClick)
    // Message + choice + typing count — the list's scroll-anchor key.
    val totalItemCount = state.messages.size +
        (if (state.pendingChoice != null) 1 else 0) +
        (if (state.isProcessing && state.pendingChoice == null) 1 else 0)
    CompositionLocalProvider(LocalChatSurfaceTone provides ChatSurfaceTone.Page) {
        Column(modifier = modifier.imePadding()) {
            ChatBody(
                state = state,
                onIntent = onIntent,
                listState = listState,
                showTodayDivider = rememberShowTodayDivider(state.messages),
                totalItemCount = totalItemCount,
                startActions = start.copy(
                    onFile = start.onFile ?: { onIntent(ChatScreenIntent.OnPickAttachment(AttachmentSource.Pdf)) },
                    // A second start would drop the recording in progress; the composer shows it already.
                    onVoice = start.onVoice ?: { if (!state.isRecording && !state.isTranscribing) startVoice() },
                ),
                // The conversation keeps the composer's column on a wide window.
                modifier = Modifier.weight(1f).align(Alignment.CenterHorizontally).adaptiveContentWidth(),
            )

            Column(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .adaptiveContentWidth()
                    .fillMaxWidth()
                    .navigationBarsPadding(),
            ) {
                if (aboutListName != null) AboutListLine(aboutListName)
                ChatComposerArea(
                    state = state,
                    onIntent = onIntent,
                    onDragCancelChanged = onDragCancelChanged,
                    onAttachmentSourceSheet = onAttachmentSourceSheet,
                    recordingDurationMs = recordingDurationMs,
                    voiceLevel = voiceLevel,
                    isDragCancel = isDragCancel,
                    onVoiceRecordingStarted = startVoice,
                    onVoiceRecordingStopped = onVoiceRecordingStopped,
                    onVoiceRecordingCancelled = onVoiceRecordingCancelled,
                    onCallClick = onCallClick,
                    inputFocusRequester = inputFocusRequester,
                    outOfCreditsNudge = outOfCreditsNudge,
                )
            }
        }
    }
}

/** Which list the next message is about. Stays through the start, the conversation and a question. */
@Composable
private fun AboutListLine(name: String) {
    Text(
        text = stringResource(Res.string.chat_about_list, name),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        // The conversation's text edge: 12dp card edge + 8dp.
        modifier = Modifier
            .padding(start = 20.dp, end = 20.dp, top = AppDimens.SpacingSm)
            .testTag("chat_about_list"),
    )
}

/** Draft card, out-of-credits card and the composer. */
@Composable
private fun ChatComposerArea(
    state: ChatScreenState,
    onIntent: (ChatScreenIntent) -> Unit,
    onDragCancelChanged: (Boolean) -> Unit,
    onAttachmentSourceSheet: () -> Unit,
    recordingDurationMs: Long,
    voiceLevel: (() -> Float)?,
    isDragCancel: Boolean,
    onVoiceRecordingStarted: () -> Unit,
    onVoiceRecordingStopped: (() -> Unit)?,
    onVoiceRecordingCancelled: (() -> Unit)?,
    onCallClick: (() -> Unit)?,
    inputFocusRequester: FocusRequester?,
    outOfCreditsNudge: Int,
) {
    // Hidden while a QUESTION is pending: its options (incl. the escape one, which dismisses → the
    // composer returns) are the only interaction, so a parallel text field is noise. A post-action
    // offer (Undo / move) is NOT a question — it has no escape, so hiding the composer there left no
    // way out but Back. Sending a new message clears the offer.
    val inputVisible = state.pendingChoice == null || state.pendingChoice.isPostAction
    val task = state.visibleTaskSuggestion
    if (task != null) {
        ChatTaskCard(
            task = task,
            onAdd = { onIntent(ChatScreenIntent.OnAddDraftAsTask) },
            onClearDate = { onIntent(ChatScreenIntent.OnDismissDraftDate) },
        )
    }
    OutOfCreditsBanner(
        state = state.outOfCredits,
        nudgeKey = outOfCreditsNudge,
        onCtaClick = { state.outOfCredits?.ctaIntent()?.let(onIntent) },
        // The card shares the composer's edges.
        contentPadding = PaddingValues(
            start = AppDimens.SpacingMd,
            end = AppDimens.SpacingMd,
            top = AppDimens.SpacingSm,
            bottom = if (inputVisible) 0.dp else AppDimens.SpacingSm,
        ),
    )
    if (inputVisible && state.outOfCredits != null) {
        Text(
            text = stringResource(Res.string.chat_tasks_always_free),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = AppDimens.SpacingSm),
        )
    }
    val attachments: @Composable () -> Unit = {
        ChatAttachmentChipStrip(
            attachments = state.pendingAttachments,
            onRemove = { path -> onIntent(ChatScreenIntent.OnRemoveAttachment(path)) },
            // The remove badge hangs 6dp over the thumbnail's corner.
            contentPadding = PaddingValues(start = AppDimens.SpacingLg, end = AppDimens.SpacingLg, top = AppDimens.SpacingMd),
            cornerRadius = 14.dp,
        )
    }
    if (!inputVisible) {
        attachments()
    } else {
        ChatComposerCard(
            text = state.inputText,
            onTextChange = { onIntent(ChatScreenIntent.OnInputChange(it)) },
            onSend = { onIntent(ChatScreenIntent.OnSendClick) },
            placeholder = stringResource(Res.string.chat_composer_hint),
            onPlusClick = onAttachmentSourceSheet,
            onVoiceRecordingStarted = onVoiceRecordingStarted,
            onVoiceRecordingStopped = { onVoiceRecordingStopped?.invoke() },
            onVoiceRecordingCancelled = { onVoiceRecordingCancelled?.invoke() },
            hasAttachments = state.pendingAttachments.isNotEmpty(),
            attachments = attachments,
            isWorking = state.isProcessing,
            onStop = { onIntent(ChatScreenIntent.OnStopAnswer) },
            canSend = state.canSend,
            isRecording = state.isRecording,
            isTranscribing = state.isTranscribing,
            recordingDurationMs = recordingDurationMs,
            voiceLevel = voiceLevel,
            isDragCancel = isDragCancel,
            highlight = task?.date?.let { it.start until it.end },
            onDragCancelChanged = onDragCancelChanged,
            focusRequester = inputFocusRequester,
            onCallClick = onCallClick,
        )
    }
}

// ---------------------------------------------------------------------------
// ChatMessageList — the reverseLayout scrollable message history.
// Extracted from ChatContent so BOTH the full-screen ChatScreen and the App-level
// FULL chat overlay (the expanded dock's third "floor") render the exact same list
// (welcome bubble + typing indicator + pending-choice block + IME scroll-anchor fix).
// The caller applies the fill/weight modifier; this owns the list's own scroll effect.
// ---------------------------------------------------------------------------

/**
 * Reverse-layout scrollable chat history: typing indicator (top), optional pending-choice block,
 * the messages (newest at the bottom) and an optional "Today" divider.
 *
 * The empty-conversation greeting is NOT rendered here — [ChatBody] owns the empty↔list switch and
 * shows [ChatEmptyState] instead, so this list has no welcome bubble to collide with reverseLayout.
 *
 * @param showTodayDivider Whether the most recent message is from today (caller computes it).
 * @param totalItemCount   Message + choice + typing count — the IME scroll-anchor key.
 */
@Composable
fun ChatMessageList(
    state: ChatScreenState,
    onIntent: (ChatScreenIntent) -> Unit,
    listState: androidx.compose.foundation.lazy.LazyListState,
    showTodayDivider: Boolean,
    totalItemCount: Int,
    modifier: Modifier = Modifier,
) {
    // IME scroll-anchor fix: re-run scrollToItem(0) when keyboard opens/closes so the
    // reverseLayout list stays pinned to the bottom after viewport resize.
    // MUST react to the ime inset — totalItemCount alone is insufficient.
    //
    // The inset is observed through snapshotFlow, NOT read in composition: reading it here (as an
    // effect key) recomposed this whole list on every frame of the keyboard animation. collectLatest
    // keeps the old semantics exactly — each new (count, inset) cancels the running scroll and starts
    // a fresh one, so the last keyboard frame still wins.
    val density = LocalDensity.current
    val imeInsets = WindowInsets.ime
    val hasInitializedScroll = remember { mutableStateOf(false) }
    val totalItemCountState = rememberUpdatedState(totalItemCount)
    LaunchedEffect(listState, imeInsets, density) {
        snapshotFlow { totalItemCountState.value to imeInsets.getBottom(density) }
            .distinctUntilChanged()
            .collectLatest { (count, _) ->
                if (count > 0) {
                    if (!hasInitializedScroll.value) {
                        listState.scrollToItem(0)
                        hasInitializedScroll.value = true
                    } else {
                        listState.animateScrollToItem(0)
                    }
                }
            }
    }

    // UI-local, derived from the message list: the feedback row stays on the newest reply and shows
    // on an older one only after a tap (`revealedActionsFor`, one reply at a time).
    val latestAssistantId = remember(state.messages) {
        state.messages.lastOrNull { it.role == ChatRole.Assistant }?.id
    }
    var revealedActionsFor by remember { mutableStateOf<String?>(null) }
    // B pass 2 "actions inside the turn": a BLANK-prompt choice (D1 Undo / Move, AI answer options)
    // belongs to the reply that already said the outcome or asked the question, so its actions
    // render inside that reply's bubble instead of as a second, context-free block under it. Only
    // when the newest message IS that assistant reply — otherwise the stand-alone block stays.
    val attachChoiceTo = attachedChoiceMessageId(state.messages, state.pendingChoice)

    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .adaptiveContentWidth(),
        state = listState,
        reverseLayout = true,
        contentPadding = PaddingValues(
            // Cards and bubbles share the composer's 12dp edges; plain text sits 8dp further in.
            horizontal = AppDimens.SpacingMd,
            vertical = AppDimens.SpacingMd,
        ),
        verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingMd),
    ) {
        if (state.isProcessing && state.pendingChoice == null) {
            item(key = "__typing") {
                ChatThinkingRow(modifier = Modifier.padding(horizontal = AppDimens.SpacingSm))
            }
        }

        state.pendingChoice?.takeIf { attachChoiceTo == null }?.let { pending ->
            item(key = "choice_block") {
                AiChoiceResponse(
                    pending = pending,
                    onSelect = { id -> onIntent(ChatScreenIntent.OnChoiceSelected(id)) },
                    onEditChange = { onIntent(ChatScreenIntent.OnChoiceEditChange(it)) },
                    onEditConfirm = { onIntent(ChatScreenIntent.OnChoiceEditConfirmed) },
                    modifier = Modifier.padding(bottom = AppDimens.SpacingSm),
                    // Full-height screen: the whole preview fits, no dock cap to respect.
                    compact = false,
                    onMemoryToggle = { enabled ->
                        onIntent(ChatScreenIntent.OnChoiceMemoryToggle(enabled))
                    },
                    onPage = true,
                )
            }
        }

        items(
            items = state.messages.asReversed(),
            key = { it.id },
        ) { message ->
            val isAssistant = message.role == ChatRole.Assistant
            ChatMessageBubble(
                message = message,
                onFeedbackClick = { onIntent(ChatScreenIntent.OnFeedbackOpen(it)) },
                onThumbUpClick = { onIntent(ChatScreenIntent.OnThumbUpClick(it)) },
                onOpenChecklist = message.linkedChecklistId?.let { id ->
                    { onIntent(ChatScreenIntent.OnOpenChecklist(id)) }
                },
                onAskAiFallback = message.askAiForText?.let { text ->
                    { onIntent(ChatScreenIntent.OnAskAiFallback(text)) }
                },
                onRetry = message.retryText?.let { text ->
                    { onIntent(ChatScreenIntent.OnRetryClick(text)) }
                },
                onSaveAsTask = message.retryText?.let {
                    { onIntent(ChatScreenIntent.OnSaveAsTask(message.id)) }
                },
                onPage = true,
                isLatestAssistant = isAssistant && message.id == latestAssistantId,
                actionsRevealed = revealedActionsFor == message.id,
                onToggleActions = {
                    revealedActionsFor = if (revealedActionsFor == message.id) null else message.id
                },
                attachedActions = state.pendingChoice?.takeIf { message.id == attachChoiceTo }?.let { pending ->
                    {
                        AttachedChoiceActions(
                            pending = pending,
                            onSelect = { id -> onIntent(ChatScreenIntent.OnChoiceSelected(id)) },
                            onEditChange = { onIntent(ChatScreenIntent.OnChoiceEditChange(it)) },
                            onEditConfirm = { onIntent(ChatScreenIntent.OnChoiceEditConfirmed) },
                            onPage = true,
                        )
                    }
                },
            )
        }

        if (showTodayDivider) {
            item(key = "__day_divider") {
                com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.components.ChatDayDivider()
            }
        }
    }
}

/**
 * Id of the reply a BLANK-prompt [pending] choice renders inside (B pass 2): the newest message,
 * when it is an assistant one. Null → no pending choice, a prompt-carrying one (it has its own
 * bubble), or nothing to attach to (the stand-alone block renders instead).
 */
fun attachedChoiceMessageId(messages: List<ChatMessage>, pending: PendingChoice?): String? {
    if (pending == null || pending.choice.prompt.isNotBlank()) return null
    val newest = messages.lastOrNull() ?: return null
    return newest.id.takeIf { newest.role == ChatRole.Assistant }
}

/**
 * Ids of the assistant messages that close a consecutive assistant run — the ones that carry the
 * avatar (B §2.9). A message closes its run when the next-newer message is not an assistant one, or
 * when it is the newest message and no assistant block ([trailingAssistantBlock]: typing indicator /
 * prompt-carrying choice) renders after it.
 */
internal fun assistantRunTailIds(
    messages: List<ChatMessage>,
    trailingAssistantBlock: Boolean,
): Set<String> = buildSet {
    messages.forEachIndexed { index, message ->
        if (message.role != ChatRole.Assistant) return@forEachIndexed
        val next = messages.getOrNull(index + 1)
        val closesRun = if (next == null) !trailingAssistantBlock else next.role != ChatRole.Assistant
        if (closesRun) add(message.id)
    }
}

// ---------------------------------------------------------------------------
// Previews (static mock data — no ViewModel required)
// ---------------------------------------------------------------------------

private val mockMessages = listOf(
    ChatMessage(
        id = "1",
        role = ChatRole.Assistant,
        content = "Hi! I can help you manage your checklists. Try «add milk to shopping» or «remind me on Friday at 6pm».",
        timestamp = 1_000L,
    ),
    ChatMessage(
        id = "2",
        role = ChatRole.User,
        content = "add milk to shopping",
        timestamp = 2_000L,
        costCredits = 0,
        routedLayer = RoutingLayer.Local,
    ),
    ChatMessage(
        id = "3",
        role = ChatRole.Assistant,
        content = "Got it! I'll add «milk» to your Shopping list.",
        timestamp = 3_000L,
    ),
)

private val mockChoice = PendingChoice(
    choice = ChatChoice(
        prompt = "Add to Shopping?",
        options = listOf(
            ChoiceOption(
                id = "execute",
                label = "Add",
                role = ChoiceRole.Primary,
                action = ChoiceAction.Execute(ToolCall.AddItem(checklistHint = "Shopping", itemText = "milk")),
            ),
            ChoiceOption(
                id = "edit",
                label = "Edit",
                role = ChoiceRole.Default,
                action = ChoiceAction.Edit,
            ),
        ),
        escape = ChoiceOption(
            id = "escape",
            label = "Something else",
            role = ChoiceRole.Escape,
            action = ChoiceAction.FreeForm("add milk to shopping"),
        ),
        kind = com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChoiceKind.AddItems,
    ),
)

// Pending: docs/todos/2026-05-13-ai-chat-assistant.md — @Preview annotations require
// androidMain; preview composables are intentionally left without @Preview annotation
// so this file compiles in commonMain. Android-expert will wrap them in androidMain previews.

fun ChatScreenPreviewEmpty(): ChatScreenState = ChatScreenState()

fun ChatScreenPreviewMessages(): ChatScreenState = ChatScreenState(
    messages = mockMessages,
    creditBalance = 3,
)

fun ChatScreenPreviewWithPreviewCard(): ChatScreenState = ChatScreenState(
    messages = mockMessages,
    pendingChoice = mockChoice,
    creditBalance = 3,
)

fun ChatScreenPreviewPricingSheet(): ChatScreenState = ChatScreenState(
    messages = mockMessages,
    showPricingSheet = true,
    creditBalance = 3,
)

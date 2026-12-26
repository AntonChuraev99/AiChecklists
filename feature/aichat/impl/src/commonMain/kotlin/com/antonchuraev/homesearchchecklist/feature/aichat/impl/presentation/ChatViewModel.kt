package com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.inbox_checklist_name
import com.antonchuraev.homesearchchecklist.desingsystem.components.credits.OutOfCreditsBannerState
import androidx.lifecycle.viewModelScope
import com.antonchuraev.homesearchchecklist.core.common.api.AiModelExperimentTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AppViewModel
import com.antonchuraev.homesearchchecklist.core.datastore.api.AiChatPreferencesRepository
import com.antonchuraev.homesearchchecklist.feature.aichat.api.dispatcher.ToolCallDispatcher
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatAttachment
import com.antonchuraev.homesearchchecklist.feature.aichat.api.format.ChatDateFormatter
import com.antonchuraev.homesearchchecklist.feature.aichat.api.locale.ChatLocaleProvider
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.AgentTranscriptRepository
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.AiChatRepository
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.ChatHistoryRepository
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.TranscriptionOutcome
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.preview.ToolCallPreviewRenderer
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.session.ChatCopy
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.session.ChatSessionController
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.session.ChatSessionController.SendResult
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.session.ChatSessionEvent
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.session.ChatSessionState
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.session.ChatTaskInbox
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.user.data.device.getPlatformName
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.CreditsConfigProvider
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.StoreEntitlementSource
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.UserDataRepository
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalForInheritanceCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.getString

/**
 * ViewModel for the AI Chat screen and dock — a THIN host over [ChatSessionController].
 *
 * The chat thread (messages, the send pipeline, choice blocks, the agent plan card, the
 * out-of-credits banner, every 402 and network failure) lives in the Compose-free controller in
 * `:feature:aichat:data`, shared with the React web app (web migration step 3.2d). This class
 * keeps only what is Android UI:
 *  - the UI-local fields of [ChatScreenState] (composer text, picked attachments, sheets, the
 *    feedback sheet, voice recording / transcription, the start-screen numbers, the draft read as a
 *    task), merged with the thread in [screenState];
 *  - string resolution: the [ChatCopy] port ([ResChatCopy]) and the assistant-reply round-trip
 *    (ChatRoute resolves [ChatScreenSideEffect.ShowAssistantMessage] and sends
 *    [ChatScreenIntent.AppendAssistantMessage] back);
 *  - settings writes (Deep Thinking, reply language, the remembered default list) and voice input.
 *
 * Constructor kept as it was, so every host and test builds it unchanged; the controller is
 * created here with [viewModelScope] — it lives and dies with this ViewModel, as the logic did.
 */
class ChatViewModel(
    aiChatRepository: AiChatRepository,
    toolCallDispatcher: ToolCallDispatcher,
    previewRenderer: ToolCallPreviewRenderer,
    dateFormatter: ChatDateFormatter,
    localeProvider: ChatLocaleProvider,
    chatHistoryRepository: ChatHistoryRepository,
    agentTranscriptRepository: AgentTranscriptRepository,
    private val checklistRepository: ChecklistRepository,
    private val userDataRepository: UserDataRepository,
    private val aiChatPreferencesRepository: AiChatPreferencesRepository,
    private val analytics: AnalyticsTracker,
    aiModelExperimentTracker: AiModelExperimentTracker,
    private val logger: AppLogger,
    creditsConfigProvider: CreditsConfigProvider? = null,
    storeEntitlementSource: StoreEntitlementSource? = null,
    platformName: String = getPlatformName(),
    copy: ChatCopy = ResChatCopy(logger),
    // Adding a task without the AI (the draft card, "Save as a task"). Null = the card never shows.
    private val taskCapture: ChatTaskCapture? = null,
) : AppViewModel<ChatScreenState, ChatScreenIntent, ChatScreenSideEffect>() {

    // Voice input runs here (it fills the composer, a UI field) — kept as a separate handle.
    private val aiChatRepositoryForVoice = aiChatRepository
    private val localeProviderForVoice = localeProvider

    private val session = ChatSessionController(
        scope = viewModelScope,
        aiChatRepository = aiChatRepository,
        toolCallDispatcher = toolCallDispatcher,
        previewRenderer = previewRenderer,
        dateFormatter = dateFormatter,
        copy = copy,
        localeProvider = localeProvider,
        chatHistoryRepository = chatHistoryRepository,
        agentTranscriptRepository = agentTranscriptRepository,
        checklistRepository = checklistRepository,
        userDataRepository = userDataRepository,
        aiChatPreferencesRepository = aiChatPreferencesRepository,
        analytics = analytics,
        aiModelExperimentTracker = aiModelExperimentTracker,
        logger = logger,
        creditsConfigProvider = creditsConfigProvider,
        storeEntitlementSource = storeEntitlementSource,
        platformName = platformName,
        taskInbox = taskCapture?.let { capture ->
            suspend {
                val name = getString(Res.string.inbox_checklist_name)
                capture.ensureInbox(name)?.let { ChatTaskInbox(it, name) }
            }
        },
    )

    /** UI-local fields only; the thread fields of this copy are ignored (see [mergeState]). */
    private val _ui = MutableStateFlow(ChatScreenState())

    override val screenState: StateFlow<ChatScreenState> = MergedScreenState(_ui, session.state)

    private val _sideEffect = MutableSharedFlow<ChatScreenSideEffect>(extraBufferCapacity = 16)
    /**
     * ONE shared flow, subscribed directly — not a `merge(...)`: merge subscribes to its sources in
     * launched coroutines, so an effect emitted before they ran (a collector started UNDISPATCHED
     * right before the intent) was dropped by the replay-less SharedFlow.
     */
    val sideEffect: Flow<ChatScreenSideEffect> = _sideEffect.asSharedFlow()

    private var suggestionJob: Job? = null

    /** The user took the date off the draft card: it stays off until the field is emptied. */
    private var draftDateDismissed = false

    /** Text of the last reasoning prefill (see [ChatScreenIntent.OnPrefillInput.forceAgent]), or null. */
    private var agentPrefill: String? = null

    init {
        // Relay the session's events into [_sideEffect]. UNDISPATCHED: subscribed before the
        // constructor returns, so no event the session emits on the first intent can be missed.
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            session.events.collect { _sideEffect.emit(it.toSideEffect()) }
        }
        // D2 memory of choice: resolve the remembered default id to a NAME for the settings sheet.
        // Combined with the live checklists so a renamed list re-labels and a deleted one clears.
        viewModelScope.launch {
            combine(
                aiChatPreferencesRepository.defaultChecklistIdFlow,
                checklistRepository.projects,
            ) { id, checklists -> checklists.firstOrNull { it.id == id }?.name }
                .catch { e -> logger.error(TAG, "Default checklist name flow failed", e) }
                .collect { name -> _ui.value = _ui.value.copy(defaultChecklistName = name) }
        }
    }

    override fun onIntent(intent: ChatScreenIntent) {
        when (intent) {
            is ChatScreenIntent.OnInputChange -> {
                _ui.value = _ui.value.copy(inputText = intent.text)
                refreshTaskSuggestion(intent.text)
            }

            ChatScreenIntent.OnStopAnswer -> session.stopAnswer()

            ChatScreenIntent.OnAddDraftAsTask -> addDraftAsTask()

            ChatScreenIntent.OnDismissDraftDate -> {
                draftDateDismissed = true
                refreshTaskSuggestion(_ui.value.inputText)
            }

            is ChatScreenIntent.OnSaveAsTask -> session.saveFailedMessageAsTask(intent.messageId)

            // Programmatic prefill from a quick-action chip — set text, no send.
            is ChatScreenIntent.OnPrefillInput -> {
                agentPrefill = intent.text.trim().takeIf { intent.forceAgent }
                draftDateDismissed = false // another text, so another date
                _ui.value = _ui.value.copy(inputText = intent.text)
            }

            // forceAgent=true (checklist reasoning chips) bypasses classify(). A refused duplicate
            // leaves the composer as it was — the chip text must not wait there to be sent twice.
            is ChatScreenIntent.OnPrefillAndSend -> sendFromComposer(intent.text, _ui.value.pendingAttachments, intent.forceAgent)

            ChatScreenIntent.OnSendClick -> {
                val text = _ui.value.inputText
                val forceAgent = agentPrefill != null && agentPrefill == text.trim()
                sendFromComposer(text, _ui.value.pendingAttachments, forceAgent)
            }

            is ChatScreenIntent.OnChoiceEditChange -> session.editChoiceText(intent.text)

            is ChatScreenIntent.OnChoiceSelected -> session.selectChoice(intent.optionId)

            is ChatScreenIntent.OnChoiceMemoryToggle -> session.setRememberChoice(intent.enabled)

            ChatScreenIntent.OnResetDefaultChecklist -> {
                viewModelScope.launch {
                    runCatching { aiChatPreferencesRepository.setDefaultChecklistId(null) }
                        .onFailure { e ->
                            logger.error(TAG, "Failed to reset default checklist", e)
                            _sideEffect.emit(ChatScreenSideEffect.ShowSnackbar("chat_generic_error"))
                        }
                }
            }

            ChatScreenIntent.OnChoiceDismissed -> session.dismissChoice()

            ChatScreenIntent.OnChoiceEditConfirmed -> session.confirmChoiceEdit()

            // ChatRoute resolved a localised messageKey and round-trips the text back.
            is ChatScreenIntent.AppendAssistantMessage -> session.appendAssistantMessage(
                text = intent.text,
                linkedChecklistId = intent.linkedChecklistId,
                askAiForText = intent.askAiForText,
                retryText = intent.retryText,
                routedLayer = intent.routedLayer,
            )

            // Re-send the failed message through the normal pipeline — a fresh user bubble.
            is ChatScreenIntent.OnRetryClick -> sendFromComposer(intent.text, _ui.value.pendingAttachments)

            ChatScreenIntent.OnPaywallCtaClick -> {
                // The source tag is the point: "paywall_shown with source=chat" is the signal the
                // Layer 1 disconnect is judged on (docs/decisions/2026-07-15-remove-ai-chat-layer1.md).
                session.outOfCreditsCtaTapped(OutOfCreditsBannerState.Free(premiumDailyCredits = null))
                viewModelScope.launch {
                    _sideEffect.emit(
                        ChatScreenSideEffect.NavigateToPaywall(
                            source = ChatScreenSideEffect.NavigateToPaywall.SOURCE_INSUFFICIENT_CREDITS,
                        )
                    )
                }
            }

            ChatScreenIntent.OnOutOfCreditsSignInClick -> {
                // Web guest: the host owns Google sign-in; the banner goes away with the balance.
                session.outOfCreditsCtaTapped(OutOfCreditsBannerState.Guest)
                viewModelScope.launch { _sideEffect.emit(ChatScreenSideEffect.RequestGoogleSignIn) }
            }

            ChatScreenIntent.OnHelpClick -> _ui.value = _ui.value.copy(showPricingSheet = true)
            ChatScreenIntent.OnHelpDismiss -> _ui.value = _ui.value.copy(showPricingSheet = false)
            ChatScreenIntent.OnFeaturesHelpClick -> _ui.value = _ui.value.copy(showFeaturesSheet = true)
            ChatScreenIntent.OnFeaturesHelpDismiss -> _ui.value = _ui.value.copy(showFeaturesSheet = false)

            ChatScreenIntent.OnBackClick -> {
                viewModelScope.launch { _sideEffect.emit(ChatScreenSideEffect.NavigateBack) }
            }

            ChatScreenIntent.OnSettingsClick -> _ui.value = _ui.value.copy(showSettingsSheet = true)
            ChatScreenIntent.OnSettingsDismiss -> _ui.value = _ui.value.copy(showSettingsSheet = false)

            // Persisted; the session's DataStore collector mirrors it back into state.
            is ChatScreenIntent.OnDeepThinkingToggle -> {
                viewModelScope.launch { aiChatPreferencesRepository.setDeepThinkingEnabled(intent.enabled) }
            }

            ChatScreenIntent.OnResponseLanguageClick ->
                _ui.value = _ui.value.copy(showResponseLanguageSheet = true)

            is ChatScreenIntent.OnResponseLanguageSelected -> {
                // Explicit user pick only (mirrors the Settings picker); null code = "Auto" → "system".
                analytics.event(
                    name = AnalyticsEvents.Settings.LANGUAGE_SELECTED,
                    params = mapOf(
                        AnalyticsParams.LANGUAGE to (intent.code ?: "system"),
                        AnalyticsParams.SOURCE to "chat_picker",
                    ),
                )
                _ui.value = _ui.value.copy(showResponseLanguageSheet = false)
                viewModelScope.launch {
                    runCatching { aiChatPreferencesRepository.setResponseLanguage(intent.code) }
                        .onFailure { e ->
                            logger.error(TAG, "Failed to persist response language", e)
                            _sideEffect.emit(ChatScreenSideEffect.ShowSnackbar("chat_generic_error"))
                        }
                }
            }

            ChatScreenIntent.OnResponseLanguagePickerDismiss ->
                _ui.value = _ui.value.copy(showResponseLanguageSheet = false)

            is ChatScreenIntent.OnClearChat -> session.clearChat(
                onCleared = {
                    _ui.value = _ui.value.copy(showSettingsSheet = false)
                    // The start screen is back, and the chat itself may have changed the counts.
                    refreshStartSummary()
                },
            )

            is ChatScreenIntent.OnOpenChecklist -> {
                viewModelScope.launch {
                    _sideEffect.emit(ChatScreenSideEffect.NavigateToChecklist(intent.checklistId))
                }
            }

            is ChatScreenIntent.OnAskAiFallback -> session.askAi(intent.text)

            // ── Attachment intents ────────────────────────────────────────────

            // Trigger-flag pattern: the UI's LaunchedEffect launches the matching picker.
            is ChatScreenIntent.OnPickAttachment ->
                _ui.value = _ui.value.copy(attachmentPickerType = intent.source)

            // Reset after the UI consumed the flag, so a recomposition does not re-launch it.
            ChatScreenIntent.OnAttachmentPickerTriggered ->
                _ui.value = _ui.value.copy(attachmentPickerType = null)

            is ChatScreenIntent.OnAttachmentPicked -> handleAttachmentPicked(intent.attachment)

            is ChatScreenIntent.OnRemoveAttachment -> {
                _ui.value = _ui.value.copy(
                    pendingAttachments = _ui.value.pendingAttachments.filter { it.sourcePath != intent.sourcePath },
                )
            }

            ChatScreenIntent.OnVoiceRecordingStarted -> {
                // Track every mic action (start → cancel / transcribe / fail). No side effect: the
                // gesture host already called the recorder's start() (which owns the permission).
                analytics.event(name = AnalyticsEvents.Chat.VOICE_STARTED)
                _ui.value = _ui.value.copy(isRecording = true, voiceRecordingError = null)
            }

            // UI-only: the press ended before the recorder started; the terminal outcome still
            // arrives through OnVoiceRecordingStopped.
            ChatScreenIntent.OnVoicePressReleasedBeforeStart -> _ui.value = _ui.value.copy(isRecording = false)

            is ChatScreenIntent.OnVoiceRecordingStopped -> handleVoiceRecordingStopped(
                recordingPath = intent.recordingPath,
                mimeType = intent.mimeType,
                cancelReason = intent.cancelReason,
            )

            is ChatScreenIntent.OnFeedbackOpen -> {
                // Opening the feedback sheet IS the thumb-down moment.
                session.rateDown(intent.message)
                _ui.value = _ui.value.copy(feedbackTarget = intent.message, feedbackText = "")
            }

            is ChatScreenIntent.OnThumbUpClick -> {
                session.rateUp(intent.message)
                viewModelScope.launch {
                    _sideEffect.emit(ChatScreenSideEffect.ShowSnackbar("chat_thumb_up_thanks"))
                }
            }

            is ChatScreenIntent.OnFeedbackTextChange -> _ui.value = _ui.value.copy(feedbackText = intent.text)

            ChatScreenIntent.OnFeedbackDismiss -> {
                _ui.value = _ui.value.copy(feedbackTarget = null, feedbackText = "", isSubmittingFeedback = false)
            }

            ChatScreenIntent.OnFeedbackSubmit -> handleFeedbackSubmit()

            is ChatScreenIntent.OnSetScreenContext -> session.setScreenContext(intent.checklistId, intent.surface)

            ChatScreenIntent.OnScreenSurfaceCleared -> session.clearScreenSurface()

            // Fired once per open from ChatRoute / the dock — NOT from init.
            is ChatScreenIntent.OnChatOpened -> {
                session.chatOpened(intent.source)
                refreshStartSummary()
            }

            is ChatScreenIntent.OnChatClosed -> {
                analytics.event(
                    name = AnalyticsEvents.Chat.CLOSED,
                    params = mapOf(AnalyticsParams.SOURCE to intent.source),
                )
                logger.debug(TAG, "chat closed: source=${intent.source}")
            }
        }
    }

    /** Hands the composer content to the session and clears the composer if it was taken. */
    private fun sendFromComposer(text: String, attachments: List<ChatAttachment>, forceAgent: Boolean = false) {
        when (session.send(text, attachments, forceAgent)) {
            SendResult.Sent -> {
                clearDraft()
                _ui.value = _ui.value.copy(pendingAttachments = emptyList())
            }
            SendResult.SentAttachmentsOnly -> _ui.value = _ui.value.copy(pendingAttachments = emptyList())
            SendResult.Refused, SendResult.Blank -> Unit
        }
    }

    /**
     * Counts what is left today and what has no date for the start screen. One read per open, not a
     * live query: this ViewModel is app-scoped and would otherwise re-scan every list on each edit
     * for a screen nobody is looking at. A failure keeps the last known numbers and is logged.
     */
    private fun refreshStartSummary() {
        viewModelScope.launch {
            runCatching {
                val tz = TimeZone.currentSystemDefault()
                val now = Clock.System.now()
                val endOfToday = now.toLocalDateTime(tz).date
                    .plus(1, DateTimeUnit.DAY).atStartOfDayIn(tz).toEpochMilliseconds()
                val lists = checklistRepository.checklists.first()
                    .mapNotNull { list -> checklistRepository.getDefaultFillOneShot(list.id)?.let { list to it } }
                // No fill at all = nothing to count from, which is not the same as "nothing due".
                if (lists.isEmpty()) null else chatStartSummary(lists, endOfToday, now.toEpochMilliseconds())
            }.onSuccess { summary ->
                _ui.value = _ui.value.copy(start = summary)
            }.onFailure { e ->
                if (e is CancellationException) throw e
                logger.error(TAG, "refreshStartSummary failed — ${e.message}", e)
            }
        }
    }

    // ─── The draft as a task ──────────────────────────────────────────────────

    /**
     * Keeps the draft card in step with the field. The text part is immediate; the date is parsed after
     * a pause, like Smart-Add in the capture dock, and a date already found survives further typing.
     */
    private fun refreshTaskSuggestion(input: String) {
        suggestionJob?.cancel()
        if (input.isBlank()) draftDateDismissed = false
        val capture = taskCapture
        if (capture == null || !isTaskLike(input)) {
            _ui.value = _ui.value.copy(taskSuggestion = null)
            return
        }
        val kept = _ui.value.taskSuggestion?.date?.takeIf { !draftDateDismissed && it.isStillIn(input) }
        _ui.value = _ui.value.copy(taskSuggestion = chatTaskSuggestion(input, kept))
        if (draftDateDismissed) return
        suggestionJob = viewModelScope.launch {
            delay(SMART_ADD_DEBOUNCE_MS)
            val date = capture.dateIn(input)
            _ui.update { state ->
                if (state.inputText == input) state.copy(taskSuggestion = chatTaskSuggestion(input, date)) else state
            }
        }
    }

    private fun addDraftAsTask() {
        val input = _ui.value.inputText
        val capture = taskCapture
        if (capture == null || screenState.value.visibleTaskSuggestion == null) {
            logger.warning(TAG, "add draft as task ignored: no suggestion on screen")
            return
        }
        // Parsed again here: the tap may land inside the debounce.
        val date = if (draftDateDismissed) null else capture.dateIn(input)
        val task = chatTaskSuggestion(input, date)
        session.addTask(task.text, task.date?.at) {
            // Only what was added is cleared: the user may already be typing the next one.
            if (_ui.value.inputText == input) clearDraft()
        }
    }

    /** Empties the field and forgets all about its text: a date cleared in one draft must not hide the next one's. */
    private fun clearDraft() {
        suggestionJob?.cancel()
        draftDateDismissed = false
        _ui.value = _ui.value.copy(inputText = "", taskSuggestion = null)
    }

    // ─── Feedback flow ────────────────────────────────────────────────────────

    private fun handleFeedbackSubmit() {
        val state = _ui.value
        val target = state.feedbackTarget ?: return
        // Blank feedback is allowed — a bare thumb-down is itself a valid signal.
        _ui.value = state.copy(isSubmittingFeedback = true)
        viewModelScope.launch {
            session.submitFeedback(target, state.feedbackText)
            _sideEffect.emit(ChatScreenSideEffect.ShowSnackbar("chat_feedback_submitted"))
            _ui.value = _ui.value.copy(feedbackTarget = null, feedbackText = "", isSubmittingFeedback = false)
        }
    }

    // ─── Attachment picked / voice recording ─────────────────────────────────

    private fun handleAttachmentPicked(attachment: ChatAttachment) {
        val current = _ui.value.pendingAttachments
        val isPremium = userDataRepository.getUserDataFlow().value.isPremium
        val limit = if (isPremium) MAX_ATTACHMENTS_PREMIUM else MAX_ATTACHMENTS_FREE

        if (current.size >= limit) {
            viewModelScope.launch {
                _sideEffect.emit(ChatScreenSideEffect.ShowSnackbar("chat_attach_limit_reached"))
            }
            return
        }
        _ui.value = _ui.value.copy(pendingAttachments = current + attachment)
    }

    private fun handleVoiceRecordingStopped(
        recordingPath: String?,
        mimeType: String,
        cancelReason: VoiceCancelReason?,
    ) {
        _ui.value = _ui.value.copy(isRecording = false)

        if (recordingPath == null) {
            // No audio — silent skip FORBIDDEN: every reason gets its own snackbar.
            val reason = cancelReason ?: VoiceCancelReason.USER_CANCELLED
            // A press swallowed by the permission dialog is not a cancel.
            if (reason != VoiceCancelReason.PERMISSION_JUST_GRANTED) {
                analytics.event(
                    name = AnalyticsEvents.Chat.VOICE_CANCELLED,
                    params = mapOf(AnalyticsParams.REASON to reason.analyticsValue),
                )
            }
            val messageKey = when (reason) {
                VoiceCancelReason.USER_CANCELLED -> "chat_recording_cancelled"
                VoiceCancelReason.TOO_SHORT -> "chat_voice_too_short"
                VoiceCancelReason.PERMISSION_DENIED,
                VoiceCancelReason.PERMISSION_DENIED_PERMANENTLY -> "chat_mic_permission_denied"
                VoiceCancelReason.PERMISSION_JUST_GRANTED -> "chat_mic_hold_to_record"
                VoiceCancelReason.RECORDER_ERROR -> "chat_recording_failed"
            }
            viewModelScope.launch { _sideEffect.emit(ChatScreenSideEffect.ShowSnackbar(messageKey)) }
            return
        }

        // Successful recording → transcribe via Cloud Function; the repository owns file cleanup.
        _ui.value = _ui.value.copy(isTranscribing = true)
        viewModelScope.launch {
            val locale = localeProviderForVoice.current()
            when (val outcome = aiChatRepositoryForVoice.transcribeAudio(recordingPath, mimeType, locale)) {
                is TranscriptionOutcome.Success -> {
                    analytics.event(
                        name = AnalyticsEvents.Chat.VOICE_TRANSCRIBED,
                        params = mapOf(AnalyticsParams.CHAR_LEN to outcome.transcript.length),
                    )
                    // Append to the existing input so the user can dictate several times.
                    val currentInput = _ui.value.inputText
                    val merged = if (currentInput.isBlank()) outcome.transcript else "$currentInput ${outcome.transcript}"
                    _ui.value = _ui.value.copy(inputText = merged, isTranscribing = false)
                    refreshTaskSuggestion(merged)
                }
                TranscriptionOutcome.EmptyTranscript -> {
                    analytics.event(name = AnalyticsEvents.Chat.VOICE_TRANSCRIBE_EMPTY)
                    _ui.value = _ui.value.copy(isTranscribing = false)
                    _sideEffect.emit(ChatScreenSideEffect.ShowSnackbar("chat_transcribe_empty"))
                }
                TranscriptionOutcome.FileMissing,
                TranscriptionOutcome.NetworkError,
                TranscriptionOutcome.NotRegistered,
                TranscriptionOutcome.ServiceError -> {
                    val reason = when (outcome) {
                        TranscriptionOutcome.FileMissing -> "file_missing"
                        TranscriptionOutcome.NetworkError -> "network_error"
                        // Distinct from service_error: the request never left the device.
                        TranscriptionOutcome.NotRegistered -> "not_registered"
                        TranscriptionOutcome.ServiceError -> "service_error"
                        else -> "unknown"
                    }
                    analytics.event(
                        name = AnalyticsEvents.Chat.VOICE_TRANSCRIBE_FAILED,
                        params = mapOf(AnalyticsParams.OUTCOME to reason),
                    )
                    _ui.value = _ui.value.copy(isTranscribing = false)
                    _sideEffect.emit(ChatScreenSideEffect.ShowSnackbar("chat_transcribe_error"))
                }
                TranscriptionOutcome.InsufficientCredits -> {
                    analytics.event(
                        name = AnalyticsEvents.Chat.VOICE_TRANSCRIBE_FAILED,
                        params = mapOf(AnalyticsParams.OUTCOME to OUTCOME_INSUFFICIENT_CREDITS),
                    )
                    _ui.value = _ui.value.copy(isTranscribing = false)
                    // Same answer as a refused chat turn: the banner latch + the nudge. The input
                    // stays as it was — transcription never became a turn.
                    session.onCreditsRefused()
                }
            }
        }
    }

    private fun ChatSessionEvent.toSideEffect(): ChatScreenSideEffect = when (this) {
        is ChatSessionEvent.ShowSnackbar -> ChatScreenSideEffect.ShowSnackbar(messageKey)
        is ChatSessionEvent.ShowAssistantMessage -> ChatScreenSideEffect.ShowAssistantMessage(
            messageKey = messageKey,
            args = args,
            linkedChecklistId = linkedChecklistId,
            askAiForText = askAiForText,
            retryText = retryText,
            routedLayer = routedLayer,
        )
        ChatSessionEvent.OutOfCreditsRefused -> ChatScreenSideEffect.OutOfCreditsRefused
    }

    private companion object {
        const val TAG = "ChatViewModel"

        /** Same wire value as the session's refused-turn outcome (`ai_chat_voice_transcribe_failed`). */
        const val OUTCOME_INSUFFICIENT_CREDITS = "insufficient_credits"

        /** The same pause as Smart-Add in the capture dock. */
        const val SMART_ADD_DEBOUNCE_MS = 200L

        /** Free-tier attachment limit per chat message (mirrors item-attachments FREE_LIMIT = 3). */
        const val MAX_ATTACHMENTS_FREE = 3

        /** Premium users: generous cap to prevent accidental runaway picks. */
        const val MAX_ATTACHMENTS_PREMIUM = 20
    }
}

/** The thread fields of [session] laid over the UI-local fields of [ui]. */
private fun mergeState(ui: ChatScreenState, session: ChatSessionState): ChatScreenState = ui.copy(
    messages = session.messages,
    pendingChoice = session.pendingChoice,
    creditBalance = session.creditBalance,
    isBalanceKnown = session.isBalanceKnown,
    isPremium = session.isPremium,
    deepThinkingEnabled = session.deepThinkingEnabled,
    isProcessing = session.isProcessing,
    contextChecklistId = session.contextChecklistId,
    contextSurface = session.contextSurface,
    responseLanguage = session.responseLanguage,
    outOfCredits = session.outOfCredits,
)

/**
 * [ChatScreenState] as a live merge of two StateFlows. [value] is computed on read, so it is
 * current the instant either side was written — the same synchronous contract the single
 * MutableStateFlow had (callers and tests read `screenState.value` right after an intent).
 */
@OptIn(ExperimentalForInheritanceCoroutinesApi::class)
private class MergedScreenState(
    private val ui: StateFlow<ChatScreenState>,
    private val session: StateFlow<ChatSessionState>,
) : StateFlow<ChatScreenState> {
    override val value: ChatScreenState get() = mergeState(ui.value, session.value)
    override val replayCache: List<ChatScreenState> get() = listOf(value)
    override suspend fun collect(collector: FlowCollector<ChatScreenState>): Nothing {
        combine(ui, session, ::mergeState).distinctUntilChanged().collect(collector)
        awaitCancellation()
    }
}

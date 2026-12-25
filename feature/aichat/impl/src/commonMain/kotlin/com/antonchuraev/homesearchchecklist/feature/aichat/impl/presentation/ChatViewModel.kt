package com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation

import androidx.lifecycle.viewModelScope
import com.antonchuraev.homesearchchecklist.core.common.api.AiModelExperimentTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsScreens
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AppViewModel
import com.antonchuraev.homesearchchecklist.core.datastore.api.AiChatPreferencesRepository
import com.antonchuraev.homesearchchecklist.feature.aichat.api.dispatcher.ToolCallDispatcher
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.AttachmentSource
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatAttachment
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatChoice
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatIntent
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatMessage
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatRole
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatScreenItem
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatScreenSnapshot
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatSurface
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChoiceAction
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChoiceKind
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChoiceObjectRow
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChoiceOption
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChoiceRole
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.DispatchOutcome
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.RowEmphasis
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.RowKind
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.RoutingLayer
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ToolCall
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.UndoHandle
import com.antonchuraev.homesearchchecklist.feature.aichat.api.format.ChatDateFormatter
import com.antonchuraev.homesearchchecklist.feature.aichat.api.locale.ChatLocaleProvider
import com.antonchuraev.homesearchchecklist.feature.aichat.api.parser.ChatLocale
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.AgentToolCall
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.AgentToolResult
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.AgentTranscriptEntry
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.AgentStepResult
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.AgentTranscriptRepository
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.AiChatRepository
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.ChecklistContext
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.ChecklistItemContext
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.ChatHistoryRepository
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.TranscriptionOutcome
import com.antonchuraev.homesearchchecklist.desingsystem.components.credits.OutOfCreditsBannerState
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.agent.AgentChecklistsSummary
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.agent.AgentToolCallMapper
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.agent.AgentToolResultSerializer
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.agent.AgentTranscriptWindow
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.moveTodayToTomorrow
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation.preview.ToolCallPreviewRenderer
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistNodeType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.isReminderActive
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.core.common.api.DateInputMethod
import com.antonchuraev.homesearchchecklist.feature.user.data.device.getPlatformName
import com.antonchuraev.homesearchchecklist.feature.user.domain.model.UserData
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.CreditsConfigProvider
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.StoreEntitlementSource
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.UserDataRepository
import kotlin.concurrent.Volatile
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Instant
import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.chat_choice_action_add
import aichecklists.core.designsystem.generated.resources.chat_choice_action_attach
import aichecklists.core.designsystem.generated.resources.chat_choice_action_complete
import aichecklists.core.designsystem.generated.resources.chat_choice_action_create
import aichecklists.core.designsystem.generated.resources.chat_choice_action_delete
import aichecklists.core.designsystem.generated.resources.chat_choice_action_move
import aichecklists.core.designsystem.generated.resources.chat_choice_action_set_reminder
import aichecklists.core.designsystem.generated.resources.chat_choice_apply_actions
import aichecklists.core.designsystem.generated.resources.chat_choice_cancel
import aichecklists.core.designsystem.generated.resources.chat_choice_create_from_file
import aichecklists.core.designsystem.generated.resources.chat_choice_edit
import aichecklists.core.designsystem.generated.resources.chat_choice_execute_all
import aichecklists.core.designsystem.generated.resources.chat_choice_executing_add
import aichecklists.core.designsystem.generated.resources.chat_choice_executing_attach
import aichecklists.core.designsystem.generated.resources.chat_choice_executing_complete
import aichecklists.core.designsystem.generated.resources.chat_choice_executing_create
import aichecklists.core.designsystem.generated.resources.chat_choice_executing_default
import aichecklists.core.designsystem.generated.resources.chat_choice_executing_delete
import aichecklists.core.designsystem.generated.resources.chat_choice_executing_move
import aichecklists.core.designsystem.generated.resources.chat_choice_executing_set_reminder
import aichecklists.core.designsystem.generated.resources.chat_choice_executing_undo
import aichecklists.core.designsystem.generated.resources.chat_choice_move_reminders
import aichecklists.core.designsystem.generated.resources.chat_choice_move_to_list
import aichecklists.core.designsystem.generated.resources.chat_choice_other
import aichecklists.core.designsystem.generated.resources.chat_choice_undo
import aichecklists.core.designsystem.generated.resources.chat_choice_which_list
import aichecklists.core.designsystem.generated.resources.chat_choice_which_list_truncated
import aichecklists.core.designsystem.generated.resources.chat_question_add
import aichecklists.core.designsystem.generated.resources.chat_question_attach
import aichecklists.core.designsystem.generated.resources.chat_question_complete
import aichecklists.core.designsystem.generated.resources.chat_question_create
import aichecklists.core.designsystem.generated.resources.chat_question_delete
import aichecklists.core.designsystem.generated.resources.chat_question_set_reminder
import aichecklists.core.designsystem.generated.resources.chat_choice_action_create_items
import aichecklists.core.designsystem.generated.resources.chat_object_file_a11y
import aichecklists.core.designsystem.generated.resources.chat_object_item_a11y
import aichecklists.core.designsystem.generated.resources.chat_object_name_a11y
import aichecklists.core.designsystem.generated.resources.chat_object_time_a11y
import aichecklists.core.designsystem.generated.resources.chat_preview_checklist_label
import aichecklists.core.designsystem.generated.resources.chat_preview_files_count
import aichecklists.core.designsystem.generated.resources.inbox_checklist_name
import aichecklists.core.designsystem.generated.resources.items_count
import org.jetbrains.compose.resources.PluralStringResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString

/**
 * ViewModel for the AI Chat screen.
 *
 * State machine (idle ↔ processing ↔ preview):
 *   1. idle: [ChatScreenState.isProcessing]=false, pendingChoice=null
 *   2. OnSendClick → blank check → classify intent → resolve to a choice block (write) or inline (read)
 *   3. OnChoiceSelected(Execute) → dispatch ToolCall → success message
 *   4. OnChoiceDismissed → back to idle, with a visible "cancelled" reply
 *
 * Phase C additions:
 *   - [ChatIntent.FreeForm] → [runAgentTurn] (Layer 3 via chat_agent CF)
 *   - History persistence via [chatHistoryRepository] (Room, survives restarts)
 *   - Checklist context built from [checklistRepository] for Layer 3 requests
 */
class ChatViewModel(
    private val aiChatRepository: AiChatRepository,
    private val toolCallDispatcher: ToolCallDispatcher,
    private val previewRenderer: ToolCallPreviewRenderer,
    // Shared with previewRenderer on purpose: the agent batch and the D2 object rows must spell
    // one moment the same way, and two formatters would drift.
    private val dateFormatter: ChatDateFormatter,
    private val localeProvider: ChatLocaleProvider,
    private val chatHistoryRepository: ChatHistoryRepository,
    // Stage 3: persists the agent's tool rounds so a past turn's ping-pong survives a restart.
    // Kept separate from chatHistoryRepository on purpose — history owns the visible prose,
    // this owns the machine rounds, and neither duplicates the other.
    private val agentTranscriptRepository: AgentTranscriptRepository,
    private val checklistRepository: ChecklistRepository,
    private val userDataRepository: UserDataRepository,
    private val aiChatPreferencesRepository: AiChatPreferencesRepository,
    private val analytics: AnalyticsTracker,
    private val aiModelExperimentTracker: AiModelExperimentTracker,
    private val logger: AppLogger,
    // Server credit economics (get_credits_info): `premium_daily_credits_cap` is the number the
    // out-of-credits banner promises. Null in tests that do not care → the copy without a number.
    private val creditsConfigProvider: CreditsConfigProvider? = null,
    // Store half of `premium = revenueCat || firestore`; the Firestore half is UserData.isPremium.
    // Null (no binding / tests) = not entitled by the store.
    private val storeEntitlementSource: StoreEntitlementSource? = null,
    // "web" → a not-Google-linked user gets the Guest banner (sign in) instead of Free (upsell).
    private val platformName: String = getPlatformName(),
    // Adding a task without the AI (the draft card, "Save as a task"). Null = the card never shows.
    private val taskCapture: ChatTaskCapture? = null,
) : AppViewModel<ChatScreenState, ChatScreenIntent, ChatScreenSideEffect>() {

    // Welcome message is rendered as a fixed UI affordance in ChatScreen
    // (via stringResource so it follows the system locale). ViewModel keeps
    // messages strictly as user-driven content — seeded from Room history on init.
    private val _screenState = MutableStateFlow(ChatScreenState())
    override val screenState: StateFlow<ChatScreenState> = _screenState

    private val _sideEffect = MutableSharedFlow<ChatScreenSideEffect>(extraBufferCapacity = 16)
    val sideEffect: Flow<ChatScreenSideEffect> = _sideEffect.asSharedFlow()

    /**
     * Assistant messages this session has already thumbed down, so a reopened feedback sheet
     * is reported as the repeat it is.
     *
     * Measured 2026-07-31: one message_id carried 6 `ai_chat_thumb_down` events, another 3,
     * two more 2 each — 13 of 27 events were repeats on 4 messages. Without a marker the
     * counter reads as "26 answers users disliked", which is the same inflation `purchase_failed`
     * showed (13 events, ≤5 users). We mark instead of dropping: how often someone re-dislikes
     * the same reply is real signal, so the raw stream stays whole and the funnel filters on
     * `is_repeat_tap = false`. Same contract as the paywall's repeat-tap marker.
     */
    private val thumbedDownMessageIds = mutableSetOf<String>()

    /**
     * Pause/resume mechanism for the agent loop choice block.
     *
     * When the agent returns mutating tool calls, [runAgentTurn] sets this to a new
     * [CompletableDeferred] and suspends on [await()]. The choice handlers
     * ([handleChoiceSelected] for the ExecuteAll chip / [handleChoiceDismissed] for the
     * escape chip) complete it with [AgentPlanDecision.Approved] / [AgentPlanDecision.Declined].
     * The loop resumes after the user decides. "Clear chat" completes it with
     * [AgentPlanDecision.Abandoned] so the suspended turn ends without a reply. Cleared to null at
     * the start of each new turn so stale completions are ignored.
     */
    @Volatile
    private var _pendingAgentDecision: CompletableDeferred<AgentPlanDecision>? = null

    /**
     * How a suspended agent plan card was resolved. Three outcomes, not a Boolean: a plan the user
     * never answered because they wiped the chat is neither consent nor refusal — answering it
     * "declined" would send one more server round and write its reply into the empty chat.
     */
    private enum class AgentPlanDecision { Approved, Declined, Abandoned }

    /**
     * Escalation context for the currently-shown write-intent choice block. Captured when the
     * choice is built (write-intent preview path) so the FreeForm ("Something else") chip can
     * reproduce the old reject-escalation by source layer (Local → Classifier → FullChat).
     * Null when no write-intent choice is shown (e.g. agent batch / ambiguous match).
     */
    @Volatile
    private var _choiceSourceLayer: RoutingLayer? = null

    /**
     * Wall-clock millis captured when the user taps Send (start of a turn). Read back when the
     * assistant response lands to compute [AnalyticsParams.LATENCY_MS] for [AnalyticsEvents.Chat.RESPONSE_RECEIVED].
     * The chat processes one turn at a time (gated by [ChatScreenState.isProcessing]), so a single
     * field is sufficient — no per-message map needed. Null means "no in-flight turn to measure".
     */
    @Volatile
    private var _turnStartMs: Long? = null

    // ── Out-of-credits banner inputs (see resolveOutOfCreditsBanner) ─────────────
    // Kept outside ChatScreenState on purpose: the state carries only the derived banner, so the
    // UI cannot re-derive it differently. Every write goes through recomputeOutOfCredits().

    /** Latest user doc; null until the first emission (→ not registered → no banner, no flicker). */
    private var bannerUser: UserData? = null

    /** RevenueCat half of Premium. */
    private var storeEntitled: Boolean = false

    /** Balance snapshot at the last 402; null = no refusal pending. */
    private var refusedAtBalance: Int? = null

    /**
     * True once the chat was opened in this process. The ViewModel is an app-scoped singleton that
     * reads the wallet at startup: without this gate a user who never opens the chat would still
     * log `banner_shown`. Transition events count only after the first open.
     */
    private var chatOpenedOnce: Boolean = false

    /**
     * Token of the turn that owns the screen. Bumped by every turn start and by "Stop"; a turn whose
     * token is no longer current writes neither state nor replies. The Job is not cancelled on purpose:
     * a tool call in progress must finish (half an add is worse than a whole one), and the HTTP layer
     * reports a cancelled call as "no connection".
     */
    private var activeTurn = 0

    private fun beginTurn(): Int = ++activeTurn

    private fun isStopped(turn: Int): Boolean = turn != activeTurn

    private var suggestionJob: Job? = null

    /** The user took the date off the draft card: it stays off until the field is emptied. */
    private var draftDateDismissed = false

    /** One add at a time: a second tap on Add must not write the task twice. */
    private var isAddingTask = false

    /** Text of the last reasoning prefill (see [ChatScreenIntent.OnPrefillInput.forceAgent]), or null. */
    private var agentPrefill: String? = null

    init {
        // Seed the message list from persisted history so the user sees
        // their previous conversation immediately on re-entry.
        //
        // This runs from the singleton ChatViewModel's init at app startup. On web
        // (wasmJs) the Room/OPFS Web Worker driver is often not ready yet at that moment,
        // so the first query throws. Previously that surfaced an error snackbar — which
        // (a) the user never triggered and cannot act on, and (b) fired before Compose
        // Resources (.cvr) finished loading, so stringResource() was still empty → an
        // empty black snackbar on every web open. It also left chat history unseeded,
        // because the seed is one-shot (no continuous re-observe). Fix: retry the query
        // with backoff until the DB is ready instead of toasting. Android resolves the
        // DB instantly, so this never retries there.
        viewModelScope.launch {
            runCatching {
                chatHistoryRepository.observeRecent(HISTORY_DISPLAY_LIMIT)
                    .retryWhen { cause, attempt ->
                        if (attempt < HISTORY_LOAD_MAX_RETRIES) {
                            logger.warning(
                                TAG,
                                "init: history load attempt ${attempt + 1} failed " +
                                    "(DB not ready?) — ${cause.message}",
                            )
                            delay(HISTORY_LOAD_RETRY_DELAY_MS)
                            true
                        } else {
                            false
                        }
                    }
                    .first()
                    .also { history ->
                        // Guard against clobbering live messages that may have arrived
                        // during the retry window.
                        if (history.isNotEmpty() && _screenState.value.messages.isEmpty()) {
                            _screenState.value = _screenState.value.copy(messages = history)
                            logger.debug(TAG, "init: loaded ${history.size} messages from history")
                        }
                    }
            }.onFailure { e ->
                // Retries exhausted (or a non-transient failure). Log only — never a
                // user-facing snackbar for a background startup seed the user can't act on.
                logger.error(TAG, "init: failed to load history after retries — ${e.message}", e)
            }
        }

        // Mirror the cached credit balance from UserDataRepository.
        // This is the canonical source (same pattern as MainScreenViewModel.aiCredits).
        // Server API responses (Layer 2 / Layer 3) also update state directly for instant
        // feedback; the next Firestore sync will reconcile any drift.
        viewModelScope.launch {
            userDataRepository.getUserDataFlow().collect { userData ->
                bannerUser = userData
                _screenState.value = _screenState.value.copy(
                    creditBalance = userData.aiCredits,
                    isPremium = userData.isPremium,
                )
                recomputeOutOfCredits(BANNER_REASON_BALANCE)
            }
        }

        // Store entitlement (RevenueCat) and the server credits config feed the banner too. Both
        // are best-effort: a failing flow is logged and the banner falls back to Firestore-only
        // Premium / the copy without a number — never a made-up value.
        storeEntitlementSource?.let { source ->
            viewModelScope.launch {
                source.isEntitled
                    .catch { e -> logger.error(TAG, "store entitlement flow failed — Firestore premium only", e) }
                    .collect { entitled ->
                        storeEntitled = entitled
                        recomputeOutOfCredits(BANNER_REASON_BALANCE)
                    }
            }
        }
        creditsConfigProvider?.let { provider ->
            viewModelScope.launch {
                provider.config.collect { recomputeOutOfCredits(BANNER_REASON_BALANCE) }
            }
        }

        // Mirror persisted Deep Thinking preference so the settings sheet toggle
        // reflects the stored value on every screen entry.
        viewModelScope.launch {
            aiChatPreferencesRepository.deepThinkingEnabledFlow.collect { enabled ->
                _screenState.value = _screenState.value.copy(deepThinkingEnabled = enabled)
            }
        }

        // D2 memory of choice: resolve the remembered default id to a NAME for the settings sheet.
        // Combined with the live checklists so a renamed list re-labels and a deleted one clears
        // the row — a reset control pointing at a list that no longer exists is worse than none.
        viewModelScope.launch {
            combine(
                aiChatPreferencesRepository.defaultChecklistIdFlow,
                checklistRepository.projects,
            ) { id, checklists -> checklists.firstOrNull { it.id == id }?.name }
                .catch { e -> logger.error(TAG, "Default checklist name flow failed", e) }
                .collect { name ->
                    _screenState.value = _screenState.value.copy(defaultChecklistName = name)
                }
        }

        // Mirror the persisted response-language override so the settings sheet reflects it on
        // entry and every agent turn forwards the pinned code (null = Auto).
        viewModelScope.launch {
            aiChatPreferencesRepository.responseLanguageFlow.collect { code ->
                _screenState.value = _screenState.value.copy(responseLanguage = code)
            }
        }
    }

    override fun onIntent(intent: ChatScreenIntent) {
        when (intent) {
            is ChatScreenIntent.OnInputChange -> {
                _screenState.value = _screenState.value.copy(inputText = intent.text)
                refreshTaskSuggestion(intent.text)
            }

            ChatScreenIntent.OnStopAnswer -> stopAnswer()

            ChatScreenIntent.OnAddDraftAsTask -> addDraftAsTask()

            ChatScreenIntent.OnDismissDraftDate -> {
                draftDateDismissed = true
                refreshTaskSuggestion(_screenState.value.inputText)
            }

            is ChatScreenIntent.OnSaveAsTask -> saveFailedMessageAsTask(intent.messageId)

            is ChatScreenIntent.OnPrefillInput -> {
                // Programmatic prefill from a quick-action chip — set text, no send.
                agentPrefill = intent.text.trim().takeIf { intent.forceAgent }
                _screenState.value = _screenState.value.copy(inputText = intent.text)
            }

            is ChatScreenIntent.OnPrefillAndSend -> {
                // Checked BEFORE the prefill: a rejected duplicate must not park the chip text in
                // the composer, where it would wait to be sent a second time after the turn ends.
                if (!admitNewTurn(source = "prefill_and_send")) return
                // Set text then dispatch in the same step (state updates are synchronous,
                // so handleSend() sees the freshly-set inputText).
                // forceAgent=true (checklist reasoning chips) bypasses classify() — see handleSend.
                _screenState.value = _screenState.value.copy(inputText = intent.text)
                handleSend(forceAgent = intent.forceAgent)
            }

            ChatScreenIntent.OnSendClick -> {
                val forceAgent = agentPrefill != null && agentPrefill == _screenState.value.inputText.trim()
                handleSend(forceAgent = forceAgent)
            }

            is ChatScreenIntent.OnChoiceEditChange -> {
                val current = _screenState.value.pendingChoice ?: return
                _screenState.value = _screenState.value.copy(
                    pendingChoice = current.copy(editText = intent.text),
                )
            }

            is ChatScreenIntent.OnChoiceSelected -> handleChoiceSelected(intent.optionId)

            is ChatScreenIntent.OnChoiceMemoryToggle -> {
                val current = _screenState.value.pendingChoice ?: return
                // Bookkeeping only — nothing is persisted until a candidate chip is tapped, since
                // the preference is "that list from now on" and there is no "that list" yet.
                _screenState.value = _screenState.value.copy(
                    pendingChoice = current.copy(rememberChoice = intent.enabled),
                )
            }

            ChatScreenIntent.OnResetDefaultChecklist -> {
                viewModelScope.launch {
                    runCatching { aiChatPreferencesRepository.setDefaultChecklistId(null) }
                        .onFailure { e ->
                            logger.error(TAG, "Failed to reset default checklist", e)
                            _sideEffect.emit(ChatScreenSideEffect.ShowSnackbar("chat_generic_error"))
                        }
                }
            }

            ChatScreenIntent.OnChoiceDismissed -> handleChoiceDismissed()

            ChatScreenIntent.OnChoiceEditConfirmed -> handleChoiceEditConfirmed()

            is ChatScreenIntent.AppendAssistantMessage -> {
                // ChatRoute resolved a localised messageKey and is round-tripping
                // the final text back so it lands in chat history with correct locale.
                // linkedChecklistId is preserved for the "Open checklist" button.
                // askAiForText is preserved for the "Ask AI" fallback button on Unknown responses.
                // routedLayer is preserved so thumb feedback reports the tier, not "unknown".
                addAssistantMessage(
                    intent.text,
                    linkedChecklistId = intent.linkedChecklistId,
                    askAiForText = intent.askAiForText,
                    retryText = intent.retryText,
                    routedLayer = intent.routedLayer,
                )
            }

            is ChatScreenIntent.OnRetryClick -> {
                // Re-send the failed message through the normal pipeline. State updates are
                // synchronous, so handleSend() reads the freshly-seeded inputText (it also
                // clears the field afterwards). A fresh user bubble is appended — honest.
                // Gated before the prefill for the same reason as OnPrefillAndSend.
                if (!admitNewTurn(source = "retry")) return
                _screenState.value = _screenState.value.copy(inputText = intent.text)
                handleSend()
            }

            ChatScreenIntent.OnPaywallCtaClick -> {
                // The user acted on the out-of-credits banner. Nothing to undo or clean up —
                // just hand them to the paywall (both hosts observe NavigateToPaywall).
                //
                // The source tag is the point, not decoration: "paywall_shown with source=chat —
                // expect a rise in users hitting the limit" is the post-release signal the Layer 1
                // disconnect is judged on (docs/decisions/2026-07-15-remove-ai-chat-layer1.md).
                // Merged with the credits chip, that number cannot answer the question it was
                // written for.
                trackOutOfCreditsCtaTapped(OutOfCreditsBannerState.Free(premiumDailyCredits = null))
                viewModelScope.launch {
                    _sideEffect.emit(
                        ChatScreenSideEffect.NavigateToPaywall(
                            source = ChatScreenSideEffect.NavigateToPaywall.SOURCE_INSUFFICIENT_CREDITS,
                        )
                    )
                }
            }

            ChatScreenIntent.OnOutOfCreditsSignInClick -> {
                // Web guest: the host owns Google sign-in (and its failure snackbar). The banner
                // goes away by itself when the linked balance arrives through the user-data flow.
                trackOutOfCreditsCtaTapped(OutOfCreditsBannerState.Guest)
                viewModelScope.launch { _sideEffect.emit(ChatScreenSideEffect.RequestGoogleSignIn) }
            }

            ChatScreenIntent.OnHelpClick -> {
                _screenState.value = _screenState.value.copy(showPricingSheet = true)
            }

            ChatScreenIntent.OnHelpDismiss -> {
                _screenState.value = _screenState.value.copy(showPricingSheet = false)
            }

            ChatScreenIntent.OnFeaturesHelpClick -> {
                _screenState.value = _screenState.value.copy(showFeaturesSheet = true)
            }

            ChatScreenIntent.OnFeaturesHelpDismiss -> {
                _screenState.value = _screenState.value.copy(showFeaturesSheet = false)
            }

            ChatScreenIntent.OnBackClick -> {
                viewModelScope.launch { _sideEffect.emit(ChatScreenSideEffect.NavigateBack) }
            }

            ChatScreenIntent.OnSettingsClick -> {
                _screenState.value = _screenState.value.copy(showSettingsSheet = true)
            }

            ChatScreenIntent.OnSettingsDismiss -> {
                _screenState.value = _screenState.value.copy(showSettingsSheet = false)
            }

            is ChatScreenIntent.OnDeepThinkingToggle -> {
                // Persist to DataStore; the Flow collector in init {} will update state automatically.
                viewModelScope.launch {
                    aiChatPreferencesRepository.setDeepThinkingEnabled(intent.enabled)
                }
            }

            ChatScreenIntent.OnResponseLanguageClick -> {
                _screenState.value = _screenState.value.copy(showResponseLanguageSheet = true)
            }

            is ChatScreenIntent.OnResponseLanguageSelected -> {
                // Explicit user selection only (this handler IS the explicit pick — the reactive
                // init {} collector never dispatches this intent), mirroring the Settings picker
                // (SettingsViewModel.persistLanguage). Second surface for language_selected so the
                // chat reply-language picker is measurable too; source distinguishes it from Settings.
                // null code = "Auto" → "system", consistent with Settings ("system" for null tag).
                analytics.event(
                    name = AnalyticsEvents.Settings.LANGUAGE_SELECTED,
                    params = mapOf(
                        AnalyticsParams.LANGUAGE to (intent.code ?: "system"),
                        AnalyticsParams.SOURCE to "chat_picker",
                    ),
                )
                // Close the picker immediately; persist to DataStore, and the init {} collector
                // mirrors the new value back into state (single source of truth).
                _screenState.value = _screenState.value.copy(showResponseLanguageSheet = false)
                viewModelScope.launch {
                    runCatching { aiChatPreferencesRepository.setResponseLanguage(intent.code) }
                        .onFailure { e ->
                            logger.error(TAG, "Failed to persist response language", e)
                            _sideEffect.emit(ChatScreenSideEffect.ShowSnackbar("chat_generic_error"))
                        }
                }
            }

            ChatScreenIntent.OnResponseLanguagePickerDismiss -> {
                _screenState.value = _screenState.value.copy(showResponseLanguageSheet = false)
            }

            is ChatScreenIntent.OnClearChat -> {
                // Release a turn suspended on its plan card before wiping its state, else
                // runAgentTurn hangs on await() forever. Abandoned (not Declined): no declined
                // round to the server, no reply into the chat that is being emptied.
                abandonPendingPlan(reason = "chat cleared")
                viewModelScope.launch {
                    chatHistoryRepository.clear()
                    // Clear the agent's tool memory too, else "Clear chat" would wipe the visible
                    // prose while the model kept privately remembering the rounds behind it.
                    agentTranscriptRepository.clear()
                    _screenState.value = _screenState.value.copy(
                        messages = emptyList(),
                        showSettingsSheet = false,
                    )
                    // The start screen is back, and the chat itself may have changed the counts.
                    refreshStartSummary()
                }
            }

            is ChatScreenIntent.OnOpenChecklist -> {
                viewModelScope.launch {
                    _sideEffect.emit(ChatScreenSideEffect.NavigateToChecklist(intent.checklistId))
                }
            }

            is ChatScreenIntent.OnAskAiFallback -> handleAskAiFallback(intent.text)

            // ── Attachment intents ────────────────────────────────────────────

            is ChatScreenIntent.OnPickAttachment -> {
                // Trigger-flag pattern (item-attachments solution): set the picker type so
                // the UI's LaunchedEffect can launch the correct platform picker.
                _screenState.value = _screenState.value.copy(
                    attachmentPickerType = intent.source,
                )
            }

            ChatScreenIntent.OnAttachmentPickerTriggered -> {
                // Reset trigger-flag after UI has consumed it. Prevents re-launch on recompose.
                _screenState.value = _screenState.value.copy(attachmentPickerType = null)
            }

            is ChatScreenIntent.OnAttachmentPicked -> handleAttachmentPicked(intent.attachment)

            is ChatScreenIntent.OnRemoveAttachment -> {
                _screenState.value = _screenState.value.copy(
                    pendingAttachments = _screenState.value.pendingAttachments
                        .filter { it.sourcePath != intent.sourcePath }
                )
            }

            ChatScreenIntent.OnVoiceRecordingStarted -> {
                // Mic tapped — user initiated a voice recording. Track EVERY mic action (start →
                // cancel / transcribe / fail) so we can measure how popular voice input is and where
                // it drops off. No side effect here: the gesture host already called the recorder's
                // start() (which owns the permission request) — asking the UI to start it again
                // released the running recorder and deleted its file.
                analytics.event(name = AnalyticsEvents.Chat.VOICE_STARTED)
                _screenState.value = _screenState.value.copy(
                    isRecording = true,
                    voiceRecordingError = null,
                )
            }

            // UI-only: the press ended before the recorder started. The terminal outcome (and its
            // analytics + snackbar) still comes through OnVoiceRecordingStopped when the start settles.
            ChatScreenIntent.OnVoicePressReleasedBeforeStart -> {
                _screenState.value = _screenState.value.copy(isRecording = false)
            }

            is ChatScreenIntent.OnVoiceRecordingStopped -> handleVoiceRecordingStopped(
                recordingPath = intent.recordingPath,
                mimeType = intent.mimeType,
                cancelReason = intent.cancelReason,
            )

            is ChatScreenIntent.OnFeedbackOpen -> {
                // Opening the feedback sheet IS the thumb-down moment (the bubble's feedback icon
                // is the dislike affordance — there is no separate OnThumbDownClick intent). Track
                // THUMB_DOWN here; the FEEDBACK event fires later on Submit with the written text.
                val msg = intent.message
                // add() returns false when the id was already present — that IS the repeat,
                // read and recorded in one step so a double-open can't slip through between them.
                val isRepeatTap = !thumbedDownMessageIds.add(msg.id)
                analytics.event(
                    name = AnalyticsEvents.Chat.THUMB_DOWN,
                    params = mapOf(
                        AnalyticsParams.MESSAGE_ID to msg.id,
                        AnalyticsParams.ROUTED_LAYER to (msg.routedLayer?.name ?: "unknown"),
                        // Boolean, not String: the paywall emits this same property as a Boolean
                        // (PaywallViewModel:440), and one property arriving as two types splits it
                        // in Amplitude. Firebase normalises either way, Amplitude does not.
                        AnalyticsParams.IS_REPEAT_TAP to isRepeatTap,
                        AnalyticsParams.DEEP_THINKING_ENABLED to _screenState.value.deepThinkingEnabled.toString(),
                    ),
                )
                logger.info(TAG, "THUMB_DOWN tracked: message_id=${msg.id}")
                _screenState.value = _screenState.value.copy(
                    feedbackTarget = intent.message,
                    feedbackText = "",
                )
            }

            is ChatScreenIntent.OnThumbUpClick -> {
                // Fire-and-forget positive feedback signal + lightweight snackbar
                // confirmation so the user sees that their tap was registered.
                val msg = intent.message
                analytics.event(
                    name = AnalyticsEvents.Chat.THUMB_UP,
                    params = mapOf(
                        AnalyticsParams.MESSAGE_ID to msg.id,
                        AnalyticsParams.ROUTED_LAYER to (msg.routedLayer?.name ?: "unknown"),
                        AnalyticsParams.DEEP_THINKING_ENABLED to _screenState.value.deepThinkingEnabled.toString(),
                    ),
                )
                logger.info(TAG, "THUMB_UP tracked: message_id=${msg.id}")
                viewModelScope.launch {
                    _sideEffect.emit(ChatScreenSideEffect.ShowSnackbar("chat_thumb_up_thanks"))
                }
            }

            is ChatScreenIntent.OnFeedbackTextChange -> {
                _screenState.value = _screenState.value.copy(feedbackText = intent.text)
            }

            ChatScreenIntent.OnFeedbackDismiss -> {
                _screenState.value = _screenState.value.copy(
                    feedbackTarget = null,
                    feedbackText = "",
                    isSubmittingFeedback = false,
                )
            }

            ChatScreenIntent.OnFeedbackSubmit -> handleFeedbackSubmit()

            is ChatScreenIntent.OnSetScreenContext -> {
                _screenState.value = _screenState.value.copy(
                    contextChecklistId = intent.checklistId,
                    contextSurface = intent.surface,
                )
                logger.debug(TAG, "screen context set: surface=${intent.surface} checklist=${intent.checklistId}")
            }

            ChatScreenIntent.OnScreenSurfaceCleared -> {
                _screenState.value = _screenState.value.copy(contextSurface = ChatSurface.Unknown)
                logger.debug(TAG, "screen surface cleared (checklist context kept)")
            }

            is ChatScreenIntent.OnChatOpened -> {
                // Fired once per open from the screen composition root (ChatRoute) or the
                // inline dock (App.kt) — NOT from init (the ViewModel is an App-scoped singleton,
                // so init runs once per process and would under-count opens).
                analytics.screenView(AnalyticsScreens.CHAT)
                analytics.event(
                    name = AnalyticsEvents.Chat.OPENED,
                    params = mapOf(
                        AnalyticsParams.SOURCE to intent.source,
                        // WHICH screen the dock was opened over. Reuses the existing `surface`
                        // param — a name registers on first ingest, so no taxonomy change is
                        // needed. "none" (not null) so the control arm has a countable
                        // denominator instead of a missing property.
                        AnalyticsParams.SURFACE to
                            (_screenState.value.contextSurface.wireValue ?: "none"),
                    ),
                )
                logger.debug(TAG, "chat opened: source=${intent.source} surface=${_screenState.value.contextSurface}")
                chatOpenedOnce = true
                refreshStartSummary()
                // The banner is already in state (derived from the cached wallet) — report that the
                // user SAW it on this open. No event when there is no banner.
                _screenState.value.outOfCredits?.let { trackOutOfCreditsBannerShown(it, BANNER_REASON_OPEN, intent.source) }
                // Fresh credits config for the banner copy (premium_daily_credits_cap). A failure
                // keeps the last good value and is logged inside the provider.
                creditsConfigProvider?.let { provider -> viewModelScope.launch { provider.refresh() } }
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

    // ─── Feedback flow ────────────────────────────────────────────────────────

    private fun handleFeedbackSubmit() {
        val state = _screenState.value
        val target = state.feedbackTarget ?: return
        val feedbackText = state.feedbackText.trim()

        // Blank feedback is allowed — a bare thumb-down without comment is itself a valid
        // signal (user disliked the answer but didn't want to elaborate). The Submit button
        // in ChatFeedbackSheet is enabled regardless of text, so this handler must mirror
        // that — silently dropping the submit because of empty text breaks the UI contract.

        // Find the user question that preceded this assistant message in the history.
        val messages = state.messages
        val assistantIdx = messages.indexOfFirst { it.id == target.id }
        val precedingUser = messages
            .take(assistantIdx.coerceAtLeast(0))
            .lastOrNull { it.role == ChatRole.User }
        val question = precedingUser?.content ?: ""
        val answer = target.content

        _screenState.value = state.copy(isSubmittingFeedback = true)

        viewModelScope.launch {
            // Emit an Amplitude/Firebase event with the question/answer/feedback triplet
            // so the team can mine it offline (skill /ai-chat-feedback-fixer). A dedicated
            // per-feedback Cloud Function endpoint was intentionally NOT built — Amplitude
            // `ai_chat_feedback` already covers the knowledge-base goal (decision 2026-06-17).
            // Deep Thinking toggle state is included so analytics can correlate
            // feedback complaints with the toggle. Real-world: most "didn't parse"
            // feedbacks have been from users who left Deep Thinking ON between
            // sessions — segmenting by this flag lets us measure if the
            // command-override fix actually closes that segment.
            analytics.event(
                name = AnalyticsEvents.Chat.FEEDBACK,
                params = mapOf(
                    "question" to question,
                    "answer" to answer,
                    "feedback" to feedbackText,
                    AnalyticsParams.MESSAGE_ID to target.id,
                    AnalyticsParams.ROUTED_LAYER to (target.routedLayer?.name ?: "unknown"),
                    AnalyticsParams.DEEP_THINKING_ENABLED to state.deepThinkingEnabled.toString(),
                ),
            )
            logger.info(TAG, "FEEDBACK tracked: feedback_len=${feedbackText.length} message_id=${target.id}")
            _sideEffect.emit(ChatScreenSideEffect.ShowSnackbar("chat_feedback_submitted"))
            _screenState.value = _screenState.value.copy(
                feedbackTarget = null,
                feedbackText = "",
                isSubmittingFeedback = false,
            )
        }
    }

    // ─── Response funnel analytics ──────────────────────────────────────────────

    /**
     * Tracks [AnalyticsEvents.Chat.RESPONSE_RECEIVED] — the bottom of the send funnel.
     *
     * Called from every terminal point of a turn (inline dispatch result, preview shown,
     * agent Final, agent error). [outcome] is one of:
     *  - "answer"  → a textual answer or inline dispatch result landed
     *  - "preview" → a write-intent preview / agent plan-card was shown for confirmation
     *  - "error"   → the turn failed (service/network/round-cap/insufficient-credits)
     *
     * Latency is measured from [_turnStartMs] (set in [handleSend]); null when there is no
     * in-flight turn (e.g. an "Ask AI" fallback opened without going through handleSend — then
     * the latency param is simply omitted). [_turnStartMs] is cleared so a late duplicate
     * terminal call doesn't emit a second response_received for the same turn.
     *
     * @param routedLayer The layer that produced the response; null → "unknown".
     * @param creditsUsed Credits the server actually CHARGED for this turn. Defaults to the
     *   layer's list price ([creditsForLayer]) because a layer that answers always bills it.
     *   Pass 0 when the layer *refused* the turn (HTTP 402): the request reached Layer 2, so
     *   routed_layer is honestly "Classifier", but nothing was charged — defaulting there would
     *   inflate the credits_used sum by one per refusal, which is exactly what shipped.
     */
    private fun trackResponseReceived(
        routedLayer: RoutingLayer?,
        outcome: String,
        creditsUsed: Int? = creditsForLayer(routedLayer),
        modelVariant: String? = null,
        modelId: String? = null,
        aiFlow: String? = null,
    ) {
        val params = mutableMapOf<String, Any>(
            AnalyticsParams.ROUTED_LAYER to (routedLayer?.name ?: "unknown"),
            AnalyticsParams.OUTCOME to outcome,
        )
        creditsUsed?.let { params[AnalyticsParams.CREDITS_USED] = it }
        _turnStartMs?.let { start -> params[AnalyticsParams.LATENCY_MS] = nowMillis() - start }
        _turnStartMs = null
        // Guardrail dimensions for the AI-model A/B test — present only on Layer 3 agent responses
        // that carry them; omitted for Layer 1/2 and error paths so the event schema stays clean.
        modelVariant?.let { params[AnalyticsParams.AI_MODEL_VARIANT] = it }
        modelId?.let { params[AnalyticsParams.AI_MODEL_ID] = it }
        aiFlow?.let { params[AnalyticsParams.AI_FLOW] = it }
        analytics.event(name = AnalyticsEvents.Chat.RESPONSE_RECEIVED, params = params)
        // A turn the server answered (it charged → the wallet works) releases the refusal latch.
        if (refusedAtBalance != null && outcome in ANSWERED_OUTCOMES) {
            refusedAtBalance = null
            recomputeOutOfCredits(BANNER_REASON_BALANCE)
        }
    }

    /** The AI-model A/B arm carried by a step result, if any (only success-carrying variants have it). */
    private fun AgentStepResult.modelVariantOrNull(): String? = when (this) {
        is AgentStepResult.ToolCalls -> modelVariant
        is AgentStepResult.Final -> modelVariant
        is AgentStepResult.Options -> modelVariant
        is AgentStepResult.InvalidRequest,
        is AgentStepResult.VoiceRefused,
        AgentStepResult.InsufficientCredits,
        AgentStepResult.NetworkError,
        AgentStepResult.ServiceError,
        -> null
    }

    /** The concrete AI model id carried by a step result, if any. */
    private fun AgentStepResult.modelIdOrNull(): String? = when (this) {
        is AgentStepResult.ToolCalls -> modelId
        is AgentStepResult.Final -> modelId
        is AgentStepResult.Options -> modelId
        is AgentStepResult.InvalidRequest,
        is AgentStepResult.VoiceRefused,
        AgentStepResult.InsufficientCredits,
        AgentStepResult.NetworkError,
        AgentStepResult.ServiceError,
        -> null
    }

    /** The balance after this step, if the server reported one. */
    private fun AgentStepResult.creditsRemainingOrNull(): Int? = when (this) {
        is AgentStepResult.ToolCalls -> creditsRemaining
        is AgentStepResult.Final -> creditsRemaining
        is AgentStepResult.Options -> creditsRemaining
        else -> null
    }

    /** The server AI flow tag carried by a step result, if any. */
    private fun AgentStepResult.aiFlowOrNull(): String? = when (this) {
        is AgentStepResult.ToolCalls -> aiFlow
        is AgentStepResult.Final -> aiFlow
        is AgentStepResult.Options -> aiFlow
        is AgentStepResult.InvalidRequest,
        is AgentStepResult.VoiceRefused,
        AgentStepResult.InsufficientCredits,
        AgentStepResult.NetworkError,
        AgentStepResult.ServiceError,
        -> null
    }

    // ─── Out-of-credits banner ──────────────────────────────────────────────────

    /**
     * Re-derives [ChatScreenState.outOfCredits] from the current inputs and logs
     * `ai_chat_out_of_credits_banner_shown` on a transition (null → variant, or a variant change).
     * Also releases the refusal latch when the live balance rose above its snapshot.
     *
     * Called after EVERY write to an input: the user doc, the store entitlement, the credits config,
     * the optimistic balance from a server response, the latch itself. Synchronous on purpose — the
     * banner is in state by the time the refusal effect reaches the host.
     */
    private fun recomputeOutOfCredits(reason: String) {
        val state = _screenState.value
        refusedAtBalance = releaseRefusalLatchOnBalance(refusedAtBalance, state.creditBalance)
        val user = bannerUser
        val banner = resolveOutOfCreditsBanner(
            registered = user?.userId?.isNotBlank() == true,
            balance = state.creditBalance,
            isPremium = state.isPremium || storeEntitled,
            isWebGuest = platformName == PLATFORM_WEB && user?.isGoogleLinked != true,
            refusedAtBalance = refusedAtBalance,
            premiumDailyCreditsCap = creditsConfigProvider?.config?.value?.premiumDailyCreditsCap,
        )
        val previous = state.outOfCredits
        if (banner == previous) return
        _screenState.value = _screenState.value.copy(outOfCredits = banner)
        if (banner != null && chatOpenedOnce && banner.analyticsVariant != previous?.analyticsVariant) {
            trackOutOfCreditsBannerShown(banner, reason, source = null)
        }
    }

    private fun trackOutOfCreditsBannerShown(banner: OutOfCreditsBannerState, reason: String, source: String?) {
        val params = mutableMapOf<String, Any>(
            AnalyticsParams.VARIANT to banner.analyticsVariant,
            AnalyticsParams.REASON to reason,
        )
        source?.let { params[AnalyticsParams.SOURCE] = it }
        analytics.event(name = AnalyticsEvents.Chat.OUT_OF_CREDITS_BANNER_SHOWN, params = params)
    }

    private fun trackOutOfCreditsCtaTapped(variant: OutOfCreditsBannerState) {
        analytics.event(
            name = AnalyticsEvents.Chat.OUT_OF_CREDITS_CTA_TAPPED,
            params = mapOf(AnalyticsParams.VARIANT to variant.analyticsVariant),
        )
    }

    /**
     * Sets the refusal latch at the current balance, re-derives the banner and fires
     * [ChatScreenSideEffect.OutOfCreditsRefused] — the visible response to the refused tap (nudge +
     * "Not sent."), emitted even when the banner was already up. Shared by every 402: chat turns
     * ([emitInsufficientCredits]) and voice transcription.
     */
    private suspend fun latchRefusal() {
        refusedAtBalance = _screenState.value.creditBalance
        recomputeOutOfCredits(BANNER_REASON_REFUSAL)
        _sideEffect.emit(ChatScreenSideEffect.OutOfCreditsRefused)
    }

    /**
     * The single answer to "the server refused this turn — the wallet is empty" (HTTP 402),
     * whichever layer hit the wall.
     *
     * EVERY 402 on a chat turn routes here, and new ones must too. The bug this exists to prevent
     * is not one bad branch but a family of them: each 402 site grew its own dialect of "out of
     * credits" (Layer 2 blamed the user's phrasing via Unknown; Layer 3 showed a CTA-less snackbar
     * tagged outcome="error" and billed 3 credits for a turn that cost 0), and fixing them one at
     * a time is how the survivors stayed hidden. One helper = one behaviour:
     *
     *   - The answer is the out-of-credits banner ([ChatScreenState.outOfCredits]), not a chat
     *     bubble (owner decision 2026-11-26, reference: the Claude app): the refusal latch is set,
     *     NO assistant message is written, the user's bubble stays, and
     *     [ChatScreenSideEffect.OutOfCreditsRefused] nudges the banner. No "Ask AI" anywhere (it
     *     asks an empty wallet for 3 more credits and 402s again), no escalation to Layer 3.
     *   - Analytics report outcome="insufficient_credits" with credits_used=0 — a refused turn is
     *     neither an "answer" nor an "error" nor a charge.
     *   - The spinner stops.
     *
     * Call sites: the send path and the "I meant something else" reject path (both Layer 2
     * classify() 402s, see [ChatIntent.InsufficientCredits]) and the Layer 3 agent loop
     * ([AgentStepResult.InsufficientCredits], reached via Deep Thinking ON / a vague L2 / a
     * Classifier-source escalation).
     *
     * @param layer The layer that refused; reported verbatim as routed_layer, so the funnel can
     *   still tell a 1-credit refusal from a 3-credit one even though both charged nothing.
     */
    private suspend fun emitInsufficientCredits(layer: RoutingLayer?) {
        logger.info(TAG, "${layer?.name ?: "Unknown layer"} refused the turn (402) — out-of-credits banner, no bubble")
        trackResponseReceived(layer, outcome = OUTCOME_INSUFFICIENT_CREDITS, creditsUsed = 0)
        _screenState.value = _screenState.value.copy(isProcessing = false)
        latchRefusal()
    }

    /** Maps a routing layer to its credit cost (Layer 1 = 0, Layer 2 = 1, Layer 3 = 3). */
    private fun creditsForLayer(layer: RoutingLayer?): Int? = when (layer) {
        RoutingLayer.Local -> 0
        RoutingLayer.Classifier -> 1
        RoutingLayer.FullChat -> 3
        null -> null
    }

    /**
     * Tracks [AnalyticsEvents.Chat.PREVIEW_SHOWN] — top of the preview confirm funnel.
     * [AnalyticsParams.ACTION_TYPE] is the ToolCall's simple name (AddItem, DeleteItem,
     * CreateChecklist, …) so the funnel can be segmented by action kind.
     */
    private fun trackPreviewShown(toolCall: ToolCall) {
        analytics.event(
            name = AnalyticsEvents.Chat.PREVIEW_SHOWN,
            params = mapOf(AnalyticsParams.ACTION_TYPE to (toolCall::class.simpleName ?: "unknown")),
        )
    }

    // ─── Send flow ────────────────────────────────────────────────────────────

    /**
     * The single gate every entry that starts a NEW turn passes first (Send, prefill chips, Retry,
     * Ask AI). Prefill chips, Retry and Ask AI reach the send path from outside the composer, whose
     * disabled Send never covered them — a double tap started two parallel agent turns: two
     * 3-credit charges, the same user message twice, the second turn orphaning the first one's
     * plan-card decision (prod 2026-11-22). Two states, two answers:
     *
     *  - **A turn is running** ([ChatScreenState.isProcessing]): the request is refused. The user is
     *    looking at that turn's typing indicator and the extra tap repeats the request already on
     *    screen, so a snackbar per tap would only add noise — the drop is logged with its reason.
     *  - **A plan card waits for an answer** (isProcessing is false there): the user ignored the
     *    card and asked for something else — a new intent, not a duplicate. Owner decision
     *    2026-11-23: the new request REPLACES the plan ([abandonPendingPlan]) and goes through.
     *    The VM is an app singleton and the card survives a closed dock, so refusing here would
     *    swallow a chip tapped on another screen with no feedback at all.
     *
     * @return true when the caller may start the turn; false when it must stop.
     */
    private fun admitNewTurn(source: String): Boolean {
        if (_screenState.value.isProcessing) {
            logger.warning(TAG, "send ignored ($source): a turn is already in flight")
            return false
        }
        abandonPendingPlan(reason = "replaced by a new request ($source)")
        return true
    }

    /**
     * Ends a turn suspended on its plan card WITHOUT an answer: no declined round to the server (a
     * Gemini call for a reply nobody will see), no reply, nothing further billed — round 1 already
     * charged and is not refundable from the client. No-op when no plan is waiting.
     *
     * The card is removed HERE, synchronously, by the caller that abandons it — never by the
     * suspended turn when it resumes. That resume is dispatched later; a new turn started right
     * after this call may by then own [ChatScreenState.isProcessing] and its own card, which the
     * old turn would wipe. So the abandoned turn writes no screen state at all (see the Abandoned
     * branch in [runAgentTurn]), on any dispatcher.
     */
    private fun abandonPendingPlan(reason: String) {
        val decision = _pendingAgentDecision?.takeIf { it.isActive } ?: return
        logger.info(TAG, "agent plan card abandoned: $reason")
        _pendingAgentDecision = null
        val pending = _screenState.value.pendingChoice
        if (pending != null && pending.choice.options.any { it.action is ChoiceAction.ExecuteAll }) {
            _screenState.value = _screenState.value.copy(pendingChoice = null)
        }
        decision.complete(AgentPlanDecision.Abandoned)
    }

    /**
     * @param forceAgent When true, skip Layer 1/2 classification and route the message straight
     *                  to the reasoning agent ([runAgentTurn]). Used by the checklist-detail
     *                  reasoning chips (What's missing? / Summary / Add items) whose intent is
     *                  already a free-form question about the open checklist — classifying them
     *                  mis-routes to FindItems ("Nothing matches") or Unknown (Amplitude bug,
     *                  2026-06-02). The user message is still appended + persisted; the agent's
     *                  3-credit cost is attributed to the assistant reply (same as FreeForm).
     *                  forceAgent is ignored for attachment-only sends (those have a dedicated
     *                  CreateChecklistFromAttachment path that never reaches the agent).
     */
    private fun handleSend(forceAgent: Boolean = false) {
        if (!admitNewTurn(source = "send")) return
        val text = _screenState.value.inputText.trim()
        val attachments = _screenState.value.pendingAttachments

        // Blank guard (silent skip FORBIDDEN — CLAUDE.md rule).
        // With attachments, blank text is valid: user wants to Create checklist from file.
        if (text.isBlank() && attachments.isEmpty()) {
            viewModelScope.launch {
                _sideEffect.emit(ChatScreenSideEffect.ShowSnackbar("chat_unknown_intent_hint"))
            }
            return
        }

        // Attachments only (no text) → CreateChecklistFromAttachment directly, skip classifier.
        if (text.isBlank() && attachments.isNotEmpty()) {
            handleSendAttachmentsOnly(attachments)
            return
        }

        // Typing past a post-action offer (Undo / move) retires it — the user moved on, and the
        // Undo handle belongs to the previous turn. Questions are NOT cleared here: their input is
        // hidden, so reaching this line with one pending is not possible.
        _screenState.value.pendingChoice?.takeIf { it.isPostAction }?.let { clearChoice() }

        // Append user message (with any pending attachments attached to it)
        val userMsg = ChatMessage(
            id = generateId(),
            role = ChatRole.User,
            content = text,
            timestamp = nowMillis(),
            costCredits = 0,
            routedLayer = null,
            attachments = attachments,
        )
        // Capture the pending attachments BEFORE clearing them off the state below. The
        // AttachToItem branch (in the when-block) needs this list to build its ToolCall —
        // reading _screenState.value.pendingAttachments there would see the cleared (empty)
        // field and wrongly emit a "no files" snackbar. (These are the same files attached to
        // userMsg.attachments above; we keep an explicit local for clarity.)
        val sentAttachments = attachments
        val turn = beginTurn()
        updateMessages { it + userMsg }
        _screenState.value = _screenState.value.copy(
            inputText = "",
            pendingAttachments = emptyList(),
            isProcessing = true,
        )

        // ── Funnel: message_sent (top of the send funnel) ──────────────────────
        // Fired once here, after the blank/attachments-only guards, so it counts only real
        // sends. Start the latency clock on the same line so response_received can measure it.
        // INPUT_METHOD is "text": the voice flow only fills the input field (transcription
        // merges into inputText) — the actual dispatch is always this text-send path, so we
        // cannot distinguish a voice-originated send here without a separate state flag.
        _turnStartMs = nowMillis()
        analytics.event(
            name = AnalyticsEvents.Chat.MESSAGE_SENT,
            params = buildMap {
                put(AnalyticsParams.DEEP_THINKING_ENABLED, _screenState.value.deepThinkingEnabled.toString())
                put(AnalyticsParams.HAS_CONTEXT_CHECKLIST, (_screenState.value.contextChecklistId != null).toString())
                put(AnalyticsParams.INPUT_METHOD, "text")
                put(AnalyticsParams.CHAR_LEN, text.length)
            },
        )

        // ── forceAgent fast-path: skip classify() and the when-block entirely ──
        // The reasoning chips already know the intent is a free-form question, so any
        // classification is at best wasteful and at worst harmful (Layer 1/2 mis-tag these
        // as FindItems → "Nothing matches"). Tag the user message as FullChat (cost 0; the
        // 3-credit charge lands on the assistant reply) and go straight to the agent loop.
        if (forceAgent) {
            val taggedUserMsg = userMsg.copy(routedLayer = RoutingLayer.FullChat, costCredits = 0)
            updateMessage(userMsg.id) { taggedUserMsg }
            viewModelScope.launch {
                runCatching {
                    withContext(NonCancellable) { chatHistoryRepository.append(taggedUserMsg) }
                    val locale = localeProvider.current()
                    runAgentTurn(text, locale, turn)
                }.onFailure { e ->
                    logger.error(TAG, "handleSend(forceAgent) failed", e)
                    if (isStopped(turn)) return@launch
                    emitTransportError(e, retryText = text, routedLayer = RoutingLayer.FullChat)
                    trackResponseReceived(RoutingLayer.FullChat, outcome = "error")
                    _screenState.value = _screenState.value.copy(isProcessing = false)
                }
            }
            return
        }

        viewModelScope.launch {
            runCatching {
                val locale = localeProvider.current()
                val classification = aiChatRepository.classify(text, locale)
                logger.debug(TAG, "Classified '${text.take(40)}' → ${classification.intent::class.simpleName} conf=${classification.confidence}")

                // Update user message with routing metadata + cost, then persist it.
                // Cost is known only after classification — appended in a single .copy() to
                // avoid double recompose.
                val userCost = when {
                    // 402: Layer 2 REFUSED the turn, so it charged nothing. Priced off the layer
                    // alone (until 2026-07-16) this row claimed 1 credit and made the chat's own
                    // history disagree with the wallet. Must stay ahead of the Classifier branch.
                    classification.intent is ChatIntent.InsufficientCredits -> 0
                    // Layer 2: a successful classify_chat_intent costs 1 credit.
                    classification.layer == RoutingLayer.Classifier -> 1
                    // Layer 1 (local, parked) is free; unknown → 0.
                    else -> 0
                }
                val taggedUserMsg = userMsg.copy(
                    routedLayer = classification.layer,
                    costCredits = userCost,
                )
                updateMessage(userMsg.id) { taggedUserMsg }
                // Persist with NonCancellable so a back-nav during classify/dispatch
                // doesn't drop the user message between state.messages and Room.
                withContext(NonCancellable) { chatHistoryRepository.append(taggedUserMsg) }

                if (isStopped(turn)) {
                    // Nothing was changed yet. An empty wallet is still worth its banner.
                    if (classification.intent is ChatIntent.InsufficientCredits) latchRefusal()
                    return@runCatching
                }

                when (val intent = classification.intent) {
                    // Out of credits — answer with the truth, not the "I didn't catch that" hint,
                    // and offer the paywall. No askAiForText here on purpose: "Ask AI" asks an
                    // empty wallet for 3 MORE credits, 402s again, and was how the user had to
                    // discover the real reason.
                    ChatIntent.InsufficientCredits -> emitInsufficientCredits(classification.layer)

                    is ChatIntent.Unknown -> {
                        // Emit the Unknown hint WITH the original text so ChatRoute can
                        // round-trip it as askAiForText on the AppendAssistantMessage intent.
                        // The "Ask AI" button in ChatMessageBubble lets the user opt-in to
                        // Layer 3 (3 credits) without auto-burning on gibberish.
                        _sideEffect.emit(
                            ChatScreenSideEffect.ShowAssistantMessage(
                                messageKey = "chat_unknown_intent_hint",
                                askAiForText = text,
                                routedLayer = classification.layer,
                            )
                        )
                        trackResponseReceived(classification.layer, outcome = "answer")
                        _screenState.value = _screenState.value.copy(isProcessing = false)
                    }

                    // Layer 3 — open-ended conversation, no tool call preview.
                    // Always routed through the stateless agent loop (chat_agent CF).
                    ChatIntent.FreeForm -> {
                        runAgentTurn(text, locale, turn)
                    }

                    // Read intent — dispatch inline, no preview
                    ChatIntent.FindItems -> {
                        val query = extractQuery(text)
                        val outcome = toolCallDispatcher.dispatch(ToolCall.FindItemsQuery(query))
                        if (isStopped(turn)) return@runCatching
                        handleOutcomeInline(outcome, routedLayer = classification.layer)
                        trackResponseReceived(classification.layer, outcome = "answer")
                        _screenState.value = _screenState.value.copy(isProcessing = false)
                    }

                    // Write intents — show preview card
                    ChatIntent.CreateItem,
                    ChatIntent.DeleteItem,
                    ChatIntent.CompleteItem,
                    is ChatIntent.CreateChecklist,
                    ChatIntent.SetReminder,
                    ChatIntent.MoveReminders -> {
                        val builtToolCall = classification.preBuiltToolCall ?: buildToolCall(intent, text, locale)
                        if (builtToolCall == null) {
                            // Entity extraction failed (e.g. "remind me tomorrow" without item context).
                            // Escalate to Layer 3 (full chat) which has conversation history and can
                            // understand what the user is referring to from previous messages.
                            logger.info(TAG, "ToolCall null for ${intent::class.simpleName} — escalating to Layer 3 (agent)")
                            runAgentTurn(text, locale, turn)
                            return@runCatching
                        }
                        // P5: bias list-less commands to the currently-open checklist. Resolved to
                        // the checklist name (not id) so it flows through the dispatcher's existing
                        // hint → name-match path. Explicit hints are preserved (user choice wins).
                        val toolCall = biasToolCallToContext(builtToolCall)
                        // Generic-target "add to a checklist" with no resolvable list AND no open
                        // checklist (hint still null after context-bias) → ask "which list?" up front
                        // when 2+ lists exist (ambiguous). With 0 or 1 list there is nothing to pick,
                        // so fall through — the dispatcher resolves a null hint to the single/none list.
                        // Covers both single (AddItem) and multi (AddItems) adds; withTarget() handles both.
                        val hintlessAdd = (toolCall is ToolCall.AddItem && toolCall.checklistHint == null) ||
                            (toolCall is ToolCall.AddItems && toolCall.checklistHint == null)
                        if (hintlessAdd) {
                            // D2 memory of choice: the user explicitly asked us to stop asking, so
                            // route to their default instead of re-opening the picker. Routed by ID
                            // (the preference stores one) with the name along for copy; a default
                            // that no longer exists resolves to null and we fall through to asking
                            // — the safe direction.
                            val remembered = rememberedDefault()
                            if (isStopped(turn)) return@runCatching
                            if (remembered != null) {
                                val routed = toolCall.withTarget(remembered.id, remembered.name) ?: toolCall
                                dispatchReversible(routed, sourceLayer = classification.layer, turn = turn)
                                return@runCatching
                            }
                            val names = runCatching {
                                checklistRepository.projects.first().map { it.name }
                            }.getOrDefault(emptyList())
                            if (isStopped(turn)) return@runCatching
                            if (names.size >= 2) {
                                showWhichListChoice(toolCall, names, sourceLayer = classification.layer)
                                return@runCatching
                            }
                        }
                        // ── Ceremony proportional to reversibility (D1) ───────────────────
                        // Adding an item and ticking one off are one-tap reversible, so a
                        // confirmation question costs the user a round-trip and buys nothing:
                        // apply immediately and offer Undo afterwards. Everything else
                        // (delete / create / reminder / attach) still asks first.
                        if (isStopped(turn)) return@runCatching
                        if (toolCall is ToolCall.AddItem || toolCall is ToolCall.CompleteItem) {
                            dispatchReversible(toolCall, sourceLayer = classification.layer, turn = turn)
                            return@runCatching
                        }
                        showWriteChoice(toolCall, originalText = text, sourceLayer = classification.layer)
                    }

                    // AttachToItem — show preview only if attachments are present;
                    // otherwise emit a snackbar (silent-skip is forbidden).
                    is ChatIntent.AttachToItem -> {
                        // Use the attachments captured at send time (sentAttachments), NOT the
                        // live pendingAttachments — the latter was cleared above before this branch.
                        val currentAttachments = sentAttachments
                        if (currentAttachments.isEmpty()) {
                            _sideEffect.emit(ChatScreenSideEffect.ShowSnackbar("chat_attach_no_files"))
                            trackResponseReceived(classification.layer, outcome = "answer")
                            _screenState.value = _screenState.value.copy(isProcessing = false)
                            return@runCatching
                        }
                        // "attach this" with no real target item ("this"/"это"/blank) → the user just
                        // wants the file turned into a checklist, not pinned to a named item → build a
                        // CreateChecklistFromAttachment. A real item name ("attach this to milk") is NOT
                        // referential → stays an AttachToItem.
                        val builtToolCall = if (isReferentialAttachTarget(intent.itemText, locale)) {
                            ToolCall.CreateChecklistFromAttachment(attachments = currentAttachments)
                        } else {
                            ToolCall.AttachToItem(
                                checklistHint = intent.checklistHint,
                                itemText = intent.itemText,
                                attachments = currentAttachments,
                            )
                        }
                        // P5: bias to the open checklist when the user didn't name a list.
                        val toolCall = biasToolCallToContext(builtToolCall)
                        if (isStopped(turn)) return@runCatching
                        showWriteChoice(toolCall, originalText = text, sourceLayer = classification.layer)
                    }
                }
            }.onFailure { e ->
                logger.error(TAG, "handleSend failed", e)
                if (isStopped(turn)) return@launch
                // routedLayer = null (same as trackResponseReceived below): a catch-all failure here
                // could have died in classify, dispatch or the agent — no single tier is honest.
                emitTransportError(e, retryText = text, routedLayer = null)
                trackResponseReceived(routedLayer = null, outcome = "error")
                _screenState.value = _screenState.value.copy(isProcessing = false)
            }
        }
    }

    // ─── Choice block — build (write-intent path) ─────────────────────────────

    /**
     * Builds and shows an [AiChoiceResponse] for a single write-intent [toolCall] (the old
     * write-intent preview card). Caller must be in a suspend context (getString).
     *
     * Options:
     *  - Primary [ChoiceAction.Execute] (Add / Delete / Create / …; Destructive role for delete).
     *  - Default [ChoiceAction.Edit] (only when the tool call has editable text).
     *  - Escape: for CreateChecklistFromAttachment → [ChoiceAction.Dismiss] (no original text to
     *    re-classify). Otherwise → [ChoiceAction.FreeForm] ("Something else") which reproduces the
     *    old reject-escalation by [sourceLayer]; a separate Dismiss cancel is not added for
     *    destructive intents (Dismiss IS the safe option) and is folded into FreeForm otherwise.
     */
    private suspend fun showWriteChoice(toolCall: ToolCall, originalText: String, sourceLayer: RoutingLayer) {
        val isDelete = toolCall is ToolCall.DeleteItem
        val editable = extractItemText(toolCall).isNotBlank()
        val isFromAttachment = toolCall is ToolCall.CreateChecklistFromAttachment

        val options = buildList {
            add(
                ChoiceOption(
                    id = CHOICE_EXECUTE,
                    label = toolCall.outcomeLabel(),
                    role = if (isDelete) ChoiceRole.Destructive else ChoiceRole.Primary,
                    action = ChoiceAction.Execute(toolCall),
                ),
            )
            if (editable) {
                add(
                    ChoiceOption(
                        id = CHOICE_EDIT,
                        label = choiceString(Res.string.chat_choice_edit),
                        role = ChoiceRole.Default,
                        action = ChoiceAction.Edit,
                    ),
                )
            }
        }

        val escape = if (isFromAttachment) {
            ChoiceOption(
                id = CHOICE_ESCAPE,
                label = choiceString(Res.string.chat_choice_cancel),
                role = ChoiceRole.Escape,
                action = ChoiceAction.Dismiss,
            )
        } else {
            ChoiceOption(
                id = CHOICE_ESCAPE,
                label = choiceString(Res.string.chat_choice_other),
                role = ChoiceRole.Escape,
                action = ChoiceAction.FreeForm(originalText),
            )
        }

        // The question is argument-less; the OBJECT of the action rides in typed rows under it
        // (D2). A one-slot prompt could only ever name one of item/list — which is how
        // "Add to Shopping?" shipped never saying what.
        //
        // Every suspend value is resolved BEFORE the write: since CMP 1.12 a resource read really
        // suspends (off the Main thread), so a `_screenState.value.copy(x = suspendCall())` would
        // snapshot the state, wait, and then overwrite whatever the init collectors wrote in the
        // meantime (a fresh creditBalance, isPremium, …) with that stale snapshot.
        val prompt = choiceString(toolCall.questionRes())
        val objectRows = buildObjectRows(toolCall)
        _choiceSourceLayer = sourceLayer
        _screenState.update {
            it.copy(
                pendingChoice = PendingChoice(
                    choice = ChatChoice(
                        prompt = prompt,
                        options = options,
                        escape = escape,
                        objectRows = objectRows,
                        kind = toolCall.choiceKind(),
                    ),
                ),
                isProcessing = false,
            )
        }
        trackPreviewShown(toolCall)
        trackResponseReceived(sourceLayer, outcome = "preview")
    }

    // ─── D2 object rows — the typed WHAT of a pending action ──────────────────

    /**
     * Builds the typed object rows for a single write-intent [toolCall] (the D2 replacement for
     * D1's one flat preview line).
     *
     * Each entity gets its own row, so a question with three of them (item + list + time) no
     * longer has to pick one to say out loud. An entity the tool call does not carry produces NO
     * row — absence, not an empty string.
     *
     * The contentDescription is resolved here because `getString` suspends and the renderer is a
     * @Composable: resolving it there would either block a frame or ship an English literal.
     */
    private suspend fun buildObjectRows(toolCall: ToolCall): List<ChoiceObjectRow> = when (toolCall) {
        is ToolCall.AddItem -> buildList {
            add(itemRow(toolCall.itemText))
            addDestination(toolCall.checklistHint)
        }

        is ToolCall.AddItems -> buildList {
            toolCall.itemTexts.forEach { add(itemRow(it)) }
            addDestination(toolCall.checklistHint)
        }

        // The object of a delete is tinted error and carries the trash icon; the destination stays
        // neutral — the list is not what is being destroyed.
        is ToolCall.DeleteItem -> buildList {
            add(itemRow(toolCall.itemText, emphasis = RowEmphasis.Danger))
            addDestination(toolCall.checklistHint)
        }

        is ToolCall.CompleteItem -> buildList {
            add(itemRow(toolCall.itemText))
            addDestination(toolCall.checklistHint)
        }

        // Time is Accent, never Detail: a silent 3 a.m. alarm is the surprise this block exists
        // to prevent, so the moment never sits at supporting emphasis.
        is ToolCall.SetItemReminder -> buildList {
            add(itemRow(toolCall.itemText))
            addDestination(toolCall.checklistHint)
            val at = dateFormatter.formatDateTime(toolCall.at)
            add(
                ChoiceObjectRow(
                    value = at,
                    kind = RowKind.Time,
                    emphasis = RowEmphasis.Accent,
                    contentDescription = choiceString(Res.string.chat_object_time_a11y, at),
                ),
            )
        }

        is ToolCall.CreateChecklist -> buildList {
            add(
                ChoiceObjectRow(
                    value = toolCall.name,
                    kind = RowKind.Name,
                    emphasis = RowEmphasis.Primary,
                    contentDescription = choiceString(Res.string.chat_object_name_a11y, toolCall.name),
                ),
            )
            // The proposed items preview. The renderer caps these per surface and adds the
            // "…and N more" tail — it is the only side that knows dock vs full screen.
            toolCall.initialItems.forEach { item ->
                add(
                    ChoiceObjectRow(
                        value = item,
                        kind = RowKind.Preview,
                        emphasis = RowEmphasis.Detail,
                        contentDescription = choiceString(Res.string.chat_object_item_a11y, item),
                    ),
                )
            }
        }

        // Data gap: MoveAllReminders carries only from/to timestamps — no count. Without one the
        // "5 reminders" row cannot be built, so it is omitted rather than guessed (and the chip
        // degrades to a bare "Move" in outcomeLabel()). Adding the count is a data-layer change.
        is ToolCall.MoveAllReminders -> listOf(
            ChoiceObjectRow(
                value = "${dateFormatter.formatDay(toolCall.fromDayStartMs)} $RANGE_DASH " +
                    dateFormatter.formatDay(toolCall.toDayStartMs),
                kind = RowKind.DateRange,
                emphasis = RowEmphasis.Primary,
                contentDescription = choiceString(
                    Res.string.chat_object_time_a11y,
                    "${dateFormatter.formatDay(toolCall.fromDayStartMs)} $RANGE_DASH " +
                        dateFormatter.formatDay(toolCall.toDayStartMs),
                ),
            ),
        )

        is ToolCall.AttachToItem -> buildList {
            add(fileRow(toolCall.attachments))
            add(itemRow(toolCall.itemText, emphasis = RowEmphasis.Detail))
            addDestination(toolCall.checklistHint)
        }

        is ToolCall.CreateChecklistFromAttachment -> listOf(fileRow(toolCall.attachments))

        // ClearCompleted reaches the which-list picker, but its object is "completed items" (a set,
        // not a named row) and the candidate chips already ARE the destinations — the "Which list?"
        // prompt carries the question, so no object rows.
        is ToolCall.ClearCompleted -> emptyList()

        // The item moved, then where it lands. The destination is Accent, not Detail: it is the
        // decision the user is approving — "this task belongs in THAT project".
        is ToolCall.MoveItem -> buildList {
            add(itemRow(toolCall.itemText))
            add(
                ChoiceObjectRow(
                    value = toolCall.toChecklistHint,
                    kind = RowKind.Destination,
                    emphasis = RowEmphasis.Accent,
                    contentDescription = choiceString(
                        Res.string.chat_preview_checklist_label,
                        toolCall.toChecklistHint,
                    ),
                ),
            )
        }

        // Read-only / agent-only variants never reach a write-intent choice block.
        is ToolCall.FindItemsQuery,
        is ToolCall.ReadChecklist,
        is ToolCall.RenameChecklist -> emptyList()
    }

    private suspend fun itemRow(text: String, emphasis: RowEmphasis = RowEmphasis.Primary) =
        ChoiceObjectRow(
            value = text,
            kind = RowKind.Item,
            emphasis = emphasis,
            contentDescription = choiceString(Res.string.chat_object_item_a11y, text),
        )

    /** Adds the destination row, or nothing when the command named no list (absence, not ""). */
    private suspend fun MutableList<ChoiceObjectRow>.addDestination(hint: String?) {
        if (hint.isNullOrBlank()) return
        add(
            ChoiceObjectRow(
                value = hint,
                kind = RowKind.Destination,
                emphasis = RowEmphasis.Detail,
                // "In checklist: Shopping" — the revived chat_preview_checklist_label reads
                // exactly right as the spoken form of this row.
                contentDescription = choiceString(Res.string.chat_preview_checklist_label, hint),
            ),
        )
    }

    /**
     * The file row: one file → "report.pdf", several → a localized "N files".
     *
     * Deliberately NAME-ONLY, no size. The design calls for "report.pdf • 2.4 MB", but:
     *  1. every ChatRoute picker call site builds its ChatAttachment with `sizeBytes = 0L`, so a
     *     size would render as "• 0 B" on every attach — a confident lie, and
     *  2. the byte formatter lives in feature/home (`AttachmentFullscreenViewer`); reaching it
     *     from here would be a feature→feature dependency, and its unit strings ("KB"/"MB") are
     *     user-facing, so a local copy cannot just hardcode them.
     * Add the size once the pickers carry a real one AND the formatter is extracted to core.
     */
    private suspend fun fileRow(attachments: List<ChatAttachment>): ChoiceObjectRow {
        val first = attachments.firstOrNull()
        val name = if (attachments.size == 1 && first != null) {
            first.fileName
        } else {
            choiceString(Res.string.chat_preview_files_count, attachments.size.toString())
        }
        return ChoiceObjectRow(
            value = name,
            kind = RowKind.File,
            emphasis = RowEmphasis.Primary,
            contentDescription = choiceString(Res.string.chat_object_file_a11y, name),
        )
    }

    /**
     * Shows a "Which list?" choice: one Default Execute chip per candidate list (each re-runs
     * [sourceToolCall] with that list's name as the hint), plus a Dismiss escape.
     *
     * Used both up-front (a generic "add to a checklist" with 2+ lists, no resolvable target)
     * and post-dispatch (an [DispatchOutcome.AmbiguousMatch] where a hint matched several lists).
     * Candidates whose tool call carries no per-list target are skipped (see [ToolCall.withTarget]).
     *
     * Each chip carries its candidate's ID, so two lists sharing a name stay two answers: the meta
     * tells them apart on screen and the id tells them apart on tap. While chips were name-only the
     * second half was missing — the block could show "Shopping • 12" beside "Shopping • 3" and then
     * dispatch the identical call for either, which is the "which list… Shopping, Shopping or
     * Shopping?" trap this picker exists to avoid.
     */
    private suspend fun showWhichListChoice(
        sourceToolCall: ToolCall,
        names: List<String>,
        sourceLayer: RoutingLayer?,
    ) {
        val candidates = rankCandidates(names)
        val shown = candidates.take(MAX_CHOICE_OPTIONS)
        val metas = buildCandidateMetas(shown)
        val options = shown.mapIndexedNotNull { index, candidate ->
            val tc = sourceToolCall.withTarget(candidate.id, candidate.name)
                ?: return@mapIndexedNotNull null
            ChoiceOption(
                id = "$CHOICE_CANDIDATE_PREFIX$index",
                label = candidate.name,
                meta = metas[index],
                role = ChoiceRole.Default,
                action = ChoiceAction.Execute(tc),
                // Null for a candidate the repository could not resolve — the row falls back to
                // the list icon rather than borrowing a neighbour's colour.
                seedId = candidate.id,
                colorIndex = candidate.colorIndex,
                emoji = candidate.emoji,
            )
        }
        val escape = ChoiceOption(
            id = CHOICE_ESCAPE,
            label = choiceString(Res.string.chat_choice_cancel),
            role = ChoiceRole.Escape,
            action = ChoiceAction.Dismiss,
        )
        // Truncation must be visible: silently dropping candidate 7 leaves the user hunting for a
        // list the chat decided not to mention.
        val prompt = if (candidates.size > MAX_CHOICE_OPTIONS) {
            choiceString(
                Res.string.chat_choice_which_list_truncated,
                MAX_CHOICE_OPTIONS.toString(),
                candidates.size.toString(),
            )
        } else {
            choiceString(Res.string.chat_choice_which_list)
        }
        // Memory of choice is offered ONLY here, and only for an add: "always add to this list" is
        // a routing default a user can sensibly hold. "Always delete from this list" is not.
        val isAdd = sourceToolCall is ToolCall.AddItem || sourceToolCall is ToolCall.AddItems
        // "Which list?" must still say WHAT is going into it — without these rows the user picks a
        // destination for an unnamed thing. Resolved before the write (suspend; see showWriteChoice).
        val objectRows = buildObjectRows(sourceToolCall)
        _choiceSourceLayer = sourceLayer
        _screenState.update {
            it.copy(
                pendingChoice = PendingChoice(
                    choice = ChatChoice(
                        prompt = prompt,
                        options = options,
                        escape = escape,
                        objectRows = objectRows,
                        kind = ChoiceKind.PickList,
                    ),
                    showMemoryToggle = isAdd,
                    // Never pre-checked — see PendingChoice.rememberChoice.
                    rememberChoice = false,
                ),
                isProcessing = false,
            )
        }
        // PREVIEW_SHOWN keeps the shown->confirmed funnel intact for the which-list picker: a chip
        // tap fires PREVIEW_CONFIRMED via executeChoice, so without this the confirms are orphaned.
        trackPreviewShown(sourceToolCall)
        if (sourceLayer != null) trackResponseReceived(sourceLayer, outcome = "preview")
    }

    /**
     * The remembered default list as (id, name), or null when the chat should keep asking.
     *
     * Resolves the persisted id against the live checklists on every call rather than caching:
     * the list can be renamed or deleted between turns, and a stale name would route items into
     * nothing. A dangling id resolves to null → the picker comes back, which is the safe failure.
     *
     * Returns the id as well as the name so the routed call keeps the identity the preference
     * actually stores. Resolving id → name → id again would silently re-open the ambiguity the
     * user closed: "always add to THIS Shopping" would land in whichever Shopping matched first.
     */
    private suspend fun rememberedDefault(): ListTarget? {
        val id = runCatching { aiChatPreferencesRepository.defaultChecklistIdFlow.first() }
            .getOrNull() ?: return null
        val checklist = runCatching { checklistRepository.projects.first() }
            .getOrNull()
            ?.firstOrNull { it.id == id }
            ?: return null
        return ListTarget(id = checklist.id, name = checklist.name)
    }

    /** A list the client can name AND point at — see [ToolCall.withTarget]. */
    private data class ListTarget(val id: Long, val name: String)

    /**
     * WHERE the context list came from. It decides which calls may be retargeted to it — the
     * licence is not the same for a list the user has OPEN and for a list a tab merely implies.
     */
    private enum class ContextOrigin {
        /**
         * A checklist the user actually has open behind the dock. Shipped behaviour (P5) and
         * reachable in BOTH A/B arms — the control arm's dock is opened from ChecklistDetailScreen.
         */
        OpenChecklist,

        /** The v2 Inbox tab: the screen IS the list, so it may stand in for any missing target. */
        InboxTab,

        /**
         * The v2 Calendar tab. Its own CAPTURE target is the inbox (`TodayViewModel` writes new
         * captures there), but everything the screen RENDERS lives in other lists — see
         * [licenses].
         */
        AgendaTab,
    }

    /** The context list plus the [ContextOrigin] that produced it. */
    private data class ScreenContext(val target: ListTarget, val origin: ContextOrigin)

    /**
     * Whether this origin licenses retargeting [toolCall] at the context list.
     *
     * The Calendar tab is the narrow case: "mark buy milk done" / "delete X" / "remind me about X"
     * on that screen almost always mean an item of some OTHER list that happens to be due today,
     * so aiming them at the inbox answers about a list the screen does not even show. Only a
     * capture — the one thing the Calendar screen itself files into the inbox — is retargeted
     * there; everything else, including a destructive `clear_completed_items`, falls through to
     * normal resolution and therefore back to the which-list picker.
     *
     * The Inbox tab is the opposite case and gets the full licence including the destructive
     * calls: there the screen IS the list, so "clear what's done" is not a guess — and `projects`
     * excludes the Inbox, so without the id nothing the user asks for on that screen can land.
     */
    private fun ContextOrigin.licenses(toolCall: ToolCall): Boolean = when (this) {
        ContextOrigin.OpenChecklist, ContextOrigin.InboxTab -> true
        ContextOrigin.AgendaTab -> toolCall is ToolCall.AddItem || toolCall is ToolCall.AddItems
    }

    // ─── Which-list candidates — ranking + disambiguating meta (D2) ───────────

    /**
     * A candidate list for the which-list picker, with the facts needed to tell it apart.
     *
     * [id] is what makes the picker's answer actionable — a chip labelled "Shopping" is only a
     * question if tapping it dispatches "the list called Shopping". Null only when the name came
     * from somewhere the repository no longer knows about; such a candidate degrades to the name
     * path rather than disappearing.
     */
    private data class ListCandidate(
        val id: Long?,
        val name: String,
        val itemCount: Int,
        val updatedAt: Long,
        val colorIndex: Int?,
        val emoji: String?,
    )

    /**
     * Resolves candidate [names] against the repository and orders them most-recently-updated first.
     *
     * Ordering is load-bearing, not cosmetic: the picker shows at most [MAX_CHOICE_OPTIONS], so with
     * 9 lists the order decides WHICH 6 the user is even allowed to pick. In repository order
     * "Showing 6 of 9" routinely hides the list they were just working in — the one they almost
     * certainly mean. Names the repository doesn't know keep their original relative order, last.
     *
     * Duplicate names are matched up POSITIONALLY (one repository row consumed per occurrence)
     * rather than by lookup. A `associateBy { it.name }` here would collapse both "Shopping" rows
     * onto whichever won the map — handing two chips one id, one count and one date, i.e. exactly
     * the indistinguishable pair this whole path exists to separate. Callers pass one name per
     * candidate list (both `AmbiguousMatch.candidates` and the hintless-add path do), so the
     * occurrences line up 1:1.
     */
    private suspend fun rankCandidates(names: List<String>): List<ListCandidate> {
        val known = runCatching { checklistRepository.projects.first() }
            .onFailure { logger.warning(TAG, "rankCandidates: checklists unavailable — ${it.message}") }
            .getOrDefault(emptyList())
        val unclaimed = known.groupBy { it.name }.mapValues { (_, rows) -> ArrayDeque(rows) }
        return names
            .map { name ->
                val checklist = unclaimed[name]?.removeFirstOrNull()
                ListCandidate(
                    id = checklist?.id,
                    name = name,
                    // Folders are containers, not things you tick off — counting them would make
                    // "Shopping • 12" disagree with what the list shows.
                    itemCount = checklist?.items?.count { it.type == ChecklistNodeType.ITEM } ?: 0,
                    updatedAt = checklist?.updatedAt ?: 0L,
                    colorIndex = checklist?.colorIndex,
                    emoji = checklist?.emoji,
                )
            }
            .sortedByDescending { it.updatedAt }
    }

    /**
     * The chip meta per candidate, index-aligned with [candidates] — the bit that answers
     * "which «Shopping»?".
     *
     * Normally the item count. When two candidates share BOTH name and count the count settles
     * nothing, so the last-updated day is appended to EVERY candidate in the block — mixing
     * formats inside one block ("Shopping • 12" next to "Shopping • 12 • 3 July") would read as
     * two different kinds of fact rather than one comparison.
     *
     * Returned as a LIST, not a Map keyed by name: a map cannot describe two lists that share a
     * name, which is the one case the meta is here to resolve.
     */
    private suspend fun buildCandidateMetas(candidates: List<ListCandidate>): List<String> {
        val collides = candidates
            .groupBy { it.name to it.itemCount }
            .any { (_, group) -> group.size > 1 }
        return candidates.map { candidate ->
            // Bare value by design ("• 12", not "• 12 items"): chips are tight, RU inflates copy
            // 15-30%, and the spoken form lives in the chip's contentDescription instead.
            val base = candidate.itemCount.toString()
            if (collides && candidate.updatedAt > 0L) {
                "$base $META_SEPARATOR ${dateFormatter.formatDay(candidate.updatedAt)}"
            } else {
                base
            }
        }
    }

    // ─── Reversible path — apply now, offer Undo after (D1 "C-branch") ────────

    /**
     * Applies a reversible [toolCall] (AddItem / CompleteItem) without asking, then shows the
     * post-action chips ([ChoiceAction.Undo] / [ChoiceAction.MoveToList]).
     *
     * The result itself goes out as a normal [ChatScreenSideEffect.ShowAssistantMessage] (the
     * `chat_dispatch_added_to` copy already names both the item and the list), so it is persisted
     * to Room like any other reply — the chips are a transient offer on top, not the record.
     */
    private suspend fun dispatchReversible(toolCall: ToolCall, sourceLayer: RoutingLayer, turn: Int) {
        val outcome = toolCallDispatcher.dispatch(toolCall)
        if (isStopped(turn)) {
            reportAppliedAfterStop(listOf(outcome), sourceLayer)
            return
        }

        // The hint matched several lists → we cannot auto-apply into a guess. Fall back to the
        // ask-first path. Handled here rather than via handleOutcomeInline so the picker is
        // tracked as this turn's response (handleOutcomeInline passes sourceLayer = null, which
        // would leave the turn with no response_received at all).
        if (outcome is DispatchOutcome.AmbiguousMatch) {
            showWhichListChoice(toolCall, outcome.candidates, sourceLayer = sourceLayer)
            return
        }

        handleOutcomeInline(outcome, sourceToolCall = toolCall, routedLayer = sourceLayer)

        val undo = (outcome as? DispatchOutcome.Success)?.undo
        if (undo == null) {
            // NotFound / RequiresPremium / a Success the dispatcher deemed not undoable
            // (e.g. "already done") — the user already has a visible reply; nothing to offer.
            _screenState.value = _screenState.value.copy(isProcessing = false)
        } else {
            analytics.event(
                name = AnalyticsEvents.Chat.ACTION_AUTO_APPLIED,
                params = mapOf(
                    AnalyticsParams.ACTION_TYPE to (toolCall::class.simpleName ?: "unknown"),
                    AnalyticsParams.ROUTED_LAYER to sourceLayer.name,
                ),
            )
            // Carry the layer onto the post-action chips so an Undo / Move reply (and any
            // apply-error on them) reports the tier that added the item, not "unknown".
            _choiceSourceLayer = sourceLayer
            showReversibleChips(undo)
        }
        trackResponseReceived(sourceLayer, outcome = "action")
    }

    /**
     * Post-action chips for a just-applied reversible mutation. The prompt is intentionally BLANK:
     * [AiChoiceResponse] then renders chips only, because the outcome was already said in its own
     * assistant bubble — a second "Added «Milk» to Shopping" inside a choice bubble would double it.
     *
     * @param includeUndo false after a move: the original row no longer exists, so "Undo" would be
     *  a lie ("undo" what — the move? the add?). Moving again (including back) covers the need.
     */
    private suspend fun showReversibleChips(handle: UndoHandle, includeUndo: Boolean = true, includeMove: Boolean = true) {
        val options = buildList {
            if (includeUndo) {
                add(
                    ChoiceOption(
                        id = CHOICE_UNDO,
                        label = choiceString(Res.string.chat_choice_undo),
                        role = ChoiceRole.Escape,
                        action = ChoiceAction.Undo(handle),
                    ),
                )
            }
            if (includeMove && handle is UndoHandle.AddedItem) {
                add(
                    ChoiceOption(
                        id = CHOICE_MOVE_TO_LIST,
                        label = choiceString(Res.string.chat_choice_move_to_list),
                        role = ChoiceRole.Default,
                        action = ChoiceAction.MoveToList(handle),
                    ),
                )
            }
        }
        if (options.isEmpty()) {
            _screenState.value = _screenState.value.copy(isProcessing = false)
            return
        }
        _screenState.value = _screenState.value.copy(
            pendingChoice = PendingChoice(choice = ChatChoice(prompt = "", options = options)),
            isProcessing = false,
        )
    }

    /** Rolls the mutation back by id and reports the result (or `chat_undo_item_gone`). */
    private fun executeUndo(option: ChoiceOption, handle: UndoHandle) {
        // Captured before clearChoice() nulls it — the reply reports the tier that added the item.
        val srcLayer = _choiceSourceLayer
        viewModelScope.launch {
            markChipExecuting(option.id, choiceString(Res.string.chat_choice_executing_undo))
            runCatching {
                val outcome = toolCallDispatcher.undo(handle)
                // Fires on the OUTCOME, not on the tap: auto_applied → undone is the regret rate,
                // and auto_applied only counts successes. Counting a failed undo (the row was
                // already gone) as regret would inflate it against a denominator that never saw it.
                if (outcome is DispatchOutcome.Success) {
                    analytics.event(
                        name = AnalyticsEvents.Chat.ACTION_UNDONE,
                        params = mapOf(AnalyticsParams.ACTION_TYPE to (handle::class.simpleName ?: "unknown")),
                    )
                }
                clearChoice()
                handleOutcomeInline(outcome, routedLayer = srcLayer)
            }.onFailure { e ->
                logger.error(TAG, "executeUndo failed", e)
                clearChoice()
                _sideEffect.emit(ChatScreenSideEffect.ShowAssistantMessage("chat_apply_error", routedLayer = srcLayer))
            }
        }
    }

    /** Replaces the post-action chips with one chip per candidate destination list. */
    private fun showMoveTargets(handle: UndoHandle.AddedItem) {
        viewModelScope.launch {
            runCatching {
                val candidates = checklistRepository.projects.first()
                    .filter { !it.name.equals(handle.checklistName, ignoreCase = true) }
                if (candidates.isEmpty()) {
                    // Nowhere to move it — say so and keep the chips (silent skip FORBIDDEN).
                    _sideEffect.emit(ChatScreenSideEffect.ShowSnackbar("chat_move_no_other_lists"))
                    return@runCatching
                }
                // Premium has unlimited lists, so the chip cap can hide real destinations. Say the
                // count out loud instead of silently dropping them — an invisible 7th list reads as
                // "the app lost my list", and the user has no way to know the picker is partial.
                val names = candidates.take(MAX_CHOICE_OPTIONS)
                val options = names.mapIndexed { index, list ->
                    ChoiceOption(
                        id = "$CHOICE_MOVE_PREFIX$index",
                        label = list.name,
                        role = ChoiceRole.Default,
                        action = ChoiceAction.MoveTo(handle, list.name),
                        seedId = list.id,
                        colorIndex = list.colorIndex,
                        emoji = list.emoji,
                    )
                }
                val prompt = if (candidates.size > names.size) {
                    choiceString(
                        Res.string.chat_choice_which_list_truncated,
                        names.size.toString(),
                        candidates.size.toString(),
                    )
                } else {
                    choiceString(Res.string.chat_choice_which_list)
                }
                // Resolved before the write (suspend; see showWriteChoice).
                val cancelLabel = choiceString(Res.string.chat_choice_cancel)
                _screenState.update {
                    it.copy(
                        pendingChoice = PendingChoice(
                            choice = ChatChoice(
                                prompt = prompt,
                                options = options,
                                escape = ChoiceOption(
                                    id = CHOICE_ESCAPE,
                                    label = cancelLabel,
                                    role = ChoiceRole.Escape,
                                    action = ChoiceAction.Dismiss,
                                ),
                                kind = ChoiceKind.Move,
                            ),
                        ),
                    )
                }
            }.onFailure { e ->
                logger.error(TAG, "showMoveTargets failed", e)
                _sideEffect.emit(ChatScreenSideEffect.ShowSnackbar("chat_generic_error"))
            }
        }
    }

    /** Moves the just-added item to the tapped list (add-then-remove inside the dispatcher). */
    private fun executeMove(option: ChoiceOption, handle: UndoHandle.AddedItem, targetName: String) {
        // Captured before clearChoice() nulls it — the reply reports the tier that added the item.
        val srcLayer = _choiceSourceLayer
        viewModelScope.launch {
            markChipExecuting(option.id, choiceString(Res.string.chat_choice_executing_move))
            runCatching {
                val outcome = toolCallDispatcher.moveAddedItem(handle, targetName)
                // On the OUTCOME, not the tap — an ambiguous/unknown target moves nothing, and
                // counting it as a move would report relocations that never happened.
                if (outcome is DispatchOutcome.Success) {
                    analytics.event(
                        name = AnalyticsEvents.Chat.ACTION_MOVED,
                        params = mapOf(AnalyticsParams.ACTION_TYPE to "move_list"),
                    )
                }
                clearChoice()
                handleOutcomeInline(outcome, routedLayer = srcLayer)
                // A fresh handle → the item can be moved onwards (or back) from its new home.
                val newHandle = (outcome as? DispatchOutcome.Success)?.undo as? UndoHandle.AddedItem
                if (newHandle != null) {
                    // Keep the layer on the follow-up chips (clearChoice above nulled it).
                    _choiceSourceLayer = srcLayer
                    showReversibleChips(newHandle, includeUndo = false)
                }
            }.onFailure { e ->
                logger.error(TAG, "executeMove failed", e)
                clearChoice()
                _sideEffect.emit(ChatScreenSideEffect.ShowAssistantMessage("chat_apply_error", routedLayer = srcLayer))
            }
        }
    }

    /** Marks one chip as loading; the whole block goes non-interactive (blocks the double tap). */
    private fun markChipExecuting(optionId: String, loadingLabel: String) {
        _screenState.value.pendingChoice?.let { current ->
            _screenState.value = _screenState.value.copy(
                pendingChoice = current.copy(executingId = optionId, executingLabel = loadingLabel),
            )
        }
    }

    // ─── Choice block — handlers ──────────────────────────────────────────────

    /** Resolves the tapped chip id to its [ChoiceAction] and runs it. */
    private fun handleChoiceSelected(optionId: String) {
        val pending = _screenState.value.pendingChoice ?: return
        // Block double-taps while a chip is already executing.
        if (pending.executingId != null) return
        val option = pending.choice.options.firstOrNull { it.id == optionId }
            ?: pending.choice.escape?.takeIf { it.id == optionId }
            ?: return

        when (val action = option.action) {
            is ChoiceAction.Execute -> executeChoice(option, action.toolCall)
            ChoiceAction.ExecuteAll -> {
                analytics.event(
                    name = AnalyticsEvents.Chat.PREVIEW_CONFIRMED,
                    params = mapOf(AnalyticsParams.ACTION_TYPE to "agent_plan"),
                )
                // Resume the suspended agent loop (runAgentTurn clears pendingChoice itself).
                _pendingAgentDecision?.complete(AgentPlanDecision.Approved)
            }
            is ChoiceAction.FreeForm -> {
                analytics.event(
                    name = AnalyticsEvents.Chat.PREVIEW_REJECTED,
                    params = mapOf(
                        AnalyticsParams.ACTION_TYPE to "freeform",
                        AnalyticsParams.ROUTED_LAYER to (_choiceSourceLayer?.name ?: "unknown"),
                    ),
                )
                escalateChoice(action.text)
            }
            is ChoiceAction.SendMessage -> {
                analytics.event(
                    name = AnalyticsEvents.Chat.PREVIEW_CONFIRMED,
                    params = mapOf(AnalyticsParams.ACTION_TYPE to "option"),
                )
                sendOptionAsTurn(option, action.text)
            }
            ChoiceAction.Edit -> {
                // Open the inline edit field seeded with the current editable text.
                val seed = (pending.choice.options
                    .firstOrNull { it.action is ChoiceAction.Execute }
                    ?.action as? ChoiceAction.Execute)
                    ?.let { extractItemText(it.toolCall) }
                    ?: ""
                _screenState.value = _screenState.value.copy(
                    pendingChoice = pending.copy(editText = seed),
                )
            }
            is ChoiceAction.Undo -> executeUndo(option, action.handle)
            is ChoiceAction.MoveToList -> showMoveTargets(action.handle)
            is ChoiceAction.MoveTo -> executeMove(option, action.handle, action.targetName)
            ChoiceAction.Dismiss -> handleChoiceDismissed()
        }
    }

    /** Dispatches a single Execute choice (the old Apply path), with a per-chip loading state. */
    private fun executeChoice(option: ChoiceOption, toolCall: ToolCall) {
        analytics.event(
            name = AnalyticsEvents.Chat.PREVIEW_CONFIRMED,
            params = mapOf(AnalyticsParams.ACTION_TYPE to (toolCall::class.simpleName ?: "unknown")),
        )
        // Captured BEFORE the dispatch clears the choice — the checkbox state dies with the block,
        // and clearChoice() below nulls _choiceSourceLayer, so grab the tier for the reply now.
        val pending = _screenState.value.pendingChoice
        val remember = pending?.showMemoryToggle == true && pending.rememberChoice
        val srcLayer = _choiceSourceLayer
        viewModelScope.launch {
            // Mark the chip loading (whole block goes non-interactive in the UI).
            val loadingLabel = choiceString(toolCall.executingLabel())
            _screenState.value.pendingChoice?.let { current ->
                _screenState.value = _screenState.value.copy(
                    pendingChoice = current.copy(executingId = option.id, executingLabel = loadingLabel),
                )
            }
            runCatching {
                val outcome = toolCallDispatcher.dispatch(toolCall)
                // Clear first; handleOutcomeInline may set a NEW choice (AmbiguousMatch → "Which list?").
                clearChoice()
                handleOutcomeInline(outcome, sourceToolCall = toolCall, routedLayer = srcLayer)
                // Only remember a destination the action actually reached: persisting after a
                // NotFound would pin the chat to a list the item never landed in.
                if (remember && outcome is DispatchOutcome.Success) {
                    rememberDefaultChecklist(extractChecklistId(toolCall), extractHint(toolCall), srcLayer)
                }
            }.onFailure { e ->
                logger.error(TAG, "executeChoice failed", e)
                clearChoice()
                _sideEffect.emit(ChatScreenSideEffect.ShowAssistantMessage("chat_apply_error", routedLayer = srcLayer))
            }
        }
    }

    /**
     * Persists the user's chosen list as the chat default AND says so out loud.
     *
     * The disclosure is not optional. A sticky routing preference the user cannot see changed is a
     * dark pattern: the next "add milk" would silently skip the question and land somewhere they
     * never re-confirmed. The message names both the list and where to undo it.
     */
    private suspend fun rememberDefaultChecklist(
        checklistId: Long?,
        listName: String?,
        routedLayer: RoutingLayer?,
    ) {
        if (listName.isNullOrBlank()) {
            logger.warning(TAG, "rememberDefaultChecklist: no list name on the executed tool call")
            return
        }
        // The executed call's id when it has one — it IS the list the user picked. Re-deriving the
        // id from the name would quietly disagree with the add that just happened: with two lists
        // called "Покупки" the item lands in the tapped one while `firstOrNull { name == }` pins
        // the preference to the other, so every later add silently changes destination. Falling
        // back to the name only where there is no id (a server-built call) keeps the old path.
        val id = checklistId ?: runCatching { checklistRepository.projects.first() }
            .getOrNull()
            ?.firstOrNull { it.name.equals(listName, ignoreCase = true) }
            ?.id
        if (id == null) {
            logger.warning(TAG, "rememberDefaultChecklist: no checklist id for '$listName'")
            return
        }
        runCatching { aiChatPreferencesRepository.setDefaultChecklistId(id) }
            .onSuccess {
                _sideEffect.emit(
                    ChatScreenSideEffect.ShowAssistantMessage(
                        messageKey = "chat_result_remembered_list",
                        args = listOf(listName),
                        routedLayer = routedLayer,
                    ),
                )
            }
            .onFailure { e -> logger.error(TAG, "Failed to persist default checklist", e) }
    }

    /**
     * User tapped an AI-generated answer option. Sends the chip's [text] as a fresh agent turn
     * (forceAgent semantics). The label text is NOT re-classified — it goes straight to the agent.
     *
     * History order [...assistant: question][user: label][assistant: answer]: the options question
     * lives only inside the choice block until now, so we persist it as an assistant message HERE
     * (before the user label) so it (a) stays visible in history and (b) is in the next turn's
     * transcript context. Credits were already charged server-side — costCredits=3 is display-only.
     */
    private fun sendOptionAsTurn(option: ChoiceOption, text: String) {
        // Capture the question prompt before clearing the choice block.
        val questionPrompt = _screenState.value.pendingChoice?.choice?.prompt?.takeIf { it.isNotBlank() }
        // Visible feedback: mark the tapped chip loading.
        _screenState.value.pendingChoice?.let { current ->
            _screenState.value = _screenState.value.copy(
                pendingChoice = current.copy(executingId = option.id),
            )
        }
        val userMsg = ChatMessage(
            id = generateId(),
            role = ChatRole.User,
            content = text,
            timestamp = nowMillis(),
            costCredits = 0,
            routedLayer = RoutingLayer.FullChat,
        )
        clearChoice()
        val turn = beginTurn()
        _screenState.value = _screenState.value.copy(isProcessing = true)
        _turnStartMs = nowMillis()

        viewModelScope.launch {
            runCatching {
                // Persist the question first (assistant), then the tapped label (user) — preserves
                // [assistant: question][user: label] order in both in-memory state and Room.
                if (questionPrompt != null) {
                    addAndPersistAssistantMessage(
                        content = questionPrompt,
                        routedLayer = RoutingLayer.FullChat,
                        costCredits = 3,
                    )
                }
                updateMessages { it + userMsg }
                withContext(NonCancellable) { chatHistoryRepository.append(userMsg) }
                val locale = localeProvider.current()
                runAgentTurn(text, locale, turn)
            }.onFailure { e ->
                logger.error(TAG, "sendOptionAsTurn failed", e)
                if (isStopped(turn)) return@launch
                _sideEffect.emit(ChatScreenSideEffect.ShowAssistantMessage("chat_generic_error", routedLayer = RoutingLayer.FullChat))
                trackResponseReceived(RoutingLayer.FullChat, outcome = "error")
                _screenState.value = _screenState.value.copy(isProcessing = false)
            }
        }
    }

    /** User confirmed the inline edit — apply the edited text to the Execute tool call and dispatch. */
    private fun handleChoiceEditConfirmed() {
        val pending = _screenState.value.pendingChoice ?: return
        val executeOption = pending.choice.options.firstOrNull { it.action is ChoiceAction.Execute }
        val baseToolCall = (executeOption?.action as? ChoiceAction.Execute)?.toolCall ?: return
        val edited = pending.editText?.trim().orEmpty()

        // Silent-skip guard (CLAUDE.md): a blank edit must not drop quietly.
        if (edited.isEmpty()) {
            viewModelScope.launch {
                _sideEffect.emit(ChatScreenSideEffect.ShowSnackbar("chat_choice_edit_empty_hint"))
            }
            return
        }

        val finalToolCall = applyEditedText(baseToolCall, edited)
        // Close the edit field, then dispatch via the standard execute path.
        _screenState.value = _screenState.value.copy(pendingChoice = pending.copy(editText = null))
        executeChoice(executeOption, finalToolCall)
    }

    /**
     * User dismissed the choice (escape chip / back). Clears it with a visible response.
     * For an agent-batch choice this also resolves the suspended agent decision with `false`.
     * For an AI-options choice the question only lived inside the choice block, so we persist it
     * as an assistant message BEFORE clearing — the question stays visible in history and no extra
     * "cancelled" reply is needed.
     */
    private fun handleChoiceDismissed() {
        val pending = _screenState.value.pendingChoice ?: return
        if (pending.executingId != null) return

        // Agent batch = the choice that suspends runAgentTurn on _pendingAgentDecision. Detected by
        // its ExecuteAll chip, NOT by batchItems: since D1 every write choice carries batchItems
        // (the object line), so a batchItems check would misroute an ordinary dismiss into
        // "resolve the agent decision and return" — leaving pendingChoice stuck on screen.
        val isAgentBatch = pending.choice.options.any { it.action is ChoiceAction.ExecuteAll }
        // AI-options choice: chips are SendMessage (a fresh turn), not a write-intent confirm.
        val isOptions = pending.choice.options.any { it.action is ChoiceAction.SendMessage }
        // Post-action chips (Undo / Move to another list): an OFFER on top of an already-applied
        // action, not a question. Dismissing them cancels nothing, so the "Okay, cancelled." reply
        // below would be a lie about the action that already happened — the result message already
        // in the transcript IS the visible response here.
        // MoveTo belongs here too: the move-target picker is reached FROM these chips and is still
        // post-action — the item is already in a list. Without it, cancelling the picker answered
        // "Okay, cancelled." about an add that stayed, and logged a PREVIEW_REJECTED for a choice
        // that was never a question.
        val isPostAction = pending.choice.options.any {
            it.action is ChoiceAction.Undo ||
                it.action is ChoiceAction.MoveToList ||
                it.action is ChoiceAction.MoveTo
        }
        if (isPostAction) {
            clearChoice()
            return
        }
        analytics.event(
            name = AnalyticsEvents.Chat.PREVIEW_REJECTED,
            params = mapOf(
                AnalyticsParams.ACTION_TYPE to when {
                    isAgentBatch -> "agent_plan"
                    isOptions -> "options"
                    else -> "dismiss"
                },
                // Layer the cancelled surface came from, so a which-list cancel is segmentable
                // from a write-preview cancel (both otherwise log action_type="dismiss").
                AnalyticsParams.ROUTED_LAYER to (_choiceSourceLayer?.name ?: "unknown"),
            ),
        )

        if (isAgentBatch) {
            // The agent loop owns clearing pendingChoice after the deferred resolves (it sends
            // declined results then continues). Just resolve the decision with "declined".
            _pendingAgentDecision?.complete(AgentPlanDecision.Declined)
            return
        }

        if (isOptions) {
            // Persist the question (it only lived inside the choice block) so it stays visible,
            // then clear — no extra "cancelled" reply (the question itself is the visible response).
            val questionPrompt = pending.choice.prompt.takeIf { it.isNotBlank() }
            clearChoice()
            if (questionPrompt != null) {
                viewModelScope.launch {
                    addAndPersistAssistantMessage(
                        content = questionPrompt,
                        routedLayer = RoutingLayer.FullChat,
                        costCredits = 3,
                    )
                }
            }
            return
        }

        // Captured before clearChoice() nulls it — the cancelled-reply reports the tier that
        // produced the write preview (Classifier for a normal send), not "unknown".
        val srcLayer = _choiceSourceLayer
        clearChoice()
        // Write-intent dismiss must reply (silent dismiss FORBIDDEN — CLAUDE.md).
        viewModelScope.launch {
            _sideEffect.emit(ChatScreenSideEffect.ShowAssistantMessage("chat_choice_dismissed_message", routedLayer = srcLayer))
        }
    }

    /** Clears the pending choice + its escalation context. */
    private fun clearChoice() {
        _choiceSourceLayer = null
        _screenState.value = _screenState.value.copy(pendingChoice = null)
    }

    // ─── Choice escalation flow ("Something else") ────────────────────────────

    /**
     * User tapped "Something else" — re-classify the original input in the next pipeline layer.
     * Reproduces the old reject-escalation by [_choiceSourceLayer]:
     * - Local → re-classify with skipLayer1=true (Layer 2); write-intent → new choice, else agent.
     * - Classifier → straight to Layer 3 (agent).
     * - FullChat → safety fallback (Layer 3 never produces a choice).
     *
     * The user message already lives in Room from [handleSend] — not re-persisted.
     */
    private fun escalateChoice(originalText: String) {
        val sourceLayer = _choiceSourceLayer ?: RoutingLayer.Local

        if (originalText.isBlank()) {
            viewModelScope.launch {
                _sideEffect.emit(ChatScreenSideEffect.ShowSnackbar("chat_extract_fail"))
            }
            clearChoice()
            return
        }

        clearChoice()
        val turn = beginTurn()
        _screenState.value = _screenState.value.copy(isProcessing = true)

        viewModelScope.launch {
            runCatching {
                val locale = localeProvider.current()
                when (sourceLayer) {
                    RoutingLayer.Local -> {
                        logger.info(TAG, "escalateChoice: Layer1 source → escalating to Layer2 (skipLayer1=true)")
                        val classification = aiChatRepository.classify(
                            input = originalText,
                            locale = locale,
                            skipLayer1 = true,
                        )
                        logger.debug(TAG, "Escalate re-classify → ${classification.intent::class.simpleName} layer=${classification.layer}")
                        if (isStopped(turn)) {
                            if (classification.intent is ChatIntent.InsufficientCredits) latchRefusal()
                            return@runCatching
                        }

                        when (val intent = classification.intent) {
                            // Same 402 as the send path, and the same rule: say the wallet is
                            // empty and offer the paywall. Before 2026-07-16 this arrived as
                            // Unknown and fell into the runAgentTurn branch below — a silent
                            // 3-credit request to a wallet that had just refused 1.
                            ChatIntent.InsufficientCredits -> emitInsufficientCredits(classification.layer)

                            ChatIntent.FreeForm,
                            is ChatIntent.Unknown -> runAgentTurn(originalText, locale, turn)

                            ChatIntent.FindItems -> {
                                val query = extractQuery(originalText)
                                val outcome = toolCallDispatcher.dispatch(ToolCall.FindItemsQuery(query))
                                if (isStopped(turn)) return@runCatching
                                handleOutcomeInline(outcome, routedLayer = classification.layer)
                                _screenState.value = _screenState.value.copy(isProcessing = false)
                            }

                            ChatIntent.CreateItem,
                            ChatIntent.DeleteItem,
                            ChatIntent.CompleteItem,
                            is ChatIntent.CreateChecklist,
                            ChatIntent.SetReminder,
                            ChatIntent.MoveReminders -> {
                                val builtToolCall = classification.preBuiltToolCall
                                    ?: buildToolCall(intent, originalText, locale)
                                if (builtToolCall == null) {
                                    _sideEffect.emit(ChatScreenSideEffect.ShowAssistantMessage("chat_extract_fail", routedLayer = classification.layer))
                                    _screenState.value = _screenState.value.copy(isProcessing = false)
                                    return@runCatching
                                }
                                val toolCall = biasToolCallToContext(builtToolCall)
                                if (isStopped(turn)) return@runCatching
                                showWriteChoice(toolCall, originalText = originalText, sourceLayer = classification.layer)
                            }

                            is ChatIntent.AttachToItem -> {
                                _sideEffect.emit(ChatScreenSideEffect.ShowSnackbar("chat_attach_no_files"))
                                _screenState.value = _screenState.value.copy(isProcessing = false)
                            }
                        }
                    }

                    RoutingLayer.Classifier -> {
                        logger.info(TAG, "escalateChoice: Classifier source → escalating to Layer3 (agent)")
                        runAgentTurn(originalText, locale, turn)
                    }

                    RoutingLayer.FullChat -> {
                        logger.warning(TAG, "escalateChoice: unexpected FullChat sourceLayer — ignoring")
                        _sideEffect.emit(ChatScreenSideEffect.ShowSnackbar("chat_unknown_intent_hint"))
                        _screenState.value = _screenState.value.copy(isProcessing = false)
                    }
                }
            }.onFailure { e ->
                logger.error(TAG, "escalateChoice failed", e)
                if (isStopped(turn)) return@launch
                _sideEffect.emit(ChatScreenSideEffect.ShowAssistantMessage("chat_generic_error", routedLayer = sourceLayer))
                _screenState.value = _screenState.value.copy(isProcessing = false)
            }
        }
    }

    // ─── Attachment-only send (no text, files present) ───────────────────────

    /**
     * Handles the case where the user tapped Send with attachments but no text.
     * Dispatches directly to [ToolCall.CreateChecklistFromAttachment] (mirrors Create via AI UX).
     * A preview card is shown so the user can confirm before execution.
     */
    private fun handleSendAttachmentsOnly(attachments: List<ChatAttachment>) {
        val userMsg = ChatMessage(
            id = generateId(),
            role = ChatRole.User,
            // Content shows file names as a summary since there is no text
            content = attachments.joinToString(", ") { it.fileName },
            timestamp = nowMillis(),
            costCredits = 0,
            routedLayer = RoutingLayer.Local,
            attachments = attachments,
        )
        val turn = beginTurn()
        updateMessages { it + userMsg }
        _screenState.value = _screenState.value.copy(
            pendingAttachments = emptyList(),
            isProcessing = true,
        )

        // Funnel: this is a send (attachments-only path). char_len is 0 (no text); input_method
        // "text" (the attachment was picked, not dictated). Start the latency clock.
        _turnStartMs = nowMillis()
        analytics.event(
            name = AnalyticsEvents.Chat.MESSAGE_SENT,
            params = buildMap {
                put(AnalyticsParams.DEEP_THINKING_ENABLED, _screenState.value.deepThinkingEnabled.toString())
                put(AnalyticsParams.HAS_CONTEXT_CHECKLIST, (_screenState.value.contextChecklistId != null).toString())
                put(AnalyticsParams.INPUT_METHOD, "text")
                put(AnalyticsParams.CHAR_LEN, 0)
            },
        )

        viewModelScope.launch {
            runCatching {
                withContext(NonCancellable) { chatHistoryRepository.append(userMsg) }
                if (isStopped(turn)) return@runCatching
                val toolCall = ToolCall.CreateChecklistFromAttachment(attachments)
                // No original text → escape is Dismiss (handled inside showWriteChoice).
                showWriteChoice(toolCall, originalText = "", sourceLayer = RoutingLayer.Local)
            }.onFailure { e ->
                logger.error(TAG, "handleSendAttachmentsOnly failed", e)
                if (isStopped(turn)) return@launch
                trackResponseReceived(RoutingLayer.Local, outcome = "error")
                _sideEffect.emit(ChatScreenSideEffect.ShowAssistantMessage("chat_generic_error", routedLayer = RoutingLayer.Local))
                _screenState.value = _screenState.value.copy(isProcessing = false)
            }
        }
    }

    // ─── Attachment picked / voice recording ─────────────────────────────────

    private fun handleAttachmentPicked(attachment: ChatAttachment) {
        val current = _screenState.value.pendingAttachments
        val isPremium = userDataRepository.getUserDataFlow().value.isPremium
        val limit = if (isPremium) MAX_ATTACHMENTS_PREMIUM else MAX_ATTACHMENTS_FREE

        if (current.size >= limit) {
            viewModelScope.launch {
                _sideEffect.emit(ChatScreenSideEffect.ShowSnackbar("chat_attach_limit_reached"))
            }
            return
        }
        _screenState.value = _screenState.value.copy(
            pendingAttachments = current + attachment,
        )
    }

    private fun handleVoiceRecordingStopped(
        recordingPath: String?,
        mimeType: String,
        cancelReason: VoiceCancelReason?,
    ) {
        _screenState.value = _screenState.value.copy(isRecording = false)

        if (recordingPath == null) {
            // No audio — silent skip FORBIDDEN: every reason gets its own snackbar.
            val reason = cancelReason ?: VoiceCancelReason.USER_CANCELLED
            // A press swallowed by the permission dialog is not a cancel: the user never got to
            // record. Counting it would inflate the cancel rate of every first-time user.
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
            viewModelScope.launch {
                _sideEffect.emit(ChatScreenSideEffect.ShowSnackbar(messageKey))
            }
            return
        }

        // Successful recording → transcribe to text via Cloud Function.
        // Repository owns file cleanup; we just handle the outcome.
        _screenState.value = _screenState.value.copy(isTranscribing = true)
        viewModelScope.launch {
            val locale = localeProvider.current()
            when (val outcome = aiChatRepository.transcribeAudio(recordingPath, mimeType, locale)) {
                is TranscriptionOutcome.Success -> {
                    analytics.event(
                        name = AnalyticsEvents.Chat.VOICE_TRANSCRIBED,
                        params = mapOf(AnalyticsParams.CHAR_LEN to outcome.transcript.length),
                    )
                    // Append transcript to existing input so the user can dictate multiple times
                    val currentInput = _screenState.value.inputText
                    val merged = if (currentInput.isBlank()) outcome.transcript
                                 else "$currentInput ${outcome.transcript}"
                    _screenState.value = _screenState.value.copy(
                        inputText = merged,
                        isTranscribing = false,
                    )
                    refreshTaskSuggestion(merged)
                }
                TranscriptionOutcome.EmptyTranscript -> {
                    analytics.event(name = AnalyticsEvents.Chat.VOICE_TRANSCRIBE_EMPTY)
                    _screenState.value = _screenState.value.copy(isTranscribing = false)
                    _sideEffect.emit(ChatScreenSideEffect.ShowSnackbar("chat_transcribe_empty"))
                }
                TranscriptionOutcome.FileMissing,
                TranscriptionOutcome.NetworkError,
                TranscriptionOutcome.NotRegistered,
                TranscriptionOutcome.ServiceError -> {
                    val reason = when (outcome) {
                        TranscriptionOutcome.FileMissing -> "file_missing"
                        TranscriptionOutcome.NetworkError -> "network_error"
                        // Distinct from service_error on purpose: the request never left the
                        // device. Both used to report service_error, so all 6 prod failures
                        // collapsed into one bucket and the real cause was unknowable.
                        TranscriptionOutcome.NotRegistered -> "not_registered"
                        TranscriptionOutcome.ServiceError -> "service_error"
                        else -> "unknown"
                    }
                    analytics.event(
                        name = AnalyticsEvents.Chat.VOICE_TRANSCRIBE_FAILED,
                        params = mapOf(AnalyticsParams.OUTCOME to reason),
                    )
                    _screenState.value = _screenState.value.copy(isTranscribing = false)
                    _sideEffect.emit(ChatScreenSideEffect.ShowSnackbar("chat_transcribe_error"))
                }
                TranscriptionOutcome.InsufficientCredits -> {
                    analytics.event(
                        name = AnalyticsEvents.Chat.VOICE_TRANSCRIBE_FAILED,
                        params = mapOf(AnalyticsParams.OUTCOME to OUTCOME_INSUFFICIENT_CREDITS),
                    )
                    _screenState.value = _screenState.value.copy(isTranscribing = false)
                    // Same answer as a refused chat turn: the banner (latch) + the nudge. The input
                    // field is left as it was — transcription never became a turn.
                    latchRefusal()
                }
            }
        }
    }

    // ─── Layer 3 checklist context ─────────────────────────────────────────────

    /**
     * Builds a compact summary of the user's top [CHECKLIST_SUMMARY_LIMIT] checklists for Layer 3.
     *
     * Each entry carries the name + counts AND a bounded tail-of-list slice of item text
     * ([ChecklistContext.recentItems]) so the model can answer "what did I add recently /
     * find the task about X". This is the ONLY place item text leaves the device (Layer 3 only).
     *
     * Token budgeting (keeps the request small — see CLAUDE.md unit-economics):
     *  - Only leaf items are sent; FOLDER nodes are skipped (they carry no user task text).
     *  - Per checklist we take the LAST [RECENT_ITEMS_PER_CHECKLIST] leaves (the freshest — items
     *    are appended, so the tail is the most-recently-added end).
     *  - A global cap of [RECENT_ITEMS_TOTAL_BUDGET] items across ALL checklists bounds the worst
     *    case regardless of how many lists the user has.
     *
     * Recency is POSITIONAL, not wall-clock: the domain [ChecklistItem] has no add-timestamp, so
     * [ChecklistItemContext.position] (list index) is the best available recency proxy. Answering
     * an absolute "when did I add X" would require a schema change (a per-item createdAt column).
     */
    private suspend fun buildChecklistsSummary(): List<ChecklistContext> =
        // Shared with the voice call's turn gateway — one builder, so the two surfaces can never
        // describe the user's lists differently.
        AgentChecklistsSummary.load(checklistRepository, logger, TAG)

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
                _screenState.value = _screenState.value.copy(start = summary)
            }.onFailure { e ->
                if (e is CancellationException) throw e
                logger.error(TAG, "refreshStartSummary failed — ${e.message}", e)
            }
        }
    }

    // ─── Layer 3 screen snapshot (what checklists_summary structurally cannot carry) ──────

    /**
     * The content of the screen the dock was opened over — for the TWO surfaces the model cannot
     * see any other way:
     *  - the system **Inbox**, which [buildChecklistsSummary] excludes by construction (it reads
     *    `ChecklistRepository.projects`), and
     *  - the **day**, which no payload has ever carried.
     *
     * Projects / Overview / ChecklistDetail return null on purpose: their content is already in
     * `checklists_summary` / `context_checklist`, and sending it twice would pay tokens per round
     * to give the prompt two sources for one fact.
     *
     * Built ONCE per turn, exactly like [buildChecklistsSummary] — the agent's own tool results are
     * the authority for anything that changed mid-turn, and the server prompt says so. Rebuilding
     * per round would let two rounds of one turn disagree about the same screen.
     *
     * **PRIVACY CONTRACT.** [ToolCall.ReadChecklist] states the general rule: item text reaches
     * Gemini only when the model explicitly asks for it. This snapshot is the ONE documented
     * exception, and it is bounded on every axis:
     *  - two surfaces only (Inbox, Agenda) — the two the model has no tool to reach, since
     *    `read_checklist` resolves names against `projects` and the day is not a list at all;
     *  - [SCREEN_SNAPSHOT_MAX_ITEMS] rows of [SCREEN_SNAPSHOT_MAX_TEXT] chars each;
     *  - **the FIRST round of a turn only** (see [runAgentTurn]). Rounds 2..N re-send the
     *    transcript, not the screen, so a five-round turn uploads the screen once rather than five
     *    times. The prompt already tells the model its own tool results outrank the snapshot.
     * Anything wider than that belongs behind an explicit `read_checklist`.
     *
     * A failure degrades to null (the turn still works, it just loses screen grounding) and is
     * logged — never a silent swallow.
     */
    private suspend fun buildScreenSnapshot(): ChatScreenSnapshot? = runCatching {
        when (_screenState.value.contextSurface) {
            ChatSurface.Inbox -> {
                // Both misses degrade the turn to "no screen grounding" — never silently. The
                // symptom (the model answers as if there were no inbox while the banner says
                // "Ask about your inbox") is otherwise unattributable in logcat.
                val inbox = checklistRepository.observeInbox().first() ?: run {
                    logger.warning(TAG, "buildScreenSnapshot: no inbox row on the Inbox surface — sending no screen context")
                    return@runCatching null
                }
                val fill = checklistRepository.getDefaultFillOneShot(inbox.id) ?: run {
                    logger.warning(TAG, "buildScreenSnapshot: inbox id=${inbox.id} has no materialised default fill — sending no screen context")
                    return@runCatching null
                }
                ChatScreenSnapshot(
                    kind = ChatSurface.Inbox.wireValue.orEmpty(),
                    label = inbox.name,
                    focusedDate = null,
                    // Tail, not head: items are appended, so the freshest captures are what the
                    // user means by "my inbox" when there are more than the budget allows.
                    items = fill.items
                        .takeLast(SCREEN_SNAPSHOT_MAX_ITEMS)
                        .map { it.toScreenItem() },
                    totalItems = fill.items.size,
                )
            }

            ChatSurface.Agenda -> {
                val tz = TimeZone.currentSystemDefault()
                val today = Clock.System.now().toLocalDateTime(tz).date
                val start = today.atStartOfDayIn(tz).toEpochMilliseconds()
                // Local midnight to local midnight, NOT start + 24h: on a DST-shift day the
                // calendar day is 23 or 25 hours long, and a fixed window either hides tonight's
                // 23:30 reminder or reports tomorrow's 00:30 one as due today.
                val end = today.plus(1, DateTimeUnit.DAY).atStartOfDayIn(tz).toEpochMilliseconds() - 1
                val due = checklistRepository.getRemindersInRange(start, end)
                ChatScreenSnapshot(
                    kind = ChatSurface.Agenda.wireValue.orEmpty(),
                    label = dateFormatter.formatDay(start),
                    focusedDate = today.toString(),
                    items = due.take(SCREEN_SNAPSHOT_MAX_ITEMS).map { it.toScreenItem() },
                    totalItems = due.size,
                )
            }

            // Projects / Overview / ChecklistDetail / Unknown → nothing new to tell the model.
            ChatSurface.Projects,
            ChatSurface.Overview,
            ChatSurface.ChecklistDetail,
            ChatSurface.Unknown -> null
        }
    }.getOrElse { e ->
        logger.error(TAG, "buildScreenSnapshot failed for surface=${_screenState.value.contextSurface}", e)
        null
    }

    private fun ChecklistFillItem.toScreenItem() = ChatScreenItem(
        text = text.take(SCREEN_SNAPSHOT_MAX_TEXT),
        checked = checked,
        listName = null,
        dueIso = null,
        // Both flags exist so the model can SEE why move_item will refuse this row. A date that has
        // passed does not make it refuse, so it is not a reminder here either.
        hasReminder = isReminderActive(nowMillis()),
        hasAttachment = attachments.isNotEmpty(),
    )

    /**
     * One agenda row → one prompt line.
     *
     * A CHECKLIST-level reminder is the whole list falling due, so it carries no `listName`:
     * emitting the same string as both the item and its list rendered as `- Groceries [in
     * "Groceries", …]` and taught the model there is a task named after the list inside it.
     *
     * The day also lists dates that have already passed. `hasReminder` is false for those: nothing
     * will ring, and `move_item` does not refuse them.
     */
    private fun TodayReminderInfo.toScreenItem(): ChatScreenItem = ChatScreenItem(
        text = when (this) {
            is TodayReminderInfo.ItemLevel -> itemText
            is TodayReminderInfo.ChecklistLevel -> checklistName
        }.take(SCREEN_SNAPSHOT_MAX_TEXT),
        checked = false,
        listName = when (this) {
            is TodayReminderInfo.ItemLevel -> checklistName
            is TodayReminderInfo.ChecklistLevel -> null
        },
        dueIso = Instant.fromEpochMilliseconds(reminderAt).toString(),
        hasReminder = isRecurring || reminderAt > nowMillis(),
        hasAttachment = false,
    )

    // ─── Agentic loop (Phase 2d) ──────────────────────────────────────────────

    /**
     * Runs the stateless agent loop for one user turn.
     *
     * Algorithm:
     * 1. Seed [transcript] from recent chat history:
     *    user messages → [AgentTranscriptEntry.UserText], assistant → [AgentTranscriptEntry.ModelText].
     *    The latest user message (already persisted to history from [handleSend]) appears as
     *    the last [UserText] — no double-add.
     * 2. Loop up to [AGENT_MAX_ROUNDS] times:
     *    a. Call [AiChatRepository.agentStep] with current transcript.
     *    b. On [AgentStepResult.ToolCalls]: split into readOnly / mutating.
     *       - Read-only (find_items, read_checklist) are dispatched immediately without a plan-card.
     *       - Mutating calls → build a batch [PendingChoice], show the choice block, suspend until
     *         user decides (ExecuteAll chip → dispatch; escape/Dismiss chip → declined results).
     *       - COUNT INVARIANT: allResults.size == calls.size (one result per call, in order).
     *    c. Append [ModelToolCalls] + [ToolResults] to transcript, increment round, continue.
     *    d. On [AgentStepResult.Final]: persist assistant message, return.
     *    e. On error results: show appropriate snackbar/message, return.
     * 3. If loop exits via round cap: emit fallback assistant message.
     *
     * [isProcessing] is true during step()/dispatch; false while the plan-card is interactive.
     */
    private suspend fun runAgentTurn(userInput: String, locale: ChatLocale, turn: Int) {
        // ── 1. Seed transcript from history ──────────────────────────────────
        val checklistsSummary = buildChecklistsSummary()
        // P5: resolve the open checklist once for the whole turn so the agent biases
        // list-less commands toward it. Null when the dock was opened from the home screen.
        val contextChecklistName = resolveContextChecklistName()
        // The id-side of the same context, resolved ONCE for the whole turn rather than per mapped
        // tool call: a 10-item inbox triage would otherwise re-read the inbox row 20 times (plan
        // card + dispatch). Safe to freeze — the dock closes on any route change, so the screen
        // cannot move under a turn, and a list deleted mid-turn is still caught by the dispatcher's
        // "a missed id never retries by name" rule.
        //
        // It biases the v2 TAB surfaces only; an open checklist is left alone here so the control
        // arm's agent dispatch stays where it was before this work — see [withTurnContext].
        val turnContext = resolveContextChecklist()
        // The screen the dock is anchored to, for the two surfaces checklistsSummary cannot see.
        // Null (and therefore absent from the wire) on every other surface and in the control arm.
        val screenSnapshot = buildScreenSnapshot()
        val historyMessages = _screenState.value.messages

        // The turn these NEW rounds belong to = the most recent user message. Its id keys the
        // rounds in Room so a later session can splice them back where they happened. In the
        // "Ask AI" fallback the last message is the assistant's Unknown reply, so we look past
        // it to the user message that actually opened this turn.
        val currentTurnMessageId = historyMessages.lastOrNull { it.role == ChatRole.User }?.id

        // Stage 3: pull the persisted tool rounds of PAST turns and splice each between its user
        // message and that turn's assistant answer, reproducing the [user][calls][results][model]
        // shape the agent emitted the first time. Degrades to no rounds on a storage miss.
        val userMessageIds = historyMessages.filter { it.role == ChatRole.User }.map { it.id }
        val roundsByTurn = agentTranscriptRepository.loadForTurns(userMessageIds)

        val fullSeed: MutableList<AgentTranscriptEntry> = mutableListOf()
        for (msg in historyMessages) {
            when (msg.role) {
                ChatRole.User -> {
                    fullSeed.add(AgentTranscriptEntry.UserText(msg.content))
                    // Splice past-turn rounds after their user message. Skip the CURRENT turn:
                    // its rounds are generated live below, so seeding them here would send each
                    // one twice (stale copy + fresh copy) in the same request.
                    if (msg.id != currentTurnMessageId) {
                        roundsByTurn[msg.id]?.let { fullSeed.addAll(it) }
                    }
                }
                ChatRole.Assistant -> fullSeed.add(AgentTranscriptEntry.ModelText(msg.content))
            }
        }

        // Window to the newest turns that fit the server's caps, keeping call↔results pairs
        // intact (see AgentTranscriptWindow). Persist everything, send only a bounded slice —
        // the server rejects (400), never trims, a transcript over CHAT_AGENT_MAX_TRANSCRIPT_ENTRIES.
        val seedTranscript = AgentTranscriptWindow.select(fullSeed).toMutableList()

        logger.debug(TAG, "runAgentTurn: seeded ${seedTranscript.size}/${fullSeed.size} transcript entries (windowed)")

        // One idempotency key for the WHOLE turn: reused by every round below so a transport
        // retry can never double-charge the reservation, fresh per invocation so a genuinely
        // new turn always bills. A leaked id would make the next turn free — hence per-turn.
        val requestId = newTurnRequestId()

        // Replace any rounds a prior (aborted / re-done) run left for this turn: a turn owns
        // exactly one set of rounds, appended fresh as the loop below completes them.
        if (currentTurnMessageId != null) {
            agentTranscriptRepository.deleteTurn(currentTurnMessageId)
        }
        // Bound the on-disk table. We persist far more turns than we send (the send is windowed
        // to MAX_TURNS) so the memory is deep, but not unbounded. Prunes whole turns, never rows.
        agentTranscriptRepository.pruneToRecentTurns(PERSISTED_TURNS_LIMIT)
        // Stopped before the first round: no request, no charge.
        if (isStopped(turn)) return

        // ── 2. Agent loop ────────────────────────────────────────────────────
        val transcript = seedTranscript
        var round = 0

        // Clear any stale deferred from a previous turn.
        _pendingAgentDecision = null

        while (round < AGENT_MAX_ROUNDS) {
            _screenState.value = _screenState.value.copy(isProcessing = true)

            val stepResult = aiChatRepository.agentStep(
                transcript = transcript,
                locale = locale,
                checklistsSummary = checklistsSummary,
                contextChecklistName = contextChecklistName,
                // FIRST ROUND ONLY — see the privacy contract on [buildScreenSnapshot]. The screen
                // cannot move under a turn (the dock closes on any route change), and rounds 2..N
                // already carry the model's own tool results, which the prompt declares
                // authoritative over the snapshot. Re-sending it every round would upload the same
                // item text up to AGENT_MAX_ROUNDS times for one question.
                screenSnapshot = screenSnapshot.takeIf { round == 0 },
                requestId = requestId,
                // Explicit reply-language override (null = Auto → server decides). Read from state,
                // which mirrors the persisted preference loaded in init {}.
                responseLanguage = _screenState.value.responseLanguage,
            )

            if (isStopped(turn)) {
                // A late answer is not shown. The first round is billed on the server either way, so
                // the balance it reports is kept: the header must not promise credits already spent.
                logger.info(TAG, "runAgentTurn: stopped by the user, dropped ${stepResult::class.simpleName}")
                stepResult.creditsRemainingOrNull()?.let { balance ->
                    _screenState.value = _screenState.value.copy(creditBalance = balance)
                    recomputeOutOfCredits(BANNER_REASON_BALANCE)
                }
                if (stepResult == AgentStepResult.InsufficientCredits) latchRefusal()
                return
            }

            // A/B: mirror the server-assigned model arm into the sticky user-property + persist it via
            // the shared tracker. Deterministic per user, so it normally runs once per session (the
            // tracker dedupes) — every later event (incl. the paywall funnel) then carries the arm.
            aiModelExperimentTracker.report(
                variant = stepResult.modelVariantOrNull(),
                modelId = stepResult.modelIdOrNull(),
                aiFlow = stepResult.aiFlowOrNull(),
            )

            when (stepResult) {
                is AgentStepResult.ToolCalls -> {
                    val calls = stepResult.calls
                    // Optimistic credit update from server response.
                    _screenState.value = _screenState.value.copy(
                        creditBalance = stepResult.creditsRemaining,
                    )
                    recomputeOutOfCredits(BANNER_REASON_BALANCE)

                    // Partition into read-only (no confirmation needed) and mutating (plan-card).
                    val readOnlyNames = setOf("find_items", "read_checklist")
                    val readOnlyCalls = calls.filter { it.name in readOnlyNames }
                    val mutatingCalls = calls.filter { it.name !in readOnlyNames }

                    // Dispatch read-only calls immediately, no plan-card.
                    val readOnlyResults = mutableListOf<AgentToolResult>()
                    for (call in readOnlyCalls) {
                        // Bias by ID, exactly as the Layer-1/2 preview paths do. Without this the
                        // agent path's only notion of "the screen" is the NAME in the prompt — and
                        // a name can never reach the system Inbox, which `projects` excludes.
                        val toolCall = AgentToolCallMapper.map(call)?.withTurnContext(turnContext)
                        val resultJson = if (toolCall == null) {
                            logger.warning(TAG, "runAgentTurn: unmappable read-only call '${call.name}' — sending error result")
                            buildJsonObjectError("unknown_tool", call.name)
                        } else {
                            val outcome = toolCallDispatcher.dispatch(toolCall)
                            AgentToolResultSerializer.serialize(outcome)
                        }
                        readOnlyResults.add(AgentToolResult(call.id, call.name, resultJson))
                    }
                    if (isStopped(turn)) return

                    // Dispatch mutating calls — show choice block if any.
                    val mutatingResults = mutableListOf<AgentToolResult>()
                    if (mutatingCalls.isNotEmpty()) {
                        // Build numbered batch items for the prompt bubble.
                        val planItems = mutatingCalls.map { call ->
                            // Biased here too, not only at dispatch: the plan card is the consent,
                            // so it must name the list the write will actually reach ("in Inbox"),
                            // never the list the model happened to omit.
                            val toolCall = AgentToolCallMapper.map(call)?.withTurnContext(turnContext)
                            val text = if (toolCall != null) previewRenderer.render(toolCall) else call.name
                            AgentPlanItem(
                                text = text,
                                isDestructive = call.name == "delete_item" || call.name == "clear_completed_items",
                            )
                        }

                        // Suspend the loop — show the choice block, wait for user.
                        // The choice block is the agent's preview funnel: emit PREVIEW_SHOWN per
                        // mutating action, plus a single response_received(outcome="preview") so the
                        // latency-to-first-response is captured here (the later Final is a follow-up).
                        mutatingCalls.forEach { call ->
                            analytics.event(
                                name = AnalyticsEvents.Chat.PREVIEW_SHOWN,
                                params = mapOf(AnalyticsParams.ACTION_TYPE to call.name),
                            )
                        }
                        trackResponseReceived(
                            RoutingLayer.FullChat,
                            outcome = "preview",
                            modelVariant = stepResult.modelVariant,
                            modelId = stepResult.modelId,
                            aiFlow = stepResult.aiFlow,
                        )
                        val decision = CompletableDeferred<AgentPlanDecision>()
                        _pendingAgentDecision = decision
                        // Agent batch choice: one Primary "Do it all" (ExecuteAll) + Dismiss escape.
                        val batchChoice = ChatChoice(
                            prompt = choiceString(Res.string.chat_choice_apply_actions),
                            options = listOf(
                                ChoiceOption(
                                    id = CHOICE_EXECUTE_ALL,
                                    label = choiceString(Res.string.chat_choice_execute_all),
                                    role = ChoiceRole.Primary,
                                    action = ChoiceAction.ExecuteAll,
                                ),
                            ),
                            escape = ChoiceOption(
                                id = CHOICE_ESCAPE,
                                label = choiceString(Res.string.chat_choice_cancel),
                                role = ChoiceRole.Escape,
                                action = ChoiceAction.Dismiss,
                            ),
                            kind = ChoiceKind.Batch,
                        )
                        if (isStopped(turn)) {
                            _pendingAgentDecision = null
                            return
                        }
                        _screenState.value = _screenState.value.copy(
                            isProcessing = false,
                            pendingChoice = PendingChoice(choice = batchChoice, batchItems = planItems),
                        )

                        val outcome = decision.await()
                        // Only release the slot if it is still ours: after an abandon a new turn
                        // may already own it, and nulling its deferred would orphan that turn.
                        if (_pendingAgentDecision === decision) _pendingAgentDecision = null

                        if (outcome == AgentPlanDecision.Abandoned) {
                            // Clear chat or a new request replaced this plan (abandonPendingPlan).
                            // The turn ends HERE — no declined round, no persisted round, no reply —
                            // and it writes NO screen state: the abandoner already removed the card,
                            // and by the time this resume is dispatched a new turn may own
                            // isProcessing and its own card. Touching either here would wipe that
                            // turn's state on a dispatcher that runs the new turn first.
                            return
                        }
                        val approved = outcome == AgentPlanDecision.Approved

                        // Clear choice block and resume processing.
                        _screenState.value = _screenState.value.copy(
                            pendingChoice = null,
                            isProcessing = true,
                        )

                        val applied = mutableListOf<DispatchOutcome>()
                        for (call in mutatingCalls) {
                            // Stopped halfway: what is done stays done, the rest does not run.
                            if (isStopped(turn)) break
                            val resultJson = if (!approved) {
                                AgentToolResultSerializer.declinedResult()
                            } else {
                                // Same id-bias as the plan card above — the two must agree.
                                val toolCall = AgentToolCallMapper.map(call)?.withTurnContext(turnContext)
                                if (toolCall == null) {
                                    logger.warning(TAG, "runAgentTurn: unmappable mutating call '${call.name}' — sending error result")
                                    buildJsonObjectError("unknown_tool", call.name)
                                } else {
                                    val outcome = toolCallDispatcher.dispatch(toolCall)
                                    applied += outcome
                                    // A bulk clear whose target name is ambiguous cannot be resolved
                                    // by the model either (two same-named lists are indistinguishable
                                    // to Gemini too). Hand it to the client which-list picker — its
                                    // id-carrying chips re-dispatch inline via executeChoice — and end
                                    // the turn. Scoped to ClearCompleted so every other tool keeps
                                    // serializing its verdict back to the agent unchanged.
                                    if (!isStopped(turn) && toolCall is ToolCall.ClearCompleted && outcome is DispatchOutcome.AmbiguousMatch) {
                                        showWhichListChoice(toolCall, outcome.candidates, sourceLayer = null)
                                        return
                                    }
                                    AgentToolResultSerializer.serialize(outcome)
                                }
                            }
                            mutatingResults.add(AgentToolResult(call.id, call.name, resultJson))
                        }
                        if (isStopped(turn)) {
                            reportAppliedAfterStop(applied, RoutingLayer.FullChat)
                            return
                        }
                    }

                    // ── COUNT INVARIANT: assemble results in the same order as calls ──
                    // Build a map by call.id so the merge is order-preserving regardless
                    // of how readOnly / mutating were partitioned.
                    val resultById = (readOnlyResults + mutatingResults)
                        .associateBy { it.id }
                    val allResults = calls.map { call ->
                        resultById[call.id] ?: AgentToolResult(
                            id = call.id,
                            name = call.name,
                            result = buildJsonObjectError("missing_result", call.name),
                        )
                    }
                    check(allResults.size == calls.size) {
                        "COUNT INVARIANT violated: calls=${calls.size} results=${allResults.size}"
                    }

                    // Extend transcript and continue.
                    val modelToolCalls = AgentTranscriptEntry.ModelToolCalls(calls)
                    val toolResults = AgentTranscriptEntry.ToolResults(allResults)
                    transcript.add(modelToolCalls)
                    transcript.add(toolResults)

                    // Stage 3: persist this completed round so it survives a restart. Written as
                    // a call↔results PAIR (one insert = one transaction) — a half-persisted round
                    // would replay to Gemini as an unanswered function_call. Non-fatal on failure:
                    // the live turn already holds the round in [transcript]; only future memory of
                    // it is at stake. Skip when the turn has no user-message key (degenerate).
                    if (currentTurnMessageId != null) {
                        agentTranscriptRepository.appendRound(
                            turnMessageId = currentTurnMessageId,
                            calls = modelToolCalls,
                            results = toolResults,
                        )
                    }
                    if (isStopped(turn)) return
                    round++
                }

                is AgentStepResult.Final -> {
                    // Persist the optimistic credit balance.
                    _screenState.value = _screenState.value.copy(
                        creditBalance = stepResult.creditsRemaining,
                        isProcessing = false,
                    )
                    recomputeOutOfCredits(BANNER_REASON_BALANCE)
                    runCatching {
                        val currentUserData = userDataRepository.getUserData()
                        userDataRepository.update(currentUserData.copy(aiCredits = stepResult.creditsRemaining))
                    }.onFailure { e ->
                        logger.error(TAG, "runAgentTurn: failed to persist credit balance — ${e.message}", e)
                    }
                    trackResponseReceived(
                        RoutingLayer.FullChat,
                        outcome = "answer",
                        modelVariant = stepResult.modelVariant,
                        modelId = stepResult.modelId,
                        aiFlow = stepResult.aiFlow,
                    )
                    addAndPersistAssistantMessage(
                        content = stepResult.content,
                        routedLayer = RoutingLayer.FullChat,
                        costCredits = 3,
                    )
                    return
                }

                is AgentStepResult.Options -> {
                    // Terminal turn (like Final) with AI-generated tappable answer options.
                    // Persist the optimistic credit balance.
                    _screenState.value = _screenState.value.copy(
                        creditBalance = stepResult.creditsRemaining,
                        isProcessing = false,
                    )
                    recomputeOutOfCredits(BANNER_REASON_BALANCE)
                    runCatching {
                        val currentUserData = userDataRepository.getUserData()
                        userDataRepository.update(currentUserData.copy(aiCredits = stepResult.creditsRemaining))
                    }.onFailure { e ->
                        logger.error(TAG, "runAgentTurn: failed to persist credit balance — ${e.message}", e)
                    }
                    trackResponseReceived(
                        RoutingLayer.FullChat,
                        outcome = "options",
                        modelVariant = stepResult.modelVariant,
                        modelId = stepResult.modelId,
                        aiFlow = stepResult.aiFlow,
                    )
                    // The question lives INSIDE the choice block (ChatChoice.prompt), NOT as a
                    // separate persisted message: the inline dock overlays only the pendingChoice
                    // over the last message, so a separately-persisted question would be hidden.
                    // We persist it as an assistant message only on RESOLVE (chip tap / dismiss) —
                    // see [sendOptionAsTurn] / [handleChoiceDismissed] — so history + next-turn
                    // transcript get it without double-rendering it here.
                    val options = stepResult.options.mapIndexed { index, label ->
                        ChoiceOption(
                            id = "$CHOICE_OPTION_PREFIX$index",
                            label = label,
                            role = ChoiceRole.Default,
                            action = ChoiceAction.SendMessage(label),
                        )
                    }
                    // Resolved before the write (suspend; see showWriteChoice).
                    val cancelLabel = choiceString(Res.string.chat_choice_cancel)
                    _choiceSourceLayer = null
                    _screenState.update {
                        it.copy(
                            pendingChoice = PendingChoice(
                                choice = ChatChoice(
                                    prompt = stepResult.prompt,
                                    options = options,
                                    escape = ChoiceOption(
                                        id = CHOICE_ESCAPE,
                                        label = cancelLabel,
                                        role = ChoiceRole.Escape,
                                        action = ChoiceAction.Dismiss,
                                    ),
                                ),
                            ),
                        )
                    }
                    return
                }

                AgentStepResult.InsufficientCredits -> {
                    // Same wall as the Layer 2 refusal, so the same answer — one helper, no
                    // second dialect of "you're out of credits". Until 2026-07-16 this branch
                    // shipped three separate lies: a snackbar with no way to upgrade (the owner
                    // asked for the "Become Pro" button HERE too), outcome="error" (a refusal
                    // buried in the same bucket as "the AI crashed" — undiagnosable in Amplitude),
                    // and credits_used=3 for a turn the server charged 0 for.
                    //
                    // Live paths in: Deep Thinking ON (skips L2 → lands straight here), a vague
                    // L2 → FreeForm, and escalateChoice from a Classifier-source choice. The
                    // likeliest repro is a free user with 1-2 credits: L2 classify passes and
                    // takes 1, Layer 3 wants 3 → 402.
                    emitInsufficientCredits(RoutingLayer.FullChat)
                    return
                }

                // F1: split the connectivity failures. NetworkError (offline / timeout / parse)
                // must NOT read "AI couldn't respond" — blaming the model when the phone has no
                // signal is the exact copy this fix removes. Both kinds now carry a Retry button
                // that re-sends the failed message.
                AgentStepResult.NetworkError -> {
                    logger.warning(TAG, "runAgentTurn: NetworkError")
                    trackResponseReceived(RoutingLayer.FullChat, outcome = "error")
                    _screenState.value = _screenState.value.copy(isProcessing = false)
                    _sideEffect.emit(ChatScreenSideEffect.ShowAssistantMessage("chat_error_offline", retryText = userInput, routedLayer = RoutingLayer.FullChat))
                    return
                }

                AgentStepResult.ServiceError -> {
                    logger.warning(TAG, "runAgentTurn: ServiceError")
                    trackResponseReceived(RoutingLayer.FullChat, outcome = "error")
                    _screenState.value = _screenState.value.copy(isProcessing = false)
                    _sideEffect.emit(ChatScreenSideEffect.ShowAssistantMessage("chat_error_service", retryText = userInput, routedLayer = RoutingLayer.FullChat))
                    return
                }

                // Voice-call mode only — the text chat never sends `voice`, so reaching this is a
                // client bug. Answered like a service error (a visible reply with Retry), and logged
                // with a throwable so it reaches Crashlytics instead of hiding behind that copy.
                is AgentStepResult.VoiceRefused -> {
                    logger.error(
                        TAG,
                        "runAgentTurn: voice refusal on a text turn — status=${stepResult.httpStatus} error=${stepResult.error}",
                        IllegalStateException("chat_agent voice refusal on a text turn: ${stepResult.error}"),
                    )
                    trackResponseReceived(RoutingLayer.FullChat, outcome = "error")
                    _screenState.value = _screenState.value.copy(isProcessing = false)
                    _sideEffect.emit(ChatScreenSideEffect.ShowAssistantMessage("chat_error_service", retryText = userInput, routedLayer = RoutingLayer.FullChat))
                    return
                }

                // The server ANSWERED and refused the payload (400) — the opposite situation from
                // the branch above, and it needs the opposite reply. Three things follow:
                //
                //  - The copy names the cause the user can act on. Sharing chat_error_service
                //    told them the service was down while it was in fact working, and pointed the
                //    one person who could fix the input away from the input.
                //  - NO retryText. A 400 is deterministic: the Retry chip re-sends the identical
                //    rejected payload for the identical refusal. Removing it here is not dropping
                //    an affordance, it is dropping a button whose only outcome was this same
                //    bubble again; the actionable move ("send a shorter one") is in the copy.
                //  - credits_used = 0. The server validates BEFORE reserving, so the wallet was
                //    untouched; pricing it off the layer would bill Layer 3's flat 3 for a turn
                //    that cost nothing — the same disagreement between chat history and wallet
                //    that [OUTCOME_INSUFFICIENT_CREDITS] was split out to end.
                //
                // error (not warning): a 400 the client provoked is a client-shape defect for
                // every cause except the size cap, so it belongs in Crashlytics with its reason.
                is AgentStepResult.InvalidRequest -> {
                    // Throwable is what makes this reach Crashlytics — recordException fires only
                    // on a non-null one, so the sentence above ("belongs in Crashlytics with its
                    // reason") is only true with it.
                    val rejectionReason = stepResult.reason ?: "no reason in body"
                    logger.error(
                        TAG,
                        "runAgentTurn: server rejected the turn (400) — $rejectionReason",
                        IllegalStateException("chat_agent 400: $rejectionReason"),
                    )
                    trackResponseReceived(RoutingLayer.FullChat, outcome = OUTCOME_INPUT_REJECTED, creditsUsed = 0)
                    _screenState.value = _screenState.value.copy(isProcessing = false)
                    _sideEffect.emit(
                        ChatScreenSideEffect.ShowAssistantMessage(
                            messageKey = "chat_error_message_too_long",
                            routedLayer = RoutingLayer.FullChat,
                        )
                    )
                    return
                }
            }
        }

        // Round cap reached — emit fallback message.
        logger.warning(TAG, "runAgentTurn: hit round cap ($AGENT_MAX_ROUNDS rounds) without Final")
        trackResponseReceived(RoutingLayer.FullChat, outcome = "error")
        _screenState.value = _screenState.value.copy(isProcessing = false)
        _sideEffect.emit(ChatScreenSideEffect.ShowAssistantMessage("chat_agent_round_limit", routedLayer = RoutingLayer.FullChat))
    }

    /** Builds a minimal error JsonObject for tool results that couldn't be executed. */
    private fun buildJsonObjectError(status: String, detail: String): kotlinx.serialization.json.JsonObject =
        kotlinx.serialization.json.buildJsonObject {
            put("status", status)
            put("detail", detail)
        }

    /**
     * Adds an assistant message to [_screenState] and persists it to [chatHistoryRepository].
     * Used for Layer 3 completions where the content is known at call time.
     */
    private suspend fun addAndPersistAssistantMessage(
        content: String,
        routedLayer: RoutingLayer?,
        costCredits: Int = 0,
    ) {
        val msg = ChatMessage(
            id = generateId(),
            role = ChatRole.Assistant,
            content = content,
            timestamp = nowMillis(),
            costCredits = costCredits,
            routedLayer = routedLayer,
        )
        updateMessages { it + msg }
        // NonCancellable: Layer 3 response is the user-visible reply; never lose it
        // to a back-nav that cancels viewModelScope mid-flight.
        withContext(NonCancellable) { chatHistoryRepository.append(msg) }
    }

    /**
     * Replaces the item text in [original] with the user's edited [edited] value.
     * Item-less tool calls (CreateChecklist with no name change yet, MoveAllReminders, FindItemsQuery)
     * are returned unchanged — they are not surfaced through the editable preview field today.
     */
    private fun applyEditedText(original: ToolCall, edited: String): ToolCall {
        val trimmed = edited.trim()
        if (trimmed.isEmpty()) return original
        return when (original) {
            is ToolCall.AddItem -> original.copy(itemText = trimmed)
            is ToolCall.DeleteItem -> original.copy(itemText = trimmed)
            is ToolCall.CompleteItem -> original.copy(itemText = trimmed)
            is ToolCall.SetItemReminder -> original.copy(itemText = trimmed)
            is ToolCall.CreateChecklist -> original.copy(name = trimmed)
            is ToolCall.MoveAllReminders -> original
            is ToolCall.FindItemsQuery -> original
            // Attachment tool calls: edited text updates itemText (item to attach to)
            is ToolCall.AttachToItem -> original.copy(itemText = trimmed)
            // CreateChecklistFromAttachment has no user-editable text field
            is ToolCall.CreateChecklistFromAttachment -> original
            // Agent-only: AddItems has no single editable text field in Layer-1 preview
            is ToolCall.AddItems -> original
            // Agent-only: RenameChecklist — no Layer-1 preview editing path
            is ToolCall.RenameChecklist -> original
            // Agent-only: ReadChecklist — read-only, no preview card
            is ToolCall.ReadChecklist -> original
            // Agent-only: ClearCompleted — no user-editable item text
            is ToolCall.ClearCompleted -> original
            // Agent-only: MoveItem arrives only inside the batch plan card, which has no inline
            // edit field. Editing the source text here would silently re-point the match.
            is ToolCall.MoveItem -> original
        }
    }

    // ─── Context-checklist bias (P5) ─────────────────────────────────────────

    /**
     * Resolves [ChatScreenState.contextChecklistId] to the open checklist as (id, name).
     *
     * Returns null when there is no active context, or when the context checklist was
     * deleted between opening the dock and sending the command (logged as a warning so
     * the silent fallback to the default-resolution path is traceable).
     *
     * Used to bias list-less commands (e.g. "add milk") toward the checklist the user currently
     * has open, instead of the dispatcher's "first checklist" fallback. Carries the ID through:
     * we are looking AT the list, so "add milk" landing in a same-named other list — which is
     * what the old name-only bias did — is indefensible. The name still rides along for the
     * result copy and the id-less fallback.
     */
    private suspend fun resolveContextChecklist(): ScreenContext? {
        val state = _screenState.value
        val openId = state.contextChecklistId
        val origin = when {
            openId != null -> ContextOrigin.OpenChecklist
            state.contextSurface == ChatSurface.Inbox -> ContextOrigin.InboxTab
            state.contextSurface == ChatSurface.Agenda -> ContextOrigin.AgendaTab
            // Projects / Overview / ChecklistDetail-without-id / Unknown carry no list of their own.
            else -> return null
        }
        val contextId = openId ?: inboxIdForSurface(state.contextSurface) ?: return null
        val checklist = runCatching { checklistRepository.getChecklistById(contextId) }
            .getOrElse { e ->
                logger.error(TAG, "resolveContextChecklist: lookup failed for id=$contextId — ${e.message}", e)
                null
            }
        if (checklist == null) {
            logger.warning(TAG, "resolveContextChecklist: context checklist id=$contextId not found — falling back to default resolution")
            return null
        }
        return ScreenContext(ListTarget(id = checklist.id, name = checklist.name), origin)
    }

    /**
     * The system Inbox row when the dock is open over a screen whose OWN capture target is the
     * inbox — the Inbox tab, and the day screen (`TodayViewModel` writes its captures there too,
     * so this matches the screen rather than inventing a rule for the chat).
     *
     * Null in the control arm (no row carries `isInbox`) and on every other surface, so the
     * pre-experiment default-resolution path is untouched there.
     */
    private suspend fun inboxIdForSurface(surface: ChatSurface): Long? {
        if (surface != ChatSurface.Inbox && surface != ChatSurface.Agenda) return null
        val inbox = runCatching { checklistRepository.observeInbox().first() }
            .getOrElse { e ->
                logger.error(TAG, "inboxIdForSurface: inbox lookup failed for surface=$surface", e)
                return null
            }
        if (inbox == null) {
            logger.warning(TAG, "inboxIdForSurface: no inbox row for surface=$surface — falling back to default resolution")
            return null
        }
        return inbox.id
    }

    /**
     * The name for the WIRE (`context_checklist`). Only a genuinely open checklist may travel
     * there: that server prompt block instructs the model to pass `checklist_hint="<name>"`, and
     * hints resolve against `projects`, which EXCLUDES the system Inbox — so shipping the inbox's
     * name would teach the model a call that always fails. The inbox reaches the model as
     * `context_screen` instead (see [buildScreenSnapshot]).
     */
    private suspend fun resolveContextChecklistName(): String? =
        if (_screenState.value.contextChecklistId != null) resolveContextChecklist()?.target?.name else null

    /**
     * Applies the active [context] checklist to a list-less command [toolCall].
     *
     * For command variants that target an existing checklist (AddItem, AddItems, CompleteItem,
     * DeleteItem, SetItemReminder, AttachToItem) whose [checklistHint] is null, returns a copy
     * aimed at [context] — id AND name (see [ToolCall.withTarget]). An explicit hint is NEVER
     * overwritten: the user naming a list always wins over the open-screen context, and a named
     * list they did not disambiguate must still be allowed to reach the picker.
     *
     * CreateChecklist / RenameChecklist are intentionally excluded: there the "list" is the
     * target/output of the action, not the context to operate within. CreateChecklistFromAttachment,
     * MoveAllReminders and FindItemsQuery carry no per-list hint either.
     *
     * ONE exception to "an explicit hint is never overwritten": a hint that EQUALS the context
     * list's own name, and ONLY when the context came from a v2 screen surface. On the Inbox that
     * is the difference between working and failing — "Inbox" is not in `projects`, so the name
     * path would return `chat_dispatch_no_checklist_match` for the very list the user is staring
     * at. It is deliberately NOT applied to [ContextOrigin.OpenChecklist]: an open checklist IS in
     * `projects`, the name path already resolves it, and that path is shared with the frozen
     * baseline arm of the live nav_v2_arm A/B — swapping name resolution for id resolution there
     * would change where a control-arm write lands.
     *
     * [ContextOrigin.licenses] narrows this further per surface.
     */
    private fun applyContextChecklist(toolCall: ToolCall, context: ScreenContext): ToolCall {
        val hintCarrier = when (toolCall) {
            is ToolCall.AddItem,
            is ToolCall.AddItems,
            is ToolCall.CompleteItem,
            is ToolCall.DeleteItem,
            is ToolCall.SetItemReminder,
            is ToolCall.AttachToItem,
            is ToolCall.ClearCompleted,
            // ReadChecklist is name-only on the wire (the model has no ids). Carrying the context
            // id lets the ONE list the user is looking at be read even when `projects` hides it.
            is ToolCall.ReadChecklist,
            // MoveItem's SOURCE is the context; the destination is never overwritten.
            is ToolCall.MoveItem -> true
            // Excluded by design — list is the target, not the context, or no hint field.
            // withTarget() returns null for these, so the elvis below keeps them untouched.
            is ToolCall.CreateChecklist,
            is ToolCall.RenameChecklist,
            is ToolCall.CreateChecklistFromAttachment,
            is ToolCall.MoveAllReminders,
            is ToolCall.FindItemsQuery -> false
        }
        if (!hintCarrier) return toolCall
        if (!context.origin.licenses(toolCall)) return toolCall
        val hint = extractHint(toolCall)
        val namesTheContextList = hint != null &&
            context.origin != ContextOrigin.OpenChecklist &&
            hint.equals(context.target.name, ignoreCase = true)
        if (hint != null && !namesTheContextList) return toolCall
        return toolCall.withTarget(context.target.id, context.target.name) ?: toolCall
    }

    /**
     * Convenience wrapper: resolves the context checklist (if any) and applies it to [toolCall]
     * when the hint is null. No-op when there is no context or the command already carries an
     * explicit hint. Used on the Layer-1/Layer-2 preview-build path.
     */
    private suspend fun biasToolCallToContext(toolCall: ToolCall): ToolCall {
        val context = resolveContextChecklist() ?: return toolCall
        return applyContextChecklist(toolCall, context)
    }

    /**
     * The agent-loop counterpart of [biasToolCallToContext]: same rule, but against a [context]
     * already resolved once for the whole turn (see [runAgentTurn]). Non-suspending, so it can be
     * applied inside the plan-card `map` without re-hitting the repository per row.
     *
     * **[ContextOrigin.OpenChecklist] is deliberately NOT biased here.** Before the screen-aware
     * work the agent path applied no context bias at all: a hintless `add_item` landed in
     * `projects.first()` and a hintless `clear_completed_items` raised the which-list picker. An
     * open checklist is reachable in BOTH arms of the live nav_v2_arm A/B — the control arm's dock
     * is opened from ChecklistDetailScreen — so biasing on it would move the frozen baseline's
     * dispatch destinations and silently stop a destructive bulk clear from asking which list.
     * The two v2-only tab surfaces below are new ground and carry no baseline to preserve.
     */
    private fun ToolCall.withTurnContext(context: ScreenContext?): ToolCall = when {
        context == null -> this
        context.origin == ContextOrigin.OpenChecklist -> this
        else -> applyContextChecklist(this, context)
    }

    /**
     * The exact target list id of a write-intent ToolCall, or null when it has none (a server-built
     * call, or a variant that carries no per-list target). The counterpart of [extractHint]: where
     * the hint is what we can SHOW, this is what we can trust — see [ToolCall].
     */
    private fun extractChecklistId(toolCall: ToolCall): Long? = when (toolCall) {
        is ToolCall.AddItem -> toolCall.checklistId
        is ToolCall.DeleteItem -> toolCall.checklistId
        is ToolCall.CompleteItem -> toolCall.checklistId
        is ToolCall.SetItemReminder -> toolCall.checklistId
        is ToolCall.AttachToItem -> toolCall.checklistId
        is ToolCall.AddItems -> toolCall.checklistId
        is ToolCall.ClearCompleted -> toolCall.checklistId
        is ToolCall.ReadChecklist -> toolCall.checklistId
        // The SOURCE list — the one the context can fill in. The destination is the user's ask.
        is ToolCall.MoveItem -> toolCall.fromChecklistId
        is ToolCall.CreateChecklist,
        is ToolCall.MoveAllReminders,
        is ToolCall.FindItemsQuery,
        is ToolCall.CreateChecklistFromAttachment,
        is ToolCall.RenameChecklist -> null
    }

    /**
     * Extracts a checklist hint (target list name) from a write-intent ToolCall for preview display.
     * Returns null for tool calls that don't carry a target list (CreateChecklist, MoveAllReminders, FindItemsQuery).
     */
    private fun extractHint(toolCall: ToolCall): String? = when (toolCall) {
        is ToolCall.AddItem -> toolCall.checklistHint
        is ToolCall.DeleteItem -> toolCall.checklistHint
        is ToolCall.CompleteItem -> toolCall.checklistHint
        is ToolCall.SetItemReminder -> toolCall.checklistHint
        is ToolCall.AttachToItem -> toolCall.checklistHint
        // `name` IS ReadChecklist's target-list name (it has no separate hint field). Surfacing it
        // here is what keeps applyContextChecklist from retargeting a read the model aimed at some
        // OTHER list just because a screen context happened to be active.
        is ToolCall.ReadChecklist -> toolCall.name
        // The SOURCE list. `toChecklistHint` is deliberately absent: it is the user's destination,
        // never something the screen context may overwrite.
        is ToolCall.MoveItem -> toolCall.fromChecklistHint
        is ToolCall.CreateChecklist,
        is ToolCall.MoveAllReminders,
        is ToolCall.FindItemsQuery,
        is ToolCall.CreateChecklistFromAttachment -> null
        // Agent-only: hint present on these variants, surface it for potential preview display
        is ToolCall.AddItems -> toolCall.checklistHint
        is ToolCall.RenameChecklist -> toolCall.checklistHint
        is ToolCall.ClearCompleted -> toolCall.checklistHint
    }

    /**
     * Resolves a choice-copy string resource, tolerating the unit-test host environment where
     * Compose Resources `getString` throws "Resources.getSystem not mocked" (plain Android host
     * test, no Robolectric — see AnalyzeViewModelTest note). On-device this is a normal getString;
     * in tests it falls back to a stable non-blank token so the choice block still builds with the
     * correct structure (the tests assert on the tool call / roles / ids, not the resolved copy).
     */
    private suspend fun choiceString(res: StringResource, vararg args: Any): String =
        runCatching { if (args.isEmpty()) getString(res) else getString(res, *args) }
            .getOrElse { e ->
                logger.warning(TAG, "choiceString: resource resolution failed (test env?) — ${e.message}")
                "…"
            }

    /**
     * Plural sibling of [choiceString] — same test-env degrade.
     *
     * Counts always go through a plural, never "$n items": Russian needs three forms
     * (пункт / пункта / пунктов) and a concatenated count ships the wrong one 2 times in 3.
     */
    private suspend fun choicePlural(res: PluralStringResource, quantity: Int): String =
        runCatching { getPluralString(res, quantity, quantity) }
            .getOrElse { e ->
                logger.warning(TAG, "choicePlural: resource resolution failed (test env?) — ${e.message}")
                quantity.toString()
            }

    // ─── Choice copy helpers (write-intent prompt / chip / loading labels) ─────

    /**
     * The ARGUMENT-LESS question for a write-intent choice ("Delete this?").
     *
     * There are deliberately no positional args left anywhere in a chat question. The old
     * flat `promptRes()/promptArgs()` pair gave every question exactly ONE slot, so each had to
     * pick between naming the item or naming the list — AddItem picked the list and shipped
     * "Add to Shopping?" without ever saying what would be added. The object now always rides in
     * its own line (see [ToolCallPreviewRenderer] + [PendingChoice.batchItems]), which fits any
     * number of entities and stays translatable.
     */
    private fun ToolCall.questionRes(): StringResource = when (this) {
        is ToolCall.AddItem, is ToolCall.AddItems -> Res.string.chat_question_add
        is ToolCall.DeleteItem -> Res.string.chat_question_delete
        is ToolCall.CompleteItem -> Res.string.chat_question_complete
        is ToolCall.CreateChecklist -> Res.string.chat_question_create
        is ToolCall.SetItemReminder -> Res.string.chat_question_set_reminder
        is ToolCall.MoveAllReminders -> Res.string.chat_choice_move_reminders
        is ToolCall.MoveItem -> Res.string.chat_choice_move_to_list
        is ToolCall.AttachToItem -> Res.string.chat_question_attach
        is ToolCall.CreateChecklistFromAttachment -> Res.string.chat_choice_create_from_file
        // Agent-only / read variants never produce a write-intent choice; safe fallback.
        // (ClearCompleted asks via the which-list picker's own prompt, not this question.)
        is ToolCall.FindItemsQuery,
        is ToolCall.ReadChecklist,
        is ToolCall.RenameChecklist,
        is ToolCall.ClearCompleted -> Res.string.chat_choice_apply_actions
    }

    /**
     * The primary chip's label — it names the OUTCOME, never "Apply".
     *
     * "Create 8 items" tells the user what they are about to get; "Apply" makes them re-read the
     * rows to find out. Only the two actions whose size is the point get counted:
     *  - CreateChecklist → "Create 8 items" (degrades to a bare "Create" with no initial items),
     *  - MoveAllReminders → "Move 5 reminders" — NOT reachable today: the tool call carries no
     *    count, so it degrades to "Move". Wiring the count is a data-layer change.
     * Everything else keeps its plain verb, which already names its outcome.
     */
    private suspend fun ToolCall.outcomeLabel(): String = when (this) {
        is ToolCall.CreateChecklist -> if (initialItems.isEmpty()) {
            choiceString(primaryActionLabel())
        } else {
            choiceString(
                Res.string.chat_choice_action_create_items,
                choicePlural(Res.plurals.items_count, initialItems.size),
            )
        }
        else -> choiceString(primaryActionLabel())
    }

    /** Primary-chip label resource for a write-intent ("Add" / "Delete" / "Create" / …). */
    private fun ToolCall.primaryActionLabel(): StringResource = when (this) {
        is ToolCall.AddItem, is ToolCall.AddItems -> Res.string.chat_choice_action_add
        // ClearCompleted is a bulk delete — group its verb with delete (agent-only, rarely shown).
        is ToolCall.DeleteItem, is ToolCall.ClearCompleted -> Res.string.chat_choice_action_delete
        is ToolCall.CompleteItem -> Res.string.chat_choice_action_complete
        is ToolCall.CreateChecklist, is ToolCall.CreateChecklistFromAttachment -> Res.string.chat_choice_action_create
        is ToolCall.SetItemReminder -> Res.string.chat_choice_action_set_reminder
        is ToolCall.MoveAllReminders, is ToolCall.MoveItem -> Res.string.chat_choice_action_move
        is ToolCall.AttachToItem -> Res.string.chat_choice_action_attach
        is ToolCall.FindItemsQuery,
        is ToolCall.ReadChecklist,
        is ToolCall.RenameChecklist -> Res.string.chat_choice_action_create
    }

    /** Loading label resource for a write-intent ("Adding…" / "Deleting…" / …). */
    private fun ToolCall.executingLabel(): StringResource = when (this) {
        is ToolCall.AddItem, is ToolCall.AddItems -> Res.string.chat_choice_executing_add
        // A tapped which-list chip for ClearCompleted shows "Deleting…" — it is removing items.
        is ToolCall.DeleteItem, is ToolCall.ClearCompleted -> Res.string.chat_choice_executing_delete
        is ToolCall.CompleteItem -> Res.string.chat_choice_executing_complete
        is ToolCall.CreateChecklist, is ToolCall.CreateChecklistFromAttachment -> Res.string.chat_choice_executing_create
        is ToolCall.SetItemReminder -> Res.string.chat_choice_executing_set_reminder
        is ToolCall.MoveAllReminders, is ToolCall.MoveItem -> Res.string.chat_choice_executing_move
        is ToolCall.AttachToItem -> Res.string.chat_choice_executing_attach
        is ToolCall.FindItemsQuery,
        is ToolCall.ReadChecklist,
        is ToolCall.RenameChecklist -> Res.string.chat_choice_executing_default
    }

    /**
     * Returns a copy of this tool call aimed at ONE specific list — the id resolves it, the name
     * rides along for display copy, analytics and the id-less fallback. Null for tool calls that
     * carry no per-list target.
     *
     * Both fields, never just one. The id alone would leave `chat_dispatch_added_to` unable to
     * name where the item went; the name alone is what made two "Shopping" chips dispatch the
     * identical call, so the picker asked a question it could not act on (see [ToolCall]).
     *
     * [id] is nullable so a candidate the repository no longer knows still produces a working
     * chip — it just resolves by name, exactly as it did before ids existed.
     */
    private fun ToolCall.withTarget(id: Long?, name: String): ToolCall? = when (this) {
        is ToolCall.AddItem -> copy(checklistId = id, checklistHint = name)
        is ToolCall.DeleteItem -> copy(checklistId = id, checklistHint = name)
        is ToolCall.CompleteItem -> copy(checklistId = id, checklistHint = name)
        is ToolCall.SetItemReminder -> copy(checklistId = id, checklistHint = name)
        is ToolCall.AttachToItem -> copy(checklistId = id, checklistHint = name)
        is ToolCall.AddItems -> copy(checklistId = id, checklistHint = name)
        // Lets a which-list chip retarget a bulk clear at ONE specific list, id-carrying.
        is ToolCall.ClearCompleted -> copy(checklistId = id, checklistHint = name)
        // Id ONLY — the model's `name` stays as the fallback/failure copy. Carrying the id lets
        // the list the user is looking at be read even when name resolution cannot reach it.
        is ToolCall.ReadChecklist -> copy(checklistId = id)
        // The context is the SOURCE of a move; `toChecklistHint` is never overwritten.
        is ToolCall.MoveItem -> copy(fromChecklistId = id, fromChecklistHint = name)
        is ToolCall.CreateChecklist,
        is ToolCall.CreateChecklistFromAttachment,
        is ToolCall.MoveAllReminders,
        is ToolCall.FindItemsQuery,
        is ToolCall.RenameChecklist -> null
    }

    /**
     * Extracts the user-editable text (item name or new list name) for preview's text field.
     */
    private fun extractItemText(toolCall: ToolCall): String = when (toolCall) {
        is ToolCall.AddItem -> toolCall.itemText
        is ToolCall.DeleteItem -> toolCall.itemText
        is ToolCall.CompleteItem -> toolCall.itemText
        is ToolCall.SetItemReminder -> toolCall.itemText
        is ToolCall.AttachToItem -> toolCall.itemText
        is ToolCall.CreateChecklist -> toolCall.name
        is ToolCall.MoveAllReminders,
        is ToolCall.MoveItem,
        is ToolCall.FindItemsQuery,
        is ToolCall.CreateChecklistFromAttachment,
        // Agent-only: no single editable item text for these variants
        is ToolCall.AddItems,
        is ToolCall.RenameChecklist,
        is ToolCall.ClearCompleted,
        is ToolCall.ReadChecklist -> ""
    }

    // ─── Outcome handlers ─────────────────────────────────────────────────────

    /**
     * Renders a [DispatchOutcome] inline.
     *
     * @param sourceToolCall The tool call that produced [outcome], when available. Used to turn
     *   an [DispatchOutcome.AmbiguousMatch] into a "Which list?" choice block whose chips re-run
     *   the same command against a specific candidate (hint swapped). Null on read-only paths
     *   (FindItemsQuery) where there is no per-list hint to swap → falls back to a text hint.
     * @param routedLayer The tier that produced [outcome] — forwarded onto every assistant reply
     *   this emits so thumb feedback reports it. Callers pass the turn's `classification.layer`
     *   (send / escalate) or the choice's `_choiceSourceLayer` (execute / undo / move).
     */
    private suspend fun handleOutcomeInline(
        outcome: DispatchOutcome,
        sourceToolCall: ToolCall? = null,
        routedLayer: RoutingLayer? = null,
    ) {
        when (outcome) {
            is DispatchOutcome.Success -> {
                _sideEffect.emit(
                    ChatScreenSideEffect.ShowAssistantMessage(
                        messageKey = outcome.messageKey,
                        args = outcome.args,
                        linkedChecklistId = outcome.linkedChecklistId,
                        routedLayer = routedLayer,
                    )
                )
            }
            is DispatchOutcome.ChecklistContent -> {
                // Agent-only read outcome: never emitted via the Layer-1 preview path.
                // If somehow surfaced inline (e.g. agent loop hands back to handleOutcomeInline),
                // show a summary line so the user is not left with a blank response.
                val summary = outcome.items.take(5).joinToString(", ") { it.text }
                val suffix = if (outcome.items.size > 5) " (+${outcome.items.size - 5} more)" else ""
                _sideEffect.emit(
                    ChatScreenSideEffect.ShowAssistantMessage(
                        messageKey = "chat_generic_error",
                        args = emptyList(),
                        routedLayer = routedLayer,
                    )
                )
                logger.debug(TAG, "ChecklistContent inline (agent): ${outcome.checklistName} — $summary$suffix")
            }
            is DispatchOutcome.AmbiguousMatch -> {
                // Chips only help when the call can actually be aimed at ONE list. A read-only call
                // (FindItemsQuery) carries no target, so every chip would dispatch the same thing —
                // those keep the text clarification. The picker itself re-targets per candidate.
                val targetable = sourceToolCall?.takeIf { tc ->
                    outcome.candidates.any { tc.withTarget(id = null, name = it) != null }
                }
                if (targetable == null) {
                    val candidates = outcome.candidates.take(MAX_CHOICE_OPTIONS).joinToString(", ")
                    _sideEffect.emit(
                        ChatScreenSideEffect.ShowAssistantMessage(
                            messageKey = "chat_ambiguous_match",
                            args = listOf(candidates),
                            routedLayer = routedLayer,
                        )
                    )
                } else {
                    // Build a "Which list?" choice: one Default chip per candidate that re-runs the
                    // command against that specific list, plus a Dismiss escape. sourceLayer = null
                    // keeps the post-dispatch behaviour (no extra response_received, _choiceSourceLayer
                    // cleared) — the original turn already tracked its outcome.
                    showWhichListChoice(targetable, outcome.candidates, sourceLayer = null)
                }
            }
            is DispatchOutcome.NotFound -> {
                _sideEffect.emit(
                    ChatScreenSideEffect.ShowAssistantMessage(
                        messageKey = outcome.messageKey,
                        args = outcome.args,
                        routedLayer = routedLayer,
                    )
                )
            }
            DispatchOutcome.RequiresPremium -> {
                _sideEffect.emit(ChatScreenSideEffect.ShowSnackbar("chat_requires_premium"))
            }
        }
    }

    // ─── ToolCall building from raw text ──────────────────────────────────────

    /**
     * Converts a classified [ChatIntent] + raw [text] into a concrete [ToolCall].
     *
     * This is a best-effort extraction in Layer 1. If entities cannot be extracted,
     * returns null (caller shows a clarification message).
     *
     * Note: [IntentClassification] does NOT carry extractedParams (the field was
     * removed from the model in kmp-expert Iteration 1). Raw text is re-parsed here
     * using simple string operations — sufficient for Layer 1 MVP.
     */
    private fun buildToolCall(intent: ChatIntent, rawText: String, locale: ChatLocale): ToolCall? {
        val lower = rawText.trim().lowercase()

        return when (intent) {
            ChatIntent.CreateItem -> {
                val (itemText, hint) = extractItemAndHint(lower, locale)
                if (itemText.isNullOrBlank()) {
                    null
                } else {
                    // Multi-item add: "add milk, eggs and bread to shopping" → AddItems(3).
                    // splitItems only splits comma-lists (single items like "mac and cheese"
                    // stay intact), so a 1-element result keeps the existing single-AddItem path.
                    val items = splitItems(itemText, locale)
                    if (items.size > 1) {
                        ToolCall.AddItems(checklistHint = hint, itemTexts = items)
                    } else {
                        ToolCall.AddItem(checklistHint = hint, itemText = itemText)
                    }
                }
            }

            ChatIntent.DeleteItem -> {
                val (itemText, hint) = extractItemAndHint(lower, locale)
                if (itemText.isNullOrBlank()) null
                else ToolCall.DeleteItem(checklistHint = hint, itemText = itemText)
            }

            ChatIntent.CompleteItem -> {
                val (itemText, hint) = extractItemAndHint(lower, locale)
                if (itemText.isNullOrBlank()) null
                else ToolCall.CompleteItem(checklistHint = hint, itemText = itemText)
            }

            is ChatIntent.CreateChecklist -> {
                // Prefer name from the classifier (already extracted in Layer 1 from raw input,
                // or from Layer 2 server-side). Falls back to fuzzy extraction from raw text
                // only when the intent didn't carry a name (edge case).
                val name = intent.name ?: extractChecklistName(lower, locale)
                if (name.isNullOrBlank()) {
                    null
                } else {
                    // Create-with-items: "create a trip list with passport, tickets, charger" →
                    // CreateChecklist(name="trip list", initialItems=[passport, tickets, charger]).
                    // Split on " with " (EN) / " с "/" со " (RU); items go through splitItems.
                    val withSeparators = if (locale == ChatLocale.Ru) listOf(" с ", " со ") else listOf(" with ")
                    val separator = withSeparators.firstOrNull { name.contains(it) }
                    if (separator != null) {
                        val splitIdx = name.indexOf(separator)
                        val rawNamePart = name.substring(0, splitIdx).trim()
                        val itemsStr = name.substring(splitIdx + separator.length).trim()
                        val namePart = stripLeadingArticleEn(rawNamePart, locale)
                        val items = splitItems(itemsStr, locale)
                        if (namePart.isBlank() || items.isEmpty()) {
                            // Couldn't cleanly split → keep the whole string as the name.
                            ToolCall.CreateChecklist(name = name, initialItems = emptyList())
                        } else {
                            ToolCall.CreateChecklist(name = namePart, initialItems = items)
                        }
                    } else {
                        ToolCall.CreateChecklist(name = name, initialItems = emptyList())
                    }
                }
            }

            ChatIntent.SetReminder -> {
                val itemText = extractPayloadAfterReminderKeyword(lower, locale)
                if (itemText.isNullOrBlank()) null
                else ToolCall.SetItemReminder(
                    checklistHint = null,
                    itemText = itemText,
                    at = nowMillis() + 24 * 60 * 60 * 1000L,
                )
            }

            ChatIntent.MoveReminders -> {
                // Phase A: always today -> tomorrow.
                // Pending: docs/todos/2026-05-13-ai-chat-assistant.md (Phase B date parsing)
                moveTodayToTomorrow(nowMillis(), TimeZone.currentSystemDefault())
            }

            // FindItems, FreeForm, AttachToItem, Unknown and InsufficientCredits are handled
            // separately and should not reach buildToolCall. InsufficientCredits especially:
            // building a tool call for a turn the server refused would execute work the user
            // never paid for.
            ChatIntent.FindItems,
            ChatIntent.FreeForm,
            is ChatIntent.AttachToItem,  // handled inline before buildToolCall is called
            ChatIntent.InsufficientCredits,
            is ChatIntent.Unknown -> null
        }
    }

    // ─── Text entity extraction helpers ──────────────────────────────────────

    /**
     * Splits a multi-item payload into individual item strings.
     *
     * Rule (deliberately conservative to avoid false-splits like "mac and cheese"):
     *  - If [text] contains a comma → split on commas, then split ONLY the LAST segment again
     *    on " and " (EN) / " и " (RU) — that's where the trailing conjunction lives in natural
     *    lists ("milk, eggs and bread" → [milk, eggs, bread]).
     *  - If NO comma → return the whole text as a single item; a bare "and"/"и" is NOT a split
     *    point ("mac and cheese" stays one item).
     * Each result is trimmed; blanks are dropped.
     */
    private fun splitItems(text: String, locale: ChatLocale): List<String> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()
        if (!trimmed.contains(',')) return listOf(trimmed)

        val conjunction = if (locale == ChatLocale.Ru) " и " else " and "
        val segments = trimmed.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (segments.isEmpty()) return emptyList()

        val result = mutableListOf<String>()
        segments.forEachIndexed { index, segment ->
            if (index == segments.lastIndex && segment.contains(conjunction)) {
                segment.split(conjunction)
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .forEach { result += it }
            } else {
                result += segment
            }
        }
        return result
    }

    /**
     * Extracts [itemText, checklistHint] from a command like "add milk to shopping".
     * Returns [null, null] when no item text can be found.
     */
    private fun extractItemAndHint(lower: String, locale: ChatLocale): Pair<String?, String?> {
        // Remove known verb keywords from the beginning
        val verbKeywordsRu = setOf("добавь", "добавить", "удали", "удалить", "отметь", "сделано", "выполнено", "убери", "убрать")
        val verbKeywordsEn = setOf("add", "delete", "remove", "complete", "done", "mark", "check off", "tick off")
        val verbs = if (locale == ChatLocale.Ru) verbKeywordsRu else verbKeywordsEn

        var remainder = lower
        for (verb in verbs.sortedByDescending { it.length }) {
            if (remainder.startsWith(verb)) {
                remainder = remainder.removePrefix(verb).trim()
                break
            }
        }
        if (remainder.isBlank()) return Pair(null, null)

        // Leading-preposition pattern: "<prep> <hint> <item...>"
        //   «в апки тест» → hint="апки", item="тест"
        //   «in shopping milk bread» → hint="shopping", item="milk bread"
        // Falls through to middle-prep search below when remainder doesn't start with a preposition.
        val leadingPrepRu = listOf("в ", "к ", "для ", "на ", "по ")
        val leadingPrepEn = listOf("into ", "in ", "to ", "for ")
        val leadingPreps = if (locale == ChatLocale.Ru) leadingPrepRu else leadingPrepEn
        for (prep in leadingPreps.sortedByDescending { it.length }) {
            if (remainder.startsWith(prep)) {
                val afterPrep = remainder.removePrefix(prep).trim()
                if (afterPrep.isEmpty()) return Pair(null, null)
                val firstSpace = afterPrep.indexOf(' ')
                return if (firstSpace > 0) {
                    val hintCandidate = afterPrep.substring(0, firstSpace).trim().ifBlank { null }
                    val itemCandidate = afterPrep.substring(firstSpace + 1).trim().ifBlank { null }
                    // Generic-target detection: "в чеклист пункт молоко" / "in a checklist milk"
                    // → the "hint" is a bare generic word ("чеклист"/"checklist"), not a real list
                    // name. Drop it (so the caller offers a "which list?" choice) and strip any
                    // leading filler item-word ("пункт"/"item") off the item text.
                    if (isGenericTarget(hintCandidate, locale)) {
                        Pair(stripLeadingFiller(itemCandidate, locale), null)
                    } else {
                        Pair(itemCandidate, hintCandidate)
                    }
                } else {
                    // single word after prep → treat as hint only; user didn't name an item.
                    // A bare generic word ("в чеклист") is no real hint → null, null.
                    val single = afterPrep.trim().ifBlank { null }
                    if (isGenericTarget(single, locale)) Pair(null, null) else Pair(null, single)
                }
            }
        }

        // Middle-preposition pattern "<item...> <prep> <hint>"
        val hintPrepositionsEn = listOf(" in ", " to ", " for ", " into ")
        val hintPrepositionsRu = listOf(" в ", " к ", " для ", " на ", " по ")
        val prepositions = if (locale == ChatLocale.Ru) hintPrepositionsRu else hintPrepositionsEn

        for (prep in prepositions.sortedByDescending { it.length }) {
            val idx = remainder.lastIndexOf(prep)
            if (idx > 0) {
                val itemText = remainder.substring(0, idx).trim()
                val hint = remainder.substring(idx + prep.length).trim().ifBlank { null }
                if (itemText.isNotBlank()) {
                    // Generic-target detection: "add milk to a checklist" → hint="a checklist"
                    // is a bare generic word, not a real list. Drop it (→ "which list?" choice)
                    // and strip any leading filler item-word off the item text.
                    return if (isGenericTarget(hint, locale)) {
                        Pair(stripLeadingFiller(itemText, locale), null)
                    } else {
                        Pair(itemText, hint)
                    }
                }
            }
        }

        return Pair(remainder.trim(), null)
    }

    /**
     * True when [hint] is a bare GENERIC target word ("checklist"/"list" / "чеклист"/"список"),
     * not a real list name. Such a hint must be dropped so the caller offers a "which list?"
     * choice instead of trying to match a non-existent list literally named "checklist".
     *
     * Matching is EXACT after trimming a leading EN article ("a "/"an "/"the "): "shopping list"
     * is a real list name and must NOT count as generic — only the bare word "list"/"checklist".
     */
    private fun isGenericTarget(hint: String?, locale: ChatLocale): Boolean {
        val candidate = hint?.trim()?.lowercase()?.let { stripLeadingArticleEn(it, locale) } ?: return false
        val generics = if (locale == ChatLocale.Ru) {
            setOf("чеклист", "чек-лист", "список")
        } else {
            setOf("checklist", "list")
        }
        return candidate in generics
    }

    /**
     * Strips a leading EN article ("a "/"an "/"the ") while preserving the case of the rest.
     * Used for generic-target matching (lowercased input) and for create-with-items name parts
     * (case-preserved input like "A Trip List" → "Trip List"). RU has no articles.
     */
    private fun stripLeadingArticleEn(text: String, locale: ChatLocale): String {
        if (locale == ChatLocale.Ru) return text
        val lower = text.lowercase()
        for (article in listOf("the ", "an ", "a ")) {
            if (lower.startsWith(article)) return text.substring(article.length).trim()
        }
        return text
    }

    /**
     * Strips a leading FILLER item-word ("пункт"/"item"/"task") off [itemText] — the noise word
     * a user adds when naming a generic target ("добавь в чеклист ПУНКТ молоко" → item "молоко").
     */
    private fun stripLeadingFiller(itemText: String?, locale: ChatLocale): String? {
        val text = itemText?.trim()?.ifBlank { null } ?: return null
        val fillers = if (locale == ChatLocale.Ru) {
            setOf("пункт", "пунктом", "задачу")
        } else {
            setOf("item", "task", "entry")
        }
        val firstSpace = text.indexOf(' ')
        val firstWord = if (firstSpace > 0) text.substring(0, firstSpace) else text
        return if (firstWord.lowercase() in fillers && firstSpace > 0) {
            text.substring(firstSpace + 1).trim().ifBlank { null }
        } else {
            text
        }
    }

    /**
     * True when an attach command's target [itemText] is a bare referential pronoun ("attach THIS")
     * or blank — i.e. it points at the attachment itself, not a named existing item. Such a command
     * means "turn this file into a checklist" → [ToolCall.CreateChecklistFromAttachment]. A real item
     * name ("attach this to milk") is NOT referential and stays an [ToolCall.AttachToItem].
     */
    private fun isReferentialAttachTarget(itemText: String, locale: ChatLocale): Boolean {
        val target = itemText.trim().lowercase()
        if (target.isBlank()) return true
        val referents = if (locale == ChatLocale.Ru) {
            setOf("это", "этого", "всё", "все", "их")
        } else {
            setOf("this", "that", "it", "these", "those")
        }
        return target in referents
    }

    private fun extractChecklistName(lower: String, locale: ChatLocale): String? {
        val prefixesRu = setOf("создай список ", "создай новый список ", "новый список ", "новый чеклист ", "создай чеклист ")
        val prefixesEn = setOf("create checklist ", "create a checklist ", "new checklist ", "create list ", "new list ")
        val prefixes = if (locale == ChatLocale.Ru) prefixesRu else prefixesEn

        for (prefix in prefixes.sortedByDescending { it.length }) {
            if (lower.startsWith(prefix)) {
                return lower.removePrefix(prefix).trim().ifBlank { null }
            }
        }
        // Fallback: return text after any keyword
        return lower.trim().ifBlank { null }
    }

    private fun extractPayloadAfterReminderKeyword(lower: String, locale: ChatLocale): String? {
        val prefixesRu = setOf("напомни мне ", "напомни ", "поставь напоминание ")
        val prefixesEn = setOf("remind me to ", "remind me ", "set a reminder for ", "set reminder for ", "set reminder ")
        val prefixes = if (locale == ChatLocale.Ru) prefixesRu else prefixesEn

        for (prefix in prefixes.sortedByDescending { it.length }) {
            if (lower.startsWith(prefix)) {
                return lower.removePrefix(prefix).trim().ifBlank { null }
            }
        }
        return lower.trim().ifBlank { null }
    }

    /**
     * Extracts the query term from a "find X" / "найди X" command.
     */
    private fun extractQuery(text: String): String {
        val lower = text.trim().lowercase()
        val prefixesRu = listOf("найди ", "найти ", "поищи ")
        val prefixesEn = listOf("find ", "search for ", "look for ", "show me ")
        val prefixes = prefixesRu + prefixesEn
        for (prefix in prefixes.sortedByDescending { it.length }) {
            if (lower.startsWith(prefix)) {
                return lower.removePrefix(prefix).trim()
            }
        }
        return text.trim()
    }

    // ─── State helpers ────────────────────────────────────────────────────────

    private fun addAssistantMessage(
        content: String,
        linkedChecklistId: Long? = null,
        askAiForText: String? = null,
        retryText: String? = null,
        routedLayer: RoutingLayer? = null,
    ) {
        val msg = ChatMessage(
            id = generateId(),
            role = ChatRole.Assistant,
            content = content,
            timestamp = nowMillis(),
            costCredits = 0,
            // routedLayer is the tier that produced this reply. Persisted to Room like any other
            // column, so thumb_up / thumb_down keep reporting the right layer after a restart.
            // Null only where the layer is genuinely indeterminate (see emitTransportError).
            routedLayer = routedLayer,
            linkedChecklistId = linkedChecklistId,
            // askAiForText is transient: NOT persisted to Room (toEntry() ignores it).
            // The "Ask AI" button disappears on app restart — intentional to avoid migration.
            askAiForText = askAiForText,
            // Same deal for the Retry handle: transient, so a restart (which loses the failed turn) doesn't
            // leave a button that would retry nothing.
            retryText = retryText,
        )
        updateMessages { it + msg }
        // Persist every assistant message regardless of routing layer.
        // NonCancellable so a fast back-nav between updateMessages() and append()
        // doesn't strand the message in state without a Room row.
        viewModelScope.launch {
            withContext(NonCancellable) {
                runCatching { chatHistoryRepository.append(msg) }
                    .onFailure { e -> logger.error(TAG, "addAssistantMessage: persist failed — ${e.message}", e) }
            }
        }
    }

    /**
     * Emits a recoverable-error assistant reply for an *unexpected* failure caught in a runCatching
     * onFailure (F1). The typed connectivity kinds (offline / service) come from the agent loop's
     * own [AgentStepResult]; here all we have is a [Throwable], so we can only tell a coroutine
     * timeout apart from the rest — and even the fallback no longer blames the AI (the neutral
     * "Something went wrong" of chat_generic_error). Both carry a Retry button re-sending [retryText].
     *
     * Keys are emitted as literals inside the [ChatScreenSideEffect.ShowAssistantMessage] calls so
     * ChatMessageKeyResolutionTest can still see them and enforce both surface maps carry them.
     *
     * @param routedLayer The tier that was running when the throwable escaped. The agent call-sites
     *   pass [RoutingLayer.FullChat]; the send-pipeline catch-all passes null — a truly unexpected
     *   exception there could have died in classify, dispatch or the agent, so no single tier is honest.
     */
    private suspend fun emitTransportError(e: Throwable, retryText: String?, routedLayer: RoutingLayer?) {
        if (e is TimeoutCancellationException) {
            _sideEffect.emit(ChatScreenSideEffect.ShowAssistantMessage("chat_error_timeout", retryText = retryText, routedLayer = routedLayer))
        } else {
            _sideEffect.emit(ChatScreenSideEffect.ShowAssistantMessage("chat_generic_error", retryText = retryText, routedLayer = routedLayer))
        }
    }

    /**
     * Handles the "Ask AI" fallback button tap on an Unknown-intent response.
     *
     * Escalates [text] (the original user input that produced the Unknown response) to
     * Layer 3 via [runAgentTurn]. This is an explicit user opt-in — credits are only
     * spent when the user taps the button, never automatically on Unknown classification.
     *
     * The user message is NOT re-added (it already exists in history from [handleSend]).
     * We set [isProcessing] to match the UX of any other Layer 3 call.
     */
    private fun handleAskAiFallback(text: String) {
        // The "Ask AI" button lives on an Unknown bubble in the HISTORY, so it stays tappable
        // while a later turn runs or waits on its plan card — same one-turn-at-a-time gate as Send.
        if (!admitNewTurn(source = "ask_ai")) return
        val turn = beginTurn()
        _screenState.value = _screenState.value.copy(isProcessing = true)
        viewModelScope.launch {
            runCatching {
                val locale = localeProvider.current()
                // Text is already in chat history from handleSend.
                // Always routed through the stateless agent loop (chat_agent CF).
                runAgentTurn(text, locale, turn)
            }.onFailure { e ->
                logger.error(TAG, "handleAskAiFallback failed", e)
                if (isStopped(turn)) return@launch
                emitTransportError(e, retryText = text, routedLayer = RoutingLayer.FullChat)
                _screenState.value = _screenState.value.copy(isProcessing = false)
            }
        }
    }

    // ─── Stop ─────────────────────────────────────────────────────────────────

    /**
     * Stops WAITING for the answer: the server cannot be interrupted, so the turn it already started is
     * billed once and its late answer is dropped (see [activeTurn]). The user's message stays.
     */
    private fun stopAnswer() {
        if (!_screenState.value.isProcessing) {
            logger.info(TAG, "stop ignored: no turn in flight")
            return
        }
        activeTurn++
        trackResponseReceived(routedLayer = null, outcome = OUTCOME_STOPPED)
        _screenState.value = _screenState.value.copy(isProcessing = false)
    }

    /**
     * A tool call was already running when the user tapped Stop. What it changed stays, so say what it
     * was and offer Undo, unless a newer turn or question owns the screen by now.
     */
    private suspend fun reportAppliedAfterStop(outcomes: List<DispatchOutcome>, layer: RoutingLayer) {
        val done = outcomes.filterIsInstance<DispatchOutcome.Success>()
        done.forEach { handleOutcomeInline(it, routedLayer = layer) }
        val undo = done.lastOrNull { it.undo != null }?.undo ?: return
        offerUndoIfIdle(undo, layer)
    }

    private suspend fun offerUndoIfIdle(undo: UndoHandle, layer: RoutingLayer, includeMove: Boolean = true) {
        val state = _screenState.value
        if (state.isProcessing || state.pendingChoice?.isPostAction == false) return
        _choiceSourceLayer = layer
        showReversibleChips(undo, includeMove = includeMove)
    }

    // ─── A task without the AI ────────────────────────────────────────────────

    /**
     * Keeps the draft card in step with the field. The text part is immediate; the date is parsed after
     * a pause, like Smart-Add in the capture dock, and a date already found survives further typing.
     */
    private fun refreshTaskSuggestion(input: String) {
        suggestionJob?.cancel()
        if (input.isBlank()) draftDateDismissed = false
        val capture = taskCapture
        if (capture == null || !isTaskLike(input)) {
            _screenState.value = _screenState.value.copy(taskSuggestion = null)
            return
        }
        val kept = _screenState.value.taskSuggestion?.date?.takeIf { !draftDateDismissed && it.isStillIn(input) }
        _screenState.value = _screenState.value.copy(taskSuggestion = chatTaskSuggestion(input, kept))
        if (draftDateDismissed) return
        suggestionJob = viewModelScope.launch {
            delay(SMART_ADD_DEBOUNCE_MS)
            val date = capture.dateIn(input)
            _screenState.update { state ->
                if (state.inputText == input) state.copy(taskSuggestion = chatTaskSuggestion(input, date)) else state
            }
        }
    }

    private fun addDraftAsTask() {
        val input = _screenState.value.inputText
        val capture = taskCapture
        if (capture == null || _screenState.value.visibleTaskSuggestion == null) {
            logger.warning(TAG, "add draft as task ignored: no suggestion on screen")
            return
        }
        // Parsed again here: the tap may land inside the debounce.
        val date = if (draftDateDismissed) null else capture.dateIn(input)
        addTask(chatTaskSuggestion(input, date)) {
            // Only what was added is cleared: the user may already be typing the next one.
            if (_screenState.value.inputText == input) {
                draftDateDismissed = false
                _screenState.value = _screenState.value.copy(inputText = "", taskSuggestion = null)
            }
        }
    }

    /** "Save as a task" under a failed answer: the question goes to the Inbox, no network needed. */
    private fun saveFailedMessageAsTask(messageId: String) {
        val text = _screenState.value.messages.firstOrNull { it.id == messageId }?.retryText
        val input = text?.lines()?.joinToString(" ") { it.trim() }?.trim()
        if (input.isNullOrEmpty()) {
            logger.warning(TAG, "save as task ignored: message $messageId has no text to save")
            return
        }
        // No date here: there is no card to show it on first, and a reminder nobody saw is a surprise.
        addTask(chatTaskSuggestion(input, date = null)) {
            // Saved: the same buttons again would only make a duplicate.
            updateMessage(messageId) { it.copy(retryText = null) }
        }
    }

    /**
     * Adds [task] to the Inbox through the same tools the agent uses, but without the agent: no request
     * and no credits. Every end has a visible answer: the reply with Undo, or an error.
     */
    private fun addTask(task: ChatTaskSuggestion, onAdded: () -> Unit) {
        if (isAddingTask) {
            logger.info(TAG, "add task ignored: the previous one is still being written")
            return
        }
        isAddingTask = true
        viewModelScope.launch {
            runCatching {
                val inboxName = getString(Res.string.inbox_checklist_name)
                val inboxId = checkNotNull(checkNotNull(taskCapture) { "no task capture" }.ensureInbox(inboxName)) { "no Inbox" }
                val added = toolCallDispatcher.dispatch(
                    ToolCall.AddItem(checklistHint = inboxName, itemText = task.text, checklistId = inboxId),
                )
                if (added !is DispatchOutcome.Success) {
                    handleOutcomeInline(added)
                    return@runCatching
                }
                onAdded()
                _screenState.value.pendingChoice?.takeIf { it.isPostAction }?.let { clearChoice() }
                handleOutcomeInline(added, routedLayer = RoutingLayer.Local)
                val at = task.date?.at
                trackTaskAdded(at)
                if (at != null) {
                    val reminder = toolCallDispatcher.dispatch(
                        ToolCall.SetItemReminder(
                            checklistHint = inboxName,
                            itemText = task.text,
                            at = at,
                            checklistId = inboxId,
                            fillItemId = (added.undo as? UndoHandle.AddedItem)?.fillItemId,
                        ),
                    )
                    handleOutcomeInline(reminder, routedLayer = RoutingLayer.Local)
                }
                // A move re-adds the text without its date, so a dated task offers Undo only.
                added.undo?.let { offerUndoIfIdle(it, RoutingLayer.Local, includeMove = at == null) }
            }.onFailure { e ->
                logger.error(TAG, "addTask failed — ${e.message}", e)
                _sideEffect.emit(ChatScreenSideEffect.ShowSnackbar("chat_generic_error"))
            }
            isAddingTask = false
        }
    }

    private fun trackTaskAdded(dueAt: Long?) {
        analytics.event(
            AnalyticsEvents.Inbox.QUICK_ADDED,
            buildMap {
                put(AnalyticsParams.SOURCE, "chat")
                put(AnalyticsParams.HAS_DUE_DATE, (dueAt != null).toString())
                put(
                    AnalyticsParams.DATE_INPUT_METHOD,
                    (if (dueAt != null) DateInputMethod.PARSED_FROM_TEXT else DateInputMethod.NONE).wire,
                )
                dueAt?.let {
                    val tz = TimeZone.currentSystemDefault()
                    val today = Clock.System.now().toLocalDateTime(tz).date.toEpochDays()
                    val due = Instant.fromEpochMilliseconds(it).toLocalDateTime(tz).date.toEpochDays()
                    put(AnalyticsParams.DUE_DATE_OFFSET_DAYS, (due - today).toInt())
                }
            },
        )
    }

    private fun updateMessages(transform: (List<ChatMessage>) -> List<ChatMessage>) {
        _screenState.value = _screenState.value.copy(
            messages = transform(_screenState.value.messages)
        )
    }

    private fun updateMessage(id: String, transform: (ChatMessage) -> ChatMessage) {
        _screenState.value = _screenState.value.copy(
            messages = _screenState.value.messages.map { if (it.id == id) transform(it) else it }
        )
    }

    // ─── Utilities ────────────────────────────────────────────────────────────

    private fun nowMillis(): Long = kotlin.time.Clock.System.now().toEpochMilliseconds()

    private fun generateId(): String = "${nowMillis()}_${Random.nextInt(0, 100_000)}"

    /**
     * A fresh idempotency key for one agent turn. Random per invocation → each real turn bills;
     * captured in a local val and reused across the turn's rounds → a transport retry cannot
     * double-charge the server's reservation. Uuid.random() matches the id idiom used elsewhere
     * (analyze's newRequestId, cloudId generation).
     */
    @OptIn(ExperimentalUuidApi::class)
    private fun newTurnRequestId(): String = Uuid.random().toString()

    private companion object {
        const val TAG = "ChatViewModel"

        /**
         * `outcome` for a turn the server REFUSED for lack of credits (HTTP 402).
         *
         * Not new vocabulary: the voice path already reports exactly this string on the same
         * condition ([TranscriptionOutcome.InsufficientCredits]). Reporting "answer" instead —
         * as the classify path did until 2026-07-16 — hides every paywall-worthy refusal inside
         * the success bucket.
         */
        const val OUTCOME_INSUFFICIENT_CREDITS = "insufficient_credits"

        /**
         * `outcome` for a turn the server REFUSED as malformed or oversized (HTTP 400).
         *
         * Its own bucket for the same reason as the one above: folded into "error" it sits beside
         * genuine outages, and the difference is what a reader needs — an outage is the server's
         * problem and passes, a rejection is the payload's and repeats until the client or the
         * user changes something. The 2026-08-18 healthcheck could only find these turns by
         * eyeballing HTTP `requestSize` in the Cloud Function logs; this dimension is what makes
         * them countable from the client side.
         */
        const val OUTCOME_INPUT_REJECTED = "input_rejected"

        /**
         * `outcome` values of a turn the server ANSWERED (and so charged) — the ones that release
         * the refusal latch. Errors, input rejections and refusals do not.
         */
        val ANSWERED_OUTCOMES = setOf("answer", "preview", "action", "options")

        /** `outcome` of a turn the user stopped waiting for. */
        const val OUTCOME_STOPPED = "stopped"

        /** The same pause as Smart-Add in the capture dock. */
        const val SMART_ADD_DEBOUNCE_MS = 200L

        /** `reason` of `ai_chat_out_of_credits_banner_shown`. */
        const val BANNER_REASON_OPEN = "open"
        const val BANNER_REASON_REFUSAL = "refusal"
        const val BANNER_REASON_BALANCE = "balance"
        // Stable chip ids for the AiChoiceResponse block.
        const val CHOICE_EXECUTE = "execute"
        const val CHOICE_EXECUTE_ALL = "execute_all"
        const val CHOICE_EDIT = "edit"
        const val CHOICE_ESCAPE = "escape"
        const val CHOICE_CANDIDATE_PREFIX = "candidate_"
        const val CHOICE_OPTION_PREFIX = "option_"
        // Post-action chips (D1 reversible path).
        const val CHOICE_UNDO = "undo"
        const val CHOICE_MOVE_TO_LIST = "move_to_list"
        const val CHOICE_MOVE_PREFIX = "move_"

        /**
         * Separator between a value and its meta ("Shopping • 12", "Fri 17 – Sat 18").
         *
         * U+2022 / U+2013 only. Skiko on wasmJs has no CSS-style font fallback: D1 shipped "→"
         * (U+2192) and it rendered as tofu on the web canvas while Android's Roboto fallback hid
         * it. Both glyphs below are proven on that canvas — do not swap in an unverified one.
         */
        const val META_SEPARATOR = "•"
        const val RANGE_DASH = "–"
        /**
         * Max tappable options shown in a choice block ("which list?" / ambiguous-match chips).
         * The adaptive FlowRow wraps to as many rows as needed, so 6 stays readable on a phone dock.
         */
        const val MAX_CHOICE_OPTIONS = 6
        /** Max messages to display from persisted history on screen open. */
        const val HISTORY_DISPLAY_LIMIT = 20
        /** Retries for the startup history seed when the DB driver isn't ready yet (wasmJs OPFS race). */
        const val HISTORY_LOAD_MAX_RETRIES = 5L
        /** Backoff between history-seed retries; ~5×400ms covers OPFS Web Worker warm-up. */
        const val HISTORY_LOAD_RETRY_DELAY_MS = 400L
        /** Max checklists to include in Layer 3 context summary. */
        const val CHECKLIST_SUMMARY_LIMIT = AgentChecklistsSummary.CHECKLIST_SUMMARY_LIMIT
        /**
         * Max recent items sent PER checklist in the Layer 3 context (the freshest tail of the list).
         * Small by design — the goal is "what did I add recently", not a full export.
         */
        const val RECENT_ITEMS_PER_CHECKLIST = AgentChecklistsSummary.RECENT_ITEMS_PER_CHECKLIST
        /**
         * Global cap on recent items sent across ALL checklists in one request. Bounds token cost
         * (and the amount of item text leaving the device) no matter how many lists the user has.
         */
        const val RECENT_ITEMS_TOTAL_BUDGET = AgentChecklistsSummary.RECENT_ITEMS_TOTAL_BUDGET
        /**
         * Rows of the screen snapshot (`context_screen`) sent per turn — same budgeting spirit as
         * [RECENT_ITEMS_TOTAL_BUDGET]. The server clamps again at 20; the client stays below it so
         * "showing N of M" is decided here, where the real total is known.
         */
        const val SCREEN_SNAPSHOT_MAX_ITEMS = 15
        /** Per-row text clamp for the screen snapshot — guards a pasted wall of text. */
        const val SCREEN_SNAPSHOT_MAX_TEXT = 80
        /** Free-tier attachment limit per chat message (mirrors item-attachments FREE_LIMIT = 3). */
        const val MAX_ATTACHMENTS_FREE = 3
        /** Premium users: generous cap to prevent accidental runaway picks. */
        const val MAX_ATTACHMENTS_PREMIUM = 20
        /**
         * Maximum agent rounds per user turn.
         *
         * After 5 ToolCalls rounds without a Final, the loop emits a fallback message
         * and returns so the user can steer the conversation. This caps credits at
         * 5 × 3 = 15 credits per turn (first round costs 3; subsequent rounds cost 0
         * because the transcript already has tool turns — the CF only charges on the
         * first round without a tool turn).
         */
        const val AGENT_MAX_ROUNDS = 5

        /**
         * Turns of agent tool-rounds kept on disk (Stage 3). Far deeper than the send window
         * ([AgentTranscriptWindow.MAX_TURNS] = 6) — persistence is a cheap local table, so the
         * memory can be deep even though only the newest few turns ride each request. Bounds
         * the table so it cannot grow without limit over the life of the install.
         */
        const val PERSISTED_TURNS_LIMIT = 40
    }
}

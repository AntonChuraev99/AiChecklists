package com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.chat_voice_too_short
import aichecklists.core.designsystem.generated.resources.inbox_checklist_name
import aichecklists.core.designsystem.generated.resources.inbox_reminder_time_in_past
import aichecklists.core.designsystem.generated.resources.onboarding_first_task_save_error
import aichecklists.core.designsystem.generated.resources.onboarding_sign_in_offline
import aichecklists.core.designsystem.generated.resources.onboarding_signed_in_lists_coming
import aichecklists.core.designsystem.generated.resources.onboarding_signed_in_no_lists
import aichecklists.core.designsystem.generated.resources.onboarding_welcome_default_checklist_name
import aichecklists.core.designsystem.generated.resources.sign_in_no_account
import aichecklists.core.designsystem.generated.resources.sign_in_unavailable
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.antonchuraev.homesearchchecklist.core.common.api.ActivationCoordinator
import com.antonchuraev.homesearchchecklist.core.common.api.AiEntryDestination
import com.antonchuraev.homesearchchecklist.core.common.api.AiEntrySource
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyzeInputKind
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AppViewModel
import com.antonchuraev.homesearchchecklist.core.common.api.ChecklistSource
import com.antonchuraev.homesearchchecklist.core.common.api.NavExperimentResolver
import com.antonchuraev.homesearchchecklist.core.common.api.NavVariant
import com.antonchuraev.homesearchchecklist.core.common.api.ONBOARDING_FLOW_VERSION
import com.antonchuraev.homesearchchecklist.core.datastore.api.CaptureHandoffRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.FirstInputPrompt
import com.antonchuraev.homesearchchecklist.core.datastore.api.KeptDraft
import com.antonchuraev.homesearchchecklist.core.common.api.ReminderTarget
import com.antonchuraev.homesearchchecklist.core.common.api.TaskReminderQuestion
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavRoute
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavigator
import com.antonchuraev.homesearchchecklist.core.navigation.api.ShellLaunch
import com.antonchuraev.homesearchchecklist.core.navigation.api.ShellLaunchRequests
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.TranscriptionOutcome
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.AiFailureReason
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.dates.ItemDates
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.AnalyzeInputData
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.repository.AnalyzeRepository
import com.antonchuraev.homesearchchecklist.feature.analyze.presentation.AnalyzeEventParams
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.NEW_CHECKLIST_SEPARATE_COMPLETED
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.weekdayForNewTask
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.SmartDateParser
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder.ReminderCoordinator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.EnsureInboxUseCase
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureTranscriber
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.DraftDueController
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.DraftDueIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.DraftDueOutcome
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.TaskDraft
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.chipsToWire
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.dateInputMethod
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.dueDateOffsetDays
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.observeDraftTextForSmartAdd
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.resolveDueOutcome
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.titleWithoutDate
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.withChipsFromWire
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.withCustomReminder
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.withImportantToggled
import com.antonchuraev.homesearchchecklist.feature.user.domain.usecase.CompleteOnboardingUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * The `ai_welcome` onboarding: the person's first task, or one screen per other start (Write / Attach / Talk).
 *
 * The first screen and the example: docs/designs/onboarding-best-2026-12-26/SPEC.md §3. The branches:
 * docs/designs/onboarding-steps-2026-11-17/FEATURE_SPEC.md (matrix §2–3,
 * voice §4, hand-offs §5, latches §6, analytics §7), which keeps the finish branches and invariants
 * (I1–I8) of docs/designs/onboarding-refresh-2026-11-04/FEATURE_SPEC.md §4; they are referenced below.
 *
 * Activity-scoped (Nav3 has no ViewModel entry decorator here), so every once-per-lifetime promise is
 * latched in [SavedStateHandle] and survives process death too.
 */
@Suppress("LongParameterList", "TooManyFunctions")
class WelcomeOnboardingViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val navigator: AppNavigator,
    private val completeOnboardingUseCase: CompleteOnboardingUseCase,
    private val checklistRepository: ChecklistRepository,
    private val analyzeRepository: AnalyzeRepository,
    private val activationCoordinator: ActivationCoordinator,
    private val analyticsTracker: AnalyticsTracker,
    private val logger: AppLogger,
    // The first task goes to the v2 shell's system Inbox; the classic (v1) shell never shows one.
    private val navExperimentResolver: NavExperimentResolver,
    private val ensureInbox: EnsureInboxUseCase,
    // Chat dock and voice call live in App.kt, not behind a route (FEATURE_SPEC §5.1).
    private val shellLaunchRequests: ShellLaunchRequests,
    // Voice dictation of every task field: the chat's transcription (§4 voice).
    private val voiceTranscriber: CaptureTranscriber,
    // The text Skip and sign-in hand to the Inbox field, and whether that field opens by itself once.
    private val captureHandoff: CaptureHandoffRepository,
    private val reminderCoordinator: ReminderCoordinator,
    private val dateParser: SmartDateParser,
    private val account: OnboardingAccount,
    // "When should I remind you?" about the first task; the Inbox shows it. Null = nobody asks.
    private val reminderQuestion: TaskReminderQuestion? = null,
    // Dates named by the items of a list the AI makes here. Null = they stay in the text.
    private val itemDates: ItemDates? = null,
    // What the questions after the first task need. Null = the platform has no notifications: the Inbox opens at once.
    pathPorts: OnboardingPathPorts? = null,
    aiBreakdowns: Flow<AiBreakdowns> = flowOf(AiBreakdowns.Unknown),
    // Same expression as the Ask-pill call button, computed in App.kt (§5.4).
    isCallAvailable: Boolean = false,
    private val isDebugBuild: Boolean = false,
    // Defaults to the production Compose Resources `getString`; overridden in tests where that
    // path is not resolvable on the JVM host (see [WelcomeStringResolver]).
    private val stringResolver: WelcomeStringResolver = WelcomeStringResolver { getString(it) },
    private val slowGenerationAfter: Duration = SLOW_GENERATION_AFTER,
    private val now: () -> Instant = { Clock.System.now() },
    private val timeZone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) : AppViewModel<OnboardingUiState, OnboardingIntent, OnboardingSideEffect>() {

    /** The one text of every field here, with the time and star the first screen puts on it. */
    private val _draft = MutableStateFlow(restoredDraft())

    private val _screenState = MutableStateFlow(
        OnboardingUiState(
            step = savedStateHandle.get<String>(KEY_STEP)
                ?.let { saved -> OnboardingStep.entries.firstOrNull { it.name == saved } }
                ?: OnboardingStep.FirstTask,
            inputText = _draft.value.text,
            draft = _draft.value,
            example = savedStateHandle.get<String>(KEY_EXAMPLE)
                ?.let { saved -> OnboardingExample.entries.firstOrNull { it.key == saved } },
            isExampleRead = savedStateHandle.get<Boolean>(KEY_EXAMPLE_READ) == true,
            isCallAvailable = isCallAvailable,
        ),
    )
    override val screenState: StateFlow<OnboardingUiState> = _screenState.asStateFlow()

    private val dueController = DraftDueController(
        scope = viewModelScope,
        logger = logger,
        tag = TAG,
        draft = _draft,
        // No reminder exists before the first task, so the free limit cannot be reached here.
        limits = { null },
        countActiveReminders = { 0 },
        onUpgradeClick = { logger.warning(TAG, "upgrade asked for on the first task, where nothing is locked") },
        onMessage = ::showMessage,
        now = now,
        timeZone = timeZone,
    )

    // The base AppViewModel has no SideEffect channel (see its `todo add side effect`), so expose a
    // local one — the project convention (MainScreenViewModel, ChatViewModel).
    private val _sideEffect = MutableSharedFlow<OnboardingSideEffect>(extraBufferCapacity = 16)
    val sideEffect: Flow<OnboardingSideEffect> = _sideEffect.asSharedFlow()

    private var slowGenerationJob: Job? = null
    private var isCompleted = false

    /** The questions after the first task. */
    private val path: OnboardingPathController? = pathPorts?.let { ports ->
        OnboardingPathController(
            scope = viewModelScope,
            saved = savedStateHandle,
            state = _screenState,
            host = object : PathHost {
                override fun showStep(step: OnboardingStep, completed: OnboardingStep?) {
                    if (completed != null) trackStepCompleted(completed, hasTime = pathHasTime.takeIf { completed == OnboardingStep.FirstTask })
                    setStep(step)
                }
                override fun showMessage(text: StringResource) = this@WelcomeOnboardingViewModel.showMessage(text)
                override fun track(name: String, params: Map<String, Any>) = this@WelcomeOnboardingViewModel.track(name, params)
                override suspend fun onPathEnd(end: PathEnd) = leavePath(end)
            },
            ports = ports,
            repository = checklistRepository,
            coordinator = reminderCoordinator,
            question = reminderQuestion,
            activation = activationCoordinator,
            analytics = if (isDebugBuild) SilentTracker(analyticsTracker) else analyticsTracker,
            logger = logger,
            now = now,
            zone = timeZone,
        )
    }

    private val pathHasTime: Boolean get() = _screenState.value.path?.task?.dueAt != null

    /** The account signed in to while the questions were on screen brought this many lists. */
    private var listsOnTheWay: Int? = null

    /** The app was opened by a link meanwhile: the list on screen is that one, and it has ended onboarding. */
    private val isEndedElsewhere: Boolean
        get() = navigator.backStack.isNotEmpty() && navigator.backStack.none { it is AppNavRoute.WelcomeOnboarding }

    init {
        if (_screenState.value.step.isPath) restorePath()
        viewModelScope.launch { _draft.collect(::publishDraft) }
        viewModelScope.launch { dueController.state.collect { due -> _screenState.update { it.copy(due = due) } } }
        viewModelScope.launch { aiBreakdowns.collect { left -> _screenState.update { it.copy(aiBreakdowns = left) } } }
        viewModelScope.observeDraftTextForSmartAdd(
            draft = _draft,
            parser = dateParser,
            now = { now().toEpochMilliseconds() },
            timeZone = timeZone,
        )
        viewModelScope.launch { keepTextWhenEndedElsewhere() }
        val restored = savedStateHandle.get<Boolean>(KEY_STARTED_TRACKED) == true
        if (!restored) {
            track(AnalyticsEvents.Onboarding.STARTED)
            savedStateHandle[KEY_STARTED_TRACKED] = true
            trackStepViewed(_screenState.value.step)
        }
        // Every init, for diagnostics (tells process-death restores apart).
        track(AnalyticsEvents.Onboarding.VM_CREATED, mapOf("is_restored" to restored.toString()))
    }

    override fun onIntent(intent: OnboardingIntent) {
        when (intent) {
            // Always allowed, even while busy (I1): typing and the end
            // of a mic press (it arrives while phase == Recording, by construction). The first screen's
            // Skip answers while words are being recognised.
            is OnboardingIntent.OnInputChanged -> handleInputChanged(intent.text)
            OnboardingIntent.OnVoicePressReleasedBeforeStart -> handlePressReleasedBeforeStart()
            is OnboardingIntent.OnVoiceRecordingStopped ->
                handleVoiceStopped(intent.recordingPath, intent.mimeType, intent.stop)
            else -> if (intent == OnboardingIntent.OnSkip && isRecognisingFirstTask()) {
                skipWithRecognisedWords()
            } else if (_screenState.value.isBusy) {
                // The visible feedback is the loader / disabled controls already on screen.
                logger.info(TAG, "ignored $intent while ${_screenState.value.phase}")
            } else {
                handleAction(intent)
            }
        }
    }

    private fun handleAction(intent: OnboardingIntent) {
        when (intent) {
            OnboardingIntent.OnFirstTaskSend -> handleFirstTask()
            is OnboardingIntent.OnExampleClick -> handleExample(intent.example)
            is OnboardingIntent.OnDue -> handleDue(intent.intent)
            OnboardingIntent.OnImportantToggle -> changeChips { it.withImportantToggled() }
            OnboardingIntent.OnSignInClick -> handleSignIn()
            OnboardingIntent.OnStartSheetOpen -> openStartSheet()
            OnboardingIntent.OnStartSheetDismiss -> _screenState.update { it.copy(isStartSheetOpen = false) }
            is OnboardingIntent.OnModeClick -> goToBranch(intent.mode, intent.source)
            OnboardingIntent.OnSplitClick -> handleSplit()
            is OnboardingIntent.OnSampleClick -> openExample(intent.origin)
            OnboardingIntent.OnExampleRead -> setExampleRead(true)
            is OnboardingIntent.OnExampleNext -> leaveExample(intent.next)
            OnboardingIntent.OnBack -> handleBack()
            OnboardingIntent.OnSkip -> handleSkip()
            OnboardingIntent.OnSendClick -> handleSend()
            is OnboardingIntent.OnOwnSourceClick -> handleOwnSource(intent.kind)
            is OnboardingIntent.OnStarterChipClick -> handleChip(intent.template)
            OnboardingIntent.OnSavePlainListClick -> handleSavePlainList()
            OnboardingIntent.OnChatClick -> handleChat()
            OnboardingIntent.OnCallClick -> handleCall()
            is OnboardingIntent.OnTalkStarterClick -> handleTalkStarter(intent.starter)
            OnboardingIntent.OnVoiceRecordingStarted -> handleVoiceStarted()
            is OnboardingIntent.OnPath -> path?.onIntent(intent.intent)
            is OnboardingIntent.OnInputChanged,
            OnboardingIntent.OnVoicePressReleasedBeforeStart,
            is OnboardingIntent.OnVoiceRecordingStopped,
            -> Unit // routed in onIntent
        }
    }

    // ── Steps ────────────────────────────────────────────────────────────────

    private fun openStartSheet() {
        if (_screenState.value.isStartSheetOpen) return
        track(AnalyticsEvents.Onboarding.START_SHEET_OPENED)
        _screenState.update { it.copy(isStartSheetOpen = true) }
    }

    private fun goToBranch(mode: OnboardingMode, source: OnboardingModeSource) {
        val from = _screenState.value.step
        if (from.index != OnboardingStep.FirstTask.index) {
            // Not a UX path: the ways to start belong to the first step, and the step changes synchronously.
            logger.info(TAG, "way to start $mode ignored: already on $from")
            return
        }
        trackStepCompleted(from)
        track(
            AnalyticsEvents.Onboarding.MODE_SELECTED,
            mapOf(AnalyticsParams.MODE to mode.wire, AnalyticsParams.SOURCE to source.wire),
        )
        _screenState.update { it.copy(isStartSheetOpen = false) }
        setStep(mode.step)
    }

    /** The text goes to Write, where a failure of the AI has its two ways on, and is sent from there. */
    private fun handleSplit() {
        val state = _screenState.value
        if (state.step != OnboardingStep.FirstTask || state.inputText.isBlank()) {
            // Not a UX path: the band stands over the first screen's text only.
            logger.info(TAG, "split ignored on ${state.step}")
            return
        }
        if (state.aiBreakdowns == AiBreakdowns.Left(0)) {
            viewModelScope.launch { _sideEffect.emit(OnboardingSideEffect.ShowSnackbar(OnboardingSnackbar.NO_CREDITS)) }
            return
        }
        goToBranch(OnboardingMode.Write, OnboardingModeSource.Band)
        handleSend()
    }

    // ── Example: shown, never saved ──────────────────────────────────────────

    private fun openExample(origin: SampleOrigin) {
        track(AnalyticsEvents.Onboarding.SAMPLE_USED, mapOf(AnalyticsParams.ORIGIN to origin.wire))
        if (origin == SampleOrigin.AiError) trackFallback(FALLBACK_SAMPLE)
        setExampleRead(false)
        _screenState.update {
            it.copy(aiError = null, showEmptyInputHint = false, showVoiceTooShortHint = false, isStartSheetOpen = false)
        }
        setStep(OnboardingStep.Example)
    }

    private fun setExampleRead(read: Boolean) {
        _screenState.update { it.copy(isExampleRead = read) }
        savedStateHandle[KEY_EXAMPLE_READ] = read
    }

    private fun leaveExample(next: OnboardingExampleNext) {
        if (_screenState.value.step != OnboardingStep.Example) {
            // Not a UX path: a second tap while the example slides away.
            logger.info(TAG, "example choice $next ignored on ${_screenState.value.step}")
            return
        }
        track(AnalyticsEvents.Onboarding.SAMPLE_NEXT, mapOf(AnalyticsParams.CHOICE to next.wire))
        when (next) {
            OnboardingExampleNext.OwnPhoto -> goToBranch(OnboardingMode.Attach, OnboardingModeSource.Example)
            OnboardingExampleNext.Write -> {
                trackStepCompleted(OnboardingStep.Example)
                setStep(OnboardingStep.FirstTask)
            }
        }
    }

    private fun handleBack() {
        if (_screenState.value.step == OnboardingStep.FirstTask) {
            logger.info(TAG, "back on the first screen is not handled by the screen")
            return
        }
        if (_screenState.value.step.isPath) {
            path?.onBack()
            return
        }
        setStep(OnboardingStep.FirstTask)
        // I3: the error box belongs to Write; the hints belong to the composer they were shown on.
        // The text stays, it is one for every field.
        _screenState.update { it.copy(aiError = null, showEmptyInputHint = false, showVoiceTooShortHint = false) }
    }

    private fun setStep(step: OnboardingStep) {
        _screenState.update { it.copy(step = step) }
        savedStateHandle[KEY_STEP] = step.name
        trackStepViewed(step)
    }

    private fun handleInputChanged(text: String) {
        setText(text)
        _screenState.update { it.copy(showEmptyInputHint = false, showVoiceTooShortHint = false, aiError = null) }
    }

    // ── The draft ────────────────────────────────────────────────────────────

    /** Chips are not drawn over an empty field, so none may wait there for the next text. */
    private fun setText(text: String) {
        setExample(null)
        setDraft(if (text.isBlank()) TaskDraft(text = text) else _draft.value.copy(text = text))
    }

    private fun changeChips(change: (TaskDraft) -> TaskDraft) {
        setExample(null)
        setDraft(change(_draft.value))
    }

    /** On screen in the same call: a field that echoes its text a frame late loses characters. */
    private fun setDraft(draft: TaskDraft) {
        _draft.value = draft
        publishDraft(draft)
    }

    private fun publishDraft(draft: TaskDraft) {
        _screenState.update { it.copy(inputText = draft.text, draft = draft) }
        savedStateHandle[KEY_INPUT] = draft.text
        savedStateHandle[KEY_CHIPS] = draft.chipsToWire()
    }

    private fun setExample(example: OnboardingExample?) {
        _screenState.update { it.copy(example = example) }
        savedStateHandle[KEY_EXAMPLE] = example?.key
    }

    private fun restoredDraft(): TaskDraft {
        val draft = TaskDraft(text = savedStateHandle.get<String>(KEY_INPUT).orEmpty())
        val chips = savedStateHandle.get<String>(KEY_CHIPS) ?: return draft
        return draft.withChipsFromWire(chips, now(), timeZone()) ?: draft.also {
            logger.warning(TAG, "saved chips of the first task are unreadable, only its text is restored")
        }
    }

    private fun showMessage(text: StringResource) {
        viewModelScope.launch { _sideEffect.emit(OnboardingSideEffect.ShowMessage(text)) }
    }

    // ── First task (SPEC first-minutes §3) ───────────────────────────────────

    private fun handleExample(example: OnboardingExample) {
        if (!_screenState.value.canTakeExample) {
            // Not a UX path: the rows are disabled while the field holds the person's own words.
            logger.info(TAG, "example ${example.key} ignored: the field holds the person's own text")
            return
        }
        track(AnalyticsEvents.Onboarding.CHIP_TAPPED, mapOf(AnalyticsParams.KEY to example.key))
        viewModelScope.launch {
            val text = try {
                stringResolver.resolve(example.textRes)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG, "example ${example.key} text unresolvable: ${e.message}", e)
                _sideEffect.emit(OnboardingSideEffect.ShowSnackbar(ERROR_KEY))
                return@launch
            }
            dueController.reset()
            setDraft(example.toDraft(text, now(), timeZone()))
            setExample(example)
        }
    }

    private fun handleDue(intent: DraftDueIntent) {
        val chipsBefore = _draft.value.chipsToWire()
        dueController.onIntent(intent)
        publishDraft(_draft.value)
        // Opening the planner changes nothing yet; a different answer makes the task the person's own.
        if (_draft.value.chipsToWire() != chipsBefore) setExample(null)
    }

    private fun handleFirstTask() {
        val draft = _draft.value.copy(text = _draft.value.text.trim())
        if (draft.text.isEmpty()) {
            // Not a UX path: with an empty field the dock shows the mic, not Send.
            logger.info(TAG, "first task without a text: nothing to save")
            return
        }
        val at = now()
        val due = draft.resolveDueOutcome(at, timeZone())
        if (due.pickedTimeExpired) {
            // Leaving now would take the message away with the screen: say it here, while it can be fixed.
            logger.warning(TAG, "the time picked for the first task has passed: asking for another one")
            changeChips { it.withCustomReminder(null) }
            showMessage(Res.string.inbox_reminder_time_in_past)
            return
        }
        _screenState.update { it.copy(phase = OnboardingPhase.Creating(OnboardingSeed.FirstTask)) }
        viewModelScope.launch {
            // ensureResolved, not currentArm(): the latter reports the v2 default before the stored choice is read.
            val showsInbox = navExperimentResolver.ensureResolved() == NavVariant.V2
            val createdKey = "$CREATED_KEY_FIRST_TASK_PREFIX${draft.text}"
            var saved: SavedFirstTask? = null
            val listId = try {
                createdIdFor(createdKey) ?: insertFirstTask(draft, due, showsInbox).let {
                    rememberCreated(createdKey, it.listId)
                    trackTaskCreated(draft, due, at)
                    saved = it
                    it.listId
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG, "the first task was not saved: ${e.message}", e)
                _screenState.update { it.copy(phase = OnboardingPhase.Idle) }
                _sideEffect.emit(OnboardingSideEffect.ShowMessage(Res.string.onboarding_first_task_save_error))
                return@launch
            }
            // The Inbox shows the questions that were not asked here. The classic shell has no place for them.
            saved?.takeIf { showsInbox }?.let { task ->
                if (asksHere() && startPath(task)) return@launch
                askWhenToRemind(task)
            }
            finish(OnboardingSeed.FirstTask, checklistCreated = false, hasTime = due.dueAtMillis != null) {
                if (showsInbox) {
                    shellLaunchRequests.request(ShellLaunch.OpenInbox())
                    navigator.navigateToMainScreen(clearBackStack = true)
                } else {
                    navigator.navigateToChecklistDetail(listId, clearBackStack = true)
                }
            }
        }
    }

    /**
     * Template item and fill item in ONE write (rule `checklist-domain`), then the alarm. The Inbox of the
     * v2 shell; the classic one never shows it, so there the task opens a list of its own.
     */
    private suspend fun insertFirstTask(draft: TaskDraft, due: DraftDueOutcome, showsInbox: Boolean): SavedFirstTask {
        val listId = if (showsInbox) {
            // EnsureInboxUseCase logs its own failure; null = no Inbox to write into.
            ensureInbox(stringResolver.resolve(Res.string.inbox_checklist_name)) ?: error("Inbox could not be ensured")
        } else {
            checklistRepository.addChecklist(
                Checklist(
                    name = stringResolver.resolve(Res.string.onboarding_welcome_default_checklist_name),
                    items = emptyList(),
                    separateCompleted = NEW_CHECKLIST_SEPARATE_COMPLETED,
                ),
            )
        }
        val list = checklistRepository.getChecklistById(listId) ?: error("Checklist $listId not found")
        val fill = checklistRepository.getDefaultFillByChecklistId(listId).first()
            ?: error("No default fill for checklist $listId")

        // As in the Inbox: the row, the sample and the notification say the time beside the name.
        val title = if (due.dueAtMillis == null) draft.text else draft.titleWithoutDate(dateParser, now(), timeZone())
        val weekday = list.weekdayForNewTask()
        val priority = if (draft.important) 1 else 0
        val templateItem = ChecklistItem(text = title, weekday = weekday, priority = priority)
        val base = ChecklistFillItem(
            text = title,
            checked = false,
            note = null,
            weekday = weekday,
            priority = priority,
            templateItemId = templateItem.id,
        )
        val rule = due.repeatRule
        val minutes = due.repeatTimeOfDayMinutes
        val firstAt = due.repeatFirstTriggerAt
        val reminderAt = due.reminderAt
        val fillItem = when {
            rule != null && minutes != null && firstAt != null -> base.withRepeatRule(rule, minutes, firstAt)
            reminderAt != null -> base.withReminderAt(reminderAt)
            else -> base
        }
        checklistRepository.reorderItems(
            fill = fill.copy(items = fill.items + fillItem),
            checklist = list.copy(items = list.items + templateItem),
        )
        reminderCoordinator.armItem(listId, fill.id, fillItem.id, reminderAt = reminderAt, repeatAt = firstAt)
        return SavedFirstTask(
            listId = listId,
            target = ReminderTarget.Item(listId, fill.id, fillItem.id, title),
            dueAt = due.dueAtMillis,
            repeats = firstAt != null,
        )
    }

    private class SavedFirstTask(val listId: Long, val target: ReminderTarget.Item, val dueAt: Long?, val repeats: Boolean)

    /**
     * "When should I remind you?", and for a task with a time the system's notification dialog. Apart from the
     * save, so that a step between the two can ask later.
     */
    private suspend fun askWhenToRemind(saved: SavedFirstTask) {
        reminderQuestion?.onTaskSaved(saved.target, dueAt = saved.dueAt, repeats = saved.repeats)
    }

    // ── The questions after the first task (OnboardingPathController) ─────────

    /** Someone who has signed in knows the app, and a link has taken the person elsewhere: Home asks them. */
    private fun asksHere(): Boolean = path != null && !_screenState.value.isSignedIn && !isEndedElsewhere

    private suspend fun startPath(saved: SavedFirstTask): Boolean {
        // Whatever happens from here on, the task is there and its question is not lost: the time, or the permission for one.
        reminderQuestion?.onTaskHeld(saved.target)
        val canAskTime = saved.dueAt == null && hasReminderRoom()
        return startPath(PathTask(saved.target.text, saved.dueAt, saved.repeats), saved.target, canAskTime)
    }

    /** The list is written with its dates; only when it has any is there something to agree on. */
    private suspend fun startListPath(listId: Long, name: String): Boolean {
        if (!asksHere() || navExperimentResolver.ensureResolved() != NavVariant.V2) return false
        val dated = checklistRepository.getDefaultFillByChecklistId(listId).first()?.items.orEmpty()
            .filter { it.reminderAt != null }
            .sortedBy { it.reminderAt }
        val first = dated.firstOrNull() ?: return false
        val task = PathTask(first.text, first.reminderAt, list = PathList(listId, name, dated.size))
        return startPath(task, item = null, canAskTime = false)
    }

    private suspend fun startPath(task: PathTask, item: ReminderTarget.Item?, canAskTime: Boolean): Boolean = try {
        val started = path?.start(task, item, canAskTime) == true
        if (started) {
            // From now on a killed app opens on Home: the first task is what onboarding is for.
            completeOnboarding()
            _screenState.update { it.copy(phase = OnboardingPhase.Idle) }
        }
        started
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.error(TAG, "the questions after the first task did not start: ${e.message}", e)
        _screenState.update { it.copy(path = null) }
        false
    }

    /** Unreadable limits do not take the question away. */
    private suspend fun hasReminderRoom(): Boolean = try {
        itemDates?.room()?.left != 0
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.warning(TAG, "the reminder limit was not read, the question is asked: ${e.message}")
        true
    }

    private fun restorePath() {
        val restored = path?.restore()
        _screenState.update { if (restored == null) it.copy(step = OnboardingStep.FirstTask) else it.copy(path = restored) }
        if (restored == null) logger.warning(TAG, "the questions were not restored: back to the first screen") else path?.onRestored()
    }

    private suspend fun leavePath(end: PathEnd) {
        val list = end.task.list
        finish(
            seed = end.task.seed,
            checklistCreated = list != null,
            hasTime = end.task.dueAt != null,
            hasMorning = end.hasMorning,
            isStepDone = end.isStepDone,
        ) {
            if (list != null) {
                navigator.navigateToChecklistDetail(list.id, clearBackStack = true)
            } else {
                shellLaunchRequests.request(ShellLaunch.OpenInbox(signedInLists = listsOnTheWay))
                navigator.navigateToMainScreen(clearBackStack = true)
            }
        }
    }

    // ── "I have an account" ──────────────────────────────────────────────────

    private fun handleSignIn() {
        if (_screenState.value.isSigningIn) return
        _screenState.update { it.copy(isSigningIn = true) }
        viewModelScope.launch {
            val result = try {
                account.signIn()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG, "sign-in from the first screen threw: ${e.message}", e)
                OnboardingSignIn.Failed
            }
            _screenState.update { it.copy(isSigningIn = false) }
            track(AnalyticsEvents.Onboarding.SIGNIN_RESULT, mapOf(AnalyticsParams.RESULT to result.wire))
            when (result) {
                is OnboardingSignIn.SignedIn -> if (result.lists > 0) leaveSignedIn(result.lists) else stay(Res.string.onboarding_signed_in_no_lists)
                OnboardingSignIn.ListsOnTheWay -> stay(Res.string.onboarding_signed_in_lists_coming)
                OnboardingSignIn.Cancelled -> logger.info(TAG, "sign-in cancelled: the first screen stays as it was")
                OnboardingSignIn.Offline -> showMessage(Res.string.onboarding_sign_in_offline)
                OnboardingSignIn.NoAccountOnDevice -> showMessage(Res.string.sign_in_no_account)
                OnboardingSignIn.Failed -> showMessage(Res.string.sign_in_unavailable)
            }
        }
    }

    private fun stay(message: StringResource) {
        _screenState.update { it.copy(isSignedIn = true) }
        showMessage(message)
    }

    /** Waits for what the person is doing here (a dictation, a list being made); if that ends onboarding, it has won. */
    private suspend fun leaveSignedIn(lists: Int) {
        val free = _screenState.first { !it.isBusy || it.phase is OnboardingPhase.Leaving }
        if (free.isBusy) {
            logger.info(TAG, "signed in with $lists lists after onboarding was finished another way")
            return
        }
        if (free.step.isPath) {
            // In the middle of a question: the lists are there when it ends.
            listsOnTheWay = lists
            _screenState.update { it.copy(isSignedIn = true) }
            return
        }
        leaveToMain(OnboardingSeed.SignIn) { kept ->
            if (kept == null) {
                ShellLaunch.OpenInbox(signedInLists = lists)
            } else {
                ShellLaunch.OpenCapture(kept.text, kept.due, signedInLists = lists)
            }
        }
    }

    // ── §4 Voice dictation: hold → clip → transcribe → text in the field ─────────────

    private fun handleVoiceStarted() {
        val step = _screenState.value.step
        if (!step.hasComposer) {
            // Not a UX path: the mic exists only beside a field.
            logger.warning(TAG, "mic press on $step ignored: no composer there")
            return
        }
        _screenState.update {
            it.copy(phase = OnboardingPhase.Recording(step), showVoiceTooShortHint = false, showEmptyInputHint = false)
        }
    }

    private fun handlePressReleasedBeforeStart() {
        // UI only: the recording strip drops now; the press's terminal callback still comes later.
        if (_screenState.value.phase is OnboardingPhase.Recording) {
            _screenState.update { it.copy(phase = OnboardingPhase.Idle) }
        }
    }

    private fun handleVoiceStopped(recordingPath: String?, mimeType: String, stop: OnboardingVoiceStop?) {
        val state = _screenState.value
        val phase = state.phase
        if (phase !is OnboardingPhase.Recording && phase != OnboardingPhase.Idle) {
            // A recorder callback that outlived its press into a loader / Leaving: nothing to fill.
            logger.warning(TAG, "voice result ignored while $phase")
            return
        }
        val screen = (phase as? OnboardingPhase.Recording)?.screen ?: state.step
        if (recordingPath == null) {
            val reason = stop ?: OnboardingVoiceStop.UserCancelled
            trackVoice(screen, reason.wire)
            _screenState.update {
                it.copy(
                    phase = OnboardingPhase.Idle,
                    showVoiceTooShortHint = reason == OnboardingVoiceStop.TooShort && screen != OnboardingStep.FirstTask,
                )
            }
            // The first screen has no line under its field for the hint.
            if (reason == OnboardingVoiceStop.TooShort && screen == OnboardingStep.FirstTask) {
                showMessage(Res.string.chat_voice_too_short)
            }
            // Every reason answers: the strip disappearing is the answer to a cancel; the hint under
            // the composer to a too-short press; a snackbar to the rest (the field stays usable).
            val snackbar = when (reason) {
                OnboardingVoiceStop.UserCancelled, OnboardingVoiceStop.TooShort -> null
                OnboardingVoiceStop.PermissionDenied -> OnboardingSnackbar.MIC_DENIED
                OnboardingVoiceStop.PermissionJustGranted -> OnboardingSnackbar.MIC_HOLD_AGAIN
                OnboardingVoiceStop.RecorderError -> OnboardingSnackbar.RECORDING_FAILED
            }
            snackbar?.let { key -> viewModelScope.launch { _sideEffect.emit(OnboardingSideEffect.ShowSnackbar(key)) } }
            return
        }
        _screenState.update { it.copy(phase = OnboardingPhase.Transcribing(screen), showVoiceTooShortHint = false) }
        viewModelScope.launch {
            val outcome = try {
                voiceTranscriber.transcribe(recordingPath, mimeType)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG, "voice transcription threw: ${e.message}", e)
                TranscriptionOutcome.ServiceError
            }
            trackVoice(screen, transcriptionOutcomeWire(outcome))
            if (_screenState.value.phase != OnboardingPhase.Transcribing(screen)) {
                logger.info(TAG, "recognised words dropped: the person left without waiting for them")
                return@launch
            }
            val skipWaits = _screenState.value.isSkipPending
            if (outcome is TranscriptionOutcome.Success) {
                setText(appendTranscript(_screenState.value.inputText, outcome.transcript))
                _screenState.update {
                    it.copy(phase = OnboardingPhase.Idle, showEmptyInputHint = false, aiError = null, isSkipPending = false)
                }
                if (skipWaits) handleSkip()
            } else {
                // The repository logs the cause; the field keeps whatever was typed and stays editable.
                logger.warning(TAG, "voice transcription produced no text: $outcome")
                _screenState.update { it.copy(phase = OnboardingPhase.Idle, isSkipPending = false) }
                transcriptionFailureSnackbar(outcome)?.let { _sideEffect.emit(OnboardingSideEffect.ShowSnackbar(it)) }
            }
        }
    }

    // ── §4.2 Own file ────────────────────────────────────────────────────────

    private fun handleOwnSource(kind: AnalyzeInputKind) {
        val seed = OnboardingSeed.OwnFile(kind)
        send(
            AnalyticsEvents.AiEntry.TAPPED,
            mapOf(
                AnalyticsParams.DESTINATION to AiEntryDestination.ANALYZE.wire,
                AnalyticsParams.SOURCE to AiEntrySource.ONBOARDING.wire,
                AnalyticsParams.INPUT_TYPE to kind.wire,
            ),
        )
        _screenState.update { it.copy(phase = OnboardingPhase.Leaving(seed)) }
        viewModelScope.launch {
            finish(seed, checklistCreated = false, kept = keepText()) {
                // navigateToAnalyzeWithInput only PUSHES: from here it would leave [Onboarding, Analyze]
                // and back from Analyze would land on this screen, frozen in Leaving. Collapse onto the
                // shell's home first, so back from Analyze → Inbox (same shape as the detail exits).
                navigator.navigateToMainScreen(clearBackStack = true)
                navigator.navigateToAnalyzeWithInput(kind, AiEntrySource.ONBOARDING)
            }
        }
    }

    // ── §4.3 Typed → AI ──────────────────────────────────────────────────────

    private fun handleSend() {
        val prompt = _screenState.value.inputText.trim()
        if (prompt.isEmpty()) {
            // Feedback = the hint under the field (the UI focuses the field). Never an AI call.
            logger.info(TAG, "send with an empty field: showing the hint")
            _screenState.update { it.copy(showEmptyInputHint = true) }
            return
        }
        _screenState.update {
            it.copy(phase = OnboardingPhase.AiGenerating(prompt), aiError = null, showEmptyInputHint = false)
        }
        slowGenerationJob?.cancel()
        slowGenerationJob = viewModelScope.launch {
            delay(slowGenerationAfter)
            _screenState.update { s ->
                val phase = s.phase
                if (phase is OnboardingPhase.AiGenerating) s.copy(phase = phase.copy(isSlow = true)) else s
            }
        }
        viewModelScope.launch { generateFromText(prompt) }
    }

    private suspend fun generateFromText(prompt: String) {
        // I6: the same goal sent again after a process death reuses the list — no second AI call, no
        // credits. The latch is keyed by the prompt: after an edit, Send asks for a DIFFERENT list, and
        // reopening the one made from the old text would answer a question the user no longer asks.
        val createdKey = "$CREATED_KEY_TYPED_PREFIX$prompt"
        createdIdFor(createdKey)?.let { id ->
            finish(OnboardingSeed.Typed, checklistCreated = true) { navigator.navigateToChecklistDetail(id, clearBackStack = true) }
            return
        }
        val inputType = AnalyzeInputKind.RAW_TEXT.wire
        val source = AiEntrySource.ONBOARDING.wire
        // surface = onboarding: the analysis runs in place, not on the Analyze screen. CSAT skips exactly
        // this signature (an Analyze screen opened from onboarding has source = onboarding, no surface).
        val surface = AnalyticsEvents.Analyze.SURFACE_ONBOARDING
        send(AnalyticsEvents.Analyze.STARTED, AnalyzeEventParams.started(inputType, source, surface))
        try {
            // A throwing repository (not a Result.failure) still closes the started → failed pair.
            val analysis = try {
                analyzeRepository.analyzeData(AnalyzeInputData.RawText(prompt))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
            val result = analysis.getOrElse { e ->
                val reason = AiFailureReason.classify(e)
                send(AnalyticsEvents.Analyze.FAILED, AnalyzeEventParams.failed(inputType, source, reason, e, surface))
                failAi("AI generation failed: ${e.message}", e, reason)
                return
            }
            send(AnalyticsEvents.Analyze.COMPLETED, AnalyzeEventParams.completed(inputType, source, result, surface))

            // Prefer the AI-suggested name; the localized default when the server omitted it.
            val name = result.suggestedName?.takeIf { it.isNotBlank() }
                ?: stringResolver.resolve(Res.string.onboarding_welcome_default_checklist_name)
            val checklist = analyzeRepository.createChecklistFromResult(name, result).getOrElse { e ->
                // The analysis itself succeeded (ai_analyze_completed is out), so no ai_analyze_failed.
                failAi("AI checklist creation failed: ${e.message}", e, AiFailureReason.UNKNOWN)
                return
            }
            rememberCreated(createdKey, checklist.id)
            trackChecklistCreated(ChecklistSource.ONBOARDING_AI, checklist.items.size)
            // Before the list opens: the dates are there to be seen, and taken off, on its first frame.
            itemDates?.apply(checklist.id)
            if (startListPath(checklist.id, name)) {
                slowGenerationJob?.cancel()
                return
            }
            // We skip the Analyze preview, so reproduce its activation side effect (FIRST_AI_CHECKLIST_CREATED
            // + reminder opt-in soft-ask). The coordinator owns its own gating.
            activationCoordinator.onAiChecklistCreated(checklist.id)
            // Keep the loader up through navigation (resetting it would flash Try it for one frame).
            finish(OnboardingSeed.Typed, checklistCreated = true) {
                navigator.navigateToChecklistDetail(checklist.id, clearBackStack = true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failAi("AI first checklist flow failed: ${e.message}", e, AiFailureReason.classify(e))
        }
    }

    /** No snackbar: the box under the field is the feedback, and it offers two AI-free ways on. */
    private suspend fun failAi(context: String, e: Throwable, reason: AiFailureReason) {
        logger.error(TAG, context, e)
        slowGenerationJob?.cancel()
        val kind = resolveAiError(reason)
        _screenState.update { it.copy(phase = OnboardingPhase.Idle, aiError = kind) }
        track(
            AnalyticsEvents.Onboarding.AI_ERROR_SHOWN,
            mapOf(AnalyticsParams.KIND to kind.wire, AnalyticsParams.FAILURE_REASON to reason.wireValue),
        )
    }

    // ── §4.4 Chip / §4.9 Plain list ──────────────────────────────────────────

    private fun handleChip(template: WelcomeStarterTemplate) {
        track(AnalyticsEvents.Onboarding.CHIP_TAPPED, mapOf(AnalyticsParams.KEY to template.key))
        createLocalAndOpen(
            seed = OnboardingSeed.Chip,
            createdKey = "$CREATED_KEY_CHIP_PREFIX${template.key}",
            source = ChecklistSource.ONBOARDING_CHIP,
            name = { stringResolver.resolve(template.checklistNameRes) },
            items = { template.itemRes.map { stringResolver.resolve(it) } },
            keepsText = true,
        )
    }

    private fun handleSavePlainList() {
        val text = _screenState.value.inputText.trim()
        if (text.isEmpty()) {
            logger.info(TAG, "plain list with an empty field: showing the hint")
            _screenState.update { it.copy(showEmptyInputHint = true, aiError = null) }
            return
        }
        trackFallback(FALLBACK_PLAIN_LIST)
        val plain = plainListOf(text)
        createLocalAndOpen(
            seed = OnboardingSeed.PlainList,
            createdKey = "$CREATED_KEY_PLAIN_LIST_PREFIX$text",
            source = ChecklistSource.ONBOARDING_PLAIN,
            name = { plain.name ?: stringResolver.resolve(Res.string.onboarding_welcome_default_checklist_name) },
            items = { plain.items },
        )
    }

    /**
     * Local, AI-free create → detail. Failure: back to Idle with a snackbar; the error box (if any) stays.
     *
     * @param keepsText the list is not made of the typed text, which then waits for the Inbox field.
     */
    private fun createLocalAndOpen(
        seed: OnboardingSeed,
        createdKey: String,
        source: ChecklistSource,
        name: suspend () -> String,
        items: suspend () -> List<String>,
        keepsText: Boolean = false,
    ) {
        val errorBefore = _screenState.value.aiError
        _screenState.update { it.copy(phase = OnboardingPhase.Creating(seed), aiError = null, showEmptyInputHint = false) }
        viewModelScope.launch {
            val id = try {
                createOnce(createdKey, source) {
                    val checklistItems = items().map { ChecklistItem(text = it) }
                    checklistRepository.addChecklist(
                        Checklist(name = name(), items = checklistItems, separateCompleted = NEW_CHECKLIST_SEPARATE_COMPLETED),
                    ) to checklistItems.size
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failToIdle("onboarding ${seed.wire} create failed: ${e.message}", e, restoreAiError = errorBefore)
                return@launch
            }
            finish(seed, checklistCreated = true, kept = if (keepsText) keepText() else null) {
                navigator.navigateToChecklistDetail(id, clearBackStack = true)
            }
        }
    }

    // ── §4.5 Chat / §4.6 Call / §4.7 Skip ────────────────────────────────────

    /**
     * Talk send. The user pressed Send HERE, so the text is sent in the chat at once (owner decision
     * Q2, 2026-11-17) — through the chat's own send path, credits and all. Blank → an empty chat.
     */
    private fun handleChat() {
        val prefill = _screenState.value.inputText.trim().ifBlank { null }
        track(AnalyticsEvents.Onboarding.CHAT_TAPPED, mapOf(AnalyticsParams.PREFILLED to (prefill != null).toString()))
        leaveToMain(OnboardingSeed.Chat, keepsText = false) { ShellLaunch.OpenChat(prefill, autoSend = prefill != null) }
    }

    /** A Talk starter: its text, resolved in the UI language, is sent in the chat at once. */
    private fun handleTalkStarter(starter: OnboardingTalkStarter) {
        track(AnalyticsEvents.Onboarding.STARTER_TAPPED, mapOf(AnalyticsParams.KEY to starter.key))
        leaveToMain(OnboardingSeed.Chat) {
            val text = try {
                stringResolver.resolve(starter.textRes)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Still lands in the chat (the user asked for it), just without the starter's text.
                logger.error(TAG, "starter ${starter.key} text unresolvable, opening an empty chat: ${e.message}", e)
                null
            }
            ShellLaunch.OpenChat(text, autoSend = text != null)
        }
    }

    private fun handleCall() {
        if (!_screenState.value.isCallAvailable) {
            // Not a UX path: the button is not rendered when the call is unavailable.
            logger.warning(TAG, "call tapped while the call is unavailable: ignored")
            return
        }
        track(AnalyticsEvents.Onboarding.CALL_TAPPED)
        leaveToMain(OnboardingSeed.Call) { ShellLaunch.StartVoiceCall }
    }

    private fun isRecognisingFirstTask(): Boolean =
        _screenState.value.phase == OnboardingPhase.Transcribing(OnboardingStep.FirstTask)

    /**
     * Skip while words are being recognised: they belong to the text it hands over, so it waits for them
     * (they do not come: the reason is said and the person stays). A second tap does not wait any more.
     */
    private fun skipWithRecognisedWords() {
        if (!_screenState.value.isSkipPending) {
            _screenState.update { it.copy(isSkipPending = true) }
        } else {
            logger.info(TAG, "Skip again during recognition: leaving with the typed text only")
            handleSkip()
        }
    }

    /**
     * The typed text goes with the person into the Inbox field, saved or not. Without one the Inbox opens
     * empty; from inside Write / Attach / Talk its field opens at once, as nobody has offered it yet.
     */
    private fun handleSkip() {
        val step = _screenState.value.step
        val hasText = _draft.value.text.isNotBlank()
        track(
            AnalyticsEvents.Onboarding.SKIPPED,
            mapOf(
                AnalyticsParams.STEP to step.wire,
                AnalyticsParams.STEP_INDEX to step.index,
                AnalyticsParams.HAS_TEXT to hasText.toString(),
            ),
        )
        if (step.isPath) {
            path?.onSkip()
            return
        }
        leaveToMain(OnboardingSeed.Skip) { kept ->
            when {
                kept != null -> ShellLaunch.OpenCapture(kept.text, kept.due)
                step.index == OnboardingStep.FirstTask.index -> {
                    setInputPrompt(FirstInputPrompt.Armed)
                    ShellLaunch.OpenInbox()
                }
                else -> {
                    setInputPrompt(FirstInputPrompt.Done)
                    ShellLaunch.OpenCapture()
                }
            }
        }
    }

    /** The typed text with its chips, also written down until the Inbox field shows it; null = there is none. */
    private suspend fun keepText(): KeptDraft? {
        val draft = _draft.value
        if (draft.text.isBlank()) return null
        val kept = KeptDraft(draft.text.trim(), draft.chipsToWire())
        try {
            captureHandoff.keep(kept)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // It still travels in memory; only a process death on the way would lose it.
            logger.error(TAG, "the typed text was not written down for the Inbox: ${e.message}", e)
        }
        setInputPrompt(FirstInputPrompt.Done)
        return kept
    }

    private suspend fun setInputPrompt(prompt: FirstInputPrompt) {
        try {
            captureHandoff.setInputPrompt(prompt)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, "whether the Inbox field opens by itself was not saved ($prompt): ${e.message}", e)
        }
    }

    /**
     * Opens the Inbox field with [kept] once the shell has done what it was asked for before: a chat or a call
     * goes first. Skip and sign-in have asked for this very text already.
     */
    private suspend fun handToInbox(kept: KeptDraft) {
        fun ShellLaunch.carriesIt() = this is ShellLaunch.OpenCapture && text == kept.text
        val asked = shellLaunchRequests.pending.first { it == null || it.carriesIt() }
        if (asked == null) shellLaunchRequests.request(ShellLaunch.OpenCapture(kept.text, kept.due))
    }

    /**
     * A link or a text from another app has ended onboarding: this ViewModel outlives the screen, and what is
     * typed here goes to the Inbox field. An exit of its own takes care of the text by itself.
     */
    private suspend fun keepTextWhenEndedElsewhere() {
        snapshotFlow { isEndedElsewhere }.first { it }
        // A list or a task being made may be made of the text: how it ends decides. A recording has no end
        // without its screen.
        val phase = _screenState.first { !it.isBusy || it.isRecording || it.phase is OnboardingPhase.Leaving }.phase
        if (phase is OnboardingPhase.Leaving) return
        if (_screenState.value.step.isPath) {
            // The text is a stored task by now.
            path?.onEndedElsewhere()
            return
        }
        val kept = keepText() ?: return
        // Handed over: a sign-in that ends later must not bring it once more.
        setText("")
        handToInbox(kept)
    }

    /**
     * Skip / Chat / Call / sign-in: the shell hand-off resolved by [shellLaunch], then main with a cleared stack.
     *
     * @param keepsText false = the hand-off itself takes the typed text away.
     * @param shellLaunch gets the text kept for the Inbox field, null = there is none.
     */
    private fun leaveToMain(
        seed: OnboardingSeed,
        keepsText: Boolean = true,
        shellLaunch: suspend (kept: KeptDraft?) -> ShellLaunch,
    ) {
        _screenState.update { it.copy(phase = OnboardingPhase.Leaving(seed), isSkipPending = false) }
        viewModelScope.launch {
            val kept = if (keepsText) keepText() else null
            val launch = shellLaunch(kept)
            finish(seed, checklistCreated = false, kept = kept) {
                shellLaunchRequests.request(launch)
                navigator.navigateToMainScreen(clearBackStack = true)
            }
        }
    }

    // ── Common tail ──────────────────────────────────────────────────────────

    /**
     * `finish(seed, target)` of FEATURE_SPEC §4: Leaving → `onboarding_completed` (once, I5) →
     * completeOnboardingUseCase (before any navigation, I7) → [navigate]. A failed completion is logged
     * and does not hold the person here: the worst of it is this screen once more on the next launch.
     *
     * Nothing happens when a link has ended onboarding meanwhile ([isEndedElsewhere]): this ViewModel
     * outlives its screen, and its list would open over the one the person came for.
     *
     * @param kept the typed text this exit did not use: it waits for the Inbox field, after [navigate] and whatever
     *   the screen opened by it asks the shell for.
     */
    private suspend fun finish(
        seed: OnboardingSeed,
        checklistCreated: Boolean,
        hasTime: Boolean? = null,
        kept: KeptDraft? = null,
        hasMorning: Boolean? = null,
        isStepDone: Boolean = seed != OnboardingSeed.Skip,
        navigate: () -> Unit,
    ) {
        slowGenerationJob?.cancel()
        _screenState.update { it.copy(phase = OnboardingPhase.Leaving(seed)) }
        // Some have settled it themselves. After the rest the Inbox may well be empty: the splash
        // of the next launch looks, and opens the task field over it once.
        if (kept == null && seed !in SEEDS_THAT_SETTLE_THE_INPUT) setInputPrompt(FirstInputPrompt.Armed)
        if (isEndedElsewhere) {
            logger.info(TAG, "${seed.wire} is ready, but the app was opened by a link: staying there")
            kept?.let { handToInbox(it) }
            return
        }
        val exitStep = _screenState.value.step
        if (savedStateHandle.get<Boolean>(KEY_COMPLETED_TRACKED) != true) {
            savedStateHandle[KEY_COMPLETED_TRACKED] = true
            if (isStepDone) trackStepCompleted(exitStep, hasTime.takeUnless { exitStep.isPath })
            track(
                AnalyticsEvents.Onboarding.COMPLETED,
                buildMap {
                    put(AnalyticsParams.CHECKLIST_CREATED, checklistCreated.toString())
                    put(AnalyticsParams.SEED, seed.wire)
                    put(AnalyticsParams.STEP_INDEX, exitStep.index)
                    hasTime?.let { put(AnalyticsParams.HAS_TIME, it.toString()) }
                    hasMorning?.let { put(AnalyticsParams.HAS_MORNING, it.toString()) }
                },
            )
        }
        completeOnboarding()
        navigate()
        kept?.let { handToInbox(it) }
    }

    /** Written once; a write that failed is tried again by the next call. */
    private suspend fun completeOnboarding() {
        if (isCompleted) return
        try {
            completeOnboardingUseCase()
            isCompleted = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error(TAG, "completing onboarding failed, going on: ${e.message}", e)
        }
    }

    private suspend fun failToIdle(context: String, e: Throwable, restoreAiError: OnboardingAiError? = null) {
        logger.error(TAG, context, e)
        slowGenerationJob?.cancel()
        _screenState.update { it.copy(phase = OnboardingPhase.Idle, aiError = restoreAiError) }
        _sideEffect.emit(OnboardingSideEffect.ShowSnackbar(ERROR_KEY))
    }

    // ── I6: one insert per action per lifetime ──────────────────────────────

    private fun createdIdFor(createdKey: String): Long? =
        savedStateHandle.get<Long>(KEY_CREATED_CHECKLIST_ID)
            ?.takeIf { savedStateHandle.get<String>(KEY_CREATED_SEED) == createdKey }

    private fun rememberCreated(createdKey: String, id: Long) {
        savedStateHandle[KEY_CREATED_CHECKLIST_ID] = id
        savedStateHandle[KEY_CREATED_SEED] = createdKey
    }

    /** Runs [insert] unless this action already created its list; emits `checklist_created` on insert only. */
    private suspend fun createOnce(
        createdKey: String,
        source: ChecklistSource,
        insert: suspend () -> Pair<Long, Int>,
    ): Long {
        createdIdFor(createdKey)?.let { return it }
        val (id, itemCount) = insert()
        rememberCreated(createdKey, id)
        trackChecklistCreated(source, itemCount)
        return id
    }

    // ── Analytics (debug builds send nothing) ────────────────────────────────

    private fun send(name: String, params: Map<String, Any> = emptyMap()) {
        if (isDebugBuild) return
        analyticsTracker.event(name, params)
    }

    /** An onboarding event: always carries `variant` and `flow_version`. */
    private fun track(name: String, params: Map<String, Any> = emptyMap()) = send(
        name,
        mapOf<String, Any>(AnalyticsParams.VARIANT to VARIANT, AnalyticsParams.FLOW_VERSION to ONBOARDING_FLOW_VERSION) + params,
    )

    /** The Inbox's own event, so a task written here counts with the others. Never the text. */
    private fun trackTaskCreated(draft: TaskDraft, due: DraftDueOutcome, at: Instant) {
        val dueAt = due.dueAtMillis
        send(
            AnalyticsEvents.Inbox.QUICK_ADDED,
            buildMap {
                put(AnalyticsParams.SOURCE, AiEntrySource.ONBOARDING.wire)
                put(AnalyticsParams.HAS_DUE_DATE, (dueAt != null).toString())
                put(AnalyticsParams.DATE_INPUT_METHOD, draft.dateInputMethod(dueAt).wire)
                dueAt?.let {
                    put(
                        AnalyticsParams.DUE_DATE_OFFSET_DAYS,
                        dueDateOffsetDays(it, at.toEpochMilliseconds(), timeZone()).toString(),
                    )
                }
            },
        )
    }

    private val OnboardingSignIn.wire: String
        get() = when (this) {
            is OnboardingSignIn.SignedIn -> if (lists > 0) "lists" else "no_lists"
            OnboardingSignIn.Cancelled -> "cancelled"
            OnboardingSignIn.Offline -> "offline"
            OnboardingSignIn.ListsOnTheWay, OnboardingSignIn.NoAccountOnDevice, OnboardingSignIn.Failed -> "failed"
        }

    private fun stepParams(step: OnboardingStep): Map<String, Any> = mapOf(
        AnalyticsParams.STEP to step.wire,
        AnalyticsParams.STEP_INDEX to step.index,
        AnalyticsParams.STEP_COUNT to if (step.isPath) OnboardingStep.PATH_COUNT else OnboardingStep.count,
    )

    private fun trackStepViewed(step: OnboardingStep) = track(AnalyticsEvents.Onboarding.STEP_VIEWED, stepParams(step))

    private fun trackStepCompleted(step: OnboardingStep, hasTime: Boolean? = null) = track(
        AnalyticsEvents.Onboarding.STEP_COMPLETED,
        stepParams(step) + if (hasTime == null) emptyMap() else mapOf(AnalyticsParams.HAS_TIME to hasTime.toString()),
    )

    private fun trackVoice(screen: OnboardingStep, outcome: String) = track(
        AnalyticsEvents.Onboarding.VOICE_RECORDED,
        mapOf(AnalyticsParams.SCREEN to screen.wire, AnalyticsParams.OUTCOME to outcome),
    )

    private fun trackFallback(action: String) =
        track(AnalyticsEvents.Onboarding.FALLBACK_ACTION, mapOf(AnalyticsParams.ACTION to action))

    private fun trackChecklistCreated(source: ChecklistSource, itemCount: Int) = send(
        AnalyticsEvents.Checklist.CREATED,
        mapOf(AnalyticsParams.SOURCE to source.wire, AnalyticsParams.ITEM_COUNT to itemCount),
    )

    companion object {
        private const val TAG = "WelcomeOnboarding"
        private const val VARIANT = "ai_welcome"

        private val SLOW_GENERATION_AFTER = 8.seconds

        private val SEEDS_THAT_SETTLE_THE_INPUT =
            setOf(OnboardingSeed.FirstTask, OnboardingSeed.Skip, OnboardingSeed.SignIn)

        private const val FALLBACK_SAMPLE = "sample"
        private const val FALLBACK_PLAIN_LIST = "plain_list"

        // SavedStateHandle keys (FEATURE_SPEC §6).
        private const val KEY_STARTED_TRACKED = "onboarding_started_tracked"
        private const val KEY_STEP = "onboarding_step"
        private const val KEY_INPUT = "onboarding_input"
        private const val KEY_CHIPS = "onboarding_chips"
        private const val KEY_EXAMPLE = "onboarding_example"
        private const val KEY_EXAMPLE_READ = "onboarding_example_read"
        private const val KEY_CREATED_CHECKLIST_ID = "onboarding_created_checklist_id"
        private const val KEY_CREATED_SEED = "onboarding_created_seed"
        private const val KEY_COMPLETED_TRACKED = "onboarding_completed_tracked"

        // Values of KEY_CREATED_SEED: the action that created the list (a chip carries its key, so a
        // retry with a DIFFERENT chip creates that chip's list instead of reopening the first one; a
        // typed text carries itself for the same reason).
        private const val CREATED_KEY_FIRST_TASK_PREFIX = "first_task:"
        private const val CREATED_KEY_TYPED_PREFIX = "typed:"
        private const val CREATED_KEY_PLAIN_LIST_PREFIX = "plain_list:"
        private const val CREATED_KEY_CHIP_PREFIX = "chip:"

        /** Resolved to `onboarding_welcome_create_error` in the Screen (the VM never resolves snackbar text). */
        const val ERROR_KEY = OnboardingSnackbar.CREATE_ERROR
    }
}

/** Debug builds send nothing. */
private class SilentTracker(real: AnalyticsTracker) : AnalyticsTracker by real {
    override fun event(name: String, params: Map<String, Any>) = Unit
}

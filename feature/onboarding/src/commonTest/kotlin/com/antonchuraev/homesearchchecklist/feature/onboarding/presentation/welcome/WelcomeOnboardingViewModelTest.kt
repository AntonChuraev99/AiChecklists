package com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.chat_voice_too_short
import aichecklists.core.designsystem.generated.resources.inbox_reminder_time_in_past
import aichecklists.core.designsystem.generated.resources.onboarding_first_task_save_error
import aichecklists.core.designsystem.generated.resources.onboarding_sign_in_offline
import aichecklists.core.designsystem.generated.resources.onboarding_signed_in_lists_coming
import aichecklists.core.designsystem.generated.resources.onboarding_signed_in_no_lists
import aichecklists.core.designsystem.generated.resources.sign_in_no_account
import aichecklists.core.designsystem.generated.resources.sign_in_unavailable
import androidx.compose.runtime.snapshots.Snapshot
import androidx.lifecycle.SavedStateHandle
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.antonchuraev.homesearchchecklist.core.common.api.ActivationCoordinator
import com.antonchuraev.homesearchchecklist.core.common.api.AiEntrySource
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyzeInputKind
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.ChecklistSource
import com.antonchuraev.homesearchchecklist.core.common.api.NavExperimentResolver
import com.antonchuraev.homesearchchecklist.core.common.api.NavVariant
import com.antonchuraev.homesearchchecklist.core.datastore.api.CaptureHandoffRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.FirstInputPrompt
import com.antonchuraev.homesearchchecklist.core.datastore.api.KeptDraft
import com.antonchuraev.homesearchchecklist.core.navigation.api.AddToChecklistPurpose
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavEvent
import com.antonchuraev.homesearchchecklist.core.common.api.ReminderTarget
import com.antonchuraev.homesearchchecklist.core.common.api.TaskReminderQuestion
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavRoute
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavigator
import com.antonchuraev.homesearchchecklist.core.navigation.api.ShellLaunch
import com.antonchuraev.homesearchchecklist.core.navigation.api.ShellLaunchRequests
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.TranscriptionOutcome
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigProvider
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.dates.ItemDateReader
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.dates.ItemDates
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.AiAnalyzeError
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.AnalyzeInputData
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.AnalyzeResult
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.repository.AnalyzeRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistRepeatInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ItemReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.SmartDateParserImpl
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder.ReminderCoordinator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.EnsureInboxUseCase
import com.antonchuraev.homesearchchecklist.desingsystem.components.DuePresetId
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.CaptureTranscriber
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.DraftDueIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.ItemCreateReminderPreset
import com.antonchuraev.homesearchchecklist.feature.user.domain.model.RegistrationData
import com.antonchuraev.homesearchchecklist.feature.user.domain.model.UserData
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.UserDataRepository
import com.antonchuraev.homesearchchecklist.feature.user.domain.usecase.CompleteOnboardingUseCase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.TimeZone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/**
 * The `ai_welcome` onboarding: the first task (SPEC first-minutes 2026-12-25 §3) and the three branches
 * behind the start sheet (FEATURE_SPEC §11.1 cases 1–21). The guarantees of the old Inbox tips (append
 * order, template/fill pairing, no duplicate) are pinned on the first task, which took their place.
 *
 * Strings resolve through a fake [WelcomeStringResolver] (Compose Resources does not resolve on the
 * JVM host); exact localized text is verified on device. Analytics are recorded (isDebugBuild=false).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class WelcomeOnboardingViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    /** Shared call log: completion and navigation write here so their ORDER can be asserted (I7). */
    private lateinit var calls: MutableList<String>
    private lateinit var fakeNavigator: FakeAppNavigator
    private lateinit var fakeChecklistRepository: FakeChecklistRepository
    private lateinit var fakeAnalyzeRepository: FakeAnalyzeRepository
    private lateinit var fakeActivationCoordinator: RecordingActivationCoordinator
    private lateinit var fakeAnalyticsTracker: RecordingAnalyticsTracker
    private lateinit var fakeUserDataRepository: FakeUserDataRepository
    private lateinit var fakeShellLaunch: FakeShellLaunchRequests
    private lateinit var fakeTranscriber: FakeVoiceTranscriber
    private lateinit var fakeHandoff: FakeCaptureHandoff
    private lateinit var fakeAlarms: RecordingScheduler
    private lateinit var fakeAccount: FakeAccount
    private var now: Instant = NOW

    private val asked = mutableListOf<Triple<ReminderTarget.Item, Long?, Boolean>>()
    private val fakeQuestion = object : TaskReminderQuestion {
        override fun onTaskSaved(target: ReminderTarget.Item, dueAt: Long?, repeats: Boolean) {
            asked += Triple(target, dueAt, repeats)
        }
    }
    private val fakeStringResolver = WelcomeStringResolver { "resolved_text" }

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        resetFakes()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun resetFakes() {
        calls = mutableListOf()
        fakeNavigator = FakeAppNavigator(calls)
        fakeChecklistRepository = FakeChecklistRepository()
        fakeAnalyzeRepository = FakeAnalyzeRepository()
        fakeActivationCoordinator = RecordingActivationCoordinator()
        fakeAnalyticsTracker = RecordingAnalyticsTracker()
        fakeUserDataRepository = FakeUserDataRepository(calls)
        fakeShellLaunch = FakeShellLaunchRequests()
        fakeTranscriber = FakeVoiceTranscriber()
        fakeHandoff = FakeCaptureHandoff()
        fakeAlarms = RecordingScheduler()
        fakeAccount = FakeAccount()
        now = NOW
    }

    private fun createViewModel(
        variant: NavVariant = NavVariant.V2,
        isCallAvailable: Boolean = true,
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
        aiBreakdowns: AiBreakdowns = AiBreakdowns.Unknown,
        reminders: ReminderCoordinator = ReminderCoordinator(fakeChecklistRepository, fakeAlarms, { now }, { TimeZone.UTC }),
    ): WelcomeOnboardingViewModel = WelcomeOnboardingViewModel(
        savedStateHandle = savedStateHandle,
        navigator = fakeNavigator,
        completeOnboardingUseCase = CompleteOnboardingUseCase(fakeUserDataRepository),
        checklistRepository = fakeChecklistRepository,
        analyzeRepository = fakeAnalyzeRepository,
        activationCoordinator = fakeActivationCoordinator,
        analyticsTracker = fakeAnalyticsTracker,
        logger = NoOpLogger(),
        navExperimentResolver = FixedNavResolver(variant),
        // Real use case over the fake repository: the true ensure path, incl. null-on-failure.
        ensureInbox = EnsureInboxUseCase(fakeChecklistRepository, fakeAnalyticsTracker, NoOpLogger()),
        shellLaunchRequests = fakeShellLaunch,
        voiceTranscriber = fakeTranscriber,
        captureHandoff = fakeHandoff,
        reminderCoordinator = reminders,
        dateParser = SmartDateParserImpl(NoOpLogger()),
        account = fakeAccount,
        reminderQuestion = fakeQuestion,
        itemDates = ItemDates(
            reader = ItemDateReader(SmartDateParserImpl(NoOpLogger()), { now }, { TimeZone.UTC }),
            checklistRepository = fakeChecklistRepository,
            reminderCoordinator = reminders,
            remoteConfigProvider = DefaultsRemoteConfig,
            isPremium = { false },
            logger = NoOpLogger(),
        ),
        aiBreakdowns = flowOf(aiBreakdowns),
        isCallAvailable = isCallAvailable,
        isDebugBuild = false,
        stringResolver = fakeStringResolver,
        now = { now },
        timeZone = { TimeZone.UTC },
    )

    /** The first screen → [mode]'s screen through the start sheet. */
    private fun WelcomeOnboardingViewModel.toBranch(mode: OnboardingMode = OnboardingMode.Write) {
        onIntent(OnboardingIntent.OnStartSheetOpen)
        onIntent(OnboardingIntent.OnModeClick(mode, OnboardingModeSource.Sheet))
    }

    private fun WelcomeOnboardingViewModel.type(text: String) = onIntent(OnboardingIntent.OnInputChanged(text))

    private fun WelcomeOnboardingViewModel.dictate() {
        onIntent(OnboardingIntent.OnVoiceRecordingStarted)
        onIntent(OnboardingIntent.OnVoiceRecordingStopped("/tmp/clip.m4a"))
    }

    private fun TestScope.collectEffects(vm: WelcomeOnboardingViewModel): MutableList<OnboardingSideEffect> {
        val effects = mutableListOf<OnboardingSideEffect>()
        // Unconfined: subscribes right here and receives each emit in place. A collector on the
        // standard test dispatcher in backgroundScope is not advanced by advanceUntilIdle.
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.sideEffect.collect { effects.add(it) } }
        return effects
    }

    private fun events(name: String) = fakeAnalyticsTracker.events.filter { it.first == name }.map { it.second }

    private fun completedParams(): Map<String, Any> {
        val completed = events(AnalyticsEvents.Onboarding.COMPLETED)
        assertEquals(1, completed.size, "expected exactly one onboarding_completed, got $completed")
        return completed.single()
    }

    private fun assertCompletedBeforeNavigation() {
        val complete = calls.indexOf(CALL_COMPLETE)
        val nav = calls.indexOfFirst { it.startsWith("nav:") }
        assertTrue(complete >= 0, "completeOnboarding never ran: $calls")
        assertTrue(nav >= 0, "no navigation: $calls")
        assertTrue(complete < nav, "completeOnboarding must run BEFORE navigation: $calls")
    }

    // ── Initial state ──────────────────────────────────────────────────────────

    @Test
    fun initialState_isFirstTask_andCarriesCallAvailability() = runTest(testDispatcher) {
        val vm = createViewModel(isCallAvailable = false)

        val state = vm.screenState.value
        assertEquals(OnboardingStep.FirstTask, state.step)
        assertEquals(OnboardingPhase.Idle, state.phase)
        assertFalse(state.isCallAvailable)
        val viewed = events(AnalyticsEvents.Onboarding.STEP_VIEWED).single()
        assertEquals("first_task", viewed[AnalyticsParams.STEP])
        assertEquals(1, viewed[AnalyticsParams.STEP_INDEX])
        assertEquals(2, viewed[AnalyticsParams.STEP_COUNT])
    }

    // ── 1–4. Example: shown, never saved ───────────────────────────────────────

    @Test
    fun example1a_isAPictureOnly_nothingSaved_noAi_onboardingGoesOn() = runTest(testDispatcher) {
        SampleOrigin.entries.forEach { origin ->
            resetFakes()
            val vm = createViewModel()

            vm.onIntent(OnboardingIntent.OnSampleClick(origin))
            assertFalse(vm.screenState.value.isExampleRead, "$origin")
            vm.onIntent(OnboardingIntent.OnExampleRead)
            advanceUntilIdle()

            val state = vm.screenState.value
            assertEquals(OnboardingStep.Example, state.step, "$origin")
            assertTrue(state.isExampleRead, "$origin")
            assertEquals(OnboardingPhase.Idle, state.phase, "$origin")
            assertEquals(0, fakeChecklistRepository.addChecklistCallCount)
            assertEquals(0, fakeChecklistRepository.itemWrites)
            assertEquals(0, fakeAnalyzeRepository.analyzeCallCount, "no AI, no credits")
            assertTrue(calls.isEmpty(), "$origin: $calls")
            assertEquals(origin.wire, events(AnalyticsEvents.Onboarding.SAMPLE_USED).single()[AnalyticsParams.ORIGIN])
            val viewed = events(AnalyticsEvents.Onboarding.STEP_VIEWED).last()
            assertEquals("example", viewed[AnalyticsParams.STEP])
            assertEquals(1, viewed[AnalyticsParams.STEP_INDEX])
            assertTrue(events(AnalyticsEvents.Checklist.CREATED).isEmpty())
        }
    }

    @Test
    fun example1a_ownPhoto_opensAttach_once() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.onIntent(OnboardingIntent.OnSampleClick(SampleOrigin.FirstScreen))
        vm.onIntent(OnboardingIntent.OnExampleRead)

        repeat(2) { vm.onIntent(OnboardingIntent.OnExampleNext(OnboardingExampleNext.OwnPhoto)) }

        assertEquals(OnboardingStep.Attach, vm.screenState.value.step)
        assertEquals("own_photo", events(AnalyticsEvents.Onboarding.SAMPLE_NEXT).single()[AnalyticsParams.CHOICE])
        val mode = events(AnalyticsEvents.Onboarding.MODE_SELECTED).single()
        assertEquals("attach", mode[AnalyticsParams.MODE])
        assertEquals("example", mode[AnalyticsParams.SOURCE])
    }

    @Test
    fun example1a_writeATask_andBack_leadToTheFirstScreen_textKept() = runTest(testDispatcher) {
        listOf(OnboardingIntent.OnExampleNext(OnboardingExampleNext.Write), OnboardingIntent.OnBack).forEach { way ->
            resetFakes()
            val vm = createViewModel()
            vm.type("Call mum")
            vm.onIntent(OnboardingIntent.OnSampleClick(SampleOrigin.FirstScreen))

            vm.onIntent(way)

            assertEquals(OnboardingStep.FirstTask, vm.screenState.value.step, "$way")
            assertEquals("Call mum", vm.screenState.value.inputText, "$way")
        }
    }

    @Test
    fun example1a_skip_endsOnboarding_andHandsTheTextOver() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.type("Call mum")
        vm.onIntent(OnboardingIntent.OnSampleClick(SampleOrigin.FirstScreen))

        vm.onIntent(OnboardingIntent.OnSkip)
        advanceUntilIdle()

        assertTrue(fakeNavigator.navigatedToMainScreen)
        assertEquals("skip", completedParams()[AnalyticsParams.SEED])
        assertEquals(ShellLaunch.OpenCapture("Call mum"), fakeShellLaunch.pending.value)
    }

    @Test
    fun example1a_processDeath_theResultIsStillThere_openedAgainItIsReadAgain() = runTest(testDispatcher) {
        val handle = SavedStateHandle()
        val vm1 = createViewModel(savedStateHandle = handle)
        vm1.onIntent(OnboardingIntent.OnSampleClick(SampleOrigin.FirstScreen))
        vm1.onIntent(OnboardingIntent.OnExampleRead)

        val vm2 = createViewModel(savedStateHandle = handle)
        assertEquals(OnboardingStep.Example, vm2.screenState.value.step)
        assertTrue(vm2.screenState.value.isExampleRead)

        vm2.onIntent(OnboardingIntent.OnBack)
        vm2.onIntent(OnboardingIntent.OnSampleClick(SampleOrigin.FirstScreen))
        assertFalse(vm2.screenState.value.isExampleRead)
    }

    // ── The band over a long text ──────────────────────────────────────────────

    @Test
    fun split_theAiTakesTheTextApart_onWrite() = runTest(testDispatcher) {
        listOf(AiBreakdowns.Unknown, AiBreakdowns.Premium, AiBreakdowns.Left(1)).forEach { left ->
            resetFakes()
            val vm = createViewModel(aiBreakdowns = left)
            vm.type(SEVERAL)
            advanceUntilIdle()
            assertTrue(vm.screenState.value.offersSplit)

            vm.onIntent(OnboardingIntent.OnSplitClick)
            assertIs<OnboardingPhase.AiGenerating>(vm.screenState.value.phase, "$left")
            vm.onIntent(OnboardingIntent.OnSplitClick)
            advanceUntilIdle()

            assertEquals(1, fakeAnalyzeRepository.analyzeCallCount, "$left")
            assertEquals(AnalyzeInputData.RawText(SEVERAL), fakeAnalyzeRepository.lastInput)
            assertEquals(FakeAnalyzeRepository.CREATED_ID, fakeNavigator.lastDetailChecklistId)
            val mode = events(AnalyticsEvents.Onboarding.MODE_SELECTED).single()
            assertEquals("write" to "band", mode[AnalyticsParams.MODE] to mode[AnalyticsParams.SOURCE])
        }
    }

    @Test
    fun split_aiFails_theTextIsOnWrite_withItsTwoWaysOn() = runTest(testDispatcher) {
        fakeAnalyzeRepository.analyzeShouldFail = true
        val vm = createViewModel()
        vm.type(SEVERAL)

        vm.onIntent(OnboardingIntent.OnSplitClick)
        advanceUntilIdle()

        val state = vm.screenState.value
        assertEquals(OnboardingStep.Write, state.step)
        assertEquals(SEVERAL, state.inputText)
        assertEquals(OnboardingAiError.Unavailable, state.aiError)
    }

    @Test
    fun split_nothingLeft_saysSo_andStays() = runTest(testDispatcher) {
        val vm = createViewModel(aiBreakdowns = AiBreakdowns.Left(0))
        val effects = collectEffects(vm)
        vm.type(SEVERAL)
        advanceUntilIdle()

        vm.onIntent(OnboardingIntent.OnSplitClick)
        advanceUntilIdle()

        assertEquals(OnboardingStep.FirstTask, vm.screenState.value.step)
        assertEquals(SEVERAL, vm.screenState.value.inputText)
        assertEquals(listOf<OnboardingSideEffect>(OnboardingSideEffect.ShowSnackbar(OnboardingSnackbar.NO_CREDITS)), effects)
        assertEquals(0, fakeAnalyzeRepository.analyzeCallCount)
    }

    /** The real reader, limit and alarm over the list the AI has just made. */
    @Test
    fun aiList_theDateOfAnItem_becomesItsReminder() = runTest(testDispatcher) {
        val item = ChecklistItem(text = "Dentist tomorrow at 15:00")
        val list = Checklist(id = FakeChecklistRepository.INBOX_ID, name = "AI Name", items = listOf(item))
        fakeAnalyzeRepository.created = list
        fakeChecklistRepository.inboxChecklist = list
        fakeChecklistRepository.inboxFill = ChecklistFill(
            id = FakeChecklistRepository.INBOX_FILL_ID,
            checklistId = list.id,
            name = "",
            items = listOf(ChecklistFillItem(text = item.text, checked = false, templateItemId = item.id)),
            isDefault = true,
        )
        val vm = createViewModel()
        vm.toBranch()
        vm.type("Dentist tomorrow at 15:00 and other things")

        vm.onIntent(OnboardingIntent.OnSendClick)
        advanceUntilIdle()

        val due = Instant.parse("2026-12-26T15:00:00Z").toEpochMilliseconds()
        assertEquals(due, fakeChecklistRepository.inboxFill?.items?.single()?.reminderAt)
        assertEquals("Dentist", fakeChecklistRepository.inboxChecklist?.items?.single()?.text)
        assertEquals(due, fakeAlarms.reminders.single().at)
        assertTrue(asked.isEmpty(), "a date from the AI opens no question and no system dialog")
        assertTrue(fakeNavigator.navigatedToChecklistDetail)
    }

    // ── 5. completeOnboarding before navigation, every branch ──────────────────

    @Test
    fun completeBeforeNavigation_everyBranch() = runTest(testDispatcher) {
        val branches: List<Pair<String, (WelcomeOnboardingViewModel) -> Unit>> = listOf(
            "split" to { vm -> vm.type(SEVERAL); vm.onIntent(OnboardingIntent.OnSplitClick) },
            "chip" to { vm -> vm.toBranch(); vm.onIntent(OnboardingIntent.OnStarterChipClick(WelcomeStarterTemplate.TRIP)) },
            "typed" to { vm ->
                vm.toBranch()
                vm.onIntent(OnboardingIntent.OnInputChanged("Birthday party"))
                vm.onIntent(OnboardingIntent.OnSendClick)
            },
            "plain" to { vm ->
                fakeAnalyzeRepository.analyzeShouldFail = true
                vm.toBranch()
                vm.onIntent(OnboardingIntent.OnInputChanged("Birthday party"))
                vm.onIntent(OnboardingIntent.OnSendClick)
                testDispatcher.scheduler.advanceUntilIdle()
                vm.onIntent(OnboardingIntent.OnSavePlainListClick)
            },
            "own_file" to { vm -> vm.toBranch(OnboardingMode.Attach); vm.onIntent(OnboardingIntent.OnOwnSourceClick(AnalyzeInputKind.PDF)) },
            "chat" to { vm -> vm.toBranch(OnboardingMode.Talk); vm.onIntent(OnboardingIntent.OnChatClick) },
            "call" to { vm -> vm.toBranch(OnboardingMode.Talk); vm.onIntent(OnboardingIntent.OnCallClick) },
            "starter" to { vm ->
                vm.toBranch(OnboardingMode.Talk)
                vm.onIntent(OnboardingIntent.OnTalkStarterClick(OnboardingTalkStarter.PlanWeek))
            },
            "example_skip" to { vm ->
                vm.onIntent(OnboardingIntent.OnSampleClick(SampleOrigin.StartSheet))
                vm.onIntent(OnboardingIntent.OnSkip)
            },
            "first_task" to { vm -> vm.type("Call mum"); vm.onIntent(OnboardingIntent.OnFirstTaskSend) },
            "sign_in" to { vm ->
                fakeAccount.result = OnboardingSignIn.SignedIn(lists = 2)
                vm.onIntent(OnboardingIntent.OnSignInClick)
            },
            "skip" to { vm -> vm.onIntent(OnboardingIntent.OnSkip) },
        )
        branches.forEach { (name, act) ->
            resetFakes()
            val vm = createViewModel()
            act(vm)
            advanceUntilIdle()
            try {
                assertCompletedBeforeNavigation()
            } catch (e: AssertionError) {
                throw AssertionError("branch $name: ${e.message}", e)
            }
        }
    }

    // ── 6. onboarding_completed at most once ───────────────────────────────────

    @Test
    fun completionFails_personIsNotHeldHere_completedSentOnce() = runTest(testDispatcher) {
        fakeUserDataRepository.throwOnNextUpdate = true
        val vm = createViewModel()
        vm.toBranch()

        vm.onIntent(OnboardingIntent.OnStarterChipClick(WelcomeStarterTemplate.TRIP))
        advanceUntilIdle()

        assertTrue(fakeNavigator.navigatedToChecklistDetail, "the list is saved: a flag must not hide it")
        vm.onIntent(OnboardingIntent.OnStarterChipClick(WelcomeStarterTemplate.TRIP))
        advanceUntilIdle()
        assertEquals(1, events(AnalyticsEvents.Onboarding.COMPLETED).size)
        assertEquals(1, fakeChecklistRepository.addChecklistCallCount)
        assertEquals(1, calls.count { it.startsWith("nav:") })
    }

    // ── 7–8. Skip ──────────────────────────────────────────────────────────────

    @Test
    fun skip_empty_opensTheInbox_fieldOpensOnTheNextLaunch() = runTest(testDispatcher) {
        val vm = createViewModel()

        vm.onIntent(OnboardingIntent.OnSkip)
        advanceUntilIdle()

        val skipped = events(AnalyticsEvents.Onboarding.SKIPPED).single()
        assertEquals("first_task", skipped[AnalyticsParams.STEP])
        assertEquals(1, skipped[AnalyticsParams.STEP_INDEX])
        assertEquals("false", skipped[AnalyticsParams.HAS_TEXT])
        assertEquals("skip", completedParams()[AnalyticsParams.SEED])
        assertEquals(1, completedParams()[AnalyticsParams.STEP_INDEX])
        assertEquals("false", completedParams()[AnalyticsParams.CHECKLIST_CREATED])
        assertTrue(fakeNavigator.navigatedToMainScreen)
        assertTrue(fakeNavigator.lastMainClearBackStack)
        assertEquals(ShellLaunch.OpenInbox(), fakeShellLaunch.pending.value)
        assertEquals(FirstInputPrompt.Armed, fakeHandoff.prompt)
        assertNull(fakeHandoff.draft)
    }

    @Test
    fun skip_sendsSeedSkip_fromBranch() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.toBranch()

        vm.onIntent(OnboardingIntent.OnSkip)
        advanceUntilIdle()

        assertEquals(2, events(AnalyticsEvents.Onboarding.SKIPPED).single()[AnalyticsParams.STEP_INDEX])
        assertEquals("skip", completedParams()[AnalyticsParams.SEED])
        assertEquals(2, completedParams()[AnalyticsParams.STEP_INDEX])
        // Nobody has offered the task field here yet: it opens at once, and never by itself again.
        assertEquals(ShellLaunch.OpenCapture(), fakeShellLaunch.pending.value)
        assertEquals(FirstInputPrompt.Done, fakeHandoff.prompt)
    }

    @Test
    fun skipChatCall_writeNothingIntoTheInbox() = runTest(testDispatcher) {
        // The three tips are gone (SPEC §3): an Inbox the person has not written into stays theirs.
        val exits = listOf(null to OnboardingIntent.OnSkip, OnboardingMode.Talk to OnboardingIntent.OnChatClick, OnboardingMode.Talk to OnboardingIntent.OnCallClick)
        exits.forEach { (mode, exit) ->
            NavVariant.entries.forEach { variant ->
                resetFakes()
                val vm = createViewModel(variant)
                mode?.let { vm.toBranch(it) }

                vm.onIntent(exit)
                advanceUntilIdle()

                assertEquals(0, fakeChecklistRepository.ensureInboxCallCount, "$exit $variant")
                assertEquals(0, fakeChecklistRepository.addChecklistCallCount, "$exit $variant")
                assertEquals(0, fakeChecklistRepository.itemWrites, "$exit $variant")
                assertTrue(fakeNavigator.navigatedToMainScreen, "$exit $variant")
                assertEquals("false", completedParams()[AnalyticsParams.CHECKLIST_CREATED])
                assertEquals(FirstInputPrompt.Armed, fakeHandoff.prompt, "$exit: the Inbox is empty, the next launch offers the field")
            }
        }
    }

    // ── First task ─────────────────────────────────────────────────────────────

    @Test
    fun firstTask_v2_isSavedToTheInbox_andTheInboxOpens() = runTest(testDispatcher) {
        fakeNavigator.backStack.add(AppNavRoute.WelcomeOnboarding)
        val vm = createViewModel(NavVariant.V2)
        vm.type("  Call mum ")

        vm.onIntent(OnboardingIntent.OnFirstTaskSend)
        advanceUntilIdle()

        val template = assertNotNull(fakeChecklistRepository.inboxChecklist).items.single()
        val task = assertNotNull(fakeChecklistRepository.inboxFill).items.single()
        assertEquals("Call mum", template.text)
        assertEquals("Call mum", task.text)
        assertEquals(template.id, task.templateItemId)
        assertFalse(task.checked)
        assertNull(task.reminderAt)
        assertEquals(1, fakeChecklistRepository.itemWrites, "template and fill go in one write")
        assertEquals(0, fakeChecklistRepository.addChecklistCallCount, "a task is not a project")
        assertTrue(fakeAlarms.reminders.isEmpty())
        assertEquals(0, fakeAnalyzeRepository.analyzeCallCount)
        assertEquals(ShellLaunch.OpenInbox(), fakeShellLaunch.pending.value)
        assertCompletedBeforeNavigation()
        assertTrue(fakeNavigator.navigatedToMainScreen)
        assertTrue(fakeNavigator.lastMainClearBackStack)
        assertEquals("first_task", completedParams()[AnalyticsParams.SEED])
        assertEquals("false", completedParams()[AnalyticsParams.HAS_TIME])
        val added = events(AnalyticsEvents.Inbox.QUICK_ADDED).single()
        assertEquals(AiEntrySource.ONBOARDING.wire, added[AnalyticsParams.SOURCE])
        assertEquals("false", added[AnalyticsParams.HAS_DUE_DATE])
        assertTrue(fakeAnalyticsTracker.events.none { (_, params) -> params.values.any { it == "Call mum" } }, "never the text")
    }

    /** "When should I remind you?" stands over the Inbox this leads to; the classic shell has no place for it. */
    @Test
    fun firstTask_isHandedToTheReminderQuestion_whereTheInboxOpens() = runTest(testDispatcher) {
        createViewModel(NavVariant.V2).run {
            type("Call mum")
            onIntent(OnboardingIntent.OnFirstTaskSend)
        }
        advanceUntilIdle()
        val task = assertNotNull(fakeChecklistRepository.inboxFill).items.single()
        val target = ReminderTarget.Item(FakeChecklistRepository.INBOX_ID, FakeChecklistRepository.INBOX_FILL_ID, task.id, "Call mum")
        assertEquals(listOf(Triple(target, null as Long?, false)), asked.toList())

        resetFakes()
        asked.clear()
        createViewModel(NavVariant.V2).run {
            onIntent(OnboardingIntent.OnExampleClick(OnboardingExample.WaterPlants))
            advanceUntilIdle()
            onIntent(OnboardingIntent.OnFirstTaskSend)
        }
        advanceUntilIdle()
        val saturday = Instant.parse("2026-12-26T10:00:00Z").toEpochMilliseconds()
        assertEquals(listOf<Pair<Long?, Boolean>>(saturday to true), asked.map { it.second to it.third })

        resetFakes()
        asked.clear()
        createViewModel(NavVariant.CONTROL).run {
            type("Call mum")
            onIntent(OnboardingIntent.OnFirstTaskSend)
        }
        advanceUntilIdle()
        assertTrue(asked.isEmpty())
    }

    @Test
    fun firstTask_v2_goesAfterTheTasksThatAreThere() = runTest(testDispatcher) {
        val existingTemplate = ChecklistItem(text = "Existing")
        fakeChecklistRepository.inboxChecklist = Checklist(
            id = FakeChecklistRepository.INBOX_ID,
            name = "Inbox",
            items = listOf(existingTemplate),
            isInbox = true,
        )
        fakeChecklistRepository.inboxFill = ChecklistFill(
            id = FakeChecklistRepository.INBOX_FILL_ID,
            checklistId = FakeChecklistRepository.INBOX_ID,
            name = "Inbox",
            items = listOf(ChecklistFillItem(text = "Existing", checked = false, templateItemId = existingTemplate.id)),
            isDefault = true,
        )
        val vm = createViewModel()
        vm.type("Call mum")

        vm.onIntent(OnboardingIntent.OnFirstTaskSend)
        advanceUntilIdle()

        val template = assertNotNull(fakeChecklistRepository.inboxChecklist)
        val fill = assertNotNull(fakeChecklistRepository.inboxFill)
        assertEquals(listOf("Existing", "Call mum"), template.items.map { it.text })
        assertEquals(listOf("Existing", "Call mum"), fill.items.map { it.text })
        assertEquals(template.items.map { it.id }, fill.items.map { it.templateItemId })
    }

    @Test
    fun firstTask_v1_getsAListOfItsOwn_andItOpens() = runTest(testDispatcher) {
        val vm = createViewModel(NavVariant.CONTROL)
        vm.type("Call mum")

        vm.onIntent(OnboardingIntent.OnFirstTaskSend)
        advanceUntilIdle()

        assertEquals(0, fakeChecklistRepository.ensureInboxCallCount, "the classic shell never shows the Inbox")
        assertEquals(1, fakeChecklistRepository.addChecklistCallCount)
        assertEquals(listOf("Call mum"), assertNotNull(fakeChecklistRepository.lastAddedChecklist).items.map { it.text })
        assertEquals(listOf("Call mum"), assertNotNull(fakeChecklistRepository.listFill).items.map { it.text })
        assertEquals(1L, fakeNavigator.lastDetailChecklistId)
        assertTrue(fakeNavigator.lastDetailClearBackStack)
        assertNull(fakeShellLaunch.pending.value)
    }

    @Test
    fun firstTask_withATime_ringsAtIt() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.type("Call mum")
        vm.onIntent(OnboardingIntent.OnDue(DraftDueIntent.OnPresetClick(DuePresetId.TOMORROW)))
        vm.onIntent(OnboardingIntent.OnImportantToggle)

        vm.onIntent(OnboardingIntent.OnFirstTaskSend)
        advanceUntilIdle()

        val task = assertNotNull(fakeChecklistRepository.inboxFill).items.single()
        val at = assertNotNull(task.reminderAt)
        assertTrue(at > NOW.toEpochMilliseconds())
        assertEquals(1, task.priority)
        assertEquals(1, assertNotNull(fakeChecklistRepository.inboxChecklist).items.single().priority)
        assertEquals(
            listOf(Alarm(FakeChecklistRepository.INBOX_ID, FakeChecklistRepository.INBOX_FILL_ID, task.id, at)),
            fakeAlarms.reminders,
        )
        assertTrue(fakeAlarms.repeats.isEmpty())
        assertEquals("true", completedParams()[AnalyticsParams.HAS_TIME])
        val added = events(AnalyticsEvents.Inbox.QUICK_ADDED).single()
        assertEquals("true", added[AnalyticsParams.HAS_DUE_DATE])
        assertEquals("1", added[AnalyticsParams.DUE_DATE_OFFSET_DAYS])
    }

    @Test
    fun firstTask_timeInTheWords_isUnderstood() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.type("Call mum tomorrow at 7 pm")
        advanceUntilIdle()

        vm.onIntent(OnboardingIntent.OnFirstTaskSend)
        advanceUntilIdle()

        assertEquals(
            Instant.parse("2026-12-26T19:00:00Z").toEpochMilliseconds(),
            assertNotNull(fakeChecklistRepository.inboxFill).items.single().reminderAt,
        )
    }

    @Test
    fun firstTask_aDayWithItsMonth_isUnderstood() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.type("Зарядка 1 января в 10:00")
        advanceUntilIdle()

        vm.onIntent(OnboardingIntent.OnFirstTaskSend)
        advanceUntilIdle()

        val task = assertNotNull(fakeChecklistRepository.inboxFill).items.single()
        assertEquals("Зарядка", task.text)
        assertEquals(Instant.parse("2027-01-01T10:00:00Z").toEpochMilliseconds(), task.reminderAt)
    }

    @Test
    fun firstTask_plantsExample_repeatsEverySaturday() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.onIntent(OnboardingIntent.OnExampleClick(OnboardingExample.WaterPlants))
        advanceUntilIdle()

        vm.onIntent(OnboardingIntent.OnFirstTaskSend)
        advanceUntilIdle()

        val task = assertNotNull(fakeChecklistRepository.inboxFill).items.single()
        assertEquals(RepeatType.WEEKLY, assertNotNull(task.repeatRule).type)
        // 2026-12-25 is a Friday: the first ring is tomorrow, a Saturday, at 10:00.
        val saturday = Instant.parse("2026-12-26T10:00:00Z").toEpochMilliseconds()
        assertEquals(listOf(saturday), fakeAlarms.repeats.map { it.at })
        assertTrue(fakeAlarms.reminders.isEmpty())
    }

    @Test
    fun firstTask_doubleTap_savesOnce() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.type("Call mum")

        vm.onIntent(OnboardingIntent.OnFirstTaskSend)
        vm.onIntent(OnboardingIntent.OnFirstTaskSend)
        advanceUntilIdle()

        assertEquals(1, assertNotNull(fakeChecklistRepository.inboxFill).items.size)
        assertEquals(1, fakeChecklistRepository.itemWrites)
        assertEquals(1, events(AnalyticsEvents.Inbox.QUICK_ADDED).size)
    }

    @Test
    fun firstTask_blank_savesNothing() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.type("   ")

        vm.onIntent(OnboardingIntent.OnFirstTaskSend)
        advanceUntilIdle()

        assertEquals(OnboardingPhase.Idle, vm.screenState.value.phase)
        assertEquals(0, fakeChecklistRepository.itemWrites)
        assertTrue(calls.isEmpty())
    }

    @Test
    fun firstTask_saveFails_textAndTimeStay_andItSaysSo() = runTest(testDispatcher) {
        val failures: List<Pair<String, () -> Unit>> = listOf(
            "no Inbox" to { fakeChecklistRepository.ensureInboxThrows = true },
            "no fill" to { fakeChecklistRepository.inboxCreatesFill = false },
            "write" to { fakeChecklistRepository.throwOnNextItemWrite = true },
        )
        failures.forEach { (name, breakIt) ->
            resetFakes()
            breakIt()
            val vm = createViewModel()
            val effects = collectEffects(vm)
            vm.type("Call mum")
            vm.onIntent(OnboardingIntent.OnDue(DraftDueIntent.OnPresetClick(DuePresetId.TOMORROW)))

            vm.onIntent(OnboardingIntent.OnFirstTaskSend)
            advanceUntilIdle()

            val state = vm.screenState.value
            assertEquals(OnboardingPhase.Idle, state.phase, name)
            assertEquals("Call mum", state.inputText, name)
            assertEquals(ItemCreateReminderPreset.TOMORROW_MORNING, state.draft.reminderPreset, name)
            assertEquals(listOf<OnboardingSideEffect>(OnboardingSideEffect.ShowMessage(Res.string.onboarding_first_task_save_error)), effects, name)
            assertTrue(calls.isEmpty(), "$name: $calls")
            assertTrue(fakeChecklistRepository.inboxChecklist?.items.isNullOrEmpty(), "$name: no template-only orphan")
            assertTrue(fakeAlarms.reminders.isEmpty(), name)
            assertTrue(events(AnalyticsEvents.Inbox.QUICK_ADDED).isEmpty(), name)
            assertTrue(events(AnalyticsEvents.Onboarding.COMPLETED).isEmpty(), name)
        }
    }

    @Test
    fun firstTask_saveFailsOnce_sendAgainSavesOne() = runTest(testDispatcher) {
        fakeChecklistRepository.throwOnNextItemWrite = true
        val vm = createViewModel()
        vm.type("Call mum")
        vm.onIntent(OnboardingIntent.OnFirstTaskSend)
        advanceUntilIdle()

        vm.onIntent(OnboardingIntent.OnFirstTaskSend)
        advanceUntilIdle()

        assertEquals(listOf("Call mum"), assertNotNull(fakeChecklistRepository.inboxFill).items.map { it.text })
        assertTrue(fakeNavigator.navigatedToMainScreen)
        assertEquals(1, events(AnalyticsEvents.Onboarding.COMPLETED).size)
    }

    @Test
    fun firstTask_pickedTimeHasPassed_asksForAnother_andStays() = runTest(testDispatcher) {
        val vm = createViewModel()
        val effects = collectEffects(vm)
        vm.type("Call mum")
        vm.onIntent(
            OnboardingIntent.OnDue(DraftDueIntent.OnSheetPresetSelected(Instant.parse("2026-12-25T14:25:00Z").toEpochMilliseconds())),
        )
        assertNotNull(vm.screenState.value.draft.reminderAt)
        now = Instant.parse("2026-12-25T14:30:00Z")

        vm.onIntent(OnboardingIntent.OnFirstTaskSend)
        advanceUntilIdle()

        assertEquals(listOf<OnboardingSideEffect>(OnboardingSideEffect.ShowMessage(Res.string.inbox_reminder_time_in_past)), effects)
        assertEquals("Call mum", vm.screenState.value.inputText)
        assertNull(vm.screenState.value.draft.reminderAt, "the time that has passed is taken off")
        assertEquals(0, fakeChecklistRepository.itemWrites)
        assertTrue(calls.isEmpty())
    }

    @Test
    fun firstTask_processDeathAfterTheWrite_isNotSavedTwice() = runTest(testDispatcher) {
        val handle = SavedStateHandle()
        val vm1 = createViewModel(savedStateHandle = handle)
        vm1.type("Call mum")
        vm1.onIntent(OnboardingIntent.OnFirstTaskSend)
        advanceUntilIdle()

        val vm2 = createViewModel(savedStateHandle = handle)
        vm2.onIntent(OnboardingIntent.OnFirstTaskSend)
        advanceUntilIdle()

        assertEquals(1, assertNotNull(fakeChecklistRepository.inboxFill).items.size)
        assertEquals(1, events(AnalyticsEvents.Inbox.QUICK_ADDED).size)
        assertEquals(1, events(AnalyticsEvents.Onboarding.COMPLETED).size)
    }

    // ── Examples ───────────────────────────────────────────────────────────────

    @Test
    fun example_fillsTheField_savesNothing_untilSend() = runTest(testDispatcher) {
        val vm = createViewModel()

        vm.onIntent(OnboardingIntent.OnExampleClick(OnboardingExample.CallMum))
        advanceUntilIdle()

        val state = vm.screenState.value
        assertEquals("resolved_text", state.inputText)
        assertEquals(OnboardingExample.CallMum, state.example)
        assertEquals(Instant.parse("2026-12-25T19:00:00Z").toEpochMilliseconds(), state.draft.reminderAt)
        assertTrue(state.canTakeExample, "another example may replace this one")
        assertEquals(0, fakeChecklistRepository.itemWrites)
        assertTrue(calls.isEmpty())
        assertEquals("example_call", events(AnalyticsEvents.Onboarding.CHIP_TAPPED).single()[AnalyticsParams.KEY])

        vm.onIntent(OnboardingIntent.OnExampleClick(OnboardingExample.PayBill))
        advanceUntilIdle()
        assertEquals(OnboardingExample.PayBill, vm.screenState.value.example)
        assertEquals(ItemCreateReminderPreset.TOMORROW_MORNING, vm.screenState.value.draft.reminderPreset)
    }

    @Test
    fun example_neverReplacesThePersonsOwnWords() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.type("Buy milk")
        assertFalse(vm.screenState.value.canTakeExample)

        vm.onIntent(OnboardingIntent.OnExampleClick(OnboardingExample.CallMum))
        advanceUntilIdle()

        assertEquals("Buy milk", vm.screenState.value.inputText)
        assertNull(vm.screenState.value.draft.reminderAt)
    }

    @Test
    fun example_oneChange_makesItThePersonsOwn() = runTest(testDispatcher) {
        val changes = listOf(
            OnboardingIntent.OnInputChanged("resolved_text!"),
            OnboardingIntent.OnImportantToggle,
            OnboardingIntent.OnDue(DraftDueIntent.OnClearDate),
        )
        changes.forEach { change ->
            resetFakes()
            val vm = createViewModel()
            vm.onIntent(OnboardingIntent.OnExampleClick(OnboardingExample.CallMum))
            advanceUntilIdle()

            vm.onIntent(change)

            assertNull(vm.screenState.value.example, "$change")
            assertFalse(vm.screenState.value.canTakeExample, "$change")
        }
    }

    @Test
    fun example_clearedField_takesItsTimeAway() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.onIntent(OnboardingIntent.OnExampleClick(OnboardingExample.CallMum))
        advanceUntilIdle()

        vm.type("")

        assertNull(vm.screenState.value.draft.reminderAt, "a chip nobody sees must not wait for the next text")
        assertTrue(vm.screenState.value.canTakeExample)
    }

    // ── Skip keeps the text ────────────────────────────────────────────────────

    @Test
    fun skip_withText_handsItOverWithItsTime_andWritesItDown() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.type(" Call mum ")
        vm.onIntent(OnboardingIntent.OnDue(DraftDueIntent.OnPresetClick(DuePresetId.TOMORROW)))

        vm.onIntent(OnboardingIntent.OnSkip)
        advanceUntilIdle()

        assertEquals(ShellLaunch.OpenCapture("Call mum", "preset:TOMORROW_MORNING"), fakeShellLaunch.pending.value)
        assertEquals(KeptDraft("Call mum", "preset:TOMORROW_MORNING"), fakeHandoff.draft)
        assertEquals(FirstInputPrompt.Done, fakeHandoff.prompt)
        assertEquals("true", events(AnalyticsEvents.Onboarding.SKIPPED).single()[AnalyticsParams.HAS_TEXT])
        assertEquals(0, fakeChecklistRepository.itemWrites, "Skip saves nothing by itself")
    }

    @Test
    fun skip_fromABranch_handsOverItsTextToo() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.toBranch(OnboardingMode.Write)
        vm.type("Trip to Rome")

        vm.onIntent(OnboardingIntent.OnSkip)
        advanceUntilIdle()

        assertEquals(ShellLaunch.OpenCapture("Trip to Rome"), fakeShellLaunch.pending.value)
    }

    @Test
    fun skip_diskFails_textStillTravels() = runTest(testDispatcher) {
        fakeHandoff.throws = true
        val vm = createViewModel()
        vm.type("Call mum")

        vm.onIntent(OnboardingIntent.OnSkip)
        advanceUntilIdle()

        assertEquals(ShellLaunch.OpenCapture("Call mum"), fakeShellLaunch.pending.value)
        assertTrue(fakeNavigator.navigatedToMainScreen)
    }

    @Test
    fun skip_whileWordsAreRecognised_waitsForThem() = runTest(testDispatcher) {
        fakeTranscriber.gate = CompletableDeferred()
        fakeTranscriber.outcome = TranscriptionOutcome.Success("and dad")
        val vm = createViewModel()
        vm.type("Call mum")
        vm.dictate()
        runCurrent()

        vm.onIntent(OnboardingIntent.OnSkip)
        runCurrent()
        assertTrue(vm.screenState.value.isSkipPending)
        assertTrue(calls.isEmpty(), "still here: the words belong to the text")

        fakeTranscriber.gate!!.complete(Unit)
        advanceUntilIdle()

        assertEquals(ShellLaunch.OpenCapture("Call mum and dad"), fakeShellLaunch.pending.value)
        assertEquals(1, events(AnalyticsEvents.Onboarding.SKIPPED).size)
    }

    @Test
    fun skip_whileWordsAreRecognised_theyDoNotCome_staysAndSaysWhy() = runTest(testDispatcher) {
        fakeTranscriber.gate = CompletableDeferred()
        fakeTranscriber.outcome = TranscriptionOutcome.NetworkError
        val vm = createViewModel()
        val effects = collectEffects(vm)
        vm.type("Call mum")
        vm.dictate()
        runCurrent()
        vm.onIntent(OnboardingIntent.OnSkip)

        fakeTranscriber.gate!!.complete(Unit)
        advanceUntilIdle()

        assertEquals(OnboardingPhase.Idle, vm.screenState.value.phase)
        assertFalse(vm.screenState.value.isSkipPending)
        assertEquals("Call mum", vm.screenState.value.inputText)
        assertEquals(listOf<OnboardingSideEffect>(OnboardingSideEffect.ShowSnackbar(OnboardingSnackbar.TRANSCRIBE_ERROR)), effects)
        assertTrue(calls.isEmpty())
    }

    @Test
    fun skip_twiceWhileWordsAreRecognised_leavesWithTheTypedText() = runTest(testDispatcher) {
        fakeTranscriber.gate = CompletableDeferred()
        val vm = createViewModel()
        vm.type("Call mum")
        vm.dictate()
        runCurrent()

        vm.onIntent(OnboardingIntent.OnSkip)
        vm.onIntent(OnboardingIntent.OnSkip)
        advanceUntilIdle()
        assertEquals(ShellLaunch.OpenCapture("Call mum"), fakeShellLaunch.pending.value)

        fakeTranscriber.gate!!.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, calls.count { it == "nav:main" }, "late words do not leave a second time")
        assertEquals("Call mum", vm.screenState.value.inputText)
    }

    // ── "I have an account" ────────────────────────────────────────────────────

    @Test
    fun signIn_withLists_opensThem_andCompletesOnboarding() = runTest(testDispatcher) {
        fakeAccount.result = OnboardingSignIn.SignedIn(lists = 4)
        val vm = createViewModel()

        vm.onIntent(OnboardingIntent.OnSignInClick)
        advanceUntilIdle()

        assertEquals(ShellLaunch.OpenInbox(signedInLists = 4), fakeShellLaunch.pending.value)
        assertCompletedBeforeNavigation()
        assertEquals("signin", completedParams()[AnalyticsParams.SEED])
        assertEquals("lists", events(AnalyticsEvents.Onboarding.SIGNIN_RESULT).single()[AnalyticsParams.RESULT])
    }

    @Test
    fun signIn_withListsAndText_takesTheTextAlong() = runTest(testDispatcher) {
        fakeAccount.result = OnboardingSignIn.SignedIn(lists = 4)
        fakeAccount.gate = CompletableDeferred()
        val vm = createViewModel()
        vm.onIntent(OnboardingIntent.OnSignInClick)
        vm.onIntent(OnboardingIntent.OnSignInClick)
        runCurrent()
        assertTrue(vm.screenState.value.isSigningIn)
        assertFalse(vm.screenState.value.isBusy)
        vm.type("Call mum") // the field works meanwhile

        fakeAccount.gate!!.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, fakeAccount.calls)
        assertEquals(ShellLaunch.OpenCapture("Call mum", signedInLists = 4), fakeShellLaunch.pending.value)
        assertEquals(KeptDraft("Call mum"), fakeHandoff.draft)
    }

    @Test
    fun signIn_otherOutcomes_stayHere_textKept_andSayWhy() = runTest(testDispatcher) {
        val cases = listOf(
            Triple(OnboardingSignIn.SignedIn(lists = 0), Res.string.onboarding_signed_in_no_lists, "no_lists"),
            Triple(OnboardingSignIn.ListsOnTheWay, Res.string.onboarding_signed_in_lists_coming, "failed"),
            Triple(OnboardingSignIn.Offline, Res.string.onboarding_sign_in_offline, "offline"),
            Triple(OnboardingSignIn.NoAccountOnDevice, Res.string.sign_in_no_account, "failed"),
            Triple(OnboardingSignIn.Failed, Res.string.sign_in_unavailable, "failed"),
            Triple(OnboardingSignIn.Cancelled, null, "cancelled"),
        )
        cases.forEach { (result, message, wire) ->
            resetFakes()
            fakeAccount.result = result
            val vm = createViewModel()
            val effects = collectEffects(vm)
            vm.type("Call mum")

            vm.onIntent(OnboardingIntent.OnSignInClick)
            advanceUntilIdle()

            val state = vm.screenState.value
            assertEquals(OnboardingStep.FirstTask, state.step, "$result")
            assertFalse(state.isSigningIn, "$result")
            assertEquals(result is OnboardingSignIn.SignedIn || result == OnboardingSignIn.ListsOnTheWay, state.isSignedIn, "$result")
            assertEquals("Call mum", state.inputText, "$result")
            assertEquals(listOfNotNull(message).map { OnboardingSideEffect.ShowMessage(it) }, effects.toList<OnboardingSideEffect>(), "$result")
            assertEquals(wire, events(AnalyticsEvents.Onboarding.SIGNIN_RESULT).single()[AnalyticsParams.RESULT], "$result")
            assertTrue(calls.isEmpty(), "$result: $calls")
        }
    }

    @Test
    fun signIn_throws_isAFailure_notACrash() = runTest(testDispatcher) {
        fakeAccount.throws = IllegalStateException("boom")
        val vm = createViewModel()
        val effects = collectEffects(vm)

        vm.onIntent(OnboardingIntent.OnSignInClick)
        advanceUntilIdle()

        assertEquals(listOf<OnboardingSideEffect>(OnboardingSideEffect.ShowMessage(Res.string.sign_in_unavailable)), effects)
        assertFalse(vm.screenState.value.isSigningIn)
    }

    @Test
    fun signIn_endsWhileDictating_waitsForTheWords() = runTest(testDispatcher) {
        fakeAccount.result = OnboardingSignIn.SignedIn(lists = 1)
        fakeTranscriber.gate = CompletableDeferred()
        fakeTranscriber.outcome = TranscriptionOutcome.Success("Call mum")
        val vm = createViewModel()
        vm.dictate()
        // The account corner works only on an idle screen, so the sign-in was started first in life;
        // here the order of the two results is what matters.
        runCurrent()
        assertIs<OnboardingPhase.Transcribing>(vm.screenState.value.phase)
        fakeTranscriber.gate!!.complete(Unit)
        advanceUntilIdle()
        fakeAccount.gate = CompletableDeferred()
        vm.onIntent(OnboardingIntent.OnSignInClick)
        runCurrent()
        fakeTranscriber.gate = CompletableDeferred()
        fakeTranscriber.outcome = TranscriptionOutcome.Success("and dad")
        vm.dictate()
        runCurrent()

        fakeAccount.gate!!.complete(Unit)
        advanceUntilIdle()
        assertTrue(calls.isEmpty(), "the words are still being recognised")

        fakeTranscriber.gate!!.complete(Unit)
        advanceUntilIdle()
        assertEquals(ShellLaunch.OpenCapture("Call mum and dad", signedInLists = 1), fakeShellLaunch.pending.value)
    }

    @Test
    fun signIn_endsAfterTheFirstTaskWasSent_doesNotLeaveTwice() = runTest(testDispatcher) {
        fakeAccount.result = OnboardingSignIn.SignedIn(lists = 1)
        fakeAccount.gate = CompletableDeferred()
        val vm = createViewModel()
        vm.onIntent(OnboardingIntent.OnSignInClick)
        vm.type("Call mum")
        vm.onIntent(OnboardingIntent.OnFirstTaskSend)
        advanceUntilIdle()

        fakeAccount.gate!!.complete(Unit)
        advanceUntilIdle()

        assertEquals("first_task", completedParams()[AnalyticsParams.SEED])
        assertEquals(1, calls.count { it == "nav:main" })
        assertEquals(ShellLaunch.OpenInbox(), fakeShellLaunch.pending.value)
    }

    // ── A link opened a list meanwhile ─────────────────────────────────────────

    @Test
    fun linkArrivedDuringGeneration_theReadyListDoesNotCoverIt_norCompleteTwice() = runTest(testDispatcher) {
        fakeAnalyzeRepository.blockAnalyzeUntilReleased = true
        fakeNavigator.backStack.add(AppNavRoute.WelcomeOnboarding)
        val vm = createViewModel()
        vm.toBranch()
        vm.type("Trip")
        vm.onIntent(OnboardingIntent.OnSendClick)
        runCurrent()

        // The splash opens the list of the link in place of the onboarding and completes it.
        fakeNavigator.backStack.clear()
        fakeNavigator.backStack.add(AppNavRoute.Main)
        fakeNavigator.backStack.add(AppNavRoute.ChecklistDetail(7L))
        fakeAnalyzeRepository.releaseAnalyzeGate.complete(Unit)
        advanceUntilIdle()

        assertTrue(calls.isEmpty(), "neither a second completion nor a list over the one they came for: $calls")
        assertTrue(events(AnalyticsEvents.Onboarding.COMPLETED).isEmpty())
        assertEquals("Trip", assertIs<AnalyzeInputData.RawText>(fakeAnalyzeRepository.lastInput).text)
        assertEquals("AI Name", fakeAnalyzeRepository.lastCreateName, "the list itself is kept, it waits among the others")
    }

    /** What App.kt's `leaveOnboarding` does for a link and for a text from another app. */
    private fun TestScope.appOpensSomethingElse() {
        fakeNavigator.backStack.clear()
        fakeNavigator.backStack.add(AppNavRoute.Main)
        fakeNavigator.backStack.add(AppNavRoute.Analyze(initialText = "Shared"))
        Snapshot.sendApplyNotifications()
        advanceUntilIdle()
    }

    @Test
    fun endedByALinkOrASharedText_theTypedTaskWaitsForTheInbox() = runTest(testDispatcher) {
        fakeNavigator.backStack.add(AppNavRoute.WelcomeOnboarding)
        fakeAccount.gate = CompletableDeferred()
        fakeAccount.result = OnboardingSignIn.SignedIn(lists = 1)
        val vm = createViewModel()
        vm.onIntent(OnboardingIntent.OnSignInClick)
        vm.type(" Call mum ")
        vm.onIntent(OnboardingIntent.OnDue(DraftDueIntent.OnPresetClick(DuePresetId.TOMORROW)))
        advanceUntilIdle()
        assertNull(fakeHandoff.draft)

        appOpensSomethingElse()

        assertEquals(KeptDraft("Call mum", "preset:TOMORROW_MORNING"), fakeHandoff.draft)
        val handedOver = ShellLaunch.OpenCapture("Call mum", "preset:TOMORROW_MORNING")
        assertEquals(handedOver, fakeShellLaunch.pending.value)
        assertTrue(calls.isEmpty(), "the person stays where they were taken: $calls")

        // The Inbox field shows it; a sign-in that ends only now must not bring it again.
        fakeShellLaunch.consume(handedOver)
        fakeHandoff.drop()
        fakeAccount.gate!!.complete(Unit)
        advanceUntilIdle()
        assertNull(fakeHandoff.draft)
        assertNull(fakeShellLaunch.pending.value)
    }

    @Test
    fun endedByALink_nothingTyped_nothingIsAskedFor() = runTest(testDispatcher) {
        fakeNavigator.backStack.add(AppNavRoute.WelcomeOnboarding)
        createViewModel()
        advanceUntilIdle()
        appOpensSomethingElse()
        assertNull(fakeHandoff.draft)
        assertNull(fakeShellLaunch.pending.value)
    }

    /** A list is being made of the text: made = the text is in it; failed = the text is all there is. */
    @Test
    fun endedByALinkDuringGeneration_theTextIsKeptOnlyIfNoListCameOfIt() = runTest(testDispatcher) {
        listOf(false, true).forEach { fails ->
            resetFakes()
            fakeAnalyzeRepository.blockAnalyzeUntilReleased = true
            fakeAnalyzeRepository.analyzeShouldFail = fails
            fakeNavigator.backStack.add(AppNavRoute.WelcomeOnboarding)
            val vm = createViewModel()
            vm.toBranch()
            vm.type("Trip")
            vm.onIntent(OnboardingIntent.OnSendClick)
            runCurrent()

            appOpensSomethingElse()
            assertNull(fakeHandoff.draft, "not decided yet")
            fakeAnalyzeRepository.releaseAnalyzeGate.complete(Unit)
            advanceUntilIdle()

            assertEquals(if (fails) KeptDraft("Trip") else null, fakeHandoff.draft, "generation fails: $fails")
            assertEquals(if (fails) ShellLaunch.OpenCapture("Trip") else null, fakeShellLaunch.pending.value)
        }
    }

    /** The recorder goes with the screen and says nothing: the text must not wait for it. */
    @Test
    fun endedByALinkDuringRecording_theTypedTextIsKept() = runTest(testDispatcher) {
        fakeNavigator.backStack.add(AppNavRoute.WelcomeOnboarding)
        val vm = createViewModel()
        vm.type("Call mum")
        vm.onIntent(OnboardingIntent.OnVoiceRecordingStarted)
        advanceUntilIdle()
        appOpensSomethingElse()
        assertEquals(KeptDraft("Call mum"), fakeHandoff.draft)
        assertEquals(ShellLaunch.OpenCapture("Call mum"), fakeShellLaunch.pending.value)
    }

    @Test
    fun everyOnboardingEvent_carriesTheFlowVersion() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.onIntent(OnboardingIntent.OnExampleClick(OnboardingExample.PayBill))
        advanceUntilIdle()
        vm.toBranch()
        vm.onIntent(OnboardingIntent.OnSkip)
        advanceUntilIdle()

        val own = fakeAnalyticsTracker.events.filter { it.first.startsWith("onboarding_") }
        assertTrue(own.size >= 8, "$own")
        own.forEach { (name, params) ->
            assertEquals(3, params[AnalyticsParams.FLOW_VERSION], name)
            assertEquals("ai_welcome", params[AnalyticsParams.VARIANT], name)
        }
    }

    // ── 9–12. Typed → AI ───────────────────────────────────────────────────────

    @Test
    fun typed_aiFailure_showsUnavailableBox_keepsText_noSnackbar() = runTest(testDispatcher) {
        fakeAnalyzeRepository.analyzeError = AiAnalyzeError.Network
        val vm = createViewModel()
        val effects = collectEffects(vm)
        vm.toBranch()
        vm.onIntent(OnboardingIntent.OnInputChanged("Birthday party prep"))

        vm.onIntent(OnboardingIntent.OnSendClick)
        advanceUntilIdle()

        val state = vm.screenState.value
        assertEquals(OnboardingPhase.Idle, state.phase)
        assertEquals(OnboardingAiError.Unavailable, state.aiError)
        assertEquals("Birthday party prep", state.inputText)
        assertTrue(effects.isEmpty(), "the box is the feedback, not a snackbar: $effects")
        assertFalse(fakeNavigator.navigatedToChecklistDetail)
        assertFalse(fakeUserDataRepository.onboardingMarkedPassed)
        val failed = events(AnalyticsEvents.Analyze.FAILED).single()
        assertEquals(AiEntrySource.ONBOARDING.wire, failed[AnalyticsParams.SOURCE])
        assertEquals("raw_text", failed[AnalyticsParams.INPUT_TYPE])
        assertEquals("network", failed[AnalyticsParams.FAILURE_REASON])
        val shown = events(AnalyticsEvents.Onboarding.AI_ERROR_SHOWN).single()
        assertEquals("unavailable", shown[AnalyticsParams.KIND])
    }

    @Test
    fun typed_aiFailure_thenExample_opensIt_textKept() = runTest(testDispatcher) {
        fakeAnalyzeRepository.analyzeShouldFail = true
        val vm = createViewModel()
        vm.toBranch()
        vm.onIntent(OnboardingIntent.OnInputChanged("Trip"))
        vm.onIntent(OnboardingIntent.OnSendClick)
        advanceUntilIdle()

        vm.onIntent(OnboardingIntent.OnSampleClick(SampleOrigin.AiError))
        advanceUntilIdle()

        assertEquals(OnboardingStep.Example, vm.screenState.value.step)
        assertEquals("Trip", vm.screenState.value.inputText)
        assertEquals("ai_error", events(AnalyticsEvents.Onboarding.SAMPLE_USED).single()[AnalyticsParams.ORIGIN])
        assertEquals("sample", events(AnalyticsEvents.Onboarding.FALLBACK_ACTION).single()[AnalyticsParams.ACTION])
    }

    @Test
    fun typed_aiFailure_thenPlainList_oneLineNamesAnEmptyList() = runTest(testDispatcher) {
        fakeAnalyzeRepository.analyzeShouldFail = true
        val vm = createViewModel()
        vm.toBranch()
        vm.onIntent(OnboardingIntent.OnInputChanged("  Birthday party prep  "))
        vm.onIntent(OnboardingIntent.OnSendClick)
        advanceUntilIdle()

        vm.onIntent(OnboardingIntent.OnSavePlainListClick)
        advanceUntilIdle()

        val saved = assertNotNull(fakeChecklistRepository.lastAddedChecklist)
        assertEquals("Birthday party prep", saved.name)
        assertTrue(saved.items.isEmpty(), "no tips under the person's title: ${saved.items}")
        assertTrue(saved.separateCompleted)
        assertNull(fakeActivationCoordinator.lastUserChecklistId)
        assertEquals(1, fakeAnalyzeRepository.analyzeCallCount, "the plain list never calls AI")
        assertTrue(fakeNavigator.navigatedToChecklistDetail)
        assertEquals("plain_list", completedParams()[AnalyticsParams.SEED])
        assertEquals(ChecklistSource.ONBOARDING_PLAIN.wire, events(AnalyticsEvents.Checklist.CREATED).single()[AnalyticsParams.SOURCE])
    }

    @Test
    fun plainList_severalLines_becomeItsItems() = runTest(testDispatcher) {
        fakeAnalyzeRepository.analyzeShouldFail = true
        val vm = createViewModel()
        vm.toBranch()
        vm.type("Milk\n\n  Bread \nEggs")
        vm.onIntent(OnboardingIntent.OnSendClick)
        advanceUntilIdle()

        vm.onIntent(OnboardingIntent.OnSavePlainListClick)
        advanceUntilIdle()

        val saved = assertNotNull(fakeChecklistRepository.lastAddedChecklist)
        assertEquals("resolved_text", saved.name)
        assertEquals(listOf("Milk", "Bread", "Eggs"), saved.items.map { it.text })
        assertEquals(3, events(AnalyticsEvents.Checklist.CREATED).single()[AnalyticsParams.ITEM_COUNT])
    }

    @Test
    fun plainList_createFails_keepsTheErrorBox() = runTest(testDispatcher) {
        fakeAnalyzeRepository.analyzeShouldFail = true
        val vm = createViewModel()
        val effects = collectEffects(vm)
        vm.toBranch()
        vm.onIntent(OnboardingIntent.OnInputChanged("Trip"))
        vm.onIntent(OnboardingIntent.OnSendClick)
        advanceUntilIdle()
        fakeChecklistRepository.shouldThrowOnAdd = true

        vm.onIntent(OnboardingIntent.OnSavePlainListClick)
        advanceUntilIdle()

        assertEquals(OnboardingPhase.Idle, vm.screenState.value.phase)
        assertEquals(OnboardingAiError.Unavailable, vm.screenState.value.aiError, "the sample is still offered")
        assertTrue(effects.any { it is OnboardingSideEffect.ShowSnackbar })
    }

    @Test
    fun typed_success_emitsAnalyzeStartedCompleted_andChecklistCreatedOnboardingAi() = runTest(testDispatcher) {
        fakeAnalyzeRepository.resultName = "Birthday Party"
        val vm = createViewModel()
        vm.toBranch()
        vm.onIntent(OnboardingIntent.OnInputChanged("  Birthday party prep "))

        vm.onIntent(OnboardingIntent.OnSendClick)
        advanceUntilIdle()

        assertEquals("Birthday party prep", assertIs<AnalyzeInputData.RawText>(fakeAnalyzeRepository.lastInput).text)
        assertEquals("Birthday Party", fakeAnalyzeRepository.lastCreateName)
        val started = events(AnalyticsEvents.Analyze.STARTED).single()
        assertEquals(AiEntrySource.ONBOARDING.wire, started[AnalyticsParams.SOURCE])
        assertEquals("raw_text", started[AnalyticsParams.INPUT_TYPE])
        val completed = events(AnalyticsEvents.Analyze.COMPLETED).single()
        assertEquals(AiEntrySource.ONBOARDING.wire, completed[AnalyticsParams.SOURCE])
        assertEquals(0, completed[AnalyticsParams.ITEM_COUNT])
        assertEquals(ChecklistSource.ONBOARDING_AI.wire, events(AnalyticsEvents.Checklist.CREATED).single()[AnalyticsParams.SOURCE])
        assertEquals(FakeAnalyzeRepository.CREATED_ID, fakeActivationCoordinator.lastChecklistId)
        assertEquals(FakeAnalyzeRepository.CREATED_ID, fakeNavigator.lastDetailChecklistId)
        assertTrue(fakeNavigator.lastDetailClearBackStack)
        assertEquals("typed", completedParams()[AnalyticsParams.SEED])
        // The loader stays up through navigation (no flash of Try it).
        assertIs<OnboardingPhase.Leaving>(vm.screenState.value.phase)
    }

    @Test
    fun typed_blankAiName_fallsBackToDefaultName() = runTest(testDispatcher) {
        fakeAnalyzeRepository.resultName = null
        val vm = createViewModel()
        vm.toBranch()
        vm.onIntent(OnboardingIntent.OnInputChanged("Some topic"))

        vm.onIntent(OnboardingIntent.OnSendClick)
        advanceUntilIdle()

        assertEquals("resolved_text", fakeAnalyzeRepository.lastCreateName)
    }

    @Test
    fun typed_createFails_showsBox_noActivation() = runTest(testDispatcher) {
        fakeAnalyzeRepository.createShouldFail = true
        val vm = createViewModel()
        vm.toBranch()
        vm.onIntent(OnboardingIntent.OnInputChanged("Trip"))

        vm.onIntent(OnboardingIntent.OnSendClick)
        advanceUntilIdle()

        assertEquals(OnboardingAiError.Unavailable, vm.screenState.value.aiError)
        assertNull(fakeActivationCoordinator.lastChecklistId)
        assertFalse(fakeNavigator.navigatedToChecklistDetail)
    }

    @Test
    fun typed_slowGeneration_flipsIsSlowAfter8s() = runTest(testDispatcher) {
        fakeAnalyzeRepository.blockAnalyzeUntilReleased = true
        val vm = createViewModel()
        vm.toBranch()
        vm.onIntent(OnboardingIntent.OnInputChanged("Trip"))
        vm.onIntent(OnboardingIntent.OnSendClick)
        runCurrent()
        assertEquals(OnboardingPhase.AiGenerating("Trip", isSlow = false), vm.screenState.value.phase)

        advanceTimeBy(8_001)

        assertEquals(OnboardingPhase.AiGenerating("Trip", isSlow = true), vm.screenState.value.phase)
        fakeAnalyzeRepository.releaseAnalyzeGate.complete(Unit)
        advanceUntilIdle()
    }

    @Test
    fun typed_editAfterError_clearsBox() = runTest(testDispatcher) {
        fakeAnalyzeRepository.analyzeShouldFail = true
        val vm = createViewModel()
        vm.toBranch()
        vm.onIntent(OnboardingIntent.OnInputChanged("Trip"))
        vm.onIntent(OnboardingIntent.OnSendClick)
        advanceUntilIdle()
        assertNotNull(vm.screenState.value.aiError)

        vm.onIntent(OnboardingIntent.OnInputChanged("Trip to Rome"))

        assertNull(vm.screenState.value.aiError)
    }

    @Test
    fun typed_analyzeEvents_carryOnboardingSurface() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.toBranch()
        vm.onIntent(OnboardingIntent.OnInputChanged("Trip"))

        vm.onIntent(OnboardingIntent.OnSendClick)
        advanceUntilIdle()

        // The in-place analysis is told apart from an Analyze screen opened from onboarding (same
        // source, no surface) — CSAT skips only this one.
        val surface = AnalyticsEvents.Analyze.SURFACE_ONBOARDING
        assertEquals(surface, events(AnalyticsEvents.Analyze.STARTED).single()[AnalyticsParams.SURFACE])
        assertEquals(surface, events(AnalyticsEvents.Analyze.COMPLETED).single()[AnalyticsParams.SURFACE])
    }

    @Test
    fun typed_restored_editedText_generatesAgain() = runTest(testDispatcher) {
        val handle = SavedStateHandle()
        val vm1 = createViewModel(savedStateHandle = handle)
        vm1.toBranch()
        vm1.onIntent(OnboardingIntent.OnInputChanged("Trip"))
        vm1.onIntent(OnboardingIntent.OnSendClick)
        advanceUntilIdle()
        assertEquals(1, fakeAnalyzeRepository.analyzeCallCount)

        val vm2 = createViewModel(savedStateHandle = handle)
        vm2.onIntent(OnboardingIntent.OnInputChanged("Trip to Rome"))
        vm2.onIntent(OnboardingIntent.OnSendClick)
        advanceUntilIdle()

        assertEquals(2, fakeAnalyzeRepository.analyzeCallCount, "an edited goal is a new request, not the old list")
        assertEquals("Trip to Rome", assertIs<AnalyzeInputData.RawText>(fakeAnalyzeRepository.lastInput).text)
        assertEquals(2, events(AnalyticsEvents.Checklist.CREATED).size)
        assertTrue(fakeNavigator.navigatedToChecklistDetail)
    }

    @Test
    fun typed_restored_sameText_reusesList() = runTest(testDispatcher) {
        fakeUserDataRepository.throwOnNextUpdate = true
        val handle = SavedStateHandle()
        val vm1 = createViewModel(savedStateHandle = handle)
        vm1.toBranch()
        vm1.onIntent(OnboardingIntent.OnInputChanged("Trip"))
        vm1.onIntent(OnboardingIntent.OnSendClick)
        advanceUntilIdle()

        createViewModel(savedStateHandle = handle).onIntent(OnboardingIntent.OnSendClick)
        advanceUntilIdle()

        assertEquals(1, fakeAnalyzeRepository.analyzeCallCount, "I6: same text → no second AI call")
        assertEquals(1, events(AnalyticsEvents.Checklist.CREATED).size)
        assertEquals(FakeAnalyzeRepository.CREATED_ID, fakeNavigator.lastDetailChecklistId)
    }

    @Test
    fun typed_analyzeThrows_emitsFailed_andShowsBox() = runTest(testDispatcher) {
        fakeAnalyzeRepository.analyzeThrows = IllegalStateException("boom")
        val vm = createViewModel()
        vm.toBranch()
        vm.onIntent(OnboardingIntent.OnInputChanged("Trip"))

        vm.onIntent(OnboardingIntent.OnSendClick)
        advanceUntilIdle()

        assertEquals(1, events(AnalyticsEvents.Analyze.STARTED).size)
        val failed = events(AnalyticsEvents.Analyze.FAILED).single()
        assertEquals(AiEntrySource.ONBOARDING.wire, failed[AnalyticsParams.SOURCE])
        assertEquals("boom", failed[AnalyticsParams.ERROR])
        assertTrue(events(AnalyticsEvents.Analyze.COMPLETED).isEmpty())
        assertEquals(OnboardingPhase.Idle, vm.screenState.value.phase)
        assertEquals(OnboardingAiError.Unavailable, vm.screenState.value.aiError)
        assertEquals(1, events(AnalyticsEvents.Onboarding.AI_ERROR_SHOWN).size)
    }

    // ── 13. Empty send ─────────────────────────────────────────────────────────

    @Test
    fun emptySend_showsHint_noAiCall() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.toBranch()
        vm.onIntent(OnboardingIntent.OnInputChanged("   "))

        vm.onIntent(OnboardingIntent.OnSendClick)
        advanceUntilIdle()

        assertTrue(vm.screenState.value.showEmptyInputHint)
        assertEquals(OnboardingPhase.Idle, vm.screenState.value.phase)
        assertEquals(0, fakeAnalyzeRepository.analyzeCallCount)
        assertEquals(0, fakeChecklistRepository.addChecklistCallCount)

        vm.onIntent(OnboardingIntent.OnInputChanged("T"))
        assertFalse(vm.screenState.value.showEmptyInputHint, "the next keystroke clears the hint")
    }

    // ── Chip ───────────────────────────────────────────────────────────────────

    @Test
    fun chip_createsPresetInOneTap_noAi_andOpensIt() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.toBranch()

        vm.onIntent(OnboardingIntent.OnStarterChipClick(WelcomeStarterTemplate.TRIP))
        advanceUntilIdle()

        val saved = assertNotNull(fakeChecklistRepository.lastAddedChecklist)
        assertEquals("resolved_text", saved.name)
        assertEquals(WelcomeStarterTemplate.TRIP.itemRes.size, saved.items.size)
        assertTrue(saved.separateCompleted)
        assertEquals(0, fakeAnalyzeRepository.analyzeCallCount)
        assertNull(fakeActivationCoordinator.lastUserChecklistId)
        assertTrue(fakeNavigator.navigatedToChecklistDetail)
        assertEquals(0, fakeChecklistRepository.ensureInboxCallCount, "a chip is its own project, not Inbox tips")
        assertEquals("trip", events(AnalyticsEvents.Onboarding.CHIP_TAPPED).single()[AnalyticsParams.KEY])
        assertEquals(ChecklistSource.ONBOARDING_CHIP.wire, events(AnalyticsEvents.Checklist.CREATED).single()[AnalyticsParams.SOURCE])
        assertEquals("chip", completedParams()[AnalyticsParams.SEED])
    }

    @Test
    fun chip_doubleTap_insertsOnce() = runTest(testDispatcher) {
        fakeChecklistRepository.blockAddUntilReleased = true
        val vm = createViewModel()
        vm.toBranch()

        vm.onIntent(OnboardingIntent.OnStarterChipClick(WelcomeStarterTemplate.TRIP))
        runCurrent()
        vm.onIntent(OnboardingIntent.OnStarterChipClick(WelcomeStarterTemplate.GROCERIES))
        fakeChecklistRepository.releaseAddGate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, fakeChecklistRepository.addChecklistCallCount)
    }

    // ── 14–16. Call / Chat ─────────────────────────────────────────────────────

    @Test
    fun call_hiddenWhenUnavailable() = runTest(testDispatcher) {
        val vm = createViewModel(isCallAvailable = false)
        vm.toBranch(OnboardingMode.Talk)

        vm.onIntent(OnboardingIntent.OnCallClick)
        advanceUntilIdle()

        assertFalse(vm.screenState.value.isCallAvailable)
        assertNull(fakeShellLaunch.pending.value)
        assertTrue(calls.none { it.startsWith("nav:") })
        assertTrue(events(AnalyticsEvents.Onboarding.CALL_TAPPED).isEmpty())
        assertTrue(events(AnalyticsEvents.Onboarding.COMPLETED).isEmpty())
    }

    @Test
    fun call_available_requestsStartVoiceCall_thenCompletes_thenMain() = runTest(testDispatcher) {
        val vm = createViewModel(isCallAvailable = true)
        vm.toBranch(OnboardingMode.Talk)

        vm.onIntent(OnboardingIntent.OnCallClick)
        advanceUntilIdle()

        assertEquals(ShellLaunch.StartVoiceCall, fakeShellLaunch.pending.value)
        assertCompletedBeforeNavigation()
        assertTrue(fakeNavigator.navigatedToMainScreen)
        assertEquals(1, events(AnalyticsEvents.Onboarding.CALL_TAPPED).size)
        assertEquals("call", completedParams()[AnalyticsParams.SEED])
    }

    @Test
    fun chat_withText_requestsOpenChatWithTrimmedPrefill_autoSent() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.toBranch(OnboardingMode.Talk)
        vm.onIntent(OnboardingIntent.OnInputChanged("  Plan my week \n"))

        vm.onIntent(OnboardingIntent.OnChatClick)
        advanceUntilIdle()

        // Owner decision Q2 (2026-11-17): the user pressed Send on Talk — the chat receives it SENT.
        assertEquals(ShellLaunch.OpenChat(prefill = "Plan my week", autoSend = true), fakeShellLaunch.pending.value)
        assertEquals(0, fakeAnalyzeRepository.analyzeCallCount)
        assertTrue(fakeNavigator.navigatedToMainScreen)
        assertEquals("true", events(AnalyticsEvents.Onboarding.CHAT_TAPPED).single()[AnalyticsParams.PREFILLED])
        assertEquals("chat", completedParams()[AnalyticsParams.SEED])
    }

    @Test
    fun chat_empty_prefillNull() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.toBranch(OnboardingMode.Talk)

        vm.onIntent(OnboardingIntent.OnChatClick)
        advanceUntilIdle()

        assertEquals(ShellLaunch.OpenChat(prefill = null, autoSend = false), fakeShellLaunch.pending.value)
        assertEquals("false", events(AnalyticsEvents.Onboarding.CHAT_TAPPED).single()[AnalyticsParams.PREFILLED])
    }

    @Test
    fun chat_completionFails_theChatStillOpens() = runTest(testDispatcher) {
        fakeUserDataRepository.throwOnNextUpdate = true
        val vm = createViewModel()
        vm.toBranch(OnboardingMode.Talk)

        vm.onIntent(OnboardingIntent.OnChatClick)
        advanceUntilIdle()

        // The request and the navigation go together, never one without the other.
        assertEquals(ShellLaunch.OpenChat(), fakeShellLaunch.pending.value)
        assertTrue(fakeNavigator.navigatedToMainScreen)
    }

    // ── 17. Own file ───────────────────────────────────────────────────────────

    @Test
    fun ownFile_navigatesToAnalyzeWithInput_onboardingSource_afterCompletion() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.toBranch(OnboardingMode.Attach)

        vm.onIntent(OnboardingIntent.OnOwnSourceClick(AnalyzeInputKind.PHOTO))
        advanceUntilIdle()

        assertEquals(AnalyzeInputKind.PHOTO to AiEntrySource.ONBOARDING, fakeNavigator.lastAnalyzeWithInput)
        assertCompletedBeforeNavigation()
        // Home first, then Analyze on top: back from Analyze lands on Inbox, never on onboarding.
        assertEquals(listOf("nav:main", "nav:analyze"), calls.filter { it.startsWith("nav:") })
        assertTrue(fakeNavigator.lastMainClearBackStack)
        assertEquals("own_file_photo", completedParams()[AnalyticsParams.SEED])
        assertEquals("false", completedParams()[AnalyticsParams.CHECKLIST_CREATED])
        val door = events(AnalyticsEvents.AiEntry.TAPPED).single()
        assertEquals("analyze", door[AnalyticsParams.DESTINATION])
        assertEquals(AiEntrySource.ONBOARDING.wire, door[AnalyticsParams.SOURCE])
        assertEquals("photo", door[AnalyticsParams.INPUT_TYPE])
        assertEquals(0, fakeChecklistRepository.addChecklistCallCount)
    }

    // ── 18–19. Steps ───────────────────────────────────────────────────────────

    @Test
    fun back_fromBranch_keepsText_andIsNoOpOnFirstTask() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.onIntent(OnboardingIntent.OnBack)
        assertEquals(OnboardingStep.FirstTask, vm.screenState.value.step)

        vm.toBranch()
        vm.onIntent(OnboardingIntent.OnInputChanged("Trip"))
        vm.onIntent(OnboardingIntent.OnBack)

        assertEquals(OnboardingStep.FirstTask, vm.screenState.value.step)
        assertEquals("Trip", vm.screenState.value.inputText)
    }

    @Test
    fun stepCompleted_bothSteps_withNumericIndex() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.toBranch()

        vm.onIntent(OnboardingIntent.OnStarterChipClick(WelcomeStarterTemplate.TODO))
        advanceUntilIdle()

        val completedSteps = events(AnalyticsEvents.Onboarding.STEP_COMPLETED)
        assertEquals(listOf<Any?>(1, 2), completedSteps.map { it[AnalyticsParams.STEP_INDEX] })
        // `try_it` split into write / attach / talk (owner, 2026-11-17); the index stays 2.
        assertEquals(listOf<Any?>("first_task", "write"), completedSteps.map { it[AnalyticsParams.STEP] })
        assertTrue(completedSteps.all { it[AnalyticsParams.STEP_COUNT] == 2 })
        assertEquals(listOf<Any?>(1, 2), events(AnalyticsEvents.Onboarding.STEP_VIEWED).map { it[AnalyticsParams.STEP_INDEX] })
    }

    // ── 20. Busy ───────────────────────────────────────────────────────────────

    @Test
    fun busy_ignoresAllActions() = runTest(testDispatcher) {
        fakeAnalyzeRepository.blockAnalyzeUntilReleased = true
        val vm = createViewModel()
        vm.toBranch()
        vm.onIntent(OnboardingIntent.OnInputChanged("Trip"))
        vm.onIntent(OnboardingIntent.OnSendClick)
        runCurrent()
        val busy = vm.screenState.value
        assertIs<OnboardingPhase.AiGenerating>(busy.phase)

        listOf(
            OnboardingIntent.OnSendClick,
            OnboardingIntent.OnBack,
            OnboardingIntent.OnSkip,
            OnboardingIntent.OnSampleClick(SampleOrigin.Card),
            OnboardingIntent.OnOwnSourceClick(AnalyzeInputKind.PDF),
            OnboardingIntent.OnStarterChipClick(WelcomeStarterTemplate.TRIP),
            OnboardingIntent.OnSavePlainListClick,
            OnboardingIntent.OnChatClick,
            OnboardingIntent.OnCallClick,
            OnboardingIntent.OnModeClick(OnboardingMode.Talk, OnboardingModeSource.Tile),
            OnboardingIntent.OnSplitClick,
            OnboardingIntent.OnExampleRead,
            OnboardingIntent.OnExampleNext(OnboardingExampleNext.Write),
            OnboardingIntent.OnStartSheetOpen,
            OnboardingIntent.OnFirstTaskSend,
            OnboardingIntent.OnExampleClick(OnboardingExample.CallMum),
            OnboardingIntent.OnImportantToggle,
            OnboardingIntent.OnDue(DraftDueIntent.OnLeadClick),
            OnboardingIntent.OnSignInClick,
            OnboardingIntent.OnTalkStarterClick(OnboardingTalkStarter.PlanWeek),
            OnboardingIntent.OnVoiceRecordingStarted,
        ).forEach { vm.onIntent(it) }
        runCurrent()

        assertEquals(busy, vm.screenState.value)
        assertEquals(1, fakeAnalyzeRepository.analyzeCallCount)
        assertEquals(0, fakeChecklistRepository.addChecklistCallCount)
        assertTrue(calls.isEmpty(), "no completion, no navigation: $calls")
        assertNull(fakeShellLaunch.pending.value)
        assertEquals(0, fakeTranscriber.calls.size)
        assertEquals(0, fakeAccount.calls)
        fakeAnalyzeRepository.releaseAnalyzeGate.complete(Unit)
        advanceUntilIdle()
    }

    // ── 21. Process death ──────────────────────────────────────────────────────

    @Test
    fun processDeath_restoresStepAndText_andCreatedIdPreventsDuplicate() = runTest(testDispatcher) {
        val handle = SavedStateHandle()
        fakeUserDataRepository.throwOnNextUpdate = true // the list lands, completion fails: onboarding comes back
        val vm1 = createViewModel(savedStateHandle = handle)
        vm1.toBranch()
        vm1.onIntent(OnboardingIntent.OnInputChanged("draft"))
        vm1.onIntent(OnboardingIntent.OnStarterChipClick(WelcomeStarterTemplate.TRIP))
        advanceUntilIdle()
        assertEquals(1, fakeChecklistRepository.addChecklistCallCount)

        // Process death: a new VM over the same SavedStateHandle.
        val vm2 = createViewModel(savedStateHandle = handle)
        assertEquals(OnboardingStep.Write, vm2.screenState.value.step)
        assertEquals("draft", vm2.screenState.value.inputText)
        assertEquals(OnboardingPhase.Idle, vm2.screenState.value.phase)
        assertEquals(1, events(AnalyticsEvents.Onboarding.STARTED).size, "no second onboarding_started")

        vm2.onIntent(OnboardingIntent.OnStarterChipClick(WelcomeStarterTemplate.TRIP))
        advanceUntilIdle()

        assertEquals(1, fakeChecklistRepository.addChecklistCallCount, "the stored id is reused (I6)")
        assertEquals(1L, fakeNavigator.lastDetailChecklistId)
        assertEquals(1, events(AnalyticsEvents.Onboarding.COMPLETED).size, "no second onboarding_completed (I5)")
        assertEquals(1, events(AnalyticsEvents.Checklist.CREATED).size)
    }

    // ══ 2026-11-17: one screen per choice, voice dictation, auto-sent chat hand-off ══════════════
    // FEATURE_SPEC docs/designs/onboarding-steps-2026-11-17/FEATURE_SPEC.md §8.

    // ── S1. Each row of the start sheet opens its own screen ───────────────────

    @Test
    fun startSheetRow_opensItsOwnScreen_stepIndex2_andModeSelected() = runTest(testDispatcher) {
        OnboardingMode.entries.forEach { mode ->
            resetFakes()
            val vm = createViewModel()

            vm.onIntent(OnboardingIntent.OnStartSheetOpen)
            assertTrue(vm.screenState.value.isStartSheetOpen)
            vm.onIntent(OnboardingIntent.OnModeClick(mode, OnboardingModeSource.Sheet))
            // A second tap lands on the branch (the step changed synchronously): no second event.
            vm.onIntent(OnboardingIntent.OnModeClick(mode, OnboardingModeSource.Sheet))

            assertEquals(mode.step, vm.screenState.value.step, "row $mode")
            assertFalse(vm.screenState.value.isStartSheetOpen)
            assertEquals(1, events(AnalyticsEvents.Onboarding.START_SHEET_OPENED).size)
            val selected = events(AnalyticsEvents.Onboarding.MODE_SELECTED).single()
            assertEquals(mode.wire, selected[AnalyticsParams.MODE])
            assertEquals("sheet", selected[AnalyticsParams.SOURCE])
            val viewed = events(AnalyticsEvents.Onboarding.STEP_VIEWED).last()
            assertEquals(mode.step.wire, viewed[AnalyticsParams.STEP])
            assertEquals(2, viewed[AnalyticsParams.STEP_INDEX])
            assertEquals(2, viewed[AnalyticsParams.STEP_COUNT])
            assertEquals("first_task", events(AnalyticsEvents.Onboarding.STEP_COMPLETED).single()[AnalyticsParams.STEP])
        }
    }

    // ── S2. Back from every branch → the first screen, text kept, branch-only UI cleared ──

    @Test
    fun back_fromEveryBranch_returnsToFirstTask_keepsText_clearsBoxAndHints() = runTest(testDispatcher) {
        OnboardingMode.entries.forEach { mode ->
            resetFakes()
            fakeAnalyzeRepository.analyzeShouldFail = true
            val vm = createViewModel()
            vm.toBranch(OnboardingMode.Write)
            vm.onIntent(OnboardingIntent.OnInputChanged("Trip"))
            vm.onIntent(OnboardingIntent.OnSendClick)
            advanceUntilIdle()
            assertNotNull(vm.screenState.value.aiError)
            vm.onIntent(OnboardingIntent.OnBack)
            assertNull(vm.screenState.value.aiError, "the box belongs to Write (I3)")
            vm.toBranch(mode)

            vm.onIntent(OnboardingIntent.OnBack)

            val state = vm.screenState.value
            assertEquals(OnboardingStep.FirstTask, state.step, "back from $mode")
            assertEquals("Trip", state.inputText, "the goal is shared by Write and Talk and survives back")
            assertNull(state.aiError)
            assertFalse(state.showEmptyInputHint)
            assertFalse(state.showVoiceTooShortHint)
        }
    }

    @Test
    fun typedOnWrite_carriesIntoTalk_andTalkSendAutoSendsIt() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.toBranch(OnboardingMode.Write)
        vm.onIntent(OnboardingIntent.OnInputChanged("Plan my week"))
        vm.onIntent(OnboardingIntent.OnBack)
        vm.toBranch(OnboardingMode.Talk)

        vm.onIntent(OnboardingIntent.OnChatClick)
        advanceUntilIdle()

        assertEquals(ShellLaunch.OpenChat(prefill = "Plan my week", autoSend = true), fakeShellLaunch.pending.value)
        assertEquals(0, fakeAnalyzeRepository.analyzeCallCount, "the chat owns the AI call, not onboarding")
        assertEquals("talk", events(AnalyticsEvents.Onboarding.STEP_COMPLETED).last()[AnalyticsParams.STEP])
    }

    // ── S3. "Show me an example" from the start sheet ──────────────────────────────

    @Test
    fun startSheetExample_closesTheSheet_andIsNotAWayToStart() = runTest(testDispatcher) {
        val vm = createViewModel()

        vm.onIntent(OnboardingIntent.OnStartSheetOpen)
        vm.onIntent(OnboardingIntent.OnSampleClick(SampleOrigin.StartSheet))

        assertFalse(vm.screenState.value.isStartSheetOpen)
        assertEquals(OnboardingStep.Example, vm.screenState.value.step)
        assertTrue(events(AnalyticsEvents.Onboarding.MODE_SELECTED).isEmpty())
        assertTrue(events(AnalyticsEvents.Onboarding.FALLBACK_ACTION).isEmpty(), "not a fallback")
    }

    @Test
    fun exitsThatDoNotUseTheTypedText_keepItForTheInbox() = runTest(testDispatcher) {
        val exits: List<Triple<OnboardingMode, OnboardingIntent, ShellLaunch?>> = listOf(
            Triple(OnboardingMode.Attach, OnboardingIntent.OnOwnSourceClick(AnalyzeInputKind.PHOTO), null),
            Triple(OnboardingMode.Write, OnboardingIntent.OnStarterChipClick(WelcomeStarterTemplate.TRIP), null),
            Triple(
                OnboardingMode.Talk,
                OnboardingIntent.OnTalkStarterClick(OnboardingTalkStarter.PackTrip),
                ShellLaunch.OpenChat("resolved_text", autoSend = true),
            ),
            Triple(OnboardingMode.Talk, OnboardingIntent.OnCallClick, ShellLaunch.StartVoiceCall),
        )
        val handedOver = ShellLaunch.OpenCapture("Call mum", "preset:TOMORROW_MORNING")
        exits.forEach { (mode, exit, goesFirst) ->
            resetFakes()
            val vm = createViewModel()
            vm.type(" Call mum ")
            vm.onIntent(OnboardingIntent.OnDue(DraftDueIntent.OnPresetClick(DuePresetId.TOMORROW)))
            vm.toBranch(mode)

            vm.onIntent(exit)
            advanceUntilIdle()

            assertEquals(KeptDraft("Call mum", "preset:TOMORROW_MORNING"), fakeHandoff.draft, "$exit: on disk")
            assertEquals(FirstInputPrompt.Done, fakeHandoff.prompt, "$exit")
            if (goesFirst != null) {
                assertEquals(goesFirst, fakeShellLaunch.pending.value, "$exit")
                fakeShellLaunch.consume(goesFirst)
                advanceUntilIdle()
            }
            assertEquals(handedOver, fakeShellLaunch.pending.value, "$exit: in the shell")
        }
    }

    /** What the list, the task or the message is made of does not come back as a draft. */
    @Test
    fun exitsThatUseTheTypedText_doNotLeaveItInTheInboxToo() = runTest(testDispatcher) {
        val exits = listOf(
            null to OnboardingIntent.OnFirstTaskSend,
            OnboardingMode.Write to OnboardingIntent.OnSendClick,
            OnboardingMode.Write to OnboardingIntent.OnSavePlainListClick,
            OnboardingMode.Talk to OnboardingIntent.OnChatClick,
        )
        exits.forEach { (mode, exit) ->
            resetFakes()
            val vm = createViewModel()
            vm.type("Call mum")
            mode?.let { vm.toBranch(it) }

            vm.onIntent(exit)
            advanceUntilIdle()

            assertNull(fakeHandoff.draft, "$exit")
            assertFalse(fakeShellLaunch.pending.value is ShellLaunch.OpenCapture, "$exit")
        }
    }

    // ── S4. Talk starters: sent in the chat at once ────────────────────────────

    @Test
    fun talkStarter_opensChatWithItsTextAlreadySent() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.toBranch(OnboardingMode.Talk)
        vm.onIntent(OnboardingIntent.OnInputChanged("ignored draft"))

        vm.onIntent(OnboardingIntent.OnTalkStarterClick(OnboardingTalkStarter.PackTrip))
        advanceUntilIdle()

        // The fake resolver stands in for getString(onboarding_talk_starter_2).
        assertEquals(ShellLaunch.OpenChat(prefill = "resolved_text", autoSend = true), fakeShellLaunch.pending.value)
        assertCompletedBeforeNavigation()
        assertTrue(fakeNavigator.navigatedToMainScreen)
        assertEquals("pack_trip", events(AnalyticsEvents.Onboarding.STARTER_TAPPED).single()[AnalyticsParams.KEY])
        assertEquals("chat", completedParams()[AnalyticsParams.SEED])
        assertEquals("talk", events(AnalyticsEvents.Onboarding.STEP_COMPLETED).last()[AnalyticsParams.STEP])
    }

    @Test
    fun talkStarter_completionFails_theChatStillOpensWithIt() = runTest(testDispatcher) {
        fakeUserDataRepository.throwOnNextUpdate = true
        val vm = createViewModel()
        vm.toBranch(OnboardingMode.Talk)

        vm.onIntent(OnboardingIntent.OnTalkStarterClick(OnboardingTalkStarter.PlanWeek))
        advanceUntilIdle()

        assertEquals(ShellLaunch.OpenChat("resolved_text", autoSend = true), fakeShellLaunch.pending.value)
        assertTrue(fakeNavigator.navigatedToMainScreen)
        assertEquals(1, events(AnalyticsEvents.Onboarding.COMPLETED).size)
    }

    // ── S5. Voice dictation: hold → clip → transcript in the field, NOT sent ──

    @Test
    fun voice_onWrite_transcriptLandsInField_nothingSent() = runTest(testDispatcher) {
        fakeTranscriber.gate = CompletableDeferred()
        fakeTranscriber.outcome = TranscriptionOutcome.Success("buy milk and eggs")
        val handle = SavedStateHandle()
        val vm = createViewModel(savedStateHandle = handle)
        vm.toBranch(OnboardingMode.Write)

        vm.onIntent(OnboardingIntent.OnVoiceRecordingStarted)
        assertEquals(OnboardingPhase.Recording(OnboardingStep.Write), vm.screenState.value.phase)
        assertTrue(vm.screenState.value.isRecording)

        vm.onIntent(OnboardingIntent.OnVoiceRecordingStopped("/tmp/clip.m4a", mimeType = "audio/webm"))
        runCurrent()
        assertEquals(OnboardingPhase.Transcribing(OnboardingStep.Write), vm.screenState.value.phase)
        assertTrue(vm.screenState.value.isTranscribing)

        fakeTranscriber.gate!!.complete(Unit)
        advanceUntilIdle()

        val state = vm.screenState.value
        assertEquals(OnboardingPhase.Idle, state.phase)
        assertEquals("buy milk and eggs", state.inputText)
        assertEquals(listOf("/tmp/clip.m4a" to "audio/webm"), fakeTranscriber.calls)
        assertEquals(0, fakeAnalyzeRepository.analyzeCallCount, "the user presses Send themselves")
        assertNull(fakeShellLaunch.pending.value)
        assertTrue(calls.isEmpty(), "no completion, no navigation: $calls")
        val voice = events(AnalyticsEvents.Onboarding.VOICE_RECORDED).single()
        assertEquals("write", voice[AnalyticsParams.SCREEN])
        assertEquals("transcribed", voice[AnalyticsParams.OUTCOME])
        // Process death after the transcript: it is restored like typed text.
        assertEquals("buy milk and eggs", createViewModel(savedStateHandle = handle).screenState.value.inputText)
    }

    @Test
    fun voice_appendsToTypedText_thenSendGeneratesFromBoth() = runTest(testDispatcher) {
        fakeTranscriber.outcome = TranscriptionOutcome.Success("for Sunday")
        val vm = createViewModel()
        vm.toBranch(OnboardingMode.Write)
        vm.onIntent(OnboardingIntent.OnInputChanged("Groceries "))

        vm.onIntent(OnboardingIntent.OnVoiceRecordingStarted)
        vm.onIntent(OnboardingIntent.OnVoiceRecordingStopped("/tmp/clip.m4a"))
        advanceUntilIdle()
        vm.onIntent(OnboardingIntent.OnSendClick)
        advanceUntilIdle()

        assertEquals("Groceries for Sunday", assertIs<AnalyzeInputData.RawText>(fakeAnalyzeRepository.lastInput).text)
        assertEquals("typed", completedParams()[AnalyticsParams.SEED])
    }

    @Test
    fun voice_onTalk_thenSend_autoSendsTheTranscriptInTheChat() = runTest(testDispatcher) {
        fakeTranscriber.outcome = TranscriptionOutcome.Success("plan my week")
        val vm = createViewModel()
        vm.toBranch(OnboardingMode.Talk)

        vm.onIntent(OnboardingIntent.OnVoiceRecordingStarted)
        vm.onIntent(OnboardingIntent.OnVoiceRecordingStopped("/tmp/clip.m4a"))
        advanceUntilIdle()
        assertNull(fakeShellLaunch.pending.value, "dictation only fills the field")

        vm.onIntent(OnboardingIntent.OnChatClick)
        advanceUntilIdle()

        assertEquals(ShellLaunch.OpenChat(prefill = "plan my week", autoSend = true), fakeShellLaunch.pending.value)
        assertEquals("talk", events(AnalyticsEvents.Onboarding.VOICE_RECORDED).single()[AnalyticsParams.SCREEN])
    }

    @Test
    fun voice_transcriptionFails_keepsTextEditable_withSnackbarPerCause() = runTest(testDispatcher) {
        val cases = listOf(
            TranscriptionOutcome.NetworkError to OnboardingSnackbar.TRANSCRIBE_ERROR,
            TranscriptionOutcome.ServiceError to OnboardingSnackbar.TRANSCRIBE_ERROR,
            TranscriptionOutcome.NotRegistered to OnboardingSnackbar.TRANSCRIBE_ERROR,
            TranscriptionOutcome.FileMissing to OnboardingSnackbar.TRANSCRIBE_ERROR,
            TranscriptionOutcome.EmptyTranscript to OnboardingSnackbar.TRANSCRIBE_EMPTY,
            TranscriptionOutcome.InsufficientCredits to OnboardingSnackbar.NO_CREDITS,
        )
        cases.forEach { (outcome, snackbar) ->
            resetFakes()
            fakeTranscriber.outcome = outcome
            val vm = createViewModel()
            val effects = collectEffects(vm)
            vm.toBranch(OnboardingMode.Write)
            vm.onIntent(OnboardingIntent.OnInputChanged("Trip"))

            vm.onIntent(OnboardingIntent.OnVoiceRecordingStarted)
            vm.onIntent(OnboardingIntent.OnVoiceRecordingStopped("/tmp/clip.m4a"))
            advanceUntilIdle()

            val state = vm.screenState.value
            assertEquals(OnboardingPhase.Idle, state.phase, "$outcome")
            assertEquals("Trip", state.inputText, "$outcome: the typed text survives a failed dictation")
            assertEquals(listOf<OnboardingSideEffect>(OnboardingSideEffect.ShowSnackbar(snackbar)), effects.toList(), "$outcome")
            assertNull(state.aiError, "a dictation failure is not the AI-list box")
            // Still editable and usable: the field takes text and Send works.
            vm.onIntent(OnboardingIntent.OnInputChanged("Trip to Rome"))
            assertEquals("Trip to Rome", vm.screenState.value.inputText)
        }
    }

    @Test
    fun voice_transcriberThrows_isTreatedAsAFailure_notACrash() = runTest(testDispatcher) {
        fakeTranscriber.throws = IllegalStateException("boom")
        val vm = createViewModel()
        val effects = collectEffects(vm)
        vm.toBranch(OnboardingMode.Talk)

        vm.onIntent(OnboardingIntent.OnVoiceRecordingStarted)
        vm.onIntent(OnboardingIntent.OnVoiceRecordingStopped("/tmp/clip.m4a"))
        advanceUntilIdle()

        assertEquals(OnboardingPhase.Idle, vm.screenState.value.phase)
        assertTrue(effects.contains(OnboardingSideEffect.ShowSnackbar(OnboardingSnackbar.TRANSCRIBE_ERROR)))
        assertEquals("service_error", events(AnalyticsEvents.Onboarding.VOICE_RECORDED).single()[AnalyticsParams.OUTCOME])
    }

    @Test
    fun voice_pressEndedWithoutAudio_answersEveryReason_neverTranscribes() = runTest(testDispatcher) {
        val cases: List<Triple<OnboardingVoiceStop?, String?, String>> = listOf(
            // stop, snackbar, analytics outcome
            Triple(null, null, "cancelled"),
            Triple(OnboardingVoiceStop.UserCancelled, null, "cancelled"),
            Triple(OnboardingVoiceStop.TooShort, null, "too_short"),
            Triple(OnboardingVoiceStop.PermissionDenied, OnboardingSnackbar.MIC_DENIED, "permission_denied"),
            Triple(OnboardingVoiceStop.PermissionJustGranted, OnboardingSnackbar.MIC_HOLD_AGAIN, "permission_just_granted"),
            Triple(OnboardingVoiceStop.RecorderError, OnboardingSnackbar.RECORDING_FAILED, "recorder_error"),
        )
        cases.forEach { (stop, snackbar, outcome) ->
            resetFakes()
            val vm = createViewModel()
            val effects = collectEffects(vm)
            vm.toBranch(OnboardingMode.Write)
            vm.onIntent(OnboardingIntent.OnInputChanged("Trip"))

            vm.onIntent(OnboardingIntent.OnVoiceRecordingStarted)
            vm.onIntent(OnboardingIntent.OnVoiceRecordingStopped(recordingPath = null, stop = stop))
            advanceUntilIdle()

            val state = vm.screenState.value
            assertEquals(OnboardingPhase.Idle, state.phase, "$stop: the recording state drops")
            assertEquals("Trip", state.inputText)
            assertEquals(stop == OnboardingVoiceStop.TooShort, state.showVoiceTooShortHint, "$stop")
            assertEquals(listOfNotNull(snackbar?.let { OnboardingSideEffect.ShowSnackbar(it) }), effects.toList(), "$stop")
            assertTrue(fakeTranscriber.calls.isEmpty(), "$stop: no audio, no credit")
            assertEquals(outcome, events(AnalyticsEvents.Onboarding.VOICE_RECORDED).single()[AnalyticsParams.OUTCOME])
        }
    }

    @Test
    fun voice_tooShortHint_clearedByTypingOrANewPress() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.toBranch(OnboardingMode.Write)
        vm.onIntent(OnboardingIntent.OnVoiceRecordingStarted)
        vm.onIntent(OnboardingIntent.OnVoiceRecordingStopped(null, stop = OnboardingVoiceStop.TooShort))
        assertTrue(vm.screenState.value.showVoiceTooShortHint)

        vm.onIntent(OnboardingIntent.OnVoiceRecordingStarted)
        assertFalse(vm.screenState.value.showVoiceTooShortHint, "a new press clears it")
        vm.onIntent(OnboardingIntent.OnVoiceRecordingStopped(null, stop = OnboardingVoiceStop.TooShort))
        vm.onIntent(OnboardingIntent.OnInputChanged("T"))
        assertFalse(vm.screenState.value.showVoiceTooShortHint, "typing clears it")
    }

    @Test
    fun voice_releaseBeforeStart_dropsRecordingAtOnce_terminalStillAnswers() = runTest(testDispatcher) {
        val vm = createViewModel()
        val effects = collectEffects(vm)
        vm.toBranch(OnboardingMode.Talk)
        vm.onIntent(OnboardingIntent.OnVoiceRecordingStarted)

        // Finger up while the permission prompt is still on screen.
        vm.onIntent(OnboardingIntent.OnVoicePressReleasedBeforeStart)
        assertEquals(OnboardingPhase.Idle, vm.screenState.value.phase)
        assertTrue(effects.isEmpty(), "not an outcome yet")

        // The prompt is answered "deny": the press's single terminal callback.
        vm.onIntent(OnboardingIntent.OnVoiceRecordingStopped(null, stop = OnboardingVoiceStop.PermissionDenied))
        advanceUntilIdle()

        assertEquals(listOf<OnboardingSideEffect>(OnboardingSideEffect.ShowSnackbar(OnboardingSnackbar.MIC_DENIED)), effects.toList())
        assertEquals("talk", events(AnalyticsEvents.Onboarding.VOICE_RECORDED).single()[AnalyticsParams.SCREEN])
    }

    @Test
    fun voice_recordingAndTranscribing_areBusy_backSkipSendIgnored() = runTest(testDispatcher) {
        fakeTranscriber.gate = CompletableDeferred()
        val vm = createViewModel()
        vm.toBranch(OnboardingMode.Write)
        vm.onIntent(OnboardingIntent.OnInputChanged("Trip"))

        vm.onIntent(OnboardingIntent.OnVoiceRecordingStarted)
        listOf(OnboardingIntent.OnBack, OnboardingIntent.OnSkip, OnboardingIntent.OnSendClick).forEach { vm.onIntent(it) }
        assertTrue(vm.screenState.value.isBusy)
        assertEquals(OnboardingStep.Write, vm.screenState.value.step)

        vm.onIntent(OnboardingIntent.OnVoiceRecordingStopped("/tmp/clip.m4a"))
        runCurrent()
        listOf(OnboardingIntent.OnBack, OnboardingIntent.OnSkip, OnboardingIntent.OnSendClick, OnboardingIntent.OnVoiceRecordingStarted)
            .forEach { vm.onIntent(it) }
        runCurrent()

        assertIs<OnboardingPhase.Transcribing>(vm.screenState.value.phase)
        assertEquals(OnboardingStep.Write, vm.screenState.value.step)
        assertEquals(0, fakeAnalyzeRepository.analyzeCallCount)
        assertTrue(calls.isEmpty(), "no completion, no navigation: $calls")
        fakeTranscriber.gate!!.complete(Unit)
        advanceUntilIdle()
        assertEquals(OnboardingPhase.Idle, vm.screenState.value.phase)
    }

    @Test
    fun voice_pressOutsideAComposerScreen_isIgnored() = runTest(testDispatcher) {
        val vm = createViewModel()
        vm.toBranch(OnboardingMode.Attach)

        vm.onIntent(OnboardingIntent.OnVoiceRecordingStarted)

        assertEquals(OnboardingPhase.Idle, vm.screenState.value.phase, "no mic on Attach")
    }

    @Test
    fun voice_onFirstTask_fillsTheField_itsTimeIsUnderstood_nothingSaved() = runTest(testDispatcher) {
        fakeTranscriber.outcome = TranscriptionOutcome.Success("Call mum tomorrow at 7 pm")
        val vm = createViewModel()

        vm.dictate()
        advanceUntilIdle()

        assertEquals("Call mum tomorrow at 7 pm", vm.screenState.value.inputText)
        assertNotNull(vm.screenState.value.draft.parsedToken)
        assertEquals("first_task", events(AnalyticsEvents.Onboarding.VOICE_RECORDED).single()[AnalyticsParams.SCREEN])
        assertEquals(0, fakeChecklistRepository.itemWrites)
    }

    @Test
    fun voice_onFirstTask_tooShort_saysItAsAMessage() = runTest(testDispatcher) {
        val vm = createViewModel()
        val effects = collectEffects(vm)
        vm.onIntent(OnboardingIntent.OnVoiceRecordingStarted)

        vm.onIntent(OnboardingIntent.OnVoiceRecordingStopped(null, stop = OnboardingVoiceStop.TooShort))
        advanceUntilIdle()

        // There is no line under this field for the hint of the branches.
        assertFalse(vm.screenState.value.showVoiceTooShortHint)
        assertEquals(listOf<OnboardingSideEffect>(OnboardingSideEffect.ShowMessage(Res.string.chat_voice_too_short)), effects)
    }

    @Test
    fun voice_resultArrivingDuringAnotherOperation_isDropped() = runTest(testDispatcher) {
        fakeAnalyzeRepository.blockAnalyzeUntilReleased = true
        val vm = createViewModel()
        vm.toBranch(OnboardingMode.Write)
        vm.onIntent(OnboardingIntent.OnInputChanged("Trip"))
        vm.onIntent(OnboardingIntent.OnSendClick)
        runCurrent()

        vm.onIntent(OnboardingIntent.OnVoiceRecordingStopped("/tmp/late.m4a"))
        runCurrent()

        assertIs<OnboardingPhase.AiGenerating>(vm.screenState.value.phase)
        assertTrue(fakeTranscriber.calls.isEmpty())
        fakeAnalyzeRepository.releaseAnalyzeGate.complete(Unit)
        advanceUntilIdle()
    }

    // ── S6. Process death: step and text restored on every branch ──────────────

    @Test
    fun processDeath_restoresEachBranch_andText() = runTest(testDispatcher) {
        OnboardingMode.entries.forEach { mode ->
            resetFakes()
            val handle = SavedStateHandle()
            val vm1 = createViewModel(savedStateHandle = handle)
            vm1.toBranch(mode)
            vm1.onIntent(OnboardingIntent.OnInputChanged("draft"))

            val vm2 = createViewModel(savedStateHandle = handle)

            assertEquals(mode.step, vm2.screenState.value.step, "$mode")
            assertEquals("draft", vm2.screenState.value.inputText)
            assertEquals(OnboardingPhase.Idle, vm2.screenState.value.phase)
            vm2.onIntent(OnboardingIntent.OnBack)
            assertEquals(OnboardingStep.FirstTask, vm2.screenState.value.step, "back works after a restore")
        }
    }

    @Test
    fun processDeath_aStepSavedByAnOldBuild_restoresToFirstTask() = runTest(testDispatcher) {
        // An app update between death and restore: these steps no longer exist.
        listOf("TryIt", "Showcase").forEach { old ->
            val handle = SavedStateHandle(mapOf("onboarding_step" to old, "onboarding_input" to "draft"))

            val vm = createViewModel(savedStateHandle = handle)

            assertEquals(OnboardingStep.FirstTask, vm.screenState.value.step, old)
            assertEquals("draft", vm.screenState.value.inputText, old)
        }
    }

    @Test
    fun processDeath_firstTask_restoresTimeStarAndExample() = runTest(testDispatcher) {
        val handle = SavedStateHandle()
        val vm1 = createViewModel(savedStateHandle = handle)
        vm1.type("Call mum")
        vm1.onIntent(OnboardingIntent.OnDue(DraftDueIntent.OnPresetClick(DuePresetId.TOMORROW)))
        vm1.onIntent(OnboardingIntent.OnImportantToggle)

        val restored = createViewModel(savedStateHandle = handle).screenState.value

        assertEquals("Call mum", restored.draft.text)
        assertEquals(ItemCreateReminderPreset.TOMORROW_MORNING, restored.draft.reminderPreset)
        assertTrue(restored.draft.important)
        assertNull(restored.example)

        val vm2 = createViewModel(savedStateHandle = SavedStateHandle().also { h ->
            createViewModel(savedStateHandle = h).onIntent(OnboardingIntent.OnExampleClick(OnboardingExample.CallMum))
            advanceUntilIdle()
        })
        assertEquals(OnboardingExample.CallMum, vm2.screenState.value.example)
        assertNotNull(vm2.screenState.value.draft.reminderAt)
    }

    @Test
    fun processDeath_duringRecordingOrTranscription_restoresIdle_onTheSameScreen() = runTest(testDispatcher) {
        fakeTranscriber.gate = CompletableDeferred()
        val handle = SavedStateHandle()
        val vm1 = createViewModel(savedStateHandle = handle)
        vm1.toBranch(OnboardingMode.Talk)
        vm1.onIntent(OnboardingIntent.OnVoiceRecordingStarted)
        vm1.onIntent(OnboardingIntent.OnVoiceRecordingStopped("/tmp/clip.m4a"))
        runCurrent()

        val vm2 = createViewModel(savedStateHandle = handle)

        assertEquals(OnboardingStep.Talk, vm2.screenState.value.step)
        assertEquals(OnboardingPhase.Idle, vm2.screenState.value.phase, "a transcription dies with the process")
        fakeTranscriber.gate!!.complete(Unit)
        advanceUntilIdle()
    }

    // ── Test doubles ───────────────────────────────────────────────────────────

    internal class NoOpLogger : AppLogger {
        override fun debug(tag: String, message: String) {}
        override fun info(tag: String, message: String) {}
        override fun warning(tag: String, message: String) {}
        override fun error(tag: String, message: String, throwable: Throwable?) {}
    }

    internal class FakeVoiceTranscriber : CaptureTranscriber {
        var outcome: TranscriptionOutcome = TranscriptionOutcome.Success("transcript")
        var throws: Exception? = null
        var gate: CompletableDeferred<Unit>? = null
        val calls = mutableListOf<Pair<String, String>>()

        override suspend fun transcribe(audioPath: String, mimeType: String): TranscriptionOutcome {
            calls += audioPath to mimeType
            gate?.await()
            throws?.let { throw it }
            return outcome
        }
    }

    internal class FakeCaptureHandoff : CaptureHandoffRepository {
        var draft: KeptDraft? = null
        var prompt = FirstInputPrompt.None
        var throws = false

        override suspend fun keep(draft: KeptDraft) {
            if (throws) throw RuntimeException("DataStore write error")
            this.draft = draft
        }
        override suspend fun kept(): KeptDraft? = draft
        override suspend fun drop() {
            draft = null
        }
        override suspend fun inputPrompt(): FirstInputPrompt = prompt
        override suspend fun setInputPrompt(prompt: FirstInputPrompt) {
            if (throws) throw RuntimeException("DataStore write error")
            this.prompt = prompt
        }
    }

    internal class FakeAccount : OnboardingAccount {
        var result: OnboardingSignIn = OnboardingSignIn.Cancelled
        var throws: Exception? = null
        var gate: CompletableDeferred<Unit>? = null
        var calls = 0

        override suspend fun signIn(): OnboardingSignIn {
            calls++
            gate?.await()
            throws?.let { throw it }
            return result
        }
    }

    internal data class Alarm(val checklistId: Long, val fillId: Long, val itemId: String, val at: Long)

    internal class RecordingScheduler : ChecklistReminderScheduler {
        val reminders = mutableListOf<Alarm>()
        val repeats = mutableListOf<Alarm>()
        val cancelled = mutableListOf<String>()

        override fun scheduleItemReminder(checklistId: Long, fillId: Long, itemId: String, triggerAtMillis: Long) {
            reminders += Alarm(checklistId, fillId, itemId, triggerAtMillis)
        }
        override fun scheduleItemRepeat(checklistId: Long, fillId: Long, itemId: String, triggerAtMillis: Long) {
            repeats += Alarm(checklistId, fillId, itemId, triggerAtMillis)
        }
        override fun cancelItemReminder(checklistId: Long, fillId: Long, itemId: String) {
            cancelled += itemId
        }
        override fun cancelItemRepeat(checklistId: Long, fillId: Long, itemId: String) {}
        override fun scheduleReminder(checklistId: Long, triggerAtMillis: Long) {}
        override fun cancelReminder(checklistId: Long) {}
        override suspend fun rescheduleAllActiveReminders() {}
        override fun scheduleRepeat(checklistId: Long, triggerAtMillis: Long) {}
        override fun cancelRepeat(checklistId: Long) {}
        override suspend fun rescheduleAllActiveRepeats() {}
    }

    internal class FakeShellLaunchRequests : ShellLaunchRequests {
        override val pending = MutableStateFlow<ShellLaunch?>(null)
        override fun request(launch: ShellLaunch) {
            pending.value = launch
        }
        override fun consume(launch: ShellLaunch) {
            pending.compareAndSet(launch, null)
        }
    }

    internal class FakeChecklistRepository : ChecklistRepository {
        var shouldThrowOnAdd = false
        var addChecklistCallCount = 0
        var lastAddedChecklist: Checklist? = null
        private var savedChecklistId: Long? = null

        var blockAddUntilReleased = false
        val releaseAddGate = CompletableDeferred<Unit>()

        var inboxChecklist: Checklist? = null
        var inboxFill: ChecklistFill? = null
        var ensureInboxThrows = false
        var inboxCreatesFill = true
        var ensureInboxCallCount = 0

        /** The default fill of the list [addChecklist] made. */
        var listFill: ChecklistFill? = null
        var itemWrites = 0
        var throwOnNextItemWrite = false
        var throwOnNextFillWrite = false

        override var checklists: Flow<List<Checklist>> = flowOf(emptyList())

        override fun observeInbox(): Flow<Checklist?> = flowOf(inboxChecklist)

        override suspend fun ensureInbox(name: String): Long {
            ensureInboxCallCount++
            if (ensureInboxThrows) throw RuntimeException("Room write error")
            if (inboxChecklist == null) {
                inboxChecklist = Checklist(id = INBOX_ID, name = name, items = emptyList(), isInbox = true)
                if (inboxCreatesFill) {
                    inboxFill = ChecklistFill(
                        id = INBOX_FILL_ID,
                        checklistId = INBOX_ID,
                        name = name,
                        items = emptyList(),
                        isDefault = true,
                    )
                }
            }
            return INBOX_ID
        }

        override suspend fun addChecklist(checklist: Checklist): Long {
            addChecklistCallCount++
            if (shouldThrowOnAdd) throw RuntimeException("Room write error")
            if (blockAddUntilReleased) releaseAddGate.await()
            lastAddedChecklist = checklist
            savedChecklistId = 1L
            listFill = ChecklistFill(id = 2L, checklistId = 1L, name = checklist.name, items = emptyList(), isDefault = true)
            return 1L
        }

        override suspend fun updateChecklist(checklist: Checklist) {}
        override suspend fun updateChecklistTemplate(checklist: Checklist) {
            if (checklist.id == INBOX_ID) inboxChecklist = checklist
        }
        override suspend fun deleteChecklist(checklist: Checklist) {}

        override suspend fun getChecklistById(id: Long): Checklist? = when (id) {
            INBOX_ID -> inboxChecklist
            savedChecklistId -> lastAddedChecklist?.copy(id = id)
            else -> null
        }
        override fun observeChecklistById(id: Long): Flow<Checklist?> =
            flowOf(if (id == savedChecklistId) lastAddedChecklist?.copy(id = id) else null)
        override suspend fun reorderChecklists(orderedIds: List<Long>) {}
        override suspend fun setSeparateCompleted(checklistId: Long, value: Boolean) {}
        override suspend fun setAutoDeleteCompleted(checklistId: Long, value: Boolean) {}
        override suspend fun setFoldersEnabled(checklistId: Long, value: Boolean) {}
        override suspend fun setReminder(checklistId: Long, reminderAt: Long?) {}
        override suspend fun countActiveReminders(): Int = 0
        override suspend fun getActiveReminders(): List<ChecklistReminderInfo> = emptyList()
        override suspend fun getDefaultFillOneShot(checklistId: Long): ChecklistFill? = null
        override fun getFillsByChecklistId(checklistId: Long): Flow<List<ChecklistFill>> = flowOf(emptyList())
        override fun getDefaultFillByChecklistId(checklistId: Long): Flow<ChecklistFill?> =
            flowOf(
                when (checklistId) {
                    INBOX_ID -> inboxFill
                    savedChecklistId -> listFill
                    else -> null
                },
            )
        override fun getAdditionalFillsByChecklistId(checklistId: Long): Flow<List<ChecklistFill>> = flowOf(emptyList())
        override suspend fun getFillById(id: Long): ChecklistFill? = listOfNotNull(inboxFill, listFill).firstOrNull { it.id == id }
        override suspend fun getFillCountByChecklistId(checklistId: Long): Int = 0
        override suspend fun addFill(fill: ChecklistFill): Long = 1L
        override suspend fun updateFill(fill: ChecklistFill) {
            if (throwOnNextFillWrite) {
                throwOnNextFillWrite = false
                throw RuntimeException("Room write error")
            }
            if (fill.checklistId == INBOX_ID) inboxFill = fill
        }
        override suspend fun deleteFill(fill: ChecklistFill) {}
        override suspend fun reorderItems(fill: ChecklistFill, checklist: Checklist) {
            if (throwOnNextItemWrite) {
                throwOnNextItemWrite = false
                throw RuntimeException("Room write error")
            }
            itemWrites++
            if (checklist.id == INBOX_ID) {
                inboxFill = fill
                inboxChecklist = checklist
            } else {
                listFill = fill
                lastAddedChecklist = checklist
            }
        }
        override suspend fun setRepeatSchedule(
            checklistId: Long,
            rule: ReminderRepeatRule,
            timeOfDayMinutes: Int,
            firstTriggerAt: Long,
        ) {}
        override suspend fun advanceRepeatSchedule(checklistId: Long, nextAt: Long?, newCount: Int) {}
        override suspend fun clearRepeatSchedule(checklistId: Long) {}
        override suspend fun resetDefaultFillChecks(checklistId: Long) {}
        override suspend fun countActiveRepeatSchedules(): Int = 0
        override suspend fun getActiveRepeatSchedules(): List<ChecklistRepeatInfo> = emptyList()
        override fun observeRemindersInRange(fromMs: Long, toMs: Long): Flow<List<com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo>> = flowOf(emptyList())
        override suspend fun getRemindersInRange(fromMs: Long, toMs: Long): List<com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo> = emptyList()
        override suspend fun togglePriority(fillId: Long, itemId: String): Result<Unit> = Result.success(Unit)
        override suspend fun addAttachment(fillId: Long, itemId: String, attachment: com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Attachment) = Unit
        override suspend fun removeAttachment(fillId: Long, itemId: String, attachmentId: String) = Unit
        override suspend fun getPastDueRepeatSchedules(nowMillis: Long): List<ChecklistRepeatInfo> = emptyList()
        override suspend fun getTotalAdditionalFillCount(): Int = 0
        override suspend fun getWeeklyChecklistCount(): Int = 0
        override val weeklyChecklistCount: Flow<Int> = flowOf(0)
        override suspend fun getAllItemRemindersForRescheduling(): List<ItemReminderInfo> = emptyList()

        companion object {
            const val INBOX_ID = 900L
            const val INBOX_FILL_ID = 901L
        }
    }

    internal class FixedNavResolver(private val variant: NavVariant) : NavExperimentResolver {
        override fun currentArm(): NavVariant = variant
        override suspend fun ensureResolved(): NavVariant = variant
        override suspend fun setVariant(variant: NavVariant) {}
        override suspend fun clearVariant() {}
        override fun isArmAssigned(): Boolean = true
    }

    internal class FakeAppNavigator(private val calls: MutableList<String>) : AppNavigator {
        var navigatedToMainScreen = false
        var lastMainClearBackStack = false
        var navigatedToChecklistDetail = false
        var lastDetailChecklistId: Long? = null
        var lastDetailClearBackStack = false
        var lastAnalyzeWithInput: Pair<AnalyzeInputKind, AiEntrySource>? = null

        override val events: SharedFlow<AppNavEvent> = MutableSharedFlow()
        override val backStack: NavBackStack<NavKey> = NavBackStack()
        override fun showWidgetInstruction() {}
        override fun requestCreateWeeklyChecklist() {}
        override fun onBack() {}
        override fun navigateToWelcomeOnboarding() {}
        override fun navigateToMainScreen(clearBackStack: Boolean) {
            calls += "nav:main"
            navigatedToMainScreen = true
            lastMainClearBackStack = clearBackStack
        }
        override fun navigateToDebugMenu() {}
        override fun navigateToStoreScreenshot() {}
        override fun navigateToCreateChecklistScreen(templateId: Int?, initialText: String?) {}
        override fun navigateToEditChecklist(checklistId: Long) {}
        override fun navigateToTemplatesScreen() {}
        override fun navigateToTemplatePreview(templateId: String) {}
        override fun navigateToAnalyzeWithInput(inputKind: AnalyzeInputKind, entrySource: AiEntrySource) {
            calls += "nav:analyze"
            lastAnalyzeWithInput = inputKind to entrySource
        }
        override fun navigateToAnalyzeScreen(checklistId: Long?, fillDefault: Boolean, initialText: String?, autoAnalyze: Boolean) {
            calls += "nav:analyze_hub"
        }
        override fun navigateToAnalyzeResultPreview() {}
        override fun navigateToChecklistDetail(checklistId: Long, focusItemId: String?, clearBackStack: Boolean) {
            calls += "nav:detail"
            navigatedToChecklistDetail = true
            lastDetailChecklistId = checklistId
            lastDetailClearBackStack = clearBackStack
        }
        override fun navigateToFillDetail(fillId: Long, clearBackStack: Boolean) {}
        override fun navigateToFillsList(checklistId: Long) {}
        override fun navigateToPaywall(source: String) {}
        override fun navigateToPaywallVariant(source: String, forceVariant: String) {}
        override fun navigateToSubscriptionStatus(showSuccessMessage: Boolean) {}
        override fun navigateToShareChecklist(checklistId: Long) {}
        override fun navigateToUpdateFeed() {}
        override fun navigateToSettings() {}
        override fun navigateToToday() {}
        override fun navigateToCalendar() {}
        override fun navigateToAiChat() {}
        override fun navigateToScreenCatalog() {}
        override fun navigateToOnboardings() {}
        override fun navigateToAddToChecklistPicker(text: String, purpose: AddToChecklistPurpose) {}
    }

    internal class FakeUserDataRepository(private val calls: MutableList<String>) : UserDataRepository {
        private val dataFlow = MutableStateFlow(UserData())
        var onboardingMarkedPassed = false

        /** The next update() throws once (a failed DataStore write), then behaves normally. */
        var throwOnNextUpdate = false

        override fun getUserDataFlow(): StateFlow<UserData> = dataFlow
        override suspend fun getUserData(): UserData = dataFlow.value

        override suspend fun update(userData: UserData) {
            if (throwOnNextUpdate) {
                throwOnNextUpdate = false
                throw RuntimeException("DataStore write error")
            }
            if (userData.isOnboardingPassed) {
                onboardingMarkedPassed = true
                calls += CALL_COMPLETE
            }
            dataFlow.value = userData
        }

        override suspend fun ensureUserRegistered(): Result<RegistrationData> =
            Result.success(RegistrationData(userData = UserData(), isNewUser = false))

        override suspend fun syncWithServer(): Result<RegistrationData> =
            Result.success(RegistrationData(userData = UserData(), isNewUser = false))

        override suspend fun isPaywallLinked(): Boolean = false
        override suspend fun setPaywallLinked(linked: Boolean) {}
        override suspend fun restoreCreditsAfterPurchase(): Result<Int> = Result.success(0)
        override suspend fun getFirstLaunchAtMillis(): Long = 0L
    }

    internal class RecordingAnalyticsTracker : AnalyticsTracker {
        val events = mutableListOf<Pair<String, Map<String, Any>>>()

        override fun setUserId(userId: String) {}
        override fun setUserProperties(properties: Map<String, Any>) {}
        override fun screenView(name: String) {}
        override fun event(name: String, params: Map<String, Any>) {
            events.add(name to params)
        }
    }

    internal class FakeAnalyzeRepository : AnalyzeRepository {
        var analyzeShouldFail = false
        var analyzeError: Throwable? = null
        /** Thrown out of analyzeData instead of being returned as a Result.failure. */
        var analyzeThrows: Throwable? = null
        var createShouldFail = false
        var created: Checklist? = null
        var resultName: String? = "AI Name"
        var blockAnalyzeUntilReleased = false
        val releaseAnalyzeGate = CompletableDeferred<Unit>()

        var analyzeCallCount = 0
        var lastInput: AnalyzeInputData? = null
        var lastCreateName: String? = null

        override suspend fun analyzeData(
            inputData: AnalyzeInputData,
            targetChecklist: Checklist?,
        ): Result<AnalyzeResult> {
            analyzeCallCount++
            lastInput = inputData
            if (blockAnalyzeUntilReleased) releaseAnalyzeGate.await()
            analyzeThrows?.let { throw it }
            analyzeError?.let { return Result.failure(it) }
            if (analyzeShouldFail) return Result.failure(RuntimeException("analyze failed"))
            return Result.success(AnalyzeResult(suggestedItems = emptyList(), suggestedName = resultName))
        }

        override suspend fun createChecklistFromResult(name: String, result: AnalyzeResult): Result<Checklist> {
            lastCreateName = name
            if (createShouldFail) return Result.failure(RuntimeException("create failed"))
            return Result.success(created ?: Checklist(id = CREATED_ID, name = name, items = emptyList()))
        }

        override suspend fun applyToChecklist(checklistId: Long, result: AnalyzeResult): Result<Checklist> =
            Result.failure(NotImplementedError())

        override suspend fun createFillFromResult(
            checklistId: Long,
            fillName: String,
            result: AnalyzeResult,
        ): Result<Long> = Result.failure(NotImplementedError())

        override suspend fun isAnalyzerAvailable(): Boolean = true

        companion object {
            const val CREATED_ID = 42L
        }
    }

    internal object DefaultsRemoteConfig : RemoteConfigProvider {
        override suspend fun fetchAndActivate(): Boolean = true
        override fun getBoolean(key: String, defaultValue: Boolean): Boolean = defaultValue
        override fun getString(key: String, defaultValue: String): String = defaultValue
        override fun getLong(key: String, defaultValue: Long): Long = defaultValue
    }

    internal class RecordingActivationCoordinator : ActivationCoordinator {
        var lastChecklistId: Long? = null
        var lastUserChecklistId: Long? = null
        val order = mutableListOf<String>()

        override suspend fun onReminderAsked() {
            order += "asked"
        }
        override val reminderOptInRequests: SharedFlow<Long> = MutableSharedFlow()

        override suspend fun onAiChecklistCreated(checklistId: Long) {
            lastChecklistId = checklistId
            order += "list"
        }

        override suspend fun onUserChecklistCreated(checklistId: Long) {
            lastUserChecklistId = checklistId
        }
        override suspend fun reportReminderOptInOutcome(granted: Boolean) {}
    }

    private companion object {
        const val CALL_COMPLETE = "complete"
        const val SEVERAL = "Pack the suitcase, buy tickets, water the plants"

        /** A Friday afternoon. */
        val NOW = Instant.parse("2026-12-25T14:20:00Z")
    }
}

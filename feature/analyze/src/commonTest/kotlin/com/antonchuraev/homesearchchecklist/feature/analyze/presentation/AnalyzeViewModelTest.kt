package com.antonchuraev.homesearchchecklist.feature.analyze.presentation

import androidx.compose.ui.graphics.ImageBitmap
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.antonchuraev.homesearchchecklist.core.common.api.ActivationCoordinator
import com.antonchuraev.homesearchchecklist.core.common.api.AiEntrySource
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyzeInputKind
import com.antonchuraev.homesearchchecklist.core.navigation.api.AddToChecklistPurpose
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavEvent
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavigator
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigProvider
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.AnalyzeInputData
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.AnalyzeResult
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.AnalyzeResultHolder
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.InputDataType
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.repository.AnalyzeRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Attachment
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistRepeatInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ItemReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.LoginResult
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.PaywallOffering
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.PurchaseResult
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.RestoreResult
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.SubscriptionStatus
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.repository.PaywallRepository
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetSubscriptionStatusUseCase
import com.antonchuraev.homesearchchecklist.feature.user.domain.model.RegistrationData
import com.antonchuraev.homesearchchecklist.feature.user.domain.model.UserData
import com.antonchuraev.homesearchchecklist.feature.user.domain.repository.UserDataRepository
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.repository.AiActionCostProvider
import com.antonchuraev.homesearchchecklist.feature.analyze.data.job.AlwaysForegroundMonitor
import com.antonchuraev.homesearchchecklist.feature.analyze.data.job.AnalysisJobManager
import com.antonchuraev.homesearchchecklist.feature.analyze.data.job.InMemoryAnalysisJobStore
import com.antonchuraev.homesearchchecklist.feature.analyze.data.job.InMemoryAnalysisPayloadStore
import com.antonchuraev.homesearchchecklist.feature.analyze.data.job.RecordingLauncher
import com.antonchuraev.homesearchchecklist.feature.analyze.data.job.SilentAppLogger
import com.antonchuraev.homesearchchecklist.feature.analyze.data.job.queuedJob
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.AnalysisJobFailure
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.AnalysisJobHandoff
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.AnalysisJobInput
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.AnalysisJobScheduler
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.AnalysisJobStatus
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.AnalysisNotificationAskLatch
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.DeliveryClaimant
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.job.InMemoryAnalysisNotificationAskLatch
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.model.AiFailureReason
import com.antonchuraev.homesearchchecklist.feature.analyze.data.job.inProcessAnalysisJobScheduler
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Covers [AnalyzeViewModel.analyzeInput] success routing after the "create skips preview" change:
 *  - Creating a NEW checklist (not fill mode) skips the editable preview entirely — it creates the
 *    checklist via [AnalyzeRepository.createChecklistFromResult] and lands the user straight on the
 *    created checklist's detail (`navigateToChecklistDetail(clearBackStack = true)`).
 *  - FILL flows still go through the preview (`navigateToAnalyzeResultPreview`).
 *  - The activation funnel ([ActivationCoordinator.onAiChecklistCreated]) fires only for the
 *    activation hero (autoAnalyze), not for a manual create.
 *  - A create failure surfaces an error and does NOT navigate.
 *
 * Host-resolution note: the SUT's create path resolves the fallback name through Compose Resources
 * `getString(default_checklist_name)`, which is not resolvable on the JVM host. Every create-path
 * test therefore supplies a non-blank `suggestedName` so the `?:` fallback (the only `getString`
 * line on the create path) never runs — the AI-provided name is used verbatim.
 *
 * [AnalyzeResultHolder] is a process-global object; it is cleared in setup/teardown so the FILL
 * test's `set(...)` cannot leak into other tests.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AnalyzeViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private lateinit var fakeNavigator: FakeAppNavigator
    private lateinit var fakeAnalyzeRepository: FakeAnalyzeRepository
    private lateinit var fakeChecklistRepository: FakeChecklistRepository
    private lateinit var fakeUserDataRepository: FakeUserDataRepository
    private lateinit var fakeActivationCoordinator: RecordingActivationCoordinator
    private lateinit var fakeRemoteConfigProvider: FakeRemoteConfigProvider
    private lateinit var fakeAnalyticsTracker: RecordingAnalyticsTracker
    private lateinit var fakePaywallRepository: FakePaywallRepository

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        AnalyzeResultHolder.clear()
        fakeNavigator = FakeAppNavigator()
        fakeAnalyzeRepository = FakeAnalyzeRepository()
        fakeChecklistRepository = FakeChecklistRepository()
        fakeUserDataRepository = FakeUserDataRepository()
        fakeActivationCoordinator = RecordingActivationCoordinator()
        fakeRemoteConfigProvider = FakeRemoteConfigProvider()
        fakeAnalyticsTracker = RecordingAnalyticsTracker()
        fakePaywallRepository = FakePaywallRepository()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
        AnalyzeResultHolder.clear()
    }

    private fun createViewModel(
        checklistId: Long? = null,
        fillDefault: Boolean = false,
        initialText: String? = null,
        autoAnalyze: Boolean = false,
        initialInputKind: AnalyzeInputKind? = null,
        entrySource: AiEntrySource? = null,
        actionCostProvider: AiActionCostProvider? = null,
        launchJobs: Boolean = true,
        jobScheduler: AnalysisJobScheduler? = null,
        jobHandoff: AnalysisJobHandoff = AnalysisJobHandoff(),
        notificationAskLatch: AnalysisNotificationAskLatch = InMemoryAnalysisNotificationAskLatch(),
        platformName: String = "android",
        loadPhoto: suspend (String) -> ImageBitmap? = { null },
    ): AnalyzeViewModel = AnalyzeViewModel(
        checklistId = checklistId,
        fillDefault = fillDefault,
        initialText = initialText,
        autoAnalyze = autoAnalyze,
        initialInputKind = initialInputKind,
        entrySource = entrySource,
        analyzeRepository = fakeAnalyzeRepository,
        checklistRepository = fakeChecklistRepository,
        appNavigator = fakeNavigator,
        userDataRepository = fakeUserDataRepository,
        getSubscriptionStatusUseCase = GetSubscriptionStatusUseCase(fakePaywallRepository),
        analyticsTracker = fakeAnalyticsTracker,
        activationCoordinator = fakeActivationCoordinator,
        actionCostProvider = actionCostProvider,
        // Compose Resources do not resolve on the plain JVM host; the key stands in for the copy.
        resolveString = { it.key },
        // Default (null) = the in-process job graph running on the test dispatcher. `launchJobs = false`
        // swaps in the same graph with a launcher that never runs: the job stays Queued (offline).
        jobHandoff = jobHandoff,
        notificationAskLatch = notificationAskLatch,
        platformName = platformName,
        loadPhoto = loadPhoto,
        jobScheduler = jobScheduler ?: if (launchJobs) null else inProcessAnalysisJobScheduler(
            scope = CoroutineScope(testDispatcher),
            analyzeRepository = fakeAnalyzeRepository,
            checklistRepository = fakeChecklistRepository,
            analyticsTracker = fakeAnalyticsTracker,
            foregroundMonitor = AlwaysForegroundMonitor(),
            defaultChecklistName = { "Checklist" },
            launch = false,
        ),
    )

    // ── Background analysis (FEATURE_SPEC analyze-reliability-background-2026-11-20 §6) ─────────

    @Test
    fun fillMode_noSourceChosen_doesNotAskToMakeAList() = runTest {
        val vm = createViewModel(checklistId = 1L)
        advanceUntilIdle()
        vm.sendIntent(AnalyzeScreenIntent.OnAnalyzeClick)
        advanceUntilIdle()

        assertEquals("analyze_select_source_short", vm.screenState.value.error)
    }

    /** Red-repro 1: the Activity-scoped VM reopened on an endless "Analyzing" loader. */
    @Test
    fun reEntryAfterSuccessfulCreate_showsTheForm_notTheLoader() = runTest {
        fakeAnalyzeRepository.resultName = "Groceries"
        val vm = createViewModel()
        advanceUntilIdle() // the intent collector subscribes on the first dispatch
        vm.sendIntent(AnalyzeJobIntent.OnScreenEntered("t1"))
        advanceUntilIdle()
        vm.startManualRawTextAnalysis("weekly groceries")
        advanceUntilIdle()
        assertTrue(fakeNavigator.navigatedToChecklistDetail, "precondition: the first visit delivered")

        vm.sendIntent(AnalyzeJobIntent.OnScreenEntered("t2"))
        advanceUntilIdle()

        val state = vm.screenState.value
        assertEquals(AnalyzeJobPhase.Editing, state.jobPhase, "a new visit must open on the form")
        assertFalse(state.isAnalyzing, "a new visit must not show the previous visit's loader")
        assertEquals("", state.inputText, "the form is reseeded from the route arguments")
    }

    /** Red-repro 2: Back during the analysis, then the result yanked the user onto the checklist. */
    @Test
    fun backDuringAnalysis_thenSuccess_neverNavigates() = runTest {
        val gate = CompletableDeferred<Unit>()
        fakeAnalyzeRepository.gate = gate
        val vm = createViewModel()
        advanceUntilIdle() // the intent collector subscribes on the first dispatch
        vm.sendIntent(AnalyzeJobIntent.OnScreenEntered("t1"))
        advanceUntilIdle()
        vm.startManualRawTextAnalysis("weekly groceries")
        advanceUntilIdle()
        assertEquals(1, fakeAnalyzeRepository.analyzeCallCount, "precondition: the request is in flight")

        vm.sendIntent(AnalyzeScreenIntent.OnBackClick)
        vm.sendIntent(AnalyzeJobIntent.OnScreenLeft)
        advanceUntilIdle()
        gate.complete(Unit)
        advanceUntilIdle()

        assertFalse(fakeNavigator.navigatedToChecklistDetail, "the user left; nothing may navigate them back")
        assertEquals(1, fakeAnalyzeRepository.createCallCount, "the result is still saved, not lost")
    }

    /** Red-repro 3: the client hardcoded 30 while the server charged 20 (two served values, never a constant). */
    @Test
    fun actionCost_isTheServerValue() = runTest {
        fakeUserDataRepository.update(UserData(aiCredits = 20))

        val atTwenty = createViewModel(actionCostProvider = FakeActionCostProvider(20))
        advanceUntilIdle()
        assertEquals(20, atTwenty.screenState.value.aiActionCost)
        assertTrue(atTwenty.screenState.value.hasEnoughCredits, "20 credits must cover a cost of 20")

        val atThirtyFive = createViewModel(actionCostProvider = FakeActionCostProvider(35))
        advanceUntilIdle()
        assertEquals(35, atThirtyFive.screenState.value.aiActionCost)
        assertFalse(atThirtyFive.screenState.value.hasEnoughCredits, "20 credits do not cover 35")
    }

    /** Red-repro 5: "hello world" went to the server as a URL and was charged. */
    @Test
    fun invalidUrl_isRejectedBeforeAnyRequest() = runTest {
        val vm = createViewModel(initialInputKind = AnalyzeInputKind.WEB_LINK)
        advanceUntilIdle()

        vm.sendIntent(AnalyzeScreenIntent.OnUrlInputChanged("hello world"))
        vm.sendIntent(AnalyzeScreenIntent.OnAnalyzeClick)
        advanceUntilIdle()

        assertNotNull(vm.screenState.value.inputError, "the field must say what is wrong")
        assertEquals(0, fakeAnalyzeRepository.analyzeCallCount, "nothing may be sent")
        assertNull(
            fakeAnalyticsTracker.events.firstOrNull { it.first == AnalyticsEvents.Analyze.STARTED },
            "no analysis started, so no started event",
        )
    }

    @Test
    fun urlWithoutScheme_isSentAsHttps() = runTest {
        val vm = createViewModel(initialInputKind = AnalyzeInputKind.WEB_LINK)
        advanceUntilIdle()

        vm.sendIntent(AnalyzeScreenIntent.OnUrlInputChanged("example.com/x"))
        vm.sendIntent(AnalyzeScreenIntent.OnAnalyzeClick)
        advanceUntilIdle()

        assertNull(vm.screenState.value.inputError)
        assertEquals(AnalyzeInputData.WebLink("https://example.com/x"), fakeAnalyzeRepository.lastInput)
    }

    @Test
    fun cancelWhileWaitingForNetwork_returnsToTheFormWithInputKept() = runTest {
        // Nothing launches the job (no connectivity): it stays Queued and is cancellable.
        val vm = createViewModel(launchJobs = false)
        advanceUntilIdle() // the intent collector subscribes on the first dispatch
        vm.sendIntent(AnalyzeJobIntent.OnScreenEntered("t1"))
        advanceUntilIdle()
        vm.startManualRawTextAnalysis("weekly groceries")
        advanceUntilIdle()
        assertTrue(vm.screenState.value.jobPhase is AnalyzeJobPhase.Waiting)

        vm.sendIntent(AnalyzeJobIntent.OnCancelWaitingClick)
        advanceUntilIdle()

        assertEquals(AnalyzeJobPhase.Editing, vm.screenState.value.jobPhase)
        assertEquals("weekly groceries", vm.screenState.value.inputText)
        assertEquals(0, fakeAnalyzeRepository.analyzeCallCount)
        val failed = assertNotNull(fakeAnalyticsTracker.events.firstOrNull { it.first == AnalyticsEvents.Analyze.FAILED })
        assertEquals("cancelled", failed.second["failure_reason"])
    }

    @Test
    fun analyzeTwiceInOneVisit_enqueuesOneJob() = runTest {
        val gate = CompletableDeferred<Unit>()
        fakeAnalyzeRepository.gate = gate
        val vm = createViewModel()
        advanceUntilIdle() // the intent collector subscribes on the first dispatch
        vm.sendIntent(AnalyzeJobIntent.OnScreenEntered("t1"))
        vm.startManualRawTextAnalysis("weekly groceries")
        vm.sendIntent(AnalyzeScreenIntent.OnAnalyzeClick)
        advanceUntilIdle()

        assertEquals(1, fakeAnalyticsTracker.events.count { it.first == AnalyticsEvents.Analyze.STARTED })
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, fakeAnalyzeRepository.createCallCount)
    }

    /**
     * F2 (review 2026-11-20): "Try again" / "Details" on a failure snackbar opened an EMPTY form (a link
     * or file job lost its input and its reason). The screen must open on that job, Failed, with the
     * input restored, and "Try again" must reuse the captured input.
     */
    @Test
    fun handedOverFailedJob_opensInTheFailedPhase_withItsInput_andRetryReusesIt() = runTest {
        val store = InMemoryAnalysisJobStore()
        val launcher = RecordingLauncher()
        val manager = AnalysisJobManager(
            store = store,
            payloadStore = InMemoryAnalysisPayloadStore(),
            launcher = launcher,
            analyticsTracker = fakeAnalyticsTracker,
            logger = SilentAppLogger,
            scope = CoroutineScope(testDispatcher),
            readFileBytes = { null },
            readFileText = { null },
        )
        store.put(
            queuedJob(
                "job-x",
                input = AnalysisJobInput.Url("https://example.com/recipe"),
                status = AnalysisJobStatus.Failed(AnalysisJobFailure(AiFailureReason.NETWORK, retryableWithSameInput = true)),
            ).copy(deliveredBy = DeliveryClaimant.IN_APP_HOST),
        )
        val handoff = AnalysisJobHandoff().apply { offer("job-x") }

        val vm = createViewModel(jobScheduler = manager, jobHandoff = handoff)
        advanceUntilIdle()

        val state = vm.screenState.value
        assertEquals(AnalyzeJobPhase.Failed("analyze_error_network", FailedCta.Retry), state.jobPhase)
        assertEquals(InputDataType.WEB_LINK, state.selectedInputType)
        assertEquals("https://example.com/recipe", state.inputUrl)

        vm.sendIntent(AnalyzeJobIntent.OnRetryClick)
        advanceUntilIdle()

        val newId = launcher.launched.single()
        assertTrue(newId != "job-x", "a retry is a new request id")
        assertEquals(AnalysisJobInput.Url("https://example.com/recipe"), store.get(newId)?.input)
    }

    /** F3: "ask once" was an in-memory flag — a recreated Activity / process asked again. */
    @Test
    fun notificationPermission_isAskedOnceEver_notOncePerViewModel() = runTest {
        val latch = InMemoryAnalysisNotificationAskLatch() // stands for the persisted one
        val first = createViewModel(notificationAskLatch = latch)
        advanceUntilIdle()
        first.startManualRawTextAnalysis("trip")
        advanceUntilIdle()
        assertTrue(first.screenState.value.askNotificationPermission, "precondition: the first analysis ever asks")

        val afterRecreation = createViewModel(notificationAskLatch = latch, launchJobs = false)
        advanceUntilIdle()
        afterRecreation.startManualRawTextAnalysis("trip again")
        advanceUntilIdle()

        assertFalse(afterRecreation.screenState.value.askNotificationPermission, "asked once already — never again")
    }

    @Test
    fun fourthParallelStart_isRefusedAsAHint_notAnError() = runTest {
        fakeAnalyzeRepository.gate = CompletableDeferred() // three jobs stay in flight
        val vm = createViewModel()
        advanceUntilIdle() // the intent collector subscribes on the first dispatch
        (1..3).forEach { visit ->
            vm.sendIntent(AnalyzeJobIntent.OnScreenEntered("t$visit"))
            advanceUntilIdle()
            vm.startManualRawTextAnalysis("list $visit")
            advanceUntilIdle()
        }
        assertEquals(3, fakeAnalyzeRepository.analyzeCallCount, "precondition: three analyses running")

        vm.sendIntent(AnalyzeJobIntent.OnScreenEntered("t4"))
        advanceUntilIdle()
        vm.startManualRawTextAnalysis("list 4")
        advanceUntilIdle()

        val state = vm.screenState.value
        assertEquals("analyze_too_many_jobs", state.error)
        assertTrue(state.errorIsHint, "the limit is a hint: the dialog must not say \"Error\"")
        assertEquals(AnalyzeJobPhase.Editing, state.jobPhase)
        assertEquals(3, fakeAnalyzeRepository.analyzeCallCount, "the 4th job is never sent")

        vm.sendIntent(AnalyzeScreenIntent.OnDismissError)
        advanceUntilIdle()
        assertFalse(vm.screenState.value.errorIsHint)

        vm.sendIntent(AnalyzeScreenIntent.OnRecordingError("mic unavailable"))
        advanceUntilIdle()
        assertFalse(vm.screenState.value.errorIsHint, "a real error is never a hint")
    }

    @Test
    fun failureWhileWatched_showsFailedPhase_andRetryRunsANewJob() = runTest {
        fakeAnalyzeRepository.analyzeShouldFail = true
        val vm = createViewModel()
        advanceUntilIdle() // the intent collector subscribes on the first dispatch
        vm.sendIntent(AnalyzeJobIntent.OnScreenEntered("t1"))
        vm.startManualRawTextAnalysis("weekly groceries")
        advanceUntilIdle()

        val failed = vm.screenState.value.jobPhase
        assertTrue(failed is AnalyzeJobPhase.Failed, "got $failed")

        fakeAnalyzeRepository.analyzeShouldFail = false
        fakeAnalyzeRepository.resultName = "Groceries"
        vm.sendIntent(AnalyzeJobIntent.OnRetryClick)
        advanceUntilIdle()

        assertEquals(2, fakeAnalyzeRepository.analyzeCallCount)
        assertTrue(fakeNavigator.navigatedToChecklistDetail)
    }

    // ── v2 entry points: a door must arrive ON its material, and must be attributable ────────────
    //
    // Both properties exist because the v2 shell shipped with NO route to Analyze at all while
    // Analyze accounts for half of all checklist creators, and the outage was invisible in
    // Amplitude precisely because `ai_analyze_started` carried no `source`.

    @Test
    fun initialInputKind_preSelectsThatMaterial_soTheUserDoesNotPickTwice() = runTest {
        // The dock's "Photo" pill already IS the answer to "what are you handing the AI".
        // Landing on the source picker would ask the same question a second time.
        val vm = createViewModel(initialInputKind = AnalyzeInputKind.PHOTO)
        advanceUntilIdle()

        assertEquals(InputDataType.PHOTO, vm.screenState.value.selectedInputType)
    }

    @Test
    fun everyInputKind_mapsToASelectedType_noSilentNulls() = runTest {
        // Totality guard. A kind that maps to null would open the picker anyway — the exact
        // "tapped Voice, got a menu" dead end this row exists to remove, and it would be silent.
        AnalyzeInputKind.entries.forEach { kind ->
            val vm = createViewModel(initialInputKind = kind)
            advanceUntilIdle()
            assertNotNull(
                vm.screenState.value.selectedInputType,
                "AnalyzeInputKind.$kind must pre-select an InputDataType",
            )
        }
    }

    @Test
    fun initialText_stillWinsOverInputKind_soThePrefillIsNeverStranded() = runTest {
        // ACTION_PROCESS_TEXT contract: a non-blank prefill implies RAW_TEXT. If a kind could
        // override it the screen would open on the Photo picker holding text nobody can see.
        val vm = createViewModel(initialText = "buy milk", initialInputKind = AnalyzeInputKind.PHOTO)
        advanceUntilIdle()

        assertEquals(InputDataType.RAW_TEXT, vm.screenState.value.selectedInputType)
        assertEquals("buy milk", vm.screenState.value.inputText)
    }

    /**
     * The seed and the screen's on-entry auto-open must be the SAME answer, from the same function.
     *
     * They are two readers of one decision — "what material did this visit open on" — and they used to
     * be two implementations of it: the ViewModel spelled the precedence out in a `when`, while the
     * screen froze the ViewModel's resolved value in a `remember`. That freeze died on a back-stack
     * return and a photo picker opened with no tap. The fix is one function, and this test is what
     * keeps it one: change either side alone and the two sets stop matching.
     *
     * Every door x prefilled/not, so a rule that drifts for one material is not averaged away.
     */
    @Test
    fun theSeededMaterialIsExactlyWhatTheEntryPickerResolves() = runTest {
        val doors: List<AnalyzeInputKind?> = listOf(null) + AnalyzeInputKind.entries
        val prefills = listOf(null, "", "   ", "buy milk")

        doors.forEach { door ->
            prefills.forEach { prefill ->
                val vm = createViewModel(initialText = prefill, initialInputKind = door)
                advanceUntilIdle()

                assertEquals(
                    resolveEntryMaterial(initialText = prefill, initialInputKind = door),
                    vm.screenState.value.selectedInputType,
                    "door=$door prefill=${prefill?.let { "\"$it\"" }}: the ViewModel's seed and the " +
                        "screen's entry picker must not be able to disagree about the material",
                )
            }
        }
    }

    @Test
    fun analyzeStarted_carriesEntrySource_soADeadDoorIsVisibleInAmplitude() = runTest {
        val vm = createViewModel(entrySource = AiEntrySource.CAPTURE_DOCK_INBOX)
        advanceUntilIdle()
        vm.startManualRawTextAnalysis("plan a trip")
        advanceUntilIdle()

        val started = assertNotNull(
            fakeAnalyticsTracker.events.firstOrNull { it.first == AnalyticsEvents.Analyze.STARTED },
            "ai_analyze_started must be recorded",
        )
        assertEquals("capture_dock_inbox", started.second["source"])
        assertEquals("raw_text", started.second["input_type"])
    }

    @Test
    fun analyzeStarted_withNoEntrySource_sendsCountableSentinelNotMissingProperty() = runTest {
        // A missing property has no denominator: "how many analyses came from a door we shipped"
        // cannot be asked if the doorless ones simply omit the dimension. Same rule the chat's
        // `surface ?: "none"` follows.
        val vm = createViewModel(entrySource = null)
        advanceUntilIdle()
        vm.startManualRawTextAnalysis("plan a trip")
        advanceUntilIdle()

        val started = assertNotNull(
            fakeAnalyticsTracker.events.firstOrNull { it.first == AnalyticsEvents.Analyze.STARTED },
        )
        assertEquals("none", started.second["source"])
    }

    /** Drives a manual (non-hero) analysis: select RAW_TEXT, type a prompt, then tap Analyze. */
    private fun AnalyzeViewModel.startManualRawTextAnalysis(text: String) {
        onIntent(AnalyzeScreenIntent.OnInputTypeSelected(InputDataType.RAW_TEXT))
        onIntent(AnalyzeScreenIntent.OnTextInputChanged(text))
        onIntent(AnalyzeScreenIntent.OnAnalyzeClick)
    }

    @Test
    fun analyzeInput_newChecklistFromActivationHero_createsDirectlyAndOpensDetail() = runTest {
        // autoAnalyze=true + initialText + new checklist (checklistId=null): init runs analyzeInput()
        // itself; on success it must create the checklist directly and open its detail — NOT the
        // preview — and fire the activation funnel with the created id.
        fakeAnalyzeRepository.resultName = "Birthday Party"
        val vm = createViewModel(
            checklistId = null,
            initialText = "Birthday party",
            autoAnalyze = true,
        )
        advanceUntilIdle()

        // Created directly via the repository, exactly once, with the AI-suggested name.
        assertEquals(1, fakeAnalyzeRepository.createCallCount)
        assertEquals("Birthday Party", fakeAnalyzeRepository.lastCreateName)
        // Landed on the CREATED checklist's detail with a cleared back stack.
        assertTrue(fakeNavigator.navigatedToChecklistDetail)
        assertEquals(FakeAnalyzeRepository.CREATED_ID, fakeNavigator.lastDetailChecklistId)
        assertTrue(fakeNavigator.lastDetailClearBackStack)
        // The editable preview is skipped for create.
        assertFalse(fakeNavigator.navigatedToAnalyzeResultPreview)
        // Activation funnel fired with the created id (autoAnalyze hero path).
        assertEquals(FakeAnalyzeRepository.CREATED_ID, fakeActivationCoordinator.lastChecklistId)
        // CHECKLIST_CREATED analytics recorded with source=ai.
        val created = assertNotNull(
            fakeAnalyticsTracker.events.firstOrNull { it.first == AnalyticsEvents.Checklist.CREATED },
            "checklist_created event must be recorded",
        )
        assertEquals("ai", created.second["source"])
        // The loader stays raised through navigation by design (clearBackStack replaces this screen
        // directly; resetting isAnalyzing would flash the input screen for a frame). Navigation
        // happening — asserted above — is the success signal.
    }

    @Test
    fun analyzeInput_newChecklistManualNotHero_createsDirectlyButSkipsActivation() = runTest {
        // Manual create (autoAnalyze=false): still creates directly + opens detail, but the
        // activation funnel must NOT fire (that is reserved for the autoAnalyze hero).
        fakeAnalyzeRepository.resultName = "Groceries"
        val vm = createViewModel(checklistId = null, autoAnalyze = false)
        advanceUntilIdle()

        vm.startManualRawTextAnalysis("weekly groceries")
        advanceUntilIdle()

        assertEquals(1, fakeAnalyzeRepository.createCallCount)
        assertTrue(fakeNavigator.navigatedToChecklistDetail)
        assertEquals(FakeAnalyzeRepository.CREATED_ID, fakeNavigator.lastDetailChecklistId)
        assertFalse(fakeNavigator.navigatedToAnalyzeResultPreview)
        // No activation funnel for the manual path.
        assertNull(fakeActivationCoordinator.lastChecklistId)
    }

    // NOTE: the FILL routing (isFillMode/fillDefault → AnalyzeResultPreview, never direct-create) is
    // intentionally NOT unit-tested here. That branch resolves the fill name via Compose Resources
    // `getString(default_fill_name)` UNCONDITIONALLY, which throws "Resources.getSystem not mocked" on
    // the plain Android host test (no Robolectric) — the same limitation WelcomeOnboardingViewModelTest
    // sidesteps with an injected resolver (AnalyzeViewModel has no such seam). The create path tests
    // avoid it by supplying a non-blank suggestedName so the only create-path getString (the `?:`
    // fallback) never runs. Fill routing is guarded by a simple `if (isFillMode || fillDefault)` in
    // analyzeInput (unchanged behavior) and verified on-device.

    @Test
    fun analyzeInput_newChecklistCreateFails_setsErrorNoNavigation() = runTest {
        // createChecklistFromResult returns failure → error surfaced, loader cleared, no navigation,
        // no activation funnel.
        fakeAnalyzeRepository.resultName = "Birthday Party"
        fakeAnalyzeRepository.createShouldFail = true
        val vm = createViewModel(
            checklistId = null,
            initialText = "Birthday party",
            autoAnalyze = true,
        )
        advanceUntilIdle()

        assertEquals(1, fakeAnalyzeRepository.createCallCount)
        val state = vm.screenState.value
        assertNotNull(state.error, "create failure must surface an error")
        assertFalse(state.isAnalyzing)
        assertFalse(fakeNavigator.navigatedToChecklistDetail)
        assertFalse(fakeNavigator.navigatedToAnalyzeResultPreview)
        assertNull(fakeActivationCoordinator.lastChecklistId)
    }

    // ── Changing the material discards the previous material's payload ──────────
    //
    // The picker rewrite made switching material a one-tap affair, which is what surfaced this: the
    // payload used to survive the switch, so a photo picked for PHOTO stayed in `selectedFilePath`
    // under the PDF flow and `buildInputData` would post that jpg to the server as a PDF document.

    @Test
    fun switchingMaterial_clearsTheFileThePreviousMaterialPicked() = runTest {
        val vm = createViewModel(initialInputKind = AnalyzeInputKind.PHOTO)
        advanceUntilIdle()
        vm.sendIntent(AnalyzeScreenIntent.OnFileSelected("/tmp/receipt.jpg", "receipt.jpg"))
        advanceUntilIdle()

        vm.sendIntent(AnalyzeScreenIntent.OnInputTypeSelected(InputDataType.PDF))
        advanceUntilIdle()

        val state = vm.screenState.value
        assertEquals(InputDataType.PDF, state.selectedInputType)
        assertNull(
            state.selectedFilePath,
            "a jpg picked for PHOTO must not survive into the PDF flow — buildInputData would " +
                "wrap it as AnalyzeInputData.PdfDocument and post it as a PDF",
        )
        assertNull(state.selectedFileName, "the name must go with the path, not linger under it")
    }

    @Test
    fun switchingMaterial_keepsTypedTextAndUrlAndRecording() = runTest {
        // The mirror of the test above, and the reason that one is scoped to the FILE pair only.
        //
        // `selectedFilePath` / `selectedFileName` are shared by PHOTO, PDF and TEXT_FILE, so a stale
        // value there really can be posted under the wrong material. Nothing else can: `inputText`,
        // `inputUrl` and `recordedAudioPath` are each read by exactly ONE branch of
        // `buildInputData`, so a leftover cannot be mistaken for another material's payload.
        //
        // Clearing them anyway would buy no correctness and cost real work: the compact picker made
        // switching a cheap one-handed tap, so a mis-tap would silently delete a typed paragraph or a
        // finished recording, with no undo and no snackbar. That is the project's anti-regression
        // rule — a component that already held the user's input must keep holding it. This test is
        // what fails if someone widens the wipe back out "for symmetry".
        val vm = createViewModel()
        advanceUntilIdle()
        vm.sendIntent(AnalyzeScreenIntent.OnInputTypeSelected(InputDataType.RAW_TEXT))
        vm.sendIntent(AnalyzeScreenIntent.OnTextInputChanged("buy milk"))
        vm.sendIntent(AnalyzeScreenIntent.OnInputTypeSelected(InputDataType.WEB_LINK))
        vm.sendIntent(AnalyzeScreenIntent.OnUrlInputChanged("https://example.com"))
        vm.sendIntent(AnalyzeScreenIntent.OnInputTypeSelected(InputDataType.VOICE))
        vm.sendIntent(AnalyzeScreenIntent.OnRecordingComplete("/tmp/note.m4a", 42_000L))
        advanceUntilIdle()

        vm.sendIntent(AnalyzeScreenIntent.OnInputTypeSelected(InputDataType.PHOTO))
        advanceUntilIdle()

        val state = vm.screenState.value
        assertEquals(
            "buy milk",
            state.inputText,
            "text typed for RAW_TEXT must survive a switch — only PHOTO/PDF/TEXT_FILE share a field, " +
                "and buildInputData never reads inputText under PHOTO",
        )
        assertEquals(
            "https://example.com",
            state.inputUrl,
            "a URL typed for WEB_LINK must survive — losing it to a mis-tap is a regression, not a fix",
        )
        assertEquals(
            "/tmp/note.m4a",
            state.recordedAudioPath,
            "a finished recording must survive — it is the most expensive payload to reproduce",
        )
        assertEquals(
            42_000L,
            state.recordedAudioDuration,
            "the duration is read beside the path, so the two have to survive together",
        )
    }

    @Test
    fun reSelectingTheSameMaterial_keepsTheFileAlreadyChosen() = runTest {
        // The compact picker's "never mind" tap — closing the grid on the material you are already
        // on — comes through this same intent. Treating it as a change would delete the file the
        // user picked seconds earlier.
        val vm = createViewModel(initialInputKind = AnalyzeInputKind.PHOTO)
        advanceUntilIdle()
        vm.sendIntent(AnalyzeScreenIntent.OnFileSelected("/tmp/receipt.jpg", "receipt.jpg"))
        advanceUntilIdle()

        vm.sendIntent(AnalyzeScreenIntent.OnInputTypeSelected(InputDataType.PHOTO))
        advanceUntilIdle()

        assertEquals("/tmp/receipt.jpg", vm.screenState.value.selectedFilePath)
        assertEquals("receipt.jpg", vm.screenState.value.selectedFileName)
    }

    @Test
    fun switchingMaterial_stillClearsTheErrorAndTheStaleResult() = runTest {
        // The behaviour that already existed and must not be lost while adding the payload reset.
        val vm = createViewModel()
        advanceUntilIdle()
        vm.sendIntent(AnalyzeScreenIntent.OnRecordingError("mic unavailable"))
        advanceUntilIdle()
        assertNotNull(vm.screenState.value.error, "precondition: an error is on screen")

        vm.sendIntent(AnalyzeScreenIntent.OnInputTypeSelected(InputDataType.WEB_LINK))
        advanceUntilIdle()

        assertNull(vm.screenState.value.error)
        assertNull(vm.screenState.value.analyzeResult)
    }

    // ── One page per step: the list of sources, the given input, the way back between them ──────

    @Test
    fun aPickedPhoto_isTheGivenInput_andBackReturnsToTheListFirst() = runTest {
        val vm = createViewModel()
        advanceUntilIdle()
        assertNull(vm.screenState.value.shownInput, "the screen opens on the list of sources")

        vm.sendIntent(AnalyzeScreenIntent.OnPhotoPicked("/tmp/note.jpg", "note.jpg"))
        advanceUntilIdle()
        assertEquals(InputDataType.PHOTO, vm.screenState.value.shownInput)
        assertTrue(vm.screenState.value.photoPreviewFailed, "a photo that cannot be drawn is named instead")

        vm.sendIntent(AnalyzeScreenIntent.OnBackClick)
        advanceUntilIdle()
        assertNull(vm.screenState.value.shownInput)
        assertEquals("/tmp/note.jpg", vm.screenState.value.selectedFilePath, "kept until something new is chosen")
        assertEquals(0, fakeNavigator.backCount)

        vm.sendIntent(AnalyzeScreenIntent.OnBackClick)
        advanceUntilIdle()
        assertEquals(1, fakeNavigator.backCount, "back from the list leaves the screen")
    }

    @Test
    fun aDoorWhosePickerWasClosed_showsTheList_andACancelledPickerChangesNothing() = runTest {
        val vm = createViewModel(initialInputKind = AnalyzeInputKind.PHOTO)
        advanceUntilIdle()
        assertNull(vm.screenState.value.shownInput, "a photo without a file is not an input")

        vm.sendIntent(AnalyzeScreenIntent.OnPickerCancelled(setOf(InputDataType.PHOTO)))
        advanceUntilIdle()
        assertNull(vm.screenState.value.shownInput)
    }

    @Test
    fun cancellingThePickerOfTheKeptFile_showsThatFileAgain_anotherPickerDoesNot() = runTest {
        val vm = createViewModel()
        advanceUntilIdle()
        vm.sendIntent(AnalyzeScreenIntent.OnPhotoPicked("/tmp/note.jpg", "note.jpg"))
        vm.sendIntent(AnalyzeScreenIntent.OnChooseOtherClick)
        advanceUntilIdle()

        vm.sendIntent(AnalyzeScreenIntent.OnPickerCancelled(setOf(InputDataType.PDF, InputDataType.TEXT_FILE)))
        advanceUntilIdle()
        assertNull(vm.screenState.value.shownInput, "closing the file picker does not choose the photo")

        vm.sendIntent(AnalyzeScreenIntent.OnPickerCancelled(setOf(InputDataType.PHOTO)))
        advanceUntilIdle()
        assertEquals(InputDataType.PHOTO, vm.screenState.value.shownInput)
    }

    @Test
    fun chooseSomethingElse_keepsTheTypedText_untilItIsOpenedAgain() = runTest {
        val vm = createViewModel()
        advanceUntilIdle()
        vm.sendIntent(AnalyzeScreenIntent.OnInputTypeSelected(InputDataType.RAW_TEXT))
        vm.sendIntent(AnalyzeScreenIntent.OnTextInputChanged("buy milk"))
        vm.sendIntent(AnalyzeScreenIntent.OnChooseOtherClick)
        advanceUntilIdle()
        assertNull(vm.screenState.value.shownInput)

        vm.sendIntent(AnalyzeScreenIntent.OnInputTypeSelected(InputDataType.RAW_TEXT))
        advanceUntilIdle()
        assertEquals(InputDataType.RAW_TEXT, vm.screenState.value.shownInput)
        assertEquals("buy milk", vm.screenState.value.inputText)
    }

    @Test
    fun theFileRow_tellsAPdfFromAText_andRefusesTheRest() = runTest {
        assertEquals(InputDataType.PDF, documentTypeOf("application/pdf", "lease"))
        assertEquals(InputDataType.TEXT_FILE, documentTypeOf("text/markdown", "notes.md"))
        assertEquals(InputDataType.PDF, documentTypeOf(null, "Lease.PDF"), "iOS reports no type")
        assertEquals(InputDataType.PDF, documentTypeOf("application/octet-stream", "lease.pdf"))
        assertEquals(InputDataType.TEXT_FILE, documentTypeOf(null, "notes"))
        assertNull(documentTypeOf("image/png", "scan.png"))

        val vm = createViewModel()
        advanceUntilIdle()
        vm.sendIntent(AnalyzeScreenIntent.OnDocumentPicked("/tmp/scan.png", "scan.png", "image/png"))
        advanceUntilIdle()
        assertEquals("analyze_error_invalid_input", vm.screenState.value.error, "the tap must not look ignored")
        assertTrue(vm.screenState.value.errorIsHint)
        assertNull(vm.screenState.value.shownInput)
        vm.sendIntent(AnalyzeScreenIntent.OnDismissError)

        vm.sendIntent(AnalyzeScreenIntent.OnDocumentPicked("/tmp/lease.pdf", "lease.pdf", "application/pdf"))
        advanceUntilIdle()
        assertEquals(InputDataType.PDF, vm.screenState.value.shownInput)
    }

    @Test
    fun aSlowPreview_neverLandsOnTheNextPhoto() = runTest {
        val first = CompletableDeferred<ImageBitmap?>()
        val vm = createViewModel(loadPhoto = { path -> if (path == "/tmp/1.jpg") first.await() else null })
        advanceUntilIdle()
        vm.sendIntent(AnalyzeScreenIntent.OnPhotoPicked("/tmp/1.jpg", "1.jpg"))
        advanceUntilIdle()
        assertFalse(vm.screenState.value.photoPreviewFailed, "still loading is not a failure")

        vm.sendIntent(AnalyzeScreenIntent.OnPhotoPicked("/tmp/2.jpg", "2.jpg"))
        vm.sendIntent(AnalyzeScreenIntent.OnInputTypeSelected(InputDataType.RAW_TEXT))
        first.complete(null)
        advanceUntilIdle()
        assertNull(vm.screenState.value.photoPreview)
        assertFalse(vm.screenState.value.photoPreviewFailed)
    }

    @Test
    fun makeAList_withNothingGiven_saysSoInPlace_andSendsNothing() = runTest {
        val vm = createViewModel(initialInputKind = AnalyzeInputKind.WEB_LINK)
        advanceUntilIdle()
        vm.sendIntent(AnalyzeScreenIntent.OnAnalyzeClick)
        advanceUntilIdle()
        assertEquals("analyze_error_empty_url", vm.screenState.value.inputError)

        vm.sendIntent(AnalyzeScreenIntent.OnInputTypeSelected(InputDataType.RAW_TEXT))
        advanceUntilIdle()
        assertNull(vm.screenState.value.inputError, "the link's error does not follow to the text")
        vm.sendIntent(AnalyzeScreenIntent.OnAnalyzeClick)
        advanceUntilIdle()
        assertEquals("analyze_error_empty_text", vm.screenState.value.inputError)
        vm.sendIntent(AnalyzeScreenIntent.OnTextInputChanged("m"))
        advanceUntilIdle()
        assertNull(vm.screenState.value.inputError)

        vm.sendIntent(AnalyzeScreenIntent.OnInputTypeSelected(InputDataType.VOICE))
        vm.sendIntent(AnalyzeScreenIntent.OnAnalyzeClick)
        advanceUntilIdle()
        assertEquals("analyze_error_no_recording", vm.screenState.value.error)
        assertTrue(vm.screenState.value.errorIsHint)
        assertEquals(0, fakeAnalyzeRepository.analyzeCallCount)
    }

    // ── Credits: a shortage always has a way out ────────────────────────────────────────────────

    @Test
    fun shortOfCredits_free_opensOnePaywall_perVisit_andKeepsTheInput() = runTest {
        fakeUserDataRepository.update(UserData(userId = "u", aiCredits = 8))
        val vm = createViewModel(actionCostProvider = FakeActionCostProvider(20))
        advanceUntilIdle()
        vm.sendIntent(AnalyzeJobIntent.OnScreenEntered("t1"))
        vm.sendIntent(AnalyzeScreenIntent.OnInputTypeSelected(InputDataType.RAW_TEXT))
        vm.sendIntent(AnalyzeScreenIntent.OnTextInputChanged("buy milk"))
        advanceUntilIdle()
        assertEquals(CreditsWayOut.GetMore, vm.screenState.value.creditsWayOut)

        vm.sendIntent(AnalyzeJobIntent.OnUpgradeClick)
        vm.sendIntent(AnalyzeJobIntent.OnUpgradeClick)
        advanceUntilIdle()
        assertEquals(listOf("analyze_insufficient_credits"), fakeNavigator.paywallSources)

        vm.sendIntent(AnalyzeJobIntent.OnScreenLeft)
        vm.sendIntent(AnalyzeJobIntent.OnScreenEntered("t1"))
        advanceUntilIdle()
        assertEquals("buy milk", vm.screenState.value.inputText)
        vm.sendIntent(AnalyzeJobIntent.OnUpgradeClick)
        advanceUntilIdle()
        assertEquals(2, fakeNavigator.paywallSources.size, "after a closed paywall the button works again")
    }

    @Test
    fun wayOut_dependsOnWhoIsShort_andNobodyIsShortBeforeTheWalletIsRead() = runTest {
        val cost = FakeActionCostProvider(20)
        val unread = createViewModel(actionCostProvider = cost)
        advanceUntilIdle()
        assertFalse(unread.screenState.value.isBalanceKnown)
        assertNull(unread.screenState.value.creditsWayOut, "a default 0 is not a balance")

        fakeUserDataRepository.update(UserData(userId = "u", aiCredits = 0, isPremium = true))
        val premium = createViewModel(actionCostProvider = cost)
        advanceUntilIdle()
        assertEquals(CreditsWayOut.DailyRefill, premium.screenState.value.creditsWayOut)
        premium.sendIntent(AnalyzeJobIntent.OnUpgradeClick)
        advanceUntilIdle()
        assertEquals(emptyList(), fakeNavigator.paywallSources, "Premium has nothing to buy")

        fakeUserDataRepository.update(UserData(userId = "u", aiCredits = 0))
        val guest = createViewModel(actionCostProvider = cost, platformName = "web")
        advanceUntilIdle()
        assertEquals(CreditsWayOut.SignIn, guest.screenState.value.creditsWayOut)

        fakeUserDataRepository.update(UserData(userId = "u", aiCredits = 20))
        advanceUntilIdle()
        assertNull(guest.screenState.value.creditsWayOut, "refilled while the form was open")
    }

    @Test
    fun spendableCredits_areWhatRunningJobsLeave() {
        val state = AnalyzeScreenState(aiCredits = 30, aiActionCost = 20, creditsReservedByRunningJobs = 20)
        assertEquals(10, state.spendableCredits)
        assertEquals(CreditsWayOut.GetMore, state.creditsWayOut)
        assertEquals(0, state.copy(aiCredits = 5).spendableCredits)
    }

    // ── Failure and running jobs ────────────────────────────────────────────────────────────────

    @Test
    fun afterAFailure_backShowsTheInput_chooseOtherShowsTheList_bothKeepIt() = runTest {
        fakeAnalyzeRepository.analyzeShouldFail = true
        val vm = createViewModel()
        advanceUntilIdle()
        vm.sendIntent(AnalyzeJobIntent.OnScreenEntered("t1"))
        vm.startManualRawTextAnalysis("weekly groceries")
        advanceUntilIdle()
        assertTrue(vm.screenState.value.jobPhase is AnalyzeJobPhase.Failed)

        vm.sendIntent(AnalyzeScreenIntent.OnBackClick)
        advanceUntilIdle()
        assertEquals(InputDataType.RAW_TEXT, vm.screenState.value.shownInput)
        assertEquals("weekly groceries", vm.screenState.value.inputText)
        assertEquals(0, fakeNavigator.backCount)

        vm.sendIntent(AnalyzeScreenIntent.OnAnalyzeClick)
        advanceUntilIdle()
        assertTrue(vm.screenState.value.jobPhase is AnalyzeJobPhase.Failed)
        vm.sendIntent(AnalyzeScreenIntent.OnChooseOtherClick)
        advanceUntilIdle()
        assertEquals(AnalyzeJobPhase.Editing, vm.screenState.value.jobPhase)
        assertNull(vm.screenState.value.shownInput)
        assertEquals("weekly groceries", vm.screenState.value.inputText)
    }

    @Test
    fun theRunningJobRow_opensThatJob_withItsOwnSource() = runTest {
        val gate = CompletableDeferred<Unit>()
        fakeAnalyzeRepository.gate = gate
        fakeAnalyzeRepository.resultName = "Groceries"
        val vm = createViewModel()
        advanceUntilIdle()
        vm.sendIntent(AnalyzeJobIntent.OnRunningJobClick)
        advanceUntilIdle()
        assertEquals(AnalyzeJobPhase.Editing, vm.screenState.value.jobPhase, "nothing runs, nothing opens")

        vm.sendIntent(AnalyzeJobIntent.OnScreenEntered("t1"))
        vm.startManualRawTextAnalysis("weekly groceries")
        advanceUntilIdle()
        vm.sendIntent(AnalyzeJobIntent.OnScreenLeft)
        vm.sendIntent(AnalyzeJobIntent.OnScreenEntered("t2"))
        advanceUntilIdle()
        assertEquals(1, vm.screenState.value.otherJobsInProgress, "precondition: the row is on the page")

        vm.sendIntent(AnalyzeJobIntent.OnRunningJobClick)
        advanceUntilIdle()
        assertTrue(vm.screenState.value.jobPhase is AnalyzeJobPhase.Waiting)
        assertEquals(InputDataType.RAW_TEXT, vm.screenState.value.jobInputType)
        assertEquals(1, fakeAnalyzeRepository.analyzeCallCount, "watching starts nothing new")

        gate.complete(Unit)
        advanceUntilIdle()
        assertTrue(fakeNavigator.navigatedToChecklistDetail, "whoever watches the job gets its list")
    }

    // ── Test doubles ────────────────────────────────────────────────────────────

    /**
     * Drives the create path: [analyzeData] returns a result with [resultName] as the suggested
     * name (kept non-blank by callers so the SUT never hits the `getString` fallback), and
     * [createChecklistFromResult] returns a checklist with [CREATED_ID]. Either step can fail.
     */
    private class FakeAnalyzeRepository : AnalyzeRepository {
        var analyzeShouldFail = false
        var createShouldFail = false
        var resultName: String? = "AI Name"

        var analyzeCallCount = 0
        var createCallCount = 0
        var lastInput: AnalyzeInputData? = null
        var lastCreateName: String? = null

        /** When set, [analyzeData] suspends on it — the request is "in flight" until the test completes it. */
        var gate: CompletableDeferred<Unit>? = null

        override suspend fun analyzeData(
            inputData: AnalyzeInputData,
            targetChecklist: Checklist?,
        ): Result<AnalyzeResult> {
            analyzeCallCount++
            lastInput = inputData
            gate?.await()
            if (analyzeShouldFail) return Result.failure(RuntimeException("analyze failed"))
            return Result.success(AnalyzeResult(suggestedItems = emptyList(), suggestedName = resultName))
        }

        override suspend fun createChecklistFromResult(
            name: String,
            result: AnalyzeResult,
        ): Result<Checklist> {
            createCallCount++
            lastCreateName = name
            if (createShouldFail) return Result.failure(RuntimeException("create failed"))
            return Result.success(Checklist(id = CREATED_ID, name = name, items = emptyList()))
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

    /** Serves a fixed server-side action cost. */
    private class FakeActionCostProvider(cost: Int) : AiActionCostProvider {
        override val actionCost: StateFlow<Int?> = MutableStateFlow(cost)
        override suspend fun refresh(): Result<Int> = Result.success(actionCost.value!!)
    }

    private class FakeAppNavigator : AppNavigator {
        var navigatedToMainScreen = false
        var navigatedToChecklistDetail = false
        var lastDetailChecklistId: Long? = null
        var lastDetailClearBackStack = false
        var navigatedToAnalyzeScreen = false
        var navigatedToAnalyzeResultPreview = false

        override val events: SharedFlow<AppNavEvent> = MutableSharedFlow()
        override val backStack: NavBackStack<NavKey> = NavBackStack()
        override fun showWidgetInstruction() {}
        override fun requestCreateWeeklyChecklist() {}
        var backCount = 0
        val paywallSources = mutableListOf<String>()
        override fun onBack() {
            backCount++
        }
        override fun navigateToWelcomeOnboarding() {}
        override fun navigateToMainScreen(clearBackStack: Boolean) {
            navigatedToMainScreen = true
        }
        override fun navigateToDebugMenu() {}
        override fun navigateToStoreScreenshot() {}
        override fun navigateToCreateChecklistScreen(templateId: Int?, initialText: String?) {}
        override fun navigateToEditChecklist(checklistId: Long) {}
        override fun navigateToTemplatesScreen() {}
        override fun navigateToTemplatePreview(templateId: String) {}
        override fun navigateToAnalyzeWithInput(
            inputKind: AnalyzeInputKind,
            entrySource: AiEntrySource,
        ) = Unit

        override fun navigateToAnalyzeScreen(checklistId: Long?, fillDefault: Boolean, initialText: String?, autoAnalyze: Boolean) {
            navigatedToAnalyzeScreen = true
        }
        override fun navigateToAnalyzeResultPreview() {
            navigatedToAnalyzeResultPreview = true
        }
        override fun navigateToChecklistDetail(checklistId: Long, focusItemId: String?, clearBackStack: Boolean) {
            navigatedToChecklistDetail = true
            lastDetailChecklistId = checklistId
            lastDetailClearBackStack = clearBackStack
        }
        override fun navigateToFillDetail(fillId: Long, clearBackStack: Boolean) {}
        override fun navigateToFillsList(checklistId: Long) {}
        override fun navigateToPaywall(source: String) {
            paywallSources += source
        }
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

    private class FakeUserDataRepository : UserDataRepository {
        private val dataFlow = MutableStateFlow(UserData())

        override fun getUserDataFlow(): StateFlow<UserData> = dataFlow
        override suspend fun getUserData(): UserData = dataFlow.value
        override suspend fun update(userData: UserData) {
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

    private class RecordingAnalyticsTracker : AnalyticsTracker {
        val events = mutableListOf<Pair<String, Map<String, Any>>>()

        override fun setUserId(userId: String) {}
        override fun setUserProperties(properties: Map<String, Any>) {}
        override fun screenView(name: String) {}
        override fun event(name: String, params: Map<String, Any>) {
            events.add(name to params)
        }
    }

    /** Records the checklist id handed to the activation funnel (or null if never called). */
    private class RecordingActivationCoordinator : ActivationCoordinator {
        var lastChecklistId: Long? = null
        var lastUserChecklistId: Long? = null

        override val reminderOptInRequests: SharedFlow<Long> = MutableSharedFlow()

        override suspend fun onAiChecklistCreated(checklistId: Long) {
            lastChecklistId = checklistId
        }

        override suspend fun onUserChecklistCreated(checklistId: Long) {
            lastUserChecklistId = checklistId
        }
        override suspend fun reportReminderOptInOutcome(granted: Boolean) {}
    }

    private class FakeRemoteConfigProvider : RemoteConfigProvider {
        override suspend fun fetchAndActivate(): Boolean = true
        override fun getBoolean(key: String, defaultValue: Boolean): Boolean = defaultValue
        override fun getString(key: String, defaultValue: String): String = defaultValue
        override fun getLong(key: String, defaultValue: Long): Long = defaultValue
    }

    /** Backs [GetSubscriptionStatusUseCase] with a FREE (non-premium) status flow. */
    private class FakePaywallRepository : PaywallRepository {
        override val subscriptionStatus: Flow<SubscriptionStatus> = flowOf(SubscriptionStatus.FREE)
        override suspend fun getOfferings(offeringId: String): Result<PaywallOffering?> =
            Result.success(null)
        override suspend fun purchase(packageId: String): PurchaseResult = PurchaseResult.Cancelled
        override suspend fun restorePurchases(): RestoreResult = RestoreResult.NoActiveSubscription
        override suspend fun refreshSubscriptionStatus() {}
        override fun isConfigured(): Boolean = true
        override suspend fun logIn(appUserId: String): Result<LoginResult> =
            Result.failure(NotImplementedError())
        override suspend fun logOut(): Result<SubscriptionStatus> =
            Result.success(SubscriptionStatus.FREE)
    }

    private class FakeChecklistRepository : ChecklistRepository {
        // Returned by getChecklistById for fill mode (init's loadTargetChecklist).
        var checklistForId: Checklist? = null

        override val checklists: Flow<List<Checklist>> = flowOf(emptyList())

        override suspend fun getChecklistById(id: Long): Checklist? = checklistForId
        override fun observeChecklistById(id: Long): Flow<Checklist?> = flowOf(checklistForId)

        override suspend fun addChecklist(checklist: Checklist): Long = 1L
        override suspend fun updateChecklist(checklist: Checklist) {}
        override suspend fun updateChecklistTemplate(checklist: Checklist) {}
        override suspend fun deleteChecklist(checklist: Checklist) {}
        override suspend fun reorderChecklists(orderedIds: List<Long>) {}
        override suspend fun setSeparateCompleted(checklistId: Long, value: Boolean) {}
        override suspend fun setAutoDeleteCompleted(checklistId: Long, value: Boolean) {}
        override suspend fun setFoldersEnabled(checklistId: Long, value: Boolean) {}
        override suspend fun setReminder(checklistId: Long, reminderAt: Long?) {}
        override suspend fun countActiveReminders(): Int = 0
        override suspend fun getActiveReminders(): List<ChecklistReminderInfo> = emptyList()
        override suspend fun getDefaultFillOneShot(checklistId: Long): ChecklistFill? = null
        override suspend fun getAllItemRemindersForRescheduling(): List<ItemReminderInfo> = emptyList()
        override suspend fun setRepeatSchedule(checklistId: Long, rule: ReminderRepeatRule, timeOfDayMinutes: Int, firstTriggerAt: Long) {}
        override suspend fun advanceRepeatSchedule(checklistId: Long, nextAt: Long?, newCount: Int) {}
        override suspend fun clearRepeatSchedule(checklistId: Long) {}
        override suspend fun resetDefaultFillChecks(checklistId: Long) {}
        override suspend fun countActiveRepeatSchedules(): Int = 0
        override suspend fun getActiveRepeatSchedules(): List<ChecklistRepeatInfo> = emptyList()
        override suspend fun getPastDueRepeatSchedules(nowMillis: Long): List<ChecklistRepeatInfo> = emptyList()
        override suspend fun getTotalAdditionalFillCount(): Int = 0
        override suspend fun getWeeklyChecklistCount(): Int = 0
        override val weeklyChecklistCount: Flow<Int> = flowOf(0)
        override fun observeRemindersInRange(fromMs: Long, toMs: Long): Flow<List<TodayReminderInfo>> = flowOf(emptyList())
        override suspend fun getRemindersInRange(fromMs: Long, toMs: Long): List<TodayReminderInfo> = emptyList()
        override suspend fun togglePriority(fillId: Long, itemId: String): Result<Unit> = Result.success(Unit)
        override suspend fun addAttachment(fillId: Long, itemId: String, attachment: Attachment) {}
        override suspend fun removeAttachment(fillId: Long, itemId: String, attachmentId: String) {}
        override fun getFillsByChecklistId(checklistId: Long): Flow<List<ChecklistFill>> = flowOf(emptyList())
        override fun getDefaultFillByChecklistId(checklistId: Long): Flow<ChecklistFill?> = flowOf(null)
        override fun getAdditionalFillsByChecklistId(checklistId: Long): Flow<List<ChecklistFill>> = flowOf(emptyList())
        override suspend fun getFillById(id: Long): ChecklistFill? = null
        override suspend fun getFillCountByChecklistId(checklistId: Long): Int = 0
        override suspend fun addFill(fill: ChecklistFill): Long = 1L
        override suspend fun updateFill(fill: ChecklistFill) {}
        override suspend fun deleteFill(fill: ChecklistFill) {}
        override suspend fun reorderItems(fill: ChecklistFill, checklist: Checklist) {}
    }
}

package com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.night_summary_failed
import androidx.lifecycle.SavedStateHandle
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnsweredTask
import com.antonchuraev.homesearchchecklist.core.common.api.ReminderTarget
import com.antonchuraev.homesearchchecklist.core.common.api.TaskReminderQuestion
import com.antonchuraev.homesearchchecklist.core.datastore.api.MorningSummaryMessage
import com.antonchuraev.homesearchchecklist.core.datastore.api.MorningSummaryRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.MorningSummarySample
import com.antonchuraev.homesearchchecklist.core.datastore.api.WidgetOfferGate
import com.antonchuraev.homesearchchecklist.core.common.api.NavVariant
import com.antonchuraev.homesearchchecklist.core.navigation.api.ShellLaunch
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.dates.ItemDateReader
import com.antonchuraev.homesearchchecklist.feature.analyze.domain.dates.ItemDates
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.SmartDateParserImpl
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder.ReminderCoordinator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.EnsureInboxUseCase
import com.antonchuraev.homesearchchecklist.feature.onboarding.presentation.welcome.WelcomeOnboardingViewModelTest.*
import com.antonchuraev.homesearchchecklist.feature.user.domain.usecase.CompleteOnboardingUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/**
 * The questions after the first task (SPEC onboarding-best-2026-12-26 §3, 4, 7), through the ViewModel: the task and
 * its time are stored before anything is asked of the system, the dialog comes only after "Deal" and once, and Home
 * is told what was answered.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingPathTest {

    private val dispatcher = StandardTestDispatcher()
    private lateinit var calls: MutableList<String>
    private lateinit var navigator: FakeAppNavigator
    private lateinit var repository: FakeChecklistRepository
    private lateinit var analyze: FakeAnalyzeRepository
    private lateinit var activation: RecordingActivationCoordinator
    private lateinit var analytics: RecordingAnalyticsTracker
    private lateinit var shell: FakeShellLaunchRequests
    private lateinit var alarms: RecordingScheduler
    private lateinit var account: FakeAccount
    private lateinit var home: RecordingQuestion
    private lateinit var summary: FakeSummary
    private lateinit var widget: FakeWidget
    private lateinit var gate: FakeGate
    private var isPermitted = false
    private var now: Instant = NOW

    @BeforeTest
    fun setup() {
        Dispatchers.setMain(dispatcher)
        reset()
    }

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun reset() {
        calls = mutableListOf()
        navigator = FakeAppNavigator(calls)
        repository = FakeChecklistRepository()
        analyze = FakeAnalyzeRepository()
        activation = RecordingActivationCoordinator()
        analytics = RecordingAnalyticsTracker()
        shell = FakeShellLaunchRequests()
        alarms = RecordingScheduler()
        account = FakeAccount()
        home = RecordingQuestion()
        summary = FakeSummary()
        widget = FakeWidget()
        gate = FakeGate()
        isPermitted = false
        now = NOW
    }

    private fun viewModel(handle: SavedStateHandle = SavedStateHandle(), variant: NavVariant = NavVariant.V2, hasPorts: Boolean = true): WelcomeOnboardingViewModel {
        val reminders = ReminderCoordinator(repository, alarms, { now }, { TimeZone.UTC })
        return WelcomeOnboardingViewModel(
            savedStateHandle = handle,
            navigator = navigator,
            completeOnboardingUseCase = CompleteOnboardingUseCase(FakeUserDataRepository(calls)),
            checklistRepository = repository,
            analyzeRepository = analyze,
            activationCoordinator = activation,
            analyticsTracker = analytics,
            logger = NoOpLogger(),
            navExperimentResolver = FixedNavResolver(variant),
            ensureInbox = EnsureInboxUseCase(repository, analytics, NoOpLogger()),
            shellLaunchRequests = shell,
            voiceTranscriber = FakeVoiceTranscriber(),
            captureHandoff = FakeCaptureHandoff(),
            reminderCoordinator = reminders,
            dateParser = SmartDateParserImpl(NoOpLogger()),
            account = account,
            reminderQuestion = home,
            itemDates = ItemDates(
                reader = ItemDateReader(SmartDateParserImpl(NoOpLogger()), { now }, { TimeZone.UTC }),
                checklistRepository = repository,
                reminderCoordinator = reminders,
                remoteConfigProvider = DefaultsRemoteConfig,
                isPremium = { false },
                logger = NoOpLogger(),
            ),
            pathPorts = OnboardingPathPorts(
                summary = summary,
                sample = MorningSummarySample { task, due -> MorningSummaryMessage("sample:$task", "$due") },
                widget = widget,
                widgetGate = gate,
                areNotificationsEnabled = { isPermitted },
            ).takeIf { hasPorts },
            isCallAvailable = false,
            isDebugBuild = false,
            stringResolver = WelcomeStringResolver { "text" },
            now = { now },
            timeZone = { TimeZone.UTC },
        )
    }

    private fun WelcomeOnboardingViewModel.path(intent: PathIntent) = onIntent(OnboardingIntent.OnPath(intent))
    private val WelcomeOnboardingViewModel.step get() = screenState.value.step
    private val WelcomeOnboardingViewModel.asks get() = assertNotNull(screenState.value.path)

    private fun TestScope.sent(text: String = "Call mum", handle: SavedStateHandle = SavedStateHandle()): WelcomeOnboardingViewModel {
        val vm = viewModel(handle)
        vm.onIntent(OnboardingIntent.OnInputChanged(text))
        advanceUntilIdle()
        vm.onIntent(OnboardingIntent.OnFirstTaskSend)
        advanceUntilIdle()
        return vm
    }

    /** At the agreement, with the answers given. */
    private fun TestScope.atPact(time: Boolean = true, plan: Boolean = true, permission: PathPermission = PathPermission.CanAsk): WelcomeOnboardingViewModel {
        val vm = sent()
        vm.path(PathIntent.OnPermission(permission))
        vm.path(PathIntent.OnWhen(if (time) WhenAnswer.First else WhenAnswer.NoNeed))
        advanceUntilIdle()
        vm.path(PathIntent.OnMorning(if (plan) MorningChoice.Yes else MorningChoice.NoNeed))
        advanceUntilIdle()
        assertEquals(OnboardingStep.Pact, vm.step)
        return vm
    }

    private fun TestScope.deal(vm: WelcomeOnboardingViewModel) {
        vm.path(PathIntent.OnDeal)
        advanceUntilIdle()
    }

    private fun TestScope.dialog(vm: WelcomeOnboardingViewModel, granted: Boolean) {
        assertTrue(vm.asks.isDialogDue)
        vm.path(PathIntent.OnDialogOpened)
        vm.path(PathIntent.OnDialogResult(granted, permanentlyDenied = false))
        advanceUntilIdle()
    }

    private fun events(name: String) = analytics.events.filter { it.first == name }.map { it.second }
    private fun task() = assertNotNull(repository.inboxFill).items.single()
    private fun isAtHome() = navigator.navigatedToMainScreen

    // ── Rules ──────────────────────────────────────────────────────────────────

    @Test
    fun steps_onlyWhatIsLeftToAsk() {
        fun way(hasTime: Boolean, canAsk: Boolean, morning: MorningDecision): List<OnboardingStep> {
            val steps = mutableListOf<OnboardingStep>()
            var next = nextPathStep(null, PathFacts(hasTime, canAsk, morning))
            while (next != null) {
                steps += next
                next = nextPathStep(next, PathFacts(hasTime, canAsk, morning))
            }
            return steps
        }
        val (whenStep, morningStep, pact) = listOf(OnboardingStep.When, OnboardingStep.Morning, OnboardingStep.Pact)
        assertEquals(listOf(whenStep, morningStep), way(hasTime = false, canAsk = true, MorningDecision.Open))
        assertEquals(listOf(whenStep, morningStep, pact), way(hasTime = false, canAsk = true, MorningDecision.Yes))
        assertEquals(listOf(whenStep, morningStep), way(hasTime = false, canAsk = true, MorningDecision.No), "two refusals: no agreement")
        assertEquals(listOf(morningStep, pact), way(hasTime = true, canAsk = true, MorningDecision.No))
        assertEquals(listOf(morningStep, pact), way(hasTime = false, canAsk = false, MorningDecision.Yes), "the reminder limit is used up")
        assertEquals(listOf(pact), way(hasTime = true, canAsk = true, MorningDecision.NotAsked), "the plan is on already")
        assertEquals(emptyList(), way(hasTime = false, canAsk = false, MorningDecision.NotAsked))
    }

    /** The table under the signature moment, whole. */
    @Test
    fun pactOutcomes_everyRow() {
        val home = PactOutcome.HomeWithReminders
        val widget = PactOutcome.Widget
        PathPermission.entries.forEach { permission ->
            listOf(false, true).forEach { asked ->
                fun of(answer: PactAnswer) = pactOutcome(answer, permission, asked)
                val row = "$permission, asked=$asked"
                assertEquals(
                    when {
                        permission == PathPermission.Granted -> home
                        permission == PathPermission.CanAsk && !asked -> PactOutcome.AskAndroid
                        else -> widget
                    },
                    of(PactAnswer.Deal),
                    row,
                )
                assertEquals(home, of(PactAnswer.DialogAllowed), row)
                assertEquals(widget, of(PactAnswer.DialogRefused), row)
                assertEquals(widget, of(PactAnswer.WithoutNotifications), row)
                assertEquals(if (permission == PathPermission.Granted) home else PactOutcome.Stay, of(PactAnswer.BackFromSettings), row)
                assertEquals(PactOutcome.HomeWithout, of(PactAnswer.Skip), row)
            }
        }
        assertEquals(listOf(home), PactOutcome.entries.filter { it.switchesOn })
    }

    @Test
    fun sentence_keepsTheTranslationsOrder() {
        val sentence = fillSentence("in the list B there are A of them", listOf("A", "B"), listOf("3", "\"This week\""))
        assertEquals("in the list \"This week\" there are 3 of them", sentence.text)
        assertEquals(listOf("3", "\"This week\""), sentence.values.map { sentence.text.substring(it) })
    }

    @Test
    fun longName_isCutToWhatFits() {
        assertEquals("Call mum", fitName("Call mum") { true })
        assertEquals("Call…", fitName("Call mum about Sunday") { it.length <= 6 })
        assertEquals("ab…", fitName("ab\uD83D\uDE00cd") { it.length <= 4 }, "an emoji is not cut in half")
    }

    // ── The way through ────────────────────────────────────────────────────────

    @Test
    fun wholePath_timeThenPlanThenDeal() = runTest(dispatcher) {
        val vm = sent()
        assertEquals("Call mum", task().text, "the task is stored before the first question")
        assertNull(task().reminderAt)
        assertEquals(listOf("complete"), calls, "a killed app opens on Home from here on")
        assertEquals(OnboardingStep.When, vm.step)

        vm.path(PathIntent.OnWhen(WhenAnswer.First))
        runCurrent()
        assertEquals(EVENING, task().reminderAt, "stored before anything else happens")
        assertEquals(OnboardingStep.When, vm.step, "it is seen in the card first")
        advanceUntilIdle()
        assertEquals(OnboardingStep.Morning, vm.step)
        assertEquals("sample:Call mum" to "$EVENING", vm.asks.sample?.let { it.title to it.body })

        vm.path(PathIntent.OnMorning(MorningChoice.Yes))
        advanceUntilIdle()
        assertEquals(OnboardingStep.Pact, vm.step)
        assertNull(summary.time.value, "the answer is only remembered")

        vm.path(PathIntent.OnDeal)
        advanceTimeBy(599)
        assertFalse(vm.asks.isDialogDue, "the seal lands first")
        advanceUntilIdle()
        assertEquals(EVENING, task().reminderAt)
        assertNull(summary.time.value)
        assertFalse(isAtHome())

        dialog(vm, granted = true)
        assertEquals(480, summary.time.value)
        assertTrue(isAtHome())
        assertEquals(ShellLaunch.OpenInbox(), shell.pending.value)
        assertEquals(EVENING, alarms.reminders.last().at)
        val answered = home.answered.single()
        assertEquals(EVENING, answered.dueAt)
        assertTrue(answered.notified)
        assertFalse(answered.refused)
        assertEquals(480, answered.planMinutes)
        assertEquals(listOf(false), home.planAsked)
        assertTrue(home.saved.isEmpty(), "Home asks nothing again")
        assertEquals(listOf("asked"), activation.order, "nor does the one-time reminder sheet")
        assertEquals(0, gate.claims)

        val completed = events(AnalyticsEvents.Onboarding.COMPLETED).single()
        assertEquals(listOf("first_task", "true", "true"), listOf(AnalyticsParams.SEED, AnalyticsParams.HAS_TIME, AnalyticsParams.HAS_MORNING).map { completed[it] })
        assertEquals(listOf<Any?>("first_task", "when", "morning", "pact"), events(AnalyticsEvents.Onboarding.STEP_VIEWED).map { it[AnalyticsParams.STEP] })
        assertEquals(listOf<Any?>("first_task", "when", "morning", "pact"), events(AnalyticsEvents.Onboarding.STEP_COMPLETED).map { it[AnalyticsParams.STEP] })
        assertEquals(listOf<Any?>("first", "yes"), events(AnalyticsEvents.CaptureQuestion.ANSWERED).map { it[AnalyticsEvents.CaptureQuestion.PARAM_ANSWER] })
        assertEquals(1, events(AnalyticsEvents.Onboarding.PACT_ACCEPTED).size)
        assertTrue(analytics.events.none { (_, params) -> params.values.any { "Call mum" in it.toString() } }, "never the text")
    }

    @Test
    fun taskWithATime_startsWithThePlan() = runTest(dispatcher) {
        val vm = sent("Call mum tomorrow at 7 pm")
        assertEquals(OnboardingStep.Morning, vm.step)
        assertNotNull(home.held.single(), "the permission is still to be asked for")
        vm.onIntent(OnboardingIntent.OnBack)
        advanceUntilIdle()
        assertTrue(isAtHome(), "nothing was asked before it")
    }

    /** The sample, the letter and the notification put the time after the name: the name must not have it too. */
    @Test
    fun taskWithATime_isCalledWithoutIt() = runTest(dispatcher) {
        val vm = sent("Call mum tomorrow at 7 pm")
        val at = Instant.parse("2026-12-26T19:00:00Z").toEpochMilliseconds()
        assertEquals("Call mum" to at, task().let { it.text to it.reminderAt })
        assertEquals("Call mum", assertNotNull(repository.inboxChecklist).items.single().text)
        assertEquals("Call mum", vm.asks.task.text)
        assertEquals("sample:Call mum", vm.asks.sample?.title)
        vm.onIntent(OnboardingIntent.OnSkip)
        advanceUntilIdle()
        assertEquals("Call mum", home.saved.single().first.text)
    }

    @Test
    fun dontAllow_theTimeStays_thePlanIsOff_theWidgetIsOffered() = runTest(dispatcher) {
        val vm = atPact()
        deal(vm)
        dialog(vm, granted = false)

        assertEquals(OnboardingStep.Widget, vm.step)
        assertEquals(EVENING, task().reminderAt)
        assertNull(summary.time.value)
        assertEquals(1, gate.claims)
        assertEquals("onboarding_refused", events(AnalyticsEvents.Widget.PROMO_SHOWN).single()[AnalyticsEvents.Widget.PARAM_VARIANT])

        vm.path(PathIntent.OnNotNow)
        advanceUntilIdle()
        assertTrue(isAtHome())
        assertTrue(home.answered.single().refused, "no dialog on Home either")
        assertNull(home.answered.single().planMinutes)
        assertEquals(listOf(false), home.planAsked)
        assertEquals("false", events(AnalyticsEvents.Onboarding.COMPLETED).single()[AnalyticsParams.HAS_MORNING])
    }

    @Test
    fun withoutNotifications_noDialog_andTheWidget() = runTest(dispatcher) {
        val vm = atPact()
        vm.path(PathIntent.OnWithoutNotifications)
        advanceUntilIdle()
        assertFalse(vm.asks.isDialogDue)
        assertEquals(OnboardingStep.Widget, vm.step)
        assertEquals("button", events(AnalyticsEvents.Onboarding.PACT_DECLINED).single()[AnalyticsParams.HOW])
        assertNull(summary.time.value)
    }

    /** The system would let it through, so the refusal has to be kept by us. */
    @Test
    fun withoutNotifications_whilePermitted_theTaskIsMadeSilent() = runTest(dispatcher) {
        val vm = atPact(permission = PathPermission.Granted)
        vm.path(PathIntent.OnWithoutNotifications)
        advanceUntilIdle()
        assertEquals(EVENING, task().reminderAt)
        assertFalse(task().alarmEnabled)
        assertTrue(task().id in alarms.cancelled)
        assertEquals(OnboardingStep.Widget, vm.step)
    }

    @Test
    fun skipOnThePact_goesHome_withNotificationsOff_andNoWidget() = runTest(dispatcher) {
        val vm = atPact()
        vm.onIntent(OnboardingIntent.OnSkip)
        advanceUntilIdle()
        assertTrue(isAtHome())
        assertEquals(0, gate.claims)
        assertNull(summary.time.value)
        assertTrue(home.answered.single().refused)
        assertEquals("skip", events(AnalyticsEvents.Onboarding.PACT_DECLINED).single()[AnalyticsParams.HOW])
    }

    @Test
    fun blockedInSettings_noDialog_andTheWayBackSwitchesEverythingOn() = runTest(dispatcher) {
        val vm = atPact(permission = PathPermission.Blocked)
        deal(vm)
        assertFalse(vm.asks.isDialogDue)
        assertEquals(OnboardingStep.Widget, vm.step)

        vm.path(PathIntent.OnOpenSettings)
        vm.path(PathIntent.OnPermission(PathPermission.Blocked))
        advanceUntilIdle()
        assertEquals(OnboardingStep.Widget, vm.step, "nothing has changed there")

        vm.path(PathIntent.OnPermission(PathPermission.Granted))
        advanceUntilIdle()
        assertTrue(isAtHome())
        assertEquals(480, summary.time.value)
        assertFalse(home.answered.single().refused)
        assertTrue(home.answered.single().notified)
    }

    @Test
    fun permitted_noDialog_straightHome() = runTest(dispatcher) {
        val vm = atPact(permission = PathPermission.Granted)
        deal(vm)
        assertTrue(isAtHome())
        assertEquals(480, summary.time.value)
        assertTrue(events(AnalyticsEvents.NotificationPermission.REQUESTED).isEmpty())
    }

    @Test
    fun twoRefusals_noAgreement() = runTest(dispatcher) {
        val vm = sent()
        vm.path(PathIntent.OnWhen(WhenAnswer.NoNeed))
        advanceUntilIdle()
        vm.path(PathIntent.OnMorning(MorningChoice.NoNeed))
        advanceUntilIdle()

        assertTrue(isAtHome())
        assertTrue(events(AnalyticsEvents.Onboarding.PACT_SHOWN).isEmpty())
        assertTrue(home.answered.single().timeDeclined)
        assertNull(home.answered.single().dueAt)
        assertEquals(listOf(true), home.planAsked)
        assertTrue(home.saved.isEmpty())
        assertEquals(0, gate.claims)
    }

    // ── What Home still has to ask ─────────────────────────────────────────────

    @Test
    fun skipBeforeTheTime_theCardComesOnHome() = runTest(dispatcher) {
        listOf(OnboardingIntent.OnSkip, OnboardingIntent.OnBack).forEach { out ->
            reset()
            val vm = sent()
            assertEquals("Call mum", home.held.single()?.text, "held from the start: a killed app does not lose it")
            vm.onIntent(out)
            advanceUntilIdle()
            assertTrue(isAtHome(), "$out")
            assertEquals("Call mum" to null, home.saved.single().let { it.first.text to it.second }, "$out")
            assertTrue(home.answered.isEmpty(), "$out")
            assertTrue(home.planAsked.isEmpty(), "$out: the plan was not asked about")
        }
    }

    @Test
    fun skipOnThePlan_homeAsksForThePermission_notForTheTime() = runTest(dispatcher) {
        val vm = sent()
        vm.path(PathIntent.OnWhen(WhenAnswer.First))
        advanceUntilIdle()
        assertEquals("Call mum", home.held.last()?.text, "a killed app must still ask for the permission")
        vm.onIntent(OnboardingIntent.OnSkip)
        advanceUntilIdle()
        assertTrue(isAtHome())
        assertEquals("Call mum" to EVENING, home.saved.single().let { it.first.text to it.second })
        assertTrue(home.answered.isEmpty())
        assertTrue(home.planAsked.isEmpty())
    }

    /** Every way out before the agreement with a time on the task and nobody asked for the permission. */
    @Test
    fun aTimeWithoutAPermissionAsked_isHomesToFinish() = runTest(dispatcher) {
        mapOf<String, (WelcomeOnboardingViewModel) -> Unit>(
            "back to the time, skip" to { vm ->
                vm.onIntent(OnboardingIntent.OnBack)
                vm.onIntent(OnboardingIntent.OnSkip)
            },
            "back twice" to { vm -> repeat(2) { vm.onIntent(OnboardingIntent.OnBack) } },
        ).forEach { (name, leave) ->
            reset()
            val vm = sent()
            vm.path(PathIntent.OnWhen(WhenAnswer.First))
            advanceUntilIdle()
            leave(vm)
            advanceUntilIdle()
            assertTrue(isAtHome(), name)
            assertEquals(EVENING, home.saved.single().second, name)
            assertTrue(home.answered.isEmpty(), name)
        }
        reset()
        val typed = sent("Call mum tomorrow at 7 pm")
        typed.onIntent(OnboardingIntent.OnSkip)
        advanceUntilIdle()
        assertEquals(task().reminderAt, home.saved.single().second, "a time typed with the task")

        reset()
        isPermitted = true
        val allowed = sent()
        allowed.path(PathIntent.OnWhen(WhenAnswer.First))
        advanceUntilIdle()
        allowed.onIntent(OnboardingIntent.OnSkip)
        advanceUntilIdle()
        assertTrue(home.saved.isEmpty(), "nothing is left to ask")
        assertTrue(home.answered.single().notified)
    }

    @Test
    fun theTaskIsLetGo_onceThePermissionIsRefused() = runTest(dispatcher) {
        val vm = atPact()
        assertEquals("Call mum", home.held.last()?.text)
        deal(vm)
        assertEquals("Call mum", home.held.last()?.text, "the dialog is up, nothing is decided")
        dialog(vm, granted = false)
        assertEquals(OnboardingStep.Widget, vm.step)
        assertNull(home.held.last(), "killed on the widget, the app does not ask again")
    }

    // ── Failures, taps, back ───────────────────────────────────────────────────

    @Test
    fun timeNotStored_staysAndSaysSo() = runTest(dispatcher) {
        val vm = sent()
        val messages = messagesOf(vm)
        repository.throwOnNextFillWrite = true
        vm.path(PathIntent.OnWhen(WhenAnswer.First))
        advanceUntilIdle()
        assertEquals(OnboardingStep.When, vm.step)
        assertFalse(vm.asks.isBusy)
        assertNull(vm.asks.chosen)
        assertNull(task().reminderAt)
        assertEquals(listOf<OnboardingSideEffect>(OnboardingSideEffect.ShowMessage(Res.string.night_summary_failed)), messages)

        vm.path(PathIntent.OnWhen(WhenAnswer.First))
        advanceUntilIdle()
        assertEquals(EVENING, task().reminderAt)
    }

    /** The alarm is cancelled before the row is written, so a failed write must set it again. */
    @Test
    fun anotherAnswerNotStored_theTimeBeforeStillRings() = runTest(dispatcher) {
        listOf(WhenAnswer.Second, WhenAnswer.NoNeed).forEach { answer ->
            reset()
            val vm = sent()
            vm.path(PathIntent.OnWhen(WhenAnswer.First))
            advanceUntilIdle()
            vm.onIntent(OnboardingIntent.OnBack)
            val armed = alarms.reminders.size
            repository.throwOnNextFillWrite = true
            vm.path(PathIntent.OnWhen(answer))
            advanceUntilIdle()
            assertEquals(OnboardingStep.When, vm.step, "$answer")
            assertEquals(EVENING, task().reminderAt, "$answer")
            assertEquals(listOf(EVENING), alarms.reminders.drop(armed).map { it.at }, "$answer")
        }
    }

    @Test
    fun planNotSwitchedOn_staysOnThePact_andTheSecondDealNeedsNoDialog() = runTest(dispatcher) {
        summary.failures = 1
        val vm = atPact()
        val messages = messagesOf(vm)
        deal(vm)
        dialog(vm, granted = true)
        assertEquals(OnboardingStep.Pact, vm.step)
        assertEquals(PactStage.Open, vm.asks.pact)
        assertFalse(isAtHome())
        assertEquals(1, messages.size)

        deal(vm)
        assertFalse(vm.asks.isDialogDue)
        assertEquals(480, summary.time.value)
        assertTrue(isAtHome())
        assertEquals(1, events(AnalyticsEvents.NotificationPermission.REQUESTED).size)
    }

    @Test
    fun secondTap_isNotTaken() = runTest(dispatcher) {
        val vm = sent()
        vm.path(PathIntent.OnWhen(WhenAnswer.First))
        vm.path(PathIntent.OnWhen(WhenAnswer.Second))
        vm.path(PathIntent.OnWhen(WhenAnswer.NoNeed))
        advanceUntilIdle()
        assertEquals(EVENING, task().reminderAt)
        vm.path(PathIntent.OnMorning(MorningChoice.Yes))
        vm.path(PathIntent.OnDeal)
        vm.path(PathIntent.OnDeal)
        vm.path(PathIntent.OnWithoutNotifications)
        vm.onIntent(OnboardingIntent.OnSkip)
        advanceUntilIdle()
        assertTrue(vm.asks.isDialogDue)
        assertEquals(1, events(AnalyticsEvents.Onboarding.PACT_ACCEPTED).size)
        assertTrue(events(AnalyticsEvents.Onboarding.PACT_DECLINED).isEmpty())
    }

    @Test
    fun back_changesTheAnswer() = runTest(dispatcher) {
        val vm = atPact()
        vm.onIntent(OnboardingIntent.OnBack)
        assertEquals(OnboardingStep.Morning, vm.step)
        vm.onIntent(OnboardingIntent.OnBack)
        assertEquals(OnboardingStep.When, vm.step)
        vm.path(PathIntent.OnWhen(WhenAnswer.NoNeed))
        advanceUntilIdle()
        assertNull(task().reminderAt, "the time given before is taken off")
        assertTrue(task().id in alarms.cancelled)
        vm.path(PathIntent.OnMorning(MorningChoice.NoNeed))
        advanceUntilIdle()
        assertTrue(isAtHome())
        assertEquals(1, events(AnalyticsEvents.Onboarding.PACT_SHOWN).size)
    }

    @Test
    fun closedPicker_isNotARefusal() = runTest(dispatcher) {
        val vm = sent()
        vm.path(PathIntent.OnWhen(WhenAnswer.OtherTime))
        assertEquals(PathPicker.When, vm.asks.picker)
        vm.path(PathIntent.OnPickerClosed)
        advanceUntilIdle()
        assertEquals(OnboardingStep.When, vm.step)
        assertNull(vm.asks.picker)

        val at = NOW.toEpochMilliseconds() + 3 * 3_600_000
        vm.path(PathIntent.OnWhen(WhenAnswer.OtherTime))
        vm.path(PathIntent.OnTimePicked(at))
        advanceUntilIdle()
        assertEquals(at, task().reminderAt)
        assertEquals(OnboardingStep.Morning, vm.step)

        vm.path(PathIntent.OnMorning(MorningChoice.OtherTime))
        vm.path(PathIntent.OnMinutesPicked(435))
        assertEquals(OnboardingStep.Morning, vm.step, "the picker changes the picture, Yes answers")
        assertEquals(435, vm.asks.minutes)
        vm.path(PathIntent.OnPermission(PathPermission.Granted))
        vm.path(PathIntent.OnMorning(MorningChoice.Yes))
        deal(vm)
        assertEquals(435, summary.time.value)
    }

    @Test
    fun tileWhoseTimeHasPassed_givesTheOneItWouldSayNow() = runTest(dispatcher) {
        val vm = sent()
        now = Instant.parse("2026-12-25T19:30:00Z")
        vm.path(PathIntent.OnWhen(WhenAnswer.First))
        advanceUntilIdle()
        assertEquals(Instant.parse("2026-12-25T20:30:00Z").toEpochMilliseconds(), task().reminderAt)
    }

    // ── A new process ──────────────────────────────────────────────────────────

    @Test
    fun processDeath_keepsTheTaskAndTheAnswers() = runTest(dispatcher) {
        val handle = SavedStateHandle()
        val first = sent(handle = handle)
        first.path(PathIntent.OnWhen(WhenAnswer.First))
        advanceUntilIdle()
        first.path(PathIntent.OnMorning(MorningChoice.OtherTime))
        first.path(PathIntent.OnMinutesPicked(420))
        first.path(PathIntent.OnMorning(MorningChoice.Yes))
        advanceUntilIdle()

        val vm = viewModel(handle)
        assertEquals(OnboardingStep.Pact, vm.step)
        assertEquals(PathTask("Call mum", EVENING), vm.asks.task)
        assertEquals(420, vm.asks.minutes)
        assertTrue(vm.asks.hasPlan)
        deal(vm)
        dialog(vm, granted = true)
        assertEquals(420, summary.time.value)
        assertEquals(1, assertNotNull(repository.inboxFill).items.size)
        assertEquals(1, events(AnalyticsEvents.Onboarding.PACT_SHOWN).size)
    }

    @Test
    fun processDeath_onThePlan_theSampleIsWhole_andTheTaskIsHeldAgain() = runTest(dispatcher) {
        val handle = SavedStateHandle()
        sent(handle = handle).path(PathIntent.OnWhen(WhenAnswer.First))
        advanceUntilIdle()

        home = RecordingQuestion()
        val vm = viewModel(handle)
        advanceUntilIdle()
        assertEquals(OnboardingStep.Morning, vm.step)
        assertEquals("$EVENING", vm.asks.sample?.body)
        assertEquals("Call mum", home.held.single()?.text)
    }

    /** Killed while the dialog was up: it has had its one time. */
    @Test
    fun processDeath_underTheDialog_itDoesNotComeAgain() = runTest(dispatcher) {
        val handle = SavedStateHandle()
        val first = sent(handle = handle)
        first.path(PathIntent.OnWhen(WhenAnswer.First))
        advanceUntilIdle()
        first.path(PathIntent.OnMorning(MorningChoice.Yes))
        deal(first)
        assertTrue(first.asks.isDialogDue)

        val vm = viewModel(handle)
        assertEquals(PactStage.Open, vm.asks.pact)
        deal(vm)
        assertFalse(vm.asks.isDialogDue)
        assertEquals(OnboardingStep.Widget, vm.step)
    }

    // ── Where there is no path ─────────────────────────────────────────────────

    @Test
    fun noPath_theInboxOpensAtOnce_andAsksItself() = runTest(dispatcher) {
        suspend fun TestScope.check(name: String, vm: WelcomeOnboardingViewModel, asksOnHome: Boolean = true) {
            vm.onIntent(OnboardingIntent.OnInputChanged("Call mum"))
            vm.onIntent(OnboardingIntent.OnFirstTaskSend)
            advanceUntilIdle()
            assertNull(vm.screenState.value.path, name)
            assertEquals(if (asksOnHome) 1 else 0, home.saved.size, name)
        }
        check("no notifications on this platform", viewModel(hasPorts = false))
        reset()
        check("classic shell", viewModel(variant = NavVariant.CONTROL), asksOnHome = false)
        reset()
        summary.time.value = 480
        val vm = sent()
        assertEquals(OnboardingStep.When, vm.step, "the plan is on: only the time is asked")
        vm.path(PathIntent.OnWhen(WhenAnswer.First))
        advanceUntilIdle()
        assertEquals(OnboardingStep.Pact, vm.step)
        assertFalse(vm.asks.hasPlan)
    }

    // ── After an AI list ───────────────────────────────────────────────────────

    private fun TestScope.listFrom(vararg tasks: String): WelcomeOnboardingViewModel {
        val items = tasks.map { ChecklistItem(text = it) }
        val list = Checklist(id = FakeChecklistRepository.INBOX_ID, name = "This week", items = items)
        analyze.created = list
        analyze.resultName = "This week"
        repository.inboxChecklist = list
        repository.inboxFill = ChecklistFill(
            id = FakeChecklistRepository.INBOX_FILL_ID,
            checklistId = list.id,
            name = "",
            items = items.map { ChecklistFillItem(text = it.text, checked = false, templateItemId = it.id) },
            isDefault = true,
        )
        val vm = viewModel()
        vm.onIntent(OnboardingIntent.OnInputChanged("Pack the suitcase, buy tickets, water the plants"))
        advanceUntilIdle()
        vm.onIntent(OnboardingIntent.OnSplitClick)
        advanceUntilIdle()
        return vm
    }

    @Test
    fun aiListWithDates_agreesOnThem_thenOpens() = runTest(dispatcher) {
        val vm = listFrom("Buy milk", "Yoga tomorrow at 18:00", "Dentist tomorrow at 15:00")
        assertEquals(OnboardingStep.Morning, vm.step)
        assertEquals(PathList(FakeChecklistRepository.INBOX_ID, "This week", dated = 2), vm.asks.task.list)
        assertEquals("Dentist", vm.asks.task.text, "the nearest one stands in the sample")
        assertTrue(activation.order.isEmpty())

        vm.path(PathIntent.OnMorning(MorningChoice.Yes))
        advanceUntilIdle()
        deal(vm)
        dialog(vm, granted = true)
        assertEquals(FakeChecklistRepository.INBOX_ID, navigator.lastDetailChecklistId)
        assertFalse(isAtHome())
        assertEquals(listOf("asked", "list"), activation.order, "the sheet about reminders must know it was asked")
        assertTrue(home.answered.isEmpty())
        assertEquals(480, summary.time.value)
        assertEquals("typed", events(AnalyticsEvents.Onboarding.COMPLETED).single()[AnalyticsParams.SEED])
        assertTrue(analytics.events.none { (_, params) -> params.values.any { "This week" in it.toString() } })
    }

    @Test
    fun aiListWithoutDates_opensAtOnce() = runTest(dispatcher) {
        val vm = listFrom("Buy milk", "Water the plants")
        assertNull(vm.screenState.value.path)
        assertEquals(FakeChecklistRepository.INBOX_ID, navigator.lastDetailChecklistId)
        assertTrue(home.planAsked.isEmpty(), "the card asks later")
        assertEquals(listOf("list"), activation.order)
    }

    @Test
    fun aiList_withoutNotificationsWhilePermitted_allItsDatesGoSilent() = runTest(dispatcher) {
        val vm = listFrom("Buy milk", "Yoga tomorrow at 18:00", "Dentist tomorrow at 15:00")
        vm.path(PathIntent.OnPermission(PathPermission.Granted))
        vm.path(PathIntent.OnMorning(MorningChoice.NoNeed))
        advanceUntilIdle()
        vm.path(PathIntent.OnWithoutNotifications)
        advanceUntilIdle()
        val dated = assertNotNull(repository.inboxFill).items.filter { it.reminderAt != null }
        assertEquals(2, dated.size)
        assertTrue(dated.none { it.alarmEnabled })
    }

    // ── The widget ─────────────────────────────────────────────────────────────

    @Test
    fun widget_oneOfferPerInstall_andNotWhenItIsThere() = runTest(dispatcher) {
        listOf<Pair<String, () -> Unit>>(
            "offered before" to { gate.isFree = false },
            "placed or unsupported" to { widget.wanted = false },
        ).forEach { (name, prepare) ->
            reset()
            prepare()
            val vm = atPact()
            vm.path(PathIntent.OnWithoutNotifications)
            advanceUntilIdle()
            assertTrue(isAtHome(), name)
            assertTrue(events(AnalyticsEvents.Widget.PROMO_SHOWN).isEmpty(), name)
        }
        assertEquals(0, gate.claims, "an offer that cannot be shown is not spent")
    }

    @Test
    fun widget_anyWayBackFromTheLauncherIsHome_anUnsupportedOneGetsTheSteps() = runTest(dispatcher) {
        val vm = atPact()
        vm.path(PathIntent.OnWithoutNotifications)
        advanceUntilIdle()
        widget.pins = false
        vm.path(PathIntent.OnAddWidget)
        advanceUntilIdle()
        assertTrue(vm.asks.isManualOpen)
        assertFalse(isAtHome())
        vm.path(PathIntent.OnManualClosed)
        advanceUntilIdle()
        assertTrue(isAtHome())

        reset()
        val other = atPact()
        other.path(PathIntent.OnWithoutNotifications)
        advanceUntilIdle()
        other.path(PathIntent.OnAddWidget)
        advanceUntilIdle()
        assertTrue(isAtHome())
        assertEquals(1, events(AnalyticsEvents.Widget.PROMO_ACCEPTED).size)
    }

    // ── Fakes ──────────────────────────────────────────────────────────────────

    private fun TestScope.messagesOf(vm: WelcomeOnboardingViewModel): List<OnboardingSideEffect> {
        val effects = mutableListOf<OnboardingSideEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.sideEffect.collect { effects.add(it) } }
        return effects
    }

    private class RecordingQuestion : TaskReminderQuestion {
        val saved = mutableListOf<Pair<ReminderTarget.Item, Long?>>()
        val held = mutableListOf<ReminderTarget.Item?>()
        val answered = mutableListOf<AnsweredTask>()
        val planAsked = mutableListOf<Boolean>()

        override fun onTaskSaved(target: ReminderTarget.Item, dueAt: Long?, repeats: Boolean) {
            saved += target to dueAt
        }
        override suspend fun onTaskHeld(target: ReminderTarget.Item?) {
            held += target
        }
        override fun onTaskAnswered(answer: AnsweredTask) {
            answered += answer
        }
        override fun onPlanAsked(declined: Boolean) {
            planAsked += declined
        }
    }

    private class FakeSummary : MorningSummaryRepository {
        val time = MutableStateFlow<Int?>(null)
        var failures = 0
        override val isSupported = true
        override val timeMinutes: Flow<Int?> = time
        override val chosenTimeMinutes: Flow<Int> = time.map { it ?: MorningSummaryRepository.DEFAULT_TIME_MINUTES }
        override suspend fun setTimeMinutes(minutes: Int?) {
            if (failures-- > 0) throw RuntimeException("DataStore write error")
            time.value = minutes
        }
        override suspend fun changedAtMillis() = 0L
    }

    private class FakeWidget : OnboardingWidget {
        var wanted = true
        var pins = true
        override suspend fun isWanted() = wanted
        override suspend fun pin() = pins
    }

    private class FakeGate : WidgetOfferGate {
        var isFree = true
        var claims = 0
        override suspend fun isShown() = !isFree
        override suspend fun markShown() {
            isFree = false
        }
        override suspend fun tryClaim(): Boolean = isFree.also { if (it) claims++ }.also { isFree = false }
    }

    private companion object {
        /** A Friday afternoon. */
        val NOW = Instant.parse("2026-12-25T14:20:00Z")
        val EVENING = Instant.parse("2026-12-25T19:00:00Z").toEpochMilliseconds()
    }
}

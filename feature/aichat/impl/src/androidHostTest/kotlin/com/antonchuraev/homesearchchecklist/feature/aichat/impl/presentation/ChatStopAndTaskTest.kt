package com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation

import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.AgentToolCall
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.AgentTranscriptEntry
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatIntent
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatMessage
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatScreenSnapshot
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChoiceAction
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.DispatchOutcome
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.IntentClassification
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.RoutingLayer
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ToolCall
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.UndoHandle
import com.antonchuraev.homesearchchecklist.feature.aichat.api.parser.ChatLocale
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.AgentStepResult
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.AiChatRepository
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.ChecklistContext
import com.antonchuraev.homesearchchecklist.feature.aichat.api.dispatcher.ToolCallDispatcher
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.SmartDateParserImpl
import java.util.Locale
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Stopping an answer and adding a task without the AI. Under Robolectric because the Inbox name is a
 * resource, and `getString` does not resolve in a plain unit host.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ChatStopAndTaskTest {

    private val main = StandardTestDispatcher()
    private val defaultLocale: Locale = Locale.getDefault()

    @Before fun setUp() {
        Locale.setDefault(Locale.ENGLISH)
        Dispatchers.setMain(main)
    }

    @After fun tearDown() {
        Dispatchers.resetMain()
        Locale.setDefault(defaultLocale)
    }

    // ── Stop ─────────────────────────────────────────────────────────────────

    @Test
    fun stop_beforeTheAnswer_keepsTheQuestion_dropsTheAnswer_takesTheBalance() = runTest(main) {
        val gate = CompletableDeferred<Unit>()
        val rig = rig(steps = listOf(AgentStepResult.Final("Late answer", creditsRemaining = 41)), stepGate = gate)
        rig.send("What is left?")
        assertTrue(rig.state.isProcessing)

        rig.vm.sendIntent(ChatScreenIntent.OnStopAnswer)
        advanceUntilIdle()
        assertFalse(rig.state.isProcessing)

        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf("What is left?"), rig.state.messages.map { it.content })
        assertEquals(41, rig.state.creditBalance)
        assertFalse(rig.state.isProcessing)
    }

    @Test
    fun stop_thenANewQuestion_theOldAnswerDoesNotEndTheNewTurn() = runTest(main) {
        val gates = listOf(CompletableDeferred<Unit>(), CompletableDeferred())
        val rig = rig(
            steps = listOf(AgentStepResult.Final("Old", creditsRemaining = 41), AgentStepResult.Final("New", creditsRemaining = 38)),
            stepGate = null,
            stepGates = gates,
        )
        rig.send("First")
        rig.vm.sendIntent(ChatScreenIntent.OnStopAnswer)
        advanceUntilIdle()
        rig.send("Second")
        gates[0].complete(Unit)
        advanceUntilIdle()
        assertTrue("the second question is still being answered", rig.state.isProcessing)
        gates[1].complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf("First", "Second", "New"), rig.state.messages.map { it.content })
    }

    @Test
    fun stop_duringTheFirstOfTwoChanges_keepsItWithUndo_andDoesNotRunTheSecond() = runTest(main) {
        val gate = CompletableDeferred<Unit>()
        val rig = rig(
            steps = listOf(AgentStepResult.ToolCalls(listOf(addCall("1", "milk"), addCall("2", "eggs")), creditsRemaining = 41)),
            dispatchGate = gate,
        )
        rig.send("Add milk and eggs to Groceries")
        rig.vm.sendIntent(ChatScreenIntent.OnChoiceSelected("execute_all"))
        advanceUntilIdle()
        assertEquals(1, rig.dispatched.size)

        rig.vm.sendIntent(ChatScreenIntent.OnStopAnswer)
        advanceUntilIdle()
        gate.complete(Unit)
        rig.settle()
        assertEquals("the second add must not run", 1, rig.dispatched.size)
        assertEquals("no round after a stop", 1, rig.repo.steps)
        assertNotNull("what was added can be undone", rig.undoOffer())
        assertFalse(rig.state.isProcessing)
    }

    // ── A task without the AI ────────────────────────────────────────────────

    @Test
    fun draftWithADate_becomesATaskAndAReminderOfThatRow_withoutAsking() = runTest(main) {
        val rig = rig()
        rig.type("Dentist tomorrow at 10:00")
        val shown = rig.state.visibleTaskSuggestion!!
        assertEquals("Dentist", shown.text)
        assertNotNull(shown.date)

        rig.vm.sendIntent(ChatScreenIntent.OnAddDraftAsTask)
        advanceUntilIdle()
        val add = rig.dispatched[0] as ToolCall.AddItem
        assertEquals("Dentist" to INBOX_ID, add.itemText to add.checklistId)
        val reminder = rig.dispatched[1] as ToolCall.SetItemReminder
        assertEquals("row-1", reminder.fillItemId)
        assertEquals(10, Instant.fromEpochMilliseconds(reminder.at).toLocalDateTime(TimeZone.currentSystemDefault()).hour)
        assertEquals("", rig.state.inputText)
        assertEquals("no request to the AI", 0, rig.repo.classified + rig.repo.steps)
        assertNotNull(rig.undoOffer())
    }

    @Test
    fun clearedDate_staysOff_andTheWordsStayInTheTask() = runTest(main) {
        val rig = rig()
        rig.type("Dentist tomorrow")
        rig.vm.sendIntent(ChatScreenIntent.OnDismissDraftDate)
        rig.type("Dentist tomorrow, bring X-ray")
        assertNull(rig.state.visibleTaskSuggestion!!.date)
        rig.vm.sendIntent(ChatScreenIntent.OnAddDraftAsTask)
        advanceUntilIdle()
        assertEquals("Dentist tomorrow, bring X-ray", (rig.dispatched.single() as ToolCall.AddItem).itemText)
    }

    @Test
    fun clearedDate_isForgottenWithTheDraftThatWasSent() = runTest(main) {
        val rig = rig()
        rig.type("Buy milk tomorrow")
        rig.vm.sendIntent(ChatScreenIntent.OnDismissDraftDate)
        rig.vm.sendIntent(ChatScreenIntent.OnSendClick)
        rig.settle()
        assertEquals("", rig.state.inputText)

        rig.type("Call mom tomorrow at 9:00")
        assertNotNull("the next draft has its own date", rig.state.visibleTaskSuggestion!!.date)
        rig.vm.sendIntent(ChatScreenIntent.OnAddDraftAsTask)
        rig.settle()
        assertEquals(1, rig.dispatched.filterIsInstance<ToolCall.SetItemReminder>().size)
    }

    @Test
    fun clearedDate_isForgottenWhenAChipReplacesTheDraft() = runTest(main) {
        val rig = rig()
        rig.type("Buy milk tomorrow")
        rig.vm.sendIntent(ChatScreenIntent.OnDismissDraftDate)
        rig.vm.sendIntent(ChatScreenIntent.OnPrefillInput("Call mom "))
        rig.type("Call mom tomorrow")
        assertNotNull(rig.state.visibleTaskSuggestion!!.date)
    }

    @Test
    fun twoTapsOnAdd_makeOneTask() = runTest(main) {
        val gate = CompletableDeferred<Unit>()
        val rig = rig(dispatchGate = gate)
        rig.type("Buy milk")
        rig.vm.sendIntent(ChatScreenIntent.OnAddDraftAsTask)
        rig.vm.sendIntent(ChatScreenIntent.OnAddDraftAsTask)
        advanceUntilIdle()
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, rig.dispatched.size)
    }

    @Test
    fun failedAdd_keepsTheDraft() = runTest(main) {
        val rig = rig(addOutcome = DispatchOutcome.NotFound("chat_dispatch_operation_failed", listOf("x")))
        rig.type("Buy milk")
        rig.vm.sendIntent(ChatScreenIntent.OnAddDraftAsTask)
        advanceUntilIdle()
        assertEquals("Buy milk", rig.state.inputText)
        assertNotNull(rig.state.visibleTaskSuggestion)
    }

    @Test
    fun offlineQuestion_savedAsATask_losesItsRetry() = runTest(main) {
        val rig = rig(steps = listOf(AgentStepResult.NetworkError))
        rig.send("Plan my evening")
        val failed = rig.state.messages.last()
        assertEquals("Plan my evening", failed.retryText)
        assertTrue(rig.effects.any { it is ChatScreenSideEffect.ShowAssistantMessage && it.messageKey == "chat_error_offline" })

        rig.vm.sendIntent(ChatScreenIntent.OnSaveAsTask(failed.id))
        advanceUntilIdle()
        assertEquals("Plan my evening", (rig.dispatched.single() as ToolCall.AddItem).itemText)
        assertNull(rig.state.messages.first { it.id == failed.id }.retryText)
    }

    // ── Pure rules ───────────────────────────────────────────────────────────

    @Test
    fun datePhrase_takesTheTimeBesideTheDay() {
        val capture = ChatTaskCapture(ensureInbox = { INBOX_ID }, dateParser = SmartDateParserImpl(HarnessNoOpLogger))
        fun split(input: String) = capture.dateIn(input)!!.phrase to chatTaskSuggestion(input, capture.dateIn(input)).text
        assertEquals("tomorrow at 10:00" to "Dentist", split("Dentist tomorrow at 10:00"))
        assertEquals("tomorrow at 10 am" to "Dentist", split("Dentist tomorrow at 10 am"))
        assertEquals("завтра в 10 утра" to "Стоматолог", split("Стоматолог завтра в 10 утра"))
        assertEquals("завтра в 7 вечера" to "Ужин завтра в 7 вечера у Лены", split("Ужин завтра в 7 вечера у Лены"))
        assertEquals("evening" to "Plan my evening", split("Plan my evening"))
        assertEquals("tomorrow" to "Buy tomorrow milk and eggs", split("Buy tomorrow milk and eggs"))
        assertEquals("tomorrow at 10:00" to "Dentist, bring X-ray", split("Dentist tomorrow at 10:00, bring X-ray"))
    }

    /** The same rule as in the other fields: no stray preposition, no lost word. The date is on the card either way. */
    @Test
    fun theDateLeavesNoTrace_orStaysWhole() {
        val capture = wednesdayMorning
        fun card(input: String) = chatTaskSuggestion(input, capture.dateIn(input)).also { assertNotNull(input, it.date) }
        assertEquals("Позвонить маме", card("Позвонить маме завтра в 10:00").text)
        val umbrella = card("Зонт в 17:36")
        assertEquals("Зонт", umbrella.text)
        assertEquals(wednesdayAt(17, 36), umbrella.date!!.at)
        assertEquals("only a date: the words are the task", "tomorrow", card("tomorrow").text)
    }

    @Test
    fun aDateBeforeAnotherWord_staysInTheTask() {
        val capture = wednesdayMorning
        val input = "Buy tickets for Friday concert"
        val shown = chatTaskSuggestion(input, capture.dateIn(input))
        assertEquals(input, shown.text)
        assertNotNull("the date is still offered", shown.date)
    }

    /** The date found before the pause is kept while the person types on: the title must follow the text, not the date. */
    @Test
    fun typedOnBeforeThePause_theTitleFollowsTheText() {
        val date = wednesdayMorning.dateIn("Dentist tomorrow")
        assertEquals("Dentist, bring X-ray", chatTaskSuggestion("Dentist tomorrow, bring X-ray", date).text)
        assertEquals("Dentist tomorrow visit", chatTaskSuggestion("Dentist tomorrow visit", date).text)
    }

    @Test
    fun taskLike_isShortOneLineAndNotAQuestion() {
        assertTrue(isTaskLike("Buy milk"))
        assertTrue(isTaskLike("a".repeat(80)))
        assertFalse(isTaskLike("a".repeat(81)))
        assertFalse(isTaskLike("What is left?"))
        assertFalse(isTaskLike("牛乳は？"))
        assertFalse(isTaskLike("milk\neggs"))
        assertFalse(isTaskLike("  "))
    }

    @Test
    fun aDateOfAnotherText_isDropped() {
        val date = wednesdayMorning.dateIn("Call tomorrow Lena")
        assertNotNull(date)
        val shown = chatTaskSuggestion("Call Lena", date)
        assertNull(shown.date)
        assertEquals("Call Lena", shown.text)
    }

    @Test
    fun startCard_firstMatchWins() {
        fun main(left: Int, undated: Int, triage: Boolean) = chatStartMainAsk(ChatStartSummary(left, undated), triage)
        assertEquals(ChatStartAsk.List, chatStartMainAsk(null, canTriage = true))
        assertEquals(ChatStartAsk.Plan, main(1, 3, triage = true))
        assertEquals(ChatStartAsk.Triage, main(0, 3, triage = true))
        assertEquals(ChatStartAsk.Wait, main(0, 3, triage = false))
        assertEquals(ChatStartAsk.List, main(0, 0, triage = true))
    }

    private fun wednesdayAt(hour: Int, minute: Int): Long =
        LocalDateTime(2026, 12, 23, hour, minute).toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()

    private val wednesdayMorning = ChatTaskCapture(
        ensureInbox = { INBOX_ID },
        dateParser = SmartDateParserImpl(HarnessNoOpLogger),
        now = { wednesdayAt(8, 0) },
    )

    // ── Rig ──────────────────────────────────────────────────────────────────

    private class Rig(
        val vm: ChatViewModel,
        val repo: GatedRepository,
        val dispatched: List<ToolCall>,
        val effects: List<ChatScreenSideEffect>,
        private val scope: TestScope,
    ) {
        val state: ChatScreenState get() = vm.screenState.value

        fun type(text: String) {
            vm.sendIntent(ChatScreenIntent.OnInputChange(text))
            scope.advanceUntilIdle()
        }

        fun send(text: String) {
            type(text)
            vm.sendIntent(ChatScreenIntent.OnSendClick)
            settle()
        }

        /** advanceUntilIdle skips the host's collector (backgroundScope); runCurrent does not. */
        fun settle() {
            scope.advanceUntilIdle()
            scope.runCurrent()
            scope.advanceUntilIdle()
        }

        fun undoOffer() = state.pendingChoice?.choice?.options?.firstOrNull { it.action is ChoiceAction.Undo }
    }

    private fun TestScope.rig(
        steps: List<AgentStepResult> = listOf(AgentStepResult.ServiceError),
        stepGate: CompletableDeferred<Unit>? = null,
        stepGates: List<CompletableDeferred<Unit>> = listOfNotNull(stepGate),
        dispatchGate: CompletableDeferred<Unit>? = null,
        addOutcome: DispatchOutcome = DispatchOutcome.Success("chat_dispatch_added_to", listOf("x", "Inbox"), undo = handle),
    ): Rig {
        val repo = GatedRepository(steps, stepGates)
        val dispatched = mutableListOf<ToolCall>()
        val dispatcher = object : ToolCallDispatcher {
            override suspend fun dispatch(toolCall: ToolCall): DispatchOutcome {
                dispatched += toolCall
                dispatchGate?.await()
                return if (toolCall is ToolCall.AddItem) addOutcome else DispatchOutcome.Success("chat_dispatch_reminder_set", listOf("x", "y"))
            }

            override suspend fun undo(handle: UndoHandle): DispatchOutcome = addOutcome
            override suspend fun moveAddedItem(handle: UndoHandle.AddedItem, targetChecklistName: String): DispatchOutcome = addOutcome
        }
        val vm = ChatViewModel(
            aiChatRepository = repo,
            toolCallDispatcher = dispatcher,
            previewRenderer = StubPreviewRenderer,
            dateFormatter = TokenDateFormatter(),
            localeProvider = FixedLocaleProvider(ChatLocale.En),
            chatHistoryRepository = FakeChatHistory(),
            agentTranscriptRepository = FakeAgentTranscript(),
            checklistRepository = HarnessChecklistRepository(listOf("Groceries")),
            userDataRepository = HarnessUserDataRepository("u1"),
            aiChatPreferencesRepository = FakeAiChatPreferences(initial = false),
            analytics = HarnessAnalytics(),
            aiModelExperimentTracker = HarnessNoOpModelExperimentTracker,
            logger = HarnessNoOpLogger,
            platformName = "android",
            taskCapture = ChatTaskCapture(ensureInbox = { INBOX_ID }, dateParser = SmartDateParserImpl(HarnessNoOpLogger)),
        )
        val effects = mutableListOf<ChatScreenSideEffect>()
        // The host's half of the contract: a reply is stored only when the host sends its text back.
        backgroundScope.launch {
            vm.sideEffect.collect { effect ->
                effects += effect
                if (effect is ChatScreenSideEffect.ShowAssistantMessage) {
                    vm.sendIntent(ChatScreenIntent.AppendAssistantMessage(effect.messageKey, retryText = effect.retryText))
                }
            }
        }
        advanceUntilIdle()
        return Rig(vm, repo, dispatched, effects, this)
    }

    /** Every message is a free question; agent round N waits for gate N (if there is one). */
    private class GatedRepository(
        private val results: List<AgentStepResult>,
        private val gates: List<CompletableDeferred<Unit>>,
        delegate: ScriptedAiChatRepository = ScriptedAiChatRepository(FreeForm),
    ) : AiChatRepository by delegate {
        var steps = 0
        var classified = 0

        override suspend fun classify(
            input: String,
            locale: ChatLocale,
            skipLayer1: Boolean,
            listNames: List<String>?,
        ): IntentClassification {
            classified++
            return FreeForm
        }

        override suspend fun agentStep(
            transcript: List<AgentTranscriptEntry>,
            locale: ChatLocale,
            checklistsSummary: List<ChecklistContext>,
            contextChecklistName: String?,
            screenSnapshot: ChatScreenSnapshot?,
            requestId: String?,
            responseLanguage: String?,
        ): AgentStepResult {
            val index = steps++
            gates.getOrNull(index)?.await()
            return results.getOrElse(index) { results.last() }
        }
    }

    private fun addCall(id: String, item: String) = AgentToolCall(
        id = id,
        name = "add_item",
        args = buildJsonObject {
            put("item_text", JsonPrimitive(item))
            put("checklist_hint", JsonPrimitive("Groceries"))
        },
    )

    private companion object {
        const val INBOX_ID = 77L
        val FreeForm = IntentClassification(ChatIntent.FreeForm, 1f, RoutingLayer.FullChat)
        val handle = UndoHandle.AddedItem(INBOX_ID, "Inbox", fillId = 5L, fillItemId = "row-1", templateItemId = "t-1", itemText = "x")
    }
}

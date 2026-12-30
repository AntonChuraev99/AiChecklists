package com.antonchuraev.homesearchchecklist.feature.aichat.impl.presentation

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.AgentToolCall
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.AgentTranscriptEntry
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatIntent
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatMessage
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatRole
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChatScreenSnapshot
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ChoiceKind
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.DispatchOutcome
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.IntentClassification
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.RoutingLayer
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.RowKind
import com.antonchuraev.homesearchchecklist.feature.aichat.api.domain.model.ToolCall
import com.antonchuraev.homesearchchecklist.feature.aichat.api.parser.ChatLocale
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.AgentStepResult
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.AiChatRepository
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.ChecklistContext
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.RemoteClassificationResult
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.RemoteCompletionResult
import com.antonchuraev.homesearchchecklist.feature.aichat.api.repository.TranscriptionOutcome
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.preview.PreviewValue
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.repository.AiChatRepositoryImpl
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.session.ChatCopy
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.session.ChatCopyKey
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.session.ChatSessionController
import com.antonchuraev.homesearchchecklist.feature.aichat.impl.session.ChatSessionEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// ════════════════════════════════════════════════════════════════════════════
// ChatSessionController — the Compose-free chat thread (web React migration step 3.2d).
//
// These drive the controller DIRECTLY, with no ViewModel: the contract the React web app will use
// through the Kotlin/JS facade. The controller runs in the owner's scope; here that is the test's
// backgroundScope, so nothing leaks past the test. Driven by runCurrent(), NOT advanceUntilIdle():
// the latter stops as soon as no FOREGROUND task is left, so backgroundScope work would never run. The behaviour itself is the one ChatViewModelTest pins through the ViewModel —
// these prove it survives without the ViewModel around it.
// ════════════════════════════════════════════════════════════════════════════

private const val FINAL_ANSWER = "Your trip list is ready."

/** Resource-free copy: echoes the key, so a test can tell which copy a block asked for. */
private object EchoCopy : ChatCopy {
    override suspend fun text(key: ChatCopyKey, vararg args: Any): String =
        if (args.isEmpty()) key.name else "${key.name}(${args.joinToString()})"

    override suspend fun itemsCount(count: Int): String = "items($count)"
}

/** Scripted repository: one classification for every message, agent steps consumed in order. */
private class ScriptedSessionRepository(
    private val classification: IntentClassification = IntentClassification(
        intent = ChatIntent.FreeForm,
        confidence = 1f,
        layer = RoutingLayer.Classifier,
    ),
    private val agentSteps: List<AgentStepResult> = emptyList(),
) : AiChatRepository {
    var classifyCount = 0
    var agentStepCount = 0
    val transcripts = mutableListOf<List<AgentTranscriptEntry>>()

    override suspend fun classify(
        input: String,
        locale: ChatLocale,
        skipLayer1: Boolean,
        listNames: List<String>?,
    ): IntentClassification {
        classifyCount++
        return classification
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
        transcripts.add(transcript)
        return agentSteps.getOrElse(agentStepCount++) { AgentStepResult.ServiceError }
    }

    override suspend fun completeFreeForm(
        messages: List<ChatMessage>,
        locale: ChatLocale,
        checklistsSummary: List<ChecklistContext>,
    ): RemoteCompletionResult = RemoteCompletionResult.ServiceError

    override suspend fun transcribeAudio(audioPath: String, mimeType: String, locale: ChatLocale): TranscriptionOutcome =
        TranscriptionOutcome.ServiceError
}

private class RecordingAnalytics : AnalyticsTracker {
    val events = mutableListOf<Pair<String, Map<String, Any>>>()
    override fun setUserId(userId: String) = Unit
    override fun setUserProperties(properties: Map<String, Any>) = Unit
    override fun screenView(name: String) = Unit
    override fun event(name: String, params: Map<String, Any>) {
        events.add(name to params)
    }
}

private class SessionRig(
    val controller: ChatSessionController,
    val dispatcher: RecordingToolCallDispatcher,
    val events: MutableList<ChatSessionEvent>,
    val analytics: RecordingAnalytics,
) {
    val state get() = controller.state.value
    val assistantReplies get() = state.messages.filter { it.role == ChatRole.Assistant }.map { it.content }
}

private fun TestScope.sessionRig(
    repository: AiChatRepository,
    lists: List<String> = listOf("Trip"),
    userRepo: HarnessUserDataRepository = HarnessUserDataRepository("u1"),
    scope: CoroutineScope = backgroundScope,
    unknownList: Boolean = false,
): SessionRig {
    val dispatcher = RecordingToolCallDispatcher(
        DispatchOutcome.Success("chat_dispatch_added", listOf("item")),
        unknownList = unknownList,
    )
    val analytics = RecordingAnalytics()
    val controller = ChatSessionController(
        scope = scope,
        aiChatRepository = repository,
        toolCallDispatcher = dispatcher,
        previewRenderer = StubPreviewRenderer,
        dateFormatter = TokenDateFormatter(),
        copy = EchoCopy,
        localeProvider = FixedLocaleProvider(ChatLocale.En),
        chatHistoryRepository = FakeChatHistory(),
        agentTranscriptRepository = FakeAgentTranscript(),
        checklistRepository = HarnessChecklistRepository(lists),
        userDataRepository = userRepo,
        aiChatPreferencesRepository = FakeAiChatPreferences(initial = false),
        analytics = analytics,
        aiModelExperimentTracker = HarnessNoOpModelExperimentTracker,
        logger = HarnessNoOpLogger,
        platformName = "android",
    )
    val events = mutableListOf<ChatSessionEvent>()
    backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { controller.events.collect { events.add(it) } }
    testScheduler.runCurrent()
    return SessionRig(controller, dispatcher, events, analytics)
}

/** The real repository over fake endpoints: what one phrase costs is decided between them. */
private class PricedTurn(classified: RemoteClassificationResult) {
    val classifier = FakeClassifierApi(classified)
    val agent = FakeAgentApi(AgentStepResult.Final(content = FINAL_ANSWER, creditsRemaining = 0))
    val repository = AiChatRepositoryImpl(
        classifierApi = classifier,
        completionApi = FakeCompletionApi(),
        transcribeApi = FakeTranscribeApi(),
        chatAgentApi = agent,
        userDataRepository = HarnessUserDataRepository("u1"),
        aiChatPreferencesRepository = FakeAiChatPreferences(initial = false),
        logger = HarnessNoOpLogger,
    )
}

private fun classified(intent: ChatIntent, toolCall: ToolCall?, charged: Int) =
    RemoteClassificationResult.Success(intent, toolCall, confidence = 1f, creditsRemaining = 0, creditsCharged = charged)

private fun createChecklistCall(id: String = "call-plan", name: String = "Trip") =
    AgentToolCall(id = id, name = "create_checklist", args = buildJsonObject { put("name", name) })

private fun addItemCall(id: String, checklist: String, item: String) = AgentToolCall(
    id = id,
    name = "add_item",
    args = buildJsonObject {
        // The agent wire keys (AgentToolCallMapper) — a wrong key maps to null and loses the preview.
        put("checklist_hint", checklist)
        put("item_text", item)
    },
)

private fun planThenAnswer(vararg calls: AgentToolCall) = ScriptedSessionRepository(
    agentSteps = listOf(
        AgentStepResult.ToolCalls(calls = calls.toList(), creditsRemaining = 97),
        AgentStepResult.Final(content = FINAL_ANSWER, creditsRemaining = 94),
    ),
)

@OptIn(ExperimentalCoroutinesApi::class)
class ChatSessionControllerTest {

    // ── turn → answer ──────────────────────────────────────────────────────────

    @Test
    fun send_freeFormTurn_landsUserMessageAndTheAgentAnswer() = runTest {
        val repo = ScriptedSessionRepository(agentSteps = listOf(AgentStepResult.Final(content = FINAL_ANSWER, creditsRemaining = 97)))
        val rig = sessionRig(repo)

        val result = rig.controller.send("  plan my trip  ")
        assertEquals(ChatSessionController.SendResult.Sent, result)
        assertTrue(rig.state.isProcessing, "the spinner is on synchronously, before any network round")
        testScheduler.runCurrent()

        assertEquals(1, repo.classifyCount, "every message starts at Layer 2 (Layer 1 is disconnected)")
        assertEquals(1, repo.agentStepCount)
        assertEquals("plan my trip", rig.state.messages.first { it.role == ChatRole.User }.content, "text is trimmed")
        assertEquals(listOf(FINAL_ANSWER), rig.assistantReplies)
        assertFalse(rig.state.isProcessing)
        assertNull(rig.state.pendingChoice)
    }

    @Test
    fun send_blankText_isRefusedWithAVisibleHint_notSilently() = runTest {
        val repo = ScriptedSessionRepository()
        val rig = sessionRig(repo)

        assertEquals(ChatSessionController.SendResult.Blank, rig.controller.send("   "))
        testScheduler.runCurrent()

        assertEquals(0, repo.classifyCount)
        assertEquals(listOf<ChatSessionEvent>(ChatSessionEvent.ShowSnackbar("chat_unknown_intent_hint")), rig.events)
    }

    // ── plan approve / decline ─────────────────────────────────────────────────

    @Test
    fun agentPlan_approve_dispatchesTheCallAndTheTurnContinuesToTheAnswer() = runTest {
        val repo = planThenAnswer(createChecklistCall())
        val rig = sessionRig(repo)

        rig.controller.send("plan my trip", forceAgent = true)
        testScheduler.runCurrent()
        val plan = assertNotNull(rig.state.pendingChoice, "a write the agent proposes waits for consent")
        assertTrue(rig.dispatcher.dispatched.isEmpty(), "nothing runs before the user approves")
        assertTrue(plan.choice.options.any { it.id == "execute_all" })

        rig.controller.selectChoice("execute_all")
        testScheduler.runCurrent()

        assertEquals(1, rig.dispatcher.dispatched.size)
        assertIs<ToolCall.CreateChecklist>(rig.dispatcher.dispatched.single())
        assertEquals(2, repo.agentStepCount, "the approved round's results go back to the model")
        assertEquals(listOf(FINAL_ANSWER), rig.assistantReplies)
        assertNull(rig.state.pendingChoice)
        assertFalse(rig.state.isProcessing)
    }

    @Test
    fun agentPlan_decline_runsNothingAndEndsTheTurn() = runTest {
        val repo = planThenAnswer(createChecklistCall())
        val rig = sessionRig(repo)

        rig.controller.send("plan my trip", forceAgent = true)
        testScheduler.runCurrent()
        assertNotNull(rig.state.pendingChoice)

        rig.controller.dismissChoice()
        testScheduler.runCurrent()

        assertTrue(rig.dispatcher.dispatched.isEmpty(), "a declined plan must not run")
        assertEquals(1, repo.agentStepCount, "a decline ends the turn on the client")
        assertNull(rig.state.pendingChoice)
        assertFalse(rig.state.isProcessing)
    }

    /** The user said no: there is nothing to ask the server about, so its failure cannot reach the chat. */
    @Test
    fun agentPlan_decline_endsTheTurnHere_withoutARequestOrAnError() = runTest {
        val repo = ScriptedSessionRepository(
            agentSteps = listOf(
                AgentStepResult.ToolCalls(calls = listOf(createChecklistCall()), creditsRemaining = 97),
                AgentStepResult.ServiceError,
            ),
        )
        val rig = sessionRig(repo)

        rig.controller.send("plan my trip", forceAgent = true)
        testScheduler.runCurrent()
        rig.controller.dismissChoice()
        testScheduler.runCurrent()

        assertEquals(
            listOf<ChatSessionEvent>(
                ChatSessionEvent.ShowAssistantMessage("chat_choice_dismissed_message", routedLayer = RoutingLayer.FullChat),
            ),
            rig.events,
            "the cancel is confirmed, and nothing else is said",
        )
        assertEquals(1, repo.agentStepCount, "no request after the cancel")
        assertTrue(rig.dispatcher.dispatched.isEmpty())
        assertNull(rig.state.pendingChoice)
        assertFalse(rig.state.isProcessing)
    }

    /** The round is billed before the answer to the plan: the stored wallet, which every other screen reads, must know. */
    @Test
    fun agentPlan_theBilledBalanceIsStoredWithThePlan_andOutlivesTheDecline() = runTest {
        val userRepo = HarnessUserDataRepository("u1")
        val rig = sessionRig(planThenAnswer(createChecklistCall()), userRepo = userRepo)

        rig.controller.send("plan my trip", forceAgent = true)
        testScheduler.runCurrent()
        assertNotNull(rig.state.pendingChoice)
        rig.controller.dismissChoice()
        testScheduler.runCurrent()

        assertEquals(97, userRepo.getUserData().aiCredits)
        assertEquals(97, rig.state.creditBalance)
    }

    /** The next message goes out with the refusal in its history: every call has its result right after it. */
    @Test
    fun agentPlan_decline_theNextMessageCarriesTheAnsweredCall() = runTest {
        val repo = ScriptedSessionRepository(
            agentSteps = listOf(
                AgentStepResult.ToolCalls(
                    calls = listOf(createChecklistCall("c1", "Trip"), createChecklistCall("c2", "Hike")),
                    creditsRemaining = 97,
                ),
                AgentStepResult.Final(content = FINAL_ANSWER, creditsRemaining = 94),
            ),
        )
        val rig = sessionRig(repo)
        rig.controller.send("plan my trip", forceAgent = true)
        testScheduler.runCurrent()
        rig.controller.dismissChoice()
        testScheduler.runCurrent()

        rig.controller.send("what should I pack", forceAgent = true)
        testScheduler.runCurrent()

        assertEquals(2, repo.agentStepCount, "one request per message")
        assertEquals(listOf(FINAL_ANSWER), rig.assistantReplies)
        val sent = repo.transcripts.last()
        val call = sent.indexOfFirst { it is AgentTranscriptEntry.ModelToolCalls }
        assertEquals(listOf("c1", "c2"), assertIs<AgentTranscriptEntry.ModelToolCalls>(sent[call]).calls.map { it.id })
        val results = assertIs<AgentTranscriptEntry.ToolResults>(sent[call + 1]).results
        assertEquals(listOf("c1", "c2"), results.map { it.id })
        assertTrue(results.all { "declined" in it.result.toString() }, "$results")
        assertEquals(AgentTranscriptEntry.UserText("what should I pack"), sent.last())
    }

    @Test
    fun agentPlan_severalCalls_isABatchWhoseItemsCarryTheTypedPreview() = runTest {
        val repo = planThenAnswer(
            addItemCall("c1", checklist = "Trip", item = "tent"),
            addItemCall("c2", checklist = "Trip", item = "map"),
        )
        val rig = sessionRig(repo)

        rig.controller.send("pack for the trip", forceAgent = true)
        testScheduler.runCurrent()

        val plan = assertNotNull(rig.state.pendingChoice)
        assertEquals(ChoiceKind.Batch, plan.choice.kind)
        val items = assertNotNull(plan.batchItems)
        assertEquals(
            listOf("tent", "map"),
            items.map { item ->
                val row = assertNotNull(item.preview).rows.first { it.kind == RowKind.Item }
                (row.value as PreviewValue.Text).text
            },
            "each plan line carries its typed WHAT for the web (and the rendered text for Android)",
        )
        assertTrue(items.all { it.preview?.kind == ChoiceKind.AddItems })
    }

    // ── which-list picker: typed rows on the choice ─────────────────────────────

    @Test
    fun ambiguousAdd_isAPickListWhoseObjectRowNamesTheItem() = runTest {
        val repo = ScriptedSessionRepository(
            classification = IntentClassification(
                intent = ChatIntent.CreateItem,
                confidence = 1f,
                layer = RoutingLayer.Classifier,
                preBuiltToolCall = ToolCall.AddItem(checklistHint = null, itemText = "milk"),
            ),
        )
        val rig = sessionRig(repo, lists = listOf("Shopping", "Work"))

        rig.controller.send("add milk")
        testScheduler.runCurrent()

        val choice = assertNotNull(rig.state.pendingChoice).choice
        assertEquals(ChoiceKind.PickList, choice.kind)
        assertEquals("milk", choice.objectRows.first { it.kind == RowKind.Item }.value)
        assertTrue(rig.dispatcher.dispatched.isEmpty(), "no list is guessed")
    }

    // ── 402 → out-of-credits ────────────────────────────────────────────────────

    @Test
    fun layer2Refusal402_showsTheBannerNotABubble_andBillsNothing() = runTest {
        val userRepo = HarnessUserDataRepository("u1")
        val agentApi = FakeAgentApi()
        val repo = AiChatRepositoryImpl(
            classifierApi = FakeClassifierApi(RemoteClassificationResult.InsufficientCredits),
            completionApi = FakeCompletionApi(),
            transcribeApi = FakeTranscribeApi(),
            chatAgentApi = agentApi,
            userDataRepository = userRepo,
            aiChatPreferencesRepository = FakeAiChatPreferences(initial = false),
            logger = HarnessNoOpLogger,
        )
        val rig = sessionRig(repo, userRepo = userRepo)
        assertNull(rig.state.outOfCredits, "a funded user sees no banner before the refusal")

        rig.controller.send("what should I pack")
        testScheduler.runCurrent()

        assertTrue(ChatSessionEvent.OutOfCreditsRefused in rig.events)
        assertNotNull(rig.state.outOfCredits, "the refusal latch raises the banner")
        assertEquals(0, agentApi.callCount, "a 402 at Layer 2 must not escalate to the 3-credit Layer 3")
        assertTrue(rig.assistantReplies.isEmpty(), "the answer to a refusal is the banner, not a bubble")
        assertEquals(1, rig.state.messages.count { it.role == ChatRole.User }, "the user's message stays")
        assertFalse(rig.state.isProcessing)
        val response = rig.analytics.events.last { it.first == AnalyticsEvents.Chat.RESPONSE_RECEIVED }.second
        assertEquals("insufficient_credits", response[AnalyticsParams.OUTCOME])
        assertEquals(0, response[AnalyticsParams.CREDITS_USED])
    }

    // ── cancel mid-turn ─────────────────────────────────────────────────────────

    @Test
    fun cancel_whilePlanAwaitsConsent_endsTheTurnWithoutARoundOrReply() = runTest {
        val repo = planThenAnswer(createChecklistCall())
        val rig = sessionRig(repo)

        rig.controller.send("plan my trip", forceAgent = true)
        testScheduler.runCurrent()
        assertNotNull(rig.state.pendingChoice)

        assertTrue(rig.controller.cancel())
        testScheduler.runCurrent()

        assertNull(rig.state.pendingChoice)
        assertFalse(rig.state.isProcessing)
        assertEquals(1, repo.agentStepCount, "an abandoned plan is not answered with a declined round")
        assertTrue(rig.dispatcher.dispatched.isEmpty())
        assertTrue(rig.assistantReplies.isEmpty())
        assertTrue(rig.events.none { it is ChatSessionEvent.ShowAssistantMessage })
    }

    @Test
    fun cancel_withNothingWaiting_returnsFalseAndChangesNothing() = runTest {
        val rig = sessionRig(ScriptedSessionRepository())
        val before = rig.state

        assertFalse(rig.controller.cancel())
        testScheduler.runCurrent()

        assertEquals(before, rig.state)
    }

    // ── clear during a pending decision ─────────────────────────────────────────

    @Test
    fun clear_whilePlanAwaitsConsent_wipesTheThreadAndNoReplyLandsInIt() = runTest {
        val repo = planThenAnswer(createChecklistCall())
        val rig = sessionRig(repo)
        var cleared = false

        rig.controller.send("plan my trip", forceAgent = true)
        testScheduler.runCurrent()
        assertNotNull(rig.state.pendingChoice)

        rig.controller.clearChat(onCleared = { cleared = true })
        testScheduler.runCurrent()

        assertTrue(cleared)
        assertTrue(rig.state.messages.isEmpty(), "the thread is empty after clear")
        assertNull(rig.state.pendingChoice)
        assertFalse(rig.state.isProcessing)
        assertEquals(1, repo.agentStepCount, "the suspended turn ends without a declined round")
        assertTrue(rig.events.none { it is ChatSessionEvent.ShowAssistantMessage }, "nothing replies into the wiped chat")
    }

    // ── the price of one phrase: 0 to 3 credits ─────────────────────────────────

    @Test
    fun theClassifierIsToldTheLists_andACommandItReturnedCostsOnlyTheAssistant() = runTest {
        val turn = PricedTurn(classified(ChatIntent.FreeForm, toolCall = null, charged = 0))
        val rig = sessionRig(turn.repository, lists = listOf("Продукты", "Work"))

        rig.controller.send("добавь молоко в продуктах")
        testScheduler.runCurrent()

        assertEquals(listOf("Продукты", "Work"), turn.classifier.lastListNames)
        assertEquals(listOf(FINAL_ANSWER), rig.assistantReplies)
        assertEquals(3, rig.state.messages.sumOf { it.costCredits })
    }

    /** The list was deleted while the server was answering: it saw the name and kept its credit. */
    @Test
    fun aPaidCommandForAListThatIsGone_isAnsweredWithoutTheAssistant() = runTest {
        val turn = PricedTurn(classified(ChatIntent.DeleteItem, ToolCall.DeleteItem("Work", "report"), charged = 1))
        val rig = sessionRig(turn.repository, unknownList = true)

        rig.controller.send("delete report from Work")
        testScheduler.runCurrent()

        assertEquals(0, turn.agent.callCount, "1 + 3 would cost more than the app promises")
        val reply = rig.events.filterIsInstance<ChatSessionEvent.ShowAssistantMessage>().single()
        assertEquals("chat_dispatch_no_checklist_match" to listOf("Work"), reply.messageKey to reply.args)
        assertTrue(rig.dispatcher.dispatched.isEmpty())
        assertNull(rig.state.pendingChoice)
        assertFalse(rig.state.isProcessing)
    }

    @Test
    fun aPaidCommandWithoutItsItem_isAnsweredWithoutTheAssistant() = runTest {
        val turn = PricedTurn(classified(ChatIntent.CreateItem, toolCall = null, charged = 1))
        val rig = sessionRig(turn.repository)

        rig.controller.send("add")
        testScheduler.runCurrent()

        assertEquals(0, turn.agent.callCount)
        assertEquals("chat_extract_fail", rig.events.filterIsInstance<ChatSessionEvent.ShowAssistantMessage>().single().messageKey)
        assertFalse(rig.state.isProcessing)
    }

    @Test
    fun aSearchDropsTheSignsAtTheEnd() = runTest {
        for ((phrase, query) in listOf("Найди молоко?" to "молоко", "find milk !" to "milk", "find dr. who" to "dr. who")) {
            val turn = PricedTurn(classified(ChatIntent.FindItems, ToolCall.FindItemsQuery(query), charged = 1))
            val rig = sessionRig(turn.repository)

            rig.controller.send(phrase)
            testScheduler.runCurrent()

            assertEquals(listOf<ToolCall>(ToolCall.FindItemsQuery(query)), rig.dispatcher.dispatched)
        }
    }

    // ── network error ───────────────────────────────────────────────────────────

    @Test
    fun networkError_repliesOfflineWithRetryOfTheSameText() = runTest {
        val repo = ScriptedSessionRepository(agentSteps = listOf(AgentStepResult.NetworkError))
        val rig = sessionRig(repo)

        rig.controller.send("what is on my list", forceAgent = true)
        testScheduler.runCurrent()

        val reply = rig.events.filterIsInstance<ChatSessionEvent.ShowAssistantMessage>().single()
        assertEquals("chat_error_offline", reply.messageKey, "offline is not blamed on the model")
        assertEquals("what is on my list", reply.retryText)
        assertEquals(RoutingLayer.FullChat, reply.routedLayer)
        assertFalse(rig.state.isProcessing)
        val response = rig.analytics.events.last { it.first == AnalyticsEvents.Chat.RESPONSE_RECEIVED }.second
        assertEquals("error", response[AnalyticsParams.OUTCOME])
    }
}

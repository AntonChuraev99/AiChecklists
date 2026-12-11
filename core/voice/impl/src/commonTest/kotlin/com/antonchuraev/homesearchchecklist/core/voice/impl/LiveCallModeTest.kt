package com.antonchuraev.homesearchchecklist.core.voice.impl

import com.antonchuraev.homesearchchecklist.core.voice.api.BargeInMethod
import com.antonchuraev.homesearchchecklist.core.voice.api.CallCommand
import com.antonchuraev.homesearchchecklist.core.voice.api.CallEngineEvent
import com.antonchuraev.homesearchchecklist.core.voice.api.CallEngineKind
import com.antonchuraev.homesearchchecklist.core.voice.api.CallPhase
import com.antonchuraev.homesearchchecklist.core.voice.api.LiveConfig
import com.antonchuraev.homesearchchecklist.core.voice.api.LiveConnectException
import com.antonchuraev.homesearchchecklist.core.voice.api.LiveErrorCode
import com.antonchuraev.homesearchchecklist.core.voice.api.LiveEvent
import com.antonchuraev.homesearchchecklist.core.voice.api.LiveToolDeclaration
import com.antonchuraev.homesearchchecklist.core.voice.api.PauseReason
import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceAgentAction
import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceToolResult
import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceResult
import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceSessionStart
import com.antonchuraev.homesearchchecklist.core.voice.impl.fakes.FakeLiveAudioChannel
import com.antonchuraev.homesearchchecklist.core.voice.impl.fakes.FakeLiveChannelFactory
import com.antonchuraev.homesearchchecklist.core.voice.impl.fakes.FakeVoiceToolExecutor
import com.antonchuraev.homesearchchecklist.core.voice.impl.fakes.VoiceFixtures
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The Gemini Live engine of the call and its fall back to the cascade, on virtual time with a fake channel. */
@OptIn(ExperimentalCoroutinesApi::class)
class LiveCallModeTest {

    private val listening = CallPhase.Listening(hearing = false, afterInterrupt = false)

    private val liveConfig = LiveConfig(
        model = "gemini-live-2.5-flash-native-audio",
        location = "europe-west1",
        voice = null,
        systemInstruction = "You are Gisti.",
        tools = listOf(LiveToolDeclaration("create_checklist", "Creates a checklist", """{"type":"object"}""")),
    )

    private class Bench(
        val scope: TestScope,
        val h: EngineHarness,
        val factory: FakeLiveChannelFactory,
        val tools: FakeVoiceToolExecutor,
    )

    private fun TestScope.bench(offerLive: Boolean = true, factory: FakeLiveChannelFactory = FakeLiveChannelFactory()): Bench {
        val tools = FakeVoiceToolExecutor()
        val h = EngineHarness(this, liveChannels = factory, toolExecutor = tools)
        if (offerLive) {
            h.sessions.startResult = { request ->
                VoiceResult.Success(
                    VoiceSessionStart.Started(request.sessionId, VoiceFixtures.freeQuota, heartbeatSec = 15, stream = true, live = liveConfig),
                )
            }
        }
        return Bench(this, h, factory, tools)
    }

    private fun Bench.serverSends(vararg events: LiveEvent, channel: FakeLiveAudioChannel = factory.last) {
        channel.emit(*events)
        scope.runCurrent()
    }

    // ----- Live happy path -----

    @Test
    fun offeredLiveConnectsWithTheToolsAndReportsTheLiveEngine() = runTest {
        val b = bench()
        b.h.connect()

        assertTrue(b.h.sessions.starts.single().liveCapable)
        assertEquals(liveConfig, b.factory.channels.single().connectedWith)
        assertEquals(CallEngineKind.Live, b.h.state.engine)
        assertEquals(listening, b.h.phase)
        assertFalse(b.h.input.listening.value, "Live holds the microphone: the platform recognizer stays closed")
        assertEquals(
            CallEngineEvent.Started(b.h.state.stt, VoiceFixtures.freeQuota, stream = true, engine = CallEngineKind.Live),
            b.h.eventsOf<CallEngineEvent.Started>().single(),
        )
    }

    @Test
    fun aToolCallIsExecutedOnceAndAnsweredOnce() = runTest {
        val b = bench()
        b.h.connect()

        b.serverSends(LiveEvent.ToolCall("c1", "create_checklist", """{"title":"Trip"}"""))
        // The server repeats the same call id: not run twice.
        b.serverSends(LiveEvent.ToolCall("c1", "create_checklist", """{"title":"Trip"}"""))

        assertEquals(listOf(FakeVoiceToolExecutor.Call("c1", "create_checklist", """{"title":"Trip"}""")), b.tools.calls)
        assertEquals(
            listOf(FakeLiveAudioChannel.ToolResponse("c1", "create_checklist", """{"ok":true}""")),
            b.factory.last.responses,
        )
        assertEquals(listening, b.h.phase)

        b.serverSends(LiveEvent.OutputTranscript("Created Trip."), LiveEvent.TutorTurnComplete)
        assertEquals(1, b.h.eventsOf<CallEngineEvent.TurnReplied>().size)
        assertEquals(1, b.h.state.turns)
    }

    @Test
    fun aToolResultWithAnActionAppearsInTheCallActionsOnce() = runTest {
        val b = bench()
        val trip = VoiceAgentAction(title = "Created checklist «Trip»", kind = "checklist_created", targetId = "cl-1")
        b.tools.result = { VoiceToolResult("""{"ok":true}""", actions = listOf(trip)) }
        b.h.connect()

        b.serverSends(LiveEvent.ToolCall("c1", "create_checklist", "{}"))
        b.serverSends(LiveEvent.ToolCall("c1", "create_checklist", "{}"))
        b.serverSends(LiveEvent.OutputTranscript("Created Trip."), LiveEvent.TutorTurnComplete)

        assertEquals(listOf(trip), b.h.state.actions)
        assertEquals(1, b.h.eventsOf<CallEngineEvent.TurnReplied>().single().actions)
    }

    @Test
    fun anActionOfACallCancelledWhileItRanStillCounts() = runTest {
        val b = bench()
        val milk = VoiceAgentAction(title = "Added «Milk»", kind = "item_added", targetId = "cl-1")
        b.tools.result = { VoiceToolResult("""{"ok":true}""", actions = listOf(milk)) }
        b.h.connect()
        b.tools.gates["c1"] = CompletableDeferred()

        b.serverSends(LiveEvent.ToolCall("c1", "add_items", "{}"))
        b.serverSends(LiveEvent.ToolCallsCancelled(listOf("c1")))
        b.tools.gates.getValue("c1").complete(Unit)
        runCurrent()

        assertTrue(b.factory.last.responses.isEmpty())
        assertEquals(listOf(milk), b.h.state.actions)
    }

    @Test
    fun aRunningToolCallShowsThinkingWithItsName() = runTest {
        val b = bench()
        b.h.connect()
        b.tools.gates["c1"] = CompletableDeferred()

        b.serverSends(LiveEvent.ToolCall("c1", "create_checklist", "{}"))
        assertEquals("create_checklist", (b.h.phase as CallPhase.Thinking).tool)

        b.tools.gates.getValue("c1").complete(Unit)
        runCurrent()
        assertEquals(listening, b.h.phase)
        assertEquals(1, b.factory.last.responses.size)
    }

    @Test
    fun aFailingExecutorStillAnswersWithAnError() = runTest {
        val b = bench()
        b.tools.result = { error("dispatcher crashed") }
        b.h.connect()

        b.serverSends(LiveEvent.ToolCall("c1", "create_checklist", "{}"))

        assertEquals("""{"error":"tool_failed"}""", b.factory.last.responses.single().responseJson)
        assertEquals(CallEngineEvent.Error(stage = "live_tool", code = "create_checklist"), b.h.eventsOf<CallEngineEvent.Error>().single())
    }

    // ----- Cancelled calls -----

    @Test
    fun aCallCancelledBeforeItRanIsNeitherExecutedNorAnswered() = runTest {
        val b = bench()
        b.h.connect()

        b.serverSends(
            LiveEvent.ToolCall("c1", "create_checklist", "{}"),
            LiveEvent.ToolCall("c2", "add_items", "{}"),
            LiveEvent.ToolCallsCancelled(listOf("c2")),
        )

        assertEquals(listOf("c1"), b.tools.calls.map { it.callId })
        assertEquals(listOf("c1"), b.factory.last.responses.map { it.callId })
    }

    @Test
    fun aCallCancelledWhileItRanIsNotAnswered() = runTest {
        val b = bench()
        b.h.connect()
        b.tools.gates["c1"] = CompletableDeferred()

        b.serverSends(LiveEvent.ToolCall("c1", "create_checklist", "{}"))
        b.serverSends(LiveEvent.ToolCallsCancelled(listOf("c1")))
        b.tools.gates.getValue("c1").complete(Unit)
        runCurrent()

        assertEquals(1, b.tools.calls.size)
        assertTrue(b.factory.last.responses.isEmpty())
    }

    // ----- Fall back to the cascade -----

    @Test
    fun aFailedConnectFallsBackToTheCascadeInTheSameSession() = runTest {
        val factory = FakeLiveChannelFactory(configure = { _, channel -> channel.connectError = LiveConnectException(LiveErrorCode.APP_CHECK) })
        val b = bench(factory = factory)
        b.h.connect()

        assertEquals(1, b.h.sessions.starts.size)
        assertEquals(CallEngineKind.Cascade, b.h.state.engine)
        assertEquals(listening, b.h.phase)
        assertTrue(b.h.input.listening.value, "the cascade's recognizer listens")
        assertTrue(factory.last.closed)
        assertEquals(CallEngineEvent.Error(stage = "live", code = LiveErrorCode.APP_CHECK), b.h.eventsOf<CallEngineEvent.Error>().single())
        assertEquals(CallEngineKind.Cascade, b.h.eventsOf<CallEngineEvent.Started>().single().engine)

        // The cascade works on: a turn goes to the agent.
        b.h.say("Make a packing list")
        assertEquals("Make a packing list", b.h.request.text)
    }

    @Test
    fun aDropRightAfterConnectingFallsBackToTheCascade() = runTest {
        val b = bench()
        b.h.connect()

        b.serverSends(LiveEvent.Failed(LiveErrorCode.NETWORK), LiveEvent.Closed)

        assertEquals(CallEngineKind.Cascade, b.h.state.engine)
        assertEquals(listening, b.h.phase)
        assertTrue(b.h.input.listening.value)
        assertEquals(1, b.factory.channels.size)
    }

    @Test
    fun withoutTheLiveBlockTheCallIsTheCascade() = runTest {
        val b = bench(offerLive = false)
        b.h.connect()

        assertTrue(b.h.sessions.starts.single().liveCapable)
        assertTrue(b.factory.channels.isEmpty())
        assertEquals(CallEngineKind.Cascade, b.h.state.engine)
        assertTrue(b.h.input.listening.value)
        assertEquals(CallEngineKind.Cascade, b.h.eventsOf<CallEngineEvent.Started>().single().engine)
    }

    @Test
    fun anUnsupportedPlatformDoesNotAskForLive() = runTest {
        val b = bench(factory = FakeLiveChannelFactory(isSupported = false))
        b.h.connect()

        assertFalse(b.h.sessions.starts.single().liveCapable)
        assertTrue(b.factory.channels.isEmpty())
        assertEquals(CallEngineKind.Cascade, b.h.state.engine)
    }

    // ----- Connection life -----

    @Test
    fun goingAwayReconnectsOnANewChannelInTheSameSession() = runTest {
        val b = bench()
        b.h.connect()
        val first = b.factory.last

        b.serverSends(LiveEvent.GoingAway)

        assertEquals(2, b.factory.channels.size)
        assertTrue(first.closed)
        assertEquals(liveConfig, b.factory.last.connectedWith)
        assertEquals(CallEngineKind.Live, b.h.state.engine)
        assertEquals(listening, b.h.phase)
        assertEquals(1, b.h.sessions.starts.size)
        assertEquals(1, b.h.eventsOf<CallEngineEvent.Started>().size)

        // The old connection's late events are not ours any more; the new one answers tools.
        b.serverSends(LiveEvent.ToolCall("c9", "create_checklist", "{}"))
        assertEquals("c9", b.factory.last.responses.single().callId)
        assertTrue(first.responses.isEmpty())
    }

    @Test
    fun tapInterruptMuteAndPauseKeepWorkingInLive() = runTest {
        val b = bench()
        b.h.connect()
        val channel = b.factory.last

        b.serverSends(LiveEvent.OutputTranscript("Here is your list"))
        assertEquals(CallPhase.Speaking, b.h.phase)
        b.h.dispatch(CallCommand.Interrupt(BargeInMethod.Tap))
        assertEquals(1, channel.interrupts)
        b.serverSends(LiveEvent.Interrupted)
        assertEquals(BargeInMethod.Tap, b.h.eventsOf<CallEngineEvent.BargeIn>().single().method)
        assertTrue(b.h.state.agent!!.interrupted)

        b.h.dispatch(CallCommand.SetMuted(true))
        assertTrue(channel.muted)
        assertEquals(CallPhase.Muted, b.h.phase)
        b.h.dispatch(CallCommand.SetMuted(false))
        assertFalse(channel.muted)

        b.h.dispatch(CallCommand.ScreenStopped)
        assertEquals(CallPhase.Paused(PauseReason.Background), b.h.phase)
        assertTrue(channel.closed, "a paused call frees the microphone")
        b.h.dispatch(CallCommand.Resume)
        assertEquals(2, b.factory.channels.size)
        assertEquals(listening, b.h.phase)
        assertEquals(CallEngineKind.Live, b.h.state.engine)
    }

    @Test
    fun heartbeatAndHangUpCloseTheLiveCall() = runTest {
        val b = bench()
        b.h.connect()

        advanceTimeBy(15_001)
        assertEquals(1, b.h.sessions.heartbeats.size)

        b.h.dispatch(CallCommand.HangUp)
        assertTrue(b.factory.last.closed)
        assertEquals(1, b.h.sessions.ends.size)
        assertNull(b.h.state.phase.takeUnless { it == CallPhase.Idle })
    }
}

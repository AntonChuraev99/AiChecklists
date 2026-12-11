package com.antonchuraev.homesearchchecklist.core.voice.impl

import com.antonchuraev.homesearchchecklist.core.voice.api.AgentUtterance
import com.antonchuraev.homesearchchecklist.core.voice.api.BargeInMethod
import com.antonchuraev.homesearchchecklist.core.voice.api.CallEngineEvent
import com.antonchuraev.homesearchchecklist.core.voice.api.CallEngineState
import com.antonchuraev.homesearchchecklist.core.voice.api.CallPhase
import com.antonchuraev.homesearchchecklist.core.voice.api.ClientTurnId
import com.antonchuraev.homesearchchecklist.core.voice.api.LiveAudioChannel
import com.antonchuraev.homesearchchecklist.core.voice.api.LiveConfig
import com.antonchuraev.homesearchchecklist.core.voice.api.LiveConnectException
import com.antonchuraev.homesearchchecklist.core.voice.api.LiveErrorCode
import com.antonchuraev.homesearchchecklist.core.voice.api.LiveEvent
import com.antonchuraev.homesearchchecklist.core.voice.api.SpokenSource
import com.antonchuraev.homesearchchecklist.core.voice.api.ThinkingDelay
import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceToolExecutor
import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceToolResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * The Gemini Live half of a call (port of AiTeacher `LiveCallMode`, plus client-side tools): the channel hears and
 * speaks, this class turns its events into the call phases and captions, and runs the model's function calls through
 * [tools]. Everything the call shares with the cascade — the session, the clock and heartbeat, limits, pauses, audio
 * focus and the end — stays in [DefaultVoiceCallEngine]; it is reached through [Host].
 *
 * Threading: like the engine — [scope] is confined to one thread, the channel's events are collected in it. Function
 * calls run one at a time, in the order they came, on one worker coroutine, never blocking the events.
 *
 * Connections: one [LiveAudioChannel] per connection ([newChannel]). A drop right after a (re)connect — no model turn
 * finished and less than [EARLY_WINDOW] up — gives Live up ([Host.onLiveLost]); a later drop or the server's `goAway`
 * opens a new connection with the same config (the model does not remember the call before it).
 *
 * Function calls: every [LiveEvent.ToolCall] is executed once (deduplicated by call id) and answered on the connection
 * that asked, with `{"error": ...}` when the executor fails — an unanswered call stalls the model. A call the server
 * cancelled ([LiveEvent.ToolCallsCancelled]) before it ran is not executed; one cancelled while running is not answered.
 * A call whose connection is gone (pause, drop, handover) before it ran is not executed: the new connection does not
 * know it. What a call changed in the user's data ([VoiceToolResult.actions]) goes into [CallEngineState.actions] as
 * soon as it ran — answered or not — like the actions of a cascade turn.
 *
 * TalkBack ([com.antonchuraev.homesearchchecklist.core.voice.api.CallConfig.manualEndOfTurn]): Live is used all the
 * same when the server offers it (owner decision 2026-11-24). Live has no manual end of turn — the server's voice
 * activity detection ends each utterance — so the engine drops `FinishUtterance` in Live.
 */
internal class LiveCallMode(
    private val scope: CoroutineScope,
    private var config: LiveConfig,
    private val newChannel: () -> LiveAudioChannel,
    private val tools: VoiceToolExecutor,
    private val host: Host,
    private val nowMs: () -> Long,
    private val newId: () -> String,
    private val log: VoiceEngineLog,
) {
    /** What the engine lends the Live mode. Every call comes on the thread of [scope]. */
    interface Host {
        val state: CallEngineState
        val ended: Boolean

        fun update(transform: (CallEngineState) -> CallEngineState)

        fun setLevel(level: Float)

        fun emit(event: CallEngineEvent)

        /** The first connection is up: the call talks over Live from now on. */
        fun onLiveStarted()

        /** Live is given up ([code] of [LiveErrorCode]): could not (re)connect, or broke right after connecting. */
        fun onLiveLost(code: String)

        /** A model turn is over (spoken to its end or cut): a pending limit ends the call here. */
        fun onTurnBoundary()
    }

    private var channel: LiveAudioChannel? = null
    private var connectJob: Job? = null
    private var eventsJob: Job? = null
    private var levelsJob: Job? = null
    private var afterInterruptJob: Job? = null
    private var handoverJob: Job? = null

    private var started = false
    private var closed = false
    private var suspended = false
    private var goingAway = false
    private var tapPending = false
    private var connectedAtMs = 0L
    private var turnsSinceConnect = 0

    /** What the user said since the last model turn (before the model answers, or over it after a barge-in). */
    private val user = StringBuilder()
    private var turn: Turn? = null
    private var eosAtMs: Long? = null

    private val seenCalls = HashSet<String>()
    private val cancelledCalls = HashSet<String>()
    private var toolsInFlight = 0
    private val toolQueue = Channel<PendingCall>(Channel.UNLIMITED)

    init {
        // Not cancelled by close(): a call already running finishes (the user's data must not be left half-changed);
        // it is not answered, and the queued ones are skipped (their connection is gone).
        scope.launch { for (call in toolQueue) runTool(call) }
    }

    /** The first connection. */
    fun start() = connect(CallPhase.Connecting)

    /** A new session of the same call (a restart after a long pause) may come with a new config. */
    fun updateConfig(next: LiveConfig) {
        config = next
    }

    /** The call is paused: the connection goes (the microphone is freed); [resume] opens a new one. */
    fun pause() {
        if (closed) return
        suspended = true
        connectJob?.cancel()
        connectJob = null
        handoverJob?.cancel()
        afterInterruptJob?.cancel()
        goingAway = false
        turn = null
        channel?.let(::detach)
    }

    fun resume() {
        if (closed) return
        suspended = false
        connect(CallPhase.Connecting)
    }

    fun setMuted(muted: Boolean) {
        channel?.setMuted(muted)
        val phase = host.state.phase
        if (muted && phase is CallPhase.Listening) {
            afterInterruptJob?.cancel()
            host.update { it.copy(phase = CallPhase.Muted, heard = null, heardFinal = false) }
            host.setLevel(0f)
        } else if (!muted && phase == CallPhase.Muted) {
            listen(afterInterrupt = false)
        }
    }

    fun interrupt(method: BargeInMethod) {
        if (host.state.phase != CallPhase.Speaking) return
        tapPending = method == BargeInMethod.Tap
        channel?.interrupt()
    }

    /** The call ends or falls back: the connection goes. Idempotent. */
    fun close() {
        if (closed) return
        closed = true
        connectJob?.cancel()
        handoverJob?.cancel()
        afterInterruptJob?.cancel()
        channel?.let(::detach)
        toolQueue.close()
    }

    // ---------------------------------------------------------------------------------------------
    // Connection
    // ---------------------------------------------------------------------------------------------

    private fun connect(phase: CallPhase) {
        if (closed || suspended || connectJob?.isActive == true) return
        val next = newChannel()
        channel = next
        host.update { it.copy(phase = phase) }
        connectJob = scope.launch {
            val code = runCatching { withTimeoutOrNull(CONNECT_TIMEOUT) { next.connect(config) } != null }
                .fold(
                    onSuccess = { connectedInTime -> if (connectedInTime) null else LiveErrorCode.NETWORK },
                    onFailure = { e ->
                        if (e is CancellationException) throw e
                        connectFailureCode(e)
                    },
                )
            connectJob = null
            when {
                closed || suspended || channel !== next -> closeQuietly(next)
                code != null -> {
                    channel = null
                    closeQuietly(next)
                    host.onLiveLost(code)
                }
                else -> onConnected(next)
            }
        }
    }

    private fun connectFailureCode(e: Throwable): String {
        val code = (e as? LiveConnectException)?.code ?: LiveErrorCode.UNKNOWN
        // Network and microphone are the user's conditions; the rest is a setup defect worth a Crashlytics report.
        if (code == LiveErrorCode.NETWORK || code == LiveErrorCode.PERMISSION) {
            log.warning(TAG, "Live connect failed: $code")
        } else {
            log.error(TAG, "Live connect failed: $code (${e.message})", e)
        }
        return code
    }

    private fun onConnected(next: LiveAudioChannel) {
        connectedAtMs = nowMs()
        turnsSinceConnect = 0
        goingAway = false
        next.setMuted(host.state.muted)
        eventsJob = scope.launch { next.events.collect { onEvent(next, it) } }
        levelsJob = scope.launch { next.levels.collect { if (channel === next) host.setLevel(it.coerceIn(0f, 1f)) } }
        val first = !started
        started = true
        if (first) host.onLiveStarted()
        listen(afterInterrupt = false)
    }

    /** Stops listening to [old] and closes it; its events (its own Closed too) are not ours any more. */
    private fun detach(old: LiveAudioChannel) {
        eventsJob?.cancel()
        levelsJob?.cancel()
        eventsJob = null
        levelsJob = null
        if (channel === old) channel = null
        host.setLevel(0f)
        closeQuietly(old)
    }

    /** Off the call's own job: a cancelled scope (the screen is gone) still closes the microphone. */
    private fun closeQuietly(old: LiveAudioChannel) {
        scope.launch(NonCancellable) {
            runCatching { old.close() }.onFailure { log.error(TAG, "Live channel close failed: ${it.message}", it) }
        }
    }

    private fun lost(code: String) {
        val current = channel ?: return
        turn = null
        detach(current)
        if (closed || host.ended || suspended) return
        val stable = turnsSinceConnect > 0 || nowMs() - connectedAtMs >= EARLY_WINDOW.inWholeMilliseconds
        if (!stable) {
            host.onLiveLost(code)
            return
        }
        // The call recovers by itself: the drop is still counted.
        log.warning(TAG, "Live connection dropped ($code), reconnecting")
        host.emit(CallEngineEvent.Error(stage = STAGE, code = code))
        host.update { it.copy(errors = it.errors + 1) }
        connect(CallPhase.Reconnecting(CONNECT_TIMEOUT.inWholeSeconds.toInt()))
    }

    /** `goAway`: a new connection between turns, so nothing said is cut. */
    private fun handover() {
        handoverJob?.cancel()
        handoverJob = null
        val old = channel ?: return
        turn = null
        detach(old)
        connect(CallPhase.Reconnecting(CONNECT_TIMEOUT.inWholeSeconds.toInt()))
    }

    // ---------------------------------------------------------------------------------------------
    // Events
    // ---------------------------------------------------------------------------------------------

    private fun onEvent(source: LiveAudioChannel, event: LiveEvent) {
        if (source !== channel || closed) return
        when (event) {
            LiveEvent.UserSpeechStarted -> {
                if (turn == null && user.isEmpty()) host.update { it.copy(heard = null, heardFinal = false) }
                setHearing(true)
            }
            LiveEvent.UserSpeechEnded -> {
                eosAtMs = nowMs()
                setHearing(false)
                host.update { it.copy(heardFinal = it.heard != null) }
            }
            is LiveEvent.UserSpeechEndedByReply -> {
                // This moment is the reply: the end of speech is the user's last loud moment, or unknown.
                eosAtMs = event.quietMs?.let { nowMs() - it }
                setHearing(false)
                host.update { it.copy(heardFinal = it.heard != null) }
            }
            is LiveEvent.InputTranscript -> {
                user.append(event.delta)
                val heard = user.toString().trim()
                host.update { it.copy(heard = heard.ifEmpty { null }, heardFinal = false) }
                setHearing(true)
            }
            is LiveEvent.OutputTranscript -> onOutput(event.delta)
            LiveEvent.TutorTurnComplete -> endTurn(interrupted = false)
            LiveEvent.Interrupted -> endTurn(interrupted = true)
            // Cut before any of it played: the turn ends as cut, nothing was talked over.
            LiveEvent.TutorReplyDropped -> if (turn != null) endTurn(interrupted = true, bargeIn = false)
            is LiveEvent.ToolCall -> onToolCall(source, event)
            is LiveEvent.ToolCallsCancelled -> cancelledCalls += event.callIds
            LiveEvent.GoingAway -> onGoingAway()
            is LiveEvent.Failed -> lost(event.code)
            // A close we did not ask for (ours detach the collector first).
            LiveEvent.Closed -> lost(LiveErrorCode.NETWORK)
        }
    }

    private fun setHearing(hearing: Boolean) = host.update { s ->
        val phase = s.phase
        if (phase is CallPhase.Listening && phase.hearing != hearing) s.copy(phase = phase.copy(hearing = hearing)) else s
    }

    private fun onOutput(delta: String) {
        val current = turn ?: openTurn(firstOutputAt = nowMs())
        if (current.firstOutputAt == null) current.firstOutputAt = nowMs()
        current.text.append(delta)
        val text = current.text.toString().trim()
        afterInterruptJob?.cancel()
        host.update { s ->
            val phase = s.phase
            val speaking = phase is CallPhase.Listening || phase == CallPhase.Muted || phase == CallPhase.Speaking ||
                phase is CallPhase.Thinking
            s.copy(
                phase = if (speaking) CallPhase.Speaking else phase,
                agent = AgentUtterance(current.clientTurnId, turnId = null, text = text, spokenChars = text.length, interrupted = false),
            )
        }
    }

    /** The model's turn starts: what the user said so far is its question. */
    private fun openTurn(firstOutputAt: Long?): Turn {
        val next = Turn(ClientTurnId(newId()), eosAt = eosAtMs, firstOutputAt = firstOutputAt)
        user.clear()
        eosAtMs = null
        turn = next
        return next
    }

    /** [bargeIn]: the user talked over (or tapped away) model audio that played — counted and reported. */
    private fun endTurn(interrupted: Boolean, bargeIn: Boolean = interrupted) {
        val current = turn ?: openTurn(firstOutputAt = null)
        turn = null
        val modelText = current.text.toString().trim()
        val method = if (tapPending) BargeInMethod.Tap else BargeInMethod.Voice
        tapPending = false
        if (interrupted) host.update { it.copy(agent = it.agent?.copy(interrupted = true)) }
        if (bargeIn) {
            host.update { it.copy(interruptions = it.interruptions + 1) }
            host.emit(CallEngineEvent.BargeIn(method, spokenChars = modelText.length, replyChars = modelText.length))
        }
        if (modelText.isNotEmpty() || current.tools > 0) {
            turnsSinceConnect++
            host.update { it.copy(turns = it.turns + 1) }
            host.emit(
                CallEngineEvent.TurnReplied(
                    eosToFirstAudioMs = current.eosAt?.let { eos -> current.firstOutputAt?.minus(eos) },
                    serverFirstSayMs = null,
                    replyChars = modelText.length,
                    source = SpokenSource.Model,
                    truncated = false,
                    replayed = false,
                    actions = current.actions,
                ),
            )
        }
        host.onTurnBoundary()
        if (host.ended || closed) return
        if (goingAway && toolsInFlight == 0) {
            handover()
            return
        }
        // Talked over by voice: the user is speaking right now.
        val hearing = interrupted && method == BargeInMethod.Voice
        val phase = host.state.phase
        if (phase == CallPhase.Speaking || (interrupted && phase is CallPhase.Listening)) {
            listen(afterInterrupt = bargeIn, hearing = hearing)
        }
    }

    private fun listen(afterInterrupt: Boolean, hearing: Boolean = false) {
        if (closed || suspended || host.ended) return
        afterInterruptJob?.cancel()
        if (host.state.phase is CallPhase.Paused) return
        if (host.state.muted) {
            host.update { it.copy(phase = CallPhase.Muted) }
            return
        }
        host.update { it.copy(phase = CallPhase.Listening(hearing = hearing, afterInterrupt = afterInterrupt)) }
        if (afterInterrupt) {
            afterInterruptJob = scope.launch {
                delay(AFTER_INTERRUPT_WINDOW)
                host.update { s ->
                    val phase = s.phase
                    if (phase is CallPhase.Listening && phase.afterInterrupt) s.copy(phase = phase.copy(afterInterrupt = false)) else s
                }
            }
        }
    }

    private fun onGoingAway() {
        goingAway = true
        val phase = host.state.phase
        val idle = turn == null && toolsInFlight == 0 && !(phase is CallPhase.Listening && phase.hearing)
        if (idle) {
            handover()
        } else {
            // Mid-turn: the turn's end hands over; a turn that never ends does not keep the old connection past its life.
            handoverJob = scope.launch {
                delay(HANDOVER_DEADLINE)
                if (goingAway) handover()
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Function calls
    // ---------------------------------------------------------------------------------------------

    private fun onToolCall(source: LiveAudioChannel, call: LiveEvent.ToolCall) {
        if (!seenCalls.add(call.callId)) {
            log.warning(TAG, "Live tool call ${call.name} repeated with the same id: ignored")
            return
        }
        toolsInFlight++
        (turn ?: openTurn(firstOutputAt = null)).tools++
        host.update { s ->
            val phase = s.phase
            // The model works on the user's data: show which tool, like the cascade's server status.
            val thinking = phase is CallPhase.Listening || phase == CallPhase.Muted || phase is CallPhase.Thinking
            if (thinking) s.copy(phase = CallPhase.Thinking(ThinkingDelay.Normal, tool = call.name)) else s
        }
        toolQueue.trySend(PendingCall(source, call))
    }

    private suspend fun runTool(pending: PendingCall) {
        val call = pending.call
        val skip = when {
            call.callId in cancelledCalls -> "cancelled by the server"
            pending.source !== channel -> "its connection is gone"
            else -> null
        }
        val result = if (skip == null) execute(call) else null
        if (result != null && result.actions.isNotEmpty()) {
            // The tool ran on the user's data whether its answer reaches the model or not: the cards stay true
            // (as the cascade keeps the actions of a cut turn).
            turn?.let { it.actions += result.actions.size }
            host.update { it.copy(actions = it.actions + result.actions) }
        }
        val response = result?.responseJson
        val unanswered = when {
            skip != null -> skip
            call.callId in cancelledCalls -> "cancelled while it ran"
            pending.source !== channel -> "its connection went while it ran"
            else -> null
        }
        if (unanswered != null) {
            log.warning(TAG, "Live tool call ${call.name} not answered: $unanswered")
        } else if (response != null) {
            pending.source.sendToolResponse(call.callId, call.name, response)
        }
        toolsInFlight--
        afterTool()
    }

    /** Runs one call; a failure of the port (it should never throw) still answers, with an error object. */
    private suspend fun execute(call: LiveEvent.ToolCall): VoiceToolResult =
        runCatching { tools.execute(call.callId, call.name, call.argsJson) }
            .getOrElse { e ->
                if (e is CancellationException) throw e
                log.error(TAG, "Live tool ${call.name} failed: ${e.message}", e)
                host.emit(CallEngineEvent.Error(stage = TOOL_STAGE, code = call.name))
                host.update { it.copy(errors = it.errors + 1) }
                VoiceToolResult(TOOL_FAILED_JSON)
            }

    private fun afterTool() {
        if (toolsInFlight > 0 || closed || host.ended) return
        if (host.state.phase is CallPhase.Thinking) listen(afterInterrupt = false)
        if (goingAway && turn == null) handover()
    }

    /** One model turn; [tools] — function calls it made, [actions] — data changes they reported. */
    private class Turn(val clientTurnId: ClientTurnId, val eosAt: Long?, var firstOutputAt: Long?) {
        val text = StringBuilder()
        var tools = 0
        var actions = 0
    }

    private class PendingCall(val source: LiveAudioChannel, val call: LiveEvent.ToolCall)

    companion object {
        const val STAGE = "live"
        const val TOOL_STAGE = "live_tool"
        private const val TAG = "VoiceLive"
        private const val TOOL_FAILED_JSON = """{"error":"tool_failed"}"""
        val CONNECT_TIMEOUT: Duration = 8.seconds

        /** A drop sooner than this after a (re)connect, with no model turn finished, gives Live up. */
        val EARLY_WINDOW: Duration = 10.seconds
        val AFTER_INTERRUPT_WINDOW: Duration = 3.seconds
        val HANDOVER_DEADLINE: Duration = 30.seconds
    }
}

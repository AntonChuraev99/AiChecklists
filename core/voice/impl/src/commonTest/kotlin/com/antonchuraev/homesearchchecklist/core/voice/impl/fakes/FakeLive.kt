package com.antonchuraev.homesearchchecklist.core.voice.impl.fakes

import com.antonchuraev.homesearchchecklist.core.voice.api.LiveAudioChannel
import com.antonchuraev.homesearchchecklist.core.voice.api.LiveAudioChannelFactory
import com.antonchuraev.homesearchchecklist.core.voice.api.LiveConfig
import com.antonchuraev.homesearchchecklist.core.voice.api.LiveEvent
import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceToolExecutor
import com.antonchuraev.homesearchchecklist.core.voice.api.VoiceToolResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.transformWhile

// Fakes of the Gemini Live engine for the DefaultVoiceCallEngine tests: no network, events scripted by the test.

/** One scripted Live connection; [connectError] makes [connect] throw it. */
class FakeLiveAudioChannel(var connectError: Throwable? = null) : LiveAudioChannel {
    data class ToolResponse(val callId: String, val name: String, val responseJson: String)

    private val scripted = Channel<LiveEvent>(Channel.UNLIMITED)
    override val events: Flow<LiveEvent> = scripted.receiveAsFlow().transformWhile {
        emit(it)
        it != LiveEvent.Closed
    }
    override val levels: StateFlow<Float> = MutableStateFlow(0f)

    var connectedWith: LiveConfig? = null
        private set
    var closed = false
        private set
    var muted = false
        private set
    var interrupts = 0
        private set
    val responses = mutableListOf<ToolResponse>()

    override suspend fun connect(config: LiveConfig) {
        connectError?.let { throw it }
        connectedWith = config
    }

    override fun sendText(text: String) = Unit

    override fun setMuted(muted: Boolean) {
        this.muted = muted
    }

    override fun interrupt() {
        interrupts++
    }

    override fun sendToolResponse(callId: String, name: String, responseJson: String) {
        responses += ToolResponse(callId, name, responseJson)
    }

    override suspend fun close() {
        closed = true
    }

    /** The server sends [events] on this connection. */
    fun emit(vararg events: LiveEvent) = events.forEach { scripted.trySend(it) }
}

/** Records every channel made; [configure] sets up each new one (e.g. a connect error). */
class FakeLiveChannelFactory(
    override val isSupported: Boolean = true,
    var configure: (index: Int, FakeLiveAudioChannel) -> Unit = { _, _ -> },
) : LiveAudioChannelFactory {
    val channels = mutableListOf<FakeLiveAudioChannel>()

    override fun create(): LiveAudioChannel = FakeLiveAudioChannel().also {
        configure(channels.size, it)
        channels += it
    }

    val last: FakeLiveAudioChannel get() = channels.last()
}

/** Records every call; a call named in [gates] waits for its gate before it answers [result]. */
class FakeVoiceToolExecutor(
    var result: (name: String) -> VoiceToolResult = { VoiceToolResult("""{"ok":true}""") },
) : VoiceToolExecutor {
    data class Call(val callId: String, val name: String, val argsJson: String)

    val calls = mutableListOf<Call>()
    val gates = mutableMapOf<String, CompletableDeferred<Unit>>()

    override suspend fun execute(callId: String, name: String, argsJson: String): VoiceToolResult {
        calls += Call(callId, name, argsJson)
        gates[callId]?.await()
        return result(name)
    }
}

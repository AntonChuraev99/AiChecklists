package com.antonchuraev.homesearchchecklist.core.voice.api

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

// Gemini Live engine of the voice call (port of AiTeacher domain/voice/LiveAudioChannel.kt, plus tools).
// The model hears the microphone and answers with its own voice; the user can talk over it; the model operates the
// user's checklists through the same tools as the chat, executed on the client ([VoiceToolExecutor]).
// Implementations: :core:voice:impl androidMain (firebase-ai); iOS and web bind an unsupported factory, so the call
// stays on the cascade there.

/**
 * One Gemini Live connection. After [LiveEvent.Closed] (or a [LiveEvent.GoingAway] the call wants to survive) take a
 * new instance from [LiveAudioChannelFactory.create].
 *
 * The channel plays and records, nothing else: it never requests or abandons audio focus (the call holds it through
 * [AudioFocusController]).
 */
interface LiveAudioChannel {
    /**
     * Everything the session reports, in order, buffered without limit: nothing is lost before or between
     * collections. One collector at a time. Completes after [LiveEvent.Closed].
     */
    val events: Flow<LiveEvent>

    /** Loudness in `0..1` for the orb: the model's voice while it plays, the microphone otherwise. `0` when idle. */
    val levels: StateFlow<Float>

    /**
     * Opens the session (declaring [LiveConfig.tools]) and starts the microphone and the playback; returns once the
     * server accepted the setup. Throws [LiveConnectException] (codes of [LiveErrorCode]); a cancelled connect leaves
     * nothing open.
     */
    suspend fun connect(config: LiveConfig)

    /** A text turn into the session. Ignored before [connect] and after [close]. */
    fun sendText(text: String)

    /** Stops (or resumes) sending the microphone without breaking the session. The model's voice keeps playing. */
    fun setMuted(muted: Boolean)

    /**
     * The user stopped the model with a tap: on the client only — the playback is flushed and the rest of the current
     * model turn is dropped. Emits [LiveEvent.Interrupted] when a model turn was going on, nothing otherwise.
     * Ignored before [connect] and after [close].
     */
    fun interrupt()

    /**
     * Answers the server's [LiveEvent.ToolCall] [callId] (function [name]) with [responseJson], a JSON object
     * (`{"error": "..."}` on failure). Ignored before [connect] and after [close].
     */
    fun sendToolResponse(callId: String, name: String, responseJson: String)

    /** Ends the session and frees the microphone and the playback. Idempotent; emits [LiveEvent.Closed] once. */
    suspend fun close()
}

/**
 * The `live` block of `voice_session` `start` (present only when the server offers Live for this session).
 *
 * @property voice the prebuilt voice name, `null` = the model's default voice.
 * @property tools the functions the model may call, executed on the client by [VoiceToolExecutor].
 */
data class LiveConfig(
    val model: String,
    val location: String,
    val voice: String?,
    val systemInstruction: String,
    val tools: List<LiveToolDeclaration> = emptyList(),
)

/** One function the Live model may call; [parametersJson] is an OpenAPI-style JSON schema object. */
data class LiveToolDeclaration(val name: String, val description: String, val parametersJson: String)

sealed interface LiveEvent {
    /** The user started talking (server voice activity, or the first words of the turn heard). */
    data object UserSpeechStarted : LiveEvent

    /** The user stopped talking, now: the server's voice activity end. */
    data object UserSpeechEnded : LiveEvent

    /**
     * The user's speech is over because the model's reply started arriving (the server sent no voice activity end).
     * [quietMs] — how long the microphone had been quiet by now, `null` when unknown.
     */
    data class UserSpeechEndedByReply(val quietMs: Long?) : LiveEvent

    /** A piece of what the user said. Pieces come in order; concatenated they are the user's turn. */
    data class InputTranscript(val delta: String) : LiveEvent

    /** A piece of what the model says. Not sent after [Interrupted] until the next model turn. */
    data class OutputTranscript(val delta: String) : LiveEvent

    /**
     * The model finished its turn (the server's `turnComplete`). Its audio may still be playing for a moment. A model
     * turn ends with exactly one of [TutorTurnComplete], [Interrupted] or [TutorReplyDropped].
     */
    data object TutorTurnComplete : LiveEvent

    /** The user talked over the model: its voice stopped and the rest of the turn is dropped. Ends the model turn. */
    data object Interrupted : LiveEvent

    /**
     * The model turn was cut by the user's speech before any of its audio played: ends like [Interrupted], but
     * nothing was talked over — not a barge-in.
     */
    data object TutorReplyDropped : LiveEvent

    /**
     * The model calls a client function. Answer every call with [LiveAudioChannel.sendToolResponse] (the model waits
     * for it), unless [ToolCallsCancelled] names it first. Several calls of one server message come as several events,
     * in order.
     */
    data class ToolCall(val callId: String, val name: String, val argsJson: String) : LiveEvent

    /** The server dropped these calls (the user talked over the model): not executed, not answered. */
    data class ToolCallsCancelled(val callIds: List<String>) : LiveEvent

    /** The server will drop the connection soon (~60 s ahead: the ~10 min connection limit). */
    data object GoingAway : LiveEvent

    /** The session broke after [LiveAudioChannel.connect]; [Closed] follows. [code] — one of [LiveErrorCode]. */
    data class Failed(val code: String) : LiveEvent

    /** The session is over (closed by either side). The last event. */
    data object Closed : LiveEvent
}

/** [LiveAudioChannel.connect] failed; [code] — one of [LiveErrorCode]. */
class LiveConnectException(val code: String, cause: Throwable? = null) : Exception("live connect failed: $code", cause)

/** Error codes of [LiveConnectException] and [LiveEvent.Failed] (the `code` of `CallEngineEvent.Error(stage = "live")`). */
object LiveErrorCode {
    /** No `RECORD_AUDIO`. */
    const val PERMISSION = "permission"

    /** App Check gave no token, or the server refused the token. */
    const val APP_CHECK = "app_check"

    /** The server refused the session: billing, API off, no access to the model or region. */
    const val FORBIDDEN = "forbidden"

    /** The server's IAM refused the model call (`aiplatform.endpoints.predict` denied): not the microphone. */
    const val PERMISSION_DENIED = "permission_denied"

    /** No network, timeout, the connection dropped. */
    const val NETWORK = "network"

    /** Anything else (also the microphone or the playback could not open). */
    const val UNKNOWN = "unknown"
}

/**
 * Makes one [LiveAudioChannel] per connection. Android binds the firebase-ai implementation; iOS and web bind an
 * unsupported factory ([isSupported] `false`), so the call never asks the server for Live and stays on the cascade.
 */
interface LiveAudioChannelFactory {
    /** This build and device can hold a Live call. */
    val isSupported: Boolean

    /** A new, unconnected channel. Called only when [isSupported]. */
    fun create(): LiveAudioChannel
}

/**
 * Runs a Live model's function call on the client (implemented in the feature layer over the chat's tool dispatcher,
 * the same one the cascade's voice turns use). Never throws: a failure is a [VoiceToolResult] with
 * `{"error": "..."}` and no actions.
 */
interface VoiceToolExecutor {
    suspend fun execute(callId: String, name: String, argsJson: String): VoiceToolResult
}

/**
 * What one Live function call did.
 *
 * @property responseJson the JSON object sent back to the model as the function response.
 * @property actions what the call changed in the user's data, for the call screen's cards — the same
 *   [VoiceAgentAction]s a cascade turn reports in [VoiceTurnEvent.Done.actions] (the engine adds them to
 *   [CallEngineState.actions]); empty when nothing changed or the call failed.
 */
data class VoiceToolResult(val responseJson: String, val actions: List<VoiceAgentAction> = emptyList())

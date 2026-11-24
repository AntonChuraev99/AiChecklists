package com.antonchuraev.homesearchchecklist.core.voice.impl.live

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.os.Build
import android.os.Process
import android.os.SystemClock
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.voice.api.AudioRoute
import com.antonchuraev.homesearchchecklist.core.voice.api.AudioRouteMonitor
import com.antonchuraev.homesearchchecklist.core.voice.api.LiveAudioChannel
import com.antonchuraev.homesearchchecklist.core.voice.api.LiveConfig
import com.antonchuraev.homesearchchecklist.core.voice.api.LiveConnectException
import com.antonchuraev.homesearchchecklist.core.voice.api.LiveErrorCode
import com.antonchuraev.homesearchchecklist.core.voice.api.LiveEvent
import com.antonchuraev.homesearchchecklist.core.voice.api.LiveToolDeclaration
import com.google.firebase.Firebase
import com.google.firebase.ai.LiveGenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ActivityDetectionConfig
import com.google.firebase.ai.type.AudioTranscriptionConfig
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.InlineData
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.LiveServerContent
import com.google.firebase.ai.type.LiveServerGoAway
import com.google.firebase.ai.type.LiveServerMessage
import com.google.firebase.ai.type.LiveServerToolCall
import com.google.firebase.ai.type.LiveServerToolCallCancellation
import com.google.firebase.ai.type.LiveServerVoiceActivity
import com.google.firebase.ai.type.LiveSession
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.RealtimeInputConfig
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.VoiceActivityType
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.liveGenerationConfig
import com.google.firebase.ai.type.realtimeInputConfig
import com.google.firebase.appcheck.FirebaseAppCheck
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.seconds

/**
 * [LiveAudioChannel] on Firebase AI Logic (firebase-ai 18.2.0, agentPlatform backend). Port of AiTeacher
 * `data/voice/FirebaseLiveAudioChannel.kt` (verified on a Pixel 9, 2026-11-23) plus function calling: the server's
 * tools are declared on the session ([LiveToolSchemas]), its calls come out as [LiveEvent.ToolCall] /
 * [LiveEvent.ToolCallsCancelled], and [sendToolResponse] answers them.
 *
 * The session runs on `LiveSession.receive()` + `sendAudioRealtime()` with our own microphone and playback, not on
 * `startAudioConversation()`: in 18.2.0 that one hands out only transcripts and `goAway` — no `turnComplete`, no
 * `interrupted`, no voice activity, no end of the socket, no mute — and `receive()` cannot run next to it
 * (`SessionAlreadyReceivingException`). Audio mirrors the SDK's `AudioHelper`: PCM16 16 kHz mono from
 * `VOICE_COMMUNICATION` with `AcousticEchoCanceler` on, PCM16 24 kHz mono out, on audio-priority threads.
 *
 * One instance per connection ([AndroidLiveAudioChannelFactory]). Audio focus is not touched here (see
 * [LiveAudioChannel]).
 */
@OptIn(PublicPreviewAPI::class)
internal class FirebaseLiveAudioChannel(
    private val context: Context,
    private val audioRoute: AudioRouteMonitor,
    private val logger: AppLogger,
) : LiveAudioChannel {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineName("LiveAudioChannel"))

    private val eventChannel = Channel<LiveEvent>(Channel.UNLIMITED)
    override val events: Flow<LiveEvent> = eventChannel.receiveAsFlow()

    private val _levels = MutableStateFlow(0f)
    override val levels: StateFlow<Float> = _levels.asStateFlow()

    @Volatile private var inputLevel = 0f

    @Volatile private var outputLevel = 0f

    private val muted = MutableStateFlow(false)

    /** The receive loop and [interrupt], always under its own monitor. */
    private val tracker = LiveTurnTracker(playbackReported = true)

    /** The user's real end of speech (the server sends no voice activity end). */
    private val speechEnd = LiveSpeechEndClock(minQuietMs = LIVE_VAD_SILENCE_MS.toLong())
    private val audioManager: AudioManager? = context.getSystemService(AudioManager::class.java)

    /** Guards the hand-over from [connect] to the running session against a concurrent [close]. */
    private val lifecycle = Mutex()
    private val started = AtomicBoolean(false)
    private val closing = AtomicBoolean(false)
    private val failed = AtomicBoolean(false)

    @Volatile private var session: LiveSession? = null

    @Volatile private var io: AudioIo? = null
    private val jobs = CopyOnWriteArrayList<Job>()
    private val dispatchers = CopyOnWriteArrayList<ExecutorCoroutineDispatcher>()

    @Volatile private var goingAway = false

    /** We set the communication device to the speaker and must clear it. Under [lifecycle]. */
    private var routedToSpeaker = false

    /**
     * A [close] while connecting makes this throw [LiveConnectException] with [LiveErrorCode.UNKNOWN] once the socket
     * is up (and closes it): the caller that closed knows it did.
     */
    override suspend fun connect(config: LiveConfig) {
        check(started.compareAndSet(false, true)) { "one connection per LiveAudioChannel" }
        if (!hasRecordPermission()) throw LiveConnectException(LiveErrorCode.PERMISSION)
        checkAppCheckToken()
        val live = runCatching { model(config).connect() }.getOrElse { error ->
            if (error is CancellationException) throw error
            val code = liveErrorCode(error)
            logger.error(TAG, "connect failed ($code): ${error.message}", error)
            throw LiveConnectException(code, error)
        }
        withContext(NonCancellable) {
            lifecycle.withLock {
                if (closing.get()) {
                    runCatching { live.close() }
                        .onFailure { logger.warning(TAG, "close after a close-while-connecting failed: ${it.message}") }
                    throw LiveConnectException(LiveErrorCode.UNKNOWN, IllegalStateException("closed while connecting"))
                }
                session = live
                runCatching { startAudio(live) }.onFailure { error ->
                    shutdownLocked(emitClosed = false)
                    logger.error(TAG, "audio start failed: ${error.message}", error)
                    val code = if (error is SecurityException) LiveErrorCode.PERMISSION else LiveErrorCode.UNKNOWN
                    throw LiveConnectException(code, error)
                }
            }
        }
    }

    override fun sendText(text: String) {
        val live = session ?: return
        if (closing.get()) return
        scope.launch {
            runCatching { live.sendTextRealtime(text) }
                .onFailure { if (it !is CancellationException) logger.error(TAG, "sendText failed: ${it.message}", it) }
        }
    }

    override fun setMuted(muted: Boolean) {
        this.muted.value = muted
    }

    override fun interrupt() {
        if (session == null || closing.get()) return
        synchronized(tracker) {
            val out = tracker.onClientInterrupt()
            if (out.isEmpty()) return
            io?.interrupt()
            out.forEach(::emit)
        }
    }

    override fun sendToolResponse(callId: String, name: String, responseJson: String) {
        val live = session ?: return
        if (closing.get()) return
        val payload = LiveToolPayloads.response(responseJson)
        if (payload.wrapped) logger.warning(TAG, "tool $name answered with a non-object; wrapped as {\"result\": ...}")
        // UNVERIFIED on a device: the id of the server's call is what matches the response to it.
        val part = FunctionResponsePart(name = name, response = payload.response, id = callId.ifEmpty { null })
        scope.launch {
            runCatching { live.sendFunctionResponse(listOf(part)) }.onFailure {
                if (it !is CancellationException) logger.error(TAG, "tool response for $name failed: ${it.message}", it)
            }
        }
    }

    override suspend fun close() {
        withContext(NonCancellable) { lifecycle.withLock { shutdownLocked(emitClosed = true) } }
    }

    private fun model(config: LiveConfig): LiveGenerativeModel {
        val declarations = declarations(config.tools)
        return Firebase.ai(backend = GenerativeBackend.agentPlatform(location = config.location)).liveModel(
            modelName = config.model,
            generationConfig = liveGenerationConfig {
                responseModality = ResponseModality.AUDIO
                config.voice?.let { speechConfig = SpeechConfig(voice = Voice(it)) }
                inputAudioTranscription = AudioTranscriptionConfig()
                outputAudioTranscription = AudioTranscriptionConfig()
                realtimeInputConfig = realtimeInputConfig {
                    automaticActivityDetection = ActivityDetectionConfig.builder()
                        .setStartSensitivity(ActivityDetectionConfig.Sensitivity.LOW)
                        .setPrefixPaddingMs(VAD_PREFIX_PADDING_MS)
                        .setSilenceDurationMs(LIVE_VAD_SILENCE_MS)
                        .build()
                    activityHandling = RealtimeInputConfig.ActivityHandling.INTERRUPT
                    turnCoverage = RealtimeInputConfig.TurnCoverage.ONLY_ACTIVITY
                }
            },
            tools = if (declarations.isEmpty()) null else listOf(Tool.functionDeclarations(declarations)),
            systemInstruction = content { text(config.systemInstruction) },
        )
    }

    /** The server's tools the SDK can take; a tool whose schema cannot be mapped is left out, not the whole call. */
    private fun declarations(tools: List<LiveToolDeclaration>): List<FunctionDeclaration> = tools.mapNotNull { tool ->
        runCatching { LiveToolSchemas.declaration(tool) }.getOrElse { error ->
            logger.warning(TAG, "tool ${tool.name} left out of the Live session: ${error.message}")
            null
        }
    }

    private fun hasRecordPermission(): Boolean =
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    /**
     * App Check is enforced for AI Logic, and a socket refused for its token does not always say why. A token that
     * fails here is the clear `app_check` (a valid token is cached: no extra request). A slow token is left to the SDK.
     */
    private suspend fun checkAppCheckToken() {
        val error = withTimeoutOrNull(APP_CHECK_TIMEOUT) {
            suspendCancellableCoroutine<Exception?> { cont ->
                FirebaseAppCheck.getInstance().getAppCheckToken(false).addOnCompleteListener { task ->
                    cont.resume(if (task.isSuccessful) null else task.exception ?: IllegalStateException("no token"))
                }
            }
        } ?: return
        logger.error(TAG, "App Check token failed: ${error.message}", error)
        throw LiveConnectException(LiveErrorCode.APP_CHECK, error)
    }

    private fun startAudio(live: LiveSession) {
        val audio = AudioIo.open(voiceCommunication = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S, logger = logger)
        io = audio
        routeToSpeakerIfNeeded()
        val mic = audioThread("live-mic").also(dispatchers::add)
        val speaker = audioThread("live-play").also(dispatchers::add)
        jobs += scope.launch { receiveLoop(live, audio) }
        jobs += scope.launch(mic) { recordLoop(live, audio) }
        jobs += scope.launch(speaker) { playLoop(audio) }
    }

    private suspend fun receiveLoop(live: LiveSession, audio: AudioIo) {
        val error = runCatching { live.receive().collect { handle(it, audio) } }.exceptionOrNull()
        when {
            closing.get() || error is CancellationException -> return
            error != null -> {
                val code = liveErrorCode(error)
                logger.error(TAG, "session failed ($code): ${error.message}", error)
                fail(code)
            }
            // The socket ended without our close: after goAway that is the expected end, otherwise a drop.
            goingAway -> shutdownAsync()
            else -> {
                logger.warning(TAG, "session ended by the server without goAway")
                fail(LiveErrorCode.NETWORK)
            }
        }
    }

    private fun handle(message: LiveServerMessage, audio: AudioIo) {
        when (message) {
            is LiveServerContent -> {
                val chunks = message.content?.parts?.filterIsInstance<InlineDataPart>().orEmpty()
                // Under the tracker lock: a tap interrupt ([interrupt]) never lets a chunk of the cut turn through.
                synchronized(tracker) {
                    val tracked = tracker.onServerContent(
                        hasAudio = chunks.isNotEmpty(),
                        interrupted = message.interrupted,
                        turnComplete = message.turnComplete,
                        input = message.inputTranscription?.text,
                        output = message.outputTranscription?.text,
                    )
                    // An end of speech found in a content message is the reply arriving, not the user going quiet.
                    val out = speechEnd.mapReply(tracked, SystemClock.elapsedRealtime())
                    if (message.interrupted) audio.interrupt()
                    if (tracker.playsTutorAudio) chunks.forEach { audio.enqueue(it.inlineData, tracker.tutorTurn) }
                    out.forEach(::emit)
                }
            }
            is LiveServerToolCall -> message.functionCalls.forEach { call ->
                val callId = call.id.orEmpty()
                if (callId.isEmpty()) logger.warning(TAG, "tool call ${call.name} without an id")
                emit(LiveEvent.ToolCall(callId = callId, name = call.name, argsJson = LiveToolPayloads.argsJson(call.args)))
            }
            is LiveServerToolCallCancellation -> if (message.functionIds.isNotEmpty()) {
                emit(LiveEvent.ToolCallsCancelled(message.functionIds))
            }
            is LiveServerVoiceActivity -> when (message.type) {
                VoiceActivityType.ACTIVITY_START ->
                    synchronized(tracker) { tracker.onVoiceActivity(start = true).forEach(::emit) }
                VoiceActivityType.ACTIVITY_END ->
                    synchronized(tracker) { tracker.onVoiceActivity(start = false).forEach(::emit) }
                else -> Unit
            }
            is LiveServerGoAway -> {
                goingAway = true
                emit(LiveEvent.GoingAway)
            }
            // setupComplete, resumption updates (not requested), unknown messages.
            else -> Unit
        }
    }

    /**
     * The microphone while not muted; muting stops the recorder (the system mic indicator goes off). [muted] is read
     * before every chunk, so a mute takes effect within one chunk (40 ms): the loop owns its single thread and never
     * suspends while recording, so a collector of [muted] on that thread would never get to run.
     */
    private suspend fun recordLoop(live: LiveSession, audio: AudioIo) {
        val error = runCatching {
            val buffer = ByteArray(MIC_CHUNK_BYTES)
            var recording = false
            while (currentCoroutineContext().isActive) {
                if (muted.value) {
                    if (recording) {
                        recording = false
                        audio.stopRecording()
                        inputLevel = 0f
                        publishLevel()
                        // A turn cut by the mute would wait for silence that never comes: close it for the server VAD.
                        live.sendAudioRealtime(InlineData(ByteArray(SILENCE_BYTES), MIME_PCM_16K))
                    }
                    muted.first { !it }
                    continue
                }
                if (!recording) {
                    audio.startRecording()
                    recording = true
                }
                val read = audio.read(buffer)
                check(read >= 0) { "AudioRecord.read $read" }
                if (read > 0) {
                    inputLevel = pcm16Level(buffer, read)
                    publishLevel()
                    speechEnd.onMic(inputLevel, tutorPlaying = outputLevel > 0f, nowMs = SystemClock.elapsedRealtime())
                    live.sendAudioRealtime(InlineData(buffer.copyOf(read), MIME_PCM_16K))
                }
                yield()
            }
        }.exceptionOrNull() ?: return
        if (closing.get() || error is CancellationException) return
        logger.error(TAG, "microphone failed: ${error.message}", error)
        fail(if (live.isClosed()) LiveErrorCode.NETWORK else LiveErrorCode.UNKNOWN)
    }

    private suspend fun playLoop(audio: AudioIo) {
        val error = runCatching {
            audio.play(
                onLevel = { level ->
                    outputLevel = level
                    publishLevel()
                },
                // A barge-in counts only over a reply the user heard ([LiveTurnTracker.onTutorAudioPlayed]).
                onChunkPlayed = { turn -> synchronized(tracker) { tracker.onTutorAudioPlayed(turn) } },
                // The model's turn ends when its voice played out: until then the call is Speaking (a tap interrupts).
                onIdle = { synchronized(tracker) { if (!audio.hasQueued) tracker.onPlaybackIdle().forEach(::emit) } },
            )
        }.exceptionOrNull() ?: return
        if (closing.get() || error is CancellationException) return
        logger.error(TAG, "playback failed: ${error.message}", error)
        fail(LiveErrorCode.UNKNOWN)
    }

    private fun publishLevel() {
        _levels.value = maxOf(inputLevel, outputLevel)
    }

    private fun emit(event: LiveEvent) {
        eventChannel.trySend(event)
    }

    /** The first failure of a running session: [LiveEvent.Failed], then the shutdown and [LiveEvent.Closed]. */
    private fun fail(code: String) {
        if (closing.get() || !failed.compareAndSet(false, true)) return
        emit(LiveEvent.Failed(code))
        shutdownAsync()
    }

    /** From a loop of the session: [shutdownLocked] joins the loops, so it must not run inside one of them. */
    private fun shutdownAsync() {
        CoroutineScope(Dispatchers.IO + NonCancellable).launch {
            lifecycle.withLock { shutdownLocked(emitClosed = true) }
        }
    }

    /** Idempotent: stops the loops, frees the audio, closes the socket, then [LiveEvent.Closed] once. */
    private suspend fun shutdownLocked(emitClosed: Boolean) {
        if (!closing.compareAndSet(false, true)) return
        io?.interrupt() // unblocks a playback write
        jobs.forEach { it.cancelAndJoin() } // a microphone read returns within one chunk
        io?.release()
        io = null
        dispatchers.forEach { it.close() }
        clearSpeakerRoute()
        session?.let { live ->
            runCatching { live.close() }.onFailure { logger.warning(TAG, "session close failed: ${it.message}") }
        }
        session = null
        inputLevel = 0f
        outputLevel = 0f
        _levels.value = 0f
        scope.cancel()
        if (emitClosed) emit(LiveEvent.Closed)
        eventChannel.close()
    }

    /**
     * `USAGE_VOICE_COMMUNICATION` playback follows the phone strategy, which plays from the earpiece when nothing is
     * chosen; on the speaker route the call asks for the built-in speaker (headphones are left to the system).
     * API < 31 plays with `USAGE_MEDIA` instead ([AudioIo.open]) and needs no routing.
     */
    private fun routeToSpeakerIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        if (audioRoute.route.value != AudioRoute.Speaker) return
        val manager = audioManager ?: return
        val speaker = manager.availableCommunicationDevices
            .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
        routedToSpeaker = speaker != null && manager.setCommunicationDevice(speaker)
        if (!routedToSpeaker) logger.warning(TAG, "speaker route refused: the model may play from the earpiece")
    }

    private fun clearSpeakerRoute() {
        if (!routedToSpeaker || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        routedToSpeaker = false
        audioManager?.clearCommunicationDevice()
    }

    /** Microphone and playback of one connection. */
    private class AudioIo(
        private val recorder: AudioRecord,
        private val track: AudioTrack,
        private val echoCanceler: AcousticEchoCanceler?,
        private val logger: AppLogger,
    ) {
        private val playback = LivePlayback(TrackSink(track), PLAY_FRAME_BYTES)

        fun startRecording() {
            if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) recorder.startRecording()
        }

        fun stopRecording() {
            if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) recorder.stop()
        }

        fun read(buffer: ByteArray): Int = recorder.read(buffer, 0, buffer.size)

        /** [turn] — the model turn of [pcm] ([LiveTurnTracker.tutorTurn]), reported back when it starts playing. */
        fun enqueue(pcm: ByteArray, turn: Int) = playback.enqueue(pcm, turn)

        val hasQueued: Boolean get() = playback.hasQueued

        /** Drops what is queued and what the track still holds (see [LivePlayback.interrupt]). */
        fun interrupt() {
            runCatching { playback.interrupt() }
                .onFailure { logger.error(TAG, "playback flush failed: ${it.message}", it) }
        }

        /** Plays the queue in 20 ms frames ([LivePlayback.play]). */
        suspend fun play(onLevel: (Float) -> Unit, onChunkPlayed: (turn: Int) -> Unit, onIdle: () -> Unit) =
            playback.play(onLevel, onChunkPlayed, onIdle)

        fun release() {
            playback.close()
            runCatching { recorder.stop() }.onFailure { logger.warning(TAG, "recorder stop failed: ${it.message}") }
            recorder.release()
            echoCanceler?.release()
            runCatching { track.stop() }.onFailure { logger.warning(TAG, "track stop failed: ${it.message}") }
            track.release()
        }

        /** The track as [LivePlayback] writes to it: blocking writes in stream mode. */
        private class TrackSink(private val track: AudioTrack) : PcmSink {
            override val playing: Boolean get() = track.playState == AudioTrack.PLAYSTATE_PLAYING

            override fun play() = track.play()

            override fun pause() = track.pause()

            override fun flush() = track.flush()

            override fun write(pcm: ByteArray, offset: Int, size: Int): Int =
                track.write(pcm, offset, size, AudioTrack.WRITE_BLOCKING)
        }

        companion object {
            /**
             * [voiceCommunication]: play with `USAGE_VOICE_COMMUNICATION` so the echo canceler of the
             * `VOICE_COMMUNICATION` microphone takes the model's voice as its reference and the model does not
             * interrupt itself (the SDK plays with `USAGE_MEDIA`).
             */
            @SuppressLint("MissingPermission") // RECORD_AUDIO is checked in connect()
            fun open(voiceCommunication: Boolean, logger: AppLogger): AudioIo {
                val minIn = AudioRecord.getMinBufferSize(
                    MIC_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                )
                check(minIn > 0) { "AudioRecord buffer size $minIn" }
                val recorder = AudioRecord.Builder()
                    .setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
                    .setAudioFormat(pcm16(MIC_RATE, AudioFormat.CHANNEL_IN_MONO))
                    .setBufferSizeInBytes(maxOf(minIn, MIC_CHUNK_BYTES) * 2)
                    .build()
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    recorder.release()
                    error("AudioRecord state ${recorder.state}")
                }
                val echoCanceler = if (AcousticEchoCanceler.isAvailable()) {
                    AcousticEchoCanceler.create(recorder.audioSessionId)?.apply { enabled = true }
                } else {
                    logger.warning(TAG, "no AcousticEchoCanceler on this device: the model may hear itself")
                    null
                }
                val usage = if (voiceCommunication) {
                    AudioAttributes.USAGE_VOICE_COMMUNICATION
                } else {
                    AudioAttributes.USAGE_MEDIA
                }
                val minOut = AudioTrack.getMinBufferSize(
                    PLAY_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                )
                val track = runCatching {
                    AudioTrack.Builder()
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(usage)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .build(),
                        )
                        .setAudioFormat(pcm16(PLAY_RATE, AudioFormat.CHANNEL_OUT_MONO))
                        .setBufferSizeInBytes(maxOf(minOut, PLAY_FRAME_BYTES) * 2)
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .build()
                }.getOrElse { error ->
                    echoCanceler?.release()
                    recorder.release()
                    throw error
                }
                return AudioIo(recorder, track, echoCanceler, logger)
            }

            private fun pcm16(rate: Int, channels: Int): AudioFormat = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(rate)
                .setChannelMask(channels)
                .build()
        }
    }

    private companion object {
        const val TAG = "LiveAudioChannel"
        const val MIC_RATE = 16_000
        const val PLAY_RATE = 24_000
        const val MIME_PCM_16K = "audio/pcm;rate=16000"

        /** 40 ms of 16 kHz mono PCM16 (the Live API takes 20-100 ms chunks). */
        const val MIC_CHUNK_BYTES = 1_280

        /** 20 ms of 24 kHz mono PCM16: the step of the orb level and of an interruption. */
        const val PLAY_FRAME_BYTES = 960

        /** 600 ms of 16 kHz silence: longer than [LIVE_VAD_SILENCE_MS]. */
        const val SILENCE_BYTES = 19_200

        /** VAD preset of the call (AiTeacher live-sdk facts 2026-11-21): late start, short tail. */
        const val VAD_PREFIX_PADDING_MS = 20

        val APP_CHECK_TIMEOUT = 10.seconds

        /** A thread of its own at audio priority, like the SDK's audio threads; closed with the session. */
        fun audioThread(name: String): ExecutorCoroutineDispatcher = Executors.newSingleThreadExecutor { task ->
            Thread({
                Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
                task.run()
            }, name)
        }.asCoroutineDispatcher()
    }
}

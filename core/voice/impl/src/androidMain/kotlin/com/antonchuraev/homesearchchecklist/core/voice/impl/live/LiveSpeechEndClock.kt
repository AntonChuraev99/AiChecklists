package com.antonchuraev.homesearchchecklist.core.voice.impl.live

import com.antonchuraev.homesearchchecklist.core.voice.api.LiveEvent
import com.antonchuraev.homesearchchecklist.core.voice.api.VadConfig

/**
 * When the user really stopped talking, for the end-of-speech-to-first-audio latency (port of AiTeacher
 * `data/voice/LiveSpeechEndClock.kt`). The server sends no voice activity end on this setup (firebase-ai 18.2.0,
 * agentPlatform), so [LiveTurnTracker] ends the user's speech at the model's first output — the reply itself. The
 * honest proxy is the microphone: the last chunk that was loud as speech while the model's voice was not playing.
 *
 * [minQuietMs] — the server VAD's silence window (`silenceDurationMs` of the session): the model never answers sooner,
 * so a shorter quiet is a background loud enough to pass for speech, and the end of speech is unknown.
 *
 * Pure state with its own clock passed in. [onMic] comes from the microphone thread, [mapReply] from the receive loop.
 */
internal class LiveSpeechEndClock(private val minQuietMs: Long) {
    private var lastLoudAtMs: Long? = null

    /** One microphone chunk of [level] (`0..1` of [pcm16Level]); [tutorPlaying] — the model's voice plays right now. */
    @Synchronized
    fun onMic(level: Float, tutorPlaying: Boolean, nowMs: Long) {
        if (!tutorPlaying && level >= LOUD_LEVEL) lastLoudAtMs = nowMs
    }

    /**
     * Tracker events of one server content message at [nowMs]: the [LiveEvent.UserSpeechEnded] that the reply implies
     * becomes [LiveEvent.UserSpeechEndedByReply] with how long the microphone had been quiet (`null` when unknown).
     */
    @Synchronized
    fun mapReply(events: List<LiveEvent>, nowMs: Long): List<LiveEvent> {
        if (LiveEvent.UserSpeechEnded !in events) return events
        val quietMs = lastLoudAtMs?.let { nowMs - it }?.takeIf { it in minQuietMs..MAX_QUIET_MS }
        lastLoudAtMs = null
        return events.map { if (it == LiveEvent.UserSpeechEnded) LiveEvent.UserSpeechEndedByReply(quietMs) else it }
    }

    companion object {
        /** Speech loudness: the barge-in threshold of [VadConfig] on the scale of [pcm16Level]. */
        val LOUD_LEVEL: Float = dbfsToLevel(VadConfig().thresholdDbfs)

        /** A loud chunk older than this is not the end of this turn's speech (a quiet speaker under the threshold). */
        const val MAX_QUIET_MS = 10_000L
    }
}

package com.antonchuraev.homesearchchecklist.core.voice.impl.live

import com.antonchuraev.homesearchchecklist.core.voice.api.LiveEvent

/**
 * Turns the server messages of a Live session into [LiveEvent]s with clean turn boundaries (port of AiTeacher
 * `data/voice/LiveTurnTracker.kt`). Pure state, no SDK types, one instance per session, called under the channel's lock.
 *
 * - Voice activity messages may not come (the server sends them only on some setups): the first words heard start the
 *   user's speech, the model's first output ends it.
 * - After `interrupted` the server goes `interrupted -> turnComplete` and may still send the transcript of words that
 *   were never played: those are dropped, and that `turnComplete` emits nothing — [LiveEvent.Interrupted] closed the
 *   turn.
 * - `interrupted` of a generation that had no output yet (after the previous `turnComplete`, or before the reply's
 *   first chunk) is not [LiveEvent.Interrupted]: no model turn was going on, so nothing was talked over.
 * - [playbackReported]: the owner reports played chunks ([onTutorAudioPlayed]); a turn cut by `interrupted` before any
 *   of its audio played is [LiveEvent.TutorReplyDropped], not a barge-in. Without it any output counts as heard. A tap
 *   ([onClientInterrupt]) is always [LiveEvent.Interrupted]: the user stopped the model on purpose. The model's turn
 *   then ends when its audio played out ([onPlaybackIdle]), not at the server's `turnComplete` (the model generates
 *   faster than it speaks): the call stays Speaking over the tail, so a tap there still stops the model.
 *
 * Tool calls do not pass through here: they are not turn content (the channel emits them directly).
 */
internal class LiveTurnTracker(private val playbackReported: Boolean = false) {
    private var userSpeaking = false

    /** Number of the current (or last) model turn: the tag of its audio chunks for [onTutorAudioPlayed]. */
    var tutorTurn = 0
        private set

    /** Audio of the current model turn started playing. */
    private var heard = false

    /** The model produced audio or words in the current turn. */
    private var tutorActive = false

    /** The current model turn was interrupted and waits for its `turnComplete`. */
    private var interrupted = false

    /** Nothing of the model's voice is queued or playing ([playbackReported] only). */
    private var playbackIdle = true

    /** The server's `turnComplete` came, the turn's audio still plays: [onPlaybackIdle] ends the turn. */
    private var completePending = false

    fun onVoiceActivity(start: Boolean): List<LiveEvent> = buildList {
        if (start) userStarts(this) else userEnds(this)
    }

    fun onServerContent(
        hasAudio: Boolean,
        interrupted: Boolean,
        turnComplete: Boolean,
        input: String?,
        output: String?,
    ): List<LiveEvent> = buildList {
        if (!input.isNullOrEmpty()) {
            userStarts(this)
            add(LiveEvent.InputTranscript(input))
        }
        if (interrupted && !this@LiveTurnTracker.interrupted) {
            // The generation is cut either way: its late words and audio are dropped until its turnComplete.
            this@LiveTurnTracker.interrupted = true
            userStarts(this) // talking over the model is speech, even before its words arrive
            // A barge-in only when the model had output in this turn; with playback reported, a turn whose audio never
            // played (queued, then flushed) is dropped, not talked over.
            if (tutorActive) add(if (heard || !playbackReported) LiveEvent.Interrupted else LiveEvent.TutorReplyDropped)
            tutorActive = false
            heard = false
            completePending = false
            playbackIdle = true // the channel flushes the playback on `interrupted`
        }
        if (!this@LiveTurnTracker.interrupted) {
            if (hasAudio || !output.isNullOrEmpty()) {
                userEnds(this)
                // A new reply over the tail of the previous one: the previous turn ends here, its tail plays out.
                if (completePending) endPendingTurn(this)
                if (hasAudio) playbackIdle = false // queued right after this call, under the same lock
                if (!tutorActive) {
                    tutorTurn++
                    heard = false
                }
                tutorActive = true
            }
            if (!output.isNullOrEmpty()) add(LiveEvent.OutputTranscript(output))
        }
        if (turnComplete) {
            if (this@LiveTurnTracker.interrupted) {
                this@LiveTurnTracker.interrupted = false
                tutorActive = false
                heard = false
            } else if (tutorActive && playbackReported && !playbackIdle) {
                // The model is done, its voice is not: the turn ends when the queued audio played out.
                completePending = true
            } else {
                if (tutorActive) add(LiveEvent.TutorTurnComplete)
                tutorActive = false
                heard = false
            }
        }
    }

    /**
     * The user stopped the model with a tap: the current model turn ends here as interrupted (its `turnComplete` emits
     * nothing, its later audio and words are dropped). On the tail after the server's `turnComplete` only the playback
     * is cut. Nothing when no model turn is going on.
     */
    fun onClientInterrupt(): List<LiveEvent> = buildList {
        if (!tutorActive || interrupted) return@buildList
        if (!completePending) interrupted = true
        completePending = false
        playbackIdle = true // the channel flushes the playback
        tutorActive = false
        heard = false
        add(LiveEvent.Interrupted)
    }

    /** A chunk of model turn [turn] ([tutorTurn] when it was queued) started playing. */
    fun onTutorAudioPlayed(turn: Int) {
        if (turn == tutorTurn && tutorActive && !interrupted) heard = true
    }

    /** The playback ran out of queued audio (checked by the owner under the same lock as [onServerContent]). */
    fun onPlaybackIdle(): List<LiveEvent> = buildList {
        playbackIdle = true
        if (completePending) endPendingTurn(this)
    }

    private fun endPendingTurn(out: MutableList<LiveEvent>) {
        completePending = false
        tutorActive = false
        heard = false
        out += LiveEvent.TutorTurnComplete
    }

    /** Audio of the current model turn is to be played (not of an interrupted one). */
    val playsTutorAudio: Boolean get() = !interrupted

    private fun userStarts(out: MutableList<LiveEvent>) {
        if (userSpeaking) return
        userSpeaking = true
        out += LiveEvent.UserSpeechStarted
    }

    private fun userEnds(out: MutableList<LiveEvent>) {
        if (!userSpeaking) return
        userSpeaking = false
        out += LiveEvent.UserSpeechEnded
    }
}

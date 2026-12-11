package com.antonchuraev.homesearchchecklist.core.voice.impl.live

import com.antonchuraev.homesearchchecklist.core.voice.api.LiveEvent
import com.antonchuraev.homesearchchecklist.core.voice.api.LiveEvent.OutputTranscript
import com.antonchuraev.homesearchchecklist.core.voice.api.LiveEvent.UserSpeechEnded
import com.antonchuraev.homesearchchecklist.core.voice.api.LiveEvent.UserSpeechEndedByReply
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The end of the learner's speech when the server sends no voice activity end: the tracker ends the speech at the
 * tutor's first output, which is the reply itself (eosToFirstAudioMs = 2-4 ms on a Pixel 9). The microphone's last
 * loud moment is the end of speech instead.
 */
class LiveSpeechEndClockTest {

    private val clock = LiveSpeechEndClock(minQuietMs = LIVE_VAD_SILENCE_MS.toLong())
    private val loud = 0.6f // about -24 dBFS: speech
    private val quiet = 0.1f // about -54 dBFS: a quiet room

    /** What the tracker gives for the first chunk of a reply after the learner spoke (no voice activity messages). */
    private val replyStart = listOf(UserSpeechEnded, OutputTranscript("Sure"))

    @Test
    fun `the end of speech implied by the reply is dated by the last loud microphone chunk`() {
        clock.onMic(loud, tutorPlaying = false, nowMs = 1_000)
        clock.onMic(loud, tutorPlaying = false, nowMs = 1_040)
        clock.onMic(quiet, tutorPlaying = false, nowMs = 1_080)
        clock.onMic(quiet, tutorPlaying = false, nowMs = 1_500)

        assertEquals(listOf(UserSpeechEndedByReply(quietMs = 760), OutputTranscript("Sure")), clock.mapReply(replyStart, nowMs = 1_800))
    }

    @Test
    fun `without a loud chunk the end of speech is unknown, not the reply moment`() {
        clock.onMic(quiet, tutorPlaying = false, nowMs = 1_000)

        assertEquals(listOf(UserSpeechEndedByReply(quietMs = null), OutputTranscript("Sure")), clock.mapReply(replyStart, nowMs = 1_800))
    }

    @Test
    fun `the tutor's own voice in the microphone is not the learner`() {
        clock.onMic(loud, tutorPlaying = false, nowMs = 1_000)
        clock.onMic(loud, tutorPlaying = true, nowMs = 1_500)

        assertEquals(UserSpeechEndedByReply(quietMs = 800), clock.mapReply(replyStart, nowMs = 1_800).first())
    }

    @Test
    fun `each reply measures from the learner's speech before it, not an older one`() {
        clock.onMic(loud, tutorPlaying = false, nowMs = 1_000)
        clock.mapReply(replyStart, nowMs = 1_800)

        assertEquals(UserSpeechEndedByReply(quietMs = null), clock.mapReply(replyStart, nowMs = 9_000).first())
    }

    @Test
    fun `a loud chunk too long ago is not this turn's end of speech`() {
        clock.onMic(loud, tutorPlaying = false, nowMs = 1_000)

        val far = 1_000 + LiveSpeechEndClock.MAX_QUIET_MS + 1
        assertEquals(UserSpeechEndedByReply(quietMs = null), clock.mapReply(replyStart, nowMs = far).first())
    }

    @Test
    fun `a loud background up to the reply is not an end of speech, the server answers only after its silence window`() {
        // A cafe or a car above the threshold: every chunk is loud while the tutor is quiet, the server VAD (speech,
        // not energy) still closes the turn.
        (0..45).forEach { i -> clock.onMic(loud, tutorPlaying = false, nowMs = 1_000L + i * 40) }

        assertEquals(UserSpeechEndedByReply(quietMs = null), clock.mapReply(replyStart, nowMs = 2_820).first())
    }

    @Test
    fun `quiet exactly as long as the server silence window is a real end of speech`() {
        clock.onMic(loud, tutorPlaying = false, nowMs = 1_000)

        assertEquals(
            UserSpeechEndedByReply(quietMs = LIVE_VAD_SILENCE_MS.toLong()),
            clock.mapReply(replyStart, nowMs = 1_000L + LIVE_VAD_SILENCE_MS).first(),
        )
    }

    @Test
    fun `messages without an implied end of speech pass as they are`() {
        clock.onMic(loud, tutorPlaying = false, nowMs = 1_000)
        val events = listOf<LiveEvent>(OutputTranscript("more"), LiveEvent.TutorTurnComplete)

        assertEquals(events, clock.mapReply(events, nowMs = 1_800))
        // The loud chunk is still this turn's: the reply that implies the end of speech uses it.
        assertEquals(UserSpeechEndedByReply(quietMs = 900), clock.mapReply(replyStart, nowMs = 1_900).first())
    }
}

package com.antonchuraev.homesearchchecklist.core.voice.impl.live

import com.antonchuraev.homesearchchecklist.core.voice.api.LiveEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A barge-in only over tutor audio that really played (FirebaseLiveAudioChannel reports played chunks): a reply whose
 * first chunks were queued but flushed by the learner's `interrupted` before playing is dropped, not talked over.
 */
class LiveTurnTrackerPlaybackTest {

    private val tracker = LiveTurnTracker(playbackReported = true)

    private fun content(
        audio: Boolean = false,
        interrupted: Boolean = false,
        turnComplete: Boolean = false,
        input: String? = null,
        output: String? = null,
    ): List<LiveEvent> = tracker.onServerContent(audio, interrupted, turnComplete, input, output)

    @Test
    fun `a reply cut before its audio played is dropped, not a barge-in`() {
        content(input = "Explain")
        content(audio = true) // queued, not played yet
        content(input = " vectors") // the learner goes on

        assertEquals(listOf(LiveEvent.TutorReplyDropped), content(interrupted = true))
        // The rest of the cut reply is dropped as for a barge-in.
        assertFalse(tracker.playsTutorAudio)
        assertEquals(emptyList<LiveEvent>(), content(audio = true, output = " late") + content(turnComplete = true))
        assertTrue(tracker.playsTutorAudio)
    }

    @Test
    fun `a reply whose audio played is a barge-in`() {
        content(input = "Explain")
        content(audio = true, output = "Sure")
        tracker.onTutorAudioPlayed(tracker.tutorTurn)

        assertEquals(listOf(LiveEvent.UserSpeechStarted, LiveEvent.Interrupted), content(interrupted = true))
    }

    @Test
    fun `the tail of the previous reply playing does not make the new reply heard`() {
        content(input = "Hi")
        content(audio = true, output = "Hello.")
        val previous = tracker.tutorTurn
        content(turnComplete = true)
        content(input = "And")
        content(audio = true) // the next reply is queued behind the tail of the previous one
        tracker.onTutorAudioPlayed(previous)

        assertEquals(listOf(LiveEvent.UserSpeechStarted, LiveEvent.TutorReplyDropped), content(interrupted = true))
    }

    // ----- The tutor's turn ends when its audio played out, not at the server's turnComplete -----

    @Test
    fun `the turn ends when the queued audio played out`() {
        content(input = "Explain")
        content(audio = true, output = "A long answer.")

        assertEquals(emptyList<LiveEvent>(), content(turnComplete = true))
        assertEquals(listOf(LiveEvent.TutorTurnComplete), tracker.onPlaybackIdle())
        assertEquals(emptyList<LiveEvent>(), tracker.onPlaybackIdle())
    }

    @Test
    fun `audio that already played out ends the turn at turnComplete`() {
        content(audio = true, output = "Short.")
        tracker.onPlaybackIdle()

        assertEquals(listOf(LiveEvent.TutorTurnComplete), content(turnComplete = true))
    }

    @Test
    fun `a tap on the tail after turnComplete stops the tutor, the next reply plays as usual`() {
        content(input = "Explain")
        content(audio = true, output = "A long answer.")
        content(turnComplete = true)

        assertEquals(listOf(LiveEvent.Interrupted), tracker.onClientInterrupt())
        assertEquals(emptyList<LiveEvent>(), tracker.onPlaybackIdle())
        // The server's turn is over: nothing of the next reply is dropped.
        assertTrue(tracker.playsTutorAudio)
        assertEquals(
            listOf(LiveEvent.UserSpeechStarted, LiveEvent.InputTranscript("Ok"), LiveEvent.UserSpeechEnded, LiveEvent.OutputTranscript("Good."), LiveEvent.TutorTurnComplete),
            content(input = "Ok") + content(audio = true, output = "Good.") + content(turnComplete = true) + tracker.onPlaybackIdle(),
        )
    }

    @Test
    fun `a new reply arriving over the tail ends the previous turn first`() {
        content(audio = true, output = "First.")
        content(turnComplete = true)

        assertEquals(
            listOf(LiveEvent.TutorTurnComplete, LiveEvent.OutputTranscript("Second.")),
            content(audio = true, output = "Second."),
        )
    }

    @Test
    fun `talking over a heard tail is a barge-in`() {
        content(input = "Explain")
        content(audio = true, output = "A long answer.")
        tracker.onTutorAudioPlayed(tracker.tutorTurn)
        content(turnComplete = true)

        assertEquals(listOf(LiveEvent.UserSpeechStarted, LiveEvent.Interrupted), content(interrupted = true))
        assertEquals(emptyList<LiveEvent>(), tracker.onPlaybackIdle())
    }

    @Test
    fun `a tap still stops a reply that was not heard yet as a barge-in`() {
        content(audio = true, output = "Long")

        assertEquals(listOf(LiveEvent.Interrupted), tracker.onClientInterrupt())
    }
}

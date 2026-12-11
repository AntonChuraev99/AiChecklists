package com.antonchuraev.homesearchchecklist.core.voice.impl.live

import com.antonchuraev.homesearchchecklist.core.voice.api.LiveEvent
import com.antonchuraev.homesearchchecklist.core.voice.api.LiveEvent.InputTranscript
import com.antonchuraev.homesearchchecklist.core.voice.api.LiveEvent.Interrupted
import com.antonchuraev.homesearchchecklist.core.voice.api.LiveEvent.OutputTranscript
import com.antonchuraev.homesearchchecklist.core.voice.api.LiveEvent.TutorTurnComplete
import com.antonchuraev.homesearchchecklist.core.voice.api.LiveEvent.UserSpeechEnded
import com.antonchuraev.homesearchchecklist.core.voice.api.LiveEvent.UserSpeechStarted
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Turn boundaries of a Live session from raw server messages (FirebaseLiveAudioChannel). */
class LiveTurnTrackerTest {

    private val tracker = LiveTurnTracker()

    private fun content(
        audio: Boolean = false,
        interrupted: Boolean = false,
        turnComplete: Boolean = false,
        input: String? = null,
        output: String? = null,
    ): List<LiveEvent> = tracker.onServerContent(audio, interrupted, turnComplete, input, output)

    @Test
    fun `a plain exchange without voice activity messages gets its speech bounds from the transcripts`() {
        val events = content(input = "What is ") + content(input = "a vector?") +
            content(audio = true) + content(output = "A vector is") + content(audio = true, output = " an arrow.") +
            content(turnComplete = true)

        assertEquals(
            listOf(
                UserSpeechStarted,
                InputTranscript("What is "),
                InputTranscript("a vector?"),
                UserSpeechEnded,
                OutputTranscript("A vector is"),
                OutputTranscript(" an arrow."),
                TutorTurnComplete,
            ),
            events,
        )
    }

    @Test
    fun `server voice activity is not doubled by the transcripts`() {
        val events = tracker.onVoiceActivity(start = true) + content(input = "Hi") +
            tracker.onVoiceActivity(start = false) + content(audio = true, output = "Hello")

        assertEquals(listOf(UserSpeechStarted, InputTranscript("Hi"), UserSpeechEnded, OutputTranscript("Hello")), events)
    }

    @Test
    fun `an interrupted turn ends with Interrupted only and its late words are dropped`() {
        content(input = "Explain")
        content(audio = true, output = "Sure, first")

        val events = content(interrupted = true) + content(output = " we take") + content(turnComplete = true)

        assertEquals(listOf(UserSpeechStarted, Interrupted), events)
    }

    @Test
    fun `audio of an interrupted turn is not played and the next turn plays again`() {
        content(audio = true, output = "One")
        content(interrupted = true)
        assertFalse(tracker.playsTutorAudio)

        content(turnComplete = true)
        val next = content(input = "Stop") + content(audio = true, output = "Okay.") + content(turnComplete = true)

        assertTrue(tracker.playsTutorAudio)
        assertEquals(listOf(InputTranscript("Stop"), UserSpeechEnded, OutputTranscript("Okay."), TutorTurnComplete), next)
    }

    @Test
    fun `turnComplete without any tutor output emits nothing`() {
        assertEquals(emptyList<LiveEvent>(), content(turnComplete = true))
    }

    @Test
    fun `a repeated interrupted flag is reported once`() {
        content(audio = true)

        val events = content(interrupted = true) + content(interrupted = true)

        assertEquals(listOf(UserSpeechStarted, Interrupted), events)
    }

    @Test
    fun `interrupted after the tutor finished its turn is not a barge-in`() {
        content(input = "Hi")
        content(audio = true, output = "Hello there.", turnComplete = true)

        // The learner speaks again; the server cuts a generation that sent nothing yet.
        val events = content(input = "So") + content(interrupted = true)

        assertEquals(listOf(UserSpeechStarted, InputTranscript("So")), events)
    }

    @Test
    fun `interrupted before the tutor said anything is not a barge-in, its late words are dropped`() {
        val events = content(input = "Wait") + content(interrupted = true) + content(output = " never played") +
            content(turnComplete = true)

        assertEquals(listOf(UserSpeechStarted, InputTranscript("Wait")), events)
        // The next reply plays and ends as usual.
        assertTrue(tracker.playsTutorAudio)
        assertEquals(
            listOf(UserSpeechEnded, OutputTranscript("Yes?"), TutorTurnComplete),
            content(audio = true, output = "Yes?") + content(turnComplete = true),
        )
    }

    @Test
    fun `the last chunk carrying turnComplete closes the turn after its words`() {
        val events = content(audio = true, output = "Done.", turnComplete = true)

        assertEquals(listOf(OutputTranscript("Done."), TutorTurnComplete), events)
    }

    @Test
    fun `empty transcript pieces are ignored`() {
        assertEquals(emptyList<LiveEvent>(), content(input = "", output = ""))
    }
}

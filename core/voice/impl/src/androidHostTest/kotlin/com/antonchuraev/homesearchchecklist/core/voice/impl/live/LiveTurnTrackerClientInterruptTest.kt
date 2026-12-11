package com.antonchuraev.homesearchchecklist.core.voice.impl.live

import com.antonchuraev.homesearchchecklist.core.voice.api.LiveEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A tap that stops the tutor on the client ([LiveTurnTracker.onClientInterrupt], FirebaseLiveAudioChannel.interrupt). */
class LiveTurnTrackerClientInterruptTest {

    @Test
    fun `a tap ends the tutor turn once, the rest of the turn is dropped`() {
        val tracker = LiveTurnTracker()
        tracker.onServerContent(hasAudio = true, interrupted = false, turnComplete = false, input = null, output = "Long")

        assertEquals(listOf(LiveEvent.Interrupted), tracker.onClientInterrupt())
        assertFalse(tracker.playsTutorAudio)
        assertEquals(emptyList<LiveEvent>(), tracker.onClientInterrupt())
        // The model goes on with the turn on its side: its words and its turnComplete say nothing more.
        assertEquals(
            emptyList<LiveEvent>(),
            tracker.onServerContent(hasAudio = true, interrupted = false, turnComplete = false, input = null, output = " answer"),
        )
        assertEquals(emptyList<LiveEvent>(), tracker.onServerContent(hasAudio = false, interrupted = false, turnComplete = true, input = null, output = null))
        assertTrue(tracker.playsTutorAudio)
    }

    @Test
    fun `a tap without a tutor turn does nothing`() {
        assertEquals(emptyList<LiveEvent>(), LiveTurnTracker().onClientInterrupt())
    }
}

package com.antonchuraev.homesearchchecklist.core.voice.impl.live

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * The tutor's voice after a tap (Pixel 9, 2026-11-23: after a tap on the orb the next replies were silent and their
 * turns never ended until another tap). The writer of the playback is blocked in a full sink when the tap comes; the
 * sink must play again so that write returns, else nothing plays and the playback never goes idle.
 */
class LivePlaybackTest {

    /**
     * An `AudioTrack` in stream mode as the device showed it: a write blocks while the buffer is full and only playback
     * frees it. A paused track frees nothing, and its flush gives the space back only once it plays again (the blocked
     * writer stayed in `obtainBuffer ... 'Try again' (recheck)` after pause + flush).
     */
    private class DeviceLikeTrack(private val capacity: Int) : PcmSink {
        private val lock = Object()
        private var buffered = 0
        private var flushPending = false

        @Volatile override var playing = false
            private set

        @Volatile var writerBlocked = false
            private set

        @Volatile var closed = false

        override fun play() = synchronized(lock) { playing = true }

        override fun pause() = synchronized(lock) { playing = false }

        override fun flush() = synchronized(lock) { if (!playing) flushPending = true }

        override fun write(pcm: ByteArray, offset: Int, size: Int): Int = synchronized(lock) {
            var left = size
            while (left > 0 && !closed) {
                val room = capacity - buffered
                if (room == 0) {
                    writerBlocked = true
                    lock.wait(WAIT_MS)
                    continue
                }
                val step = minOf(room, left)
                buffered += step
                left -= step
            }
            writerBlocked = false
            size - left
        }

        /** The speaker takes everything buffered — only while playing. */
        fun consume() = synchronized(lock) {
            if (!playing) return@synchronized
            flushPending = false
            buffered = 0
            lock.notifyAll()
        }

        fun close() = synchronized(lock) {
            closed = true
            lock.notifyAll()
        }
    }

    private val track = DeviceLikeTrack(capacity = 2 * FRAME)
    private val playback = LivePlayback(track, FRAME)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val idles = AtomicInteger(0)
    private val secondTurnPlayed = CountDownLatch(1)

    @Volatile private var speakerOn = false
    private var speaker: Thread? = null
    private var player: Job? = null

    @After
    fun tearDown() {
        speakerOn = false
        track.close()
        scope.cancel()
        speaker?.join(TIMEOUT_MS)
    }

    private fun startPlayer() {
        player = scope.launch {
            playback.play(
                onLevel = {},
                onChunkPlayed = { turn -> if (turn == 2) secondTurnPlayed.countDown() },
                onIdle = { idles.incrementAndGet() },
            )
        }
    }

    private fun startSpeaker() {
        speakerOn = true
        speaker = thread {
            while (speakerOn) {
                track.consume()
                Thread.sleep(WAIT_MS)
            }
        }
    }

    private fun awaitTrue(condition: () -> Boolean): Boolean {
        val deadline = System.currentTimeMillis() + TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return true
            Thread.sleep(WAIT_MS)
        }
        return condition()
    }

    @Test
    fun `a tap while the writer is blocked in a full track lets the next reply play and go idle`() {
        startPlayer()
        // A long reply is queued; the track fills up and the writer blocks (the speaker is not taking it yet).
        playback.enqueue(ByteArray(FRAME * 10), turn = 1)
        assertTrue("the writer never blocked", awaitTrue { track.writerBlocked })

        playback.interrupt() // the tap
        val idleBefore = idles.get()
        playback.enqueue(ByteArray(FRAME), turn = 2) // the next reply
        startSpeaker()

        assertTrue("the next reply never played", secondTurnPlayed.await(TIMEOUT_MS, TimeUnit.MILLISECONDS))
        assertTrue("the playback never went idle after it", awaitTrue { idles.get() > idleBefore })
    }

    @Test
    fun `a tap before anything played does not start the track`() {
        startPlayer()
        assertTrue(awaitTrue { idles.get() > 0 })

        playback.interrupt()

        assertFalse(track.playing)
    }

    private companion object {
        const val FRAME = 960
        const val WAIT_MS = 5L
        const val TIMEOUT_MS = 2_000L
    }
}

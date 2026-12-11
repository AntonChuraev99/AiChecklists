package com.antonchuraev.homesearchchecklist.core.voice.impl.live

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import java.util.concurrent.atomic.AtomicInteger

/**
 * Where [LivePlayback] writes: an `AudioTrack` in `MODE_STREAM` on the device, a fake in tests. The platform's
 * semantics the playback relies on: [write] blocks while the buffer is full and only playback frees it — a paused
 * sink frees nothing, and [flush] of a paused sink does not reliably wake a writer already blocked (AiTeacher, Pixel 9,
 * 2026-11-23: `releaseBuffer: dropped wake`, the writer stuck in `obtainBuffer ... 'Try again' (recheck)`).
 */
internal interface PcmSink {
    val playing: Boolean

    fun play()

    fun pause()

    fun flush()

    /** Blocking write of [size] bytes of [pcm] from [offset]; the bytes written, negative on an error. */
    fun write(pcm: ByteArray, offset: Int, size: Int): Int
}

/**
 * The model's voice of one Live connection (port of AiTeacher `data/voice/LivePlayback.kt`): a queue of PCM chunks
 * played in [frameBytes] frames on one thread ([play]), cut by [interrupt] from any other thread.
 */
internal class LivePlayback(private val sink: PcmSink, private val frameBytes: Int) {
    private val queue = Channel<Chunk>(Channel.UNLIMITED)

    /** Bumped by [interrupt]: chunks of an older epoch are not played. */
    @Volatile private var epoch = 0

    /** Chunks waiting in the queue (not the one playing). */
    private val queued = AtomicInteger(0)

    /** Something waits in the queue; read under the owner's lock together with [enqueue]. */
    val hasQueued: Boolean get() = queued.get() > 0

    /** [turn] — the model turn of [pcm] ([LiveTurnTracker.tutorTurn]), reported back when it starts playing. */
    fun enqueue(pcm: ByteArray, turn: Int) {
        if (pcm.isEmpty()) return
        // Counted before it is in the queue: a chunk in the queue is never missed by [hasQueued].
        queued.incrementAndGet()
        if (queue.trySend(Chunk(epoch, turn, pcm)).isFailure) queued.decrementAndGet()
    }

    /**
     * Drops what is queued and what the sink still holds, and leaves the sink playing (empty). The writer may be
     * blocked in [PcmSink.write] right now: a sink left paused would never free its buffer, the writer would never
     * return and nothing would play again. Playing again lets that write finish — at most one frame of the cut voice —
     * and the writer then sees the new epoch.
     */
    fun interrupt() {
        epoch++
        do {
            val drained = queue.tryReceive()
            if (drained.isSuccess) queued.decrementAndGet()
        } while (drained.isSuccess)
        val wasPlaying = sink.playing
        sink.pause()
        sink.flush()
        if (wasPlaying) sink.play()
    }

    /**
     * Plays the queue, reporting the level of each frame (`0` while the queue is empty), the turn of every chunk once
     * its first frame went into the sink, and [onIdle] each time the queue ran out.
     */
    suspend fun play(onLevel: (Float) -> Unit, onChunkPlayed: (turn: Int) -> Unit, onIdle: () -> Unit) {
        while (currentCoroutineContext().isActive) {
            val chunk = queue.tryReceive().getOrNull() ?: run {
                onLevel(0f)
                onIdle()
                queue.receive()
            }
            queued.decrementAndGet()
            var offset = 0
            while (offset < chunk.pcm.size && chunk.epoch == epoch && currentCoroutineContext().isActive) {
                val size = minOf(frameBytes, chunk.pcm.size - offset)
                if (!sink.playing) sink.play()
                onLevel(pcm16Level(chunk.pcm, size, offset))
                val written = sink.write(chunk.pcm, offset, size)
                check(written >= 0) { "AudioTrack.write $written" }
                if (offset == 0 && written > 0 && chunk.epoch == epoch) onChunkPlayed(chunk.turn)
                offset += size
            }
        }
    }

    fun close() {
        queue.close()
    }

    private class Chunk(val epoch: Int, val turn: Int, val pcm: ByteArray)
}

package com.antonchuraev.homesearchchecklist.core.voice.impl.live

import com.antonchuraev.homesearchchecklist.core.voice.impl.EnergyVad
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** RMS level of little-endian PCM16 [length] bytes from [offset] as `0..1` (-60 dBFS and below -> 0), like the TTS orb. */
internal fun pcm16Level(pcm: ByteArray, length: Int, offset: Int = 0): Float {
    val samples = length / 2
    if (samples <= 0) return 0f
    val shorts = ShortArray(samples)
    ByteBuffer.wrap(pcm, offset, samples * 2).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
    return dbfsToLevel(EnergyVad.dbfs(shorts))
}

/** [db] dBFS on the `0..1` scale of [pcm16Level]. */
internal fun dbfsToLevel(db: Float): Float = ((db - LEVEL_FLOOR_DBFS) / -LEVEL_FLOOR_DBFS).coerceIn(0f, 1f)

private const val LEVEL_FLOOR_DBFS = -60f

/**
 * Silence that ends the user's turn for the server VAD of the call (`silenceDurationMs` of the session config): the
 * model never answers sooner after the user went quiet.
 */
internal const val LIVE_VAD_SILENCE_MS = 500

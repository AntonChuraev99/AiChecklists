package com.antonchuraev.homesearchchecklist.core.voice.impl.live

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Orb level of raw Live PCM16 (little-endian) frames. */
class Pcm16LevelTest {

    private fun pcm(vararg samples: Int): ByteArray = ByteArray(samples.size * 2).also { bytes ->
        samples.forEachIndexed { i, s ->
            bytes[2 * i] = (s and 0xFF).toByte()
            bytes[2 * i + 1] = (s shr 8 and 0xFF).toByte()
        }
    }

    @Test
    fun `silence and an empty frame are zero`() {
        assertEquals(0f, pcm16Level(pcm(0, 0, 0, 0), 8), 0f)
        assertEquals(0f, pcm16Level(ByteArray(0), 0), 0f)
    }

    @Test
    fun `full scale is one`() {
        assertEquals(1f, pcm16Level(pcm(32767, -32767, 32767, -32767), 8), 0.001f)
    }

    @Test
    fun `samples are read little-endian`() {
        // 0x0100 = 256 (-42 dBFS) -> about 0.3; read big-endian it would be 1 (-90 dBFS) -> 0.
        val level = pcm16Level(pcm(256, 256, 256, 256), 8)
        assertTrue("level $level", level in 0.25f..0.35f)
    }

    @Test
    fun `only the frame at the offset counts`() {
        val bytes = pcm(32767, 32767, 0, 0)
        assertEquals(0f, pcm16Level(bytes, length = 4, offset = 4), 0f)
        assertEquals(1f, pcm16Level(bytes, length = 4, offset = 0), 0.001f)
    }
}

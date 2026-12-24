package com.antonchuraev.homesearchchecklist.desingsystem.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals

class DeskTileTokensTest {

    private fun Color.rgb(): Triple<Int, Int, Int> =
        Triple((red * 255).roundToInt(), (green * 255).roundToInt(), (blue * 255).roundToInt())

    /** The canvas formula: `round(255 + (c − 255)·0.16)` per channel, on white. */
    private fun canvasTint(hex: Long): Triple<Int, Int, Int> {
        fun f(c: Int) = (255 + (c - 255) * 0.16).roundToInt()
        val n = hex.toInt() and 0xFFFFFF
        return Triple(f(n shr 16 and 255), f(n shr 8 and 255), f(n and 255))
    }

    @Test
    fun tintMatchesTheApprovedCanvasForEveryAccent() {
        val inks = mapOf(
            AppAccent.Blue to 0x1565C0L,
            AppAccent.Peach to 0xE8833AL,
            AppAccent.Green to 0x2E9E5BL,
            AppAccent.Lilac to 0x7E5BD0L,
            AppAccent.Pink to 0xD24B7EL,
            AppAccent.Amber to 0xD9A21EL,
        )
        inks.forEach { (accent, hex) ->
            assertEquals(canvasTint(hex), AppDeskColors.lightAccent(accent).tint.rgb(), "tint of $accent")
        }
    }

    @Test
    fun mixFollowsTheShare() {
        assertEquals(Triple(255, 255, 255), AppDeskColors.mix(Color.White, Color.Black, 0f).rgb())
        assertEquals(Triple(0, 0, 0), AppDeskColors.mix(Color.White, Color.Black, 1f).rgb())
        assertEquals(Triple(128, 128, 128), AppDeskColors.mix(Color.White, Color.Black, 0.5f).rgb())
    }

    @Test
    fun aListKeepsTheHueOfItsAvatar() {
        listOf(0L, 1L, 5L, 6L, -7L, 1_234_567_890_123L, Long.MIN_VALUE).forEach { id ->
            assertEquals(GistiColors.paletteIndex(id, 6), AppDeskColors.accentFor(id).ordinal, "id $id")
        }
        // Order pinned to the avatar palette: index 1 is blue there, so it is blue here.
        assertEquals(AppAccent.Blue, AppDeskColors.accentFor(1L))
        assertEquals(AppAccent.Green, AppDeskColors.accentFor(6L))
    }
}

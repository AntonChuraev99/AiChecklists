package com.antonchuraev.homesearchchecklist.desingsystem

import com.antonchuraev.homesearchchecklist.desingsystem.components.segmentFill
import com.antonchuraev.homesearchchecklist.desingsystem.components.segmentWidth
import com.antonchuraev.homesearchchecklist.desingsystem.emoji.lastEmoji
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiColors
import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class ProjectLookTest {

    @Test
    fun chosenColorWinsOverTheId() {
        assertEquals(GistiColors.projectSolid(4L), GistiColors.projectSolid(checklistId = 1L, colorIndex = 4))
        assertNotEquals(GistiColors.projectSolid(1L), GistiColors.projectSolid(checklistId = 1L, colorIndex = 4))
    }

    @Test
    fun noChoiceFallsBackToTheId() {
        assertEquals(GistiColors.projectSolid(9L), GistiColors.projectSolid(checklistId = 9L, colorIndex = null))
    }

    @Test
    fun anIndexOutsideThePaletteWraps() {
        assertEquals(1, GistiColors.projectColorIndex(0L, GistiColors.ProjectColorCount + 1))
        assertEquals(GistiColors.ProjectColorCount - 1, GistiColors.projectColorIndex(0L, -1))
    }

    /** Today's automatic colours, by value: two new hues must not recolour anybody's project. */
    @Test
    fun automaticColoursStayOnTheSixOriginalHues() {
        val original = listOf(
            0xFF14663A, 0xFF0B4F9E, 0xFF9A3F0B, 0xFF54309C, 0xFFA3224F, 0xFF6B4A00,
        ).map { Color(it) }
        (0L..11L).forEach { id ->
            assertEquals(original[(id % 6).toInt()], GistiColors.projectSolid(id), "id $id")
            assertEquals(original[(id % 6).toInt()], GistiColors.projectSolid(id, colorIndex = null), "id $id")
        }
        assertEquals(Color(0xFF0B5C63), GistiColors.projectSolid(0L, colorIndex = 6))
        assertEquals(Color(0xFF46515C), GistiColors.projectSolid(0L, colorIndex = 7))
    }

    @Test
    fun lastEmojiKeepsWholeGraphemes() {
        val family = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67"
        val runnerDarkSkin = "\uD83C\uDFC3\uD83C\uDFFF"
        val flag = "\uD83C\uDDF5\uD83C\uDDF9"
        val plane = "\u2708\uFE0F"
        assertEquals(family, lastEmoji(family))
        assertEquals(runnerDarkSkin, lastEmoji("run " + runnerDarkSkin))
        assertEquals(flag, lastEmoji("\uD83C\uDDEE\uD83C\uDDF3" + flag))
        assertEquals(plane, lastEmoji(family + plane + " trip"))
        assertEquals("1\uFE0F\u20E3", lastEmoji("1\uFE0F\u20E3"))
    }

    @Test
    fun textWithoutAnEmojiGivesNothing() {
        assertNull(lastEmoji(""))
        assertNull(lastEmoji("Trip 2026 #1, ok?"))
        assertNull(lastEmoji("Поездка привет नमस्ते"))
        assertNull(lastEmoji("\uD83C\uDDF5"))
    }

    @Test
    fun segmentsUntilTheyGetTooNarrowThenSolid() {
        // 7 segments and 6 gaps of 4 in 304: 40 each.
        assertEquals(40f, segmentWidth(total = 7, width = 304f, gap = 4f, minWidth = 10f))
        assertEquals(10f, segmentWidth(total = 2, width = 24f, gap = 4f, minWidth = 10f))
        assertNull(segmentWidth(total = 30, width = 304f, gap = 4f, minWidth = 10f))
        assertNull(segmentWidth(total = 0, width = 304f, gap = 4f, minWidth = 10f))
    }

    @Test
    fun segmentFillFollowsTheAnimatedCount() {
        assertEquals(1f, segmentFill(index = 0, done = 1.5f))
        assertEquals(0.5f, segmentFill(index = 1, done = 1.5f))
        assertEquals(0f, segmentFill(index = 2, done = 1.5f))
    }
}

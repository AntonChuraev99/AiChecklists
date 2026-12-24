package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDayMark
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskMarkState
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The marks on the day's arc: never on the sun, never on each other, never off the arc. */
class DeskMarkSpotsTest {

    private fun mark(hour: Float, state: DeskMarkState = DeskMarkState.Open) = DeskDayMark((hour * MillisPerHour).toLong(), state)

    /** An arc 84dp long, as on the smallest widget: a mark is 1.8 hours wide, an overdue one 2.8, the sun 3. */
    private fun spots(sunHour: Float, vararg marks: DeskDayMark) = deskMarkSpots(
        marks = marks.toList(),
        hourOf = { ((it.atMillis ?: 0L) / MillisPerHour).coerceIn(7f, 22f) },
        sunHour = sunHour,
        sunHalf = SUN_HALF,
        halfOf = ::half,
        hourPerPx = HOUR_PER_PX,
    )

    private fun half(mark: DeskDayMark) = if (mark.state == DeskMarkState.Overdue) 7.75f else 5f

    @Test
    fun withRoom_everyMarkStandsAtItsHour() {
        val spots = spots(13f, mark(9f, DeskMarkState.Done), mark(16f), mark(19f))
        assertEquals(listOf(9f, 16f, 19f), spots.map { it.first })
    }

    @Test
    fun marksOfTheLateEveningStandInARowBeforeItsEnd() {
        val spots = spots(12f, mark(21f), mark(21.5f), mark(22f))
        assertEquals(22f, spots.last().first)
        assertEquals(3, spots.size)
        assertApart(12f, spots)
    }

    @Test
    fun aMarkWithNoRoomBesideTheSunIsLeftOut() {
        assertEquals(emptyList(), spots(21.5f, mark(21.75f)))
        assertEquals(emptyList(), spots(8f, mark(-12f, DeskMarkState.Overdue)))
    }

    @Test
    fun theNearestStay_andBehindTheSunTheOverdueBeforeTheDone() {
        val ahead = (0 until 9).map { mark(14f + it) }
        val kept = spots(13f, *ahead.toTypedArray()).map { it.second }
        assertTrue(kept.isNotEmpty() && kept.size < ahead.size)
        assertEquals(ahead.take(kept.size), kept)

        val late = mark(7f, DeskMarkState.Overdue)
        val behind = spots(11.5f, late, mark(9f, DeskMarkState.Done), mark(10f, DeskMarkState.Done), mark(11f, DeskMarkState.Done)).map { it.second }
        assertEquals(listOf(late), behind)
    }

    @Test
    fun neverOnTheSunOrOnEachOther_atAnyHour() {
        val day = (-3..3).map { mark(it * 5f, DeskMarkState.Overdue) } + (0..12).map { mark(8f + it * 1.1f, if (it % 3 == 0) DeskMarkState.Done else DeskMarkState.Open) }
        for (step in 0..60) (7f + step * 0.25f).let { sun -> assertApart(sun, spots(sun, *day.toTypedArray())) }
        // The same mark twice is two tasks at one time.
        assertEquals(2, spots(13f, mark(18f), mark(18f)).size)
    }

    private fun assertApart(sunHour: Float, spots: List<Pair<Float, DeskDayMark>>) {
        val row = spots.sortedBy { it.first }
        row.forEach { (hour, mark) ->
            assertTrue(hour in 6.999f..22.001f, "$hour is off the arc, sun $sunHour")
            assertTrue(abs(hour - sunHour) >= (SUN_HALF + half(mark)) * HOUR_PER_PX - 0.001f, "$hour is on the sun at $sunHour")
        }
        row.zipWithNext().forEach { (a, b) ->
            assertTrue(b.first - a.first >= (half(a.second) + half(b.second)) * HOUR_PER_PX - 0.001f, "${a.first} and ${b.first} touch, sun $sunHour")
        }
    }

    private companion object {
        const val SUN_HALF = 8.5f
        const val HOUR_PER_PX = 15f / 84f
    }
}

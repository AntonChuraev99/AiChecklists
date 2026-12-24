package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.compose.ui.geometry.Offset
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDayMark
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHeroDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskMarkState
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DeskSkyTest {

    // ─── The step ───────────────────────────────────────────────────────────

    @Test
    fun step_turnsAtSeven_eighteen_twentyTwo() {
        assertEquals(
            listOf(DeskSky.Night, DeskSky.Day, DeskSky.Day, DeskSky.Evening, DeskSky.Evening, DeskSky.Night, DeskSky.Night),
            listOf(6, 7, 17, 18, 21, 22, 0).map(::deskSkyStep),
        )
    }

    @Test
    fun step_tomorrowOnTheTile_isNightAtOnce() {
        assertEquals(DeskSky.Night, deskSkyStep(20, DeskHeroDay.Tomorrow))
        assertEquals(DeskSky.Evening, deskSkyStep(20, DeskHeroDay.Today))
    }

    // ─── The moon ───────────────────────────────────────────────────────────

    @Test
    fun phase_knownNewMoonsAndFullMoons() {
        fun offBy(date: LocalDate, phase: Float) = abs(deskMoonPhase(date) - phase).let { minOf(it, 1f - it) }
        // The mean month strays from the true moon by up to about 14 hours: 0.02, and half a day of the date itself.
        listOf(LocalDate(2000, 1, 6), LocalDate(2017, 8, 21), LocalDate(2024, 4, 8), LocalDate(2026, 8, 12)).forEach {
            assertTrue(offBy(it, 0f) < 0.04f, "new moon $it: ${deskMoonPhase(it)}")
        }
        listOf(LocalDate(2000, 1, 21), LocalDate(2018, 7, 27), LocalDate(2025, 3, 14), LocalDate(2026, 3, 3)).forEach {
            assertTrue(offBy(it, 0.5f) < 0.04f, "full moon $it: ${deskMoonPhase(it)}")
        }
        assertEquals(0.44f, deskMoonPhase(LocalDate(2026, 12, 22)), 0.01f)
    }

    @Test
    fun light_onTheRightWhileItGrows_mirroredInTheSouth() {
        val growing = deskMoonLit(0.25f, southern = false)
        assertEquals(0f, growing.start, 0.001f)
        assertEquals(1f, growing.endInclusive)
        val south = deskMoonLit(0.25f, southern = true)
        assertEquals(-1f, south.start)
        assertEquals(0f, south.endInclusive, 0.001f)
        val waning = deskMoonLit(0.75f, southern = false)
        assertEquals(-1f, waning.start)
        assertEquals(0f, waning.endInclusive, 0.001f)
    }

    @Test
    fun light_noneAtNewMoon_wholeDiscAtFull() {
        listOf(0f, 0.9999f).forEach { p -> deskMoonLit(p, false).let { assertEquals(0f, it.endInclusive - it.start, 0.001f) } }
        listOf(0.4999f, 0.5f).forEach { p -> deskMoonLit(p, false).let { assertEquals(2f, it.endInclusive - it.start, 0.001f) } }
    }

    @Test
    fun hemisphere_byTheZonesName() {
        listOf("Australia/Sydney", "America/Sao_Paulo", "Africa/Johannesburg", "Pacific/Auckland").forEach { assertTrue(deskIsSouthern(TimeZone.of(it)), it) }
        listOf("Europe/Moscow", "Asia/Kolkata", "America/New_York", "UTC").forEach { assertFalse(deskIsSouthern(TimeZone.of(it)), it) }
    }

    // ─── What the night shows ───────────────────────────────────────────────

    private fun at(day: Int, hour: Int, minute: Int = 0) = LocalDateTime(2026, 12, day, hour, minute).toInstant(TimeZone.UTC).toEpochMilliseconds()
    private fun open(millis: Long?) = DeskDayMark(millis, DeskMarkState.Open)
    private fun night(hero: DeskHeroDay, marks: List<DeskDayMark>, tomorrow: List<DeskDayMark>, now: Long) = deskNight(hero, marks, tomorrow, now, TimeZone.UTC)

    @Test
    fun beforeMidnight_todaysOpenIsARing_tomorrowsAreStars_exceptThoseBeforeMorning() {
        val pills = open(at(22, 23, 45))
        val early = open(at(23, 6, 30))
        val n = night(DeskHeroDay.Today, listOf(DeskDayMark(at(22, 9), DeskMarkState.Done), pills), listOf(early, open(at(23, 7)), open(at(23, 13)), open(null)), at(22, 22, 35))
        assertEquals(listOf(pills, early), n.rings)
        assertEquals(3, n.stars)
        assertEquals(at(22, 22) to at(23, 7), n.fromMillis to n.toMillis)
    }

    @Test
    fun afterMidnight_theComingDayIsToday_tomorrowWaits() {
        val early = open(at(23, 6, 30))
        val late = DeskDayMark(at(22, 20), DeskMarkState.Overdue)
        val n = night(DeskHeroDay.Today, listOf(late, early, open(at(23, 9)), open(null)), listOf(open(at(24, 9))), at(23, 4))
        assertEquals(listOf(late, early), n.rings)
        assertEquals(2, n.stars)
        assertEquals(at(22, 22) to at(23, 7), n.fromMillis to n.toMillis)
    }

    @Test
    fun tomorrowOnTheTile_eachThingOnce() {
        val marks = listOf(open(at(23, 6)), open(at(23, 9)), open(at(23, 13)))
        val n = night(DeskHeroDay.Tomorrow, marks, marks, at(22, 20, 12))
        assertEquals(1 to 2, n.rings.size to n.stars)
    }

    // ─── The stars' places ──────────────────────────────────────────────────

    private class Sky(val width: Float, height: Float, val small: Boolean) {
        val disc = if (small) 7f else 8.5f
        val base = height - 3f
        val side = disc + 3f
        fun at(f: Float) = Offset(side + (width - 2 * side) * f, base - (base - disc - 4f) * sin(PI.toFloat() * f))
        val path = List(41) { at(it / 40f) }
        val radius = { i: Int -> (if (i == 0) 2.75f else 2f) * if (small) 1f else 1.3f }
        fun stars(count: Int, moon: Offset, rings: List<DeskSkyDisc> = emptyList()) =
            deskStarSpots(count, width, base, DeskSkyDisc(moon, disc), rings, path, radius)
    }

    @Test
    fun stars_touchNeitherTheMoonNorARingNorThePath_wheneverTheMoonIs() {
        listOf(Sky(112f, 42f, true), Sky(72f, 42f, true), Sky(190f, 42f, true), Sky(104f, 62f, false), Sky(242f, 94f, false)).forEach { sky ->
            for (step in 0..20) {
                val moon = sky.at(step / 20f)
                val rings = listOf(sky.at((step / 20f + 0.3f) % 1f), sky.at((step / 20f + 0.6f) % 1f)).map { DeskSkyDisc(it, 6.25f) }
                val stars = sky.stars(9, moon, rings)
                stars.forEachIndexed { i, s ->
                    val r = sky.radius(i)
                    fun gap(p: Offset) = hypot(s.x - p.x, s.y - p.y) - r
                    assertTrue(gap(moon) > sky.disc + 2f, "moon")
                    assertTrue(rings.all { gap(it.at) > it.radius }, "ring")
                    assertTrue(sky.path.all { gap(it) > 1f }, "path")
                    assertTrue(s.x >= r && s.x <= sky.width - r && s.y >= r && s.y + r < sky.base - 1f, "inside the sky")
                    stars.drop(i + 1).forEach { assertTrue(gap(it) > r, "another star") }
                }
            }
        }
    }

    @Test
    fun stars_oneEach_sevenAtMost_fourInANarrowArc() {
        val wide = Sky(112f, 42f, true)
        assertEquals(listOf(0, 1, 3, 7, 7), listOf(0, 1, 3, 7, 30).map { wide.stars(it, wide.at(0.67f)).size })
        val narrow = Sky(72f, 42f, true)
        assertEquals(listOf(3, 4, 4), listOf(3, 4, 30).map { narrow.stars(it, narrow.at(0.06f)).size })
    }
}

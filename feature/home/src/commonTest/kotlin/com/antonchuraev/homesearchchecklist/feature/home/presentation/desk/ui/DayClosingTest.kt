package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDayMark
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHeroDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskMarkState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** When the Today tile plays the closing of the day. */
class DayClosingTest {

    private fun day(done: Int, left: Int, hero: DeskHeroDay = DeskHeroDay.Today, overdue: Int = 0) =
        DeskTileData.Today(hero, done, done + left, emptyList(), 0, null, false, leftCount = left, overdueCount = overdue)

    @Test
    fun theLastTickPlays_onlyThen() {
        val watch = DayWatch()
        assertNull(watch.next(day(3, 2), true), "first sight")
        assertNull(watch.next(day(4, 1), true), "one is left")
        assertNotNull(watch.next(day(5, 0), true))
    }

    @Test
    fun aClosedDayFirstSeen_aDeletedLastTask_andADayAlreadyPlayed_doNot() {
        assertNull(DayWatch().next(day(5, 0), true))
        assertNull(DayWatch().apply { next(day(4, 1), true) }.next(day(4, 0), true), "deleted, not ticked")
        assertNull(DayWatch().apply { next(day(4, 1), true) }.next(day(5, 0), false), "once a day")
        assertNull(DayWatch().apply { next(day(4, 1, overdue = 1), true) }.next(day(5, 1, overdue = 1), true), "still overdue")
    }

    @Test
    fun runningOn_whileTheDayStaysClosed_stoppedByAnUndo() {
        val watch = DayWatch()
        watch.next(day(4, 1), true)
        val closing = assertNotNull(watch.next(day(5, 0), true))
        assertSame(closing, watch.next(day(2, 2, DeskHeroDay.Tomorrow), true), "the evening switches to tomorrow")
        assertTrue(closing.playing)
        watch.next(day(4, 1), true)
        assertEquals(false, closing.playing)
    }

    @Test
    fun whileTomorrowWaits_theTileShowsTheDayAllDone() {
        val before = day(4, 1).copy(dayMarks = listOf(DeskDayMark(10, DeskMarkState.Done), DeskDayMark(90, DeskMarkState.Open)))
        val shown = DayClosing(before).closedDay(day(5, 2, DeskHeroDay.Tomorrow), nowMillis = 50)
        assertTrue(shown.isClosed())
        assertEquals(listOf(DeskDayMark(10, DeskMarkState.Done), DeskDayMark(50, DeskMarkState.Done)), shown.dayMarks)
    }
}

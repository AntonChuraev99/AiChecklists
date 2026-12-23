package com.antonchuraev.homesearchchecklist.feature.home.presentation.hints

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What counts as opening the app (DESIGN_SPEC home-hints-2026-12-23 §3.1, §3.3). */
class HomeLaunchSessionTest {

    private var now = 0L
    private val session = HomeLaunchSession { now }
    private val visit get() = session.visit.value

    private fun away(minutes: Long) {
        session.onBackground()
        now += minutes * 60_000
    }

    @Test
    fun awayForHalfAnHour_isANewVisit_lessIsTheSame() {
        session.onForeground()
        session.onUserTouch()
        session.onHintSpent()
        away(29)
        session.onForeground()
        assertEquals(HomeVisit(index = 0, touched = true, hintSpent = true), visit)
        away(30)
        session.onForeground()
        assertEquals(HomeVisit(index = 1), visit)
    }

    @Test
    fun coldStartFromOutside_marksThisVisit() {
        session.onExternalLaunch()
        session.onForeground()
        assertTrue(visit.external)
    }

    @Test
    fun returnFromOutside_marksTheVisitItOpens_whicheverComesFirst() {
        session.onForeground()
        away(60)
        session.onExternalLaunch()
        assertFalse(visit.external, "the visit left behind was the user's own")
        session.onForeground()
        assertEquals(HomeVisit(index = 1, external = true), visit)

        away(60)
        session.onForeground()
        assertFalse(visit.external, "the mark does not carry over")
        session.onExternalLaunch()
        assertTrue(visit.external)
    }

    @Test
    fun accessibilityFocus_theFirstIsTheSystems() {
        session.onForeground()
        session.onAccessibilityFocus()
        assertFalse(visit.touched)
        session.onAccessibilityFocus()
        assertTrue(visit.touched)
    }
}

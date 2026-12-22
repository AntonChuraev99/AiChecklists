package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHeroDay
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DeskSunRestAtTest {

    @Test
    fun todaysSunStandsAtTheHour_tomorrowsHasJustRisen() {
        assertNull(deskSunRestAt(DeskHeroDay.Today))
        assertEquals(7.2f, deskSunRestAt(DeskHeroDay.Tomorrow))
    }
}

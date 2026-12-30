package com.antonchuraev.homesearchchecklist.feature.home.presentation.projects

import kotlin.test.Test
import kotlin.test.assertEquals

class ProjectLetterTest {

    @Test
    fun theFirstLetterOrDigit_inCapitals_orNothing() {
        assertEquals("W", projectLetter("work"))
        assertEquals("Д", projectLetter("  дом"))
        assertEquals("2", projectLetter("#2026 plans"))
        assertEquals("", projectLetter("\uD83D\uDED2 !"))
    }
}

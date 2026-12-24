package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.fitDateForm
import kotlin.test.Test
import kotlin.test.assertEquals

/** Which form of the date the Home header's first row shows: the longest that fits, whole. */
class HomeDateFormTest {

    private val forms = listOf(300, 210, 120)

    @Test
    fun picksTheLongestFormThatFits() {
        assertEquals(0, fitDateForm(forms, available = 400))
        assertEquals(0, fitDateForm(forms, available = 300))
        assertEquals(1, fitDateForm(forms, available = 299))
        assertEquals(2, fitDateForm(forms, available = 209))
        assertEquals(2, fitDateForm(forms, available = 120))
    }

    @Test
    fun noneFits_theDateLeavesTheRow() {
        assertEquals(-1, fitDateForm(forms, available = 119))
        assertEquals(-1, fitDateForm(forms, available = 0))
    }
}

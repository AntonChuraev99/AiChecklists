package com.antonchuraev.homesearchchecklist

import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiQuickAction
import kotlin.test.Test
import kotlin.test.assertEquals

class QuickActionKeyboardTest {

    @Test
    fun keyboardOnlyForTheActionsThatLeaveASentenceToFinish() {
        assertEquals(
            setOf(GistiQuickAction.CREATE_WITH_AI, GistiQuickAction.LINK, GistiQuickAction.REMIND),
            GistiQuickAction.entries.filter { it.leavesSentenceOpen() }.toSet(),
        )
    }
}

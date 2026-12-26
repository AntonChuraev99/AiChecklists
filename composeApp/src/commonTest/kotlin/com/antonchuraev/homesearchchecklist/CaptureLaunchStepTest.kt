package com.antonchuraev.homesearchchecklist

import com.antonchuraev.homesearchchecklist.core.navigation.api.ShellLaunch
import kotlin.test.Test
import kotlin.test.assertEquals

/** [captureLaunchStep]: a text left on the first screen is never dropped, a field that opens by itself never waits. */
class CaptureLaunchStepTest {

    private val withText = ShellLaunch.OpenCapture("Call mum", due = "none")
    private val byItself = ShellLaunch.OpenCapture(overDesk = true)

    @Test
    fun overTheInbox_opens() {
        assertEquals(CaptureLaunchStep.Open, captureLaunchStep(withText, showV2Shell = true, onInbox = true))
        assertEquals(CaptureLaunchStep.Open, captureLaunchStep(byItself, showV2Shell = true, onInbox = true))
    }

    @Test
    fun anotherScreenIsOpen_textWaits_emptyFieldStaysClosed() {
        assertEquals(CaptureLaunchStep.Wait, captureLaunchStep(withText, showV2Shell = true, onInbox = false))
        assertEquals(CaptureLaunchStep.Drop, captureLaunchStep(byItself, showV2Shell = true, onInbox = false))
    }

    @Test
    fun classicShell_textGoesToTheChatField_emptyFieldIsNotOpened() {
        assertEquals(CaptureLaunchStep.ToChat, captureLaunchStep(withText, showV2Shell = false, onInbox = false))
        assertEquals(CaptureLaunchStep.Drop, captureLaunchStep(byItself, showV2Shell = false, onInbox = false))
    }
}

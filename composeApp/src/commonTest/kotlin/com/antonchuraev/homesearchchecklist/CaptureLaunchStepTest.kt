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

    /** The chat and the call are drawn over the Inbox, not pushed: the person went there from the first screen. */
    @Test
    fun chatOrCallOverTheInbox_textWaitsForItsEnd() {
        assertEquals(CaptureLaunchStep.Wait, captureLaunchStep(withText, showV2Shell = true, onInbox = true, covered = true))
        assertEquals(
            CaptureLaunchStep.Wait,
            captureLaunchStep(withText, showV2Shell = false, onInbox = false, onClassicHome = true, covered = true),
        )
    }

    @Test
    fun classicShell_anotherScreenIsOpen_textWaitsForHome() {
        assertEquals(CaptureLaunchStep.Wait, captureLaunchStep(withText, showV2Shell = false, onInbox = false, onClassicHome = false))
        assertEquals(CaptureLaunchStep.ToChat, captureLaunchStep(withText, showV2Shell = false, onInbox = false, onClassicHome = true))
    }

    @Test
    fun classicShell_textGoesToTheChatField_emptyFieldIsNotOpened() {
        assertEquals(CaptureLaunchStep.ToChat, captureLaunchStep(withText, showV2Shell = false, onInbox = false))
        assertEquals(CaptureLaunchStep.Drop, captureLaunchStep(byItself, showV2Shell = false, onInbox = false))
    }
}

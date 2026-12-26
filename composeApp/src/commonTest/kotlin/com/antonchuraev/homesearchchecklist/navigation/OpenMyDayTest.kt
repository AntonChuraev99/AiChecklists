package com.antonchuraev.homesearchchecklist.navigation

import androidx.navigation3.runtime.NavKey
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavRoute
import com.antonchuraev.homesearchchecklist.core.navigation.api.ShellLaunch
import com.antonchuraev.homesearchchecklist.core.navigation.impl.ShellLaunchRequestsImpl
import com.antonchuraev.homesearchchecklist.isShellStableForLaunch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The morning notification and the Today widget in the v2 shell: the Calendar tab, one entry above the Inbox. */
class OpenMyDayTest {

    private val myDay = listOf<NavKey>(AppNavRoute.Inbox, AppNavRoute.Calendar)

    private fun after(vararg open: NavKey): List<NavKey> = open.toMutableList().apply { showCalendarTab() }

    @Test
    fun fromTheInbox_theCalendarTabOpens() = assertEquals(myDay, after(AppNavRoute.Inbox))

    @Test
    fun screensOnTopAreClosed() {
        assertEquals(myDay, after(AppNavRoute.Inbox, AppNavRoute.ChecklistDetail(7)))
        assertEquals(myDay, after(AppNavRoute.Inbox, AppNavRoute.Projects, AppNavRoute.ChecklistDetail(7)))
        assertEquals(myDay, after(AppNavRoute.Inbox, AppNavRoute.Calendar, AppNavRoute.ChecklistDetail(7)))
    }

    @Test
    fun theCalendarAlreadyOpen_isNotStackedTwice() = assertEquals(myDay, after(AppNavRoute.Inbox, AppNavRoute.Calendar))

    @Test
    fun aStackWithoutTheInbox_getsItsRootBack() = assertEquals(myDay, after(AppNavRoute.Main, AppNavRoute.ChecklistDetail(7)))

    /** Asked for while onboarding or the splash is on screen: it waits for the shell and is not lost. */
    @Test
    fun coldStart_waitsForTheShell() {
        val requests = ShellLaunchRequestsImpl().apply { request(ShellLaunch.OpenMyDay) }
        assertFalse(isShellStableForLaunch(armResolved = true, showShell = false, showV2Shell = false, v2RootApplied = false, v2InboxRooted = false))
        assertFalse(isShellStableForLaunch(armResolved = true, showShell = true, showV2Shell = true, v2RootApplied = false, v2InboxRooted = false))
        assertEquals(ShellLaunch.OpenMyDay, requests.pending.value)

        assertTrue(isShellStableForLaunch(armResolved = true, showShell = true, showV2Shell = true, v2RootApplied = true, v2InboxRooted = true))
        assertEquals(myDay, after(AppNavRoute.Inbox))
    }
}

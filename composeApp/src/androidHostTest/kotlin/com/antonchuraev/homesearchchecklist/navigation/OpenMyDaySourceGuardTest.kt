package com.antonchuraev.homesearchchecklist.navigation

import org.junit.Test
import java.io.File
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * The wiring of "open My day" that lives in `App()` and `MainActivity` and cannot be run without the whole app
 * (see [V2AddTaskSourceGuardTest]). What the pieces do is tested in [OpenMyDayTest] and, for the page of the
 * Calendar tab, in feature:home's `CalendarOpenMyDayTest`.
 */
class OpenMyDaySourceGuardTest {

    private fun source(path: String): String {
        val file = listOf(File(path), File("composeApp", path)).firstOrNull { it.isFile }
        assertTrue(file != null, "$path not found from ${File("").absolutePath}")
        return file!!.readText().replace(Regex("//[^\n]*"), " ")
    }

    private fun String.between(start: String, end: String): String {
        val from = indexOf(start)
        val to = indexOf(end, from + start.length)
        assertTrue(from >= 0 && to > from, "`$start` moved: re-anchor this guard")
        return substring(from, to)
    }

    @Test
    fun theShellClosesBothDocks_andKeepsTheClassicScreen() {
        val branch = source("src/commonMain/kotlin/com/antonchuraev/homesearchchecklist/App.kt")
            .between("ShellLaunch.OpenMyDay ->", "is ShellLaunch.OpenCapture ->")
        listOf(
            "if (showV2Shell)", "v2ChatDockOpen = false", "v2CreateDockOpen = false", "openMyDayPage = true",
            "navigator.backStack.showCalendarTab()", "navigator.navigateToToday()",
        ).forEach { assertTrue(it in branch, "OpenMyDay lost `$it`:\n$branch") }
    }

    @Test
    fun theNotificationAndTheWidgetAskTheShell() {
        val taps = source("src/androidMain/kotlin/com/antonchuraev/homesearchchecklist/MainActivity.kt")
            .between("private fun openWidgetDestination(", "private fun dismissMorningSummary()")
        assertFalse("navigateToToday" in taps, "the classic screen is the shell's choice, not the tap's")
        assertTrue(Regex("Destination\\.Today -> openMyDay\\(\\)").containsMatchIn(taps))
        assertTrue(Regex("Destination\\.MorningSummary -> \\{\\s*dismissMorningSummary\\(\\)\\s*openMyDay\\(\\)").containsMatchIn(taps))
    }
}

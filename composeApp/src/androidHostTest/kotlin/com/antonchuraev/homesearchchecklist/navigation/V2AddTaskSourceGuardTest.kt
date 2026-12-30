package com.antonchuraev.homesearchchecklist.navigation

import org.junit.Test
import java.io.File
import kotlin.test.assertTrue

/**
 * "Add task" on Projects, Overview and the Home desk brings the Inbox up and opens its field.
 *
 * What the pieces do is tested where they live: which callback the button runs on each tab
 * ([V2PlateActionsTest]), and that the desk borrows the list and then raises the dock
 * (`HomeViewHolderTest`, `HomeViewPickTest`). The step between them, `addTaskToInbox`, is a local of
 * `App()`: it closes over the back stack and four `remember`ed flags there, so running it means composing
 * the whole app with its Koin graph, Room and Firebase. This guard reads the source instead and pins the
 * ORDER, which is what breaks silently: a dock flag raised before the pop, or without the spare below, is
 * put down again by the route-change effect, and the tap then only switches the tab.
 *
 * Run: ./gradlew :composeApp:testAndroidHostTest --tests "*V2AddTaskSourceGuardTest*"
 */
class V2AddTaskSourceGuardTest {

    private val app: String by lazy {
        val path = "src/commonMain/kotlin/com/antonchuraev/homesearchchecklist/App.kt"
        val file = listOf(File(path), File("composeApp", path)).firstOrNull { it.isFile }
        assertTrue(file != null, "App.kt not found from ${File("").absolutePath}")
        file!!.readText().replace(Regex("//[^\n]*"), " ")
    }

    private val handler: String by lazy {
        val start = app.indexOf("val addTaskToInbox: () -> Unit = {")
        val end = app.indexOf("val v2OnNavigate", start)
        assertTrue(start >= 0 && end > start, "addTaskToInbox moved: re-anchor this guard")
        app.substring(start, end).also { assertTrue(it.length in 200..3_000, "a broken extraction: ${it.length} chars") }
    }

    private fun assertInOrder(vararg steps: String) {
        val at = steps.map { handler.indexOf(it) }
        steps.zip(at).forEach { (step, i) -> assertTrue(i >= 0, "addTaskToInbox lost `$step`:\n$handler") }
        assertTrue(at == at.sorted(), "addTaskToInbox runs its steps out of order (${steps.zip(at)}):\n$handler")
    }

    @Test
    fun theShellsButtonRunsIt() {
        val shell = app.indexOf("showV2Shell -> ReadScope { V2NavigationShell(")
        assertTrue(shell >= 0, "the v2 shell call moved: re-anchor this guard")
        val wired = app.indexOf("onAddTask = addTaskToInbox", shell)
        assertTrue(wired in shell..(shell + 4_000), "the v2 shell's onAddTask must run addTaskToInbox")
    }

    /** From a pushed tab: the dock is spared, the pager goes to the Inbox page, the tab changes, then the dock. */
    @Test
    fun fromAnotherTab_theInboxComesUpFirst_andTheDockSurvivesTheRouteChange() = assertInOrder(
        "navigator.backStack.lastOrNull() !is AppNavRoute.Inbox",
        "v2DockLaunchRoute = AppNavRoute.Inbox",
        "v2InboxAnchorChecklistId = null",
        "popToInboxRoot()",
        "v2InboxHomeSignal++",
        "openCapture()",
    )

    /** On the desk the dock has no screen of its own: the list is borrowed, and raising the dock is its business. */
    @Test
    fun fromTheDesk_theListIsBorrowed() = assertInOrder(
        "popToInboxRoot()",
        "if (homeViewHolder.view.value == HomeView.Desk)",
        "homeViewHolder.openTransientCapture(",
        "onOpened = openCapture",
        "else",
        "openCapture()",
    )
}

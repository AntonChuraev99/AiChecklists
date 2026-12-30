package com.antonchuraev.aichecklists.baselineprofile

import android.content.ComponentName
import android.content.Intent
import android.graphics.Point
import android.util.Log
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import java.util.regex.Pattern

/*
 * The data the journeys run over: 4 projects of 20 tasks, a few of them dated and with a note.
 * Built with the app's own UI, offline and without AI: the project through the system selection
 * action "New checklist" (the text's first line is the name, the other lines are tasks), dates by
 * typing them into the capture field, notes through the task sheet.
 *
 * Four projects stay under the free limit of five.
 */

internal class SeedProject(val name: String, private val word: String) {
    val tasks: List<String> get() = (1..TASKS_PER_PROJECT).map { "$word $it" }
}

internal val SEED_PROJECTS = listOf(
    SeedProject("Home", "Chore"),
    SeedProject("Work", "Report"),
    SeedProject("Trip", "Pack"),
    SeedProject("Gym", "Set"),
)

private const val TASKS_PER_PROJECT = 20
private const val PROCESS_TEXT_ALIAS = "com.antonchuraev.homesearchchecklist.ProcessTextNewChecklistAlias"
private val CREATE_BUTTON: Pattern = Pattern.compile("^Create$")
private val NOTE_ROW: Pattern = Pattern.compile("(?i)^(add note|add a note)$")
private val NOTE_SAVE: Pattern = Pattern.compile("(?i)^(save|done)$")

/** Dates the capture field reads; typed after the task's words. */
private val DATES = listOf("today 9pm", "tomorrow 9am", "tomorrow 6pm", "friday 10am")

private const val NOTES_PER_PROJECT = 2

/** Creates what is missing of [SEED_PROJECTS]. Cheap when everything is there already. */
fun MacrobenchmarkScope.seedData() {
    SEED_PROJECTS.forEach { project ->
        if (projectTab(project.name)) return@forEach
        createProject(project)
        check(projectTab(project.name)) { "Project '${project.name}' was not created" }
        addDatedTasks(project)
        addNotes()
    }
    selectProjectTab(TAB_INBOX)
}

/** Whether the Inbox has a page tab [name]; the tab row may have to be scrolled to show it. */
private fun MacrobenchmarkScope.projectTab(name: String): Boolean {
    check(reachInbox()) { "Inbox not reached" }
    bottomTab(TAB_INBOX, UI_TIMEOUT_MS)?.click()
    settle()
    return device.wait(Until.hasObject(By.pkg(packageName).text(name)), SHORT_TIMEOUT_MS) == true &&
        topTab(name) != null
}

internal fun MacrobenchmarkScope.selectProjectTab(name: String) {
    val tab = checkNotNull(topTab(name)) { "Inbox page tab '$name' is not on screen" }
    tab.click()
    settle()
}

private fun MacrobenchmarkScope.createProject(project: SeedProject) {
    val text = (listOf(project.name) + project.tasks).joinToString("\n")
    val intent = Intent(Intent.ACTION_PROCESS_TEXT)
        .setComponent(ComponentName(packageName, PROCESS_TEXT_ALIAS))
        .setType("text/plain")
        .putExtra(Intent.EXTRA_PROCESS_TEXT, text)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    InstrumentationRegistry.getInstrumentation().context.startActivity(intent)
    val create = checkNotNull(device.wait(Until.findObject(By.pkg(packageName).text(CREATE_BUTTON)), UI_TIMEOUT_MS)) {
        "The create form for '${project.name}' did not open"
    }
    create.click()
    settle()
    // Creating lands on the new project's screen or on the Inbox: BACK up to the bottom bar.
    repeat(3) {
        if (bottomTab(TAB_INBOX, SHORT_TIMEOUT_MS) != null) return
        device.pressBack()
        settle()
        ensureInApp()
    }
    reachInbox()
}

private fun MacrobenchmarkScope.addDatedTasks(project: SeedProject) {
    selectProjectTab(project.name)
    val add = plateButton(PLATE_ADD)
    if (add == null) {
        Log.w(TAG, "'Add task' not found, '${project.name}' stays without dates")
        return
    }
    add.click()
    settle()
    // The dock stays open after a send, ready for the next task.
    DATES.forEachIndexed { index, date -> typeAndSend("Due ${project.name} ${index + 1} $date") }
    backToShell()
}

private fun MacrobenchmarkScope.addNotes() {
    repeat(NOTES_PER_PROJECT) { index ->
        val box = device.findObjects(uncheckedBoxes()).sortedBy { it.visibleBounds.centerY() }.getOrNull(index)
        if (box == null) {
            Log.w(TAG, "No row for note ${index + 1}")
            return
        }
        device.click(device.displayWidth * 6 / 10, box.visibleBounds.centerY())
        settle()
        val row = device.wait(Until.findObject(By.pkg(packageName).text(NOTE_ROW)), UI_TIMEOUT_MS)
        if (row == null) {
            Log.w(TAG, "Note row not found in the task sheet")
        } else {
            row.click()
            settle()
            device.executeShellCommand("input text Bring%sthe%spapers%sand%sthe%sreceipt")
            settle()
            device.findObject(By.pkg(packageName).text(NOTE_SAVE))?.let { it.click(); settle() }
        }
        backToShell()
    }
}

/** A task's checkbox: the node is named by the task's text. */
internal class TickTarget(val task: String, val center: Point)

/**
 * Up to 5 unticked checkboxes on screen, the lowest first: a ticked row that leaves or
 * moves only shifts what is below it, so the points taken before the first tap stay true.
 */
internal fun MacrobenchmarkScope.tickTargets(): List<TickTarget> =
    device.findObjects(uncheckedBoxes())
        .map { TickTarget(it.contentDescription.orEmpty(), it.visibleCenter) }
        // Under the plate a tap would hit the plate.
        .filter { it.center.y < device.displayHeight * 75 / 100 }
        .sortedByDescending { it.center.y }
        .take(TICKS)

internal const val TICKS = 5

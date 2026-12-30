package com.antonchuraev.aichecklists.baselineprofile

import android.os.Build
import android.util.Log
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import java.util.regex.Pattern

/*
 * Critical user journeys shared by BaselineProfileGenerator and the Macrobenchmarks.
 *
 * Selectors use visible TEXT / content-description only: production code exposes no testTag as
 * resource-id (testTagsAsResourceId), and these tests must not require prod changes. They assume
 * the English UI. Nothing here signs in, pays, sends a chat message or calls AI.
 *
 * The generator's steps are best-effort (a missing element is logged and skipped, so a profile is
 * still produced). The benchmarks' preconditions are hard (see InteractionsBenchmark): a number
 * measured over a journey that did nothing is worse than a failed run.
 */

internal const val TAG = "GistiJourney"

/** applicationId of :androidApp, used when the `targetAppId` runner argument is absent. */
private const val DEFAULT_TARGET_APP_ID = "com.antonchuraev.aichecklists"

internal const val UI_TIMEOUT_MS = 5_000L
internal const val SHORT_TIMEOUT_MS = 1_500L
internal const val IDLE_TIMEOUT_MS = 2_000L
private const val MAX_DISMISS_ROUNDS = 8

internal const val TAB_INBOX = "Inbox"
private const val TAB_CALENDAR = "Calendar"
private const val TAB_PROJECTS = "Projects"
private const val TAB_OVERVIEW = "Overview"

private const val VIEW_WIDGETS = "Widgets"
private const val VIEW_LIST = "List"

/** The plate's "Add task" (opens the capture dock), and the cloud beside it (opens the chat). */
internal val PLATE_ADD: Pattern = Pattern.compile("^(Add task|Add)$")
private val PLATE_CHAT: Pattern = Pattern.compile("^(Chat|Chat with Gisti)$")

/** The round send button of the capture dock. */
private const val DOCK_SEND = "Add"

/** A row of the task sheet: proves that the sheet, not something else, opened. */
private val TASK_SHEET_MARKER: Pattern = Pattern.compile("(?i)^(delete task|move to project|add note|add a note)$")

/** Promo sheets that may cover the Inbox on any launch (e.g. widget promo "Not now"). */
private val PROMO_DISMISS: Pattern = Pattern.compile("(?i)^(not now|got it)$")

/** Leaves the first screen of the onboarding (and any older first-run step). */
private val ONBOARDING_SKIP: Pattern = Pattern.compile("(?i)^(skip|continue|get started)$")

/**
 * Answers of the onboarding after the first task, in the order they are looked for: the refusal of
 * the deal leads to the widget offer, "Not now" there ends the flow.
 */
private val ONBOARDING_ANSWERS: List<Pattern> = listOf(
    Pattern.compile("(?i)^without notifications$"),
    Pattern.compile("(?i)^not now$"),
    Pattern.compile("(?i)^yes, at .*"),
    Pattern.compile("(?i)^no need$"),
    Pattern.compile("(?i)^deal!?$"),
)

fun targetAppId(): String =
    InstrumentationRegistry.getArguments().getString("targetAppId") ?: DEFAULT_TARGET_APP_ID

/** Avoids the POST_NOTIFICATIONS system dialog covering the bottom bar after start. */
fun MacrobenchmarkScope.grantNotificationPermission() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        device.executeShellCommand("pm grant $packageName android.permission.POST_NOTIFICATIONS")
    }
}

/** Startup journey: cold/warm start to the Inbox. Optional first-run UI is handled, never fatal. */
fun MacrobenchmarkScope.startToInbox() {
    pressHome()
    grantNotificationPermission()
    startActivityAndWait()
    reachInbox()
}

/** Waits for the Inbox, clearing promo sheets and onboarding on the way. Returns false on timeout. */
fun MacrobenchmarkScope.reachInbox(): Boolean {
    repeat(MAX_DISMISS_ROUNDS) {
        device.findObject(By.pkg(packageName).text(PROMO_DISMISS))?.let { button ->
            button.click()
            settle()
            return@repeat
        }
        if (bottomTab(TAB_INBOX, SHORT_TIMEOUT_MS) != null) return true

        val skip = device.findObject(By.pkg(packageName).text(ONBOARDING_SKIP))
            ?: device.findObject(By.pkg(packageName).desc("Close"))
        if (skip != null) {
            skip.click()
            settle()
        } else if (device.wait(Until.hasObject(By.text(TAB_INBOX)), UI_TIMEOUT_MS) != true) {
            // Unknown screen (e.g. paywall without a visible close): BACK, relaunch if it exited.
            device.pressBack()
            ensureInApp()
        }
    }
    val reached = bottomTab(TAB_INBOX, UI_TIMEOUT_MS) != null
    if (!reached) Log.w(TAG, "Inbox not reached after $MAX_DISMISS_ROUNDS rounds")
    return reached
}

/**
 * The whole first run on a clean install (clear the app data before launching): the first task →
 * "when should I remind you?" → the morning plan → the deal (refused) → the widget offer → Inbox.
 * The notification permission must NOT be granted, otherwise the flow is shorter.
 */
fun MacrobenchmarkScope.onboardingJourney() {
    pressHome()
    startActivityAndWait()
    // The field takes the focus by itself; the keyboard is up after a moment.
    if (device.wait(Until.hasObject(By.pkg(packageName).clazz("android.widget.EditText")), UI_TIMEOUT_MS) != true) {
        Log.w(TAG, "Onboarding's first screen not found")
        reachInbox()
        return
    }
    typeAndSend("Call the bank")
    var answered = 0
    while (answered < ONBOARDING_ANSWERS.size && bottomTab(TAB_INBOX, SHORT_TIMEOUT_MS) == null) {
        val answer = ONBOARDING_ANSWERS.firstNotNullOfOrNull { device.findObject(By.pkg(packageName).text(it)) }
        if (answer == null) {
            Log.w(TAG, "Onboarding: no known answer on screen after $answered answers")
            break
        }
        Log.i(TAG, "Onboarding: ${answer.text}")
        answer.click()
        settle()
        answered++
    }
    reachInbox()
}

/**
 * Post-startup journey (NOT part of the Startup Profile), starting on the Inbox: the project tabs
 * and their pager → 5 ticks → fling → task sheet → chat (nothing typed or sent) → capture dock →
 * Home widgets desk and back → Calendar, Projects, Overview, Inbox.
 *
 * Expects the projects of [seedData].
 */
fun MacrobenchmarkScope.openActionsJourney() {
    swipePages()
    tabSwitchRoundTrips()
    selectProjectTab(SEED_PROJECTS.first().name)
    tickTargets().forEach { device.click(it.center.x, it.center.y); pause(TICK_PAUSE_MS) }
    settle()
    flingMainList()
    openAndCloseTaskSheet()
    openAndCloseFromPlate(PLATE_CHAT, "chat")
    openAndCloseFromPlate(PLATE_ADD, "capture dock")
    openWidgetsDeskAndBack()
    listOf(TAB_CALENDAR, TAB_PROJECTS, TAB_OVERVIEW, TAB_INBOX).forEach(::switchTab)
}

private fun MacrobenchmarkScope.swipePages() {
    val y = device.displayHeight / 2
    val right = device.displayWidth * 85 / 100
    val left = device.displayWidth * 15 / 100
    repeat(2) { device.swipe(right, y, left, y, SWIPE_STEPS); settle() }
    repeat(2) { device.swipe(left, y, right, y, SWIPE_STEPS); settle() }
}

private fun MacrobenchmarkScope.tabSwitchRoundTrips() {
    listOf(SEED_PROJECTS.first().name, TAB_INBOX, SEED_PROJECTS.last().name, TAB_INBOX).forEach { title ->
        topTab(title)?.let { it.click(); settle() } ?: Log.w(TAG, "Inbox page tab '$title' not found")
    }
}

/** The list of the page on screen: the largest scrollable that is not the sideways pager. */
private fun MacrobenchmarkScope.mainList(): UiObject2? =
    device.findObjects(By.pkg(packageName).scrollable(true))
        .filter { it.visibleBounds.height() > device.displayHeight / 3 }
        .minByOrNull { it.visibleBounds.width() * it.visibleBounds.height() }

private fun MacrobenchmarkScope.flingMainList() {
    val list = mainList()
    if (list == null) {
        Log.w(TAG, "No scrollable list to fling")
        return
    }
    // Keep the gesture away from the system gesture areas at the screen edges.
    list.setGestureMargin(device.displayWidth / 5)
    list.fling(Direction.DOWN)
    settle()
    list.fling(Direction.UP)
    settle()
}

private fun MacrobenchmarkScope.openAndCloseTaskSheet() {
    val box = device.findObjects(uncheckedBoxes()).minByOrNull { it.visibleBounds.centerY() }
    if (box == null) {
        Log.w(TAG, "No task row found")
        return
    }
    // The row's right zone, level with its checkbox: opens the sheet without ticking.
    device.click(device.displayWidth * 6 / 10, box.visibleBounds.centerY())
    settle()
    if (!device.wait(Until.hasObject(By.text(TASK_SHEET_MARKER)), UI_TIMEOUT_MS)) {
        Log.w(TAG, "Task sheet did not open")
    }
    device.pressBack()
    settle()
    ensureInApp()
}

private fun MacrobenchmarkScope.openAndCloseFromPlate(button: Pattern, what: String) {
    val target = plateButton(button)
    if (target == null) {
        Log.w(TAG, "Plate button for the $what not found")
        return
    }
    target.click()
    settle()
    backToShell()
}

private fun MacrobenchmarkScope.openWidgetsDeskAndBack() {
    val widgets = device.findObject(By.pkg(packageName).text(VIEW_WIDGETS))
    if (widgets == null) {
        Log.w(TAG, "'$VIEW_WIDGETS' toggle not found")
        return
    }
    widgets.click()
    settle()
    flingMainList()
    device.findObject(By.pkg(packageName).text(VIEW_LIST))?.let { it.click(); settle() }
        ?: Log.w(TAG, "'$VIEW_LIST' toggle not found")
}

private fun MacrobenchmarkScope.switchTab(label: String) {
    val tab = bottomTab(label, UI_TIMEOUT_MS)
    if (tab == null) {
        Log.w(TAG, "Tab '$label' not found")
        return
    }
    tab.click()
    settle()
}

/** The lowest button of the plate matching [pattern] by text or description. */
internal fun MacrobenchmarkScope.plateButton(pattern: Pattern): UiObject2? {
    val lowerHalf = device.displayHeight / 2
    return (
        device.findObjects(By.pkg(packageName).text(pattern)) +
            device.findObjects(By.pkg(packageName).desc(pattern))
        )
        .filter { it.visibleBounds.centerY() > lowerHalf }
        .maxByOrNull { it.visibleBounds.centerY() }
}

/** Types into the focused capture field and submits with its round button. */
internal fun MacrobenchmarkScope.typeAndSend(text: String) {
    settle()
    device.executeShellCommand("input text ${text.replace(" ", "%s")}")
    settle()
    val send = device.wait(Until.findObject(By.pkg(packageName).desc(DOCK_SEND)), SHORT_TIMEOUT_MS)
    if (send == null) {
        Log.w(TAG, "Capture dock send button not found")
    } else {
        send.click()
        settle()
    }
}

/** BACK until the bottom bar is back and no text field is left (keyboard, then dock or sheet). */
internal fun MacrobenchmarkScope.backToShell() {
    repeat(4) {
        val atShell = bottomTab(TAB_INBOX, SHORT_TIMEOUT_MS) != null &&
            !device.hasObject(By.clazz("android.widget.EditText"))
        if (atShell) return
        device.pressBack()
        settle()
        ensureInApp()
    }
}

/**
 * The bottom-bar item for [label]. The same text is also a page tab of the Inbox, so only a match in
 * the lowest part of the screen counts. Compose puts the text in a child node; clicking its center
 * hits the item.
 */
internal fun MacrobenchmarkScope.bottomTab(label: String, timeoutMs: Long): UiObject2? {
    if (device.wait(Until.hasObject(By.pkg(packageName).text(label)), timeoutMs) != true) return null
    return device.findObjects(By.pkg(packageName).text(label))
        .filter { it.visibleBounds.centerY() > device.displayHeight * 3 / 4 }
        .maxByOrNull { it.visibleBounds.centerY() }
}

/** A page tab of the Inbox header (upper third of the screen). */
internal fun MacrobenchmarkScope.topTab(title: String): UiObject2? =
    device.findObjects(By.pkg(packageName).text(title))
        .filter { it.visibleBounds.centerY() < device.displayHeight / 3 }
        .minByOrNull { it.visibleBounds.centerY() }

internal fun uncheckedBoxes(): BySelector = By.pkg(targetAppId()).checkable(true).checked(false)

/** A BACK on the root screen finishes the activity; bring the app back so the journey continues. */
internal fun MacrobenchmarkScope.ensureInApp() {
    if (device.currentPackageName != packageName) {
        Log.w(TAG, "Left the app, relaunching")
        startActivityAndWait()
        reachInbox()
    }
}

internal fun MacrobenchmarkScope.settle() {
    device.waitForIdle(IDLE_TIMEOUT_MS)
}

/** A fixed wait that does not read the accessibility tree (reading it costs the app frames). */
internal fun pause(millis: Long) = Thread.sleep(millis)

internal const val TICK_PAUSE_MS = 500L
private const val SWIPE_STEPS = 25

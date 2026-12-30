package com.antonchuraev.aichecklists.baselineprofile

import android.graphics.Point
import androidx.benchmark.macro.BaselineProfileMode
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.ExperimentalMetricApi
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Frame timing of the two things reported as laggy: switching the Inbox's project tabs (the next
 * one and the farthest one) and 5 ticks in a row. Each is its own test, so its P50/P90/P99 are its
 * own.
 *
 * Nothing reads the accessibility tree inside the measured block (every read costs the app frames):
 * the points to tap are taken in setupBlock and the taps are followed by fixed pauses. That the
 * taps did something is checked before the next iteration and after the last one; a run that
 * measured nothing fails.
 *
 * Data: [seedData] (4 projects x 24 tasks), created once per install. For two comparable runs clear
 * the app's data before each (`pm clear`), as ticks use tasks up.
 */
@OptIn(ExperimentalMetricApi::class)
@RunWith(AndroidJUnit4::class)
class InteractionsBenchmark {

    @get:Rule
    val rule = MacrobenchmarkRule()

    @Test
    fun tabsNeighbourCompilationNone() = tabs(CompilationMode.None(), far = false)

    @Test
    fun tabsNeighbourCompilationBaselineProfile() = tabs(profile(), far = false)

    @Test
    fun tabsFarCompilationNone() = tabs(CompilationMode.None(), far = true)

    @Test
    fun tabsFarCompilationBaselineProfile() = tabs(profile(), far = true)

    @Test
    fun ticksCompilationNone() = ticks(CompilationMode.None())

    @Test
    fun ticksCompilationBaselineProfile() = ticks(profile())

    private fun profile() = CompilationMode.Partial(BaselineProfileMode.Require)

    /** Inbox → the other tab → Inbox → … ending on the other tab, which the next setup verifies. */
    private fun tabs(compilationMode: CompilationMode, far: Boolean) {
        lateinit var inbox: Point
        lateinit var other: Point
        var otherTitle: String? = null
        measure(
            compilationMode = compilationMode,
            setup = {
                otherTitle?.let { assertSelected(it) }
                openInbox()
                // Farthest and nearest to "Inbox" among the project tabs on screen.
                val projects = SEED_PROJECTS.mapNotNull { project -> topTab(project.name)?.let { project.name to it } }
                    .sortedBy { it.second.visibleBounds.left }
                check(projects.size >= 2) { "Project tabs on screen: ${projects.map { it.first }}" }
                val (title, tab) = if (far) projects.last() else projects.first()
                otherTitle = title
                other = tab.visibleCenter
                inbox = checkNotNull(topTab(TAB_INBOX)) { "No Inbox page tab" }.visibleCenter
            },
        ) {
            repeat(TAB_SWITCHES) { index ->
                val point = if (index % 2 == 0) other else inbox
                device.click(point.x, point.y)
                pause(TAB_PAUSE_MS)
            }
        }
        assertSelected(checkNotNull(otherTitle))
    }

    private fun ticks(compilationMode: CompilationMode) {
        var targets = emptyList<TickTarget>()
        var ticked: Pair<String, List<TickTarget>>? = null
        measure(
            compilationMode = compilationMode,
            setup = {
                ticked?.let { (project, done) -> assertTicked(project, done) }
                openInbox()
                val project = SEED_PROJECTS.firstOrNull { project ->
                    selectProjectTab(project.name)
                    targets = tickTargets()
                    targets.size == TICKS
                }
                checkNotNull(project) { "No project shows $TICKS unticked tasks: clear the app data and rerun" }
                ticked = project.name to targets
            },
        ) {
            targets.forEach { target ->
                device.click(target.center.x, target.center.y)
                pause(TICK_PAUSE_MS)
            }
        }
        val (project, done) = checkNotNull(ticked)
        assertTicked(project, done)
    }

    private fun measure(
        compilationMode: CompilationMode,
        setup: MacrobenchmarkScope.() -> Unit,
        block: MacrobenchmarkScope.() -> Unit,
    ) = rule.measureRepeated(
        packageName = targetAppId(),
        metrics = listOf(FrameTimingMetric()),
        compilationMode = compilationMode,
        iterations = ITERATIONS,
        setupBlock = setup,
        measureBlock = block,
    )

    private fun MacrobenchmarkScope.openInbox() {
        killProcess()
        startToInbox()
        seedData()
        // A process of its own per iteration: the same list position and nothing warmed by the seed.
        killProcess()
        startToInbox()
        selectProjectTab(TAB_INBOX)
        pause(AFTER_START_MS)
    }

    /** The app is still on [project]'s page after the last iteration, or on it again in the next setup. */
    private fun assertTicked(project: String, done: List<TickTarget>) {
        val left = done.filter { device().hasObject(uncheckedBoxes().desc(it.task)) }
        check(left.isEmpty()) { "Not ticked in '$project': ${left.map { it.task }}" }
    }

    private fun assertSelected(title: String) {
        check(device().hasObject(By.pkg(targetAppId()).selected(true).hasDescendant(By.text(title)))) {
            "The measured taps did not end on the tab '$title'"
        }
    }

    private fun device(): UiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())

    private companion object {
        const val ITERATIONS = 5
        const val TAB_SWITCHES = 5
        const val TAB_PAUSE_MS = 700L
        const val AFTER_START_MS = 1_000L
    }
}

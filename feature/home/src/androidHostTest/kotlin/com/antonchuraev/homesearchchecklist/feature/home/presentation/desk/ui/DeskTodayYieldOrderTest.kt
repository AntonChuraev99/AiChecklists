package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskCellRect
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHeroDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPackedTile
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPlacement
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTodayRow
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * What the Today tile gives up when its rows do not fit (emulator QA, 2026-12-21): the first-run hint goes
 * first, then the struck rows, then open tasks — and an open task that is not drawn is always counted in
 * "N more". Read off the real tile at the desk's own boxes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskTodayYieldOrderTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private data class Case(val size: DeskTileSize, val open: Int, val done: Int)

    private val shown = mutableStateOf(Case(DeskTileSize.Large, 1, 0))

    @Test
    fun en_regular() = check("en", 1.0f)

    @Test
    fun en_large() = check("en", 1.3f)

    @Test
    fun ru_regular() = check("ru", 1.0f)

    @Test
    fun ru_large() = check("ru", 1.3f)

    @Test
    fun hi_regular() = check("hi", 1.0f)

    @Test
    fun hi_large() = check("hi", 1.3f)

    private fun check(lang: String, fontScale: Float) = withTile(lang, fontScale) {
        val broken = mutableListOf<String>()
        for (size in DeskTileKind.Today.sizes) for (open in 1..4) for (done in 0..2) {
            val case = Case(size, open, done)
            shown.value = case
            composeRule.waitForIdle()
            val texts = texts()
            val openShown = OpenTitles.take(open).count { it in texts }
            val doneShown = DoneTitles.take(done).count { it in texts }
            val hint = Hints.getValue(lang) in texts
            val more = texts.firstNotNullOfOrNull { MoreLine.getValue(lang).matchEntire(it) }?.groupValues?.get(1)?.toInt() ?: 0
            val saw = "$case: open $openShown, done $doneShown, hint $hint, more $more"
            if (openShown == 0) broken += "$saw — no open task at all"
            if (hint && openShown < open) broken += "$saw — the hint is drawn, an open task is not"
            if (size == DeskTileSize.Large) {
                if (openShown + more != open) broken += "$saw — a hidden task is not counted"
                if (doneShown > 0 && openShown < open) broken += "$saw — a struck row took an open task's place"
                if (hint && doneShown < done) broken += "$saw — the hint took a struck row's place"
            }
        }
        assertEquals(emptyList<String>(), broken)
    }

    /** The emulator's three tasks at its own width: evidence, not a golden. */
    @OptIn(ExperimentalRoborazziApi::class)
    @Test
    fun frames() {
        for (lang in listOf("ru", "en", "hi")) withTile(lang, 1.3f) {
            for (case in listOf(Case(DeskTileSize.Large, 2, 1), Case(DeskTileSize.Large, 1, 1), Case(DeskTileSize.Large, 3, 1), Case(DeskTileSize.Square, 2, 1))) {
                shown.value = case
                composeRule.waitForIdle()
                composeRule.onRoot().captureRoboImage(
                    filePath = "build/ux-report/desk-yield/${lang}_fs13_${case.size}_open${case.open}_done${case.done}.png",
                    roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
                )
            }
        }
    }

    private fun texts(): List<String> = composeRule
        .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
        .fetchSemanticsNodes()
        .filter { it.layoutInfo.isPlaced }
        .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }
        .map { it.text }

    private fun withTile(lang: String, fontScale: Float, block: () -> Unit) {
        RuntimeEnvironment.setQualifiers("w375dp-h300dp-land-xhdpi")
        RuntimeEnvironment.setFontScale(fontScale)
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag(lang))
        try {
            ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    activity.setContent {
                        AppTheme {
                            CompositionLocalProvider(LocalReducedMotion provides true) {
                                key(shown.value) { Tile(shown.value, fontScale) }
                            }
                        }
                    }
                }
                composeRule.waitForIdle()
                block()
            }
        } finally {
            Locale.setDefault(previous)
        }
    }

    @androidx.compose.runtime.Composable
    private fun Tile(case: Case, fontScale: Float) {
        val density = DeskDensity.of(fontScale)
        val size = case.size
        // The desk's own box on a 375dp screen: 16dp page padding, 4 columns.
        val col = (375.dp - 32.dp - DeskGutter * 3) / 4
        val w = col * size.cols + DeskGutter * (size.cols - 1)
        val h = deskRowUnit(density) * size.rows + DeskGutter * (size.rows - 1)
        Box {
            DeskTile(
                packed = DeskPackedTile(DeskPlacement(1L, DeskTileKind.Today, size, 0), size, DeskCellRect(0, 0, size.cols, size.rows)),
                content = DeskTileContent.Ready(today(case)),
                env = DeskTileEnv(DeskFixtures.NowMorning, DeskFixtures.Tz, density, {}, DeskItemActions.Preview, skeletonDelayMillis = 0L),
                modifier = Modifier.requiredSize(w, h),
            )
        }
    }

    private fun today(case: Case): DeskTileData.Today {
        val rows = OpenTitles.take(case.open).mapIndexed { i, title -> DeskTodayRow(task(title), overdue = i == 0) }
        return DeskTileData.Today(
            heroDay = DeskHeroDay.Today,
            done = case.done,
            total = case.open + case.done,
            rows = rows.take(2),
            overflowCount = (rows.size - 2).coerceAtLeast(0),
            recentlyDone = null,
            showFirstRunHint = true,
            overdueCount = 1,
            candidateRows = rows,
            doneToday = DoneTitles.take(case.done).map { task(it, checked = true) },
            leftCount = rows.size,
        )
    }

    private fun task(title: String, checked: Boolean = false) =
        DeskTask(ChecklistFillItem(text = title, checked = checked), checklistId = 5L, listTitle = "Trip")

    private companion object {
        val OpenTitles = listOf("Pay the hotel", "Print tickets", "Pack a bag", "Buy sunscreen")
        val DoneTitles = listOf("Call the airline", "Book a taxi")
        val Hints = mapOf(
            "en" to "Tick the circle when it's done.",
            "ru" to "Отметьте кружок, когда сделаете.",
            "hi" to "काम हो जाए तो गोले पर टिक करें।",
        )
        val MoreLine = mapOf("en" to Regex("(\\d+) more"), "ru" to Regex("ещё (\\d+)"), "hi" to Regex("(\\d+) और"))
    }
}

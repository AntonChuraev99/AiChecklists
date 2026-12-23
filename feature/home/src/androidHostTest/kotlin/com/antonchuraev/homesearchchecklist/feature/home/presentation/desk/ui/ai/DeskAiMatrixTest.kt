package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskListChoice
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiCannotReason
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiDraftUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiDrawing
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiExample
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiFailure
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiInputProblem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiObject
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiPhase
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiSheetData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiStudioUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskGutter
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskItemActions
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskTileEnv
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.deskRowUnit
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * Every state of an AI widget (DESIGN_SPEC ai-widget-2026-12-23 §16) as a sheet of frames, and every word of the
 * states, the bar and the describe sheet whole. Frames: `build/ux-report/desk-ai/`.
 *
 *   ./gradlew :feature:home:testAndroidHostTest --tests "com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.DeskAiMatrixTest"
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskAiMatrixTest(private val lang: String, private val fontScale: Float, private val width: Int, private val dark: Boolean) {

    @get:Rule
    val rule = createEmptyComposeRule()

    private var page by mutableStateOf<@Composable (DeskTileEnv, Dp) -> Unit>({ _, _ -> })

    @Test
    fun states() {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag(lang))
        // Higher than any phone: each frame is a whole sheet of states.
        RuntimeEnvironment.setQualifiers("$lang-w${width}dp-h${SHEET_HEIGHT}dp-port-xhdpi")
        RuntimeEnvironment.setFontScale(fontScale)
        try {
            ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
                scenario.onActivity { it.setContent { Stage() } }
                val lost = buildList {
                    addAll(shoot("status") { _, tall -> Statuses(tall) })
                    addAll(shoot("describe") { env, _ -> Describe(env) })
                    addAll(shoot("bar") { _, _ -> Bars() })
                    // Labels and items may end in an ellipsis; their wholeness is not asked for.
                    shoot("objects") { env, tall -> Objects(env, tall) }
                    shoot("sheets") { env, tall -> Sheets(env, tall) }
                    if (fontScale == 1f) shoot("reveal") { env, tall -> Reveal(env, tall) }
                }
                assertEquals("", lost.joinToString("\n"))
            }
        } finally {
            Locale.setDefault(previous)
        }
    }

    // ─── The sheets of frames ───────────────────────────────────────────────

    @Composable
    private fun Statuses(tall: Dp) {
        val phases = listOf(
            DeskAiPhase.Building(),
            DeskAiPhase.Building(isSlow = true),
            DeskAiPhase.NeedsDate("Trip", "Trip"),
            DeskAiPhase.NeedsDate("Trip", null),
        ) + DeskAiFailure.entries.map { DeskAiPhase.Failed(it, if (it == DeskAiFailure.Server) 20 else null) } +
            DeskAiCannotReason.entries.map { DeskAiPhase.Cannot(it, 20) }
        phases.forEach { DeskAiStatusTile(it, tall, remember { mutableFloatStateOf(0f) }, {}, {}, Modifier.padding(horizontal = 16.dp)) }
    }

    @Composable
    private fun Describe(env: DeskTileEnv) {
        val studio = DeskAiStudioUi(open = true, buildCost = 20, editCost = 5, balance = 80)
        listOf(
            studio.copy(phase = DeskAiPhase.Input()),
            studio.copy(phase = DeskAiPhase.Input(problem = DeskAiInputProblem.Empty), balance = 7),
            studio.copy(phase = DeskAiPhase.Input("Books", DeskAiInputProblem.Offline), buildCost = null),
            studio.copy(phase = DeskAiPhase.NoCredits("Books"), balance = 7),
        ).forEach { Box(Modifier.background(AppSurface.card()).padding(top = 12.dp)) { DeskAiDescribeContent(it, env, {}, {}) } }
        DeskAiGalleryCard(finishing = false, env, {}, Modifier.padding(horizontal = 16.dp))
        DeskAiGalleryCard(finishing = true, env, {}, Modifier.padding(horizontal = 16.dp))
    }

    @Composable
    private fun Bars() {
        val tile = DeskAiExample.Books.sample(TODAY)
        val draft = DeskAiDraftUi(tile, DeskTileSize.Square, listTitle = "Books", newListName = null)
        val studio = DeskAiStudioUi(DeskAiPhase.Draft(draft), open = true, buildCost = 20, editCost = 5, balance = 80)
        DeskAiBar(studio, changing = false, {}, {}, {})
        DeskAiBar(studio.copy(phase = DeskAiPhase.Draft(draft.copy(listTitle = null, newListName = "Books", canKeep = false))), changing = false, {}, {}, {})
        DeskAiBar(studio, changing = true, {}, {}, {})
        DeskAiBar(studio.copy(phase = DeskAiPhase.Draft(draft.copy(tile = DeskAiExample.Trip.sample(TODAY)))), changing = true, {}, {}, {})
        DeskAiBar(studio.copy(phase = DeskAiPhase.Editing(draft)), changing = false, {}, {}, {})
        DeskAiListsContent(listOf(DeskListChoice(1, "Books"), DeskListChoice(2, "Trip")), {})
    }

    /** Each object at nothing, one, its limit and one more. */
    @Composable
    private fun Objects(env: DeskTileEnv, tall: Dp) {
        val limits = mapOf(
            DeskAiExample.Books to listOf(0, 1, 20, 21),
            DeskAiExample.Workouts to listOf(0, 4),
            DeskAiExample.Groceries to listOf(1, 7, 8, 120),
            DeskAiExample.Renovation to listOf(0, 18),
            DeskAiExample.Trip to listOf(0, 1, 120, -3),
        )
        limits.forEach { (example, numbers) ->
            numbers.map { example.sample(TODAY).counting(it) }.chunked(2).forEach { pair ->
                Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(DeskGutter)) {
                    pair.forEach { DeskAiTile(it, DeskTileSize.Square, env, Modifier.weight(1f).height(tall)) }
                }
            }
        }
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(DeskGutter)) {
            listOf(DeskAiObject.Plant to 5, DeskAiObject.Jar to 30).forEach { (tileObject, n) ->
                val tile = DeskAiExample.Books.sample(TODAY).counting(n)
                DeskAiTile(tile.copy(recipe = tile.recipe?.copy(tileObject = tileObject, title = LONG_LABEL)), DeskTileSize.Square, env, Modifier.weight(1f).height(tall))
            }
        }
    }

    @Composable
    private fun Sheets(env: DeskTileEnv, tall: Dp) {
        val wide = Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(tall)
        val tasks = List(6) { DeskTask(ChecklistFillItem(text = if (it == 1) LONG_LABEL else "Item ${it + 1}", checked = false), 1L, "Books") }
        val base = DeskAiExample.Books.sample(TODAY)
        val ready = (base.content as DeskAiContent.Ready).copy(checklistId = 1L)
        fun days(n: Int, today: Int) = List(n) { DeskAiDay(TODAY + it, isDone = it % 3 == 0 && it <= today, isToday = it == today, isAhead = it > today) }
        val contents = listOf(
            ready.copy(sheet = DeskAiSheetData.Rows(tasks, openCount = 12)),
            ready.copy(sheet = DeskAiSheetData.Rows(tasks.take(2))),
            ready.copy(sheet = DeskAiSheetData.Week(days(7, 3), tasks.first())),
            ready.copy(sheet = DeskAiSheetData.Month(days(31, 12), tasks.first())),
            ready.copy(sheet = DeskAiSheetData.Month(days(31, 12), null)),
            ready.copy(sourceIsEmpty = true, number = 0, drawing = DeskAiDrawing(0)),
            ready.copy(isComplete = true, total = 9, number = 9),
        )
        contents.forEach { DeskAiTile(base.copy(content = it), DeskTileSize.Large, env, wide, tileId = 1L) }
        DeskAiTile(base, DeskTileSize.Large, env, wide, newList = true)
        DeskAiTile(base.copy(content = DeskAiContent.TargetGone), DeskTileSize.Large, env, wide, tileId = 1L)
        DeskAiTile(DeskTileData.Ai(null, DeskAiContent.Unsupported), DeskTileSize.Large, env, wide, tileId = 1L)
        DeskAiTile(base, DeskTileSize.Wide, env, Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(deskRowUnit(env.density)))
    }

    @Composable
    private fun Reveal(env: DeskTileEnv, tall: Dp) {
        listOf(DeskAiExample.Books, DeskAiExample.Trip).forEach { example ->
            listOf(0f, 200f, 520f, 1_100f).chunked(2).forEach { pair ->
                Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(DeskGutter)) {
                    pair.forEach { millis ->
                        val reveal = remember { DeskAiReveal(buildMillis = 2_000f) }
                        LaunchedEffect(Unit) { reveal.standAt(millis) }
                        val height = (tall - PictureInset * 2).value
                        DeskAiTile(example.sample(TODAY), DeskTileSize.Square, env, Modifier.weight(1f).height(tall), reveal = reveal, buildHeight = height)
                    }
                }
            }
        }
    }

    private fun DeskTileData.Ai.counting(n: Int): DeskTileData.Ai {
        val ready = content as DeskAiContent.Ready
        val whole = ready.goal ?: ready.total
        val drawing = DeskAiDrawing(n.coerceAtLeast(0), ahead = whole?.let { (it - n).coerceAtLeast(0) } ?: 0, share = whole?.let { n.toFloat() / it } ?: 0f)
        return copy(content = ready.copy(number = n, drawing = drawing, targetEpochDay = ready.targetEpochDay?.let { TODAY + n }))
    }

    // ─── Harness ────────────────────────────────────────────────────────────

    @Composable
    private fun Stage() = AppTheme(darkTheme = dark) {
        CompositionLocalProvider(LocalReducedMotion provides true) {
            val density = DeskDensity.of(fontScale)
            val env = remember { DeskTileEnv(TODAY * 86_400_000L, TimeZone.UTC, density, {}, DeskItemActions.Preview, skeletonDelayMillis = 0L) }
            Column(
                Modifier.width(width.dp).background(AppSurface.ground()).testTag(STAGE).padding(vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(DeskGutter),
            ) {
                page(env, deskRowUnit(density) * 2 + DeskGutter)
            }
        }
    }

    /** One frame; returns the texts on it that are not whole. */
    private fun shoot(name: String, content: @Composable (DeskTileEnv, Dp) -> Unit): List<String> {
        rule.runOnUiThread { page = content }
        rule.waitForIdle()
        rule.onNodeWithTag(STAGE).captureRoboImage(
            filePath = "build/ux-report/desk-ai/${name}_${lang}_fs${(fontScale * 10).toInt()}_$width${if (dark) "_dark" else ""}.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
        return rule.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult) and hasAnyAncestor(hasTestTag(STAGE)),
            useUnmergedTree = true,
        ).fetchSemanticsNodes().flatMap { broken(name, it) }
    }

    private fun broken(frame: String, node: SemanticsNode): List<String> {
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        val layout = results.firstOrNull() ?: return emptyList()
        val said = layout.layoutInput.text.text
        if (said.isEmpty()) return emptyList()
        val last = layout.lineCount - 1
        val lost = layout.didOverflowHeight || layout.getLineEnd(last) < said.length || layout.isLineEllipsized(last) ||
            (0..last).any { layout.getLineRight(it) - layout.getLineLeft(it) > layout.size.width + 1 }
        val split = (0 until last).map(layout::getLineEnd).any { said[it - 1].isLetterOrDigit() && said[it].isLetterOrDigit() }
        return listOfNotNull("$frame: '$said' is cut".takeIf { lost }, "$frame: '$said' breaks a word".takeIf { split })
    }

    companion object {
        private const val STAGE = "stage"
        private const val TODAY = 20_810L
        private const val SHEET_HEIGHT = 7_000
        private const val LONG_LABEL = "Books that I have finished reading so far"

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} x{1} {2}dp dark={3}")
        fun cases(): List<Array<Any>> = listOf("en", "ru", "hi").flatMap { lang ->
            listOf(360, 412).flatMap { width ->
                listOf(1f, 1.3f, 1.5f, 2f).flatMap { scale -> listOf(false, true).map { arrayOf<Any>(lang, scale, width, it) } }
            }
        }
    }
}

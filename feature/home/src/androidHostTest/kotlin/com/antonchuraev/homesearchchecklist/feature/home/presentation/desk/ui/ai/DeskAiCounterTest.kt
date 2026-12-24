package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiAccent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiDraftUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiDrawing
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiInputProblem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiMeasure
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiObject
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiPhase
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiRecipe
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiSheetData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiSource
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiStudioUi
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskItemActions
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskTileEnv
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.datetime.TimeZone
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
 * The counter near the limit of the words (FEATURE_SPEC ai-widget-2026-12-23 §2.3): when it is there, and that nothing
 * moves for it. Frames: `build/ux-report/desk-ai/counter_ru_fs{10,20}_360.png`, from the top: the sheet near the limit,
 * the sheet after a cut, the Change panel near the limit.
 *
 *   ./gradlew :feature:home:testAndroidHostTest --tests "com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.DeskAiCounterTest"
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskAiCounterTest {

    @get:Rule
    val rule = createEmptyComposeRule()

    private val input = DeskAiStudioUi(open = true, buildCost = 20, editCost = 5, balance = 80)
    private var studio by mutableStateOf(input)
    private var cutShown by mutableStateOf(false)

    private fun stage(fontScale: Float, block: () -> Unit) {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag("ru"))
        RuntimeEnvironment.setQualifiers("ru-w360dp-h3000dp-port-xhdpi")
        RuntimeEnvironment.setFontScale(fontScale)
        try {
            ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    activity.setContent {
                        AppTheme(darkTheme = false) {
                            CompositionLocalProvider(LocalReducedMotion provides true) {
                                val env = remember { DeskTileEnv(TODAY * 86_400_000L, TimeZone.UTC, DeskDensity.of(fontScale), {}, DeskItemActions.Preview, skeletonDelayMillis = 0L) }
                                Column(
                                    Modifier.width(360.dp).background(AppSurface.ground()).testTag("stage"),
                                    verticalArrangement = Arrangement.spacedBy(16.dp),
                                ) {
                                    Box(Modifier.background(AppSurface.card()).padding(top = 12.dp).testTag("sheet")) { DeskAiDescribeContent(studio, env, {}, {}) }
                                    if (cutShown) {
                                        val cut = input.copy(phase = DeskAiPhase.Input(text(300), DeskAiInputProblem.TooLong))
                                        Box(Modifier.background(AppSurface.card()).padding(top = 12.dp)) { DeskAiDescribeContent(cut, env, {}, {}) }
                                    }
                                    DeskAiBar(input.copy(phase = DeskAiPhase.Draft(draft)), changing = true, {}, {}, {})
                                }
                            }
                        }
                    }
                }
                rule.waitForIdle()
                block()
            }
        } finally {
            Locale.setDefault(previous)
        }
    }

    private val tile = DeskTileData.Ai(
        recipe = DeskAiRecipe("w_1", "Прочитано книг", DeskAiMeasure.Done, DeskAiAccent.Lilac, DeskAiObject.Shelf, DeskAiSource.List),
        content = DeskAiContent.Ready(number = 14, drawing = DeskAiDrawing(14), sheet = DeskAiSheetData.Rows(emptyList())),
    )
    private val draft = DeskAiDraftUi(tile, DeskTileSize.Square, listTitle = "Книги", newListName = null)

    private fun text(length: Int) = "Сколько книг я прочитал за этот год ".repeat(10).take(length)

    private fun show(words: String) {
        rule.runOnIdle { studio = input.copy(phase = DeskAiPhase.Input(words)) }
        rule.waitForIdle()
    }

    private fun height(tag: String) = rule.onNodeWithTag(tag).fetchSemanticsNode().size.height

    private fun change(words: String) {
        rule.onNodeWithTag("desk_ai_change_field").performTextReplacement(words)
        rule.waitForIdle()
    }

    private fun nothingMoves(fontScale: Float) = stage(fontScale) {
        show(text(269))
        change(text(269))
        rule.onAllNodesWithText("/300", substring = true).assertCountEquals(0)
        val sheet = height("sheet")
        val bar = height(DESK_AI_BAR_TAG)

        // One more letter; the same number of lines in both.
        show(text(270))
        rule.onAllNodesWithText("270/300").assertCountEquals(1)
        change(text(270))
        rule.onAllNodesWithText("270/300").assertCountEquals(if (fontScale > 1.2f) 1 else 2)
        assertEquals("the sheet", sheet, height("sheet"))
        assertEquals("the panel", bar, height(DESK_AI_BAR_TAG))

        cutShown = true
        show(text(285))
        change(text(285))
        rule.onNodeWithTag("stage").captureRoboImage(
            filePath = "build/ux-report/desk-ai/counter_ru_fs${(fontScale * 10).toInt()}_360.png",
            roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
        )
    }

    @Test
    fun nothingMovesForIt() = nothingMoves(1f)

    @Test
    fun nothingMovesForItInLargeType() = nothingMoves(2f)

    /** The limit is in code points, and so is the counter: an emoji is one of 300. */
    @Test
    fun anEmojiCountsAsOne() = stage(1f) {
        show("\uD83D\uDCDA".repeat(285))
        rule.onAllNodesWithText("285/300").assertCountEquals(1)
    }

    private companion object {
        const val TODAY = 20_810L
    }
}

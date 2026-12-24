package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskCellRect
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPackedTile
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPlacement
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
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
 * The square Quick capture: its snapshot has a photo's proportions, neither a post nor a strip (owner, 2026-12-23),
 * each of the three things is at least 48dp to tap, and every word stands whole. Frames: `build/ux-report/desk-capture/`.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskCaptureSquareTest(private val lang: String, private val fontScale: Float, private val width: Float, private val size: DeskTileSize) {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @Test
    fun aPhotoThreeTargetsAndWholeWords() {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag(lang))
        RuntimeEnvironment.setQualifiers("$lang-w411dp-h843dp-port-xhdpi")
        RuntimeEnvironment.setFontScale(fontScale)
        try {
            ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
                scenario.onActivity { it.setContent { AppTheme { CompositionLocalProvider(LocalReducedMotion provides true) { Tile() } } } }
                composeRule.waitForIdle()
                composeRule.onNodeWithTag(TILE).captureRoboImage(
                    filePath = "build/ux-report/desk-capture/${size}_${lang}_fs${(fontScale * 10).toInt()}_${width.toInt()}.png",
                    roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
                )
                assertEquals("", problems().joinToString("\n"))
            }
        } finally {
            Locale.setDefault(previous)
        }
    }

    @androidx.compose.runtime.Composable
    private fun Tile() {
        val density = DeskDensity.of(fontScale)
        DeskTile(
            packed = DeskPackedTile(DeskPlacement(id = 1L, kind = DeskTileKind.QuickCapture, size = size, order = 0), size, DeskCellRect(0, 0, size.cols, size.rows)),
            content = DeskTileContent.Ready(DeskTileData.QuickCapture),
            env = DeskTileEnv(DeskFixtures.NowMorning, DeskFixtures.Tz, density, onIntent = {}, actions = DeskItemActions.Preview, skeletonDelayMillis = 0L),
            modifier = Modifier.requiredSize(width.dp, deskRowUnit(density) * size.rows + DeskGutter * (size.rows - 1)).testTag(TILE),
        )
    }

    private fun problems(): List<String> {
        val out = mutableListOf<String>()
        val inTile: SemanticsMatcher = hasAnyAncestor(hasTestTag(TILE))
        val things = composeRule.onAllNodes(hasClickAction() and inTile, useUnmergedTree = true).fetchSemanticsNodes()
        if (things.size != 3) out += "${things.size} things to tap"
        val dp = composeRule.density.density
        val sizes = things.map { it.size.width / dp to it.size.height / dp }
        sizes.forEach { (w, h) -> if (w < 47.5f || h < 47.5f) out += "a target is ${w}x$h dp" }
        if (size == DeskTileSize.Square) {
            // Paper around the picture: 6dp at the sides and on top, 34dp with the name.
            val (w, h) = sizes.first()
            val ratio = (w - 12f) / (h - 40f)
            if (ratio !in 0.65f..1.8f) out += "the picture is ${w - 12f}x${h - 40f} dp"
        }
        val texts = composeRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult) and inTile, useUnmergedTree = true).fetchSemanticsNodes()
        if (texts.size != 4) out += "${texts.size} texts"
        texts.map { it.layout() }.forEach { l ->
            val said = l.layoutInput.text.text
            if ((0 until l.lineCount).any(l::isLineEllipsized) || l.getLineEnd(l.lineCount - 1) < said.length) out += "'$said' is cut"
            (0 until l.lineCount - 1).map(l::getLineEnd).forEach { if (said[it - 1].isLetterOrDigit() && said[it].isLetterOrDigit()) out += "'$said' breaks a word" }
        }
        return out
    }

    private fun SemanticsNode.layout(): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.first()
    }

    companion object {
        private const val TILE = "capture_tile"

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} x{1} {2}dp {3}")
        fun cases(): List<Array<Any>> = listOf("en", "ru", "hi").flatMap { lang ->
            listOf(1f, 1.3f).flatMap { scale ->
                // 360, 375 and 412dp screens; Large is what a lone square grows to past the usual font size.
                listOf(160f, 167.5f, 186f).map { arrayOf<Any>(lang, scale, it, DeskTileSize.Square) } +
                    listOf(arrayOf<Any>(lang, scale, 343f, DeskTileSize.Large), arrayOf<Any>(lang, scale, 343f, DeskTileSize.Wide))
            }
        }
    }
}

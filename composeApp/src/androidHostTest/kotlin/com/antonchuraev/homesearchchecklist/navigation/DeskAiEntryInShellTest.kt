package com.antonchuraev.homesearchchecklist.navigation

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.desingsystem.theme.LocalReducedMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskCellRect
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskEditEntry
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskEditMode
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHeadline
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskOpKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPackResult
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPackedTile
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskPlacement
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskSnackbar
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileSize
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ai.DeskAiEntry
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskItemActions
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.DeskLocalUi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.RoborazziTaskType
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * The ways in to an own widget in the REAL shell with the real desk: the plate grows by the row, the desk and its
 * snackbar end above it, the last cell scrolls clear of it, every word stands whole, and Edit Home takes both away.
 * Frames: `build/ux-report/desk-ai-entry/`.
 *
 *   ./gradlew :composeApp:testAndroidHostTest --tests "com.antonchuraev.homesearchchecklist.navigation.DeskAiEntryInShellTest"
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DeskAiEntryInShellTest(private val lang: String, private val fontScale: Float, private val width: Int, private val dark: Boolean) {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    private var desk by mutableStateOf(desk())
    private val sent = mutableListOf<DeskIntent>()

    @Test
    fun rowAndPlace() {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag(lang))
        RuntimeEnvironment.setQualifiers("$lang-w${width}dp-h${if (width == 360) 800 else 915}dp-port-xhdpi")
        RuntimeEnvironment.setFontScale(fontScale)
        try {
            ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
                scenario.onActivity { it.setContent { Shell() } }
                composeRule.waitForIdle()
                shoot("top")
                val row = bounds(ROW)
                assertTrue("the row is ${row.height / dp}dp high", row.height >= 60 * dp - 1)
                assertTrue("the desk ends at ${bounds(DESK).bottom}, the row starts at ${row.top}", bounds(DESK).bottom <= row.top)

                repeat(6) { composeRule.onNode(hasScrollAction()).performTouchInput { swipeUp() } }
                composeRule.waitForIdle()
                shoot("end")
                val free = bounds(DESK).bottom - bounds(PLACE).bottom
                assertTrue("${free / dp}dp under the place", free >= 16 * dp - 1)
                assertEquals("", (cut(ROW) + cut(PLACE)).joinToString("\n"))

                composeRule.onNodeWithTag(PLACE).performClick()
                composeRule.onNodeWithTag(ROW).performClick()
                val opened = listOf(DeskAiEntry.Desk, DeskAiEntry.AskRow).map { DeskIntent.Ai(DeskAiAction.Open(it)) }
                assertEquals(opened, sent.filterIsInstance<DeskIntent.Ai>())

                composeRule.runOnUiThread { desk = desk().copy(snackbar = DeskSnackbar(opId = 1, kind = DeskOpKind.Remove, subject = "Projects")) }
                composeRule.waitForIdle()
                shoot("snackbar")

                composeRule.runOnUiThread { desk = desk().copy(editMode = DeskEditMode(DeskEditEntry.Overflow)) }
                composeRule.waitForIdle()
                composeRule.onNodeWithTag(ROW).assertDoesNotExist()
                composeRule.onNodeWithTag(PLACE).assertDoesNotExist()
            }
        } finally {
            Locale.setDefault(previous)
        }
    }

    @androidx.compose.runtime.Composable
    private fun Shell() = AppTheme(darkTheme = dark) {
        CompositionLocalProvider(LocalReducedMotion provides true) {
            V2NavigationShell(
                selectedTab = V2Destination.Inbox,
                onNavigate = {},
                onOpenChat = {},
                onOpenSettings = {},
                onOpenUpdates = {},
                onOpenChatVoice = {},
                onOpenChatAttach = {},
                onStartVoiceCall = {},
            ) {
                Box(Modifier.fillMaxSize().background(AppSurface.ground()).testTag(DESK)) {
                    DeskContent(
                        state = desk,
                        onIntent = { sent += it },
                        actions = DeskItemActions.Preview,
                        nowMillis = 0L,
                        local = DeskLocalUi(),
                        onLocalChange = {},
                        skeletonDelayMillis = 0L,
                    )
                }
            }
        }
    }

    private val dp get() = composeRule.density.density

    private fun bounds(tag: String): Rect = composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    private fun shoot(name: String) = composeRule.onRoot().captureRoboImage(
        filePath = "build/ux-report/desk-ai-entry/${lang}_fs${(fontScale * 10).toInt()}_$width${if (dark) "_dark" else ""}_$name.png",
        roborazziOptions = RoborazziOptions(taskType = RoborazziTaskType.Record),
    )

    /** Texts under [tag] that lost a letter or were broken inside a word. */
    private fun cut(tag: String): List<String> {
        val texts = composeRule.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult) and hasAnyAncestor(hasTestTag(tag)),
            useUnmergedTree = true,
        ).fetchSemanticsNodes()
        if (texts.size != 2) return listOf("$tag: ${texts.size} texts")
        return texts.map { it.layout() }.flatMap { l ->
            val said = l.layoutInput.text.text
            // Not hasVisualOverflow: it is also true for a text narrower than the room it was measured in.
            val lost = l.didOverflowHeight || l.getLineEnd(l.lineCount - 1) < said.length || l.isLineEllipsized(l.lineCount - 1) ||
                (0 until l.lineCount).any { l.getLineRight(it) > l.size.width + 1 }
            val broken = (0 until l.lineCount - 1).map(l::getLineEnd).any { said[it - 1].isLetterOrDigit() && said[it].isLetterOrDigit() }
            listOfNotNull("'$said' is cut".takeIf { lost }, "'$said' breaks a word".takeIf { broken })
        }
    }

    private fun SemanticsNode.layout(): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.first()
    }

    companion object {
        private const val DESK = "desk"
        private const val ROW = "desk_ai_row"
        private const val PLACE = "desk_ai_place"

        /** Three tiles without data of their own: enough to reach past the fold. */
        private fun desk(): DeskScreenState.Content {
            val size = DeskTileSize.Large
            val tiles = List(3) { i ->
                DeskPackedTile(
                    DeskPlacement(id = i + 1L, kind = DeskTileKind.QuickCapture, size = size, order = i),
                    size,
                    DeskCellRect(0, i * size.rows, size.cols, size.rows),
                )
            }
            return DeskScreenState.Content(
                todayEpochDay = 0L,
                headline = DeskHeadline.NothingPlanned,
                pack = DeskPackResult(tiles, emptyList(), tiles.size * size.rows),
                tiles = tiles.associate { it.placement.id to DeskTileContent.Ready(DeskTileData.QuickCapture) },
                isEmpty = false,
                briefEnabled = false,
                aiWidgetAvailable = true,
            )
        }

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} x{1} {2}dp dark={3}")
        fun cases(): List<Array<Any>> = listOf("en", "ru", "hi").flatMap { lang ->
            listOf(360, 412).flatMap { width ->
                listOf(1f, 1.3f, 1.5f, 2f).flatMap { scale -> listOf(false, true).map { arrayOf<Any>(lang, scale, width, it) } }
            }
        }
    }
}

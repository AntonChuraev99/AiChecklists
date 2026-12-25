package com.antonchuraev.homesearchchecklist.feature.home.presentation.hints

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeHeaderScene
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeView
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.DESK_AI_PLACE_TAG
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.ai.DeskAiRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxPage
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxTask
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Locale

/**
 * Every hint on the real pages of the Home tab, over a stand-in of the shell's plate (DESIGN_SPEC
 * home-hints-2026-12-23 §16): the words are whole, the row stands 12dp above the plate and below the switch, and the
 * last task and the last tile scroll clear of it. Frames, the hints side by side: `build/ux-report/home-hints/`.
 *
 *   ./gradlew :feature:home:testAndroidHostTest --tests "com.antonchuraev.homesearchchecklist.feature.home.presentation.hints.HomeHintMatrixTest"
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeHintMatrixTest(private val lang: String, private val fontScale: Float, private val width: Int, private val dark: Boolean) {

    @get:Rule
    val rule = createEmptyComposeRule()

    private val scene = HomeHeaderScene()
    private val defaultLocale = Locale.getDefault()

    @Before
    fun setUp() = scene.startKoinStubs()

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        stopKoin()
    }

    @Test
    fun hints() {
        Locale.setDefault(Locale.forLanguageTag(lang))
        RuntimeEnvironment.setQualifiers("$lang-w${width}dp-h${if (width == 360) 780 else 915}dp-port-xhdpi")
        scene.widthDp = width
        scene.fontScale = fontScale
        scene.dark = dark
        scene.reducedMotion = true
        scene.inbox = longInbox()
        scene.desk = HomeHeaderScene.deskContentRu().copy(aiWidgetAvailable = true)
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { it.setContent { scene.OverPlate() } }
            rule.waitForIdle()
            val frames = Hints.mapIndexed { i, (id, view) ->
                change {
                    scene.host.hint = null
                    scene.pane = if (view == HomeView.Desk) HomeHeaderScene.DESK else HomeHeaderScene.LIST
                }
                change { scene.host.hint = HomeHintUi(id, view, showId = i + 1L) }
                checkRow("$id on $view")
                val frame = rule.onNodeWithTag(STAGE).captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
                // Once per page, after its frame is taken.
                if (id == HomeHintId.Switch && view == HomeView.Inbox) {
                    scrollToEnd()
                    assertClear("the last task", rule.onNodeWithText(LAST_TASK, useUnmergedTree = true).fetchSemanticsNode())
                }
                if (id == HomeHintId.Phone) {
                    scrollToEnd()
                    assertClear("the last tile", rule.onNodeWithTag(DESK_AI_PLACE_TAG).fetchSemanticsNode())
                }
                frame
            }
            save(frames)
        }
    }

    private fun change(block: () -> Unit) {
        rule.runOnUiThread(block)
        rule.waitForIdle()
    }

    private fun checkRow(name: String) {
        val page = bounds(HomeHeaderScene.TAG)
        val row = bounds(HOME_HINT_TAG)
        val dp = rule.density.density
        assertEquals("$name: gap above the plate", 12f, (page.bottom - row.bottom) / dp, 1f)
        assertEquals("$name: start margin", 16f, (row.left - page.left) / dp, 1f)
        assertEquals("$name: end margin", 16f, (page.right - row.right) / dp, 1f)
        assertTrue("$name: ${row.height / dp}dp high", row.height / dp >= 63f)
        val switch = bounds("desk_view_toggle_list")
        assertTrue("$name: the row starts at ${row.top}, the switch ends at ${switch.bottom}", row.top > switch.bottom)
        assertEquals(name, "", broken().joinToString("\n"))
    }

    /** Swipes over the page itself, above the row. */
    private fun scrollToEnd() {
        repeat(12) { rule.onNodeWithTag(HomeHeaderScene.TAG).performTouchInput { swipeUp(startY = height * 0.45f, endY = height * 0.2f) } }
        rule.waitForIdle()
    }

    private fun assertClear(what: String, node: SemanticsNode) {
        val bottom = node.positionInRoot.y + node.size.height
        val top = bounds(HOME_HINT_TAG).top
        assertTrue("$what ends at $bottom, the hint starts at $top", bottom <= top)
    }

    private fun bounds(tag: String): Rect = rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    /** Words of the row that lost letters, are cut, or are broken in the middle. */
    private fun broken(): List<String> {
        val nodes = rule.onAllNodes(
            SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult) and hasAnyAncestor(hasTestTag(HOME_HINT_TAG)),
            useUnmergedTree = true,
        ).fetchSemanticsNodes()
        if (nodes.size != 2) return listOf("${nodes.size} texts instead of 2")
        val row = bounds(HOME_HINT_TAG)
        return nodes.flatMap { node ->
            val layout = node.layout()
            val said = layout.layoutInput.text.text
            val last = layout.lineCount - 1
            val lost = layout.isLineEllipsized(last) || layout.getLineEnd(last) < said.length || layout.getLineBottom(last) > layout.size.height + 1f
            val inside = node.positionInRoot.y >= row.top && node.positionInRoot.y + node.size.height <= row.bottom
            val split = (0 until last).map(layout::getLineEnd).any { said[it - 1].isLetterOrDigit() && said[it].isLetterOrDigit() }
            listOfNotNull(
                "'$said' is cut".takeIf { lost },
                "'$said' sticks out of the row".takeIf { !inside },
                "'$said' breaks a word".takeIf { split },
            )
        }
    }

    private fun SemanticsNode.layout(): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.first()
    }

    private fun save(frames: List<Bitmap>) {
        val gap = 24
        val sheet = Bitmap.createBitmap(frames.sumOf { it.width + gap } + gap, frames.maxOf { it.height } + gap * 2, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet).apply { drawColor(android.graphics.Color.GRAY) }
        frames.forEachIndexed { i, frame -> canvas.drawBitmap(frame, gap + i * (frame.width + gap).toFloat(), gap.toFloat(), null) }
        val name = "${lang}_fs${(fontScale * 10).toInt()}_$width${if (dark) "_dark" else ""}.png"
        val file = File("build/ux-report/home-hints/$name").apply { parentFile!!.mkdirs() }
        file.outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    companion object {
        private const val LAST_TASK = "Last task"
        private val Hints = listOf(
            HomeHintId.Switch to HomeView.Inbox,
            HomeHintId.Switch to HomeView.Desk,
            HomeHintId.Add to HomeView.Desk,
            HomeHintId.Phone to HomeView.Desk,
            HomeHintId.Cloud to HomeView.Inbox,
        )

        private fun longInbox() = HomeHeaderScene.inboxContent().let { content ->
            val first = content.pages.first()
            val tasks = List(11) { "Task ${it + 1}" } + LAST_TASK
            val page = InboxPage(first.checklistId, first.title, first.isInbox, tasks.map { InboxTask(ChecklistFillItem(text = it, checked = false)) })
            content.copy(pages = listOf(page) + content.pages.drop(1))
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

internal const val STAGE = "stage"

/**
 * The scene as the shell hosts it: the page ends where the plate begins, and on the widgets the plate is higher by
 * the way in to an own widget. That the real shell does so is `DeskAiEntryInShellTest`'s business.
 */
@Composable
internal fun HomeHeaderScene.OverPlate() {
    val base = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
        AppTheme(darkTheme = dark) {
            Column(Modifier.requiredWidth(widthDp.dp).fillMaxHeight().background(AppSurface.ground()).testTag(STAGE)) {
                Box(Modifier.weight(1f)) { Content() }
                Column(Modifier.background(AppSurface.bottomChrome(), AppShapeTokens.SheetTop)) {
                    if (pane.desk) DeskAiRow(onClick = {})
                    Spacer(Modifier.height(132.dp))
                }
            }
        }
    }
}

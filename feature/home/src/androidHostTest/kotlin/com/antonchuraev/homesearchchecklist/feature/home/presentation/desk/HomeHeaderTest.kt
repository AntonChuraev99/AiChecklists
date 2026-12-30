package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import androidx.activity.ComponentActivity
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import kotlin.math.abs

/** The Home tab's one header with the list ⇄ widgets switch (DESIGN_SPEC home-header-2026-12-23, A). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeHeaderTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val scene = HomeHeaderScene()
    private val defaultLocale = Locale.getDefault()

    @Before
    fun setUp() {
        Locale.setDefault(Locale.forLanguageTag("ru-RU"))
        scene.startKoinStubs()
    }

    @After
    fun tearDown() {
        Locale.setDefault(defaultLocale)
        stopKoin()
    }

    private fun show() {
        rule.setContent { scene.Content() }
        rule.waitForIdle()
    }

    private fun node(tag: String): SemanticsNode = rule.onNodeWithTag(tag).fetchSemanticsNode()

    /** The unclipped right edge: a node pushed out of the frame must not pass by being clipped to it. */
    private val SemanticsNode.left get() = positionInRoot.x
    private val SemanticsNode.right get() = positionInRoot.x + size.width

    // ── Geometry ──────────────────────────────────────────────────────────────

    @Test
    fun noHeaderControlLeavesTheEdge_andTheSwitchKeepsItsPlace_atEveryWidthAndFontScale() {
        show()
        for (width in listOf(320, 360, 412)) for (scale in listOf(1f, 1.3f, 1.5f, 2f)) {
            scene.widthDp = width
            scene.fontScale = scale
            val tops = listOf(HomeHeaderScene.LIST, HomeHeaderScene.DESK).map { pane ->
                scene.pane = pane
                rule.waitForIdle()
                val name = "${width}dp × $scale, desk = ${pane.desk}"
                val frame = node(HomeHeaderScene.TAG)
                val list = node("desk_view_toggle_list")
                val desk = node("desk_view_toggle_home")
                val more = rule.onNodeWithContentDescription("Ещё").assertIsDisplayed().fetchSemanticsNode()
                val px = rule.density.density
                for (n in listOf(list, desk, more)) {
                    assertTrue("$name: starts inside", n.left >= frame.left)
                    assertTrue("$name: ends inside, ${n.right} of ${frame.right}", n.right <= frame.right)
                    assertTrue("$name: 48dp high", n.touchBoundsInRoot.height >= 48 * px - 1f)
                }
                assertEquals("$name: ⋮ is whole", 48f, more.touchBoundsInRoot.width / px, 0.5f)
                // Both ⋮ stand under the switch: the list's at the end of its tabs, the desk's at the end of its line.
                assertTrue("$name: ⋮ under the switch", more.positionInRoot.y >= list.positionInRoot.y + list.size.height)
                if (pane.desk) {
                    val line = rule.onNodeWithTag("desk_open_list").assertIsDisplayed().fetchSemanticsNode()
                    assertTrue("$name: the line starts inside", line.left >= frame.left)
                    assertTrue("$name: the line stops before ⋮, ${line.right} of ${more.left}", line.right <= more.left + 0.5f)
                    assertTrue("$name: the line is 48dp high", line.touchBoundsInRoot.height >= 48 * px - 1f)
                }
                assertTrue("$name: sides do not overlap", list.right <= desk.left + 0.5f)
                assertDateWhole(name, before = list.left)
                if (!pane.desk) assertPageNamed(name)
                Triple(list.positionInRoot.y, list.left, desk.right)
            }
            assertEquals("${width}dp × $scale: one switch, one place", tops[0], tops[1])
        }
    }

    /** The date is drawn, not laid out as text, so its ink is looked for: some of it, and none in the last dp before its neighbour. */
    private fun assertDateWhole(name: String, before: Float) {
        val frame = rule.onNodeWithTag(HomeHeaderScene.TAG).captureToImage().toPixelMap()
        val left = node(HomeHeaderScene.TAG).left
        val end = (before - left).toInt()
        val ground = frame[2, 2]
        fun ink(xs: IntRange) = xs.any { x -> (0 until (64 * rule.density.density).toInt()).any { y -> frame[x, y] != ground } }
        assertTrue("$name: no date", ink(0 until end - 4))
        assertFalse("$name: the date runs into its neighbour", ink(end - 3 until end))
    }

    /** Where am I: the selected tab says the page's name, whole. */
    private fun assertPageNamed(name: String) {
        val lines = mutableListOf<TextLayoutResult>()
        rule.onNode(hasText("Входящие") and isSelected(), useUnmergedTree = false).assertIsDisplayed()
        rule.onNode(hasText("Входящие") and hasAnyAncestor(isSelected()), useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(lines) }
        assertFalse("$name: the page's name is cut", lines.first().isLineEllipsized(0))
        val tab = rule.onNode(hasText("Входящие") and isSelected()).fetchSemanticsNode()
        assertTrue("$name: the page's name leaves the row", tab.boundsInRoot.width >= tab.size.width - 1f)
    }

    @Test
    fun switch_dropsItsWords_onlyWhereTheTitleWouldGetTooLittle() {
        show()
        fun openWidthDp(): Float {
            rule.waitForIdle()
            return node("desk_view_toggle_list").size.width / rule.density.density
        }
        scene.fontScale = 1.3f
        assertTrue("words at 412dp × 1.3", openWidthDp() > 100f)
        scene.widthDp = 360
        assertTrue("words at 360dp × 1.3", openWidthDp() > 100f)
        // The desk's ⋮ left the header for the desk's line, so the date needs less and 320dp keeps the words.
        scene.widthDp = 320
        assertTrue("words at 320dp × 1.3", openWidthDp() > 100f)
        scene.widthDp = 280
        assertEquals("glyphs only at 280dp × 1.3", 52f, openWidthDp(), 0.6f)
    }

    // ── Roles ─────────────────────────────────────────────────────────────────

    @Test
    fun oneSwitch_oneMenu_onBothViews_creditsChipOnTheDeskOnly() {
        show()
        rule.onNodeWithTag("desk_view_toggle_list").assertIsSelected()
        rule.onAllNodesWithTag("desk_more_options").assertCountEquals(0) // the list's ⋮ must not carry it
        // The list gives the chip's room to the project tabs (owner, 2026-12-27).
        rule.onAllNodesWithContentDescription("Кредитов: 80").assertCountEquals(0)

        rule.onNodeWithTag("desk_view_toggle_home").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("desk_view_toggle_home").assertIsSelected()
        rule.onNodeWithTag("desk_view_toggle_list").assertIsNotSelected()
        rule.onAllNodesWithTag("desk_more_options").assertCountEquals(1)
        rule.onAllNodesWithContentDescription("Кредитов: 80").assertCountEquals(1)
    }

    @Test
    fun deskMenu_everyItemReachesTheDesk() {
        scene.pane = HomeHeaderScene.DESK
        show()
        fun click(item: String) {
            rule.onNodeWithTag("desk_more_options").performClick()
            rule.waitForIdle()
            rule.onNodeWithText(item).performClick()
            rule.waitForIdle()
        }
        click("Настройки главной")
        assertEquals(listOf<DeskIntent>(DeskIntent.OpenHomeSettings), scene.deskIntents)

        click("Добавить виджет")
        assertTrue(scene.deskLocal.value.galleryOpen)
        scene.deskLocal.value = scene.deskLocal.value.copy(galleryOpen = false)
        rule.waitForIdle()

        click("Изменить главную")
        assertEquals(DeskIntent.EnterEdit(DeskEditEntry.Overflow), scene.deskIntents.last())
        rule.onAllNodesWithTag("desk_edit_done").assertCountEquals(1)
    }

    @Test
    fun borrowedList_hasNoSwitch_andTheDeskComesBackWithIt() {
        scene.pane = HomeHeaderScene.DESK
        show()
        scene.pane = HomeHeaderScene.BORROWED
        rule.waitForIdle()
        rule.onAllNodesWithTag("desk_view_toggle_home").assertCountEquals(0)
        // Its own ⋮ stays, at the end of its tabs.
        rule.onNodeWithContentDescription("Ещё").assertIsDisplayed()

        scene.pane = HomeHeaderScene.DESK
        rule.waitForIdle()
        rule.onNodeWithTag("desk_view_toggle_home").assertIsSelected()
    }

    @Test
    fun editHome_replacesTheHeader() {
        scene.pane = HomeHeaderScene.DESK
        show()
        scene.desk = HomeHeaderScene.deskContent().copy(editMode = DeskEditMode(DeskEditEntry.Overflow))
        rule.waitForIdle()
        rule.onAllNodesWithTag("desk_edit_done").assertCountEquals(1)
        rule.onAllNodesWithTag("desk_view_toggle_home").assertCountEquals(0)
        rule.onAllNodesWithTag("desk_more_options").assertCountEquals(0)
    }

    @Test
    @Config(qualifiers = "w412dp-h500dp-port-xhdpi") // short: the tiles have room to scroll the header out
    fun deskHeader_scrollsAwayWithTheTiles_andTheListOneStays() {
        scene.pane = HomeHeaderScene.DESK
        show()
        runBlocking { scene.host.desk!!.scroll.scrollTo(500) }
        rule.waitForIdle()
        assertEquals("the header left the frame", 0f, node("desk_view_toggle_home").boundsInRoot.height, 0f)
        assertEquals("and the desk's line with it", 0f, node("desk_more_options").boundsInRoot.height, 0f)

        scene.pane = HomeHeaderScene.LIST
        rule.waitForIdle()
        rule.onNodeWithTag("desk_view_toggle_list").assertIsDisplayed()
    }

    // ── Motion ────────────────────────────────────────────────────────────────

    @Test
    fun reversedMidWay_everyValueCarriesOn_withItsSpeed() {
        show()
        rule.mainClock.autoAdvance = false
        val motion = scene.motion!!
        fun values() = listOf(motion.leftEdge, motion.rightEdge, motion.piece(0), motion.piece(1), motion.piece(2))
        fun step(): List<Float> {
            rule.mainClock.advanceTimeByFrame()
            return values()
        }

        scene.pane = HomeHeaderScene.DESK
        Snapshot.sendApplyNotifications()
        val frames = mutableListOf(values())
        repeat(8) { frames += step() }
        val moving = frames.last()
        assertTrue("caught in flight: $moving", moving.all { it in 0.02f..1.2f })

        scene.pane = HomeHeaderScene.LIST
        Snapshot.sendApplyNotifications()
        repeat(6) { frames += step() }
        val before = frames.zipWithNext().take(8).maxOf { (a, b) -> a.zip(b).maxOf { (x, y) -> abs(y - x) } }
        frames.zipWithNext().drop(8).forEachIndexed { i, (a, b) ->
            a.zip(b).forEach { (x, y) -> assertTrue("frame $i after the turn jumps $x → $y", abs(y - x) <= before * 1.25f) }
        }
        // The slow edge was still speeding up: with its velocity kept it runs on before it turns back.
        assertTrue("velocity was dropped at the turn", frames.drop(9).any { it[0] > moving[0] + 0.005f })

        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals(List(5) { 0f }, values())
        assertEquals(false, motion.restingDesk)
    }

    @Test
    fun reducedMotion_nothingTravels_andAShortFadeRemains() {
        scene.reducedMotion = true
        show()
        rule.mainClock.autoAdvance = false
        val motion = scene.motion!!
        scene.pane = HomeHeaderScene.DESK
        Snapshot.sendApplyNotifications()
        val seen = List(12) {
            rule.mainClock.advanceTimeByFrame()
            motion.progress to motion.deskAlpha()
        }
        assertTrue("only the two ends are ever shown: $seen", seen.all { it.first == 0f || it.first == 1f })
        assertTrue("the page fades in: $seen", seen.any { it.second in 0.05f..0.95f })
        assertEquals("and is done within ~120 ms", 1f to 1f, seen.last())
    }
}

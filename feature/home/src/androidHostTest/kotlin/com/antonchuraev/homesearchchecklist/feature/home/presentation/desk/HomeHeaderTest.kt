package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import androidx.activity.ComponentActivity
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.model.CreditsBadge
import com.antonchuraev.homesearchchecklist.feature.paywall.presentation.components.CreditsChipSource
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
        scene.credits.value = CreditsBadge(credits = 0, isPremium = false)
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
                val chip = rule.onNodeWithContentDescription("Получить кредиты").assertIsDisplayed().fetchSemanticsNode()
                val more = rule.onNodeWithContentDescription("Ещё").assertIsDisplayed().fetchSemanticsNode()
                val px = rule.density.density
                for (n in listOf(list, desk, chip, more)) {
                    assertTrue("$name: starts inside", n.left >= frame.left)
                    assertTrue("$name: ends inside, ${n.right} of ${frame.right}", n.right <= frame.right)
                    assertTrue("$name: 48dp high", n.touchBoundsInRoot.height >= 48 * px - 1f)
                }
                assertEquals("$name: ⋮ is whole", 48f, more.touchBoundsInRoot.width / px, 0.5f)
                assertTrue("$name: chip before ⋮", chip.right <= more.left + 0.5f)
                assertTrue("$name: sides do not overlap", list.right <= desk.left + 0.5f)
                if (!pane.desk) assertTitleWhole(name)
                Triple(list.positionInRoot.y, list.left, desk.right)
            }
            assertEquals("${width}dp × $scale: one switch, one place", tops[0], tops[1])
        }
    }

    private fun assertTitleWhole(name: String) {
        val lines = mutableListOf<TextLayoutResult>()
        // The project chip says "Входящие" too; the title is the heading.
        rule.onNode(hasText("Входящие") and isHeading())
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(lines) }
        assertFalse("$name: the title is cut", lines.single().isLineEllipsized(0))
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
        scene.widthDp = 320
        assertEquals("glyphs only at 320dp × 1.3", 52f, openWidthDp(), 0.6f)
    }

    /** Row 1 has no room for any date at 320dp with the long chip: the count line takes it. */
    @Test
    fun date_movesToTheCountLine_whenNoFormFitsRowOne() {
        scene.credits.value = CreditsBadge(credits = 0, isPremium = false)
        show()
        assertEquals(false, scene.host.listDateMoved)
        scene.widthDp = 320
        scene.fontScale = 1.5f
        rule.waitForIdle()
        assertEquals(true, scene.host.listDateMoved)
        rule.onAllNodes(hasText("Ср, 23 дек. · 6 задач")).assertCountEquals(1)
    }

    // ── Roles ─────────────────────────────────────────────────────────────────

    @Test
    fun oneSwitch_oneMenu_andTheChipReportsTheViewItIsOn() {
        show()
        rule.onNodeWithTag("desk_view_toggle_list").assertIsSelected()
        rule.onAllNodesWithTag("desk_more_options").assertCountEquals(0) // the list's ⋮ must not carry it
        rule.onNodeWithContentDescription("80 кредитов").performClick()

        rule.onNodeWithTag("desk_view_toggle_home").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("desk_view_toggle_home").assertIsSelected()
        rule.onNodeWithTag("desk_view_toggle_list").assertIsNotSelected()
        rule.onAllNodesWithTag("desk_more_options").assertCountEquals(1)
        rule.onNodeWithContentDescription("80 кредитов").performClick()

        assertEquals(listOf(CreditsChipSource.V2_INBOX, CreditsChipSource.V2_DESK), scene.opened)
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
        rule.onAllNodesWithContentDescription("80 кредитов").assertCountEquals(1)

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
        assertEquals("the header left the frame", 0f, node("desk_more_options").boundsInRoot.height, 0f)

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

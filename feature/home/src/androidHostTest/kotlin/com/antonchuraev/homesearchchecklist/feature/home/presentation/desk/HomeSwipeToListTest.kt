package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.LayoutDirection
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

/** A sideways swipe on the widgets goes back to the list; every other touch on them keeps its meaning. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h500dp-port-xhdpi") // short: the tiles scroll
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HomeSwipeToListTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val scene = HomeHeaderScene()

    @Before
    fun setUp() = scene.startKoinStubs()

    @After
    fun tearDown() = stopKoin()

    private fun show(rtl: Boolean = false) {
        scene.pane = HomeHeaderScene.DESK
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) { scene.Content() }
        }
        rule.waitForIdle()
    }

    /** [dx], [dy] in dp from the middle of the tiles, in [steps] of 16 ms; [hold] stops the finger before it leaves. */
    private fun swipe(dx: Int, dy: Int = 0, steps: Int = 20, hold: Boolean = true, up: Boolean = true) = touch {
        down(center)
        repeat(steps) { moveBy(Offset(dx * density / steps, dy * density / steps)) }
        if (hold) repeat(8) { advanceEventTime(16); move() }
        if (up) up()
    }

    private fun touch(block: TouchInjectionScope.() -> Unit) {
        rule.onNodeWithTag(HomeHeaderScene.TAG).performTouchInput(block)
        rule.waitForIdle()
    }

    private fun assertStayed(why: String) {
        assertEquals(why, 0, scene.swipes)
        assertTrue(why, scene.pane.desk)
        assertEquals(why, 1f, scene.motion!!.progress, 0f)
        assertEquals(why, true, scene.motion!!.restingDesk)
    }

    private fun assertOnList(why: String) {
        assertEquals(why, 1, scene.swipes)
        assertFalse(why, scene.pane.desk)
        assertEquals(why, false, scene.motion!!.restingDesk)
        assertEquals(why, 0f, scene.motion!!.progress, 0f)
    }

    @Test
    fun right_goesBackToTheList() {
        show()
        swipe(120)
        assertOnList("right")
    }

    @Test
    fun left_goesBackToTheList() {
        show()
        swipe(-120)
        assertOnList("left")
    }

    @Test
    fun thePagesFollowTheFinger_eitherWay_andInRtl() {
        show()
        for (dx in listOf(60, -60)) {
            swipe(dx, up = false)
            val motion = scene.motion!!
            assertEquals("$dx: progress follows the travel", 1f - 60f / 160f, motion.progress, 0.12f)
            assertTrue("$dx: the desk moves with the finger", motion.deskShift() * dx > 0f)
            assertTrue("$dx: the list comes from the other side", motion.listShift() * dx < 0f)
            touch { up() }
        }
        assertStayed("two short pulls")
    }

    @Test
    fun rtl_mirrors() {
        show(rtl = true)
        swipe(60, up = false)
        // Shifts are in units of the end side, which is the left here.
        assertTrue("the desk moves right, to the start side", scene.motion!!.deskShift() < 0f)
        touch { up() }
        swipe(-120)
        assertOnList("left in RTL")
    }

    @Test
    fun aShortSlowPull_springsBack() {
        show()
        swipe(60)
        assertStayed("60dp")
    }

    @Test
    fun aFlick_isEnough_andAFlickBackIsNot() {
        show()
        touch {
            down(center)
            repeat(8) { moveBy(Offset(12 * density, 0f)) }
            repeat(4) { moveBy(Offset(-12 * density, 0f)) }
            up()
        }
        assertStayed("flicked back")
        swipe(60, steps = 4, hold = false)
        assertOnList("60dp flick")
    }

    @Test
    fun vertical_andDiagonal_scrollTheTiles() {
        show()
        swipe(-30, -120)
        assertTrue("scrolled", scene.host.desk!!.scroll.value > 0)
        assertStayed("vertical")
        swipe(-100, -90)
        assertStayed("diagonal")
    }

    @Test
    fun onceSideways_aDriftDoesNotScroll() {
        show()
        touch {
            down(center)
            repeat(6) { moveBy(Offset(10 * density, 0f)) }
            repeat(6) { moveBy(Offset(0f, -10 * density)) }
        }
        assertEquals(0, scene.host.desk!!.scroll.value)
        touch { up() }
    }

    @Test
    fun editHome_andAnOpenTileMenu_keepTheDesk() {
        show()
        scene.desk = HomeHeaderScene.deskContent().copy(editMode = DeskEditMode(DeskEditEntry.Overflow))
        rule.waitForIdle()
        swipe(150)
        assertStayed("Edit Home")
        scene.desk = HomeHeaderScene.deskContent()
        val tile = HomeHeaderScene.deskContent().pack.tiles.first().placement.id
        scene.deskLocal.value = scene.deskLocal.value.copy(menuTileId = tile)
        rule.waitForIdle()
        swipe(150)
        assertStayed("tile menu")
    }

    @Test
    fun borrowedList_doesNotSwipe() {
        show()
        scene.pane = HomeHeaderScene.BORROWED
        rule.waitForIdle()
        swipe(150)
        assertEquals(0, scene.swipes)
        assertTrue(scene.pane.transient)
    }

    @Test
    fun aLongPressedTile_isStillTheTiles() {
        show()
        touch {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            repeat(10) { moveBy(Offset(12 * density, 0f)) }
            up()
        }
        assertStayed("dragging a tile")
    }

    @Test
    fun aTouchInTheSystemsBackStrip_isLeftAlone() {
        val released = mutableListOf<Float>()
        rule.setContent {
            Box(
                Modifier.testTag(HomeHeaderScene.TAG).fillMaxSize().pointerInput(Unit) {
                    detectSwipeToList({ 40 }, { true }, { 0f }, {}, { dx, _ -> released += dx })
                },
            )
        }
        fun pull(from: TouchInjectionScope.() -> Float, by: Float) = touch {
            down(Offset(from(), centerY))
            repeat(10) { moveBy(Offset(by, 0f)) }
            up()
        }
        pull({ 30f }, 20f)
        pull({ right - 30f }, -20f)
        assertEquals("from either edge", emptyList<Float>(), released)
        pull({ 60f }, 20f)
        pull({ right - 60f }, -20f)
        assertEquals("past the strips", listOf(true, false), released.map { it > 0f })
    }

    /** The list peeks out under the finger: that is not a visit to it yet. */
    @Test
    fun aPullThatSpringsBack_doesNotCountTheListAsSeen() {
        show()
        swipe(60)
        assertStayed("60dp")
        assertEquals(emptyList<String>(), scene.screenViews)
        swipe(120)
        assertOnList("120dp")
        assertEquals("one visit", 1, scene.screenViews.size)
    }

    @Test
    fun aCancelledTouch_changesNothing() {
        show()
        touch {
            down(center)
            repeat(12) { moveBy(Offset(10 * density, 0f)) }
            cancel()
        }
        assertStayed("cancelled")
    }

    @Test
    fun reducedMotion_swipes_withoutTravel() {
        scene.reducedMotion = true
        show()
        swipe(60, up = false)
        assertEquals("nothing follows the finger", 1f, scene.motion!!.progress, 0f)
        touch { up() }
        assertStayed("short")
        swipe(120)
        assertOnList("reduced")
    }

    @Test
    fun fromTheListThereIsNoSwipe() {
        show()
        swipe(120)
        swipe(120)
        assertEquals(1, scene.swipes)
        rule.onAllNodesWithTag("desk_view_toggle_list").fetchSemanticsNodes().single()
    }
}

package com.antonchuraev.homesearchchecklist.navigation

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.antonchuraev.homesearchchecklist.desingsystem.chrome.PlateAddActionEffect
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What the plate's buttons do on each tab, through the real shell. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2PlateActionsTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var tab by mutableStateOf(V2Destination.Inbox)
    private var screenRegisters by mutableStateOf(true)
    private val calls = mutableListOf<String>()

    private fun shell() {
        rule.setContent {
            AppTheme {
                V2NavigationShell(
                    selectedTab = tab,
                    onNavigate = { calls += it },
                    onOpenChat = { calls += "chat" },
                    onOpenSettings = {},
                    onOpenUpdates = {},
                    onOpenChatVoice = { calls += "voice" },
                    onStartVoiceCall = { calls += "call" },
                    onAddTask = { calls += "inbox" },
                    content = {
                        if (screenRegisters) PlateAddActionEffect { calls += "screen" }
                        Box(Modifier.fillMaxSize().testTag("screen"))
                    },
                )
            }
        }
        rule.waitForIdle()
    }

    private fun tapped(on: String, tag: String = "plate_add_task"): List<String> {
        tab = on
        calls.clear()
        rule.waitForIdle()
        rule.onNodeWithTag(tag).performClick()
        rule.waitForIdle()
        return calls.toList()
    }

    @Test
    fun addTask_goesToTheScreenOnInboxAndCalendar_andToTheInboxElsewhere() {
        shell()
        assertEquals(listOf("screen"), tapped(V2Destination.Inbox))
        assertEquals(listOf("screen"), tapped(V2Destination.Calendar))
        assertEquals(listOf("inbox"), tapped(V2Destination.Projects))
        assertEquals(listOf("inbox"), tapped(V2Destination.Overview))
    }

    @Test
    fun addTask_worksWhenTheScreenRegisteredNothing() {
        screenRegisters = false
        shell()
        assertEquals(listOf("inbox"), tapped(V2Destination.Inbox))
    }

    @Test
    fun cloudOpensTheChat_longPressIsVoice_andTheHandsetCalls() {
        shell()
        assertEquals(listOf("chat"), tapped(V2Destination.Inbox, "ask_pill_cloud"))
        assertEquals(listOf("call"), tapped(V2Destination.Inbox, "ask_pill_call"))
        calls.clear()
        rule.onNodeWithTag("ask_pill_cloud").performTouchInput { longClick() }
        rule.waitForIdle()
        assertEquals(listOf("voice"), calls.toList())
    }

    @Test
    fun fourTabs_oneSelected() {
        tab = V2Destination.Projects
        shell()
        val tabs = rule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
        tabs.assertCountEquals(4)
        tabs[2].assertIsSelected()
    }

    @Test
    fun theScreenEndsAboveThePlate() {
        shell()
        assertTrue(bounds("screen").bottom <= bounds("plate_add_task").top)
    }

    /** With a side bar the plate is under the pane, inside it, and has no tabs of its own. */
    @Test
    @Config(qualifiers = "w900dp-h900dp-land-xhdpi")
    fun wideWindow_onePlateUnderThePane() {
        shell()
        val pane = bounds("screen")
        val add = bounds("plate_add_task")
        val call = bounds("ask_pill_call")
        assertTrue("$add under $pane", add.top >= pane.bottom && add.left >= pane.left && call.right <= pane.right)
        assertTrue("$add to $call", call.right - add.left <= 640 * rule.density.density + 1)
        rule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).fetchSemanticsNodes()
            .forEach { assertTrue(it.boundsInRoot.right <= pane.left) }
    }

    private fun bounds(tag: String) = rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    /** The visible word gets shorter, the spoken one does not. */
    @Test
    @Config(qualifiers = "w320dp-h568dp-port-xhdpi")
    fun narrowWindow_shortWord_fullDescription_andTouchTargetsStay() {
        shell()
        rule.onNodeWithTag("plate_add_task").assertContentDescriptionEquals("Add task")
        val density = RuntimeEnvironment.getApplication().resources.displayMetrics.density
        listOf("plate_add_task", "ask_pill_cloud", "ask_pill_call").forEach { tag ->
            val size = rule.onNodeWithTag(tag).fetchSemanticsNode().touchBoundsInRoot
            assertTrue("$tag is ${size.width / density}x${size.height / density} dp", minOf(size.width, size.height) >= 48 * density)
        }
    }
}

package com.antonchuraev.homesearchchecklist.navigation

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.calendar_nav_label
import aichecklists.core.designsystem.generated.resources.chat_dock_mic_description
import aichecklists.core.designsystem.generated.resources.nav_add_task_fab_content_description
import aichecklists.core.designsystem.generated.resources.nav_ask_pill_attach_description
import aichecklists.core.designsystem.generated.resources.nav_ask_pill_cloud_description
import aichecklists.core.designsystem.generated.resources.nav_ask_pill_call_description
import aichecklists.core.designsystem.generated.resources.nav_chat_fab_content_description
import aichecklists.core.designsystem.generated.resources.nav_tab_inbox
import aichecklists.core.designsystem.generated.resources.nav_tab_overview
import aichecklists.core.designsystem.generated.resources.nav_tab_projects
import androidx.compose.foundation.clickable
import com.antonchuraev.homesearchchecklist.desingsystem.chrome.BottomChrome
import com.antonchuraev.homesearchchecklist.desingsystem.chrome.BottomChromeOverrideEffect
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import org.jetbrains.compose.resources.stringResource
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The v2 Compact chrome: one action row at the top of the bottom PLATE - "Add task", then the cloud (the
 * chat) and the voice call - above four equal tabs. The row took the place of the "Message Gisti" pill
 * (2026-12-26); every case the pill had is asked of the button that inherited it.
 *
 * Every claim is positional or about hit-testing, so it is asserted on a composed tree — "which
 * callback a tap at these coordinates reaches" is the question a state-level test cannot answer.
 *
 * Run:
 *   ./gradlew :composeApp:testAndroidHostTest --tests "*V2ShellAiButtonTest*"
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-any-420dpi-keyshidden-nonav")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V2ShellAiButtonTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private companion object {
        const val CONTENT_MARKER = "SCREEN CONTENT UNDER THE SHELL"
        const val PLATE_ROW = "plate row"
        const val CONTENT_TAG = "hostedContent"
        const val ADD = "plate_add_task"
        const val CLOUD = "ask_pill_cloud"
        const val SIDE_BAR_CHAT = "side_bar_chat"
        const val CALL = "ask_pill_call"
    }

    // ── The action row: where it is and what it is ──────────────────────────

    /**
     * Catches: the actions left anywhere but ABOVE the tabs, inside the plate — e.g. a revived floating
     * circle, or the row rendered under the bar.
     *
     * Asserted geometrically: every control's bottom edge is above the tabs' top edge, the row spans most
     * of the window and is centred, "Add task" is the widest control and none overlaps the next.
     */
    @Test
    fun compactShell_rendersTheActionRowAboveTheFourTabs() {
        var inboxLabel = ""
        composeTestRule.setContent {
            inboxLabel = stringResource(Res.string.nav_tab_inbox)
            V2ShellUnderTest(onStartVoiceCall = {})
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(CONTENT_MARKER).assertIsDisplayed()
        val (add, cloud, call) = listOf(ADD, CLOUD, CALL).map {
            composeTestRule.onNodeWithTag(it).assertIsDisplayed()
            bounds(it)
        }
        val tab = composeTestRule.onNodeWithText(inboxLabel).fetchSemanticsNode().boundsInRoot
        val rootWidth = composeTestRule.onRoot().fetchSemanticsNode().size.width.toFloat()

        listOf(add, cloud, call).forEach {
            assertTrue(it.bottom <= tab.top, "The action row must sit above the tabs (control=$it, tab=$tab)")
        }
        assertTrue(add.right <= cloud.left && cloud.right <= call.left, "add=$add cloud=$cloud call=$call")
        assertTrue(add.width > cloud.width + call.width, "\"Add task\" is the main action (add=$add)")
        assertTrue(
            call.right - add.left >= rootWidth * 0.8f,
            "The row must span the plate (add=$add, call=$call, window=$rootWidth)",
        )
        val tolerancePx = with(composeTestRule.density) { 8.dp.toPx() }
        assertTrue(
            abs((add.left + call.right) / 2f - rootWidth / 2f) <= tolerancePx,
            "The row must be centred (add=$add, call=$call, window centre=${rootWidth / 2f})",
        )
    }

    /** They are ACTIONS, not places: `Role.Button`, never a fifth tab. */
    @Test
    fun compactShell_theRowsControlsAreAnnouncedAsButtons() {
        composeTestRule.setContent { V2ShellUnderTest(onStartVoiceCall = {}) }
        composeTestRule.waitForIdle()

        listOf(ADD, CLOUD, CALL).forEach {
            composeTestRule.onNodeWithTag(it)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        }
    }

    /**
     * Catches: the hosted screen running UNDER the plate. The content box must end where the plate
     * starts — the plate's MEASURED height (row + bar) is what the box consumes, so a regression to
     * measuring the bar alone shows up here as content overlapping the action row.
     */
    @Test
    fun compactShell_contentEndsAboveThePlate() {
        composeTestRule.setContent { V2ShellUnderTest() }
        composeTestRule.waitForIdle()

        val contentBottom = bounds(CONTENT_TAG).bottom
        val rowTop = minOf(bounds(ADD).top, bounds(CLOUD).top)
        assertTrue(
            contentBottom <= rowTop,
            "Hosted content must end above the plate (content bottom=$contentBottom, row top=$rowTop)",
        )
    }

    // ── No floating "+" on Compact ───────────────────────────────────────────

    /**
     * Capture is the plate's "Add task"; a floating "+" beside it would be a second control for one action.
     */
    @Test
    fun compactShell_onTheInboxTab_rendersNoFloatingCreateFab() {
        var createLabel = ""
        composeTestRule.setContent {
            createLabel = stringResource(Res.string.nav_add_task_fab_content_description)
            V2ShellUnderTest()
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(CONTENT_MARKER).assertIsDisplayed()
        assertEquals(
            0,
            composeTestRule.onAllNodesWithContentDescription(createLabel).fetchSemanticsNodes().size,
            "Compact must not render a floating create FAB — capture is the plate's button",
        )
        assertEquals(1, composeTestRule.onAllNodesWithText(createLabel).fetchSemanticsNodes().size)
    }

    // ── Taps reach the right callback ────────────────────────────────────────

    /**
     * One tap = one open, and never through `onNavigate`. `ai_chat_opened` / `nav_chat_fab_tapped`
     * are fired off the host's open callback, so a double-firing hit area would double every chat open;
     * routing through `onNavigate` would skip the checklist-context reset only `onOpenChat` performs.
     */
    @Test
    fun compactShell_tapOnTheCloud_opensTheChatExactlyOnce_withoutNavigating() {
        var openChatCount = 0
        var voiceCount = 0
        var addCount = 0
        val navigations = mutableListOf<String>()
        composeTestRule.setContent {
            V2ShellUnderTest(
                onOpenChat = { openChatCount++ },
                onOpenChatVoice = { voiceCount++ },
                onAddTask = { addCount++ },
                onNavigate = { navigations += it },
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag(CLOUD).performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, openChatCount, "One tap on the cloud must open the chat exactly once")
        assertEquals(0, voiceCount, "A tap on the cloud must not start voice")
        assertEquals(0, addCount, "A tap on the cloud must not add a task")
        assertTrue(navigations.isEmpty(), "The cloud must not route through onNavigate: $navigations")
    }

    /**
     * Catches: a dead strip at a control's edge. The plus disc is the most natural "add" tap there is, and
     * the far end of the same button is empty space that still belongs to it; the cloud is 48dp, wider than
     * its drawing.
     */
    @Test
    fun compactShell_tapsAtTheControlsEdges_reachThem() {
        var openChatCount = 0
        var addCount = 0
        composeTestRule.setContent {
            V2ShellUnderTest(onOpenChat = { openChatCount++ }, onAddTask = { addCount++ })
        }
        composeTestRule.waitForIdle()

        val add = bounds(ADD)
        val cloud = bounds(CLOUD)
        val inset = with(composeTestRule.density) { 24.dp.toPx() }
        val hair = with(composeTestRule.density) { 2.dp.toPx() }
        composeTestRule.onRoot().performTouchInput { click(Offset(add.left + inset, add.center.y)) }
        composeTestRule.waitForIdle()
        composeTestRule.onRoot().performTouchInput { click(Offset(add.right - inset, add.center.y)) }
        composeTestRule.waitForIdle()
        assertEquals(2 to 0, addCount to openChatCount, "Both ends of \"Add task\" must add")

        composeTestRule.onRoot().performTouchInput { click(Offset(cloud.left + hair, cloud.center.y)) }
        composeTestRule.waitForIdle()
        assertEquals(2 to 1, addCount to openChatCount, "The cloud's edge must open the chat")
    }

    /**
     * Voice kept its own action when the mic left the plate: holding the cloud reaches `onOpenChatVoice`,
     * never `onOpenChat`, and TalkBack offers it under the chat mic's name.
     */
    @Test
    fun compactShell_holdingTheCloud_startsVoice_notTheTextChat() {
        var micLabel = ""
        var openChatCount = 0
        var voiceCount = 0
        composeTestRule.setContent {
            micLabel = stringResource(Res.string.chat_dock_mic_description)
            V2ShellUnderTest(
                onOpenChat = { openChatCount++ },
                onOpenChatVoice = { voiceCount++ },
            )
        }
        composeTestRule.waitForIdle()

        val cloud = composeTestRule.onNodeWithTag(CLOUD)
        assertEquals(micLabel, cloud.fetchSemanticsNode().config[SemanticsActions.OnLongClick].label)
        cloud.performTouchInput { longClick() }
        composeTestRule.waitForIdle()

        assertEquals(1, voiceCount, "Holding the cloud must start the voice entry exactly once")
        assertEquals(0, openChatCount, "Holding the cloud must not ALSO open the text chat")
    }

    /**
     * Contract with the host: `onOpenChatVoice == null` offers NO hold. A long press that TalkBack
     * announces and that does nothing is a dead affordance.
     */
    @Test
    fun compactShell_withoutAVoiceEntry_offersNoHold() {
        composeTestRule.setContent { V2ShellUnderTest(onOpenChatVoice = null) }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag(CLOUD)
            .assertIsDisplayed()
            .assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnLongClick))
    }

    /**
     * The cloud is its own target and its own action: it
     * reaches `onOpenChatCloud` only — never the plain open, never voice — and is announced as a
     * button.
     */
    @Test
    fun compactShell_tapOnTheCloud_opensTheCloudEntry_only() {
        var cloudLabel = ""
        var openChatCount = 0
        var voiceCount = 0
        var cloudCount = 0
        composeTestRule.setContent {
            cloudLabel = stringResource(Res.string.nav_ask_pill_cloud_description)
            V2ShellUnderTest(
                onOpenChat = { openChatCount++ },
                onOpenChatVoice = { voiceCount++ },
                onOpenChatCloud = { cloudCount++ },
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithContentDescription(cloudLabel)
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, cloudCount, "The cloud must open its entry exactly once")
        assertEquals(0, openChatCount, "The cloud must not ALSO fire the plain chat open")
        assertEquals(0, voiceCount, "The cloud must not start voice")
    }

    /** The trailing call circle routes to `onStartVoiceCall` only, and is announced as a button. */
    @Test
    fun compactShell_tapOnTheCall_startsTheCall_only() {
        var callLabel = ""
        var openChatCount = 0
        var voiceCount = 0
        var callCount = 0
        composeTestRule.setContent {
            callLabel = stringResource(Res.string.nav_ask_pill_call_description)
            V2ShellUnderTest(
                onOpenChat = { openChatCount++ },
                onOpenChatVoice = { voiceCount++ },
                onStartVoiceCall = { callCount++ },
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithContentDescription(callLabel)
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, callCount, "The call button must start the call exactly once")
        assertEquals(0, openChatCount, "The call button must not ALSO open the text chat")
        assertEquals(0, voiceCount, "The call button must not start voice input")
    }

    /** The row has no attach button (attaching lives in the composer), and a null call draws no button. */
    @Test
    fun compactShell_withoutAttachOrCallEntries_drawsNeither() {
        var attachLabel = ""
        var callLabel = ""
        composeTestRule.setContent {
            attachLabel = stringResource(Res.string.nav_ask_pill_attach_description)
            callLabel = stringResource(Res.string.nav_ask_pill_call_description)
            V2ShellUnderTest(onStartVoiceCall = null)
        }
        composeTestRule.waitForIdle()

        assertEquals(0, composeTestRule.onAllNodesWithContentDescription(attachLabel).fetchSemanticsNodes().size)
        assertEquals(0, composeTestRule.onAllNodesWithContentDescription(callLabel).fetchSemanticsNodes().size)
    }

    /**
     * Catches: the tabs still split around a gap. With the circle gone the four tabs are EQUAL
     * (spec §2.5 R2), and a tap on Calendar's inner edge — the side the old gap sat on — navigates.
     */
    @Test
    fun compactShell_fourEqualTabs_innerEdgeTapNavigates() {
        val labels = mutableListOf<String>()
        var calendarLabel = ""
        var openChatCount = 0
        val navigations = mutableListOf<String>()
        composeTestRule.setContent {
            calendarLabel = stringResource(Res.string.calendar_nav_label)
            labels.clear()
            labels += stringResource(Res.string.nav_tab_inbox)
            labels += calendarLabel
            labels += stringResource(Res.string.nav_tab_projects)
            labels += stringResource(Res.string.nav_tab_overview)
            V2ShellUnderTest(
                onOpenChat = { openChatCount++ },
                onNavigate = { navigations += it },
            )
        }
        composeTestRule.waitForIdle()

        val centres = labels.map {
            composeTestRule.onNodeWithText(it).fetchSemanticsNode().boundsInRoot.center.x
        }
        val steps = centres.zipWithNext { a, b -> b - a }
        val tolerancePx = with(composeTestRule.density) { 2.dp.toPx() }
        assertTrue(
            steps.all { abs(it - steps.first()) <= tolerancePx },
            "The four tabs must be evenly spaced, no centre gap (label centres=$centres)",
        )

        val calendar = composeTestRule.onNodeWithText(calendarLabel).fetchSemanticsNode().boundsInRoot
        val step = steps.first()
        // Halfway between Calendar's label centre and the slot boundary toward Projects.
        val innerX = calendar.center.x + step / 4f
        composeTestRule.onRoot().performTouchInput { click(Offset(innerX, calendar.center.y)) }
        composeTestRule.waitForIdle()

        assertEquals(listOf(V2Destination.Calendar), navigations)
        assertEquals(0, openChatCount, "A tab tap must never open the chat")
    }

    // ── States that change the plate ─────────────────────────────────────────

    /**
     * Catches: any part of the plate surviving under the quick-capture dock (owner, Pixel 9: "при
     * создании чеклиста в открытом состоянии не должна быть видна нижняя навигация"). Four probes,
     * because "hidden" can be half-right in four ways: no tab label, no "Add task", no cloud or call, and
     * a tap where the plate used to be reaches nothing — while the hosted screen is still there.
     */
    @Test
    fun compactShell_whileTheCaptureDockIsUp_thePlateIsGone() {
        var inboxLabel = ""
        var openChatCount = 0
        var voiceCount = 0
        var addCount = 0
        val navigations = mutableListOf<String>()
        composeTestRule.setContent {
            inboxLabel = stringResource(Res.string.nav_tab_inbox)
            V2ShellUnderTest(
                captureOpen = true,
                onOpenChat = { openChatCount++ },
                onOpenChatVoice = { voiceCount++ },
                onStartVoiceCall = { voiceCount++ },
                onAddTask = { addCount++ },
                onNavigate = { navigations += it },
            )
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(inboxLabel).assertDoesNotExist()
        listOf(ADD, CLOUD, CALL).forEach { composeTestRule.onNodeWithTag(it).assertDoesNotExist() }
        composeTestRule.onNodeWithText(CONTENT_MARKER).assertIsDisplayed()

        val root = composeTestRule.onRoot().fetchSemanticsNode().size
        composeTestRule.onRoot().performTouchInput {
            click(Offset(root.width / 2f, root.height - 8f))
            click(Offset(root.width / 2f, root.height - 120f))
        }
        composeTestRule.waitForIdle()

        assertEquals(0, openChatCount, "No chat affordance may survive under the capture dock")
        assertEquals(0, voiceCount, "No voice affordance may survive under the capture dock")
        assertEquals(0, addCount, "No second \"Add task\" may survive under the capture dock")
        assertTrue(navigations.isEmpty(), "No destination may survive under the dock: $navigations")
    }

    /**
     * While the chat dock owns the screen the row hands off (fades) but stays composed; it must be
     * OUT of the a11y tree meanwhile, or TalkBack reads "Add task" and "Open the chat" under the open chat.
     */
    @Test
    fun compactShell_whileTheChatIsOpen_theRowLeavesTheA11yTree() {
        var addLabel = ""
        var chatOpen by mutableStateOf(false)
        composeTestRule.setContent {
            addLabel = stringResource(Res.string.nav_add_task_fab_content_description)
            V2ShellUnderTest(chatOpen = chatOpen, onStartVoiceCall = {})
        }
        composeTestRule.waitForIdle()
        // The same probes do find the row while the chat is closed.
        composeTestRule.onNodeWithText(addLabel).assertIsDisplayed()
        listOf(ADD, CLOUD, CALL).forEach { composeTestRule.onNodeWithTag(it).assertIsDisplayed() }

        chatOpen = true
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText(addLabel).assertDoesNotExist()
        listOf(ADD, CLOUD, CALL).forEach { composeTestRule.onNodeWithTag(it).assertDoesNotExist() }
        composeTestRule.onNodeWithText(CONTENT_MARKER).assertIsDisplayed()
    }

    // ── A row the screen puts into the plate ─────────────────────────────────

    /** It sits above "Add task" and keeps its own tap; the row under it keeps its own two. */
    @Test
    fun aScreensRowAboveTheActions_keepsItsOwnTap() {
        val calls = mutableListOf<String>()
        composeTestRule.setContent {
            V2ShellUnderTest(
                onOpenChat = { calls += "chat" },
                onAddTask = { calls += "add" },
                plateRow = { Text(PLATE_ROW, Modifier.clickable { calls += "row" }) },
            )
        }
        composeTestRule.waitForIdle()

        val row = composeTestRule.onNodeWithText(PLATE_ROW).assertIsDisplayed()
        assertTrue(row.fetchSemanticsNode().boundsInRoot.bottom <= bounds(ADD).top)
        row.performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("row"), calls.toList())

        composeTestRule.onNodeWithTag(ADD).performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("row", "add"), calls.toList())

        composeTestRule.onNodeWithTag(CLOUD).performClick()
        composeTestRule.waitForIdle()
        assertEquals(listOf("row", "add", "chat"), calls.toList())
    }

    // ── Medium and Expanded: the same plate under the content pane ───────────

    /** Rail width: tabs in the rail, the plate (without tabs) under the pane, no second "+" anywhere. */
    @Test
    @Config(sdk = [34], qualifiers = "w800dp-h1280dp-normal-long-notround-any-320dpi-keyshidden-nonav")
    fun mediumShell_hasThePlateUnderThePane_andOneMascotOnIt() = assertWideShell()

    @Test
    @Config(sdk = [34], qualifiers = "w1000dp-h1280dp-normal-long-notround-any-320dpi-keyshidden-nonav")
    fun expandedShell_hasThePlateUnderThePane_andOneMascotOnIt() = assertWideShell()

    private fun assertWideShell() {
        var chatLabel = ""
        var createLabel = ""
        val tabs = mutableListOf<String>()
        val calls = mutableListOf<String>()
        composeTestRule.setContent {
            chatLabel = stringResource(Res.string.nav_chat_fab_content_description)
            createLabel = stringResource(Res.string.nav_add_task_fab_content_description)
            tabs.clear()
            tabs += stringResource(Res.string.nav_tab_inbox)
            tabs += stringResource(Res.string.calendar_nav_label)
            tabs += stringResource(Res.string.nav_tab_projects)
            tabs += stringResource(Res.string.nav_tab_overview)
            V2ShellUnderTest(onOpenChat = { calls += "chat" }, onOpenChatVoice = { calls += "voice" }, onStartVoiceCall = {})
        }
        composeTestRule.waitForIdle()

        // One Gisti: on the plate, where a hold is the voice. The side bar has its own only without a plate.
        composeTestRule.onNodeWithContentDescription(chatLabel).assertDoesNotExist()
        composeTestRule.onNodeWithTag(SIDE_BAR_CHAT).assertDoesNotExist()
        assertTrue(bounds(CLOUD).top >= bounds(CONTENT_TAG).bottom, "the cloud must be on the plate")
        composeTestRule.onNodeWithTag(CLOUD).performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag(CLOUD).performTouchInput { longClick() }
        composeTestRule.waitForIdle()
        assertEquals(listOf("chat", "voice"), calls.toList())
        composeTestRule.onNodeWithContentDescription(createLabel).assertDoesNotExist()

        composeTestRule.onNodeWithTag(ADD).assertIsDisplayed()
        val add = bounds(ADD)
        val call = bounds(CALL)
        val pane = bounds(CONTENT_TAG)
        assertTrue(minOf(add.top, call.top) >= pane.bottom, "add=$add call=$call must be under the pane=$pane")
        val tolerance = with(composeTestRule.density) { 8.dp.toPx() }
        assertTrue(abs((add.left + call.right) / 2f - pane.center.x) <= tolerance, "add=$add call=$call must be centred in $pane")
        assertTrue(call.right - add.left <= with(composeTestRule.density) { 640.dp.toPx() } + 1f, "row ${add.left}..${call.right}")
        // One set of tabs, in the side bar: never a second one in the plate.
        tabs.forEach {
            val tab = composeTestRule.onNodeWithText(it).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertTrue(tab.right <= pane.left, "$it must be in the side bar ($tab)")
        }
    }

    /** A pushed screen (Settings, a checklist) has no plate: the chat is then in the side bar, or nowhere. */
    @Test
    @Config(sdk = [34], qualifiers = "w800dp-h1280dp-normal-long-notround-any-320dpi-keyshidden-nonav")
    fun mediumShell_withoutThePlate_keepsTheChatInTheRail() = assertSideBarChat()

    @Test
    @Config(sdk = [34], qualifiers = "w1000dp-h1280dp-normal-long-notround-any-320dpi-keyshidden-nonav")
    fun expandedShell_withoutThePlate_keepsTheChatInTheDrawer() = assertSideBarChat()

    private fun assertSideBarChat() {
        var chats = 0
        composeTestRule.setContent { V2ShellUnderTest(barVisible = false, onOpenChat = { chats++ }) }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag(CLOUD).assertDoesNotExist()
        composeTestRule.onNodeWithTag(SIDE_BAR_CHAT).assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals(1, chats)
    }

    // ── Harness ──────────────────────────────────────────────────────────────

    private fun bounds(tag: String) = composeTestRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    @Composable
    private fun V2ShellUnderTest(
        selectedTab: String = V2Destination.Inbox,
        captureOpen: Boolean = false,
        barVisible: Boolean = true,
        chatOpen: Boolean = false,
        onOpenChat: () -> Unit = {},
        onOpenChatVoice: (() -> Unit)? = {},
        onOpenChatCloud: () -> Unit = onOpenChat,
        onStartVoiceCall: (() -> Unit)? = null,
        onAddTask: (() -> Unit)? = {},
        onNavigate: (String) -> Unit = {},
        plateRow: (@Composable () -> Unit)? = null,
    ) {
        AppTheme(darkTheme = false) {
            V2NavigationShell(
                selectedTab = selectedTab,
                onNavigate = onNavigate,
                onOpenChat = onOpenChat,
                onOpenSettings = {},
                onOpenUpdates = {},
                barVisible = barVisible,
                chatOpen = chatOpen,
                captureOpen = captureOpen,
                overlayContent = null,
                onOpenChatVoice = onOpenChatVoice,
                onOpenChatCloud = onOpenChatCloud,
                onStartVoiceCall = onStartVoiceCall,
                onAddTask = onAddTask,
                content = {
                    if (plateRow != null) BottomChromeOverrideEffect(BottomChrome.Extend(plateRow))
                    Box(modifier = Modifier.fillMaxSize().testTag(CONTENT_TAG)) {
                        Text(CONTENT_MARKER)
                    }
                },
            )
        }
    }
}

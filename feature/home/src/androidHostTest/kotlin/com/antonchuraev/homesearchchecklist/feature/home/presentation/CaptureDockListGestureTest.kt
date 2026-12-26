package com.antonchuraev.homesearchchecklist.feature.home.presentation

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentOpener
import com.antonchuraev.homesearchchecklist.desingsystem.components.CaptureDockBodyTag
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDensity
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarContentTag
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodayReminderItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodayScreenState
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.ChecklistDetailContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.ChecklistDetailIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.ChecklistDetailState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.DetailContentTag
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxContentTag
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxPage
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxTask
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The open capture dock must leave the page BEHIND it alone — neither move it nor swallow its scroll.
 *
 * Emulator QA, 2026-12-10 (density 460, fontScale 1.3, `build/device-flows/desk-qa5/`):
 *  1. Inbox scrolled to its end, dock opened from the "Add task" row → the list jumped ~630px down.
 *     The v2 shell drops its plate (~144dp) when the dock opens, the Inbox drops its trailing add-task
 *     row and the shell's gap, so the list's maximum scroll shrinks in the opening frame — while the
 *     overlay's reserve, written from the overlay's size, reached the list only one frame later. The
 *     LazyColumn clamped its offset in between, and a clamp is never undone.
 *  2. Inbox / checklist detail with the dock open: a slow vertical drag over the list did not scroll it
 *     but closed the dock and the keyboard. The tap-outside detector was a SIBLING drawn over the list:
 *     hit-testing stops at the topmost sibling, so the list never saw the drag, and `detectTapGestures`
 *     fires `onTap` after any unconsumed movement.
 *
 * [shellPlate] stands in for the v2 shell's Compact plate, which leaves the layout while the dock is up
 * — the part of defect 1 a bare screen cannot reproduce.
 *
 * Run:
 *   ./gradlew :feature:home:testAndroidHostTest --tests "*CaptureDockListGestureTest*"
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = OwnerPixel9)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CaptureDockListGestureTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun setUp() {
        RuntimeEnvironment.setFontScale(1.3f)
        // Edge-to-edge, as the app runs: lets [raiseKeyboard] hand the content a keyboard inset.
        composeTestRule.activityRule.scenario.onActivity {
            WindowCompat.setDecorFitsSystemWindows(it.window, false)
        }
        stopKoin()
        startKoin {
            modules(
                module {
                    single<AnalyticsTracker> { NoopAnalytics }
                    single<AppLogger> { NoopLogger }
                    single { AttachmentOpener() }
                },
            )
        }
    }

    @After
    fun tearDown() {
        RuntimeEnvironment.setFontScale(1f)
        stopKoin()
    }

    // ── Defect 1 ────────────────────────────────────────────────────────────────────────────────

    @Test
    fun inbox_openingTheDock_withTheListAtItsEnd_doesNotMoveTheList() {
        var open by mutableStateOf(false)
        composeTestRule.setContent {
            AppTheme {
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        InboxScreen(
                            state = inboxState(),
                            contentBottomPadding = 8.dp,
                            onIntent = {},
                            snackbarHostState = SnackbarHostState(),
                            swallowRootBack = false,
                            createDockOpen = open,
                            onCreateDockDismiss = {},
                        )
                    }
                    if (!open) Box(modifier = Modifier.fillMaxWidth().height(shellPlate))
                }
            }
        }
        composeTestRule.onNodeWithTag(InboxContentTag).performTouchInput { repeat(8) { swipeUp() } }
        composeTestRule.waitForIdle()
        val lastTask = "Task ${TaskCount.toString().padStart(2, '0')}"
        val before = topOf(lastTask)
        assertTrue("the last task is not on screen with the list scrolled to its end", before != null)

        open = true
        composeTestRule.waitForIdle()

        assertEquals(
            "opening the capture dock moved the list under it (it must stay exactly where it was)",
            before,
            topOf(lastTask),
        )
    }

    // ── Defect 2 ────────────────────────────────────────────────────────────────────────────────

    @Test
    fun inbox_dragOverTheListWithTheDockOpen_scrollsTheListAndKeepsTheDock() {
        var dismissals = 0
        composeTestRule.setContent {
            AppTheme {
                InboxScreen(
                    state = inboxState(),
                    contentBottomPadding = 0.dp,
                    onIntent = {},
                    snackbarHostState = SnackbarHostState(),
                    swallowRootBack = false,
                    createDockOpen = true,
                    onCreateDockDismiss = { dismissals++ },
                )
            }
        }
        val before = topOf("Task 03")!!

        composeTestRule.onNodeWithTag(InboxContentTag).performTouchInput { slowDrag() }
        composeTestRule.waitForIdle()

        assertEquals("a drag over the list closed the capture dock", 0, dismissals)
        val after = topOf("Task 03")
        assertTrue(
            "a drag over the list did not scroll it (Task 03 at $before before, $after after)",
            after == null || after < before - 50f,
        )
    }

    @Test
    fun inbox_tapOnTheDimmedList_dismissesTheDockAndDoesNotOpenTheRow() {
        var dismissals = 0
        val intents = mutableListOf<InboxIntent>()
        composeTestRule.setContent {
            AppTheme {
                InboxScreen(
                    state = inboxState(),
                    contentBottomPadding = 0.dp,
                    onIntent = { intents += it },
                    snackbarHostState = SnackbarHostState(),
                    swallowRootBack = false,
                    createDockOpen = true,
                    onCreateDockDismiss = { dismissals++ },
                )
            }
        }
        val rowCentre = composeTestRule.onAllNodes(hasText("Task 03"), useUnmergedTree = true)
            .fetchSemanticsNodes().first().boundsInRoot.center

        composeTestRule.onNodeWithTag(InboxContentTag).performTouchInput { click(rowCentre) }
        composeTestRule.waitForIdle()

        assertEquals("a tap on the dimmed list must close the dock", 1, dismissals)
        assertTrue(
            "a tap meant to close the dock also acted on the row under it: $intents",
            intents.none { it is InboxIntent.OnTaskDetailsClick || it is InboxIntent.OnTaskCheckedChanged },
        )
    }

    @Test
    fun detail_dragOverTheListWithThePlateOpen_scrollsTheListAndKeepsThePlate() {
        val intents = mutableListOf<ChecklistDetailIntent>()
        composeTestRule.setContent {
            AppTheme {
                ChecklistDetailContent(
                    state = detailState().copy(itemCreateMode = true),
                    onIntent = { intents += it },
                    useInlineAddRow = true,
                    onOpenChat = {},
                    weeklyTodayWeekday = 3,
                )
            }
        }
        val before = topOf("Row 03")!!

        composeTestRule.onNodeWithTag(DetailContentTag).performTouchInput { slowDrag() }
        composeTestRule.waitForIdle()

        assertTrue(
            "a drag over the checklist closed the capture plate: $intents",
            intents.none { it is ChecklistDetailIntent.OnItemCreateDismissed },
        )
        val after = topOf("Row 03")
        assertTrue(
            "a drag over the checklist did not scroll it (Row 03 at $before before, $after after)",
            after == null || after < before - 50f,
        )
    }

    // ── Rotation: the ViewModel outlives the composition, the draft must too ────────────────────

    /** Emulator QA, 2026-12-21: rotating with a typed task closed the plate and wiped the text. */
    @Test
    fun detail_enteringWithThePlateOpen_keepsItOpen() {
        assertEquals("the plate must stay as the ViewModel has it", emptyList<ChecklistDetailIntent>(), closingIntentsOnEntry(useInlineAddRow = true))
    }

    /** The classic dock comes back at Peek: the mode ends, but its draft waits for the next "+". */
    @Test
    fun detailClassic_enteringInItemCreate_dismissesWithoutDroppingTheDraft() {
        assertEquals(listOf<ChecklistDetailIntent>(ChecklistDetailIntent.OnItemCreateDismissed), closingIntentsOnEntry(useInlineAddRow = false))
    }

    private fun closingIntentsOnEntry(useInlineAddRow: Boolean): List<ChecklistDetailIntent> {
        val intents = mutableListOf<ChecklistDetailIntent>()
        composeTestRule.setContent {
            AppTheme {
                ChecklistDetailContent(
                    state = detailState().copy(itemCreateMode = true, pendingItemInput = "Buy oat milk"),
                    onIntent = { intents += it },
                    useInlineAddRow = useInlineAddRow,
                    weeklyTodayWeekday = 3,
                )
            }
        }
        composeTestRule.waitForIdle()
        return intents.filter { it is ChecklistDetailIntent.OnDockItemCreateClosed || it is ChecklistDetailIntent.OnItemCreateDismissed }
    }

    // ── Defect 3: with the keyboard up, the list scrolls past its end ───────────────────────────
    //
    // Emulator QA 2026-12-10 (desk-qa6 `i-4end` / `d-4end`): dock open over a docked Gboard, list
    // scrolled to its end → the whole area above the dock was blank. Robolectric raises no IME, so the
    // keyboard is dispatched into the window as a real `ime` inset.

    @Test
    fun inbox_withKeyboardUp_listEndsJustAboveTheDock() {
        composeTestRule.setContent {
            AppTheme {
                InboxScreen(
                    state = inboxState(),
                    contentBottomPadding = 0.dp,
                    onIntent = {},
                    snackbarHostState = SnackbarHostState(),
                    swallowRootBack = false,
                    createDockOpen = true,
                    onCreateDockDismiss = {},
                )
            }
        }
        // The Inbox list's own bottom padding while the dock is up: SpacingXl (the shell's gap is 0).
        assertListEndsAboveDock(InboxContentTag, lastElement = "Task 30", gapDp = 24f) {
            centredRowBottom("Task 30", previous = "Task 29")
        }
    }

    @Test
    fun detail_withKeyboardUp_listEndsJustAboveThePlate() {
        composeTestRule.setContent {
            AppTheme {
                ChecklistDetailContent(
                    state = detailState().copy(itemCreateMode = true),
                    onIntent = {},
                    useInlineAddRow = true,
                    onOpenChat = {},
                    weeklyTodayWeekday = 3,
                )
            }
        }
        // v2 Standard's list ends with its last task ("Ask Gisti" lives in the bottom plate), then SpacingLg.
        assertListEndsAboveDock(DetailContentTag, lastElement = "Row 30", gapDp = 16f) {
            centredRowBottom("Row 30", previous = "Row 29")
        }
    }

    @Test
    fun calendarToday_withKeyboardUp_listEndsJustAboveTheDock() {
        composeTestRule.setContent {
            AppTheme {
                CalendarScreen(
                    todayState = TodayScreenState.Success(
                        epochDay = kotlinx.datetime.LocalDate(2026, 12, 10).toEpochDays(),
                        pastDue = emptyList(),
                        today = (1..TaskCount).map { n ->
                            val name = "Reminder ${n.toString().padStart(2, '0')}"
                            TodayReminderItem(
                                id = "r$n",
                                itemName = name,
                                checklistName = "Home",
                                checklistId = 1L,
                                focusItemId = null,
                                timeLabel = "18:00",
                                isPastDue = false,
                            )
                        },
                    ),
                    calendarState = CalendarState.Empty,
                    drawerState = null,
                    onTodayReminderClick = { _, _ -> },
                    onTodayRetry = {},
                    onCalendarIntent = {},
                    captureDockOpen = true,
                    captureEnabled = true,
                    onAddTaskRowClick = {},
                )
            }
        }
        // The Today list's own bottom padding while the dock is up: SpacingXl.
        assertListEndsAboveDock(CalendarContentTag, lastElement = "Reminder 30", gapDp = 24f)
    }

    /**
     * Raises a 300dp keyboard, scrolls [pageTag]'s list to its end with drags over its upper part
     * (never over the dock), and asserts the last row's bottom sits [gapDp] above the dock's top edge.
     *
     * [lastElement] names the list's LAST item; [lastBottom] returns that item's bottom edge, or null
     * when it is not on screen.
     */
    private fun assertListEndsAboveDock(
        pageTag: String,
        lastElement: String,
        gapDp: Float,
        lastBottom: () -> Float? = { mergedBottom(lastElement) },
    ) {
        val density = composeTestRule.density.density
        raiseKeyboard((KeyboardDp * density).toInt())
        repeat(12) {
            composeTestRule.onNodeWithTag(pageTag).performTouchInput {
                swipe(Offset(centerX, height * 0.35f), Offset(centerX, height * 0.05f), durationMillis = 200)
            }
        }
        composeTestRule.waitForIdle()

        val dockTop = composeTestRule.onNodeWithTag(CaptureDockBodyTag, useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot.top
        // The frame itself, for a human look (not a golden): build/dock-overlay-probe/.
        composeTestRule.onRoot().captureRoboImage(filePath = "build/dock-overlay-probe/end_kbd_$pageTag.png")
        val bottom = lastBottom()
        assertTrue(
            "the list scrolled past its end: with the keyboard up and the list at its end, its last " +
                "item ($lastElement) is no longer on screen above the dock (dock top $dockTop px, " +
                "item bottom $bottom px)",
            bottom != null && bottom > 0f && bottom <= dockTop,
        )
        val gapPx = dockTop - bottom!!
        assertEquals(
            "at the end of the list the blank between the last item and the dock's top edge must be " +
                "the list's own ${gapDp}dp gap (dock top $dockTop px, last item bottom $bottom px)",
            gapDp,
            gapPx / density,
            1.5f,
        )
    }

    // ── Snackbar over the system navigation (gate review 2026-12-10) ───────────────────────────
    //
    // At 36f23378 the snackbar was a Scaffold slot, placed above the bottomBar slot that AppScaffold
    // pads by `ime ∪ navigationBars`. Moved into the root Box and lifted by the dock's reserve only,
    // it sat ON the 3-button / gesture nav bar whenever the dock was closed (reserve = 0) and the host
    // reaches the window bottom (rail / drawer widths, the detail screen in edit mode).

    @Test
    fun inbox_dockClosed_snackbarSitsAboveTheNavigationBar() {
        val host = SnackbarHostState()
        composeTestRule.setContent {
            AppTheme {
                InboxScreen(
                    state = inboxState(),
                    contentBottomPadding = 0.dp,
                    onIntent = {},
                    snackbarHostState = host,
                    swallowRootBack = false,
                    createDockOpen = false,
                    onCreateDockDismiss = {},
                )
                LaunchedEffect(Unit) { host.showSnackbar(SnackText) }
            }
        }
        val navPx = dispatchInsets(navPx = (NavBarDp * composeTestRule.density.density).toInt())
        val windowBottom = composeTestRule.onRoot().fetchSemanticsNode().boundsInRoot.bottom
        val snackBottom = snackbarTextBottom()
        assertTrue(
            "with the dock closed the snackbar overlaps the navigation bar (text bottom $snackBottom px, " +
                "nav bar starts at ${windowBottom - navPx} px)",
            snackBottom <= windowBottom - navPx,
        )
    }

    @Test
    fun calendar_dockClosed_snackbarSitsAboveTheNavigationBar() {
        val host = SnackbarHostState()
        composeTestRule.setContent {
            AppTheme {
                CalendarScreen(
                    todayState = TodayScreenState.Empty,
                    calendarState = CalendarState.Empty,
                    drawerState = null,
                    onTodayReminderClick = { _, _ -> },
                    onTodayRetry = {},
                    onCalendarIntent = {},
                    snackbarHostState = host,
                    captureDockOpen = false,
                    captureEnabled = true,
                    onAddTaskRowClick = {},
                )
                LaunchedEffect(Unit) { host.showSnackbar(SnackText) }
            }
        }
        val navPx = dispatchInsets(navPx = (NavBarDp * composeTestRule.density.density).toInt())
        val windowBottom = composeTestRule.onRoot().fetchSemanticsNode().boundsInRoot.bottom
        val snackBottom = snackbarTextBottom()
        assertTrue(
            "with the dock closed the snackbar overlaps the navigation bar (text bottom $snackBottom px, " +
                "nav bar starts at ${windowBottom - navPx} px)",
            snackBottom <= windowBottom - navPx,
        )
    }

    /** Inside the v2 shell the plate below already consumed the nav inset: no second lift. */
    @Test
    fun inbox_insideAShellThatConsumedTheNavBar_snackbarIsNotLiftedTwice() {
        val host = SnackbarHostState()
        val navPx = (NavBarDp * composeTestRule.density.density).toInt()
        composeTestRule.setContent {
            AppTheme {
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f).consumeWindowInsets(WindowInsets.navigationBars)) {
                        InboxScreen(
                            state = inboxState(),
                            contentBottomPadding = 0.dp,
                            onIntent = {},
                            snackbarHostState = host,
                            swallowRootBack = false,
                            createDockOpen = false,
                            onCreateDockDismiss = {},
                        )
                    }
                    Spacer(Modifier.fillMaxWidth().windowInsetsBottomHeight(WindowInsets.navigationBars))
                }
                LaunchedEffect(Unit) { host.showSnackbar(SnackText) }
            }
        }
        dispatchInsets(navPx = navPx)
        val windowBottom = composeTestRule.onRoot().fetchSemanticsNode().boundsInRoot.bottom
        val snackBottom = snackbarTextBottom()
        assertTrue(
            "the snackbar overlaps the shell's nav strip (text bottom $snackBottom px, strip top ${windowBottom - navPx} px)",
            snackBottom <= windowBottom - navPx,
        )
        assertTrue(
            "the snackbar was lifted by the nav inset a second time although the shell consumed it " +
                "(text bottom $snackBottom px, window bottom $windowBottom px, nav $navPx px)",
            snackBottom > windowBottom - 2 * navPx,
        )
    }

    @Test
    fun inbox_dockOpen_snackbarSitsAboveTheDock() {
        val host = SnackbarHostState()
        composeTestRule.setContent {
            AppTheme {
                InboxScreen(
                    state = inboxState(),
                    contentBottomPadding = 0.dp,
                    onIntent = {},
                    snackbarHostState = host,
                    swallowRootBack = false,
                    createDockOpen = true,
                    onCreateDockDismiss = {},
                )
                LaunchedEffect(Unit) { host.showSnackbar(SnackText) }
            }
        }
        dispatchInsets(navPx = (NavBarDp * composeTestRule.density.density).toInt())
        val dockTop = composeTestRule.onNodeWithTag(CaptureDockBodyTag, useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot.top
        val snackBottom = snackbarTextBottom()
        assertTrue(
            "with the dock open the snackbar is not above the dock (text bottom $snackBottom px, dock top $dockTop px)",
            snackBottom <= dockTop,
        )
    }

    private fun snackbarTextBottom(): Float {
        composeTestRule.waitUntil(5_000) {
            composeTestRule.onAllNodes(hasText(SnackText), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.mainClock.advanceTimeBy(1_000)
        composeTestRule.waitForIdle()
        return composeTestRule.onAllNodes(hasText(SnackText), useUnmergedTree = true)
            .fetchSemanticsNodes().first().boundsInRoot.bottom
    }

    /** Bottom of the merged (clickable) node holding [text] — a whole row where the row merges. */
    private fun mergedBottom(text: String): Float? =
        composeTestRule.onAllNodes(hasText(text)).fetchSemanticsNodes().firstOrNull()?.boundsInRoot?.bottom

    /**
     * Bottom of an Inbox task row, whose semantics are NOT merged into one row node: rows are uniform
     * and single-line with the text vertically centred, so `centre(text) + pitch / 2`, where the pitch
     * is the distance from [previous]'s text to [text]'s. The last row also carries the card's own air
     * below it ([AppDensity.GroupEdgePadding]): the item ends where the card does, not where the row does.
     */
    private fun centredRowBottom(text: String, previous: String): Float? {
        val last = composeTestRule.onAllNodes(hasText(text), useUnmergedTree = true)
            .fetchSemanticsNodes().firstOrNull()?.boundsInRoot ?: return null
        val prevTop = topOf(previous) ?: return null
        val cardEdge = with(composeTestRule.density) { AppDensity.GroupEdgePadding.toPx() }
        return last.center.y + (last.top - prevTop) / 2f + cardEdge
    }

    /** Dispatches a [navPx]-tall navigation-bar inset to the window; returns it. */
    private fun dispatchInsets(navPx: Int): Int {
        composeTestRule.waitForIdle()
        composeTestRule.runOnUiThread {
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, navPx))
                .build()
            ViewCompat.dispatchApplyWindowInsets(composeTestRule.activity.window.decorView, insets)
        }
        composeTestRule.waitForIdle()
        return navPx
    }

    /** Dispatches a visible [px]-tall IME inset to the window, as a docked keyboard would. */
    private fun raiseKeyboard(px: Int) {
        composeTestRule.runOnUiThread {
            val activity = composeTestRule.activity
            val insets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, px))
                .setVisible(WindowInsetsCompat.Type.ime(), true)
                .build()
            // After the first composition (Compose registers its inset listener while composing; an
            // earlier dispatch is overwritten by the attach-time requestApplyInsets), and with the
            // decor no longer fitting system windows (set in [setUp]) so the content sees them.
            ViewCompat.dispatchApplyWindowInsets(activity.window.decorView, insets)
        }
        composeTestRule.waitForIdle()
        val dockBottom = composeTestRule.onNodeWithTag(CaptureDockBodyTag, useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot.bottom
        val windowBottom = composeTestRule.onRoot().fetchSemanticsNode().boundsInRoot.bottom
        assertTrue(
            "the simulated keyboard did not reach Compose (dock bottom $dockBottom, window $windowBottom)",
            windowBottom - dockBottom >= px - 2,
        )
    }

    /** The QA gesture: a gentle upward drag over the visible list, 900ms. */
    private fun androidx.compose.ui.test.TouchInjectionScope.slowDrag() {
        swipe(
            start = Offset(centerX, height * 0.40f),
            end = Offset(centerX, height * 0.20f),
            durationMillis = 900,
        )
    }

    private fun topOf(text: String): Float? =
        composeTestRule.onAllNodes(hasText(text), useUnmergedTree = true)
            .fetchSemanticsNodes().firstOrNull()?.boundsInRoot?.top

    private fun inboxState() = InboxScreenState.Content(
        pages = listOf(
            InboxPage(
                checklistId = 1L,
                title = "Inbox",
                isInbox = true,
                tasks = (1..TaskCount).map { task("Task ${it.toString().padStart(2, '0')}") },
            ),
        ),
    )

    private fun task(text: String) = InboxTask(
        item = ChecklistFillItem(text = text, checked = false, priority = 0, templateItemId = "t-$text"),
    )

    private fun detailState(): ChecklistDetailState.Content {
        val template = (1..TaskCount).map { ChecklistItem(text = "Row ${it.toString().padStart(2, '0')}") }
        val fill = template.map { ChecklistFillItem(text = it.text, checked = false, templateItemId = it.id) }
        return ChecklistDetailState.Content(
            checklist = Checklist(id = 1L, name = "Weekly groceries", items = template),
            defaultFill = ChecklistFill(id = 1L, checklistId = 1L, name = "Weekly groceries", items = fill, isDefault = true),
            separateCompleted = true,
        )
    }

    private object NoopLogger : AppLogger {
        override fun debug(tag: String, message: String) {}
        override fun info(tag: String, message: String) {}
        override fun warning(tag: String, message: String) {}
        override fun error(tag: String, message: String, throwable: Throwable?) {}
    }

    private object NoopAnalytics : AnalyticsTracker {
        override fun setUserId(userId: String) {}
        override fun setUserProperties(properties: Map<String, Any>) {}
        override fun screenView(name: String) {}
        override fun event(name: String, params: Map<String, Any>) {}
    }
}

private const val TaskCount = 30

/** A 3-button navigation bar. */
private const val NavBarDp = 48f

private const val SnackText = "Task added"

/** A docked keyboard's height, roughly Gboard's on the owner's Pixel 9. */
private const val KeyboardDp = 300f

/** `V2ShellMetrics.PlateHeight` (action row + tabs), which leaves while the dock is up. */
private val shellPlate = 126.dp

/** The owner's Pixel 9: 375 × 843dp at 460dpi. */
private const val OwnerPixel9 = "w375dp-h843dp-normal-notlong-notround-any-460dpi-keyshidden-nonav"

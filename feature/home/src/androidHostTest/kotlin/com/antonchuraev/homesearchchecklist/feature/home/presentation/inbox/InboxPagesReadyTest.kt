package com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox

import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composer
import androidx.compose.runtime.CompositionTracer
import androidx.compose.runtime.InternalComposeTracingApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.afterTick
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.TaskDraft
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NoOpAppLogger
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * What the Inbox builds, and when: the page beside the open one is ready before the tap, a tick redraws one
 * row, and a page nobody sees is left alone.
 *
 * Counted by the compiler's own trace markers: a skipped composable reports nothing. Robolectric turns the
 * lazy layouts' own prefetch off, so everything counted here is the screen's doing.
 */
@OptIn(InternalComposeTracingApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-normal-long-notround-any-420dpi-keyshidden-nonav")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class InboxPagesReadyTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val ran = mutableListOf<String>()
    private val intents = mutableListOf<InboxIntent>()
    private var state by mutableStateOf(content(pageCount = 5))

    @Before
    fun setUp() {
        stopKoin()
        startKoin {
            modules(module {
                single<AnalyticsTracker> { InboxAiEntryAnalyticsTest.NoOpAnalytics }
                single<AppLogger> { NoOpAppLogger }
            })
        }
        Composer.setTracer(object : CompositionTracer {
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) {
                ran += info.substringBefore(" (").substringAfterLast(".")
            }

            override fun traceEventEnd() = Unit
            override fun isTraceInProgress() = true
        })
    }

    @After
    fun tearDown() {
        Composer.setTracer(object : CompositionTracer {
            override fun traceEventStart(key: Int, dirty1: Int, dirty2: Int, info: String) = Unit
            override fun traceEventEnd() = Unit
            override fun isTraceInProgress() = false
        })
        stopKoin()
    }

    // ── Built ahead ──────────────────────────────────────────────────────────

    @Test
    fun theFirstFrameBuildsOnePage_andTheNeighbourFollowsInTheQuiet() {
        open()

        assertEquals(TASKS, rows(), "the first frame must build the open page alone")
        assertTrue(isBuilt(0) && !isBuilt(1))

        settle()

        assertTrue(isBuilt(1), "the neighbour must be built before the user asks for it")
        assertTrue(!isBuilt(2), "and no page further than that")
    }

    @Test
    fun aTapOnTheNextTab_buildsNoRow() {
        open()
        settle()

        val built = during { tapTab(1) }

        rule.onNodeWithText(text(1, 0)).assertIsDisplayed()
        assertEquals(0, built, "rows built between the tap and the end of the animation")

        settle()
        assertTrue(isBuilt(0) && isBuilt(2), "both neighbours of the new page are ready")
    }

    @Test
    fun aTapOnAFarTab_buildsItsPageOnly() {
        open()
        settle()

        val built = during { tapTab(4) }

        rule.onNodeWithText(text(4, 0)).assertIsDisplayed()
        rule.onNodeWithTag("page_tab_4").assertIsSelected()
        assertEquals(TASKS, built, "the pages between must not be built")

        settle()
        assertEquals(listOf(3, 4), (0..4).filter(::isBuilt), "the pages kept")
    }

    /** The user is faster than the quiet: the page is built on the way, never shown blank. */
    @Test
    fun aSwipeToAPageThatIsNotReady_showsItsRows() {
        open()
        assertTrue(!isBuilt(1))

        rule.onNodeWithTag(InboxContentTag).performTouchInput { swipeLeft() }
        rule.waitForIdle()

        rule.onNodeWithText(text(1, 0)).assertIsDisplayed()
    }

    // ── What a kept page must not lose or do ─────────────────────────────────

    @Test
    fun aPageThatWasLeftFarBehind_keepsItsScroll() {
        state = content(pageCount = 5, tasks = 40)
        open()
        rule.onNodeWithTag(InboxContentTag).performTouchInput { swipeUp() }
        rule.waitForIdle()
        assertTrue(rule.onAllNodesWithText(text(0, 0)).fetchSemanticsNodes().isEmpty(), "the list is scrolled")

        tapTab(4)
        settle()
        assertTrue(!isBuilt(0) && rule.onAllNodesWithText(text(4, 0)).fetchSemanticsNodes().isNotEmpty())
        tapTab(0)
        settle()

        rule.onNodeWithTag("page_tab_0").assertIsSelected()
        assertTrue(rule.onAllNodesWithText(text(0, 0)).fetchSemanticsNodes().isEmpty(), "the scroll must be back")
    }

    @Test
    fun aReadyPageIsSilent_untilItIsOpened() {
        open()
        settle()
        assertTrue(isBuilt(1))
        assertTrue(rule.onAllNodesWithText(text(1, 0)).fetchSemanticsNodes().isEmpty(), "a screen reader must not find it")

        tapTab(1)
        rule.waitForIdle()

        rule.onNodeWithText(text(1, 0)).assertIsDisplayed()
        assertTrue(rule.onAllNodesWithText(text(0, 0)).fetchSemanticsNodes().isEmpty(), "nor the page that was left")
    }

    /** The promo counts the days it was SEEN: the Inbox page stays composed beside a project. */
    @Test
    fun thePromoOfTheLeftPage_isReportedOffScreen() {
        state = state.copy(telegramPromoVisible = true, telegramPromoTracksSlot = true)
        open()
        settle()
        assertEquals(InboxIntent.OnTelegramPromoSlotOnScreen(true), promoReports().last())

        tapTab(1)
        settle()
        assertTrue(isBuilt(0))
        assertEquals(InboxIntent.OnTelegramPromoSlotOnScreen(false), promoReports().last())

        tapTab(0)
        settle()
        assertEquals(InboxIntent.OnTelegramPromoSlotOnScreen(true), promoReports().last())
    }

    // ── What is built again ──────────────────────────────────────────────────

    @Test
    fun aTick_redrawsOneRow() {
        open()
        settle()

        val before = ran.size
        state = state.copy(pages = state.pages.mapIndexed { i, page -> if (i == 0) page.ticked(2) else page })
        rule.waitForIdle()

        val after = ran.drop(before)
        assertEquals(1, after.count { it == ROW }, "rows")
        assertEquals(1, after.count { it == PAGE }, "pages")
    }

    /** The nearest task is marked in the list: ticking it moves the mark, and only the two rows change. */
    @Test
    fun aTickOnTheNearestTask_redrawsItAndTheNextOne() {
        val page = state.pages[0]
        val dated = page.copy(tasks = page.tasks.mapIndexed { i, task -> if (i < 2) InboxTask(task.item.withReminderAt(NOW + (i + 1) * HOUR)) else task })
        state = state.copy(pages = listOf(dated) + state.pages.drop(1))
        open()
        settle()

        val built = during { state = state.copy(pages = listOf(dated.ticked(0)) + state.pages.drop(1)) }

        assertEquals(2, built)
    }

    @Test
    fun aMinuteOfTheClock_leavesHiddenPagesAndUndatedRowsAlone() {
        open()
        settle()

        val before = ran.size
        state = state.copy(nowMillis = NOW + MINUTE)
        rule.waitForIdle()

        val after = ran.drop(before)
        assertEquals(0, after.count { it == ROW }, "a row without a date has no use for the clock")
        assertEquals(1, after.count { it == PAGE }, "only the open page regroups")
    }

    /** The hidden page catches up once it is open and at rest, not in the frames of the tap. */
    @Test
    fun aPageOpenedLater_isOnTheCurrentClock() {
        val page = state.pages[1]
        val dated = page.copy(tasks = page.tasks.mapIndexed { i, task -> if (i == 0) InboxTask(task.item.withReminderAt(NOW + HOUR)) else task })
        state = state.copy(pages = state.pages.mapIndexed { i, it -> if (i == 1) dated else it })
        open()
        settle()
        state = state.copy(nowMillis = NOW + 30 * MINUTE)
        rule.waitForIdle()

        tapTab(1)
        rule.waitForIdle()

        rule.onNodeWithText("In 30 minutes").assertIsDisplayed()
    }

    @Test
    fun typingInTheDock_leavesThePagesAlone() {
        open()
        settle()

        val before = ran.size
        state = state.copy(draft = TaskDraft(text = "B"))
        rule.waitForIdle()

        val after = ran.drop(before)
        assertEquals(0, after.count { it == ROW || it == PAGE }, "pages and rows")
        assertEquals(0, after.count { it == TAB }, "tabs")
    }

    @Test
    fun aChangeOfThePage_redrawsTwoTabs() {
        open()
        settle()

        val before = ran.size
        tapTab(1)
        rule.waitForIdle()

        assertEquals(2, ran.drop(before).count { it == TAB }, "the tab that was left and the one that was opened")
    }

    // ── Harness ──────────────────────────────────────────────────────────────

    private fun open() {
        rule.setContent {
            AppTheme(darkTheme = false) {
                InboxScreen(
                    state = state,
                    contentBottomPadding = 0.dp,
                    onIntent = remember { { intents += it } },
                    snackbarHostState = remember { SnackbarHostState() },
                    swallowRootBack = false,
                    createDockOpen = false,
                    onCreateDockDismiss = {},
                )
            }
        }
        rule.waitForIdle()
    }

    /** Long enough for every page that is built ahead. */
    private fun settle() {
        rule.mainClock.advanceTimeBy(5_000)
        rule.waitForIdle()
    }

    private fun tapTab(index: Int) {
        rule.onNodeWithTag("page_tab_$index").performClick()
    }

    /** Rows built by [action] and the animation after it, but not in the quiet that follows. */
    private fun during(action: () -> Unit): Int {
        val before = rows()
        action()
        rule.waitForIdle()
        return rows() - before
    }

    private fun rows() = ran.count { it == ROW }

    private fun promoReports() = intents.filterIsInstance<InboxIntent.OnTelegramPromoSlotOnScreen>()

    /** Composed, on screen or not. */
    private fun isBuilt(page: Int) = rule.onAllNodesWithText(text(page, 0), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun InboxPage.ticked(index: Int) =
        copy(tasks = tasks.mapIndexed { i, task -> if (i == index) InboxTask(task.item.afterTick(!task.checked, NOW)) else task })

    private companion object {
        const val TASKS = 6
        const val ROW = "TaskRow"
        const val PAGE = "InboxPageList"
        const val TAB = "PageTabItem"
        const val MINUTE = 60_000L
        const val HOUR = 60 * MINUTE

        val NOW = LocalDateTime(2026, 8, 13, 12, 0).toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()

        fun text(page: Int, task: Int) = "Task $task of page $page"

        fun content(pageCount: Int, tasks: Int = TASKS) = InboxScreenState.Content(
            pages = List(pageCount) { page ->
                InboxPage(
                    checklistId = page + 1L,
                    title = if (page == 0) "Inbox" else "List $page",
                    isInbox = page == 0,
                    tasks = List(tasks) { InboxTask(ChecklistFillItem(text = text(page, it), checked = false)) },
                )
            },
            nowMillis = NOW,
        )
    }
}

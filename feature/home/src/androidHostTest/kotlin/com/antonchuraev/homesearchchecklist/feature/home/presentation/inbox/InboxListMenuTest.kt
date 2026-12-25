package com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.EnsureInboxUseCase
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeHeaderHost
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomePane
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeSharedHeader
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.HomeView
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.HomeViewMotion
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NoOpAppLogger
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.FakeChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.FakeDisplayPrefs
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.FakeNavigator
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.FakePaywallRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.FakeRemoteConfigProvider
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.FakeUserDataRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.NoOpAnalytics
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.NoOpAttachmentStorage
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.NoOpCalendarEventLauncher
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.NoOpScheduler
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.NoOpSmartDateParser
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetUserLimitsUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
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
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The list's ⋮ on the way it really runs: header → [InboxViewModel] → state → header. A menu state set by
 * hand hid that the system Inbox page never opened it (2026-12-23). A project page opens the project's
 * settings sheet; its actions are in [InboxProjectMenuTest].
 *
 * ⛔ No `runTest`: the ViewModel's clock loop would hang it, see [InboxAiEntryAnalyticsTest].
 *
 * Run: `./gradlew :feature:home:testAndroidHostTest --tests "*InboxListMenuTest*"`
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class InboxListMenuTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val inbox = Checklist(id = 1L, name = "Inbox", items = emptyList(), isInbox = true)
    private val project = Checklist(id = 2L, name = "Garden", items = emptyList())
    private val lists = MutableStateFlow(listOf(inbox, project))
    private val opened = mutableListOf<Long>()
    private lateinit var collector: CoroutineScope
    private lateinit var vm: InboxViewModel

    @Before
    fun setUp() {
        val main = UnconfinedTestDispatcher()
        Dispatchers.setMain(main)
        stopKoin()
        startKoin {
            modules(
                module {
                    single<AnalyticsTracker> { NoOpAnalytics }
                    single<AppLogger> { NoOpAppLogger }
                },
            )
        }
        val repository = FakeChecklistRepository(lists)
        vm = InboxViewModel(
            repository = repository,
            ensureInbox = EnsureInboxUseCase(repository, NoOpAnalytics, NoOpAppLogger),
            reminderScheduler = NoOpScheduler(),
            displayPrefs = FakeDisplayPrefs(),
            navigator = object : FakeNavigator() {
                override fun navigateToChecklistDetail(checklistId: Long, focusItemId: String?, clearBackStack: Boolean) {
                    opened += checklistId
                }
            },
            analytics = NoOpAnalytics,
            getUserLimitsUseCase = GetUserLimitsUseCase(
                remoteConfigProvider = FakeRemoteConfigProvider(),
                checklistRepository = repository,
                paywallRepository = FakePaywallRepository(),
                userDataRepository = FakeUserDataRepository(),
            ),
            attachmentStorage = NoOpAttachmentStorage(),
            calendarEventLauncher = NoOpCalendarEventLauncher(),
            smartDateParser = NoOpSmartDateParser,
            logger = NoOpAppLogger,
        )
        collector = CoroutineScope(main)
        collector.launch { vm.screenState.collect {} }
    }

    @After
    fun tearDown() {
        collector.cancel()
        stopKoin()
        Dispatchers.resetMain()
    }

    private fun content() = vm.screenState.value as InboxScreenState.Content

    // ── State ─────────────────────────────────────────────────────────────────

    @Test
    fun systemInboxPage_theMenuOpens() {
        assertTrue(content().pages[content().selectedPage].isInbox)
        vm.sendIntent(InboxIntent.OnListMenuOpen)
        assertTrue(content().listMenuOpen)

        vm.sendIntent(InboxIntent.OnListMenuDismiss)
        assertFalse(content().listMenuOpen)
    }

    @Test
    fun systemInboxPage_neitherRenameNorDeleteOpens() {
        vm.sendIntent(InboxIntent.OnRenameChecklistClick)
        assertNull(content().renameDraft)

        vm.sendIntent(InboxIntent.OnDeleteChecklistClick)
        assertFalse(content().deleteConfirmationOpen)
    }

    @Test
    fun projectGoneUnderAnOpenDialog_leavesNoneOverTheInbox() {
        vm.sendIntent(InboxIntent.OnPageSelected(1))
        vm.sendIntent(InboxIntent.OnRenameChecklistClick)
        assertEquals("Garden", content().renameDraft)
        lists.value = listOf(inbox)
        assertNull(content().renameDraft)

        lists.value = listOf(inbox, project)
        vm.sendIntent(InboxIntent.OnDeleteChecklistClick)
        assertTrue(content().deleteConfirmationOpen)
        lists.value = listOf(inbox)
        assertFalse(content().deleteConfirmationOpen)
    }

    // ── Through the shared header ─────────────────────────────────────────────

    @Test
    fun systemInboxPage_moreOpensDisplayOptions_andOffersNothingElse() {
        show()
        rule.onNodeWithContentDescription("More options").performClick()
        rule.waitForIdle()
        for (item in listOf("Open project", "Rename", "Delete project", "Delete checklist")) rule.onAllNodesWithText(item).assertCountEquals(0)
        rule.onNodeWithText("Display options").assertIsDisplayed().performClick()
        rule.waitForIdle()

        assertTrue(content().displayOptionsOpen)
        assertFalse(content().listMenuOpen)
    }

    @Test
    fun projectPage_displayOptions() {
        clickOnProject("Display options")
        assertTrue(content().displayOptionsOpen)
        assertFalse(content().listMenuOpen)
    }

    @Test
    fun projectPage_open() {
        clickOnProject("Open project")
        assertEquals(listOf(project.id), opened)
        assertFalse(content().listMenuOpen)
    }

    @Test
    fun projectPage_rename() {
        clickOnProject("Rename")
        assertEquals("Garden", content().renameDraft)
        assertFalse(content().listMenuOpen)
    }

    @Test
    fun projectPage_delete() {
        clickOnProject("Delete checklist")
        assertTrue(content().deleteConfirmationOpen)
        assertFalse(content().listMenuOpen)
    }

    private fun clickOnProject(item: String) {
        vm.sendIntent(InboxIntent.OnPageSelected(1))
        show()
        // Not whichever page the pager settled on: these must act on the project.
        assertFalse(content().pages[content().selectedPage].isInbox)
        rule.onNodeWithContentDescription("Project actions").performClick()
        rule.waitForIdle()
        // No waitForIdle after it: the rename field's blinking cursor never lets Compose go idle.
        rule.onNodeWithText(item).performScrollTo().assertIsDisplayed().performClick()
        assertNull(content().projectMenu, "the sheet closes before the row acts")
    }

    private fun show() {
        rule.setContent {
            val state by vm.screenState.collectAsState()
            val host = remember { HomeHeaderHost() }
            AppTheme(darkTheme = false) {
                Box(Modifier.fillMaxSize()) {
                    InboxScreen(
                        state = state,
                        contentBottomPadding = 0.dp,
                        onIntent = vm::sendIntent,
                        snackbarHostState = remember { SnackbarHostState() },
                        swallowRootBack = false,
                        createDockOpen = false,
                        onCreateDockDismiss = {},
                        anchorChecklistId = (state as? InboxScreenState.Content)?.let { it.pages[it.selectedPage].checklistId },
                        sharedHeader = host,
                    )
                    HomeSharedHeader(
                        host = host,
                        selected = HomeView.Inbox,
                        motion = remember { HomeViewMotion(HomePane(desk = false, transient = false, resolved = true)) },
                        onSelect = {},
                        creditsSource = null,
                    )
                }
            }
        }
        rule.waitForIdle()
    }
}

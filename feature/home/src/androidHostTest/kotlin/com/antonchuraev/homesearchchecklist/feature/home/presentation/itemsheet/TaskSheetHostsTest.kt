package com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet

import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentCloudStoragePort
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentOpener
import com.antonchuraev.homesearchchecklist.core.common.api.AttachmentStoragePort
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.EnsureInboxUseCase
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.PendingRepeatConfig
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.ReminderTab
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarRoute
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarViewModel
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.ChecklistDetailContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.ChecklistDetailIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.ChecklistDetailState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NoOpAppLogger
import com.antonchuraev.homesearchchecklist.feature.home.presentation.exactalarm.LocalReminderAskShown
import com.antonchuraev.homesearchchecklist.feature.home.presentation.fullscreen.FullScreenAsk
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
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxScreenState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxViewModel
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodayIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodayViewModel
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetUserLimitsUseCase
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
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
import java.lang.reflect.Proxy
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The Inbox and one project, one task in each, behind the real ViewModels. */
private class TaskSheetLists {

    val milk = ChecklistFillItem(text = "Buy milk", checked = false)
    val plumber = ChecklistFillItem(text = "Call the plumber", checked = false)
        .withNote("The kitchen tap drips.")
        .withReminderAt(System.currentTimeMillis() + 26 * 3_600_000L)

    val lists = listOf(
        Checklist(id = 1L, name = "Inbox", items = emptyList(), isInbox = true),
        Checklist(id = 2L, name = "Home", items = emptyList(), colorIndex = 2),
    )
    val fills = MutableStateFlow(
        listOf(
            ChecklistFill(id = 10L, checklistId = 1L, name = "", items = listOf(milk), isDefault = true),
            ChecklistFill(id = 20L, checklistId = 2L, name = "", items = listOf(plumber), isDefault = true),
        ),
    )

    fun stored(id: String) = fills.value.flatMap { it.items }.first { it.id == id }

    private val repository = object : ChecklistRepository by FakeChecklistRepository(flowOf(lists)) {
        override suspend fun getChecklistById(id: Long) = lists.firstOrNull { it.id == id }
        override fun observeChecklistById(id: Long): Flow<Checklist?> = flowOf(lists.firstOrNull { it.id == id })
        override fun getFillsByChecklistId(checklistId: Long) = fills.map { all -> all.filter { it.checklistId == checklistId } }
        override fun getDefaultFillByChecklistId(checklistId: Long): Flow<ChecklistFill?> =
            fills.map { all -> all.firstOrNull { it.checklistId == checklistId } }
        override suspend fun getFillById(id: Long) = fills.value.firstOrNull { it.id == id }
        override suspend fun updateFill(fill: ChecklistFill) {
            fills.value = fills.value.map { if (it.id == fill.id) fill else it }
        }
        override fun observeRemindersInRange(fromMs: Long, toMs: Long): Flow<List<TodayReminderInfo>> = flowOf(emptyList())
    }

    private val limits = GetUserLimitsUseCase(
        FakeRemoteConfigProvider(), repository, FakePaywallRepository(), FakeUserDataRepository(),
    )

    fun inbox(fullScreenAsk: FullScreenAsk? = null) = InboxViewModel(
        repository = repository,
        ensureInbox = EnsureInboxUseCase(repository, NoOpAnalytics, NoOpAppLogger),
        reminderScheduler = NoOpScheduler(),
        displayPrefs = FakeDisplayPrefs(),
        navigator = FakeNavigator(),
        analytics = NoOpAnalytics,
        getUserLimitsUseCase = limits,
        attachmentStorage = NoOpAttachmentStorage(),
        calendarEventLauncher = NoOpCalendarEventLauncher(),
        smartDateParser = NoOpSmartDateParser,
        logger = NoOpAppLogger,
        fullScreenAsk = fullScreenAsk,
    )

    fun today() = TodayViewModel(
        repository = repository,
        ensureInbox = EnsureInboxUseCase(repository, NoOpAnalytics, NoOpAppLogger),
        appNavigator = FakeNavigator(),
        reminderScheduler = NoOpScheduler(),
        analytics = NoOpAnalytics,
        logger = NoOpAppLogger,
        getUserLimitsUseCase = limits,
        smartDateParser = NoOpSmartDateParser,
    )

    fun calendar() = CalendarViewModel(repository, FakeNavigator(), NoOpAppLogger)
}

/** A tick from the sheet is written into the list the task lives in. */
@OptIn(ExperimentalCoroutinesApi::class)
// Robolectric: the ViewModels resolve their messages through Compose resources.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TaskSheetTickTest {

    private val data = TaskSheetLists()
    private lateinit var collector: CoroutineScope

    @Before
    fun setUp() {
        val main = UnconfinedTestDispatcher()
        Dispatchers.setMain(main)
        collector = CoroutineScope(main)
    }

    @After
    fun tearDown() {
        collector.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun inbox_aTaskOfAnotherPageIsTickedInItsOwnList() {
        val vm = data.inbox()
        collector.launch { vm.screenState.collect {} }
        assertEquals(0, (vm.screenState.value as InboxScreenState.Content).selectedPage)

        vm.sendIntent(InboxIntent.OnTaskCheckedChanged(data.plumber.id, checked = true))

        assertEquals(true, data.stored(data.plumber.id).checked)
        assertEquals(false, data.stored(data.milk.id).checked)
    }

    /** What the card draws, not what the controller remembers: the Inbox used to lose the switched-off series. */
    @Test
    fun inbox_theCardOfASeriesCanSwitchItsReminderBackOn() {
        val series = data.milk.withRepeatRule(ReminderRepeatRule(RepeatType.MONTHLY), 9 * 60, System.currentTimeMillis() + 12 * 86_400_000L)
        data.fills.value = data.fills.value.map { fill -> if (fill.id == 10L) fill.copy(items = listOf(series)) else fill }
        val vm = data.inbox()
        collector.launch { vm.screenState.collect {} }
        fun card() = (vm.screenState.value as InboxScreenState.Content).itemSheet

        vm.sendIntent(InboxIntent.OnTaskDetailsClick(series.id))
        assertEquals(ItemSheetUi(item = series), card())
        vm.sendIntent(InboxIntent.OnTaskAlarmChanged(false))
        assertNull(data.stored(series.id).repeatRule)
        assertEquals(series, card().pausedSeries)

        vm.sendIntent(InboxIntent.OnTaskAlarmChanged(true))
        assertEquals(series, data.stored(series.id))
        assertEquals(ItemSheetUi(item = series), card())
    }

    @Test
    fun inbox_aRepeatStartsOnTheTasksDate() {
        val vm = data.inbox()
        collector.launch { vm.screenState.collect {} }

        vm.sendIntent(InboxIntent.OnTaskDetailsClick(data.plumber.id))
        vm.sendIntent(InboxIntent.OnReminderTabSelected(ReminderTab.REPEAT))
        val config = assertNotNull((vm.screenState.value as InboxScreenState.Content).itemSheet.reminder?.pendingRepeatConfig)
        vm.sendIntent(InboxIntent.OnSmartPresetSelected(config.copy(type = RepeatType.MONTHLY)))
        vm.sendIntent(InboxIntent.OnRepeatSave)

        val minute = 60_000L
        assertEquals(data.plumber.reminderAt!! / minute * minute, data.stored(data.plumber.id).repeatNextAt)
    }

    @Test
    fun calendar_aTickAfterSavingANewNameKeepsBoth() {
        val vm = data.today()
        collector.launch { vm.itemSheet.collect {} }
        vm.sendIntent(TodayIntent.OnOpenTask(checklistId = 2L, fillId = 20L, itemId = data.plumber.id))
        vm.sendIntent(TodayIntent.OnItemSheet(ItemSheetAction.TextEditStart))
        vm.sendIntent(TodayIntent.OnItemSheet(ItemSheetAction.TextDraftChanged("Call the electrician")))
        vm.sendIntent(TodayIntent.OnItemSheet(ItemSheetAction.TextEditConfirm))

        vm.sendIntent(TodayIntent.OnItemSheetTick(true))

        assertEquals("Call the electrician", data.stored(data.plumber.id).text)
        assertEquals(true, data.stored(data.plumber.id).checked)
    }

    @Test
    fun calendar_theSheetTicksItsTaskAndCloses_andUnticksItAgain() {
        val vm = data.today()
        collector.launch { vm.itemSheet.collect {} }
        collector.launch { vm.itemSheetProject.collect {} }
        val open = TodayIntent.OnOpenTask(checklistId = 2L, fillId = 20L, itemId = data.plumber.id)

        vm.sendIntent(open)
        assertEquals(data.plumber, assertNotNull(vm.itemSheet.value).item)
        assertEquals(ItemSheetProject(2L, "Home", isInbox = false, colorIndex = 2), vm.itemSheetProject.value)
        vm.sendIntent(TodayIntent.OnItemSheetTick(true))
        assertEquals(true, data.stored(data.plumber.id).checked)
        assertNull(vm.itemSheet.value)

        vm.sendIntent(open)
        vm.sendIntent(TodayIntent.OnItemSheetTick(false))
        assertEquals(false, data.stored(data.plumber.id).checked)
        assertNull(vm.itemSheet.value)
    }
}

/** The "Full screen" switch stands on the reminder sheet: the ask it raises replaces that sheet, and Back returns to it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReminderSheetUnderTheAskTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val data = TaskSheetLists()

    @Before
    fun setUp() {
        stopKoin()
        startKoin {
            modules(
                module {
                    single<AnalyticsTracker> { NoOpAnalytics }
                    single<AppLogger> { NoOpAppLogger }
                    single<AttachmentStoragePort> { NoOpAttachmentStorage() }
                    single<AttachmentCloudStoragePort> {
                        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(AttachmentCloudStoragePort::class.java)) { _, _, _ -> null }
                            as AttachmentCloudStoragePort
                    }
                    single { AttachmentOpener() }
                },
            )
        }
        rule.mainClock.autoAdvance = false
    }

    @After
    fun tearDown() = stopKoin()

    @Test
    fun inbox_theAskReplacesTheReminderSheet_andTheDraftComesBack() {
        val ask = ask()
        val vm = data.inbox(ask)
        fun draft() = assertNotNull((vm.screenState.value as InboxScreenState.Content).itemSheet.reminder)
        show(ask) {
            val state by vm.screenState.collectAsStateWithLifecycle()
            InboxScreen(
                state = state,
                contentBottomPadding = 0.dp,
                onIntent = vm::sendIntent,
                snackbarHostState = SnackbarHostState(),
                swallowRootBack = false,
                createDockOpen = false,
                onCreateDockDismiss = {},
            )
        }
        // The task has no date, so everything on the sheet is a draft.
        vm.sendIntent(InboxIntent.OnTaskDetailsClick(data.milk.id))
        vm.sendIntent(InboxIntent.OnReminderTabSelected(ReminderTab.REPEAT))
        settle()
        vm.sendIntent(InboxIntent.OnSmartPresetSelected(draft().pendingRepeatConfig!!.copy(type = RepeatType.MONTHLY)))
        settle()
        click("reminder_sheet_more")
        val before = draft()
        click("reminder_sheet_full_screen")

        assertEquals(true, ask.shown.value)
        assertNoReminderSheet()

        rule.runOnIdle { ask.skip() }
        settle()
        assertEquals(before.copy(fullScreen = true), draft())
        // The same page of it, too.
        rule.onNodeWithTag("reminder_sheet_full_screen").assertIsOn()
        assertEquals(data.milk, data.stored(data.milk.id))
    }

    @Test
    fun detail_theAskReplacesTheReminderSheetOfATask() = detailSheet(
        ChecklistDetailState.Content(
            checklist = data.lists[1],
            defaultFill = data.fills.value[1],
            itemReminderSheetFor = data.plumber.id,
            activeItemReminderTab = ReminderTab.REPEAT,
            pendingRepeatConfig = PendingRepeatConfig(type = RepeatType.MONTHLY),
            itemReminderFullScreen = true,
        ),
    )

    @Test
    fun detail_theAskReplacesTheReminderSheetOfTheList() = detailSheet(
        ChecklistDetailState.Content(
            checklist = data.lists[1].copy(reminderFullScreen = true),
            defaultFill = data.fills.value[1],
            showReminderSheet = true,
            activeReminderTab = ReminderTab.REPEAT,
            pendingRepeatConfig = PendingRepeatConfig(type = RepeatType.MONTHLY),
        ),
    )

    private fun detailSheet(state: ChecklistDetailState.Content) {
        val ask = ask()
        val intents = mutableListOf<ChecklistDetailIntent>()
        show(ask) {
            ChecklistDetailContent(
                state = state,
                onIntent = { intents += it },
                useInlineAddRow = true,
                onOpenChat = {},
                onMicClick = {},
                onCallClick = {},
            )
        }
        settle()
        rule.onNodeWithTag("reminder_sheet_repeat_monthly").assertIsSelected()
        click("reminder_sheet_more")
        intents.clear()

        CoroutineScope(Dispatchers.Unconfined).launch { ask.afterSwitchedOn() }
        settle()
        assertNoReminderSheet()

        rule.runOnIdle { ask.skip() }
        settle()
        rule.onNodeWithTag("reminder_sheet_full_screen").assertIsOn()
        assertEquals(emptyList(), intents, "a covered sheet is not a dismissed one")
    }

    private fun assertNoReminderSheet() {
        for (tag in listOf("reminder_sheet_full_screen", "reminder_sheet_tabs")) rule.onNodeWithTag(tag).assertDoesNotExist()
    }

    private fun ask() = FullScreenAsk(
        scheduler = object : ChecklistReminderScheduler by NoOpScheduler() {
            override fun canUseFullScreenIntent() = false
        },
        datastore = AppDatastore(MemoryStore(), Dispatchers.Unconfined),
        logger = NoOpAppLogger,
        scope = CoroutineScope(Dispatchers.Unconfined),
    )

    /** The flag is wired as in App.kt. */
    private fun show(ask: FullScreenAsk, screen: @Composable () -> Unit) {
        rule.setContent {
            val shown by ask.shown.collectAsStateWithLifecycle()
            AppTheme(darkTheme = false) {
                CompositionLocalProvider(LocalReminderAskShown provides shown, content = screen)
            }
        }
        settle()
    }

    private fun click(tag: String) {
        rule.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    /** By hand: the minute clock of the sheet never lets the test go idle by itself. */
    private fun settle() = repeat(10) {
        rule.mainClock.advanceTimeBy(200)
        rule.waitForIdle()
    }

    private class MemoryStore : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
        override val data: Flow<Preferences> = state
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            transform(state.value).also { state.value = it }
    }
}

/**
 * The sheet over the screens that open it.
 *
 *   ./gradlew :feature:home:recordRoborazziAndroidHostTest --tests "<this class>"
 */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-port-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TaskSheetHostShotsTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val data = TaskSheetLists()

    @Before
    fun setUp() {
        stopKoin()
        startKoin {
            modules(
                module {
                    single<AnalyticsTracker> { NoOpAnalytics }
                    single<AppLogger> { NoOpAppLogger }
                    single<AttachmentStoragePort> { NoOpAttachmentStorage() }
                    single<AttachmentCloudStoragePort> { fake() }
                    single { AttachmentOpener() }
                },
            )
        }
    }

    @After
    fun tearDown() = stopKoin()

    @Test
    fun inbox() {
        val vm = data.inbox()
        shot("task_sheet_on_inbox", open = { vm.sendIntent(InboxIntent.OnTaskDetailsClick(data.plumber.id)) }) {
            val state by vm.screenState.collectAsStateWithLifecycle()
            InboxScreen(
                state = state,
                contentBottomPadding = 0.dp,
                onIntent = vm::sendIntent,
                snackbarHostState = SnackbarHostState(),
                swallowRootBack = false,
                createDockOpen = false,
                onCreateDockDismiss = {},
            )
        }
    }

    @Test
    fun calendar() {
        val today = data.today()
        val calendar = data.calendar()
        shot("task_sheet_on_calendar", open = { today.sendIntent(TodayIntent.OnOpenTask(2L, 20L, data.plumber.id)) }) {
            CalendarRoute(
                drawerState = null,
                captureEnabled = true,
                onAddTaskRowClick = {},
                todayViewModel = today,
                calendarViewModel = calendar,
            )
        }
    }

    @Test
    fun detail() = shot("task_sheet_on_detail") {
        ChecklistDetailContent(
            state = ChecklistDetailState.Content(
                checklist = data.lists[1],
                defaultFill = data.fills.value[1],
                itemDetailsSheetFor = data.plumber.id,
            ),
            onIntent = {},
            useInlineAddRow = true,
            onOpenChat = {},
            onMicClick = {},
            onCallClick = {},
        )
    }

    private fun shot(name: String, open: () -> Unit = {}, content: @Composable () -> Unit) {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent { AppTheme(darkTheme = false, content = content) }
        repeat(2) { step ->
            repeat(10) {
                composeTestRule.mainClock.advanceTimeBy(200)
                composeTestRule.waitForIdle()
            }
            if (step == 0) composeTestRule.runOnIdle(open)
        }
        captureScreenRoboImage("build/design-refresh-shots/${name}_w360_light.png")
    }

    private inline fun <reified T : Any> fake(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, _, _ -> null } as T
}

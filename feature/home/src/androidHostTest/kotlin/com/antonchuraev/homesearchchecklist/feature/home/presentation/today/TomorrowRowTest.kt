package com.antonchuraev.homesearchchecklist.feature.home.presentation.today

import androidx.activity.ComponentActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.ReminderTarget
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTheme
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder.ReminderCoordinator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.CompletedFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.CompletedItemsRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ItemReminderWriter
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.CarryOverUseCase
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.EnsureInboxUseCase
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarScreen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.RecordingAnalytics
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NoOpAppLogger
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.FakeChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.FakeNavigator
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.FakePaywallRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.FakeRemoteConfigProvider
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.FakeUserDataRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.NoOpScheduler
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.NoOpSmartDateParser
import com.antonchuraev.homesearchchecklist.feature.home.presentation.notifications.NotificationsBannerSession
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.CaptureQuestionAnswer
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.CaptureQuestionHolder
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.CaptureQuestionSurface
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetUserLimitsUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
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
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** "What about tomorrow?": the last task ticked, one tap, a task for tomorrow at 9:00; asked once a day. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-port-xhdpi")
class TomorrowRowTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val list = MutableStateFlow(Checklist(id = 1L, name = "Inbox", items = emptyList(), isInbox = true))
    private val fill = MutableStateFlow(
        ChecklistFill(
            id = 10L, checklistId = 1L, name = "", isDefault = true,
            items = listOf(ChecklistFillItem(text = "Buy milk", checked = false).withReminderAt(System.currentTimeMillis())),
        ),
    )
    private val analytics = RecordingAnalytics()
    private val store = AppDatastore(MemoryStore(), Dispatchers.Unconfined)
    private val otherTab = MutableStateFlow(false)
    private var dockOpen by mutableStateOf(false)
    private var vm by mutableStateOf<TodayViewModel?>(null)

    private val repository = object : ChecklistRepository by FakeChecklistRepository(MutableStateFlow(listOf(list.value))) {
        override suspend fun getChecklistById(id: Long): Checklist = list.value
        override fun getDefaultFillByChecklistId(checklistId: Long): Flow<ChecklistFill?> = fill
        override suspend fun getFillById(id: Long): ChecklistFill = fill.value
        override suspend fun updateFill(fill: ChecklistFill) {
            this@TomorrowRowTest.fill.value = fill
        }
        override suspend fun updateChecklistTemplate(checklist: Checklist) {
            list.value = checklist
        }
        override fun observeRemindersInRange(fromMs: Long, toMs: Long): Flow<List<TodayReminderInfo>> = fill.map { fill ->
            fill.items.filter { !it.checked && it.reminderAt in fromMs..toMs }.map {
                TodayReminderInfo.ItemLevel(1L, "Inbox", 10L, it.id, it.text, it.reminderAt!!, isRecurring = false, isInbox = true)
            }
        }
        override suspend fun countActiveReminders() = 0
        override suspend fun countActiveRepeatSchedules() = 0
    }

    private val completed = object : CompletedItemsRepository {
        override fun observeItemsCompletedSince(sinceMillis: Long) = fill.map { fill ->
            fill.items.filter { it.checked }.map { CompletedFillItem(1L, 10L, true, it, System.currentTimeMillis()) }
        }
    }

    private val question = CaptureQuestionHolder(
        repository = repository,
        coordinator = ReminderCoordinator(repository, NoOpScheduler()),
        datastore = AppDatastore(MemoryStore(), Dispatchers.Unconfined),
        supported = true,
        limits = { null },
        session = NotificationsBannerSession { 0L },
        analytics = analytics,
        logger = NoOpAppLogger,
        scope = CoroutineScope(Dispatchers.Unconfined),
        otherTab = otherTab,
    )

    private fun viewModel(carryOver: CarryOverUseCase? = null) = TodayViewModel(
        repository = repository,
        ensureInbox = EnsureInboxUseCase(repository, analytics, NoOpAppLogger),
        appNavigator = FakeNavigator(),
        reminderScheduler = NoOpScheduler(),
        analytics = analytics,
        logger = NoOpAppLogger,
        getUserLimitsUseCase = GetUserLimitsUseCase(
            remoteConfigProvider = FakeRemoteConfigProvider(),
            checklistRepository = repository,
            paywallRepository = FakePaywallRepository(),
            userDataRepository = FakeUserDataRepository(),
        ),
        smartDateParser = NoOpSmartDateParser,
        completedItems = completed,
        carryOver = carryOver,
        datastore = store,
        captureQuestion = question,
    )

    @Before
    fun setUp() {
        stopKoin()
        startKoin {
            modules(
                module {
                    single<AnalyticsTracker> { analytics }
                    single<AppLogger> { NoOpAppLogger }
                },
            )
        }
        vm = viewModel()
        compose.setContent {
            val vm = vm ?: return@setContent
            val myDay by vm.myDay.collectAsState()
            val evening by vm.evening.collectAsState()
            val tomorrow by vm.tomorrow.collectAsState()
            val draft by vm.draft.collectAsState()
            AppTheme(darkTheme = false) {
                CalendarScreen(
                    todayState = TodayScreenState.Loading,
                    calendarState = CalendarState.Empty,
                    drawerState = null,
                    onTodayReminderClick = { _, _ -> },
                    onTodayRetry = {},
                    onCalendarIntent = {},
                    draft = draft,
                    captureEnabled = true,
                    captureDockOpen = dockOpen,
                    onCaptureDockDismiss = { dockOpen = false },
                    onAddTaskRowClick = { dockOpen = true },
                    myDay = myDay,
                    onMyDayIntent = vm::onIntent,
                    evening = evening,
                    tomorrow = tomorrow,
                )
            }
        }
    }

    @After
    fun tearDown() = stopKoin()

    private fun tickLast() {
        val task = assertNotNull((vm!!.myDay.value as MyDayState.Content).today.single())
        vm!!.onIntent(TodayIntent.OnTaskDone(task))
        settle()
    }

    /** The row is reported as seen after a moment. */
    private fun settle() {
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
    }

    private fun write(text: String) {
        vm!!.onIntent(TodayIntent.OnQuickAddTextChanged(text))
        vm!!.onIntent(TodayIntent.OnQuickAddSubmit)
        settle()
    }

    private val row get() = compose.onNodeWithTag(TomorrowRowTag)
    private fun tomorrowAt9() = LocalDate.now().plusDays(1).atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun open() = fill.value.items.filter { !it.checked }
    private fun events(name: String) = analytics.events.filter { it.first == name }.map { it.second }

    @Test
    fun `one tap after the last task, and what is written is for tomorrow at nine`() {
        compose.waitForIdle()
        row.assertDoesNotExist()
        tickLast()
        compose.onNodeWithText("What about tomorrow?").assertExists()
        assertFalse(dockOpen, "nothing opens by itself")

        row.performClick()
        settle()
        assertTrue(dockOpen)
        write("Pay the bill")
        assertEquals(listOf("Pay the bill" to tomorrowAt9()), open().map { it.text to it.reminderAt })
        compose.onNodeWithText("Tomorrow: 1 task").assertExists()

        write("Call Mum")
        assertEquals(tomorrowAt9(), open().last().reminderAt, "the dock stays for tomorrow until it closes")
        compose.onNodeWithText("Tomorrow: 2 tasks").assertExists()

        dockOpen = false
        settle()
        dockOpen = true
        settle()
        write("Water the plants")
        assertEquals(LocalDate.now(), java.time.Instant.ofEpochMilli(open().last().reminderAt!!).atZone(ZoneId.systemDefault()).toLocalDate())

        val params = mapOf<String, Any>("kind" to "tomorrow", "surface" to "my_day")
        assertEquals(listOf(params), events("question_shown").filter { it["kind"] == "tomorrow" })
        assertEquals(listOf(params + ("answer" to "add")), events("question_answered"))
    }

    @Test
    fun `asked once a day - it stays for the visit, not for the next one, nor after a restart`() {
        compose.waitForIdle()
        tickLast()
        row.assertExists()
        fill.value = fill.value.copy(items = fill.value.items.map { it.withChecked(false, 0L) })
        settle()
        row.assertDoesNotExist()
        tickLast()
        row.assertExists()

        otherTab.value = true
        settle()
        row.assertDoesNotExist()
        vm = viewModel()
        settle()
        compose.onNodeWithTag("my_day_all_done").assertExists()
        row.assertDoesNotExist()
        assertEquals(1, events("question_shown").size)
        assertEquals(LocalDate.now().toEpochDay(), runBlocking { TomorrowQuestion.askedDay(store).first() })
    }

    @Test
    fun `yesterday's question does not count for today`() {
        runBlocking { store.saveLong("tomorrow_question_day", LocalDate.now().toEpochDay() - 1) }
        compose.waitForIdle()
        tickLast()
        row.assertExists()
    }

    @Test
    fun `it waits while another question is on screen`() {
        compose.waitForIdle()
        val task = ReminderTarget.Item(1L, 10L, fill.value.items.single().id, "Buy milk")
        fill.value = fill.value.copy(items = fill.value.items + ChecklistFillItem(text = "Fix the tap", checked = false))
        question.onTaskSaved(task.copy(itemId = fill.value.items.last().id), dueAt = null, repeats = false)
        tickLast()
        assertNotNull(question.state.value.question)
        row.assertDoesNotExist()

        question.onAnswer(CaptureQuestionAnswer.NoNeed, CaptureQuestionSurface.List)
        settle()
        assertNull(question.state.value.question)
        row.assertExists()
    }

    @Test
    fun `the day is not finished while something is left from yesterday, and undo brings it back`() {
        val rent = ChecklistFillItem(text = "Pay the rent", checked = false).withReminderAt(System.currentTimeMillis() - 86_400_000L)
        fill.value = fill.value.copy(items = listOf(rent) + fill.value.items)
        vm = viewModel(CarryOverUseCase(repository, ItemReminderWriter(repository, NoOpScheduler(), analytics), NoOpAppLogger))
        settle()
        fun day() = vm!!.myDay.value as MyDayState.Content
        val plan = planMyDay(day().today, day().nowMillis)
        assertEquals("Buy milk", plan.next?.title)
        assertEquals(listOf<String?>("Pay the rent"), plan.earlierDays.map { it.title })

        vm!!.onIntent(TodayIntent.OnTaskDone(plan.next!!))
        settle()
        compose.onNodeWithText("Pay the rent").assertExists()
        compose.onNodeWithTag("my_day_all_done").assertDoesNotExist()
        row.assertDoesNotExist()

        tickLast()
        assertEquals(2, day().doneToday)
        compose.onNodeWithTag("my_day_all_done").assertExists()

        vm!!.onIntent(TodayIntent.OnUndoDone(plan.earlierDays.single()))
        settle()
        assertEquals(listOf<String?>("Pay the rent"), day().today.map { it.title })
        compose.onNodeWithTag("my_day_all_done").assertDoesNotExist()
    }

    private class MemoryStore : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
        override val data: Flow<Preferences> = state
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            transform(state.value).also { state.value = it }
    }
}

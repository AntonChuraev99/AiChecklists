package com.antonchuraev.homesearchchecklist.feature.home.presentation.today

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigKeys
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigProvider
import com.antonchuraev.homesearchchecklist.desingsystem.components.DuePresetId
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistViewMode
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder.ReminderCoordinator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.EnsureInboxUseCase
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.DraftDueIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NoOpAppLogger
import com.antonchuraev.homesearchchecklist.feature.home.presentation.exactalarm.ExactAlarmAsk
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.FakeChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.FakeNavigator
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.FakePaywallRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.FakeRemoteConfigProvider
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.FakeUserDataRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.NoOpAnalytics
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.NoOpScheduler
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.NoOpSmartDateParser
import com.antonchuraev.homesearchchecklist.feature.home.presentation.notifications.NotificationsBannerSession
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.CaptureQuestionHolder
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetUserLimitsUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

private const val HALF_HOUR = 1_800_000L

/** What the actions of "My day" and its capture dock write to the list. */
@OptIn(ExperimentalCoroutinesApi::class)
// Robolectric: the ViewModel resolves its messages through Compose resources.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TodayTaskWritesTest {

    private var list = Checklist(id = 2L, name = "Garden", items = emptyList(), viewMode = ChecklistViewMode.Weekly)
    private var fill = ChecklistFill(id = 20L, checklistId = 2L, name = "", items = emptyList(), isDefault = true)
    private var active = 0
    private val paywalls = mutableListOf<String>()

    private val repository = object : ChecklistRepository by FakeChecklistRepository(MutableStateFlow(listOf(list))) {
        override suspend fun getChecklistById(id: Long): Checklist? = list.takeIf { it.id == id }
        override fun getDefaultFillByChecklistId(checklistId: Long): Flow<ChecklistFill?> = flowOf(fill)
        override suspend fun getFillById(id: Long): ChecklistFill? = fill
        override suspend fun countActiveReminders(): Int = active
        override suspend fun updateFill(fill: ChecklistFill) {
            this@TodayTaskWritesTest.fill = fill
        }
        override suspend fun updateChecklistTemplate(checklist: Checklist) {
            list = checklist
        }
    }

    private val lateScheduler = object : ChecklistReminderScheduler by NoOpScheduler() {
        override fun canScheduleExactAlarms() = false
        override fun areNotificationsEnabled() = true
    }
    private val exactAsk = ExactAlarmAsk(
        scheduler = lateScheduler,
        coordinator = ReminderCoordinator(repository, lateScheduler),
        datastore = AppDatastore(MemoryStore(), Dispatchers.Unconfined),
        logger = NoOpAppLogger,
        scope = CoroutineScope(Dispatchers.Unconfined),
    )

    private val question = CaptureQuestionHolder(
        repository = repository,
        coordinator = ReminderCoordinator(repository, NoOpScheduler()),
        datastore = AppDatastore(MemoryStore(), Dispatchers.Unconfined),
        supported = true,
        limits = { null },
        session = NotificationsBannerSession { 0L },
        analytics = NoOpAnalytics,
        logger = NoOpAppLogger,
        scope = CoroutineScope(Dispatchers.Unconfined),
    )

    private fun viewModel(freeLimit: Int = 5) = TodayViewModel(
        repository = repository,
        ensureInbox = EnsureInboxUseCase(repository, NoOpAnalytics, NoOpAppLogger),
        appNavigator = object : FakeNavigator() {
            override fun navigateToPaywall(source: String) {
                paywalls += source
            }
        },
        reminderScheduler = NoOpScheduler(),
        analytics = NoOpAnalytics,
        logger = NoOpAppLogger,
        getUserLimitsUseCase = GetUserLimitsUseCase(
            remoteConfigProvider = object : RemoteConfigProvider by FakeRemoteConfigProvider() {
                override fun getLong(key: String, defaultValue: Long): Long =
                    if (key == RemoteConfigKeys.MAX_RECURRING_REMINDERS_FREE) freeLimit.toLong() else defaultValue
            },
            checklistRepository = repository,
            paywallRepository = FakePaywallRepository(),
            userDataRepository = FakeUserDataRepository(),
        ),
        smartDateParser = NoOpSmartDateParser,
        exactAlarmAsk = exactAsk,
        captureQuestion = question,
    )

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `a task captured into a weekly project gets today's day in both halves`() {
        val vm = viewModel()
        vm.onIntent(TodayIntent.OnCaptureTargetSelected(2L))
        vm.onIntent(TodayIntent.OnQuickAddTextChanged("Water the roses"))
        vm.onIntent(TodayIntent.OnQuickAddSubmit)

        val today = LocalDate.now().dayOfWeek.value
        assertEquals(listOf<Int?>(today), fill.items.map { it.weekday })
        assertEquals(listOf<Int?>(today), list.items.map { it.weekday })
    }

    @Test
    fun `a task captured without a time is asked about until the next word`() {
        val vm = viewModel()
        vm.onIntent(TodayIntent.OnCaptureTargetSelected(2L))
        vm.onIntent(TodayIntent.OnQuickAddTextChanged("Water the roses"))
        vm.onIntent(TodayIntent.OnDue(DraftDueIntent.OnClearDate))
        vm.onIntent(TodayIntent.OnQuickAddSubmit)

        val task = assertNotNull(question.state.value.question).task
        assertEquals("Water the roses", task.text)
        assertEquals(fill.items.single().id, task.itemId)

        vm.onIntent(TodayIntent.OnQuickAddTextChanged(""))
        assertNotNull(question.state.value.question, "the field was only cleared")
        vm.onIntent(TodayIntent.OnQuickAddTextChanged("F"))
        assertNull(question.state.value.question)
    }

    @Test
    fun `a task captured with its time is confirmed, not asked about`() {
        val vm = viewModel()
        vm.onIntent(TodayIntent.OnCaptureTargetSelected(2L))
        vm.onIntent(TodayIntent.OnQuickAddTextChanged("Water the roses"))
        vm.onIntent(TodayIntent.OnDue(DraftDueIntent.OnPresetClick(DuePresetId.TOMORROW)))
        vm.onIntent(TodayIntent.OnQuickAddSubmit)

        assertNull(question.state.value.question)
        assertEquals(fill.items.single().reminderAt, assertNotNull(question.state.value.saved).at)
    }

    private fun anHourLater(dueIn: Long, activeCount: Int, freeLimit: Int): Boolean {
        val dueAt = System.currentTimeMillis() + dueIn
        val item = ChecklistFillItem(text = "Call", checked = false).withReminderAt(dueAt)
        fill = fill.copy(items = listOf(item))
        active = activeCount
        viewModel(freeLimit).onIntent(
            TodayIntent.OnTaskLater(MyDayTask("t", 2L, 20L, item.id, "Call", "Garden", isInbox = false, dueAt = dueAt, isRecurring = false)),
        )
        return fill.items.single().reminderAt != dueAt
    }

    @Test
    fun `an hour later on a passed task needs a free place`() {
        for (limit in listOf(2, 5)) {
            paywalls.clear()
            assertEquals(false, anHourLater(dueIn = -HALF_HOUR, activeCount = limit, freeLimit = limit), "limit $limit is full")
            assertEquals(listOf("my_day_later_reminder_limit"), paywalls.toList())
            assertEquals(true, anHourLater(dueIn = -HALF_HOUR, activeCount = limit - 1, freeLimit = limit), "limit $limit has a place")
            assertEquals(1, paywalls.size)
        }
    }

    @Test
    fun `an hour later on a task that still rings is never refused`() {
        assertEquals(true, anHourLater(dueIn = HALF_HOUR, activeCount = 9, freeLimit = 2))
        assertEquals(emptyList(), paywalls.toList())
    }

    @Test
    fun `an hour later asks about exact time once the new time is stored`() {
        anHourLater(dueIn = -HALF_HOUR, activeCount = 5, freeLimit = 5)
        assertEquals(ExactAlarmAsk.Phase.Idle, exactAsk.phase.value, "nothing was stored")
        assertEquals(true, anHourLater(dueIn = HALF_HOUR, activeCount = 0, freeLimit = 5))
        assertEquals(ExactAlarmAsk.Phase.Shown, exactAsk.phase.value)
    }

    private class MemoryStore : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
        override val data: Flow<Preferences> = state
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            transform(state.value).also { state.value = it }
    }
}

package com.antonchuraev.homesearchchecklist.feature.home.presentation.question

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.desingsystem.components.DuePresetId
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.parser.SmartDateParserImpl
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.reminder.ReminderCoordinator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.EnsureInboxUseCase
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.DraftDueIntent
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
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxIntent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxViewModel
import com.antonchuraev.homesearchchecklist.feature.home.presentation.notifications.NotificationsBannerSession
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetUserLimitsUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** The capture dock and the question: a task without a time is asked about, the next word ends it. */
@OptIn(ExperimentalCoroutinesApi::class)
// Robolectric: the ViewModel resolves its messages through Compose resources.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class InboxAsksWhenTest {

    private val lists = MutableStateFlow(listOf(Checklist(id = 1L, name = "Inbox", items = emptyList(), isInbox = true)))
    private val fill = MutableStateFlow(ChecklistFill(id = 10L, checklistId = 1L, name = "", items = emptyList(), isDefault = true))

    private val repository = object : ChecklistRepository by FakeChecklistRepository(lists) {
        override suspend fun getChecklistById(id: Long): Checklist? = lists.value.firstOrNull { it.id == id }
        override fun getDefaultFillByChecklistId(checklistId: Long): Flow<ChecklistFill?> = fill
        override suspend fun getFillById(id: Long): ChecklistFill? = fill.value
        override suspend fun updateFill(fill: ChecklistFill) {
            this@InboxAsksWhenTest.fill.value = fill
        }
        override suspend fun countActiveReminders(): Int = 0
        override suspend fun countActiveRepeatSchedules(): Int = 0
    }

    private val main = UnconfinedTestDispatcher()
    private lateinit var scope: CoroutineScope
    private lateinit var holder: CaptureQuestionHolder
    private lateinit var vm: InboxViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(main)
        scope = CoroutineScope(main)
        holder = CaptureQuestionHolder(
            repository = repository,
            coordinator = ReminderCoordinator(repository, NoOpScheduler()),
            datastore = AppDatastore(MemoryStore(), Dispatchers.Unconfined),
            supported = true,
            limits = { null },
            session = NotificationsBannerSession { 0L },
            analytics = NoOpAnalytics,
            logger = NoOpAppLogger,
            scope = scope,
        )
        vm = InboxViewModel(
            repository = repository,
            ensureInbox = EnsureInboxUseCase(repository, NoOpAnalytics, NoOpAppLogger),
            reminderScheduler = NoOpScheduler(),
            displayPrefs = FakeDisplayPrefs(),
            navigator = FakeNavigator(),
            analytics = NoOpAnalytics,
            getUserLimitsUseCase = GetUserLimitsUseCase(
                remoteConfigProvider = FakeRemoteConfigProvider(),
                checklistRepository = repository,
                paywallRepository = FakePaywallRepository(),
                userDataRepository = FakeUserDataRepository(),
            ),
            attachmentStorage = NoOpAttachmentStorage(),
            calendarEventLauncher = NoOpCalendarEventLauncher(),
            smartDateParser = SmartDateParserImpl(NoOpAppLogger),
            logger = NoOpAppLogger,
            captureQuestion = holder,
        )
        scope.launch { vm.screenState.collect {} }
    }

    @After
    fun tearDown() {
        scope.cancel()
        Dispatchers.resetMain()
    }

    private fun type(text: String) = vm.sendIntent(InboxIntent.OnQuickAddTextChanged(text))

    @Test
    fun `a task without a time is asked about until the next word`() {
        type("Call Mum")
        vm.sendIntent(InboxIntent.OnQuickAddSubmit)

        val task = assertNotNull(holder.state.value.question).task
        assertEquals("Call Mum", task.text)
        assertEquals(fill.value.items.single().id, task.itemId)

        type("")
        assertNotNull(holder.state.value.question, "the field was only cleared")
        type("B")
        assertNull(holder.state.value.question)
    }

    @Test
    fun `a task with a chip is not asked about`() {
        type("Call Mum")
        vm.sendIntent(InboxIntent.OnDue(DraftDueIntent.OnPresetClick(DuePresetId.TOMORROW)))
        vm.sendIntent(InboxIntent.OnQuickAddSubmit)

        assertNull(holder.state.value.question)
        assertEquals(fill.value.items.single().reminderAt, holder.state.value.saved?.at)
    }

    /** What the date was read from is on the row already; the list keeps the task itself, in both halves. */
    @Test
    fun `the words of a recognised date leave the title`() {
        type("Позвонить маме завтра в 9")
        main.scheduler.advanceTimeBy(300)
        vm.sendIntent(InboxIntent.OnQuickAddSubmit)

        val task = fill.value.items.single()
        assertNotNull(task.reminderAt)
        assertEquals("Позвонить маме", task.text)
        assertEquals("Позвонить маме", holder.state.value.saved?.task?.text)
    }

    @Test
    fun `a dismissed date leaves the text alone`() {
        type("Позвонить маме завтра в 9")
        main.scheduler.advanceTimeBy(300)
        vm.sendIntent(InboxIntent.OnDue(DraftDueIntent.OnClearDate))
        vm.sendIntent(InboxIntent.OnQuickAddSubmit)

        val task = fill.value.items.single()
        assertNull(task.reminderAt)
        assertEquals("Позвонить маме завтра в 9", task.text)
    }

    private class MemoryStore : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
        override val data: Flow<Preferences> = state
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            transform(state.value).also { state.value = it }
    }
}

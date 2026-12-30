package com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.EnsureInboxUseCase
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.DraftDueIntent
import com.antonchuraev.homesearchchecklist.desingsystem.components.DuePresetId
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.ItemCreateReminderPreset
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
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
import kotlin.test.assertTrue

/** Where the capture dock puts a task, what the chat hand-over does to the draft, and the project's look. */
@OptIn(ExperimentalCoroutinesApi::class)
// Robolectric: the ViewModel resolves its messages through Compose resources.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class InboxCaptureTargetTest {

    private val lists = MutableStateFlow(
        listOf(
            Checklist(id = 1L, name = "Inbox", items = emptyList(), isInbox = true),
            Checklist(id = 2L, name = "Garden", items = emptyList()),
        ),
    )

    /** Checklist id to the texts written to it. */
    private val written = mutableListOf<Pair<Long, String>>()
    private val looks = mutableListOf<Triple<Long, Int?, String?>>()
    private var lookFails = false

    private inner class Repository(base: FakeChecklistRepository) : ChecklistRepository by base {
        override suspend fun getChecklistById(id: Long): Checklist? = lists.value.firstOrNull { it.id == id }
        override fun getDefaultFillByChecklistId(checklistId: Long): Flow<ChecklistFill?> =
            flowOf(ChecklistFill(id = checklistId * 10, checklistId = checklistId, name = "", items = emptyList()))

        override suspend fun updateFill(fill: ChecklistFill) {
            fill.items.forEach { written += fill.checklistId to it.text }
        }

        override suspend fun updateChecklistAppearance(checklistId: Long, colorIndex: Int?, emoji: String?) {
            if (lookFails) error("disk is full")
            looks += Triple(checklistId, colorIndex, emoji)
        }
    }

    private lateinit var collector: CoroutineScope
    private lateinit var vm: InboxViewModel

    @Before
    fun setUp() {
        val main = UnconfinedTestDispatcher()
        Dispatchers.setMain(main)
        val repository = Repository(FakeChecklistRepository(lists))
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
            smartDateParser = NoOpSmartDateParser,
            logger = NoOpAppLogger,
        )
        collector = CoroutineScope(main)
        collector.launch { vm.screenState.collect {} }
    }

    @After
    fun tearDown() {
        collector.cancel()
        Dispatchers.resetMain()
    }

    private fun content() = vm.screenState.value as InboxScreenState.Content

    private fun add(text: String) {
        vm.sendIntent(InboxIntent.OnQuickAddTextChanged(text))
        vm.sendIntent(InboxIntent.OnQuickAddSubmit)
    }

    @Test
    fun `the task goes to the open page until another project is picked`() {
        add("letter")
        vm.sendIntent(InboxIntent.OnCapturePickerOpen)
        assertTrue(content().capturePickerOpen)
        vm.sendIntent(InboxIntent.OnCaptureTargetSelected(2L))
        add("seeds")
        add("soil")

        assertEquals(listOf(1L to "letter", 2L to "seeds", 2L to "soil"), written)
        assertEquals(0, content().selectedPage, "picking a target does not turn the page")
    }

    @Test
    fun `a closed dock forgets the project but keeps the text`() {
        vm.sendIntent(InboxIntent.OnCaptureTargetSelected(2L))
        vm.sendIntent(InboxIntent.OnQuickAddTextChanged("seeds"))
        vm.sendIntent(InboxIntent.OnCaptureDockClosed)

        assertEquals("seeds", content().draft.text)
        assertEquals(1L, content().capturePage?.checklistId)
    }

    @Test
    fun `a picked project that was deleted falls back to the open page`() {
        vm.sendIntent(InboxIntent.OnCaptureTargetSelected(2L))
        lists.value = lists.value.take(1)
        assertEquals(1L, content().capturePage?.checklistId)
    }

    @Test
    fun `the draft goes only when the chat holds this very text`() {
        vm.sendIntent(InboxIntent.OnQuickAddTextChanged("plan a trip to Rome"))
        vm.sendIntent(InboxIntent.OnDraftHandedToChat("plan a trip"))
        assertEquals("plan a trip to Rome", content().draft.text)

        vm.sendIntent(InboxIntent.OnDraftHandedToChat("plan a trip to Rome"))
        assertEquals("", content().draft.text)
    }

    @Test
    fun `a text left on the first screen arrives with its chips, and only once`() {
        vm.sendIntent(InboxIntent.OnDraftHandedOver("Call mum", "!preset:TOMORROW_MORNING"))
        // The host asks until the dock shows the text.
        vm.sendIntent(InboxIntent.OnDraftHandedOver("Call mum", "!preset:TOMORROW_MORNING"))

        val draft = content().draft
        assertEquals("Call mum", draft.text)
        assertEquals(ItemCreateReminderPreset.TOMORROW_MORNING, draft.reminderPreset)
        assertTrue(draft.important)
        assertTrue(written.isEmpty(), "nothing is saved until Add")
    }

    @Test
    fun `a handed text goes after what the dock already holds`() {
        vm.sendIntent(InboxIntent.OnQuickAddTextChanged("seeds"))
        vm.sendIntent(InboxIntent.OnDraftHandedOver("soil", "preset:TOMORROW_MORNING"))

        assertEquals("seeds soil", content().draft.text)
        assertEquals(ItemCreateReminderPreset.TOMORROW_MORNING, content().draft.reminderPreset, "the field had no date of its own")
        assertNotNull(content().draft.reminderAt)
    }

    @Test
    fun `a handed text that only looks like a part of the field still arrives, once`() {
        vm.sendIntent(InboxIntent.OnQuickAddTextChanged("Buy milk and bread"))
        repeat(2) { vm.sendIntent(InboxIntent.OnDraftHandedOver("Buy milk", "!preset:TOMORROW_MORNING")) }

        assertEquals("Buy milk and bread Buy milk", content().draft.text)
        assertTrue(content().draft.important)
        assertEquals(ItemCreateReminderPreset.TOMORROW_MORNING, content().draft.reminderPreset)
        // What the route waits for before the host drops its copy: this request, not its words.
        assertEquals("Buy milk", content().handedOver?.text)
        vm.sendIntent(InboxIntent.OnHandedDraftShown)
        assertNull(content().handedOver)
    }

    @Test
    fun `a date chosen in the field wins over the handed one`() {
        vm.sendIntent(InboxIntent.OnQuickAddTextChanged("seeds"))
        vm.sendIntent(InboxIntent.OnDue(DraftDueIntent.OnPresetClick(DuePresetId.WEEKEND)))
        val own = content().draft
        assertNotNull(own.reminderAt)
        vm.sendIntent(InboxIntent.OnDraftHandedOver("soil", "!preset:TOMORROW_MORNING"))

        assertEquals("seeds soil", content().draft.text)
        assertEquals(own.reminderPreset to own.reminderAt, content().draft.let { it.reminderPreset to it.reminderAt })
        assertTrue(content().draft.important)
    }

    @Test
    fun `unreadable chips do not take the text with them`() {
        vm.sendIntent(InboxIntent.OnDraftHandedOver("Call mum", "from a later build"))

        assertEquals("Call mum", content().draft.text)
        assertNull(content().draft.reminderPreset)
    }

    @Test
    fun `colour and emoji are written at once, a failed write goes back`() {
        vm.sendIntent(InboxIntent.OnProjectLookClick(2L))
        vm.sendIntent(InboxIntent.OnProjectColorSelected(3))
        vm.sendIntent(InboxIntent.OnProjectEmojiSelected("🌱"))
        assertEquals(listOf<Triple<Long, Int?, String?>>(Triple(2L, 3, null), Triple(2L, 3, "🌱")), looks.toList())

        lookFails = true
        vm.sendIntent(InboxIntent.OnProjectColorSelected(null))
        assertEquals(3, content().projectLook?.colorIndex)
    }

    @Test
    fun `the inbox itself has no look`() {
        vm.sendIntent(InboxIntent.OnProjectLookClick(1L))
        assertNull(content().projectLook)
    }
}

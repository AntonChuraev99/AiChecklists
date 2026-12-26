package com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox

import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigKeys
import com.antonchuraev.homesearchchecklist.core.remoteconfig.api.RemoteConfigProvider
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.EnsureInboxUseCase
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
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
import kotlin.test.assertNull

/** "Move to" with no project to move to: one is created from there, and the task goes into it. */
@OptIn(ExperimentalCoroutinesApi::class)
// Robolectric: the ViewModel resolves its messages through Compose resources.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class InboxMoveToNewProjectTest {

    private val row = ChecklistItem("Buy paint")
    private val task = ChecklistFillItem(text = "Buy paint", checked = false, note = null, weekday = null, priority = 1, templateItemId = row.id)
    private val lists = MutableStateFlow(listOf(Checklist(id = 1L, name = "Inbox", items = listOf(row), isInbox = true)))
    private val fills = MutableStateFlow(
        mapOf(1L to ChecklistFill(id = 10L, checklistId = 1L, name = "", items = listOf(task), isDefault = true)),
    )
    private val paywalls = mutableListOf<String>()

    private val repository = object : ChecklistRepository by FakeChecklistRepository(lists) {
        override suspend fun getChecklistById(id: Long): Checklist? = lists.value.firstOrNull { it.id == id }
        override fun getDefaultFillByChecklistId(checklistId: Long): Flow<ChecklistFill?> = fills.map { it[checklistId] }

        // A new list goes first, as in the real repository: every page after the Inbox shifts.
        override suspend fun addChecklist(checklist: Checklist): Long {
            val id = lists.value.maxOf { it.id } + 1
            fills.update { it + (id to ChecklistFill(id = id * 10, checklistId = id, name = "", items = emptyList(), isDefault = true)) }
            lists.update { it.filter(Checklist::isInbox) + checklist.copy(id = id) + it.filterNot(Checklist::isInbox) }
            return id
        }
        override suspend fun updateFill(fill: ChecklistFill) = fills.update { it + (fill.checklistId to fill) }
        override suspend fun updateChecklistTemplate(checklist: Checklist) =
            lists.update { all -> all.map { if (it.id == checklist.id) it.copy(items = checklist.items) else it } }
    }

    private lateinit var scope: CoroutineScope

    @Before
    fun setUp() {
        val main = UnconfinedTestDispatcher()
        Dispatchers.setMain(main)
        scope = CoroutineScope(main)
    }

    @After
    fun tearDown() {
        scope.cancel()
        Dispatchers.resetMain()
    }

    private fun viewModel(maxLists: Long = 5): InboxViewModel {
        val vm = InboxViewModel(
            repository = repository,
            ensureInbox = EnsureInboxUseCase(repository, NoOpAnalytics, NoOpAppLogger),
            reminderScheduler = NoOpScheduler(),
            displayPrefs = FakeDisplayPrefs(),
            navigator = object : FakeNavigator() {
                override fun navigateToPaywall(source: String) {
                    paywalls += source
                }
            },
            analytics = NoOpAnalytics,
            getUserLimitsUseCase = GetUserLimitsUseCase(
                remoteConfigProvider = object : RemoteConfigProvider by FakeRemoteConfigProvider() {
                    override fun getLong(key: String, defaultValue: Long): Long =
                        if (key == RemoteConfigKeys.MAX_CHECKLISTS_FREE) maxLists else defaultValue
                },
                checklistRepository = repository,
                paywallRepository = FakePaywallRepository(),
                userDataRepository = FakeUserDataRepository(),
            ),
            attachmentStorage = NoOpAttachmentStorage(),
            calendarEventLauncher = NoOpCalendarEventLauncher(),
            smartDateParser = NoOpSmartDateParser,
            logger = NoOpAppLogger,
        )
        scope.launch { vm.screenState.collect {} }
        return vm
    }

    private fun InboxViewModel.content() = screenState.value as InboxScreenState.Content
    private fun InboxViewModel.create(name: String, taskId: String = task.id) {
        onIntent(InboxIntent.OnTaskDetailsClick(taskId))
        onIntent(InboxIntent.OnMovePickerOpen)
        onIntent(InboxIntent.OnMoveNewProjectOpen)
        onIntent(InboxIntent.OnMoveNewProjectNameChanged(name))
        onIntent(InboxIntent.OnMoveNewProjectConfirm)
    }

    @Test
    fun `the named project is created and the task moves into it`() {
        val vm = viewModel()
        vm.create("  Kitchen ")

        val created = lists.value.single { !it.isInbox }
        assertEquals("Kitchen", created.name)
        assertEquals(emptyList(), fills.value.getValue(1L).items)
        assertEquals(listOf("Buy paint" to 1), fills.value.getValue(created.id).items.map { it.text to it.priority })
        assertEquals(listOf("Buy paint"), created.items.map { it.text })
        assertNull(vm.content().sheetForTaskId)
        assertNull(vm.content().moveNewProjectName)
    }

    /** The new project takes the place of the page on screen, so the task's own list cannot be found by its place. */
    @Test
    fun `from the only project the task goes on to the new one`() {
        lists.value = listOf(Checklist(id = 1L, name = "Inbox", items = emptyList(), isInbox = true), Checklist(id = 2L, name = "Garden", items = listOf(row)))
        fills.value = mapOf(
            1L to ChecklistFill(id = 10L, checklistId = 1L, name = "", items = emptyList(), isDefault = true),
            2L to ChecklistFill(id = 20L, checklistId = 2L, name = "", items = listOf(task), isDefault = true),
        )
        val vm = viewModel()
        vm.onIntent(InboxIntent.OnPageSelected(1))
        vm.create("Kitchen")
        assertEquals(emptyList(), fills.value.getValue(2L).items)
        assertEquals(listOf("Buy paint"), fills.value.getValue(3L).items.map { it.text })
    }

    @Test
    fun `a blank name creates nothing and stays open`() {
        val vm = viewModel()
        vm.create("   ")
        assertEquals(1, lists.value.size)
        assertEquals("   ", vm.content().moveNewProjectName)
        vm.onIntent(InboxIntent.OnMoveNewProjectDismiss)
        assertNull(vm.content().moveNewProjectName)
        assertEquals(true, vm.content().itemSheet.movePickerOpen)
    }

    /** Two limits, so that a number written in the code cannot pass. */
    @Test
    fun `over the free limit it leads to Premium and the task stays`() {
        for (limit in listOf(1L, 2L)) {
            paywalls.clear()
            lists.value = lists.value.filter { it.isInbox } + List(limit.toInt()) { Checklist(id = 5L + it, name = "p$it", items = emptyList()) }
            fills.update { all -> all + lists.value.filterNot { it.isInbox }.associate { it.id to ChecklistFill(id = it.id * 10, checklistId = it.id, name = "", items = emptyList(), isDefault = true) } }
            val vm = viewModel(maxLists = limit)
            vm.create("Kitchen")
            assertEquals(limit.toInt() + 1, lists.value.size, "limit $limit")
            assertEquals(listOf("inbox_move_checklist_limit"), paywalls.toList(), "limit $limit")
            assertEquals(listOf(task), fills.value.getValue(1L).items)
            assertEquals("Kitchen", vm.content().moveNewProjectName, "back from the offer the name is still there")
            vm.onIntent(InboxIntent.OnMoveNewProjectDismiss)
        }
    }
}

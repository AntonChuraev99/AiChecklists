package com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistNodeType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistViewMode
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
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
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projectmenu.ProjectMenuAction
import com.antonchuraev.homesearchchecklist.feature.home.presentation.projectmenu.ProjectMenuStep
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
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The settings sheet of a project page. Every test opens it on [garden] and swipes to [trip] before it
 * acts: the action belongs to the project the sheet was opened on.
 *
 * ⛔ No `runTest`, see [InboxListMenuTest].
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class InboxProjectMenuTest {

    private val inbox = Checklist(id = 1L, name = "Inbox", items = emptyList(), isInbox = true)
    private val garden = project(GARDEN, "Garden")
    private val trip = project(TRIP, "Trip")

    private val tripFill = fillOf(trip)

    private val lists = MutableStateFlow(listOf(inbox, garden, trip))
    private val fills = MutableStateFlow(listOf(fillOf(inbox), fillOf(garden), tripFill))
    private val opened = mutableListOf<String>()
    private val alarmsOff = mutableListOf<Long>()
    private val messages = mutableListOf<String>()
    private var undo: InboxIntent? = null
    private lateinit var scope: CoroutineScope
    private lateinit var vm: InboxViewModel

    @Before
    fun setUp() {
        val main = UnconfinedTestDispatcher()
        Dispatchers.setMain(main)
        val repository = StoredProjects()
        vm = InboxViewModel(
            repository = repository,
            ensureInbox = EnsureInboxUseCase(repository, NoOpAnalytics, NoOpAppLogger),
            reminderScheduler = object : ChecklistReminderScheduler by NoOpScheduler() {
                override fun cancelReminder(checklistId: Long) {
                    alarmsOff += checklistId
                }
            },
            displayPrefs = FakeDisplayPrefs(),
            navigator = object : FakeNavigator() {
                override fun navigateToChecklistDetail(checklistId: Long, focusItemId: String?, clearBackStack: Boolean) {
                    opened += "project $checklistId"
                }
                override fun navigateToChecklistReminder(checklistId: Long) {
                    opened += "reminder $checklistId"
                }
                override fun navigateToEditChecklist(checklistId: Long) {
                    opened += "edit $checklistId"
                }
                override fun navigateToShareChecklist(checklistId: Long) {
                    opened += "share $checklistId"
                }
                override fun navigateToFillDetail(fillId: Long, clearBackStack: Boolean) {
                    opened += "fill $fillId"
                }
                override fun navigateToAnalyzeScreen(checklistId: Long?, fillDefault: Boolean, initialText: String?, autoAnalyze: Boolean) {
                    opened += "analyze $checklistId main=$fillDefault"
                }
                override fun navigateToPaywall(source: String) {
                    opened += "paywall $source"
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
        scope = CoroutineScope(main)
        scope.launch { vm.screenState.collect {} }
        scope.launch { vm.sideEffect.collect { if (it is InboxSideEffect.ShowMessage) { messages += it.text; undo = it.undo } } }
    }

    @After
    fun tearDown() {
        // The other project never changes, whatever the test did.
        assertEquals(trip, lists.value.single { it.id == TRIP })
        assertEquals(tripFill, fills.value.single { it.checklistId == TRIP })
        scope.cancel()
        Dispatchers.resetMain()
    }

    // ── The sheet itself ──────────────────────────────────────────────────────

    @Test
    fun aProjectPage_opensItsSettings_theInboxItsSmallMenu() {
        vm.sendIntent(InboxIntent.OnListMenuOpen)
        assertTrue(content().listMenuOpen)
        assertNull(content().projectMenu)
        vm.sendIntent(InboxIntent.OnListMenuDismiss)

        vm.sendIntent(InboxIntent.OnPageSelected(1))
        vm.sendIntent(InboxIntent.OnListMenuOpen)
        assertFalse(content().listMenuOpen)
        assertEquals(ProjectMenuStep.Menu(GARDEN), content().projectMenu)
        act(ProjectMenuAction.Dismiss)
        assertNull(content().projectMenu)
    }

    @Test
    fun theProjectIsDeletedElsewhere_itsSheetGoes_andDoesNotComeBack() {
        openOnGardenThenSwipe()
        lists.value = listOf(inbox, trip)
        assertNull(content().projectMenu)
        lists.value = listOf(inbox, garden, trip)
        assertNull(content().projectMenu)
    }

    // ── Ways out of the sheet ─────────────────────────────────────────────────

    @Test
    fun editShareAndOpen_leaveForTheProjectOfTheSheet() {
        openOnGardenThenSwipe()
        act(ProjectMenuAction.Edit)
        assertNull(content().projectMenu)
        openOnGardenThenSwipe()
        act(ProjectMenuAction.Share)
        openOnGardenThenSwipe()
        vm.sendIntent(InboxIntent.OnOpenCurrentChecklist)
        assertNull(content().projectMenu)
        assertEquals(listOf("edit $GARDEN", "share $GARDEN", "project $GARDEN"), opened)
    }

    @Test
    fun remind_leavesForTheReminderOfTheProjectOfTheSheet() {
        openOnGardenThenSwipe()
        act(ProjectMenuAction.Remind)
        assertNull(content().projectMenu)
        assertEquals(listOf("reminder $GARDEN"), opened)
    }

    @Test
    fun theSecondTapOfADoubleTap_doesNothing() {
        openOnGardenThenSwipe()
        act(ProjectMenuAction.Edit)
        act(ProjectMenuAction.Edit)
        assertEquals(listOf("edit $GARDEN"), opened)
    }

    @Test
    fun rename_writesTheProjectOfTheSheet() {
        openOnGardenThenSwipe()
        vm.sendIntent(InboxIntent.OnRenameChecklistClick)
        assertEquals("Garden", content().renameDraft)
        vm.sendIntent(InboxIntent.OnRenameDraftChanged("Allotment"))
        vm.sendIntent(InboxIntent.OnConfirmRenameChecklist)
        assertEquals("Allotment", stored().name)
        assertNull(content().renameDraft)
    }

    @Test
    fun look_opensForTheProjectOfTheSheet() {
        openOnGardenThenSwipe()
        vm.sendIntent(InboxIntent.OnProjectLookClick())
        assertEquals(GARDEN, content().projectLook?.checklistId)
        assertNull(content().projectMenu)
    }

    @Test
    fun delete_asksAboutAndRemovesTheProjectOfTheSheet_alarmsIncluded() {
        openOnGardenThenSwipe()
        vm.sendIntent(InboxIntent.OnDeleteChecklistClick)
        assertTrue(content().deleteConfirmationOpen)
        assertEquals("Garden", content().dialogPage?.title)
        vm.sendIntent(InboxIntent.OnConfirmDeleteChecklist)
        assertEquals(listOf(1L, TRIP), lists.value.map { it.id })
        assertEquals(listOf(GARDEN), alarmsOff)
        assertFalse(content().deleteConfirmationOpen)
        await("the message about the deletion") { messages.isNotEmpty() }
    }

    // ── Switches ──────────────────────────────────────────────────────────────

    @Test
    fun autoDeleteAndSeparate_excludeEachOther_andTheSheetStays() {
        openOnGardenThenSwipe()
        act(ProjectMenuAction.ToggleAutoDelete)
        assertTrue(stored().autoDeleteCompleted)
        assertTrue(menuOfGarden().autoDeleteCompleted)
        act(ProjectMenuAction.ToggleSeparate)
        assertTrue(stored().separateCompleted)
        assertFalse(stored().autoDeleteCompleted)
        act(ProjectMenuAction.ToggleSeparate)
        assertFalse(stored().separateCompleted)
        assertEquals(ProjectMenuStep.Menu(GARDEN), content().projectMenu)
    }

    @Test
    fun folders_switchOnAndOff() {
        openOnGardenThenSwipe()
        act(ProjectMenuAction.ToggleFolders)
        assertTrue(menuOfGarden().foldersEnabled)
        act(ProjectMenuAction.ToggleFolders)
        assertFalse(menuOfGarden().foldersEnabled)
    }

    @Test
    fun folders_stayOffInTheWeeklyView() {
        edit(GARDEN) { it.copy(viewMode = ChecklistViewMode.Weekly) }
        openOnGardenThenSwipe()
        assertTrue(menuOfGarden().weekly)
        act(ProjectMenuAction.ToggleFolders)
        assertFalse(stored().foldersEnabled)
    }

    @Test
    fun aNewFolder_isWrittenToBothSides_andTheProjectOpensOnIt() {
        edit(GARDEN) { it.copy(foldersEnabled = true) }
        openOnGardenThenSwipe()
        act(ProjectMenuAction.CreateFolder)
        await("the project to open") { opened.isNotEmpty() }
        val folder = stored().items.single { it.isFolder }
        assertNotNull(storedFill().items.singleOrNull { it.templateItemId == folder.id })
        assertEquals(listOf("project $GARDEN"), opened)
        assertNull(content().projectMenu)
    }

    @Test
    fun foldersWithContents_areFlattenedOnlyAfterTheQuestion_andEveryTaskStays() {
        val folder = ChecklistItem(text = "Beds", type = ChecklistNodeType.FOLDER)
        edit(GARDEN) { it.copy(foldersEnabled = true, items = listOf(folder) + it.items.map { item -> item.withParentId(folder.id) }) }
        fills.update { all ->
            all.map { if (it.checklistId == GARDEN) it.copy(items = it.items + ChecklistFillItem(text = "Beds", checked = false, templateItemId = folder.id)) else it }
        }
        openOnGardenThenSwipe()
        act(ProjectMenuAction.ToggleFolders)
        assertEquals(ProjectMenuStep.ConfirmFlatten(GARDEN), content().projectMenu)
        assertTrue(stored().foldersEnabled, "nothing is written before the answer")

        act(ProjectMenuAction.FlattenFolders)
        assertFalse(stored().foldersEnabled)
        assertEquals(garden.items.map { it.text }, stored().items.map { it.text })
        assertTrue(stored().items.all { it.parentId == null })
        assertEquals(garden.items.map { it.id }, storedFill().items.map { it.templateItemId })
        assertEquals(ProjectMenuStep.Menu(GARDEN), content().projectMenu, "back to the sheet, its switch is off")
    }

    @Test
    fun deleteCompleted_clearsTheTemplateAndTheFill_andSaysSo() {
        openOnGardenThenSwipe()
        assertTrue(menuOfGarden().completedCount > 0)
        act(ProjectMenuAction.DeleteCompleted)
        assertEquals(listOf("Weed"), stored().items.map { it.text })
        assertEquals(listOf("Weed"), storedFill().items.map { it.text })
        assertEquals(0, menuOfGarden().completedCount)
        assertNull(content().projectMenu)
        await("the message about the removed task") { messages.isNotEmpty() }
        assertTrue("Garden" in messages.single(), messages.single())
    }

    /** A task ticked for its day only comes back, so "Delete completed" neither counts nor offers it. */
    @Test
    fun theNumberAtDeleteCompleted_isWhatItWouldDelete() {
        val daily = ReminderRepeatRule(type = RepeatType.DAILY)
        fun tickSeries(only: Boolean) = fills.update { all ->
            all.map { fill ->
                if (fill.checklistId != GARDEN) return@map fill
                fill.copy(
                    items = fill.items.map {
                        if (it.text == "Weed") it.withRepeatRule(daily, 9 * 60, 1_800_000_000_000L).withChecked(true, 1_799_000_000_000L)
                        else it.withChecked(!only, null)
                    },
                )
            }
        }
        tickSeries(only = false)
        assertEquals(1, menuOfGarden().completedCount)
        tickSeries(only = true)
        assertEquals(0, menuOfGarden().completedCount)
    }

    @Test
    fun undoOfDeleteCompleted_putsTheTasksBackWhereTheyStood() {
        val template = stored()
        val fill = storedFill()
        openOnGardenThenSwipe()
        act(ProjectMenuAction.DeleteCompleted)
        await("the message with an undo") { undo != null }
        vm.sendIntent(undo!!)
        assertEquals(template.items, stored().items)
        assertEquals(fill.items, storedFill().items)
    }

    // ── Fills ─────────────────────────────────────────────────────────────────

    @Test
    fun fillManually_asksForAName_andOpensTheNewFill() {
        openOnGardenThenSwipe()
        act(ProjectMenuAction.Fill)
        act(ProjectMenuAction.FillManually)
        act(ProjectMenuAction.CreateFill)
        assertEquals(ProjectMenuStep.NewFill(GARDEN, nameMissing = true), content().projectMenu)

        act(ProjectMenuAction.NewFillName(" May "))
        act(ProjectMenuAction.CreateFill)
        val fill = fills.value.single { !it.isDefault }
        assertEquals(GARDEN, fill.checklistId)
        assertEquals("May", fill.name)
        assertEquals(garden.items.map { it.id }, fill.items.map { it.templateItemId })
        assertTrue(fill.items.none { it.checked })
        assertEquals(listOf("fill ${fill.id}"), opened)
        assertNull(content().projectMenu)
    }

    @Test
    fun fillViaAi_goesIntoTheMainListOrANewFill() {
        openOnGardenThenSwipe()
        act(ProjectMenuAction.Fill)
        act(ProjectMenuAction.FillViaAi)
        assertEquals(ProjectMenuStep.FillTarget(GARDEN), content().projectMenu)
        act(ProjectMenuAction.FillMainViaAi)
        openOnGardenThenSwipe()
        act(ProjectMenuAction.Fill)
        act(ProjectMenuAction.FillViaAi)
        act(ProjectMenuAction.FillNewViaAi)
        assertEquals(listOf("analyze $GARDEN main=true", "analyze $GARDEN main=false"), opened)
    }

    @Test
    fun atTheFreeLimitOfFills_bothWaysLeadToTheOffer_andOneFillEarlierNeitherDoes() {
        addFills(GARDEN, 4) // with the default one: 5 of 5
        for (way in listOf(ProjectMenuAction.FillManually, ProjectMenuAction.FillNewViaAi)) {
            opened.clear()
            openOnGardenThenSwipe()
            act(ProjectMenuAction.Fill)
            act(way)
            assertEquals(ProjectMenuStep.FillLimit(GARDEN, maxFills = 5), content().projectMenu)
            assertEquals(emptyList(), opened)
            act(ProjectMenuAction.UpgradeFills)
            assertEquals(listOf("paywall inbox_fill_limit"), opened)
            assertNull(content().projectMenu)
        }

        fills.update { all -> all - all.last() }
        openOnGardenThenSwipe()
        act(ProjectMenuAction.Fill)
        act(ProjectMenuAction.FillManually)
        assertEquals(ProjectMenuStep.NewFill(GARDEN), content().projectMenu)
    }

    // ── Harness ───────────────────────────────────────────────────────────────

    private fun openOnGardenThenSwipe() {
        vm.sendIntent(InboxIntent.OnPageSelected(1))
        vm.sendIntent(InboxIntent.OnListMenuOpen)
        vm.sendIntent(InboxIntent.OnPageSelected(2))
        assertEquals(TRIP, content().let { it.pages[it.selectedPage].checklistId })
        assertEquals(ProjectMenuStep.Menu(GARDEN), content().projectMenu)
    }

    private fun act(action: ProjectMenuAction) = vm.sendIntent(InboxIntent.OnProjectMenu(action))
    private fun content() = vm.screenState.value as InboxScreenState.Content
    private fun menuOfGarden() = content().pages.single { it.checklistId == GARDEN }.menu
    private fun stored() = lists.value.single { it.id == GARDEN }
    private fun storedFill() = fills.value.single { it.checklistId == GARDEN && it.isDefault }
    private fun edit(id: Long, change: (Checklist) -> Checklist) = lists.update { all -> all.map { if (it.id == id) change(it) else it } }

    private fun addFills(checklistId: Long, count: Int) = fills.update { all ->
        all + List(count) { ChecklistFill(id = 100L + it, checklistId = checklistId, name = "$it", items = emptyList(), createdAt = 0L, isDefault = false) }
    }

    /** Resource texts are read off the main thread. */
    private fun await(what: String, condition: () -> Boolean) {
        repeat(200) {
            if (condition()) return
            Thread.sleep(20)
        }
        error("no $what")
    }

    private fun project(id: Long, name: String) = Checklist(
        id = id,
        name = name,
        items = listOf(ChecklistItem(text = "Water"), ChecklistItem(text = "Weed")),
    )

    private fun fillOf(checklist: Checklist) = ChecklistFill(
        id = checklist.id * 10,
        checklistId = checklist.id,
        name = "",
        items = checklist.items.mapIndexed { i, item -> ChecklistFillItem(text = item.text, checked = i == 0, templateItemId = item.id) },
        createdAt = 0L,
        isDefault = true,
    )

    /** Keeps what is written, one flow per table like Room. */
    private inner class StoredProjects : ChecklistRepository by FakeChecklistRepository(lists) {
        override suspend fun getChecklistById(id: Long): Checklist? = lists.value.firstOrNull { it.id == id }
        override suspend fun updateChecklist(checklist: Checklist) = edit(checklist.id) { checklist }
        override suspend fun updateChecklistTemplate(checklist: Checklist) = edit(checklist.id) { checklist }
        override suspend fun deleteChecklist(checklist: Checklist) = lists.update { all -> all.filterNot { it.id == checklist.id } }
        override suspend fun setSeparateCompleted(checklistId: Long, value: Boolean) = edit(checklistId) { it.copy(separateCompleted = value) }
        override suspend fun setAutoDeleteCompleted(checklistId: Long, value: Boolean) = edit(checklistId) { it.copy(autoDeleteCompleted = value) }
        override suspend fun setFoldersEnabled(checklistId: Long, value: Boolean) = edit(checklistId) { it.copy(foldersEnabled = value) }

        override fun getDefaultFillByChecklistId(checklistId: Long): Flow<ChecklistFill?> =
            fills.map { all -> all.firstOrNull { it.checklistId == checklistId && it.isDefault } }
        override fun getAdditionalFillsByChecklistId(checklistId: Long): Flow<List<ChecklistFill>> =
            fills.map { all -> all.filter { it.checklistId == checklistId && !it.isDefault } }
        override suspend fun updateFill(fill: ChecklistFill) = fills.update { all -> all.map { if (it.id == fill.id) fill else it } }
        override suspend fun addFill(fill: ChecklistFill): Long = 77L.also { id -> fills.update { it + fill.copy(id = id) } }

        override suspend fun deleteCompletedItems(checklistId: Long): Int {
            val fill = fills.value.first { it.checklistId == checklistId && it.isDefault }
            val done = fill.items.filter { it.checked }
            updateFill(fill.copy(items = fill.items - done.toSet()))
            edit(checklistId) { list -> list.copy(items = list.items.filterNot { item -> done.any { it.templateItemId == item.id } }) }
            return done.size
        }
    }

    private companion object {
        const val GARDEN = 2L
        const val TRIP = 3L
    }
}

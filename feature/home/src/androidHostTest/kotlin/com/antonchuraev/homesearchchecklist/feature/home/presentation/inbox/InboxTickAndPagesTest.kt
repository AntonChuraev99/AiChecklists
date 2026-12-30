package com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox

import com.antonchuraev.homesearchchecklist.core.datastore.api.InboxDisplayOptions
import com.antonchuraev.homesearchchecklist.core.datastore.api.InboxDisplayPrefsRepository
import com.antonchuraev.homesearchchecklist.core.datastore.api.InboxSort
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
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
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * A tick is on screen before the database has it, and a page that did not change stays the same object.
 *
 * ⛔ No `runTest`, see [InboxListMenuTest].
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class InboxTickAndPagesTest {

    private val milk = ChecklistFillItem(text = "Milk", checked = false)
    private val bread = ChecklistFillItem(text = "Bread", checked = false)
    private val water = ChecklistFillItem(text = "Water", checked = false)

    private val main = UnconfinedTestDispatcher()
    private val lists = MutableStateFlow(
        listOf(
            Checklist(id = INBOX, name = "Inbox", items = emptyList(), isInbox = true),
            Checklist(id = GARDEN, name = "Garden", items = emptyList()),
            Checklist(id = TRIP, name = "Trip", items = emptyList()),
        ),
    )
    private val repository = SlowRepository(fillOf(INBOX, milk, bread), fillOf(GARDEN, water), fillOf(TRIP))
    private val options = MutableStateFlow(InboxDisplayOptions())
    private val messages = mutableListOf<String>()

    /** "Milk is done" in every content the screen was given. */
    private val milkSeen = mutableListOf<Boolean?>()
    private lateinit var scope: CoroutineScope
    private lateinit var vm: InboxViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(main)
        vm = InboxViewModel(
            repository = repository,
            ensureInbox = EnsureInboxUseCase(repository, NoOpAnalytics, NoOpAppLogger),
            reminderScheduler = NoOpScheduler(),
            displayPrefs = object : InboxDisplayPrefsRepository by FakeDisplayPrefs() {
                override fun observeDisplayOptions(): Flow<InboxDisplayOptions> = options
            },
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
        scope = CoroutineScope(main)
        scope.launch { vm.screenState.collect { if (it is InboxScreenState.Content) milkSeen += it.checked(milk) } }
        scope.launch { vm.sideEffect.collect { if (it is InboxSideEffect.ShowMessage) messages += it.text } }
    }

    @After
    fun tearDown() {
        // A write left waiting would hold the shared queue for the next test.
        repository.writes.complete(Unit)
        scope.cancel()
        Dispatchers.resetMain()
    }

    // ── The tick ──────────────────────────────────────────────────────────────

    @Test
    fun aTick_isOnScreenBeforeTheWriteEnds() {
        repository.writes = CompletableDeferred()
        tick(milk)
        assertFalse(repository.stored(milk).checked, "the write is still running")
        assertEquals(true, content().checked(milk))
        assertEquals(1, content().pages.first().menu.completedCount)

        repository.writes.complete(Unit)
        assertTrue(repository.stored(milk).checked)
        assertEquals(true, content().checked(milk))
    }

    @Test
    fun aFailedWrite_takesTheTickBack_andSaysSo() {
        repository.failure = IllegalStateException("disk full")
        repository.writes = CompletableDeferred()
        tick(milk)
        assertEquals(true, content().checked(milk))

        repository.writes.complete(Unit)
        assertEquals(false, content().checked(milk))
        await("the message about the task") { messages.isNotEmpty() }
    }

    @Test
    fun twoQuickTicks_areBothKept() {
        repository.writes = CompletableDeferred()
        tick(milk)
        tick(bread)
        assertEquals(true, content().checked(milk))
        assertEquals(true, content().checked(bread))

        repository.writes.complete(Unit)
        assertTrue(repository.stored(milk).checked, "the second write must not put the first task back")
        assertTrue(repository.stored(bread).checked)
        assertEquals(true, content().checked(milk))
        assertEquals(true, content().checked(bread))
    }

    @Test
    fun quickTicksOfOneTask_endOnTheLastOne() {
        repository.writes = CompletableDeferred()
        tick(milk)
        tick(milk, checked = false)
        assertEquals(false, content().checked(milk))

        repository.writes.complete(Unit)
        assertFalse(repository.stored(milk).checked)
        assertEquals(false, content().checked(milk))
    }

    @Test
    fun aLateOldEmission_doesNotUntickTheTask() {
        val old = repository.fillOfItem(milk)
        repository.emitsWrites = false
        tick(milk)
        assertTrue(repository.stored(milk).checked, "written, the list does not know yet")
        assertEquals(true, content().checked(milk))
        milkSeen.clear()

        repository.emit(old.copy(name = "touched"))
        editList(INBOX) { it.copy(updatedAt = 5L) }
        assertEquals(true, content().checked(milk))

        repository.emit(repository.fillOfItem(milk))
        assertEquals(true, content().checked(milk))
        assertFalse(false in milkSeen, "$milkSeen")

        // The database owns the row again: an untick made elsewhere shows.
        repository.emit(old)
        assertEquals(false, content().checked(milk))
    }

    @Test
    fun aTickTheDatabaseNeverShows_isLetGo() {
        repository.emitsWrites = false
        tick(milk)
        main.scheduler.advanceTimeBy(10_000)
        assertEquals(false, content().checked(milk), "the list shows what the database says")
    }

    @Test
    fun anAutoDeletedTask_leavesWhenTheDatabaseDropsIt() {
        editList(INBOX) { it.copy(autoDeleteCompleted = true) }
        repository.writes = CompletableDeferred()
        tick(milk)
        assertEquals(true, content().checked(milk))
        repository.writes.complete(Unit)
        assertEquals(listOf("Bread"), content().pages.first().tasks.map { it.text })
    }

    // ── The pages ─────────────────────────────────────────────────────────────

    @Test
    fun aWriteThatOnlyTouchesTheList_subscribesToNoFillAgain() {
        val before = repository.fillSubscriptions
        assertEquals(3, before)
        editList(INBOX) { it.copy(updatedAt = 1L) }
        editList(GARDEN) { it.copy(updatedAt = 2L) }
        assertEquals(before, repository.fillSubscriptions)
    }

    @Test
    fun aRenamedProject_showsItsNewName_andANewOneJoins() {
        editList(GARDEN) { it.copy(name = "Allotment", emoji = "🌱", colorIndex = 3, foldersEnabled = true) }
        content().pages[1].let {
            assertEquals("Allotment", it.title)
            assertEquals("🌱", it.emoji)
            assertEquals(3, it.colorIndex)
            assertTrue(it.menu.foldersEnabled)
        }

        lists.update { it + Checklist(id = 9L, name = "New", items = emptyList()) }
        assertEquals(listOf("Inbox", "Allotment", "Trip", "New"), content().pages.map { it.title })
        lists.update { all -> all.filterNot { it.id == GARDEN } }
        assertEquals(listOf("Inbox", "Trip", "New"), content().pages.map { it.title })
    }

    @Test
    fun aPageThatDidNotChange_isTheSameObject() {
        options.value = InboxDisplayOptions(showCompleted = false, sort = InboxSort.NAME)
        val (inbox, garden, trip) = content().pages
        tick(milk)
        editList(GARDEN) { it.copy(updatedAt = 7L) }

        assertNotSame(inbox, content().pages[0])
        assertSame(garden, content().pages[1])
        assertSame(garden.tasks, content().pages[1].tasks)
        assertSame(trip, content().pages[2])
    }

    @Test
    fun aFailedRead_isAnError_andTryAgainOpensThePages() {
        repository.readFailure = IllegalStateException("database is locked")
        lists.update { it + Checklist(id = 9L, name = "New", items = emptyList()) }
        await("the error") { vm.screenState.value is InboxScreenState.Error }

        repository.readFailure = null
        vm.sendIntent(InboxIntent.OnRetryLoad)
        assertEquals(4, content().pages.size)
    }

    @Test
    fun aRowThatDidNotChange_isTheSameObject() {
        val row = content().pages[0].tasks.single { it.text == "Bread" }
        tick(milk)
        assertSame(row, content().pages[0].tasks.single { it.text == "Bread" })
    }

    @Test
    fun switchingTheTab_theClockAndTheSheet_countNothingAgain() {
        options.value = InboxDisplayOptions(showCompleted = false, sort = InboxSort.PRIORITY)
        val pages = content().pages
        vm.sendIntent(InboxIntent.OnPageSelected(1))
        assertEquals(1, content().selectedPage)
        assertSame(pages, content().pages)
        vm.sendIntent(InboxIntent.OnDisplayOptionsClick)
        assertTrue(content().displayOptionsOpen)
        assertSame(pages, content().pages)
        main.scheduler.advanceTimeBy(61_000)
        assertSame(pages, content().pages)
    }

    // ── Harness ───────────────────────────────────────────────────────────────

    private fun tick(item: ChecklistFillItem, checked: Boolean = true) =
        vm.sendIntent(InboxIntent.OnTaskCheckedChanged(item.id, checked))

    private fun content() = vm.screenState.value as InboxScreenState.Content
    private fun InboxScreenState.Content.checked(item: ChecklistFillItem): Boolean? =
        pages.firstNotNullOfOrNull { page -> page.tasks.firstOrNull { it.fillItemId == item.id } }?.checked

    private fun editList(id: Long, change: (Checklist) -> Checklist) =
        lists.update { all -> all.map { if (it.id == id) change(it) else it } }

    private fun fillOf(checklistId: Long, vararg items: ChecklistFillItem) = ChecklistFill(
        id = checklistId * 10, checklistId = checklistId, name = "", items = items.toList(), createdAt = 0L, isDefault = true,
    )

    /** Resource texts are read off the main thread. */
    private fun await(what: String, condition: () -> Boolean) {
        repeat(200) {
            if (condition()) return
            Thread.sleep(20)
        }
        error("no $what")
    }

    /** Like Room: a read sees what is stored, an observer hears of it later and in order. */
    private inner class SlowRepository(vararg fills: ChecklistFill) : ChecklistRepository by FakeChecklistRepository(lists) {
        private val stored = fills.associateBy { it.checklistId }.toMutableMap()
        private val emissions = MutableSharedFlow<ChecklistFill>(extraBufferCapacity = 64)

        /** Every write waits for it. */
        var writes: CompletableDeferred<Unit> = CompletableDeferred(Unit)
        var failure: Exception? = null
        var readFailure: Exception? = null
        var emitsWrites = true

        /** Observers only: a one-shot read leaves at its first value. */
        var fillSubscriptions = 0

        fun fillOfItem(item: ChecklistFillItem) = stored.values.single { fill -> fill.items.any { it.id == item.id } }
        fun stored(item: ChecklistFillItem) = fillOfItem(item).items.single { it.id == item.id }
        fun emit(fill: ChecklistFill) = check(emissions.tryEmit(fill))

        override fun observeInbox(): Flow<Checklist?> = lists.map { all -> all.firstOrNull { it.isInbox } }
        override val projects: Flow<List<Checklist>> = lists.map { all -> all.filterNot { it.isInbox } }
        override suspend fun getChecklistById(id: Long): Checklist? = lists.value.firstOrNull { it.id == id }
        override fun getDefaultFillByChecklistId(checklistId: Long): Flow<ChecklistFill?> = flow {
            readFailure?.let { throw it }
            emit(stored[checklistId])
            fillSubscriptions++
            emitAll(emissions.let { all -> flow { all.collect { if (it.checklistId == checklistId) emit(it) } } })
        }

        override suspend fun updateFill(fill: ChecklistFill) {
            writes.await()
            failure?.let { throw it }
            stored[fill.checklistId] = fill
            if (emitsWrites) emit(fill)
        }

        override suspend fun updateChecklistTemplate(checklist: Checklist) = editList(checklist.id) { checklist }
    }

    private companion object {
        const val INBOX = 1L
        const val GARDEN = 2L
        const val TRIP = 3L
    }
}

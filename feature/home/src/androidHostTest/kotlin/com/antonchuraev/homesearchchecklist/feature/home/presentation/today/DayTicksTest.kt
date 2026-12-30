package com.antonchuraev.homesearchchecklist.feature.home.presentation.today

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.CompletedFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.CompletedItemsRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.EnsureInboxUseCase
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarViewModel
import com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar.CalendarWeekState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NoOpAppLogger
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.FakeChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.FakeNavigator
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.FakePaywallRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.FakeRemoteConfigProvider
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.FakeUserDataRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.NoOpAnalytics
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.NoOpScheduler
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.InboxAiEntryAnalyticsTest.NoOpSmartDateParser
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.DayTicks
import com.antonchuraev.homesearchchecklist.feature.paywall.domain.usecase.GetUserLimitsUseCase
import kotlinx.coroutines.CompletableDeferred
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
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * A tick of the Calendar tab is on both of its pages before the database has it.
 *
 * No `runTest`: both pages run a clock that never ends.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DayTicksTest {

    private val noon = LocalDate.now().atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val call = ChecklistFillItem(text = "Call", checked = false).withReminderAt(noon)
    private val water = ChecklistFillItem(text = "Water", checked = false).withReminderAt(noon + 60_000L)

    private val list = Checklist(id = 2L, name = "Garden", items = emptyList())
    private val stored = MutableStateFlow(ChecklistFill(id = 20L, checklistId = 2L, name = "", items = listOf(call, water), isDefault = true))

    /** What the observers of the days have heard of. */
    private val seen = MutableStateFlow(stored.value)
    private var emits = true
    private var writes = CompletableDeferred(Unit)
    private var failure: Exception? = null

    private val repository = object : ChecklistRepository by FakeChecklistRepository(MutableStateFlow(listOf(list))) {
        override suspend fun getChecklistById(id: Long): Checklist? = list.takeIf { it.id == id }
        override suspend fun getFillById(id: Long): ChecklistFill? = stored.value
        override fun getDefaultFillByChecklistId(checklistId: Long): Flow<ChecklistFill?> = flowOf(stored.value)
        override suspend fun updateFill(fill: ChecklistFill) {
            writes.await()
            failure?.let { throw it }
            stored.value = fill
            if (emits) seen.value = fill
        }
        override fun observeRemindersInRange(fromMs: Long, toMs: Long): Flow<List<TodayReminderInfo>> =
            seen.map { fill -> fill.items.filter { !it.checked && it.reminderAt!! in fromMs..toMs }.map(::info) }
        override fun observeRemindersInRangeWithDone(fromMs: Long, toMs: Long): Flow<List<TodayReminderInfo>> =
            seen.map { fill -> fill.items.filter { it.reminderAt!! in fromMs..toMs }.map(::info) }
    }

    private fun info(item: ChecklistFillItem) = TodayReminderInfo.ItemLevel(
        checklistId = 2L, checklistName = "Garden", fillId = 20L, itemId = item.id, itemText = item.text,
        reminderAt = item.reminderAt!!, isRecurring = false, isDone = item.checked,
    )

    private val main = UnconfinedTestDispatcher()
    private lateinit var scope: CoroutineScope
    private lateinit var today: TodayViewModel
    private lateinit var calendar: CalendarViewModel

    /** "Call is open" on My day, every time the page was drawn. */
    private val callSeen = mutableListOf<Boolean>()
    private val effects = mutableListOf<TodaySideEffect>()

    @Before
    fun setUp() {
        Dispatchers.setMain(main)
        val ticks = DayTicks()
        today = TodayViewModel(
            repository = repository,
            ensureInbox = EnsureInboxUseCase(repository, NoOpAnalytics, NoOpAppLogger),
            appNavigator = FakeNavigator(),
            reminderScheduler = NoOpScheduler(),
            analytics = NoOpAnalytics,
            logger = NoOpAppLogger,
            getUserLimitsUseCase = GetUserLimitsUseCase(
                remoteConfigProvider = FakeRemoteConfigProvider(),
                checklistRepository = repository,
                paywallRepository = FakePaywallRepository(),
                userDataRepository = FakeUserDataRepository(),
            ),
            smartDateParser = NoOpSmartDateParser,
            completedItems = object : CompletedItemsRepository {
                override fun observeItemsCompletedSince(sinceMillis: Long): Flow<List<CompletedFillItem>> = seen.map { fill ->
                    fill.items.filter { it.checked }.map { CompletedFillItem(2L, 20L, isDefaultFill = true, item = it, completedAt = noon) }
                }
            },
            dayTicks = ticks,
        )
        calendar = CalendarViewModel(repository, FakeNavigator(), NoOpAppLogger, dayTicks = ticks)
        scope = CoroutineScope(main)
        scope.launch { today.myDay.collect { if (it is MyDayState.Content) callSeen += it.today.any { task -> task.title == "Call" } } }
        scope.launch { calendar.week.collect {} }
        scope.launch { today.sideEffect.collect { effects += it } }
    }

    @After
    fun tearDown() {
        // A write left waiting would hold the shared queue for the next test.
        writes.complete(Unit)
        scope.cancel()
        Dispatchers.resetMain()
    }

    private fun day() = today.myDay.value as MyDayState.Content
    private fun open() = day().today.map { it.title }

    /** The titles of the done tasks of the week. */
    private fun doneInWeek() = (calendar.week.value as CalendarWeekState.Content).days.byDay.values.flatten()
        .filter { it.isDone }.map { (it as TodayReminderInfo.ItemLevel).itemText }

    private fun row(title: String) = day().today.single { it.title == title }

    @Test
    fun aTickOnMyDay_isOnBothPagesBeforeTheWriteEnds() {
        writes = CompletableDeferred()
        today.sendIntent(TodayIntent.OnTaskDone(row("Call")))
        assertFalse(stored.value.items.first().checked, "the write is still running")
        assertEquals(listOf<String?>("Water"), open())
        assertEquals(listOf("Call"), doneInWeek())

        writes.complete(Unit)
        assertTrue(stored.value.items.first().checked)
        assertEquals(listOf<String?>("Water"), open())
        assertEquals(listOf("Call"), doneInWeek())
    }

    @Test
    fun theLastTick_finishesTheDayAtOnce_andStaysCounted() {
        today.sendIntent(TodayIntent.OnTaskDone(row("Call")))
        writes = CompletableDeferred()
        today.sendIntent(TodayIntent.OnTaskDone(row("Water")))
        assertTrue(day().allDone)
        assertEquals(2, day().doneToday)
        writes.complete(Unit)
        assertEquals(2, day().doneToday)
    }

    @Test
    fun aFailedTick_bringsTheTaskBack_andSaysSo() {
        failure = IllegalStateException("disk full")
        writes = CompletableDeferred()
        today.sendIntent(TodayIntent.OnTaskDone(row("Call")))
        assertEquals(listOf<String?>("Water"), open())

        writes.complete(Unit)
        assertEquals(setOf<String?>("Call", "Water"), open().toSet())
        assertEquals(emptyList(), doneInWeek())
        await("the message") { effects.any { it is TodaySideEffect.ShowCaptureMessage } }
    }

    @Test
    fun undo_bringsTheTaskBackAtOnce() {
        val task = row("Call")
        today.sendIntent(TodayIntent.OnTaskDone(task))
        writes = CompletableDeferred()
        today.sendIntent(TodayIntent.OnUndoDone(task))
        assertTrue(stored.value.items.first().checked, "the write is still running")
        assertEquals(setOf<String?>("Call", "Water"), open().toSet())
        assertEquals(emptyList(), doneInWeek())

        writes.complete(Unit)
        assertEquals(setOf<String?>("Call", "Water"), open().toSet())
    }

    @Test
    fun aTickOnTheCalendar_andItsUntick_areThereAtOnce() {
        val task = row("Call")
        writes = CompletableDeferred()
        today.sendIntent(TodayIntent.OnCalendarTick(task, done = true))
        assertEquals(listOf("Call"), doneInWeek())
        writes.complete(Unit)
        writes = CompletableDeferred()
        today.sendIntent(TodayIntent.OnCalendarTick(task, done = false))
        assertEquals(emptyList(), doneInWeek())
        writes.complete(Unit)
        assertEquals(emptyList(), doneInWeek())
    }

    @Test
    fun aLateOldEmission_doesNotBringTheTaskBack() {
        val old = stored.value
        emits = false
        today.sendIntent(TodayIntent.OnTaskDone(row("Call")))
        assertTrue(stored.value.items.first().checked, "written, the pages do not know yet")
        assertEquals(listOf<String?>("Water"), open())
        callSeen.clear()

        seen.value = old.copy(items = old.items.map { if (it.id == water.id) it.withPriority(1) else it })
        seen.value = stored.value
        assertEquals(listOf<String?>("Water"), open())
        assertFalse(true in callSeen, "$callSeen")

        // The database owns the row again: an untick made elsewhere shows.
        seen.value = old
        assertEquals(setOf<String?>("Call", "Water"), open().toSet())
    }

    /** Resource texts are read off the main thread. */
    private fun await(what: String, condition: () -> Boolean) {
        repeat(200) {
            if (condition()) return
            Thread.sleep(20)
        }
        error("no $what")
    }
}

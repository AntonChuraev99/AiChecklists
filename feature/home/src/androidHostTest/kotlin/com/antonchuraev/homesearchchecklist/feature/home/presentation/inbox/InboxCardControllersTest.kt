package com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.CarryOverMove
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.CarryOverResult
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.CarryOverTarget
import com.antonchuraev.homesearchchecklist.feature.home.presentation.detail.NoOpAppLogger
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

private const val HOUR = 3_600_000L
private const val DAY = 24 * HOUR

/** 2026-12-25 08:00 UTC. */
private val Now = Instant.parse("2026-12-25T08:00:00Z").toEpochMilliseconds()

/** The Inbox's "stayed from yesterday" card and its "Remind you at …?" question. */
@OptIn(ExperimentalCoroutinesApi::class)
class InboxCardControllersTest {

    private val store = AppDatastore(MemoryStore(), Dispatchers.Unconfined)
    private val clock = MutableStateFlow(Now)

    // ── Stayed from yesterday ─────────────────────────────────────────────────

    private val source = FakeCarryOver(listOf(task("a"), task("b"), task("c")))
    private val moved = mutableListOf<Pair<CarryOverTarget, List<CarryOverMove>>>()
    private var failures = 0
    private var limitHits = 0
    private var freeLimit = Int.MAX_VALUE

    private fun TestScope.carryOver() = CarryOverController(
        scope = backgroundScope,
        source = source,
        datastore = store,
        clock = clock,
        logger = NoOpAppLogger,
        canAddReminder = { it < freeLimit },
        onReminderLimit = { limitHits++ },
        onMoved = { target, moves -> moved += target to moves },
        onFailed = { failures++ },
        zone = { TimeZone.UTC },
    )

    /** What the screen shows now. [CarryOverController.ui] opens with null, so the last value is read. */
    private suspend fun CarryOverController.shown(): CarryOverUi? = coroutineScope {
        var last: CarryOverUi? = null
        val reading = launch(start = CoroutineStart.UNDISPATCHED) { ui.collect { last = it } }
        yield()
        reading.cancel()
        last
    }

    @Test
    fun `the card counts what stayed and goes with the last task`() = runTest(UnconfinedTestDispatcher()) {
        val card = carryOver()
        assertEquals(3, card.shown()?.tasks?.size)

        source.tasks.value = emptyList()
        assertNull(card.shown())
    }

    @Test
    fun `move all sends every task to today and offers undo`() = runTest(UnconfinedTestDispatcher()) {
        val card = carryOver()
        card.moveAllToToday()

        val (target, moves) = moved.single()
        assertEquals(CarryOverTarget.Today, target)
        assertEquals(3, moves.size)
        assertEquals(0, failures)
    }

    @Test
    fun `choose moves only the ticked tasks and closes the sheet`() = runTest(UnconfinedTestDispatcher()) {
        val card = carryOver()
        card.openChooser()
        assertEquals(emptySet(), card.shown()?.chosen)
        card.moveChosen(CarryOverTarget.Someday)
        assertTrue(moved.isEmpty(), "nothing is ticked yet")

        card.toggle("a")
        card.toggle("b")
        card.toggle("b")
        card.moveChosen(CarryOverTarget.Tomorrow)

        assertEquals(listOf(CarryOverTarget.Tomorrow to listOf("a")), source.moves)
        assertNull(card.shown()?.chosen)
    }

    @Test
    fun `over the free limit nothing moves, the ticks stay and fewer tasks can go`() = runTest(UnconfinedTestDispatcher()) {
        for (limit in 1..2) {
            source.moves.clear()
            limitHits = 0
            freeLimit = limit
            val card = carryOver()
            card.moveAllToToday()
            card.openChooser()
            val ticked = listOf("a", "b", "c").take(limit + 1)
            ticked.forEach(card::toggle)
            card.moveChosen(CarryOverTarget.Tomorrow)

            assertEquals(emptyList(), source.moves.toList(), "limit $limit")
            assertEquals(2, limitHits, "limit $limit")
            assertEquals(ticked.toSet(), card.shown()?.chosen, "limit $limit")

            card.toggle("a")
            card.moveChosen(CarryOverTarget.Tomorrow)
            assertEquals(listOf(CarryOverTarget.Tomorrow to ticked.drop(1)), source.moves.toList(), "limit $limit")
            assertNull(card.shown()?.chosen)
        }
        assertEquals(0, failures)
    }

    @Test
    fun `closed today stays closed until the next day, also for a new screen`() = runTest(UnconfinedTestDispatcher()) {
        val card = carryOver()
        card.hideForToday()
        assertNull(card.shown())
        assertNull(carryOver().shown(), "read back from storage")

        clock.value = Now + DAY
        assertEquals(3, card.shown()?.tasks?.size)
    }

    @Test
    fun `a task that was not moved is reported, the moved ones can still be undone`() = runTest(UnconfinedTestDispatcher()) {
        source.failing = 1
        carryOver().moveAllToToday()

        assertEquals(2, moved.single().second.size)
        assertEquals(1, failures)
    }

    @Test
    fun `an undo that restores less than it moved says so`() = runTest(UnconfinedTestDispatcher()) {
        val card = carryOver()
        card.moveAllToToday()
        card.undo(moved.single().second)
        assertEquals(0, failures)

        source.restored = 1
        card.undo(moved.single().second)
        assertEquals(1, failures)
    }

    // ── Remind you at …? ──────────────────────────────────────────────────────

    private fun may(
        supported: Boolean = true,
        enabled: Boolean = false,
        settingsRequired: Boolean = false,
        dueAt: Long = Now + HOUR,
        declines: Int = 0,
        lastDeclinedAt: Long = 0L,
    ) = mayAskForReminder(supported, enabled, settingsRequired, dueAt, Now, declines, lastDeclinedAt)

    @Test
    fun `asked only when a reminder is possible, wanted and not yet allowed`() {
        assertTrue(may())
        assertFalse(may(supported = false))
        assertFalse(may(enabled = true))
        assertFalse(may(settingsRequired = true))
        assertFalse(may(dueAt = Now), "nothing to remind about any more")
    }

    @Test
    fun `not now rests for seven days, the second refusal is final`() {
        assertFalse(may(declines = 1, lastDeclinedAt = Now - 7 * DAY + 1))
        assertTrue(may(declines = 1, lastDeclinedAt = Now - 7 * DAY))
        assertFalse(may(declines = 2, lastDeclinedAt = Now - 365 * DAY))
    }

    @Test
    fun `the question names the day of the task`() {
        fun day(due: String) = reminderAskDay(Instant.parse(due).toEpochMilliseconds(), Now, TimeZone.UTC)
        assertEquals(ReminderAskDay.Today, day("2026-12-25T20:00:00Z"))
        assertEquals(ReminderAskDay.Tomorrow, day("2026-12-26T00:00:00Z"))
        assertEquals(ReminderAskDay.On(LocalDate(2026, 12, 27)), day("2026-12-27T09:00:00Z"))
    }

    private fun TestScope.ask(enabled: () -> Boolean = { false }) =
        ReminderAskController(backgroundScope, store, clock, supported = true, enabled = enabled, logger = NoOpAppLogger)

    @Test
    fun `asked about the first task, kept through the second, gone with its time`() = runTest(UnconfinedTestDispatcher()) {
        val ask = ask()
        ask.onTimedTaskAdded("Water the roses", Now + HOUR, Now)
        ask.onTimedTaskAdded("Feed the cat", Now + 5 * HOUR, Now)
        assertEquals(ReminderAsk(Now + HOUR, "Water the roses"), ask.ask.first())

        clock.value = Now + HOUR
        assertNull(ask.ask.first())
    }

    @Test
    fun `a refusal is remembered across screens`() = runTest(UnconfinedTestDispatcher()) {
        val first = ask()
        first.onTimedTaskAdded("Water the roses", Now + HOUR, Now)
        first.onDeclined(Now)
        assertNull(first.ask.first())

        val next = ask()
        next.onTimedTaskAdded("Water the roses", Now + HOUR, Now)
        assertNull(next.ask.first())

        val later = Now + 7 * DAY
        clock.value = later
        next.onTimedTaskAdded("Water the roses", later + HOUR, later)
        assertNotNull(next.ask.first())
        next.onDeclined(later)
        next.onTimedTaskAdded("Water the roses", later + 30 * DAY, later + 8 * DAY)
        assertNull(next.ask.first(), "twice is enough")
    }

    @Test
    fun `allowed or settings only - the question is void and is not a refusal`() = runTest(UnconfinedTestDispatcher()) {
        var enabled = false
        val ask = ask { enabled }
        ask.onTimedTaskAdded("Water the roses", Now + HOUR, Now)
        ask.onStatusCheck(settingsRequired = true)
        assertNull(ask.ask.first())

        ask.onStatusCheck(settingsRequired = false)
        ask.onTimedTaskAdded("Water the roses", Now + HOUR, Now)
        assertNotNull(ask.ask.first(), "nothing was refused")
        enabled = true
        ask.onStatusCheck(settingsRequired = false)
        assertNull(ask.ask.first())
    }

    // ── Fakes ─────────────────────────────────────────────────────────────────

    private fun task(id: String) = TodayReminderInfo.ItemLevel(
        checklistId = 1L,
        checklistName = "Garden",
        fillId = 1L,
        itemId = id,
        itemText = "Task $id",
        reminderAt = Now - DAY,
        isRecurring = false,
    )

    private class MemoryStore : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            transform(data.value).also { data.value = it }
    }

    private class FakeCarryOver(initial: List<TodayReminderInfo.ItemLevel>) : CarryOverSource {
        val tasks = MutableStateFlow(initial)
        val moves = mutableListOf<Pair<CarryOverTarget, List<String>>>()
        var failing = 0
        var restored: Int? = null

        override fun observe(now: Instant): Flow<List<TodayReminderInfo.ItemLevel>> = tasks

        /** Every task of the card is past due, so each one takes a place. */
        override suspend fun fits(
            tasks: List<TodayReminderInfo.ItemLevel>,
            target: CarryOverTarget,
            canAddReminder: suspend (activeCount: Int) -> Boolean,
        ): Boolean = target == CarryOverTarget.Someday || canAddReminder(tasks.size - 1)

        override suspend fun move(tasks: List<TodayReminderInfo.ItemLevel>, target: CarryOverTarget): CarryOverResult {
            moves += target to tasks.map { it.itemId }
            return CarryOverResult(moved = tasks.drop(failing).map { CarryOverMove(it.checklistId, it.fillId, ChecklistFillItem(text = it.itemText, checked = false), movedTo = Now) }, skipped = 0, failed = failing)
        }

        override suspend fun undo(moves: List<CarryOverMove>): Int = restored ?: moves.size
    }
}

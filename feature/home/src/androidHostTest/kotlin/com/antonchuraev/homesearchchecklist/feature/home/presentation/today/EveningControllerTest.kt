package com.antonchuraev.homesearchchecklist.feature.home.presentation.today

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.core.datastore.api.MorningSummaryRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.isReminderActive
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ChecklistReminderScheduler
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ItemReminderWriter
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.CarryOverUseCase
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.MorningPlanOffer
import java.lang.reflect.Proxy
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.Test

/** The end of the day: when it is offered, what "Done for today" writes and what the undo gives back. */
class EveningControllerTest {

    private val zone = TimeZone.of("Europe/Berlin")
    private fun ms(text: String) = LocalDateTime.parse(text).toInstant(zone).toEpochMilliseconds()

    private val clock = MutableStateFlow(ms("2026-12-23T19:00"))
    private val stayed = item("stayed", "2026-12-22T10:00")
    private val plumber = item("plumber", "2026-12-23T17:00")
    private val cake = item("cake", "2026-12-23T21:00")
    private val dentist = item("dentist", "2026-12-24T11:00")

    private val fill = MutableStateFlow(
        ChecklistFill(id = 10L, checklistId = 1L, name = "Home", items = listOf(stayed, plumber, cake, dentist), isDefault = true),
    )
    private var checklist = Checklist(id = 1L, name = "Home", items = fill.value.items.map { ChecklistItem(text = it.text).withId("t_${it.text}") })
    private var writesFail = false
    private var freeLimit = Int.MAX_VALUE
    private var limitHits = 0

    private val repository = object : ChecklistRepository by unused<ChecklistRepository>() {
        override fun observeRemindersInRange(fromMs: Long, toMs: Long): Flow<List<TodayReminderInfo>> = fill.map { fill ->
            fill.items.filter { !it.checked && it.reminderAt in fromMs..toMs }.map(::info)
        }
        override suspend fun countActiveReminders(): Int = fill.value.items.count { it.isReminderActive(clock.value) }
        override suspend fun countActiveRepeatSchedules(): Int = 0
        override suspend fun getFillById(id: Long): ChecklistFill = fill.value
        override suspend fun getChecklistById(id: Long): Checklist = checklist
        override suspend fun updateFill(fill: ChecklistFill) {
            if (writesFail) error("disk full")
            this@EveningControllerTest.fill.value = fill
        }
        override suspend fun updateChecklistTemplate(checklist: Checklist) {
            this@EveningControllerTest.checklist = checklist
        }
    }

    private val alarms = mutableMapOf<String, Long>()
    private val scheduler = object : ChecklistReminderScheduler by unused<ChecklistReminderScheduler>() {
        override fun scheduleItemReminder(checklistId: Long, fillId: Long, itemId: String, triggerAtMillis: Long) {
            alarms[itemId] = triggerAtMillis
        }
        override fun cancelItemReminder(checklistId: Long, fillId: Long, itemId: String) {
            alarms.remove(itemId)
        }
        override fun cancelItemRepeat(checklistId: Long, fillId: Long, itemId: String) = Unit
    }

    private val summaryTime = MutableStateFlow<Int?>(null)
    private val summary = object : MorningSummaryRepository {
        override val isSupported = true
        override val timeMinutes: Flow<Int?> = summaryTime
        override val chosenTimeMinutes: Flow<Int> = MutableStateFlow(480)
        override suspend fun setTimeMinutes(minutes: Int?) {
            summaryTime.value = minutes
        }
        override suspend fun changedAtMillis(): Long = 0L
    }

    private val preferences = object : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            transform(data.value).also { data.value = it }
    }

    private fun item(id: String, at: String) = ChecklistFillItem(text = id, checked = false, templateItemId = "t_$id").withReminderAt(ms(at))

    private fun info(item: ChecklistFillItem) = TodayReminderInfo.ItemLevel(
        checklistId = 1L, checklistName = "Home", fillId = 10L, itemId = item.id, itemText = item.text,
        reminderAt = item.reminderAt!!, isRecurring = false,
    )

    private inline fun <reified T> unused(): T = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(T::class.java)) { _, method, _ ->
        error("not expected: ${method.name}")
    } as T

    private fun TestScope.controller(): EveningController {
        val controller = EveningController(
            scope = backgroundScope,
            repository = repository,
            deps = EveningDeps(
                carryOver = CarryOverUseCase(repository, ItemReminderWriter(repository, scheduler, Analytics), Logger),
                completedItems = null,
                morningSummary = summary,
                datastore = AppDatastore(preferences, UnconfinedTestDispatcher(testScheduler)),
            ),
            dropper = TaskDropper(repository, scheduler, Logger),
            logger = Logger,
            minutes = clock,
            now = { clock.value },
            canAddReminder = { it < freeLimit },
            onReminderLimit = { limitHits++ },
            zone = { zone },
        )
        backgroundScope.launch { controller.state.collect {} }
        return controller
    }

    private fun test(body: suspend TestScope.() -> Unit) = runTest(UnconfinedTestDispatcher()) { body() }

    @Test
    fun `the card appears at six in the evening and leaves at midnight`() = test {
        clock.value = ms("2026-12-23T17:59")
        val controller = controller()
        assertEquals(0, controller.state.value.leftCount)

        clock.value = ms("2026-12-23T18:00")
        assertEquals(3, controller.state.value.leftCount)
        assertNull(controller.state.value.wrapUp, "nothing opens by itself")

        clock.value = ms("2026-12-24T00:00")
        assertEquals(0, controller.state.value.leftCount)
    }

    @Test
    fun `no card when nothing is left`() = test {
        fill.value = fill.value.copy(items = listOf(dentist))
        assertEquals(0, controller().state.value.leftCount)
    }

    @Test
    fun `yesterday comes first and everything goes to tomorrow by default`() = test {
        val controller = controller()
        controller.onIntent(EveningIntent.OpenWrapUp)
        val tasks = controller.state.value.wrapUp!!.tasks
        assertEquals(listOf("stayed", "plumber", "cake"), tasks.map { it.info.itemText })
        assertTrue(tasks.all { it.choice == EveningChoice.Tomorrow })
    }

    @Test
    fun `done applies every choice and closes the evening`() = test {
        val controller = controller()
        controller.finishWith("plumber" to EveningChoice.Someday, "cake" to EveningChoice.Drop)

        assertEquals(
            mapOf("stayed" to ms("2026-12-24T10:00"), "plumber" to null, "dentist" to dentist.reminderAt),
            fill.value.items.associate { it.text to it.reminderAt },
        )
        assertEquals(listOf("t_stayed", "t_plumber", "t_dentist"), checklist.items.map { it.id })
        val state = controller.state.value
        assertNull(state.wrapUp)
        assertEquals(0, state.leftCount)
        val night = assertNotNull(state.night)
        assertEquals(Triple(2, 1, NightUndo.Available), Triple(night.moved, night.dropped, night.undo))
        // "stayed" now starts tomorrow, an hour before the dentist.
        assertEquals(TomorrowStart(ms("2026-12-24T10:00"), "stayed"), night.tomorrow)
    }

    @Test
    fun `the closed evening is not offered again after a restart, the next one is`() = test {
        controller().finishWith("stayed" to EveningChoice.Drop, "plumber" to EveningChoice.Drop, "cake" to EveningChoice.Drop)
        fill.value = fill.value.copy(items = fill.value.items + item("late idea", "2026-12-23T22:00"))

        val restarted = controller()
        assertEquals(0, restarted.state.value.leftCount)

        clock.value = ms("2026-12-24T18:00")
        assertEquals(2, restarted.state.value.leftCount)
    }

    @Test
    fun `undo puts back dates, deleted rows with their places and alarms, and the card`() = test {
        val before = fill.value.items
        val templateBefore = checklist.items
        val controller = controller()
        controller.finishWith("plumber" to EveningChoice.Drop, "cake" to EveningChoice.Drop)

        controller.onIntent(EveningIntent.Undo)

        assertEquals(before, fill.value.items)
        assertEquals(templateBefore, checklist.items)
        assertEquals(cake.reminderAt, alarms[cake.id])
        assertFalse(plumber.id in alarms, "an alarm in the past would ring at once")
        assertEquals(NightUndo.Undone, controller.state.value.night?.undo)
        assertEquals(3, controller.state.value.leftCount)
    }

    @Test
    fun `a failed write keeps the screen with what was not saved`() = test {
        val controller = controller()
        writesFail = true
        controller.finishWith("cake" to EveningChoice.Drop)

        val wrapUp = assertNotNull(controller.state.value.wrapUp)
        assertTrue(wrapUp.failed)
        assertFalse(wrapUp.saving)
        assertEquals(3, wrapUp.tasks.size)
        assertNull(controller.state.value.night)

        writesFail = false
        controller.onIntent(EveningIntent.Finish)
        assertEquals(1, controller.state.value.night?.dropped)
    }

    // Ringing now: the cake and the dentist. Moved to tomorrow, "stayed" and the plumber take a place each.
    @Test
    fun `over the free limit nothing is written and the choices stay`() = test {
        val before = fill.value.items
        freeLimit = 3
        val controller = controller()
        controller.finishWith()

        assertEquals(before, fill.value.items)
        assertEquals(1, limitHits)
        val wrapUp = assertNotNull(controller.state.value.wrapUp)
        assertEquals(Triple(3, false, false), Triple(wrapUp.tasks.size, wrapUp.saving, wrapUp.failed))
        assertNull(controller.state.value.night)

        controller.onIntent(EveningIntent.Choose(plumber.id, EveningChoice.Someday))
        controller.onIntent(EveningIntent.Finish)
        assertEquals(3, controller.state.value.night?.moved)
        assertEquals(1, limitHits)
    }

    @Test
    fun `a higher limit or a dropped task makes room`() = test {
        freeLimit = 4
        val controller = controller()
        controller.finishWith()
        assertEquals(3, controller.state.value.night?.moved)
        controller.onIntent(EveningIntent.Undo)

        freeLimit = 3
        controller().finishWith("cake" to EveningChoice.Drop)
        assertEquals(0, limitHits)
        assertTrue(fill.value.items.none { it.id == cake.id })
    }

    @Test
    fun `a task ticked meanwhile is left alone`() = test {
        val controller = controller()
        controller.onIntent(EveningIntent.OpenWrapUp)
        controller.onIntent(EveningIntent.Choose(cake.id, EveningChoice.Drop))
        fill.value = fill.value.copy(items = fill.value.items.map { if (it.id == cake.id) it.withChecked(true, clock.value) else it })
        controller.onIntent(EveningIntent.Finish)

        assertTrue(fill.value.items.any { it.id == cake.id })
        assertEquals(0, controller.state.value.night?.dropped)
    }

    @Test
    fun `the summary switch writes the chosen time and a refusal says why`() = test {
        val controller = controller()
        controller.finishWith()
        assertEquals(NightSummary(enabled = false, timeMinutes = 480), controller.state.value.night?.summary)

        controller.onIntent(EveningIntent.SummaryPermissionDenied)
        assertEquals(NightSummaryProblem.PermissionDenied, controller.state.value.night?.summary?.problem)

        controller.onIntent(EveningIntent.SetSummary(true))
        assertEquals(NightSummary(enabled = true, timeMinutes = 480), controller.state.value.night?.summary)
        assertEquals(480, summaryTime.value)

        controller.onIntent(EveningIntent.SetSummary(false))
        assertNull(summaryTime.value)
    }

    @Test
    fun `the night asks nothing on a day that was asked about tomorrow, nor after a refusal`() = test {
        val store = AppDatastore(preferences, UnconfinedTestDispatcher(testScheduler))
        val today = epochDayAt(clock.value, zone)
        val controller = controller()
        controller.finishWith()
        assertEquals(true, controller.state.value.night?.asksSummary)

        TomorrowQuestion(backgroundScope, store, Analytics, Logger) { zone }.onShown(clock.value)
        assertEquals(today, TomorrowQuestion.askedDay(store).first())
        assertEquals(false, controller.state.value.night?.asksSummary)

        store.saveLong("tomorrow_question_day", today - 1)
        assertEquals(true, controller.state.value.night?.asksSummary)
        store.saveInt(MorningPlanOffer.PREF_PLAN_QUESTION, 1)
        assertEquals(true, controller.state.value.night?.asksSummary, "asked without an answer")
        store.saveInt(MorningPlanOffer.PREF_PLAN_QUESTION, 2)
        assertEquals(false, controller.state.value.night?.asksSummary)
    }

    private fun EveningController.finishWith(vararg choices: Pair<String, EveningChoice>) {
        onIntent(EveningIntent.OpenWrapUp)
        choices.forEach { (id, choice) -> onIntent(EveningIntent.Choose(fill.value.items.first { it.text == id }.id, choice)) }
        onIntent(EveningIntent.Finish)
    }

    private object Logger : AppLogger {
        override fun debug(tag: String, message: String) = Unit
        override fun info(tag: String, message: String) = Unit
        override fun warning(tag: String, message: String) = Unit
        override fun error(tag: String, message: String, throwable: Throwable?) = Unit
    }

    private object Analytics : AnalyticsTracker {
        override fun setUserId(userId: String) = Unit
        override fun setUserProperties(properties: Map<String, Any>) = Unit
        override fun screenView(name: String) = Unit
        override fun event(name: String, params: Map<String, Any>) = Unit
    }
}

package com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.CarryOverMove
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.CarryOverResult
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.CarryOverTarget
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** One task of the "stayed from yesterday" card. */
data class CarryOverTask(
    val itemId: String,
    val text: String,
    val listName: String,
    val listIsInbox: Boolean = false,
)

/**
 * The morning card. Null in the screen state = nothing stayed, or the user closed it for today.
 *
 * @param chosen ids ticked in the "Choose" sheet; null = the sheet is closed.
 */
data class CarryOverUi(
    val tasks: List<CarryOverTask>,
    val chosen: Set<String>? = null,
)

/** What the controller needs from the domain; `CarryOverUseCase` in the app. */
interface CarryOverSource {
    fun observe(now: Instant): Flow<List<TodayReminderInfo.ItemLevel>>

    /** Whether the move fits under the free reminder limit (`CarryOverUseCase.fitsReminderLimit`). */
    suspend fun fits(
        tasks: List<TodayReminderInfo.ItemLevel>,
        target: CarryOverTarget,
        canAddReminder: suspend (activeCount: Int) -> Boolean,
    ): Boolean
    suspend fun move(tasks: List<TodayReminderInfo.ItemLevel>, target: CarryOverTarget): CarryOverResult
    suspend fun undo(moves: List<CarryOverMove>): Int
}

/**
 * State and actions of the "N things stayed from yesterday" card.
 *
 * @param clock the host's minute clock: the list is read again when the local day changes.
 * @param onMoved some tasks were moved; the host offers undo.
 * @param canAddReminder the free-tier gate for one more reminder on top of the given count.
 * @param onReminderLimit the move does not fit under the free limit: nothing was written, the card and
 *   the ticks stay.
 * @param onFailed at least one task was not moved, or not put back.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class CarryOverController(
    private val scope: CoroutineScope,
    private val source: CarryOverSource,
    private val datastore: AppDatastore,
    private val clock: StateFlow<Long>,
    private val logger: AppLogger,
    private val canAddReminder: suspend (activeCount: Int) -> Boolean,
    private val onReminderLimit: () -> Unit,
    private val onMoved: (CarryOverTarget, List<CarryOverMove>) -> Unit,
    private val onFailed: () -> Unit,
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {
    private val chosen = MutableStateFlow<Set<String>?>(null)

    /** Closed on this day, before the DataStore write lands. */
    private val hiddenNow = MutableStateFlow(NEVER)
    private var moving = false

    private val stayed: StateFlow<List<TodayReminderInfo.ItemLevel>> = clock
        .map { dayOf(it) }
        .distinctUntilChanged()
        .flatMapLatest { day ->
            combine(
                source.observe(Instant.fromEpochMilliseconds(clock.value)),
                datastore.observeLong(PREF_HIDDEN_DAY, NEVER),
                hiddenNow,
            ) { tasks, stored, now -> if (stored == day || now == day) emptyList() else tasks }
        }
        .catch { e ->
            // An optional card must not take the Inbox down.
            logger.error(TAG, "stayed-from-yesterday stream failed: ${e.message}", e)
            emit(emptyList())
        }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val ui: Flow<CarryOverUi?> = combine(stayed, chosen) { tasks, picked ->
        if (tasks.isEmpty()) {
            null
        } else {
            val ids = tasks.mapTo(mutableSetOf()) { it.itemId }
            CarryOverUi(
                tasks = tasks.map { CarryOverTask(it.itemId, it.itemText, it.checklistName, it.isInbox) },
                chosen = picked?.intersect(ids),
            )
        }
    }.onStart { emit(null) }.distinctUntilChanged()

    fun moveAllToToday() = move(stayed.value, CarryOverTarget.Today)

    fun openChooser() {
        chosen.value = emptySet()
    }

    fun closeChooser() {
        chosen.value = null
    }

    fun toggle(itemId: String) {
        chosen.update { set -> set?.let { if (itemId in it) it - itemId else it + itemId } }
    }

    /** Moves the ticked tasks and closes the sheet, so the undo message is not behind it. No room: the sheet stays. */
    fun moveChosen(target: CarryOverTarget) {
        val ids = chosen.value.orEmpty()
        val tasks = stayed.value.filter { it.itemId in ids }
        if (tasks.isEmpty()) return // the buttons are disabled then
        move(tasks, target)
    }

    fun hideForToday() {
        val day = dayOf(clock.value)
        hiddenNow.value = day
        chosen.value = null
        scope.launch {
            guarded("hide not saved") { datastore.saveLong(PREF_HIDDEN_DAY, day) }
        }
    }

    fun undo(moves: List<CarryOverMove>) {
        scope.launch {
            val restored = guarded("undo failed") { source.undo(moves) } ?: 0
            if (restored < moves.size) onFailed()
        }
    }

    private fun move(tasks: List<TodayReminderInfo.ItemLevel>, target: CarryOverTarget) {
        if (moving || tasks.isEmpty()) return // a second tap while the first is being written
        moving = true
        scope.launch {
            try {
                // Not checked = not refused: the check logs its own failure and lets the user through.
                if (guarded("limit check failed") { source.fits(tasks, target, canAddReminder) } == false) {
                    onReminderLimit()
                    return@launch
                }
                chosen.value = null
                val result = guarded("move failed") { source.move(tasks, target) }
                if (result != null && result.moved.isNotEmpty()) onMoved(target, result.moved)
                if (result == null || result.failed > 0) onFailed()
            } finally {
                moving = false
            }
        }
    }

    private suspend fun <T> guarded(what: String, block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.error(TAG, "$what: ${e.message}", e)
        null
    }

    private fun dayOf(millis: Long): Long =
        Instant.fromEpochMilliseconds(millis).toLocalDateTime(zone()).date.toEpochDays().toLong()

    internal companion object {
        const val TAG = "CarryOverCard"

        /** Local epoch day the card was closed on. */
        const val PREF_HIDDEN_DAY = "carry_over_hidden_day"
        private const val NEVER = Long.MIN_VALUE
        val None: Flow<CarryOverUi?> = flowOf(null)
    }
}

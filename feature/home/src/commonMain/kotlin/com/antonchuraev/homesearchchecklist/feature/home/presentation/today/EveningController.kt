package com.antonchuraev.homesearchchecklist.feature.home.presentation.today

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.core.datastore.api.MorningSummaryRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.CompletedItemsRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.CarryOverMove
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.CarryOverTarget
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.usecase.CarryOverUseCase
import com.antonchuraev.homesearchchecklist.feature.home.presentation.question.MorningPlanOffer
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Instant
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
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus

/** What the user does with the end of the day. */
sealed interface EveningIntent {
    data object OpenWrapUp : EveningIntent
    data object CloseWrapUp : EveningIntent
    data class Choose(val itemId: String, val choice: EveningChoice) : EveningIntent
    data object Finish : EveningIntent
    data object Undo : EveningIntent
    data object CloseNight : EveningIntent

    /** The host has already asked for the notification permission when [enabled] is true. */
    data class SetSummary(val enabled: Boolean) : EveningIntent
    data object SummaryPermissionDenied : EveningIntent
}

/** The dependencies of [EveningController] that a hand-built test ViewModel may leave out. */
internal class EveningDeps(
    val carryOver: CarryOverUseCase?,
    val completedItems: CompletedItemsRepository?,
    val morningSummary: MorningSummaryRepository?,
    val datastore: AppDatastore?,
)

/**
 * The end of the day: the card on "My day" after 18:00, "Move what's left" and "Good night".
 *
 * Nothing opens by itself. "Done for today" closes the evening for its local day, across restarts too;
 * undoing it brings the card back.
 */
internal class EveningController(
    private val scope: CoroutineScope,
    private val repository: ChecklistRepository,
    private val deps: EveningDeps,
    private val dropper: TaskDropper,
    private val logger: AppLogger,
    private val minutes: Flow<Long>,
    private val now: () -> Long,
    /** The free-tier gate for one more reminder on top of the given count. */
    private val canAddReminder: suspend (activeCount: Int) -> Boolean,
    /** The choices do not fit under the free limit: nothing was written, the screen stays. */
    private val onReminderLimit: () -> Unit,
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {
    private data class Night(
        val day: Long,
        val moved: Int,
        val dropped: Int,
        val undo: NightUndo,
        val problem: NightSummaryProblem? = null,
    )

    private data class Open(val day: Long, val ui: WrapUpState)

    private val open = MutableStateFlow<Open?>(null)
    private val night = MutableStateFlow<Night?>(null)

    /** What "Done for today" wrote, over all its attempts; the undo takes back all of it. */
    private var appliedMoves: List<CarryOverMove> = emptyList()
    private var appliedDrops: List<DroppedTask> = emptyList()

    /** Closed days of this process, when there is no store or it cannot be read. */
    private val closedHere = MutableStateFlow(NO_DAY)
    private val closedDay: Flow<Long> = combine(
        deps.datastore?.observeLong(PREF_CLOSED_DAY, NO_DAY)?.catch { e ->
            logger.error(TAG, "closed evening unreadable: ${e.message}", e)
            emit(NO_DAY)
        } ?: flowOf(NO_DAY),
        closedHere,
    ) { stored, here -> maxOf(stored, here) }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val left: StateFlow<List<EveningTask>?> = combine(minutes, closedDay) { at, closed ->
        if (eveningOpen(at, closed, zone())) epochDayAt(at, zone()) else null
    }.distinctUntilChanged().flatMapLatest { day ->
        val carryOver = deps.carryOver
        if (day == null || carryOver == null) {
            flowOf(emptyList())
        } else {
            val at = Instant.fromEpochMilliseconds(now())
            combine(carryOver.observeStayedFromYesterday(at, zone()), carryOver.observeLeftToday(at, zone())) { stayed, today ->
                eveningTasks(stayed, today, emptyMap())
            }
        }
    }.catch { e ->
        logger.error(TAG, "what is left today failed to load: ${e.message}", e)
        emit(emptyList())
    }.stateIn(scope, SharingStarted.WhileSubscribed(STOP_MILLIS), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val nightUi: Flow<NightState?> = night.map { it?.day }.distinctUntilChanged().flatMapLatest { day ->
        if (day == null) flowOf(null) else combine(observeDay(day), night) { facts, base ->
            base?.let {
                facts.copy(
                    moved = it.moved,
                    dropped = it.dropped,
                    undo = it.undo,
                    summary = facts.summary?.copy(problem = it.problem),
                )
            }
        }
    }

    val state: StateFlow<EveningState> = combine(left, open, nightUi) { tasks, wrapUp, night ->
        EveningState(leftCount = tasks.orEmpty().size, wrapUp = wrapUp?.ui, night = night, loaded = tasks != null)
    }.stateIn(scope, SharingStarted.WhileSubscribed(STOP_MILLIS), EveningState())

    fun onIntent(intent: EveningIntent) {
        when (intent) {
            // A snapshot: rows must not move under the finger. A task changed meanwhile is skipped on save.
            EveningIntent.OpenWrapUp -> {
                val tasks = left.value.orEmpty()
                if (tasks.isEmpty()) logger.warning(TAG, "nothing left to move")
                open.value = Open(epochDayAt(now(), zone()), WrapUpState(tasks))
            }
            EveningIntent.CloseWrapUp -> if (open.value?.ui?.saving != true) open.value = null
            is EveningIntent.Choose -> updateOpen { ui ->
                if (ui.saving) ui else ui.copy(tasks = ui.tasks.map { if (it.id == intent.itemId) it.copy(choice = intent.choice) else it })
            }
            EveningIntent.Finish -> finish()
            EveningIntent.Undo -> undo()
            EveningIntent.CloseNight -> {
                night.value = null
                appliedMoves = emptyList()
                appliedDrops = emptyList()
            }
            is EveningIntent.SetSummary -> setSummary(intent.enabled)
            EveningIntent.SummaryPermissionDenied -> showProblem(NightSummaryProblem.PermissionDenied)
        }
    }

    private fun finish() {
        val current = open.value ?: return logger.warning(TAG, "finish: the screen is closed")
        if (current.ui.saving) return logger.debug(TAG, "finish: already saving")
        updateOpen { it.copy(saving = true, failed = false) }
        scope.launch {
            val byChoice = current.ui.tasks.groupBy({ it.choice }, { it.info })
            if (!fitsReminderLimit(current.ui.tasks)) {
                updateOpen { it.copy(saving = false) }
                onReminderLimit()
                return@launch
            }
            var failed = 0
            for ((choice, target) in listOf(
                EveningChoice.Tomorrow to CarryOverTarget.Tomorrow,
                EveningChoice.Someday to CarryOverTarget.Someday,
            )) {
                val tasks = byChoice[choice].orEmpty()
                if (tasks.isEmpty()) continue
                val result = deps.carryOver?.move(tasks, target, SOURCE_EVENING, Instant.fromEpochMilliseconds(now()), zone())
                appliedMoves = appliedMoves + result?.moved.orEmpty()
                failed += result?.failed ?: tasks.size
            }
            val drops = dropper.drop(byChoice[EveningChoice.Drop].orEmpty())
            appliedDrops = appliedDrops + drops.dropped
            failed += drops.failed

            if (failed > 0) {
                val handled = appliedMoves.map { it.previous.id } + appliedDrops.map { it.item.id }
                updateOpen { ui -> ui.copy(tasks = ui.tasks.filterNot { it.id in handled }, saving = false, failed = true) }
                return@launch
            }
            closeDay(current.day)
            night.value = Night(
                day = current.day,
                moved = appliedMoves.size,
                dropped = appliedDrops.size,
                undo = if (appliedMoves.isEmpty() && appliedDrops.isEmpty()) NightUndo.None else NightUndo.Available,
            )
            open.value = null
        }
    }

    private suspend fun fitsReminderLimit(tasks: List<EveningTask>): Boolean {
        val plan = tasks.associate { task ->
            task.info to when (task.choice) {
                EveningChoice.Tomorrow -> CarryOverTarget.Tomorrow
                EveningChoice.Someday -> CarryOverTarget.Someday
                EveningChoice.Drop -> null
            }
        }
        return deps.carryOver?.fitsReminderLimit(plan, Instant.fromEpochMilliseconds(now()), canAddReminder) ?: true
    }

    private fun undo() {
        if (night.value?.undo != NightUndo.Available) return logger.debug(TAG, "undo: nothing to take back")
        night.update { it?.copy(undo = NightUndo.Running) }
        val moves = appliedMoves
        val drops = appliedDrops
        appliedMoves = emptyList()
        appliedDrops = emptyList()
        scope.launch {
            // Deleted rows first: a move and a drop may share a list, each write reads it fresh.
            val notRestored = dropper.restore(drops, now())
            val movedBack = deps.carryOver?.undo(moves, SOURCE_EVENING, Instant.fromEpochMilliseconds(now())) ?: 0
            closeDay(NO_DAY)
            val whole = notRestored == 0 && movedBack == moves.size
            if (!whole) logger.warning(TAG, "undo: $movedBack of ${moves.size} moved back, $notRestored not restored")
            night.update { it?.copy(undo = if (whole) NightUndo.Undone else NightUndo.Failed) }
        }
    }

    /** A flag that cannot be saved costs one more card after a restart, never the user's choices. */
    private suspend fun closeDay(day: Long) {
        closedHere.value = day
        guarded("saving the closed evening") { deps.datastore?.saveLong(PREF_CLOSED_DAY, day) }
    }

    private fun setSummary(enabled: Boolean) {
        val summary = deps.morningSummary ?: return logger.warning(TAG, "no morning summary here")
        scope.launch {
            val saved = guarded("saving the morning summary") {
                summary.setTimeMinutes(if (enabled) (state.value.night?.summary?.timeMinutes ?: MorningSummaryRepository.DEFAULT_TIME_MINUTES) else null)
            }
            showProblem(if (saved) null else NightSummaryProblem.SaveFailed)
        }
    }

    private fun showProblem(problem: NightSummaryProblem?) = night.update { it?.copy(problem = problem) }

    private fun observeDay(day: Long): Flow<NightState> {
        val date = LocalDate.fromEpochDays(day)
        val tomorrow = date.plus(1, DateTimeUnit.DAY)
        fun start(of: LocalDate) = of.atStartOfDayIn(zone()).toEpochMilliseconds()
        val summary = deps.morningSummary?.takeIf { it.isSupported }?.let { settings ->
            combine(settings.timeMinutes, settings.chosenTimeMinutes) { on, chosen -> NightSummary(on != null, on ?: chosen) }
        } ?: flowOf(null)
        return combine(
            deps.completedItems?.observeItemsCompletedSince(start(date))?.map { it.size } ?: flowOf(0),
            repository.observeRemindersInRange(start(tomorrow), start(tomorrow.plus(1, DateTimeUnit.DAY)) - 1),
            summary,
            asksSummary(day),
        ) { done, next, morning, asks ->
            NightState(doneToday = done, tomorrow = firstTaskOf(next), summary = morning, asksSummary = asks)
        }
            .catch { e ->
                logger.error(TAG, "the day's result failed to load: ${e.message}", e)
                emit(NightState())
            }
    }

    private fun asksSummary(day: Long): Flow<Boolean> = deps.datastore?.let { store ->
        combine(TomorrowQuestion.askedDay(store), MorningPlanOffer.declined(store)) { asked, declined -> asked != day && !declined }
    } ?: flowOf(true)

    private fun updateOpen(change: (WrapUpState) -> WrapUpState) = open.update { it?.copy(ui = change(it.ui)) }

    private suspend fun guarded(what: String, block: suspend () -> Unit): Boolean = try {
        block()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.error(TAG, "$what failed: ${e.message}", e)
        false
    }

    private companion object {
        const val TAG = "Evening"
        const val PREF_CLOSED_DAY = "evening_wrap_up_day"
        const val NO_DAY = -1L
        const val SOURCE_EVENING = "my_day_evening"
        const val STOP_MILLIS = 5_000L
    }
}

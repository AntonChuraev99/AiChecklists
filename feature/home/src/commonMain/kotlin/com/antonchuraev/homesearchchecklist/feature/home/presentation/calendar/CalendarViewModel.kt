package com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar

import androidx.lifecycle.viewModelScope
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.common.api.AppViewModel
import com.antonchuraev.homesearchchecklist.core.common.api.currentTimeMillis
import com.antonchuraev.homesearchchecklist.core.navigation.api.AppNavigator
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.DayTicks
import com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet.tickKey
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.update
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant as KtInstant

private const val TAG = "CalendarViewModel"

/**
 * ViewModel for the Calendar screen (agenda view).
 *
 * Observes reminders in a [-7d, +30d] window around "now", combines them with
 * the user's premium status, and maps the result to [CalendarState].
 *
 * Retry pattern: a [_retryTrigger] MutableStateFlow drives flatMapLatest on the
 * inner observe flow. Incrementing it cancels the current subscription and
 * re-subscribes — restarting from scratch without recreating the ViewModel.
 *
 * Group-by-date algorithm:
 *   1. Partition reminders into pastDue (reminderAt < startOfToday) and upcoming.
 *   2. Sort each partition by reminderAt ASC.
 *   3. Emit a single "Past due" [AgendaItem.DateHeader] for the past-due group (if any).
 *   4. Fold upcoming into date-keyed sections — emit a [AgendaItem.DateHeader] whenever
 *      the local date changes. Always emit a "Today" header even if no items under it.
 */
class CalendarViewModel(
    private val repository: ChecklistRepository,
    private val appNavigator: AppNavigator,
    private val logger: AppLogger,
    /**
     * Clock provider. Defaults to [currentTimeMillis]; override in tests to pin
     * "now" to a deterministic timestamp (avoids test brittleness from live clocks).
     */
    internal val clock: () -> Long = { currentTimeMillis() },
    /** The ticks of this tab, made by `TodayViewModel`; the default is for hand-built test VMs. */
    private val dayTicks: DayTicks = DayTicks(),
) : AppViewModel<CalendarState, CalendarIntent, Nothing>() {

    /** The local day: the next one comes at midnight, or when a screen is shown again after it. */
    private val today: Flow<LocalDate> = flow {
        while (true) {
            val now = clock()
            emit(KtInstant.fromEpochMilliseconds(now).toLocalDateTime(TimeZone.currentSystemDefault()).date)
            delay(MINUTE_MS - now % MINUTE_MS)
        }
    }.distinctUntilChanged()

    /** Incrementing this triggers a full re-fetch by flatMapLatest. */
    private val _retryTrigger = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    override val screenState: StateFlow<CalendarState> = _retryTrigger
        .flatMapLatest { buildRemindersFlow() }
        .defaultStateIn(CalendarState.Loading)

    private val shownWeek = MutableStateFlow<LocalDate?>(null)

    /**
     * The v2 page: the same [-7d, +30d] window, done tasks included, plus the weeks around the one on
     * screen when the user leafs past the window. Follows the local day across midnight.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val week: StateFlow<CalendarWeekState> = _retryTrigger
        .flatMapLatest { attempt -> buildWeekFlow().onStart { if (attempt > 0) emit(CalendarWeekState.Loading) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(WEEK_STOP_MS), CalendarWeekState.Loading)

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun buildWeekFlow(): Flow<CalendarWeekState> = today.flatMapLatest { date ->
        val window = windowRange(date)
        val extra = shownWeek.map { week -> week?.let { extraRange(window, it) } }
            .distinctUntilChanged()
            .flatMapLatest { range -> if (range == null) flowOf(emptyList()) else observe(range) }
        val stored = combine(observe(window), extra) { base, more -> base + more }.onEach { infos ->
            storedInfos = infos
            dayTicks.ticks.onStored()
        }
        dayTicks.readBy(stored, isStoredInWeek).onCompletion { storedInfos = emptyList() }.combine(dayTicks.changes) { infos, _ ->
            CalendarWeekState.Content(calendarDays(infos.withTicks(), date, TimeZone.currentSystemDefault())) as CalendarWeekState
        }
    }.catch { e ->
        logger.error(TAG, "calendar week failed to load: ${e.message}", e)
        emit(CalendarWeekState.Failed)
    }

    private var storedInfos: List<TodayReminderInfo> = emptyList()

    /** A task the page has no entry of has nothing to wait for. */
    private val isStoredInWeek: (String, Boolean) -> Boolean = { key, checked ->
        val entries = storedInfos.filter { it is TodayReminderInfo.ItemLevel && tickKey(it.fillId, it.itemId) == key }
        entries.isEmpty() || entries.any { it.isDone } == checked
    }

    /** Ticks the database has not shown yet. A repeating task is done on the ticked day only. */
    private fun List<TodayReminderInfo>.withTicks(): List<TodayReminderInfo> {
        val ticks = dayTicks.ticks
        if (ticks.keys.isEmpty()) return this
        return map { info ->
            if (info !is TodayReminderInfo.ItemLevel) return@map info
            val key = tickKey(info.fillId, info.itemId)
            val done = when (ticks.shownAs(key)) {
                null -> info.isDone
                true -> info.isDone || info.reminderAt == dayTicks.dueAt[key]
                false -> false
            }
            if (done == info.isDone) info else info.copy(isDone = done)
        }
    }

    private fun observe(range: DayRange): Flow<List<TodayReminderInfo>> {
        val (from, to) = range.millis(TimeZone.currentSystemDefault())
        return repository.observeRemindersInRangeWithDone(from, to)
    }

    // ─── Intent handling ─────────────────────────────────────────────────────

    override fun onIntent(intent: CalendarIntent) {
        when (intent) {
            is CalendarIntent.OnReminderClick -> handleReminderClick(intent.info)
            is CalendarIntent.OnWeekShown -> shownWeek.value = LocalDate.fromEpochDays(intent.startEpochDay)
            CalendarIntent.OnRetry -> _retryTrigger.update { it + 1 }
        }
    }

    private fun handleReminderClick(info: TodayReminderInfo) {
        when (info) {
            is TodayReminderInfo.ItemLevel ->
                appNavigator.navigateToChecklistDetail(
                    checklistId = info.checklistId,
                    focusItemId = info.itemId,
                )
            is TodayReminderInfo.ChecklistLevel ->
                appNavigator.navigateToChecklistDetail(info.checklistId)
        }
    }

    // ─── Flow assembly ───────────────────────────────────────────────────────

    /**
     * Builds the reminders flow for the configured [-7d, +30d] range around the current local day.
     *
     * Called once per [_retryTrigger] emission. [catch] translates repository
     * exceptions into [CalendarState.Error] — no silent empty list.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun buildRemindersFlow(): Flow<CalendarState> = today
        .flatMapLatest {
            val now = clock()
            repository.observeRemindersInRange(fromMs = rangeStart(now), toMs = rangeEnd(now))
        }
        .map { reminders -> mapToState(reminders) }
        .catch { e ->
            logger.error(TAG, "calendar_range_fetch_failed", e)
            emit(CalendarState.Error(e.message ?: "Unknown error"))
        }

    // ─── State mapping ───────────────────────────────────────────────────────

    private fun mapToState(reminders: List<TodayReminderInfo>): CalendarState {
        if (reminders.isEmpty()) return CalendarState.Empty

        val nowMs = clock()
        val tz = TimeZone.currentSystemDefault()
        return CalendarState.Content(agenda = buildAgenda(reminders, nowMs, tz))
    }

    /**
     * Builds a flat agenda list from a raw [reminders] list.
     *
     * Algorithm:
     * 1. Partition into pastDue vs upcoming using [startOfTodayMs].
     * 2. Sort each partition by reminderAt ASC.
     * 3. Emit a single "Past due" [AgendaItem.DateHeader] for the past-due group
     *    (sentinel epochDay = Long.MIN_VALUE so it always sorts first).
     * 4. Fold upcoming into date sections. Always include Today even if empty.
     *    Use epoch-day as key (reminderAt / MS_PER_DAY in UTC, adjusted for tz).
     */
    internal fun buildAgenda(
        reminders: List<TodayReminderInfo>,
        nowMs: Long = clock(),
        tz: TimeZone = TimeZone.currentSystemDefault(),
    ): List<AgendaItem> {
        val startOfToday = startOfDayMs(nowMs, tz)
        val todayEpochDay = epochDayFor(startOfToday, tz)

        // Past-due bucket only catches one-shot (non-recurring) past entries:
        // those are reminders the user actually missed. Past recurring entries
        // are history — they fired on that day — and belong under their own
        // date header instead of the urgency-tinted "Past due" group.
        val pastDue = reminders
            .filter { it.reminderAt < startOfToday && !it.isRecurring }
            .sortedBy { it.reminderAt }
        val dated = reminders
            .filter { it.reminderAt >= startOfToday || it.isRecurring }
            .sortedBy { it.reminderAt }

        val result = mutableListOf<AgendaItem>()

        // ── Past due group ────────────────────────────────────────────────────
        if (pastDue.isNotEmpty()) {
            result += AgendaItem.DateHeader(
                epochDay = Long.MIN_VALUE,
                isPastDue = true,
            )
            pastDue.forEach { result += AgendaItem.ReminderRow(it) }
        }

        // ── Dated entries: group by local date, always include today ──────────
        // Both past-recurring (history) and future reminders flow through here.
        val byDay = linkedMapOf<Long, MutableList<TodayReminderInfo>>()
        byDay[todayEpochDay] = mutableListOf() // today always present

        for (reminder in dated) {
            val day = epochDayFor(reminder.reminderAt, tz)
            byDay.getOrPut(day) { mutableListOf() } += reminder
        }

        // Emit headers + rows in ascending day order
        for ((day, dayReminders) in byDay.entries.sortedBy { it.key }) {
            result += AgendaItem.DateHeader(
                epochDay = day,
                isPastDue = false,
            )
            dayReminders.forEach { result += AgendaItem.ReminderRow(it) }
        }

        return result
    }

    // ─── Date/time helpers ───────────────────────────────────────────────────

    /**
     * Epoch millis for the start of the local day containing [epochMs].
     */
    internal fun startOfDayMs(epochMs: Long, tz: TimeZone): Long {
        val dt = KtInstant.fromEpochMilliseconds(epochMs).toLocalDateTime(tz)
        return LocalDateTime(dt.year, dt.month, dt.day, 0, 0, 0, 0)
            .toInstant(tz)
            .toEpochMilliseconds()
    }

    /**
     * Returns an epoch-day key (days since 1970-01-01) for any epoch-millis
     * timestamp interpreted in [tz]. Used as a stable, sortable grouping key.
     */
    internal fun epochDayFor(epochMs: Long, tz: TimeZone): Long {
        val dt = KtInstant.fromEpochMilliseconds(epochMs).toLocalDateTime(tz)
        // Convert back to UTC midnight to get a stable day-count offset
        return LocalDateTime(dt.year, dt.month, dt.day, 0, 0, 0, 0)
            .toInstant(TimeZone.UTC)
            .toEpochMilliseconds() / MS_PER_DAY
    }

    /** Range start: 7 days before start of today. */
    private fun rangeStart(nowMs: Long): Long {
        val tz = TimeZone.currentSystemDefault()
        return startOfDayMs(nowMs, tz) - PAST_DAYS_MS
    }

    /** Range end: 30 days after start of today (end of that day). */
    private fun rangeEnd(nowMs: Long): Long {
        val tz = TimeZone.currentSystemDefault()
        val startOfToday = startOfDayMs(nowMs, tz)
        // End of the 30th future day (23:59:59.999)
        return startOfToday + FUTURE_DAYS_MS + DAY_MS - 1L
    }

    companion object {
        private const val MS_PER_DAY = 86_400_000L
        private const val DAY_MS = 86_400_000L
        private const val MINUTE_MS = 60_000L
        private const val WEEK_STOP_MS = 5_000L
        private const val PAST_DAYS_MS = 7 * DAY_MS
        private const val FUTURE_DAYS_MS = 30 * DAY_MS
    }
}

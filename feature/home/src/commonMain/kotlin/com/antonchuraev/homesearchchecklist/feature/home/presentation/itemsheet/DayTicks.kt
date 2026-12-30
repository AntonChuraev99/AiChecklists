package com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart

/**
 * The ticks of the Calendar tab ([OptimisticTicks]). `TodayViewModel` makes them, and its "My day" and the week of
 * `CalendarViewModel` draw them. The two pages read the database apart, so a tick stands until every page that is
 * being read shows it. Main thread only.
 */
class DayTicks {

    private val pages = LinkedHashSet<(key: String, checked: Boolean) -> Boolean>()
    private val _changes = MutableStateFlow(0)

    /** A new value = draw again. */
    internal val changes: StateFlow<Int> = _changes

    internal val ticks = OptimisticTicks(
        isStored = { key, checked -> pages.all { page -> page(key, checked) } },
        redraw = { _changes.value++ },
    )

    /** Which day of a repeating task was ticked, by key. */
    internal val dueAt = HashMap<String, Long>()

    /** While [flow] is collected, a tick waits for [isStored] of its page too. */
    internal fun <T> readBy(flow: Flow<T>, isStored: (key: String, checked: Boolean) -> Boolean): Flow<T> =
        flow.onStart { pages += isStored }.onCompletion { pages -= isStored }
}

internal fun tickKey(fillId: Long?, itemId: String?): String = "$fillId/$itemId"

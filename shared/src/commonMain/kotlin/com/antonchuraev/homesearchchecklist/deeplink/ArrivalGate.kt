package com.antonchuraev.homesearchchecklist.deeplink

import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * One handler at a time for a process-wide holder of arrivals (a link, a list to open).
 *
 * The holder is one per process, its collectors live in the composition of EVERY Activity instance, the
 * stopped ones included, so without a gate N instances handle one arrival N times.
 */
class ArrivalGate {
    private val turn = Mutex()

    /**
     * Hands every value of [pending] to [handle]. Never returns.
     *
     * [handle] takes the value out of [pending] once it is done. A cancelled [handle] leaves it there, and
     * whoever waits next picks it up.
     *
     * @param awaitVisible suspends while this handler's screen is not visible: what it says must be seen.
     */
    suspend fun <T : Any> handleEach(
        pending: StateFlow<T?>,
        awaitVisible: suspend () -> Unit,
        handle: suspend (T) -> Unit,
    ) {
        pending.filterNotNull().collect { arrival ->
            awaitVisible()
            // Released on cancellation too. Whoever waited here looks again: the arrival may be over by now.
            turn.withLock { if (pending.value == arrival) handle(arrival) }
        }
    }
}

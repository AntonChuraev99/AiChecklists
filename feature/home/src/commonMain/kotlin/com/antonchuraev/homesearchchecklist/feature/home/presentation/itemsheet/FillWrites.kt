package com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The one queue of the writes that read a whole fill and put it back whole: two at once would each keep only their
 * own change. First come, first served, for every screen of the process.
 *
 * Read the fill INSIDE [inTurn], never before it. Not reentrant: a block must not call it again, and must not wait
 * for the user.
 */
internal object FillWrites {
    private val queue = Mutex()

    suspend fun <T> inTurn(block: suspend () -> T): T = queue.withLock { block() }
}

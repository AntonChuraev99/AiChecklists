package com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class OptimisticTicksTest {

    /** The ticks of the Calendar tab outlive its screen: a tick left there would hide the task until a restart. */
    @Test
    fun aScreenClosedRightAfterTheWrite_leavesNoTickBehind() = runTest {
        val screen = CoroutineScope(StandardTestDispatcher(testScheduler) + Job())
        // The database has not shown the tick yet.
        val ticks = OptimisticTicks(isStored = { _, _ -> false }, redraw = {})

        ticks.set(screen, key = "1/a", checked = true, atMillis = 0L, onFailure = {}) {}
        runCurrent()
        assertEquals(true, ticks.shownAs("1/a"), "the tick stands while the screen waits for the database")

        screen.cancel()
        runCurrent()

        assertNull(ticks.shownAs("1/a"))
    }
}

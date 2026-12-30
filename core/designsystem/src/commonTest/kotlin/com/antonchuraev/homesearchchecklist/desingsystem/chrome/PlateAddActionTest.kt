package com.antonchuraev.homesearchchecklist.desingsystem.chrome

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Which screen's "Add task" the plate runs while two screens overlap in a transition. */
class PlateAddActionTest {

    private val state = BottomChromeOverrideState()
    private val ran = mutableListOf<String>()

    private fun screen(name: String) = state.registerAddAction { ran += name }

    @Test
    fun nothingRegistered_noAction() = assertNull(state.addAction)

    @Test
    fun theNewestScreenWins_andTheOldOneReturnsWhenItLeaves() {
        screen("old")
        val new = screen("new")
        state.addAction?.invoke()
        new.remove()
        state.addAction?.invoke()
        assertEquals(listOf("new", "old"), ran)
    }

    @Test
    fun theOldScreenLeavingLate_doesNotTakeTheNewOnesAction() {
        val old = screen("old")
        screen("new")
        old.remove()
        old.remove()
        state.addAction?.invoke()
        assertEquals(listOf("new"), ran)
    }
}

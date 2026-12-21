package com.antonchuraev.homesearchchecklist.widget.desk

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

/**
 * One tap on a desk launcher widget that opens a screen: opened exactly once, and only when the app shell
 * is up. Main thread only.
 *
 * - The launch intent outlives its tap: a recreated activity (rotation) and a task brought back from Recents
 *   get the same intent again, so a restored activity trusts only what [toSave] put aside, and a launch from
 *   Recents opens nothing.
 * - Before the shell is up (splash, onboarding) the stack is about to be replaced, so the tap waits. It waits
 *   through a rotation too. A second tap meanwhile replaces the first.
 */
internal class DeskWidgetTap {

    private val pending = MutableStateFlow<DeskWidgetIntents.Destination?>(null)

    /**
     * @param restored the activity has a saved state; [saved] is what [toSave] left in it.
     * @param fromHistory the launch came from Recents, not from a tap.
     */
    fun onCreate(tapped: DeskWidgetIntents.Destination?, restored: Boolean, saved: String?, fromHistory: Boolean) {
        pending.value = when {
            restored -> DeskWidgetIntents.Destination.entries.firstOrNull { it.name == saved }
            fromHistory -> null
            else -> tapped
        }
    }

    fun onNewIntent(tapped: DeskWidgetIntents.Destination?) {
        if (tapped != null) pending.value = tapped
    }

    /** The tap that still waits, for the saved instance state. */
    fun toSave(): String? = pending.value?.name

    /** Opens every tap once, after [awaitAppShell]. Never returns. */
    suspend fun openEach(awaitAppShell: suspend () -> Unit, open: (DeskWidgetIntents.Destination) -> Unit): Nothing {
        while (true) {
            pending.first { it != null }
            awaitAppShell()
            val destination = pending.value ?: continue
            pending.value = null
            open(destination)
        }
    }
}

package com.antonchuraev.homesearchchecklist.widget.desk

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

/**
 * One tap on a launcher widget that opens a screen or a list: opened exactly once, and only when the app shell
 * is up. Main thread only.
 *
 * - The launch intent outlives its tap: a recreated activity (rotation) and a task brought back from Recents
 *   get the same intent again, so a restored activity trusts only what [toSave] put aside, and a launch from
 *   Recents opens nothing.
 * - Before the shell is up (splash, onboarding) the stack is about to be replaced, so the tap waits. It waits
 *   through a rotation too. A second tap meanwhile replaces the first.
 */
internal class DeskWidgetTap {

    private sealed interface Tap {
        data class Screen(val destination: DeskWidgetIntents.Destination) : Tap
        data class Checklist(val id: Long) : Tap
    }

    private val pending = MutableStateFlow<Tap?>(null)

    /**
     * @param restored the activity has a saved state; [saved] is what [toSave] left in it.
     * @param fromHistory the launch came from Recents, not from a tap.
     * @param checklistId the tapped list, when it was a list.
     */
    fun onCreate(tapped: DeskWidgetIntents.Destination?, restored: Boolean, saved: String?, fromHistory: Boolean, checklistId: Long? = null) {
        pending.value = when {
            restored -> restore(saved)
            fromHistory -> null
            else -> tapOf(tapped, checklistId)
        }
    }

    fun onNewIntent(tapped: DeskWidgetIntents.Destination?, checklistId: Long? = null) {
        tapOf(tapped, checklistId)?.let { pending.value = it }
    }

    /** The tap that still waits, for the saved instance state. */
    fun toSave(): String? = when (val tap = pending.value) {
        is Tap.Screen -> tap.destination.name
        is Tap.Checklist -> CHECKLIST_PREFIX + tap.id
        null -> null
    }

    private fun restore(saved: String?): Tap? =
        tapOf(DeskWidgetIntents.Destination.entries.firstOrNull { it.name == saved }, saved?.substringAfter(CHECKLIST_PREFIX, "")?.toLongOrNull())

    private fun tapOf(destination: DeskWidgetIntents.Destination?, checklistId: Long?): Tap? =
        checklistId?.let(Tap::Checklist) ?: destination?.let(Tap::Screen)

    /** Opens every tap on a screen once, after [awaitAppShell]. Never returns. */
    suspend fun openEach(awaitAppShell: suspend () -> Unit, open: (DeskWidgetIntents.Destination) -> Unit): Nothing =
        openEach(awaitAppShell, open, checklistExists = { true }, openChecklist = { error("no way to open list $it") }, onChecklistGone = {})

    /**
     * Opens every tap once, after [awaitAppShell]. Never returns.
     *
     * @param checklistExists a widget may still show a list that is deleted by now; then [onChecklistGone].
     */
    suspend fun openEach(
        awaitAppShell: suspend () -> Unit,
        open: (DeskWidgetIntents.Destination) -> Unit,
        checklistExists: suspend (Long) -> Boolean,
        openChecklist: (Long) -> Unit,
        onChecklistGone: (Long) -> Unit,
    ): Nothing {
        while (true) {
            pending.first { it != null }
            awaitAppShell()
            val tap = pending.value ?: continue
            // While this is found out the tap still waits, so a rotation right now does not lose it.
            val exists = tap !is Tap.Checklist || checklistExists(tap.id)
            if (!pending.compareAndSet(tap, null)) continue
            when (tap) {
                is Tap.Screen -> open(tap.destination)
                is Tap.Checklist -> if (exists) openChecklist(tap.id) else onChecklistGone(tap.id)
            }
        }
    }

    private companion object {
        const val CHECKLIST_PREFIX = "checklist:"
    }
}

package com.antonchuraev.homesearchchecklist.widget.desk

import com.antonchuraev.homesearchchecklist.launch.LaunchTap

/**
 * One tap on a launcher widget that opens a screen or a list: opened exactly once, and only when the app shell
 * is up (see [LaunchTap]). Main thread only.
 */
internal class DeskWidgetTap {

    private sealed interface Tap {
        data class Screen(val destination: DeskWidgetIntents.Destination) : Tap
        data class Checklist(val id: Long, val fillId: Long?) : Tap
    }

    private val tap = LaunchTap(encode = ::encoded, decode = ::restore)

    /**
     * @param restored the activity has a saved state; [saved] is what [toSave] left in it.
     * @param fromHistory the launch came from Recents, not from a tap.
     * @param checklistId the tapped list, when it was a list.
     * @param fillId the named fill of it that the widget showed.
     */
    fun onCreate(tapped: DeskWidgetIntents.Destination?, restored: Boolean, saved: String?, fromHistory: Boolean, checklistId: Long? = null, fillId: Long? = null) {
        tap.onCreate(tapOf(tapped, checklistId, fillId), restored, saved, fromHistory)
    }

    fun onNewIntent(tapped: DeskWidgetIntents.Destination?, checklistId: Long? = null, fillId: Long? = null) {
        tap.onNewIntent(tapOf(tapped, checklistId, fillId))
    }

    /** The tap that still waits, for the saved instance state. */
    fun toSave(): String? = tap.toSave()

    private fun encoded(tap: Tap): String = when (tap) {
        is Tap.Screen -> tap.destination.name
        is Tap.Checklist -> CHECKLIST_PREFIX + listOfNotNull(tap.id, tap.fillId).joinToString(":")
    }

    private fun restore(saved: String): Tap? {
        val ids = saved.substringAfter(CHECKLIST_PREFIX, "").split(":").map { it.toLongOrNull() }
        return tapOf(DeskWidgetIntents.Destination.entries.firstOrNull { it.name == saved }, ids.first(), ids.getOrNull(1))
    }

    private fun tapOf(destination: DeskWidgetIntents.Destination?, checklistId: Long?, fillId: Long?): Tap? =
        checklistId?.let { Tap.Checklist(it, fillId) } ?: destination?.let(Tap::Screen)

    /** Opens every tap on a screen once, after [awaitAppShell]. Never returns. */
    suspend fun openEach(awaitAppShell: suspend () -> Unit, open: (DeskWidgetIntents.Destination) -> Unit): Nothing =
        openEach(awaitAppShell, open, checklistExists = { true }, openChecklist = { error("no way to open list $it") }, onChecklistGone = {})

    /**
     * Opens every tap once, after [awaitAppShell]. Never returns.
     *
     * @param checklistExists a widget may still show a list that is deleted by now; then [onChecklistGone].
     * @param fillExists (fill, list) the same for the named fill of a list; then the list itself opens.
     */
    suspend fun openEach(
        awaitAppShell: suspend () -> Unit,
        open: (DeskWidgetIntents.Destination) -> Unit,
        checklistExists: suspend (Long) -> Boolean,
        openChecklist: (Long) -> Unit,
        onChecklistGone: (Long) -> Unit,
        fillExists: suspend (Long, Long) -> Boolean = { _, _ -> true },
        openFill: (Long) -> Unit = { error("no way to open fill $it") },
    ): Nothing = tap.openEach(
        awaitReady = awaitAppShell,
        prepare = { tap ->
            val exists = tap !is Tap.Checklist || checklistExists(tap.id)
            val fillId = if (tap is Tap.Checklist && exists) tap.fillId?.takeIf { fillExists(it, tap.id) } else null
            exists to fillId
        },
        open = { tap, (exists, fillId) ->
            when (tap) {
                is Tap.Screen -> open(tap.destination)
                is Tap.Checklist -> when {
                    !exists -> onChecklistGone(tap.id)
                    fillId != null -> openFill(fillId)
                    else -> openChecklist(tap.id)
                }
            }
        },
    )

    private companion object {
        const val CHECKLIST_PREFIX = "checklist:"
    }
}

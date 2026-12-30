package com.antonchuraev.homesearchchecklist.launch

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

/**
 * One tap outside the app (a launcher widget, a notification, a text from another app) that opens something in
 * it: opened exactly once, and only when the app is ready for it. Main thread only.
 *
 * - The launch intent outlives its tap: a recreated activity (rotation) and a task brought back from Recents
 *   get the same intent again, so a restored activity trusts only what [toSave] put aside, and a launch from
 *   Recents opens nothing.
 * - Before the app is ready (splash, onboarding) the stack is about to be replaced, so the tap waits. It waits
 *   through a rotation too. A second tap meanwhile replaces the first.
 */
internal class LaunchTap<T : Any>(private val encode: (T) -> String, private val decode: (String) -> T?) {

    private val pending = MutableStateFlow<T?>(null)

    /**
     * @param restored the activity has a saved state; [saved] is what [toSave] left in it.
     * @param fromHistory the launch came from Recents, not from a tap.
     */
    fun onCreate(tapped: T?, restored: Boolean, saved: String?, fromHistory: Boolean) {
        pending.value = when {
            restored -> saved?.let(decode)
            fromHistory -> null
            else -> tapped
        }
    }

    fun onNewIntent(tapped: T?) {
        if (tapped != null) pending.value = tapped
    }

    /** The tap that still waits, for the saved instance state. */
    fun toSave(): String? = pending.value?.let(encode)

    /**
     * Opens every tap once, after [awaitReady]. Never returns.
     *
     * @param prepare what has to be done or found out first. The tap still waits meanwhile, so a rotation right
     *   then does not lose it.
     */
    suspend fun <R> openEach(awaitReady: suspend () -> Unit, prepare: suspend (T) -> R, open: suspend (T, R) -> Unit): Nothing {
        while (true) {
            pending.first { it != null }
            awaitReady()
            val tap = pending.value ?: continue
            val prepared = prepare(tap)
            if (pending.compareAndSet(tap, null)) open(tap, prepared)
        }
    }

    suspend fun openEach(awaitReady: suspend () -> Unit, open: suspend (T) -> Unit): Nothing =
        openEach(awaitReady, prepare = {}, open = { tap, _ -> open(tap) })
}

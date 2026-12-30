package com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.afterTick
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/**
 * Ticks the user made that the database has not shown yet; a screen draws them over what it read. One mechanism for
 * the Inbox, the desk, "My day" with the Calendar and a project's own screen.
 *
 * A tick stands until its write ended AND the database emitted the same value: an emission that was on
 * its way when the user tapped still carries the old one. Not thread-safe, main thread only.
 *
 * @param isStored whether what the database showed last carries this state of the task. Gone counts as stored: a done
 *   task may be deleted by its list.
 * @param redraw the ticks changed; the host draws again.
 */
internal class OptimisticTicks(
    private val isStored: (key: String, checked: Boolean) -> Boolean,
    private val redraw: () -> Unit,
) {

    private class Tick(val token: Long, val checked: Boolean, val atMillis: Long, val replacesAnother: Boolean) {
        var written = false
    }

    private val ticks = LinkedHashMap<String, Tick>()
    private var lastToken = 0L

    /**
     * Shows the tick at once and writes it with [write]. A failed write takes it back before [onFailure]; a later
     * tick of the same task stands. [onWritten] is told once the tick is stored.
     */
    fun <R> set(
        scope: CoroutineScope,
        key: String,
        checked: Boolean,
        atMillis: Long,
        onFailure: suspend (Exception) -> Unit,
        onWritten: suspend (R) -> Unit = {},
        write: suspend () -> R,
    ) {
        val token = ++lastToken
        ticks[key] = Tick(token, checked, atMillis, replacesAnother = key in ticks)
        redraw()
        scope.launch {
            val result = try {
                write()
            } catch (e: CancellationException) {
                forget(key, token)
                throw e
            } catch (e: Exception) {
                forget(key, token)
                onFailure(e)
                return@launch
            }
            written(key, token)
            try {
                try {
                    onWritten(result)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    onFailure(e)
                }
                // The database may never show this very value: another device can overwrite it at once.
                delay(SETTLE_MILLIS)
            } finally {
                // Also when the screen that made the tick is gone: [DayTicks] outlives it.
                forget(key, token)
            }
        }
    }

    private fun written(key: String, token: Long) {
        val tick = ticks[key]?.takeIf { it.token == token } ?: return
        tick.written = true
        // After an earlier tick of the same task the value alone proves nothing: "off" may be from before both.
        if (!tick.replacesAnother && isStored(key, tick.checked)) {
            ticks.remove(key)
            redraw()
        }
    }

    private fun forget(key: String, token: Long) {
        if (ticks[key]?.token != token) return
        ticks.remove(key)
        redraw()
    }

    /** The database emitted: what it shows by itself needs no drawing over. The host draws after this call. */
    fun onStored() {
        ticks.entries.removeAll { (key, tick) -> tick.written && isStored(key, tick.checked) }
    }

    /** The state the screen has to show; null = what the database says. */
    fun shownAs(key: String): Boolean? = ticks[key]?.checked

    /** The same tick is still being written: the second half of a double tap. */
    fun isWriting(key: String, checked: Boolean): Boolean = ticks[key]?.let { !it.written && it.checked == checked } == true

    fun over(key: String, item: ChecklistFillItem): ChecklistFillItem {
        val tick = ticks[key]?.takeIf { it.checked != item.checked } ?: return item
        return item.afterTick(tick.checked, tick.atMillis)
    }

    val keys: Set<String> get() = ticks.keys

    private companion object {
        const val SETTLE_MILLIS = 5_000L
    }
}

package com.antonchuraev.homesearchchecklist.widget.desk

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import kotlinx.coroutines.CancellationException

/**
 * A tick made on the launcher, waiting to be reported (FEATURE_SPEC §10.2).
 *
 * Why deferred and not sent from `ToggleItemActivity`: that activity is translucent and finishes in the
 * same frame, so the process is usually cached right after the tick. An Amplitude event still in the
 * SDK's in-memory queue at that point is lost, and a process woken only for this would also mint an
 * empty session (`docs/todos/2026-07-29-amplitude-no-init-in-background-processes.md`). So the tick is
 * written to disk next to the widget config and reported from the next real foreground
 * (`MainActivity.onResume`), with its original time in [occurredAtMillis].
 *
 * @property surfaceKind which launcher widget ticked: a desk kind name, or [SURFACE_KIND_CHECKLIST_WIDGET]
 *   for the classic checklist widget.
 */
data class PendingWidgetTick(
    val checked: Boolean,
    val surfaceKind: String,
    val checklistId: Long,
    val occurredAtMillis: Long,
)

/** The disk the queue lives on. One string, lines in tick order; [drain] reads and clears in one write. */
interface PendingWidgetTickStorage {
    suspend fun append(line: String)
    suspend fun drain(): List<String>
}

object PendingWidgetTickCodec {
    private const val VERSION = "t1"
    private const val SEP = "|"

    /** The queue keeps at most this many ticks; the oldest go first. A month of heavy use fits. */
    const val MAX_QUEUED = 200

    fun encode(tick: PendingWidgetTick): String = listOf(
        VERSION,
        if (tick.checked) "1" else "0",
        tick.surfaceKind.replace(SEP, "_").replace("\n", "_"),
        tick.checklistId.toString(),
        tick.occurredAtMillis.toString(),
    ).joinToString(SEP)

    fun decode(line: String): PendingWidgetTick? {
        val parts = line.split(SEP)
        if (parts.size != 5 || parts[0] != VERSION) return null
        val checked = when (parts[1]) {
            "1" -> true
            "0" -> false
            else -> return null
        }
        return PendingWidgetTick(
            checked = checked,
            surfaceKind = parts[2].takeIf { it.isNotEmpty() } ?: return null,
            checklistId = parts[3].toLongOrNull() ?: return null,
            occurredAtMillis = parts[4].toLongOrNull() ?: return null,
        )
    }

    /** [existing] with [line] appended, trimmed to the newest [cap] lines. */
    fun appendCapped(existing: String?, line: String, cap: Int = MAX_QUEUED): String {
        val lines = existing.orEmpty().lineSequence().filter { it.isNotBlank() }.toMutableList()
        lines += line
        return lines.takeLast(cap.coerceAtLeast(1)).joinToString("\n")
    }

    fun split(stored: String?): List<String> = stored.orEmpty().lines().filter { it.isNotBlank() }
}

/** `surface` value of a launcher tick on `item_checked` / `item_unchecked`. */
const val SURFACE_WIDGET = com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents.Widget.SURFACE_WIDGET

/** [PendingWidgetTick.surfaceKind] of the classic (pre-desk) checklist widget. */
const val SURFACE_KIND_CHECKLIST_WIDGET = "checklist_widget"

/** Param: when the tick happened on the launcher (epoch ms) — the event itself is sent later. */
const val PARAM_OCCURRED_AT = com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents.Widget.PARAM_OCCURRED_AT

/**
 * Reports queued launcher ticks as the existing `item_checked` / `item_unchecked` events with
 * `surface = widget` and the widget kind (FEATURE_SPEC §12: ticks reuse the item events, one series).
 */
class PendingWidgetTickFlusher(
    private val storage: PendingWidgetTickStorage,
    private val tracker: AnalyticsTracker,
    private val logger: AppLogger?,
) {
    /** @return how many ticks were reported. */
    suspend fun flush(): Int {
        val lines = runCatching { storage.drain() }.getOrElse { e ->
            if (e is CancellationException) throw e
            logger?.error(TAG, "pending tick drain failed: ${e.message}", e)
            return 0
        }
        var sent = 0
        lines.forEach { line ->
            val tick = PendingWidgetTickCodec.decode(line)
            if (tick == null) {
                logger?.warning(TAG, "pending tick dropped, unreadable: $line")
                return@forEach
            }
            runCatching {
                tracker.event(
                    if (tick.checked) AnalyticsEvents.Item.CHECKED else AnalyticsEvents.Item.UNCHECKED,
                    mapOf(
                        AnalyticsEvents.Desk.PARAM_SURFACE to SURFACE_WIDGET,
                        AnalyticsEvents.Desk.PARAM_KIND to tick.surfaceKind,
                        AnalyticsParams.CHECKLIST_ID to tick.checklistId.toString(),
                        PARAM_OCCURRED_AT to tick.occurredAtMillis,
                    ),
                )
                sent++
            }.onFailure { e ->
                if (e is CancellationException) throw e
                logger?.error(TAG, "pending tick report failed: ${e.message}", e)
            }
        }
        return sent
    }

    private companion object {
        const val TAG = "Widget"
    }
}

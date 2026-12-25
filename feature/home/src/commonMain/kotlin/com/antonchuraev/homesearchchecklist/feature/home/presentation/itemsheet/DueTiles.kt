package com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet

import androidx.compose.runtime.Immutable
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.ItemCreateReminderPreset
import com.antonchuraev.homesearchchecklist.feature.home.presentation.create.computePresetReminderAt
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

internal enum class DueTileId { TODAY, TONIGHT, TOMORROW, PICK }

/**
 * One due tile of the item sheet.
 *
 * @property atMillis what a tap sets; for [DueTileId.PICK] the task's own date, or null when it has none
 *   of its own to show.
 */
@Immutable
internal data class DueTile(val id: DueTileId, val atMillis: Long?, val selected: Boolean)

/**
 * The tiles offered for [item] at [now]. A time already gone today is not offered, so a tap never sets a
 * date in the past. The times are the capture dock's own presets.
 *
 * Today and Tomorrow show the task's own time when it is due that day, so exactly one tile is chosen for
 * a date ahead. A repeating task has no tiles: one tap must not drop its series.
 */
internal fun dueTiles(item: ChecklistFillItem, now: Instant, timeZone: TimeZone): List<DueTile> {
    if (item.repeatRule != null) return emptyList()
    val nowMillis = now.toEpochMilliseconds()
    val today = now.toLocalDateTime(timeZone).date
    val tomorrow = today.plus(1, DateTimeUnit.DAY)
    fun dayOf(millis: Long) = Instant.fromEpochMilliseconds(millis).toLocalDateTime(timeZone).date

    val due = item.reminderAt?.takeIf { it > nowMillis && !item.checked }
    val tonight = computePresetReminderAt(ItemCreateReminderPreset.TONIGHT, now, timeZone).takeIf { dayOf(it) == today }
    val soon = roundUpToQuarter(computePresetReminderAt(ItemCreateReminderPreset.ONE_HOUR, now, timeZone))
        .takeIf { dayOf(it) == today && (tonight == null || it < tonight) }
    val dueToday = due?.takeIf { dayOf(it) == today && it != tonight }
    val dueTomorrow = due?.takeIf { dayOf(it) == tomorrow }
    val dueLater = due?.takeIf { dayOf(it) > tomorrow }

    return buildList {
        (dueToday ?: soon)?.let { add(DueTile(DueTileId.TODAY, it, selected = dueToday != null)) }
        tonight?.let { add(DueTile(DueTileId.TONIGHT, it, selected = due == it)) }
        add(
            DueTile(
                DueTileId.TOMORROW,
                dueTomorrow ?: computePresetReminderAt(ItemCreateReminderPreset.TOMORROW_MORNING, now, timeZone),
                selected = dueTomorrow != null,
            ),
        )
        add(DueTile(DueTileId.PICK, dueLater, selected = dueLater != null))
    }
}

private fun roundUpToQuarter(millis: Long): Long = (millis + QUARTER_MILLIS - 1) / QUARTER_MILLIS * QUARTER_MILLIS

private const val QUARTER_MILLIS = 15 * 60_000L

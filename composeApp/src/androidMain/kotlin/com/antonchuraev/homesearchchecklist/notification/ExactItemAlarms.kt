package com.antonchuraev.homesearchchecklist.notification

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Which items' alarms are set as exact ones. Android does not tell an app how its own alarm was set, so
 * [ReminderScheduler], the only one to set them, notes it here.
 *
 * Kept in memory only, and that is enough: every start of the process sets all of them anew ([rescheduleAllReminders]),
 * and taking the permission away kills the process together with its exact alarms.
 */
object ExactItemAlarms {

    data class Slot(val fillId: Long, val itemId: String, val repeat: Boolean)

    private val alarms = MutableStateFlow(emptyMap<Slot, Long>())

    /** When each of them rings. */
    val current: StateFlow<Map<Slot, Long>> = alarms.asStateFlow()

    internal fun set(fillId: Long, itemId: String, repeat: Boolean, atMillis: Long) =
        alarms.update { it + (Slot(fillId, itemId, repeat) to atMillis) }

    /** The alarm is cancelled, or set as an inexact one. */
    internal fun remove(fillId: Long, itemId: String, repeat: Boolean) =
        alarms.update { it - Slot(fillId, itemId, repeat) }

}

internal fun Map<ExactItemAlarms.Slot, Long>.rings(itemId: String, atMillis: Long): Boolean =
    any { (slot, at) -> slot.itemId == itemId && at == atMillis }

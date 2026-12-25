package com.antonchuraev.homesearchchecklist.core.datastore.api

import kotlinx.coroutines.flow.Flow

/**
 * The morning summary: one notification a day with the tasks of the day, at a time the user chose.
 * Device-local. Off until the user turns it on; while on, it replaces the weekly digest.
 */
interface MorningSummaryRepository {

    /** False where nothing can deliver it (web, iOS): do not offer the setting there. */
    val isSupported: Boolean

    /** Minutes from local midnight (480 = 8:00), or null while it is off. Never throws: unreadable = off. */
    val timeMinutes: Flow<Int?>

    /** The last chosen time, kept while the summary is off; [DEFAULT_TIME_MINUTES] before any choice. */
    val chosenTimeMinutes: Flow<Int>

    /**
     * Saves the time, or turns the summary off with null, and sets its alarm anew. Throws when the write fails.
     * Does not ask for the notification permission: the caller does that first.
     */
    suspend fun setTimeMinutes(minutes: Int?)

    /** When [setTimeMinutes] was last called (epoch millis), 0 if never. */
    suspend fun changedAtMillis(): Long

    companion object {
        const val DEFAULT_TIME_MINUTES = 8 * 60
    }
}

/** The platform's alarm behind [MorningSummaryRepository]. Not bound = the platform has none. */
fun interface MorningSummaryAlarm {
    /** Reads the setting and sets or cancels the alarm. Safe to repeat. */
    suspend fun rearm()
}

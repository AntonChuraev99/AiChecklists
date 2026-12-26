package com.antonchuraev.homesearchchecklist.core.datastore.api

/** The two lines of a morning summary notification, in the app's language. */
data class MorningSummaryMessage(val title: String, val body: String)

/**
 * Writes the morning summary for one task, with the same code and the same words as the real notification.
 * For a screen that shows what will come. Bound where [MorningSummaryAlarm] is: Android only.
 */
fun interface MorningSummarySample {
    /** @param dueAtMillis the task's time (epoch millis, only the time of day is shown), null when it has none. */
    suspend fun of(task: String, dueAtMillis: Long?): MorningSummaryMessage
}

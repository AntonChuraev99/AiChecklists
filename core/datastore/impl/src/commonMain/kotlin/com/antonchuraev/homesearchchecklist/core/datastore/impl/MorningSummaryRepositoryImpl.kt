package com.antonchuraev.homesearchchecklist.core.datastore.impl

import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.core.datastore.api.MorningSummaryAlarm
import com.antonchuraev.homesearchchecklist.core.datastore.api.MorningSummaryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlin.time.Clock

private const val TAG = "MorningSummaryPrefs"

/** On at m minutes = m; off with m remembered = -1 - m. One key, so a reader never sees half of a change. */
private const val KEY_TIME = "morning_summary_time"
private const val KEY_CHANGED_AT = "morning_summary_changed_at"

private const val OFF_BY_DEFAULT = -1 - MorningSummaryRepository.DEFAULT_TIME_MINUTES
private const val LAST_MINUTE = 24 * 60 - 1

/**
 * @param alarm looked up on use, not on creation: the Android alarm itself reads this repository.
 */
class MorningSummaryRepositoryImpl(
    private val dataStore: AppDatastore,
    private val logger: AppLogger,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val alarm: () -> MorningSummaryAlarm?,
) : MorningSummaryRepository {

    override val isSupported: Boolean get() = alarm() != null

    private val stored: Flow<Int> = dataStore.observeInt(KEY_TIME, OFF_BY_DEFAULT)
        .catch { e ->
            logger.error(TAG, "setting unreadable, treated as off: ${e.message}", e)
            emit(OFF_BY_DEFAULT)
        }
        .distinctUntilChanged()

    override val timeMinutes: Flow<Int?> = stored.map { value -> value.takeIf { it >= 0 }?.coerceAtMost(LAST_MINUTE) }

    override val chosenTimeMinutes: Flow<Int> =
        stored.map { value -> (if (value >= 0) value else -1 - value).coerceAtMost(LAST_MINUTE) }.distinctUntilChanged()

    override suspend fun setTimeMinutes(minutes: Int?) {
        require(minutes == null || minutes in 0..LAST_MINUTE) { "not a time of day: $minutes" }
        dataStore.saveLong(KEY_CHANGED_AT, now())
        dataStore.saveInt(KEY_TIME, minutes ?: (-1 - chosenTimeMinutes.first()))
        runCatching { alarm()?.rearm() }.onFailure { e ->
            if (e is CancellationException) throw e
            // The setting is saved; every process start sets the alarm from it again.
            logger.error(TAG, "alarm not set after a change: ${e.message}", e)
        }
    }

    override suspend fun changedAtMillis(): Long = runCatching { dataStore.observeLong(KEY_CHANGED_AT, 0L).first() }
        .getOrElse { e ->
            if (e is CancellationException) throw e
            logger.error(TAG, "time of the last change unreadable: ${e.message}", e)
            0L
        }
}

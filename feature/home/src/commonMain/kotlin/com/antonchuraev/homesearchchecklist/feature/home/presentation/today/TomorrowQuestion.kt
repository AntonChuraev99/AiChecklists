package com.antonchuraev.homesearchchecklist.feature.home.presentation.today

import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsParams
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsTracker
import com.antonchuraev.homesearchchecklist.core.common.api.AppLogger
import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone

/** The row on the "everything is done" card of My day. */
sealed interface TomorrowRow {
    /** "What about tomorrow?" */
    data object Ask : TomorrowRow

    /** "Tomorrow: 2 tasks": says, does not ask. */
    data class Added(val count: Int) : TomorrowRow
}

/**
 * "What about tomorrow?" once the last task of the day is done (SPEC onboarding-best-2026-12-26, section 8). Asked once
 * a day: it stays for the visit it was asked in, and after that the day has had its question, answered or not.
 */
internal class TomorrowQuestion(
    private val scope: CoroutineScope,
    private val datastore: AppDatastore?,
    private val analytics: AnalyticsTracker,
    private val logger: AppLogger,
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {
    private data class Asked(val day: Long = NO_DAY, val visit: Boolean = false)

    private val here = MutableStateFlow(Asked())

    /** @param busy another question is on screen: this one waits for it. */
    fun row(myDay: Flow<MyDayState>, evening: Flow<EveningState>, busy: Flow<Boolean>): Flow<TomorrowRow?> =
        combine(myDay, evening, busy, storedDay(), here) { content, end, waits, stored, asked ->
            if (content !is MyDayState.Content || !content.allDone) return@combine null
            if (content.tomorrow.isNotEmpty()) return@combine TomorrowRow.Added(content.tomorrow.size)
            val day = epochDayAt(content.nowMillis, zone())
            // What is left from yesterday has a card of its own above.
            val quiet = !waits && end.loaded && end.leftCount == 0
            val due = if (asked.day == day) asked.visit else stored != day
            TomorrowRow.Ask.takeIf { quiet && due }
        }

    fun onShown(nowMillis: Long) {
        val day = epochDayAt(nowMillis, zone())
        if (here.value.day == day) return
        here.value = Asked(day, visit = true)
        analytics.event(AnalyticsEvents.CaptureQuestion.SHOWN, PARAMS)
        scope.launch {
            try {
                datastore?.saveLong(PREF_TOMORROW_DAY, day)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.error(TAG, "the asked day was not stored: ${e.message}", e)
            }
        }
    }

    fun onAnswered() = analytics.event(AnalyticsEvents.CaptureQuestion.ANSWERED, PARAMS + (AnalyticsEvents.CaptureQuestion.PARAM_ANSWER to "add"))

    /** The page was left: not again today. */
    fun onLeft() {
        here.value = here.value.copy(visit = false)
    }

    private fun storedDay(): Flow<Long> = datastore?.let { store ->
        askedDay(store).catch { e ->
            logger.error(TAG, "the asked day was not read: ${e.message}", e)
            emit(NO_DAY)
        }
    } ?: flowOf(NO_DAY)

    companion object {
        private const val TAG = "TomorrowQuestion"
        private const val NO_DAY = -1L
        private const val PREF_TOMORROW_DAY = "tomorrow_question_day"
        private val PARAMS = mapOf(
            AnalyticsParams.KIND to AnalyticsEvents.CaptureQuestion.KIND_TOMORROW,
            AnalyticsParams.SURFACE to AnalyticsEvents.CaptureQuestion.SURFACE_MY_DAY,
        )

        /** The local day the question was last asked on. */
        fun askedDay(datastore: AppDatastore): Flow<Long> = datastore.observeLong(PREF_TOMORROW_DAY, NO_DAY)
    }
}

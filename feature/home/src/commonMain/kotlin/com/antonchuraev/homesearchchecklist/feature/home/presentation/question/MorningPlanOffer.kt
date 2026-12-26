package com.antonchuraev.homesearchchecklist.feature.home.presentation.question

import com.antonchuraev.homesearchchecklist.core.datastore.api.AppDatastore
import com.antonchuraev.homesearchchecklist.core.datastore.api.MorningSummaryRepository
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

/** Fewer tasks tomorrow than this do not need a plan. */
internal const val PLAN_MIN_TASKS = 2

/**
 * When "Send your plan at 8:00?" is worth asking, and what is remembered of it (SPEC onboarding-best-2026-12-26,
 * section 8): once per install, for whoever has not decided about the morning plan yet.
 *
 * @param allowed a notification would be seen, and nothing else is being asked right now.
 */
class MorningPlanOffer(
    private val summary: MorningSummaryRepository,
    private val repository: ChecklistRepository,
    private val datastore: AppDatastore,
    private val allowed: () -> Boolean,
    private val now: () -> Instant = { Clock.System.now() },
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {
    internal val isOn: Flow<Boolean> = summary.timeMinutes.map { it != null }

    /** The time to offer, or null: do not ask. */
    internal suspend fun dueMinutes(): Int? {
        val open = summary.isSupported && allowed() &&
            datastore.observeInt(PREF_PLAN_QUESTION, 0).first() == 0 &&
            // Whoever has had it on has decided already.
            summary.timeMinutes.first() == null && summary.changedAtMillis() == 0L &&
            tasksTomorrow() >= PLAN_MIN_TASKS
        return if (open) summary.chosenTimeMinutes.first() else null
    }

    internal suspend fun turnOn(minutes: Int) = summary.setTimeMinutes(minutes)

    /** A refusal is never taken back by a plain "asked". */
    internal suspend fun remember(declined: Boolean) {
        if (declined || datastore.observeInt(PREF_PLAN_QUESTION, 0).first() == 0) {
            datastore.saveInt(PREF_PLAN_QUESTION, if (declined) PLAN_DECLINED else PLAN_ASKED)
        }
    }

    private suspend fun tasksTomorrow(): Int {
        val tomorrow = now().toLocalDateTime(zone()).date.plus(1, DateTimeUnit.DAY)
        val from = tomorrow.atStartOfDayIn(zone()).toEpochMilliseconds()
        val until = tomorrow.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone()).toEpochMilliseconds()
        return repository.observeRemindersInRange(from, until - 1).first()
            .count { it is TodayReminderInfo.ItemLevel && !it.isDone && !it.isFolder }
    }

    companion object {
        /** 0 = never asked. */
        internal const val PREF_PLAN_QUESTION = "morning_plan_question"
        private const val PLAN_ASKED = 1
        private const val PLAN_DECLINED = 2

        /** "No need" was said: nobody offers the plan again by itself. */
        internal fun declined(datastore: AppDatastore): Flow<Boolean> =
            datastore.observeInt(PREF_PLAN_QUESTION, 0).map { it == PLAN_DECLINED }
    }
}

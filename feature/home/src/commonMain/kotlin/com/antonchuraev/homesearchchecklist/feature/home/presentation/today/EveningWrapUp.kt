package com.antonchuraev.homesearchchecklist.feature.home.presentation.today

import androidx.compose.runtime.Immutable
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** The evening starts at 18:00 local time, the same hour the capture dock's "Tonight" means. */
internal const val EVENING_START_HOUR = 18

/** What happens to one task left from the day. */
enum class EveningChoice { Tomorrow, Someday, Drop }

/** One row of "Move what's left". */
@Immutable
data class EveningTask(val info: TodayReminderInfo.ItemLevel, val choice: EveningChoice = EveningChoice.Tomorrow) {
    val id: String get() = info.itemId
}

/** The end of the day on "My day": the card, the "Move what's left" screen and "Good night". */
@Immutable
data class EveningState(
    /** Tasks the card offers to move; 0 = no card. */
    val leftCount: Int = 0,
    /** Non-null while "Move what's left" is open. */
    val wrapUp: WrapUpState? = null,
    /** Non-null while "Good night" is open. */
    val night: NightState? = null,
    /** False = not read yet: [leftCount] says nothing. */
    val loaded: Boolean = false,
)

@Immutable
data class WrapUpState(val tasks: List<EveningTask>, val saving: Boolean = false, val failed: Boolean = false)

/**
 * @property tomorrow the first timed task of tomorrow.
 * @property asksSummary the switch is offered while [summary] is off. False on a day that has had its question about
 *   tomorrow, and after "No need": the night only tells then.
 */
@Immutable
data class NightState(
    val doneToday: Int = 0,
    val tomorrow: TomorrowStart? = null,
    val moved: Int = 0,
    val dropped: Int = 0,
    val undo: NightUndo = NightUndo.None,
    val summary: NightSummary? = null,
    val asksSummary: Boolean = true,
)

/** [Available] while the choices just applied can be taken back. */
enum class NightUndo { None, Available, Running, Undone, Failed }

@Immutable
data class TomorrowStart(val at: Long, val title: String)

/** The morning summary switch; null in [NightState] where the platform cannot deliver it. */
@Immutable
data class NightSummary(val enabled: Boolean, val timeMinutes: Int, val problem: NightSummaryProblem? = null)

enum class NightSummaryProblem { PermissionDenied, SaveFailed }

internal fun epochDayAt(millis: Long, zone: TimeZone): Long =
    Instant.fromEpochMilliseconds(millis).toLocalDateTime(zone).date.toEpochDays()

/** The evening of the local day is on, and it was not closed with "Done for today" yet. */
internal fun eveningOpen(nowMillis: Long, closedDay: Long, zone: TimeZone): Boolean {
    val now = Instant.fromEpochMilliseconds(nowMillis).toLocalDateTime(zone)
    return now.hour >= EVENING_START_HOUR && now.date.toEpochDays() != closedDay
}

/** Yesterday's leftovers first, each task once, with the choices the user already made. */
internal fun eveningTasks(
    stayed: List<TodayReminderInfo.ItemLevel>,
    leftToday: List<TodayReminderInfo.ItemLevel>,
    choices: Map<String, EveningChoice>,
): List<EveningTask> = (stayed + leftToday)
    .distinctBy { it.itemId }
    .map { EveningTask(it, choices[it.itemId] ?: EveningChoice.Tomorrow) }

/** The first task of a day by time; reminders of whole lists, folders and done tasks do not start it. */
internal fun firstTaskOf(infos: List<TodayReminderInfo>): TomorrowStart? = infos
    .filterIsInstance<TodayReminderInfo.ItemLevel>()
    .filter { !it.isDone && !it.isFolder }
    .minByOrNull { it.reminderAt }
    ?.let { TomorrowStart(it.reminderAt, it.itemText) }

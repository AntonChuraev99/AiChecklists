package com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui

import aichecklists.core.designsystem.generated.resources.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDayMark
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskDensity
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskHeroDay
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskMarkState
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskProjectSummary
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskReminder
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileContent
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileData
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTileKind
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskTodayRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskWeekAgendaRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.DeskWeekDay
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.jetbrains.compose.resources.stringResource

/**
 * What the gallery draws for a widget the desk does not have yet: made-up content on the real tiles, at a
 * mid-morning clock of its own, so the picture is the same at any hour.
 */
@Stable
internal class DeskSamples(private val data: Map<DeskTileKind, DeskTileData>, val env: DeskTileEnv) {
    fun content(kind: DeskTileKind): DeskTileContent = DeskTileContent.Ready(data.getValue(kind))
}

@Composable
internal fun rememberDeskSamples(timeZone: TimeZone, today: Long): DeskSamples {
    val call = stringResource(Res.string.desk_sample_call)
    val report = stringResource(Res.string.desk_sample_report)
    val cleaning = stringResource(Res.string.desk_sample_cleaning)
    val groceries = stringResource(Res.string.desk_sample_groceries)
    val food = listOf(
        stringResource(Res.string.desk_sample_oil),
        stringResource(Res.string.desk_sample_eggs),
        stringResource(Res.string.desk_sample_bread),
    )
    val packing = stringResource(Res.string.desk_sample_packing)
    val charger = stringResource(Res.string.desk_sample_charger)
    val garden = stringResource(Res.string.desk_sample_garden)
    val move = stringResource(Res.string.desk_sample_move)
    val wedding = stringResource(Res.string.desk_sample_wedding)
    return remember(timeZone, today, call, report, cleaning, groceries, food, packing, charger, garden, move, wedding) {
        fun at(day: Int, hour: Int, minute: Int = 0) =
            LocalDateTime(LocalDate.fromEpochDays(today + day), LocalTime(hour, minute)).toInstant(timeZone).toEpochMilliseconds()

        fun task(text: String, dueAt: Long, list: String, listId: Long) =
            DeskTask(ChecklistFillItem(text = text, checked = false).withReminderAt(dueAt), checklistId = listId, listTitle = list)

        val callTask = task(call, at(0, 10, 30), move, MOVE)
        val reportTask = task(report, at(0, 14), garden, GARDEN)
        val cleaningTask = task(cleaning, at(0, 18), move, MOVE)
        val rows = listOf(DeskTodayRow(reportTask, overdue = false), DeskTodayRow(cleaningTask, overdue = false))
        val counts = listOf(3, 2, 1, 0, 2, 1, 0)
        DeskSamples(
            data = mapOf(
                DeskTileKind.Today to DeskTileData.Today(
                    heroDay = DeskHeroDay.Today,
                    done = 3,
                    total = 5,
                    rows = rows,
                    overflowCount = 0,
                    recentlyDone = null,
                    showFirstRunHint = false,
                    candidateRows = rows,
                    dayMarks = listOf(
                        DeskDayMark(at(0, 7, 30), DeskMarkState.Done),
                        DeskDayMark(at(0, 8, 30), DeskMarkState.Done),
                        DeskDayMark(at(0, 9, 20), DeskMarkState.Done),
                        DeskDayMark(at(0, 14), DeskMarkState.Open),
                        DeskDayMark(at(0, 18), DeskMarkState.Open),
                    ),
                    leftCount = 2,
                ),
                DeskTileKind.NextReminder to DeskTileData.NextReminder(
                    DeskReminder(callTask, at(0, 10, 30), repeatRule = null, dueToday = true, missed = false),
                ),
                DeskTileKind.Checklist to DeskTileData.Checklist(
                    checklistId = GROCERIES,
                    title = groceries,
                    fillName = null,
                    done = 6,
                    total = 9,
                    uncheckedRows = food.map { ChecklistFillItem(text = it, checked = false) },
                    isExample = false,
                    fillId = 1L,
                ),
                DeskTileKind.Progress to DeskTileData.Progress(PACKING, packing, fillName = null, done = 12, total = 20, nextItem = ChecklistFillItem(text = charger, checked = false)),
                DeskTileKind.WeekAhead to DeskTileData.WeekAhead(
                    days = counts.mapIndexed { i, n -> DeskWeekDay(today + i, isToday = i == 0, dots = n, count = n) },
                    agenda = listOf(reportTask, cleaningTask).map { DeskWeekAgendaRow(it, today, it.dueAtMillis ?: at(0, 14)) },
                    agendaOverflowCount = counts.sum() - 2,
                ),
                DeskTileKind.Projects to DeskTileData.Projects(
                    projectCount = 3,
                    top = listOf(
                        DeskProjectSummary(GARDEN, garden, 2, total = 8),
                        DeskProjectSummary(MOVE, move, 7, total = 12),
                        DeskProjectSummary(WEDDING, wedding, 11, total = 14),
                    ),
                ),
                DeskTileKind.QuickCapture to DeskTileData.QuickCapture,
            ),
            env = DeskTileEnv(
                nowMillis = at(0, 10, 5),
                timeZone = timeZone,
                density = DeskDensity.Regular,
                onIntent = {},
                actions = DeskItemActions.Preview,
                skeletonDelayMillis = 0L,
            ),
        )
    }
}

// A tile takes its colour from the list's id: green groceries, pink packing (AppDeskColors.accentFor).
private const val GROCERIES = 6L
private const val PACKING = 10L
private const val GARDEN = 12L
private const val MOVE = 13L
private const val WEDDING = 16L

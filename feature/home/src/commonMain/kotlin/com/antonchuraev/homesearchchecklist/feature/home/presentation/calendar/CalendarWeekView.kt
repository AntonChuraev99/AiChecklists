package com.antonchuraev.homesearchchecklist.feature.home.presentation.calendar

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.calendar_add_for_day
import aichecklists.core.designsystem.generated.resources.calendar_day_empty
import aichecklists.core.designsystem.generated.resources.calendar_day_tasks
import aichecklists.core.designsystem.generated.resources.calendar_error_retry
import aichecklists.core.designsystem.generated.resources.calendar_error_title
import aichecklists.core.designsystem.generated.resources.calendar_month_1
import aichecklists.core.designsystem.generated.resources.calendar_month_10
import aichecklists.core.designsystem.generated.resources.calendar_month_11
import aichecklists.core.designsystem.generated.resources.calendar_month_12
import aichecklists.core.designsystem.generated.resources.calendar_month_2
import aichecklists.core.designsystem.generated.resources.calendar_month_3
import aichecklists.core.designsystem.generated.resources.calendar_month_4
import aichecklists.core.designsystem.generated.resources.calendar_month_5
import aichecklists.core.designsystem.generated.resources.calendar_month_6
import aichecklists.core.designsystem.generated.resources.calendar_month_7
import aichecklists.core.designsystem.generated.resources.calendar_month_8
import aichecklists.core.designsystem.generated.resources.calendar_month_9
import aichecklists.core.designsystem.generated.resources.calendar_next_week
import aichecklists.core.designsystem.generated.resources.calendar_pick_date
import aichecklists.core.designsystem.generated.resources.calendar_prev_week
import aichecklists.core.designsystem.generated.resources.calendar_section_past_due
import aichecklists.core.designsystem.generated.resources.cancel
import aichecklists.core.designsystem.generated.resources.due_preset_tomorrow
import aichecklists.core.designsystem.generated.resources.main_error_description
import aichecklists.core.designsystem.generated.resources.my_day_finished
import aichecklists.core.designsystem.generated.resources.ok
import aichecklists.core.designsystem.generated.resources.today_section_today
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.AppWindowSizeClass
import com.antonchuraev.homesearchchecklist.desingsystem.adaptive.rememberAppWindowSizeClass
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButton
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonText
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppSectionHeader
import com.antonchuraev.homesearchchecklist.desingsystem.components.EmptyState
import com.antonchuraev.homesearchchecklist.desingsystem.components.GroupPosition
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupPositionOf
import com.antonchuraev.homesearchchecklist.desingsystem.components.rememberDockReservePadding
import com.antonchuraev.homesearchchecklist.desingsystem.containers.plateContentWidth
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDensity
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiSchedule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.CompletedFold
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.DayTaskRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.ListSkeleton
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.taskWhen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.deskHeaderDate
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.weekdayAbbrRes
import com.antonchuraev.homesearchchecklist.feature.home.presentation.nexttask.pickNextTask
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.toMyDayTask
import kotlinx.coroutines.flow.drop
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What can be done with one entry of the Calendar page. */
internal class CalendarEntryActions(
    val onOpen: (TodayReminderInfo) -> Unit,
    val onTick: (TodayReminderInfo.ItemLevel) -> Unit,
)

/**
 * The v2 Calendar page: a week that turns by swiping, on a wide window by arrows too, and the chosen day under it.
 *
 * The day is the only state: a swipe moves it to the same weekday of the next week, so the month, the week
 * and the list can never disagree.
 *
 * @param nowMillis the clock of the times: what is late and which task is the nearest.
 * @param onPickDate opens the date picker, the way to a far month or another year.
 * @param onAddForDay opens the capture for [selected]; null while the dock is up.
 */
@Composable
internal fun CalendarWeekPage(
    state: CalendarWeekState,
    today: LocalDate,
    nowMillis: Long,
    selected: LocalDate,
    firstDay: DayOfWeek,
    onSelect: (LocalDate) -> Unit,
    onPickDate: () -> Unit,
    onRetry: () -> Unit,
    entryActions: CalendarEntryActions,
    onAddForDay: (() -> Unit)?,
    contentBottomPadding: Dp,
    dockReservePx: () -> Int,
) {
    val days = (state as? CalendarWeekState.Content)?.days
    Column(Modifier.fillMaxSize().plateContentWidth()) {
        MonthRow(selected, today, onPickDate, onToday = { onSelect(today) })
        WeekPager(days, today, selected, firstDay, onSelect)
        when (state) {
            CalendarWeekState.Loading -> ListSkeleton()
            CalendarWeekState.Failed -> EmptyState(
                icon = Icons.Outlined.ErrorOutline,
                title = stringResource(Res.string.calendar_error_title),
                description = stringResource(Res.string.main_error_description),
                action = {
                    AppButton(
                        text = stringResource(Res.string.calendar_error_retry),
                        onClick = onRetry,
                        modifier = Modifier.fillMaxWidth(),
                    )
                },
            )
            is CalendarWeekState.Content -> DayList(
                days = state.days,
                today = today,
                nowMillis = nowMillis,
                selected = selected,
                entryActions = entryActions,
                onAddForDay = onAddForDay,
                contentBottomPadding = contentBottomPadding,
                dockReservePx = dockReservePx,
            )
        }
    }
}

/** The selected day draws its own add button. Nothing can be planned for a day that has passed. */
internal fun CalendarDays.hasOwnAdd(day: LocalDate, today: LocalDate): Boolean =
    day >= today && byDay[day].isNullOrEmpty()

/** "December ⌄": the month of the chosen day and, on another year, the year. "Today" goes back. */
@Composable
private fun MonthRow(selected: LocalDate, today: LocalDate, onPickDate: () -> Unit, onToday: () -> Unit) {
    val month = stringResource(monthTitleRes(selected))
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth().padding(start = AppDimens.SpacingMd, end = AppDimens.SpacingXs),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingXs),
            modifier = Modifier
                .weight(1f, fill = false)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onPickDate)
                .testTag("calendar_month")
                .heightIn(min = AppDimens.MinTouchTarget)
                .padding(horizontal = AppDimens.SpacingSm),
        ) {
            Text(
                text = if (selected.year == today.year) month else "$month ${selected.year}",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f, fill = false).semantics { heading() },
            )
            Icon(
                imageVector = Icons.Outlined.ExpandMore,
                contentDescription = stringResource(Res.string.calendar_pick_date),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
        if (selected != today) {
            AppButtonText(
                text = stringResource(Res.string.today_section_today),
                onClick = onToday,
                modifier = Modifier.heightIn(min = AppDimens.MinTouchTarget).testTag("calendar_today"),
            )
        }
    }
}

// ── Week ─────────────────────────────────────────────────────────────────────

@Composable
private fun WeekPager(
    days: CalendarDays?,
    today: LocalDate,
    selected: LocalDate,
    firstDay: DayOfWeek,
    onSelect: (LocalDate) -> Unit,
) {
    val page = weekPage(selected, firstDay)
    val pagerState = rememberPagerState(initialPage = page) { weekPageCount(firstDay) }
    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelect by rememberUpdatedState(onSelect)

    LaunchedEffect(page) {
        when (page) {
            pagerState.currentPage -> Unit
            pagerState.currentPage - 1, pagerState.currentPage + 1 -> pagerState.animateScrollToPage(page)
            else -> pagerState.scrollToPage(page)
        }
    }
    LaunchedEffect(pagerState, firstDay) {
        // The first value is where the pager already stands, not a swipe.
        snapshotFlow { pagerState.settledPage }.drop(1).collect { settled ->
            val from = weekStart(currentSelected, firstDay)
            if (settled != weekPage(from, firstDay)) {
                currentOnSelect(weekOfPage(settled, firstDay).plus(from.daysUntil(currentSelected), DateTimeUnit.DAY))
            }
        }
    }

    // A mouse has no swipe, so a wide window keeps the arrows.
    val arrows = rememberAppWindowSizeClass() != AppWindowSizeClass.Compact
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        if (arrows) {
            WeekArrow(
                icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                description = stringResource(Res.string.calendar_prev_week),
                enabled = page > 0,
                onClick = { onSelect(selected.minus(DAYS_PER_WEEK, DateTimeUnit.DAY)) },
                tag = "calendar_prev_week",
            )
        }
        HorizontalPager(state = pagerState, modifier = Modifier.weight(1f).testTag(CalendarWeekPagerTag)) { index ->
            Row(Modifier.fillMaxWidth().padding(horizontal = if (arrows) 0.dp else AppDimens.SpacingSm)) {
                weekDays(weekOfPage(index, firstDay)).forEach { day ->
                    DayCell(
                        day = day,
                        today = today,
                        entries = days?.byDay?.get(day).orEmpty(),
                        isToday = day == today,
                        isSelected = day == selected,
                        onClick = { onSelect(day) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        if (arrows) {
            WeekArrow(
                icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                description = stringResource(Res.string.calendar_next_week),
                enabled = page < weekPageCount(firstDay) - 1,
                onClick = { onSelect(selected.plus(DAYS_PER_WEEK, DateTimeUnit.DAY)) },
                tag = "calendar_next_week",
            )
        }
    }
}

@Composable
private fun WeekArrow(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit, tag: String) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.testTag(tag)) {
        Icon(icon, contentDescription = description, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Weekday, number, one quiet mark when the day has tasks. Today keeps a ring and the accent colour when another day is chosen. */
@Composable
private fun DayCell(
    day: LocalDate,
    today: LocalDate,
    entries: List<TodayReminderInfo>,
    isToday: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val description = listOfNotNull(
        stringResource(Res.string.today_section_today).takeIf { isToday },
        deskHeaderDate(day.toEpochDays(), today.toEpochDays()),
        if (entries.isEmpty()) null else pluralStringResource(Res.plurals.calendar_day_tasks, entries.size, entries.size),
    ).joinToString(", ")
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .selectable(selected = isSelected, role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = description },
    ) {
        Text(
            text = stringResource(weekdayAbbrRes(day.dayOfWeek.isoDayNumber)),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.clearAndSetSemantics {},
        )
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .padding(top = 4.dp)
                .sizeIn(maxWidth = DayCircle, maxHeight = DayCircle)
                .fillMaxWidth()
                .height(DayCircle)
                .clip(CircleShape)
                .then(
                    when {
                        isSelected -> Modifier.background(scheme.primary)
                        isToday -> Modifier.border(2.dp, scheme.primary, CircleShape)
                        else -> Modifier
                    },
                ),
        ) {
            Text(
                text = day.day.toString(),
                style = MaterialTheme.typography.titleMedium,
                color = when {
                    isSelected -> scheme.onPrimary
                    isToday -> scheme.primary
                    else -> scheme.onSurface
                },
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
        Box(
            Modifier
                .padding(vertical = 4.dp)
                .size(width = 14.dp, height = 3.dp)
                .background(if (entries.isEmpty()) Color.Transparent else scheme.onSurfaceVariant, CircleShape),
        )
    }
}

// ── Day ──────────────────────────────────────────────────────────────────────

@Composable
private fun DayList(
    days: CalendarDays,
    today: LocalDate,
    nowMillis: Long,
    selected: LocalDate,
    entryActions: CalendarEntryActions,
    onAddForDay: (() -> Unit)?,
    contentBottomPadding: Dp,
    dockReservePx: () -> Int,
) {
    val plan = remember(days, selected) { days.planOf(selected) }
    val nearest = remember(plan, nowMillis) {
        // pickNextTask looks at today only, so another day has none.
        pickNextTask(plan.open, nowMillis) { entry -> entry.reminderAt.takeIf { entry is TodayReminderInfo.ItemLevel } }
    }
    // "You finished everything", in words only: the cloud with them is on My day, one tab away.
    val allDone = selected == today && plan.overdue.isEmpty() && plan.open.isEmpty() && plan.done.isNotEmpty()
    // Done rows stay folded while something is open or a line says it all; another finished day shows them.
    var doneExpanded by rememberSaveable(selected.toEpochDays()) { mutableStateOf(plan.open.isEmpty() && !allDone) }
    val listState = rememberLazyListState()
    val shownDay = remember { intArrayOf(selected.toEpochDays().toInt()) }
    LaunchedEffect(selected) {
        // Another day starts from its top; the same day after a rotation stays where it was.
        val day = selected.toEpochDays().toInt()
        if (shownDay[0] != day) {
            shownDay[0] = day
            listState.scrollToItem(0)
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().testTag(CalendarDayListTag),
        contentPadding = rememberDockReservePadding(
            bottom = AppDimens.SpacingSm + contentBottomPadding,
            reservePx = dockReservePx,
        ),
    ) {
        if (plan.overdue.isNotEmpty()) {
            item(key = "overdue") {
                AppSectionHeader(
                    label = stringResource(Res.string.calendar_section_past_due),
                    labelColor = GistiSchedule.overdueContent,
                    topPadding = AppDimens.SpacingMd,
                    modifier = EntryInset,
                )
            }
            entryRows(plan.overdue, nowMillis, entryActions, lateWord = false, dayInHeading = false)
        }
        item(key = "day") {
            AppSectionHeader(
                label = if (selected == today) stringResource(Res.string.today_section_today) else deskHeaderDate(selected.toEpochDays(), today.toEpochDays()),
                topPadding = if (plan.overdue.isEmpty()) AppDimens.SpacingMd else Dp.Unspecified,
                modifier = EntryInset,
            )
        }
        if (plan.open.isEmpty() && plan.done.isEmpty()) {
            item(key = "empty") {
                EmptyDay(onAddForDay.takeIf { days.hasOwnAdd(selected, today) })
            }
        }
        if (allDone) {
            item(key = "all_done") {
                DayLine(stringResource(Res.string.my_day_finished), EntryInset.animateItem().testTag("calendar_all_done"))
            }
        }
        entryRows(plan.open, nowMillis, entryActions, nearest = nearest)
        if (plan.done.isNotEmpty()) {
            item(key = "done") {
                CompletedFold(
                    count = plan.done.size,
                    expanded = doneExpanded,
                    onToggle = { doneExpanded = !doneExpanded },
                    // Clear of the card above it.
                    modifier = EntryInset.padding(top = AppDimens.SpacingSm).animateItem().testTag("calendar_done_fold"),
                )
            }
            if (doneExpanded) entryRows(plan.done, nowMillis, entryActions)
        }
        if (plan.tomorrow.isNotEmpty()) {
            item(key = "tomorrow") {
                AppSectionHeader(label = stringResource(Res.string.due_preset_tomorrow), modifier = EntryInset.animateItem())
            }
            entryRows(plan.tomorrow, nowMillis, entryActions)
        }
    }
}

/** The day in one quiet sentence, on the line of the task titles. */
@Composable
private fun DayLine(text: String, modifier: Modifier = Modifier) = Text(
    text = text,
    style = MaterialTheme.typography.bodyLarge,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = modifier.padding(horizontal = AppDensity.GroupRowPaddingHorizontal),
)

@Composable
private fun EmptyDay(onAdd: (() -> Unit)?) {
    Column(EntryInset.fillMaxWidth()) {
        DayLine(stringResource(Res.string.calendar_day_empty))
        if (onAdd != null) {
            Surface(
                onClick = onAdd,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(start = AppDensity.GroupRowPaddingHorizontal, top = AppDimens.SpacingMd),
            ) {
                Box(Modifier.heightIn(min = 48.dp).padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(Res.string.calendar_add_for_day), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

private fun LazyListScope.entryRows(
    entries: List<TodayReminderInfo>,
    nowMillis: Long,
    actions: CalendarEntryActions,
    nearest: TodayReminderInfo? = null,
    lateWord: Boolean = true,
    dayInHeading: Boolean = true,
) {
    itemsIndexed(entries, key = { _, entry -> entry.calendarKey }, contentType = { _, _ -> "entry" }) { index, entry ->
        CalendarEntryRow(
            entry = entry,
            nowMillis = nowMillis,
            position = groupPositionOf(index, entries.size),
            actions = actions,
            nearest = entry == nearest,
            lateWord = lateWord,
            dayInHeading = dayInHeading,
            modifier = Modifier.animateItem(),
        )
    }
}

/**
 * The common task row with its project named.
 *
 * @param dayInHeading false under "Overdue", which gathers several days: the row says its own.
 */
@Composable
private fun CalendarEntryRow(
    entry: TodayReminderInfo,
    nowMillis: Long,
    position: GroupPosition,
    actions: CalendarEntryActions,
    modifier: Modifier = Modifier,
    nearest: Boolean = false,
    lateWord: Boolean = true,
    dayInHeading: Boolean = true,
) {
    val task = remember(entry) { entry.toMyDayTask() }
    val item = entry as? TodayReminderInfo.ItemLevel
    DayTaskRow(
        task = task,
        due = if (entry.isDone) {
            null
        } else {
            task.taskWhen(nowMillis, nearest = nearest, lateWord = lateWord, dayInHeading = dayInHeading)
        },
        position = position,
        onToggle = item?.let { { _ -> actions.onTick(it) } },
        onOpen = { actions.onOpen(entry) },
        modifier = modifier.then(EntryInset),
        done = entry.isDone,
        folder = item?.isFolder == true,
        showProject = true,
    )
}

private val EntryInset = Modifier.padding(horizontal = AppDimens.ScreenPaddingHorizontal)

// ── Header ───────────────────────────────────────────────────────────────────

/** Jumps to any day; the week and the list follow. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CalendarDatePicker(selected: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = selected.toEpochDays() * MILLIS_PER_DAY,
        yearRange = CalendarYears,
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            AppButtonText(
                text = stringResource(Res.string.ok),
                onClick = {
                    state.selectedDateMillis?.let { onPick(LocalDate.fromEpochDays(it.floorDiv(MILLIS_PER_DAY))) }
                    onDismiss()
                },
            )
        },
        dismissButton = { AppButtonText(text = stringResource(Res.string.cancel), onClick = onDismiss) },
    ) { DatePicker(state) }
}

/** The month on its own ("декабрь"), not as part of a date ("декабря"). */
internal fun monthTitleRes(date: LocalDate): StringResource = when (date.month.number) {
    1 -> Res.string.calendar_month_1
    2 -> Res.string.calendar_month_2
    3 -> Res.string.calendar_month_3
    4 -> Res.string.calendar_month_4
    5 -> Res.string.calendar_month_5
    6 -> Res.string.calendar_month_6
    7 -> Res.string.calendar_month_7
    8 -> Res.string.calendar_month_8
    9 -> Res.string.calendar_month_9
    10 -> Res.string.calendar_month_10
    11 -> Res.string.calendar_month_11
    else -> Res.string.calendar_month_12
}

internal const val CalendarWeekPagerTag = "calendar_week_pager"
internal const val CalendarDayListTag = "calendar_day_list"

private const val MILLIS_PER_DAY = 86_400_000L
private val DayCircle = 40.dp

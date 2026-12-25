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
import aichecklists.core.designsystem.generated.resources.calendar_section_past_due
import aichecklists.core.designsystem.generated.resources.cancel
import aichecklists.core.designsystem.generated.resources.main_error_description
import aichecklists.core.designsystem.generated.resources.next_task_mark_done
import aichecklists.core.designsystem.generated.resources.ok
import aichecklists.core.designsystem.generated.resources.today_section_today
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButton
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppButtonText
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppRoundCheckbox
import com.antonchuraev.homesearchchecklist.desingsystem.components.EmptyState
import com.antonchuraev.homesearchchecklist.desingsystem.components.ProjectMarkCaption
import com.antonchuraev.homesearchchecklist.desingsystem.components.rememberDockReservePadding
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiSchedule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.TodayReminderInfo
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.checklistDisplayName
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.resolveRepeatSummaryLabel
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.deskHeaderDate
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.deskShortDate
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.weekdayAbbrRes
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodayViewModel
import kotlin.time.Instant
import kotlinx.coroutines.flow.drop
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What can be done with one entry of the Calendar page. */
internal class CalendarEntryActions(
    val onOpen: (TodayReminderInfo) -> Unit,
    val onTick: (TodayReminderInfo.ItemLevel) -> Unit,
)

/**
 * The v2 Calendar page of a phone: a week that turns by swiping, and the chosen day under it.
 *
 * The day is the only state: a swipe moves it to the same weekday of the next week, so the month in
 * the header, the week and the list can never disagree.
 *
 * @param onAddForDay opens the capture for [selected]; null while the dock is up.
 */
@Composable
internal fun CalendarWeekPage(
    state: CalendarWeekState,
    today: LocalDate,
    selected: LocalDate,
    firstDay: DayOfWeek,
    onSelect: (LocalDate) -> Unit,
    onRetry: () -> Unit,
    entryActions: CalendarEntryActions,
    onAddForDay: (() -> Unit)?,
    contentBottomPadding: Dp,
    dockReservePx: () -> Int,
) {
    val days = (state as? CalendarWeekState.Content)?.days
    Column(Modifier.fillMaxSize()) {
        WeekPager(days, today, selected, firstDay, onSelect)
        when (state) {
            CalendarWeekState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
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

    HorizontalPager(state = pagerState, modifier = Modifier.fillMaxWidth().testTag(CalendarWeekPagerTag)) { index ->
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = AppDimens.SpacingMd, bottom = 6.dp)) {
            weekDays(weekOfPage(index, firstDay)).forEach { day ->
                DayCell(
                    day = day,
                    entries = days?.byDay?.get(day).orEmpty(),
                    isToday = day == today,
                    isSelected = day == selected,
                    onClick = { onSelect(day) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** Weekday, number, a bar per task. Today keeps a ring and the accent colour when another day is chosen. */
@Composable
private fun DayCell(
    day: LocalDate,
    entries: List<TodayReminderInfo>,
    isToday: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val description = listOfNotNull(
        stringResource(Res.string.today_section_today).takeIf { isToday },
        deskHeaderDate(day.toEpochDays()),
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
        Column(
            verticalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.padding(top = 6.dp).height(BarsHeight),
        ) {
            entries.take(MAX_DAY_BARS).forEach { entry ->
                Box(Modifier.size(24.dp, 5.dp).background(entry.barColor(), RoundedCornerShape(3.dp)))
            }
        }
    }
}

// ── Day ──────────────────────────────────────────────────────────────────────

@Composable
private fun DayList(
    days: CalendarDays,
    today: LocalDate,
    selected: LocalDate,
    entryActions: CalendarEntryActions,
    onAddForDay: (() -> Unit)?,
    contentBottomPadding: Dp,
    dockReservePx: () -> Int,
) {
    val entries = days.byDay[selected].orEmpty()
    val overdue = if (selected == today) days.overdue else emptyList()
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
        if (overdue.isNotEmpty()) {
            item(key = "overdue") {
                DayHeading(stringResource(Res.string.calendar_section_past_due), color = GistiSchedule.overdueContent)
            }
            entryRows(overdue, entryActions, withDate = true)
        }
        item(key = "day") {
            DayHeading(
                if (selected == today) stringResource(Res.string.today_section_today) else deskHeaderDate(selected.toEpochDays()),
            )
        }
        if (entries.isEmpty()) {
            item(key = "empty") {
                EmptyDay(onAddForDay.takeIf { days.hasOwnAdd(selected, today) })
            }
        }
        entryRows(entries, entryActions, withDate = false)
    }
}

@Composable
private fun DayHeading(text: String, color: Color = MaterialTheme.colorScheme.onSurface) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        color = color,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = AppDimens.SpacingSm, bottom = AppDimens.SpacingMd)
            .semantics { heading() },
    )
}

@Composable
private fun EmptyDay(onAdd: (() -> Unit)?) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Text(
            text = stringResource(Res.string.calendar_day_empty),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (onAdd != null) {
            Surface(
                onClick = onAdd,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(top = AppDimens.SpacingMd),
            ) {
                Box(Modifier.heightIn(min = 48.dp).padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
                    Text(stringResource(Res.string.calendar_add_for_day), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

private fun LazyListScope.entryRows(entries: List<TodayReminderInfo>, actions: CalendarEntryActions, withDate: Boolean) {
    itemsIndexed(entries, key = { _, entry -> entry.calendarKey }, contentType = { _, _ -> "entry" }) { index, entry ->
        CalendarEntryRow(entry, showTime = withDate || timeShownAt(entries, index), withDate = withDate, actions = actions)
    }
}

/** The time at the start, the task on a card in its project's tone. Shared with the wide agenda. */
@Composable
internal fun CalendarEntryRow(
    entry: TodayReminderInfo,
    showTime: Boolean,
    withDate: Boolean,
    actions: CalendarEntryActions,
) {
    val scheme = MaterialTheme.colorScheme
    val listName = checklistDisplayName(entry.checklistName, entry.isInbox)
    val item = entry as? TodayReminderInfo.ItemLevel
    val title = item?.itemText ?: listName
    val time = TodayViewModel.formatTime(entry.reminderAt)
    val date = if (withDate) deskShortDate(entry.localDate()) else null
    val spoken = listOfNotNull(date, time).joinToString(" ")
    // The column grows with the text, so "10:00" stays on one line at a large font.
    val timeWidth = TimeColumn * LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    Row(
        horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = AppDimens.SpacingMd, bottom = AppDimens.SpacingSm),
    ) {
        Text(
            text = if (showTime) time else "",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = if (entry.isDone) scheme.onSurfaceVariant else scheme.onSurface,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.width(timeWidth).padding(top = 14.dp).clearAndSetSemantics {},
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(20.dp))
                .background(if (entry.isDone) AppSurface.recessed() else entry.cardColor())
                .height(IntrinsicSize.Min)
                .heightIn(min = 60.dp),
        ) {
            if (item != null && !item.isFolder) {
                val tickLabel = stringResource(Res.string.next_task_mark_done, title)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .width(48.dp)
                        .fillMaxHeight()
                        .toggleable(value = item.isDone, role = Role.Checkbox) { actions.onTick(item) }
                        .semantics { contentDescription = tickLabel },
                ) { AppRoundCheckbox(checked = item.isDone, important = item.priority > 0) }
            } else {
                Box(Modifier.width(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (item == null) Icons.Outlined.FormatListBulleted else Icons.Outlined.FolderOpen,
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Column(
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(role = Role.Button) { actions.onOpen(entry) }
                    .semantics { contentDescription = "$title, $spoken" }
                    .padding(top = 10.dp, bottom = 10.dp, end = 14.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (entry.isDone) scheme.onSurfaceVariant else scheme.onSurface,
                    textDecoration = if (entry.isDone) TextDecoration.LineThrough else null,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clearAndSetSemantics {},
                )
                EntryMeta(entry, listName.takeIf { item != null }, date)
            }
        }
    }
}

/** "Inbox, every Thursday"; an overdue task starts with its date. */
@Composable
private fun EntryMeta(entry: TodayReminderInfo, listName: String?, date: String?) {
    val repeat = entry.repeatRule?.let { resolveRepeatSummaryLabel(it) }?.replaceFirstChar { it.lowercase() }
    val text = listOfNotNull(date, listName, repeat).joinToString(", ")
    if (text.isEmpty()) return
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(top = 1.dp),
    ) {
        if (listName != null && !entry.emoji.isNullOrBlank()) ProjectMarkCaption(entry.colorIndex, entry.emoji)
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The Inbox has no colour of its own: it is the brand blue, as everywhere. */
@Composable
private fun TodayReminderInfo.cardColor(): Color =
    if (isInbox) GistiColors.paletteTint(INBOX_PALETTE) else GistiColors.projectTint(checklistId, colorIndex)

@Composable
private fun TodayReminderInfo.barColor(): Color =
    if (isInbox) GistiColors.paletteContent(INBOX_PALETTE) else GistiColors.projectContent(checklistId, colorIndex)

private fun TodayReminderInfo.localDate(): LocalDate =
    Instant.fromEpochMilliseconds(reminderAt).toLocalDateTime(TimeZone.currentSystemDefault()).date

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

/** Position of the brand blue in the project palette. */
private const val INBOX_PALETTE = 1
private val DayCircle = 44.dp
private val BarsHeight = 32.dp
private val TimeColumn = 48.dp

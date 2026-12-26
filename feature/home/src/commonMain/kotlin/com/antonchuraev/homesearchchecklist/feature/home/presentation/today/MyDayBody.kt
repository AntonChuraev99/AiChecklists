package com.antonchuraev.homesearchchecklist.feature.home.presentation.today

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.calendar_section_past_due
import aichecklists.core.designsystem.generated.resources.due_preset_tomorrow
import aichecklists.core.designsystem.generated.resources.empty_first_today
import aichecklists.core.designsystem.generated.resources.empty_or_pick_undated
import aichecklists.core.designsystem.generated.resources.my_day_done_today
import aichecklists.core.designsystem.generated.resources.my_day_more
import aichecklists.core.designsystem.generated.resources.next_task_mark_done
import aichecklists.core.designsystem.generated.resources.today_empty_state_title
import aichecklists.core.designsystem.generated.resources.today_section_today
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppSectionHeader
import com.antonchuraev.homesearchchecklist.desingsystem.components.GroupPosition
import com.antonchuraev.homesearchchecklist.desingsystem.components.NextTaskCardCompact
import com.antonchuraev.homesearchchecklist.desingsystem.components.NextTaskCardFull
import com.antonchuraev.homesearchchecklist.desingsystem.components.ProjectMarkCaption
import com.antonchuraev.homesearchchecklist.desingsystem.components.StartActionRow
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupPositionOf
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupSegment
import com.antonchuraev.homesearchchecklist.desingsystem.components.rememberDockReservePadding
import com.antonchuraev.homesearchchecklist.desingsystem.containers.plateContentWidth
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDensity
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTextStyles
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiColors
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiSchedule
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.checklistDisplayName
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.AllDoneCard
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.DayTaskRow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.GroupedTaskTitleMaxLines
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.WordCutText
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.taskWhen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.rememberSettledNow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.nexttask.nextTaskLaterTime
import com.antonchuraev.homesearchchecklist.feature.home.presentation.nexttask.timeWithRelativeText
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The "My day" page: the next task as a full card at once, the rest of the day under it; a
 * finished day; an empty one that offers to add something or to pick an undated task.
 *
 * @param onAddTask opens the capture dock from the empty day's first row; null where the shell's own
 *   "+" is the door or the dock is already up.
 * @param onAddTomorrow opens the dock with tomorrow set, from the finished day; null like [onAddTask].
 */
@Composable
internal fun MyDayBody(
    content: MyDayState.Content,
    onIntent: (TodayIntent) -> Unit,
    onAddTask: (() -> Unit)?,
    contentBottomPadding: Dp,
    dockReservePx: () -> Int,
    modifier: Modifier = Modifier,
    evening: EveningState = EveningState(),
    tomorrow: TomorrowRow? = null,
    onAddTomorrow: (() -> Unit)? = null,
) {
    val listState = rememberLazyListState()
    // The same clock rule as the Inbox: the card never swaps under a finger that is scrolling.
    val now = rememberSettledNow(content.nowMillis) { listState.isScrollInProgress }
    val plan = remember(content.today, now) { planMyDay(content.today, now) }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .plateContentWidth(),
        contentPadding = rememberDockReservePadding(
            top = AppDimens.SpacingSm,
            // With the shell's 8dp band: 16dp above the plate.
            bottom = AppDimens.SpacingSm + contentBottomPadding,
            reservePx = dockReservePx,
        ),
    ) {
        if (evening.leftCount > 0) {
            item(key = "evening") {
                EveningCard(
                    left = evening.leftCount,
                    onClick = { onIntent(TodayIntent.OnEvening(EveningIntent.OpenWrapUp)) },
                    modifier = RowInset.padding(bottom = AppDimens.SpacingMd),
                )
            }
        }
        when {
            content.today.isNotEmpty() -> {
                plan.next?.let { next ->
                    item(key = "next_task", contentType = "next_task") {
                        NextCard(next, now, headingFollows = content.today.size > 1, onIntent = onIntent)
                    }
                }
                // Earlier days lie on the page, as in the Calendar: each row says its own day.
                dayGroup("earlier", plan.earlierDays, now, onIntent, isToday = false, dayInHeading = false, lateWord = false) {
                    MyDayHeading(
                        text = stringResource(Res.string.calendar_section_past_due),
                        opensPage = plan.next == null && evening.leftCount == 0,
                        color = GistiSchedule.overdueContent,
                    )
                }
                // One card for the day: what is late first, then what is ahead.
                val rest = plan.pastDue + plan.later
                dayGroup("today", rest, now, onIntent) {
                    MyDayHeading(
                        text = if (plan.next != null) {
                            stringResource(Res.string.my_day_more, rest.size)
                        } else {
                            stringResource(Res.string.today_section_today)
                        },
                        opensPage = plan.next == null && plan.earlierDays.isEmpty() && evening.leftCount == 0,
                    )
                }
            }
            content.allDone -> {
                item(key = "all_done") {
                    AllDoneCard(
                        caption = pluralStringResource(Res.plurals.my_day_done_today, content.doneToday, content.doneToday),
                        modifier = RowInset.testTag("my_day_all_done"),
                        footer = { TomorrowRowPlace(tomorrow, onShown = { onIntent(TodayIntent.OnTomorrowShown) }, onAdd = onAddTomorrow) },
                    )
                }
                dayGroup("tomorrow", content.tomorrow, now, onIntent, isToday = false) {
                    MyDayHeading(stringResource(Res.string.due_preset_tomorrow))
                }
            }
            else -> {
                if (onAddTask != null) {
                    item(key = "first_row") {
                        StartActionRow(
                            icon = Icons.Filled.Add,
                            text = stringResource(Res.string.empty_first_today),
                            onClick = onAddTask,
                            position = GroupPosition.Single,
                            modifier = RowInset.testTag("empty_first_row"),
                        )
                    }
                }
                undatedGroup(content.undated, onIntent)
                if (onAddTask == null && content.undated.isEmpty()) {
                    // The dock is up, or the shell's "+" is the door: still say what this page is.
                    item(key = "quiet_empty") {
                        Text(
                            text = stringResource(Res.string.today_empty_state_title),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = RowInset.fillMaxWidth().padding(top = AppDimens.SpacingXl),
                        )
                    }
                }
            }
        }
    }
}

private val RowInset = Modifier.padding(horizontal = AppDimens.ScreenPaddingHorizontal)

@Composable
private fun MyDayHeading(text: String, opensPage: Boolean = false, color: Color = Color.Unspecified) = AppSectionHeader(
    label = text,
    labelColor = color,
    topPadding = if (opensPage) AppDensity.PlainSectionHeaderFirstTop else Dp.Unspecified,
    modifier = RowInset,
)

@Composable
private fun LazyItemScope.NextCard(
    next: MyDayTask,
    now: Long,
    headingFollows: Boolean,
    onIntent: (TodayIntent) -> Unit,
) {
    val itemId = next.itemId ?: return
    val title = next.title.orEmpty()
    val color = if (next.isInbox) GistiColors.inboxSolid else GistiColors.projectSolid(next.checklistId, next.colorIndex)
    val open = { onIntent(TodayIntent.OnReminderClick(next.checklistId, itemId)) }
    val done = { onIntent(TodayIntent.OnTaskDone(next, fromNextCard = true)) }
    val placed = Modifier.animateItem(placementSpec = AppMotion.spatialDefaultAs())
        .then(RowInset)
        // A heading brings its own air.
        .padding(bottom = if (headingFollows) 0.dp else AppDimens.SpacingMd)
    if (next.isRecurring) {
        // Moving one occurrence would move the whole series, so a repeating task is not moved from here.
        NextTaskCardCompact(
            title = title,
            timeText = timeWithRelativeText(next.dueAt, now),
            containerColor = color,
            onClick = open,
            onDone = done,
            doneDescription = stringResource(Res.string.next_task_mark_done, title),
            modifier = placed,
        )
    } else {
        NextTaskCardFull(
            title = title,
            timeText = timeWithRelativeText(next.dueAt, now),
            containerColor = color,
            onClick = open,
            onDone = done,
            laterTime = nextTaskLaterTime(next.dueAt, now),
            onLater = { onIntent(TodayIntent.OnTaskLater(next)) },
            modifier = placed,
        )
    }
}

/**
 * @param dayInHeading false where the heading gathers several days: the row says its own.
 * @param lateWord false when the heading already says "Overdue".
 */
private fun LazyListScope.dayGroup(
    key: String,
    tasks: List<MyDayTask>,
    now: Long,
    onIntent: (TodayIntent) -> Unit,
    isToday: Boolean = true,
    dayInHeading: Boolean = !isToday,
    lateWord: Boolean = true,
    header: @Composable () -> Unit,
) {
    if (tasks.isEmpty()) return
    item(key = "header_$key", contentType = "header") { header() }
    itemsIndexed(tasks, key = { _, task -> task.id }, contentType = { _, _ -> "task" }) { index, task ->
        DayTaskRow(
            task = task,
            due = task.taskWhen(now, lateWord = lateWord, dayInHeading = dayInHeading),
            position = groupPositionOf(index, tasks.size),
            // The light card is for today.
            onCard = isToday,
            onToggle = { onIntent(TodayIntent.OnTaskDone(task)) },
            onOpen = { onIntent(TodayIntent.OnReminderClick(task.checklistId, task.itemId)) },
            modifier = Modifier.animateItem(placementSpec = AppMotion.spatialDefaultAs()).then(RowInset),
        )
    }
}

private fun LazyListScope.undatedGroup(tasks: List<UndatedTask>, onIntent: (TodayIntent) -> Unit) {
    if (tasks.isEmpty()) return
    item(key = "undated_header") {
        MyDayHeading(stringResource(Res.string.empty_or_pick_undated))
    }
    itemsIndexed(tasks, key = { _, task -> "undated_${task.checklistId}_${task.itemId}" }) { index, task ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
            modifier = RowInset
                .fillMaxWidth()
                .groupSegment(groupPositionOf(index, tasks.size), color = Color.Transparent)
                .clickable(role = Role.Button) {
                    onIntent(TodayIntent.OnReminderClick(task.checklistId, task.itemId))
                }
                .heightIn(min = UndatedRowMinHeight)
                .padding(horizontal = AppDimens.SpacingLg, vertical = AppDimens.SpacingXs),
        ) {
            TwoLines(
                title = task.title,
                supporting = checklistDisplayName(task.checklistName, task.isInbox),
                colorIndex = task.colorIndex,
                emoji = task.emoji,
                modifier = Modifier.weight(1f),
            )
            Surface(
                onClick = { onIntent(TodayIntent.OnUndatedToday(task)) },
                shape = AppShapeTokens.Pill,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.semantics { role = Role.Button }.testTag("undated_today_$index"),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.heightIn(min = 40.dp).padding(horizontal = AppDimens.SpacingLg),
                ) {
                    Text(stringResource(Res.string.today_section_today), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun TwoLines(title: String, supporting: String, colorIndex: Int?, emoji: String?, modifier: Modifier = Modifier) {
    Column(modifier) {
        TaskName(title)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ProjectMarkCaption(colorIndex, emoji)
            Text(
                text = supporting,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TaskName(title: String) = WordCutText(
    text = title,
    style = AppTextStyles.taskTitle,
    color = MaterialTheme.colorScheme.onSurface,
    maxLines = GroupedTaskTitleMaxLines,
)

private val UndatedRowMinHeight = 60.dp

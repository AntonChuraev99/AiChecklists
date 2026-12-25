package com.antonchuraev.homesearchchecklist.feature.home.presentation.today

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.due_preset_tomorrow
import aichecklists.core.designsystem.generated.resources.empty_first_today
import aichecklists.core.designsystem.generated.resources.empty_or_pick_undated
import aichecklists.core.designsystem.generated.resources.my_day_all_done
import aichecklists.core.designsystem.generated.resources.my_day_done_today
import aichecklists.core.designsystem.generated.resources.my_day_finished
import aichecklists.core.designsystem.generated.resources.my_day_left
import aichecklists.core.designsystem.generated.resources.my_day_tab
import aichecklists.core.designsystem.generated.resources.next_task_mark_done
import aichecklists.core.designsystem.generated.resources.inbox_section_overdue
import aichecklists.core.designsystem.generated.resources.today_section_today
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppRoundCheckbox
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppSectionHeader
import com.antonchuraev.homesearchchecklist.desingsystem.components.FirstRowCard
import com.antonchuraev.homesearchchecklist.desingsystem.components.GroupPosition
import com.antonchuraev.homesearchchecklist.desingsystem.components.NextTaskCardCompact
import com.antonchuraev.homesearchchecklist.desingsystem.components.NextTaskCardFull
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloud
import com.antonchuraev.homesearchchecklist.desingsystem.components.gisti.GistiCloudMood
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupPositionOf
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupEdgePadding
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupSegment
import com.antonchuraev.homesearchchecklist.desingsystem.components.rememberDockReservePadding
import com.antonchuraev.homesearchchecklist.desingsystem.containers.adaptiveContentWidth
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDensity
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppMotion
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppShapeTokens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppSurface
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTextStyles
import com.antonchuraev.homesearchchecklist.desingsystem.components.ProjectMarkCaption
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiColors
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.checklistDisplayName
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.dayPart
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.resolveDueLabel
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.DueTone
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.GroupedRowText
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.TaskWhen
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.rememberSettledNow
import com.antonchuraev.homesearchchecklist.feature.home.presentation.nexttask.relativeDueText
import com.antonchuraev.homesearchchecklist.feature.home.presentation.nexttask.timeWithRelativeText
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.role
import aichecklists.core.designsystem.generated.resources.today_empty_state_title
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.GroupedTaskTitleMaxLines
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.epochDayOf
import com.antonchuraev.homesearchchecklist.feature.home.presentation.desk.ui.deskHeaderDate
import kotlinx.datetime.TimeZone

/** "5 left", "All done", or the page's own name while there is nothing to count. */
@Composable
internal fun myDayTitle(state: MyDayState?): String {
    val content = state as? MyDayState.Content
    return when {
        content != null && content.left > 0 -> pluralStringResource(Res.plurals.my_day_left, content.left, content.left)
        content?.allDone == true -> stringResource(Res.string.my_day_all_done)
        else -> stringResource(Res.string.my_day_tab)
    }
}

/**
 * The "My day" page: the next task as a full card, the rest of the day under it; a finished day; an
 * empty one that offers to add something or to pick an undated task.
 *
 * @param onAddTask opens the capture dock from the empty day's first row; null where the shell's own
 *   "+" is the door or the dock is already up.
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
) {
    val listState = rememberLazyListState()
    // The same clock rule as the Inbox: the card never swaps under a finger that is scrolling.
    val now = rememberSettledNow(content.nowMillis) { listState.isScrollInProgress }
    val plan = remember(content.today, now) { planMyDay(content.today, now) }

    LazyColumn(
        state = listState,
        // wrapContentWidth between the fill and the cap is what lets the cap bind; see TodayBody.
        modifier = modifier
            .fillMaxSize()
            .wrapContentWidth(Alignment.CenterHorizontally)
            .adaptiveContentWidth(),
        contentPadding = rememberDockReservePadding(
            top = AppDimens.SpacingSm,
            // With the shell's 8dp band: 16dp above the plate.
            bottom = AppDimens.SpacingSm + contentBottomPadding,
            reservePx = dockReservePx,
        ),
    ) {
        item(key = "date") {
            Text(
                text = deskHeaderDate(epochDayOf(now, TimeZone.currentSystemDefault())),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = RowInset.fillMaxWidth().padding(bottom = AppDimens.SpacingSm),
            )
        }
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
                        NextCard(next, now, headingFollows = plan.pastDue.isNotEmpty() || plan.later.isNotEmpty(), onIntent = onIntent)
                    }
                }
                // One card for the day: what is late first, then what is ahead.
                dayGroup("today", plan.pastDue + plan.later, now, onIntent) {
                    MyDayHeading(stringResource(Res.string.today_section_today))
                }
            }
            content.allDone -> {
                item(key = "all_done") { AllDoneCard(content.doneToday) }
                dayGroup("tomorrow", content.tomorrow, now, onIntent, checkable = false, onCard = false) {
                    MyDayHeading(stringResource(Res.string.due_preset_tomorrow))
                }
            }
            else -> {
                if (onAddTask != null) {
                    item(key = "first_row") {
                        FirstRowCard(
                            placeholder = stringResource(Res.string.empty_first_today),
                            onClick = onAddTask,
                            modifier = RowInset,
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
private fun MyDayHeading(text: String) = AppSectionHeader(label = text, modifier = RowInset)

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
        // Moving one occurrence would move the whole series, so a repeating task has no "1 hour later".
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
            projectName = listOfNotNull(
                next.emoji?.takeIf { it.isNotBlank() },
                checklistDisplayName(next.checklistName, next.isInbox),
            ).joinToString(" "),
            relativeText = relativeDueText(next.dueAt, now),
            timeText = TodayViewModel.formatTime(next.dueAt),
            containerColor = color,
            onClick = open,
            onDone = done,
            onLater = { onIntent(TodayIntent.OnTaskLater(next)) },
            modifier = placed,
        )
    }
}

private fun LazyListScope.dayGroup(
    key: String,
    tasks: List<MyDayTask>,
    now: Long,
    onIntent: (TodayIntent) -> Unit,
    checkable: Boolean = true,
    onCard: Boolean = true,
    header: @Composable () -> Unit,
) {
    if (tasks.isEmpty()) return
    item(key = "header_$key", contentType = "header") { header() }
    itemsIndexed(tasks, key = { _, task -> task.id }, contentType = { _, _ -> "task" }) { index, task ->
        MyDayRow(
            task = task,
            now = now,
            position = groupPositionOf(index, tasks.size),
            onCard = onCard,
            checkable = checkable && task.itemId != null,
            onIntent = onIntent,
            modifier = Modifier.animateItem(placementSpec = AppMotion.spatialDefaultAs()),
        )
    }
}

/**
 * One reminder of the day: the check, the task, the time at the end, like a row of the Inbox. The time
 * says it all, so there is no bell; a list's own reminder has no check. Which project a task is from
 * opens with the task.
 */
@Composable
private fun MyDayRow(
    task: MyDayTask,
    now: Long,
    position: GroupPosition,
    onCard: Boolean,
    checkable: Boolean,
    onIntent: (TodayIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = task.title ?: checklistDisplayName(task.checklistName, task.isInbox)
    val markDone = stringResource(Res.string.next_task_mark_done, title)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .then(RowInset)
            .fillMaxWidth()
            .then(
                if (onCard) {
                    Modifier.groupSegment(position).groupEdgePadding(position)
                } else {
                    Modifier.groupSegment(position, color = Color.Transparent)
                },
            )
            .height(IntrinsicSize.Min)
            .heightIn(min = AppDensity.GroupRowMinHeight),
    ) {
        Box(
            contentAlignment = Alignment.CenterStart,
            modifier = Modifier
                .width(LeadingSlot)
                .fillMaxHeight()
                .then(
                    if (checkable) {
                        Modifier
                            .toggleable(value = false, role = Role.Checkbox) { onIntent(TodayIntent.OnTaskDone(task)) }
                            .semantics { contentDescription = markDone }
                    } else {
                        Modifier
                    },
                )
                .padding(start = AppDensity.GroupRowPaddingHorizontal),
        ) {
            if (checkable) {
                AppRoundCheckbox(checked = false, important = task.priority > 0)
            } else {
                Icon(
                    imageVector = if (task.itemId == null) Icons.Outlined.FormatListBulleted else Icons.Outlined.Notifications,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(AppDensity.RoundCheckboxBox),
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clickable(role = Role.Button) {
                    onIntent(TodayIntent.OnReminderClick(task.checklistId, task.itemId))
                }
                .padding(vertical = AppDensity.GroupRowPaddingVertical)
                .padding(end = AppDensity.GroupRowPaddingHorizontal),
        ) {
            GroupedRowText(due = task.taskWhen(now)) { TaskName(title) }
        }
    }
}

@Composable
private fun MyDayTask.taskWhen(now: Long): TaskWhen {
    val late = dueAt < now
    val rule = repeatRule?.takeIf { isRecurring }
        ?.let { resolveDueLabel(reminderAt = null, repeatRule = it, nowMillis = now)?.form?.dayPart() }
    return TaskWhen(
        time = TodayViewModel.formatTime(dueAt),
        note = listOfNotNull(
            if (late) stringResource(Res.string.inbox_section_overdue) else null,
            rule,
        ).joinToString(" · ").takeIf { it.isNotEmpty() },
        tone = if (late) DueTone.Late else DueTone.Quiet,
        alarmOff = !alarmEnabled,
    )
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
private fun TaskName(title: String) = Text(
    text = title,
    style = AppTextStyles.taskTitle,
    color = MaterialTheme.colorScheme.onSurface,
    maxLines = GroupedTaskTitleMaxLines,
    overflow = TextOverflow.Ellipsis,
)

@Composable
private fun AllDoneCard(doneToday: Int) {
    Surface(
        shape = AppShapeTokens.Group,
        color = AppSurface.card(),
        modifier = RowInset.fillMaxWidth().testTag("my_day_all_done"),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AppDimens.SpacingXs),
            modifier = Modifier.fillMaxWidth().padding(AppDimens.SpacingXl),
        ) {
            GistiCloud(width = 104.dp, mood = GistiCloudMood.Happy, animated = true)
            Text(
                text = stringResource(Res.string.my_day_finished),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = AppDimens.SpacingSm),
            )
            Text(
                text = pluralStringResource(Res.plurals.my_day_done_today, doneToday, doneToday),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Row inset, check and gap: the text starts where it starts in the Inbox. */
private val LeadingSlot = AppDensity.GroupRowPaddingHorizontal + AppDensity.RoundCheckboxBox + AppDensity.GroupRowGap
private val UndatedRowMinHeight = 60.dp

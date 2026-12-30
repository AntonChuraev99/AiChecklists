package com.antonchuraev.homesearchchecklist.feature.home.presentation.components

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.next_task_mark_done
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.components.AppRoundCheckbox
import com.antonchuraev.homesearchchecklist.desingsystem.components.GroupPosition
import com.antonchuraev.homesearchchecklist.desingsystem.components.ProjectMarkCaption
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupEdgePadding
import com.antonchuraev.homesearchchecklist.desingsystem.components.groupSegment
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDensity
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTextStyles
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.checklistDisplayName
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.MyDayTask
import org.jetbrains.compose.resources.stringResource

/**
 * One reminder of a day, for My day and the Calendar: the check, the task, the time at the end, like a row
 * of the Inbox. It is a segment of its group's card. A list's own reminder and a folder cannot be done, so
 * they show what they are instead.
 *
 * @param due null for a done row: it is no longer due.
 * @param onToggle null where the check has nothing to change.
 * @param showProject the project's mark and name in the second line; the Inbox is not named.
 */
@Composable
internal fun DayTaskRow(
    task: MyDayTask,
    due: TaskWhen?,
    position: GroupPosition,
    onToggle: ((Boolean) -> Unit)?,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    done: Boolean = false,
    folder: Boolean = false,
    showProject: Boolean = false,
) {
    val title = task.title ?: checklistDisplayName(task.checklistName, task.isInbox)
    val anchor = rememberRowTextAnchor()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .groupSegment(position)
            .groupEdgePadding(position)
            .height(IntrinsicSize.Min)
            .heightIn(min = AppDensity.GroupRowMinHeight),
    ) {
        if (onToggle != null && task.itemId != null && !folder) {
            val markDone = stringResource(Res.string.next_task_mark_done, title)
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier
                    .width(DayTaskTextStart)
                    .fillMaxHeight()
                    .toggleable(value = done, role = Role.Checkbox, onValueChange = onToggle)
                    .semantics { contentDescription = markDone }
                    .padding(start = AppDensity.GroupRowPaddingHorizontal),
            ) { AppRoundCheckbox(checked = done, important = task.priority > 0, modifier = anchor.follower) }
        } else {
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier.width(DayTaskTextStart).padding(start = AppDensity.GroupRowPaddingHorizontal),
            ) {
                Icon(
                    imageVector = if (folder) Icons.Outlined.FolderOpen else Icons.Outlined.FormatListBulleted,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = anchor.follower.size(AppDensity.RoundCheckboxBox),
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clickable(role = Role.Button, onClick = onOpen)
                .padding(vertical = AppDensity.GroupRowPaddingVertical)
                .padding(end = AppDensity.GroupRowPaddingHorizontal),
        ) {
            // A list's own row is already titled with the list.
            val named = showProject && !task.isInbox && task.title != null
            // The project's mark sets its name off from the time; a project without one gets the line's own dot.
            val marked = task.colorIndex != null || !task.emoji.isNullOrBlank()
            GroupedRowText(
                due = due,
                anchor = anchor,
                place = if (named && !marked) checklistDisplayName(task.checklistName, isInbox = false) else null,
                extras = if (named && marked) {
                    { ProjectCaption(task) }
                } else {
                    null
                },
            ) {
                WordCutText(
                    text = title,
                    style = AppTextStyles.taskTitle.let {
                        it.copy(
                            fontWeight = if (due?.tone == DueTone.Next) FontWeight.SemiBold else it.fontWeight,
                            textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None,
                        )
                    },
                    color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    maxLines = GroupedTaskTitleMaxLines,
                    onTextLayout = anchor.onTitleLayout,
                )
            }
        }
    }
}

@Composable
private fun RowScope.ProjectCaption(task: MyDayTask) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f, fill = false)) {
        ProjectMarkCaption(task.colorIndex, task.emoji, Modifier.padding(end = CaptionGap))
        Text(
            text = checklistDisplayName(task.checklistName, isInbox = false),
            style = AppTextStyles.rowTime,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** [taskWhen] of one reminder of a day. */
@Composable
internal fun MyDayTask.taskWhen(
    nowMillis: Long,
    nearest: Boolean = false,
    lateWord: Boolean = true,
    dayInHeading: Boolean = false,
): TaskWhen? = taskWhen(
    dueAt = dueAt,
    repeatRule = repeatRule?.takeIf { isRecurring },
    repeatTimeOfDayMinutes = null,
    alarmEnabled = alarmEnabled,
    nowMillis = nowMillis,
    nearest = nearest,
    lateWord = lateWord,
    dayInHeading = dayInHeading,
)

/** Row inset, check and gap: the text starts where it starts in the Inbox. */
internal val DayTaskTextStart = AppDensity.GroupRowPaddingHorizontal + AppDensity.RoundCheckboxBox + AppDensity.GroupRowGap
private val CaptionGap = 6.dp

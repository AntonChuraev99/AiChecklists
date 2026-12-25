package com.antonchuraev.homesearchchecklist.feature.home.presentation.components

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.inbox_section_overdue
import aichecklists.core.designsystem.generated.resources.next_task_now
import aichecklists.core.designsystem.generated.resources.task_in_hours
import aichecklists.core.designsystem.generated.resources.task_in_minutes
import aichecklists.core.designsystem.generated.resources.task_minutes_ago
import aichecklists.core.designsystem.generated.resources.task_reminder_off
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppDimens
import com.antonchuraev.homesearchchecklist.desingsystem.theme.AppTextStyles
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiSchedule
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiScheduleState
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.DueLabelForm
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.dayPart
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.dueLabelSpec
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.isRepeat
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.label
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.timePart
import com.antonchuraev.homesearchchecklist.feature.home.presentation.inbox.dueAtMillis
import com.antonchuraev.homesearchchecklist.feature.home.presentation.nexttask.RelativeDue
import com.antonchuraev.homesearchchecklist.feature.home.presentation.nexttask.relativeDue
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** How loud a row's date is. */
internal enum class DueTone {
    /** An ordinary date: `onSurfaceVariant`. */
    Quiet,

    /** The nearest task of the day: the one blue time of the list, and a bolder title. */
    Next,

    /** The time has passed: terracotta, and always the word next to it or in the heading above. */
    Late,
}

/**
 * When a task is due, in the words a grouped row shows ([GroupedRowText]).
 *
 * @property time the end of the row: the clock time, or the date when there is none to show.
 * @property note the second line: "In 40 minutes", "Overdue", "Tomorrow", "Daily"; null = one line.
 * @property alarmOff the task has a date, but nothing will ring. The exception is what gets an icon; a
 *   working reminder shows none.
 */
@Immutable
internal data class TaskWhen(
    val time: String,
    val note: String?,
    val tone: DueTone = DueTone.Quiet,
    val alarmOff: Boolean = false,
)

/**
 * [TaskWhen] of this item, or null when it has nothing to say: undated, or done (a done task keeps its
 * date for an untick, but is no longer due).
 *
 * @param nearest the page's next task: blue time and how long is left. The caller picks it (`pickNextTask`).
 * @param lateWord false when a heading above already says "Overdue".
 * @param compact the user's compact lists: a day goes next to the time instead of a line of its own.
 */
@Composable
internal fun ChecklistFillItem.taskWhen(
    nowMillis: Long,
    nearest: Boolean = false,
    lateWord: Boolean = true,
    compact: Boolean = false,
): TaskWhen? {
    if (checked) return null
    val spec = dueLabelSpec(nowMillis = nowMillis) ?: return null
    val dueAt = dueAtMillis()
    val late = !nearest && (spec.state == GistiScheduleState.Overdue || (dueAt != null && dueAt < nowMillis))
    val clock = spec.form.timePart()
    val dayInTime = clock != null && compact && !spec.form.isRepeat
    return TaskWhen(
        time = when {
            clock == null -> spec.form.dayPart().orEmpty()
            dayInTime && spec.form !is DueLabelForm.Today -> spec.form.label()
            else -> clock
        },
        note = listOfNotNull(
            if (nearest && dueAt != null && !compact) relativeDueLongText(dueAt, nowMillis) else null,
            if (late && lateWord) stringResource(Res.string.inbox_section_overdue) else null,
            if (clock != null && !dayInTime) spec.form.dayPart() else null,
        ).joinToString(NoteSeparator).takeIf { it.isNotEmpty() },
        tone = when {
            nearest -> DueTone.Next
            late -> DueTone.Late
            else -> DueTone.Quiet
        },
        alarmOff = !alarmEnabled,
    )
}

/** "In 40 minutes" / "In 3 hours" / "20 minutes ago" / "Now": the full words, a row has the room. */
@Composable
internal fun relativeDueLongText(dueAt: Long, nowMillis: Long): String = when (val due = relativeDue(dueAt, nowMillis)) {
    RelativeDue.Now -> stringResource(Res.string.next_task_now)
    is RelativeDue.InMinutes -> pluralStringResource(Res.plurals.task_in_minutes, due.minutes, due.minutes)
    is RelativeDue.InHours -> pluralStringResource(Res.plurals.task_in_hours, due.hours, due.hours)
    is RelativeDue.MinutesAgo -> pluralStringResource(Res.plurals.task_minutes_ago, due.minutes, due.minutes)
}

/**
 * Everything of a grouped row to the right of its checkbox: the [title], a second line, the time at the
 * end. One anatomy for the Inbox, My day and the project screen.
 *
 * ⛔ Nothing here is clickable: the rows lay their 30/70 zones over it.
 *
 * From font scale 1.5 the time moves to the start of the second line, where it wraps instead of taking a
 * third of the title's width.
 *
 * @param extras read-only marks after the second line's text (attachments, source).
 */
@Composable
internal fun RowScope.GroupedRowText(
    due: TaskWhen?,
    modifier: Modifier = Modifier,
    extras: (@Composable RowScope.() -> Unit)? = null,
    title: @Composable () -> Unit,
) {
    val stacked = LocalDensity.current.fontScale >= StackedFontScale
    Column(modifier.weight(1f)) {
        title()
        val timeBelow = due != null && stacked
        if (due?.note != null || timeBelow || extras != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingSm),
                modifier = Modifier.padding(top = NoteTopGap),
            ) {
                if (due != null && timeBelow && due.alarmOff) AlarmOffIcon()
                if (due?.note != null || timeBelow) {
                    val timeColor = due.tone.timeColor()
                    Text(
                        text = buildAnnotatedString {
                            if (timeBelow) {
                                withStyle(SpanStyle(color = timeColor, fontWeight = due.tone.timeWeight())) { append(due.time) }
                                if (due.note != null) append(NoteSeparator)
                            }
                            due.note?.let(::append)
                        },
                        style = AppTextStyles.rowTime,
                        color = if (due.tone == DueTone.Late) timeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                extras?.invoke(this)
            }
        }
    }
    if (due != null && !stacked) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimens.SpacingXs),
            modifier = Modifier.padding(start = AppDimens.SpacingMd),
        ) {
            if (due.alarmOff) AlarmOffIcon()
            Text(
                text = due.time,
                style = AppTextStyles.rowTime,
                fontWeight = due.tone.timeWeight(),
                color = due.tone.timeColor(),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/** How many files a task holds, as quiet as the rest of the second line. */
@Composable
internal fun RowAttachments(count: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Outlined.AttachFile,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(MarkSize),
        )
        Text(
            text = count.toString(),
            style = AppTextStyles.rowTime,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AlarmOffIcon() = Icon(
    imageVector = Icons.Outlined.NotificationsOff,
    contentDescription = stringResource(Res.string.task_reminder_off),
    tint = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.size(MarkSize),
)

@Composable
private fun DueTone.timeColor(): Color = when (this) {
    DueTone.Quiet -> MaterialTheme.colorScheme.onSurfaceVariant
    DueTone.Next -> MaterialTheme.colorScheme.primary
    DueTone.Late -> GistiSchedule.overdueContent
}

private fun DueTone.timeWeight(): FontWeight? = if (this == DueTone.Next) FontWeight.Bold else null

private const val NoteSeparator = " · "
private const val StackedFontScale = 1.5f
private val NoteTopGap = 1.dp
private val MarkSize = 16.dp

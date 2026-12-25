package com.antonchuraev.homesearchchecklist.feature.home.presentation.nexttask

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.next_task_in_hours
import aichecklists.core.designsystem.generated.resources.next_task_in_minutes
import aichecklists.core.designsystem.generated.resources.next_task_minutes_ago
import aichecklists.core.designsystem.generated.resources.next_task_now
import aichecklists.core.designsystem.generated.resources.next_task_time_in_hours
import aichecklists.core.designsystem.generated.resources.next_task_time_in_minutes
import aichecklists.core.designsystem.generated.resources.next_task_time_minutes_ago
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiColors
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodayViewModel
import org.jetbrains.compose.resources.stringResource

/** "In 40 min" / "In 3 h" / "20 min ago" / "Now". */
@Composable
internal fun relativeDueText(dueAt: Long, nowMillis: Long): String = when (val due = relativeDue(dueAt, nowMillis)) {
    RelativeDue.Now -> stringResource(Res.string.next_task_now)
    is RelativeDue.InMinutes -> stringResource(Res.string.next_task_in_minutes, due.minutes)
    is RelativeDue.InHours -> stringResource(Res.string.next_task_in_hours, due.hours)
    is RelativeDue.MinutesAgo -> stringResource(Res.string.next_task_minutes_ago, due.minutes)
}

/** The compact card's one line: "17:00, in 40 min". */
@Composable
internal fun timeWithRelativeText(dueAt: Long, nowMillis: Long): String {
    val time = TodayViewModel.formatTime(dueAt)
    return when (val due = relativeDue(dueAt, nowMillis)) {
        RelativeDue.Now -> time
        is RelativeDue.InMinutes -> stringResource(Res.string.next_task_time_in_minutes, time, due.minutes)
        is RelativeDue.InHours -> stringResource(Res.string.next_task_time_in_hours, time, due.hours)
        is RelativeDue.MinutesAgo -> stringResource(Res.string.next_task_time_minutes_ago, time, due.minutes)
    }
}

/** The card wears its list's colour; the system Inbox has the brand blue. */
internal fun nextTaskColor(checklistId: Long, isInbox: Boolean, colorIndex: Int?): Color =
    if (isInbox) GistiColors.inboxSolid else GistiColors.projectSolid(checklistId, colorIndex)

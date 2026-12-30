package com.antonchuraev.homesearchchecklist.feature.home.presentation.nexttask

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.antonchuraev.homesearchchecklist.desingsystem.theme.GistiColors
import com.antonchuraev.homesearchchecklist.feature.home.presentation.components.relativeDueLongText
import com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodayViewModel

/** The next task's one line: "17:00, in 40 minutes". */
@Composable
internal fun timeWithRelativeText(dueAt: Long, nowMillis: Long): String {
    val time = TodayViewModel.formatTime(dueAt)
    if (relativeDue(dueAt, nowMillis) == RelativeDue.Now) return time
    return "$time, " + relativeDueLongText(dueAt, nowMillis).replaceFirstChar { it.lowercase() }
}

/** The card wears its list's colour; the system Inbox has the brand blue. */
internal fun nextTaskColor(checklistId: Long, isInbox: Boolean, colorIndex: Int?): Color =
    if (isInbox) GistiColors.inboxSolid else GistiColors.projectSolid(checklistId, colorIndex)

/** Where "Move to 09:40" moves the task: the very [oneHourLater] the button then runs. */
internal fun nextTaskLaterTime(dueAt: Long, nowMillis: Long): String = TodayViewModel.formatTime(oneHourLater(dueAt, nowMillis))

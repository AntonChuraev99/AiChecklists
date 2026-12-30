package com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder

import aichecklists.core.designsystem.generated.resources.Res
import aichecklists.core.designsystem.generated.resources.due_absolute_date_time
import aichecklists.core.designsystem.generated.resources.reminder_when_date
import aichecklists.core.designsystem.generated.resources.reminder_when_today
import aichecklists.core.designsystem.generated.resources.reminder_when_tomorrow
import androidx.compose.runtime.Composable
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.DueLabelForm
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.dateForm
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.dayPart
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.label
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.format.resolveDueLabel
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.stringResource

/** "today at 18:00", "tomorrow at 09:00", "Mon, Dec 29 at 09:00", for the middle of a sentence. */
@Composable
internal fun reminderWhenText(atMillis: Long, nowMillis: Long, timeZone: TimeZone): String {
    val time = clockTime(atMillis, timeZone)
    val form = resolveDueLabel(reminderAt = atMillis, repeatRule = null, nowMillis = nowMillis, timeZone = timeZone)?.form
    val date = reminderDateText(atMillis, nowMillis, timeZone)
    return when (form) {
        is DueLabelForm.Today -> stringResource(Res.string.reminder_when_today, time)
        is DueLabelForm.Tomorrow -> stringResource(Res.string.reminder_when_tomorrow, time)
        is DueLabelForm.ThisWeek -> {
            val day = stringResource(Res.string.due_absolute_date_time, form.dayPart().orEmpty(), date)
            stringResource(Res.string.reminder_when_date, day, time)
        }
        else -> stringResource(Res.string.reminder_when_date, date, time)
    }
}

/** "Dec 29"; one of another year is "Dec 29, 2027". */
@Composable
internal fun reminderDateText(atMillis: Long, nowMillis: Long, timeZone: TimeZone): String =
    dateForm(localDate(atMillis, timeZone), today = localDate(nowMillis, timeZone)).label()

/** Like [resolveRepeatSummaryLabel], but "every 2 weeks" is not lost when week days are chosen too. */
@Composable
internal fun fullRepeatLabel(config: PendingRepeatConfig): String {
    val days = resolveRepeatSummaryLabel(config)
    if (config.type != RepeatType.WEEKLY || config.interval == 1 || config.weekDays.isEmpty()) return days
    return stringResource(
        Res.string.due_absolute_date_time,
        resolveRepeatSummaryLabel(config.copy(weekDays = emptySet())),
        days,
    )
}

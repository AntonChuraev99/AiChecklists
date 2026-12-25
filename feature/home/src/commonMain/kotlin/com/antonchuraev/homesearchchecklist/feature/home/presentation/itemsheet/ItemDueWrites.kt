package com.antonchuraev.homesearchchecklist.feature.home.presentation.itemsheet

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ItemReminderChange
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler.ItemReminderWriter

/**
 * A due tile's write, one for every host of the task sheet. A date without an alarm stays one when it is
 * moved: the switch beside it says so.
 */
internal suspend fun ItemReminderWriter.moveDate(
    checklistId: Long,
    fill: ChecklistFill,
    item: ChecklistFillItem,
    at: Long,
    source: String,
) = writeAll(checklistId, fill, listOf(ItemReminderChange(item, at, alarmEnabled = item.alarmEnabled)), source)

/**
 * The "Remind me" switch: the date stays, only its alarm goes. False when [item] has no one-shot date:
 * nothing would move a silent series to its next occurrence, so the hosts take a series off instead.
 */
internal suspend fun ItemReminderWriter.switchAlarm(
    checklistId: Long,
    fill: ChecklistFill,
    item: ChecklistFillItem,
    enabled: Boolean,
    nowMillis: Long,
    source: String,
): Boolean {
    val at = item.reminderAt
    if (at == null || item.repeatRule != null) return false
    writeAll(
        checklistId = checklistId,
        fill = fill,
        changes = listOf(ItemReminderChange(item, at, alarmEnabled = enabled, ring = enabled && at > nowMillis)),
        // Its own source: muting a date is not setting a reminder.
        source = source + if (enabled) "_alarm_on" else "_alarm_off",
    )
    return true
}

/** A repeat taken off by the switch, saved again as it was; the count of its occurrences starts over. */
internal suspend fun ItemReminderWriter.putSeriesBack(
    checklistId: Long,
    fill: ChecklistFill,
    item: ChecklistFillItem,
    series: ChecklistFillItem,
    source: String,
) = write(
    checklistId = checklistId,
    fill = fill,
    target = item.withAlarmEnabled(true),
    reminderAt = null,
    source = source,
    repeatRule = series.repeatRule,
    repeatTimeOfDayMinutes = series.repeatTimeOfDayMinutes,
    fullScreen = series.reminderFullScreen,
)

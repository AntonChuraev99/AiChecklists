package com.antonchuraev.homesearchchecklist.feature.checklist.domain.scheduler

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.afterTick
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.repeatDueAt

/**
 * The ONE tick of an item: returns the item to store and brings its alarms in line with it. Every
 * surface that ticks goes through here (Inbox, desk, list screen, fill screen, widget, chat).
 *
 * - tick: alarms are cancelled, the reminder fields stay on the item. A repeating task is done for its day only, so
 *   the alarm of its next one is set at once: nobody may open the app until then;
 * - untick: the reminder is back, and an alarm is set for what is still ahead, unless the user turned
 *   the alarm off ([ChecklistFillItem.alarmEnabled]). A past date stays a date with no alarm.
 *
 * The caller persists the returned item. Same state as before (double tap) changes nothing.
 */
fun ChecklistReminderScheduler.applyItemCheck(
    checklistId: Long,
    fillId: Long,
    item: ChecklistFillItem,
    checked: Boolean,
    nowMillis: Long,
): ChecklistFillItem {
    if (item.checked == checked) return item
    val updated = item.afterTick(checked, nowMillis)
    if (checked) cancelItemAlarms(checklistId, fillId, item)
    armItemAlarms(checklistId, fillId, updated, nowMillis)
    return updated
}

/** Cancels both alarms of [item]; does nothing for an item that carries no reminder. */
fun ChecklistReminderScheduler.cancelItemAlarms(checklistId: Long, fillId: Long, item: ChecklistFillItem) {
    if (!item.hasActiveReminder) return
    cancelItemReminder(checklistId, fillId, item.id)
    cancelItemRepeat(checklistId, fillId, item.id)
}

/** Sets the alarms of what is still ahead of [item]; of a done one only the repeat's next round is. */
internal fun ChecklistReminderScheduler.armItemAlarms(
    checklistId: Long,
    fillId: Long,
    item: ChecklistFillItem,
    nowMillis: Long,
) {
    if (!item.alarmEnabled) return
    item.reminderAt?.takeIf { !item.checked && it > nowMillis }?.let { scheduleItemReminder(checklistId, fillId, item.id, it) }
    item.repeatDueAt()?.takeIf { it > nowMillis }?.let { scheduleItemRepeat(checklistId, fillId, item.id, it) }
}

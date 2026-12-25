package com.antonchuraev.homesearchchecklist.notification

import android.content.Context
import android.os.Build
import android.text.format.DateFormat
import com.antonchuraev.aichecklists.R
import com.antonchuraev.homesearchchecklist.core.common.api.AnalyticsEvents
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.Checklist
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFill
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.RepeatSummary
import com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder.toRepeatSummary
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import java.text.DateFormatSymbols
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** What can be done with a reminder without opening the app; [wire] is its name in analytics. */
internal enum class ReminderAction(val wire: String) {
    Done(AnalyticsEvents.Reminder.ACTION_DONE),
    InAnHour(AnalyticsEvents.Reminder.ACTION_IN_1_HOUR),
    Tomorrow(AnalyticsEvents.Reminder.ACTION_TOMORROW),
    PutBack(AnalyticsEvents.Reminder.ACTION_PUT_BACK),
    Undo(AnalyticsEvents.Reminder.ACTION_UNDO),
}

/** What a reminder is about; [wire] is its name in analytics. */
internal enum class ReminderKind(val wire: String, val repeats: Boolean = false) {
    Task(AnalyticsEvents.Reminder.TARGET_TASK),
    RepeatingTask(AnalyticsEvents.Reminder.TARGET_REPEATING_TASK, repeats = true),
    Folder(AnalyticsEvents.Reminder.TARGET_FOLDER),
    RepeatingFolder(AnalyticsEvents.Reminder.TARGET_FOLDER, repeats = true),
    List(AnalyticsEvents.Reminder.TARGET_LIST),
    RepeatingList(AnalyticsEvents.Reminder.TARGET_REPEATING_LIST, repeats = true),
}

internal fun reminderKindOf(checklist: Checklist, item: ChecklistFillItem?): ReminderKind = when {
    item == null -> if (checklist.repeatRule != null) ReminderKind.RepeatingList else ReminderKind.List
    checklist.hasFolderRow(item) -> if (item.repeatRule != null) ReminderKind.RepeatingFolder else ReminderKind.Folder
    else -> if (item.repeatRule != null) ReminderKind.RepeatingTask else ReminderKind.Task
}

/**
 * The buttons of a reminder, in their order. Only a task can be ticked. What repeats is not offered
 * "Tomorrow": only this occurrence would move, onto or past the next one.
 *
 * @param canMove false when there is nothing to be reminded of again, or a date ahead that a move would overwrite.
 */
internal fun reminderActions(kind: ReminderKind, canMove: Boolean): List<ReminderAction> = buildList {
    if (kind == ReminderKind.Task || kind == ReminderKind.RepeatingTask) add(ReminderAction.Done)
    if (canMove) {
        add(ReminderAction.InAnHour)
        if (!kind.repeats) add(ReminderAction.Tomorrow)
    }
}

/** When the reminder rings again: on a full minute, so that it rings when the answer says it will. */
internal fun ReminderAction.movesTo(now: Instant, zone: TimeZone): Instant = when (this) {
    ReminderAction.InAnHour -> {
        val millis = (now + 1.hours).toEpochMilliseconds()
        Instant.fromEpochMilliseconds(millis - millis % MINUTE_MILLIS)
    }
    ReminderAction.Tomorrow ->
        now.toLocalDateTime(zone).date.plus(1, DateTimeUnit.DAY).atTime(TomorrowAt).toInstant(zone)
    else -> error("$this moves nothing")
}

/** What the notification of a reminder says and offers. */
internal data class ReminderContent(
    val kind: ReminderKind,
    val title: String,
    val text: String,
    val actions: List<ReminderAction>,
    val fullScreen: Boolean,
)

/** @param context in the language chosen in the app. */
internal fun taskReminderContent(context: Context, checklist: Checklist, item: ChecklistFillItem, nowMillis: Long): ReminderContent {
    val kind = reminderKindOf(checklist, item)
    val listName = checklist.shownName(context)
    val repeat = item.repeatRule?.let { repeatText(context, it) }
    val task = item.text.oneLine()
    return ReminderContent(
        kind = kind,
        title = task.ifEmpty { listName },
        text = listOfNotNull(listName.takeIf { task.isNotEmpty() }, repeat).filter { it.isNotEmpty() }.joinToString(" · "),
        actions = reminderActions(kind, canMove = item.reminderAt?.let { dueIsAhead(it, nowMillis) } != true),
        fullScreen = item.reminderFullScreen,
    )
}

/** @param context in the language chosen in the app. */
internal fun listReminderContent(context: Context, checklist: Checklist, fill: ChecklistFill?, nowMillis: Long): ReminderContent {
    val kind = reminderKindOf(checklist, item = null)
    // A folder's row can never be ticked: counted, it would be left forever.
    val tasks = fill?.items.orEmpty().filterNot { checklist.hasFolderRow(it) }
    val left = tasks.count { !it.checked }
    val allDone = tasks.isNotEmpty() && left == 0
    return ReminderContent(
        kind = kind,
        title = checklist.shownName(context),
        text = when {
            tasks.isEmpty() -> context.getString(R.string.reminder_notification_tap)
            allDone -> context.getString(R.string.reminder_all_completed)
            else -> context.getString(R.string.reminder_list_left, left, tasks.size)
        },
        actions = reminderActions(kind, canMove = !allDone && checklist.reminderAt?.let { dueIsAhead(it, nowMillis) } != true),
        fullScreen = checklist.reminderFullScreen,
    )
}

/** "I'll remind you at 20:00"; another day is named. */
internal fun movedText(context: Context, to: Instant, now: Instant, zone: TimeZone): String {
    val sameDay = to.toLocalDateTime(zone).date == now.toLocalDateTime(zone).date
    val text = if (sameDay) R.string.reminder_snoozed else R.string.reminder_snoozed_tomorrow
    return context.getString(text, timeText(context, to))
}

private fun timeText(context: Context, at: Instant): String {
    val date = Date(at.toEpochMilliseconds())
    val locale = context.resources.configuration.locales[0]
    // Hindi says the part of the day before the hour ("रात 8:00 बजे"), not "pm" after it. Older systems cannot.
    if (locale.language == "hi" && !DateFormat.is24HourFormat(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        return android.icu.text.DateFormat.getInstanceForSkeleton("Bhmm", locale).format(date)
    }
    return DateFormat.getTimeFormat(context).format(date)
}

/** "every Saturday", "Mon, Wed": follows the list's name, so it starts with a small letter where the language has one. */
internal fun repeatText(context: Context, rule: ReminderRepeatRule): String {
    fun every(plural: Int, count: Int) = context.resources.getQuantityString(plural, count, count)
    return when (val summary = rule.toRepeatSummary()) {
        RepeatSummary.Daily -> context.getString(R.string.reminder_every_day)
        RepeatSummary.Weekly -> context.getString(R.string.reminder_every_week)
        RepeatSummary.Monthly -> context.getString(R.string.reminder_every_month)
        RepeatSummary.Yearly -> context.getString(R.string.reminder_every_year)
        RepeatSummary.Weekdays -> context.getString(R.string.reminder_every_working_day)
        RepeatSummary.Biweekly -> every(R.plurals.reminder_every_n_weeks, 2)
        RepeatSummary.Quarterly -> every(R.plurals.reminder_every_n_months, 3)
        is RepeatSummary.EveryNDays -> every(R.plurals.reminder_every_n_days, summary.days)
        is RepeatSummary.EveryNWeeks -> every(R.plurals.reminder_every_n_weeks, summary.weeks)
        is RepeatSummary.EveryNMonths -> every(R.plurals.reminder_every_n_months, summary.months)
        is RepeatSummary.EveryNYears -> every(R.plurals.reminder_every_n_years, summary.years)
        is RepeatSummary.OnWeekDays -> if (summary.isoDays.size == 1) {
            // With an interval of its own the rule skips weeks: "every Saturday" would be a lie.
            if (rule.interval == 1) {
                context.resources.getStringArray(R.array.reminder_every_weekday)[summary.isoDays.single() - 1]
            } else {
                every(R.plurals.reminder_every_n_weeks, rule.interval)
            }
        } else {
            val names = DateFormatSymbols.getInstance(context.resources.configuration.locales[0] ?: Locale.getDefault()).shortWeekdays
            // ISO 1..7 is Monday..Sunday, Calendar's 1..7 is Sunday..Saturday.
            summary.isoDays.joinToString(", ") { names[if (it == 7) Calendar.SUNDAY else it + 1] }
        }
    }
}

/** The stored name of the Inbox is frozen in the language that created it. */
private fun Checklist.shownName(context: Context): String =
    if (isInbox) context.getString(R.string.morning_summary_inbox) else name.oneLine()

private fun String.oneLine(): String {
    val clean = trim().replace(Whitespace, " ")
    if (clean.length <= MAX_TEXT) return clean
    // Never in the middle of an emoji.
    return clean.take(if (clean[MAX_TEXT - 1].isHighSurrogate()) MAX_TEXT - 1 else MAX_TEXT)
}

private val Whitespace = Regex("\\s+")
private const val MAX_TEXT = 200
private const val MINUTE_MILLIS = 60_000L
private val TomorrowAt = LocalTime(9, 0)

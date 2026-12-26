package com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ChecklistFillItem
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatEndCondition
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

enum class ReminderTab { ONCE, REPEAT }

/**
 * Groups all mutable repeat configuration fields into a single object.
 * Null when repeat tab is not active; non-null with defaults when open.
 */
data class PendingRepeatConfig(
    val type: RepeatType = RepeatType.DAILY,
    val interval: Int = 1,
    val weekDays: Set<Int> = emptySet(),
    val endCondition: RepeatEndCondition = RepeatEndCondition.Never,
    val resetChecks: Boolean = false,
    val isCustom: Boolean = false,
    val timeHour: Int = 9,
    val timeMinute: Int = 0,
    val start: RepeatStart? = null,
) {
    /** The moment whose day the first ring is counted from; null = from today. */
    val startAt: Long?
        get() = start?.takeIf { it.onlyWhile?.sameCadenceAs(toRule()) != false }?.at

    fun toRule(): ReminderRepeatRule = ReminderRepeatRule(
        type = type,
        interval = interval,
        weekDays = weekDays.takeIf { it.isNotEmpty() && type == RepeatType.WEEKLY },
        endCondition = endCondition,
        resetChecks = resetChecks
    )
}

/**
 * Where a repeat starts when that is not today: the task's own date for a new one, the next occurrence for a
 * stored one. Only the day counts, the time is the one chosen in the sheet.
 *
 * @property onlyWhile the stored rule: once "how often" is another, the repeat is a new one and starts anew.
 */
data class RepeatStart(val at: Long, val onlyWhile: ReminderRepeatRule? = null)

private fun ReminderRepeatRule.sameCadenceAs(other: ReminderRepeatRule): Boolean =
    type == other.type && interval == other.interval && weekDays.orEmpty() == other.weekDays.orEmpty()

/**
 * What the repeat editor of [item] opens with: the stored rule, else a new "every day" out of the task's date
 * when that is ahead of [nowMillis], with its time; else "every day" at 09:00.
 */
fun repeatSeedOf(
    item: ChecklistFillItem?,
    nowMillis: Long = Clock.System.now().toEpochMilliseconds(),
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
): PendingRepeatConfig {
    item?.let(::repeatConfigOf)?.let { return it }
    val at = item?.reminderAt?.takeIf { it > nowMillis } ?: return PendingRepeatConfig()
    val time = Instant.fromEpochMilliseconds(at).toLocalDateTime(timeZone).time
    return PendingRepeatConfig(timeHour = time.hour, timeMinute = time.minute, start = RepeatStart(at))
}

/**
 * Seeds the repeat editor from the rule already stored on [item], or null when it carries none.
 *
 * Reading the stored rule back is what makes the repeat tab an EDITOR rather than a fresh form:
 * without it, opening "every 2 weeks on Tue" and saving turns it into the default "every day".
 */
fun repeatConfigOf(
    item: ChecklistFillItem,
    defaultTimeOfDayMinutes: Int = DEFAULT_REPEAT_TIME_MINUTES,
): PendingRepeatConfig? {
    val rule = item.repeatRule ?: return null
    val minutes = item.repeatTimeOfDayMinutes ?: defaultTimeOfDayMinutes
    return PendingRepeatConfig(
        type = rule.type,
        interval = rule.interval,
        weekDays = rule.weekDays ?: emptySet(),
        endCondition = rule.endCondition,
        resetChecks = rule.resetChecks,
        // "Custom" is what makes the interval / weekday controls visible again, so a rule that only a
        // custom setup could have produced must reopen in that mode.
        isCustom = rule.interval > 1 || !rule.weekDays.isNullOrEmpty(),
        timeHour = minutes / 60,
        timeMinute = minutes % 60,
        start = item.repeatNextAt?.takeIf { rule.dependsOnItsStart() }?.let { RepeatStart(it, onlyWhile = rule) },
    )
}

/** "Every day" and "on Mondays" fall on the same days from any start; "every month" and "every 2 days" do not. */
private fun ReminderRepeatRule.dependsOnItsStart(): Boolean =
    interval > 1 || (type != RepeatType.DAILY && weekDays.isNullOrEmpty())

/** 09:00 — the repeat editor's default time when the stored rule carries none. */
private const val DEFAULT_REPEAT_TIME_MINUTES = 9 * 60

/**
 * State for the shared [ReminderSheet] composable.
 *
 * When [isLocked] is true the sheet renders a locked-paywall banner instead of the normal
 * tab content. The caller sets [lockedAtLimit]; the sheet itself only
 * displays UI and calls back through [ReminderSheetCallbacks.onUpgradeClick] /
 * [ReminderSheetCallbacks.onDismiss].
 */
data class ReminderSheetState(
    val activeTab: ReminderTab = ReminderTab.ONCE,
    val currentReminder: Long? = null,
    val currentRepeatRule: ReminderRepeatRule? = null,
    val pendingRepeatConfig: PendingRepeatConfig? = null,
    val showEndConditionPicker: Boolean = false,
    /** The free reminder limit the user has reached, named on the sheet. Null = not locked. */
    val lockedAtLimit: Int? = null,
    /**
     * When true, renders the "full-screen reminder" switch (alarm-style delivery over the lock screen):
     * on Once, and on the "More" page of Repeat. False where there is no stored row to keep it yet.
     */
    val showFullScreenOption: Boolean = false,
    /** Current value of the full-screen-reminder toggle (only meaningful when [showFullScreenOption]). */
    val fullScreenEnabled: Boolean = false,
    /**
     * "Arrives on this phone" row: on Once, and on the "More" page of Repeat. Null = no row, the
     * default for a caller that does not wire it.
     */
    val delivery: ReminderDeliveryRowUi? = null,
) {
    val isLocked: Boolean get() = lockedAtLimit != null
}

/**
 * Callbacks for the shared [ReminderSheet] composable.
 *
 * [onUpgradeClick] is called when the user taps "Become Pro" inside the locked banner.
 * Defaults to no-op so existing call-sites (e.g. onboarding) don't need to change.
 */
data class ReminderSheetCallbacks(
    // Tab
    val onTabSelected: (ReminderTab) -> Unit,
    // Once tab
    val onPresetSelected: (Long) -> Unit,
    val onCustomDateRequested: () -> Unit,
    val onRemoveReminder: () -> Unit,
    // Repeat tab
    val onSmartPresetSelected: (PendingRepeatConfig) -> Unit,
    val onRepeatIntervalChanged: (Int) -> Unit,
    val onWeekDayToggled: (Int) -> Unit,
    val onResetChecksToggled: (Boolean) -> Unit,
    val onRepeatTimeChanged: (Int, Int) -> Unit,
    val onEndConditionClick: () -> Unit,
    val onEndConditionSelected: (RepeatEndCondition) -> Unit,
    val onDismissEndCondition: () -> Unit,
    val onSaveRepeat: () -> Unit,
    val onRemoveRepeat: () -> Unit,
    // One-way export to the device calendar. Null = no row: a task that is still being written has
    // nothing to export, and a row that does nothing reads as broken.
    val onAddToCalendar: (() -> Unit)? = null,
    // Full-screen reminder toggle (per-item only). Defaults to no-op so other call-sites
    // (checklist-level, item-create, onboarding) don't need to change.
    val onFullScreenToggled: (Boolean) -> Unit = {},
    // Sheet
    val onDismiss: () -> Unit,
    // Locked paywall banner
    val onUpgradeClick: () -> Unit = {},
    // "Where all reminders go" row (ReminderSheetState.delivery). No-op defaults: unwired callers
    // compile unchanged and show no row.
    val delivery: ReminderDeliveryCallbacks = ReminderDeliveryCallbacks(),
)

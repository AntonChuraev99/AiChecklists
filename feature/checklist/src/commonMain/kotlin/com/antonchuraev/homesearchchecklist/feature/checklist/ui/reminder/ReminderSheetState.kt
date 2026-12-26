package com.antonchuraev.homesearchchecklist.feature.checklist.ui.reminder

import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.ReminderRepeatRule
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatEndCondition
import com.antonchuraev.homesearchchecklist.feature.checklist.domain.model.RepeatType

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
    val timeMinute: Int = 0
) {
    fun toRule(): ReminderRepeatRule = ReminderRepeatRule(
        type = type,
        interval = interval,
        weekDays = weekDays.takeIf { it.isNotEmpty() && type == RepeatType.WEEKLY },
        endCondition = endCondition,
        resetChecks = resetChecks
    )
}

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
    /** Not read any more: the "Now: …" line is built from [currentRepeatRule]. Callers still pass it. */
    val repeatRuleSummary: String? = null,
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
    val onRepeatTypeSelected: (RepeatType) -> Unit,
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

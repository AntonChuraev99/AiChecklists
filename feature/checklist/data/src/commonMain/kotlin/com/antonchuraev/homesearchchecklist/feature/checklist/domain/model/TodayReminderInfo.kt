package com.antonchuraev.homesearchchecklist.feature.checklist.domain.model

/**
 * A single reminder entry visible on the Today screen.
 *
 * Produced by [com.antonchuraev.homesearchchecklist.feature.checklist.domain.repository.ChecklistRepository.observeRemindersInRange].
 * The Today ViewModel maps these to [com.antonchuraev.homesearchchecklist.feature.home.presentation.today.TodayReminderItem]
 * for display.
 *
 * Two variants:
 * - [ChecklistLevel] — the checklist itself has a one-shot or recurring reminder that fires today.
 * - [ItemLevel] — a per-item reminder within a default fill fires today.
 *
 * @param reminderAt Epoch millis of the trigger (one-shot or next recurring occurrence).
 * @param priority Item priority: 0 = normal, 1 = starred. Used for sort order within each
 *   Today section (past-due / future-today): starred items float to the top of their group.
 *   Checklist-level reminders always have priority = 0 (no per-checklist starring yet).
 */
sealed interface TodayReminderInfo {

    val checklistId: Long
    val checklistName: String
    val reminderAt: Long
    val isRecurring: Boolean
    /** 0 = normal, 1 = starred. Default 0 keeps existing callers unchanged. */
    val priority: Int

    /**
     * True when the parent checklist is the system Inbox. [checklistName] is then the STORED name,
     * frozen in whatever language created the row — display code must show the localized Inbox
     * name instead (see [checklistDisplayName]).
     */
    val isInbox: Boolean

    /** Colour of the parent project ([Checklist.colorIndex]); null = not chosen. */
    val colorIndex: Int?

    /** Emoji of the parent project ([Checklist.emoji]); null = not chosen. */
    val emoji: String?

    /**
     * Repeat rule of the task or list behind this entry ("Every day", "Mondays"), null when it does not
     * repeat. Also set on a one-shot entry ([isRecurring] = false) of something that repeats as well.
     */
    val repeatRule: ReminderRepeatRule?

    /** Time of day of [repeatRule], minutes from local midnight. */
    val repeatTimeOfDayMinutes: Int?

    /**
     * Whether the task is done on this day; a done repeating one is not on its later days. Always
     * false from `observeRemindersInRange`, which leaves done tasks
     * out; see `observeRemindersInRangeWithDone`. A list-level reminder has no done state.
     */
    val isDone: Boolean

    data class ChecklistLevel(
        override val checklistId: Long,
        override val checklistName: String,
        override val reminderAt: Long,
        override val isRecurring: Boolean,
        override val priority: Int = 0,
        override val isInbox: Boolean = false,
        override val colorIndex: Int? = null,
        override val emoji: String? = null,
        override val repeatRule: ReminderRepeatRule? = null,
        override val repeatTimeOfDayMinutes: Int? = null,
    ) : TodayReminderInfo {
        override val isDone: Boolean get() = false
    }

    /**
     * @param isFolder the row is a folder of its list: it can carry a reminder but is never ticked.
     * @param alarmEnabled false = the task keeps its date, but nothing will ring.
     */
    data class ItemLevel(
        override val checklistId: Long,
        override val checklistName: String,
        val fillId: Long,
        val itemId: String,
        val itemText: String,
        override val reminderAt: Long,
        override val isRecurring: Boolean,
        override val priority: Int = 0,
        override val isInbox: Boolean = false,
        override val colorIndex: Int? = null,
        override val emoji: String? = null,
        override val repeatRule: ReminderRepeatRule? = null,
        override val repeatTimeOfDayMinutes: Int? = null,
        override val isDone: Boolean = false,
        val isFolder: Boolean = false,
        val alarmEnabled: Boolean = true,
    ) : TodayReminderInfo
}

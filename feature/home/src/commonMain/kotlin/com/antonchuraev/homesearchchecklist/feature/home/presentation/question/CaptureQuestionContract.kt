package com.antonchuraev.homesearchchecklist.feature.home.presentation.question

import androidx.compose.runtime.Immutable
import com.antonchuraev.homesearchchecklist.core.common.api.ReminderTarget

/** The question on screen. @property saving an answer is being written: the tiles do not take another one. */
@Immutable
data class CaptureQuestionUi(
    val id: Long,
    val task: ReminderTarget.Item,
    val first: ReminderChoice,
    val second: ReminderChoice,
    val saving: Boolean = false,
)

/** @property fromQuestion false = opened by "Change" in the confirmation. */
@Immutable
data class ReminderPicker(val task: ReminderTarget.Item, val fromQuestion: Boolean)

/**
 * A time that is already stored; what is left is the Android dialog, if one is needed, and the confirmation.
 *
 * @property ownTime the person set it: the confirmation offers "Change", undoing would delete what they typed.
 * @property asking the Android dialog is up, or about to be: never opened twice for one task.
 */
@Immutable
data class SavedReminder(
    val id: Long,
    val task: ReminderTarget.Item,
    val at: Long,
    val repeats: Boolean,
    val ownTime: Boolean,
    val asking: Boolean = false,
)

/**
 * "Send your plan at 8:00?"
 *
 * @property minutes the time it offers, from midnight.
 * @property picking "Other time": the time dialog is over the page.
 */
@Immutable
data class MorningQuestionUi(val minutes: Int, val picking: Boolean = false, val saving: Boolean = false)

@Immutable
data class CaptureQuestionState(
    val question: CaptureQuestionUi? = null,
    val picker: ReminderPicker? = null,
    val saved: SavedReminder? = null,
    val morning: MorningQuestionUi? = null,
) {
    /** Gisti says one thing at a time: no strip, no hint and no offer while this is true. */
    val busy: Boolean get() = question != null || picker != null || saved != null || morning != null
}

enum class CaptureQuestionAnswer { First, Second, OtherTime, NoNeed }

enum class MorningAnswer { Yes, OtherTime, NoNeed }

/** Where the question stood. */
enum class CaptureQuestionSurface(val wire: String) { Dock("dock"), List("list"), Desk("desk") }

sealed interface CaptureQuestionMessage {
    enum class Action { Undo, Change }

    /** @property action null for a repeat: a one-time picker cannot change it. */
    data class Reminding(val task: ReminderTarget.Item, val at: Long, val action: Action?) : CaptureQuestionMessage

    data class WithoutNotification(val at: Long) : CaptureQuestionMessage

    /** Onboarding asked, and the task stays without a time. */
    data object SavedWithoutReminder : CaptureQuestionMessage

    data object Failed : CaptureQuestionMessage

    /** The morning plan is on, at [minutes] from midnight. */
    data class PlanOn(val minutes: Int) : CaptureQuestionMessage

    data object PlanFailed : CaptureQuestionMessage

    /** The task called [text] was ticked meanwhile: there is nothing to remind of. */
    data class AlreadyDone(val text: String) : CaptureQuestionMessage

    /** Takes the last message off the screen: a new question is not to be read next to it. */
    data object Clear : CaptureQuestionMessage
}

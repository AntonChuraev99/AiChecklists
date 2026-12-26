package com.antonchuraev.homesearchchecklist.core.common.api

/**
 * "When should I remind you?" about a task the person has just written (SPEC first-minutes-2026-12-25, section 4).
 * Lives in the core so that onboarding can report its first task without knowing the screen that asks.
 */
interface TaskReminderQuestion {

    /**
     * Call right after the task is stored.
     *
     * @param dueAt when it rings first, null = it has no time yet. A time the person set is never asked about again.
     * @param repeats [dueAt] is the first occurrence of a repeat.
     */
    fun onTaskSaved(target: ReminderTarget.Item, dueAt: Long?, repeats: Boolean)

    /**
     * Onboarding stored [target] and asks about it itself. Written down: if the app dies before an answer, Home asks
     * on the next start: when to remind, or, if the task has its time by then, only for the permission. Null = it is
     * settled, the permission included; [onTaskAnswered] settles it as well, and so does Home after [onTaskSaved].
     */
    suspend fun onTaskHeld(target: ReminderTarget.Item?) = Unit

    /** Onboarding has asked everything about this task: Home says how it ended and asks nothing of it again. */
    fun onTaskAnswered(answer: AnsweredTask) = Unit

    /** "Send your plan at 8:00?" has been asked elsewhere (onboarding): Home never asks it. [declined] = "No need". */
    fun onPlanAsked(declined: Boolean) = Unit
}

/**
 * @property dueAt when it rings first, null = it stays without a time.
 * @property repeats [dueAt] is the first occurrence of a repeat.
 * @property notified the time will ring: notifications are allowed and were not turned down.
 * @property timeDeclined "No need" to "When should I remind you?".
 * @property refused notifications were turned down here: no other request until the app is started again.
 * @property planMinutes the morning plan was turned on here, minutes from midnight.
 */
data class AnsweredTask(
    val target: ReminderTarget.Item,
    val dueAt: Long?,
    val repeats: Boolean,
    val notified: Boolean,
    val timeDeclined: Boolean = false,
    val refused: Boolean = false,
    val planMinutes: Int? = null,
)

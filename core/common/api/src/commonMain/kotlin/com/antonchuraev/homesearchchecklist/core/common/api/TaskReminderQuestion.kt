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

    /** "Send your plan at 8:00?" has been asked elsewhere (onboarding): Home never asks it. [declined] = "No need". */
    fun onPlanAsked(declined: Boolean) = Unit
}

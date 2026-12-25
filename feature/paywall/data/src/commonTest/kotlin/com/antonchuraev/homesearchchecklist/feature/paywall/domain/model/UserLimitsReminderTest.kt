package com.antonchuraev.homesearchchecklist.feature.paywall.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class UserLimitsReminderTest {

    /** Two limits, so that a number written in the code cannot pass. */
    @Test
    fun freeUser_getsRemindersUpToTheLimit() {
        for (limit in listOf(5, 7)) {
            val limits = limits(isPremium = false, maxReminders = limit)
            assertEquals((0 until limit).toList(), (0..limit + 1).filter { limits.canAddReminder(it) })
        }
    }

    @Test
    fun premiumUser_hasNoLimit() {
        assertTrue(limits(isPremium = true, maxReminders = 5).canAddReminder(100))
    }

    @Test
    fun limitsNotLoadedYet_doNotLock() {
        assertTrue((null as UserLimits?).canAddReminder(100))
    }

    private fun limits(isPremium: Boolean, maxReminders: Int) = UserLimits(
        maxChecklists = 5,
        maxFillsPerChecklist = 5,
        currentChecklistCount = 0,
        isPremium = isPremium,
        maxRecurringReminders = maxReminders,
    )
}
